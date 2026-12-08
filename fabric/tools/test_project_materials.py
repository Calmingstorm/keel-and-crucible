import json
import os
import subprocess
import tempfile
import unittest
from pathlib import Path

from project import REPO, Reject
from project_materials import DECLARATION, FAMILIES, JAVA, PIN, Unsupported, derive, material_spec, select_materials


class MaterialProjectionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.result = derive(REPO)
        cls.ledger = json.loads(cls.result['ledger.json'])
        cls.java = cls.result['java/' + JAVA.removeprefix('src/main/java/') + 'common/data/GTMaterials.java'].decode()

    def test_pinned_declarations_are_unmodified_and_accounted_for(self):
        native = {}
        for family in FAMILIES:
            source = subprocess.check_output(['git', '-C', REPO, 'show',
                                              f'{PIN}:{JAVA}common/data/materials/{family}.java'], text=True)
            for field, name, body in DECLARATION.findall(source):
                native['gtceu:' + name] = (field, name, body)
        materials, exclusions = self.ledger['materials'], self.ledger['excluded_materials']
        self.assertEqual(len(native), 657)
        self.assertEqual(len(materials), 306)
        self.assertEqual(materials, [key for key in native if key not in exclusions])
        self.assertEqual(set(native), set(materials) | exclusions.keys())
        for key in materials:
            field, name, body = native[key]
            with self.subTest(key=key):
                if key == 'gtceu:lead':
                    self.assertIn('.ore()', body)
                    self.assertIn('builder.ingot(1).liquid(new FluidBuilder().temperature(600))'
                                  '.color(0x7e6f82).secondaryColor(0x290633).element(GTElements.Pb).rawOre()', self.java)
                else:
                    self.assertIn(f' {field} = material("{name}", builder -> builder{body});', self.java)
        self.assertIn('.components(Hydrogen, 2, Oxygen, 1)', native['gtceu:steam'][2])
        self.assertEqual(self.ledger['material_properties']['gtceu:lead'], ['dust', 'fluid', 'ingot', 'raw'])
        self.assertIn('unsupported .hazard(', exclusions['gtceu:arsenic']['reason'])
        self.assertIn('milk fluid binding unavailable', exclusions['gtceu:milk']['reason'])
        self.assertEqual(self.ledger['material_properties']['gtceu:actinium'], ['empty'])
        self.assertEqual(sum(props == ['empty'] for props in self.ledger['material_properties'].values()), 49)

    def test_projection_has_closed_assets_and_order(self):
        ledger = self.ledger
        self.assertEqual(ledger['prefixes'], ['gtceu:' + p for p in ('raw', 'ingot', 'gem', 'chipped_gem', 'flawed_gem',
                         'flawless_gem', 'exquisite_gem', 'small_dust', 'tiny_dust', 'dust', 'block')])
        self.assertEqual(len(set(ledger['items'])), 244)
        self.assertEqual(len(set(ledger['member_tags'])), 249)
        self.assertEqual(ledger['items'][:3], ['gtceu:raw_lead', 'gtceu:antimony_ingot', 'gtceu:bismuth_ingot'])
        self.assertIn('gtceu:lead_ingot', ledger['items'])
        masks = json.loads(self.result['resources/data/gtceu/tags/gtceu/tag_prefix/skin_contact_trigger.json'])
        self.assertEqual(set(masks['values']), {'gtceu:small_dust', 'gtceu:tiny_dust', 'gtceu:dust'})
        for item in ledger['items']:
            self.assertNotIn('resources/assets/gtceu/models/item/' + item.split(':')[1] + '.json', self.result)
        parents = {path: raw for path, raw in self.result.items()
                   if path.startswith('resources/assets/gtceu/models/item/material_sets/')}
        self.assertTrue(parents)
        for raw in parents.values():
            model = json.loads(raw)
            for texture in model.get('textures', {}).values():
                self.assertIn('resources/assets/gtceu/textures/' + texture.split(':')[1] + '.png', self.result)
            if model['parent'].startswith('gtceu:'):
                self.assertIn('resources/assets/gtceu/models/' + model['parent'].split(':')[1] + '.json', self.result)

    def test_prefix_replacement_changes_tag_not_other_prefix_assets(self):
        for field, name, item in (('Glowstone', 'glowstone', 'glowstone_dust'), ('Bone', 'bone', 'bone_meal')):
            with self.subTest(name=name):
                self.assertIn(f'GTTagPrefixes.dust.get().setIgnored({field}, Items.{item.upper()});', self.java)
                self.assertEqual(self.ledger['member_items']['c:dusts/' + name], 'minecraft:' + item)
                self.assertNotIn('gtceu:' + name + '_dust', self.ledger['items'])
                self.assertIn('gtceu:small_' + name + '_dust', self.ledger['items'])
                self.assertIn('gtceu:tiny_' + name + '_dust', self.ledger['items'])
        self.assertIn('GTTagPrefixes.block.get().setIgnored(Glowstone, Blocks.GLOWSTONE);', self.java)
        self.assertIn('GTTagPrefixes.block.get().modifyMaterialAmount(Glowstone, 4);', self.java)
        self.assertIn({'material': 'gtceu:bone', 'ignored': ['minecraft:bone_block']}, self.ledger['storage_modifications'])
        self.assertIn('ordered storage replacements', self.ledger['excluded_materials']['gtceu:concrete']['reason'])

    def test_native_fluid_declarations_and_assets(self):
        ledger = self.ledger
        specs = ledger['fluid_specs']
        self.assertEqual(len(specs), 204)
        self.assertEqual(len({spec['id'] for spec in specs}), len(specs))
        for name in ('oxygen', 'helium'):
            rows = [spec for spec in specs if spec['material'] == 'gtceu:' + name]
            self.assertEqual([row['id'] for row in rows], [f'gtceu:{name}', f'gtceu:liquid_{name}', f'gtceu:{name}_plasma'])
            self.assertEqual([row['phase'] for row in rows], ['gas', 'liquid', 'plasma'])
            self.assertEqual([row['primary'] for row in rows], [True, False, False])
            self.assertEqual(rows[1]['translation'], 'gtceu.fluid.liquid_generic')
        self.assertEqual(next(spec for spec in specs if spec['id'] == 'gtceu:liquid_oxygen')['color'], 0x6688DD)
        self.assertEqual(next(spec for spec in specs if spec['id'] == 'gtceu:cracked_bauxite_slurry')['temperature'], 775)
        self.assertEqual([spec['id'] for spec in specs if spec['block']],
                         ['gtceu:' + name for name in ('creosote', 'oil', 'heavy_oil', 'raw_oil', 'light_oil', 'natural_gas')])
        self.assertEqual({phase: sum(s['phase'] == phase for s in specs) for phase in ('gas', 'liquid', 'plasma')},
                         {'gas': 52, 'liquid': 148, 'plasma': 4})
        self.assertEqual(len(ledger['fluid_materials']), 200)
        self.assertEqual({spec['material'] for spec in specs + ledger['fluid_aliases']}, set(ledger['fluid_materials']))
        self.assertEqual([spec['id'] for spec in ledger['fluid_aliases']], ['minecraft:water', 'minecraft:lava'])
        assets = 'resources/assets/gtceu/'
        self.assertIn('.gas(new FluidBuilder().block().customStill())', self.java)
        self.assertEqual(self.java.count('.liquid(new FluidBuilder().block().customStill())'), 4)
        self.assertIn('.customStill().burnTime(6400)', self.java)
        self.assertIn('.attribute(FluidAttributes.ACID)', self.java)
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

    def test_gem_scope_and_ordered_post_edits(self):
        ledger = self.ledger
        self.assertEqual({material for material, props in ledger['material_properties'].items() if 'gem' in props},
                         {'gtceu:coke', 'gtceu:sugar', 'gtceu:wax', 'gtceu:charcoal'})
        self.assertEqual(ledger['optional_low_quality_gem_items'], ['gtceu:' + name for name in
                         ('chipped_coke_gem', 'chipped_sugar_gem', 'flawed_coke_gem', 'flawed_sugar_gem')])
        gem_tags = {tag: item for tag, item in ledger['member_items'].items() if 'gems/' in tag}
        self.assertEqual(len(gem_tags), 10)
        self.assertEqual(gem_tags['c:gems/charcoal'], 'minecraft:charcoal')
        self.assertEqual(gem_tags['c:gems/wax'], 'minecraft:honeycomb')
        self.assertEqual(gem_tags['c:gems/sugar'], 'gtceu:sugar_gem')
        self.assertEqual(ledger['member_items']['c:dusts/sugar'], 'minecraft:sugar')
        for material, alias in [('Wax', 'HONEYCOMB'), ('Charcoal', 'CHARCOAL')]:
            calls = [f'gem.get().setIgnored({material}, Items.{alias})'] + [
                f'{p}.get().setIgnored({material})' for p in ('gemChipped', 'gemFlawed', 'gemFlawless', 'gemExquisite')]
            offsets = [self.java.index('GTTagPrefixes.' + call + ';') for call in calls]
            self.assertEqual(offsets, sorted(offsets))
        self.assertEqual(len(ledger['prefix_suppressions']), 10)

    def test_unsupported_builder_forms_fail_closed(self):
        for body in ('.liquid().fluid()', '.gas().primaryFluidKey(FluidStorageKeys.PLASMA)',
                     '.liquid(new FluidBuilder().disableBucket())', '.gas(new FluidBuilder().temperature(0))',
                     '.gas(new FluidBuilder().block().block())', '.fluid().flags(NOT_SUPPORTED)',
                     '.liquid(new FluidBuilder().state(FluidState.GAS))'):
            with self.subTest(body=body), self.assertRaises(Unsupported):
                material_spec(body, set(), {}, set())

    def test_dependency_and_parse_failures_are_distinct(self):
        native = [('Family', '''
        A = REGISTRATE.material("a", builder -> builder.gem());
        B = REGISTRATE.material("b", builder -> builder.fluid().components(A, 1));
        C = REGISTRATE.material("c", builder -> builder.dust());
        ''')]
        admitted, excluded = select_materials(native, set(), {}, set())
        self.assertEqual(list(admitted), ['C'])
        self.assertEqual({k: v['reason'] for k, v in excluded.items()},
                         {'gtceu:a': 'unsupported .gem()', 'gtceu:b': 'unbound components: A'})
        bad = [('Family', native[0][1].replace('components(A, 1)', 'components(Unknown, 1)'))]
        with self.assertRaisesRegex(Reject, 'Unknown native component'):
            select_materials(bad, set(), {}, set())
        bad = [('Family', native[0][1].replace('builder -> builder.gem()', 'Other::build'))]
        with self.assertRaisesRegex(Reject, 'scan disagrees'):
            select_materials(bad, set(), {}, set())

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
