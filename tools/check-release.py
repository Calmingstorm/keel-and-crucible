"""Check notices, nested dependencies and test-resource isolation in the delivered jar."""

import csv
import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile


ROOT = Path(__file__).resolve().parents[1]
# Forge 1.20.1 line: Forge 47 bundles no MixinExtras, so the mod nests its own.
EXPECTED = {
    ("com.tterrag.registrate", "Registrate"),
    ("dev.toma.configuration", "configuration-1.20.1"),
    ("brachy.modularui", "modularui-mc1.20.1"),
    ("io.github.llamalad7", "mixinextras-forge"),
}


def check(path):
    notice = (ROOT / "NOTICE").read_text(encoding="utf-8")
    legal = [ROOT / name for name in ("LICENSE", "COPYING", "NOTICE")]
    texts = [p for p in (ROOT / "licenses").rglob("*") if p.is_file()]
    legal.extend(texts)
    with zipfile.ZipFile(path) as jar:
        test_resources = ROOT / "src/test/resources"
        fixtures = {p.relative_to(test_resources).as_posix() for p in test_resources.rglob("*") if p.is_file()}
        leaked = fixtures.intersection(jar.namelist())
        if leaked:
            sys.exit(f"GameTest resources in release jar: {sorted(leaked)}")
        # Sync-style packaging: a removed license must not linger in a dirty build.
        packaged_texts = {n for n in jar.namelist() if n.startswith("licenses/") and not n.endswith("/")}
        if packaged_texts != {p.relative_to(ROOT).as_posix() for p in texts}:
            sys.exit("Packaged third-party license inventory differs from the source tree")
        for name in re.findall(r"`((?:licenses/|assets/)[^`]+\.txt)`", notice):
            if name not in jar.namelist():
                sys.exit(f"Missing license referenced by NOTICE: {name}")
        for p in legal:
            if jar.read(p.relative_to(ROOT).as_posix()) != p.read_bytes():
                sys.exit(f"Incorrect license/notice in jar: {p.name}")
        # A build may quietly pick up a stale/generated resource at the right path.
        # Test the delivered bytes, not just the source file or resource filenames.
        with (ROOT / "docs/art/replaced.tsv").open(encoding="utf-8", newline="") as f:
            rows = list(csv.DictReader(f, delimiter="\t"))
        if not rows or len({r['jar_path'] for r in rows}) != len(rows):
            sys.exit("Empty replacement inventory or duplicate resource path")
        retired = {r["retired_sha256"] for r in rows}
        for row in rows:
            name = row["jar_path"]
            content = jar.read(name)
            if content != (ROOT / "src/main/resources" / name).read_bytes():
                sys.exit(f"Incorrect replacement packaged at {name}")
        # Old sprites also appeared verbatim under other names (e.g. material
        # wirecutter head vs assembled tool). Block reintroductions at any path.
        for name in jar.namelist():
            if name.startswith("assets/") and not name.endswith("/"):
                if hashlib.sha256(jar.read(name)).hexdigest() in retired:
                    sys.exit(f"Retired asset bytes packaged at {name}")
        print(f"Verified {len(rows)} replacement resources in the delivered JAR")
        entries = json.loads(jar.read("META-INF/jarjar/metadata.json"))["jars"]
        coords = {(e["identifier"]["group"], e["identifier"]["artifact"]) for e in entries}
        paths = {e["path"] for e in entries}
        if coords != EXPECTED or len(entries) != len(EXPECTED):
            sys.exit(f"Unexpected nested dependencies: {coords}")
        if paths != {n for n in jar.namelist() if n.endswith(".jar")}:
            sys.exit("Nested jars do not match the JarJar metadata")
        for name in sorted(paths):
            digest = hashlib.sha256(jar.read(name)).hexdigest()
            if digest not in notice:
                sys.exit(f"No matching NOTICE checksum for {name}: {digest}")
            print(f"{digest}  {name}")


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("Usage: python3 tools/check-release.py <one release jar>")
    check(sys.argv[1])
