#!/usr/bin/env python3
"""Original industrial equipment pixel art; requires Pillow. No source images."""

import argparse
from pathlib import Path

from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/gtceu/textures'
# Paint, shadow, alloy, light, signal, recess. The standard electric palette
# coordinates with the independently redrawn eight item states in zed_sprite_tiles.
PAINT = {
    'nano': ('#141c2a', '#28374b', '#3e5875', '#839dbb', '#fa8668', '#573f5e'),
    'nano_adv': ('#141c2a', '#28374b', '#4a6383', '#baa9d6', '#ffc384', '#745168'),
    'quark': ('#16312f', '#235049', '#588b74', '#bacb9a', '#edee99', '#274238'),
    'quark_adv': ('#142e2c', '#285851', '#719a7e', '#e3d7a1', '#fcbd70', '#254243'),
    'hydraulic': ('#192c39', '#3a4f5e', '#627f8b', '#a6c3c5', '#f8bd63', '#473e37'),
    'hazmat': ('#31262e', '#794848', '#cf7855', '#f8b575', '#fff0ab', '#265454'),
    'ppe': ('#20252b', '#394553', '#697b8f', '#bbccc4', '#fac777', '#40545d'),
    'optic': ('#182025', '#303b48', '#5d7284', '#abbeae', '#b5f483', '#2d6947'),
    'electric': ('#172229', '#1e343b', '#566d70', '#8d9e93', '#8be4bb', '#edc27a'),
    'electric_adv': ('#182637', '#3a425c', '#5b6685', '#bbafe0', '#f6bc68', '#655477'),
    'fuel': ('#25262c', '#403335', '#80614a', '#df9f6b', '#a2d685', '#a06c56'),
}


class Canvas:
    def __init__(self, size, palette):
        self.im = Image.new('RGBA', size)
        self.d = ImageDraw.Draw(self.im)
        self.p = PAINT[palette]

    def rect(self, xy, c):
        self.d.rectangle(xy, fill=self.p[c])

    def poly(self, xy, c):
        self.d.polygon(xy, fill=self.p[c])

    def line(self, xy, c):
        self.d.line(xy, fill=self.p[c])


def faces(c, x, y, w, h, d, recipe):
    """Place fresh face drawings in the 64x32 vanilla humanoid cuboid atlas."""
    uv = ((x+d, y, w, d), (x+d+w, y, w, d), (x, y+d, d, h),
          (x+d, y+d, w, h), (x+d+w, y+d, d, h), (x+2*d+w, y+d, w, h))
    for i, (fx, fy, fw, fh) in enumerate(uv):
        art = recipe(i, fw, fh)
        if art is not None:
            c.im.paste(art.im, (fx, fy))


