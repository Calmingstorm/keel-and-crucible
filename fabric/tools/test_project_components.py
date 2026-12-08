import json
import unittest

from project import REPO
from project_components import ADMITTED, derive


class ComponentProjectionTest(unittest.TestCase):
    def test_native_keys_and_codec_declarations(self):
        projected = derive(REPO)
        ledger = json.loads(projected['ledger.json'])
        self.assertEqual(len(ledger['admitted']), 22)
        self.assertEqual(set(ledger['admitted']), ADMITTED)
        source = projected['java/com/gregtechceu/gtceu/common/data/item/GTDataComponents.java'].decode()
        self.assertLess(source.index('DISALLOW_CONTAINER_ITEM ='), source.index('ENERGY_CONTENT ='))
        self.assertIn('builder.persistent(SimpleEnergyContent.CODEC).networkSynchronized(SimpleEnergyContent.STREAM_CODEC)',
                      source)
        self.assertNotIn('net.neoforged', source)
        self.assertLess(source.index('ITEM_MATERIAL ='), source.index('MODULE_ENERGY_CREDIT ='))
