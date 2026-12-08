"""Verify the F09 profile rejects drift before replacing its reviewed output."""

import copy
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

from project import BUILD, FABRIC, REPO, Reject, derive, git, project, sha


PROFILE = FABRIC / 'profiles/fluid-storage.json'
ENGINE = FABRIC / 'tools/project.py'
TRANSFORM = FABRIC / 'tools/project_fluid_storage.py'
TRAIT = 'src/main/java/com/gregtechceu/gtceu/api/machine/trait/notifiable/NotifiableFluidTank.java'


class FluidProjectionTests(unittest.TestCase):
    def setUp(self):
        self.profile = json.loads(PROFILE.read_bytes())

    def test_ledger_and_transactional_projection(self):
        outputs = project(REPO, PROFILE.read_bytes())
        ledger = json.loads(outputs['ledger.json'])
        self.assertEqual(ledger['fluid_storage_projector_sha256'], sha(TRANSFORM.read_bytes()))
        self.assertEqual(ledger['commit'], self.profile['native_commit'])
        self.assertEqual(len(ledger['entries']), 6)
        self.assertEqual(len(outputs), 7)
        for entry in ledger['entries']:
            self.assertEqual(entry['source_sha256'], self.profile['entries'][entry['source']]['source_sha256'])
            self.assertEqual(entry['output_sha256'], sha(outputs[entry['output']]))
            self.assertTrue(all(rule.startswith('f02.') for rule in entry['rules']))
            self.assertNotIn(b'net.neoforged', outputs[entry['output']])
        trait = outputs[self.profile['entries'][TRAIT]['output']]
        self.assertIn(b'AdjacentTransfer.pushFluid(', trait)
        self.assertIn(b'AdjacentTransfer.pullFluid(', trait)
        self.assertIn(b'fabricDrainSlot', trait)
        self.assertNotIn(b'getMachine()', trait)

    def test_recipe_and_storage_projects_have_single_io_definition(self):
        recipes = project(REPO, (FABRIC / 'profiles/f08-recipes.json').read_bytes())
        storage = project(REPO, PROFILE.read_bytes())
        self.assertIn('java/com/gregtechceu/gtceu/api/capability/recipe/IO.java', recipes)
        self.assertEqual(set(recipes) & set(storage), {'ledger.json'})

    def test_rejects_unreviewed_digest_and_broken_anchor(self):
        pin = self.profile['native_commit']
        entry = self.profile['entries'][TRAIT]
        original = git(REPO, 'cat-file', 'blob', f'{pin}:{TRAIT}')
        changed = original.replace(b'public void exportToNearby(', b'public void changedExport(')
        self.assertNotEqual(original, changed)
        with self.assertRaisesRegex(Reject, 'UNREVIEWED_F02_SOURCE'):
            derive(TRAIT, changed, entry)
        with self.assertRaisesRegex(ValueError, 'F02_SLICE_ANCHOR: trait.adjacent-bridge'):
            derive(TRAIT, changed, entry | {'source_sha256': sha(changed)})

    def test_rejects_incomplete_profile(self):
        del self.profile['entries'][TRAIT]
        with self.assertRaisesRegex(Reject, 'INVALID_F02_CLOSURE'):
            project(REPO, json.dumps(self.profile).encode())

    def test_reproducible_and_rejection_does_not_touch_output(self):
        BUILD.mkdir(exist_ok=True)
        with tempfile.TemporaryDirectory(prefix='test-fluid-storage-', dir=BUILD) as folder:
            folder = Path(folder)
            first, second = folder / 'first', folder / 'second'
            command = [sys.executable, str(ENGINE), '--repo', str(REPO), '--profile', str(PROFILE)]

            def run(out, *args, seed='13'):
                return subprocess.run(command + ['--out', str(out), *args], capture_output=True, text=True,
                                      env=os.environ | {'PYTHONHASHSEED': seed}, check=False)

            def snapshot(path):
                return {p.relative_to(path): p.read_bytes() for p in path.rglob('*') if p.is_file()}

            for out, seed in ((first, '13'), (second, '27')):
                result = run(out, seed=seed)
                self.assertEqual(result.returncode, 0, result.stderr)
            expected = snapshot(first)
            self.assertEqual(expected, snapshot(second))
            result = run(first, '--commit', '0' * 40)
            self.assertEqual(result.returncode, 2, result.stderr)
            self.assertIn('PROFILE_PIN_MISMATCH', result.stderr)
            self.assertEqual(expected, snapshot(first))
            changed = copy.deepcopy(self.profile)
            changed['entries'][TRAIT]['source_sha256'] = '0' * 64
            invalid = folder / 'wrong-digest.json'
            invalid.write_text(json.dumps(changed))
            result = run(first, '--profile', str(invalid))
            self.assertEqual(result.returncode, 2, result.stderr)
            self.assertIn('UNREVIEWED_F02_SOURCE', result.stderr)
            self.assertEqual(expected, snapshot(first))
