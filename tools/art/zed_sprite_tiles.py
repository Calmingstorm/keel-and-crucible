#!/usr/bin/env python3
"""Original release pixel drawings for the ZedTech audit (Pillow)."""

import argparse
from collections import defaultdict
from io import BytesIO
from itertools import batched
from pathlib import Path
import re
import subprocess

from PIL import Image, ImageDraw


ROOT = Path('src/main/resources/assets/gtceu/textures')
BASE = 'aafe479db'
DARK, EDGE, METAL, LIT = '#172229', '#293b42', '#566d70', '#8d9e93'
PANEL, GLASS = '#34484d', '#1e343b'
TEAL, GOLD, RED, BLUE = '#8be4bb', '#edc27a', '#e98268', '#80c6eb'


def old_image(path):
    data = subprocess.check_output(['git', 'show', f'{BASE}:{ROOT / path}'])
    with Image.open(BytesIO(data)) as im:
        return im.convert('RGBA')


def canvas():
    im = Image.new('RGBA', (16, 16))
    return im, ImageDraw.Draw(im)


def grille(d, x1, y1, x2, y2, active=False):
    d.rounded_rectangle((x1, y1, x2, y2), radius=1, fill=DARK, outline=METAL)
    for x in range(x1 + 2, x2, 2):
        d.line((x, y1 + 2, x, y2 - 2), fill=TEAL if active and x % 4 == 0 else PANEL)
    d.point((x1 + 2, y1), LIT)


def shell(d, x1=2, y1=3, x2=13, y2=12):
    d.polygon([(x1, y1+2), (x1+2, y1), (x2-1, y1), (x2, y1+1), (x2, y2-1),
               (x2-1, y2), (x1+1, y2), (x1, y2-1)], fill=DARK)
    d.line((x1+2, y1+1, x2-2, y1+1), fill=LIT)
    d.rectangle((x1+1, y1+2, x2-1, y2-1), fill=PANEL)
    d.point((x1+1, y2-1), METAL)
    d.point((x2-1, y2-1), METAL)


def equipment(d, family, name, active, glow, frame):
    """Machine-specific face geometry, with aligned emissive marks."""
    top = '_top' in name
    color = TEAL if active else METAL
    if family == 'electric_oven' and top:
        if not glow:
            d.ellipse((2, 2, 13, 13), fill=DARK, outline=LIT)
        d.line((5, 9, 5, 5, 10, 5, 10, 10, 7, 10, 7, 7, 8, 7), fill=RED if active else METAL)
    elif family == 'electric_oven':
        if not glow:
            shell(d, 2, 2, 13, 13)
            d.rectangle((4, 6, 11, 11), fill=GLASS)
            d.line((5, 4, 10, 4), fill=LIT, width=2)
        d.line((5, 10, 6, 8, 7, 10, 9, 8, 10, 10), fill=GOLD if active else METAL)
    elif family == 'pulverizer':
        if not glow:
            shell(d, 2, 4, 13, 12)
            d.rectangle((4, 6, 11, 10), fill=GLASS)
            d.line((4, 7, 11, 7), fill=METAL, width=2)
            d.line((4, 10, 11, 10), fill=METAL)
        for x in (5, 8, 11):
            d.point((x, 9 if (x+frame)%2 else 7), color)
    elif family == 'printer':
        if not glow:
            shell(d, 2, 5, 13, 11)
            d.line((4, 8, 11, 8), fill=DARK, width=2)
            d.polygon([(5, 8), (10, 8), (10, 13), (5, 13)], fill=METAL)
        d.line((6, 9, 9, 9), fill=LIT)
        d.line((6, 11, 8, 11), fill='#edf0cc' if active else PANEL)
    elif family == 'slicer':
        if not glow:
            shell(d, 2, 3, 13, 13)
            d.line((4, 11, 11, 11), fill=LIT)
        for i in range(3):
            x = 4 + i * 3
            tip = TEAL if active else GOLD if '_paused' in name else METAL
            d.polygon([(x, 5), (x+2, 5), (x, 9)], fill=tip if i == frame % 3 else METAL)
    elif family == 'recycler':
        if not glow:
            d.ellipse((2, 2, 13, 13) if top else (3, 3, 12, 12), fill=DARK, outline=LIT)
        d.line((5, 8, 5, 6, 9, 6, 10, 7, 9, 8), fill=color)
        d.line((10, 8, 10, 10, 6, 10, 5, 9, 6, 8), fill=color)
    elif family == 'unpacker':
        if not glow:
            d.polygon([(2, 7), (5, 4), (10, 4), (13, 7), (13, 11), (8, 13), (2, 11)], fill=DARK, outline=METAL)
            d.line((3, 7, 8, 9, 12, 7), fill=LIT)
            d.line((8, 9, 8, 12), fill=METAL)
        color = GOLD if active else LIT
        d.line((8, 7, 8, 3, 6, 5), fill=color)
        d.line((8, 3, 10, 5), fill=color)
    elif family == 'wiremill':
        if not glow:
            shell(d, 2, 4, 13, 12)
            d.ellipse((4, 5, 8, 10), fill=DARK, outline=LIT)
            d.ellipse((8, 5, 12, 10), fill=DARK, outline=LIT)
        d.line((5, 8, 10, 8), fill=TEAL if active else GOLD)


