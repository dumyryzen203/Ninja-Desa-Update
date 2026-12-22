#!/usr/bin/env python3
"""Pratinjau v2.3.0 Ninja Desa: Atur Jurus Pertarungan 6 slot, desa
detail, karakter detail, pertarungan latar daerah.
Ilustrasi prosedural dari desain game (PIL), BUKAN tangkapan layar HP
dan bukan aset game lain.
Jalankan: python3 tools/make_preview_v23.py
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.expanduser("~/workspace/your_files")

def font(sz, bold=True):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else \
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p, sz)

def C(h):
    return tuple(int(h[i:i+2], 16) for i in (0, 2, 4))

def shade(h, f):
    r, g, b = C(h)
    if f >= 0:
        return tuple(int(v + (255 - v) * f) for v in (r, g, b))
    return tuple(int(v * (1 + f)) for v in (r, g, b))

def ell(d, box, **kw):
    x0, y0, x1, y1 = box
    d.ellipse([min(x0, x1), min(y0, y1), max(x0, x1), max(y0, y1)], **kw)

def center(d, txt, x, y, sz, col="3E2723", bold=True):
    d.text((x, y), txt, font=font(sz, bold), fill=C(col), anchor="mm")

def text(d, txt, x, y, sz, col="3E2723", bold=True):
    d.text((x, y), txt, font=font(sz, bold), fill=C(col))

def wrap(d, txt, x, y, maxw, sz, col="5D4037", bold=False):
    words, line, yy = txt.split(), "", y
    for w in words:
        t = (line + " " + w).strip()
        if d.textlength(t, font=font(sz, bold)) > maxw and line:
            d.text((x, yy), line, font=font(sz, bold), fill=C(col))
            yy += sz + 7
            line = w
        else:
            line = t
    if line:
        d.text((x, yy), line, font=font(sz, bold), fill=C(col))
    return yy

def label(d):
    d.rounded_rectangle([18, 676, 620, 712], 10, fill=(0, 0, 0))
    d.text((32, 684), "Ilustrasi prosedural desain game — bukan tangkapan layar HP",
           font=font(20, False), fill=(255, 255, 255))

def parchment(d, x, y, w, h):
    d.rounded_rectangle([x+6, y+8, x+w+6, y+h+8], 26, fill=(0, 0, 0))
    for i in range(8):
        t = i / 7
        col = tuple(int(a + (b - a) * t) for a, b in zip(C("FFF6DC"), C("F3DFB2")))
        d.rectangle([x+8, y + h*i/8, x+w-8, y + h*(i+1)/8 + 1], fill=col)
    d.rounded_rectangle([x, y, x+w, y+h], 26, outline=C("6D3B12"), width=5)
    d.rounded_rectangle([x+10, y+10, x+w-10, y+h-10], 20, outline=C("C89B5A"), width=2)
    for cx, cy in [(x+1, y+12), (x+1, y+h-12), (x+w-1, y+12), (x+w-1, y+h-12)]:
        ell(d,[cx-11, cy-11, cx+11, cy+11], fill=C("6D3B12"))

def card(d, x, y, w, h, sel=False, rarity="C89B5A"):
    d.rounded_rectangle([x+3, y+5, x+w+3, y+h+5], 18, fill=(120, 100, 80))
    d.rounded_rectangle([x, y, x+w, y+h], 18, fill=C("FFE082" if sel else "FFFBEB"))
    d.rounded_rectangle([x+4, y+h*0.55, x+w-4, y+h-4], 14,
                        fill=C("FFD54F" if sel else "F7E7C3"))
    d.polygon([(x+10, y+h-10), (x+w*0.42, y+8), (x+w*0.62, y+8), (x+w*0.3, y+h-10)],
              fill=(255, 255, 240))
    d.rounded_rectangle([x, y, x+w, y+h], 18,
                        outline=C("C62828" if sel else rarity), width=5 if sel else 4)
    for cx, cy in [(x+13, y+h-13), (x+w-13, y+h-13), (x+w-13, y+13)]:
        ell(d,[cx-4, cy-4, cx+4, cy+4], fill=C("C89B5A"))

def button(d, x, y, w, h, txt, col, sz=24):
    d.rounded_rectangle([x+3, y+5, x+w+3, y+h+5], 16, fill=(0, 0, 0))
    d.rounded_rectangle([x, y, x+w, y+h], 16, fill=C(col), outline=C("4E2A12"), width=3)
    d.rounded_rectangle([x+3, y+3, x+w-3, y+h*0.5], 14, fill=shade(col, 0.28))
    center(d, txt, x+w/2, y+h/2, sz, "FFFFFF")

def skill_icon(d, sid, cx, cy, s=1.0):
    cols = ["EF6C00", "29B6F6", "F9A825", "6D4C41", "43A047", "7B1FA2"]
    col = cols[sid % len(cols)]
    ell(d,[cx-34*s, cy-34*s, cx+34*s, cy+34*s], fill=C("FFF3D6"),
              outline=C(col), width=max(2, int(4*s)))
    ell(d,[cx-26*s, cy-26*s, cx+26*s, cy+26*s], fill=shade(col, 0.55))
    kind = sid % 6
    if kind == 0:  # api
        d.polygon([(cx, cy-26*s), (cx+18*s, cy+8*s), (cx+8*s, cy+24*s),
                   (cx-8*s, cy+24*s), (cx-18*s, cy+8*s)], fill=C(col))
        d.polygon([(cx, cy-8*s), (cx+9*s, cy+10*s), (cx, cy+20*s), (cx-9*s, cy+10*s)],
                  fill=C("FFD54F"))
    elif kind == 1:  # tetes air
        d.polygon([(cx, cy-28*s), (cx+17*s, cy+10*s), (cx-17*s, cy+10*s)], fill=C(col))
        ell(d,[cx-17*s, cy-4*s, cx+17*s, cy+26*s], fill=C(col))
        ell(d,[cx-10*s, cy+2*s, cx-2*s, cy+16*s], fill=(255, 255, 255))
    elif kind == 2:  # petir
        d.polygon([(cx+8*s, cy-28*s), (cx-14*s, cy+6*s), (cx-1*s, cy+6*s),
                   (cx-8*s, cy+28*s), (cx+16*s, cy-4*s), (cx+2*s, cy-4*s)], fill=C(col))
    elif kind == 3:  # batu
        d.polygon([(cx-22*s, cy+20*s), (cx-14*s, cy-16*s), (cx+8*s, cy-26*s),
                   (cx+24*s, cy+2*s), (cx+16*s, cy+20*s)], fill=C(col))
        d.polygon([(cx-14*s, cy-16*s), (cx+8*s, cy-26*s), (cx+2*s, cy+2*s),
                   (cx-8*s, cy+8*s)], fill=shade(col, 0.35))
    elif kind == 4:  # daun
        d.polygon([(cx-22*s, cy+22*s), (cx-16*s, cy-14*s), (cx+20*s, cy-24*s),
                   (cx+16*s, cy+12*s), (cx-8*s, cy+24*s)], fill=C(col))
        d.line([(cx-18*s, cy+20*s), (cx+16*s, cy-20*s)], fill=C("1B5E20"), width=int(4*s))
    else:  # pusaran bintang
        for i in range(8):
            a = i * math.pi / 4
            d.line([(cx, cy), (cx+math.cos(a)*26*s, cy+math.sin(a)*26*s)],
                   fill=C(col), width=int(5*s))
        ell(d,[cx-9*s, cy-9*s, cx+9*s, cy+9*s], fill=C("FFD54F"))

def chibi(d, x, y, s, gender, hair, outfit, band, trim, weapon="katana", facing=1):
    """Karakter chibi detail v2.3.0: rambut berlapis, iris, syal berumbai,
    jahitan kerah, lipatan, kantong, buku jari, tali sepatu, jimat bercahaya."""
    f = facing
    ell(d,[x-52*s, y+64*s, x+52*s, y+86*s], fill=(0, 0, 0))
    # Syal berkibar + rumbai + titik motif
    d.polygon([(x-8*s*f, y-30*s), (x-62*s*f, y-6*s), (x-68*s*f, y+18*s),
               (x-18*s*f, y+6*s)], fill=shade(trim, -0.18))
    d.polygon([(x-6*s*f, y-34*s), (x-50*s*f, y-18*s), (x-54*s*f, y+2*s),
               (x-14*s*f, y-2*s)], fill=C(trim))
    for i in range(4):
        fx = x - (58 - i*3)*s*f
        d.line([(fx, y+8*s), (fx-6*s*f, y+24*s)], fill=shade(trim, -0.25), width=int(3.5*s))
        ell(d,[x-(30+i*9)*s*f-2.6*s, y-19*s, x-(30+i*9)*s*f+2.6*s, y-13*s],
                  fill=(255, 255, 255))
    # Kaki + balutan bersilang + sepatu bertali
    d.line([(x-13*s, y+36*s), (x-22*s, y+68*s)], fill=C("37474F"), width=int(16*s))
    d.line([(x+14*s, y+36*s), (x+26*s*f, y+68*s)], fill=C("37474F"), width=int(16*s))
    d.line([(x-20*s, y+58*s), (x-24*s, y+68*s)], fill=C("ECEFF1"), width=int(13*s))
    d.line([(x+23*s*f, y+58*s), (x+26*s*f, y+68*s)], fill=C("ECEFF1"), width=int(13*s))
    d.line([(x-27*s, y+56*s), (x-17*s, y+68*s)], fill=C("B0BEC5"), width=int(3*s))
    d.line([(x-17*s, y+56*s), (x-27*s, y+68*s)], fill=C("B0BEC5"), width=int(3*s))
    for sx in (x-24*s, x+29*s*f):
        ell(d,[sx-17*s, y+66*s, sx+17*s, y+80*s], fill=C("263238"))
        d.line([(sx-16*s, y+78*s), (sx+16*s, y+78*s)], fill=C("4E342E"), width=int(4*s))
        d.line([(sx-8*s, y+68*s), (sx+8*s, y+74*s)], fill=C("FFF3D6"), width=int(3*s))
    # Badan berlapis
    d.polygon([(x-37*s, y+48*s), (x-29*s, y-24*s), (x+29*s, y-24*s), (x+37*s, y+48*s)],
              fill=shade(outfit, -0.30))
    d.polygon([(x-33*s, y+44*s), (x-26*s, y-22*s), (x+26*s, y-22*s), (x+33*s, y+44*s)],
              fill=C(outfit))
    d.polygon([(x+18*s, y-20*s), (x+33*s, y+44*s), (x+22*s, y+44*s), (x+12*s, y-6*s)],
              fill=shade(outfit, -0.22))
    d.polygon([(x-26*s, y-22*s), (x, y+8*s), (x+26*s, y-22*s), (x+14*s, y-22*s),
               (x, y-2*s), (x-14*s, y-22*s)], fill=shade(outfit, 0.22))
    d.polygon([(x-13*s, y-22*s), (x, y+4*s), (x+13*s, y-22*s)], fill=C("FFF3D6"))
    for i in range(4):  # jahitan kerah
        d.line([(x-(12-i*3)*s, y+(-19+i*6)*s), (x-(8-i*3)*s, y+(-17+i*6)*s)],
               fill=C(trim), width=int(3*s))
        d.line([(x+(12-i*3)*s, y+(-19+i*6)*s), (x+(8-i*3)*s, y+(-17+i*6)*s)],
               fill=C(trim), width=int(3*s))
    d.line([(x-20*s, y+8*s), (x-24*s, y+40*s)], fill=shade(outfit, -0.3), width=int(3.5*s))
    d.line([(x+20*s, y+8*s), (x+24*s, y+40*s)], fill=shade(outfit, -0.3), width=int(3.5*s))
    d.line([(x-33*s, y+42*s), (x+33*s, y+42*s)], fill=C(trim), width=int(4.5*s))
    # Pola dada + jimat bercahaya
    for i in range(3):
        d.arc([x-24*s+i*18*s, y+2*s, x-2*s+i*18*s, y+20*s], 0, 180,
              fill=C(trim), width=int(3.5*s))
    d.line([(x-14*s, y-18*s), (x, y+6*s)], fill=C("6D4C41"), width=int(3.5*s))
    d.line([(x+14*s, y-18*s), (x, y+6*s)], fill=C("6D4C41"), width=int(3.5*s))
    ell(d,[x-12*s, y+0*s, x+12*s, y+24*s], fill=C("FFF3C4"))
    ell(d,[x-8*s, y+4*s, x+8*s, y+20*s], fill=C(trim))
    ell(d,[x-5*s, y+6*s, x-1*s, y+12*s], fill=(255, 255, 255))
    # Ikat pinggang + kantong + gulungan
    d.line([(x-31*s, y+20*s), (x+31*s, y+20*s)], fill=C("4E342E"), width=int(11*s))
    d.line([(x-31*s, y+17*s), (x+31*s, y+17*s)], fill=C(trim), width=int(4*s))
    ell(d,[x-7*s, y+13*s, x+7*s, y+27*s], fill=C("FFD54F"))
    ell(d,[x-3.5*s, y+16.5*s, x+3.5*s, y+23.5*s], fill=C("8D6E00"))
    d.rectangle([x-34*s, y+24*s, x-14*s, y+48*s], fill=C("8D5A2B"))
    d.rectangle([x-34*s, y+24*s, x-14*s, y+32*s], fill=C("6D3B12"))
    ell(d,[x-27.5*s, y+32.5*s, x-20.5*s, y+39.5*s], fill=C("FFD54F"))
    ell(d,[x+18*s, y+17*s, x+34*s, y+43*s], fill=C("FFF3D6"))
    ell(d,[x+20*s, y+17*s, x+32*s, y+25*s], fill=C("E8DCC4"), outline=C("C89B5A"))
    d.line([(x+26*s, y+20*s), (x+26*s, y+40*s)], fill=C("C62828"), width=int(4*s))
    # Lengan + sarung tangan berbuku jari
    d.line([(x-24*s*f, y-12*s), (x-46*s*f, y+18*s)], fill=shade(outfit, -0.3), width=int(16*s))
    d.line([(x-38*s*f, y+4*s), (x-44*s*f, y+14*s)], fill=C(trim), width=int(5*s))
    ell(d,[x-59*s*f-11*s, y+10*s, x-37*s*f+11*s, y+32*s], fill=C("37474F"))
    hx, hy = x+54*s*f, y+13*s
    d.line([(x+24*s*f, y-12*s), (hx, hy)], fill=C(outfit), width=int(16*s))
    d.line([(x+42*s*f, y+4*s), (hx, hy)], fill=C("B0BEC5"), width=int(13*s))
    ell(d,[hx-12*s, hy-12*s, hx+12*s, hy+12*s], fill=C("37474F"))
    for i in range(3):
        kx = hx + (i-1)*7*s*f
        ell(d,[kx-3.6*s, hy-11.6*s, kx+3.6*s, hy-4.4*s], fill=C("90A4AE"))
    # Senjata detail
    if weapon == "katana":
        d.polygon([(hx+6*s*f, hy-4*s), (hx+78*s*f, hy-58*s), (hx+16*s*f, hy+10*s)],
                  fill=C("ECEFF1"))
        d.polygon([(hx+10*s*f, hy+2*s), (hx+78*s*f, hy-58*s), (hx+16*s*f, hy+10*s)],
                  fill=C("B0BEC5"))
        d.line([(hx-4*s*f, hy+4*s), (hx+12*s*f, hy-6*s)], fill=C("5D4037"), width=int(8*s))
        ell(d,[hx+2*s*f-7*s, hy-9*s, hx+2*s*f+7*s, hy+5*s], outline=C("FFD54F"),
                  width=int(4*s))
    elif weapon == "sabit":
        d.line([(hx, hy), (hx+40*s*f, hy-50*s)], fill=C("5D4037"), width=int(8*s))
        d.polygon([(hx+34*s*f, hy-56*s), (hx+86*s*f, hy-78*s), (hx+92*s*f, hy-40*s),
                   (hx+52*s*f, hy-34*s)], fill=C("CFD8DC"))
        d.polygon([(hx+40*s*f, hy-52*s), (hx+86*s*f, hy-78*s), (hx+60*s*f, hy-40*s)],
                  fill=C("ECEFF1"))
    else:  # tongkat segel
        d.line([(hx, hy+34*s), (hx+30*s*f, hy-64*s)], fill=C("8D5A2B"), width=int(9*s))
        ell(d,[hx+14*s*f, hy-84*s, hx+48*s*f, hy-50*s], fill=C("FFF3D6"),
                  outline=C("FFD54F"), width=int(5*s))
        for i, col in enumerate(["EF6C00", "29B6F6", "F9A825", "6D4C41", "43A047"]):
            a = i * 2 * math.pi / 5
            gx = hx + 31*s*f + math.cos(a)*11*s
            gy = hy - 67*s + math.sin(a)*11*s
            ell(d,[gx-5*s, gy-5*s, gx+5*s, gy+5*s], fill=C(col))
    # Kepala
    if gender == 1:
        ell(d,[x-67*s*f, y-100*s, x-33*s*f, y-24*s], fill=C(hair))
        ell(d,[x-63*s*f, y-78*s, x-45*s*f, y-26*s], fill=shade(hair, 0.25))
    ell(d,[x-55*s, y-66*s, x-35*s, y-46*s], fill=C("FFCC99"))
    ell(d,[x+35*s, y-66*s, x+55*s, y-46*s], fill=C("FFCC99"))
    ell(d,[x-49.5*s, y-60.5*s, x-40.5*s, y-49.5*s], fill=C("E8A87C"))
    ell(d,[x+40.5*s, y-60.5*s, x+49.5*s, y-49.5*s], fill=C("E8A87C"))
    ell(d,[x-47*s, y-109*s, x+47*s, y-15*s], fill=C("FFCC99"))
    ell(d,[x-34*s, y-46*s, x+34*s, y-14*s], fill=C("FFD9B0"))
    # Rambut berlapis
    if gender == 1:
        ell(d,[x-53*s, y-114*s, x+53*s, y-28*s], fill=C(hair))
        ell(d,[x-43*s, y-99*s, x+43*s, y-13*s], fill=C("FFCC99"))
        ell(d,[x-47*s, y-112*s, x+47*s, y-66*s], fill=C(hair))
        for i in range(-2, 3):
            ell(d,[x+(i*18-13)*s, y-90*s, x+(i*18+13)*s, y-66*s], fill=C(hair))
        ell(d,[x-38*s, y-107*s, x+2*s, y-89*s], fill=shade(hair, 0.35))
        ell(d,[x+28*s*f, y-112*s, x+56*s*f, y-84*s], fill=C(hair))
        d.polygon([(x+42*s*f, y-104*s), (x+64*s*f, y-118*s), (x+62*s*f, y-94*s)], fill=C(trim))
        d.polygon([(x+42*s*f, y-104*s), (x+58*s*f, y-86*s), (x+38*s*f, y-88*s)],
                  fill=shade(trim, -0.2))
        ell(d,[x+36*s*f, y-110*s, x+48*s*f, y-98*s], fill=C("FFD54F"))
    else:
        spike = [118, 136, 128, 140, 116]
        for i in range(-2, 3):
            d.polygon([(x+(i*17-14)*s, y-90*s), (x+(i*19+(4 if i == 0 else 0))*s,
                       y-spike[i+2]*s), (x+(i*17+16)*s, y-88*s)], fill=C(hair))
            d.polygon([(x+(i*17-6)*s, y-94*s), (x+i*19*s, y-(spike[i+2]-12)*s),
                       (x+(i*17+6)*s, y-92*s)], fill=shade(hair, 0.30))
        ell(d,[x-47*s, y-110*s, x+47*s, y-70*s], fill=C(hair))
        ell(d,[x-35*s, y-108*s, x+3*s, y-92*s], fill=shade(hair, 0.35))
    for sx, ex2 in [(-40, -46), (40, 46)]:  # helai lepas
        d.line([(x+sx*s, y-82*s), (x+ex2*s, y-48*s)], fill=shade(hair, 0.18), width=int(5*s))
    # Ikat kepala detail
    d.line([(x-44*s, y-74*s), (x-68*s*f, y-34*s)], fill=C(band), width=int(9*s))
    d.line([(x-42*s, y-68*s), (x-60*s*f, y-26*s)], fill=shade(band, -0.25), width=int(7*s))
    d.rectangle([x-48*s, y-90*s, x+48*s, y-66*s], fill=C(band))
    d.line([(x-46*s, y-87*s), (x+46*s, y-87*s)], fill=shade(band, 0.35), width=int(4*s))
    d.rectangle([x-17*s, y-88*s, x+17*s, y-68*s], fill=C("CFD8DC"),
                        outline=C("78909C"), width=max(1, int(2.5*s)))
    d.line([(x-15*s, y-84*s), (x+15*s, y-84*s)], fill=(255, 255, 255), width=int(2.5*s))
    skill_icon(d, 4, x, y-78*s, 0.24*s)
    # Wajah: alis, mata beriris elemen, bulu mata, hidung, mulut, pipi
    ex = 7*s*f
    d.line([(x-23*s+ex, y-60*s), (x-8*s+ex, y-62*s)], fill=C("4E342E"), width=int(4*s))
    d.line([(x+8*s+ex, y-62*s), (x+23*s+ex, y-60*s)], fill=C("4E342E"), width=int(4*s))
    for cx in (x-16*s+ex, x+16*s+ex):
        ell(d,[cx-8*s, y-59*s, cx+8*s, y-37*s], fill=(255, 255, 255))
        ell(d,[cx-6*s, y-57.5*s, cx+6*s, y-38.5*s], fill=C(trim))
        ell(d,[cx-3.6*s, y-54.5*s, cx+3.6*s, y-41.5*s], fill=C("263238"))
        ell(d,[cx-4.6*s, y-54.6*s, cx+0.6*s, y-49.4*s], fill=(255, 255, 255))
        ell(d,[cx+1.4*s, y-44.6*s, cx+4.6*s, y-41.4*s], fill=C("B3E5FC"))
    if gender == 1:
        d.line([(x-23*s+ex, y-54*s), (x-27*s+ex, y-58*s)], fill=C("263238"), width=int(3.5*s))
        d.line([(x+23*s+ex, y-54*s), (x+27*s+ex, y-58*s)], fill=C("263238"), width=int(3.5*s))
    d.line([(x+ex, y-42*s), (x-2*s+ex, y-36*s)], fill=C("D89A62"), width=int(3*s))
    d.arc([x-11*s+ex, y-44*s, x+11*s+ex, y-24*s], 20, 160, fill=C("8D5524"),
          width=int(4*s))
    ell(d,[x-40*s, y-42*s, x-22*s, y-30*s], fill=C("FFAB91"))
    ell(d,[x+22*s, y-42*s, x+40*s, y-30*s], fill=C("FFAB91"))

def sky(d, arena=False):
    for i in range(16):
        t = i / 15
        top, bot = C("241447"), C("FF7E47" if arena else "FF9E57")
        col = tuple(int(a + (b - a) * t) for a, b in zip(top, bot))
        d.rectangle([0, i*27, 1280, (i+1)*27+1], fill=col)
    for i in range(36):
        sx, sy = (i*173) % 1280, 18 + (i*47) % 130
        r = 2.6 if i % 3 == 0 else 1.6
        ell(d,[sx-r, sy-r, sx+r, sy+r], fill=C("FFF8E1"))
    ell(d,[999, 32, 1171, 204], fill=C("FFD54F"))
    ell(d,[1027, 60, 1143, 176], fill=C("FFECB3"))
    for cx, cy, s in [(220, 84, 1), (620, 58, 0.75), (900, 150, 0.6)]:
        ell(d,[cx-72*s, cy-24*s, cx+72*s, cy+24*s], fill=C("FFF3E0"))
        ell(d,[cx-40*s, cy-36*s, cx+48*s, cy+8*s], fill=C("FFF8E1"))
    for i in range(5):  # burung
        bx, by = 300 + i*150, 120 + (i % 3)*34
        d.line([(bx-13, by), (bx, by-6)], fill=C("2B1A3E"), width=3)
        d.line([(bx, by-6), (bx+13, by)], fill=C("2B1A3E"), width=3)
    d.polygon([(-40, 432), (230, 238), (500, 432)], fill=C("46538A"))
    d.polygon([(196, 266), (230, 238), (266, 268), (246, 258), (230, 274), (214, 256)],
              fill=C("F3E9FF"))
    d.polygon([(720, 432), (1030, 212), (1330, 432)], fill=C("3E4A7A"))
    d.polygon([(992, 244), (1030, 212), (1070, 246), (1048, 236), (1030, 254), (1012, 234)],
              fill=C("F3E9FF"))
    d.polygon([(300, 432), (560, 318), (830, 432)], fill=C("5A6B4F"))
    for i in range(7):
        hx, hy = 330 + i*96, 404 - (i % 2)*16
        d.rectangle([hx, hy, hx+58, hy+30], fill=C("4A3550"))
        d.polygon([(hx-8, hy+2), (hx+29, hy-24), (hx+66, hy+2)], fill=C("33253F"))
        d.rectangle([hx+12, hy+10, hx+22, hy+20], fill=C("FFD54F"))
        d.rectangle([hx+36, hy+10, hx+46, hy+20], fill=C("FFD54F"))
    # Pagoda
    for i in range(4):
        w, x, y = 156 - i*27, 64 + i*13.5, 402 - i*62
        d.rounded_rectangle([x+20, y-44, x+w-20, y+2], 6,
                            fill=C("F6E7C8" if i % 2 == 0 else "EFDCB4"))
        d.rounded_rectangle([x+w/2-13, y-36, x+w/2+13, y-6], 4, fill=C("FFC95E"))
        d.polygon([(x-12, y-40), (x+w/2, y-82), (x+w+12, y-40), (x+w-6, y-30), (x+6, y-30)],
                  fill=C("8E2424"))
        d.polygon([(x+8, y-44), (x+w/2, y-78), (x+w-8, y-44)], fill=C("B23A3A"))
    ell(d,[133, 119, 151, 137], fill=C("FFD54F"))
    d.rectangle([0, 430, 1280, 720], fill=C("7A4A21" if arena else "55702F"))
    d.rectangle([0, 430, 1280, 456], fill=C("96602C" if arena else "6E8C40"))
    if not arena:
        for i in range(46):
            gx, gy = (i*113) % 1260 + 10, 468 + (i*61) % 230
            d.line([(gx, gy), (gx-5, gy-14)], fill=C("7FA653"), width=3)
            d.line([(gx+6, gy), (gx+11, gy-12)], fill=C("8FB45E"), width=3)
            if i % 5 == 0:
                ell(d,[gx+11, gy-13, gx+21, gy-3],
                          fill=C(["F48FB1", "FFD54F", "FFFFFF"][i % 3]))
        for i in range(22):  # kelopak sakura
            px, py = (i*173) % 1280, 180 + (i*61) % 430
            ell(d,[px-7, py-4.5, px+7, py+4.5], fill=C("F8BBD0"))
            ell(d,[px-5.5, py-4.5, px+1.5, py+0.5], fill=C("FCE4EC"))

def tree(d, x, y, s, leaf):
    ell(d,[x-44*s, y-5*s, x+44*s, y+13*s], fill=(60, 70, 40))
    d.line([(x, y), (x-6*s, y-92*s)], fill=C("5D4037"), width=int(17*s))
    d.line([(x-4*s, y-8*s), (x-8*s, y-70*s)], fill=C("795548"), width=int(5*s))
    d.line([(x-4*s, y-58*s), (x-44*s, y-104*s)], fill=C("5D4037"), width=int(10*s))
    d.line([(x-4*s, y-70*s), (x+40*s, y-118*s)], fill=C("5D4037"), width=int(10*s))
    for cx, cy, r, f in [(-46, -118, 42, -0.12), (44, -128, 46, 0), (0, -158, 56, 0.10),
                          (-20, -176, 30, 0.22)]:
        ell(d,[x+(cx-r)*s, y+(cy-r)*s, x+(cx+r)*s, y+(cy+r)*s], fill=shade(leaf, f))
    for i in range(14):
        lx, ly = x + ((i*41) % 116 - 58)*s, y - (104 + (i*29) % 86)*s
        ell(d,[lx-10*s, ly-7*s, lx+10*s, ly+7*s],
                  fill=shade(leaf, [0.32, 0.14, -0.08][i % 3]))
    for i in range(7):
        fx, fy = x + ((i*37) % 90 - 45)*s, y - (112 + (i*23) % 70)*s
        ell(d,[fx-6*s, fy-6*s, fx+6*s, fy+6*s], fill=C("F48FB1"))

def building(d, x, y, label_txt, roof, wall, trim):
    ell(d,[x-104, y+78, x+104, y+114], fill=(60, 70, 40))
    d.polygon([(x-84, y+62), (x, y+98), (x+84, y+62), (x+84, y+78), (x, y+112),
               (x-84, y+78)], fill=C("8D8D84"))
    for i in range(5):
        ell(d,[x-73+i*30, y+75-abs(i-2)*-4, x-47+i*30, y+89-abs(i-2)*-4],
                  fill=C("75756C"))
    d.line([(x-44, y+76), (x-30, y+88)], fill=C("5A5A52"), width=3)
    d.line([(x+26, y+84), (x+42, y+74)], fill=C("5A5A52"), width=3)
    d.polygon([(x-78, y), (x, y+34), (x, y+94), (x-78, y+60)], fill=C(wall))
    d.polygon([(x, y+34), (x+78, y), (x+78, y+60), (x, y+94)], fill=shade(wall, -0.16))
    for i in range(1, 4):  # papan dinding
        d.line([(x-78+i*19, y+8+i*8), (x-78+i*19, y+52+i*8)], fill=shade(wall, -0.25), width=3)
        d.line([(x+i*19, y+42-i*8), (x+i*19, y+86-i*8)], fill=shade(wall, -0.32), width=3)
    for bx in (x-78, x, x+78):
        d.line([(bx, y+2 if bx != x else y+34), (bx, y+60 if bx != x else y+94)],
               fill=C("8D5A2B"), width=7)
    d.line([(x-78, y+30), (x, y+62)], fill=C("8D5A2B"), width=5)
    d.line([(x, y+62), (x+78, y+30)], fill=C("79502A"), width=5)
    for wx in (x-52, x+40):  # jendela menyala
        ell(d,[wx-24, y+12, wx+24, y+56], fill=C("FFE9A8"))
        d.rounded_rectangle([wx-15, y+20, wx+15, y+50], 4, fill=C("8D5A2B"))
        d.rounded_rectangle([wx-11, y+24, wx+11, y+46], 3, fill=C("FFE9A8"))
        d.line([(wx, y+24), (wx, y+46)], fill=C("8D5A2B"), width=3)
        d.line([(wx-11, y+35), (wx+11, y+35)], fill=C("8D5A2B"), width=3)
    d.rounded_rectangle([x-21, y+42, x+21, y+94], 5, fill=C("5D4037"))
    d.rounded_rectangle([x-21, y+42, x+21, y+60], 5, fill=C(trim))
    d.line([(x-7, y+42), (x-7, y+60)], fill=shade(trim, -0.3), width=3)
    d.line([(x+7, y+42), (x+7, y+60)], fill=shade(trim, -0.3), width=3)
    ell(d,[x+9, y+70, x+17, y+78], fill=C("FFD54F"))
    # Lampion pintu + pot bunga + tangga
    ell(d,[x+20, y+30, x+56, y+74], fill=C("FFB74D"))
    ell(d,[x+27, y+36, x+49, y+68], fill=C("FF7043"))
    ell(d,[x+32, y+42, x+44, y+62], fill=C("FFD54F"))
    d.polygon([(x-52, y+84), (x-34, y+84), (x-38, y+100), (x-48, y+100)], fill=C("B5533C"))
    ell(d,[x-56, y+70, x-40, y+86], fill=C("43A047"))
    ell(d,[x-46, y+68, x-30, y+84], fill=C("66BB6A"))
    ell(d,[x-48, y+67, x-38, y+77], fill=C("F48FB1"))
    d.rounded_rectangle([x-28, y+94, x+28, y+103], 3, fill=C("A1887F"))
    d.rounded_rectangle([x-34, y+103, x+34, y+112], 3, fill=C("8D7B6B"))
    # Atap genteng berbaris
    d.polygon([(x-100, y+8), (x, y-58), (x+100, y+8), (x, y+46)], fill=shade(roof, -0.28))
    d.polygon([(x-96, y+2), (x, y-60), (x+96, y+2), (x, y+40)], fill=C(roof))
    d.polygon([(x-96, y+2), (x, y-60), (x, y+40)], fill=shade(roof, 0.18))
    for i in range(1, 4):
        f = i / 4
        d.line([(x-96+96*f, y+2-62*f+40*f), (x+96-96*f, y+2-62*f+40*f)],
               fill=shade(roof, -0.22), width=3)
        d.line([(x-96*(1-f), y+2+38*f), (x+96*(1-f), y+2+38*f)],
               fill=shade(roof, -0.18), width=3)
    for i in range(-3, 4):
        if i:
            d.line([(x+i*13, y-48+abs(i)*4), (x+i*26, y+16)], fill=shade(roof, -0.16), width=3)
    d.line([(x-30, y-42), (x+30, y-42)], fill=shade(roof, -0.35), width=10)
    for i in range(-2, 3):
        ell(d,[x+i*13-4.5, y-46.5, x+i*13+4.5, y-37.5], fill=shade(roof, 0.22))
    ell(d,[x-42, y-52, x-26, y-36], fill=C(trim))
    ell(d,[x+26, y-52, x+42, y-36], fill=C(trim))
    ell(d,[x-9, y-75, x+9, y-57], fill=C("FFD54F"))
    d.line([(x+62, y-30), (x+62, y-74)], fill=C("5D4037"), width=5)
    d.polygon([(x+62, y-74), (x+96, y-66), (x+62, y-54)], fill=C(trim))
    # Papan nama berukir
    w = max(132, d.textlength(label_txt, font=font(27)) + 62)
    d.rounded_rectangle([x-w/2+3, y-101, x+w/2+3, y-55], 12, fill=(0, 0, 0))
    d.rounded_rectangle([x-w/2, y-106, x+w/2, y-60], 12, fill=C("5A3517"),
                        outline=C("FFD54F"), width=3)
    d.rounded_rectangle([x-w/2+4, y-102, x+w/2-4, y-85], 8, fill=C("7A4A21"))
    ell(d,[x-w/2+10, y-100, x-w/2+44, y-66], fill=C("FFF3D6"), outline=C("C89B5A"), width=2)
    skill_icon(d, len(label_txt), x-w/2+27, y-83, 0.42)
    for cx, cy in [(x-w/2+8, y-98), (x+w/2-8, y-98), (x-w/2+8, y-68), (x+w/2-8, y-68)]:
        ell(d,[cx-3.5, cy-3.5, cx+3.5, cy+3.5], fill=C("FFD54F"))
    center(d, label_txt, x+17, y-82, 27, "000000")
    center(d, label_txt, x+16, y-83, 27, "FFF8E1")
    d.line([(x-30, y-60), (x-18, y-42)], fill=C("5D4037"), width=4)
    d.line([(x+30, y-60), (x+18, y-42)], fill=C("5D4037"), width=4)

# ---------- 1. Atur Jurus ----------
img = Image.new("RGB", (1280, 720), C("241447"))
d = ImageDraw.Draw(img)
sky(d)
parchment(d, 50, 36, 1180, 648)
text(d, "Atur Jurus Pertarungan", 92, 66, 42, "4E2A12")
text(d, "Emas 125.000", 826, 66, 24, "6D4C41")
text(d, "Token 25.000", 826, 96, 24, "6D4C41")
button(d, 1060, 58, 140, 58, "✕ Tutup", "8E2424")
text(d, "Ketuk slot, lalu ketuk jurus untuk memasangnya. Hanya 6 jurus ini yang tampil saat bertarung.",
     84, 122, 23, "5D4037", False)
slots = [("Hantaman Langit…", 38, "Lv.5 • 90 CP • Alam 50"),
         ("Benteng Cermin…", 39, "Lv.4 • 70 CP • Alam 35"),
         ("Segel Rantai…", 41, "Lv.5 • 85 CP • Alam 60"),
         ("Naga Bara Desa", 3, "Lv.5 • 60 CP • Tunggu 5"),
         ("Napas Pemulihan", 23, "Lv.5 • 26 CP • Tunggu 4"),
         (None, -1, "")]
for i, (name, sid, sub) in enumerate(slots):
    x, y, w, h = 84 + i*186, 146, 176, 128
    card(d, x, y, w, h, sel=(i == 5), rarity="AB47BC" if sid >= 38 else "C89B5A")
    center(d, f"SLOT {i+1}", x+w/2, y+24, 20, "C62828" if i == 5 else "6D4C41")
    if name:
        skill_icon(d, sid, x+w/2, y+62, 0.82)
        center(d, name, x+w/2, y+102, 17)
        center(d, sub, x+w/2, y+122, 13, "1565C0")
    else:
        center(d, "— kosong —", x+w/2, y+66, 24, "BCAAA4")
        center(d, "ketuk jurus di bawah", x+w/2, y+96, 17, "8D6E63", False)
text(d, "Jurus yang kamu miliki (18) — terpasang 5/6", 84, 292, 21, "4E2A12")
owned = [("Semburan Bara", 0, "Lv.5 • Elemen Api", None),
         ("Lingkaran Api", 1, "Lv.5 • Elemen Api", None),
         ("Hujan Meteor Kecil", 2, "Lv.4 • Elemen Api", None),
         ("Naga Bara Desa", 3, "Lv.5 • Elemen Api", 4),
         ("Lempar Kunai", 20, "Lv.5 • Jurus umum", None),
         ("Racun Hutan", 21, "Lv.3 • Jurus umum", None),
         ("Klon Bayangan", 22, "Lv.4 • Jurus umum", None),
         ("Napas Pemulihan", 23, "Lv.5 • Jurus umum", 5)]
for i, (name, sid, sub, in_slot) in enumerate(owned):
    x, y, w, h = 84 + (i % 4)*174, 298 + (i//4)*148, 164, 138
    card(d, x, y, w, h, sel=(sid == 41))
    skill_icon(d, sid, x+w/2, y+50, 0.88)
    center(d, name, x+w/2, y+98, 18)
    center(d, sub, x+w/2, y+120, 15, "6D4C41", False)
    if in_slot:
        d.rounded_rectangle([x+8, y+8, x+82, y+38], 8, fill=C("2E7D32"))
        center(d, f"Slot {in_slot} ✓", x+45, y+23, 17, "FFFFFF")
    ell(d,[x+w-43, y+5, x+w-5, y+43], fill=C("1565C0"))
    center(d, "i", x+w-24, y+24, 24, "FFFFFF")
# Detail kanan
dx, dy, dw, dh = 804, 298, 386, 304
d.rounded_rectangle([dx, dy, dx+dw, dy+dh], 16, fill=C("FFFBEB"),
                    outline=C("6A1B9A"), width=3)
card(d, dx+12, dy+10, dw-24, 128, rarity="AB47BC")
skill_icon(d, 41, dx+dw/2, dy+72, 1.45)
center(d, "Segel Rantai Waktu Desa", dx+dw/2, dy+168, 27)
center(d, "Pengendali Alur • Lv.5/5 • 85 CP • Alam 60", dx+dw/2, dy+196, 17, "6A1B9A")
wrap(d, "Kekuatan 300. Musuh kehilangan 1 giliran; jurus di atas 35 CP terkunci 6 giliran.",
     dx+22, dy+216, dw-44, 19)
button(d, dx+12, dy+dh-54, 176, 46, "Di Slot 3 ✓", "2E7D32")
button(d, dx+198, dy+dh-54, 84, 46, "▶ Lihat", "6A1B9A", 19)
button(d, dx+292, dy+dh-54, 82, 46, "Latihan", "1565C0", 19)
button(d, 84, 616, 300, 54, "✦ Isi Otomatis Terkuat", "2E7D32")
button(d, 398, 616, 300, 54, "Kosongkan Slot 6", "8E2424")
button(d, 804, 616, 386, 54, "✓ Selesai — Kembali", "1565C0")
label(d)
img.save(os.path.join(OUT, "ninja-desa-atur-jurus-2.3.0.png"))

# ---------- 2. Desa detail ----------
img = Image.new("RGB", (1280, 720), C("241447"))
d = ImageDraw.Draw(img)
sky(d)
d.polygon([(120, 720), (560, 430), (760, 430), (1180, 720)], fill=C("C9A86A"))
for i in range(7):
    ry, rw = 462 + i*38, 46 + i*13
    for cx in (640-rw, 640+rw, 640):
        ell(d,[cx-34-i*5, ry-11-i, cx+34+i*5, ry+11+i], fill=C("D8BC7E"))
for i in range(18):
    gx, gy = 180 + (i*67) % 920, 470 + (i*43) % 220
    d.line([(gx, gy), (gx+16, gy+7)], fill=C("9C7B4A"), width=3)
tree(d, 118, 420, 0.85, "2E6B34"); tree(d, 1168, 420, 0.85, "7A4A8C")
tree(d, 330, 372, 0.62, "F48FB1"); tree(d, 950, 372, 0.62, "F8BBD0")
for i in range(7):
    fx = 300 + i*113
    fy = 402 - math.sin(i/6*math.pi)*26
    d.polygon([(fx, fy), (fx+34, fy), (fx+17, fy+30)],
              fill=C(["EF6C00", "29B6F6", "F9A825", "6D4C41", "43A047"][i % 5]))
d.line([(286, 396), (994, 396)], fill=C("6D4C41"), width=3)
buildings = [(215, 315, "Misi", "C62828", "FFF3D6", "EF6C00"),
             (430, 262, "Akademi", "1565C0", "E3F2FD", "29B6F6"),
             (650, 295, "Toko", "EF6C00", "FFF8E1", "F9A825"),
             (870, 262, "Arena", "6A1B9A", "F3E5F5", "AB47BC"),
             (1085, 315, "Hewan", "2E7D32", "E8F5E9", "43A047"),
             (215, 512, "Latihan", "00838F", "E0F7FA", "26C6DA"),
             (430, 470, "Markas", "AD1457", "FCE4EC", "F48FB1"),
             (870, 470, "Pandai Besi", "455A64", "ECEFF1", "FF7043"),
             (1085, 512, "Rumah Berburu", "33691E", "F1F8E9", "8BC34A")]
for bx, by, nm, roof, wall, trim in buildings:
    building(d, bx, by, nm, roof, wall, trim)
chibi(d, 640, 618, 0.8, 1, "263238", "1565C0", "C62828", "EF6C00")
# Bar atas + event + menu
d.rounded_rectangle([16, 14, 536, 118], 18, fill=C("2B1A0E"), outline=C("FFD54F"), width=3)
ell(d,[30, 24, 114, 108], fill=C("FFF3D6"))
chibi(d, 72, 92, 0.42, 1, "263238", "1565C0", "C62828", "EF6C00")
text(d, "Raka Lv.100 Genin", 128, 30, 24, "FFF8E1")
d.rounded_rectangle([128, 58, 508, 78], 9, fill=C("1B120B"), outline=C("FFD54F"), width=2)
d.rounded_rectangle([130, 60, 470, 76], 8, fill=C("E53935"))
center(d, "HP 2130/2130", 318, 68, 17, "FFFFFF")
d.rounded_rectangle([128, 84, 508, 102], 9, fill=C("1B120B"), outline=C("FFD54F"), width=2)
d.rounded_rectangle([130, 86, 420, 100], 7, fill=C("1E88E5"))
center(d, "CP 1190/1190", 318, 93, 16, "FFFFFF")
d.rounded_rectangle([438, 14, 842, 90], 18, fill=C("4A148C"), outline=C("FFD54F"), width=3)
center(d, "Acara Terbatas", 640, 42, 27, "FFF8E1")
center(d, "BUKA • tutup 30 Desember 2026", 640, 70, 20, "A5D6A7")
d.rounded_rectangle([880, 14, 1264, 78], 18, fill=C("2B1A0E"), outline=C("FFD54F"), width=3)
ell(d,[905, 29, 939, 63], fill=C("FFC107")); text(d, "125.000", 948, 34, 30, "FFECB3")
ell(d,[1075, 29, 1109, 63], fill=C("BA68C8")); text(d, "25.000", 1118, 34, 30, "E1BEE7")
for cy, txt, col in [(190, "Tas", "4E2A12"), (294, "Atur", "4E2A12")]:
    ell(d,[14, cy-44, 102, cy+44], fill=C(col))
    center(d, txt, 58, cy, 24, "FFD54F")
ell(d,[12, 352, 104, 444], fill=C("6A1B9A"), outline=C("FFD54F"), width=3)
skill_icon(d, 38, 58, 384, 0.62)
center(d, "Atur Jurus", 58, 424, 14, "FFFFFF")
for cy, txt, col in [(190, "Sembuh", "2E7D32"), (294, "PvP", "6A1B9A")]:
    ell(d,[1178, cy-44, 1266, cy+44], fill=C(col))
    center(d, txt, 1222, cy, 18 if txt == "Sembuh" else 23, "FFFFFF")
ell(d,[594, 630, 686, 722], fill=C("C62828"), outline=C("FFD54F"), width=4)
center(d, "MISI", 640, 678, 26, "FFFFFF")
for i, nm in enumerate(["Jurus", "Toko", "Tas", "Hewan", "Profil", "Klan"]):
    bx = 150 + i*118 if i < 3 else 812 + (i-3)*118
    d.rounded_rectangle([bx, 636, bx+106, 692], 14, fill=C("4E2A12"),
                        outline=C("FFD54F"), width=2)
    skill_icon(d, i, bx+24, 664, 0.45)
    text(d, nm, bx+40, 654, 18, "FFD54F")
label(d)
img.save(os.path.join(OUT, "ninja-desa-desa-detail-2.3.0.png"))

# ---------- 3. Karakter detail ----------
img = Image.new("RGB", (1280, 720), C("241447"))
d = ImageDraw.Draw(img)
sky(d)
parchment(d, 50, 36, 1180, 648)
text(d, "Karakter Lebih Detail", 92, 66, 42, "4E2A12")
text(d, "Rambut berlapis • iris elemen • syal berumbai • jahitan baju • jimat bercahaya",
     92, 116, 23, "5D4037", False)
chars = [(270, 430, 1.65, 1, "263238", "AD1457", "C62828", "EF6C00", "katana",
          "Jubah Sakura + Katana"),
         (640, 430, 1.65, 0, "4E342E", "263238", "212121", "78909C", "sabit",
          "Jubah Anbu + Sabit"),
         (1010, 430, 1.65, 0, "B71C1C", "FFF8E1", "FFD54F", "F9A825", "tongkat",
          "Jubah Kage + Tongkat Segel")]
for cx, cy, s, g, hair, outfit, band, trim, wpn, nm in chars:
    ell(d,[cx-150, cy+96, cx+150, cy+150], fill=C("E8DCC4"), outline=C("C89B5A"), width=3)
    chibi(d, cx, cy, s, g, hair, outfit, band, trim, wpn)
    center(d, nm, cx, 640, 23)
label(d)
img.save(os.path.join(OUT, "ninja-desa-karakter-detail-2.3.0.png"))

# ---------- 4. Pertarungan latar daerah ----------
img = Image.new("RGB", (1280, 720), C("241447"))
d = ImageDraw.Draw(img)
sky(d, arena=True)
# Hutan bambu beruas
for i in range(12):
    bx = 40 + i*108 + (i % 3)*18
    col = "2E7D32" if i % 2 == 0 else "43A047"
    d.line([(bx, 560), (bx+8, 250)], fill=C(col), width=13)
    for r in range(4):
        d.line([(bx-8, 500-r*62), (bx+16, 500-r*62)], fill=C("1B5E20"), width=5)
    d.polygon([(bx+6, 268), (bx+52, 240), (bx+14, 292)], fill=C("66BB6A"))
    d.polygon([(bx+4, 330), (bx-40, 306), (bx-2, 352)], fill=C("43A047"))
ell(d,[210, 520, 1070, 672], fill=C("8A5527"), outline=C("C89B5A"), width=4)
ell(d,[340, 546, 940, 646], fill=C("96602C"))
for i in range(26):  # daun beterbangan
    px, py = (i*149) % 1280, 200 + (i*53) % 400
    ell(d,[px-8, py-5, px+8, py+5], fill=C("66BB6A"))
chibi(d, 300, 470, 1.35, 1, "263238", "1565C0", "C62828", "EF6C00", "katana", 1)
chibi(d, 980, 470, 1.35, 0, "1B5E20", "2E7D32", "FFD54F", "43A047", "sabit", -1)
for cx, nm in [(300, "Lv.100 Raka"), (980, "Penguji Daun")]:
    d.rounded_rectangle([cx-130, 258, cx+130, 302], 14, fill=C("2B1A0E"),
                        outline=C("FFD54F"), width=3)
    center(d, nm, cx, 280, 24, "FFF8E1")
# HUD
for x, nm, hp, cp in [(16, "Raka Lv.100 Genin", "HP 2130/2130", "CP 1190/1190"),
                      (820, "Penguji Daun Lv.100", "HP 3400/3400", "CP 1190")]:
    d.rounded_rectangle([x, 14, x+444, 118], 18, fill=C("2B1A0E"),
                        outline=C("FFD54F"), width=3)
    text(d, nm, x+24, 28, 28, "FFF8E1")
    d.rounded_rectangle([x+24, 62, x+364, 84], 10, fill=C("1B120B"))
    d.rounded_rectangle([x+26, 64, x+330, 82], 9, fill=C("E53935"))
    center(d, hp, x+194, 73, 17, "FFFFFF")
    d.rounded_rectangle([x+24, 90, x+364, 108], 9, fill=C("1B120B"))
    d.rounded_rectangle([x+26, 92, x+300, 106], 7, fill=C("1E88E5"))
    center(d, cp, x+194, 99, 15, "FFFFFF")
d.rounded_rectangle([440, 16, 840, 68], 16, fill=C("2B1A0E"))
center(d, "Ronde 3 • Giliran Raka", 640, 42, 25, "FFD54F")
# Menu radial 6 jurus terpasang
cx, cy, radius = 640, 392, 118
ell(d,[cx-56, cy-56, cx+56, cy+56], fill=C("4E2A12"), outline=C("FFD54F"), width=4)
skill_icon(d, 0, cx, cy, 1.05)
radial = [(38, "Hantaman…", "90 CP"), (39, "Benteng…", "70 CP"),
          (41, "Segel Waktu", "85 CP"), (3, "Naga Bara", "60 CP"),
          (23, "Pemulihan", "26 CP"), (20, "Kunai", "6 CP")]
for i, (sid, nm, cost) in enumerate(radial):
    ang = -math.pi/2 + i * 2*math.pi/6
    sx, sy = cx + math.cos(ang)*radius, cy + math.sin(ang)*radius*0.82
    sel = i == 0
    r = 46 if sel else 40
    ell(d,[sx-r, sy-r+3, sx+r, sy+r+3], fill=(90, 70, 50))
    ell(d,[sx-r, sy-r, sx+r, sy+r], fill=C("FFF3D6"),
              outline=C("C62828" if sel else "AB47BC" if sid >= 38 else "C89B5A"),
              width=5 if sel else 4)
    skill_icon(d, sid, sx, sy-10, 0.72)
    if sid >= 38:
        center(d, "★", sx+34, sy-30, 26, "FFD54F")
    center(d, nm, sx, sy+r+15, 15, "FFF8E1")
    center(d, cost, sx, sy+14, 15, "1565C0")
for i, nm in enumerate(["Serang", "Hindar", "Isi Chakra", "Kabur"]):
    button(d, 356 + i*148, 548, 136, 54, nm, "C62828" if i == 0 else "6D4C41")
button(d, 84, 548, 108, 54, "HP x3", "8D6E63")
button(d, 1050, 540, 190, 72, "AKSI!", "2E7D32")
d.rectangle([0, 666, 1280, 720], fill=C("4A148C"))
center(d, "Penguji terkena 812.", 930, 693, 26, "FFFFFF")
label(d)
img.save(os.path.join(OUT, "ninja-desa-pertarungan-detail-2.3.0.png"))
print("pratinjau v2.3.0 selesai")
