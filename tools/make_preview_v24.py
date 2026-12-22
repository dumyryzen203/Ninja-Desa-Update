#!/usr/bin/env python3
"""Pratinjau v2.4.0 dari aset raster asli yang tertanam di APK,
dikomposit seperti di game (desa, karakter berlapis, pertarungan,
katalog ikon)."""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, "assets", "art")
OUT = os.path.expanduser("~/workspace/your_files")

def load(name, size=None):
    im = Image.open(os.path.join(ART, name)).convert('RGBA')
    if size: im = im.resize(size, Image.LANCZOS)
    return im

def tint(im, hexcol):
    h = hexcol.lstrip('#')
    rgb = tuple(int(h[i:i+2], 16) for i in (0, 2, 4))
    solid = Image.new('RGBA', im.size, rgb + (255,))
    out = Image.composite(solid, Image.new('RGBA', im.size, (0,0,0,0)), im.split()[3])
    # kalikan RGB lapisan abu dengan warna (seperti LightingColorFilter)
    base = im.copy()
    px_b, px_o = base.load(), out.load()
    for y in range(im.size[1]):
        for x in range(im.size[0]):
            r, g, b, a = px_b[x, y]
            px_o[x, y] = (r*rgb[0]//255, g*rgb[1]//255, b*rgb[2]//255, a)
    return out

def character(gender, pose, element, outfit, hair, band, weapon=None, size=620):
    img = Image.new('RGBA', (size, size), (0,0,0,0))
    layers = [
        (f"char_scarf_g{gender}_p{pose}_e{element}.webp", None),
        (f"char_body_g{gender}_p{pose}.webp", None),
        (f"char_outfit_g{gender}_p{pose}.webp", outfit),
        (f"char_shoes_g0_p{pose}.webp", '#37474f'),
        (f"char_gloves_g0_p{pose}.webp", '#78909c'),
        (f"char_amulet_g0_p{pose}.webp", '#ffd54f'),
        (f"char_hair_g{gender}_p{pose}.webp", hair),
        (f"char_headband_g{gender}_p{pose}_e{element}.webp", band),
        (f"char_plate_g{gender}_p{pose}_e{element}.webp", None),
    ]
    for name, col in layers:
        layer = load(name, (size, size))
        if col: layer = tint(layer, col)
        img.alpha_composite(layer)
    if weapon is not None:
        w = load(f"weapon_{weapon}.webp", (430, 430)).rotate(18, resample=Image.BICUBIC)
        hx = int(size*0.74) if pose == 1 else int(size*0.66)
        hy = int(size*0.34) if pose == 1 else int(size*0.62)
        img.alpha_composite(w, (hx-170, hy-215))
    return img

def label(img, text):
    d = ImageDraw.Draw(img, 'RGBA')
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 30)
    except Exception:
        font = ImageFont.load_default()
    d.rounded_rectangle([18, img.size[1]-64, 18+d.textlength(text, font=font)+36,
                         img.size[1]-14], 14, fill=(20,10,5,215))
    d.text((36, img.size[1]-56), text, font=font, fill=(255,248,225,255))
    return img

