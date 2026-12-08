#!/usr/bin/env python3
"""Project the native sound and dimension marker resources by their pinned Git blobs."""

import argparse
import json
import re
from pathlib import Path

from project import REPO, Reject, git, json_unique, output_path, publish, read_regular, sha


PIN = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
MAIN = 'src/main/resources/'
GENERATED = 'src/generated/resources/'
SOUNDS = 'src/main/java/com/gregtechceu/gtceu/common/data/GTSoundEntries.java'
MARKERS = 'src/main/java/com/gregtechceu/gtceu/common/data/GTDimensionMarkers.java'
GT = 'assets/gtceu/'


def derive(repo):
    inputs, result = {}, {}

    def native(path):
        raw = git(repo, 'cat-file', 'blob', f'{PIN}:{path}')
        if (git(repo, 'ls-tree', 'HEAD', '--', path) != git(repo, 'ls-tree', PIN, '--', path)
                or git(repo, 'diff', '--cached', PIN, '--', path)
                or read_regular(repo, Path(path)) != raw):
            raise Reject(f'Native static-family input drift: {path}')
        inputs[path] = sha(raw)
        return raw

    def resource(root, path):
        raw = native(root + path)
        result['resources/' + path] = raw
        return raw

    declared_sounds = re.findall(r'REGISTRATE\.sound\("([a-z_]+)"\)\.register\(\)', native(SOUNDS).decode())
    manifest = json_unique(resource(GENERATED, GT + 'sounds.json').decode())
    if len(declared_sounds) != 39 or set(declared_sounds) != set(manifest):
        raise Reject('Native sound names and resources no longer match')
    for name in declared_sounds:
        expected = {'sounds': [{'name': f'gtceu:{name}', 'type': 'file'}], 'subtitle': f'gtceu.subtitle.{name}'}
        if manifest[name] != expected:
            raise Reject(f'Unreviewed native sound definition: {name}')
        audio = resource(MAIN, GT + f'sounds/{name}.ogg')
        if not audio.startswith(b'OggS'):
            raise Reject(f'Not an Ogg stream: {name}')

    declared_markers = re.findall(r'= createMarker\("([a-z_]+)"\);', native(MARKERS).decode())
    if declared_markers != ['overworld', 'the_nether', 'the_end']:
        raise Reject('Unexpected dimension marker declaration order')
    for dimension in declared_markers:
        marker = dimension + '_marker'
        for folder in ('blockstates', 'models/block', 'models/item'):
            resource(GENERATED, GT + f'{folder}/{marker}.json')
        resource(GENERATED, f'data/gtceu/loot_table/blocks/{marker}.json')
        for side in ('down', 'east', 'north', 'south', 'up', 'west'):
            resource(MAIN, GT + f'textures/block/dim_markers/{dimension}/{side}.png')

    # The transfer/render adapter uses the same animated still and flow sprite as the native extension.
    for suffix in ('png', 'png.mcmeta'):
        resource(MAIN, GT + 'textures/block/fluids/fluid.potion.' + suffix)

    result['ledger.json'] = (json.dumps({'native': PIN, 'inputs': inputs,
                                        'outputs': {name: sha(raw) for name, raw in result.items()}},
                                       indent=2, sort_keys=True) + '\n').encode()
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', required=True, type=Path)
    args = parser.parse_args()
    try:
        results = derive(REPO)
        print(f'Static family assets: {publish(output_path(args.out), results)} {len(results) - 1} resources')
    except (Reject, ValueError, KeyError, OSError) as exc:
        parser.exit(2, f'Static family asset projection failed: {exc}\n')
