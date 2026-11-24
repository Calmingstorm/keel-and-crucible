"""Fork-owned JourneyMap prospecting markers. No map tiles or external icons as input."""

from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path('src/main/resources/assets/journeymap/theme/flat/icon')


def images():
    for fluid in (False, True):
        im = Image.new('RGBA', (24, 24))
        d = ImageDraw.Draw(im)
        d.polygon([(2,6),(6,2),(17,2),(21,6),(21,15),(12,22),(2,15)], fill='#233541', outline='#d3d8c9')
        if fluid:
            d.polygon([(11,4),(13,7),(16,10),(16,13),(14,16),(9,16),(7,13),(7,11)], fill='#56aaa9')
            d.line((8,12,9,10,11,8),fill='#b8eee1')
            d.line((7,18,11,19,15,18),fill='#839898')
        else:
            d.polygon([(5,13),(8,7),(12,6),(14,9),(11,15),(7,16)], fill='#c58051')
            d.line((6,13,9,8,11,7),fill='#f7d38a')
            d.polygon([(12,14),(15,10),(18,10),(17,14),(13,17)],fill='#e7ac61')
            d.point((16,11),fill='#fff0b0')
        yield ROOT/('bedrock_fluids.png' if fluid else 'ore_veins.png'), im.resize((48,48),Image.Resampling.NEAREST)


if __name__ == '__main__':
    for path, image in images(): image.save(path)
