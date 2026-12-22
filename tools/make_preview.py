#!/usr/bin/env python3
"""Pratinjau aset orisinal Ninja Desa v1.2.0.

Menggambar ulang desain prosedural baru (karakter per elemen, hewan,
ikon jurus, desa, pertarungan) dengan PIL sebagai lembar pratinjau.
Ini ilustrasi dari desain game, BUKAN tangkapan layar HP dan bukan
aset dari game lain. Jalankan dari folder proyek:
  python3 tools/make_preview.py
Hasil: ~/workspace/your_files/ninja-desa-pratinjau-1.2.0.png
"""
import math
import os
from PIL import Image, ImageDraw, ImageFont

W, H = 1800, 1240
img = Image.new("RGB", (W, H), (27, 18, 11))
d = ImageDraw.Draw(img, "RGBA")

def font(sz, bold=True):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else \
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p, sz) if os.path.exists(p) else ImageFont.load_default()

def txt(s, x, y, sz=26, col=(255, 248, 225), anchor="la"):
    d.text((x, y), s, font=font(sz), fill=col, anchor=anchor)

def rr(box, fill, outline=None, width=3, r=18):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)

def shade(col, f):
    if f >= 0:
        return tuple(int(c + (255 - c) * f) for c in col)
    return tuple(int(c * (1 + f)) for c in col)

ELEM = [("Api", (255, 109, 0), (191, 54, 12)), ("Air", (41, 182, 246), (1, 87, 155)),
        ("Petir", (255, 214, 0), (245, 127, 23)), ("Tanah", (161, 136, 127), (78, 52, 46)),
        ("Angin", (102, 187, 106), (27, 94, 32))]

def glyph(x, y, r, e, col=(255, 255, 255)):
    if e == 0:
        d.polygon([(x, y - r), (x + r * .72, y + r * .25), (x + r * .38, y + r * .95),
                   (x - r * .38, y + r * .95), (x - r * .72, y + r * .25)], fill=col)
        d.polygon([(x + r * .12, y - r * .25), (x + r * .42, y + r * .45), (x, y + r * .85),
                   (x - r * .34, y + r * .4)], fill=(255, 213, 79))
    elif e == 1:
        d.polygon([(x, y - r), (x + r * .68, y + r * .35), (x, y + r), (x - r * .68, y + r * .35)], fill=col)
        d.ellipse([x - r * .62, y - r * .13, x + r * .62, y + r * .97], fill=col)
        d.ellipse([x - r * .42, y, x - r * .06, y + r * .58], fill=(255, 255, 255, 200))
    elif e == 2:
        d.polygon([(x + r * .28, y - r), (x - r * .55, y + r * .18), (x - r * .02, y + r * .18),
                   (x - r * .3, y + r), (x + r * .62, y - r * .22), (x + r * .05, y - r * .22)], fill=col)
    elif e == 3:
        d.polygon([(x - r * .9, y + r * .85), (x - r * .25, y - r * .55), (x + r * .18, y - r),
                   (x + r * .9, y + r * .85)], fill=col)
        d.polygon([(x - r * .02, y - r * .72), (x + r * .18, y - r), (x + r * .4, y - r * .66),
                   (x + r * .18, y - r * .52)], fill=(255, 255, 255))
    elif e == 4:
        d.polygon([(x - r * .75, y + r * .8), (x - r * .55, y - r * .35), (x + r * .75, y - r * .85),
                   (x + r * .55, y + r * .35), (x - r * .2, y + r * .75)], fill=col)
        d.line([x - r * .62, y + r * .72, x + r * .58, y - r * .66], fill=shade(col, -0.35),
               width=max(2, int(r * .14)))
    else:
        for i in range(3):
            rr_ = r * (0.95 - i * 0.28)
            d.arc([x - rr_, y - rr_, x + rr_, y + rr_], i * 70, i * 70 + 230, fill=col,
                  width=max(3, int(r * .2)))
        d.ellipse([x - r * .18, y - r * .18, x + r * .18, y + r * .18], fill=col)

def elem_icon(x, y, r, e):
    name, acc, dark = ELEM[e] if 0 <= e < 5 else ("Umum", (142, 107, 200), (69, 39, 160))
    d.ellipse([x - r + 2, y - r + 3, x + r + 2, y + r + 3], fill=(0, 0, 0, 90))
    d.ellipse([x - r, y - r, x + r, y + r], fill=dark)
    d.ellipse([x - r * .86, y - r * .86, x + r * .86, y + r * .86], fill=acc)
    d.ellipse([x - r * .72, y - r * .68, x + r * .12, y - r * .16], fill=(255, 255, 255, 70))
    d.ellipse([x - r, y - r, x + r, y + r], outline=(255, 243, 214), width=max(2, int(r * .1)))
    glyph(x, y, r * .58, e)

