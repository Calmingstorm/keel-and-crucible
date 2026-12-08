#!/usr/bin/env python3
"""Verify the exact Fabric runtime, not Loom's flattened dev classpath."""

import argparse
from hashlib import sha256
from io import BytesIO
from pathlib import Path, PurePosixPath
from zipfile import BadZipFile, ZipFile

from check_jar import json_object, main_manifest, names, require
from pinned_inputs import verify

ROOT = Path(__file__).resolve().parents[1]
K_AND_C = 'gtceu'
MUI = 'modularui'
EVALEX = 'com_ezylang_evalex'
CONFIG = 'configuration'
API = 'fabric-api'
ENERGY = 'team_reborn_energy'
PLATFORM_IDS = {'minecraft', 'java', 'fabricloader'}


def inspect(jar, source, mods):
    files = names(jar)
    mod = json_object(jar, 'fabric.mod.json')
    mod_id, version = mod['id'], mod['version']
    require(mod_id not in PLATFORM_IDS, f'{source}: ships platform mod {mod_id}')
    provides = mod.get('provides', [])
    require(isinstance(provides, list), f'{source}: malformed provides array')
    for identity in [mod_id, *provides]:
        require(isinstance(identity, str) and identity, f'{source}: invalid mod ID or alias {identity!r}')
        require(identity not in mods and identity not in PLATFORM_IDS,
                f'duplicate mod ID or alias {identity}: {source} and {mods.get(identity)}')
        mods[identity] = source
    dependencies = mod.get('depends', {})
    require(isinstance(dependencies, dict), f'{source}: malformed dependencies')
    jars = mod.get('jars', [])
    require(isinstance(jars, list), f'{source}: malformed nested jar list')
    nested = set()
    for entry in jars:
        require(isinstance(entry, dict) and isinstance(entry.get('file'), str), f'{source}: malformed nested jar entry')
        path = entry['file']
        require(PurePosixPath(path).suffix == '.jar' and path in files and path not in nested,
                f'{source}: missing or repeated nested jar: {path}')
        nested.add(path)

    require({p for p in files if p.endswith('.jar')} == nested, f'{source}: undeclared nested jar')
    print(f'{source}: {mod_id}@{version}' + (f' provides={provides}' if provides else ''))
    results = {}
    for path in sorted(nested):
        with ZipFile(BytesIO(jar.read(path))) as child:
            child_info, _, child_results = inspect(child, f'{source}!/{path}', mods)
            results[path] = (child_info, child_results)
    return mod, files, results


def same_text(jar, path, file):
    require(jar.read(path) == file.read_bytes(), f'{path}: missing or mismatched license/notice')


def verify_install(kc, mui, config, config_pin, api, energy):
    verify(config_pin, config)
    verify('fabric-api', api)
    verify('team-reborn-energy', energy)
    ids = {}
    for path, expected_id in ((kc, K_AND_C), (mui, MUI), (config, CONFIG), (api, API), (energy, ENERGY)):
        with ZipFile(path) as jar:
            mod, files, children = inspect(jar, expected_id, ids)
            require(mod['id'] == expected_id, f'{path}: expected {expected_id}')
            if expected_id in (K_AND_C, MUI):
                require(main_manifest(jar).get('fabric-mapping-namespace') == 'intermediary', f'{path}: not a remapped jar')
                require(not any(p.startswith(('net/neoforged/', 'com/tterrag/registrate/', 'io/github/fabricators_of_create/'))
                                for p in files), f'{path}: shaded loader or Registrate/Porting Lib classes')
            if expected_id == K_AND_C:
                require(not children, 'K&C must not embed any libraries')
                require(mod['depends'].get(CONFIG) == '=3.1.1' and mod['depends'].get(MUI) == '>=3.3.1-kc.1 <3.3.2',
                        'K&C must require the tested Configuration and a compatible ModularUI Fabric port')
                require(mod['depends'].get(ENERGY) == '=4.1.0', 'K&C must require the tested Team Reborn Energy')
                require(not any(p.startswith(('brachy/modularui/', 'dev/toma/configuration/', 'com/ezylang/evalex/', 'team/reborn/energy/')) for p in files),
                        'K&C must not shade dependencies')
                same_text(jar, 'NOTICE-FABRIC', ROOT / 'NOTICE-FABRIC')
            if expected_id == MUI:
                require(mod['version'] == '3.3.1-kc.1' and mod['license'] == 'LGPL-3.0-only', 'wrong ModularUI version or license')
                require(mod.get('entrypoints') == {'main': ['brachy.modularui.ModularUI'],
                                                  'client': ['brachy.modularui.client.ModularUIClient']}, 'wrong ModularUI entrypoints')
                require('brachy/modularui/ModularUI.class' in files and 'modularui.mixins.json' in files and
                        'brachy/modularui/client/ModularUIClient.class' in files and 'modularui.fabric.accesswidener' in files,
                        'incomplete ModularUI implementation')
                require(not any(p.startswith(('kc/f01/', 'brachy/modularui/test/', 'dev/toma/configuration/')) or
                                p in {f'assets/modularui/{directory}/{name}.json' for directory in ('blockstates', 'models/item')
                                      for name in ('machine_block', 'test_block')}
                                for p in files), 'ModularUI ships a spike fixture, upstream test content or Configuration classes')
                for name in ('NOTICE', 'LICENSE', 'COPYING', 'licenses/EvalEx-Apache-2.0.txt'):
                    same_text(jar, name, ROOT / 'modularui' / name)
                require(len(children) == 1, 'ModularUI must embed only EvalEx')
                target, (child, leaves) = next(iter(children.items()))
                require(child['id'] == EVALEX and child['version'] == '3.6.0' and not leaves, 'unexpected EvalEx identity/children')
                with ZipFile(BytesIO(jar.read(target))) as evalex:
                    require('com/ezylang/evalex/Expression.class' in evalex.namelist(), 'nested EvalEx classes are absent')
                print(f'  nested EvalEx SHA-256 after Loom metadata injection: {sha256(jar.read(target)).hexdigest()}')
            if expected_id == CONFIG:
                require(mod['version'] == '3.1.1' and not children, 'wrong external Configuration version or unexpected nesting')
            if expected_id == API:
                require(mod['version'] == '0.116.19+1.21.1' and len(children) > 1, 'wrong external Fabric API runtime')
            if expected_id == ENERGY:
                require(mod['version'] == '4.1.0' and mod['license'] == 'MIT' and not children,
                        'wrong external Team Reborn Energy runtime')
                require('team/reborn/energy/api/EnergyStorage.class' in files and 'LICENSE' in files,
                        'incomplete Team Reborn Energy library')
    require(not any(name == 'registrate-fabric' or name.startswith('porting_lib_') for name in ids),
            'Registrate/Porting Lib is unexpectedly present')
    print(f'Fabric dependency graph passed: {len(ids)} mod IDs and aliases, no duplicates')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    for arg in ('kc', 'mui', 'configuration', 'fabric-api', 'energy'):
        parser.add_argument(f'--{arg}', required=True, type=Path)
    parser.add_argument('--configuration-pin', choices=('configuration-maven', 'configuration-modrinth'),
                        default='configuration-maven')
    args = parser.parse_args()
    try:
        verify_install(args.kc, args.mui, args.configuration, args.configuration_pin, args.fabric_api, args.energy)
    except (OSError, ValueError, KeyError, BadZipFile) as exc:
        parser.exit(1, f'Fabric dependency graph failed: {exc}\n')
