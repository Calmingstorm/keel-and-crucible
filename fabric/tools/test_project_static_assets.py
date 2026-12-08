import json
import unittest

from project import REPO
from project_static_assets import GT, PIN, derive


class StaticAssetProjectionTest(unittest.TestCase):

    @classmethod
    def setUpClass(cls):
        cls.files = derive(REPO)

    def test_sound_manifest_audio_and_metadata(self):
        sounds = json.loads(self.files['resources/' + GT + 'sounds.json'])
        self.assertEqual(39, len(sounds))
        self.assertEqual({'sounds': [{'type': 'file', 'name': 'gtceu:macerator'}],
                          'subtitle': 'gtceu.subtitle.macerator'}, sounds['macerator'])
        self.assertEqual({f'resources/{GT}sounds/{sound}.ogg' for sound in sounds},
                         {path for path in self.files if path.endswith('.ogg')})

    def test_models_loot_and_ledger(self):
        ledger = json.loads(self.files['ledger.json'])
        self.assertEqual(72, len(ledger['outputs']))
        for suffix in ('png', 'png.mcmeta'):
            self.assertIn('resources/assets/gtceu/textures/block/fluids/fluid.potion.' + suffix, ledger['outputs'])
        self.assertEqual(74, len(ledger['inputs']))
        self.assertEqual(PIN, ledger['native'])
        for name in ('overworld', 'the_nether', 'the_end'):
            marker = f'{name}_marker'
            blockstate = json.loads(self.files[f'resources/{GT}blockstates/{marker}.json'])
            self.assertEqual(f'gtceu:block/{marker}', blockstate['variants']['']['model'])
            model = json.loads(self.files[f'resources/{GT}models/block/{marker}.json'])
            self.assertEqual('front', model['gui_light'])
            self.assertEqual(f'gtceu:block/dim_markers/{name}/north', model['textures']['north'])
            loot = json.loads(self.files[f'resources/data/gtceu/loot_table/blocks/{marker}.json'])
            self.assertEqual(f'gtceu:{marker}', loot['pools'][0]['entries'][0]['name'])