def skill_icon(x, y, r, e, tier, badge):
    name, acc, dark = ELEM[e] if 0 <= e < 5 else ("Umum", (142, 107, 200), (69, 39, 160))
    d.ellipse([x - r, y - r, x + r, y + r], fill=dark)
    d.ellipse([x - r * .88, y - r * .88, x + r * .88, y + r * .88], fill=acc)
    d.ellipse([x - r * .7, y - r * .7, x + r * .7, y + r * .7], fill=shade(acc, 0.55))
    d.ellipse([x - r, y - r, x + r, y + r], outline=(255, 213, 79), width=max(2, int(r * .11)))
    glyph(x, y, r * .52, e, dark)
    bx, by = x + r * .72, y + r * .72
    d.ellipse([bx - r * .34, by - r * .34, bx + r * .34, by + r * .34], fill=(255, 243, 214),
              outline=(109, 59, 18), width=2)
    txt(badge, bx, by, int(r * .55), (198, 40, 40), "mm")
    for i in range(tier + 1):
        cx = x + (i - tier / 2) * r * .3
        d.ellipse([cx - r * .1, y + r * .82, cx + r * .1, y + r * 1.02], fill=(255, 213, 79))

def sky(x0, y0, w, h, arena=False):
    for i in range(16):
        f = i / 15
        col = (int(36 + (255 - 36) * f), int(20 + (140 - 20) * f), int(71 + (80 - 71) * f))
        d.rectangle([x0, y0 + i * h * .62 / 16, x0 + w, y0 + (i + 1) * h * .62 / 16 + 1], fill=col)
    d.ellipse([x0 + w - 150, y0 + 26, x0 + w - 62, y0 + 114], fill=(255, 213, 79))
    d.ellipse([x0 + w - 136, y0 + 40, x0 + w - 76, y0 + 100], fill=(255, 236, 179))
    for cx, cy, s in [(x0 + 150, y0 + 62, 1), (x0 + 420, y0 + 44, .7)]:
        d.ellipse([cx - 72 * s, cy - 24 * s, cx + 72 * s, cy + 24 * s], fill=(255, 243, 224, 110))
        d.ellipse([cx - 40 * s, cy - 38 * s, cx + 48 * s, cy + 10 * s], fill=(255, 248, 225, 130))
    d.polygon([(x0 - 20, y0 + h * .62), (x0 + w * .22, y0 + h * .30), (x0 + w * .46, y0 + h * .62)],
              fill=(70, 83, 138))
    d.polygon([(x0 + w * .18, y0 + h * .37), (x0 + w * .22, y0 + h * .30), (x0 + w * .27, y0 + h * .38),
               (x0 + w * .22, y0 + h * .42)], fill=(243, 233, 255))
    d.polygon([(x0 + w * .55, y0 + h * .62), (x0 + w * .82, y0 + h * .26), (x0 + w + 20, y0 + h * .62)],
              fill=(62, 74, 122))
    d.polygon([(x0 + w * .78, y0 + h * .33), (x0 + w * .82, y0 + h * .26), (x0 + w * .87, y0 + h * .34),
               (x0 + w * .82, y0 + h * .38)], fill=(243, 233, 255))
    # pagoda
    for i in range(4):
        bw, bx, by = 104 - i * 18, x0 + 34 + i * 9, y0 + h * .62 - i * 42
        d.rectangle([bx + 13, by - 30, bx + bw - 13, by], fill=(246, 231, 200))
        d.rectangle([bx + bw / 2 - 8, by - 24, bx + bw / 2 + 8, by - 4], fill=(255, 201, 94))
        d.polygon([(bx - 8, by - 27), (bx + bw / 2, by - 55), (bx + bw + 8, by - 27)], fill=(142, 36, 36))
    d.rectangle([x0, y0 + h * .62, x0 + w, y0 + h], fill=(122, 74, 33) if arena else (85, 112, 47))
    d.rectangle([x0, y0 + h * .62, x0 + w, y0 + h * .62 + 18], fill=(150, 96, 44) if arena else (110, 140, 64))
    # tali lentera
    ly = y0 + h * .30
    for i in range(7):
        cx = x0 + 70 + i * (w - 140) / 6
        d.line([cx - 55, ly - 34, cx, ly - 18], fill=(62, 39, 35), width=3)
        d.line([cx, ly - 18, cx + 55, ly - 34], fill=(62, 39, 35), width=3)
        d.ellipse([cx - 30, ly - 30, cx + 30, ly + 30], fill=(255, 183, 77, 60))
        d.ellipse([cx - 15, ly - 18, cx + 15, ly + 20], fill=(255, 112, 67))
        d.ellipse([cx - 8, ly - 11, cx + 8, ly + 13], fill=(255, 213, 79))

