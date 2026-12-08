#!/usr/bin/env python3
"""Check live sound and dimension-marker registration against all native F08 phases."""

import argparse
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot


EXACT_COUNTS = {'gtceu:sound': 39, 'minecraft:sound_event': 39, 'gtceu:dimension_marker': 3}
MARKERS = ('overworld_marker', 'the_nether_marker', 'the_end_marker')


def verify(fabric, native):
    issues = []
    for run_name, run in (('Fabric', fabric), ('NeoForge', native)):
        if len({snapshot['run_id'] for snapshot in run.values()}) != 1:
            issues.append(f'{run_name}: phases do not come from one run')

    for phase in PHASES:
        f, n = (snapshots[phase]['registries'] for snapshots in (fabric, native))
        for registry, size in EXACT_COUNTS.items():
            if f.get(registry) != n.get(registry):
                issues.append(f'{phase}/{registry}: ids, bound states, or tags differ from native')
            entries = f.get(registry, {}).get('entries', [])
            if len(entries) != size or not all(e['bound'] for e in entries):
                issues.append(f'{phase}/{registry}: expected {size} bound entries')
            for side, run in ((f, fabric), (n, native)):
                if side.get(registry) != run['cold']['registries'].get(registry):
                    issues.append(f'{phase}/{registry}: static registry changed since cold boot')

        for registry, prefix in (('minecraft:block', 'gtceu:'), ('minecraft:item', 'gtceu:'),
                                 ('minecraft:loot_table', 'gtceu:blocks/')):
            marker_ids = [prefix + path for path in MARKERS]
            for run_name, side in (('Fabric', f), ('NeoForge', n)):
                rows = [row for row in side.get(registry, {}).get('entries', []) if row['id'] in marker_ids]
                keys = [row['id'] for row in rows if row['bound']]
                if registry == 'minecraft:loot_table':
                    # Reloaded loot tables are not static and have no declaration-order invariant.
                    keys.sort()
                    marker_ids.sort()
                if keys != marker_ids:
                    issues.append(f'{phase}/{registry}: {run_name} missing bound markers or marker order differs')
    return issues


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = {phase: read_snapshot(args.fabric / f'{phase}.json', 'fabric', phase) for phase in PHASES}
        native = {phase: read_snapshot(args.native / f'{phase}.json', 'neoforge', phase) for phase in PHASES}
        issues = verify(fabric, native)
    except (OSError, ValueError, KeyError) as exc:
        parser.exit(2, f'Invalid static registry evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Static registry verification failed:\n' + '\n'.join(issues) + '\n')
    print('All phases: 39 GT sound entries, 39 vanilla sound events and 3 dimension markers exactly match NeoForge.')
    print('All phases: marker block/item IDs and order and marker loot-table IDs match; absolute raw IDs are not scoped.')


if __name__ == '__main__':
    main()
