#!/usr/bin/env python3
"""Original palette-indexed 16px castings, crystals and powders. No image inputs."""
import argparse
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
ITEMS = ROOT / 'src/main/resources/assets/gtceu/textures/item/material_sets'
DUST = 'dust dust_small dust_tiny dust_impure dust_pure'
GEARS = 'gear gear_small'
INGOTS = 'ingot ingot_double ingot_hot'
FORMS = {
    'bright': f'{INGOTS} {GEARS} dust dust_small dust_tiny', 'diamond': 'gem',
    'dull': f'{DUST} {INGOTS} {GEARS} round tool_head_wirecutter gem',
    'fine': f'{DUST} gem', 'flint': 'gem', 'glass': 'rod rod_long',
    'magnetic': 'magnetic crushed dust_impure dust_pure wire_fine',
    'metallic': f'{DUST} {INGOTS} raw_ore', 'netherstar': 'gem', 'opal': 'gem',
    'quartz': DUST, 'rough': f'{DUST} {GEARS} plate_dense', 'ruby': 'gem',
    'sand': f'{DUST} crushed crushed_purified crushed_refined',
    'shiny': f'{DUST} {INGOTS} {GEARS} raw_ore nugget', 'wood': f'{GEARS} rod_long',
}
# Entirely invisible historical slots are not evidence of copied artwork.
SKIP = {'sand/dust_overlay', 'sand/dust_small_overlay', 'sand/dust_tiny_overlay'}
PALETTES = {
    'dull': (42,76,104,143,181,217), 'fine': (46,81,122,166,204,232),
    'bright': (49,94,143,190,230,252), 'metallic': (39,66,105,166,214,245),
    'rough': (43,74,103,139,178,209), 'sand': (55,91,128,168,199,232),
    'wood': (46,77,103,141,167,199), 'shiny': (30,64,119,184,230,255),
}

# Hand-drawn palette plates: zero/period = air; 1..6 = edge, shadow,
# midtone, lit face, ridge, glint. Coordinates are in the inventory cell.
PLATES = {
    'ingot': (1,3, '''.......11111 .....15555431 ...15543543431 .1554343534541
        15544353455421 14444445542221 1244455422231. 122554222331.. .122223331....
        ..122331...... ...1111.......'''),
    'double': (1,2, '''.......11111 .....15555431 ...15543543431 .1554343534541
        15544353455421 14444445542221 12444554222311 11255422233141 .1122233314421
        .1411311442221 .124454222331. ..122223331... ...11111......'''),
    'powder': (1,3, '''...........43 .......1..1531 .....1561..321 ...4.14431....
        ....1543321..4 ..1154333421.. .154434254331. 1533435543221. 14453343323321
        .123332223321. ..111111111..3'''),
    'chips': (1,3, '''..1.......111. .151.....15521 ..1...1.154321 ....1561.1231.
        ..1155321..... .15543221..11. 154433211.1531 1443231..15441 123221...14321
        .1111.43..121. ...........1..'''),
    'gem': (2,2, '''.......1111 .....1555641 ...155444531 .15544445321 154444453321
        154444533321 14444533321. 1344533321.. 133533321... 12533321.... .123321..... .1111.......'''),
    'stone': (1,2, '''..........111 .......1.1551 .....15315331 ....154444321 ..1154333221.
        .1554433221.. 154443355321. 1444335444321 133225433321. 12325443221.. .12224321.... ..11111......'''),
    'star': (1,1, '''.......1 ......151 ......151 .....15421 11111544322111
        .155544653321 ..1245453221 ...12453421 ....1454321 ....15324321
        ...15321.321 ...121....21 ...1.......1'''),
    'pebble': (4,4, '''...111 ...15521 .1555421 154443321 144333221
        133322221 12222331. .122331.. ..1111...'''),
    'gear': (0,1, '''.....1111 .....1541..11 ..111544111531 .1544444444321
        .1433555444321 ..13521124431. 111451..124311 154451..1244541
        143344112444321 122334444432221 ..12334443211. ..153222231...
        ..121.1221.... ......111.....'''),
    'rod': (1,2, '''..........111 .........1551 ........15421 .......15421
        ......15421 .....15421 ....16421 ...15421 ..15421 .15421 15421 1421 111'''),
    'wirecutter': (3,3, '''11....11 151..151 14511541 .1455421 ..14621.
        ...131.. ..13231. ..12121. ..11.11.'''),
    'magnet': (1,1, '''55..55 23..23 12..31 124431 .1221. ..11..'''),
    'spool': (2,5, '''.111.. 15421. 142521 .142521 .1142521 ..1542521 ...142541 ....1221 .....11'''),
}


