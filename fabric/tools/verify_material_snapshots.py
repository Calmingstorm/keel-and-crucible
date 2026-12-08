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
    fluid_materials = ledger['fluid_materials']
    fluid_ids = [key for source in fluid_materials for key in (source, source.replace(':', ':flowing_', 1))]
    buckets = [source + '_bucket' for source in fluid_materials]
    blocks = [spec['id'] for spec in ledger['fluid_specs'] if spec['block']]
    gases = [spec['id'] for spec in ledger['fluid_specs'] if spec['phase'] == 'gas']
    liquids = [spec['id'] for spec in ledger['fluid_specs'] if spec['phase'] == 'liquid']
    scopes = {'gtceu:material': ledger['materials'], 'gtceu:tag_prefix': ledger['prefixes'],
              'minecraft:data_component_type': ['gtceu:item_material'], 'minecraft:fluid': fluid_ids,
              'minecraft:block': blocks}
    skin = 'gtceu:skin_contact_trigger'
    for phase in PHASES:
        fabric_view, native_view = [run[phase]['registries'] for run in (fabric, native)]
        # Each item family has its own order. Do not require the same relative placement of independent families.
        for registry, keys in [*scopes.items(), ('minecraft:item', ledger['items']), ('minecraft:item', buckets)]:
            key_set = set(keys)
            for loader, view in (('Fabric', fabric_view), ('NeoForge', native_view)):
                rows = [row for row in view.get(registry, {}).get('entries', []) if row['id'] in key_set]
                if [row['id'] for row in rows] != keys or not all(row['bound'] for row in rows):
                    issues.append(f'{phase}/{registry}: {loader} has missing/unbound entries or wrong relative order')
        fluid_tags = [view.get('minecraft:fluid', {}).get('tags', {}) for view in (fabric_view, native_view)]
        for source in fluid_materials:
            tag = 'c:' + source.split(':')[1]
            if any(tags.get(tag) != [source] for tags in fluid_tags):
                issues.append(f'{phase}/minecraft:fluid/{tag}: expected exact singleton {source}')
        for tag, expected in (('c:liquid', liquids), ('c:molten', liquids), ('c:gaseous', gases)):
            if any([key for key in tags.get(tag, []) if key in fluid_ids] != expected for tags in fluid_tags):
                issues.append(f'{phase}/minecraft:fluid/{tag}: wrong admitted members or order')
        for loader, view in (('Fabric', fabric_view), ('NeoForge', native_view)):
            block_entries = {row['id'] for row in view.get('minecraft:block', {}).get('entries', [])}
            if block_entries.intersection(fluid_materials) != set(blocks):
                issues.append(f'{phase}/minecraft:block: {loader} has an unexpected fluid block')
        for tag in ('minecraft:replaceable', 'minecraft:enchantment_power_transmitter'):
            left, right = [[key for key in view.get('minecraft:block', {}).get('tags', {}).get(tag, [])
                            if key in fluid_materials] for view in (fabric_view, native_view)]
            if left != right or set(left) != set(ledger['fluid_replaceable_blocks']):
                issues.append(f'{phase}/minecraft:block/{tag}: wrong admitted members or order')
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
    print(f"{len(ledger['fluid_specs'])} material-fluid pairs and buckets, "
          f"{sum(spec['block'] for spec in ledger['fluid_specs'])} fluid blocks, "
          'exact per-fluid tags and ordered admitted group tags match.')
    if parent_order:
        print('Parent order still differs within the admitted subset (not a parity pass for those tags):\n' +
              '\n'.join(parent_order))
