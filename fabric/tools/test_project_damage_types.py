import json
import tempfile
import unittest
from pathlib import Path

from project import REPO, check_output, git, publish, sha
from project_damage_types import DEFINITIONS, EXCLUDED, GENERATED, PIN, SOURCE, VANILLA_TAGS, derive, worktree_paths


class DamageTypeProjectionTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.files = derive(REPO)

    def test_native_data_and_ledger(self):
        ledger = json.loads(self.files['ledger.json'])
        self.assertEqual(ledger['native'], PIN)
        self.assertEqual(set(ledger['excluded']), EXCLUDED)
        self.assertEqual(ledger['outputs'], {name: sha(raw) for name, raw in self.files.items() if name != 'ledger.json'})
        self.assertEqual(len(ledger['inputs']), 24)  # Java, 16 definitions and 7 tags (including exclusions).
        for path, digest in ledger['inputs'].items():
            raw = git(REPO, 'cat-file', 'blob', f'{PIN}:{path}')
            self.assertEqual(sha(raw), digest)
            if path.startswith(GENERATED + '/'):
                output = path.removeprefix(GENERATED + '/')
                if output not in EXCLUDED:
                    self.assertEqual(self.files['resources/' + output], raw)
        resources = {name.removeprefix('resources/') for name in self.files if name.startswith('resources/')}
        self.assertEqual(len(resources), 20)
        self.assertEqual(sum(name.startswith(DEFINITIONS) for name in resources), 16)
        self.assertEqual({name for name in resources if name.startswith(VANILLA_TAGS)},
                         {VANILLA_TAGS + f'{name}.json' for name in
                          ('bypasses_armor', 'is_fire', 'is_lightning', 'wither_immune_to')})

    def test_static_keys_do_not_require_native_datagen(self):
        source = self.files['java/' + SOURCE.removeprefix('src/main/java/')]
        self.assertEqual(source.count(b'public static final ResourceKey<DamageType>'), 5)
        self.assertNotIn(b'BootstrapContext', source)
        self.assertNotIn(b'GTRegistries', source)

    def test_worktree_inventory_sees_local_additions(self):
        with tempfile.TemporaryDirectory() as temp:
            repo = Path(temp)
            extra = 'data/gtceu/damage_type/medical_condition/local.json'
            unrelated = 'data/gtceu/tags/block/local.json'
            for resource in (extra, unrelated):
                path = repo / GENERATED / resource
                path.parent.mkdir(parents=True, exist_ok=True)
                path.touch()
            self.assertEqual(worktree_paths(repo, GENERATED), {f'{GENERATED}/{extra}'})

    def test_publication_removes_stale_family_output(self):
        with tempfile.TemporaryDirectory() as temp:
            out = Path(temp) / 'projection'
            self.assertEqual(publish(out, self.files), 'generated')
            self.assertEqual(publish(out, self.files), 'unchanged')
            extra = out / 'resources' / next(iter(EXCLUDED))
            extra.parent.mkdir(parents=True)
            extra.write_text('{}')
            self.assertEqual(publish(out, self.files), 'generated')
            check_output(out, self.files)
