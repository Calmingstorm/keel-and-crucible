"""Original tank control artwork. The multiblock atlas order is IVoidable.VoidingMode."""

from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path('src/main/resources/assets/gtceu/textures/gui/widget')


def mark(draw, x, y, kind):
    if kind == 'fluid':
        draw.polygon([(x+2,y),(x+4,y+3),(x+4,y+4),(x+3,y+5),(x+1,y+5),(x,y+4),(x,y+3)], fill='#66c9d4')
        draw.point((x+1,y+3),fill='#d9f8ed')
    else:
        draw.rectangle((x,y+1,x+4,y+5), fill='#b48e58',outline='#d1aa7a')
        draw.line((x+2,y+1,x+2,y+3),fill='#644e3c')


def draw_button(mode, background):
    im=Image.new('RGBA',(18,18),'#374652' if background else 0); d=ImageDraw.Draw(im)
    if background:
        d.rectangle((0,0,17,17),outline='#26313a'); d.line((1,15,1,1,16,1),fill='#64757a')
    if mode in ('off','item','fluid','both'):
        d.line((4,10,7,13,10,13,13,10),fill='#9baba2',width=2)
        if mode=='off': d.line((5,9,12,3),fill='#db8a74',width=2)
        if mode=='item': mark(d,6,3,'item')
        if mode=='fluid': mark(d,6,3,'fluid')
        if mode=='both': mark(d,3,3,'item'); mark(d,10,3,'fluid')
    else:
        d.line((4,4,4,13,12,13), fill='#869d9d',width=2); d.line((6,11,10,11),fill='#79c5c0')
        if mode=='overflow': d.line((7,7,13,7),fill='#79c5c0')
        d.line((10,3,13,3,13,9,11,7),fill='#d7b07c');d.point((14,8),fill='#d7b07c')
    return im


def images():
    yield ROOT/'button_void.png',draw_button('drain',False)
    yield ROOT/'button_void_partial.png',draw_button('overflow',False)
    atlas=Image.new('RGB',(18,72))
    for n,mode in enumerate(('off','item','fluid','both')):
        atlas.paste(draw_button(mode,True).convert('RGB'),(0,n*18))
    yield ROOT/'button_void_multiblock.png',atlas


if __name__=='__main__':
    for p,im in images(): im.save(p)
