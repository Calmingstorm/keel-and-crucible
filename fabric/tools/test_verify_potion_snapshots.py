import copy
import unittest

from verify_potion_snapshots import IDS, PHASES, REGISTRY, TAG, verify


def run(name, start):
    return {phase: {'run_id': name, 'registries': {REGISTRY: {
        'entries': [dict(id=key, raw_id=start + index, bound=True) for index, key in enumerate(IDS)],
        'tags': {TAG: list(reversed(IDS))},
    }}} for phase in PHASES}


class PotionSnapshotsTest(unittest.TestCase):
    def test_unrelated_material_fluids_are_outside_potion_scope(self):
        fabric, native = run('fabric', 5), run('native', 7)
        for phase in PHASES:
            fabric[phase]['registries'][REGISTRY]['entries'].append(
                {'id': 'gtceu:raw_oil', 'raw_id': 8, 'bound': True})
        self.assertFalse(verify(fabric, native)[0])

    def test_loader_offset_allowed_but_reload_offsets_are_not(self):
        fabric, native = run('fabric', 5), run('native', 7)
        self.assertEqual(verify(fabric, native), ([], {'Fabric': (5, 6), 'NeoForge': (7, 8)}))
        fabric['reload']['registries'][REGISTRY]['entries'][0]['raw_id'] = 4
        self.assertIn('static IDs changed on reload', verify(fabric, native)[0][0])

    def test_reject_alias_unbound_swapped_or_missing(self):
        fabric, native = run('fabric', 5), run('native', 7)
        key, other = IDS
        for rows in ([{'id': key, 'raw_id': 5, 'bound': False}],
                     [{'id': key, 'raw_id': 5, 'bound': False}, {'id': other, 'raw_id': 6, 'bound': True}],
                     list(reversed(fabric['restored']['registries'][REGISTRY]['entries'])),
                     [*fabric['restored']['registries'][REGISTRY]['entries'],
                      {'id': 'gtceu:water', 'raw_id': 7, 'bound': True}]):
            changed = copy.deepcopy(fabric)
            changed['restored']['registries'][REGISTRY]['entries'] = rows
            self.assertTrue(verify(changed, native)[0])

        fabric['restored']['registries'][REGISTRY]['tags'][TAG].reverse()
        self.assertIn('wrong live', verify(fabric, native)[0][0])
