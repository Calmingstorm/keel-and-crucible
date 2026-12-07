#!/usr/bin/env python3
"""Original material blocks, ore masks and molten-fluid tiles for Keel & Crucible."""

import argparse
from io import BytesIO
from math import cos, pi, sin
from pathlib import Path
import subprocess
from zlib import crc32

from PIL import Image, ImageDraw


ROOT = Path(__file__).resolve().parents[2]
TEXTURES = Path("src/main/resources/assets/gtceu/textures/block/material_sets")
BASELINE = "aafe479db242ebbda29de33c76dbca9b5a84b9a6"
BLOCKS = "fine glass lapis netherstar opal paper powder sand shiny wood".split()
EXACT = {f"{m}/block.png" for m in BLOCKS} | set("""
diamond/ore_small.png diamond/ore_small_emissive.png
dull/ore_small.png dull/ore_small_emissive.png fluid/liquid.png
paper/ore.png paper/ore_emissive.png paper/ore_small.png paper/frame_gt.png paper/wire_side.png
powder/foil.png powder/frame_gt.png powder/wire.png rough/ore.png rough/ore_emissive.png
""".split())
RELATED = {f"{m}/block_secondary.png" for m in "fine lapis netherstar opal sand shiny wood".split()}
RELATED |= {f"{m}/{size}{layer}.png" for m in ("diamond", "dull", "paper", "rough")
            for size in ("ore", "ore_small") for layer in ("", "_layer2", "_emissive", "_emissive_layer2")
            if not (m == "paper" and size == "ore_small" and layer.startswith("_emissive"))} - EXACT
TARGETS = sorted(EXACT | RELATED)


def gray(value, alpha=255):
    q = max(0, min(255, int(value)))
    return (q, q, q, alpha)


def noise(x, y, salt):
    n = (((x & 15) + 13) * 0x45d9f3b ^ ((y & 15) + 23) * 0x119de1f3 ^ salt) & 0xffffffff
    n = ((n ^ (n >> 16)) * 0x45d9f3b) & 0xffffffff
    return ((n ^ (n >> 16)) % 17) - 8


