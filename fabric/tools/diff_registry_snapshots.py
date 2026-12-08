#!/usr/bin/env python3
"""Compare F08 live registry evidence. Exit 0 for parity, 1 for findings, 2 for invalid input."""

import argparse
import json
import re
from collections import Counter
from pathlib import Path

PHASES = {'cold': 0, 'reload': 1, 'restored': 2}
RESOURCE_ID = re.compile(r'[a-z0-9_.-]+:[a-z0-9_./-]+\Z')
MOD_ID = re.compile(r'[a-z][a-z0-9_-]*\Z')
PROBE_PACK = 'file/kc-f08-reload-probe'
PROBE_REGISTRY = 'minecraft:item'
PROBE_TAG = 'gtceu:f08_reload_probe'
CLEANROOM_REGISTRY = 'minecraft:block'
CLEANROOM_TAG = 'gtceu:cleanroom_floors'

# GTValues integration IDs, optional dependencies in neoforge.mods.toml,
# and optional tag targets / ecosystem mods used by this phase.
OPTIONAL_MODS = frozenset('''
    ae2 ae2wtlib argonauts computercraft create curios elevatorid embeddium emi enderio
    flywheel ftbchunks ftbquests ftbteams gamestages heracles iris jade jei journeymap
    kubejs mekanism modernfix modmenu oculus optifine pneumaticcraft rearth alchemistry
    rftoolsutility roughlyenoughitems sable sodium tinted travelanchors trenzalore xaerominimap xaeroworldmap
'''.split())


def unique_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f'duplicate JSON key: {key}')
        result[key] = value
    return result


def require(condition, message):
    if not condition:
        raise ValueError(message)


def valid_id(value):
    return isinstance(value, str) and RESOURCE_ID.fullmatch(value) is not None


def strings(value, description, *, pattern=None, unique=False):
    require(isinstance(value, list), f'{description}: expected a list')
    require(all(isinstance(i, str) and i and (pattern is None or pattern.fullmatch(i)) for i in value),
            f'{description}: invalid list member')
    if unique:
        require(len(set(value)) == len(value), f'{description}: duplicate list member')


def read_snapshot(path, loader, phase):
    try:
        with path.open(encoding='utf-8') as stream:
            snapshot = json.load(stream, object_pairs_hook=unique_object)
        require(isinstance(snapshot, dict), 'snapshot must be an object')
        require(type(snapshot.get('schema')) is int and snapshot['schema'] == 1, 'expected schema 1')
        require(snapshot.get('loader') == loader, f'expected {loader} loader')
        require(snapshot.get('phase') == phase and type(snapshot.get('reload_count')) is int and
                snapshot['reload_count'] == PHASES[phase], f'expected {phase} with reload_count={PHASES[phase]}')
        require(type(snapshot.get('run_id')) is str and bool(snapshot['run_id'].strip()), 'missing run_id')
        strings(snapshot.get('loaded_mods'), 'loaded_mods', pattern=MOD_ID, unique=True)
        require({'minecraft', loader if loader == 'neoforge' else 'fabricloader', 'gtceu'} <=
                set(snapshot['loaded_mods']), 'runtime mod list missing Minecraft, loader or gtceu')
        strings(snapshot.get('enabled_packs'), 'enabled_packs', unique=True)
        require('vanilla' in snapshot['enabled_packs'], 'enabled packs missing vanilla')
        if 'enabled_features' in snapshot:
            strings(snapshot['enabled_features'], 'enabled_features', pattern=RESOURCE_ID, unique=True)
        registries = snapshot.get('registries')
        require(isinstance(registries, dict), 'registries must be an object')
        for registry, view in registries.items():
            require(valid_id(registry) and isinstance(view, dict), f'invalid registry: {registry}')
            entries = view.get('entries')
            require(isinstance(entries, list), f'{registry}: entries must be a list')
            seen = set()
            for entry in entries:
                require(isinstance(entry, dict) and valid_id(entry.get('id')) and type(entry.get('raw_id')) is int and
                        type(entry.get('bound')) is bool, f'{registry}: invalid entry: {entry!r}')
                require(entry['id'] not in seen, f'{registry}: duplicate entry {entry["id"]}')
                seen.add(entry['id'])
            tags = view.get('tags')
            require(isinstance(tags, dict), f'{registry}: tags must be an object')
            for tag, members in tags.items():
                require(valid_id(tag), f'{registry}: invalid tag {tag}')
                strings(members, f'{registry}/{tag}', pattern=RESOURCE_ID)
    except (OSError, ValueError, RecursionError) as exc:
        raise ValueError(f'{path}: {exc}') from exc
    return snapshot


