#!/usr/bin/env python3
"""Pratinjau v2.5.2: desa Low digambar pada permukaan internal
960x540 sungguhan (aset di-decode ukuran Low v2.5.2: bangunan 186,
karakter terakit satu bitmap) lalu diskalakan ke 1280x720 seperti
di layar; dan panel Pengaturan dengan baris Info Performa (angka
contoh ilustrasi — angka nyata diukur di HP pengguna).
Ilustrasi komposit aset asli, bukan tangkapan layar HP."""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ART = os.path.join(ROOT, "assets", "art")
OUT = os.path.expanduser("~/workspace/your_files")
F = lambda s: ImageFont.truetype(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf", s)
FP = lambda s: ImageFont.truetype(
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf", s)


def load(name, size):
    im = Image.open(os.path.join(ART, name)).convert("RGBA")
    return im.resize(size, Image.LANCZOS)


def rr(d, x, y, w, h, fill, outline=None, width=3, rad=14):
    d.rounded_rectangle([x, y, x + w, y + h], rad, fill=fill,
                        outline=outline, width=width)


def character_composite(px=288, pose=0, element=0):
    """Satu bitmap terakit seperti cache komposit v2.5.2."""
    out = Image.new("RGBA", (px, px * 352 // 448), (0, 0, 0, 0))
    layer = int(px * 252 / 448)
    ox, oy = int(px * 190 / 448), int(px * 232 / 448)
    for name in [f"char_scarf_g0_p{pose}_e{element}.webp",
                 f"char_body_g0_p{pose}.webp",
                 f"char_outfit_g0_p{pose}.webp",
                 f"char_hair_g0_p{pose}.webp",
                 f"char_headband_g0_p{pose}_e{element}.webp",
                 f"char_plate_g0_p{pose}_e{element}.webp"]:
        out.alpha_composite(load(name, (layer, layer)),
                            (ox - layer // 2, oy - int(layer * 166 / 252)))
    return out


def village_low():
    # Permukaan internal Low 960x540; koordinat desain diskala 0,75.
    img = load("bg_village.webp", (960, 540)).convert("RGB")
    img = img.convert("RGBA")
    k = 0.75
    pos = [(215, 315), (430, 262), (650, 295), (870, 262), (1085, 315),
           (215, 512), (430, 470), (650, 512), (870, 470), (1085, 512)]
    names = ['misi', 'akademi', 'toko', 'arena', 'hewan', 'latihan',
             'markas', 'perjalanan', 'pandai', 'berburu']
    labels = ['Misi', 'Akademi', 'Toko', 'Arena', 'Hewan', 'Latihan',
              'Markas', 'Perjalanan', 'Pandai Besi', 'Rumah Berburu']
    for (x, y), n, lab in zip(pos, names, labels):
        b = load(f"building_{names.index(n)}_{n}.webp", (186, 186))
        img.alpha_composite(b, (int(x * k) - 93, int((y + 116) * k) - 186))
        d = ImageDraw.Draw(img, 'RGBA')
        w = max(120, d.textlength(lab, font=F(19)) + 48)
        rr(d, x * k - w / 2, (y - 106) * k, w, 35, (90, 53, 23, 255),
           (255, 213, 79, 255), 2, 10)
        d.text((x * k + 10, (y - 83) * k), lab, font=F(19),
               fill=(255, 248, 225, 255), anchor="mm")
    comp = character_composite()
    cw = int(448 * 0.8 * k)
    comp = comp.resize((cw, int(cw * 352 / 448)), Image.BILINEAR)
    img.alpha_composite(comp, (int(640 * k - 190 * 0.8 * k),
                               int(618 * k - 232 * 0.8 * k)))
    pet = load("pet_3.webp", (78, 78))
    img.alpha_composite(pet, (int(730 * k) - 39, int(702 * k) - 78))
    d = ImageDraw.Draw(img, 'RGBA')
    rr(d, 12, 10, 390, 78, (43, 26, 14, 255), (255, 213, 79, 255), 2, 10)
    d.text((96, 22), "Ninja  Lv.100 Kage", font=F(21),
           fill=(255, 248, 225, 255))
    rr(d, 96, 50, 285, 15, (229, 57, 53, 255), rad=7)
    d.text((238, 57), "HP 2130/2130", font=F(12),
           fill=(255, 255, 255, 255), anchor="mm")
    rr(d, 96, 69, 285, 14, (30, 136, 229, 255), rad=7)
    d.text((238, 76), "CP 1190/1190", font=F(11),
           fill=(255, 255, 255, 255), anchor="mm")
    for x, col, val in [(654, (255, 193, 7, 255), "651.981"),
                        (804, (186, 104, 200, 255), "130.725")]:
        rr(d, x, 10, 144, 48, (43, 26, 14, 255), col, 2, 10)
        d.ellipse([x + 10, 19, x + 40, 49], fill=col)
        d.text((x + 50, 34), val, font=F(20), fill=(255, 236, 179, 255),
               anchor="lm")
    rr(d, 12, 96, 225, 33, (74, 20, 140, 255), (255, 213, 79, 255), 2, 10)
    d.text((124, 112), "Event BUKA - tutup 30 Des", font=F(14),
           fill=(255, 248, 225, 255), anchor="mm")
    d.ellipse([445, 472, 515, 542], fill=(198, 40, 40, 255),
              outline=(255, 213, 79, 255), width=3)
    d.text((480, 507), "MISI", font=F(18), fill=(255, 255, 255, 255),
           anchor="mm")
    for i, lab in enumerate(['Jurus', 'Toko', 'Tas', 'Hewan', 'Profil',
                             'Klan']):
        bx = 18 + i * 90 if i < 3 else 543 + (i - 3) * 90
        rr(d, bx, 480, 84, 42, (78, 42, 18, 255), (255, 213, 79, 255), 2, 10)
        d.text((bx + 42, 501), lab, font=F(15), fill=(255, 213, 79, 255),
               anchor="mm")
    d.ellipse([897, 474, 948, 525], fill=(78, 42, 18, 255),
              outline=(255, 213, 79, 255), width=2)
    d.text((922, 500), "⚙", font=F(26), fill=(255, 213, 79, 255),
           anchor="mm")
    # Skala sekali ke ukuran tampil seperti di layar HP.
    img.convert("RGB").resize((1280, 720), Image.BILINEAR).save(
        os.path.join(OUT, "ninja-desa-desa-low-2.5.2.png"))


def perf_panel():
    img = load("bg_village.webp", (960, 540)).convert("RGBA")
    d = ImageDraw.Draw(img, 'RGBA')
    rr(d, 38, 27, 884, 500, (255, 243, 214, 255), (109, 59, 18, 255), 4, 18)
    d.text((69, 52), "Pengaturan", font=F(32), fill=(78, 42, 18, 255))
    rr(d, 795, 44, 105, 44, (142, 36, 36, 255), (78, 42, 18, 255), 2, 12)
    d.text((847, 66), "✕ Tutup", font=F(19), fill=(255, 255, 255, 255),
           anchor="mm")
    rows = [
        ("Info Performa (screenshot untuk laporan)",
         "Grafik Low • render 960x540 • layar 2400x1080", ""),
        ("Gambar rata-rata 3,8 ms • maks 9,1 ms",
         "FPS terakhir 14,9 • gambar ulang 0/detik", ""),
        ("Cache bitmap 8,4 MB • decode layar ini 0",
         "Screenshot 3 baris ini bila masih berat.", ""),
        ("Grafik Low  ✓ AKTIF",
         "Render 960x540, karakter terakit, maks 15 fps.", "Aktif"),
        ("Grafik Medium",
         "Seimbang (bawaan): render maks 1600x900.", "Pakai"),
        ("Grafik High",
         "Render layar penuh, detail & partikel lengkap.", "Pakai"),
    ]
    y = 105
    for title, sub, right in rows:
        rr(d, 63, y, 818, 64, (255, 251, 235, 255), (188, 170, 164, 255),
           2, 12)
        d.text((84, y + 12), title, font=F(19), fill=(62, 39, 35, 255))
        # bungkus sub sederhana 2 baris
        words, lines, cur = sub.split(), [], ""
        for w in words:
            t = (cur + " " + w).strip()
            if d.textlength(t, font=FP(15)) > 600 and cur:
                lines.append(cur); cur = w
            else:
                cur = t
        if cur:
            lines.append(cur)
        for i, ln in enumerate(lines[:2]):
            d.text((84, y + 36 + i * 16), ln, font=FP(15),
                   fill=(109, 76, 65, 255))
        if right:
            d.text((798, y + 32), right, font=F(19),
                   fill=(46, 125, 50, 255), anchor="mm")
        y += 68
    d.text((480, 516), "Angka contoh ilustrasi — angka nyata diukur di HP",
           font=FP(14), fill=(109, 76, 65, 255), anchor="mm")
    img.convert("RGB").resize((1280, 720), Image.BILINEAR).save(
        os.path.join(OUT, "ninja-desa-info-performa-2.5.2.png"))


if __name__ == "__main__":
    village_low()
    perf_panel()
    print("pratinjau v2.5.2 selesai")