def drawing(family, form):
    if family == 'glass' or form=='rod_long': name='rod'
    elif form=='magnetic': name='magnet'
    elif form=='wire_fine': name='spool'
    elif form=='tool_head_wirecutter': name='wirecutter'
    elif form in ('round','nugget'): name='pebble'
    elif form=='gem': name={'netherstar':'star','flint':'stone'}.get(family,'gem')
    elif form=='raw_ore': name='stone'
    elif form.startswith('ingot') or form=='plate_dense':
        name='double' if form in ('plate_dense','ingot_double') else 'ingot'
    elif form.startswith('dust'): name='powder'
    elif form.startswith('crushed'): name='chips'
    elif form.startswith('gear'): name='gear'
    else: raise ValueError(form)
    dx,dy,rows=PLATES[name]; im=Image.new('L',(16,16))
    for y,row in enumerate(rows.split()):
        for x,cell in enumerate(row):
            if cell!='.': im.putpixel((x+dx,y+dy),int(cell))
    if form.endswith(('_small','_tiny')):
        n=12 if form.endswith('_small') else 8
        patch=im.resize((n,n),Image.Resampling.NEAREST)
        im=Image.new('L',(16,16)); im.paste(patch,((16-n)//2,(16-n)//2))
    return im


def render(family, form, layer):
    im=drawing(family,form); out=Image.new('RGBA',(16,16))
    palette=PALETTES.get(family,(40,74,112,158,199,239))
    for y in range(16):
        for x in range(16):
            i=im.getpixel((x,y))
            if not i: continue
            v=palette[i-1]; rgba=(v,v,v,255)
            if layer=='secondary':
                if i not in (2,4,5): continue
                rgba=(v,v,v,{2:100,4:80,5:28}[i])
            if layer=='overlay':
                if family=='magnetic':
                    if form=='wire_fine': rgba=(v,int(v*.82),int(v*.61),224)
                    elif form=='magnetic' or (i>=4 and (x+y)%3==1):
                        rgba=(211 if i>=4 else 138,56 if i>=4 else 37,57,238)
                    else: continue
                elif form=='ingot_hot':
                    if i<4: continue
                    rgba=(255,80+(i-4)*62,35+(i-4)*26,105+(i-4)*53)
                elif form=='dust_impure' or form.startswith('crushed'):
                    if i<3 or (x+2*y)%5!=1: continue
                    rgba=(133,105,74,188)
                else:
                    if i<5: continue
                    rgba=(240,244,249,145 if i==6 else 73)
            out.putpixel((x,y),rgba)
    return out


def sprites():
    # The separate assembled tool model used a byte copy of the old dull casting.
    yield ITEMS.parent/'tools/electric_wirecutter_head.png', render('dull','tool_head_wirecutter','primary')
    for family, forms in FORMS.items():
        for path in sorted((ITEMS/family).glob('*.png')):
            form,layer=path.stem,'primary'
            for suffix in ('secondary','overlay'):
                if form.endswith('_'+suffix): form,layer=form.removesuffix('_'+suffix),suffix
            if form in forms.split() and family+'/'+path.stem not in SKIP:
                yield path,render(family,form,layer)


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    group=parser.add_mutually_exclusive_group(required=True)
    group.add_argument('--write',action='store_true'); group.add_argument('--check',action='store_true')
    args=parser.parse_args(); count=0
    for path,image in sprites():
        old=Image.open(path).convert('RGBA')
        if image.size!=old.size or not image.getbbox(): raise SystemExit(f'Invalid sprite: {path}')
        if args.write: image.save(path)
        elif old.tobytes()!=image.tobytes(): raise SystemExit(f'Stale sprite: {path}')
        count+=1
    print(f'{count} static material layers {"written" if args.write else "verified"}')