def machine(path, frame):
    im, d = canvas()
    name = Path(path).stem
    family = Path(path).parent.name
    active, paused, glow = ('_active' in name, '_paused' in name, '_emissive' in name)
    lamp = TEAL if active else GOLD if paused else RED
    top = '_top' in name
    side = '_side' in name
    if (family == 'air_scrubber' and not top) or name == 'overlay_air_vent':
        if not glow:
            grille(d, 2, 4, 13, 11, active)
        return im
    if family in ('steam_miner', 'high_pressure_steam_miner', 'charcoal_pile_igniter', 'multiblock_tank', 'tank_valve'):
        if not glow:
            shell(d, 3, 3, 12, 12)
            d.polygon([(5, 6), (7, 4), (9, 4), (11, 6), (11, 9), (9, 11), (7, 11), (5, 9)], fill=GLASS, outline=METAL)
        if active or glow:
            d.point((7 + frame % 3, 7), lamp)
            d.point((8, 8), GOLD)
        return im
    if 'teleporter' in name:
        if not glow:
            d.rectangle((0, 0, 15, 15), fill=PANEL)
            d.line((0, 0, 15, 0), fill=LIT)
            d.line((0, 15, 15, 15), fill=DARK)
            d.polygon([(3, 3), (12, 3), (12, 11), (8, 14), (3, 11)], fill=GLASS, outline=METAL)
        d.line((5, 5, 10, 5, 10, 10, 8, 12, 5, 10, 5, 5), fill=GOLD if active else METAL)
        return im
    if family == 'recycler' and side:
        if not glow:
            d.rounded_rectangle((5, 3, 10, 12), radius=1, fill=DARK, outline=METAL)
            d.line((7, 5, 7, 10), fill=LIT)
        if active or glow:
            d.line((8, 6, 8, 9), fill=lamp)
        return im
    if family in ('electric_oven', 'printer', 'pulverizer', 'recycler', 'slicer', 'unpacker', 'wiremill'):
        equipment(d, family, name, active, glow, frame)
        return im
    if family in ('overlay', 'automation', 'hpca', 'locker') or name.startswith(('bridge', 'overlay_buffer', 'overlay_closet')):
        if not glow:
            shell(d, 2, 2, 13, 13)
            d.rectangle((4, 5, 11, 11), fill=GLASS)
            d.line((4, 6, 11, 6), fill=METAL)
        d.line((5, 9, 7, 9, 7, 7, 9, 7, 9, 9, 10, 9), fill=TEAL if active else BLUE)
        return im
    if not glow:
        shell(d)
        d.rectangle((4, 5, 10, 10), fill=GLASS)
        d.line((4, 10, 10, 10), fill=METAL)
        d.line((11, 5, 11, 10), fill=EDGE)
    # Register lamps and animation in the same locations in the emissive pass.
    if family in ('electric_oven', 'blast_furnace', 'electric_blast_furnace', 'charcoal_pile_igniter'):
        d.line((5, 9, 6, 7, 7, 9, 8, 7, 9, 9), fill=RED if active else GOLD if paused else METAL)
    elif family in ('mass_fabricator', 'replicator', 'object_holder', 'fusion', 'fusion_reactor'):
        d.polygon([(5, 7), (7, 5), (9, 7), (7, 9)], outline=BLUE if active else METAL)
        d.point((7, 7), TEAL if active else METAL)
    elif not glow or active or paused:
        rise = 6 + (frame % 3 if active else 0)
        d.line((5, 8, 6, 8, 7, rise, 8, 8, 9, 8), fill=lamp if active else METAL)
    d.point((11, 5), lamp)
    d.point((11, 6 if frame % 2 else 7), GOLD if active else EDGE)
    return im