def chibi(x, y, s, e=4, outfit=(21, 101, 192), hair=(38, 50, 56), band=(198, 40, 40),
          flip=1, female=False, pose=0):
    trim = ELEM[e][1] if 0 <= e < 5 else (142, 107, 200)
    d.ellipse([x - 52 * s, y + 64 * s, x + 52 * s, y + 86 * s], fill=(0, 0, 0, 80))
    d.polygon([(x - 8 * s * flip, y - 30 * s), (x - 60 * s * flip, y - 6 * s),
               (x - 66 * s * flip, y + 18 * s), (x - 16 * s * flip, y + 6 * s)], fill=shade(trim, -0.15))
    d.line([x - 13 * s, y + 36 * s, x - 22 * s, y + 68 * s], fill=(55, 71, 79), width=int(16 * s))
    d.line([x + 14 * s, y + 36 * s, x + 27 * s * flip, y + 68 * s], fill=(55, 71, 79), width=int(16 * s))
    d.ellipse([x - 39 * s, y + 67 * s, x - 9 * s, y + 79 * s], fill=(109, 76, 65))
    d.ellipse([x + 27 * s * flip - 15 * s, y + 67 * s, x + 27 * s * flip + 15 * s, y + 79 * s], fill=(109, 76, 65))
    d.polygon([(x - 37 * s, y + 48 * s), (x - 29 * s, y - 24 * s), (x + 29 * s, y - 24 * s),
               (x + 37 * s, y + 48 * s)], fill=shade(outfit, -0.3))
    d.polygon([(x - 33 * s, y + 44 * s), (x - 26 * s, y - 22 * s), (x + 26 * s, y - 22 * s),
               (x + 33 * s, y + 44 * s)], fill=outfit)
    d.polygon([(x - 13 * s, y - 22 * s), (x, y + 4 * s), (x + 13 * s, y - 22 * s)], fill=(255, 243, 214))
    glyph(x, y + 2 * s, 9 * s, e, trim)
    d.line([x - 31 * s, y + 20 * s, x + 31 * s, y + 20 * s], fill=(78, 52, 46), width=int(11 * s))
    d.line([x - 31 * s, y + 17 * s, x + 31 * s, y + 17 * s], fill=trim, width=int(4 * s))
    d.ellipse([x - 7 * s, y + 13 * s, x + 7 * s, y + 27 * s], fill=(255, 213, 79))
    d.rounded_rectangle([x - 34 * s, y + 24 * s, x - 14 * s, y + 48 * s], radius=4 * s, fill=(141, 90, 43))
    hx, hy = x + (66 if pose else 54) * s * flip, y + (-26 if pose else 13) * s
    d.line([x - 24 * s * flip, y - 12 * s, x - 46 * s * flip, y + 18 * s], fill=shade(outfit, -0.3),
           width=int(16 * s))
    d.line([x + 24 * s * flip, y - 12 * s, hx, hy], fill=outfit, width=int(16 * s))
    d.ellipse([hx - 9 * s, hy - 9 * s, hx + 9 * s, hy + 9 * s], fill=(255, 204, 153))
    d.polygon([(hx + 4 * s * flip, hy - 6 * s), (hx + 40 * s * flip, hy - 16 * s),
               (hx + 6 * s * flip, hy + 10 * s)], fill=(236, 239, 241))
    d.ellipse([hx - 15 * s * flip - 7 * s, hy + 1 * s, hx - 15 * s * flip + 7 * s, hy + 15 * s],
              outline=(120, 144, 156), width=max(2, int(3.5 * s)))
    if female:
        d.ellipse(sorted([x - 67 * s * flip, x - 33 * s * flip])[0:1] + [y - 100 * s] + sorted([x - 67 * s * flip, x - 33 * s * flip])[1:] + [y - 24 * s], fill=hair)
    d.ellipse([x - 47 * s, y - 109 * s, x + 47 * s, y - 15 * s], fill=(255, 204, 153))
    if female:
        d.ellipse([x - 53 * s, y - 114 * s, x + 53 * s, y - 28 * s], fill=hair)
        d.ellipse([x - 43 * s, y - 99 * s, x + 43 * s, y - 13 * s], fill=(255, 204, 153))
        d.ellipse([x - 47 * s, y - 112 * s, x + 47 * s, y - 66 * s], fill=hair)
        for i in range(-2, 3):
            d.ellipse([x + i * 18 * s - 13 * s, y - 90 * s, x + i * 18 * s + 13 * s, y - 66 * s], fill=hair)
        d.ellipse([x - 38 * s, y - 107 * s, x + 2 * s, y - 89 * s], fill=shade(hair, 0.35))
        d.polygon([(x + 42 * s * flip, y - 104 * s), (x + 66 * s * flip, y - 120 * s),
                   (x + 64 * s * flip, y - 94 * s)], fill=trim)
        d.ellipse([min(x + 36 * s * flip, x + 48 * s * flip), y - 110 * s, max(x + 36 * s * flip, x + 48 * s * flip), y - 98 * s], fill=(255, 213, 79))
    else:
        for i, hh in enumerate((118, 136, 128, 140, 116)):
            cx = x + (i - 2) * 17 * s
            d.polygon([(cx - 14 * s, y - 90 * s), (cx + 2 * s, y - hh * s), (cx + 16 * s, y - 88 * s)], fill=hair)
            d.polygon([(cx - 6 * s, y - 94 * s), (cx, y - (hh - 12) * s), (cx + 6 * s, y - 92 * s)],
                      fill=shade(hair, 0.3))
        d.pieslice([x - 47 * s, y - 110 * s, x + 47 * s, y - 66 * s], 180, 360, fill=hair)
        d.ellipse([x - 35 * s, y - 108 * s, x + 3 * s, y - 92 * s], fill=shade(hair, 0.35))
    d.line([x - 44 * s, y - 74 * s, x - 68 * s * flip, y - 34 * s], fill=band, width=int(9 * s))
    d.rounded_rectangle([x - 48 * s, y - 90 * s, x + 48 * s, y - 66 * s], radius=9 * s, fill=band)
    d.line([x - 46 * s, y - 87 * s, x + 46 * s, y - 87 * s], fill=shade(band, 0.35), width=int(4 * s))
    d.rounded_rectangle([x - 17 * s, y - 88 * s, x + 17 * s, y - 68 * s], radius=3 * s,
                        fill=(207, 216, 220), outline=(120, 144, 156), width=max(1, int(2.5 * s)))
    glyph(x, y - 78 * s, 7.5 * s, e, ELEM[e][2] if 0 <= e < 5 else (69, 39, 160))
    ex = 7 * s * flip
    for cx in (-16, 16):
        d.ellipse([x + cx * s + ex - 7 * s, y - 58 * s, x + cx * s + ex + 7 * s, y - 38 * s], fill=(38, 50, 56))
        d.ellipse([x + cx * s + ex - 4 * s, y - 55 * s, x + cx * s + ex + 1 * s, y - 49 * s], fill=(255, 255, 255))
    d.arc([x - 11 * s + ex, y - 44 * s, x + 11 * s + ex, y - 24 * s], 20, 160, fill=(141, 85, 36),
          width=max(2, int(4 * s)))
    d.ellipse([x - 40 * s, y - 42 * s, x - 22 * s, y - 30 * s], fill=(255, 138, 128, 110))
    d.ellipse([x + 22 * s, y - 42 * s, x + 40 * s, y - 30 * s], fill=(255, 138, 128, 110))

