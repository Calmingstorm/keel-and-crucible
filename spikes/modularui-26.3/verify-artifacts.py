#!/usr/bin/env python3
"""Check the local spike package boundary before the runtime tests."""
import hashlib
import io
import json
import sys
import tomllib
from pathlib import Path
from zipfile import ZipFile


def verify(library, probe):
    with ZipFile(library) as lib, ZipFile(probe) as fixture:
        lib_names = set(lib.namelist())
        probe_names = set(fixture.namelist())
        assert {'LICENSE', 'SOURCE-NOTICE.md', 'licenses/GPL-3.0.txt', 'licenses/Apache-2.0.txt'} <= lib_names
        assert 'brachy/modularui/ModularUI.class' in lib_names
        assert 'brachy/modularui/widgets/ListWidget.class' in lib_names
        assert 'brachy/modularui/widgets/ItemDisplayWidget.class' in lib_names
        assert 'brachy/modularui/utils/Stencil.class' in lib_names
        assert any(p.startswith('assets/modularui/') and p.endswith('.png') for p in lib_names)
        for z, modid in [(lib, 'modularui'), (fixture, 'kc13probe')]:
            desc = tomllib.loads(z.read('META-INF/neoforge.mods.toml').decode())
            assert [m['modId'] for m in desc['mods']] == [modid]
            assert all(z.read(p)[:8] == bytes.fromhex('cafebabe00000045') for p in z.namelist() if p.endswith('.class'))
        assert 'net/calmingstorm/kc13probe/ProbeMod.class' in probe_names
        assert not any(p.startswith('brachy/modularui/') for p in probe_names)
        forbidden = ('net/calmingstorm/kc13probe/', 'brachy/modularui/test/', 'mezz/',
                     'com/ezylang/', 'net/minecraft/', 'net/neoforged/', 'net/targetedentropy/')
        assert not any(p.startswith(forbidden) for p in lib_names)
        mixin_conf = json.loads(lib.read('modularui.mixins.json'))
        for kind in ('client', 'mixins'):
            for mixin in mixin_conf[kind]:
                path = (mixin_conf['package'] + '.' + mixin).replace('.', '/') + '.class'
                assert path in lib_names, path
        metadata = json.loads(lib.read('META-INF/jarjar/metadata.json'))['jars']
        assert len(metadata) == 1 and metadata[0]['identifier'] == {'group': 'com.ezylang', 'artifact': 'EvalEx'}
        assert metadata[0]['version']['artifactVersion'] == '3.6.0'
        nested = metadata[0]['path']
        assert [p for p in sorted(lib_names) if p.endswith('.jar')] == [nested]
        with ZipFile(io.BytesIO(lib.read(nested))) as evalex:
            assert 'com/ezylang/evalex/Expression.class' in evalex.namelist()
    for path in (library, probe):
        print(f'{hashlib.sha256(path.read_bytes()).hexdigest()}  {path}')


if __name__ == '__main__':
    if len(sys.argv) != 3:
        raise SystemExit('usage: verify-artifacts.py <library.jar> <probe.jar>')
    verify(*map(Path, sys.argv[1:]))
