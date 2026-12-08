#!/usr/bin/env python3
"""Capture live Fabric recipes on clean GameTest boots and compare them to the native snapshot."""

import argparse
import subprocess
import sys
import uuid
from collections import Counter
from importlib.util import module_from_spec, spec_from_file_location
from pathlib import Path

FABRIC = Path(__file__).resolve().parents[1]
spec = spec_from_file_location('recipe_determinism', FABRIC.parent / 'tools/recipe-determinism.py')
native = module_from_spec(spec)
spec.loader.exec_module(native)


def progress(reference, candidate):
    left = native.read_snapshot(reference)
    right = native.read_snapshot(candidate)
    common = left.keys() & right.keys()
    exact = {key for key in common if left[key] == right[key]}
    print(f'Native reference: {len(left):,}; live Fabric: {len(right):,}; '
          f'shared keys: {len(common):,}; exact rows: {len(exact):,}')
    print(f'Native only: {len(left.keys() - right.keys()):,}; Fabric only: {len(right.keys() - left.keys()):,}; '
          f'shared with changed payload: {len(common - exact):,}')
    families = sorted({key[:2] for key in left.keys() | right.keys()})
    counts = [Counter(k[:2] for k in keys) for keys in (left, right, common, exact)]
    print('origin\ttype\tnative\tfabric\tshared\texact')
    for family in families:
        print('\t'.join((*family, *(str(count[family]) for count in counts))))


def run(output, reference, gradle_args):
    output = output.resolve()
    output.mkdir(parents=True, exist_ok=False)
    captures = []
    for index in range(1, 3):
        boot = output / f'boot-{index}'
        boot.mkdir()
        snapshot = boot / 'recipes.jsonl'
        log = boot / 'gradle.log'
        run_id = uuid.uuid4().hex
        (boot / 'game-path.txt').write_text(str(FABRIC / 'build' / 'run' / f'recipe-snapshot-{run_id}') + '\n')
        command = [str(FABRIC / 'gradlew'), '--no-daemon', '--max-workers=4', '--console=plain', *gradle_args,
                   'runGameTest', '--rerun', f'-PrecipeSnapshotFile={snapshot}', f'-PrecipeSnapshotRunId={run_id}']
        print(f'Boot {index}/2, log: {log}', flush=True)
        with log.open('wb') as stream:
            subprocess.run(command, cwd=FABRIC, stdout=stream, stderr=subprocess.STDOUT, check=True)
        captures.append(snapshot)
    different = native.compare(captures)
    # The native comparison validates rows; also enforce byte equality including footer and newline framing.
    if captures[0].read_bytes() != captures[1].read_bytes():
        print('Fabric snapshots are not byte identical', file=sys.stderr)
        different = 1
    if reference:
        progress(reference, captures[0])
    return different


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    commands = parser.add_subparsers(dest='action', required=True)
    runner = commands.add_parser('run', help='run two fresh Fabric GameTest JVMs; take the campaign JVM lock first')
    runner.add_argument('output', type=Path)
    runner.add_argument('--reference', type=Path)
    runner.add_argument('--gradle-arg', action='append', default=[])
    comp = commands.add_parser('progress', help='compare a captured Fabric snapshot to a native snapshot')
    comp.add_argument('reference', type=Path)
    comp.add_argument('fabric', type=Path)
    args = parser.parse_args()
    try:
        if args.action == 'run':
            return run(args.output, args.reference, args.gradle_arg)
        progress(args.reference, args.fabric)
        return 0
    except (OSError, ValueError, subprocess.CalledProcessError) as error:
        print(f'Recipe evidence failed: {error}', file=sys.stderr)
        return 2


if __name__ == '__main__':
    sys.exit(main())
