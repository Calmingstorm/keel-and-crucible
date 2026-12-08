import json
from pathlib import Path
import subprocess
import sys
from tempfile import TemporaryDirectory
import unittest

from diff_registry_snapshots import PHASES
from verify_lv_compressor_snapshots import BLOCK, ENTRIES, MACHINE, MACHINE_REGISTRY, TAGS, verify_run


def run_fixture(loader):
    run = {}
    for phase, reload_count in PHASES.items():
        entries = ENTRIES | ({MACHINE_REGISTRY: MACHINE} if loader == 'neoforge' else {})
        registries = {registry: {'entries': [{'id': key, 'bound': True, 'raw_id': 20 if loader == 'fabric' else 100}],
                                 'tags': {}}
                      for registry, key in entries.items()}
        for _, tag in TAGS:
            registries[BLOCK]['tags'][tag] = [MACHINE] if loader == 'fabric' else ['gtceu:mv_compressor', MACHINE]
        run[phase] = {'schema': 1, 'loader': loader, 'phase': phase, 'reload_count': reload_count, 'run_id': loader,
                      'loaded_mods': ['minecraft', 'gtceu', 'fabricloader' if loader == 'fabric' else loader],
                      'enabled_packs': ['vanilla'], 'registries': registries}
    return run


class LvCompressorSnapshotsTest(unittest.TestCase):
    def test_only_scoped_membership_and_entries_must_match(self):
        self.assertEqual(verify_run(run_fixture('fabric'), 'fabric'), [])
        self.assertEqual(verify_run(run_fixture('neoforge'), 'neoforge'), [])

    def test_reports_missing_unbound_duplicate_and_extra_in_each_phase(self):
        run = run_fixture('fabric')
        run['cold']['registries'].pop('minecraft:recipe_serializer')
        run['cold']['registries']['minecraft:item']['entries'][0]['bound'] = False
        run['reload']['registries'][BLOCK]['tags']['c:mineable/wrench'] = [MACHINE, MACHINE]
        run['restored']['registries'][BLOCK]['tags'].pop('gtceu:mineable/pickaxe_or_wrench')
        run['restored']['registries'][BLOCK]['tags']['minecraft:mineable/pickaxe'] = [MACHINE]
        self.assertEqual(verify_run(run, 'fabric'), [
            f'fabric/cold/minecraft:item: missing bound {MACHINE}',
            'fabric/cold/minecraft:recipe_serializer: missing bound gtceu:compressor',
            f'fabric/reload/{BLOCK}/c:mineable/wrench: expected 1 occurrence(s) of {MACHINE}, got 2',
            f'fabric/restored/{BLOCK}/gtceu:mineable/pickaxe_or_wrench: expected 1 occurrence(s) of {MACHINE}, got 0',
            f'fabric/restored/{BLOCK}/minecraft:mineable/pickaxe: expected 0 occurrence(s) of {MACHINE}, got 1',
        ])

    def test_native_definition_must_be_real(self):
        run = run_fixture('neoforge')
        run['restored']['registries'].pop(MACHINE_REGISTRY)
        self.assertEqual(verify_run(run, 'neoforge'), [f'neoforge/restored/{MACHINE_REGISTRY}: missing bound {MACHINE}'])

    def test_cli_statuses_and_same_jvm_requirement(self):
        with TemporaryDirectory() as directory:
            fabric, native = (Path(directory) / name for name in ('fabric', 'neoforge'))
            for path in (fabric, native):
                path.mkdir()
                for phase, snapshot in run_fixture(path.name).items():
                    (path / f'{phase}.json').write_text(json.dumps(snapshot), encoding='utf-8')
            command = [sys.executable, str(Path(__file__).with_name('verify_lv_compressor_snapshots.py')),
                       '--fabric', str(fabric), '--native', str(native)]
            self.assertEqual(subprocess.run(command, capture_output=True).returncode, 0)
            path = fabric / 'restored.json'
            snapshot = run_fixture('fabric')['restored']
            snapshot['registries'].pop(BLOCK)
            path.write_text(json.dumps(snapshot), encoding='utf-8')
            self.assertEqual(subprocess.run(command, capture_output=True).returncode, 1)
            snapshot['run_id'] = 'another-jvm'
            path.write_text(json.dumps(snapshot), encoding='utf-8')
            self.assertEqual(subprocess.run(command, capture_output=True).returncode, 2)
