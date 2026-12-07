"""Foundry sprite masters. Draw on blank canvases, without reading legacy pixels.

From the root: python3 tools/art/foundry_tiles.py (requires Pillow).
"""

from pathlib import Path
import math
import random
from PIL import Image, ImageDraw

ROOT = Path("src/main/resources/assets/gtceu/textures")


def shift(rgb, n):
    return tuple(max(0, min(255, c + n)) for c in rgb)


def canvas(w=16, h=16, color=0):
    im = Image.new("RGBA", (w, h), color)
    return im, ImageDraw.Draw(im)


def stone(material, name):
    col = {
        "basalt": (64, 66, 71),
        "black_granite": (48, 43, 55),
        "marble": (190, 191, 183),
        "red_granite": (140, 72, 58),
        "dark_concrete": (78, 72, 62),
        "light_concrete": (161, 153, 140),
    }[material]
    rng = random.Random(material)
    im, d = canvas(color=col)
    sites = [(1, 2), (9, 1), (4, 7), (13, 8), (2, 13), (9, 12)]
    dark, light = shift(col, -29), shift(col, 22)
    for y in range(16):
        for x in range(16):
            if name.startswith("cobble"):
                ds = sorted(
                    (min(abs(x - a), 16 - abs(x - a)) ** 2 + min(abs(y - b), 16 - abs(y - b)) ** 2, j)
                    for j, (a, b) in enumerate(sites)
                )
                delta = ds[1][0] - ds[0][0]
                n = -28 if delta < 6 else 13 if delta < 14 else ds[0][1] * 2 - 7
            else:
                n = int(6 * math.sin((x + 2 * y) * 0.8) + rng.choice([-6, -2, 1, 4, 7]))
                if material == "black_granite" and rng.randrange(21) == 0:
                    n += 18
            d.point((x, y), fill=shift(col, n))
    if name.startswith(("bricks", "tiled")):
        w, h = (4, 4) if "small" in name else (8, 8) if "square" in name or "tiled" in name else (8, 4)
        for y in range(0, 16, h):
            d.line((0, y, 15, y), fill=dark)
            for x in range(-w, 16, w):
                x += w // 2 if y % (2 * h) and "bricks" in name else 0
                d.line((x, y, x, y + h - 1), fill=dark)
                d.line((x + 1, y + 1, x + w - 3, y + 1), fill=light)
    if "mossy" in name:
        for x, y in [(0, 1), (2, 10), (7, 5), (10, 13), (14, 7)]:
            d.line((x, y, x + 1, y, x + 2, y - 1), fill=(92, 103, 64))
            d.point((x, y + 1), fill=(70, 83, 56))
    if "cracked" in name:
        d.line((9, 1, 8, 2, 8, 4, 6, 6, 7, 7, 5, 10), fill=shift(col, -33))
    if name in ("polished", "chiseled"):
        d.rectangle((0, 0, 15, 15), outline=dark)
        d.line((1, 13, 1, 1, 14, 1), fill=light)
        if name == "chiseled":
            for r in (5, 2):
                d.polygon([(7, 7 - r), (7 + r, 7), (7, 7 + r), (7 - r, 7)], outline=light)
    if name.startswith("windmill"):
        for k in range(4):
            d.line((0, 4, 7, 4, 7, 0), fill=dark)
            d.line((0, 5, 8, 5, 8, 0), fill=light)
            im = im.transpose(Image.Transpose.ROTATE_90)
            d = ImageDraw.Draw(im)
        if name.endswith("b"):
            im = im.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
    return im


def wood(treated, boards=True, w=16, h=16):
    col = (111, 73, 49) if treated else (147, 113, 76)
    im, d = canvas(w, h, col)
    rng = random.Random(64)
    for y in range(h):
        for x in range(w):
            f = 4 * math.sin(math.tau * x / 16 + y) + 4 * math.cos(y * 2.5)
            n = (
                -28
                if boards and y % 8 == 0
                else 13 if boards and y % 8 == 1 else int(f) + rng.randrange(-3, 4)
            )
            d.point((x, y), fill=shift(col, n))
    if boards:
        for y in range(0, h, 8):
            x = (4 + y) % 16
            for j in range(x, w, 16):
                d.line((j, y, j, y + 7), fill=shift(col, -23))
                d.point((j + 2, y + 3), fill=shift(col, -12))
    return im


def metal(bronze=False):
    col = (165, 123, 67) if bronze else (196, 196, 196)
    im, d = canvas(color=col)
    d.rectangle((0, 0, 15, 15), outline=shift(col, -45))
    d.line((1, 14, 1, 1, 14, 1), fill=shift(col, 22))
    d.line((3, 13, 12, 13, 13, 12), fill=shift(col, -15))
    for x, y in ((3, 3), (12, 12)):
        d.line((x, y + 1, x + 1, y), fill=shift(col, -57))
        d.point((x, y), fill=shift(col, 26))
    return im