def first_mismatch(left, right):
    return next((i for i, (a, b) in enumerate(zip(left, right)) if a != b), min(len(left), len(right)))


def difference(kind, registry=None, key=None, left=None, right=None, **extra):
    finding = {'kind': kind}
    if registry is not None:
        finding['registry'] = registry
    if key is not None:
        finding['key'] = key
    return {**finding, 'left': left, 'right': right, **extra}


def diff_registries(left, right):
    findings = []
    for registry in sorted(left.keys() | right.keys()):
        a, b = left.get(registry), right.get(registry)
        if a is None or b is None:
            findings.append(difference('registry_presence', registry, left=a is not None, right=b is not None))
        a = {'entries': [], 'tags': {}} if a is None else a
        b = {'entries': [], 'tags': {}} if b is None else b

        ar, br = ({entry['id']: entry for entry in view['entries']} for view in (a, b))
        for key in sorted(ar.keys() | br.keys()):
            if key not in ar or key not in br:
                findings.append(difference('entry_presence', registry, key, ar.get(key), br.get(key)))
            else:
                for field in ('raw_id', 'bound'):
                    if ar[key][field] != br[key][field]:
                        findings.append(difference(field, registry, key, ar[key][field], br[key][field]))
        ao, bo = ([entry for entry in items if entry in shared] for items, shared in ((ar, br), (br, ar)))
        if ao != bo:
            findings.append(difference('entry_order', registry, left=ao, right=bo,
                                       first_mismatch=first_mismatch(ao, bo)))

        at, bt = a['tags'], b['tags']
        for key in sorted(at.keys() | bt.keys()):
            if key not in at or key not in bt:
                findings.append(difference('tag_presence', registry, key, at.get(key), bt.get(key)))
            elif at[key] != bt[key]:
                # Keep actual order and duplicate membership, as well as presence/absence.
                findings.append(difference('tag_members', registry, key, at[key], bt[key],
                                           first_mismatch=first_mismatch(at[key], bt[key])))
    return findings


def tag_members(snapshot, registry, key):
    return snapshot['registries'].get(registry, {}).get('tags', {}).get(key)


def validate_run(snapshots, optional_mods, require_probe, require_cleanroom):
    cold = snapshots['cold']
    if any(snapshot['run_id'] != cold['run_id'] for snapshot in snapshots.values()):
        raise ValueError(f'{cold["loader"]}: cold/reload phases came from different JVMs')
    if any(set(snapshot['loaded_mods']) != set(cold['loaded_mods']) for snapshot in snapshots.values()):
        raise ValueError(f'{cold["loader"]}: loaded mod set changed across a same-JVM reload')

    findings = []
    optional_loaded = sorted(optional_mods.intersection(cold['loaded_mods']))
    if optional_loaded:
        findings.append(difference('optional_mods_loaded', left=[], right=optional_loaded))

    for phase, snapshot in snapshots.items():
        for registry, view in snapshot['registries'].items():
            raw_ids = set()
            for entry in view['entries']:
                if not entry['bound']:
                    findings.append(difference('unbound_holder', registry, entry['id'], True, False, phase=phase))
                if entry['raw_id'] < 0 or entry['raw_id'] in raw_ids:
                    findings.append(difference('invalid_raw_id', registry, entry['id'], right=entry['raw_id'], phase=phase))
                raw_ids.add(entry['raw_id'])

        if require_probe:
            # Vanilla MappedRegistry may retain a named set after the pack is removed.
            # Never rewrite absent or retained sets to equal one another in the actual diff.
            expected_members = {'cold': None, 'reload': ['minecraft:stick'], 'restored': None}[phase]
            actual_members = tag_members(snapshot, PROBE_REGISTRY, PROBE_TAG)
            if phase != 'restored' and actual_members != expected_members:
                findings.append(difference('reload_probe_members', PROBE_REGISTRY, PROBE_TAG,
                                           expected_members, actual_members, phase=phase))
            expected_packs = list(cold['enabled_packs']) + ([PROBE_PACK] if phase == 'reload' else [])
            if (PROBE_PACK in snapshot['enabled_packs']) != (phase == 'reload') or snapshot['enabled_packs'] != expected_packs:
                findings.append(difference('reload_probe_enabled_packs', left=expected_packs,
                                           right=snapshot['enabled_packs'], phase=phase))
        if require_cleanroom:
            expected = ['minecraft:stone'] if phase == 'reload' else []
            actual = tag_members(snapshot, CLEANROOM_REGISTRY, CLEANROOM_TAG)
            if actual != expected:
                findings.append(difference('cleanroom_probe_members', CLEANROOM_REGISTRY, CLEANROOM_TAG,
                                           expected, actual, phase=phase))
    return findings


