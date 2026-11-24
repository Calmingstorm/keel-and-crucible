#!/usr/bin/env python3
"""Render original machine pixel art from geometry; requires Pillow."""
from pathlib import Path
import argparse
from io import BytesIO
import json
import subprocess

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
TEXTURES = Path('src/main/resources/assets/gtceu/textures')
ACCEL = Path('block/machines/world_accelerator')
TILE = Path('block/machines/world_accelerator_te')
ENGINE = Path('block/multiblock/generator/extreme_combustion_engine')
PUMP = Path('block/multiblock/primitive_pump/overlay_front.png')
DECK = Path('block/casings/pump_deck')
GRINDER = Path('block/multiblock/steam_grinder')
GASKET, STEEL, GLINT = '#222934', '#526270', '#83939c'
VOID, CHANNEL = '#172634', '#2b4353'
BRASS, GOLD = '#a16a3b', '#e0a26b'


def blank():
    return Image.new('RGBA', (16, 16))


def instrument(vertices):
    body, glow = blank(), blank()
    d, e = ImageDraw.Draw(body), ImageDraw.Draw(glow)
    d.polygon(vertices, fill=GASKET)
    return body, glow, d, e


def accelerator(face, tile, phase):
    """Brass-pin tile relay bus or green random-tick sampler."""
    body, glow, d, e = instrument([(4,2),(12,2),(14,4),(14,11),(12,13),(3,13),(1,11),(1,5)])
    d.line([(2,5),(5,3),(11,3),(13,5)], fill=GLINT)
    d.line([(2,10),(4,12),(11,12),(13,10)], fill=STEEL)
    d.rectangle((3,5,12,10), fill=VOID)
    d.point((3,4), fill=STEEL)
    d.point((12,11), fill=GLINT)
    if tile:
        for y in (6,9):
            d.line((4,y,11,y), fill=CHANNEL)
        for x in (4,7,10):
            d.line((x,7,x,8), fill=BRASS)
        d.line((3,12,7,12), fill=CHANNEL)
        for layer in (d,e):
            layer.line((3,12,5,12), fill='#679bc8')
        if phase is not None:
            x = (4,7,10,7)[phase]
            c = ('#a0def3','#97caf3','#a0def3','#7caeea')[phase]
            for layer in (d,e):
                layer.line((x,6,x,9), fill=c)
    else:
        samples = ((5,6),(8,7),(10,8),(6,9))
        for x,y in samples:
            d.line((x,y,x+1,y), fill='#446463')
        for x,y in samples[:phase or 0]:
            for layer in (d,e):
                layer.line((x,y,x+1,y), fill='#80dbb6')
    if face == 'front':
        d.line((8,11,11,11), fill=GOLD)
    elif face == 'side':
        for x in (3,8):
            d.line((x,11,x+1,11), fill=GLINT)
    else:
        d.line((6,11,8,11), fill=STEEL)
        d.point((7,11), fill=GLINT)
    return body, glow


