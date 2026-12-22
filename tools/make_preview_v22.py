#!/usr/bin/env python3
"""Pratinjau v2.2.0 Ninja Desa: Acara Terbatas Festival Segel Langit,
detail jurus mematikan, Akademi upgrade token, strip animasi 8 jurus.
Ilustrasi prosedural dari desain game (PIL), BUKAN tangkapan layar HP
dan bukan aset game lain.
Jalankan: python3 tools/make_preview_v22.py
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

def bg(d, W=1280, H=720):
    for y in range(H):
        t = y / H
        d.line([(0, y), (W, y)], fill=(int(49+70*t), int(27+45*t), int(146-55*t)))
    d.ellipse([1090, 36, 1186, 132], fill=C("FFF8E1"))
    d.ellipse([1120, 24, 1206, 110], fill=C("4A2A7A"))
    for i in range(70):
        x = (i * 173) % W
        y = (i * 97) % 360
        d.ellipse([x, y, x+4, y+4], fill=C("FFF8E1"))
    d.polygon([(0,720),(320,430),(640,720)], fill=C("37474F"))
    d.polygon([(480,720),(900,400),(1280,720)], fill=C("263238"))
    d.rectangle([0, 640, W, H], fill=C("4E6B2F"))

def parchment(d, x, y, w, h):
    d.rounded_rectangle([x+6, y+8, x+w+6, y+h+8], 26, fill=(0,0,0))
    d.rounded_rectangle([x, y, x+w, y+h], 26, fill=C("F7E7C3"),
                        outline=C("8D5A2B"), width=5)
    d.rounded_rectangle([x+14, y+14, x+w-14, y+h-14], 20,
                        outline=C("C89B5A"), width=3)

def center(d, txt, x, y, sz, col="3E2723", bold=True):
    d.text((x, y), txt, font=font(sz, bold), fill=C(col), anchor="mm")

def wrap(d, txt, x, y, maxw, sz, col="5D4037", bold=False):
    words, line, yy = txt.split(), "", y
    for w in words:
        t = (line + " " + w).strip()
        if d.textlength(t, font=font(sz, bold)) > maxw and line:
            d.text((x, yy), line, font=font(sz, bold), fill=C(col))
            yy += sz + 8
            line = w
        else:
            line = t
    if line:
        d.text((x, yy), line, font=font(sz, bold), fill=C(col))
    return yy

def label(d):
    d.rounded_rectangle([18, 676, 620, 712], 10, fill=(0,0,0))
    d.text((32, 684), "Ilustrasi prosedural desain game — bukan tangkapan layar HP",
           font=font(20, False), fill=(255,255,255))

SKILLS = [
    (38, "Hantaman Langit Retak", "Fokus Serangan", "12.000", "EF6C00"),
    (39, "Benteng Cermin Langit", "Fokus Pertahanan", "7.000", "29B6F6"),
    (40, "Tusukan Bintang Jatuh", "Kritikal Mematikan", "10.000", "F9A825"),
    (41, "Segel Rantai Waktu Desa", "Pengendali Alur", "12.000", "7B1FA2"),
    (42, "Akar Bulan Penghisap", "Hisap Kehidupan", "8.000", "43A047"),
    (43, "Kabut Bara Beracun", "Racun/Bakar Bertahap", "9.000", "AB47BC"),
    (44, "Gembok Chakra Langit", "Segel Chakra", "8.500", "FFD54F"),
    (45, "Bayangan Cermin Pembalas", "Serangan Balik/Hindar", "9.500", "78909C"),
]

def skill_art(d, sid, cx, cy, s=1.0):
    """Gambar motif orisinal tiap jurus event."""
    d.ellipse([cx-66*s, cy-66*s, cx+66*s, cy+66*s],
              fill=C("F3E5F5"), outline=C("AB47BC"), width=max(2, int(4*s)))
    for i in range(8):
        a = i * math.pi / 4
        x = cx + math.cos(a) * 66*s
        y = cy + math.sin(a) * 66*s
        d.ellipse([x-4*s, y-4*s, x+4*s, y+4*s], fill=C("FFD54F"))
    if sid == 38:
        d.line([(cx-58*s, cy-62*s), (cx+8*s, cy+4*s)], fill=C("FFD54F"), width=int(13*s))
        d.line([(cx-42*s, cy-70*s), (cx+8*s, cy+4*s)], fill=C("EF6C00"), width=int(7*s))
        d.ellipse([cx-22*s, cy-24*s, cx+38*s, cy+36*s], fill=C("EF6C00"))
        d.ellipse([cx-10*s, cy-12*s, cx+26*s, cy+24*s], fill=C("FFF8E1"))
        d.polygon([(cx-16*s,cy-22*s),(cx+4*s,cy-2*s),(cx-8*s,cy+4*s),
                   (cx+18*s,cy+30*s),(cx,cy+10*s),(cx-24*s,cy+18*s)], fill=C("4A148C"))
        for i in range(8):
            a = i * math.pi / 4
            d.line([(cx, cy+42*s), (cx+math.cos(a)*62*s, cy+42*s+math.sin(a)*18*s)],
                   fill=C("FFD54F" if i % 2 == 0 else "AB47BC"), width=int(4*s))
    elif sid == 39:
        for ring, col in enumerate(["81D4FA", "FFD54F", "81D4FA"]):
            r = (42 + ring*13) * s
            d.arc([cx-r, cy-r, cx+r, cy+r], 20+ring*45, 285+ring*45,
                  fill=C(col), width=int(7*s))
        d.polygon([(cx,cy-58*s),(cx+44*s,cy-28*s),(cx+34*s,cy+40*s),
                   (cx,cy+62*s),(cx-34*s,cy+40*s),(cx-44*s,cy-28*s)],
                  fill=C("B3E5FC"), outline=C("0288D1"))
        d.polygon([(cx,cy-42*s),(cx+28*s,cy-20*s),(cx+22*s,cy+28*s),
                   (cx,cy+44*s),(cx-22*s,cy+28*s),(cx-28*s,cy-20*s)], fill=C("FFFFFF"))
        d.line([(cx-28*s, cy+36*s), (cx+32*s, cy-38*s)], fill=C("81D4FA"), width=int(6*s))
    elif sid == 40:
        d.line([(cx-66*s, cy-58*s), (cx-12*s, cy-8*s)], fill=C("FF8F00"), width=int(10*s))
        center(d, "★", cx-18*s, cy-12*s, int(72*s), "FFD54F")
        d.polygon([(cx-8*s,cy+2*s),(cx+62*s,cy+42*s),(cx+8*s,cy+30*s)], fill=C("FFFFFF"))
        d.ellipse([cx+18*s, cy+8*s, cx+62*s, cy+52*s], outline=C("C62828"), width=int(4*s))
        d.line([(cx+24*s, cy+30*s), (cx+56*s, cy+30*s)], fill=C("C62828"), width=int(4*s))
    elif sid == 41:
        d.ellipse([cx-48*s, cy-58*s, cx+48*s, cy+38*s], outline=C("4A148C"), width=int(10*s))
        d.ellipse([cx-36*s, cy-46*s, cx+36*s, cy+26*s], outline=C("FFD54F"), width=int(4*s))
        d.line([(cx, cy-10*s), (cx, cy-42*s)], fill=C("4A148C"), width=int(7*s))
        d.line([(cx, cy-10*s), (cx+28*s, cy+6*s)], fill=C("4A148C"), width=int(7*s))
        for i in range(6):
            x = cx - 62*s + i*25*s
            y = cy + 48*s - (i % 2)*12*s
            d.ellipse([x-13*s, y-13*s, x+13*s, y+13*s], outline=C("78909C"), width=int(5*s))
    elif sid == 42:
        d.ellipse([cx-58*s, cy-66*s, cx-6*s, cy-14*s], fill=C("FFF8E1"))
        d.ellipse([cx-42*s, cy-74*s, cx+4*s, cy-28*s], fill=C("4A148C"))
        for i in range(-2, 3):
            x = cx + i*24*s
            d.line([(x, cy+58*s), (x+math.sin(i)*14*s, cy-18*s)],
                   fill=C("33691E"), width=int(8*s))
            center(d, "❧", x, cy-28*s, int(30*s), "66BB6A")
        for i in range(7):
            t = i / 6
            x = cx + (58 - t*96)*s
            y = cy + (34 - t*62)*s
            d.ellipse([x-6*s, y-6*s, x+6*s, y+6*s],
                      fill=C("66BB6A" if i % 2 == 0 else "FFD54F"))
        center(d, "+", cx+46*s, cy-42*s, int(42*s), "2E7D32")
    elif sid == 43:
        for i in range(14):
            x = cx + ((i*41) % 118 - 59)*s
            y = cy + ((i*29) % 84 - 42)*s
            r = (17 + (i % 4)*6)*s
            d.ellipse([x-r, y-r, x+r, y+r],
                      fill=C("7B1FA2" if i % 2 == 0 else "AB47BC"))
            if i % 3 == 0:
                center(d, "♨", x, y+14*s, int(28*s), "FF7043")
        d.ellipse([cx-66*s, cy+42*s, cx+66*s, cy+68*s], fill=C("4A148C"))
    elif sid == 44:
        d.rounded_rectangle([cx-46*s, cy-4*s, cx+46*s, cy+62*s], int(10*s),
                            fill=C("FFD54F"), outline=C("8D6E00"), width=int(4*s))
        d.arc([cx-34*s, cy-66*s, cx+34*s, cy+8*s], 180, 360,
              fill=C("78909C"), width=int(11*s))
        d.ellipse([cx-13*s, cy+18*s, cx+13*s, cy+44*s], fill=C("4A148C"))
        d.line([(cx, cy+36*s), (cx, cy+54*s)], fill=C("4A148C"), width=int(8*s))
        for i, col in enumerate(["E65100","1565C0","F9A825","6D4C41","2E7D32"]):
            x = cx - 52*s + i*26*s
            d.ellipse([x-8*s, cy+62*s, x+8*s, cy+78*s], fill=C(col))
    elif sid == 45:
        d.ellipse([cx-58*s, cy-58*s, cx-14*s, cy-14*s], fill=C("263238"))
        d.ellipse([cx-62*s, cy-8*s, cx-10*s, cy+64*s], fill=C("263238"))
        d.ellipse([cx+14*s, cy-58*s, cx+58*s, cy-14*s], fill=C("B3E5FC"))
        d.ellipse([cx+10*s, cy-8*s, cx+62*s, cy+64*s], fill=C("B3E5FC"))
        d.line([(cx, cy-70*s), (cx, cy+70*s)], fill=C("FFD54F"), width=int(6*s))
        d.polygon([(cx-6*s,cy-2*s),(cx+64*s,cy-30*s),(cx+24*s,cy+22*s)], fill=C("FFFFFF"))

def card(d, x, y, w, h, skill, selected=False, owned=None):
    sid, name, focus, price, col = skill
    d.rounded_rectangle([x+3, y+5, x+w+3, y+h+5], 16, fill=(0,0,0))
    d.rounded_rectangle([x, y, x+w, y+h], 16,
                        fill=C("FFE082" if selected else "FFFBEB"),
                        outline=C("C62828" if selected else "CE93D8"),
                        width=5 if selected else 4)
    d.rounded_rectangle([x+6, y+6, x+w-6, y+h*0.56], 12, fill=C("F3E5C8"))
    for i in range(4):
        d.ellipse([x+12+i*16, y+12, x+22+i*16, y+22], fill=C("CE93D8"))
    skill_art(d, sid, x+w/2, y+54, 0.68)
    short = {"Hantaman Langit Retak":"Hantaman Langit\nRetak",
             "Benteng Cermin Langit":"Benteng Cermin\nLangit",
             "Tusukan Bintang Jatuh":"Tusukan Bintang\nJatuh",
             "Segel Rantai Waktu Desa":"Segel Rantai\nWaktu Desa",
             "Akar Bulan Penghisap":"Akar Bulan\nPenghisap",
             "Kabut Bara Beracun":"Kabut Bara\nBeracun",
             "Gembok Chakra Langit":"Gembok Chakra\nLangit",
             "Bayangan Cermin Pembalas":"Bayangan Cermin\nPembalas"}.get(name, name)
    for j, line in enumerate(short.split("\n")):
        center(d, line, x+w/2, y+h-48+j*18, 16, "3E2723")
    center(d, owned if owned else price + " token", x+w/2, y+h-14, 14,
           "2E7D32" if owned else "6A1B9A")

def detail_side(d, x, y, w, h, skill, owned_lv=0, upgrade=None):
    sid, name, focus, price, col = skill
    d.rounded_rectangle([x, y, x+w, y+h], 18, fill=C("FFFBEB"),
                        outline=C("6A1B9A"), width=4)
    d.rounded_rectangle([x+14, y+14, x+w-14, y+190], 16, fill=C("F3E5F5"),
                        outline=C("CE93D8"), width=3)
    skill_art(d, sid, x+w/2, y+102, 1.18)
    center(d, name, x+w/2, y+226, 24 if len(name) < 26 else 21, "3E2723")
    center(d, focus + " • Level " + str(owned_lv) + "/5", x+w/2, y+256, 21, "6A1B9A")
    stats = {38:"90 CP • Alam 50 • Tunggu 5",
             41:"85 CP • Alam 60 • Tunggu 7"}
    center(d, stats.get(sid, "85 CP • Alam 60 • Tunggu 7"), x+w/2, y+288, 18, "4E2A12")
    effects = {
        38: "Lv.2: serangan satu target berkekuatan 412. "
            "Berikutnya Lv.3: berkekuatan 495. Damage terbesar jurus event.",
        41: "Kekuatan 150. Musuh kehilangan 1 giliran; jurus di atas "
            "35 CP terkunci 2 giliran. Lv.5: kekuatan 300, kunci 6 giliran.",
    }
    wrap(d, effects.get(sid, ""), x+24, y+316, w-48, 20)
    if upgrade:
        center(d, upgrade, x+w/2, y+h-82, 18, "6A1B9A")
        labels = ["Upgrade", "▶ Pratinjau", "Latihan"]
    elif owned_lv:
        center(d, "Dimiliki Lv." + str(owned_lv) + " • Upgrade di Akademi",
               x+w/2, y+h-82, 21, "2E7D32")
        labels = ["Akademi", "▶ Pratinjau", "Latihan"]
    else:
        center(d, "Harga: " + price + " token (hanya event)",
               x+w/2, y+h-82, 18, "6A1B9A")
        labels = ["Beli Token", "▶ Pratinjau", "Latihan"]
    for i, txt in enumerate(labels):
        bx = x + 14 + i*124
        d.rounded_rectangle([bx, y+h-64, bx+112, y+h-12], 12,
                            fill=C("6A1B9A" if i < 2 else "1565C0"))
        center(d, txt, bx+56, y+h-38, 17, "FFFFFF")

# ---------- 1. Layar Acara Terbatas ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 40, 24, 1200, 660)
d.text((84, 48), "Acara Terbatas — Festival Segel Langit", font=font(34), fill=C("4A148C"))
d.text((1196, 54), "Token 25.000 • Lv.100 • Genin", font=font(21),
       fill=C("6D4C41"), anchor="ra")
d.rounded_rectangle([84, 104, 792, 162], 14, fill=C("4A148C"),
                    outline=C("FFD54F"), width=3)
center(d, "BUKA — tutup dalam 7 hari (30 Desember 2026)", 438, 126, 22, "FFF8E1")
center(d, "Saldo: 25.000 token • Beli hanya token, upgrade di Akademi",
       438, 150, 19, "FFD54F")
for i, skill in enumerate(SKILLS):
    x = 84 + (i % 4) * 174
    y = 174 + (i // 4) * 160
    card(d, x, y, 164, 150, skill, selected=(skill[0] == 41),
         owned="Dimiliki Lv.2/5 ✓" if skill[0] == 38 else None)
d.rounded_rectangle([84, 504, 792, 624], 14, fill=C("FFFBEB"),
                    outline=C("C89B5A"), width=3)
wrap(d, "Jadwal bergilir 14 hari: 10 hari buka, 4 hari tutup. "
        "20–29 Desember 2026 buka; 30 Desember 2026–2 Januari 2027 tutup; "
        "3 Januari 2027 buka lagi. Saat tutup tidak bisa dibeli; yang "
        "sudah dimiliki tetap bisa dipakai dan di-upgrade di Akademi.",
     108, 524, 660, 20)
detail_side(d, 804, 112, 386, 512, SKILLS[3])
label(d)
img.save(os.path.join(OUT, "ninja-desa-event-2.2.0.png"))

# ---------- 2. Detail jurus mematikan ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 40, 24, 1200, 660)
d.text((84, 48), "Detail Jurus Mematikan Event", font=font(36), fill=C("4A148C"))
d.text((1196, 54), "Token 25.000 • Lv.100 • Genin", font=font(21),
       fill=C("6D4C41"), anchor="ra")
d.rounded_rectangle([84, 112, 644, 442], 18, fill=C("311B92"),
                    outline=C("FFD54F"), width=4)
for i in range(36):
    x = 110 + (i * 83) % 500
    y = 132 + (i * 61) % 280
    center(d, "✦", x, y, 18, "FFD54F")
skill_art(d, 41, 364, 270, 2.15)
center(d, "Animasi: Rantai Waktu Mengunci Giliran", 364, 484, 27, "6A1B9A")
wrap(d, "Musuh kehilangan giliran, jurus mahalnya terkunci, lalu kebal "
        "sementara agar tidak dikunci berantai. Status Kendali/Segel terlihat "
        "di pertarungan dan disinkronkan host pada PvP versi baru.",
     110, 522, 508, 22)
x = 690
d.text((x, 132), "Segel Rantai Waktu Desa", font=font(36), fill=C("3E2723"))
d.text((x, 180), "Pengendali Alur • Level 0/5 • Hanya token",
       font=font(22), fill=C("6A1B9A"))
rows = [("Biaya chakra", "85 CP + Alam 60"),
        ("Waktu tunggu", "7 giliran"),
        ("Kekuatan Lv.1 → Lv.5", "150 → 300"),
        ("Kunci jurus >35 CP", "2 → 6 giliran"),
        ("Harga beli", "12.000 token"),
        ("Upgrade token", "6.000 … 18.000")]
ry = 232
for k, v in rows:
    d.text((x, ry), k, font=font(23, False), fill=C("5D4037"))
    d.text((x+500, ry), v, font=font(23), fill=C("3E2723"), anchor="ra")
    ry += 40
wrap(d, "Lv.1: musuh kehilangan 1 giliran berikutnya. Lv.5: damage dua kali "
        "lipat dan segel jauh lebih lama. Tidak bisa dibeli dengan emas, "
        "tidak dijual di Akademi/Toko, dan tidak dibuka cheat semua jurus.",
     x, ry+4, 500, 21)
for i, txt in enumerate(["Ke Event", "▶ Pratinjau", "Latihan"]):
    bx = x + i*172
    d.rounded_rectangle([bx, 616, bx+156, 672], 12,
                        fill=C("6A1B9A" if i < 2 else "1565C0"))
    center(d, txt, bx+78, 644, 22, "FFFFFF")
label(d)
img.save(os.path.join(OUT, "ninja-desa-detail-jurus-event-2.2.0.png"))

# ---------- 3. Akademi upgrade jurus event ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 40, 24, 1200, 660)
d.text((84, 48), "Akademi Jurus", font=font(36), fill=C("4E2A12"))
d.text((1196, 54), "Token 25.000 • Lv.100 • Genin", font=font(21),
       fill=C("6D4C41"), anchor="ra")
for i, (txt, fill) in enumerate([("Jurus Biasa & Eksklusif", "6D4C41"),
                                 ("★ Jurus Event (Upgrade Token)", "6A1B9A")]):
    bx = 84 + i*350
    d.rounded_rectangle([bx, 104, bx+340, 152], 12, fill=C(fill))
    center(d, txt, bx+170, 128, 19, "FFFFFF")
owned = [SKILLS[0], SKILLS[3], SKILLS[4]]
for i, skill in enumerate(owned):
    x = 84 + (i % 4) * 174
    y = 168 + (i // 4) * 172
    lv = 2 if skill[0] == 38 else 1
    up = {38:"Lv.2/5 • 9.000 token", 41:"Lv.1/5 • 6.000 token",
          42:"Lv.1/5 • 4.000 token"}[skill[0]]
    card(d, x, y, 164, 162, skill, selected=(skill[0] == 38), owned=up)
d.rounded_rectangle([84, 356, 792, 624], 14, fill=C("FFFBEB"),
                    outline=C("C89B5A"), width=3)
center(d, "Upgrade Jurus Event — Hanya Token", 438, 392, 28, "6A1B9A")
wrap(d, "Upgrade tetap bisa dilakukan saat Festival Segel Langit tutup, "
        "asal jurusnya sudah dimiliki. Biaya naik tiap level dan efeknya "
        "naik nyata sampai Lv.5.",
     116, 424, 644, 22)
for i, txt in enumerate(["Lv.1  1,00x", "Lv.2  1,25x", "Lv.3  1,50x",
                         "Lv.4  1,75x", "Lv.5  2,00x"]):
    bx = 116 + i*132
    d.rounded_rectangle([bx, 532, bx+118, 584], 12,
                        fill=C("CE93D8" if i == 1 else "F3E5F5"),
                        outline=C("6A1B9A"), width=3)
    center(d, txt, bx+59, 558, 17, "4A148C")
detail_side(d, 804, 112, 386, 512, SKILLS[0], owned_lv=2,
            upgrade="Dimiliki Lv.2 • Upgrade: 9.000 token")
label(d)
img.save(os.path.join(OUT, "ninja-desa-akademi-event-2.2.0.png"))

# ---------- 4. Strip animasi 8 jurus ----------
img = Image.new("RGB", (1280, 720)); d = ImageDraw.Draw(img, "RGBA"); bg(d)
parchment(d, 30, 22, 1220, 666)
center(d, "Animasi 8 Jurus Mematikan Event", 640, 68, 40, "4A148C")
center(d, "Pose, proyektil, efek kena, dan partikel berbeda untuk tiap fokus",
       640, 106, 24, "6D4C41", False)
anim_names = ["Langit Retak\nMembelah Arena", "Benteng Cermin\nLangit Berputar",
              "Bintang Jatuh\nMenusuk Titik Lemah", "Rantai Waktu\nMengunci Giliran",
              "Akar Bulan\nMenghisap Kehidupan", "Kabut Bara\nBeracun Membakar",
              "Gembok Chakra\nLangit Mengunci", "Bayangan Cermin\nMembalas Serangan"]
for i, skill in enumerate(SKILLS):
    x = 54 + (i % 4) * 300
    y = 132 + (i // 4) * 272
    d.rounded_rectangle([x, y, x+282, y+252], 18, fill=C("311B92"),
                        outline=C("CE93D8"), width=4)
    for j in range(12):
        center(d, "✦", x+28+(j*67) % 230, y+24+(j*43) % 130, 15, "FFD54F")
    skill_art(d, skill[0], x+141, y+88, 1.0)
    center(d, skill[1], x+141, y+166, 18 if len(skill[1]) < 25 else 14, "FFF8E1")
    center(d, skill[2], x+141, y+190, 16, "FFD54F")
    for j, line in enumerate(anim_names[i].split("\n")):
        center(d, line, x+141, y+214+j*17, 14, "E1BEE7", False)
label(d)
img.save(os.path.join(OUT, "ninja-desa-animasi-event-2.2.0.png"))
print("pratinjau v2.2.0 selesai")
