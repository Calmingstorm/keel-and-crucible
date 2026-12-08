#!/usr/bin/env python3
"""Verify exact live parity only for the explicitly ported F08 registries and tags."""

import argparse
from pathlib import Path

from diff_registry_snapshots import OPTIONAL_MODS, PHASES, diff_registries, read_snapshot, tag_members, validate_run

REGISTRIES = {
    'gtceu:element', 'gtceu:material_icon_set', 'minecraft:armor_material',
    'minecraft:float_provider_type', 'minecraft:int_provider_type',
    'minecraft:loot_condition_type', 'minecraft:particle_type',
}
ARMOR_REGISTRY = 'minecraft:armor_material'
STATIC_ARMOR = {'gtceu:' + name for name in (
    'goggles', 'jetpack', 'bad_ppe_equipment', 'good_ppe_equipment', 'hydraulic', 'nano_muscle', 'quark_tech',
)}
# These use the unported material registration pipeline, not GTArmorMaterials.
DEFERRED_ARMOR = {'gtceu:titanium', 'gtceu:bronze', 'gtceu:steel'}
TAGS = {
    ('minecraft:block', 'gtceu:charcoal_pile_igniter_walls'): None,  # Require presence, then compare live ordered members.
    ('minecraft:block', 'gtceu:cleanroom_floors'): None,  # validate_run checks exact per-phase members.
    ('minecraft:entity_type', 'c:iron_golems'): ['minecraft:iron_golem'],
    ('minecraft:entity_type', 'c:spiders'): ['minecraft:spider', 'minecraft:cave_spider'],
    ('minecraft:fluid', 'c:potion'): ['gtceu:flowing_potion', 'gtceu:potion'],
}
BOUND_VANILLA = {
    'minecraft:block\tminecraft:dirt_path', 'minecraft:block\tminecraft:stone', 'minecraft:entity_type\tminecraft:cave_spider',
    'minecraft:entity_type\tminecraft:iron_golem', 'minecraft:entity_type\tminecraft:spider',
}


def verify(fabric, native):
    findings = []
    if fabric['cold']['run_id'] == native['cold']['run_id']:
        raise ValueError('Fabric and NeoForge run_id must be distinct')
    for loader, snapshots in (('fabric', fabric), ('neoforge', native)):
        # Keep checks for run identity, optional mods and probe execution, but evaluate
        # entry validity only for the explicit scoped registries below.
        envelope = {phase: {**snap, 'registries': {
            reg: {**view, 'entries': view['entries'] if reg in REGISTRIES else []}
            for reg, view in snap['registries'].items()
        }} for phase, snap in snapshots.items()}
        findings.extend(f'{loader}: {finding}' for finding in validate_run(envelope, OPTIONAL_MODS, True, True))
    for phase in PHASES:
        left, right = fabric[phase], native[phase]
        for snapshot in (left, right):
            for registry in sorted(REGISTRIES):
                if not snapshot['registries'].get(registry, {}).get('entries'):
                    findings.append(f'{snapshot["loader"]}/{phase}: missing or empty {registry}')
            armor_ids = {entry['id'] for entry in snapshot['registries'].get(ARMOR_REGISTRY, {}).get('entries', [])}
            expected_armor = STATIC_ARMOR | (DEFERRED_ARMOR if snapshot['loader'] == 'neoforge' else set())
            if armor_ids != expected_armor:
                findings.append(f'{snapshot["loader"]}/{phase}: unexpected armor keys: '
                                f'missing={sorted(expected_armor - armor_ids)}, extra={sorted(armor_ids - expected_armor)}')
            for (registry, tag), expected in TAGS.items():
                actual = tag_members(snapshot, registry, tag)
                if actual is None:
                    findings.append(f'{snapshot["loader"]}/{phase}: missing {registry}/{tag}')
                elif expected is not None and actual != expected:
                    findings.append(f'{snapshot["loader"]}/{phase}: {registry}/{tag} does not match {expected}')

        # Compare every observed entry in the seven registries, not their intersection.
        # Compare only the scoped named tags, not other tags or entries in their registries.
        scope = []
        for snap in (left, right):
            scope.append({
                registry: {'entries': view['entries'] if registry in REGISTRIES else [],
                           'tags': {tag: members for tag, members in view['tags'].items() if (registry, tag) in TAGS}}
                for registry, view in snap['registries'].items()
                if registry in REGISTRIES or any(registry == tag_registry for tag_registry, _ in TAGS)
            })
        findings.extend(f'{phase}: {finding}' for finding in diff_registries(*scope)
                        if not (finding['kind'] == 'entry_presence' and finding['registry'] == ARMOR_REGISTRY and
                                finding['key'] in DEFERRED_ARMOR and finding['left'] is None))
    return findings


def verify_bound_entries(path):
    lines = path.read_text(encoding='utf-8').splitlines()
    if not lines or lines[0] != 'registry\tid':
        raise ValueError(f'{path}: missing registry<TAB>id header')
    return [f'{path}: missing bound holder {row!r}' for row in sorted(BOUND_VANILLA.difference(lines[1:]))]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True)
    parser.add_argument('--native', type=Path, required=True)
    args = parser.parse_args()
    try:
        fabric = {phase: read_snapshot(args.fabric / f'{phase}.json', 'fabric', phase) for phase in PHASES}
        native = {phase: read_snapshot(args.native / f'{phase}.json', 'neoforge', phase) for phase in PHASES}
        findings = verify(fabric, native)
        for phase in PHASES:
            findings.extend(verify_bound_entries(args.fabric / f'{phase}-bound-entries.tsv'))
    except (OSError, ValueError) as exc:
        parser.exit(2, f'Invalid scoped evidence: {exc}\n')
    if findings:
        parser.exit(1, 'F08 scoped parity failed:\n' + '\n'.join(findings) + '\n')
    print('F08 scoped parity: six complete registries, seven static armor entries, five tags, '
          'and Fabric bound-holder witnesses across all three phases')
    print('Deferred native-only armor keys (still discrepancies in the broad diff): ' + ', '.join(sorted(DEFERRED_ARMOR)))
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
