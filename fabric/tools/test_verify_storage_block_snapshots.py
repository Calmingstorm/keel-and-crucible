import copy
import unittest

from verify_storage_block_snapshots import BLOCK, ITEM, PARENT, PHASES, PICKAXE, REPLACEMENTS, WITNESSES, verify


EXTRA = 'gtceu:tin_block'
STORAGE_IDS = [*WITNESSES, EXTRA]
WOOD, STONE = WITNESSES['gtceu:bismuth_block'], WITNESSES['gtceu:antimony_block']
INCORRECT = 'minecraft:incorrect_for_wooden_tool'


def capture(raw_offset=0):
    entries = [{'id': member, 'bound': True, 'raw_id': raw_offset + i} for i, member in enumerate(STORAGE_IDS)]
    tags = {PARENT: [*STORAGE_IDS, *REPLACEMENTS.values()],
            **{f'{PARENT}/{member[6:-6]}': [member] for member in STORAGE_IDS}}
    block_tags = {**tags, PICKAXE: STORAGE_IDS, WOOD: [STORAGE_IDS[0]], STONE: STORAGE_IDS[1:],
                  INCORRECT: STORAGE_IDS[1:]}
    snapshot = {'registries': {BLOCK: copy.deepcopy({'entries': entries, 'tags': block_tags}),
                               ITEM: {'entries': entries, 'tags': tags}}}
    return {phase: copy.deepcopy(snapshot) for phase in PHASES}


def view(run, phase='cold', registry=BLOCK):
    return run[phase]['registries'][registry]


class StorageEvidenceTest(unittest.TestCase):
    def setUp(self):
        self.fabric, self.native = capture(), capture(raw_offset=80)
        self.baseline = {'registries': {key: {'entries': [], 'tags': {}} for key in (BLOCK, ITEM)}}

    def findings(self):
        return '\n'.join(verify(self.fabric, self.native, self.baseline)[1])

    def test_parent_subset_and_order_are_not_whole_tag_or_raw_id_parity(self):
        parent = view(self.native)['tags'][PARENT]
        parent.reverse()
        parent.append('gtceu:gold_block')
        candidates, issues, order = verify(self.fabric, self.native, self.baseline)
        self.assertEqual(candidates, set(STORAGE_IDS))
        self.assertFalse(issues)
        self.assertEqual(order, [f'cold/{BLOCK}/{PARENT}'])

    def test_detects_extra_native_storage_id_registered_without_parent_tags(self):
        for phase in PHASES:
            for key in (BLOCK, ITEM):
                view(self.fabric, phase, key)['tags'][PARENT].remove(EXTRA)
        self.assertIn(f'expected one {EXTRA}, got 0', self.findings())

    def test_does_not_admit_historical_storage_entries(self):
        for phase in PHASES:
            for key in (BLOCK, ITEM):
                reg = view(self.fabric, phase, key)
                existing = {'id': 'gtceu:marble', 'bound': True, 'raw_id': 50}
                reg['entries'].append(existing)
                reg['tags'][PARENT].append(existing['id'])
                self.baseline['registries'][key]['entries'] = [existing]
        self.assertFalse(self.findings())

    def test_looks_at_every_phase_and_requires_exact_tag_and_bound_item(self):
        restored = view(self.fabric, 'restored', ITEM)
        restored['tags'][f'{PARENT}/tin'].append('minecraft:stone')
        restored['entries'] = restored['entries'][:-1]
        issues = self.findings()
        self.assertIn(f'restored/{ITEM}/Fabric: missing valid bound {EXTRA}', issues)
        self.assertIn(f'{PARENT}/tin: expected exact singleton {EXTRA}', issues)

    def test_mandatory_witness_tier_cannot_disappear_from_both_loaders(self):
        for run in (self.fabric, self.native):
            del view(run)['tags'][WOOD]
        self.assertIn(f'{WOOD}: gtceu:bismuth_block: Fabric=0, NeoForge=0, expected=1', self.findings())

    def test_compares_derived_tier_membership_and_pickaxe(self):
        view(self.fabric)['tags'][INCORRECT] = []
        view(self.fabric)['tags'][PICKAXE] = []
        issues = self.findings()
        self.assertIn(f'{INCORRECT}: gtceu:antimony_block: Fabric=0, NeoForge=1, expected=1', issues)
        self.assertIn(f'{PICKAXE}: gtceu:bismuth_block: Fabric=0, NeoForge=1, expected=1', issues)

    def test_rejects_ore_leaks_and_fabricated_replacement(self):
        restored = view(self.fabric, 'restored', ITEM)
        for member in ('gtceu:tin_ore', 'gtceu:bone_block'):
            restored['entries'].append({'id': member, 'bound': True, 'raw_id': 101})
        restored['tags']['c:raw_materials'] = ['gtceu:raw_tin']
        issues = self.findings()
        self.assertIn('fabricated storage replacement IDs: gtceu:bone_block', issues)
        self.assertIn('out-of-scope ore family members: gtceu:raw_tin, gtceu:tin_ore', issues)

    def test_replacement_alias_if_observed_and_exact_parent_occurrence(self):
        reg = view(self.fabric)
        reg['tags'][f'{PARENT}/glowstone'] = ['minecraft:glowstone']
        reg['tags'][PARENT].append('minecraft:glowstone')
        issues = self.findings()
        self.assertIn(f'{PARENT}/glowstone: if observed, both loaders', issues)
        self.assertIn(f'{PARENT}: expected one minecraft:glowstone, got 2', issues)

    def test_replacement_alias_with_symmetric_scope(self):
        for run in (self.fabric, self.native):
            for phase in PHASES:
                for key in (BLOCK, ITEM):
                    tags = view(run, phase, key)['tags']
                    for material, member in REPLACEMENTS.items():
                        tags[f'{PARENT}/{material}'] = [member]
        self.assertFalse(self.findings())

    def test_same_loader_raw_ids_must_be_stable(self):
        view(self.native, 'reload', ITEM)['entries'][3]['raw_id'] += 1
        self.assertIn(f'reload/{ITEM}/NeoForge: {EXTRA} raw ID changed since cold', self.findings())


if __name__ == '__main__':
    unittest.main()
