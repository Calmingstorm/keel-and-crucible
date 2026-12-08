#!/usr/bin/env python3
"""Translate the dependency-closed vanilla compressor definitions from the pinned native builder calls."""

import argparse
import json
import re
from pathlib import Path

from project import REPO, Reject, check_pin, git, output_path, publish, read_regular, sha, tree

PIN = '93e4982064cb369933cf26fc85c82f5ae906ae30'
SOURCE = 'src/main/java/com/gregtechceu/gtceu/data/recipe/misc/VanillaStandardRecipes.java'
DEFINITIONS = ('blue_ice', 'bricks', 'clay', 'dripstone_block_from_pointed_dripstone', 'glowstone',
               'ice_from_snow', 'magma_block', 'mud_to_clay', 'nether_bricks', 'packed_ice', 'purpur_block',
               'red_sandstone', 'sandstone', 'slime_block', 'snowballs_to_snow')
STACK = re.compile(r'(?:new ItemStack\((?P<stack>(?:Blocks|Items)\.[A-Z_]+)(?:, (?P<inside>\d+))?\)'
                   r'(?:, (?P<outside>\d+))?|(?P<direct>(?:Blocks|Items)\.[A-Z_]+))')
CALL = re.compile(r'\.([A-Za-z]+)\((.*)\)')


def ingredient(expression):
    match = STACK.fullmatch(expression)
    if not match or (match['inside'] and match['outside']):
        raise Reject(f'Unsupported vanilla item stack: {expression}')
    item = (match['stack'] or match['direct']).split('.')[1].lower()
    count = int(match['inside'] or match['outside'] or 1)
    if not 1 <= count <= 64:
        raise Reject(f'Invalid compressor count: {count}')
    return {'content': {'count': count, 'ingredient': {'item': 'minecraft:' + item}}}


def translate(body):
    calls = {}
    for line in re.sub(r'\s*\n\s*', '', body).replace(').', ')\n.').splitlines():
        call = CALL.fullmatch(line)
        if call is None:
            raise Reject(f'Unsupported compressor builder expression: {line}')
        name, arg = call.groups()
        if name in calls or name not in {'duration', 'EUt', 'inputItems', 'outputItems', 'addMaterialInfo'}:
            raise Reject(f'Unsupported compressor builder method: {name}')
        calls[name] = arg
    required = {'duration', 'EUt', 'inputItems', 'outputItems'}
    if not required <= calls.keys() or calls.get('addMaterialInfo', 'true') != 'true':
        raise Reject(f'Missing compressor fields or unsupported material info: {calls}')
    voltage = 30 if calls['EUt'] == 'VA[LV]' else int(calls['EUt'])
    return {'type': 'gtceu:compressor', 'duration': int(calls['duration']),
            'inputs': {'gtceu:item': [ingredient(calls['inputItems'])]},
            'outputs': {'gtceu:item': [ingredient(calls['outputItems'])]},
            'tickInputs': {'gtceu:eu': [{'content': voltage}]}}


def derive(repo):
    check_pin(repo, PIN)
    raw = git(repo, 'cat-file', 'blob', f'{PIN}:{SOURCE}')
    if (sha(raw) != '2e3772974537579ed7a2d71ab053b46704955471deea905ea9d3b56553c60ae4'
            or tree(repo, 'HEAD', (SOURCE,)) != tree(repo, PIN, (SOURCE,))
            or git(repo, 'diff', '--cached', PIN, '--', SOURCE)
            or read_regular(repo, Path(SOURCE)) != raw):
        raise Reject('Native compressor source differs from the reviewed recipe definitions')
    rows = re.findall(r'COMPRESSOR_RECIPES\.recipeBuilder\("([a-z_0-9]+)"\)(.*?)\.save\(provider\);',
                      raw.decode(), re.S)
    output = {}
    for name, body in rows:
        if name not in DEFINITIONS:
            continue
        path = f'resources/data/gtceu/recipe/compressor/{name}.json'
        if path in output:
            raise Reject(f'Duplicate native compressor recipe: {name}')
        output[path] = (json.dumps(translate(body), indent=2) + '\n').encode()
    if len(output) != len(DEFINITIONS):
        raise Reject('Missing named native compressor definitions')
    output['ledger.json'] = (json.dumps({'native': PIN, 'source': SOURCE, 'sha256': sha(raw),
                                        'outputs': {path: sha(data) for path, data in sorted(output.items())}},
                                       indent=2) + '\n').encode()
    return output


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        output = derive(REPO)
        print(f'Compressor recipe projection: {publish(output_path(args.out), output)} {len(output) - 1} recipes')
    except (Reject, OSError, ValueError, KeyError) as error:
        parser.exit(2, f'Compressor recipe projection failed: {error}\n')