def combustion(state, phase):
    """Flanged kiln with stepped exhaust ports and independent status lamp."""
    body, glow, d, e = instrument([(3,2),(12,2),(14,5),(14,11),(12,13),(3,13),(1,11),(1,5)])
    d.line((4,3,11,3), fill=GOLD)
    d.line((3,12,12,12), fill=BRASS)
    for y,left,right in ((5,5,10),(7,4,11),(9,3,12)):
        d.line((left,y,right,y), fill=VOID)
        d.line((left,y+1,right,y+1), fill=STEEL)
        if state == 'active':
            x = left + 1 + (phase + y//2) % 3
            c = ('#ed733a','#ffc373','#f8944c')[phase]
            for layer in (d,e):
                layer.line((x,y,x+2,y), fill=c)
        elif state == 'paused':
            for layer in (d,e):
                layer.point((right-1,y), fill='#ae6946')
    for x in (2,13):
        d.point((x,6), fill=GLINT)
    lamp = {'idle':'#6ea595','active':'#ffcb79','paused':'#d28b4d'}[state]
    for layer in (d,e):
        layer.line((7,11,8,11), fill=lamp)
    return body, glow


def pump(phase):
    """Cast iron inspection plate, brass follower and water-level window."""
    art = blank()
    d = ImageDraw.Draw(art)
    rows = ('..kkkkkk..','.kHHHHHHk.','ksgssssgsk','kscdddcLsk','kscdddcLsk',
            'kscdddcLsk','kscdddcLsk','ksgssssgsk','.kssssssk.','..kkkkkk..')
    colors = dict(k='#292a2c',H='#9b8b75',s='#504f4d',g='#b7a27e',
                  c='#323b3c',d='#24292b',L='#206464')
    for y,row in enumerate(rows,3):
        for x,ch in enumerate(row,3):
            if ch != '.':
                d.point((x,y), fill=colors[ch])
    y = (6,7,8,7)[phase]
    d.line((7,6,7,9), fill='#a46d48')
    d.line((6,y,8,y), fill='#d0a16e')
    d.point((7,y), fill='#e7bc82')
    d.point((10,9-phase), fill='#7cc8b5')
    return art


def deck(face):
    """Quarter-sawn pump timber with squared steel strapping."""
    art = blank()
    d = ImageDraw.Draw(art)
    planks = ('#6d5743','#735a44','#614d3d','#765e46')
    grain = ('#513e31','#81664c','#906f52')
    for y in range(16):
        for x in range(16):
            u,v = (y,x) if face == 'side' else (x,y)
            n = ((u*17) ^ (v*41) ^ (u*v*3)) % 37
            col = '#49392d' if v % 4 == 0 else planks[v//4]
            if v % 4 and n in (2,3,9,14):
                col = grain[(v+n)%3]
            d.point((x,y), fill=col)
    if face == 'top':
        d.rectangle((4,4,11,11), fill='#343536')
        d.line((4,4,11,4), fill='#8c938d')
        for y in (6,8,10):
            d.line((5,y,10,y), fill='#596663')
        for x in (1,14):
            d.line((x,0,x,15), fill='#464a49')
    elif face == 'bottom':
        for x in (2,12):
            d.rectangle((x,0,x+1,15), fill='#474342')
            for y in (2,13):
                d.point((x,y), fill='#94908a')
    else:
        for y in (1,13):
            d.line((0,y,15,y), fill='#8a8879')
            d.line((0,y+1,15,y+1), fill='#4e4f49')
            for x in (2,7,13):
                d.point((x,y+1), fill='#aa9c84')
    return art


def strip(frames):
    out = Image.new('RGBA', (16,16*len(frames)))
    for i,frame in enumerate(frames):
        out.paste(frame, (0,i*16))
    return out


def render():
    art = {}
    for directory in (ACCEL,TILE):
        for face in ('front','side','back'):
            off, off_lit = accelerator(face, directory == TILE, None)
            on, on_lit = zip(*(accelerator(face, directory == TILE, p) for p in range(4)))
            for suffix,img in (('',off),('_emissive',off_lit),('_active',strip(on)),('_active_emissive',strip(on_lit))):
                art[directory/f'overlay_{face}{suffix}.png'] = img
    for state,suffix in (('idle',''),('active','_active'),('paused','_paused')):
        on,lit = zip(*(combustion(state,p) for p in range(3 if state == 'active' else 1)))
        art[ENGINE/f'overlay_front{suffix}.png'] = strip(on)
        art[ENGINE/f'overlay_front{suffix}_emissive.png'] = strip(lit)
    art[PUMP] = strip([pump(p) for p in range(4)])
    for face in ('bottom','side','top'):
        art[DECK/f'{face}.png'] = deck(face)
    return art


def baseline(rev,path):
    return subprocess.check_output(['git','show',f'{rev}:{path}'], cwd=ROOT)


def decode(data):
    return Image.open(BytesIO(data)).convert('RGBA')


def frames(im):
    return [im.crop((0,y,16,y+16)) for y in range(0,im.height,16)]


def verify(rel, before, after, rev):
    assert before.size == after.size and after.width == 16 and after.height % 16 == 0, rel
    meta = TEXTURES / rel.with_suffix('.png.mcmeta')
    if (ROOT/meta).exists():
        data = (ROOT/meta).read_bytes()
        assert data == baseline(rev,meta), meta
        animation = json.loads(data)['animation']
        assert animation.get('width',16) == animation.get('height',16) == 16, meta
        assert all(0 <= (f['index'] if isinstance(f,dict) else f) < after.height//16
                   for f in animation.get('frames',[])), meta
    else:
        assert after.height == 16, rel
    a,b = frames(before), frames(after)
    assert [bool(f.getbbox()) for f in a] == [bool(f.getbbox()) for f in b], rel
    assert set(after.getchannel('A').tobytes()) <= {0,255}, rel
    if rel.parent == DECK:
        assert after.getchannel('A').getextrema() == (255,255), rel
    assert len({f.tobytes() for f in b}) == len(b), rel
    if after.getbbox():
        assert before.tobytes() != after.tobytes(), rel


def sheet(title, paths, before, after, output):
    label,tile,row = 210,48,64
    group = max(before[p].height//16 for p in paths)*53+18
    out = Image.new('RGB',(label+group*2+18,72+row*len(paths)),'#1a232c')
    d = ImageDraw.Draw(out)
    font = ImageFont.load_default()
    d.text((16,13),title,font=font,fill='#e5eced')
    d.text((label,42),'BEFORE',font=font,fill='#bac9cd')
    d.text((label+group,42),'AFTER',font=font,fill='#9ce4ce')
    for i,p in enumerate(paths):
        y = 62+i*row
        d.line((12,y+tile+7,out.width-12,y+tile+7), fill='#31404c')
        d.text((16,y+7),p.parent.name,font=font,fill='#a2b3bf')
        d.text((16,y+23),p.stem,font=font,fill='#f0f1f2')
        for j,source in enumerate((before,after)):
            for n,frame in enumerate(frames(source[p])):
                x = label+j*group+n*53
                for v in range(4):
                    for u in range(4):
                        d.rectangle((x+u*12,y+v*12,x+u*12+11,y+v*12+11),fill=('#6c777b','#899297')[(u+v)%2])
                pic = frame.resize((tile,tile),Image.Resampling.NEAREST)
                out.paste(pic,(x,y),pic)
    out.save(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action',choices=('write','check'))
    parser.add_argument('--baseline',default='aafe479db')
    parser.add_argument('--sheets',type=Path)
    args = parser.parse_args()
    art = render()
    retained = tuple(Path('item',f'{n}.png') for n in ('brick_wooden_form','empty_wooden_form','nan_certificate'))
    retained += tuple(GRINDER/f'overlay_front{s}.png' for s in ('','_active','_emissive','_active_emissive'))
    before = {p:decode(baseline(args.baseline,TEXTURES/p)) for p in art}
    for p in retained:
        b = baseline(args.baseline,TEXTURES/p)
        assert (ROOT/TEXTURES/p).read_bytes() == b, p
        before[p] = decode(b)
    for p,img in art.items():
        verify(p,before[p],img,args.baseline)
        if p.stem.endswith('_emissive'):
            base = art[p.with_name(p.name.replace('_emissive',''))]
            assert img.size == base.size, p
            lp,bp = img.tobytes(),base.tobytes()
            assert all(lp[i-3:i+1] == bp[i-3:i+1] for i in range(3,len(lp),4) if lp[i]), p
    for p,img in art.items():
        path = ROOT/TEXTURES/p
        if args.action == 'write' and img.getbbox():
            img.save(path,optimize=True)
        else:
            actual = Image.open(path).convert('RGBA')
            expected = img if img.getbbox() else before[p]
            assert actual.tobytes() == expected.tobytes(), p
    if args.sheets:
        assert not args.sheets.resolve().is_relative_to(ROOT), 'local evidence only'
        args.sheets.mkdir(parents=True,exist_ok=True)
        groups = (
            ('accelerators','World accelerators / random tick and tile entity',[p for p in art if p.parent in (ACCEL,TILE)]),
            ('engine','Extreme combustion engine / idle, active, paused',[p for p in art if p.parent == ENGINE]),
            ('pump','Primitive pump / animated mechanism and deck',[PUMP,*(p for p in art if p.parent == DECK)]),
            ('retained','Verified GregTech: Refreshed art / unchanged',list(retained)),
        )
        for name,title,paths in groups:
            sheet(title,paths,before,before|art,args.sheets/f'machines-{name}.png')
    count = sum(bool(im.getbbox()) for im in art.values())
    print(f'{count} original machine sprites; {len(art)-count} blank emissives and {len(retained)} Refreshed files unchanged.')


if __name__ == '__main__':
    main()
