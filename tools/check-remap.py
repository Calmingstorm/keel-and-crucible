#!/usr/bin/env python3
"""Compare JVM method dispatch in a Loom named input JAR and its intermediary output."""

import argparse
from collections import Counter
from contextlib import ExitStack
from functools import lru_cache
import sys
from zipfile import BadZipFile

from remap_classfiles import (
    ACC_ABSTRACT, ACC_INTERFACE, ACC_PRIVATE, ACC_PROTECTED, ACC_PUBLIC, ACC_STATIC,
    ClassPath, TinyMappings, straight_line_forwarder,
)


def virtual(method):
    return not method.name.startswith('<') and not method.access_flags & (ACC_PRIVATE | ACC_STATIC)


def slot(method):
    return method.name, method.descriptor


def label(owner, signature):
    return f'{owner}#{signature[0]}{signature[1]}'


def overrides_in(child, parent, parent_method):
    return virtual(parent_method) and (
        parent_method.access_flags & (ACC_PUBLIC | ACC_PROTECTED)
        or child.rpartition('/')[0] == parent.rpartition('/')[0]
    )


class Hierarchy:
    def __init__(self, path, namespace):
        self.path = path
        self.namespace = namespace

    def require(self, name):
        cls = self.path.get(name)
        if cls is None:
            raise ValueError(f'{self.namespace} classpath is missing {name}')
        return cls

    @lru_cache(maxsize=None)
    def parents(self, name):
        cls = self.require(name)
        direct = cls.interfaces
        if cls.super_name and not cls.access_flags & ACC_INTERFACE:
            direct = (cls.super_name, *direct)
        return tuple(dict.fromkeys(p for d in direct for p in (d, *self.parents(d))))

    @lru_cache(maxsize=None)
    def methods(self, name):
        return {slot(m): m for m in self.require(name).methods if virtual(m)}

    def class_method(self, name, signature, *, public):
        while name:
            cls = self.require(name)
            method = self.methods(name).get(signature)
            if method and (not public or method.access_flags & ACC_PUBLIC):
                return name, method
            name = cls.super_name
        return None

    def resolve_class_reference(self, owner, signature):
        # JVMS 5.4.3.3: class-method lookup starts at the symbolic owner, not
        # the runtime receiver. Do not skip a matching declaration because of
        # access flags: resolution finds the declaration before checking access
        # and the invoke opcode. We require a class declaration for this proof.
        while owner:
            cls = self.require(owner)
            for method in cls.methods:
                if slot(method) == signature:
                    return owner, method
            owner = cls.super_name
        return None

    def interface_default(self, name, signature):
        declarations = [(p, method) for p in self.parents(name)
                        if self.require(p).access_flags & ACC_INTERFACE
                        if (method := self.methods(p).get(signature))]
        maximal = [(p, method) for p, method in declarations
                   if not any(p in self.parents(other) for other, _ in declarations)]
        # JVM resolution admits one maximally specific non-abstract method, even
        # if there are other maximally specific *abstract* declarations.
        defaults = [(p, method) for p, method in maximal if not method.access_flags & ACC_ABSTRACT]
        return defaults[0] if len(defaults) == 1 else None