def suit(kind, layer):
    out = Canvas((64, 32), kind)
    sealed = kind.startswith('quark') or kind == 'hazmat'
    advanced = kind.endswith('_adv')

    def head(i, w, h):
        c = Canvas((w, h), kind)
        if i == 1 and not sealed:
            c.rect((6, 6, 7, 7), 0)
            return c
        end = 7 if sealed else 4 if i == 3 else 6
        c.rect((0, 0, 7, end), 1)
        c.poly(((0, 0), (5, 0), (7, 2), (7, 3), (3, 2), (0, 3)), 2)
        c.line(((1, 0), (4, 0), (6, 1)), 3)
        if i == 3:
            c.poly(((0, 2), (7, 2), (6, end-1), (2, end-1)), 0)
            c.line(((1, 2), (3, 3), (5, 3), (6, 2)), 4 if kind != 'hazmat' else 3)
            if sealed:
                c.line(((2, 5), (5, 5)), 5)
                c.line(((3, 6), (4, 6)), 0)
        elif i in (2, 4):
            a = 2 if i == 2 else 4
            c.rect((a, 3, a+2, min(end, 5)), 0)
            c.line(((a+1, 3), (a+1, 4)), 3)
        elif i == 0:
            c.line(((2, 2), (5, 2), (5, 5), (3, 6)), 0)
            c.line(((3, 3), (4, 3)), 4 if advanced else 3)
        elif i == 5:
            c.line(((1, 4), (3, 5), (6, 5)), 0)
            c.rect((4, 3, 5, 3), 5)
        return c

    def projected_visor(i, w, h):
        c = Canvas((w, h), kind)
        # The outer head layer is a small clearance visor, not a second helmet.
        if i == 3:
            c.poly(((1, 2), (6, 2), (7, 3), (6, 5), (1, 5), (0, 3)), 0)
            c.line(((1, 3), (3, 4), (5, 4), (6, 3)), 4 if kind != 'hazmat' else 3)
        elif i == 2 and kind != 'hazmat':
            c.line(((7, 2), (7, 4), (5, 5)), 1)
        elif i == 4 and kind != 'hazmat':
            c.line(((0, 2), (0, 4), (2, 5)), 1)
        if sealed and i == 0:
            c.line(((2, 4), (3, 5), (5, 5)), 2)
        if kind.startswith('quark') and i == 5:
            c.line(((0, 4), (1, 5), (6, 5), (7, 4)), 1)
        return c

    def upper(i, w, h):
        c = Canvas((w, h), kind)
        if i < 2:
            if sealed and i == 0:
                c.rect((0, 0, w-1, h-1), 1)
                c.line(((1, 1), (w-2, 1)), 3)
            return c
        end = h-2 if kind == 'hazmat' and w == 8 else h-1 if w == 8 else 9
        c.rect((0, 0, w-1, end), 1)
        if i == 3:
            c.poly(((0, 1), (2, 0), (7, 0), (7, 4), (5, 8), (2, 8), (0, 5)), 2)
            c.line(((0, 2), (2, 1), (6, 1)), 3)
            c.poly(((1, 4), (6, 3), (6, 5), (2, 6)), 0)
            c.line(((2, 4), (4, 4), (5, 3)), 4)
            c.line(((1, end-1), (6, end-1)), 5)
            if kind == 'hazmat':
                c.line(((3, 5), (3, end-2)), 3)
        elif i == 5:
            c.rect((1, 1, 6, end-2), 0)
            c.poly(((2, 1), (5, 1), (6, 3), (5, end-3), (2, end-3), (1, 3)), 2)
            if advanced:
                c.line(((2, 3), (2, 7), (4, 9), (5, 8), (5, 3)), 3)
                c.line(((3, 3), (4, 3)), 4)
            elif kind == 'hydraulic':
                c.line(((2, 2), (2, 8), (5, 8), (5, 4)), 4)
            else:
                c.line(((2, 3), (4, 3), (5, 4), (5, 7)), 3)
                c.line(((3, 7), (4, 7)), 4)
        else:
            c.poly(((0, 1), (w-1, 0), (w-1, end-3), (0, end-2)), 2)
            c.line(((1, 3), (1, end-4)), 5)
            c.line(((1, 4), (2, 3)), 3)
        return c

    def limb(section):
        def draw(i, w, h):
            c = Canvas((w, h), kind)
            if i < 2:
                active = {'boot': (1,), 'arm': (0, 1) if sealed else (0,), 'leg': (0,)}
                if i in active[section]:
                    c.rect((0, 0, w-1, h-1), 1)
                    c.line(((1, 1), (w-2, 1)), 3 if i == 0 else 0)
                return c
            y0, y1 = {'boot': (5 if kind.startswith('quark') and i == 3 else 6, 11),
                      'arm': (0, 11 if sealed else 7), 'leg': (0, 8 if kind != 'hazmat' else 9)}[section]
            c.rect((0, y0, w-1, y1), 1)
            if section == 'boot':
                c.line(((0, y1), (3, y1)), 0)
                c.line(((0, y1-2), (3, y1-2)), 3 if i in (3, 5) else 2)
                c.line(((1, y0), (2, y0+1), (2, y1-3)), 5)
            else:
                c.poly(((0, y0), (2, y0), (3, y0+2), (2, y1-1), (0, y1-2)), 2)
                c.line(((0, y0+1), (1, y0+1), (2, y0+2)), 3)
                c.line(((1, y1-2), (2, y1-3)), 4 if i == 3 else 5)
                if sealed and section == 'arm':
                    c.line(((0, y1-3), (3, y1-3)), 3)
                    c.line(((0, y1), (3, y1)), 0)
            return c
        return draw

    def belt(i, w, h):
        if i < 2:
            return None
        c = Canvas((w, h), kind)
        c.rect((0, 7, w-1, 11), 1)
        c.line(((0, 8), (w-1, 8)), 2)
        c.line(((0, 10), (w-1, 10)), 0)
        if i == 3:
            c.rect((2, 8, 5, 10), 5)
            c.line(((3, 9), (4, 9)), 4)
        return c

    if layer == 1:
        faces(out, 0, 0, 8, 8, 8, head)
        faces(out, 32, 0, 8, 8, 8, projected_visor)
        faces(out, 16, 16, 8, 12, 4, upper)
        faces(out, 40, 16, 4, 12, 4, limb('arm'))
        faces(out, 0, 16, 4, 12, 4, limb('boot'))
    else:
        faces(out, 16, 16, 8, 12, 4, belt)
        faces(out, 0, 16, 4, 12, 4, limb('leg'))
    return out.im