def compare(fabric, native, optional_mods=OPTIONAL_MODS, require_probe=True, require_cleanroom=False):
    if fabric['cold']['run_id'] == native['cold']['run_id']:
        raise ValueError('Fabric and NeoForge run_id must be distinct')
    phases = ['cold', 'reload']
    if 'restored' in fabric and 'restored' in native:
        phases.append('restored')
    comparisons = {}
    for phase in phases:
        comparisons[f'fabric/{phase} vs neoforge/{phase}'] = diff_registries(
            fabric[phase]['registries'], native[phase]['registries'])

    observations = {}
    for loader, snapshots in (('fabric', fabric), ('neoforge', native)):
        observations[loader] = {
            'metadata': {
                phase: {key: snapshot[key] for key in ('run_id', 'reload_count', 'loaded_mods', 'enabled_packs',
                                                        'enabled_features') if key in snapshot}
                for phase, snapshot in snapshots.items()
            },
            'findings': validate_run(snapshots, optional_mods, require_probe, require_cleanroom),
            'transitions': {
                f'{left} -> {right}': diff_registries(snapshots[left]['registries'], snapshots[right]['registries'])
                for left, right in zip(snapshots, list(snapshots)[1:])
            },
        }
    parity = not any(comparisons.values()) and not any(view['findings'] for view in observations.values())
    counts = {pair: dict(sorted(Counter(finding['kind'] for finding in findings).items()))
              for pair, findings in comparisons.items()}
    return {'parity': parity, 'counts': counts, 'comparisons': comparisons, 'runs': observations}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--fabric', type=Path, required=True, help='directory containing Fabric cold.json and reload.json')
    parser.add_argument('--native', type=Path, required=True, help='directory containing NeoForge cold.json and reload.json')
    parser.add_argument('--require-restored', action='store_true', help='require restored.json in both directories')
    parser.add_argument('--require-cleanroom', action='store_true', help='assert the optional cleanroom reference binds stone only during reload')
    parser.add_argument('--no-reload-probe', action='store_true', help='diagnostic only: allow capture without the shared probe datapack')
    parser.add_argument('--optional-mod', action='append', default=[], help='assert another integration mod ID is absent (repeatable)')
    parser.add_argument('--out', type=Path, help='write complete JSON report to a new file rather than stdout')
    args = parser.parse_args()
    try:
        snapshots = []
        require(all(MOD_ID.fullmatch(mod) for mod in args.optional_mod), 'invalid --optional-mod ID')
        for loader, directory in (('fabric', args.fabric), ('neoforge', args.native)):
            snapshots.append({
                phase: read_snapshot(directory / f'{phase}.json', loader, phase)
                for phase in PHASES
                if phase != 'restored' or args.require_restored or (directory / 'restored.json').exists()
            })
        report = compare(*snapshots, optional_mods=OPTIONAL_MODS | set(args.optional_mod),
                         require_probe=not args.no_reload_probe, require_cleanroom=args.require_cleanroom)
        text = json.dumps(report, indent=2) + '\n'
        if args.out:
            with args.out.open('x', encoding='utf-8') as stream:
                stream.write(text)
            print(f'{"Parity holds" if report["parity"] else "Registry/tag discrepancies"}: {args.out}')
        else:
            print(text, end='')
    except (ValueError, OSError) as exc:
        parser.exit(2, f'Invalid snapshot evidence: {exc}\n')
    return 0 if report['parity'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
