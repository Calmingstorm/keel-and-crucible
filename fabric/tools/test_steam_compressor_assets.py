"""Check the Fabric compressor's native art, model selections, and resource closure."""

import json
from pathlib import Path
import unittest

from project_machines import derive


ROOT = Path(__file__).resolve().parents[2]
ASSETS = Path('assets/gtceu')
NATIVE = ROOT / 'src/main/resources' / ASSETS
GENERATED = ROOT / 'src/generated/resources' / ASSETS
FABRIC = ROOT / 'fabric/src/main/resources' / ASSETS
NAME = 'lp_steam_compressor'
MODEL = f'block/machine/{NAME}'
KEYS = (f'block.gtceu.{NAME}', f'gtceu.machine.{NAME}.tooltip')


def read_json(root, path):
    return json.loads((root / path).read_text(encoding='utf-8'))


class SteamCompressorAssetsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.projected = derive(ROOT)

    def test_native_all_axis_states_and_model_conditions(self):
        for asset in (f'blockstates/{NAME}.json', f'models/{MODEL}.json', f'models/item/{NAME}.json'):
            self.assertEqual(self.projected[f'resources/assets/gtceu/{asset}'], (GENERATED / asset).read_bytes())
            self.assertFalse((FABRIC / asset).exists(), f'Handwritten asset shadows projection: {asset}')

        state = json.loads(self.projected[f'resources/assets/gtceu/blockstates/{NAME}.json'])['variants']
        self.assertEqual(set(state), {f'facing={face}' for face in ('north', 'east', 'south', 'west', 'up', 'down')})
        self.assertEqual(state['facing=up'], {'model': f'gtceu:{MODEL}', 'x': 270, 'gtceu:z': 180})
        self.assertEqual(state['facing=down'], {'model': f'gtceu:{MODEL}', 'x': 90})
        parts = self.model_parts()
        self.assertEqual(parts['working'], parts['waiting'])
        self.assertEqual(parts['idle'], parts['suspend'])
        self.assertEqual(parts['back'].get('y'), 180)

    def model_parts(self):
        model = json.loads(self.projected[f'resources/assets/gtceu/models/{MODEL}.json'])
        return {next(iter(part['when'].values())): part['apply'] for part in model['multipart']}

    def test_native_geometry_sprites_and_animation_metadata(self):
        models = (
            (GENERATED, 'block/casings/steam/bricked_bronze'),
            (GENERATED, 'block/overlay/machine/overlay_steam_vent'),
            (NATIVE, 'block/machine/template/sided/sided'),
            (NATIVE, 'block/cube/tinted/bottom_top'),
            (NATIVE, 'block/cube/tinted/default'),
        )
        textures = {'block/void', 'block/overlay/machine/overlay_steam_vent'}
        for root, model in models:
            path = f'models/{model}.json'
            self.assertEqual((FABRIC / path).read_bytes(), (root / path).read_bytes(), path)
            textures.update(value.removeprefix('gtceu:') for value in read_json(FABRIC, path).get('textures', {}).values()
                            if value.startswith('gtceu:'))
        for status in ('idle', 'working'):
            model = self.model_parts()[status]['model']
            textures.update(value.removeprefix('gtceu:')
                            for value in model['textures'].values())

        casing_model = read_json(GENERATED, 'models/block/bronze_brick_casing.json')
        casing_textures = {value.removeprefix('gtceu:') for value in casing_model['textures'].values()}
        # The already-tested F08 casing projector provides these three images to both blocks.
        self.assertTrue(casing_textures < textures)
        for texture in textures:
            path = Path('textures') / f'{texture}.png'
            self.assertTrue((NATIVE / path).is_file(), path)
            if texture not in casing_textures:
                self.assertEqual((FABRIC / path).read_bytes(), (NATIVE / path).read_bytes(), path)
            meta = path.with_suffix('.png.mcmeta')
            if (NATIVE / meta).is_file():
                self.assertEqual((FABRIC / meta).read_bytes(), (NATIVE / meta).read_bytes(), meta)

    def test_machine_translations(self):
        for locale in ('de_de', 'en_ud', 'en_us', 'ja_jp', 'pt_br', 'ru_ru', 'uk_ua', 'zh_cn', 'zh_tw'):
            with self.subTest(locale=locale):
                path = f'lang/{locale}.json'
                root = GENERATED if locale in ('en_us', 'en_ud') else NATIVE
                native = read_json(root, path)
                # The casing/base projections already ship complete en_us/zh_cn files.
                if locale not in ('en_us', 'zh_cn'):
                    projected = read_json(FABRIC, path)
                    self.assertEqual({key: projected[key] for key in KEYS}, {key: native[key] for key in KEYS})
                else:
                    self.assertTrue(all(native.get(key) for key in KEYS))
