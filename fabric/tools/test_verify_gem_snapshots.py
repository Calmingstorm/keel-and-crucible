import copy
import json
import tempfile
import unittest
from pathlib import Path

from verify_gem_snapshots import ITEM, MATERIAL, PHASES, PREFIX, PROBE_PACK, PROBE_TAG, read_run, verify


def capture(low_quality):
    # Literal fixture independent of the verifier's expectation builder.
    groups = {
        'gems': {'coke': 'gtceu:coke_gem', 'sugar': 'gtceu:sugar_gem',
                 'charcoal': 'minecraft:charcoal', 'wax': 'minecraft:honeycomb'},
        'flawless_gems': {'coke': 'gtceu:flawless_coke_gem'},
        'exquisite_gems': {'coke': 'gtceu:exquisite_coke_gem'},
    }
    if low_quality:
        groups = {'gems': groups.pop('gems'),
                  'chipped_gems': {'coke': 'gtceu:chipped_coke_gem', 'sugar': 'gtceu:chipped_sugar_gem'},
                  'flawed_gems': {'coke': 'gtceu:flawed_coke_gem', 'sugar': 'gtceu:flawed_sugar_gem'},
                  **groups}
    tags, items = {}, ['minecraft:charcoal', 'minecraft:honeycomb', 'minecraft:sugar']
    for family, leaves in groups.items():
        tags[f'c:{family}'] = list(leaves.values())
        for material, item in leaves.items():
            tags[f'c:{family}/{material}'] = [item]
            if item.startswith('gtceu:'):
                items.append(item)

    def reg(ids, tags=None):
        return {'entries': [{'id': entry, 'raw_id': i, 'bound': True} for i, entry in enumerate(ids)],
                'tags': tags or {}}

    registries = {
        MATERIAL: reg(['gtceu:charcoal', 'gtceu:coke', 'gtceu:sugar', 'gtceu:wax']),
        PREFIX: reg(['gtceu:gem', 'gtceu:chipped_gem', 'gtceu:flawed_gem', 'gtceu:flawless_gem', 'gtceu:exquisite_gem']),
        ITEM: reg(items, tags),
    }
    return {phase: {'registries': copy.deepcopy(registries)} for phase in PHASES}


class GemSnapshotTest(unittest.TestCase):
    def test_matching_profiles_and_profile_mismatch(self):
        for on in (False, True):
            with self.subTest(on=on):
                fabric, native = capture(on), capture(on)
                self.assertEqual(verify(fabric, native, on), ([], []))
                self.assertTrue(verify(fabric, native, not on)[0])

    def test_native_parent_order_and_unrelated_rows_do_not_gate(self):
        fabric, native = capture(True), capture(True)
        for snapshot in native.values():
            item = snapshot['registries'][ITEM]
            item['entries'].append({'id': 'gtceu:wood_plate', 'raw_id': -1, 'bound': False})
            item['tags']['c:plates/wood'] = ['gtceu:wood_plate']
            item['tags']['c:gems'].reverse()
            item['tags']['c:gems'].append('gtceu:ruby_gem')
            item['tags']['c:gems/ruby'] = ['gtceu:ruby_gem']
        self.assertEqual(verify(fabric, native, True), ([], [f'{p}/{ITEM}/c:gems' for p in PHASES]))

    def test_reload_alias_must_be_a_bound_witness_and_exact_singleton(self):
        fabric, native = capture(True), capture(True)
        item = fabric['reload']['registries'][ITEM]
        item['entries'][0]['bound'] = False
        item['tags']['c:gems/charcoal'].append('gtceu:charcoal_gem')
        issues, _ = verify(fabric, native, True)
        self.assertTrue(any('reload/minecraft:item: missing valid bound minecraft:charcoal' in s for s in issues))
        self.assertTrue(any('reload/minecraft:item/c:gems/charcoal: expected' in s for s in issues))

    def test_suppression_and_leaks(self):
        fabric, native = capture(False), capture(False)
        item = fabric['restored']['registries'][ITEM]
        item['entries'].append({'id': 'gtceu:flawless_sugar_gem', 'raw_id': 6000, 'bound': False})
        item['entries'].append({'id': 'gtceu:ruby_gem', 'raw_id': 6001, 'bound': True})
        item['tags']['c:flawed_gems/coke'] = []
        item['tags']['c:gems/ruby'] = ['gtceu:coke_gem']
        item['tags']['c:gems'] += ['minecraft:sugar', 'minecraft:honeycomb']
        issues, _ = verify(fabric, native, False)
        for symptom in ('unexpected suppressed/replaced item gtceu:flawless_sugar_gem',
                        'out-of-scope generated gem gtceu:ruby_gem',
                        'c:flawed_gems/coke: expected None, got []', 'c:gems/ruby: K29 members leaked',
                        'c:gems: expected scoped membership'):
            self.assertTrue(any(symptom in s for s in issues), issues)

    def test_bound_id_stability_and_order(self):
        fabric, native = capture(True), capture(True)
        entries = fabric['restored']['registries'][ITEM]['entries']
        entries[3], entries[4] = entries[4], entries[3]
        entries[3]['raw_id'] += 500
        issues, _ = verify(fabric, native, True)
        self.assertTrue(any('scoped entry order' in s for s in issues))
        self.assertTrue(any('raw ID changed since cold' in s for s in issues))

    def test_same_run_and_actual_probe_required(self):
        fabric = capture(True)
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for phase, snapshot in fabric.items():
                snapshot.update(schema=1, phase=phase, reload_count=PHASES[phase], run_id='one', loader='fabric',
                                loaded_mods=['fabricloader', 'gtceu', 'minecraft'], enabled_packs=['vanilla'])
                if phase == 'reload':
                    snapshot['enabled_packs'].append(PROBE_PACK)
                    snapshot['registries'][ITEM]['tags'][PROBE_TAG] = ['minecraft:stick']
                (root / f'{phase}.json').write_text(json.dumps(snapshot), encoding='utf-8')
            self.assertEqual(read_run(root, 'fabric'), fabric)
            fabric['restored']['run_id'] = 'another'
            (root / 'restored.json').write_text(json.dumps(fabric['restored']), encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'run ID'):
                read_run(root, 'fabric')
            fabric['reload']['registries'][ITEM]['tags'][PROBE_TAG] = []
            (root / 'reload.json').write_text(json.dumps(fabric['reload']), encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'wrong item reload probe'):
                read_run(root, 'fabric')


if __name__ == '__main__':
    unittest.main()