def village():
    bg = load("bg_village.webp")
    pos = [(215,315),(430,262),(650,295),(870,262),(1085,315),
           (215,512),(430,470),(650,512),(870,470),(1085,512)]
    names = ['misi','akademi','toko','arena','hewan','latihan','markas',
             'perjalanan','pandai','berburu']
    labels = ['Misi','Akademi','Toko','Arena','Hewan','Latihan','Markas',
              'Perjalanan','Pandai Besi','Rumah Berburu']
    d = ImageDraw.Draw(bg, 'RGBA')
    try:
        font = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", 46)
    except Exception:
        font = ImageFont.load_default()
    for i, ((x, y), n, lab) in enumerate(zip(pos, names, labels)):
        b = load(f"building_{i}_{n}.webp", (496, 496))
        bg.alpha_composite(b, (x*2-248, (y+116)*2-496))
        tw = d.textlength(lab, font=font)
        bx, by = x*2-tw/2-56, (y-106)*2
        wood = load("ui_wood.webp", (int(tw+112), 92))
        bg.alpha_composite(wood, (int(bx), int(by)))
        d = ImageDraw.Draw(bg, 'RGBA')
        d.rounded_rectangle([bx, by, bx+tw+112, by+92], 18, outline=(255,213,79,255), width=6)
        d.text((bx+58, by+20), lab, font=font, fill=(255,248,225,255))
    ch = character(0, 0, 0, '#1565c0', '#263238', '#c62828', weapon=3, size=430)
    bg.alpha_composite(ch, (1280-215, 1236-430))
    pet = load("pet_3.webp", (280, 280))
    bg.alpha_composite(pet, (1560, 1304-280))
    img = bg.resize((1600, 900), Image.LANCZOS)
    return label(img, "Desa Ninja Desa 2.4.0 — komposit aset asli dalam game")

def characters():
    bg = load("bg_festival.webp").resize((1600, 900), Image.LANCZOS)
    specs = [
        (0, 0, 0, '#1565c0', '#263238', '#c62828', 3),
        (1, 1, 1, '#ad1457', '#6a1b9a', '#1565c0', 8),
        (0, 0, 2, '#263238', '#f9a825', '#212121', 15),
        (1, 0, 4, '#2e7d32', '#4e342e', '#2e7d32', 11),
    ]
    for i, sp in enumerate(specs):
        ch = character(*sp, size=560)
        bg.alpha_composite(ch, (60+i*390, 840-560))
    return label(bg, "Karakter berlapis 2.4.0 — baju, rambut, syal elemen, senjata berbeda")

def battle(theme, enemy_area, boss, title):
    bg = load(f"bg_{theme}.webp").resize((1600, 900), Image.LANCZOS)
    ch = character(0, 1, 0, '#1565c0', '#263238', '#c62828', weapon=3, size=600)
    bg.alpha_composite(ch, (180, 800-600))
    pet = load("pet_5.webp", (300, 300))
    bg.alpha_composite(pet, (60, 820-300))
    foe = load(f"enemy_{enemy_area}_{'boss' if boss else 'mob'}.webp", (660, 660))
    foe = foe.transpose(Image.FLIP_LEFT_RIGHT)
    bg.alpha_composite(foe, (900, 800-660))
    return label(bg, title)

def catalog():
    bg = load("ui_parchment.webp", (1600, 900))
    items = [13, 45, 53, 57, 61, 65, 69, 73, 77, 85, 89, 100]
    skills = [3, 7, 11, 15, 19, 25, 34, 35, 38, 39, 41, 45]
    for i, item in enumerate(items):
        icon = load(f"icon_item_{item}.webp", (195, 195))
        bg.alpha_composite(icon, (86+(i%6)*242, 30+(i//6)*210))
    for i, skill in enumerate(skills):
        icon = load(f"icon_skill_{skill}.webp", (195, 195))
        bg.alpha_composite(icon, (86+(i%6)*242, 450+(i//6)*210))
    return label(bg, "Ikon katalog & jurus 512px 2.4.0 — bingkai kelangkaan")

def main():
    os.makedirs(OUT, exist_ok=True)
    village().save(os.path.join(OUT, "ninja-desa-desa-raster-2.4.0.png"))
    characters().save(os.path.join(OUT, "ninja-desa-karakter-raster-2.4.0.png"))
    battle('festival', 7, True,
           "Pertarungan festival vs boss gerbang — aset asli 2.4.0").save(
        os.path.join(OUT, "ninja-desa-pertarungan-raster-2.4.0.png"))
    battle('3', 3, False,
           "Pertarungan gua kristal — aset asli 2.4.0").save(
        os.path.join(OUT, "ninja-desa-gua-raster-2.4.0.png"))
    catalog().save(os.path.join(OUT, "ninja-desa-katalog-raster-2.4.0.png"))
    print("pratinjau selesai")

if __name__ == '__main__':
    main()
