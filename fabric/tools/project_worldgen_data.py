#!/usr/bin/env python3
"""Project native configured and placed features with registered dependencies."""

import argparse
import json
from pathlib import Path

from project import REPO, Reject, git, output_path, publish, read_regular, sha


NATIVE = 'd57b438ce119d802f69c3af4895a7d3d0fb80885'
FILES = {
    'data/gtceu/worldgen/configured_feature/raw_oil_sprout.json':
        '55a67a09e27fed8eb3dcd71aa6942e825b668da19166d5abcc371fefa7e4a6b3',
    'data/gtceu/worldgen/placed_feature/raw_oil_sprout.json':
        '696054c2d868fde05829966684248f77ad12293aad6575897436d0b5983af193',
}


def derive(repo):
    result = {}
    for relative, expected in FILES.items():
        path = f'src/generated/resources/{relative}'
        pinned = git(repo, 'cat-file', 'blob', f'{NATIVE}:{path}')
        if (sha(pinned) != expected
                or git(repo, 'ls-tree', 'HEAD', '--', path) != git(repo, 'ls-tree', NATIVE, '--', path)
                or git(repo, 'diff', '--cached', NATIVE, '--', path)
                or read_regular(repo, Path(path)) != pinned):
            raise Reject(f'Unreviewed native worldgen data drift: {path}')
        result['resources/' + relative] = pinned
    result['ledger.json'] = (json.dumps({'native': NATIVE, 'outputs': FILES}, indent=2) + '\n').encode()
    return result


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    try:
        print(f'Worldgen data projection: {publish(output_path(args.out), derive(REPO))}')
    except (Reject, OSError, ValueError) as exc:
        parser.exit(2, f'Worldgen data projection failed: {exc}\n')
