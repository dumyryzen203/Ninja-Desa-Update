#!/usr/bin/env python3
"""Pratinjau v2.8.0: Talenta, Rumah Berburu + Kartu Gosok,
Akademi Terlarang + item punggung, dan tombol Talenta/Mode Alam
di pertarungan. Ilustrasi komposit aset asli game, bukan tangkapan
layar HP; angka contoh ilustrasi."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_preview_v26 import (  # noqa: E402
    OUT, F, FP, CREAM, INK, BROWN, GOLD, RED, GREEN, PURPLE,
    load, rr, character, base, fit_text, btn)
from PIL import Image, ImageDraw  # noqa: E402

ORANGE = (239, 108, 0, 255)
BLUE = (21, 101, 192, 255)
TEAL = (0, 121, 107, 255)


def row(d, img, x, y, w, icon, title, sub, right, sel=False):
    rr(d, x, y, w, 68, (255, 224, 130, 255) if sel else CREAM,
       RED if sel else GOLD, 3)
    if icon:
        img.alpha_composite(load(icon, (54, 54)), (x + 8, y + 7))
        d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (x + 72, y + 12), title, w - 250, 22, INK)
    fit_text(d, (x + 72, y + 40), sub, w - 250, 17, BROWN, bold=False)
    fit_text(d, (x + w - 14, y + 34), right, 160, 19, GREEN, anchor="rm")
    return d


def talenta():
    img, d = base("Talenta Garis Keturunan")
    fit_text(d, (84, 118), "Poin Talenta (TP): 245 • Latihan TP hari ini 1/3",
             700, 23, PURPLE)
    fit_text(d, (84, 148), "Talenta Ekstrem: Mata Cermin Desa (Lv.40 + Jounin)",
             700, 21, BROWN)
    nodes = [
        ("icon_skill_52.webp", "Tajam Pandang — Pasif Lv.5/10",
         "Kritikal naik tiap level", "Selesai ✓"),
        ("icon_skill_53.webp", "Kilau Cermin — Aktif Lv.3/10",
         "35 CP • tunggu 5 • damage + buta", "Naik 20 TP"),
        ("icon_skill_54.webp", "Langkah Bayang — Pasif Lv.0/10",
         "Butuh simpul sebelumnya Lv.5", "Terkunci"),
        ("icon_skill_55.webp", "Ilusi Berantai — Aktif Lv.0/10",
         "50 CP • tunggu 7 • bingung + segel chakra", "Terkunci"),
        ("icon_skill_56.webp", "Cermin Utuh — Pasif Lv.0/10",
         "Peluang memantulkan 25% damage", "Terkunci"),
        ("icon_skill_57.webp", "Gerbang Cermin Agung — Aktif Lv.0/10",
         "80 CP • tunggu 10 • damage besar, bisa lumpuh", "Terkunci"),
    ]
    y = 178
    for i, (icon, t, s, r) in enumerate(nodes):
        d = row(d, img, 84, y, 760, icon, t, s, r, sel=(i == 1))
        y += 76
    rr(d, 868, 118, 322, 516, CREAM, PURPLE, 3)
    img.alpha_composite(character(300, 0, 0), (880, 150))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (1029, 420), "Talenta Rahasia (Lv.50)", 300, 22, PURPLE,
             anchor="mm")
    fit_text(d, (1029, 452), "Lava Desa • Es Danau Cermin", 300, 19, INK,
             anchor="mm")
    fit_text(d, (1029, 482), "Bayangan Lentera • Hutan Hidup", 300, 19, INK,
             anchor="mm")
    btn(d, 888, 512, 282, 48, "Latihan Poin Talenta", TEAL, 20)
    btn(d, 888, 572, 282, 48, "Reset Talenta 100 token", RED, 20)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.8.0-talenta.png"))


def berburu_gosok():
    img, d = base("Rumah Berburu & Kartu Gosok")
    fit_text(d, (84, 118), "Lencana berburu hari ini: 7/10 (Emas)",
             560, 23, RED)
    bosses = [
        ("icon_skill_58.webp", "Raksasa Bara Kawah — Api",
         "Material: Mineral Bara • belum dikalahkan", "Berburu ▶"),
        ("icon_skill_59.webp", "Naga Arus Danau Mati — Air",
         "Material: Kristal Arus • sudah menang ✓", "Ulangi ▶"),
        ("icon_skill_60.webp", "Garuda Petir Puncak — Petir",
         "Material: Serpih Petir • belum dikalahkan", "Berburu ▶"),
    ]
    y = 150
    for icon, t, s, r in bosses:
        d = row(d, img, 84, y, 700, icon, t, s, r)
        y += 76
    fit_text(d, (84, y + 6), "Material untuk enchant senjata/pelindung "
             "dan naik tingkat Jurus Terlarang.", 700, 19, BROWN, bold=False)
    btn(d, 84, y + 44, 340, 52, "Enchant di Pandai Besi", ORANGE, 20)
    btn(d, 444, y + 44, 340, 52, "Prestasi & Tugas Harian", GREEN, 20)
    rr(d, 812, 118, 378, 516, CREAM, ORANGE, 3)
    fit_text(d, (1001, 150), "Kartu Gosok Harian", 340, 26, ORANGE,
             anchor="mm")
    fit_text(d, (1001, 184), "Kartu: 6 • Runtutan login: 4 hari", 340, 20,
             INK, anchor="mm")
    fit_text(d, (1001, 212), "Pilih 1 dari 3 titik gosok", 340, 18, BROWN,
             anchor="mm", bold=False)
    for i in range(3):
        x = 832 + i * 122
        rr(d, x, 240, 110, 150, (255, 213, 79, 255), ORANGE, 3, 16)
        fit_text(d, (x + 55, 300), "?", 60, 64, BROWN, anchor="mm")
        fit_text(d, (x + 55, 362), f"Titik {i + 1}", 100, 19, INK,
                 anchor="mm")
    fit_text(d, (1001, 428), "Hadiah: emas, token, TP,", 340, 19, BROWN,
             anchor="mm", bold=False)
    fit_text(d, (1001, 456), "material, XP, token besar", 340, 19, BROWN,
             anchor="mm", bold=False)
    btn(d, 842, 492, 318, 52, "Beli kartu 5 token", PURPLE, 20)
    btn(d, 842, 556, 318, 52, "Tugas Harian: 2/3 misi", GREEN, 20)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.8.0-berburu-gosok.png"))


def akademi():
    img, d = base("Akademi — Jurus Terlarang & Alam")
    cats = [("Elemen", 80), ("Taijutsu", 84), ("Genjutsu", 88),
            ("Event", 68), ("Terlarang", 92), ("Lanjutan", 92)]
    x = 84
    for i, (label, w) in enumerate(cats):
        btn(d, x, 118, w, 46, label, RED if i == 4 else BROWN, 18)
        x += w + 8
    skills = [
        ("icon_skill_58.webp", "Bara Jantung Gunung",
         "Terlarang Api • 70 CP • bakar", "900 token"),
        ("icon_skill_59.webp", "Arus Balik Danau Mati",
         "Terlarang Air • 65 CP • kuras + beku", "900 token"),
        ("icon_skill_60.webp", "Petir Tanpa Awan",
         "Terlarang Petir • 78 CP • kritikal", "1.000 token"),
        ("icon_skill_61.webp", "Kubur Akar Batu",
         "Terlarang Tanah • 68 CP • lemahkan", "900 token"),
        ("icon_skill_62.webp", "Angin Pemotong Bayangan",
         "Terlarang Angin • 60 CP • buta", "950 token"),
        ("icon_skill_63.webp", "Telapak Gunung Bernyawa",
         "Jurus Alam Lv.80 • 40 CP + Alam 40", "Emas"),
    ]
    y = 180
    for i, (icon, t, s, r) in enumerate(skills):
        d = row(d, img, 84, y, 700, icon, t, s, r, sel=(i == 0))
        y += 74
    fit_text(d, (84, y + 4), "Belajar Terlarang instan pakai token; naik "
             "tingkat token + material. Perak: jurus Lv.11+ berlatih "
             "berwaktu, Emas instan.", 700, 17, BROWN, bold=False)
    rr(d, 812, 118, 378, 516, CREAM, GOLD, 3)
    fit_text(d, (1001, 148), "Item Punggung (slot baru)", 340, 23, INK,
             anchor="mm")
    backs = [(140, "Kipas Raksasa Desa", "Damage jurus +6%"),
             (143, "Sayap Elang Badai", "Hindar +6% • kritikal +3%"),
             (145, "Matahari Kecil Festival", "Regen HP + CP tiap giliran"),
             (146, "Sayap Naga Langit", "Damage +10% • hindar +5%")]
    y = 176
    for iid, t, s in backs:
        d = row(d, img, 832, y, 338, f"icon_item_{iid}.webp", t, s, "")
        y += 76
    btn(d, 842, y + 8, 318, 52, "Toko tab Punggung", BLUE, 20)
    fit_text(d, (1001, y + 92), "12 item punggung berpasif nyata",
             340, 18, BROWN, anchor="mm", bold=False)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.8.0-akademi-terlarang.png"))


def pertarungan():
    img, d = base("Pertarungan — Talenta & Mode Alam")
    rr(d, 84, 126, 520, 330, CREAM, GOLD, 3)
    img.alpha_composite(character(360, 1, 0), (150, 150))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (344, 162), "Ninja Lv.100 Kage", 400, 24, INK, anchor="mm")
    rr(d, 124, 404, 440, 26, RED, rad=8)
    fit_text(d, (344, 417), "HP 2.380/2.380", 300, 17,
             (255, 255, 255, 255), anchor="mm")
    rr(d, 676, 126, 520, 330, CREAM, GOLD, 3)
    img.alpha_composite(load("icon_skill_58.webp", (240, 240)), (816, 180))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (936, 162), "Raksasa Bara Kawah Lv.100", 460, 24, INK,
             anchor="mm")
    rr(d, 716, 404, 440, 26, RED, rad=8)
    fit_text(d, (936, 417), "HP 8.420/9.600", 300, 17,
             (255, 255, 255, 255), anchor="mm")
    fit_text(d, (640, 492), "Mode Alam aktif • Bara Siap • Perisai Roh",
             800, 20, TEAL, anchor="mm")
    btn(d, 84, 522, 252, 52, "✦ Kilau Cermin", PURPLE, 20)
    btn(d, 356, 522, 252, 52, "Mode Alam 4 giliran", GREEN, 20)
    btn(d, 628, 522, 252, 52, "Hewan: Penyerang", ORANGE, 20)
    btn(d, 900, 522, 296, 52, "AKSI ▶", RED, 24)
    labels = ["Serang", "Hindar", "Chakra", "Lari", "Jurus 1", "Jurus 2",
              "Jurus 3", "Jurus 4", "Jurus 5", "Jurus 6"]
    x = 84
    for lab in labels:
        btn(d, x, 592, 104, 56, lab, BROWN, 17)
        x += 112
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.8.0-pertarungan.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    talenta()
    berburu_gosok()
    akademi()
    pertarungan()
    print("pratinjau v2.8.0 selesai")
