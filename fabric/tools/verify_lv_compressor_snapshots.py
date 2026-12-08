#!/usr/bin/env python3
"""Check the LV Compressor's bound registrations and exact mining tag membership across reload."""

import argparse
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot


MACHINE = 'gtceu:lv_compressor'
BLOCK = 'minecraft:block'
MACHINE_REGISTRY = 'gtceu:machine'
ENTRIES = {
    BLOCK: MACHINE,
    'minecraft:item': MACHINE,
    'minecraft:block_entity_type': MACHINE,
    'minecraft:loot_table': 'gtceu:blocks/lv_compressor',
    'minecraft:recipe_type': 'gtceu:compressor',
    'minecraft:recipe_serializer': 'gtceu:compressor',
}
TAGS = {(BLOCK, 'gtceu:mineable/pickaxe_or_wrench'), (BLOCK, 'c:mineable/wrench')}


def verify_run(run, loader):
    issues = []
    for phase in PHASES:
        registries = run[phase]['registries']
        label = f'{loader}/{phase}'
        entries = ENTRIES | ({MACHINE_REGISTRY: MACHINE} if loader == 'neoforge' else {})
        for registry, key in entries.items():
            if not any(row['id'] == key and row['bound']
                       for row in registries.get(registry, {}).get('entries', [])):
                issues.append(f'{label}/{registry}: missing bound {key}')

        # Compare only the compressor, not the rest of the native tag or raw IDs.
        counts = {(registry, tag): members.count(MACHINE) for registry, view in registries.items()
                  for tag, members in view['tags'].items() if MACHINE in members}
        for registry, tag in sorted(TAGS | counts.keys()):
            expected = int((registry, tag) in TAGS)
            actual = counts.get((registry, tag), 0)
            if actual != expected:
                issues.append(f'{label}/{registry}/{tag}: expected {expected} occurrence(s) of {MACHINE}, got {actual}')
    return issues


def read_run(directory, loader):
    run = {phase: read_snapshot(directory / f'{phase}.json', loader, phase) for phase in PHASES}
    if len({snapshot['run_id'] for snapshot in run.values()}) != 1:
        raise ValueError(f'{loader}: cold/reload/restored phases came from different JVMs')
    return run


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = read_run(args.fabric, 'fabric')
        native = read_run(args.native, 'neoforge')
        if fabric['cold']['run_id'] == native['cold']['run_id']:
            raise ValueError('Fabric and NeoForge run_id must be distinct')
        issues = verify_run(fabric, 'fabric') + verify_run(native, 'neoforge')
    except ValueError as exc:
        parser.exit(2, f'Invalid LV Compressor evidence: {exc}\n')
    if issues:
        parser.exit(1, '\n'.join(issues) + '\n')
    print('LV Compressor registrations, recipe/loot entries and 2 mining tags match in cold, reload and restored.')
    print('The gtceu:machine definition is verified on NeoForge only; it is outside the Fabric slice.')


if __name__ == '__main__':
    main()
