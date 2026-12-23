#!/usr/bin/env python3
"""Generator aset evolusi & fusi hewan Ninja Desa v2.9.0 (deterministik).

Dari aset hewan orisinal pet_0..pet_5.webp dibuat:
- pet_6.webp      Naga Kristal Desa (hasil fusi, recolor kristal pet_5
                  + serpihan kristal orisinal)
- pet_<id>_e1.webp evolusi Lv.30: warna lebih pekat, aura cincin,
                  hewan sedikit lebih besar, percikan cahaya.
- pet_<id>_e2.webp evolusi Lv.60: aura emas ganda, mahkota kecil,
                  hewan lebih besar lagi, percikan lebih banyak.
Semua gambar turunan dari aset orisinal game sendiri; seed tetap.
"""
import colorsys
import math
import os
import random

from PIL import Image, ImageDraw, ImageEnhance, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
ART = os.path.join(ROOT, "assets", "art")
SIZE = 1024


def hue_shift(img, shift, sat_mul=1.0, val_mul=1.0):
    """Geser hue piksel tak transparan; alfa dipertahankan."""
    rgba = img.convert("RGBA")
    px = rgba.load()
    w, h = rgba.size
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            hh, ss, vv = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
            hh = (hh + shift) % 1.0
            ss = min(1.0, ss * sat_mul)
            vv = min(1.0, vv * val_mul)
            r2, g2, b2 = colorsys.hsv_to_rgb(hh, ss, vv)
            px[x, y] = (int(r2 * 255), int(g2 * 255), int(b2 * 255), a)
    return rgba


def scaled_pet(img, scale):
    """Perbesar hewan di tengah kanvas transparan yang sama."""
    bbox = img.getbbox()
    if bbox is None:
        return img
    crop = img.crop(bbox)
    nw = min(SIZE, int(crop.width * scale))
    nh = min(SIZE, int(crop.height * scale))
    crop = crop.resize((nw, nh), Image.LANCZOS)
    out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    out.alpha_composite(crop, ((SIZE - nw) // 2, SIZE - nh - 40))
    return out


def aura(draw, cx, cy, r, color, width):
    draw.ellipse([cx - r, cy - r * 0.92, cx + r, cy + r * 0.92],
                 outline=color, width=width)


def sparkles(draw, rng, n, color):
    for _ in range(n):
        x = rng.randint(90, SIZE - 90)
        y = rng.randint(90, SIZE - 160)
        r = rng.randint(8, 20)
        draw.polygon([(x, y - r), (x + r // 3, y - r // 3), (x + r, y),
                      (x + r // 3, y + r // 3), (x, y + r),
                      (x - r // 3, y + r // 3), (x - r, y),
                      (x - r // 3, y - r // 3)], fill=color)


def crown(draw, cx, cy, s):
    pts = [(cx - 90 * s, cy), (cx - 90 * s, cy - 70 * s),
           (cx - 45 * s, cy - 30 * s), (cx, cy - 95 * s),
           (cx + 45 * s, cy - 30 * s), (cx + 90 * s, cy - 70 * s),
           (cx + 90 * s, cy)]
    draw.polygon(pts, fill=(255, 193, 7, 255), outline=(141, 110, 0, 255))
    for dx in (-45, 0, 45):
        draw.ellipse([cx + dx * s - 11 * s, cy - 34 * s,
                      cx + dx * s + 11 * s, cy - 12 * s],
                     fill=(229, 57, 53, 255))


def crystals(draw, rng, color):
    for cx, cy, hgt in [(150, 900, 260), (240, 930, 180),
                        (880, 900, 280), (790, 935, 190)]:
        w = hgt // 4
        draw.polygon([(cx - w, cy), (cx, cy - hgt), (cx + w, cy)],
                     fill=color, outline=(255, 255, 255, 220))
        draw.line([(cx, cy - hgt), (cx, cy)], fill=(255, 255, 255, 180),
                  width=5)


def make_evo(base, pet_id, stage):
    rng = random.Random(2900 + pet_id * 17 + stage)
    if stage == 1:
        img = hue_shift(base, 0.03, sat_mul=1.25, val_mul=1.05)
        img = scaled_pet(img, 1.12)
        aura_color = (255, 213, 79, 200)
    else:
        img = hue_shift(base, 0.07, sat_mul=1.45, val_mul=1.10)
        img = ImageEnhance.Contrast(img).enhance(1.08)
        img = scaled_pet(img, 1.24)
        aura_color = (255, 193, 7, 235)
    glow = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    aura(gd, SIZE // 2, SIZE // 2 + 30, 430, aura_color, 26 if stage == 2 else 18)
    if stage == 2:
        aura(gd, SIZE // 2, SIZE // 2 + 30, 372, (255, 241, 118, 200), 12)
    glow = glow.filter(ImageFilter.GaussianBlur(6))
    out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    out.alpha_composite(glow)
    out.alpha_composite(img)
    d = ImageDraw.Draw(out)
    sparkles(d, rng, 14 if stage == 1 else 26,
             (255, 241, 118, 235) if stage == 2 else (255, 255, 255, 220))
    if stage == 2:
        crown(d, SIZE // 2, 150, 1.0)
    return out


def make_fusion(base_dragon):
    rng = random.Random(2906)
    img = hue_shift(base_dragon, 0.42, sat_mul=0.85, val_mul=1.18)
    img = scaled_pet(img, 1.10)
    out = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    glow = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    aura(gd, SIZE // 2, SIZE // 2 + 30, 435, (128, 222, 234, 220), 22)
    aura(gd, SIZE // 2, SIZE // 2 + 30, 378, (224, 247, 250, 190), 10)
    out.alpha_composite(glow.filter(ImageFilter.GaussianBlur(6)))
    out.alpha_composite(img)
    d = ImageDraw.Draw(out)
    crystals(d, rng, (128, 222, 234, 235))
    sparkles(d, rng, 22, (224, 247, 250, 240))
    return out


def save(img, name):
    # 512px cukup untuk tampil hewan (maks ~230px desain) dan hemat kuota.
    path = os.path.join(ART, name)
    img.resize((512, 512), Image.LANCZOS).save(
        path, "WEBP", quality=88, method=6)
    print(name, os.path.getsize(path))


def main():
    bases = {}
    for i in range(6):
        bases[i] = Image.open(os.path.join(ART, f"pet_{i}.webp")).convert("RGBA")
    fusion = make_fusion(bases[5])
    save(fusion, "pet_6.webp")
    bases[6] = fusion
    for i in range(7):
        for stage in (1, 2):
            save(make_evo(bases[i], i, stage), f"pet_{i}_e{stage}.webp")


if __name__ == "__main__":
    main()
