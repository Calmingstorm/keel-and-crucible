#!/usr/bin/env python3
"""Compare live Keel & Crucible recipes across fresh GameTest JVMs."""

import argparse
import itertools
import json
import subprocess
import sys
from collections import Counter
from pathlib import Path


ROOT = Path(__file__).resolve().parent.parent


def read_snapshot(path):
    rows = {}
    footer = False
    previous = None
    with path.open(encoding="utf-8") as stream:
        for number, line in enumerate(stream, 1):
            try:
                if footer or not line.endswith("\n"):
                    raise ValueError("unexpected data after footer or an incomplete line")
                row = json.loads(line)
                if not isinstance(row, dict):
                    raise ValueError("expected a JSON object")
                if "schema" in row:
                    if row != {"schema": 1, "count": len(rows)}:
                        raise ValueError("unknown snapshot schema or incorrect recipe count")
                    footer = True
                    continue
                key = tuple(row.get(field) for field in ("origin", "type", "id"))
                if any(not isinstance(part, str) or not part for part in key):
                    raise ValueError("missing recipe origin, type or ID")
                if not isinstance(row.get("recipe"), dict) or not isinstance(row["recipe"].get("type"), str):
                    raise ValueError("missing typed recipe payload")
                if previous is not None and key <= previous:
                    raise ValueError(f"duplicate or unsorted recipe {key}")
                # Compare the canonical line without Python coercions (e.g. true == 1).
                rows[key] = line
                previous = key
            except ValueError as exc:
                raise ValueError(f"{path}:{number}: {exc}") from exc
    if not footer or not rows:
        raise ValueError(f"{path}: missing completion footer or empty snapshot")
    return rows


def compare(paths):
    snapshots = [(path, read_snapshot(path)) for path in paths]
    for path, rows in snapshots:
        print(f"{path}: {len(rows)} recipes", flush=True)
    different = False
    for (left_path, left), (right_path, right) in itertools.combinations(snapshots, 2):
        added = sorted(right.keys() - left.keys())
        removed = sorted(left.keys() - right.keys())
        changed = sorted(key for key in left.keys() & right.keys() if left[key] != right[key])
        total = len(added) + len(removed) + len(changed)
        print(f"{left_path} vs {right_path}: {total} differing recipes "
              f"({len(added)} added, {len(removed)} removed, {len(changed)} changed)")
        different |= total > 0
        for label, keys in (("added", added), ("removed", removed), ("changed", changed)):
            for (origin, recipe_type), count in sorted(Counter(key[:2] for key in keys).items()):
                print(f"  {count:4} {label:7} {origin} {recipe_type}")
            for key in keys:
                print(f"    {label}: {' '.join(key)}")
    return int(different)


def run(output, boots, gradle_args):
    # Never reuse a previous run's world, config, mods, logs or snapshot files.
    output = output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    paths = []
    for index in range(1, boots + 1):
        boot = output / f"boot-{index}"
        boot.mkdir()
        snapshot = boot / "recipes.jsonl"
        log = boot / "gradle.log"
        command = [str(ROOT / "gradlew"), "--no-daemon", "--no-parallel", "--console=plain", *gradle_args,
                   "runGameTestServer", "--rerun", f"-PrecipeSnapshotRunDir={boot / 'game'}",
                   f"-PrecipeSnapshotFile={snapshot}"]
        print(f"Boot {index}/{boots}; logs: {log}", flush=True)
        with log.open("wb") as stream:
            subprocess.run(command, cwd=ROOT, stdout=stream, stderr=subprocess.STDOUT, check=True)
        paths.append(snapshot)
    return compare(paths)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    subparsers = parser.add_subparsers(dest="action", required=True)
    runner = subparsers.add_parser("run", help="boot fresh GameTest JVMs sequentially and compare all pairs")
    runner.add_argument("output", type=Path, help="new directory for snapshots and boot logs")
    runner.add_argument("--boots", type=int, default=2, help="number of fresh JVMs, at least 2 (default: 2)")
    runner.add_argument("--gradle-arg", action="append", default=[], help="extra Gradle argument, e.g. --gradle-arg=--offline")
    diff = subparsers.add_parser("compare", help="compare all pairs of previously recorded recipes.jsonl files")
    diff.add_argument("snapshots", type=Path, nargs="+")
    args = parser.parse_args()
    if args.action == "run" and args.boots < 2:
        parser.error("--boots must be at least 2")
    if args.action == "compare" and len(args.snapshots) < 2:
        parser.error("compare requires at least two snapshot paths")
    try:
        if args.action == "run":
            return run(args.output, args.boots, args.gradle_arg)
        return compare(args.snapshots)
    except (OSError, ValueError, subprocess.CalledProcessError) as exc:
        print(f"Recipe snapshot failed: {exc}", file=sys.stderr)
        return 2


if __name__ == "__main__":
    sys.exit(main())
