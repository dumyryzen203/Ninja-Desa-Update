#!/usr/bin/env python3
"""Pratinjau v2.4.1: komposit aset asli + tata letak desa baru
(pil event pendek kiri atas, gerigi kanan bawah, tanpa Sembuh/Tas kiri)
dan layar hasil dengan pemberitahuan HP & CP pulih penuh.
Ilustrasi prosedural desain, bukan tangkapan layar HP."""
import math, os
from PIL import Image, ImageDraw, ImageFont
from make_preview_v24 import load, character, label, OUT

S = 1.25  # 1280x720 logis -> 1600x900

def F(size):
    return ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
                              int(size * S))

def rr(d, x, y, w, h, fill, outline=None, width=3, rad=16):
    d.rounded_rectangle([x*S, y*S, (x+w)*S, (y+h)*S], rad*S, fill=fill,
                        outline=outline, width=int(width*S))

def circ(d, cx, cy, r, fill, outline=None, width=3):
    d.ellipse([(cx-r)*S, (cy-r)*S, (cx+r)*S, (cy+r)*S], fill=fill,
              outline=outline, width=int(width*S))

def txt(d, s, x, y, size, fill=(255,248,225,255), anchor="la"):
    d.text((x*S, y*S), s, font=F(size), fill=fill, anchor=anchor)

def fit(d, s, maxw, size):
    while size > 13 and d.textlength(s, font=F(size)) > maxw*S:
        size -= 1
    if d.textlength(s, font=F(size)) <= maxw*S:
        return s, size
    while len(s) > 1 and d.textlength(s + "…", font=F(size)) > maxw*S:
        s = s[:-1]
    return s + "…", size

def village():
    bg = load("bg_village.webp", (1600, 900))
    pos = [(215,315),(430,262),(650,295),(870,262),(1085,315),
           (215,512),(430,470),(650,512),(870,470),(1085,512)]
    names = ['misi','akademi','toko','arena','hewan','latihan','markas',
             'perjalanan','pandai','berburu']
    labels = ['Misi','Akademi','Toko','Arena','Hewan','Latihan','Markas',
              'Perjalanan','Pandai Besi','Rumah Berburu']
    for i, ((x, y), n, lab) in enumerate(zip(pos, names, labels)):
        b = load(f"building_{i}_{n}.webp", (310, 310))
        bg.alpha_composite(b, (int(x*S-155), int((y+116)*S-310)))
        d = ImageDraw.Draw(bg, 'RGBA')
        tw = d.textlength(lab, font=F(27)) / S
        w = min(214, max(132, tw + 62))
        d = ImageDraw.Draw(bg, 'RGBA')
        rr(d, x-w/2, y-106, w, 46, (90,53,23,255), (255,213,79,255))
        circ(d, x-w/2+27, y-83, 17, (255,243,214,255), (200,155,90,255), 2)
        t, sz = fit(d, lab, w-66, 27)
        txt(d, t, x+16, y-83, sz, anchor="mm")
    ch = character(0, 0, 0, '#1565c0', '#263238', '#c62828', weapon=3, size=270)
    bg.alpha_composite(ch, (int(640*S-135), int(704*S-270)))
    pet = load("pet_3.webp", (175, 175))
    bg.alpha_composite(pet, (int(730*S-87), int(692*S-175)))
    d = ImageDraw.Draw(bg, 'RGBA')
    # Panel profil kiri atas
    rr(d, 16, 14, 520, 104, (43,26,14,217), (255,213,79,255))
    circ(d, 72, 66, 42, (255,243,214,255))
    mini = character(0, 0, 0, '#1565c0', '#263238', '#c62828', size=110)
    bg.alpha_composite(mini, (int(72*S-55), int(108*S-110)))
    d = ImageDraw.Draw(bg, 'RGBA')
    t, sz = fit(d, "Ninja  Lv.100 Kage", 392, 30)
    txt(d, t, 128, 22, sz)
    for yy, frac, col, lab in [(58, 1.0, (229,57,53,255), "HP 2980/2980"),
                               (84, 1.0, (30,136,229,255), "CP 1190/1190")]:
        rr(d, 128, yy, 380, 20, (27,18,11,255), (255,213,79,255), 2, 9)
        rr(d, 130, yy+2, 376*frac, 16, col, None, 1, 8)
        t, sz = fit(d, lab, 366, 19)
        txt(d, t, 318, yy+10, sz, (255,255,255,255), "mm")
    # Pil event pendek kiri atas di bawah profil
    rr(d, 16, 126, 312, 42, (74,20,140,230), (255,213,79,255))
    t, sz = fit(d, "Event BUKA • tutup 30 Des", 288, 23)
    txt(d, t, 172, 147, sz, anchor="mm")
    # Emas/token kanan atas
    rr(d, 880, 14, 384, 64, (43,26,14,217), (255,213,79,255))
    circ(d, 922, 46, 17, (255,193,7,255))
    t, sz = fit(d, "651.981", 126, 30); txt(d, t, 948, 46, sz, (255,236,179,255), "lm")
    circ(d, 1092, 46, 17, (186,104,200,255))
    t, sz = fit(d, "130.725", 134, 30); txt(d, t, 1118, 46, sz, (225,190,231,255), "lm")
    # Atur Jurus dua baris di dalam lingkaran
    circ(d, 62, 398, 50, (106,27,154,230), (255,213,79,255))
    icon = load("icon_skill_38.webp", (52, 52))
    bg.alpha_composite(icon, (int(62*S-26), int(378*S-26)))
    d = ImageDraw.Draw(bg, 'RGBA')
    txt(d, "Atur", 62, 414, 19, anchor="mm")
    txt(d, "Jurus", 62, 434, 19, anchor="mm")
    # PvP kanan (tanpa Sembuh)
    circ(d, 1222, 294, 44, (106,27,154,230), (255,213,79,255))
    txt(d, "PvP", 1222, 294, 26, anchor="mm")
    # MISI tengah
    circ(d, 640, 676, 46, (198,40,40,255), (255,213,79,255), 4)
    txt(d, "MISI", 640, 676, 26, anchor="mm")
    # Bar bawah
    bottom = ["Jurus", "Toko", "Tas", "Hewan", "Profil", "Klan"]
    for i, lab in enumerate(bottom):
        bx = 140 + i*116 if i < 3 else 796 + (i-3)*116
        rr(d, bx, 636, 112, 56, (78,42,18,230), (255,213,79,255), 2)
        circ(d, bx+24, 664, 16, (255,243,214,255))
        t, sz = fit(d, lab, 58, 22)
        txt(d, t, bx+46, 664, sz, (255,213,79,255), "lm")
    # Gerigi kanan bawah tanpa teks
    circ(d, 1228, 662, 34, (78,42,18,230), (255,213,79,255))
    for i in range(8):
        a = i * math.pi / 4
        d.line([(1228+math.cos(a)*15)*S, (662+math.sin(a)*15)*S,
                (1228+math.cos(a)*21)*S, (662+math.sin(a)*21)*S],
               fill=(255,213,79,255), width=int(9*S))
    circ(d, 1228, 662, 16, (255,213,79,255))
    circ(d, 1228, 662, 8, (78,42,18,255))
    # Bar XP
    d.rectangle([0, 704*S, 1600, 900], fill=(62,39,35,255))
    d.rectangle([0, 704*S, 1600, 900], fill=(255,152,0,255))
    out = Image.new('RGBA', (1600, 964), (24,14,8,255))
    out.alpha_composite(bg, (0, 0))
    return label(out, "Desa 2.4.1 — pil event kiri atas, gerigi kanan bawah, tanpa Sembuh/Tas kiri")

