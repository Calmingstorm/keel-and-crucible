"""Check notices, nested dependencies and test-resource isolation in the delivered jar."""

import hashlib
import json
from pathlib import Path
import re
import sys
import zipfile


ROOT = Path(__file__).resolve().parents[1]
EXPECTED = {
    ("com.tterrag.registrate", "Registrate"),
    ("dev.toma.configuration", "configuration-1.21.1"),
    ("brachy.modularui", "modularui-mc1.21.1"),
}


def check(path):
    notice = (ROOT / "NOTICE").read_text(encoding="utf-8")
    legal = [ROOT / name for name in ("LICENSE", "COPYING", "NOTICE")]
    legal.extend(p for p in (ROOT / "licenses").rglob("*") if p.is_file())
    with zipfile.ZipFile(path) as jar:
        test_resources = ROOT / "src/test/resources"
        fixtures = {p.relative_to(test_resources).as_posix() for p in test_resources.rglob("*") if p.is_file()}
        leaked = fixtures.intersection(jar.namelist())
        if leaked:
            sys.exit(f"GameTest resources in release jar: {sorted(leaked)}")
        for name in re.findall(r"`((?:licenses/|assets/)[^`]+\.txt)`", notice):
            if name not in jar.namelist():
                sys.exit(f"Missing license referenced by NOTICE: {name}")
        for p in legal:
            if jar.read(p.relative_to(ROOT).as_posix()) != p.read_bytes():
                sys.exit(f"Incorrect license/notice in jar: {p.name}")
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
