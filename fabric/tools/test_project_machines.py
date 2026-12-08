import json
from pathlib import Path
import unittest
from unittest.mock import patch

from project import REPO, Reject, read_regular, sha
from project_machines import PIN, SOURCE, derive


class MachineProjectionTest(unittest.TestCase):
    def test_checked_slice_preserves_declaration_values_and_order(self):
        outputs = derive(REPO)
        ledger = json.loads(outputs.pop('ledger.json'))
        self.assertEqual(ledger['native'], PIN)
        self.assertEqual(ledger['admitted'], ['lp_steam_compressor', 'lv_compressor'])
        self.assertEqual(ledger['outputs'], {name: sha(raw) for name, raw in outputs.items()})
        source = next(raw.decode() for name, raw in outputs.items() if name.endswith('/GTMachines.java'))
        self.assertLess(source.index('STEAM_COMPRESSOR ='), source.index(' COMPRESSOR ='))
        self.assertIn('"compressor", GTRecipeTypes.COMPRESSOR_RECIPES);', source)
        self.assertIn('GTRecipeTypes.COMPRESSOR_RECIPES).register();', source)
        self.assertIn('.rotationState(RotationState.ALL)', source)
        self.assertIn('.rotationState(RotationState.NON_Y_AXIS)', source)
        self.assertIn('.recipeModifier(SteamCompressorBlockEntity::recipeModifier)', source)
        self.assertIn('.recipeModifier(ElectricCompressorBlockEntity::nonPerfectOverclock)', source)
        self.assertNotIn('hp_%', source)
        self.assertNotIn('ELECTRIC_TIERS', source)
        self.assertNotIn('net.neoforged', source)

    def test_worktree_drift_in_native_source_or_art_fails_closed(self):
        for changed in (SOURCE, 'src/generated/resources/assets/gtceu/blockstates/lv_compressor.json'):
            with self.subTest(changed=changed):
                def drift(root, path):
                    raw = read_regular(root, path)
                    return raw + b'\n' if path == Path(changed) else raw

                with patch('project_machines.read_regular', side_effect=drift), self.assertRaisesRegex(Reject, changed):
                    derive(REPO)
