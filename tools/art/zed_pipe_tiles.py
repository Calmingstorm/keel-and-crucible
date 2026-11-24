#!/usr/bin/env python3
"""Source pixel drawings for the replacement long-distance pipeline casings."""

import argparse
from io import BytesIO
from pathlib import Path
import subprocess

from PIL import Image, ImageDraw


TEXTURES = Path('src/main/resources/assets/gtceu/textures/block/pipe')
PALETTES = {
    # Face, shadow, perimeter, highlight, inset, support, cue, bright cue, hardware
    'fluid': ('48575c', '29373d', '475c64', '8da1a2', '303c41', '596e74', '459789', 'a1debb', 'bdc5bd'),
    'item': ('62544b', '3c302c', '6c5342', 'a48a70', '483731', '806853', 'bd8544', 'f7ce83', 'cbbeaa'),
}


def rgb(s):
    return tuple(bytes.fromhex(s))


def tile(kind, sides=(), elbows=()):
    face, shadow, frame, light, inset, support, cue, bright, bolt = map(rgb, PALETTES[kind])
    im = Image.new('RGBA', (16, 16), (*face, 255))
    p = ImageDraw.Draw(im)
    # A continuous anodized substrate. The same outermost pair runs into its neighbor.
    for y in range(16):
        for x in range(16):
            dx, dy = min(x, 15-x), min(y, 15-y)
            d = (0, 1, 2, 1)[(dx * 3 + dy * 5 + dx * dy) % 4] * 2
            p.point((x, y), tuple(c + d for c in face))

    # The middle four rows house a recessed service channel that tiles end to end.
    p.rectangle((0, 5, 15, 10), shadow)
    p.rectangle((0, 6, 15, 9), inset)
    p.line((0, 10, 15, 10), support)
    p.line((0, 7, 15, 7), support)
    if kind == 'fluid':
        # Staggered inspection slots, set between pairs of mounting ears.
        for x in (3, 10):
            p.line((x, 7, x + 2, 7), cue)
            p.point((x + 1, 7), bright)
            p.line((x + 1, 8, x + 3, 8), cue)
        for x, y in ((4, 3), (11, 12)):
            p.line((x-1, y, x+1, y), support)
            p.point((x, y), bolt)
    else:
        # Twin banks of square carrier pads on a dark slideway.
        for x in (3, 6, 9, 12):
            p.rectangle((x, 7, x + 1, 8), cue)
            p.point((x, 7), bright)
        for x, y in ((4, 12), (11, 3)):
            p.line((x-1, y, x+1, y), support)
            p.point((x, y), bolt)

    # Two-pixel rolled perimeter wherever the face is exposed. Across a connection
    # the service channel and face run straight into the adjacent block instead.
    for side, outer, inner, shine in (
        ('N', (0, 0, 15, 0), (0, 1, 15, 1), light),
        ('S', (0, 15, 15, 15), (0, 14, 15, 14), frame),
        ('W', (0, 0, 0, 15), (1, 0, 1, 15), light),
        ('E', (15, 0, 15, 15), (14, 0, 14, 15), frame),
    ):
        if side in sides:
            p.line(inner, shine)
            p.line(outer, shadow)

    # When only the diagonal is absent, the adjoining edge returns one pixel into
    # this face. Its lit tip points inward on the north/west returns.
    for corner in elbows:
        x, y = 0 if 'W' in corner else 15, 0 if 'N' in corner else 15
        dx, dy = 1 if x == 0 else -1, 1 if y == 0 else -1
        p.line((x, y, x + dx, y), shadow)
        p.point((x, y + dy), shadow)
        p.point((x + dx, y + dy), light if corner != 'SE' else support)
    return im


def sprites(kind):
    base = tile(kind, 'NSEW')
    sheet = Image.new('RGBA', (32, 32))
    sheet.paste(tile(kind), (0, 0))
    # Submap.X4 is row first; its first index is the destination Y. The code
    # offsets that index by 2 for horizontal connections and the second by 2
    # for vertical connections.
    sheet.paste(tile(kind, 'NS'), (0, 16))
    sheet.paste(tile(kind, 'WE'), (16, 0))
    sheet.paste(tile(kind, elbows=('NW', 'NE', 'SW', 'SE')), (16, 16))
    assert sheet.getextrema()[3] == (255, 255)
    return base, sheet


def contact_sheet(path, baseline):
    im = Image.new('RGB', (982, 594), '#142127')
    sheet = ImageDraw.Draw(im)
    sheet.text((22, 14), 'KEEL & CRUCIBLE  /  ZEDTECH LONG-DISTANCE PIPE CASINGS', fill='#d8ecec', font_size=21)
    sheet.text((22, 46), 'Imported in GTCEu #5478 vs. new edge-connected steel',
               fill='#9db9c1', font_size=15)
    for i, label in enumerate(('IMPORTED  /  Before', 'ORIGINAL ART  /  After')):
        sheet.text((197 + i * 397, 83), label, fill='#b0cbcf', font_size=15)
    for y, kind in zip((120, 354), PALETTES):
        sheet.rounded_rectangle((17, y - 9, 965, y + 209), radius=6, fill='#22343a')
        sheet.text((32, y + 12), kind.upper(), fill='#b9dbd9', font_size=20)
        for j, name in enumerate(('block.png', 'block_ctm.png')):
            texture = TEXTURES / f'ld_{kind}_pipe' / name
            old = subprocess.check_output(['git', 'show', f'{baseline}:{texture}'])
            for i, source in enumerate((BytesIO(old), texture)):
                with Image.open(source) as s:
                    x = 196 + 159 * j + 397 * i
                    sheet.text((x, y + 162), f'{name} ({s.width} x {s.height})', fill='#d6e5e5', font_size=13)
                    sprite = s.convert('RGBA').resize((144, 144), Image.Resampling.NEAREST)
                    im.paste(sprite, (x, y + 9), sprite)
    sheet.text((22, 573), 'Nearest-neighbor preview. CTM images are 4 x 4 quadrant atlases, not animations.',
               fill='#9db9c1', font_size=12)
    im.save(path, optimize=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write', action='store_true', help='regenerate the four PNGs')
    parser.add_argument('--sheet', type=Path, help='also write a before/after PNG')
    parser.add_argument('--baseline', default='aafe479db', help='git revision for the before column')
    args = parser.parse_args()
    for kind in PALETTES:
        for name, sprite in zip(('block.png', 'block_ctm.png'), sprites(kind)):
            path = TEXTURES / f'ld_{kind}_pipe' / name
            if args.write:
                sprite.save(path, optimize=True)
            else:
                with Image.open(path) as saved:
                    assert sprite.size == saved.size and sprite.tobytes() == saved.convert('RGBA').tobytes(), path
            print(path)
    if args.sheet:
        contact_sheet(args.sheet, args.baseline)


if __name__ == '__main__':
    main()
