#!/usr/bin/env python3
"""Draw original radioactive item sparkle strips and an optional review sheet.

Requires Pillow. Drawing uses only the points and animation curves below. Base
layer PNGs are read only by the optional preview/fit check, never by the renderer.
"""

import argparse
import io
import json
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont


SIZE = 16
FRAMES = 16
ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/gtceu"
SET = Path("item/material_sets/radioactive")

# Hand-placed mineral inclusions: coordinates follow each item's readable face,
# leaving the silhouette, hardware and holes alone. First point is the phase
# beacon. Subsequent points illuminate in a staggered wave, not in unison.
POINTS = {
    "bolt": ((9, 6), (7, 8), (5, 10), (10, 5)),
    "crushed": ((9, 5), (5, 7), (10, 9), (3, 9), (7, 11), (12, 7)),
    "crushed_purified": ((8, 4), (6, 6), (9, 8), (11, 7), (4, 10), (8, 10)),
    "crushed_refined": ((10, 5), (7, 6), (9, 7), (6, 9), (4, 11), (12, 9)),
    "dust": ((7, 6), (9, 9), (5, 9), (11, 10), (8, 11), (6, 12)),
    "dust_impure": ((8, 6), (10, 7), (5, 9), (9, 11), (6, 10), (11, 9)),
    "dust_pure": ((7, 5), (9, 7), (7, 9), (4, 10), (11, 10), (8, 12)),
    "dust_small": ((8, 6), (9, 8), (7, 9), (5, 10), (4, 11)),
    "dust_tiny": ((7, 7), (9, 8), (5, 9), (8, 10)),
    "foil": ((9, 4), (7, 6), (10, 7), (5, 8), (7, 10), (5, 12)),
    "gear": ((7, 4), (10, 5), (4, 7), (11, 9), (7, 11), (5, 10)),
    "gear_small": ((7, 4), (10, 6), (4, 6), (5, 9), (9, 10), (7, 11)),
    "gem": ((7, 4), (9, 6), (5, 6), (7, 8), (10, 9), (7, 11)),
    "gem_chipped": ((8, 4), (5, 6), (10, 6), (5, 8), (9, 10), (7, 11)),
    "gem_exquisite": ((8, 3), (5, 5), (11, 5), (7, 7), (9, 8), (7, 11)),
    "gem_flawed": ((6, 4), (9, 6), (5, 7), (8, 8), (10, 10), (7, 11)),
    "gem_flawless": ((8, 4), (5, 5), (10, 6), (7, 7), (9, 8), (7, 10)),
    "ingot": ((10, 5), (8, 6), (5, 7), (11, 7), (7, 9), (4, 10)),
    "ingot_double": ((10, 3), (7, 5), (4, 6), (11, 8), (8, 11), (5, 12)),
    "ingot_hot": ((8, 5), (10, 6), (5, 7), (7, 8), (11, 9), (5, 11)),
    "lens": ((8, 4), (6, 5), (10, 6), (5, 8), (8, 9), (7, 11)),
    "nugget": ((8, 7), (7, 8), (10, 8), (8, 10)),
    "plate_dense": ((8, 5), (10, 7), (7, 8), (4, 8), (9, 10), (6, 11)),
    "plate_double": ((9, 5), (7, 6), (11, 7), (5, 8), (8, 9), (6, 11)),
    "plate": ((9, 6), (6, 7), (10, 8), (4, 9), (8, 10), (6, 11)),
    "raw_ore": ((6, 5), (8, 5), (3, 6), (11, 7), (6, 9), (11, 11)),
    "ring": ((8, 5), (10, 7), (6, 7), (7, 10)),
    "rod_long": ((12, 2), (10, 4), (8, 6), (6, 8), (4, 10), (2, 12)),
    "rod": ((11, 4), (9, 6), (7, 8), (5, 10), (3, 12)),
    "rotor": ((6, 4), (11, 6), (5, 7), (8, 8), (3, 9), (9, 11)),
    "round": ((7, 6), (9, 7), (6, 8), (8, 9)),
    "screw": ((8, 5), (10, 6), (8, 8), (6, 9), (4, 11)),
    "spring_small": ((10, 4), (8, 6), (10, 6), (6, 8), (5, 10)),
    "spring": ((10, 3), (8, 5), (11, 5), (6, 7), (8, 8), (4, 11)),
    "tool_head_buzz_saw": ((8, 4), (6, 6), (10, 7), (6, 8), (8, 10), (11, 9)),
    "tool_head_chainsaw": ((11, 3), (9, 5), (11, 6), (7, 7), (5, 8), (3, 10)),
    "tool_head_drill": ((4, 4), (6, 5), (8, 7), (6, 8), (10, 9), (9, 11)),
    "tool_head_screwdriver": ((11, 4), (10, 6), (7, 8), (6, 10), (3, 12)),
    "tool_head_wrench": ((4, 4), (5, 6), (7, 7), (8, 9), (10, 10)),
    "turbine_blade": ((12, 3), (10, 5), (8, 6), (6, 8), (3, 9), (5, 11)),
    "wire_fine": ((5, 8), (8, 9), (11, 8), (6, 10), (13, 12), (12, 13)),
}

# A rise followed by a slower fade. Every value is distinct, so no sprite holds
# an accidentally duplicate frame even when its traveling sparks are dim.
BEACON = (29, 37, 51, 69, 91, 116, 141, 125, 106, 88, 74, 62, 53, 45, 38, 31)
EMBER = (0, 0, 0, 0, 16, 32, 65, 108, 81, 58, 40, 27, 17, 9, 0, 0)