def cover(path, frame):
    name = Path(path).stem
    pump = 'pump' in name
    arm = 'arm' in name
    glow = 'emissive' in name
    inv = 'inverted' in name
    im, d = canvas()
    if not glow:
        d.polygon([(3, 5), (5, 3), (10, 3), (12, 5), (12, 10), (10, 12), (5, 12), (3, 10)], fill=DARK, outline=METAL)
        d.line((5, 4, 10, 4), fill=LIT)
    if pump:
        orient = (frame if not inv else -frame) % 4
        points = [(5, 7, 7, 5, 9, 7), (8, 5, 10, 7, 8, 9), (10, 8, 8, 10, 6, 8), (7, 10, 5, 8, 7, 6)]
        d.line(points[orient], fill=TEAL, width=2)
        d.point((8, 8), GOLD)
    else:
        x = 5 + ((-frame if inv else frame) % 6)
        if not glow:
            d.line((5, 10, 10, 10), fill=METAL)
            d.line((5, 6, 6, 8, 10, 8), fill=LIT)
        d.line((x, 7, x, 8), fill=BLUE if arm else GOLD)
    return im


def casing(path):
    im, d = canvas()
    name = Path(path).stem
    wood = any(k in path for k in ('crafting_table', 'clipboard'))
    foam = '/foam/' in path or 'reinforced_foam' in path
    glass = '/transparent/' in path
    colors = ('#5c4431', '#78563b', '#99764d', '#b49365') if wood else ('#424e4e', '#536260', '#687674', '#87938c')
    dark, middle, brush, light = colors
    if glass:
        d.rectangle((0, 0, 15, 15), fill='#4e638b', outline='#65798e')
        d.line((0, 11, 11, 0), fill='#8fa8c4')
        d.line((4, 15, 15, 4), fill='#8fa8c4')
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            d.point((x, y), '#c6d2d2')
        return im
    d.rectangle((0, 0, 15, 15), fill=dark)
    d.rectangle((1, 1, 14, 14), fill=middle)
    for row in range(2, 14):
        for x in range(2, 14):
            v = (x * 13 + row * 19 + x * row * 7) % 31
            if v < 5 or (foam and v < 12):
                d.point((x, row), light if v % 5 == 0 else brush if v % 2 else dark)
        if wood and row % 4 == 0:
            d.line((1, row, 14, row), fill=dark)
        if not wood and not foam and row in (4, 11):
            d.line((4, row, 11, row), fill=brush)
    d.line((1, 1, 14, 1), fill=light)
    if wood and 'crafting_table' in path:
        if name == 'top':
            d.rectangle((3, 3, 12, 12), fill='#285d63', outline=light)
            for z in (5, 8, 11):
                d.line((z, 4, z, 11), fill='#5ea5ab')
                d.line((4, z, 11, z), fill='#5ea5ab')
        elif name != 'bottom':
            d.rectangle((3, 3, 12, 6), fill=dark)
            for x in (4, 7, 10):
                d.line((x, 4, x, 7), fill='#c6c2a2')
            d.rectangle((3, 9, 12, 12), fill=dark, outline=light)
            d.line((6, 10, 9, 10), fill=light)
    if 'radiationproof' in name:
        for x in (2, 6, 10, 14):
            d.line((x, 2, x-1, 3), fill=GOLD)
    for x,y in ((2, 2), (13, 2), (2, 13), (13, 13)):
        d.point((x, y), dark)
    if path in ('block/foam/foam.png', 'block/reinforced_foam.png'):
        for x, y in ((3, 3), (8, 2), (11, 5), (5, 8), (9, 11), (2, 12), (13, 13)):
            d.point((x, y), (61, 75, 72, 0 if path == 'block/foam/foam.png' else 254))
    return im