def protection_worn(kind):
    out = Canvas((64, 32), kind)

    def mask(i, w, h):
        c = Canvas((w, h), kind)
        if kind == 'ppe':
            if i == 3:
                c.poly(((0, 5), (2, 4), (5, 4), (7, 5), (6, 7), (1, 7)), 1)
                c.line(((2, 5), (5, 5)), 3)
                c.rect((3, 6, 4, 7), 0)
            elif i in (2, 4, 5):
                c.line(((0, 5), (w-1, 5)), 2)
                c.line(((0, 6), (w-1, 6)), 0)
        elif i == 3:
            c.poly(((0, 2), (7, 2), (7, 5), (5, 5), (3, 4), (2, 5), (0, 5)), 0)
            c.line(((1, 3), (2, 3), (2, 4)), 4)
            c.line(((5, 4), (5, 3), (6, 3)), 4)
            c.line(((3, 2), (4, 2)), 3)
        elif i in (2, 4, 5):
            c.line(((0, 3), (w-1, 3)), 0)
            c.line(((0, 4), (w-1, 4)), 2)
        elif i == 0:
            c.line(((2, 5), (3, 6), (5, 6)), 1)
        return c

    def glove(i, w, h):
        c = Canvas((w, h), kind)
        if i == 1:
            c.rect((0, 0, 3, 3), 1)
        elif i >= 2:
            c.rect((0, 8, 3, 11), 1)
            c.line(((0, 8), (3, 8)), 4)
            c.line(((1, 10), (2, 10)), 3)
        return c

    faces(out, 0, 0, 8, 8, 8, mask)
    if kind == 'ppe':
        faces(out, 40, 16, 4, 12, 4, glove)
    return out.im


def jetpack(kind):
    out = Canvas((64, 32), kind)

    def harness(i, w, h):
        c = Canvas((w, h), kind)
        if i == 0:
            c.rect((0, 0, 1, 3), 2)
            c.rect((6, 0, 7, 3), 1)
            c.line(((0, 1), (1, 1)), 3)
            c.line(((6, 2), (7, 2)), 3)
        elif i in (2, 4):
            c.poly(((0, 7), (2, 6), (3, 7), (3, 9), (0, 9)), 1)
            c.line(((0, 8), (2, 8)), 3)
        elif i == 3:
            c.line(((0, 0), (1, 1), (1, 4), (2, 6), (2, 8), (0, 8)), 1)
            c.line(((7, 0), (6, 1), (6, 4), (5, 6), (5, 8), (7, 8)), 1)
            c.line(((1, 4), (2, 4), (5, 6), (6, 6)), 3)
            c.line(((2, 8), (5, 8)), 2)
        elif i == 5:
            c.poly(((1, 0), (6, 0), (6, 2), (7, 3), (7, 9), (6, 11),
                    (1, 11), (0, 9), (0, 3), (1, 2)), 0)
            c.poly(((1, 2), (6, 2), (6, 7), (4, 9), (3, 9), (1, 7)), 2)
            c.line(((2, 2), (5, 2)), 3)
            c.line(((1, 4), (1, 6), (2, 7)), 3)
            c.rect((3, 3, 4, 7), 1)
            c.line(((3, 4), (4, 4)), 4)
            if kind == 'fuel':
                c.line(((0, 6), (1, 7), (6, 7), (7, 6)), 5)
                c.line(((3, 5), (3, 6)), 4)
            elif kind == 'electric_adv':
                c.line(((2, 5), (3, 6), (4, 6), (5, 5)), 4)
            else:
                c.line(((3, 5), (4, 5), (4, 6)), 4)
            c.line(((2, 10), (2, 11)), 5)
            c.line(((5, 10), (5, 11)), 5)
        return c

    faces(out, 16, 16, 8, 12, 4, harness)
    return out.im


