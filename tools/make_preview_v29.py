#!/usr/bin/env python3
"""Pratinjau v2.9.0: loadout 8 jurus, evolusi+fusi hewan,
PvP tim 2v2/3v3 + Bluetooth, dan Toko Gaya. Ilustrasi komposit
aset asli game mengikuti tata letak layar sungguhan, bukan
tangkapan layar HP; angka contoh ilustrasi."""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from make_preview_v26 import (  # noqa: E402
    OUT, F, CREAM, INK, BROWN, GOLD, RED, GREEN, PURPLE,
    load, rr, character, base, fit_text, btn)
from PIL import Image, ImageDraw  # noqa: E402

BLUE = (21, 101, 192, 255)
TEAL = (0, 131, 143, 255)
ORANGE = (239, 108, 0, 255)


def loadout8():
    img, d = base("Atur Jurus Pertarungan")
    fit_text(d, (84, 118),
             "Ketuk slot, lalu ketuk jurus. 8 jurus tampil saat bertarung "
             "(vs versi lama slot 7-8 terkunci).", 1050, 21, BROWN)
    skills = [(38, "Segel Langit", "Lv.5 • 60 CP"),
              (0, "Bola Api Kecil", "Lv.5 • 14 CP"),
              (1, "Semburan Bara", "Lv.4 • 22 CP"),
              (20, "Lempar Kunai", "Lv.5 • 8 CP"),
              (24, "Perisai Desa", "Lv.3 • 20 CP"),
              (58, "Gerbang Bara", "Lv.2 • 70 CP"),
              (46, "Pukulan Gerbang", "Lv.5 • 18 CP"),
              (62, "Napas Alam", "Lv.1 • 40 CP")]
    for i, (sid, name, sub) in enumerate(skills):
        x = 84 + i * 138
        rr(d, x, 146, 128, 128,
           (255, 224, 130, 255) if i == 6 else CREAM,
           RED if i == 6 else GOLD, 3)
        fit_text(d, (x + 64, 166), f"SLOT {i + 1}", 118, 18,
                 RED if i == 6 else BROWN, anchor="mm")
        img.alpha_composite(load(f"icon_skill_{sid}.webp", (56, 56)),
                            (x + 36, 176))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (x + 64, 246), name, 118, 16, INK, anchor="mm")
        fit_text(d, (x + 64, 266), sub, 118, 14, BLUE, anchor="mm")
    fit_text(d, (84, 292), "Jurus yang kamu miliki (24) — terpasang 8/8",
             700, 22, INK)
    owned = [(2, "Dinding Api"), (3, "Naga Bara"), (21, "Lompat Bayang"),
             (22, "Sembuh Daun"), (25, "Kabut Tipis"), (27, "Segel CP"),
             (47, "Tendangan Bambu"), (52, "Tajam Pandang")]
    for i, (sid, name) in enumerate(owned):
        x = 84 + (i % 4) * 174
        y = 326 + (i // 4) * 148
        rr(d, x, y, 164, 138, CREAM, GOLD, 3)
        img.alpha_composite(load(f"icon_skill_{sid}.webp", (64, 64)),
                            (x + 50, y + 12))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (x + 82, y + 96), name, 154, 17, INK, anchor="mm")
        fit_text(d, (x + 82, y + 120), "Lv.3 • Serangan", 154, 15,
                 BROWN, anchor="mm")
    rr(d, 804, 326, 386, 296, CREAM, GOLD, 3)
    img.alpha_composite(load("icon_skill_46.webp", (110, 110)),
                        (942, 344))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (997, 486), "Pukulan Gerbang Desa", 360, 25, INK,
             anchor="mm")
    fit_text(d, (997, 518), "Taijutsu • Lv.5/10 • 18 CP • Tunggu 1",
             360, 19, BROWN, anchor="mm")
    fit_text(d, (997, 550), "Pukulan keras mengorbankan sedikit HP.",
             360, 18, BROWN, anchor="mm", bold=False)
    btn(d, 820, 566, 170, 44, "Terpasang Slot 7", GREEN, 18)
    btn(d, 1002, 566, 170, 44, "Latihan", BLUE, 18)
    btn(d, 84, 632, 300, 48, "✦ Isi Otomatis Terkuat", GREEN, 20)
    btn(d, 398, 632, 300, 48, "Kosongkan Slot 7", (142, 36, 36, 255), 20)
    btn(d, 804, 632, 386, 48, "✓ Selesai — Kembali", BLUE, 20)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.9.0-loadout8.png"))