def pet(x, y, s, kind, col, belly, accent):
    d.ellipse([x - 36 * s, y + 34 * s, x + 36 * s, y + 50 * s], fill=(0, 0, 0, 80))
    if kind == 0:
        d.line([x - 26 * s, y + 16 * s, x - 52 * s, y - 14 * s], fill=col, width=int(11 * s))
        d.ellipse([x - 60 * s, y - 22 * s, x - 44 * s, y - 6 * s], fill=belly)
        d.ellipse([x - 32 * s, y - 10 * s, x + 32 * s, y + 38 * s], fill=col)
        d.ellipse([x - 14 * s, y + 4 * s, x + 26 * s, y + 36 * s], fill=belly)
        for i in range(3):
            d.line([x - 16 * s + i * 14 * s, y - 2 * s, x - 12 * s + i * 14 * s, y + 12 * s],
                   fill=accent, width=int(5 * s))
        d.ellipse([x + 3 * s, y - 39 * s, x + 49 * s, y + 7 * s], fill=col)
        d.polygon([(x + 8 * s, y - 30 * s), (x + 13 * s, y - 54 * s), (x + 24 * s, y - 34 * s)], fill=col)
        d.polygon([(x + 30 * s, y - 36 * s), (x + 42 * s, y - 54 * s), (x + 46 * s, y - 30 * s)], fill=col)
        d.ellipse([x + 17 * s, y - 15 * s, x + 43 * s, y + 3 * s], fill=belly)
        for cx in (20, 36):
            d.ellipse([x + cx * s - 4 * s, y - 24 * s, x + cx * s + 4 * s, y - 16 * s], fill=(38, 50, 56))
        d.ellipse([x + 18 * s, y - 2 * s, x + 30 * s, y + 10 * s], fill=(255, 213, 79))
    elif kind == 1:
        d.polygon([(x - 24 * s, y + 18 * s), (x - 56 * s, y + 34 * s), (x - 20 * s, y + 32 * s)], fill=accent)
        d.ellipse([x - 30 * s, y - 13 * s, x + 30 * s, y + 37 * s], fill=col)
        d.ellipse([x - 11 * s, y + 1 * s, x + 27 * s, y + 35 * s], fill=belly)
        d.polygon([(x - 8 * s, y - 2 * s), (x - 50 * s, y - 40 * s), (x - 14 * s, y + 20 * s)],
                  fill=shade(col, -0.18))
        d.ellipse([x + 3 * s, y - 37 * s, x + 45 * s, y + 5 * s], fill=col)
        for i in range(3):
            d.line([x + (16 + i * 7) * s, y - 34 * s, x + (10 + i * 9) * s, y - 52 * s],
                   fill=accent, width=int(6 * s))
        d.polygon([(x + 40 * s, y - 20 * s), (x + 60 * s, y - 13 * s), (x + 40 * s, y - 6 * s)], fill=(255, 167, 38))
        d.ellipse([x + 23 * s, y - 25 * s, x + 33 * s, y - 15 * s], fill=(38, 50, 56))
    elif kind == 2:
        d.ellipse([x - 38 * s, y - 18 * s, x + 38 * s, y + 38 * s], fill=col)
        d.ellipse([x - 20 * s, y, x + 28 * s, y + 36 * s], fill=belly)
        for cx in (-18, 20):
            d.ellipse([x + cx * s - 13 * s, y - 29 * s, x + cx * s + 13 * s, y - 3 * s], fill=col)
            d.ellipse([x + cx * s - 8 * s, y - 25 * s, x + cx * s + 8 * s, y - 9 * s], fill=(255, 255, 255))
            d.ellipse([x + cx * s - 3 * s, y - 22 * s, x + cx * s + 6 * s, y - 13 * s], fill=(38, 50, 56))
        for i in range(5):
            cx, cy = x + ((i * 29) % 52 - 26) * s, y + ((i * 17) % 22 - 4) * s
            d.ellipse([cx - 5 * s, cy - 5 * s, cx + 5 * s, cy + 5 * s], fill=accent)
        d.polygon([(x + 2 * s, y - 26 * s), (x + 30 * s, y - 44 * s), (x + 34 * s, y - 20 * s)], fill=(67, 160, 71))
    elif kind == 3:
        d.ellipse([x - 68 * s, y - 15 * s, x - 20 * s, y + 19 * s], fill=col)
        d.ellipse([x - 71 * s, y - 15 * s, x - 45 * s, y + 7 * s], fill=belly)
        d.ellipse([x - 32 * s, y - 9 * s, x + 32 * s, y + 37 * s], fill=col)
        d.ellipse([x - 9 * s, y + 2 * s, x + 29 * s, y + 34 * s], fill=belly)
        d.ellipse([x + 3 * s, y - 37 * s, x + 49 * s, y + 9 * s], fill=col)
        d.polygon([(x + 7 * s, y - 28 * s), (x + 10 * s, y - 58 * s), (x + 24 * s, y - 33 * s)], fill=col)
        d.polygon([(x + 30 * s, y - 34 * s), (x + 44 * s, y - 58 * s), (x + 47 * s, y - 28 * s)], fill=col)
        d.polygon([(x + 24 * s, y - 8 * s), (x + 56 * s, y - 2 * s), (x + 26 * s, y + 8 * s)], fill=belly)
        d.ellipse([x + 47 * s, y - 7 * s, x + 57 * s, y + 3 * s], fill=(38, 50, 56))
        d.ellipse([x + 21 * s, y - 25 * s, x + 31 * s, y - 11 * s], fill=(38, 50, 56))
        d.ellipse([x + 10 * s, y, x + 22 * s, y + 12 * s], fill=(255, 112, 67))
    elif kind == 4:
        d.ellipse([x + 24 * s, y - 8 * s, x + 56 * s, y + 24 * s], fill=(165, 196, 139))
        d.ellipse([x + 40 * s, y, x + 48 * s, y + 8 * s], fill=(38, 50, 56))
        d.ellipse([x - 44 * s, y - 22 * s, x + 36 * s, y + 38 * s], fill=(93, 64, 55))
        d.ellipse([x - 38 * s, y - 21 * s, x + 30 * s, y + 29 * s], fill=(121, 85, 72))
        d.ellipse([x - 24 * s, y - 13 * s, x + 16 * s, y + 17 * s], fill=(141, 110, 99))
        for i in range(6):
            a = i * math.pi / 3
            cx, cy = x - 4 * s + math.cos(a) * 27 * s, y + 4 * s + math.sin(a) * 18 * s
            d.ellipse([cx - 8 * s, cy - 6 * s, cx + 8 * s, cy + 6 * s], fill=(109, 76, 65))
        d.ellipse([x - 36 * s, y - 24 * s, x - 8 * s, y - 8 * s], fill=(102, 187, 106))
        d.ellipse([x - 31 * s, y - 27 * s, x - 21 * s, y - 17 * s], fill=(244, 143, 177))
    else:
        d.polygon([(x - 10 * s, y - 4 * s), (x - 56 * s, y - 48 * s), (x - 34 * s, y - 8 * s),
                   (x - 48 * s, y + 8 * s), (x - 14 * s, y + 14 * s)], fill=shade(col, -0.1))
        d.line([x - 26 * s, y + 16 * s, x - 54 * s, y + 30 * s], fill=col, width=int(11 * s))
        d.polygon([(x - 54 * s, y + 30 * s), (x - 70 * s, y + 14 * s), (x - 66 * s, y + 38 * s)], fill=accent)
        d.ellipse([x - 30 * s, y - 13 * s, x + 30 * s, y + 37 * s], fill=col)
        d.ellipse([x - 10 * s, y - 2 * s, x + 26 * s, y + 34 * s], fill=belly)
        d.ellipse([x + 4 * s, y - 38 * s, x + 48 * s, y + 6 * s], fill=col)
        d.polygon([(x + 12 * s, y - 32 * s), (x + 6 * s, y - 56 * s), (x + 22 * s, y - 36 * s)], fill=(255, 236, 179))
        d.polygon([(x + 32 * s, y - 34 * s), (x + 36 * s, y - 58 * s), (x + 42 * s, y - 32 * s)], fill=(255, 236, 179))
        d.ellipse([x + 18 * s, y - 28 * s, x + 30 * s, y - 12 * s], fill=(38, 50, 56))
        d.ellipse([x + 12 * s, y - 4 * s, x + 24 * s, y + 8 * s], fill=(129, 212, 250))

