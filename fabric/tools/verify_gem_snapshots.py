#!/usr/bin/env python3
"""Verify K29's four-material gem slice using matching three-phase F08 captures."""

import argparse
from collections import Counter
from pathlib import Path

from diff_registry_snapshots import PHASES, PROBE_PACK, PROBE_TAG, read_snapshot


MATERIAL, PREFIX, ITEM = 'gtceu:material', 'gtceu:tag_prefix', 'minecraft:item'
MATERIALS = ('charcoal', 'coke', 'sugar', 'wax')  # Native registry order, not task-list order.
GRADES = {
    'gem': 'gems',
    'chipped_gem': 'chipped_gems',
    'flawed_gem': 'flawed_gems',
    'flawless_gem': 'flawless_gems',
    'exquisite_gem': 'exquisite_gems',
}
LOW_GRADES = {'chipped_gem', 'flawed_gem'}
ALIASES = {'charcoal': 'minecraft:charcoal', 'wax': 'minecraft:honeycomb'}


def gem_id(prefix, material):
    return f'gtceu:{prefix.removesuffix("gem")}{material}_gem'


def expected_items(low_quality):
    """Native material leaf tags, with None for pairs that must not generate a leaf."""
    generated_materials = {'gem': {'coke', 'sugar'}, 'flawless_gem': {'coke'}, 'exquisite_gem': {'coke'}}
    if low_quality:
        generated_materials.update({prefix: {'coke', 'sugar'} for prefix in LOW_GRADES})
    leaves = {}
    for prefix, family in GRADES.items():
        for material in MATERIALS:
            member = None
            if prefix == 'gem' and material in ALIASES:
                member = ALIASES[material]
            elif material in generated_materials.get(prefix, ()):
                member = gem_id(prefix, material)
            leaves[f'c:{family}/{material}'] = member
    return leaves


def registry(snapshot, key):
    return snapshot['registries'].get(key, {'entries': [], 'tags': {}})


def verify(fabric, native, low_quality):
    issues, parent_order = [], []
    leaves = expected_items(low_quality)
    generated = tuple(member for member in leaves.values() if member and member.startswith('gtceu:'))
    parents = {f'c:{family}': Counter(member for tag, member in leaves.items()
                                      if member and tag.startswith(f'c:{family}/')) for family in GRADES.values()}
    gem_ids = {gem_id(prefix, material) for prefix in GRADES for material in MATERIALS}
    forbidden = gem_ids - set(generated)
    # Vanilla sugar is the dust alias, not even an alternate gem member.
    focal_members = gem_ids | set(ALIASES.values()) | {'minecraft:sugar'}
    rows = {MATERIAL: tuple(f'gtceu:{m}' for m in MATERIALS), PREFIX: tuple(f'gtceu:{p}' for p in GRADES),
            ITEM: (*generated, *ALIASES.values())}

    for loader, run in (('Fabric', fabric), ('NeoForge', native)):
        for key, required in rows.items():
            required_ids = set(required)
            ordered_ids = set(generated) if key == ITEM else required_ids
            expected_order = generated if key == ITEM else required
            cold = {row['id']: row['raw_id'] for row in registry(run['cold'], key)['entries']
                    if row['id'] in required_ids}
            for phase in PHASES:
                label = f'{loader}/{phase}/{key}'
                view = registry(run[phase], key)
                entries = {row['id']: row for row in view['entries']}
                for entry_id in required:
                    row = entries.get(entry_id)
                    if row is None or not row['bound'] or row['raw_id'] < 0:
                        issues.append(f'{label}: missing valid bound {entry_id}')
                    elif entry_id in cold and row['raw_id'] != cold[entry_id]:
                        issues.append(f'{label}: {entry_id} raw ID changed since cold')
                actual_order = tuple(entry_id for entry_id in entries if entry_id in ordered_ids)
                if set(actual_order) == ordered_ids and actual_order != expected_order:
                    issues.append(f'{label}: scoped entry order {actual_order}; expected {expected_order}')

                if key != ITEM:
                    continue
                for entry_id in sorted(forbidden & entries.keys()):
                    issues.append(f'{label}: unexpected suppressed/replaced item {entry_id}')
                if loader == 'Fabric':
                    # Pre-K29 Fabric has no GTCEu *_gem items. Keep this lane at four
                    # materials without gating unrelated native forms (plates, dusts, etc.).
                    for entry_id in sorted(entries.keys() - gem_ids):
                        if entry_id.startswith('gtceu:') and entry_id.endswith('_gem'):
                            issues.append(f'{label}: out-of-scope generated gem {entry_id}')
                tags = view['tags']
                for tag, member in leaves.items():
                    expected = [member] if member else None
                    if tags.get(tag) != expected:
                        issues.append(f'{label}/{tag}: expected {expected!r}, got {tags.get(tag)!r}')
                for tag, members in tags.items():
                    parent, sep, _ = tag.partition('/')
                    if sep and parent in parents and tag not in leaves and focal_members.intersection(members):
                        issues.append(f'{label}/{tag}: K29 members leaked into another material gem tag')
                for tag, expected in parents.items():
                    actual = Counter(member for member in tags.get(tag, []) if member in focal_members)
                    if actual != expected:
                        issues.append(f'{label}/{tag}: expected scoped membership {dict(expected)}, got {dict(actual)}')

    # Don't require parent iteration parity: these parents differ in full contents and
    # their observed order is an independent datum for the broad comparator.
    for phase in PHASES:
        tag_views = [registry(run[phase], ITEM)['tags'] for run in (fabric, native)]
        for tag, expected in parents.items():
            left, right = [[member for member in tags.get(tag, []) if member in focal_members] for tags in tag_views]
            if Counter(left) == Counter(right) == expected and left != right:
                parent_order.append(f'{phase}/{ITEM}/{tag}')
    return issues, parent_order