def storage(material, secondary=False):
    im = Image.new("RGBA", (16, 16))
    draw = ImageDraw.Draw(im)
    if material == "glass":
        # Upright bars and bevel fasteners keep a transparent window between them.
        draw.rectangle((0, 0, 15, 15), outline=gray(178, 174))
        for x, y in ((1, 1), (12, 1), (1, 12), (12, 12)):
            draw.rectangle((x, y, x + 2, y + 2), outline=gray(208, 223))
        draw.line(((3, 8), (8, 3)), fill=gray(231, 125))
        draw.line(((3, 10), (5, 8)), fill=gray(220, 84))
        draw.line(((11, 12), (13, 10)), fill=gray(193, 120))
        return im
    seed = crc32(material.encode())
    for y in range(16):
        for x in range(16):
            bevel = 17 if 0 in (x, y) else -24 if 15 in (x, y) else 0
            fleck = noise(x, y, seed)
            if material in ("fine", "powder", "sand"):
                value = 166 + fleck * (2 if material != "fine" else 1) + bevel
                if material == "sand":
                    value += (10, 1, -8, 3)[(y + (x // 4) % 2) % 4]
                elif material == "powder":
                    value -= 18 if (x - 2 * y) % 11 in (0, 1) else 0
            elif material in ("wood", "paper"):
                line = (x + y // 5) % 6 if material == "wood" else (y + x // 7) % 5
                value = 173 + (15, 4, -16, -3, 5, 10)[line] + fleck + bevel
            else:
                facet = (x // 4 + y // 4 * 2 + seed) % 5
                value = 156 + facet * 15 + bevel + fleck // 2
                if material == "netherstar" and (x == y or x + y == 15):
                    value += 29
                elif material == "opal" and (x + 2 * y) % 13 < 3:
                    value += 23
                elif material == "shiny":
                    value += int(34 * cos((x + y) * pi / 8))
            if secondary:
                stripe = (x // 4 + y // 4 * 2 + seed) % 5
                if material in ("fine", "sand", "wood"):
                    lit = (x + (y // 4 if material == "wood" else 3 * y)) % 11 == 0
                else:
                    lit = (stripe == 2 and (x + y) % 4 < 2) or (x == y and material == "netherstar")
                if lit:
                    im.putpixel((x, y), gray(value + 34, 175 if value > 157 else 107))
            else:
                im.putpixel((x, y), gray(value))
    return im


# Four signed center layouts. Size and facet geometry are specified independently
# of the old bitmap; all screen and emissive variants share these masks.
CENTERS = {
    "diamond": ((5, 5), (10, 10), (11, 4), (4, 11)),
    "dull": ((4, 5), (10, 5), (7, 10), (11, 11)),
    "paper": ((5, 4), (10, 7), (4, 10), (9, 12)),
    "rough": ((5, 5), (11, 8), (6, 11), (9, 3)),
}


def ore(material, name):
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    second = "layer2" in name
    emissive = "emissive" in name
    small = "small" in name
    for i, (x, y) in enumerate(CENTERS[material]):
        if small:
            poly = [(x, y-1), (x+1, y), (x, y+1), (x-1, y)]
        elif i % 2:
            poly = [(x-2, y-1), (x, y-2), (x+2, y), (x+1, y+2), (x-1, y+2)]
        else:
            poly = [(x-2, y), (x-1, y-2), (x+1, y-2), (x+2, y), (x+1, y+2), (x-1, y+1)]
        if not second:
            d.polygon(poly, fill=gray(167 if emissive else 127))
            d.line((poly[0], poly[1]), fill=gray(221 if emissive else 201))
            d.point((x, y), fill=gray(210 if emissive else 170))
        else:
            d.point((x, y), fill=gray(238 if emissive else 218, 200 if emissive else 170))
            if not small:
                d.point((x, y-1), fill=gray(227, 145 if emissive else 110))
    return im


def fitting(material, name):
    im = Image.new("RGBA", (16, 16))
    d = ImageDraw.Draw(im)
    if name == "frame_gt":
        d.rectangle((0, 0, 15, 15), outline=gray(157), width=2)
        d.rectangle((0, 0, 15, 15), outline=gray(198))
        for t in (3, 12):
            for u in (0, 15):
                d.point(((t, u), (u, t)), fill=gray(101))
        for x, y in ((2, 2), (13, 2), (2, 13), (13, 13)):
            d.point((x, y), fill=gray(129))
        if material == "powder":
            d.line(((2, 4), (4, 2)), fill=gray(180))
            d.line(((11, 13), (13, 11)), fill=gray(180))
        return im
    for y in range(16):
        for x in range(16):
            if name == "foil":
                v = 174 + 19 * sin(pi * (x + y) / 4)
                if x in (1, 14) or y in (1, 14):
                    v += 22
            elif material == "paper":
                v = (157, 185, 193, 174, 133, 119, 152, 172)[(y + (x // 4) % 2) % 8]
            else:
                v = (131, 154, 199, 216, 184, 148, 119, 123)[(y + x // 8) % 8]
            im.putpixel((x, y), gray(v + noise(x, y, 91) // 2))
    return im


def liquid():
    im = Image.new("RGBA", (16, 512))
    for frame in range(32):
        t = frame * pi / 16
        for y in range(16):
            for x in range(16):
                a = x * pi / 8
                b = y * pi / 8
                wave = sin(a + 2*b - t + 0.55*cos(b + t))
                eddy = cos(2*a - b + t + 0.5*sin(a - t))
                crest = abs(sin(a - b + t + 0.4*cos(b))) ** 9
                im.putpixel((x, frame*16+y), gray(158 + 23*wave + 19*eddy + 34*crest, 238))
    return im


def draw_asset(p):
    material, filename = p.split("/")
    name = filename.removesuffix(".png")
    if material == "fluid":
        return liquid()
    if name.startswith("ore"):
        return ore(material, name)
    if name.startswith("block"):
        return storage(material, name == "block_secondary")
    return fitting(material, name)


def png(image):
    b = BytesIO()
    image.save(b, format="PNG", compress_level=9)
    return b.getvalue()


def original(p):
    rel = (TEXTURES / p).as_posix()
    b = subprocess.check_output(["git", "-C", str(ROOT), "show", BASELINE + ":" + rel])
    with Image.open(BytesIO(b)) as im:
        return im.convert("RGBA")


def review(sprites, path):
    selections = (len(sprites) + 4) // 5
    im = Image.new("RGB", (982, 68 + 90 * selections), "#151a1f")
    d = ImageDraw.Draw(im)
    d.text((12, 10), "KEEL & CRUCIBLE / MATERIAL BLOCKS", fill="#eff2eb")
    d.text((12, 30), "Left: baseline / right: original tile, 2x2 repeat. Fluid shows frame 0.", fill="#aebbc2")
    for i, (p, sprite) in enumerate(sprites.items()):
        x, y = 12 + (i % 5)*194, 57 + (i // 5)*90
        d.text((x, y), p, fill="#e0e7ec")
        for col, img in enumerate((original(p), sprite)):
            tile = img.crop((0, 0, 16, 16)).resize((32, 32), Image.Resampling.NEAREST)
            for b in range(2):
                for a in range(2):
                    spot = (x + col*74 + a*32, y + 17 + b*32)
                    d.rectangle((*spot, spot[0]+31, spot[1]+31), fill="#273139" if (a+b)%2 else "#333d44")
                    im.paste(tile, spot, tile)
    path.parent.mkdir(parents=True, exist_ok=True)
    im.save(path, compress_level=9)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / TEXTURES)
    parser.add_argument("--check", action="store_true")
    parser.add_argument("--sheet", type=Path)
    args = parser.parse_args()
    sprites = {p: draw_asset(p) for p in TARGETS}
    for p, im in sprites.items():
        dest = args.output / p
        data = png(im)
        if args.check:
            assert data == dest.read_bytes(), p
        else:
            dest.parent.mkdir(parents=True, exist_ok=True)
            dest.write_bytes(data)
    if args.sheet:
        review(sprites, args.sheet)
    print(f"{'Verified' if args.check else 'Rendered'} {len(sprites)} block PNGs ({len(EXACT)} exact-source targets and {len(RELATED)} siblings).")


if __name__ == "__main__":
    main()
