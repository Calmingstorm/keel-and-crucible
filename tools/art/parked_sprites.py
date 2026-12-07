"""Original pixels for inactive drafts that are nevertheless shipped in the JAR."""

from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path('src/main/resources/assets/gtceu/textures')
MARKS = {
    'computer': ('######', '#....#', '#....#', '######', '..##..', '.####.'),
    'energy':   ('...##.', '..##..', '.####.', '...##.', '..##..', '.##...'),
    'fluid':    ('..#...', '.###..', '.####.', '######', '#.####', '.####.'),
    'item':     ('..##..', '.####.', '##..##', '#.##.#', '##..##', '..##..'),
    'machine':  ('.#..#.', '######', '#.##.#', '#....#', '######', '.#..#.'),
}


def assets():
    for name, rows in MARKS.items():
        im = Image.new('RGBA', (18, 36))
        d = ImageDraw.Draw(im)
        for y, color in ((0, '#9aa9a6'), (18, '#87e5b9')):
            d.rectangle((0, y, 17, y + 17), fill='#35454d', outline='#17262c')
            d.line((1, y + 14, 1, y + 1, 15, y + 1), fill='#637a7c')
            for j, row in enumerate(rows):
                for i, p in enumerate(row):
                    if p == '#':
                        d.point((6 + i, 6 + y + j), fill=color)
            d.line((3, y + 15, 5, y + 15), fill=color)
        yield ROOT / f'block/cover/cover_interface_{name}_button.png.disabled', im
    for height, state in [(3, 'on'), (5, 'off')]:
        im = Image.new('RGBA', (14, height), '#29393e')
        d = ImageDraw.Draw(im)
        d.line((1, 1, 10 if state == 'on' else 4, 1), fill='#83cbaa' if state == 'on' else '#af816b')
        yield ROOT / f'block/cover/cover_interface_machine_{state}_proxy.png.disabled', im
    page = Image.new('RGBA', (70, 70))
    d = ImageDraw.Draw(page)
    d.polygon([(6, 3), (58, 3), (64, 9), (64, 66), (6, 66)], fill='#e2d6ae', outline='#726754')
    d.line((57, 4, 57, 10, 63, 10), fill='#a39473')
    for y in range(20, 61, 7):
        d.rectangle((12, y - 2, 15, y + 1), outline='#968765')
        d.line((20, y, 55 - (y % 3) * 3, y), fill='#b5a98a')
    d.line((12, 12, 31, 12), fill='#70695d', width=2)
    yield ROOT / 'item/clipboard/page.png.enable_me_when_added_fix_size_to_be_power_of_2', page


if __name__ == '__main__':
    for path, img in assets():
        img.save(path, format='PNG')