def result():
    bg = load("bg_festival.webp", (1600, 900))
    ch = character(0, 0, 0, '#1565c0', '#263238', '#c62828', weapon=3, size=430)
    bg.alpha_composite(ch, (int(330*S-215), int(640*S-430)))
    foe = load("enemy_7_boss.webp", (470, 470)).transpose(Image.FLIP_LEFT_RIGHT)
    bg.alpha_composite(foe, (int(950*S-235), int(640*S-470)))
    d = ImageDraw.Draw(bg, 'RGBA')
    rr(d, 290, 180, 700, 330, (255,246,220,255), (109,59,18,255), 5)
    txt(d, "MENANG!", 640, 238, 52, (46,125,50,255), "mm")
    lines = ["Menang [Hard]! Hadiah: token +120, emas +4.500, XP +900.",
             "Naik level ke 100! Pangkat tertinggi Kage.",
             "HP & CP pulih penuh."]
    for i, line in enumerate(lines):
        # bungkus sederhana per kata selebar 620
        words, cur, yy = line.split(), "", 300 + i*64
        for w_ in words:
            trial = (cur + " " + w_).strip()
            if d.textlength(trial, font=F(26)) > 620*S and cur:
                txt(d, cur, 340, yy, 26, (93,64,55,255)); yy += 34; cur = w_
            else:
                cur = trial
        if cur: txt(d, cur, 340, yy, 26, (93,64,55,255))
    rr(d, 490, 596, 300, 58, (46,125,50,255), (78,42,18,255))
    txt(d, "Kembali ke Desa", 640, 625, 27, anchor="mm")
    out = Image.new('RGBA', (1600, 964), (24,14,8,255))
    out.alpha_composite(bg, (0, 0))
    return label(out, "Hasil pertarungan 2.4.1 — HP & CP otomatis pulih penuh")

def main():
    os.makedirs(OUT, exist_ok=True)
    village().save(os.path.join(OUT, "ninja-desa-desa-2.4.1.png"))
    result().save(os.path.join(OUT, "ninja-desa-hasil-pulih-2.4.1.png"))
    print("pratinjau 2.4.1 selesai")

if __name__ == '__main__':
    main()
