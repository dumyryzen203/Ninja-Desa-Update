#!/usr/bin/env python3
"""Ikon launcher orisinal Ninja Desa v1.2.0: wajah chibi digambar sendiri
dengan PIL (langit senja, pagoda, lentera, syal, kunai). Tanpa aset game lain.
Jalankan dari folder proyek: python3 tools/make_icon.py"""
import os
from PIL import Image, ImageDraw

def draw_icon(size):
    img = Image.new("RGB", (size, size), (36, 20, 71))
    d = ImageDraw.Draw(img, "RGBA")
    s = size / 192.0
    R = lambda v: v * s
    for i in range(24):
        f = i / 23
        col = (int(36 + 219 * f), int(20 + 106 * f), 71)
        d.rectangle([0, R(i * 6), size, R((i + 1) * 6 + 1)], fill=col)
    d.ellipse([R(132), R(8), R(184), R(60)], fill=(255, 213, 79))
    d.ellipse([R(142), R(18), R(174), R(50)], fill=(255, 236, 179))
    for i in range(14):
        x, y = (i * 53) % 180 + 6, (i * 29) % 62 + 6
        d.ellipse([R(x - 2), R(y - 2), R(x + 2), R(y + 2)], fill=(255, 248, 225, 200))
    d.polygon([(R(-10), R(150)), (R(52), R(88)), (R(116), R(150))], fill=(62, 74, 122))
    d.polygon([(R(96), R(150)), (R(158), R(96)), (R(202), R(150))], fill=(70, 83, 138))
    for i in range(3):
        w, x, y = 64 - i * 13, 8 + i * 6, 146 - i * 30
        d.rectangle([R(x + 9), R(y - 22), R(x + w - 9), R(y)], fill=(246, 231, 200))
        d.rectangle([R(x + w / 2 - 6), R(y - 18), R(x + w / 2 + 6), R(y - 4)], fill=(255, 201, 94))
        d.polygon([(R(x - 5), R(y - 20)), (R(x + w / 2), R(y - 40)), (R(x + w + 5), R(y - 20))], fill=(142, 36, 36))
    d.rectangle([0, R(148), size, size], fill=(85, 112, 47))
    d.rectangle([0, R(148), size, R(156)], fill=(110, 140, 64))
    for cx in (30, 162):
        d.line([R(cx), R(52), R(cx), R(66)], fill=(62, 39, 35), width=max(2, int(R(3))))
        d.ellipse([R(cx - 11), R(64), R(cx + 11), R(92)], fill=(255, 112, 67))
        d.ellipse([R(cx - 6), R(70), R(cx + 6), R(86)], fill=(255, 213, 79))
    d.polygon([(R(70), R(138)), (R(26), R(158)), (R(20), R(180)), (R(66), R(164))], fill=(46, 125, 50))
    d.polygon([(R(72), R(132)), (R(38), R(146)), (R(36), R(164)), (R(68), R(156))], fill=(102, 187, 106))
    d.polygon([(R(58), R(192)), (R(66), R(140)), (R(126), R(140)), (R(134), R(192))], fill=(21, 101, 192))
    d.polygon([(R(78), R(140)), (R(96), R(162)), (R(114), R(140))], fill=(255, 243, 214))
    d.line([R(60), R(176), R(132), R(176)], fill=(255, 213, 79), width=max(2, int(R(7))))
    d.polygon([(R(126), R(158)), (R(172), R(132)), (R(132), R(172))], fill=(236, 239, 241))
    d.polygon([(R(128), R(164)), (R(172), R(132)), (R(132), R(172))], fill=(176, 190, 197))
    d.ellipse([R(112), R(162), R(130), R(180)], outline=(120, 144, 156), width=max(2, int(R(4))))
    d.ellipse([R(44), R(96), R(64), R(118)], fill=(255, 204, 153))
    d.ellipse([R(128), R(96), R(148), R(118)], fill=(255, 204, 153))
    d.ellipse([R(50), R(56), R(142), R(148)], fill=(255, 204, 153))
    d.ellipse([R(66), R(122), R(126), R(148)], fill=(255, 217, 176))
    hair = (38, 50, 56)
    for i, h in enumerate((34, 52, 44, 56, 32)):
        cx = 62 + i * 17
        d.polygon([(R(cx - 13), R(76)), (R(cx + 2), R(76 - h)), (R(cx + 15), R(74))], fill=hair)
        d.polygon([(R(cx - 5), R(72)), (R(cx + 1), R(84 - h)), (R(cx + 7), R(70))], fill=(84, 110, 122))
    d.pieslice([R(50), R(52), R(142), R(104)], 180, 360, fill=hair)
    d.ellipse([R(66), R(56), R(104), R(72)], fill=(84, 110, 122))
    d.line([R(52), R(92), R(28), R(124)], fill=(198, 40, 40), width=max(2, int(R(9))))
    d.rounded_rectangle([R(49), R(80), R(143), R(104)], radius=R(8), fill=(198, 40, 40))
    d.line([R(54), R(84), R(138), R(84)], fill=(239, 83, 80), width=max(2, int(R(4))))
    d.rounded_rectangle([R(79), R(82), R(113), R(102)], radius=R(4), fill=(207, 216, 220),
                        outline=(120, 144, 156), width=max(1, int(R(2))))
    d.polygon([(R(88), R(99)), (R(90), R(88)), (R(104), R(84)), (R(102), R(96)), (R(94), R(100))], fill=(46, 125, 50))
    d.line([R(89), R(98), R(102), R(86)], fill=(27, 94, 32), width=max(1, int(R(2))))
    for cx in (78, 114):
        d.ellipse([R(cx - 7), R(108), R(cx + 7), R(126)], fill=(38, 50, 56))
        d.ellipse([R(cx - 4), R(110), R(cx + 1), R(116)], fill=(255, 255, 255))
    d.line([R(68), R(106), R(86), R(104)], fill=(78, 52, 46), width=max(2, int(R(4))))
    d.line([R(106), R(104), R(124), R(106)], fill=(78, 52, 46), width=max(2, int(R(4))))
    d.arc([R(84), R(120), R(108), R(140)], 20, 160, fill=(141, 85, 36), width=max(2, int(R(4))))
    d.ellipse([R(58), R(122), R(76), R(134)], fill=(255, 138, 128, 110))
    d.ellipse([R(116), R(122), R(134), R(134)], fill=(255, 138, 128, 110))
    return img

for name, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96), ("xxhdpi", 144), ("xxxhdpi", 192)]:
    os.makedirs(f"res/mipmap-{name}", exist_ok=True)
    draw_icon(size).save(f"res/mipmap-{name}/ic_launcher.png")
print("icons ok (orisinal v1.2.0)")