def render(name, points):
    strip = Image.new("RGBA", (SIZE, SIZE * FRAMES))
    phase = sum(name.encode("ascii")) % FRAMES
    for tick in range(FRAMES):
        for j, (x, y) in enumerate(points):
            if j == 0:
                color = 248
                alpha = BEACON[(tick + phase) % FRAMES]
            else:
                color = 236 if j % 2 else 208
                alpha = EMBER[(tick + phase - 3 * j) % FRAMES]
            if alpha:
                strip.putpixel((x, y + tick * SIZE), (color, color, color, alpha))
    return strip


def frames(strip):
    return [strip.crop((0, t * SIZE, SIZE, (t + 1) * SIZE)) for t in range(FRAMES)]


def png(image):
    data = io.BytesIO()
    image.save(data, format="PNG", optimize=False, compress_level=9)
    return data.getvalue()


def get_base(name):
    # Resolve the parent stack the same way as the item-model JSON; only the
    # layer0 contact image is used because replacing layer1 is our sole change.
    parent = f"gtceu:{SET.as_posix()}/{name}"
    while parent.startswith("gtceu:"):
        model = ASSETS / "models" / (parent.split(":", 1)[1] + ".json")
        obj = json.loads(model.read_text())
        layer = obj.get("textures", {}).get("layer0")
        if layer:
            path = ASSETS / "textures" / (layer.removeprefix("gtceu:") + ".png")
            with Image.open(path) as base:
                if base.width != SIZE or base.height < SIZE:
                    raise ValueError(f"incompatible base image: {path} is {base.size}")
                return base.convert("RGBA").crop((0, 0, SIZE, SIZE))
        parent = obj.get("parent", "")
    raise ValueError(f"no base texture: {name}")


def tint(img, color):
    out = Image.new("RGBA", img.size)
    out.putdata([(r * color[0] // 255, g * color[1] // 255, b * color[2] // 255, a)
                 for y in range(img.height)
                 for x in range(img.width)
                 for r, g, b, a in (img.getpixel((x, y)),)])
    return out


def review_sheet(sprites, bases, path):
    columns, w, h = 6, 164, 119
    height = 70 + h * ((len(sprites) + columns - 1) // columns)
    sheet = Image.new("RGB", (24 + columns * w, height), "#161a1f")
    draw = ImageDraw.Draw(sheet)
    font = ImageFont.load_default()
    draw.text((15, 12), "KEEL & CRUCIBLE  /  RADIOACTIVE ITEM INCLUSIONS", fill="#f1f6ee", font=font)
    draw.text((15, 33), "Four phases, nearest-neighbor 2x. Top: simulated item tint. Bottom: independent sparkle mask.",
              fill="#acb8b3", font=font)
    for i, (name, strip) in enumerate(sprites.items()):
        x, y = 12 + i % columns * w, 57 + i // columns * h
        draw.rounded_rectangle((x, y, x + w - 5, y + h - 5), radius=4, fill="#222930")
        draw.text((x + 8, y + 7), name, fill="#e8efe7", font=font)
        animation = frames(strip)
        for j, tick in enumerate((0, 4, 8, 12)):
            mask = animation[tick]
            item = tint(bases[name], (130, 160, 119))
            item.alpha_composite(tint(mask, (201, 255, 155)))
            for k, pic in enumerate((item, mask)):
                xp, yp = x + 7 + j * 37, y + 26 + k * 39
                draw.rectangle((xp, yp, xp + 31, yp + 31), fill="#171c20" if k == 0 else "#101419")
                upsized = pic.resize((32, 32), Image.Resampling.NEAREST)
                sheet.paste(upsized, (xp, yp), upsized)
    path.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(path, format="PNG", optimize=False, compress_level=9)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ASSETS / "textures" / SET)
    parser.add_argument("--check", action="store_true", help="compare outputs without writing; also verify layer0 fit")
    parser.add_argument("--sheet", type=Path, help="write an independent preview composited over tinted layer0")
    args = parser.parse_args()
    sprites = {name: render(name, points) for name, points in sorted(POINTS.items())}
    models = {p.stem for p in (ASSETS / "models" / SET).glob("*.json")}
    if models != sprites.keys():
        raise ValueError(f"model/sprite inventory mismatch: {models ^ sprites.keys()}")
    bases = {name: get_base(name) for name in sprites} if args.check or args.sheet else {}
    if not args.check:
        args.output.mkdir(parents=True, exist_ok=True)
    for name, strip in sprites.items():
        path = args.output / f"{name}_secondary.png"
        cells = frames(strip)
        if len({frame.tobytes() for frame in cells}) != FRAMES:
            raise ValueError(f"non-distinct animation frames: {name}")
        if bases:
            for xy in POINTS[name]:
                if bases[name].getpixel(xy)[3] != 255:
                    raise ValueError(f"sparkle outside opaque layer0: {name} {xy}")
        data = png(strip)
        if args.check:
            if not path.exists() or path.read_bytes() != data:
                raise ValueError(f"missing or non-reproducible PNG: {path}")
        else:
            path.write_bytes(data)
    if args.sheet:
        review_sheet(sprites, bases, args.sheet)
    print(f"{'Verified' if args.check else 'Rendered'} {len(sprites)} radioactive strips: {SIZE}x{SIZE * FRAMES}, {FRAMES} distinct frames each")


if __name__ == "__main__":
    main()
