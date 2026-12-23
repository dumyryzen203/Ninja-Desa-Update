#!/usr/bin/env python3
"""Pratinjau v2.7.0: Pengaturan (perbaikan crash), tabel Perak vs
Emas Desa, dan Profil Emas. Ilustrasi komposit aset asli game,
bukan tangkapan layar HP; angka contoh ilustrasi."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_preview_v26 import (  # noqa: E402
    OUT, F, FP, CREAM, INK, BROWN, GOLD, RED, GREEN, PURPLE,
    load, rr, character, base, fit_text, btn)
from PIL import Image, ImageDraw  # noqa: E402

ORANGE = (239, 108, 0, 255)
SILVER = (176, 190, 197, 255)
GOLDC = (255, 193, 7, 255)


def badge(d, x, y, gold):
    w = 196 if gold else 168
    rr(d, x, y, w, 40, GOLDC if gold else SILVER,
       (141, 110, 0, 255) if gold else (96, 125, 139, 255), 3, 12)
    cx, cy = x + 26, y + 20
    d.polygon([(cx, cy - 13), (cx + 11, cy), (cx, cy + 13), (cx - 11, cy)],
              fill=(255, 248, 225, 255) if gold else (236, 239, 241, 255))
    d.polygon([(cx, cy - 7), (cx + 6, cy), (cx, cy + 7), (cx - 6, cy)],
              fill=ORANGE if gold else (144, 164, 174, 255))
    fit_text(d, (x + 46, y + 20), "★ EMAS DESA" if gold else "PERAK",
             w - 54, 21, (78, 42, 18, 255) if gold else (55, 71, 79, 255),
             anchor="lm")


def row(d, y, title, sub, right=""):
    rr(d, 84, y, 1090, 76, CREAM, (188, 170, 164, 255), 2)
    fit_text(d, (112, y + 22), title, 770, 26, INK)
    fit_text(d, (112, y + 50), sub, 770, 19, BROWN, bold=False)
    if right:
        fit_text(d, (1064, y + 38), right, 196, 24, GREEN, anchor="mm")


def pengaturan():
    img, d = base("Pengaturan")
    fit_text(d, (1044, 70), "Emas 651.981", 380, 24, BROWN, anchor="ra")
    fit_text(d, (1044, 100), "Token 130.725 • Lv.100 Kage", 380, 24,
             BROWN, anchor="ra")
    rows = [
        ("Info Performa (screenshot untuk laporan)",
         "Grafik Low • render 960x540 • layar 2400x1080", ""),
        ("Gambar rata-rata 2,4 ms • maks 9,1 ms • FPS terakhir 15,0",
         "Gambar ulang 0/detik • cache bitmap 11,2 MB • decode layar ini 3", ""),
        ("Screenshot 3 baris ini bila masih berat.",
         "Kirim screenshot Pengaturan untuk laporan.", ""),
        ("Profil Perak (gratis)",
         "Profil Emas Desa: 5.000 token sekali, permanen.", "Beli/Lihat"),
        ("Bonus Harian Profil Emas", "Khusus Profil Emas Desa.", ""),
        ("Grafik Low  ✓ AKTIF", "Render 960x540, karakter terakit, maks 15 fps.",
         "Aktif"),
    ]
    y = 140
    for title, sub, right in rows:
        row(d, y, title, sub, right)
        y += 86
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.7.0-pengaturan.png"))


def perbandingan():
    img, d = base("Profil Perak vs Emas Desa")
    badge(d, 92, 132, False)
    fit_text(d, (312, 152),
             "Kamu memakai Profil Perak (gratis). Emas sekali bayar "
             "5.000 token, permanen, tanpa iklan/uang asli.",
             760, 22, (93, 64, 55, 255))
    tx, ty, col0, col1, col2 = 92, 190, 330, 330, 436
    rr(d, tx, ty, col0 + col1 + col2, 46, BROWN, rad=8)
    fit_text(d, (tx + 18, ty + 23), "Manfaat", col0 - 30, 23,
             (255, 248, 225, 255), anchor="lm")
    fit_text(d, (tx + col0 + 18, ty + 23), "Profil Perak", col1 - 30, 23,
             (236, 239, 241, 255), anchor="lm")
    fit_text(d, (tx + col0 + col1 + 18, ty + 23), "★ Profil Emas Desa",
             col2 - 30, 23, (255, 213, 79, 255), anchor="lm")
    rows = [
        ("Harga", "Gratis", "5.000 token sekali, permanen"),
        ("Slot karakter", "3 slot", "6 slot"),
        ("Kapasitas ramuan", "40 per jenis", "80 per jenis"),
        ("Reset poin elemen", "300 emas", "Gratis"),
        ("Ganti nama", "500 emas", "Gratis"),
        ("Ganti gaya rambut/warna", "300 emas", "Gratis"),
        ("Bonus harian", "Tidak ada", "10 token/hari"),
        ("Misi harian khusus", "Tidak ada", "Misi Emas Harian"),
        ("Diskon rekrut & token toko", "Tidak ada", "20% (bertanda EMAS)"),
        ("Elemen jurus dipelajari", "2 elemen", "3 elemen"),
        ("Lencana profil", "Perak", "Emas Desa"),
    ]
    ry = ty + 46
    for i, (a, b, c) in enumerate(rows):
        rr(d, tx, ry, col0 + col1 + col2, 34,
           CREAM if i % 2 == 0 else (243, 229, 200, 255),
           (188, 170, 164, 255), 1, 4)
        fit_text(d, (tx + 18, ry + 17), a, col0 - 30, 20, INK, anchor="lm")
        fit_text(d, (tx + col0 + 18, ry + 17), b, col1 - 30, 20,
                 (69, 90, 100, 255), anchor="lm", bold=False)
        fit_text(d, (tx + col0 + col1 + 18, ry + 17), c, col2 - 30, 20,
                 (141, 110, 0, 255), anchor="lm")
        ry += 34
    btn(d, 92, ry + 10, 430, 54, "Beli Emas 5.000 token", ORANGE, 22)
    fit_text(d, (542, ry + 37), "Tokenmu: 130.725", 300, 24, PURPLE,
             anchor="lm")
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.7.0-perak-emas.png"))


def profil_emas():
    img, d = base("Markas & Profil")
    rr(d, 84, 126, 380, 520, CREAM, ORANGE, 6)
    d.text((274, 168), "Ninja", font=F(36), fill=INK, anchor="mm")
    d.text((274, 204), "Lv.100 • Kage • Api", font=F(24), fill=BROWN,
           anchor="mm")
    for y, col, label in [(224, (229, 57, 53, 255), "HP 2380/2380"),
                          (264, (30, 136, 229, 255), "CP 1190/1190"),
                          (302, ORANGE, "XP maksimum (Lv.100)")]:
        rr(d, 104, y, 340, 28, col, rad=9)
        d.text((274, y + 14), label, font=F(18), fill=(255, 255, 255, 255),
               anchor="mm")
    stats = [("Serang", "412"), ("Tahan", "196"), ("Kelincahan", "248"),
             ("Kritikal", "31%"), ("Hindar", "22%"), ("Pangkat", "Kage"),
             ("Misi selesai", "7/40"), ("Arena / PvP", "320 poin")]
    y = 372
    for k, v in stats:
        d.text((108, y), k, font=FP(23), fill=BROWN)
        d.text((440, y), v, font=F(23), fill=INK, anchor="ra")
        y += 34
    rr(d, 488, 126, 332, 520, CREAM, PURPLE, 3)
    d.text((654, 168), "Poin Elemen", font=F(30), fill=(74, 20, 140, 255),
           anchor="mm")
    fit_text(d, (654, 202), "Poin Tersisa: 18 (total 198)", 308, 22, RED,
             anchor="mm")
    fit_text(d, (654, 230), "Damage jurus +2%/poin • ketahanan +1%/poin",
             308, 17, BROWN, anchor="mm", bold=False)
    elems = [("Angin", (67, 160, 71, 255), 12), ("Api", (230, 81, 0, 255), 50),
             ("Petir", (249, 168, 37, 255), 40), ("Air", (21, 101, 192, 255), 40),
             ("Tanah", (109, 76, 65, 255), 38)]
    y = 248
    for name, col, pts in elems:
        rr(d, 504, y, 300, 52, (243, 229, 200, 255), GOLD, 2)
        d.ellipse([516, y + 8, 552, y + 44], fill=col)
        d.text((564, y + 4), name, font=F(23), fill=INK)
        fit_text(d, (564, y + 36), f"+{min(100, pts * 2)}% • tahan {min(50, pts)}%",
                 100, 15, BROWN, bold=False)
        btn(d, 672, y + 5, 42, 42, "−", BROWN, 24)
        d.text((736, y + 26), str(pts), font=F(25), fill=RED, anchor="mm")
        btn(d, 760, y + 5, 42, 42, "+", GREEN, 24)
        y += 60
    btn(d, 504, y + 2, 300, 42, "Reset Poin (gratis Emas)",
        (142, 36, 36, 255), 20)
    fit_text(d, (654, y + 66), "Elemen jurus: Api + Air + Petir (3 elemen Emas)",
             308, 18, (74, 20, 140, 255), anchor="mm")
    rr(d, 844, 126, 346, 520, CREAM, ORANGE, 6)
    img.alpha_composite(character(330, 0, 0), (852, 140))
    d = ImageDraw.Draw(img, "RGBA")
    badge(d, 862, 148, True)
    for i in range(6):
        rr(d, 858 + i * 54, 420, 50, 62, (255, 248, 225, 255), GOLD, 2, 8)
    img.alpha_composite(load("icon_item_44.webp", (44, 44)), (861, 428))
    d = ImageDraw.Draw(img, "RGBA")
    d.text((1017, 504), "Perlengkapan terpasang", font=FP(18), fill=BROWN,
           anchor="mm")
    fit_text(d, (864, 532), "Emas 651.981", 132, 23, (141, 110, 0, 255))
    fit_text(d, (864, 572), "Token 125.725", 132, 23, PURPLE)
    btn(d, 1012, 512, 160, 46, "Klan Desa", (173, 20, 87, 255), 19)
    btn(d, 1012, 564, 76, 42, "Jurus", PURPLE, 19)
    btn(d, 1096, 564, 76, 42, "Atur", BROWN, 19)
    btn(d, 858, 600, 160, 38, "Ganti Nama (gratis)", (21, 101, 192, 255), 17)
    btn(d, 1026, 600, 150, 38, "Ganti Gaya (gratis)", PURPLE, 17)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.7.0-profil-emas.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    pengaturan()
    perbandingan()
    profil_emas()
    print("pratinjau v2.7.0 selesai")