def ore(material, second):
    im, d = canvas(color=0 if second else (90, 90, 90))
    rng = random.Random(material)
    for y in range(-5, 18, 6):
        for x in range(-7, 18, 7):
            a = x + (3 if y % 12 == 1 else 0)
            b = y + rng.randrange(2)
            k = rng.randrange(132, 210)
            if second:
                d.polygon(
                    [(a, b + 2), (a + 3, b), (a + 6, b + 1), (a + 3, b + 3)], fill=(220, 220, 220, 135)
                )
            else:
                d.polygon(
                    [(a, b + 2), (a + 3, b), (a + 6, b + 1), (a + 6, b + 3), (a + 3, b + 5), (a, b + 4)],
                    fill=(k, k, k),
                )
                d.line((a, b + 3, a + 2, b + 1, a + 4, b + 1), fill=(232, 232, 232))
                d.line((a + 3, b + 4, a + 5, b + 3), fill=(111, 111, 111))
    return im


def glass(opaque):
    im, d = canvas(color=(196, 230, 221, 62) if opaque else 0)
    d.line((0, 15, 0, 0, 15, 0), fill=(181, 212, 208, 230))
    d.line((1, 15, 15, 15, 15, 1), fill=(106, 145, 151, 210))
    for x, y in [(2, 6), (4, 5), (10, 11)]:
        d.line((x, y, x + 2, y - 2), fill=(225, 244, 245, 142))
    return im


def reactor(name, fluid):
    im, d = canvas()
    bright = ((72, 228, 204) if fluid else (255, 197, 83)) if "active" in name else (105, 120, 118)
    face = name.split("_")[1]
    d.polygon(
        [(2, 4), (4, 2), (11, 2), (13, 4), (13, 12), (12, 13), (3, 13), (2, 12)],
        fill="#414956",
        outline="#252a30",
    )
    d.line((3, 10, 3, 4, 5, 3, 11, 3), fill="#a1aeb8")
    if face == "front":
        d.rectangle((4, 5, 11, 10), fill="#192b36")
        d.line((5, 9, 7, 9, 7, 7, 9, 7, 9, 6, 10, 6), fill=bright)
        for x in (5, 8, 10):
            d.point((x, 12), fill=bright)
    elif face == "back":
        for y in (5, 9):
            d.rectangle((4, y, 11, y + 2), fill="#263039")
            d.line((5, y + 1, 9, y + 1), fill=bright)
    elif face == "top":
        d.ellipse((4, 4, 11, 11), outline="#ced5d4")
        d.line((6, 9, 9, 6), fill=bright)
        d.point((8, 9), fill=bright)
    else:
        for x in (5, 8, 11):
            d.line((x, 5, x - 1, 10), fill=bright)
    return im


def solar(name):
    tiers = [
        "solarpanel" + s for s in ("", "_ulv", "_lv", "_mv", "_hv", "_ev", "_iv", "_luv", "_zpm", "_uv")
    ]
    k = tiers.index(name)
    cols = [
        "#8e9ca6",
        "#777c86",
        "#a28e7b",
        "#73a3bc",
        "#a99b61",
        "#a183bd",
        "#7596c5",
        "#b3a9a4",
        "#b185ab",
        "#7ebfae",
    ]
    im, d = canvas(color="#344250")
    d.rectangle((0, 0, 15, 15), outline=cols[k])
    d.line((1, 14, 14, 14), fill="#1a2834")
    for y in (2, 8):
        for x in (2, 6, 10):
            d.rectangle((x, y, x + 2, y + 4), fill="#244379")
            d.line((x, y + 3, x + 2, y + 1), fill="#436699")
            d.point((x + 2, y), fill="#819eb7")
    return im


ICONS = {
    "helmet": [
        "   ######   ",
        "  #+++oo+#  ",
        " #++o+++++# ",
        "#++====++++#",
        "#==========#",
        "##+      +##",
        " #+  ==  +# ",
        " ##      ## ",
    ],
    "chestplate": [
        " ###    ### ",
        "#++##  ##++#",
        "#++o####o++#",
        "##++++++++##",
        " #==++++==# ",
        " #+++==+++# ",
        "  #++oo++#  ",
        "  #==++==#  ",
        "  ########  ",
    ],
    "boots": [
        " ####  #### ",
        " #++#  #++# ",
        " #==#  #==# ",
        " #++#  #++# ",
        "##o+#  #+o##",
        "#+==#  #==+#",
        "#####  #####",
    ],
    "leggings": [
        "##########",
        "#++oooo++#",
        "#==++++==#",
        "#++#++#++#",
        "#++####++#",
        "#o+#  #+o#",
        "#==#  #==#",
        "#++#  #++#",
        "####  ####",
    ],
}


