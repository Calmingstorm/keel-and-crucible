#!/usr/bin/env python3
"""Check the K15 machine, its native dependencies and live tags across reload."""

import argparse
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot
from project import Reject

MACHINE = 'gtceu:lp_steam_compressor'
ENTRIES = {
    'gtceu:machine': {MACHINE},
    'minecraft:block': {MACHINE},
    'minecraft:block_entity_type': {MACHINE},
    'minecraft:item': {MACHINE, 'gtceu:steam_bucket'},
    'minecraft:fluid': {'gtceu:steam', 'gtceu:flowing_steam'},
    'gtceu:material': {'gtceu:steam'},
    'minecraft:loot_table': {'gtceu:blocks/lp_steam_compressor'},
    'minecraft:recipe_type': {'gtceu:compressor'},
    'minecraft:recipe_serializer': {'gtceu:compressor'},
}


def verify_views(snapshots):
    failures = []
    for label, run in snapshots.items():
        for phase, snapshot in run.items():
            registries = snapshot['registries']
            for registry, expected in ENTRIES.items():
                keys = {row['id'] for row in registries.get(registry, {}).get('entries', []) if row['bound']}
                for key in sorted(expected - keys):
                    failures.append(f'{label}/{phase}/{registry}: missing bound {key}')
            fluid_tags = registries.get('minecraft:fluid', {}).get('tags', {})
            if fluid_tags.get('c:steam') != ['gtceu:steam'] or 'gtceu:steam' not in fluid_tags.get('c:gaseous', []):
                failures.append(f'{label}/{phase}: wrong steam fluid tags')
            block_tags = registries.get('minecraft:block', {}).get('tags', {})
            for tag in ('gtceu:mineable/pickaxe_or_wrench', 'c:mineable/wrench'):
                if MACHINE not in block_tags.get(tag, []):
                    failures.append(f'{label}/{phase}: machine is missing from {tag}')
    return failures


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        results = verify_views({loader: {phase: read_snapshot(directory / f'{phase}.json', loader, phase)
                                        for phase in PHASES}
                                for loader, directory in (('fabric', args.fabric), ('neoforge', args.native))})
    except (OSError, ValueError, KeyError, Reject) as exc:
        parser.exit(2, f'Invalid compressor evidence: {exc}\n')
    if results:
        parser.exit(1, '\n'.join(results) + '\n')
    print('LP steam compressor registrations and mining/steam tags match native in cold, reload and restored phases.')
