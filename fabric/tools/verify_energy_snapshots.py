#!/usr/bin/env python3
"""Require the admitted energy slice in real cold, reload and restored snapshots."""

import argparse
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot


EXPECTED = {
    'minecraft:block': {'gtceu:lv_1a_energy_converter', 'gtceu:copper_single_cable'},
    'minecraft:item': {'gtceu:lv_1a_energy_converter', 'gtceu:copper_single_cable', 'gtceu:shutter_module_cover'},
    'minecraft:block_entity_type': {'gtceu:lv_1a_energy_converter', 'gtceu:cable'},
    'minecraft:loot_table': {'gtceu:blocks/lv_1a_energy_converter', 'gtceu:blocks/copper_single_cable'},
}
MINING = {
    'c:mineable/wrench': 'gtceu:lv_1a_energy_converter',
    'gtceu:mineable/pickaxe_or_wrench': 'gtceu:lv_1a_energy_converter',
    'c:mineable/wire_cutter': 'gtceu:copper_single_cable',
    'gtceu:mineable/pickaxe_or_wire_cutter': 'gtceu:copper_single_cable',
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    issues = []
    try:
        for loader, root in (('fabric', args.fabric), ('neoforge', args.native)):
            for phase in PHASES:
                snapshot = read_snapshot(root / f'{phase}.json', loader, phase)['registries']
                for registry, want in EXPECTED.items():
                    found = {row['id'] for row in snapshot[registry]['entries'] if row['bound']}
                    for value in sorted(want - found):
                        issues.append(f'{loader}/{phase}/{registry}: missing bound {value}')
                tags = snapshot['minecraft:block']['tags']
                for tag, value in MINING.items():
                    if value not in tags.get(tag, ()):
                        issues.append(f'{loader}/{phase}: {value} missing from {tag}')
    except (OSError, KeyError, ValueError) as exc:
        parser.exit(2, f'Invalid energy evidence: {exc}\n')
    if issues:
        parser.exit(1, '\n'.join(issues) + '\n')
    print('F10 energy IDs, bound holders and mining memberships match across all three live phases.')


if __name__ == '__main__':
    main()