def icon(name):
    im, d = canvas()
    rows = ICONS[name]
    x0 = (16 - len(rows[0])) // 2
    y0 = (16 - len(rows)) // 2
    for y, row in enumerate(rows):
        for x, v in enumerate(row):
            if v != " ":
                d.point(
                    (x + x0, y + y0),
                    fill={"#": "#414141", "+": "#bcbcbc", "=": "#858585", "o": "#eeeeee"}[v],
                )
    return im


def armor(name):
    im, d = canvas(64, 32)
    lower = "layer_2" in name
    overlay = "overlay" in name

    # Unwrapped cuboids of the humanoid model, not a mask sampled from a skin.
    def band(x, y, w, h, leg=False):
        if not overlay:
            d.rectangle((x, y, x + w - 1, y + h - 1), fill="#adadad")
            d.line((x, y + 1, x + w - 1, y + 1), fill="#dedede")
            d.line((x, y + h - 2, x + w - 1, y + h - 2), fill="#777777")
            d.point((x + 1, y + 2), fill="#686868")
        elif leg and lower:
            d.line((x, y + 2, x + w - 1, y + 2), fill="#685644")

    if not lower:
        band(8, 0, 16, 8)
        band(0, 8, 8, 7)
        band(8, 8, 8, 3)
        band(16, 8, 8, 7)
        band(24, 8, 8, 7)
        band(44, 16, 8, 4)
        band(40, 20, 16, 5)
        band(4, 16, 8, 4)
        band(0, 27, 16, 5)
    band(20, 16, 16, 4)
    band(16, 20 if not lower else 28, 24, 10 if not lower else 4, True)
    if lower:
        band(4, 16, 8, 4)
        band(0, 20, 16, 10, True)
    return im


def sign(path):
    treated = "treated" in path
    hanging = "hanging" in path
    if path.startswith("entity/"):
        im, d = canvas(64, 32)
        board = wood(treated, True, 64, 32)
        # Board face surfaces of the sign's box UV; extra unused UV space is not rendered.
        if hanging:
            im.paste(board.crop((0, 0, 32, 14)), (0, 10))
            im.paste(board.crop((0, 0, 32, 6)), (0, 0))
            for x in (6, 12, 18):
                for y in (6, 8, 10):
                    d.line((x, y, x + 1, y + 1), fill="#a1a8a5")
            im.paste(board.crop((0, 0, 8, 20)), (32, 4))
        else:
            im.paste(board.crop((0, 0, 52, 16)), (0, 0))
            im.paste(board.crop((0, 0, 8, 14)), (0, 16))
        return im
    im, d = canvas()
    woodcol = "#906045" if treated else "#a88559"
    if hanging:
        for x in (3, 12):
            d.line((x, 1, x + 1, 2, x, 3, x + 1, 4, x, 5), fill="#aeb3b6")
    else:
        d.rectangle((7, 9, 8, 15), fill="#624b3d")
    d.rectangle((1, 5, 14, 12), fill="#453629")
    d.rectangle((2, 6, 13, 11), fill=woodcol)
    d.line((2, 8, 13, 8), fill="#78563d")
    d.line((2, 6, 7, 6), fill="#c7a074")
    d.point((12, 10), fill="#d1af87")
    return im


