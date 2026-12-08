"""Check the Fabric compressor's native art, model selections, and resource closure."""

import json
from pathlib import Path
import unittest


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
    def test_block_states_select_native_idle_or_working_and_rotate_the_rear_vent(self):
        state = read_json(FABRIC, f'blockstates/{NAME}.json')['variants']
        native_state = read_json(GENERATED, f'blockstates/{NAME}.json')['variants']
        native_model = read_json(GENERATED, f'models/{MODEL}.json')
        parts = native_model.pop('multipart')
        self.assertEqual(len(state), 8)
        for label, suffix in (('idle', ''), ('working', '_active')):
            model_id = MODEL + suffix
            model = read_json(FABRIC, f'models/{model_id}.json')
            expected = [part['apply'] for part in parts if part['when'] in (
                {'recipe_logic_status': label}, {'steam_vent': 'back'})]
            self.assertEqual(model, native_model | {'multipart': [{'apply': part} for part in expected]})
            for face, angle in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
                variant = dict(native_state[f'facing={face}'], model=f'gtceu:{model_id}')
                self.assertEqual(variant.get('y', 0), angle)
                self.assertEqual(state[f'facing={face},active={str(bool(suffix)).lower()}'], variant)
                # The vent's north-facing plane is rotated 180° relative to the front before world rotation.
                self.assertEqual(expected[1].get('y'), 180)
        self.assertEqual(read_json(FABRIC, f'models/item/{NAME}.json'), {'parent': f'gtceu:{MODEL}'})

    def test_native_geometry_sprites_and_animation_metadata(self):
        models = (
            (GENERATED, 'block/casings/steam/bricked_bronze'),
            (GENERATED, 'block/overlay/machine/overlay_steam_vent'),
            (GENERATED, f'item/{NAME}'),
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
        for suffix in ('', '_active'):
            model = read_json(FABRIC, f'models/{MODEL}{suffix}.json')
            textures.update(value.removeprefix('gtceu:')
                            for value in model['multipart'][0]['apply']['model']['textures'].values())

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