def item_suit(kind, piece):
    c = Canvas((16, 16), kind)
    solid = kind.startswith('quark') or kind == 'hazmat'
    if piece == 'helmet':
        c.poly(((4, 2), (10, 2), (13, 5), (13, 11), (10, 13), (5, 13), (2, 10), (2, 5)), 0)
        c.poly(((5, 3), (10, 3), (12, 5), (12, 10), (10, 12), (5, 12), (3, 10), (3, 5)), 2)
        c.line(((4, 5), (5, 4), (9, 4)), 3)
        c.poly(((3, 6), (12, 6), (11, 8), (8, 9), (5, 8)), 0)
        c.line(((5, 7), (7, 8), (10, 7)), 4 if kind != 'hazmat' else 3)
        c.line(((3, 10), (5, 10), (6, 11), (10, 11)), 1)
        if solid:
            c.rect((7, 9, 9, 10), 5)
            c.line(((5, 11), (6, 11)), 3)
        else:
            c.rect((5, 10, 10, 13), 0)
            c.d.rectangle((6, 10, 9, 13), fill=(0, 0, 0, 0))
    elif piece == 'chest':
        c.poly(((1, 5), (4, 3), (6, 4), (9, 4), (11, 3), (14, 5), (14, 9), (12, 10),
                (12, 13), (9, 14), (5, 14), (3, 12), (3, 10), (1, 9)), 0)
        c.poly(((2, 6), (4, 4), (6, 5), (9, 5), (11, 4), (13, 6), (13, 8), (11, 9),
                (11, 12), (8, 13), (5, 13), (4, 12), (4, 9), (2, 8)), 2)
        c.line(((2, 6), (4, 5), (6, 6), (9, 6), (11, 5), (12, 6)), 3)
        c.poly(((4, 7), (11, 7), (10, 9), (7, 11), (5, 10)), 1)
        c.line(((5, 8), (7, 9), (9, 8), (10, 8)), 4)
        c.line(((6, 12), (9, 12)), 5)
        if kind.endswith('_adv'):
            c.line(((2, 7), (2, 10), (4, 13)), 5)
            c.line(((13, 7), (13, 10), (12, 12)), 3)
            c.line(((6, 12), (8, 11), (10, 11)), 3)
    elif piece == 'legs':
        c.poly(((3, 3), (6, 2), (10, 2), (12, 4), (13, 13), (9, 14), (8, 8), (7, 8),
                (6, 14), (2, 13), (3, 7)), 0)
        c.poly(((4, 4), (6, 3), (10, 3), (11, 4), (11, 6), (8, 7), (5, 7), (4, 6)), 2)
        c.line(((5, 4), (7, 4), (9, 3)), 3)
        c.line(((7, 5), (8, 5)), 4)
        c.poly(((4, 7), (6, 8), (5, 13), (3, 13)), 2)
        c.poly(((9, 8), (11, 7), (12, 13), (10, 13)), 2)
        c.line(((4, 10), (5, 9)), 3)
        c.line(((10, 9), (11, 10)), 5 if solid else 3)
    elif piece == 'boots':
        for offset in (0, 7):
            x, y = 2+offset, 3+offset//7
            c.poly(((x+2, y), (x+5, y), (x+6, y+3), (x+5, y+5), (x+5, y+8),
                    (x, y+8), (x-1, y+6), (x+1, y+4)), 0)
            c.poly(((x+2, y+1), (x+4, y+1), (x+5, y+3), (x+4, y+6), (x, y+6)), 2)
            c.line(((x+2, y+1), (x+4, y+1)), 3)
            c.line(((x+1, y+7), (x+4, y+7)), 1)
            c.line(((x+2, y+4), (x+3, y+4)), 4)
    return c.im


