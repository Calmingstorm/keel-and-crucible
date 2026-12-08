#!/usr/bin/env python3
"""Verify a resolved artifact or fetch an exact, checksummed build input."""

import argparse
import hashlib
import json
from pathlib import Path
import shutil
from tempfile import NamedTemporaryFile
from urllib.request import urlopen

PINS = json.loads((Path(__file__).resolve().parents[1] / 'dependency-pins.json').read_text())


def verify(name, path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    actual = digest.hexdigest()
    if actual != PINS[name]['sha256']:
        raise ValueError(f'{path}: unapproved {name} SHA-256 {actual}')
    return actual


def fetch(name, path):
    if path.exists():
        return verify(name, path)
    path.parent.mkdir(parents=True, exist_ok=True)
    temp = None
    try:
        with urlopen(PINS[name]['url'], timeout=45) as source, NamedTemporaryFile(dir=path.parent, delete=False) as dest:
            temp = Path(dest.name)
            shutil.copyfileobj(source, dest)
        actual = verify(name, temp)
        temp.replace(path)
        return actual
    finally:
        if temp is not None:
            temp.unlink(missing_ok=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('operation', choices=('fetch', 'verify'))
    parser.add_argument('name', choices=sorted(PINS))
    parser.add_argument('path', type=Path)
    args = parser.parse_args()
    try:
        digest = {'fetch': fetch, 'verify': verify}[args.operation](args.name, args.path)
    except (OSError, ValueError) as exc:
        parser.exit(1, f'{exc}\n')
    print(f'{args.name} sha256={digest}')
