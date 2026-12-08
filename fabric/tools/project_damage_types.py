#!/usr/bin/env python3
"""Project the pinned native F08 damage_type family for Fabric."""

import argparse
import json
from pathlib import Path

from project import REPO, Reject, git, git_records, output_path, publish, read_regular, sha, tree


PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
SOURCE = 'src/main/java/com/gregtechceu/gtceu/common/data/GTDamageTypes.java'
SOURCE_SHA = '434659626c8f5280365dc5881416ed40c356d1a0e4491b20a5664cc1ee7d018e'
GENERATED = 'src/generated/resources'
ROOTS = (GENERATED, 'src/main/resources')
DEFINITIONS = 'data/gtceu/damage_type/'
VANILLA_TAGS = 'data/minecraft/tags/damage_type/'
NEOFORGE_TAGS = 'data/neoforge/tags/damage_type/'
EXCLUDED = {NEOFORGE_TAGS + f'{name}.json' for name in ('is_environment', 'is_physical', 'is_poison')}


def family_path(path):
    parts = path.split('/')
    return (len(parts) >= 3 and parts[0] == 'data'
            and (parts[2] == 'damage_type' or parts[2:4] == ['tags', 'damage_type']))


def worktree_paths(repo, root):
    """Include untracked and ignored resources; never follow symlinks in the family."""
    data = repo / root / 'data'
    if data.resolve() != data:
        raise Reject(f'Symlink in damage_type resource root: {data}')
    found = set()

    def collect(path):
        if path.is_symlink() or not path.is_dir():
            if path.exists() or path.is_symlink():
                found.add(path.relative_to(repo).as_posix())
        else:
            for child in path.iterdir():
                collect(child)

    if data.exists():
        for namespace in data.iterdir():
            if namespace.is_symlink() or (namespace / 'tags').is_symlink():
                raise Reject(f'Symlink in damage_type namespace: {namespace}')
            collect(namespace / 'damage_type')
            collect(namespace / 'tags/damage_type')
    return found


def inventory(repo):
    def filter_paths(paths):
        return {path for path in paths if any(path.startswith(root + '/')
                and family_path(path[len(root) + 1:]) for root in ROOTS)}

    def committed(revision):
        return filter_paths(path for path, _ in git_records(repo, 'ls-tree', '-rz', revision, '--', *ROOTS))

    expected = committed(PIN)
    index = git(repo, 'ls-files', '-z', '--', *ROOTS).decode().split('\0')
    for source, actual in (
        ('HEAD', committed('HEAD')),
        ('index', filter_paths(index)),
        ('worktree', set().union(*(worktree_paths(repo, root) for root in ROOTS))),
    ):
        if actual != expected:
            raise Reject(f'Native damage_type inventory drift ({source}): '
                         f'added {sorted(actual - expected)}, missing {sorted(expected - actual)}')
    if any(not path.startswith(GENERATED + '/') for path in expected):
        raise Reject('Unreviewed non-generated damage_type resource')
    return sorted(path[len(GENERATED) + 1:] for path in expected)


def project_keys(raw):
    if sha(raw) != SOURCE_SHA:
        raise Reject('Native GTDamageTypes changed; review the static key projection')
    text = raw.decode()
    # The native bootstrap is datagen only. Leave the actual keys, but let the
    # vanilla dynamic registry load their values from the packaged data.
    start = text.index('    public static void bootstrap(')
    end = text.index('    private static ResourceKey<DamageType> create(', start)
    text = text[:start] + text[end:]
    for simple in ('MedicalCondition', 'GTRegistries', 'BootstrapContext', 'DamageEffects', 'DamageScaling'):
        line, = (line for line in text.splitlines() if line.startswith('import ') and line.endswith(f'.{simple};'))
        text = text.replace(line + '\n', '')
    text = text.replace('import com.gregtechceu.gtceu.GTCEu;',
                        'import com.gregtechceu.gtceu.fabric.registry.FabricRegistryBootstrap;')
    text = text.replace('GTCEu.id(path)', 'FabricRegistryBootstrap.id(path)')
    return (f'// Projected from {SOURCE}; LGPL-3.0, see LICENSE.\n' + text).encode()


def derive(repo):
    inputs = {}

    def native(path):
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{path}')
        if (tree(repo, 'HEAD', (path,)) != tree(repo, PIN, (path,))
                or git(repo, 'diff', '--cached', PIN, '--', path)
                or read_regular(repo, Path(path)) != raw):
            raise Reject(f'Native damage_type input drift: {path}')
        inputs[path] = sha(raw)
        return raw

    paths = inventory(repo)
    definitions = {path for path in paths if path.startswith(DEFINITIONS)}
    tags = {VANILLA_TAGS + f'{name}.json' for name in
            ('bypasses_armor', 'is_fire', 'is_lightning', 'wither_immune_to')}
    if len(definitions) != 16 or set(paths) != definitions | tags | EXCLUDED:
        raise Reject('Unreviewed pinned damage_type inventory')

    result = {'java/' + SOURCE.removeprefix('src/main/java/'): project_keys(native(SOURCE))}
    for name in paths:
        raw = native(f'{GENERATED}/{name}')
        if name not in EXCLUDED:
            result['resources/' + name] = raw
    ledger = {
        'native': PIN,
        'inputs': inputs,
        'outputs': {path: sha(raw) for path, raw in result.items()},
        'excluded': dict.fromkeys(sorted(EXCLUDED), 'NeoForge convention tag; no ported consumer contract'),
    }
    result['ledger.json'] = (json.dumps(ledger, indent=2, sort_keys=True) + '\n').encode()
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        results = derive(REPO)
        print(f'Damage type projection: {publish(output_path(args.out), results)} {len(results) - 1} outputs')
    except (Reject, ValueError, OSError) as exc:
        parser.exit(2, f'Damage type projection failed: {exc}\n')
