import json
import unittest

from project import REPO, Reject
from project_compressor_recipes import DEFINITIONS, derive, ingredient, translate


class CompressorRecipesTest(unittest.TestCase):

    def test_projects_only_reviewed_and_dependency_closed_rows(self):
        output = derive(REPO)
        ledger = json.loads(output.pop('ledger.json'))
        self.assertEqual(set(output), set(ledger['outputs']))
        self.assertEqual(set(DEFINITIONS), {path.rsplit('/', 1)[1][:-5] for path in output})
        base = 'resources/data/gtceu/recipe/compressor/'
        sandstone = json.loads(output[base + 'sandstone.json'])
        self.assertEqual(sandstone['inputs']['gtceu:item'], [{'content': {'count': 4, 'ingredient': {'item': 'minecraft:sand'}}}])
        self.assertEqual(json.loads(output[base + 'purpur_block.json'])['outputs']['gtceu:item'][0]['content']['count'], 4)
        self.assertEqual(json.loads(output[base + 'mud_to_clay.json'])['tickInputs']['gtceu:eu'], [{'content': 30}])

    def test_rejects_unsupported_counts_and_builder_calls(self):
        for bad in ('new ItemStack(Items.SAND, 4), 3', 'OtherMod.SAND', 'new ItemStack(Items.SAND, 0)'):
            with self.subTest(bad=bad), self.assertRaises(Reject):
                ingredient(bad)
        with self.assertRaises(Reject):
            translate('.duration(10).EUt(2).circuitMeta(1).inputItems(Items.SAND).outputItems(Items.STONE)')
