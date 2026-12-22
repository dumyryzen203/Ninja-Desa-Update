#!/usr/bin/env python3
"""Pratinjau v2.1.0 Ninja Desa: layar ujian+mode, hadiah eksklusif,
profil Kage. Ilustrasi prosedural dari desain game (PIL), BUKAN
tangkapan layar HP dan bukan aset game lain.
Jalankan: python3 tools/make_preview_v21.py
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.expanduser("~/workspace/your_files")
def font(sz, bold=True):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else \
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p, sz)
def C(h): return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

def bg(d, W=1280, H=720):
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(94+120*t), int(53+80*t), int(177-60*t)))
    d.ellipse([1080, 40, 1180, 140], fill=C("FFD54F"))
    d.polygon([(0,720),(320,430),(640,720)], fill=C("46538A"))
    d.polygon([(480,720),(900,400),(1280,720)], fill=C("37474F"))
    d.rectangle([0, 640, W, H], fill=C("6E8C40"))

def parchment(d, x, y, w, h):
    d.rounded_rectangle([x+6, y+8, x+w+6, y+h+8], 26, fill=(0,0,0))
    d.rounded_rectangle([x, y, x+w, y+h], 26, fill=C("F7E7C3"), outline=C("8D5A2B"), width=5)
    d.rounded_rectangle([x+14, y+14, x+w-14, y+h-14], 20, outline=C("C89B5A"), width=3)

def center(d, txt, x, y, sz, col="3E2723", bold=True):
    d.text((x, y), txt, font=font(sz, bold), fill=C(col), anchor="mm")

def wrap(d, txt, x, y, maxw, sz, col="5D4037"):
    words, line, yy = txt.split(), "", y
    for w in words:
        t = (line + " " + w).strip()
        if d.textlength(t, font=font(sz, False)) > maxw and line:
            d.text((x, yy), line, font=font(sz, False), fill=C(col)); yy += sz + 8; line = w
        else: line = t
    if line: d.text((x, yy), line, font=font(sz, False), fill=C(col))
    return yy

def badge(d, cx, cy, s, rank, col):
    d.polygon([(cx,cy-52*s),(cx+42*s,cy-32*s),(cx+35*s,cy+26*s),(cx,cy+54*s),
               (cx-35*s,cy+26*s),(cx-42*s,cy-32*s)], fill=C(col), outline=C("FFD54F"), width=3)
    d.polygon([(cx,cy-40*s),(cx+32*s,cy-24*s),(cx+26*s,cy+20*s),(cx,cy+42*s),
               (cx-26*s,cy+20*s),(cx-32*s,cy-24*s)], fill=C("FFF3D6"))
    center(d, "K" if rank == "Kage" else rank[0], cx, cy-4*s, int(34*s), col)
    stars = {"Genin":1,"Chunin":2,"Jounin":3,"Anbu":4,"Kage":5}[rank]
    for i in range(stars):
        center(d, "★", cx+(i-(stars-1)/2)*18*s, cy+30*s, int(16*s), "F9A825")
    center(d, rank, cx, cy+78*s, int(25*s), "4E2A12")

def chibi(d, cx, cy, s, outfit, band, hair="263238", skin="FFCC99"):
    d.ellipse([cx-58*s, cy+96*s, cx+58*s, cy+116*s], fill=(0,0,0,70))
    d.polygon([(cx-34*s,cy+92*s),(cx-26*s,cy+8*s),(cx+26*s,cy+8*s),(cx+34*s,cy+92*s)], fill=C(outfit))
    d.polygon([(cx-16*s,cy+8*s),(cx,cy+42*s),(cx+16*s,cy+8*s)], fill=C("FFF3D6"))
    d.line([(cx-30*s,cy+52*s),(cx+30*s,cy+52*s)], fill=C("4E342E"), width=int(9*s))
    d.ellipse([cx-8*s,cy+44*s,cx+8*s,cy+60*s], fill=C("FFD54F"))
    d.ellipse([cx-46*s,cy-78*s,cx+46*s,cy+14*s], fill=C(skin))
    d.pieslice([cx-50*s,cy-92*s,cx+50*s,cy+2*s], 180, 360, fill=C(hair))
    for i in range(-2,3):
        d.polygon([(cx+i*20*s-10*s,cy-70*s),(cx+i*20*s,cy-104*s),(cx+i*20*s+10*s,cy-70*s)], fill=C(hair))
    d.rounded_rectangle([cx-48*s,cy-52*s,cx+48*s,cy-28*s], int(8*s), fill=C(band))
    d.rounded_rectangle([cx-20*s,cy-50*s,cx+20*s,cy-30*s], 4, fill=C("CFD8DC"), outline=C("78909C"), width=2)
    center(d, "★", cx, cy-40*s, int(18*s), "37474F")
    for sx in (-18, 18):
        d.ellipse([cx+(sx-6)*s,cy-18*s,cx+(sx+6)*s,cy+2*s], fill=C("263238"))
        d.ellipse([cx+(sx-2)*s,cy-15*s,cx+(sx+3)*s,cy-9*s], fill=(255,255,255))
    d.arc([cx-14*s,cy-4*s,cx+14*s,cy+16*s], 15, 165, fill=C("8D5A2B"), width=int(4*s))
    d.ellipse([cx-42*s,cy-2*s,cx-24*s,cy+10*s], fill=C("F8BBD0"))
    d.ellipse([cx+24*s,cy-2*s,cx+42*s,cy+10*s], fill=C("F8BBD0"))

def weapon(d, x, y, s, prim, sec, kind=0):
    prim, sec = C(prim), C(sec)
    if kind == 1:  # katana
        d.line([(x-52*s,y+46*s),(x+54*s,y-54*s)], fill=prim, width=int(15*s))
        d.line([(x-64*s,y+58*s),(x-44*s,y+38*s)], fill=sec, width=int(13*s))
    elif kind == 2:  # sabit
        d.arc([x-58*s,y-66*s,x+62*s,y+52*s], -40, 220, fill=prim, width=int(17*s))
        d.line([(x-32*s,y+36*s),(x-56*s,y+62*s)], fill=C("4E342E"), width=int(12*s))
        center(d, "☾", x+34*s, y-38*s, int(36*s), "FFD54F")
    elif kind == 3:  # tongkat segel
        d.line([(x-44*s,y+60*s),(x+26*s,y-32*s)], fill=C("5E35B1"), width=int(14*s))
        d.ellipse([x+14*s,y-70*s,x+68*s,y-16*s], fill=prim, outline=sec, width=3)
        for i,col in enumerate(["E65100","1565C0","F9A825","6D4C41","2E7D32"]):
            a = -math.pi/2 + i*2*math.pi/5
            d.ellipse([x+41*s+math.cos(a)*20*s-7*s, y-43*s+math.sin(a)*20*s-7*s,
                       x+41*s+math.cos(a)*20*s+7*s, y-43*s+math.sin(a)*20*s+7*s], fill=C(col))
    else:  # kunai
        d.polygon([(x-10*s,y+8*s),(x+58*s,y-58*s),(x+16*s,y+22*s)], fill=prim, outline=sec)
        d.line([(x-30*s,y+30*s),(x-4*s,y+4*s)], fill=sec, width=int(12*s))
        d.ellipse([x-56*s,y+30*s,x-28*s,y+58*s], outline=C("78909C"), width=int(6*s))
    d.ellipse([x-52*s,y+28*s,x-18*s,y+62*s], fill=C("FFF3D6"), outline=sec, width=3)
    center(d, "★", x-35*s, y+45*s, int(20*s), "B7791F")

def clothes(d, x, y, s, prim, sec):
    d.polygon([(x-36*s,y+56*s),(x-26*s,y-38*s),(x+26*s,y-38*s),(x+36*s,y+56*s)], fill=C(prim))
    d.polygon([(x-26*s,y-32*s),(x-58*s,y+22*s),(x-36*s,y+34*s),(x-28*s,y+4*s)], fill=C(prim))
    d.polygon([(x+26*s,y-32*s),(x+58*s,y+22*s),(x+36*s,y+34*s),(x+28*s,y+4*s)], fill=C(prim))
    d.polygon([(x-17*s,y-38*s),(x,y-4*s),(x+17*s,y-38*s)], fill=C(sec))
    d.ellipse([x-16*s,y-14*s,x+16*s,y+18*s], fill=C("FFF3D6"), outline=C(sec), width=3)
    center(d, "★", x, y+2*s, int(20*s), "B7791F")
    d.line([(x-32*s,y+24*s),(x+32*s,y+24*s)], fill=C("4E342E"), width=int(9*s))

def skill_icon(d, x, y, r, col, glyph):
    d.ellipse([x-r,y-r,x+r,y+r], fill=C(col), outline=C("FFD54F"), width=4)
    d.ellipse([x-r*.7,y-r*.7,x+r*.7,y+r*.7], fill=C("FFF3D6"))
    center(d, glyph, x, y, int(r*1.05), col)

def amulet(d, x, y, s, prim, sec):
    d.arc([x-46*s,y-68*s,x+46*s,y+34*s], 15, 165, fill=C("6D4C41"), width=int(5*s))
    d.ellipse([x-32*s,y-14*s,x+32*s,y+50*s], fill=C(prim), outline=C(sec), width=3)
    center(d, "★", x, y+18*s, int(34*s), "FFF3D6")

def label(d):
    d.rounded_rectangle([18, 676, 620, 712], 10, fill=(0,0,0))
    d.text((32, 684), "Ilustrasi prosedural desain game — bukan tangkapan layar HP",
           font=font(20, False), fill=(255,255,255))

# ---------- 1. Layar ujian + pilihan Easy/Hard ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 50, 30, 1180, 648)
center(d, "Pilih Mode Ujian", 360, 84, 42, "4E2A12")
d.text((900, 62), "Token 250 • Lv.20 Genin", font=font(24), fill=C("6D4C41"))
badge(d, 170, 238, 1.1, "Chunin", "2E7D32")
chibi(d, 330, 262, 1.05, "2E7D32", "FFD54F")
d.text((440, 176), "Ujian Chunin — Penguji Daun Raka", font=font(38), fill=C("3E2723"))
wrap(d, "Penguji Ujian Chunin • Lv.20. Lulus ujian ini membuka gerbang level 20. "
        "Kalah boleh coba lagi, tanpa hukuman.", 440, 228, 720, 26)
center(d, "Pangkatmu: Genin Lv.20 • Selesaikan Ujian Chunin untuk naik level",
       640, 352, 27, "B71C1C")
for i, (title, sub, reward, fill, line, btn) in enumerate([
    ("EASY (Mudah)", "Musuh lebih lemah",
     "Hadiah: 50 token + senjata eksklusif Kunai Lencana Chunin + 300 XP",
     "E8F5E9", "2E7D32", "Mulai Easy"),
    ("HARD (Susah)", "Musuh jauh lebih kuat",
     "Hadiah: 200 token + 1.500 emas + 900 XP + baju, jurus & jimat eksklusif",
     "FFE0B2", "C62828", "Mulai Hard")]):
    x = 92 if i == 0 else 660
    d.rounded_rectangle([x, 386, x+528, 602], 18, fill=C(fill), outline=C(line), width=4)
    center(d, title, x+264, 424, 36, line)
    center(d, sub, x+264, 456, 25, "5D4037", False)
    wrap(d, reward, x+28, 482, 472, 21, "3E2723")
    if i == 0:
        weapon(d, x+110, 560, .55, "2E7D32", "FFD54F", 0)
    else:
        clothes(d, x+70, 556, .5, "43A047", "FFD54F")
        skill_icon(d, x+170, 552, 28, "2E7D32", "✿")
        amulet(d, x+262, 548, .5, "43A047", "FFECB3")
    d.rounded_rectangle([x+330, 520, x+500, 582], 14, fill=C(line))
    center(d, btn, x+415, 551, 26, "FFFFFF")
label(d)
img.save(os.path.join(OUT, "ninja-desa-ujian-mode-2.1.0.png"))

# ---------- 2. Hadiah eksklusif 4 ujian ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 40, 26, 1200, 656)
center(d, "Hadiah Eksklusif Ujian Pangkat", 640, 76, 42, "4E2A12")
center(d, "Easy: token + senjata eksklusif  •  Hard: token jauh lebih banyak + baju + jurus + jimat",
       640, 118, 25, "6D4C41", False)
exams = [
    ("Chunin Lv.20", "2E7D32", ("Kunai Lencana Chunin","2E7D32","FFD54F",0),
     ("Rompi Ujian Chunin","43A047","FFD54F"), ("Tarian Daun Ujian","2E7D32","✿"),
     ("Jimat Lencana Chunin","43A047","FFECB3"), "Easy 50 • Hard 200 token"),
    ("Jounin Lv.40", "1565C0", ("Katana Lencana Jounin","1565C0","CFD8DC",1),
     ("Jubah Komandan Jounin","0D47A1","CFD8DC"), ("Rantai Bayangan Jounin","263238","⛓"),
     ("Jimat Lencana Jounin","CFD8DC","1565C0"), "Easy 100 • Hard 400 token"),
    ("Anbu Lv.80", "263238", ("Sabit Bayangan Anbu","263238","CE93D8",2),
     ("Jubah Bayangan Anbu","212121","CE93D8"), ("Sembilan Klon Anbu","37474F","◉"),
     ("Jimat Topeng Anbu","263238","CE93D8"), "Easy 200 • Hard 800 token"),
    ("Kage Lv.100", "B7791F", ("Tongkat Segel Kage","FFF8E1","FFC107",3),
     ("Jubah Agung Kage","FFF3D6","FFC107"), ("Segel Lima Elemen Kage","6A1B9A","✸"),
     ("Jimat Segel Kage","FFD54F","6A1B9A"), "Easy 400 • Hard 1.600 token"),
]
for i, (title, col, wpn, clo, skl, amu, tok) in enumerate(exams):
    x = 70 + i * 298
    d.rounded_rectangle([x, 146, x+278, 640], 18, fill=C("FFFBEB"), outline=C(col), width=4)
    badge(d, x+139, 208, .72, title.split()[0], col)
    center(d, title, x+139, 292, 27, "3E2723")
    center(d, tok, x+139, 322, 16, "6A1B9A")
    weapon(d, x+70, 392, .66, wpn[1], wpn[2], wpn[3])
    wrap(d, wpn[0], x+118, 366, 150, 20, "2E7D32")
    clothes(d, x+70, 492, .62, clo[1], clo[2])
    wrap(d, clo[0], x+118, 466, 150, 20, "B71C1C")
    skill_icon(d, x+70, 578, 34, skl[1], skl[2])
    wrap(d, skl[0], x+118, 552, 108, 20, "6A1B9A")
    amulet(d, x+244, 574, .42, amu[1], amu[2])
label(d)
img.save(os.path.join(OUT, "ninja-desa-hadiah-eksklusif-2.1.0.png"))

# ---------- 3. Profil pangkat Kage Lv.100 ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 50, 30, 1180, 648)
center(d, "Profil — Pangkat Kage", 360, 84, 42, "4E2A12")
d.rounded_rectangle([84, 130, 414, 644], 18, fill=C("FFFBEB"), outline=C("C89B5A"), width=3)
for y in range(144, 444):
    t = (y-144)/300
    d.line([(98, y), (400, y)], fill=(int(126+129*t), int(87+93*t), int(194-13*t)))
d.ellipse([330, 164, 386, 220], fill=C("FFD54F"))
d.rectangle([98, 374, 400, 444], fill=C("6E8C40"))
chibi(d, 249, 330, 1.55, "FFF3D6", "FFC107")
weapon(d, 356, 330, .8, "FFF8E1", "FFC107", 3)
badge(d, 356, 186, .78, "Kage", "B7791F")
center(d, "Raka", 249, 512, 38, "3E2723")
center(d, "Lv.100 • Kage • Api", 249, 550, 25, "6D4C41", False)
center(d, "Emas 128.400 • Token 3.250", 249, 600, 19, "8D6E00")
def bar(x, y, w, val, mx, col, txt):
    d.rounded_rectangle([x, y, x+w, y+30], 10, fill=C("1B120B"))
    d.rounded_rectangle([x+3, y+3, x+3+(w-6)*val/mx, y+27], 8, fill=C(col))
    center(d, txt, x+w/2, y+15, 21, "FFFFFF")
bar(450, 146, 380, 2690, 2690, "E53935", "HP 2690/2690")
bar(450, 190, 380, 1190, 1190, "1E88E5", "CP 1190/1190")
bar(450, 234, 380, 1, 1, "FF9800", "XP maksimum (Lv.100)")
stats = [("Pangkat", "Kage (tertinggi)"), ("Serang", "424"), ("Tahan", "204"),
         ("Kelincahan", "388"), ("Kritikal", "32%"), ("Hindar", "15%"),
         ("Misi selesai", "40/40"), ("Ujian Easy/Hard", "4/4 • 4/4")]
sy = 292
for k, v in stats:
    d.rounded_rectangle([450, sy-24, 830, sy+14], 10, fill=C("FFFBEB"), outline=C("BCAAA4"), width=2)
    d.text((466, sy-14), k, font=font(23, False), fill=C("5D4037"))
    d.text((814, sy-14), v, font=font(23), fill=C("3E2723"), anchor="ra")
    sy += 44
center(d, "Perlengkapan Eksklusif", 1018, 160, 25, "4E2A12")
gear = [("Tongkat Segel Kage", "w"), ("Jubah Agung Kage", "c"),
        ("Mahkota Lima Elemen", "a"), ("Jimat Segel Kage", "m")]
for i, (name, kind) in enumerate(gear):
    x = 852 + (i % 2) * 176; y = 186 + (i // 2) * 196
    d.rounded_rectangle([x, y, x+164, y+182], 16, fill=C("F3E5F5"), outline=C("CE93D8"), width=4)
    if kind == "w": weapon(d, x+82, y+76, .85, "FFF8E1", "FFC107", 3)
    elif kind == "c": clothes(d, x+82, y+76, .9, "FFF3D6", "FFC107")
    elif kind == "m": amulet(d, x+82, y+70, .9, "FFD54F", "6A1B9A")
    else:
        d.rounded_rectangle([x+22, y+52, x+142, y+86], 10, fill=C("8E6BC8"))
        for j, col in enumerate(["E65100","1565C0","F9A825","6D4C41","2E7D32"]):
            d.ellipse([x+34+j*24-9, y+60, x+34+j*24+9, y+78], fill=C(col))
    wrap(d, name, x+14, y+128, 140, 19, "3E2723")
skill_icon(d, 1018, 612, 36, "6A1B9A", "✸")
center(d, "Segel Lima Elemen Kage", 1018, 662, 22, "6A1B9A")
label(d)
img.save(os.path.join(OUT, "ninja-desa-profil-kage-2.1.0.png"))
print("pratinjau v2.1.0 selesai")
