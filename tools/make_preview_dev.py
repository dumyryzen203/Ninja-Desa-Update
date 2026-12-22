#!/usr/bin/env python3
"""Pratinjau menu developer / cheat tes Ninja Desa v1.3.0.

Menggambar ulang panel Mode Developer dengan PIL sebagai ilustrasi
desain prosedural. Ini BUKAN tangkapan layar HP.
Jalankan dari folder proyek:  python3 tools/make_preview_dev.py
Hasil: ~/workspace/your_files/ninja-desa-pratinjau-developer-1.3.0.png
"""
import os
from PIL import Image, ImageDraw, ImageFont

W, H = 1600, 1000
img = Image.new("RGB", (W, H), (27, 18, 11))
d = ImageDraw.Draw(img, "RGBA")


def font(sz, bold=True):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else \
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p, sz) if os.path.exists(p) else ImageFont.load_default()


def txt(s, x, y, sz=26, col=(62, 39, 35), anchor="la", bold=True):
    d.text((x, y), s, font=font(sz, bold), fill=col, anchor=anchor)


def rr(box, fill, outline=None, width=3, r=18):
    d.rounded_rectangle(box, radius=r, fill=fill, outline=outline, width=width)


# Latar senja sederhana
for i in range(H):
    t = i / H
    d.line([(0, i), (W, i)], fill=(int(43 + 60 * t), int(26 + 30 * t), int(38 - 10 * t)))
for mx, mh in [(60, 300), (300, 380), (1150, 340)]:
    d.polygon([(mx, 520), (mx + 190, 520 - mh), (mx + 380, 520)], fill=(74, 52, 84))
    d.polygon([(mx + 150, 520 - mh + 62), (mx + 190, 520 - mh), (mx + 230, 520 - mh + 62)],
              fill=(245, 245, 245))

txt("Ninja Desa: Jalan Elemen — Mode Developer v1.3.0", W / 2, 36, 42,
    (255, 213, 79), "ma")
txt("Cheat tes: emas, token, XP, level, jurus, hewan — hanya karakter aktif, langsung tersimpan",
    W / 2, 92, 25, (255, 248, 225), "ma")

# Panel perkamen
rr([90, 140, W - 90, 920], (255, 243, 214), (141, 110, 99), 5, 26)
rr([110, 160, W - 110, 900], None, (188, 170, 164), 2, 20)
txt("Mode Developer (Cheat Tes)", 150, 182, 40, (78, 42, 18))
txt("Emas 111.300", 1250, 182, 24, (109, 76, 65), "ra")
txt("Token 1.010 • Lv.5", 1250, 212, 24, (109, 76, 65), "ra")
rr([W - 300, 172, W - 150, 232], (142, 36, 36), (255, 213, 79), 3, 14)
txt("✕ Tutup", W - 225, 202, 27, (255, 255, 255), "mm")

rows = [
    ("Raka — Lv.5 • Api • DEV",
     "XP 230/305 • HP 230/230 • CP 145/145 • Emas 111.300 • Token 1.010", ""),
    ("+10.000 Emas", "Emas sekarang 111.300.", "Cheat ▶"),
    ("+100.000 Emas", "Untuk tes toko dan pandai besi.", "Cheat ▶"),
    ("+1.000 Token", "Token sekarang 1.010.", "Cheat ▶"),
    ("+1.000 XP", "Level naik lewat jalur normal. XP 230/305.", "Cheat ▶"),
    ("Naik 1 Level", "Sekarang Lv.5 dari maks 50.", "Cheat ▶"),
    ("Level Maksimum (50)", "HP & CP ikut pulih penuh.", "Cheat ▶"),
    ("Pulihkan HP & CP Penuh", "HP 230/230 • CP 145/145.", "Cheat ▶"),
    ("Ramuan +10 Semua Jenis", "HP Kecil x13 • HP Besar x10 • Pil Chakra x12 • Bekal x10.", "Cheat ▶"),
    ("Buka Semua Jurus Level 5", "Jurus elemen Api + jurus umum. Elemen lain tetap terkunci.", "Cheat ▶"),
    ("Semua Hewan + Pendamping Lv.50", "Pendamping Kucing Bara Lv.50.", "Cheat ▶"),
    ("Selesaikan Semua Misi (40)", "Selesai 40/40 • Gelar Penjaga Terakhir.", "Cheat ▶"),
]
y = 248
for title, sub, right in rows:
    rr([140, y, W - 140, y + 42], (255, 251, 235), (188, 170, 164), 2, 12)
    # lencana DEV kecil pada baris status
    txt(title, 168, y + 8, 24, (62, 39, 35))
    sub_x = max(660, 168 + d.textlength(title, font=font(24)) + 28)
    txt(sub, sub_x, y + 10, 20, (109, 76, 65), bold=False)
    if right:
        txt(right, W - 172, y + 21, 22, (46, 125, 50), "rm")
    y += 48

txt("… digulir untuk cheat lain: kontribusi klan, pandai besi maks, perlengkapan terbaik, poin arena",
    W / 2, y + 14, 22, (109, 76, 65), "ma", bold=False)
txt("Ilustrasi pratinjau dari desain prosedural v1.3.0 (bukan tangkapan layar HP). "
    "Buka lewat Desa → Atur → Mode Developer (Cheat Tes).",
    W / 2, 952, 23, (255, 248, 225), "ma", bold=False)

out = os.path.expanduser("~/workspace/your_files/ninja-desa-pratinjau-developer-1.3.0.png")
os.makedirs(os.path.dirname(out), exist_ok=True)
img.save(out)
print("preview ok:", out)
