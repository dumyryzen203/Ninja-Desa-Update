#!/usr/bin/env python3
"""Pratinjau v2.5.1 mode Low: komposit aset asli yang di-decode pada
ukuran Low sebenarnya (latar 960x540, bangunan 248, karakter 202/340,
ikon 100) lalu ditampilkan pada ukuran desain 1280x720, untuk
memeriksa tampilan Low tetap rapi/terbaca. Ilustrasi, bukan tangkapan
layar HP."""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, "assets", "art")
OUT = os.path.expanduser("~/workspace/your_files")
F = lambda s: ImageFont.truetype(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", s)

def load_low(name, decode, display):
    """Decode pada ukuran Low lalu tampilkan sebesar display."""
    im = Image.open(os.path.join(ART, name)).convert("RGBA")
    im = im.resize(decode, Image.LANCZOS)
    return im.resize(display, Image.BILINEAR)

def rr(d, x, y, w, h, fill, outline=None, width=3, rad=14):
    d.rounded_rectangle([x, y, x + w, y + h], rad, fill=fill,
                        outline=outline, width=width)

def character(size, pose=0, element=0):
    """Lapisan karakter di-decode seukuran tampil (Low)."""
    out = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    for layer in [f"char_scarf_g0_p{pose}_e{element}.webp",
                  f"char_body_g0_p{pose}.webp",
                  f"char_outfit_g0_p{pose}.webp",
                  f"char_hair_g0_p{pose}.webp",
                  f"char_headband_g0_p{pose}_e{element}.webp",
                  f"char_plate_g0_p{pose}_e{element}.webp"]:
        out.alpha_composite(load_low(layer, (size, size), (size, size)), (0, 0))
    return out

def village_low():
    img = load_low("bg_village.webp", (960, 540), (1280, 720))
    pos = [(215, 315), (430, 262), (650, 295), (870, 262), (1085, 315),
           (215, 512), (430, 470), (650, 512), (870, 470), (1085, 512)]
    names = ['misi', 'akademi', 'toko', 'arena', 'hewan', 'latihan',
             'markas', 'perjalanan', 'pandai', 'berburu']
    labels = ['Misi', 'Akademi', 'Toko', 'Arena', 'Hewan', 'Latihan',
              'Markas', 'Perjalanan', 'Pandai Besi', 'Rumah Berburu']
    for i, ((x, y), n, lab) in enumerate(zip(pos, names, labels)):
        b = load_low(f"building_{i}_{n}.webp", (248, 248), (248, 248))
        img.alpha_composite(b, (x - 124, y + 116 - 248))
        d = ImageDraw.Draw(img, 'RGBA')
        w = min(214, max(150, d.textlength(lab, font=F(24)) + 62))
        rr(d, x - w / 2, y - 106, w, 46, (90, 53, 23, 255), (255, 213, 79, 255))
        d.text((x + 16, y - 83), lab, font=F(24), fill=(255, 248, 225, 255),
               anchor="mm")
    img.alpha_composite(character(202), (640 - 101, 704 - 202))
    img.alpha_composite(load_low("pet_3.webp", (104, 104), (104, 104)),
                        (730 - 52, 702 - 104))
    d = ImageDraw.Draw(img, 'RGBA')
    rr(d, 16, 14, 520, 104, (43, 26, 14, 230), (255, 213, 79, 255))
    d.text((128, 30), "Ninja  Lv.100 Kage", font=F(28),
           fill=(255, 248, 225, 255))
    rr(d, 128, 66, 380, 20, (229, 57, 53, 255))
    d.text((318, 76), "HP 2130/2130", font=F(16), fill=(255, 255, 255, 255),
           anchor="mm")
    rr(d, 128, 92, 380, 18, (30, 136, 229, 255))
    d.text((318, 101), "CP 1190/1190", font=F(15), fill=(255, 255, 255, 255),
           anchor="mm")
    for x, col, val in [(872, (255, 193, 7, 255), "651.981"),
                        (1072, (186, 104, 200, 255), "130.725")]:
        rr(d, x, 14, 192, 64, (43, 26, 14, 230), col)
        d.ellipse([x + 14, 26, x + 54, 66], fill=col)
        d.text((x + 66, 46), val, font=F(26), fill=(255, 236, 179, 255),
               anchor="lm")
    rr(d, 16, 128, 300, 44, (74, 20, 140, 230), (255, 213, 79, 255))
    d.text((166, 150), "Event BUKA - tutup 30 Des", font=F(19),
           fill=(255, 248, 225, 255), anchor="mm")
    d.ellipse([594, 630, 686, 722], fill=(198, 40, 40, 255),
              outline=(255, 213, 79, 255), width=4)
    d.text((640, 676), "MISI", font=F(24), fill=(255, 255, 255, 255),
           anchor="mm")
    for i, lab in enumerate(['Jurus', 'Toko', 'Tas', 'Hewan', 'Profil', 'Klan']):
        bx = 24 + i * 96 if i < 3 else 712 + (i - 3) * 96
        if i >= 3:
            bx = 724 + (i - 3) * 120
        else:
            bx = 24 + i * 120
        rr(d, bx, 640, 112, 56, (78, 42, 18, 235), (255, 213, 79, 255), 2)
        d.text((bx + 56, 668), lab, font=F(20), fill=(255, 213, 79, 255),
               anchor="mm")
    d.ellipse([1196, 632, 1264, 700], fill=(78, 42, 18, 235),
              outline=(255, 213, 79, 255), width=3)
    d.text((1230, 666), "⚙", font=F(34), fill=(255, 213, 79, 255),
           anchor="mm")
    img.convert("RGB").save(os.path.join(OUT, "ninja-desa-desa-low-2.5.1.png"))

def battle_low():
    img = load_low("bg_1.webp", (960, 540), (1280, 720))
    img.alpha_composite(character(340, pose=1), (300 - 170, 470 + 116 - 340))
    img.alpha_composite(load_low("enemy_1_boss.webp", (384, 384), (394, 394)),
                        (980 - 197, 470 + 127 - 394))
    img.alpha_composite(load_low("pet_3.webp", (140, 140), (140, 140)),
                        (150 - 70, 585 + 48 - 140))
    d = ImageDraw.Draw(img, 'RGBA')
    for cx, name in [(300, "Lv.100 Ninja"), (980, "Lv.100 Boss Hutan")]:
        rr(d, cx - 130, 262, 260, 44, (43, 26, 14, 220), (255, 213, 79, 255), 2)
        d.text((cx, 284), name, font=F(22), fill=(255, 248, 225, 255),
               anchor="mm")
    rr(d, 16, 14, 470, 128, (43, 26, 14, 230), (255, 213, 79, 255))
    d.text((124, 26), "Ninja Lv.100 Kage", font=F(26),
           fill=(255, 248, 225, 255))
    rr(d, 124, 58, 340, 22, (229, 57, 53, 255))
    d.text((294, 69), "HP 2130/2130", font=F(16), fill=(255, 255, 255, 255),
           anchor="mm")
    rr(d, 124, 86, 340, 20, (30, 136, 229, 255))
    d.text((294, 96), "CP 1190/1190", font=F(15), fill=(255, 255, 255, 255),
           anchor="mm")
    rr(d, 820, 14, 444, 104, (43, 26, 14, 230), (255, 213, 79, 255))
    d.text((844, 26), "Boss Hutan Lv.100", font=F(25),
           fill=(255, 248, 225, 255))
    rr(d, 844, 62, 300, 22, (229, 57, 53, 255))
    d.text((994, 73), "HP 4200/5000", font=F(16), fill=(255, 255, 255, 255),
           anchor="mm")
    # Menu jurus radial: ikon di-decode 100px (Low)
    for i in range(6):
        import math
        a = -math.pi / 2 + i * math.pi / 3
        cx, cy = 640 + int(math.cos(a) * 120), 500 + int(math.sin(a) * 92)
        icon = load_low(f"icon_skill_{i * 4}.webp", (100, 100), (100, 100))
        img.alpha_composite(icon, (cx - 50, cy - 50))
    d = ImageDraw.Draw(img, 'RGBA')
    d.rectangle([0, 666, 1280, 720], fill=(74, 20, 140, 255))
    d.text((640, 693), "Ronde 3 - Giliran Ninja - HARD", font=F(24),
           fill=(255, 255, 255, 255), anchor="mm")
    img.convert("RGB").save(
        os.path.join(OUT, "ninja-desa-pertarungan-low-2.5.1.png"))

if __name__ == "__main__":
    village_low()
    battle_low()
    print("pratinjau Low 2.5.1 selesai")
