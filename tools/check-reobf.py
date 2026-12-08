#!/usr/bin/env python3
"""Check that the Forge 1.20.1 release jar's reobfuscated method names agree with the class hierarchy.

usage: python3 tools/check-reobf.py <release jar> <its -dev jar> [build/tmp/reobfJar/console.log] [namedToIntermediate.tsrg]

reobfJar renames every override of a Minecraft method to that method's runtime name (m_NNN_), and renames a
GregTech method family consistently when one class joins it to a Minecraft method. The invariant: every override in
development names (the -dev jar) is still an override in production names (the release jar), so each method has the
same production name as every supertype method it overrides.

AutoRenamingTool, which does the renaming, runs on every processor, and on PR #12's CI one of two builds of the same
commit named FertilizerBehavior#useOn m_6225_. FertilizerBehavior implements only GregTech's IInteractionItem#useOn;
ComponentItem's useOn overrides both that and Item#useOn. Such a jar would compile, load and silently drop the
behaviour. The supertypes come from the libraries the tool itself was given (the lib lines of its console log), in
development names, and from the release jar.

A class can also implement an interface method with a method it inherits, such as a block entity whose interface
declares getBlockPos(). The renamer renames the inherited Minecraft method (m_58899_) but not the interface's, so a call
through the interface finds nothing: AbstractMethodError, and a server crash for long-distance pipeline endpoints. The
same invariant holds for these, unless the interface's method is a default that forwards to the inherited method. The
check reads that from its bytecode: the default must call the inherited method's production name with invokevirtual,
its cast (if any) and the call's class must each be the implementing class or one of its superclasses, and the method
must resolve from that class upward in production names (tools/test-check-reobf.py).
"""

import re
import struct
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
RUNTIME_NAME = re.compile(r"m_\d+_")
ACC_PRIVATE, ACC_STATIC, ACC_FINAL = 0x0002, 0x0008, 0x0010


