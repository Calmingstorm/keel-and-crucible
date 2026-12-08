import json
import unittest

from project import REPO
from project_casings import derive


class CasingProjectionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.files = derive(REPO)

    def test_declarations_and_resource_closure(self):
        raw = self.files['java/com/gregtechceu/gtceu/common/data/GTCasingBlocks.java']
        self.assertEqual(raw.count(b'public static final FabricCasings.BlockAndItem '), 61)
        self.assertLess(raw.index(b'CASING_WOOD_WALL'), raw.index(b'CASING_BRONZE_BRICKS'))
        for path in ('wood_wall', 'coke_oven_bricks', 'steam_machine_casing', 'pump_deck'):
            name = f'resources/data/gtceu/loot_table/blocks/{path}.json'
            self.assertEqual(json.loads(self.files[name])['pools'][0]['entries'][0]['name'], f'gtceu:{path}')

    def test_required_tags_match_the_admitted_builders(self):
        def values(namespace, name):
            return json.loads(self.files[f'resources/data/{namespace}/tags/block/mineable/{name}.json'])['values']

        configurable = values('gtceu', 'pickaxe_or_wrench')
        self.assertEqual(configurable[:2], ['gtceu:wood_wall', 'gtceu:steam_machine_casing'])
        self.assertEqual(len(configurable), 61)
        self.assertEqual(configurable[-3:], ['gtceu:lp_steam_compressor', 'gtceu:lv_compressor',
                                             'gtceu:lv_1a_energy_converter'])
        self.assertEqual(values('c', 'wrench'), ['gtceu:pump_deck', '#gtceu:mineable/pickaxe_or_wrench'])
        self.assertEqual(values('minecraft', 'pickaxe'), ['gtceu:coke_oven_bricks', 'gtceu:firebricks'])
        self.assertEqual(values('minecraft', 'axe'), ['gtceu:pump_deck'])
