#!/usr/bin/env python3
"""Verify the generated material storage-block slice in F08 live snapshots."""

import argparse
import re
from collections import Counter
from pathlib import Path

from diff_registry_snapshots import PHASES, read_snapshot


BLOCK, ITEM = 'minecraft:block', 'minecraft:item'
REGISTRIES = (BLOCK, ITEM)
PARENT = 'c:storage_blocks'
PICKAXE = 'minecraft:mineable/pickaxe'
WITNESSES = {
    'gtceu:bismuth_block': 'neoforge:needs_wood_tool',
    'gtceu:antimony_block': 'minecraft:needs_stone_tool',
    'gtceu:indium_block': 'minecraft:needs_stone_tool',
}
REPLACEMENTS = {'bone': 'minecraft:bone_block', 'glowstone': 'minecraft:glowstone'}
GENERATED = re.compile(r'gtceu:(?!raw_)([a-z0-9_]+)_block\Z')
TIER = re.compile(r'[^:]+:(?:needs|incorrect_for)_[a-z0-9_]+_tool\Z')
ORE_TAG_FAMILIES = {'c:ores', 'c:ores_in_ground', 'c:ore_bearing_ground', 'c:ore_rates', 'c:raw_materials'}


def registry(snapshot, key):
    view = snapshot['registries'].get(key, {'entries': [], 'tags': {}})
    return {row['id']: row for row in view['entries']}, view['tags']


def ore_tag(tag):
    return tag.split('/')[0] in ORE_TAG_FAMILIES or tag.startswith(PARENT + '/raw_')


def candidate_ids(fabric, native, baseline):
    # The receipt describes storage modifications and assets, not runtime admissions. Start
    # with both live parents, then use native storage membership to detect an untagged Fabric
    # registration. Union all phases/registries so a missing item or disappearing block can't
    # shrink the claimed scope.
    candidates = set(WITNESSES)
    for key in REGISTRIES:
        historical, old_tags = registry(baseline, key)
        prior_members = set(old_tags.get(PARENT, []))
        for phase in PHASES:
            entries, tags = registry(fabric[phase], key)
            _, native_tags = registry(native[phase], key)
            candidates.update(member for member in tags.get(PARENT, []) if member.startswith('gtceu:')
                              and member not in historical and member not in prior_members)
            candidates.update(member for member in native_tags.get(PARENT, [])
                              if GENERATED.fullmatch(member) and member in entries and member not in historical)
    return candidates