class Audit:
    def __init__(self, subjects, output, named, production, mappings):
        self.subjects = subjects
        self.output = output
        self.named = Hierarchy(named, 'named')
        self.production = Hierarchy(production, 'intermediary')
        self.mappings = mappings
        self.pairs = {}
        self.errors = []
        self.count = Counter()

    def prepare(self):
        names = sorted(self.subjects.names())
        actual = set(self.output.names())
        for name in names:
            before = self.named.require(name)
            after_name = self.mappings.map_class(name)
            if after_name not in actual:
                raise ValueError(f'{name}: remapped class {after_name} missing from the output JAR')
            after = self.output.get(after_name)
            mapped_super = self.mappings.map_class(before.super_name) if before.super_name else None
            mapped_interfaces = tuple(self.mappings.map_class(i) for i in before.interfaces)
            if (mapped_super, mapped_interfaces) != (after.super_name, after.interfaces):
                raise ValueError(f'{name}: class hierarchy changed beyond name mapping')
            # Tiny Remapper's ASM visitor preserves declaration order. Validate
            # the shape before using that property to identify mod-only renames.
            shape = [(m.access_flags, self.mappings.map_descriptor(m.descriptor)) for m in before.methods]
            if shape != [(m.access_flags, m.descriptor) for m in after.methods]:
                raise ValueError(f'{name}: method order/shape changed beyond name mapping')
            self.pairs[name] = dict(zip(map(slot, before.methods), after.methods))
        if actual != {self.mappings.map_class(n) for n in names}:
            added = actual - {self.mappings.map_class(n) for n in names}
            raise ValueError(f'Unexpected remap output classes: {", ".join(sorted(added))}')
        return names

    @lru_cache(maxsize=None)
    def external_method(self, owner, signature):
        cls = self.named.require(owner)
        actual = self.production.require(self.mappings.map_class(owner))
        named, descriptor = signature
        desc = self.mappings.map_descriptor(descriptor)
        direct = self.mappings.map_method(owner, named, descriptor)
        if direct is not None:
            # Use Loom's Tiny mapping for external methods with an explicit
            # mapping, but verify the declaration against the actual library.
            return next((m for m in actual.methods if slot(m) == (direct, desc)), None)
        if cls.origin == actual.origin:
            return next((m for m in actual.methods if slot(m) == (named, desc)), None)
        # Loom remaps external mods in the other direction for the named
        # classpath. Check real method tables, not an ancestor's guessed name.
        if ([self.mappings.map_descriptor(m.descriptor) for m in cls.methods]
                == [m.descriptor for m in actual.methods]):
            return next((b for a, b in zip(cls.methods, actual.methods) if slot(a) == signature), None)
        return next((m for m in actual.methods if slot(m) == (named, desc)), None)

    def production_method(self, owner, method):
        other = (self.pairs[owner][slot(method)] if owner in self.pairs
                 else self.external_method(owner, slot(method)))
        if other is None or not virtual(other):
            raise ValueError(f'{label(owner, slot(method))}: no corresponding intermediary virtual declaration')
        return self.mappings.map_class(owner), other

    def forwarding_default(self, receiver, default, expected):
        owner, method = default
        p = self.production
        forward = straight_line_forwarder(p.require(owner), method)
        if forward is None:
            return False
        ref = forward.reference
        if (ref.name, ref.descriptor) != slot(expected[1]) or forward.opcode != 0xB6:
            return False
        # At verification time local 0 has the interface's type, so an
        # invokevirtual on a concrete class requires a cast. Independently
        # validate both bytecode operands against the actual receiver: a cast
        # to a sibling can fail even when the reference names the right method.
        lineage = (receiver, *p.parents(receiver))
        cast = forward.receiver_cast
        if cast not in lineage or ref.owner not in lineage:
            return False
        if ref.is_interface or p.require(ref.owner).access_flags & ACC_INTERFACE:
            return False
        if ref.owner != cast and ref.owner not in p.parents(cast):
            return False
        signature = slot(expected[1])
        resolved = p.resolve_class_reference(ref.owner, signature)
        if not resolved or not virtual(resolved[1]) or not resolved[1].access_flags & ACC_PUBLIC:
            return False
        # Resolution succeeded; now check virtual selection for this receiver.
        return p.class_method(receiver, signature, public=True) == expected

    def run(self):
        names = self.prepare()
        for name in names:
            cls = self.named.require(name)
            parents = self.named.parents(name)
            for signature, method in self.named.methods(name).items():
                for parent in parents:
                    other = self.named.methods(parent).get(signature)
                    if not other or not overrides_in(name, parent, other):
                        continue
                    self.count['declared overrides'] += 1
                    a, new_method = self.production_method(name, method)
                    b, new_parent = self.production_method(parent, other)
                    if (slot(new_method) != slot(new_parent) or b not in self.production.parents(a)
                            or not overrides_in(a, b, new_parent)
                            or (new_parent.access_flags & ACC_PUBLIC and not new_method.access_flags & ACC_PUBLIC)):
                        self.errors.append(f'{label(name, signature)} overrides {parent} in named, but '
                                           f'{label(a, slot(new_method))} does not override '
                                           f'{label(b, slot(new_parent))}')

            if cls.access_flags & ACC_INTERFACE:
                continue
            receiver = self.mappings.map_class(name)
            for interface in (p for p in parents if self.named.require(p).access_flags & ACC_INTERFACE):
                for signature, declaration in self.named.methods(interface).items():
                    target = self.named.class_method(name, signature, public=True)
                    if target is None or target[0] == name or target[1].access_flags & ACC_ABSTRACT:
                        continue  # No inherited concrete class implementation; declarations were checked above.
                    self.count['inherited interface implementations'] += 1
                    iface, new_decl = self.production_method(interface, declaration)
                    expected = self.production_method(*target)
                    new_slot = slot(new_decl)
                    prod_target = self.production.class_method(receiver, new_slot, public=True)
                    if iface in self.production.parents(receiver):
                        if prod_target == expected:
                            continue
                        default = self.production.interface_default(receiver, new_slot) if prod_target is None else None
                        if default and self.forwarding_default(receiver, default, expected):
                            self.count['proven forwarding defaults'] += 1
                            continue
                    self.errors.append(f'{name} inherits {label(target[0], signature)} for {interface} in named, '
                                       f'but {label(iface, new_slot)} does not dispatch to '
                                       f'{label(expected[0], slot(expected[1]))} in intermediary'
                                       ' (no verified forwarding default)')
        return len(names)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--named', required=True, help='remapJar input JAR')
    parser.add_argument('--production', required=True, help='remapJar intermediary output JAR')
    parser.add_argument('--mappings', required=True, help='Loom Tiny v2 mappings file')
    parser.add_argument('--named-library', action='append', default=[], help='named classpath entry (repeatable)')
    parser.add_argument('--production-library', action='append', default=[], help='intermediary classpath entry (repeatable)')
    args = parser.parse_args(argv)
    try:
        with ExitStack() as stack:
            def path(paths):
                return stack.enter_context(ClassPath(paths))

            audit = Audit(path([args.named]), path([args.production]),
                          path([args.named, *args.named_library]),
                          path([args.production, *args.production_library]), TinyMappings.read(args.mappings))
            classes = audit.run()
            print(f'Checked {classes} classes: {audit.count["declared overrides"]} declared overrides, '
                  f'{audit.count["inherited interface implementations"]} inherited interface implementations, '
                  f'{audit.count["proven forwarding defaults"]} proven forwarding defaults')
            for error in sorted(set(audit.errors)):
                print(f'  {error}', file=sys.stderr)
            return 1 if audit.errors else 0
    except (ValueError, OSError, BadZipFile) as exc:
        print(f'Remap audit failed: {exc}', file=sys.stderr)
        return 2


if __name__ == '__main__':
    sys.exit(main())
