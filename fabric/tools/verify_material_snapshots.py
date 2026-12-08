#!/usr/bin/env python3
"""Check real bound material/prefix/item IDs, order and live tags against NeoForge."""

import argparse
import json
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot
from project import REPO, Reject
from project_materials import derive


def verify(fabric, native, ledger):
    issues, parent_order = [], []
    scopes = {'gtceu:material': ledger['materials'], 'gtceu:tag_prefix': ledger['prefixes'],
              'minecraft:item': ledger['items'], 'minecraft:data_component_type': ['gtceu:item_material']}
    skin = 'gtceu:skin_contact_trigger'
    for phase in PHASES:
        fabric_view, native_view = [run[phase]['registries'] for run in (fabric, native)]
        for registry, keys in scopes.items():
            key_set = set(keys)
            for loader, view in (('Fabric', fabric_view), ('NeoForge', native_view)):
                rows = [row for row in view.get(registry, {}).get('entries', []) if row['id'] in key_set]
                if [row['id'] for row in rows] != keys or not all(row['bound'] for row in rows):
                    issues.append(f'{phase}/{registry}: {loader} has missing/unbound entries or wrong relative order')
        fabric_tags, native_tags = [view.get('minecraft:item', {}).get('tags', {})
                                   for view in (fabric_view, native_view)]
        for tag, item in zip(ledger['member_tags'], ledger['items'], strict=True):
            if fabric_tags.get(tag) != [item] or native_tags.get(tag) != [item]:
                issues.append(f'{phase}/minecraft:item/{tag}: expected exact singleton {item}')
        for parent in ledger['parent_tags']:
            items = {item for tag, item in zip(ledger['member_tags'], ledger['items'], strict=True)
                     if tag.startswith(parent + '/')}
            left, right = [tag.get(parent) for tag in (fabric_tags, native_tags)]
            if left is None or right is None or (set(left) & items) != items or (set(right) & items) != items:
                issues.append(f'{phase}/minecraft:item/{parent}: missing admitted entries')
            elif [item for item in left if item in items] != [item for item in right if item in items]:
                parent_order.append(f'{phase}/minecraft:item/{parent}')
        left, right = [view.get('gtceu:tag_prefix', {}).get('tags', {}).get(skin)
                       for view in (fabric_view, native_view)]
        if left != right or left != ['gtceu:dust', 'gtceu:small_dust', 'gtceu:tiny_dust']:
            issues.append(f'{phase}/gtceu:tag_prefix/{skin}: native ordered contents differ')
    return issues, parent_order


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = {phase: read_snapshot(args.fabric / f'{phase}.json', 'fabric', phase) for phase in PHASES}
        native = {phase: read_snapshot(args.native / f'{phase}.json', 'neoforge', phase) for phase in PHASES}
        ledger = json.loads(derive(REPO)['ledger.json'])
        issues, parent_order = verify(fabric, native, ledger)
    except (OSError, ValueError, KeyError, Reject) as exc:
        parser.exit(2, f'Invalid material evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Material subset verification failed:\n' + '\n'.join(issues) + '\n')
    print(f"Bound keys and relative order match for {len(ledger['materials'])} materials, {len(ledger['prefixes'])} "
          f"prefixes, {len(ledger['items'])} items and the item_material component in all three phases.")
    print('Exact per-material and skin-contact tags and admitted parent membership match.')
    if parent_order:
        print('Parent order still differs within the admitted subset (not a parity pass for those tags):\n' +
              '\n'.join(parent_order))