def read_run(directory, loader, full=False):
    suffix = '-full.json' if full else '.json'
    run = {phase: read_snapshot(directory / (phase + suffix), loader, phase) for phase in PHASES}
    cold = run['cold']
    for phase, snapshot in run.items():
        if snapshot['run_id'] != cold['run_id'] or set(snapshot['loaded_mods']) != set(cold['loaded_mods']):
            raise ValueError(f'{loader}/{phase}: run ID or loaded mods changed since cold')
        packs = cold['enabled_packs'] + ([PROBE_PACK] if phase == 'reload' else [])
        if PROBE_PACK in cold['enabled_packs'] or snapshot['enabled_packs'] != packs:
            raise ValueError(f'{loader}/{phase}: wrong enabled pack transition for F08 probe')
        # A former named tag can remain bound in restored; require only actual cold/reload behavior.
        if phase != 'restored':
            probe = registry(snapshot, ITEM)['tags'].get(PROBE_TAG)
            if probe != (['minecraft:stick'] if phase == 'reload' else None):
                raise ValueError(f'{loader}/{phase}: wrong item reload probe members: {probe!r}')
    return run


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True, help='Fabric cold/reload/restored JSON directory')
    parser.add_argument('--native', type=Path, required=True, help='matching NeoForge capture directory')
    parser.add_argument('--native-full', action='store_true', help='read native PHASE-full.json instead of PHASE.json')
    parser.add_argument('--low-quality-gems', choices=('on', 'off'), required=True,
                        help='effective config on both loaders; archived native full capture is on')
    args = parser.parse_args()
    low_quality = args.low_quality_gems == 'on'
    try:
        fabric = read_run(args.fabric, 'fabric')
        native = read_run(args.native, 'neoforge', args.native_full)
        if fabric['cold']['run_id'] == native['cold']['run_id']:
            raise ValueError('Fabric and NeoForge run IDs must be distinct')
        issues, parent_order = verify(fabric, native, low_quality)
    except ValueError as exc:
        parser.exit(2, f'Invalid gem evidence: {exc}\n')
    if issues:
        parser.exit(1, 'Gem scope verification failed:\n' + '\n'.join(issues) + '\n')
    leaf_count = 10 if low_quality else 6
    print(f'Cold/reload/restored: four bound materials, five bound gem prefixes, {leaf_count - 2} generated items, '
          f'two bound vanilla aliases, {leaf_count} exact leaf tags, and exact scoped parent membership '
          f'(low-quality gems {args.low_quality_gems}).')
    if parent_order:
        print('Gem parent order differs within the verified subset (informational):\n' + '\n'.join(parent_order))


if __name__ == '__main__':
    main()
