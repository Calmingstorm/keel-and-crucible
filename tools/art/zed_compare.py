#!/usr/bin/env python3
"""Read-only inventory of Zed-family raster matches; requires Pillow and NumPy."""

import argparse
from collections import defaultdict
import hashlib
from io import BytesIO
import json
from pathlib import Path
import subprocess

import numpy as np
from PIL import Image


def git(repo, *args):
    return subprocess.check_output(['git', '-C', str(repo), *args])


def tree(repo, rev, subtree):
    for entry in git(repo, 'ls-tree', '-rz', rev, '--', subtree).split(b'\0'):
        if entry and entry.lower().endswith(b'.png'):
            spec, name = entry.decode().split('\t', 1)
            yield name, spec.split()[-1]


def decode(repo, objects):
    args = ['git', '-C', str(repo), 'cat-file', '--batch']
    data = BytesIO(subprocess.run(args, input=''.join(x + '\n' for x in objects).encode(),
                                  stdout=subprocess.PIPE, check=True).stdout)
    for _ in objects:
        oid, kind, size = data.readline().decode().split()
        assert kind == 'blob'
        png = data.read(int(size))
        assert data.read(1) == b'\n'
        with Image.open(BytesIO(png)) as im:
            pic = np.asarray(im.convert('RGBA')).copy()
        pic[pic[:, :, 3] == 0] = 0  # ignore invisible RGB under erased pixels
        yield oid, pic


def digest(pic):
    return hashlib.sha256(bytes(str(pic.shape), 'ascii') + pic.tobytes()).hexdigest()


def level(pic):
    """Normalize each RGB channel independently, keeping alpha unchanged."""
    rgba = pic.astype('float32').reshape(-1, 4)
    out = np.zeros_like(rgba, dtype=np.uint8)
    out[:, 3] = rgba[:, 3]
    fg = rgba[:, 3] > 0
    if fg.any():
        p = rgba[fg, :3]
        lo, hi = p.min(axis=0), p.max(axis=0)
        out[fg, :3] = np.rint((p - lo) / np.maximum(hi - lo, 1) * 255)
    return out.reshape(pic.shape)


def pieces(pic):
    """Index the original canvas, aligned 16/32-pixel cells, and 2x NN siblings."""
    yield 'whole', pic
    h, w = pic.shape[:2]
    for n in (16, 32):
        if h % n == w % n == 0 and (h != n or w != n):
            for y in range(0, h, n):
                for x in range(0, w, n):
                    yield f'tile:{n}@{x},{y}', pic[y:y+n, x:x+n]
    if h % 2 == w % 2 == 0 and h >= 16 and w >= 16:
        small = pic[::2, ::2]
        if np.array_equal(small.repeat(2, axis=0).repeat(2, axis=1), pic):
            yield '2x-NN-downsample', small


def informative(pic):
    return len(np.unique(pic.reshape(-1, 4), axis=0)) >= 5 and np.count_nonzero(pic[:, :, 3]) >= 12


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument('--target', default='HEAD')
    p.add_argument('--source', action='append', nargs=3, metavar=('LABEL', 'REPO', 'REV'), required=True)
    p.add_argument('--history', action='store_true', help='index every reachable source snapshot')
    p.add_argument('--near', action='store_true', help='also compare similar same-sized normalized full rasters')
    p.add_argument('--target-path', action='append', default=[])
    p.add_argument('--output', type=Path, required=True)
    a = p.parse_args()
    exact, palette, similar = (defaultdict(list) for _ in range(3))
    counts = {}
    for label, repo, tip in a.source:
        revisions = git(repo, 'rev-list', tip).decode().split() if a.history else [tip]
        refs = defaultdict(dict)
        for rev in revisions:
            subtree = 'src' if label.startswith('legacy-') else 'assets'
            for name, oid in tree(repo, rev, subtree):
                refs[oid].setdefault(name, rev)
        counts[label] = {'revisions': len(revisions), 'unique_blobs': len(refs),
                         'paths': len({name for by_path in refs.values() for name in by_path})}
        for oid, pic in decode(repo, refs):
            for part, tile in pieces(pic):
                if not informative(tile):
                    continue
                ref = dict(source=label, blob=oid, part=part, refs=refs[oid])
                exact[digest(tile)].append(ref)
                normalized = level(tile)
                palette[digest(normalized)].append(ref)
                if a.near and part in ('whole', '2x-NN-downsample'):
                    similar[tile.shape].append((normalized, ref))
    for shape, rows in list(similar.items()):
        similar[shape] = np.stack([pic for pic, _ in rows]).astype('int16'), [ref for _, ref in rows]
    targets = defaultdict(list)
    for name, oid in tree('.', a.target, 'src'):
        if not a.target_path or any(pattern in name for pattern in a.target_path):
            targets[oid].append(name)
    all_hits = []
    for oid, pic in decode('.', targets):
        full = []
        for part, tile in pieces(pic):
            if not informative(tile):
                continue
            key, normalized = digest(tile), level(tile)
            kinds = [('pixels', exact.get(key, [])), ('levels', palette.get(digest(normalized), []))]
            for kind, entries in kinds:
                hits = [x for x in entries if kind == 'pixels' or x not in kinds[0][1]]
                if hits:
                    full.append(dict(kind=kind, part=part, hits=hits))
            if a.near and part in ('whole', '2x-NN-downsample') and tile.shape in similar:
                test, refs = similar[tile.shape]
                delta = np.abs(test - normalized)
                score = delta[:, :, :, :3].mean(axis=(1, 2, 3))
                alpha = (delta[:, :, :, 3] != 0).mean(axis=(1, 2))
                near = [dict(refs[i], rgb_mae=round(float(score[i]), 2),
                             alpha_diff=round(float(alpha[i]), 3)) for i in np.argsort(score)[:12]
                        if 0 < score[i] <= 13 and alpha[i] <= .04]
                if near:
                    full.append(dict(kind='near', part=part, hits=near))
        if full:
            all_hits.append(dict(paths=targets[oid], blob=oid, results=full))
    result = dict(target=a.target, paths=sum(map(len, targets.values())), blobs=len(targets),
                  source_counts=counts, matches=all_hits)
    a.output.write_text(json.dumps(result, indent=2) + '\n')
    print(f"{result['paths']} paths / {result['blobs']} unique blobs, {counts}, {len(all_hits)} candidate blobs")


if __name__ == '__main__':
    main()
