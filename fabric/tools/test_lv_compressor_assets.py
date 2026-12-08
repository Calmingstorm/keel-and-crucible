"""Check the LV machine's native model choices and the resource graph they use."""

import json
from pathlib import Path
import unittest

from check_projection import LOCALE
from project_casings import derive
from project_machines import derive as derive_machines


ROOT = Path(__file__).resolve().parents[2]
ASSETS = Path('assets/gtceu')
NATIVE = ROOT / 'src/main/resources' / ASSETS
GENERATED = ROOT / 'src/generated/resources' / ASSETS
FABRIC = ROOT / 'fabric/src/main/resources' / ASSETS
NAME = 'lv_compressor'
MODEL = f'block/machine/{NAME}'


def read_json(root, path):
    return json.loads((root / path).read_text(encoding='utf-8'))


class LvCompressorAssetsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.projected = derive_machines(ROOT)

    def test_native_blockstates_and_recipe_status_model(self):
        native_state = read_json(GENERATED, f'blockstates/{NAME}.json')['variants']
        native_model = read_json(GENERATED, f'models/{MODEL}.json')
        variants = native_model['variants']
        for status, equivalent in (('idle', 'suspend'), ('working', 'waiting')):
            self.assertEqual(variants[f'recipe_logic_status={status}'], variants[f'recipe_logic_status={equivalent}'])
        self.assertEqual(set(native_state), {f'facing={face}' for face in ('north', 'east', 'south', 'west')})
        for asset in (f'blockstates/{NAME}.json', f'models/{MODEL}.json', f'models/item/{NAME}.json'):
            self.assertEqual(self.projected[f'resources/assets/gtceu/{asset}'], (GENERATED / asset).read_bytes())
            self.assertFalse((FABRIC / asset).exists(), f'Handwritten asset shadows projection: {asset}')

    def test_gtceu_model_texture_and_animation_closure(self):
        def chain(model, textures):
            while model.startswith('gtceu:'):
                path = f"models/{model.removeprefix('gtceu:')}.json"
                native = GENERATED if (GENERATED / path).is_file() else NATIVE
                self.assertEqual((FABRIC / path).read_bytes(), (native / path).read_bytes(), path)
                parent = read_json(FABRIC, path)
                textures = parent.get('textures', {}) | textures
                model = parent['parent']
            self.assertEqual(model.removeprefix('minecraft:'), 'block/cube')
            return textures

        models = json.loads(self.projected[f'resources/assets/gtceu/models/{MODEL}.json'])['variants']
        for status in ('idle', 'working'):
            model = models[f'recipe_logic_status={status}']['model']
            textures = chain(model['parent'], model['textures'])
            for ref in textures.values():
                if ref.startswith('#'):
                    self.assertIn(ref[1:], textures)
                    continue
                self.assertTrue(ref.startswith('gtceu:'), ref)
                path = f"textures/{ref.removeprefix('gtceu:')}.png"
                self.assertEqual((FABRIC / path).read_bytes(), (NATIVE / path).read_bytes(), path)
                meta = path + '.mcmeta'
                if (NATIVE / meta).is_file():
                    self.assertEqual((FABRIC / meta).read_bytes(), (NATIVE / meta).read_bytes(), meta)

    def test_machine_translations(self):
        keys = (f'block.gtceu.{NAME}', f'gtceu.machine.{NAME}.tooltip')
        for locale in ('de_de', 'en_ud', 'en_us', 'ja_jp', 'pt_br', 'ru_ru', 'uk_ua', 'zh_cn', 'zh_tw'):
            with self.subTest(locale=locale):
                path = f'lang/{locale}.json'
                native = read_json(GENERATED if locale.startswith('en_') else NATIVE, path)
                if locale == 'en_us':
                    projected = json.loads(derive(ROOT)['resources/assets/gtceu/' + path])
                elif locale == 'zh_cn':
                    # check_projection/check_jar require the complete native locale, byte for byte.
                    self.assertEqual(LOCALE, str((NATIVE / path).relative_to(ROOT)))
                    projected = native
                else:
                    projected = read_json(FABRIC, path)
                self.assertEqual({key: projected[key] for key in keys}, {key: native[key] for key in keys})

    def test_native_dynamic_self_drop_is_projected_as_block_loot(self):
        table = read_json(FABRIC.parents[1], f'data/gtceu/loot_table/blocks/{NAME}.json')
        self.assertEqual(table, {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'gtceu:{NAME}'}],
            'conditions': [{'condition': 'minecraft:survives_explosion'}],
        }]})