def building(x, y, label, roof, wall, trim):
    d.ellipse([x - 104, y + 78, x + 104, y + 114], fill=(0, 0, 0, 80))
    d.polygon([(x - 84, y + 62), (x, y + 98), (x + 84, y + 62), (x + 84, y + 78), (x, y + 112),
               (x - 84, y + 78)], fill=(141, 141, 132))
    d.polygon([(x - 78, y), (x, y + 34), (x, y + 94), (x - 78, y + 60)], fill=wall)
    d.polygon([(x, y + 34), (x + 78, y), (x + 78, y + 60), (x, y + 94)], fill=shade(wall, -0.16))
    for wx in (-52, 40):
        d.rounded_rectangle([x + wx - 15, y + 20, x + wx + 15, y + 50], radius=3, fill=(141, 90, 43))
        d.rounded_rectangle([x + wx - 11, y + 24, x + wx + 11, y + 46], radius=2, fill=(255, 233, 168))
        d.line([x + wx, y + 24, x + wx, y + 46], fill=(141, 90, 43), width=3)
    d.rounded_rectangle([x - 21, y + 42, x + 21, y + 94], radius=4, fill=(93, 64, 55))
    d.rounded_rectangle([x - 21, y + 42, x + 21, y + 60], radius=4, fill=trim)
    d.polygon([(x - 100, y + 8), (x, y - 58), (x + 100, y + 8), (x, y + 46)], fill=shade(roof, -0.28))
    d.polygon([(x - 96, y + 2), (x, y - 60), (x + 96, y + 2), (x, y + 40)], fill=roof)
    d.polygon([(x - 96, y + 2), (x, y - 60), (x, y + 40)], fill=shade(roof, 0.18))
    for i in (1, 2, 3):
        f = i / 4
        d.line([x - 96 * (1 - f), y + 2 + 38 * f, x + 96 * (1 - f), y + 2 + 38 * f],
               fill=shade(roof, -0.18), width=3)
    d.line([x - 30, y - 42, x + 30, y - 42], fill=shade(roof, -0.35), width=10)
    d.ellipse([x - 9, y - 75, x + 9, y - 57], fill=(255, 213, 79))
    d.line([x + 62, y - 30, x + 62, y - 74], fill=(93, 64, 55), width=5)
    d.polygon([(x + 62, y - 74), (x + 96, y - 66), (x + 62, y - 54)], fill=trim)
    w = max(132, d.textlength(label, font=font(27)) + 62)
    rr([x - w / 2, y - 106, x + w / 2, y - 60], (90, 53, 23), (255, 213, 79), 3, 10)
    d.ellipse([x - w / 2 + 10, y - 100, x - w / 2 + 44, y - 66], fill=(255, 243, 214),
              outline=(200, 155, 90), width=3)
    txt("✦", x - w / 2 + 27, y - 83, 24, shade(roof, -0.1), "mm")
    txt(label, x + 16, y - 83, 27, (255, 248, 225), "mm")