def evolusi():
    img, d = base("Hewan, Evolusi & Villa")
    pets = [(0, "Kucing Bara Agung", "Pendamping Lv.34 ✓", 1),
            (1, "Burung Sungai", "Lv.12", 0),
            (2, "Katak Daun Raksasa", "Lv.41 • Evolusi 1", 1),
            (3, "Ratu Rubah Lentera", "Lv.63 • Evolusi 2", 2),
            (4, "Kura Gunung", "Lv.8", 0),
            (5, "Naga Awan Desa", "Lv.35 • Evolusi 1", 1),
            (6, "Naga Kristal Desa", "Hasil fusi Villa", 0)]
    for i, (pid, name, sub, stage) in enumerate(pets):
        x = 84 + (i % 4) * 174
        y = 140 + (i // 4) * 178
        rr(d, x, y, 164, 168, CREAM, RED if i == 0 else GOLD, 3)
        asset = f"pet_{pid}.webp" if stage == 0 else f"pet_{pid}_e{stage}.webp"
        img.alpha_composite(load(asset, (104, 104)), (x + 30, y + 8))
        d = ImageDraw.Draw(img, "RGBA")
        fit_text(d, (x + 82, y + 128), name, 156, 17, INK, anchor="mm")
        fit_text(d, (x + 82, y + 152), sub, 156, 15, GREEN, anchor="mm")
    rr(d, 84, 502, 686, 128, (224, 242, 241, 255), TEAL, 3)
    fit_text(d, (104, 534),
             "Fusi Villa: pilih 2 hewan cadangan → Naga Kristal Desa",
             646, 21, (0, 77, 64, 255))
    fit_text(d, (104, 562),
             "Bahan fusi hilang (bisa dibeli lagi).",
             400, 18, (0, 105, 92, 255), bold=False)
    fit_text(d, (104, 594), "Terpilih: Burung Sungai + Kura Gunung",
             400, 19, (0, 77, 64, 255))
    btn(d, 520, 568, 230, 50, "Fusi Sekarang", TEAL, 20)
    rr(d, 804, 140, 386, 490, CREAM, GOLD, 3)
    img.alpha_composite(load("pet_0_e1.webp", (200, 200)), (897, 154))
    d = ImageDraw.Draw(img, "RGBA")
    fit_text(d, (997, 386), "Kucing Bara Agung", 360, 28, INK, anchor="mm")
    fit_text(d, (997, 420), "Berevolusi jadi Raja Kucing Bara di Lv.60",
             360, 18, PURPLE, anchor="mm")
    fit_text(d, (997, 450), "Serang +19 • HP +144 • Kekuatan 35 (160%)",
             360, 20, INK, anchor="mm")
    fit_text(d, (997, 480), "Lv.34/100 • Cabang Api • Pendamping ✓",
             360, 18, GREEN, anchor="mm")
    btn(d, 862, 512, 270, 48, "Pendamping ✓", BROWN, 20)
    fit_text(d, (997, 592), "Evolusi Lv.30 & Lv.60: gambar, ukuran,",
             360, 18, BROWN, anchor="mm", bold=False)
    fit_text(d, (997, 616), "statistik + kemampuan status/perisai.",
             360, 18, BROWN, anchor="mm", bold=False)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.9.0-evolusi-hewan.png"))


def pvp_tim_bt():
    img, d = base("PvP WiFi & Bluetooth")
    for i, label in enumerate(["1v1 duel", "2v2 tim", "3v3 tim"]):
        btn(d, 400 + i * 170, 112, 160, 50, label,
            RED if i == 2 else BROWN, 20)
    fit_text(d, (640, 188),
             "Tiap pemain + 2 rekan AI timnya. Pemain utama tumbang = "
             "tim kalah. Ketuk pelat rekan lawan untuk target.",
             980, 20, BROWN, anchor="mm")
    fit_text(d, (170, 228),
             "Mode 3v3: kamu + 2 rekan AI dari timmu. Lawan harus v2.9.0.",
             940, 21, BROWN)
    fit_text(d, (170, 256),
             "WiFi: jaringan/hotspot sama. Bluetooth: HP berdekatan.",
             940, 21, BROWN)
    btn(d, 170, 292, 300, 66, "Buat Ruang WiFi", GREEN, 21)
    btn(d, 490, 292, 300, 66, "Cari Ruang WiFi", BLUE, 21)
    btn(d, 810, 292, 300, 66, "Gabung IP Manual", PURPLE, 21)
    btn(d, 170, 372, 300, 66, "Buat Ruang Bluetooth", TEAL, 21)
    btn(d, 490, 372, 300, 66, "Cari Perangkat BT", TEAL, 21)
    btn(d, 810, 372, 300, 66, "HP Terlihat (BT)", (0, 105, 92, 255), 21)
    btn(d, 290, 456, 700, 54,
        "Berpasangan: Infinix NOTE 30 (AA:BB:CC:DD:EE:FF)", TEAL, 19)
    btn(d, 290, 518, 700, 54, "Ruangan Teman (192.168.1.5)", ORANGE, 19)
    btn(d, 170, 596, 200, 56, "Batal", (142, 36, 36, 255), 20)
    btn(d, 390, 596, 280, 56, "⚔ Atur Jurus (8/8)", PURPLE, 20)
    fit_text(d, (950, 632), "Tanpa internet.", 170, 20, BROWN)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.9.0-pvp-tim-bluetooth.png"))


def toko_gaya():
    img, d = base("Toko Gaya")
    for i, label in enumerate(["Rambut", "Pakaian", "Ikat Kepala",
                               "Aksesori"]):
        btn(d, 84 + i * 176, 140, 166, 52, label,
            RED if i == 3 else PURPLE, 20)
    fit_text(d, (84, 206),
             "Profil Emas: 4 gaya gratis, sisanya diskon 50%.",
             686, 20, BROWN)
    accs = [("Kacamata Bintang", "750 emas + 5 token"),
            ("Syal Lentera", "600 emas + 3 token"),
            ("Topi Daun Lebar", "Dimiliki — ketuk pakai"),
            ("Anting Kristal Arus", "900 emas + 6 token"),
            ("Topeng Setengah Bulan", "1.100 emas + 9 token"),
            ("Mahkota Mini Emas", "Terpakai ✓")]
    for i, (name, sub) in enumerate(accs):
        x = 84 + (i % 4) * 174
        y = 240 + (i // 4) * 186
        rr(d, x, y, 164, 176, CREAM, RED if i == 5 else GOLD, 3)
        img.alpha_composite(character(150, 0, 0), (x + 7, y + 18))
        d = ImageDraw.Draw(img, "RGBA")
        if i == 5:  # mahkota mini emas
            d.polygon([(x + 52, y + 42), (x + 52, y + 18), (x + 68, y + 34),
                       (x + 82, y + 12), (x + 96, y + 34), (x + 112, y + 18),
                       (x + 112, y + 42)], fill=(255, 193, 7, 255),
                      outline=(141, 110, 0, 255))
            d.ellipse([x + 76, y + 30, x + 88, y + 42],
                      fill=(229, 57, 53, 255))
        fit_text(d, (x + 82, y + 136), name, 156, 17, INK, anchor="mm")
        fit_text(d, (x + 82, y + 160), sub, 156, 15,
                 GREEN if "Terpakai" in sub or "Dimiliki" in sub
                 else (183, 121, 31, 255), anchor="mm")
    rr(d, 804, 140, 386, 490, CREAM, GOLD, 3)
    img.alpha_composite(character(320, 0, 0), (837, 170))
    d = ImageDraw.Draw(img, "RGBA")
    d.polygon([(952, 216), (952, 178), (976, 202), (997, 168),
               (1018, 202), (1042, 178), (1042, 216)],
              fill=(255, 193, 7, 255), outline=(141, 110, 0, 255))
    d.ellipse([988, 198, 1006, 216], fill=(229, 57, 53, 255))
    fit_text(d, (997, 492), "Ninja • Profil Emas Desa", 360, 24, INK,
             anchor="mm")
    fit_text(d, (997, 524),
             "Rambut Emas Lentera • Mahkota Mini Emas", 360, 18, PURPLE,
             anchor="mm")
    fit_text(d, (997, 554), "Emas 12.400 • Token 320", 360, 20,
             (141, 110, 0, 255), anchor="mm")
    btn(d, 862, 572, 270, 48, "Lepas Aksesori", (142, 36, 36, 255), 20)
    img.convert("RGB").save(os.path.join(
        OUT, "pratinjau-ninja-desa-2.9.0-toko-gaya.png"))


if __name__ == "__main__":
    loadout8()
    evolusi()
    pvp_tim_bt()
    toko_gaya()
    print("4 pratinjau v2.9.0 dibuat di", OUT)