def master(p):
    path = p.relative_to(ROOT).as_posix()
    name = p.stem
    if path.startswith("block/stones/"):
        return stone(p.parent.name, name)
    if "naquadah_reactor" in path:
        return reactor(name, "fluid/" in path)
    if "/solar/" in path:
        return solar(name)
    if "item/armor/" in path:
        return icon(name)
    if "metal_layer" in name:
        return armor(name)
    if "sign" in path:
        return sign(path)
    if "clipboard" in path:
        return wood(True, False)
    if "planks" in name or "wooden_drum" in path:
        return wood("treated" in name or "drum" in path)
    if "stripped_rubber" in name:
        return wood(False, False).transpose(Image.Transpose.ROTATE_90)
    if "glass" in name:
        return glass(name == "tempered_glass")
    if "raw_ore_block" in name:
        return ore(p.parent.name, "secondary" in name)
    if name == "block_secondary":
        im, d = canvas()
        d.line((2, 12, 2, 2, 12, 2), fill=(231, 231, 231, 91))
        return im
    if "bronze" in path and path.startswith("block/") or name == "block":
        return metal("bronze" in path)
    if name == "submerged_fluid_overlay":
        im, d = canvas(color=(72, 83, 83, 103))
        for x, y in ((0, 4), (7, 9), (12, 3)):
            d.line((x, y, x + 2, y - 1, x + 4, y - 1), fill=(151, 161, 161, 112))
        return im
    if "slot" in path:
        col = (
            (133, 104, 74)
            if "bronze" in path or "primitive" in path
            else (68, 78, 82) if any(w in path for w in ("dark", "fluid", "steel")) else (129, 130, 128)
        )
        im, d = canvas(18, 18, col)
        d.rectangle((0, 0, 17, 17), outline=shift(col, -44))
        d.line((1, 15, 1, 1, 16, 1), fill=shift(col, -22))
        d.line((2, 16, 16, 16, 16, 2), fill=shift(col, 33))
        d.point((2, 2), fill=shift(col, -11))
        return im
    if name == "flame":
        im, d = canvas(8, 8)
        d.polygon([(1, 5), (3, 3), (3, 0), (6, 3), (6, 6), (4, 7), (2, 7)], fill="#e17b31")
        d.polygon([(3, 5), (4, 3), (5, 5), (4, 6)], fill="#fff09c")
        return im
    if name == "weak_poison":
        im, d = canvas(18, 18)
        d.polygon(
            [(8, 1), (9, 4), (13, 9), (14, 12), (12, 15), (4, 15), (3, 12), (5, 8)],
            fill="#536a3f",
            outline="#273d42",
        )
        d.line((5, 11, 7, 8), fill="#b1cd6a")
        d.line((8, 13, 11, 13), fill="#d0d47c")
        return im
    im, d = canvas()
    if name == "quantum_eye":
        d.polygon(
            [(0, 8), (4, 5), (7, 4), (12, 5), (15, 7), (12, 10), (6, 12), (3, 11)],
            fill="#665085",
            outline="#2a3148",
        )
        d.ellipse((5, 4, 10, 10), fill="#a8d7c4")
        d.line((7, 5, 8, 8), fill="#433962")
        d.point((6, 5), fill="white")
    elif name == "sus_record":
        d.ellipse((1, 1, 14, 14), fill="#384756", outline="#16242b")
        d.arc((3, 3, 12, 12), 160, 265, fill="#81949c")
        d.arc((3, 3, 12, 12), 5, 75, fill="#516477")
        d.rectangle((6, 6, 9, 9), fill="#d3995c")
        d.point((7, 7), fill="#16242b")
    elif "brick" in name:
        col = (150, 99, 72) if "coke" in name else (185, 153, 108)
        d.polygon([(1, 7), (10, 3), (14, 5), (14, 9), (5, 13), (1, 11)], fill=shift(col, -37))
        d.polygon([(1, 7), (10, 3), (14, 5), (5, 9)], fill=shift(col, 22))
        d.polygon([(5, 9), (14, 5), (14, 8), (5, 12)], fill=col)
        d.line((5, 6, 6, 6), fill=shift(col, -17))
        d.point((10, 5), fill=shift(col, -12))
    else:
        raise ValueError(path)
    return im


def targets():
    # Also rebuild obvious companion variants (including recolored sign skins and mossy cobbles).
    pats = [
        "**/metal_layer_*.png",
        "item/armor/*.png",
        "block/casings/steam/bronze/*.png",
        "block/casings/steam/bricked_bronze/top.png",
        "block/casings/transparent/tempered_glass.png",
        "block/overlay/machine/overlay_glass.png",
        "block/fluids/submerged_fluid_overlay.png",
        "block/material_sets/dull/block.png",
        "block/material_sets/dull/block_secondary.png",
        "block/*_planks.png",
        "block/stripped_rubber_log.png",
        "block/stripped_rubber_wood.png",
        "block/clipboard/wood.png",
        "block/storage/drums/wooden_drum/bottom.png",
        "entity/signs/**/*.png",
        "gui/hanging_signs/*.png",
        "item/*sign.png",
        "gui/base/slot*.png",
        "gui/base/fluid_slot.png",
        "gui/slot/item.png",
        "gui/primitive/primitive_slot.png",
        "gui/fluid_overlay/flame.png",
        "item/coke_oven_brick.png",
        "item/firebrick.png",
        "item/quantum_eye.png",
        "item/sus_record.png",
        "mob_effect/weak_poison.png",
        "block/generators/naquadah_reactor*/*.png",
        "block/generators/solar/*.png",
        "block/stones/basalt/*.png",
        "block/stones/black_granite/*.png",
        "block/stones/*/cobble*.png",
        "block/stones/red_granite/polished.png",
    ]
    pats += [f"block/material_sets/{s}/raw_ore_block*.png" for s in ("dull", "metallic", "shiny")]
    return sorted({p for pat in pats for p in ROOT.glob(pat)})


if __name__ == "__main__":
    for p in targets():
        master(p).save(p)