def sifter(edges='', inner=False):
    im = Image.new('RGBA', (16, 16), '#25433f')
    d = ImageDraw.Draw(im)
    for y in range(16):
        for x in range(16):
            dx, dy = min(x, 15-x), min(y, 15-y)
            if (dx + 2*dy) % 3 == 1:
                d.point((x, y), '#437e69' if dx % 2 else '#376957')
            elif (dx + dy) % 3 == 0:
                d.point((x, y), '#2b5350')
    for side, rim, gleam in (
        ('N', (0, 0, 15, 0), (0, 1, 15, 1)), ('S', (0, 15, 15, 15), (0, 14, 15, 14)),
        ('W', (0, 0, 0, 15), (1, 0, 1, 15)), ('E', (15, 0, 15, 15), (14, 0, 14, 15)),
    ):
        if side in edges:
            d.line(rim, fill='#142624')
            d.line(gleam, fill='#7fa580' if side in 'NW' else '#52826d')
    if inner:
        for x, y in ((0, 0), (15, 0), (0, 15), (15, 15)):
            d.point((x, y), '#142624')
            d.point((x + (1 if x == 0 else -1), y + (1 if y == 0 else -1)), '#7fa580')
    return im


def icon(path):
    im, d = canvas()
    name = Path(path).stem
    if 'mold' in name:
        d.polygon([(2, 4), (5, 2), (13, 3), (14, 11), (11, 14), (3, 13)], fill=DARK)
        d.polygon([(3, 4), (6, 3), (12, 4), (13, 10), (10, 13), (4, 12)], fill=METAL)
        d.line((3, 4, 6, 3, 12, 4), fill=LIT)
        cutouts = {
            'axe': [(5, 7), (9, 5), (10, 7), (8, 8), (10, 11)],
            'bread': [(5, 9), (7, 6), (10, 6), (11, 9), (9, 11), (5, 9)],
            'baguette': [(5, 11), (10, 5), (11, 6), (7, 11)],
            'ball': [(5, 7), (7, 5), (10, 6), (11, 8), (9, 11), (6, 10), (5, 7)],
            'casing': [(5, 6), (10, 6), (10, 10), (5, 10), (5, 6)],
            'extruder': [(6, 7), (7, 5), (9, 5), (11, 7), (9, 9), (7, 10), (6, 7)],
            'file': [(5, 11), (11, 5), (12, 6), (6, 12)],
            'hammer': [(5, 6), (9, 6), (9, 8), (7, 8), (7, 11)],
            'hoe': [(6, 11), (9, 6), (6, 5), (5, 6)],
            'pickaxe': [(5, 7), (6, 5), (9, 5), (11, 7), (9, 6), (7, 11)],
            'saw': [(5, 10), (11, 6), (10, 8), (6, 11)],
            'sword': [(5, 11), (11, 5), (9, 6), (7, 9), (5, 8)],
        }
        shape = cutouts[name.split('_')[0]]
        if name == 'casing_extruder_mold':
            shape = [(5, 7), (7, 5), (11, 5), (11, 10), (8, 10), (5, 7)]
        d.line(shape, fill=GLASS, width=2)
        d.point((4, 5), LIT)
        d.point((11, 10), LIT)
    elif 'dye' in name or 'fibres' in name:
        colors = ('#34316d', '#6e66ce', '#9690e6') if 'indigo' in name else ('#4a5156', '#89928e', '#bac6c2')
        d.polygon([(3, 10), (4, 6), (7, 4), (9, 5), (12, 5), (13, 9), (10, 12), (5, 12)], fill=colors[0])
        for i, (x, y) in enumerate([(5, 8), (7, 6), (9, 8), (11, 7), (8, 10), (6, 11), (10, 10)]):
            d.line((x, y, x+1, y-1), fill=colors[1+i%2])
    elif 'cover' in name:
        shell(d, 1, 2, 14, 13)
        d.rectangle((4, 5, 11, 10), fill=GLASS)
        hue = GOLD if 'maintenance' in name else '#df8868'
        d.line((5, 8, 8, 8, 8, 6, 10, 6), fill=hue, width=2)
        d.point((10, 9), TEAL)
    elif 'vial/' in path:
        d.line((6, 2, 10, 2), fill=METAL, width=2)
        d.rectangle((7, 4, 9, 13), fill='#9a77bd', outline=BLUE)
        d.point((8, 5), '#f1c9f7')
    elif 'circuit' in name:
        d.polygon([(1, 6), (10, 3), (14, 6), (14, 11), (6, 13), (1, 10)], fill=DARK)
        d.line((2, 7, 7, 9, 13, 7), fill=METAL)
        d.polygon([(4, 6), (9, 4), (11, 6), (7, 8)], fill='#437a72', outline=LIT)
        for x in (3, 5, 8, 10, 12):
            d.line((x, 10, x, 12), fill=GOLD)
    elif 'wireless' in name:
        shell(d, 4, 2, 11, 14)
        d.line((10, 3, 12, 0), fill=METAL)
        d.rectangle((6, 5, 9, 8), fill=BLUE)
        for x, y in ((6, 10), (9, 10), (6, 12), (9, 12)):
            d.point((x, y), GOLD if x == 6 else TEAL)
    else:
        raise ValueError(path)
    return im