def protection_item(piece):
    c = Canvas((16, 16), 'optic' if piece == 'nightvision_goggles' else 'ppe')
    if piece == 'nightvision_goggles':
        c.poly(((2, 5), (4, 4), (7, 6), (9, 6), (12, 4), (14, 6), (14, 9),
                (12, 11), (9, 11), (8, 9), (7, 9), (5, 11), (3, 11), (1, 9)), 0)
        for x in (2, 9):
            c.poly(((x, 7), (x+2, 5), (x+4, 7), (x+4, 9), (x+1, 10)), 5)
            c.line(((x+1, 7), (x+2, 6), (x+3, 7), (x+3, 8)), 4)
            c.line(((x, 8), (x+1, 9)), 3)
        c.line(((7, 7), (8, 7)), 3)
    elif piece == 'face_mask':
        c.line(((2, 5), (5, 5), (7, 8), (10, 5), (13, 5)), 2)
        c.poly(((3, 7), (7, 5), (12, 7), (12, 10), (10, 12), (6, 13), (3, 10)), 0)
        c.poly(((4, 8), (7, 6), (11, 8), (11, 10), (8, 11), (5, 11)), 3)
        c.line(((4, 9), (7, 8), (9, 9)), 2)
        c.rect((7, 10, 9, 11), 1)
    elif piece == 'rubber_gloves':
        c.poly(((2, 7), (2, 4), (4, 3), (6, 4), (7, 6), (7, 11), (5, 13),
                (3, 12), (3, 10), (1, 9)), 0)
        c.poly(((3, 5), (5, 4), (6, 6), (6, 10), (4, 11), (4, 9), (2, 9)), 2)
        c.line(((4, 11), (6, 11)), 4)
        c.poly(((9, 7), (9, 4), (11, 3), (14, 4), (14, 8), (12, 10), (12, 13),
                (9, 13), (8, 11), (8, 8)), 0)
        c.poly(((10, 6), (11, 4), (13, 5), (13, 8), (11, 10), (11, 12), (9, 11), (9, 8)), 2)
        c.line(((9, 11), (11, 11)), 4)
    return c.im


def item_pack(kind, overlay=False):
    c = Canvas((16, 16), kind)
    if overlay:
        # Second model layer is fuel-tinted in game. Keep the base gauge cutout.
        c.d.line(((7, 6), (8, 6), (8, 8)), fill='#dedede')
        return c.im
    c.poly(((2, 6), (4, 3), (6, 4), (7, 2), (10, 2), (11, 4), (12, 3), (14, 6),
            (14, 11), (12, 14), (10, 13), (10, 11), (6, 11), (6, 13), (4, 14), (2, 11)), 0)
    c.poly(((3, 6), (4, 4), (6, 5), (5, 10), (4, 12), (3, 11)), 2)
    c.poly(((11, 5), (12, 4), (13, 6), (13, 11), (12, 12), (11, 10)), 2)
    c.poly(((7, 3), (9, 3), (10, 5), (10, 9), (8, 10), (6, 9), (6, 6)), 2)
    c.line(((4, 6), (4, 9)), 3)
    c.line(((12, 6), (12, 9)), 3)
    c.line(((7, 4), (9, 4)), 3)
    c.line(((4, 12), (5, 12)), 5)
    c.line(((11, 12), (12, 12)), 5)
    if kind == 'fuel':
        c.line(((3, 8), (5, 8)), 5)
        c.line(((11, 8), (13, 8)), 5)
        c.d.line(((7, 6), (8, 6), (8, 8)), fill=(0, 0, 0, 0))
    else:
        c.line(((4, 5), (6, 6), (7, 8), (9, 8), (10, 6), (12, 5)), 4)
        c.line(((8, 5), (8, 6)), 3)
    return c.im


