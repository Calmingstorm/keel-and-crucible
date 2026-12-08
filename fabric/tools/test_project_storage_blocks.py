"""Python-only checks against native storage models and rejected input drift."""

import json
from pathlib import Path
import unittest

from project import Reject
from project_storage_blocks import project_storage_icons


REPO = Path(__file__).resolve().parents[2]
ASSETS = 'assets/gtceu/'
NATIVE = 'src/main/resources/'
MODELS = ASSETS + 'models/block/material_sets/'
TEXTURES = ASSETS + 'textures/block/material_sets/'
TINTED = ASSETS + 'models/block/cube/tinted/'


class StorageIconProjectionTest(unittest.TestCase):
    def setUp(self):
        self.outputs = {}
        self.overrides = {}

    def source(self, path):
        return self.native('src/main/java/com/gregtechceu/gtceu/' + path).decode()

    def native(self, path):
        if path in self.overrides:
            raw = self.overrides[path]
            if raw is None:
                raise Reject(f'missing fixture: {path}')
            return raw
        return (REPO / path).read_bytes()

    def copy_resource(self, path):
        raw = self.native(NATIVE + path)
        self.outputs[path] = raw
        return raw

    def project(self, icons):
        return project_storage_icons(self.source, self.native, self.outputs.__setitem__, self.copy_resource, icons)

    def test_selected_models_preserve_native_bytes_except_loader(self):
        resolved = self.project({'METALLIC'})
        self.assertEqual(resolved, {
            name: f'gtceu:block/material_sets/{"dull" if name == "metallic" else name}/block'
            for name in ('dull', 'metallic', 'radioactive', 'shiny')
        })
        self.assertEqual(set(self.outputs), {
            *(MODELS + f'{icon}/block.json' for icon in ('dull', 'radioactive', 'shiny')),
            *(TINTED + name + '.json' for name in ('all_0', 'all', 'default')),
            *(TEXTURES + f'{icon}/block{suffix}.png' for icon in ('dull', 'shiny')
              for suffix in ('', '_secondary')),
            TEXTURES + 'radioactive/block_secondary.png',
            TEXTURES + 'radioactive/block_secondary.png.mcmeta',
        })
        for path, projected in self.outputs.items():
            raw = self.native(NATIVE + path)
            if not path.startswith(MODELS):
                self.assertEqual(projected, raw, path)
                continue
            self.assertEqual(projected, raw.replace(b'"neoforge:composite"', b'"gtceu:storage_material"', 1), path)
            model = json.loads(projected)
            self.assertEqual(list(model['children']), ['base', 'secondary'])
            self.assertEqual(model['item_render_order'], ['base', 'secondary'])
            self.assertEqual([layer['render_type'] for layer in model['children'].values()],
                             ['solid', 'translucent'])
        radioactive = json.loads(self.outputs[MODELS + 'radioactive/block.json'])
        self.assertEqual(radioactive['parent'], 'gtceu:block/material_sets/dull/block')
        self.assertEqual(radioactive['children']['base']['textures']['all'], 'gtceu:block/material_sets/dull/block')

    def test_whole_graph_includes_single_layer_and_multi_hop_fallbacks(self):
        resolved = self.project(None)
        self.assertEqual(len(resolved), 24)
        self.assertEqual(resolved['gem_vertical'], 'gtceu:block/material_sets/emerald/block')
        self.assertEqual(resolved['magnetic'], 'gtceu:block/material_sets/dull/block')
        self.assertEqual(resolved['flint'], 'gtceu:block/material_sets/rough/block')
        self.assertEqual(resolved['bright'], 'gtceu:block/material_sets/shiny/block')
        glass = MODELS + 'glass/block.json'
        self.assertEqual(self.outputs[glass], self.native(NATIVE + glass))
        self.assertNotIn(MODELS + 'paper/block.json', self.outputs)

    def test_radioactive_is_optional_when_not_registered(self):
        path = 'src/main/java/com/gregtechceu/gtceu/api/data/chemical/material/info/MaterialIconSet.java'
        self.overrides[path] = b'\n'.join(line for line in self.native(path).split(b'\n')
                                          if b' RADIOACTIVE = ' not in line)
        self.assertNotIn('radioactive', self.project('metallic'))
        self.assertFalse(any('/radioactive/' in path for path in self.outputs))

    def test_bad_native_inputs_fail_before_emitting(self):
        model = MODELS + 'dull/block.json'
        raw = self.native(NATIVE + model)
        swapped = json.loads(raw)
        swapped['children'] = dict(reversed(tuple(swapped['children'].items())))
        cases = {
            'duplicate key': (model, raw.replace(b'"parent":', b'"parent": "block/block", "parent":', 1)),
            'unknown parent': (model, raw.replace(b'"block/block"', b'"gtceu:block/block"')),
            'wrong child parent': (model, raw.replace(b'tinted/all_0', b'tinted/default')),
            'wrong loader': (model, raw.replace(b'neoforge:composite', b'other:composite')),
            'unknown field': (model, raw.replace(b'"loader":', b'"surprise": true, "loader":')),
            'wrong texture': (model, raw.replace(b'/dull/block_secondary', b'/../block_secondary')),
            'wrong layer': (model, raw.replace(b'"solid"', b'"translucent"')),
            'wrong children order': (model, json.dumps(swapped).encode()),
            'missing model': (model, None),
            'missing referenced PNG': (TEXTURES + 'shiny/block_secondary.png', None),
            'missing animation metadata': (TEXTURES + 'radioactive/block_secondary.png.mcmeta', None),
            'tint changed': (TINTED + 'default.json', self.native(NATIVE + TINTED + 'default.json')
                             .replace(b'"tintindex": 1', b'"tintindex": true', 1)),
        }
        for name, (path, mutation) in cases.items():
            with self.subTest(name=name):
                self.overrides = {NATIVE + path: mutation}
                with self.assertRaises(Reject):
                    self.project(set())
                self.assertEqual(self.outputs, {})

    def test_unknown_icon_rejected(self):
        with self.assertRaisesRegex(Reject, 'Unknown native storage icon set'):
            self.project({'../dull'})
        self.assertEqual(self.outputs, {})


if __name__ == '__main__':
    unittest.main()
