"""Check the LV machine's native model choices and the resource graph they use."""

import json
from pathlib import Path
import unittest

from check_projection import LOCALE
from project_casings import derive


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
    def test_blockstates_map_both_native_active_states_to_the_same_model(self):
        native_state = read_json(GENERATED, f'blockstates/{NAME}.json')['variants']
        native_model = read_json(GENERATED, f'models/{MODEL}.json')
        native_variants = native_model.pop('variants')
        expected = {}
        for active, suffix, statuses in (('false', '', ('idle', 'suspend')),
                                         ('true', '_active', ('working', 'waiting'))):
            model = MODEL + suffix
            selected, equivalent = (native_variants[f'recipe_logic_status={state}'] for state in statuses)
            self.assertEqual(selected, equivalent)
            self.assertEqual(read_json(FABRIC, f'models/{model}.json'), native_model | {'variants': {'': selected}})
            for facing, variant in native_state.items():
                expected[f'{facing},active={active}'] = variant | {'model': f'gtceu:{model}'}
        self.assertEqual(read_json(FABRIC, f'blockstates/{NAME}.json'), {'variants': expected})
        item = f'models/item/{NAME}.json'
        self.assertEqual((FABRIC / item).read_bytes(), (GENERATED / item).read_bytes())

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

        for suffix in ('', '_active'):
            model = read_json(FABRIC, f'models/{MODEL}{suffix}.json')['variants']['']['model']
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
