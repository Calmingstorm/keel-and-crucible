#!/usr/bin/env python3
"""Verify live potion family and convention tag on both loaders across all three F08 phases."""

import argparse
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot

REGISTRY = 'minecraft:fluid'
IDS = ('gtceu:potion', 'gtceu:flowing_potion')
INVALID_ALIASES = {'gtceu:water', 'gtceu:lava', 'gtceu:milk',
                   'gtceu:flowing_water', 'gtceu:flowing_lava', 'gtceu:flowing_milk'}
TAG = 'c:potion'


def verify(fabric, native):
    issues = []
    summaries = {}
    if fabric['cold']['run_id'] == native['cold']['run_id']:
        issues.append('Fabric and NeoForge must be distinct runs')
    for loader, run in (('Fabric', fabric), ('NeoForge', native)):
        if len({snapshot['run_id'] for snapshot in run.values()}) != 1:
            issues.append(f'{loader}: phases do not come from one run')
        for phase in PHASES:
            view = run[phase]['registries'].get(REGISTRY, {})
            entries = view.get('entries', [])
            rows = [e for e in entries if e['id'] in IDS]
            if loader == 'Fabric' and INVALID_ALIASES.intersection(e['id'] for e in entries):
                issues.append(f'{loader}/{phase}: found a duplicate of an external fluid alias')
            if tuple(e['id'] for e in rows) != IDS or not all(e['bound'] for e in rows):
                issues.append(f'{loader}/{phase}: missing, extra, unbound, or misordered potion fluid rows')
            if view.get('tags', {}).get(TAG) != list(reversed(IDS)):
                issues.append(f'{loader}/{phase}: wrong live {TAG} membership or order')
            raw_ids = tuple(e['raw_id'] for e in rows)
            if sorted(set(raw_ids)) != list(raw_ids):
                issues.append(f'{loader}/{phase}: raw IDs are not distinct and in registration order')
            if phase == 'cold':
                summaries[loader] = raw_ids
            elif raw_ids != summaries[loader]:
                issues.append(f'{loader}/{phase}: static IDs changed on reload')
    return issues, summaries


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = {phase: read_snapshot(args.fabric / f'{phase}.json', 'fabric', phase) for phase in PHASES}
        native = {phase: read_snapshot(args.native / f'{phase}.json', 'neoforge', phase) for phase in PHASES}
        issues, summaries = verify(fabric, native)
        for phase in PHASES:
            path = args.fabric / f'{phase}-bound-entries.tsv'
            lines = path.read_text(encoding='utf-8').splitlines()
            if not lines or lines[0] != 'registry\tid' or not all(f'{REGISTRY}\t{key}' in lines for key in IDS):
                issues.append(f'{path}: missing explicit bound potion witnesses')
    except (OSError, ValueError, KeyError) as exc:
        parser.exit(2, f'Invalid potion evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Potion registry verification failed:\n' + '\n'.join(issues) + '\n')
    print(f'All phases: potion holders, native registration order, and exact ordered {TAG} membership verified.')
    print(f'Static raw IDs (not forced to match across loaders): {summaries}')


if __name__ == '__main__':
    main()
