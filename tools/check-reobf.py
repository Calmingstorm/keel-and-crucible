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
    print(f"Checked {checked} overrides in {len(dev)} classes against {len(libraries)} libraries")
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
