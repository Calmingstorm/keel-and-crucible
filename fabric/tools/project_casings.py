#!/usr/bin/env python3
"""Project the pinned vanilla-block subset of the native GTBlocks declarations."""

import argparse
import json
import re
from pathlib import Path

from project import REPO, Reject, git, output_path, publish, read_regular, sha


PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
SOURCE = 'src/main/java/com/gregtechceu/gtceu/common/data/GTBlocks.java'
SOURCE_SHA = '601378538e2db23f00fab9d6dad9a690d479d8e1fda8fa504000a03fcc9b055a'
GENERATED = 'src/generated/resources/'
MAIN = 'src/main/resources/'
TAG_PATHS = (
    'data/gtceu/tags/block/mineable/pickaxe_or_wrench.json',
    'data/c/tags/block/mineable/wrench.json',
    'data/minecraft/tags/block/mineable/pickaxe.json',
    'data/minecraft/tags/block/mineable/axe.json',
)
DECLARATION = re.compile(
    r'public static final BlockEntry<Block> (\w+) = '
    r'(create(?:SidedCasingBlock|BrickCasingBlock|CasingBlock|SteamCasing))\(\s*"([a-z_]+)",\s*'
    r'(?:GTCEu\.id\("[a-z0-9_/]+"\)|"[a-z_]+")\);')
PUMP = re.compile(r'public static final BlockEntry<Block> (CASING_PUMP_DECK) = REGISTRATE\s*'
                  r'\.block\("(pump_deck)", Block::new\)')
EXPECTED = {'createSidedCasingBlock': 1, 'createBrickCasingBlock': 2, 'createCasingBlock': 53,
            'createSteamCasing': 4, 'pumpDeck': 1}


def derive(repo):
    inputs = {}

    def native(path):
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{path}')
        if (git(repo, 'ls-tree', 'HEAD', '--', path) != git(repo, 'ls-tree', PIN, '--', path)
                or git(repo, 'diff', '--cached', PIN, '--', path)
                or read_regular(repo, Path(path)) != raw):
            raise Reject(f'Native casing input drift: {path}')
        inputs[path] = sha(raw)
        return raw

    source = native(SOURCE)
    if sha(source) != SOURCE_SHA:
        raise Reject('Native GTBlocks changed; review the runtime builder and assets against it')
    text = source.decode()
    rows = [(m.start(), *m.groups()) for m in DECLARATION.finditer(text)]
    pump, = PUMP.finditer(text)
    rows.append((pump.start(), pump[1], 'pumpDeck', pump[2]))
    rows.sort()
    if {name: sum(row[2] == name for row in rows) for name in EXPECTED} != EXPECTED:
        raise Reject('Unexpected casing declaration inventory')
    paths = {path for _, _, _, path in rows}
    if len(paths) != len(rows):
        raise Reject('Duplicate casing path')
    result = {}

    def as_json(value):
        return (json.dumps(value, indent=2, ensure_ascii=False) + '\n').encode()

    lines = [f'// Projected from {SOURCE}; LGPL-3.0, see LICENSE.',
             'package com.gregtechceu.gtceu.common.data;', '',
             'import com.gregtechceu.gtceu.fabric.registry.FabricCasings;', '',
             'public final class GTCasingBlocks {', '    private GTCasingBlocks() {}', '']
    for _, field, factory, path in rows:
        lines.append(f'    public static final FabricCasings.BlockAndItem {field} = '
                     f'FabricCasings.{factory}("{path}");')
    lines += ['', '    public static void init() {}', '}', '']
    result['java/com/gregtechceu/gtceu/common/data/GTCasingBlocks.java'] = '\n'.join(lines).encode()

    for _, _, _, path in rows:
        for folder in ('blockstates', 'models/block', 'models/item'):
            name = f'assets/gtceu/{folder}/{path}.json'
            raw = native(GENERATED + name)
            result['resources/' + name] = raw
            if folder == 'models/block':
                model = json.loads(raw)
                if model['parent'] not in ('minecraft:block/cube_all', 'minecraft:block/cube_bottom_top'):
                    raise Reject(f'Unreviewed casing model parent: {name}')
                for texture in model['textures'].values():
                    if not texture.startswith('gtceu:block/casings/'):
                        raise Reject(f'Unreviewed casing texture reference: {texture}')
                    file = 'assets/gtceu/textures/' + texture.split(':', 1)[1] + '.png'
                    if 'resources/' + file not in result:
                        result['resources/' + file] = native(MAIN + file)
        name = f'data/gtceu/loot_table/blocks/{path}.json'
        result['resources/' + name] = native(GENERATED + name)

    # Until the rest of GTBlocks/Machines/material generators land, preserve the
    # native order and requiredness of the admitted members, not absent holders.
    admitted = {f'gtceu:{path}' for path in paths} | {'#gtceu:mineable/pickaxe_or_wrench'}
    for name in TAG_PATHS:
        tag = json.loads(native(GENERATED + name))
        if set(tag) != {'values'} or not all(isinstance(v, str) for v in tag['values']):
            raise Reject(f'Unreviewed native mining tag format: {name}')
        tag['values'] = [value for value in tag['values'] if value in admitted]
        if name == 'data/gtceu/tags/block/mineable/pickaxe_or_wrench.json':
            # Native MixinHelpers appends registered machines dynamically. Keep their native
            # relative order here; c:mineable/wrench already includes this tag.
            tag['values'].extend(('gtceu:lp_steam_compressor', 'gtceu:lv_compressor',
                                  'gtceu:lv_1a_energy_converter'))
        result['resources/' + name] = as_json(tag)

    # Keep the complete native locale so subsequent content does not have to
    # merge colliding partial locale files. Unused translations are inert.
    name = 'assets/gtceu/lang/en_us.json'
    result['resources/' + name] = native(GENERATED + name)
    result['ledger.json'] = as_json({'native': PIN, 'inputs': inputs,
                                    'outputs': {name: sha(raw) for name, raw in result.items()}})
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        results = derive(REPO)
        print(f'Casing projection: {publish(output_path(args.out), results)} {len(results) - 1} outputs')
    except (Reject, ValueError, KeyError, OSError) as exc:
        parser.exit(2, f'Casing projection failed: {exc}\n')