def parchment(x, y, w, h):
    rr([x + 6, y + 8, x + w + 6, y + h + 8], (0, 0, 0, 90), None, 1, 18)
    for i in range(8):
        f = i / 7
        col = (255, int(246 - 23 * f), int(220 - 42 * f))
        d.rectangle([x + 8, y + h * i / 8, x + w - 8, y + h * (i + 1) / 8 + 1], fill=col)
    rr([x, y, x + w, y + h], (255, 243, 214, 30), (109, 59, 18), 5, 18)
    rr([x + 10, y + 10, x + w - 10, y + h - 10], None, (200, 155, 90), 2, 14)
    d.rounded_rectangle([x - 8, y + 14, x + 10, y + h - 14], radius=8, fill=(141, 90, 43))
    d.rounded_rectangle([x + w - 10, y + 14, x + w + 8, y + h - 14], radius=8, fill=(141, 90, 43))

def bar(x, y, w, h, frac, col, label):
    rr([x, y, x + w, y + h], (27, 18, 11), (255, 213, 79), 2, 8)
    fw = max(h - 4, (w - 4) * frac)
    rr([x + 2, y + 2, x + 2 + fw, y + h - 2], shade(col, -0.22), None, 1, 7)
    rr([x + 2, y + 2, x + 2 + fw, y + 2 + (h - 4) * .55], shade(col, 0.25), None, 1, 7)
    txt(label, x + w / 2, y + h / 2, 17, (255, 255, 255), "mm")

# ---------- Judul ----------
txt("Ninja Desa: Jalan Elemen — Aset Orisinal v1.2.0", W / 2, 34, 44, (255, 213, 79), "ma")
txt("Semua gambar digambar prosedural sendiri: karakter, hewan, bangunan, ikon jurus, efek elemen",
    W / 2, 88, 25, (255, 248, 225), "ma")

