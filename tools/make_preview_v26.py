#!/usr/bin/env python3
"""Pratinjau v2.6.0: Akademi, Profil poin elemen, Tim+Misi, dan
pertarungan tim. Ilustrasi komposit aset asli game (ikon jurus baru,
karakter terakit), bukan tangkapan layar HP; angka contoh ilustrasi."""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, "assets", "art")
OUT = os.path.expanduser("~/workspace/your_files")
F = lambda s: ImageFont.truetype(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", s)
FP = lambda s: ImageFont.truetype(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", s)
CREAM = (255, 251, 235, 255)
INK = (62, 39, 35, 255)
BROWN = (109, 76, 65, 255)
GOLD = (200, 155, 90, 255)
RED = (198, 40, 40, 255)
GREEN = (46, 125, 50, 255)
PURPLE = (106, 27, 154, 255)


def load(name, size):
    return Image.open(os.path.join(ART, name)).convert("RGBA").resize(
        size, Image.LANCZOS)


def rr(d, x, y, w, h, fill, outline=None, width=3, rad=14):
    d.rounded_rectangle([x, y, x + w, y + h], rad, fill=fill,
                        outline=outline, width=width)


def character(px=320, pose=0, element=0, gender=0):
    out = Image.new("RGBA", (px, px * 352 // 448), (0, 0, 0, 0))
    layer = int(px * 252 / 448)
    ox, oy = int(px * 190 / 448), int(px * 232 / 448)
    for name in [f"char_scarf_g{gender}_p{pose}_e{element}.webp",
                 f"char_body_g{gender}_p{pose}.webp",
                 f"char_outfit_g{gender}_p{pose}.webp",
                 f"char_hair_g{gender}_p{pose}.webp",
                 f"char_headband_g{gender}_p{pose}_e{element}.webp",
                 f"char_plate_g{gender}_p{pose}_e{element}.webp"]:
        out.alpha_composite(load(name, (layer, layer)),
                            (ox - layer // 2, oy - int(layer * 166 / 252)))
    return out


def base(title):
    img = load("bg_village.webp", (1280, 720)).convert("RGBA")
    d = ImageDraw.Draw(img, "RGBA")
    rr(d, 0, 0, 1280, 720, (60, 35, 18, 90), rad=0)
    rr(d, 40, 26, 1200, 668, (255, 243, 214, 242), GOLD, 4, 22)
    d.text((84, 62), title, font=F(36), fill=INK)
    rr(d, 1060, 44, 140, 52, (142, 36, 36, 255), rad=12)
    d.text((1130, 70), "✕ Tutup", font=F(22), fill=(255, 255, 255, 255),
           anchor="mm")
    return img, d


def fit_font(d, text, max_w, size, bold=True):
    while size > 11 and d.textlength(text, font=(F if bold else FP)(size)) > max_w:
        size -= 1
    return (F if bold else FP)(size)


def fit_text(d, xy, text, max_w, size, fill, anchor=None, bold=True):
    d.text(xy, text, font=fit_font(d, text, max_w, size, bold),
           fill=fill, anchor=anchor)


def btn(d, x, y, w, h, label, color, size=21):
    rr(d, x, y, w, h, color, (255, 213, 79, 255), 2, 12)
    fit_text(d, (x + w / 2, y + h / 2), label, w - 18, size,
             (255, 255, 255, 255), anchor="mm")


def akademi():
    img, d = base("Akademi Jurus")
    rr(d, 84, 126, 196, 520, CREAM, GOLD, 3)
    img.alpha_composite(character(250, 0, 0), (58, 150))
    d = ImageDraw.Draw(img, "RGBA")
    d.text((182, 356), "Ninja", font=F(24), fill=INK, anchor="mm")
    d.text((182, 392), "Jurus Dipelajari", font=F(20), fill=BROWN, anchor="mm")
    d.text((182, 428), "24 / 58", font=F(34), fill=RED, anchor="mm")
    btn(d, 98, 452, 168, 52, "Pasang", GREEN)
    btn(d, 98, 512, 168, 52, "Upgrade", (21, 101, 192, 255))
    btn(d, 98, 572, 168, 52, "Reset Slot", BROWN)
    cats = [("Elemen", 92), ("Taijutsu", 92), ("Genjutsu", 96),
            ("Event", 76), ("Lanjutan", 104)]
    x = 292
    for i, (label, w) in enumerate(cats):
        btn(d, x, 126, w, 46, label, RED if i == 1 else BROWN, 20)
        x += w + 10
    rows = [(46, "Pukulan Gerbang Desa", "Taijutsu • 18 CP", "Lv.6",
             "Dipelajari Lv.3/10 ✓"),
            (47, "Tendangan Putar Bambu", "Taijutsu • 26 CP", "Lv.12",
             "Dipelajari Lv.2/10 ✓"),
            (48, "Kuda-Kuda Batu Desa", "Taijutsu • 24 CP", "Lv.10",
             "1.240 emas"),
            (49, "Napas Pendekar Pagi", "Taijutsu • 28 CP", "Lv.14",
             "1.860 emas"),
            (50, "Siku Petir Senyap", "Taijutsu • 36 CP", "Lv.20",
             "3.100 emas"),
            (51, "Hantaman Akar Gunung", "Taijutsu • 48 CP", "Lv.30",
             "5.580 emas")]
    y = 190
    for sid, name, sub, req, price in rows:
        rr(d, 292, y, 500, 62, (255, 224, 130, 255) if sid == 46 else CREAM,
           RED if sid == 46 else GOLD, 3)
        img.alpha_composite(load(f"icon_skill_{sid}.webp", (52, 52)),
                            (300, y + 5))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (358, y + 10), name, 238, 21, INK)
        fit_text(d, (358, y + 38), sub, 238, 17, BROWN, bold=False)
        fit_text(d, (618, y + 10), "Syarat " + req, 162, 18, GREEN)
        fit_text(d, (618, y + 38), price, 162, 18,
                 GREEN if "Dipelajari" in price else (141, 110, 0, 255))
        y += 70
    btn(d, 292, 618, 64, 44, "◀", BROWN)
    d.text((542, 640), "1 / 1", font=F(25), fill=INK, anchor="mm")
    btn(d, 728, 618, 64, 44, "▶", BROWN)
    rr(d, 804, 126, 386, 520, CREAM, GOLD, 3)
    img.alpha_composite(load("icon_skill_46.webp", (210, 210)), (892, 140))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (997, 386), "Pukulan Gerbang Desa", 360, 27, INK, anchor="mm")
    d.text((997, 420), "Taijutsu (fisik) • Level 3/10", font=F(20),
           fill=BROWN, anchor="mm")
    d.text((997, 452), "18 CP • Tunggu 2 • Kekuatan 79", font=F(19),
           fill=INK, anchor="mm")
    d.multiline_text((828, 482),
                     "Pukulan lurus sekuat gerbang desa,\n"
                     "peluang kritikal naik besar.\n"
                     "Sekarang Lv.3 → Lv.4 (+18%).",
                     font=FP(19), fill=BROWN, spacing=6)
    btn(d, 816, 580, 116, 52, "Tingkatkan", GREEN, 20)
    btn(d, 940, 580, 116, 52, "▶ Pratinjau", PURPLE, 20)
    btn(d, 1062, 580, 116, 52, "Pasang", GREEN, 20)
    img.convert("RGB").save(os.path.join(OUT, "pratinjau-ninja-desa-2.6.0-akademi.png"))


def profil():
    img, d = base("Markas & Profil")
    rr(d, 84, 126, 380, 520, CREAM, GOLD, 3)
    d.text((274, 168), "Ninja", font=F(36), fill=INK, anchor="mm")
    d.text((274, 204), "Lv.50 • Kage • Api", font=F(24), fill=BROWN, anchor="mm")
    for y, frac, col, label in [(224, 1.0, (229, 57, 53, 255), "HP 1180/1180"),
                                (264, 1.0, (30, 136, 229, 255), "CP 640/640"),
                                (302, 0.62, (255, 152, 0, 255), "XP 62%")]:
        rr(d, 104, y, 340, 28, (70, 50, 40, 255), rad=9)
        rr(d, 104, y, int(340 * frac), 28, col, rad=9)
        d.text((274, y + 14), label, font=F(18), fill=(255, 255, 255, 255),
               anchor="mm")
    stats = [("Serang", "212"), ("Tahan", "96"), ("Kelincahan", "148"),
             ("Kritikal", "24%"), ("Hindar", "17%"), ("Pangkat", "Kage"),
             ("Misi selesai", "40/40"), ("Arena / PvP", "320 poin")]
    y = 372
    for k, v in stats:
        d.text((108, y), k, font=FP(23), fill=BROWN)
        d.text((440, y), v, font=F(23), fill=INK, anchor="ra")
        y += 34
    rr(d, 488, 126, 332, 520, CREAM, PURPLE, 3)
    d.text((654, 168), "Poin Elemen", font=F(30), fill=(74, 20, 140, 255),
           anchor="mm")
    d.text((654, 202), "Poin Tersisa: 18 (total 98)", font=F(22), fill=RED,
           anchor="mm")
    fit_text(d, (654, 230), "Damage jurus +2%/poin • ketahanan +1%/poin",
             308, 17, BROWN, anchor="mm", bold=False)
    elems = [("Angin", (67, 160, 71, 255), 12), ("Api", (230, 81, 0, 255), 30),
             ("Petir", (249, 168, 37, 255), 10), ("Air", (21, 101, 192, 255), 14),
             ("Tanah", (109, 76, 65, 255), 14)]
    y = 252
    for name, col, pts in elems:
        rr(d, 504, y, 300, 58, (243, 229, 200, 255), GOLD, 2)
        d.ellipse([516, y + 10, 554, y + 48], fill=col)
        d.text((564, y + 6), name, font=F(23), fill=INK)
        d.text((564, y + 34), f"+{pts*2}% • tahan {pts}%", font=FP(15),
               fill=BROWN)
        btn(d, 672, y + 8, 42, 42, "−", BROWN, 24)
        d.text((736, y + 29), str(pts), font=F(25), fill=RED, anchor="mm")
        btn(d, 760, y + 8, 42, 42, "+", GREEN, 24)
        y += 66
    btn(d, 504, y + 4, 300, 50, "Reset Poin (300 emas)", (142, 36, 36, 255), 20)
    rr(d, 844, 126, 346, 520, CREAM, GOLD, 3)
    img.alpha_composite(character(330, 0, 0), (852, 140))
    d = ImageDraw.Draw(img, "RGBA")
    for i in range(6):
        rr(d, 858 + i * 54, 420, 50, 62, (255, 248, 225, 255), GOLD, 2, 8)
    img.alpha_composite(load("icon_item_44.webp", (44, 44)), (861, 428))
    d = ImageDraw.Draw(img, "RGBA")
    d.text((1017, 504), "Perlengkapan terpasang", font=FP(18), fill=BROWN,
           anchor="mm")
    fit_text(d, (864, 532), "Emas 651.981", 132, 23, (141, 110, 0, 255))
    fit_text(d, (864, 572), "Token 130.725", 132, 23, PURPLE)
    btn(d, 1012, 516, 160, 52, "Klan Desa", (173, 20, 87, 255), 19)
    btn(d, 1012, 580, 76, 52, "Jurus", PURPLE, 19)
    btn(d, 1096, 580, 76, 52, "Atur", BROWN, 19)
    img.convert("RGB").save(os.path.join(OUT, "pratinjau-ninja-desa-2.6.0-profil-poin.png"))


def tim_misi():
    img, d = base("Tim Ninja Saya")
    fit_text(d, (84, 118),
             "Rekan ikut bertarung di misi: HP sendiri, menyerang otomatis.",
             700, 18, BROWN, bold=False)
    for slot, (name, el, col) in enumerate([("Tania Kilat • Lv.51", "Petir", 2),
                                            ("Nara Kabut • Lv.52", "Angin", 4)]):
        x = 84 + slot * 252
        rr(d, x, 144, 240, 192, (255, 224, 130, 255) if slot == 0 else CREAM,
           RED if slot == 0 else GOLD, 3)
        d.text((x + 120, 170), f"SLOT REKAN {slot+1}", font=F(19), fill=BROWN,
               anchor="mm")
        img.alpha_composite(character(190, 0, col, slot), (x + 25, 180))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (x + 120, 318), name, 224, 20, INK, anchor="mm")
    rr(d, 596, 144, 196, 192, CREAM, GOLD, 3)
    d.text((694, 176), "Tania Kilat", font=F(22), fill=INK, anchor="mm")
    d.text((694, 204), "Petir • Lv.51", font=F(19), fill=BROWN, anchor="mm")
    d.multiline_text((610, 218), "Pelari petir desa,\nsikuan senyapnya\nsering kritikal.",
                     font=FP(16), fill=BROWN, spacing=4)
    btn(d, 610, 286, 168, 44, "Lepas dari Slot", (142, 36, 36, 255), 18)
    fit_text(d, (84, 352), "Rekan Desa (ketuk untuk detail, rekrut pakai emas):",
             700, 21, INK)
    names = ["Raka Daun", "Sari Bara", "Bimo Arus", "Tania Kilat",
             "Dewi Batu", "Nara Kabut", "Galih Lentera", "Putri Danau Cermin"]
    prices = ["800 emas", "1.200 emas", "1.800 emas", "Di Tim ✓",
              "3.200 emas", "Di Tim ✓", "6.500 emas", "12.000 emas"]
    for i, name in enumerate(names):
        x = 84 + (i % 4) * 128
        y = 380 + (i // 4) * 128
        rr(d, x, y, 118, 118, CREAM, RED if i == 3 else GOLD, 3, 10)
        img.alpha_composite(character(120, 0, i % 5, i % 2), (x - 1, y + 2))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (x + 59, y + 90), name, 110, 16, INK, anchor="mm")
        fit_text(d, (x + 59, y + 108), prices[i], 110, 15,
                 GREEN if i in (3, 5) else (141, 110, 0, 255), anchor="mm")
    rr(d, 820, 126, 370, 520, (255, 243, 214, 255), (141, 90, 43, 255), 4)
    rr(d, 830, 136, 350, 44, (141, 90, 43, 255), rad=10)
    d.text((1005, 158), "MENU MISI", font=F(27), fill=(255, 248, 225, 255),
           anchor="mm")
    menu = [("★ Event Khusus", "Festival Segel Langit"),
            ("Misi Harian", "Usir pengganggu pasar pagi"),
            ("Latihan Poin", "Menang = +1 poin elemen bonus"),
            ("Misi Tingkat S", "3 musuh kuat • hadiah terbesar"),
            ("Misi Tingkat A", "2 musuh di atas levelmu"),
            ("Misi Tingkat B", "2 musuh selevel"),
            ("Misi Tingkat C", "1 musuh ringan"),
            ("Papan Misi & Ujian", "40 misi daerah + ujian pangkat")]
    y = 192
    for title, sub in menu:
        rr(d, 836, y, 338, 52, CREAM, GOLD, 2, 10)
        fit_text(d, (852, y + 6), title, 306, 21, INK)
        fit_text(d, (852, y + 32), sub, 306, 16, BROWN, bold=False)
        y += 57
    img.convert("RGB").save(os.path.join(OUT, "pratinjau-ninja-desa-2.6.0-tim-misi.png"))


def pertarungan():
    img = load("bg_0.webp", (1280, 720)).convert("RGBA") \
        if os.path.exists(os.path.join(ART, "bg_0.webp")) else \
        load("bg_village.webp", (1280, 720)).convert("RGBA")
    d = ImageDraw.Draw(img, "RGBA")
    rr(d, 16, 14, 470, 110, (43, 26, 14, 235), (255, 213, 79, 255), 3)
    d.text((40, 30), "Ninja Lv.50 Kage", font=F(27), fill=(255, 248, 225, 255))
    rr(d, 40, 66, 420, 20, (229, 57, 53, 255), rad=8)
    rr(d, 40, 92, 420, 18, (30, 136, 229, 255), rad=8)
    rr(d, 820, 14, 444, 96, (43, 26, 14, 235), (255, 213, 79, 255), 3)
    d.text((844, 30), "Penjaga Gerbang Lv.68", font=F(26),
           fill=(255, 248, 225, 255))
    rr(d, 844, 66, 396, 20, (229, 57, 53, 255), rad=8)
    rr(d, 440, 16, 400, 52, (43, 26, 14, 220), rad=12)
    d.text((640, 42), "Ronde 3 • Giliran Ninja", font=F(25),
           fill=(255, 213, 79, 255), anchor="mm")
    btn(d, 1050, 140, 190, 56, "Otomatis: Mati", BROWN, 20)
    fighters = [(120, 0, 2, 1, "Lv.51 Tania Kilat", 0.82, "Kuat"),
                (304, 1, 0, 0, "Lv.50 Ninja", 0.9, "Perisai"),
                (492, 0, 4, 1, "Lv.52 Nara Kabut", 0.76, "Hindar"),
                (788, 0, 1, 0, "Lv.66 Bayangan", 0.64, "Kabut"),
                (980, 1, 3, 0, "Lv.68 Penjaga", 0.58, "Retak"),
                (1160, 0, 0, 1, "Lv.66 Raksasa", 0.7, "Api")]
    for x, pose, el, gender, label, frac, buff in fighters:
        scale = 300 if pose else 230
        ch = character(scale, pose, el, gender)
        if x > 640:
            ch = ch.transpose(Image.FLIP_LEFT_RIGHT)
        img.alpha_composite(ch, (x - scale // 2, 486 - int(scale * 352 / 448) + 60))
        d = ImageDraw.Draw(img, "RGBA")
        w = 196 if pose else 156
        rr(d, x - w // 2, 286, w, 34, (43, 26, 14, 235), GOLD, 2, 9)
        fit_text(d, (x + 6, 303), label, w - 44, 18,
                 (255, 248, 225, 255), anchor="mm")
        rr(d, x - 75, 324, 150, 14, (70, 50, 40, 255), rad=6)
        rr(d, x - 75, 324, int(150 * frac), 14, (229, 57, 53, 255), rad=6)
        rr(d, x - 42, 248, 84, 30, (43, 26, 14, 235), PURPLE, 2, 8)
        d.text((x, 263), buff, font=F(16), fill=(255, 248, 225, 255),
               anchor="mm")
    d.polygon([(284, 196), (316, 196), (300, 222)], fill=(255, 213, 79, 255))
    actions = [("⚔", "Serang"), ("🛡", "Hindar"), ("✦", "Isi Chakra"),
               ("➤", "Lari")]
    for i, (icon, label) in enumerate(actions):
        x = 36 + i * 108
        rr(d, x, 540, 100, 86, RED if i == 0 else (78, 42, 18, 240),
           (255, 213, 79, 255), 3, 12)
        d.text((x + 50, 572), icon, font=F(34), fill=(255, 248, 225, 255),
               anchor="mm")
        fit_text(d, (x + 50, 612), label, 92, 18, (255, 236, 179, 255),
                 anchor="mm")
    for i, sid in enumerate([46, 52, 0, 2, 57, 23]):
        x = 476 + i * 88
        rr(d, x, 540, 80, 86, (255, 243, 214, 248), GOLD, 2, 12)
        img.alpha_composite(load(f"icon_skill_{sid}.webp", (52, 52)),
                            (x + 14, 546))
        d = ImageDraw.Draw(img, "RGBA")
        d.text((x + 40, 614), "CP", font=F(16), fill=(21, 101, 192, 255),
               anchor="mm")
    btn(d, 1014, 540, 230, 86, "AKSI!", GREEN, 30)
    d.rectangle([0, 666, 1280, 720], fill=(74, 20, 140, 255))
    d.text((640, 693), "Tania Kilat memakai Siku Petir Senyap! Musuh terkena 412.",
           font=F(25), fill=(255, 255, 255, 255), anchor="mm")
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.6.0-pertarungan-tim.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    akademi()
    profil()
    tim_misi()
    pertarungan()
    print("pratinjau v2.6.0 selesai")