def foundry(piece):
    if piece == 'background':
        c = Canvas((168, 76), 'electric')
        c.poly(((1, 4), (4, 1), (163, 1), (166, 4), (166, 71), (163, 74), (4, 74), (1, 71)), 0)
        c.rect((4, 4, 163, 71), 1)
        c.line(((3, 4), (4, 3), (163, 3), (164, 4)), 2)
        c.line(((3, 71), (5, 73), (162, 73), (164, 71)), 2)
        c.line(((3, 8), (3, 67)), 3)
        c.line(((164, 8), (164, 67)), 2)
        for x in (4, 162):
            for y in (6, 69):
                c.rect((x, y, x+1, y+1), 5)
        for y in range(10, 69, 4):
            for x in range(8+(y//4)%2*3, 161, 6):
                c.rect((x, y, x, y), 0)
    elif piece == 'overlay_lock':
        c = Canvas((10, 10), 'electric')
        c.line(((2, 5), (2, 2), (4, 0), (6, 0), (7, 2), (7, 5)), 3)
        c.poly(((1, 4), (7, 4), (8, 5), (8, 8), (7, 9), (2, 9), (1, 8)), 5)
        c.rect((4, 6, 5, 7), 0)
        c.line(((4, 8), (4, 7)), 0)
    else:
        c = Canvas((24, 24), 'electric')
        c.poly(((2, 5), (5, 2), (18, 2), (21, 5), (21, 18), (18, 21), (5, 21), (2, 18)), 0)
        c.line(((3, 16), (3, 6), (6, 3), (16, 3)), 3)
        c.line(((6, 20), (17, 20), (20, 17), (20, 7)), 2)
        if piece == 'armor_slot':
            c.poly(((6, 9), (8, 7), (10, 8), (13, 8), (15, 7), (17, 9), (17, 12),
                    (15, 13), (15, 16), (8, 16), (8, 13), (6, 12)), 1)
            c.line(((8, 8), (10, 10), (13, 10), (15, 8)), 2)
            c.line(((10, 13), (12, 14), (14, 13)), 2)
        else:
            c.poly(((7, 7), (15, 7), (17, 9), (17, 14), (15, 16), (7, 16), (6, 14), (6, 9)), 1)
            c.rect((9, 9, 14, 14), 2)
            c.line(((10, 10), (13, 10)), 3)
            c.line(((9, 17), (9, 18)), 5)
            c.line(((14, 17), (14, 18)), 5)
    return c.im


def equipment():
    for kind, f in [('nano', 'nano_muscle_suite'), ('nano_adv', 'advanced_nano_muscle_suite'),
                    ('quark', 'quark_tech_suite'), ('quark_adv', 'advanced_quark_tech_suite'),
                    ('hydraulic', 'hydraulic_armor_suite'), ('hazmat', 'hazmat')]:
        for layer in (1, 2):
            yield f'armor/{f}_{layer}.png', suit(kind, layer)
    yield 'armor/bad_hazmat_1.png', protection_worn('ppe')
    yield 'armor/nightvision_goggles.png', protection_worn('optic')
    for kind, f in [('electric', 'jetpack'), ('electric_adv', 'advanced_jetpack'), ('fuel', 'liquid_fuel_jetpack')]:
        yield f'armor/{f}.png', jetpack(kind)

    for kind, f in [('nano', 'nano_fiber'), ('quark', 'quark_matter'), ('hydraulic', 'hydraulic'), ('hazmat', 'hazmat')]:
        for piece, suffix in [('helmet', 'helmet'), ('chest', 'chestplate'), ('legs', 'leggings'), ('boots', 'boots')]:
            if kind == 'hazmat':
                suffix = {'helmet': 'headpiece', 'chest': 'chestpiece'}.get(piece, suffix)
            yield f'item/{f}_{suffix}.png', item_suit(kind, piece)
    for kind, f in [('nano_adv', 'advanced_nanomuscle'), ('quark_adv', 'advanced_quarktech')]:
        yield f'item/{f}_chestplate.png', item_suit(kind, 'chest')
    for f in ('face_mask', 'rubber_gloves', 'nightvision_goggles'):
        yield f'item/{f}.png', protection_item(f)
    yield 'item/advanced_electric_jetpack.png', item_pack('electric_adv')
    yield 'item/liquid_fuel_jetpack/base.png', item_pack('fuel')
    yield 'item/liquid_fuel_jetpack/overlay.png', item_pack('fuel', overlay=True)
    for f in ('background', 'armor_slot', 'module_slot', 'overlay_lock'):
        yield f'gui/widget/equipment_foundry/equipment_foundry_{f}.png', foundry(f)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument('--check', action='store_true')
    modes.add_argument('--write', action='store_true')
    modes.add_argument('--list', action='store_true')
    args = parser.parse_args()
    work = dict(equipment())
    if args.list:
        print('\n'.join(work))
        return
    for path, image in work.items():
        with Image.open(ROOT / path) as current:
            if current.size != image.size:
                raise SystemExit(f'{path}: {current.size} != {image.size}')
            if args.check and current.convert('RGBA').tobytes() != image.tobytes():
                raise SystemExit(f'{path}: pixels differ from generated art')
        if args.write:
            image.save(ROOT / path, optimize=True)
    print(f'{len(work)} equipment PNGs {"verified" if args.check else "written"}')


if __name__ == '__main__':
    main()