# ---------- Panel desa ----------
x0, y0, w, h = 36, 132, 852, 470
sky(x0, y0, w, h)
d.polygon([(x0 + 90, y0 + h), (x0 + 360, y0 + h * .62), (x0 + 500, y0 + h * .62),
           (x0 + 780, y0 + h)], fill=(201, 168, 106))
for i in range(6):
    ry, rw = y0 + 318 + i * 27, 40 + i * 12
    d.ellipse([x0 + 430 - rw - 34, ry - 10, x0 + 430 - rw + 34, ry + 10], fill=(184, 155, 98))
    d.ellipse([x0 + 430 + rw - 34, ry - 10, x0 + 430 + rw + 34, ry + 10], fill=(184, 155, 98))
builds = [("Misi", (183, 28, 28)), ("Akademi", (21, 101, 192)), ("Toko", (239, 108, 0)),
          ("Arena", (106, 27, 154)), ("Hewan", (46, 125, 50)), ("Latihan", (0, 131, 143)),
          ("Markas", (173, 20, 87)), ("Perjalanan", (93, 64, 55)), ("Pandai Besi", (55, 71, 79)),
          ("Rumah Berburu", (51, 105, 30))]
for i, (lab, roof) in enumerate(builds):
    bx, by = x0 + 96 + (i % 5) * 166, y0 + 202 + (i // 5) * 172
    # Gambar bangunan di ubin terpisah lalu kecilkan agar papan nama
    # tidak bertumpuk di panel pratinjau (di game jaraknya lebih lebar).
    tile = Image.new("RGBA", (320, 270), (0, 0, 0, 0))
    _img, _d = img, d
    img, d = tile, ImageDraw.Draw(tile, "RGBA")
    building(160, 155, lab, roof, (255, 243, 214), shade(roof, 0.45))
    img, d = _img, _d
    tile = tile.resize((206, 174), Image.LANCZOS)
    img.paste(tile, (int(bx - 103), int(by - 100)), tile)
chibi(x0 + 426, y0 + 416, 0.66, 4)
pet(x0 + 500, y0 + 442, 0.62, 3, (255, 112, 67), (255, 248, 225), (191, 54, 12))
rr([x0 + 14, y0 + 12, x0 + 372, y0 + 92], (43, 26, 14, 230), (255, 213, 79), 3, 14)
txt("Raka  Lv.12", x0 + 96, y0 + 20, 25)
bar(x0 + 96, y0 + 50, 252, 17, .82, (229, 57, 53), "HP 410/500")
bar(x0 + 96, y0 + 70, 252, 15, .64, (30, 136, 229), "CP 128/200")
chibi(x0 + 54, y0 + 66, 0.34, 4)
txt("Desa isometrik: atap genteng, papan lambang, jalan batu", x0 + w / 2, y0 + h + 12, 23, (255, 213, 79), "ma")

# ---------- Panel pertarungan ----------
x0, y0, w, h = 912, 132, 852, 470
sky(x0, y0, w, h, arena=True)
for i in range(11):
    d.rectangle([x0 + i * 78, y0 + 96, x0 + i * 78 + 78, y0 + 132],
                fill=(198, 40, 40) if i % 2 == 0 else (255, 243, 224))
    d.polygon([(x0 + i * 78, y0 + 132), (x0 + i * 78 + 78, y0 + 132), (x0 + i * 78 + 39, y0 + 150)],
              fill=(158, 27, 27) if i % 2 == 0 else (232, 220, 196))
d.ellipse([x0 + 120, y0 + 356, x0 + w - 120, y0 + 452], fill=(138, 85, 39))
d.ellipse([x0 + 120, y0 + 356, x0 + w - 120, y0 + 452], outline=(200, 155, 90), width=4)
# aura api + efek
d.ellipse([x0 + 66, y0 + 206, x0 + 290, y0 + 430], fill=(255, 109, 0, 45),
          outline=(255, 109, 0, 170), width=6)
for i in range(8):
    a = i * math.pi / 4
    glyph(x0 + 178 + math.cos(a) * 112, y0 + 318 + math.sin(a) * 92, 14, 0, (255, 204, 128))
chibi(x0 + 178, y0 + 330, 1.05, 0, outfit=(198, 40, 40), hair=(183, 28, 28), pose=1)
pet(x0 + 92, y0 + 408, 0.8, 0, (255, 138, 101), (255, 243, 224), (216, 67, 21))
chibi(x0 + 682, y0 + 330, 1.05, 1, outfit=(21, 101, 192), hair=(38, 50, 56),
      band=(21, 101, 192), flip=-1, female=True)
pet(x0 + 762, y0 + 408, 0.8, 5, (186, 104, 200), (243, 229, 245), (106, 27, 154))
# efek air ke lawan
for i in range(-2, 3):
    bx = x0 + 682 + i * 40
    hh = 108 - abs(i) * 20
    d.polygon([(bx - 18, y0 + 438), (bx, y0 + 438 - hh), (bx + 18, y0 + 438)], fill=(129, 212, 250, 210))
    d.polygon([(bx - 7, y0 + 438), (bx, y0 + 438 - hh), (bx + 6, y0 + 438)], fill=(255, 255, 255, 230))
for i in range(9):
    glyph(x0 + 604 + (i * 37) % 170, y0 + 210 + (i * 29) % 110, 11, 1, (79, 195, 247))
# menu radial ikon jurus
cx, cy = x0 + 426, y0 + 286
d.ellipse([cx - 52, cy - 52, cx + 52, cy + 52], fill=(78, 42, 18, 235), outline=(255, 213, 79), width=4)
elem_icon(cx, cy, 36, 0)
badges = ["✸", "+", "⛨", "★", "✦", "✸", "+", "★"]
for i in range(8):
    a = -math.pi / 2 + i * math.pi / 4
    sx, sy = cx + math.cos(a) * 100, cy + math.sin(a) * 84
    d.ellipse([sx - 38, sy - 38, sx + 38, sy + 38], fill=(255, 243, 214),
              outline=(200, 155, 90), width=3)
    skill_icon(sx, sy - 8, 23, i % 5 if i < 5 else -1, i % 4, badges[i])
    txt("Jurus", sx, sy + 24, 15, (62, 39, 35), "ma")
rr([x0 + 14, y0 + 12, x0 + 340, y0 + 92], (43, 26, 14, 230), (255, 213, 79), 3, 14)
txt("Raka Lv.12", x0 + 96, y0 + 20, 24)
bar(x0 + 96, y0 + 50, 224, 17, .76, (229, 57, 53), "HP 380/500")
bar(x0 + 96, y0 + 70, 224, 15, .58, (30, 136, 229), "CP 116/200")
chibi(x0 + 54, y0 + 66, 0.34, 0, outfit=(198, 40, 40), hair=(183, 28, 28))
txt("Pertarungan: aura elemen, pose serang, ikon jurus khas", x0 + w / 2, y0 + h + 12, 23, (255, 213, 79), "ma")

# ---------- Lembar karakter per elemen ----------
x0, y0, w, h = 36, 660, 852, 470
parchment(x0, y0, w, h)
txt("Karakter per Elemen", x0 + w / 2, y0 + 24, 30,
    (78, 42, 18), "ma")
outfits = [(198, 40, 40), (21, 101, 192), (239, 108, 0), (109, 76, 65), (46, 125, 50)]
hairs = [(183, 28, 28), (38, 50, 56), (249, 168, 37), (78, 52, 46), (106, 27, 154)]
for i in range(5):
    cx = x0 + 96 + i * 166
    chibi(cx, y0 + 216, 1.02, i, outfit=outfits[i], hair=hairs[i],
          band=shade(outfits[i], -0.1), female=(i % 2 == 1), pose=1 if i == 0 else 0)
    elem_icon(cx, y0 + 322, 27, i)
    txt(ELEM[i][0], cx, y0 + 356, 25, (78, 42, 18), "ma")
txt("Ikon jurus: titik emas = tingkat, lencana = jenis", x0 + w / 2, y0 + 382, 23,
    (93, 64, 55), "ma")
for i in range(10):
    skill_icon(x0 + 76 + i * 78, y0 + 436, 24, i % 5 if i < 7 else -1, i % 4, badges[i % 8])

# ---------- Lembar hewan + ikon launcher ----------
x0, y0, w, h = 912, 660, 852, 470
parchment(x0, y0, w, h)
txt("Hewan Pendamping Orisinal", x0 + w / 2, y0 + 24, 29, (78, 42, 18), "ma")
pets = [("Kucing Bara", 0, (255, 138, 101), (255, 243, 224), (216, 67, 21)),
        ("Burung Sungai", 1, (79, 195, 247), (225, 245, 254), (2, 119, 189)),
        ("Katak Daun", 2, (129, 199, 132), (241, 248, 233), (51, 105, 30)),
        ("Rubah Senja", 3, (255, 112, 67), (255, 248, 225), (191, 54, 12)),
        ("Kura Gunung", 4, (161, 136, 127), (239, 235, 233), (78, 52, 46)),
        ("Naga Kecil Awan", 5, (186, 104, 200), (243, 229, 245), (106, 27, 154))]
for i, (name, kind, col, belly, acc) in enumerate(pets):
    cx, cy = x0 + 150 + (i % 3) * 276, y0 + 150 + (i // 3) * 168
    pet(cx, cy, 1.05, kind, col, belly, acc)
    txt(name, cx, cy + 58, 23, (78, 42, 18), "ma")
txt("Panel perkamen • tombol berkilau • bar HP/CP bersegmen", x0 + w / 2, y0 + h - 36, 23, (93, 64, 55), "ma")

txt("Ilustrasi pratinjau dari desain prosedural v1.2.0 (bukan tangkapan layar HP). "
    "Semua aset dibuat sendiri di proyek Ninja Desa.",
    W / 2, H - 26, 22, (188, 170, 164), "ma")

out = os.path.expanduser("~/workspace/your_files/ninja-desa-pratinjau-1.2.0.png")
os.makedirs(os.path.dirname(out), exist_ok=True)
img.save(out)
print(out, img.size)
