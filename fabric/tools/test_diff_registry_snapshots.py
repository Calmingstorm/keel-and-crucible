import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

from diff_registry_snapshots import PROBE_PACK, PROBE_REGISTRY, PROBE_TAG, compare, diff_registries, read_snapshot
from verify_registry_snapshot_scope import (ARMOR_REGISTRY, BOUND_VANILLA, DEFERRED_ARMOR, REGISTRIES, STATIC_ARMOR,
                                            TAGS, verify, verify_bound_entries)


def view(entries=(), tags=None):
    return {'entries': [{'id': f'gtceu:{name}', 'raw_id': raw_id, 'bound': bound} for name, raw_id, bound in entries],
            'tags': tags or {}}


def run(loader):
    loader_mod = 'fabricloader' if loader == 'fabric' else 'neoforge'
    result = {}
    for phase, reload_count in (('cold', 0), ('reload', 1), ('restored', 2)):
        packs, tags = ['vanilla'], {}
        if phase == 'reload':
            packs.append(PROBE_PACK)
            tags[PROBE_TAG] = ['minecraft:stick']
        result[phase] = {'schema': 1, 'loader': loader, 'phase': phase, 'reload_count': reload_count,
                         'run_id': loader, 'enabled_packs': packs, 'loaded_mods': ['minecraft', loader_mod, 'gtceu'],
                         'registries': {PROBE_REGISTRY: view([('test', 5, True)], tags)}}
    return result


