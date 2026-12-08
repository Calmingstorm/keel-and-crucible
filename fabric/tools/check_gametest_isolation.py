#!/usr/bin/env python3
"""Check both production JARs for files belonging to the F17 dev GameTest mod.

Pass the canonical test resource tree and every directory in the assembled
GameTest source set's output, not its source roots or dependency classpath.
Loom remaps Minecraft references but preserves the mod's own class paths.
"""

import argparse
from io import BytesIO
import json
from pathlib import Path
import re
import sys
import zipfile


METADATA = "fabric.mod.json"
TEST_MOD = "gtceu_fabric_gametest"
TEST_ENTRYPOINTS = {"fabric-gametest", "fabric-client-gametest"}
TEST_NAMESPACES = {"kc_gametest", TEST_MOD}
TEST_PACKAGE = "com/gregtechceu/gtceu/fabric/gametest/"
VERSIONED = re.compile(r"^META-INF/versions/[0-9]+/")
MAX_NESTED_DEPTH = 12
ARCHIVE_ERRORS = (OSError, ValueError, RuntimeError, NotImplementedError, zipfile.BadZipFile)


def inventory(root):
    if not root.is_dir():
        raise ValueError(f"expected a directory: {root}")
    return {path.relative_to(root).as_posix(): path for path in root.rglob("*") if path.is_file()}


def test_inventory(fixtures, outputs):
    fixture_paths = set(inventory(fixtures))
    if not fixture_paths:
        raise ValueError(f"no canonical GameTest fixture files in {fixtures}")

    test_paths = set()
    has_metadata = False
    for output in outputs:
        files = inventory(output)
        test_paths.update(files)
        if METADATA in files:
            metadata_path = files[METADATA]
            metadata = read_metadata(metadata_path.read_bytes(), metadata_path)
            if metadata["id"] != TEST_MOD or not TEST_ENTRYPOINTS.intersection(metadata.get("entrypoints", {})):
                raise ValueError(f"not the GameTest mod metadata: {metadata_path}")
            has_metadata = True
    if not has_metadata:
        raise ValueError(f"GameTest outputs are missing {METADATA}; include processed resources")
    if not any(path.endswith(".class") for path in test_paths):
        raise ValueError("GameTest outputs contain no .class files; include compiled classes")
    # Top-level Fabric metadata is required in production too. Inspect its
    # contents instead of rejecting its filename (including in nested mods).
    test_paths.remove(METADATA)
    return fixture_paths, test_paths


def read_metadata(data, location):
    try:
        metadata = json.loads(data)
    except ValueError as exc:
        raise ValueError(f"{location}: invalid Fabric metadata: {exc}") from exc
    if (not isinstance(metadata, dict) or not isinstance(metadata.get("id"), str)
            or not isinstance(metadata.get("entrypoints", {}), dict)):
        raise ValueError(f"{location}: expected Fabric metadata with a mod ID and optional entrypoints object")
    return metadata


def metadata_leaks(metadata, test_paths):
    provides = metadata.get("provides", [])
    if metadata["id"] == TEST_MOD or (isinstance(provides, list) and TEST_MOD in provides):
        yield f"declares GameTest mod ID {TEST_MOD}"
    for key, entries in metadata.get("entrypoints", {}).items():
        if key in TEST_ENTRYPOINTS:
            yield f"declares GameTest entrypoint {key}"
        if not isinstance(entries, list):
            continue
        for entry in entries:
            value = entry.get("value") if isinstance(entry, dict) else entry
            if isinstance(value, str):
                class_path = value.partition("::")[0].replace(".", "/") + ".class"
                if class_path in test_paths or class_path.startswith(TEST_PACKAGE):
                    yield f"entrypoint {key} references GameTest class {value}"


def scan_jar(source, location, fixture_paths, test_paths, canonical_classes, problems, depth=0):
    try:
        with zipfile.ZipFile(source) as jar:
            if depth == 0 and METADATA not in jar.namelist():
                problems.append(f"{location}: missing {METADATA}")
            for entry in jar.infolist():
                if entry.is_dir():
                    continue
                name = VERSIONED.sub("", entry.filename)
                member = f"{location}!/{entry.filename}"
                parts = name.split("/", 2)
                if name in fixture_paths:
                    problems.append(f"{member}: canonical GameTest fixture")
                elif name in test_paths:
                    problems.append(f"{member}: dev GameTest output")
                elif name.endswith(".class") and name[:-6].split("$", 1)[0] in canonical_classes:
                    problems.append(f"{member}: canonical GameTest class")
                elif (name.startswith(TEST_PACKAGE) or
                      (len(parts) == 3 and parts[0] in {"assets", "data"} and parts[1] in TEST_NAMESPACES)):
                    problems.append(f"{member}: GameTest namespace")

                # Use ZipInfo, not a filename lookup, so duplicates cannot hide
                # a second metadata entry or a second embedded JAR.
                try:
                    if name == METADATA:
                        metadata = read_metadata(jar.read(entry), member)
                        problems.extend(f"{member}: {leak}" for leak in metadata_leaks(metadata, test_paths))
                    if name.lower().endswith(".jar"):
                        if depth >= MAX_NESTED_DEPTH:
                            problems.append(f"{member}: nested JAR depth exceeds {MAX_NESTED_DEPTH}")
                        else:
                            scan_jar(BytesIO(jar.read(entry)), member, fixture_paths, test_paths,
                                     canonical_classes, problems, depth + 1)
                except ARCHIVE_ERRORS as exc:
                    problems.append(f"{member}: {exc}")
    except ARCHIVE_ERRORS as exc:
        problems.append(f"{location}: cannot scan JAR: {exc}")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--named-jar", required=True, type=Path)
    parser.add_argument("--remapped-jar", required=True, type=Path)
    parser.add_argument("--fixtures", required=True, type=Path, help="canonical src/test/resources directory")
    parser.add_argument("--canonical-java", required=True, type=Path, help="canonical src/test/java directory")
    parser.add_argument("--gametest-output", required=True, action="append", type=Path,
                        help="GameTest output directory; repeat for each compiled/processed output root")
    args = parser.parse_args(argv)

    try:
        fixtures, outputs = test_inventory(args.fixtures, args.gametest_output)
        canonical_classes = {path.removesuffix(".java") for path in inventory(args.canonical_java)
                             if path.endswith(".java")}
        if not canonical_classes:
            raise ValueError(f"no canonical GameTest sources in {args.canonical_java}")
    except (OSError, ValueError) as exc:
        print(f"GameTest isolation: {exc}", file=sys.stderr)
        return 1

    problems = []
    for label, jar in (("named", args.named_jar), ("remapped", args.remapped_jar)):
        scan_jar(jar, f"{label} JAR {jar}", fixtures, outputs, canonical_classes, problems)
    if problems:
        for problem in problems:
            print(f"GameTest isolation: {problem}", file=sys.stderr)
        return 1
    print(f"GameTest isolation passed for named and remapped JARs "
          f"({len(fixtures)} canonical fixtures, {len(canonical_classes)} canonical Java paths, "
          f"{len(outputs)} dev output paths checked)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