def verify(fabric, native, baseline):
    candidates = candidate_ids(fabric, native, baseline)
    issues, parent_order = [], []
    material_tags = {}
    for member in sorted(candidates):
        material = GENERATED.fullmatch(member)
        if material is None:
            issues.append(f'{PARENT}: unexpected generated storage ID {member}')
        else:
            material_tags[member] = f'{PARENT}/{material[1]}'
    scoped_members = candidates | set(REPLACEMENTS.values())
    fake_ids = {f'gtceu:{material}{suffix}' for material in REPLACEMENTS for suffix in ('', '_block')}

    for key in REGISTRIES:
        historical, old_tags = registry(baseline, key)
        for phase in PHASES:
            label = f'{phase}/{key}'
            per_loader = [(registry(run[phase], key), registry(run['cold'], key)[0]) for run in (fabric, native)]
            fabric_tags, native_tags = [view[1] for view, _ in per_loader]
            fabric_parent, native_parent = [[member for member in tags.get(PARENT, []) if member in scoped_members]
                                            for tags in (fabric_tags, native_tags)]
            # The Fabric family is a subset of the full native parent, not a claim of whole-parent parity.
            expected_parent = Counter({member: 1 for member in scoped_members})
            if Counter(fabric_parent) == Counter(native_parent) == expected_parent and fabric_parent != native_parent:
                parent_order.append(f'{label}/{PARENT}')

            for loader, ((entries, tags), cold) in zip(('Fabric', 'NeoForge'), per_loader, strict=True):
                here = f'{label}/{loader}'
                parent = Counter(tags.get(PARENT, []))
                for member in sorted(scoped_members):
                    if parent[member] != 1:
                        issues.append(f'{here}/{PARENT}: expected one {member}, got {parent[member]}')
                for member in sorted(candidates):
                    entry = entries.get(member)
                    if entry is None or not entry['bound'] or entry['raw_id'] < 0:
                        issues.append(f'{here}: missing valid bound {member}')
                    elif member in cold and entry['raw_id'] != cold[member]['raw_id']:
                        issues.append(f'{here}: {member} raw ID changed since cold')
                for member, tag in material_tags.items():
                    if tags.get(tag) != [member]:
                        issues.append(f'{here}/{tag}: expected exact singleton {member}')

                fabricated = fake_ids & entries.keys()
                for tag, members in tags.items():
                    if tag == PARENT or tag.startswith(PARENT + '/'):
                        fabricated.update(fake_ids.intersection(members))
                if fabricated:
                    issues.append(f'{here}: fabricated storage replacement IDs: {", ".join(sorted(fabricated))}')

                if loader == 'Fabric':
                    # Detect ore-family registrations even if their tag did not bind. Raw ore
                    # items need the native tag data to distinguish them from unrelated raw_* IDs.
                    native_ores = {member for tag, members in native_tags.items() if ore_tag(tag) for member in members}
                    ores = {member for member in entries.keys() - historical.keys()
                            if member.startswith('gtceu:') and (member.endswith('_ore') or member in native_ores
                                                               or re.fullmatch(r'gtceu:raw_.+_block', member))}
                    for tag, members in tags.items():
                        if ore_tag(tag):
                            ores.update(member for member in set(members) - set(old_tags.get(tag, []))
                                        if member.startswith('gtceu:'))
                    if ores:
                        issues.append(f'{here}: out-of-scope ore family members: {", ".join(sorted(ores))}')

            for material, member in REPLACEMENTS.items():
                alias = f'{PARENT}/{material}'
                if alias in fabric_tags or alias in native_tags:
                    if fabric_tags.get(alias) != [member] or native_tags.get(alias) != [member]:
                        issues.append(f'{label}/{alias}: if observed, both loaders must show exact singleton {member}')

            if key == BLOCK:
                observed_tiers = {tag for tag in fabric_tags.keys() | native_tags.keys() if TIER.fullmatch(tag)}
                for tag in sorted({PICKAXE, *WITNESSES.values()} | observed_tiers):
                    left, right = [Counter(tags.get(tag, [])) for tags in (fabric_tags, native_tags)]
                    for member in sorted(candidates):
                        expected = 1 if tag == PICKAXE or WITNESSES.get(member) == tag else right[member]
                        if right[member] > 1 or left[member] != expected or right[member] != expected:
                            issues.append(f'{label}/{tag}: {member}: Fabric={left[member]}, '
                                          f'NeoForge={right[member]}, expected={expected}')
    return candidates, issues, parent_order


def read_run(directory, loader):
    run = {phase: read_snapshot(directory / f'{phase}.json', loader, phase) for phase in PHASES}
    if len({snapshot['run_id'] for snapshot in run.values()}) != 1:
        raise ValueError(f'{loader}: cold/reload/restored phases came from different JVMs')
    return run


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True, help='three-phase Fabric capture directory')
    parser.add_argument('--native', type=Path, required=True, help='three-phase symmetric NeoForge capture directory')
    parser.add_argument('--baseline', type=Path, required=True, help='pre-storage Fabric capture directory (cold.json)')
    args = parser.parse_args()
    try:
        fabric = read_run(args.fabric, 'fabric')
        native = read_run(args.native, 'neoforge')
        baseline = read_snapshot(args.baseline / 'cold.json', 'fabric', 'cold')
        if len({fabric['cold']['run_id'], native['cold']['run_id'], baseline['run_id']}) != 3:
            raise ValueError('Fabric, NeoForge and historical Fabric captures must have distinct run IDs')
        for key in REGISTRIES:
            entries, tags = registry(baseline, key)
            if key not in baseline['registries'] or not entries:
                raise ValueError(f'historical Fabric baseline lacks {key} entries')
            if set(WITNESSES) & (entries.keys() | set(tags.get(PARENT, []))):
                raise ValueError(f'historical Fabric baseline already contains storage witnesses in {key}')
        candidates, issues, parent_order = verify(fabric, native, baseline)
    except ValueError as exc:
        parser.exit(2, f'Invalid storage block evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Storage block verification failed:\n' + '\n'.join(issues) + '\n')
    print(f'{len(candidates)} generated GTCEu block/item IDs are bound and match exact C per-material tags, '
          'native parent membership and mining tags in cold, reload and restored.')
    print('Vanilla Bone and Glowstone replacements match in both C storage parents (and aliases if observed).')
    if parent_order:
        print('C storage parent order differs within the verified subset (informational):\n' + '\n'.join(parent_order))


if __name__ == '__main__':
    main()
