#!/usr/bin/env python3
"""Stage exact stock K&C models/sprites and only remap fixture blockstate bindings."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import zipfile

HERE = Path(__file__).resolve().parent
NATIVE = Path('/home/odin/projects/kc-f03-render/native-reference/game/mods/keel-and-crucible-1.21.1-8.0.0-kc.4.jar')
NATIVE_SHA256 = 'e3643a09daef52149c331d50088a2641def6602bee3404f45e1cca14b3aebeff'
GT = 'assets/gtceu/'
FIX = 'assets/kc_f07_test/'
FIXTURE_BLOCKS = {
    'casing': ('heatproof_machine_casing', {'': ''}),
    'coil': ('cupronickel_coil_block', {'active=false': 'active=false', 'active=true': 'active=true'}),
    'input': ('mv_input_bus', {'': 'facing=north'}),
    'output': ('mv_output_bus', {'': 'facing=north'}),
    'energy': ('mv_energy_input_hatch', {'': 'facing=south'}),
    'maintenance': ('auto_maintenance_hatch', {'': 'facing=south'}),
    'muffler': ('lv_muffler_hatch', {'': 'facing=up'}),
    'ebf': ('electric_blast_furnace', {'': 'facing=north,upwards_facing=up'}),
    'tank': ('iv_quantum_tank', {'': 'facing=north,upwards_facing=up'}),
    'pipe': ('normal_duct_pipe', {'': ''}),
}
FIXTURE_ITEMS = {'ebf': 'electric_blast_furnace', 'pipe': 'normal_duct_pipe', 'facade': 'facade_cover'}
EXTRA_SPRITES = ['block/cover/cover_back_plate', 'block/cover/shutter',
                 'block/material_sets/fluid/liquid', 'block/material_sets/powder/fluid']


def sha(data):
    return hashlib.sha256(data).hexdigest()


def stage(native, out):
    with native.open('rb') as jar_file:
        if hashlib.file_digest(jar_file, 'sha256').hexdigest() != NATIVE_SHA256:
            raise ValueError('Reference is not the F03 packaged K&C release')
    packed = {}
    with zipfile.ZipFile(native) as z:
        names = set(z.namelist())

        def include(path):
            if path in packed:
                return
            packed[path] = data = z.read(path)
            if path.endswith('.json') or path.endswith('.mcmeta'):
                references(json.loads(data))

        def references(value):
            if isinstance(value, dict):
                for child in value.values():
                    references(child)
            elif isinstance(value, list):
                for child in value:
                    references(child)
            elif isinstance(value, str) and re.fullmatch(r'gtceu:(block|item)/[a-z0-9/_.-]+', value):
                path = value.removeprefix('gtceu:')
                for candidate in (f'{GT}models/{path}.json', f'{GT}textures/{path}.png', f'{GT}textures/{path}.png.mcmeta'):
                    if candidate in names:
                        include(candidate)

        for alias, (stock, variants) in FIXTURE_BLOCKS.items():
            native_state = json.loads(z.read(f'{GT}blockstates/{stock}.json'))
            selected = {now: native_state['variants'][old] for now, old in variants.items()}
            references(selected)
            packed[f'{FIX}blockstates/{alias}.json'] = (json.dumps({'variants': selected}, indent=2) + '\n').encode()
        for alias, stock in FIXTURE_ITEMS.items():
            model = f'models/item/{stock}.json'
            include(GT + model)
            packed[f'{FIX}models/item/{alias}.json'] = packed[GT + model]
        for sprite in EXTRA_SPRITES:
            include(f'{GT}textures/{sprite}.png')
            references('gtceu:' + sprite)
        fixture_assets = HERE / 'f07-client-companion/src/main/resources' / FIX
        for path in fixture_assets.rglob('*.json'):
            references(json.loads(path.read_bytes()))
        for name in ['LICENSE', 'COPYING', 'NOTICE']:
            include(name)
        for name in sorted(names):
            if name.startswith('licenses/') and not name.endswith('/'):
                include(name)

    manifest = {'native_sha256': NATIVE_SHA256, 'stock': {p: sha(d) for p, d in sorted(packed.items()) if not p.startswith(FIX)},
                'fixture_bindings': FIXTURE_BLOCKS}
    packed['f07-native-assets.json'] = (json.dumps(manifest, indent=2) + '\n').encode()
    out.mkdir(parents=True, exist_ok=False)
    for rel, data in packed.items():
        path = out / rel
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
    print(f'Staged {len(manifest["stock"])} verified release assets and {len(FIXTURE_BLOCKS)} fixture blockstate bindings into {out}')


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--native', type=Path, default=NATIVE)
    p.add_argument('--out', type=Path, required=True)
    opts = p.parse_args()
    stage(opts.native, opts.out)
