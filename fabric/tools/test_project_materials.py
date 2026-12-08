import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

from project import REPO, Reject
from project_materials import JAVA, PIN, derive, fluid_spec


class MaterialProjectionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.result = derive(REPO)

    def test_projection_has_closed_assets_and_order(self):
        ledger = json.loads(self.result['ledger.json'])
        self.assertEqual(len(ledger['materials']), 93)
        self.assertEqual(ledger['prefixes'], ['gtceu:small_dust', 'gtceu:tiny_dust', 'gtceu:dust'])
        self.assertEqual(len(set(ledger['items'])), 57)
        self.assertEqual(len(set(ledger['member_tags'])), 57)
        self.assertEqual(ledger['items'][::19], ['gtceu:small_barium_dust', 'gtceu:tiny_barium_dust', 'gtceu:barium_dust'])
        for item in ledger['items']:
            self.assertNotIn('resources/assets/gtceu/models/item/' + item.split(':')[1] + '.json', self.result)
        parents = {path: raw for path, raw in self.result.items()
                   if path.startswith('resources/assets/gtceu/models/item/material_sets/')}
        self.assertTrue(parents)
        for raw in parents.values():
            model = json.loads(raw)
            for texture in model.get('textures', {}).values():
                self.assertIn('resources/assets/gtceu/textures/' + texture.split(':')[1] + '.png', self.result)

    def test_native_fluid_declarations_and_assets(self):
        ledger = json.loads(self.result['ledger.json'])
        specs = ledger['fluid_specs']
        self.assertEqual(len(specs), 74)
        self.assertEqual([specs[0]['id'], specs[1]['id'], specs[-1]['id']],
                         ['gtceu:steam', 'gtceu:wood_gas', 'gtceu:coal_tar'])
        self.assertEqual([spec['id'] for spec in specs], ledger['fluid_materials'])
        self.assertEqual([spec['id'] for spec in specs if spec['block']],
                         ['gtceu:' + name for name in ('creosote', 'oil', 'heavy_oil', 'raw_oil', 'light_oil', 'natural_gas')])
        self.assertEqual(sum(spec['phase'] == 'gas' for spec in specs), 24)
        self.assertEqual(len(set(ledger['fluid_materials'])), len(specs))
        self.assertEqual([name for name in ledger['materials'] if name in ledger['fluid_materials']],
                         ledger['fluid_materials'])
        assets = 'resources/assets/gtceu/'
        generated_java = self.result['java/' + JAVA.removeprefix('src/main/java/') + 'common/data/GTMaterials.java']
        self.assertIn(b'.gas(new FluidBuilder().block().customStill())', generated_java)
        self.assertEqual(generated_java.count(b'.liquid(new FluidBuilder().block().customStill())'), 4)
        self.assertIn(b'.customStill().burnTime(6400)', generated_java)
        self.assertIn(b'.attribute(FluidAttributes.ACID)', generated_java)
        for spec in specs:
            name = spec['id'].split(':')[1]
            texture = spec['sprite'].split(':')[1]
            block_model = assets + f'models/block/{name}.json'
            self.assertEqual(block_model in self.result, spec['block'])
            self.assertEqual(assets + f'blockstates/{name}.json' in self.result, spec['block'])
            if spec['block']:
                self.assertEqual(json.loads(self.result[block_model])['textures']['particle'], spec['sprite'])
            self.assertIn(assets + 'textures/' + texture + '.png', self.result)
            bucket = json.loads(self.result[assets + f'models/item/{name}_bucket.json'])
            overlay = bucket['textures']['layer1'].split(':')[1]
            self.assertTrue((REPO / f'fabric/src/main/resources/assets/gtceu/textures/{overlay}.png').is_file())

    def test_unsupported_fluid_forms_fail_closed(self):
        for body in ('.fluid().dust()', '.gas().liquid(new FluidBuilder())', '.plasma()',
                     '.liquid(new FluidBuilder().disableBucket())', '.fluid().components(A, 1, B, 2)',
                     '.gas(new FluidBuilder().temperature(0))', '.gas(new FluidBuilder().block().block())'):
            with self.subTest(body=body), self.assertRaises(Reject):
                fluid_spec('not_admitted', body)

    def test_native_head_index_and_worktree_are_guarded(self):
        path = JAVA + 'common/data/GTMaterials.java'
        with tempfile.TemporaryDirectory() as temp:
            # A standalone index and sparse temporary worktree, with read-only access to the real objects.
            test = Path(temp)
            objects = subprocess.check_output(['git', '-C', REPO, 'rev-parse', '--path-format=absolute',
                                              '--git-common-dir'], text=True).strip()
            subprocess.run(['git', '-C', test, 'init', '-q'], check=True)
            (test / '.git/objects/info/alternates').write_text(objects + '/objects\n')
            git = ['git', '-C', test]
            subprocess.run([*git, 'update-ref', 'HEAD', PIN], check=True)
            subprocess.run([*git, 'read-tree', PIN], check=True)
            file = test / path
            file.parent.mkdir(parents=True)
            original = subprocess.check_output([*git, 'show', f'{PIN}:{path}'])
            mutated = original + b'\n// Unreviewed material change\n'
            file.write_bytes(mutated)
            with self.assertRaisesRegex(Reject, 'Native material input drift'):
                derive(test)
            subprocess.run([*git, 'add', '--', path], check=True, env={**os.environ, 'GIT_CONFIG_NOSYSTEM': '1'})
            file.write_bytes(original)
            with self.assertRaisesRegex(Reject, 'Native material input drift'):
                derive(test)
            subprocess.run([*git, 'read-tree', PIN], check=True)
            file.unlink()
            file.symlink_to(REPO / path)
            with self.assertRaises(Reject):
                derive(test)