def gui(path, size):
    im = Image.new('RGBA', size)
    d = ImageDraw.Draw(im)
    name = Path(path).stem
    w, h = size
    if 'progress_bar' in name:
        for frame in range(2):
            y = frame * (h // 2)
            color = GOLD if frame else METAL
            if 'heat' in name:
                for yy in range(1, h // 2 - 1):
                    d.line((2, y+yy, w-3, y+yy), fill=(65+yy*6, 68+yy*3, 48) if frame else GLASS)
                continue
            if 'fuel' in name:
                for x in (4, 8, 12):
                    d.line((x-1, y+12, x+1, y+9, x, y+6, x+2, y+3), fill=color, width=2)
            else:
                d.rectangle((0, y, w-1, y+h//2-1), fill=DARK, outline=METAL)
                for x in (2, 5):
                    for yy in (2, 5):
                        d.rectangle((x, y+yy, x+2, y+yy+2), fill=color)
        return im
    if 'no_' in name:
        d.polygon([(2, 6), (6, 2), (11, 2), (15, 6), (15, 11), (11, 15), (6, 15), (2, 11)], fill=DARK, outline=RED)
        if 'energy' in name:
            d.polygon([(9, 4), (5, 9), (8, 9), (7, 13), (12, 7), (9, 7)], fill=GOLD)
        else:
            d.line((6, 12, 5, 10, 7, 8, 6, 5), fill=BLUE, width=2)
            d.line((10, 12, 9, 10, 11, 8, 10, 5), fill=BLUE, width=2)
        d.line((4, 12, 12, 4), fill=RED, width=2)
    elif name == 'information':
        d.rounded_rectangle((2, 2, 15, 15), radius=3, fill='#275e70', outline=BLUE)
        d.point((8, 5), '#f2ebd4')
        d.line((8, 8, 8, 12), fill='#f2ebd4', width=2)
    elif name == 'coke_oven':
        d.polygon([(2, 6), (8, 2), (14, 5), (14, 12), (7, 15), (2, 12)], fill='#765440')
        d.line((2, 6, 7, 9, 14, 5), fill='#c78e65')
        d.line((7, 9, 7, 14), fill='#302a28')
        d.rectangle((9, 8, 12, 11), fill='#312c27')
        d.line((9, 11, 12, 11), fill=GOLD)
    elif 'lock' in name:
        d.arc((5, 2, 10, 9), 180, 360, fill=LIT, width=2)
        d.rectangle((4, 7, 11, 13), fill=GOLD, outline=DARK)
        d.point((8, 10), DARK)
    else:
        if name == 'button_maintenance':
            d.rectangle((0, 0, w-1, h-1), fill=PANEL, outline=METAL)
        d.rounded_rectangle((2, 2, w-3, h-3), radius=2, fill=DARK, outline=METAL)
        if 'fluid' in name:
            d.polygon([(6, 5), (4, 9), (5, 11), (7, 11), (8, 9)], fill=BLUE)
        elif 'maintenance' in name:
            d.line((6, 12, 13, 5), fill=GOLD, width=3)
            d.line((9, 5, 13, 9), fill=GOLD, width=2)
            return im
        d.line((6, h//2, w-5, h//2), fill=TEAL, width=2)
        d.line((w-8, h//2-3, w-5, h//2, w-8, h//2+3), fill=TEAL)
    return im


def tool(path):
    im, d = canvas()
    name = Path(path).stem
    body = any(x in name for x in ('body', 'handle', 'overlay'))
    if name == 'hammer_overlay':
        d.line((6, 8, 12, 3, 15, 4), fill=METAL, width=2)
        d.line((12, 4, 14, 6), fill=LIT, width=2)
    elif name == 'wrench_overlay':
        d.line((3, 4, 5, 6, 10, 11, 13, 13), fill=METAL, width=2)
        d.point((7, 8), LIT)
    elif name == 'wrench_electric':
        d.line((1, 2, 2, 5, 5, 6, 7, 7), fill=LIT, width=2)
        d.point((5, 3), METAL)
    elif name == 'handle_electric_screwdriver':
        d.polygon([(5, 6), (8, 5), (13, 10), (14, 13), (11, 14), (7, 10)], fill=DARK, outline=METAL)
        d.line((7, 7, 10, 10), fill=GOLD, width=2)
    elif 'chainsaw' in name:
        if body:
            d.polygon([(3, 9), (7, 5), (10, 6), (9, 10), (7, 13), (4, 12)], fill=DARK, outline=METAL)
            d.line((5, 10, 7, 8, 8, 9), fill=GOLD)
        else:
            d.polygon([(6, 7), (11, 2), (14, 1), (15, 3), (13, 5), (8, 9)], fill=METAL, outline=DARK)
            for x, y in ((13, 2), (11, 4), (9, 6)):
                d.line((x, y, x+1, y+1), fill=LIT)
    elif body:
        d.polygon([(3, 4), (6, 3), (11, 7), (11, 10), (9, 12), (6, 10)], fill=DARK, outline=METAL)
        d.line((6, 5, 9, 8), fill='#849490')
    else:
        d.polygon([(1, 1), (6, 4), (8, 7), (4, 6)], fill=METAL, outline=DARK)
        d.line((3, 3, 5, 4), fill=LIT)
        d.point((7, 8), DARK)
    return im


def special(path, frame):
    name = Path(path).stem
    if 'nano_saber' in path:
        im, d = canvas()
        d.line((2, 14, 6, 10), fill=DARK, width=3)
        d.line((4, 8, 8, 12), fill=GOLD, width=2)
        d.line((6, 10, 13, 3), fill=(BLUE, TEAL)[frame%2] if name == 'active' else METAL, width=2)
        return im
    if 'jetpack' in path or 'foam_sprayer' in path:
        im, d = canvas()
        if 'jetpack' in path:
            power = int(name)
            d.polygon([(2, 6), (4, 3), (6, 4), (7, 2), (9, 2), (10, 4), (12, 3), (14, 6),
                       (14, 12), (11, 14), (9, 11), (7, 11), (5, 14), (2, 12)], fill=DARK)
            for x in (4, 11):
                d.line((x, 5, x, 10), fill=LIT, width=2)
                d.line((x, 12, x, 13), fill=GOLD if power > 3 else METAL, width=2)
            d.rectangle((7, 4, 9, 10), fill=GLASS)
            for i in range(4):
                d.point((8, 9-i), TEAL if power >= 2*i+1 else METAL)
                if power >= 2*i+2:
                    d.point((9, 9-i), TEAL)
        else:
            d.polygon([(2, 3), (5, 2), (10, 5), (9, 8), (6, 8), (10, 13), (8, 14), (4, 10), (4, 7), (2, 6)], fill=DARK)
            d.line((3, 4, 6, 4, 9, 6), fill=LIT, width=2)
            d.line((7, 9, 11, 12, 10, 14), fill=GOLD, width=2)
        return im
    if '/locker/' in path and name[-3:].isdigit():
        im, d = canvas()
        n = int(name[-3:])-1
        if n >= 10:
            d.line((6, 11, 7, 8, 9, 8, 10, 11), fill=GOLD if n == 10 else TEAL)
        else:
            glyphs = ('111101101101111','010110010010111','111001111100111','111001111001111','101101111001001',
                      '111100111001111','111100111101111','111001010010010','111101111101111','111101111001111')
            for i, mark in enumerate(glyphs[n]):
                if mark == '1':
                    d.point((7+i%3, 8+i//3), '#728584')
        return im
    if 'pipe_blocked' in name:
        im, d = canvas()
        d.rectangle((1, 1, 14, 14), outline=METAL, width=2)
        for x, y in ((2, 2), (12, 12), (2, 12), (12, 2)):
            d.point((x, y), GOLD)
        return im
    return machine(path, frame)


def design(path, old):
    if path.endswith('sifter_casing.png'):
        return sifter('NSEW')
    if path.endswith('sifter_casing_ctm.png'):
        atlas = Image.new('RGBA', (32, 32))
        for x, y, edges, elbow in ((0, 0, '', False), (16, 0, 'WE', False), (0, 16, 'NS', False), (16, 16, '', True)):
            atlas.paste(sifter(edges, elbow), (x, y))
        return atlas
    if path.startswith('gui/'):
        return gui(path, old.size)
    if path.startswith('block/cover/') or path.endswith('/blocked/pipe_blocked.png'):
        unit = old.width
        fn = cover if path.startswith('block/cover/') else special
    else:
        unit = 16
        fn = special
    if path.startswith(('block/casings/', 'block/foam/', 'block/reinforced_foam.png', 'block/clipboard/', 'block/door/')):
        fn = lambda p, _: casing(p)
    elif path.startswith('item/tools/'):
        fn = lambda p, _: tool(p)
    elif path.startswith('item/') and not any(x in path for x in ('nano_saber', 'jetpack', 'foam_sprayer')):
        fn = lambda p, _: icon(p)
    assert old.width == unit and old.height % unit == 0, (path, old.size)
    im = Image.new('RGBA', old.size)
    for j in range(old.height // unit):
        panel = fn(path, j)
        if unit != 16:
            panel = panel.resize((unit, unit), Image.Resampling.NEAREST)
        im.paste(panel, (0, j*unit))
    return im


def sheets(folder, reviewed):
    grouped = defaultdict(list)
    for path, before, after in reviewed:
        group = path.split('/')[0]
        if group == 'block':
            group = path.split('/')[1] if path.count('/') > 1 else 'foam'
        grouped[group].append((path, before, after))
    for group, entries in sorted(grouped.items()):
        pairs = {}
        for path, before, after in entries:
            # Many controllers share the same old and new frame strips.
            key = before.size, before.tobytes(), after.tobytes()
            if key not in pairs:
                pairs[key] = (path, before, after, [])
            pairs[key][3].append(path)
        for ix, batch in enumerate(batched(pairs.values(), 48), 1):
            im = Image.new('RGB', (1040, 64 + ((len(batch)+3)//4)*125), '#18272b')
            d = ImageDraw.Draw(im)
            d.text((18, 12), f'ZEDTECH CLEARANCE / {group.upper()} / {ix}', fill='#d3ece9', font_size=20)
            d.text((18, 38), 'Fork baseline at left; new art at right. Identical sprite pairs grouped.', fill='#a5c2bf')
            for j, (path, before, after, occurrences) in enumerate(batch):
                u, v = (j%4)*260+10, (j//4)*125+65
                d.rectangle((u, v, u+248, v+118), fill='#26383c')
                d.text((u+6, v+5), Path(path).parent.name[:32] + (f' (+{len(occurrences)-1})' if len(occurrences)>1 else ''), fill='#c1dddb', font_size=11)
                d.text((u+6, v+20), Path(path).name[:39], fill='#c1dddb', font_size=11)
                for x, sprite in ((u+13, before), (u+128, after)):
                    if sprite.height > 64 and sprite.height % sprite.width == 0:
                        sprite = sprite.crop((0, 0, sprite.width, min(sprite.height, sprite.width*4)))
                    scale = min(96/sprite.width, 78/sprite.height, 4)
                    sprite = sprite.resize((round(sprite.width*scale), round(sprite.height*scale)), Image.Resampling.NEAREST)
                    im.paste(sprite, (x, v+38), sprite)
            im.save(folder / f'zedtech-{group}-{ix}.png', optimize=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--manifest', type=Path, default=Path('tools/art/zed_sprite_paths.txt'))
    parser.add_argument('--write', action='store_true')
    parser.add_argument('--sheets', type=Path)
    a = parser.parse_args()
    outputs = []
    seen = set()
    for line in a.manifest.read_text().splitlines():
        if not line or line.startswith('#'):
            continue
        family, *names = line.split()
        if names == ['@controllers']:
            names = ['overlay_front' + suffix for suffix in ('', '_active', '_active_emissive', '_emissive', '_paused', '_paused_emissive')]
        for name in names:
            assert re.fullmatch(r'(?:block|gui|item)(?:/[a-z0-9_]+)*', family), family
            assert re.fullmatch(r'[a-z0-9_.]+', name), name
            path = f'{family}/{name}.png'
            assert path not in seen, path
            seen.add(path)
            before = old_image(path)
            sprite = design(path, before)
            assert sprite.size == before.size and sprite.tobytes() != before.tobytes(), path
            assert (sprite.getextrema()[3][0] == 255) == (before.getextrema()[3][0] == 255), path
            outputs.append((path, before, sprite))
    for path, _, sprite in outputs:
        if a.write:
            sprite.save(ROOT / path, optimize=True)
        else:
            with Image.open(ROOT / path) as saved:
                assert sprite.size == saved.size and sprite.tobytes() == saved.convert('RGBA').tobytes(), path
    if a.sheets:
        sheets(a.sheets, outputs)
    print(f'{len(outputs)} original texture PNGs; canvas dimensions and opaque/overlay class checked')


if __name__ == '__main__':
    main()
