#!/usr/bin/env python3
"""Render the original Primitive Water Pump layer guide, with Pillow and DejaVu."""

import argparse
from pathlib import Path
import re

from PIL import Image, ImageDraw, ImageFont

from machines import ROOT, baseline, decode, deck, pump


DOC_PUMP = Path('docs/content/Gameplay/Steam/assets/primitive_water_pump.png')
JAVA = Path('src/main/java/com/gregtechceu/gtceu/common/data/machines/GTMultiMachines.java')
LAYERS = (('XXXX', 'XXHX', 'SXXX'), ('##F#', 'F##F', '##F#'), ('##F#', 'FFFF', '##F#'))
SIZE = 673, 551
PAPER, PANEL, TEXT, MUTED = '#17242a', '#213238', '#eef4ed', '#b9cac7'
RULE, ACCENT = '#52686a', '#9fd6c3'


def check_layout():
    section = (ROOT / JAVA).read_text().split('.multiblock("primitive_pump",', 1)[1].split('.where(', 1)[0]
    assert 'MultiblockPatternBuilder.start(FRONT, UP, RIGHT)' in section
    rows = re.findall(r'\.slice\("([XFHS#]+)", "([XFHS#]+)", "([XFHS#]+)"\)', section)
    assert tuple(zip(*rows)) == LAYERS


def render():
    out = Image.new('RGB', SIZE, PAPER)
    d = ImageDraw.Draw(out)

    def font(size, bold=False):
        f = 'DejaVuSans-Bold.ttf' if bold else 'DejaVuSans.ttf'
        return ImageFont.truetype(f, size)

    def text(x, y, copy, size, color=TEXT, bold=False, anchor='lt'):
        d.text((x, y), copy, font=font(size, bold), fill=color, anchor=anchor)

    def arrow(x, y, x1, y1):
        d.line((x, y, x1, y1), fill=ACCENT, width=2)
        if y == y1:
            tip = [(x1, y1), (x1-7, y1-4), (x1-7, y1+4)]
        else:
            tip = [(x1, y1), (x1-4, y1+7), (x1+4, y1+7)]
        d.polygon(tip, fill=ACCENT)

    deck_icon = deck('top').convert('RGB')
    icons = {c: Image.new('RGB', (16, 16), PANEL) for c in 'FHS#'}
    icons['X'] = deck_icon
    icons['S'] = deck('side').convert('RGB')
    icons['S'].paste(pump(0), (0, 0), pump(0))
    draw = ImageDraw.Draw(icons['F'])
    draw.rectangle((2, 2, 13, 13), outline='#cc9f70', width=2)
    draw.line((3, 12, 12, 3), fill='#b48153', width=2)
    draw = ImageDraw.Draw(icons['H'])
    draw.rounded_rectangle((1, 1, 14, 14), radius=2, fill='#456970', outline='#9fd6c3')
    draw.polygon([(7, 3), (11, 7), (8, 7), (8, 12), (6, 12), (6, 7), (3, 7)], fill='#d9f0e6')
    draw = ImageDraw.Draw(icons['#'])
    draw.line((5, 8, 10, 8), fill='#758d8c')

    d.rectangle((0, 0, 672, 5), fill=ACCENT)
    text(22, 27, 'PRIMITIVE WATER PUMP', 16, ACCENT, True)
    text(22, 57, 'Build the three layers', 30, TEXT, True)
    text(22, 100, 'Each grid is a top view. Stack the layers from deck to top.', 17, MUTED)

    for i, (label, rows) in enumerate(zip(('01  DECK', '02  MIDDLE', '03  TOP'), LAYERS)):
        x = 21 + 213*i
        d.rounded_rectangle((x, 141, x+203, 361), radius=8, fill=PANEL, outline=RULE)
        text(x+14, 156, label, 16, ACCENT, True)
        tile = 40
        # Java orders slices back to front. Draw the forwardmost row at
        # the top so FRONT is up and the controller is on the front edge.
        for r, row in enumerate(reversed(rows)):
            for col, c in enumerate(row):
                px, py = x+20+col*41, 189+r*41
                out.paste(icons[c].resize((tile, tile), Image.Resampling.NEAREST), (px, py))
                d.rectangle((px, py, px+39, py+39), outline=RULE)
                if c != '#':
                    d.rectangle((px+2, py+23, px+13, py+37), fill=PAPER)
                    text(px+7, py+31, c, 10, TEXT, True, 'mm')
        # Seen from above, rows from bottom to top advance in FRONT.
        arrow(x+24, 344, x+24, 320)
        text(x+36, 325, 'FRONT', 11, MUTED, True)
        arrow(x+101, 332, x+125, 332)
        text(x+133, 325, 'RIGHT', 11, MUTED, True)

    d.line((22, 380, 651, 380), fill=RULE)
    for i, (symbol, copy) in enumerate((('S', 'Controller'), ('H', 'Fluid output hatch'),
                                       ('X', 'Pump Deck'), ('F', 'Treated Wood Frame'),
                                       ('#', 'Any block / air'))):
        x = 24+218*(i//2)
        y = 392+42*(i%2)
        out.paste(icons[symbol].resize((30, 30), Image.Resampling.NEAREST), (x, y))
        text(x+38, y+7, copy, 15)

    d.rounded_rectangle((21, 483, 652, 530), radius=6, fill=PANEL)
    text(32, 499, 'Face the controller toward FRONT. The hatch sits in the deck.', 16, TEXT, True)
    return out


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('write', 'check'))
    parser.add_argument('--baseline', default='aafe479db')
    parser.add_argument('--sheet', type=Path, help='Optional local PNG outside the repository')
    args = parser.parse_args()
    check_layout()
    out = render()
    original = decode(baseline(args.baseline, DOC_PUMP)).convert('RGB')
    assert original.size == out.size == SIZE
    if args.action == 'write':
        out.save(ROOT / DOC_PUMP, optimize=True)
    actual = Image.open(ROOT / DOC_PUMP).convert('RGB')
    assert actual.tobytes() == out.tobytes() != original.tobytes()
    if args.sheet:
        assert not args.sheet.resolve().is_relative_to(ROOT)
        img = Image.new('RGB', (1382, 605), PANEL)
        d = ImageDraw.Draw(img)
        labels = ImageFont.truetype('DejaVuSans-Bold.ttf', 16)
        for x, label, pic in [(12, 'BEFORE / DOCUMENTATION SCREENSHOT', original),
                              (697, 'AFTER / ORIGINAL ASSEMBLY DIAGRAM', out)]:
            d.text((x, 14), label, font=labels, fill=TEXT)
            img.paste(pic, (x, 42))
        img.save(args.sheet, optimize=True)
    print('Pump diagram matches the Java pattern and baseline dimensions (673 x 551).')


if __name__ == '__main__':
    main()