def parse_class(data):
    """Return (name, super, interfaces, [(access, name, descriptor)]) from class file bytes."""
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("not a class file")
    u2 = lambda p: struct.unpack_from(">H", data, p)[0]
    u4 = lambda p: struct.unpack_from(">I", data, p)[0]
    count, pos, pool, i = u2(8), 10, {}, 1
    while i < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            length = u2(pos)
            pool[i] = data[pos + 2:pos + 2 + length].decode("utf-8", "replace")
            pos += 2 + length
        elif tag == 7:
            pool[i] = ("class", u2(pos))
            pos += 2
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag in (8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError(f"unknown constant pool tag {tag}")
        i += 1
    class_name = lambda index: pool[pool[index][1]] if index else None
    this, superclass = u2(pos + 2), u2(pos + 4)
    pos += 6
    interfaces = [class_name(u2(pos + 2 + 2 * k)) for k in range(u2(pos))]
    pos += 2 + 2 * u2(pos)

    def skip_members(position, keep):
        members, count = [], u2(position)
        position += 2
        for _ in range(count):
            access, name, descriptor, attributes = u2(position), u2(position + 2), u2(position + 4), u2(position + 6)
            if keep:
                members.append((access, pool[name], pool[descriptor]))
            position += 8
            for _ in range(attributes):
                position += 6 + u4(position + 2)
        return position, members

    pos, _ = skip_members(pos, False)
    pos, methods = skip_members(pos, True)
    return class_name(this), class_name(superclass), interfaces, methods


def forwarding_target(data, method_name, descriptor):
    """(name, descriptor, owner, cast) when a method's whole body is aload_0, an optional checkcast, one
    invokevirtual and a value return: the called method, the class its reference names, and the cast's class (None
    without a cast). Otherwise None."""
    u2 = lambda p: struct.unpack_from(">H", data, p)[0]
    u4 = lambda p: struct.unpack_from(">I", data, p)[0]
    count, pos, pool, i = u2(8), 10, {}, 1
    while i < count:
        tag = data[pos]
        pos += 1
        if tag == 1:
            length = u2(pos)
            pool[i] = data[pos + 2:pos + 2 + length].decode("utf-8", "replace")
            pos += 2 + length
        elif tag in (9, 10, 11, 12):
            pool[i] = (u2(pos), u2(pos + 2))
            pos += 4
        elif tag in (3, 4, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag == 7:
            pool[i] = ("class", u2(pos))
            pos += 2
        elif tag in (8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        else:
            raise ValueError(f"unknown constant pool tag {tag}")
        i += 1
    class_name = lambda index: pool[pool[index][1]]
    pos += 6
    pos += 2 + 2 * u2(pos)
    for member_kind in ("field", "method"):
        members = u2(pos)
        pos += 2
        for _ in range(members):
            name, desc, attributes = pool[u2(pos + 2)], pool[u2(pos + 4)], u2(pos + 6)
            pos += 8
            for _ in range(attributes):
                attribute, length = pool[u2(pos)], u4(pos + 2)
                if member_kind == "method" and (name, desc) == (method_name, descriptor) and attribute == "Code":
                    code = data[pos + 14:pos + 14 + u4(pos + 10)]
                    p = 0
                    if code[:1] != b"\x2a":  # aload_0
                        return None
                    p, cast = 1, None
                    if code[p:p + 1] == b"\xc0":  # checkcast
                        cast, p = class_name(struct.unpack_from(">H", code, p + 1)[0]), p + 3
                    if code[p:p + 1] != b"\xb6":  # invokevirtual: a class method on this object
                        return None
                    index, p = struct.unpack_from(">H", code, p + 1)[0], p + 3
                    if p != len(code) - 1 or not 0xac <= code[p] <= 0xb0:
                        return None
                    owner_index, name_and_type = pool[index]
                    name_index, desc_index = pool[name_and_type]
                    return pool[name_index], pool[desc_index], class_name(owner_index), cast
                pos += 6 + length
    return None


def accepts_forwarding(data, method_name, descriptor, inherited_name, class_chain, declares):
    """Whether the default method `method_name` forwards on `this` to the method the implementing class inherits as
    `inherited_name`. The call's name and descriptor must match. Its cast and the class its reference names must each
    be the implementing class or one of its superclasses (`class_chain`, the class first), so the cast can't fail for
    this class. The method must resolve the way the JVM resolves it: from the named class upward, never into a
    subclass. `declares(class, name, descriptor)` says whether a class has that method in production names."""
    target = forwarding_target(data, method_name, descriptor)
    if target is None:
        return False
    name, desc, owner, cast = target
    if (name, desc) != (inherited_name, descriptor) or owner not in class_chain or (cast is not None and
                                                                                   cast not in class_chain):
        return False
    return any(declares(candidate, name, desc) for candidate in class_chain[class_chain.index(owner):])


def load_classes(jar_path, into, origin):
    with zipfile.ZipFile(jar_path) as jar:
        for entry in jar.namelist():
            if entry.endswith(".class") and not entry.startswith(("META-INF/", "module-info")):
                name, superclass, interfaces, methods = parse_class(jar.read(entry))
                into.setdefault(name, (origin, superclass, interfaces, methods))


def read_mappings(tsrg):
    """{(class, named method, descriptor): runtime name} for the methods the mapping renames."""
    mappings, current = {}, None
    for line in Path(tsrg).read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("tsrg"):
            continue
        if not line.startswith("\t"):
            current = line.split()[0]
            continue
        parts = line.split()
        if current and len(parts) == 3 and parts[2] != parts[0] and RUNTIME_NAME.fullmatch(parts[2]):
            mappings[(current, parts[0], parts[1])] = parts[2]
    return mappings


def check(release_jar, dev_jar, console_log, tsrg):
    release, dev, libraries_classes = {}, {}, {}
    load_classes(release_jar, release, "release")
    load_classes(dev_jar, dev, "dev")
    libraries = [line[len("lib: "):].strip() for line in Path(console_log).read_text(errors="replace").splitlines()
                 if line.startswith("lib: ")]
    if not libraries:
        sys.exit(f"No libraries in {console_log}")
    for library in libraries:
        load_classes(library, libraries_classes, "library")
    mappings = read_mappings(tsrg)

    # Development name -> production name of each method, matched by position (the renamer keeps method order).
    production = {}
    for name, info in dev.items():
        if name not in release:
            sys.exit(f"{name} is in the development jar but not in the release jar")
        dev_methods, release_methods = info[3], release[name][3]
        if [(a, d) for a, _, d in dev_methods] != [(a, d) for a, _, d in release_methods]:
            sys.exit(f"{name}: methods differ between the jars beyond their names")
        for (access, named, descriptor), (_, renamed, _) in zip(dev_methods, release_methods):
            production[(name, named, descriptor)] = renamed

    def info(name):
        return dev.get(name) or libraries_classes.get(name)

    def supertypes(name):
        seen, pending = [], [name]
        while pending:
            current = info(pending.pop())
            if current is None:
                continue
            for parent in [current[1], *current[2]]:
                if parent and parent not in seen:
                    seen.append(parent)
                    pending.append(parent)
        return seen

    def production_name(owner, named, descriptor):
        if owner in dev:
            return production[(owner, named, descriptor)]
        # A library class (Forge's included) overriding a Minecraft method carries the Minecraft method's runtime
        # name: take the mapping of the nearest class that has one.
        for candidate in [owner, *supertypes(owner)]:
            mapped = mappings.get((candidate, named, descriptor))
            if mapped:
                return mapped
        return named

    problems, checked = [], 0
    for name, (_, _, _, methods) in dev.items():
        parents = supertypes(name)
        for access, named, descriptor in methods:
            if named.startswith("<") or access & (ACC_PRIVATE | ACC_STATIC):
                continue
            mine = production[(name, named, descriptor)]
            for parent in parents:
                parent_info = info(parent)
                if parent_info is None:
                    continue
                for flags, other, desc in parent_info[3]:
                    if (other, desc) != (named, descriptor) or flags & (ACC_PRIVATE | ACC_STATIC):
                        continue
                    checked += 1
                    theirs = production_name(parent, other, desc)
                    if theirs != mine:
                        problems.append(f"{name}#{named}{descriptor} overrides {parent}#{other} in development "
                                        f"names, but is named {mine} where {parent} has {theirs}")
    # Inherited dispatch: a class may implement an interface method with a method it inherits from a superclass.
    # Then the inherited method's production name must equal the interface method's, or calls through the interface
    # miss it.
    ACC_INTERFACE, ACC_ABSTRACT = 0x0200, 0x0400

    def interface_methods(name):
        found, seen, pending = {}, set(), [name]
        while pending:
            current = info(pending.pop())
            if current is None:
                continue
            for interface in current[2]:
                if interface in seen:
                    continue
                seen.add(interface)
                pending.append(interface)
                interface_info = info(interface)
                if interface_info is None:
                    continue
                for flags, method, descriptor in interface_info[3]:
                    if not method.startswith("<") and not flags & (ACC_PRIVATE | ACC_STATIC):
                        found.setdefault((method, descriptor), []).append(interface)
            if current[1]:
                pending.append(current[1])
        return found

    def class_chain(name):
        chain = []
        while name and name not in chain:
            chain.append(name)
            current = info(name)
            name = current[1] if current else None
        return chain

    def declares_in_production(cls, method, descriptor):
        if cls in dev:
            return any((m, d) == (method, descriptor) and not a & ACC_STATIC for a, m, d in release[cls][3])
        library = libraries_classes.get(cls)
        return library is not None and any(
            d == descriptor and not a & ACC_STATIC and production_name(cls, m, d) == method for a, m, d in library[3])

    inherited, forwarded = 0, 0
    release_bytes = zipfile.ZipFile(release_jar)
    for name in dev:
        own = {(m, d) for _, m, d in dev[name][3]}
        for (method, descriptor), owners in interface_methods(name).items():
            if (method, descriptor) in own:
                continue  # declared here: the override check above covers it
            implementer, current = None, info(name)[1]
            while current:
                current_info = info(current)
                if current_info is None:
                    break
                if any((m, d) == (method, descriptor) and not f & (ACC_PRIVATE | ACC_STATIC | ACC_ABSTRACT)
                       for f, m, d in current_info[3]):
                    implementer = current
                    break
                current = current_info[1]
            if implementer is None:
                continue
            inherited += 1
            theirs = production_name(implementer, method, descriptor)
            for interface in owners:
                expected = production_name(interface, method, descriptor)
                if expected == theirs:
                    continue
                # Accepted when the interface's method is a default that forwards to the inherited method's
                # production name on this object: in production the JVM finds no class method of the interface's
                # name, so the default answers, and it reaches the inherited method.
                if interface in dev:
                    flags = next(f for f, m, d in release[interface][3] if (m, d) == (expected, descriptor))
                    if not flags & ACC_ABSTRACT and accepts_forwarding(
                            release_bytes.read(interface + ".class"), expected, descriptor, theirs, class_chain(name),
                            declares_in_production):
                        forwarded += 1
                        continue
                problems.append(f"{name} implements {interface}#{method}{descriptor} with {implementer}'s "
                                    f"method, which is named {theirs} where {interface} has {expected}")
    checked += inherited
    print(f"Checked {checked} overrides ({inherited} through inherited methods, {forwarded} of them reached through a "
          f"forwarding default) in {len(dev)} classes against {len(libraries)} libraries")
    for problem in sorted(set(problems)):
        print("  " + problem)
    return problems


if __name__ == "__main__":
    if len(sys.argv) not in (3, 5):
        sys.exit(__doc__)
    jar, dev = sys.argv[1], sys.argv[2]
    log = sys.argv[3] if len(sys.argv) == 5 else ROOT / "build/tmp/reobfJar/console.log"
    tsrg = sys.argv[4] if len(sys.argv) == 5 else ROOT / "build/moddev/artifacts/namedToIntermediate.tsrg"
    sys.exit(1 if check(jar, dev, log, tsrg) else 0)