class RegistryDiffTest(unittest.TestCase):
    def test_preserves_order_presence_multiplicity_and_unbound_entries(self):
        left = {'gtceu:empty': view(), PROBE_REGISTRY: view(
            [('a', 1, True), ('b', 2, True), ('c', 3, True)],
            {'gtceu:t': ['gtceu:a', 'gtceu:b', 'gtceu:a'], 'c:empty': []})}
        right = {PROBE_REGISTRY: view([('b', 1, False), ('a', 2, True), ('d', 3, True)],
                                      {'gtceu:t': ['gtceu:b', 'gtceu:a']})}
        findings = diff_registries(left, right)
        self.assertCountEqual([f['kind'] for f in findings], [
            'registry_presence', 'entry_presence', 'entry_presence', 'entry_order',
            'raw_id', 'raw_id', 'bound', 'tag_members', 'tag_presence',
        ])
        empty = next(f for f in findings if f.get('key') == 'c:empty')
        self.assertEqual(empty['left'], [])
        self.assertIsNone(empty['right'])

    def test_same_phase_parity_with_an_actual_transition(self):
        report = compare(run('fabric'), run('neoforge'))
        self.assertTrue(report['parity'])
        self.assertTrue(report['runs']['fabric']['transitions']['cold -> reload'])

    def test_cold_and_reload_must_be_the_same_jvm(self):
        fabric = run('fabric')
        fabric['reload']['run_id'] = 'other'
        with self.assertRaisesRegex(ValueError, 'different JVMs'):
            compare(fabric, run('neoforge'))

    def test_matching_bad_runs_do_not_pass(self):
        fabric, native = run('fabric'), run('neoforge')
        for snapshots in (fabric, native):
            for snapshot in snapshots.values():
                snapshot['loaded_mods'].append('create')
                snapshot['registries'][PROBE_REGISTRY]['entries'][0]['bound'] = False
            snapshots['reload']['registries'][PROBE_REGISTRY]['tags'][PROBE_TAG] = []
        report = compare(fabric, native, require_cleanroom=True)
        self.assertFalse(report['parity'])
        self.assertIn('optional_mods_loaded', {f['kind'] for f in report['runs']['fabric']['findings']})
        self.assertIn('reload_probe_members', {f['kind'] for f in report['runs']['fabric']['findings']})
        self.assertIn('cleanroom_probe_members', {f['kind'] for f in report['runs']['fabric']['findings']})
        self.assertIn('unbound_holder', {f['kind'] for f in report['runs']['fabric']['findings']})

    def test_scoped_parity_validates_exact_ported_rows_without_masking_broad_gaps(self):
        fabric, native = run('fabric'), run('neoforge')
        for snapshots in (fabric, native):
            for phase, snapshot in snapshots.items():
                for registry in REGISTRIES:
                    snapshot['registries'][registry] = view([('ported', 5, True)])
                armor_ids = sorted(STATIC_ARMOR) + (sorted(DEFERRED_ARMOR) if snapshot['loader'] == 'neoforge' else [])
                snapshot['registries'][ARMOR_REGISTRY] = view([(name.split(':')[1], i, True)
                                                              for i, name in enumerate(armor_ids)])
                for (registry, tag), members in TAGS.items():
                    if members is None:
                        members = ['minecraft:stone'] if phase == 'reload' else []
                    snapshot['registries'].setdefault(registry, view())['tags'][tag] = members
        native['cold']['registries']['gtceu:not_ported'] = view([('missing', 0, True)])
        self.assertEqual(verify(fabric, native), [])
        self.assertFalse(compare(fabric, native)['parity'])
        native['cold']['registries'][ARMOR_REGISTRY]['entries'].append({'id': 'gtceu:another_gap', 'raw_id': 99, 'bound': True})
        self.assertTrue(any('unexpected armor keys' in finding for finding in verify(fabric, native)))
        native['cold']['registries'][ARMOR_REGISTRY]['entries'].pop()
        fabric['cold']['registries'][ARMOR_REGISTRY]['entries'][0]['bound'] = False
        self.assertTrue(any('unbound_holder' in finding for finding in verify(fabric, native)))
        fabric['cold']['registries'][ARMOR_REGISTRY]['entries'][0]['bound'] = True
        native['cold']['registries']['gtceu:element']['entries'].append({'id': 'gtceu:extra', 'raw_id': 6, 'bound': True})
        self.assertTrue(any('entry_presence' in finding for finding in verify(fabric, native)))
        for snapshots in (fabric, native):
            del snapshots['reload']['registries']['gtceu:element']
        self.assertTrue(any('missing or empty gtceu:element' in finding for finding in verify(fabric, native)))

    def test_scoped_bound_holder_file_requires_all_five_witnesses(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / 'cold-bound-entries.tsv'
            path.write_text('registry\tid\n' + '\n'.join(sorted(BOUND_VANILLA)), encoding='utf-8')
            self.assertEqual(verify_bound_entries(path), [])
            path.write_text('registry\tid\n', encoding='utf-8')
            self.assertEqual(len(verify_bound_entries(path)), 5)

    def test_parser_rejects_duplicate_object_keys_and_bool_raw_id(self):
        with tempfile.TemporaryDirectory() as temp:
            path = Path(temp) / 'cold.json'
            path.write_text('{"schema":1,"schema":1}', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'duplicate JSON key'):
                read_snapshot(path, 'fabric', 'cold')
            snapshot = run('fabric')['cold']
            snapshot['registries'][PROBE_REGISTRY]['entries'][0]['raw_id'] = True
            path.write_text(json.dumps(snapshot), encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'invalid entry'):
                read_snapshot(path, 'fabric', 'cold')

    def test_cli_return_codes_and_no_overwrite(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            for loader in ('fabric', 'neoforge'):
                directory = root / loader
                directory.mkdir()
                for phase, snapshot in run(loader).items():
                    if loader == 'fabric' and phase == 'cold':
                        snapshot['registries']['gtceu:extra'] = view()
                    (directory / f'{phase}.json').write_text(json.dumps(snapshot), encoding='utf-8')
            report = root / 'report.json'
            command = [sys.executable, str(Path(__file__).with_name('diff_registry_snapshots.py')),
                       '--fabric', str(root / 'fabric'), '--native', str(root / 'neoforge'), '--out', str(report)]
            result = subprocess.run(command, capture_output=True, text=True)
            self.assertEqual(result.returncode, 1, result.stderr)
            self.assertFalse(json.loads(report.read_text(encoding='utf-8'))['parity'])
            result = subprocess.run(command, capture_output=True, text=True)
            self.assertEqual(result.returncode, 2, result.stderr)
