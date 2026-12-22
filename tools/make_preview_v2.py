#!/usr/bin/env python3
"""Pratinjau v2.0.0 Ninja Desa: katalog, jurus, strip animasi, contoh layar.
Ilustrasi prosedural dari desain game (PIL), BUKAN tangkapan layar HP dan
bukan aset game lain. Jalankan: python3 tools/make_preview_v2.py
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

OUT = os.path.expanduser("~/workspace/your_files")
def font(sz, bold=True):
    p = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else \
        "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    return ImageFont.truetype(p, sz)
def C(hexv): return tuple(int(hexv[i:i+2], 16) for i in (0, 2, 4))

WEAPONS = [("Kunai Latihan","CFD8DC","5D4037"),("Katana Bambu","D7B98A","2E7D32"),
 ("Pedang Sungai","81D4FA","01579B"),("Pedang Penjaga Desa","FFD54F","6A1B9A"),
 ("Shuriken Bambu","AED581","558B2F"),("Belati Arus","4FC3F7","01579B"),
 ("Tongkat Lentera","8D5A2B","FFB74D"),("Busur Hutan","6D4C41","43A047"),
 ("Sabit Bulan","ECEFF1","6A1B9A"),("Cakar Baja","B0BEC5","37474F"),
 ("Rantai Jangkar","78909C","263238"),("Kipas Badai","66BB6A","FFD54F"),
 ("Tombak Bambu","9CCC65","33691E"),("Kapak Kayu Besar","BCAAA4","5D4037"),
 ("Pedang Kembar Daun","43A047","FFD54F"),("Tongkat Naga Awan","8E6BC8","FFD54F")]
CLOTHES = [("Pakaian Latihan","90A4AE"),("Rompi Hijau","2E7D32"),("Jubah Festival","AD1457"),
 ("Jubah Kepala Desa","6A1B9A"),("Jubah Sakura","F48FB1"),("Rompi Sungai","1565C0"),
 ("Mantel Lentera","EF6C00"),("Jubah Kabut","7E7AA8"),("Armor Bambu","558B2F"),
 ("Jubah Bara","263238"),("Mantel Petir","F9A825"),("Jubah Lima Warna","37474F")]
ACCESS = [("Ikat Kain","BCAAA4"),("Ikat Kepala Biru","1565C0"),("Ikat Kepala Merah","C62828"),
 ("Ikat Kepala Emas","FFD54F"),("Ikat Sakura","F48FB1"),("Ikat Sungai","29B6F6"),
 ("Ikat Lentera","FB8C00"),("Mahkota Daun","66BB6A"),
 ("Sarung Tangan Kain","D7CCC8"),("Sarung Tangan Kulit","8D5A2B"),
 ("Sarung Tangan Baja","78909C"),("Sarung Tangan Petir","F9A825"),
 ("Sarung Bara","E65100"),("Sarung Es","B3E5FC"),("Sarung Rantai","546E7A"),("Sarung Naga","6A1B9A"),
 ("Sandal Kayu","A1887F"),("Sepatu Lari","42A5F5"),("Sepatu Senyap","37474F"),
 ("Sepatu Angin","66BB6A"),("Sepatu Sakura","F48FB1"),("Sepatu Arus","1E88E5"),
 ("Sepatu Lentera","FB8C00"),("Sepatu Badai","00ACC1"),
 ("Jimat Daun","66BB6A"),("Jimat Sungai","29B6F6"),("Jimat Gunung","8D6E63"),
 ("Jimat Lima Elemen","AB47BC"),("Jimat Sakura","F48FB1"),("Jimat Lentera","FFB74D"),
 ("Jimat Arus","4FC3F7"),("Jimat Naga Awan","8E6BC8")]
POTIONS = [("Ramuan HP Kecil","E53935"),("Ramuan HP Besar","B71C1C"),
 ("Pil Chakra","1E88E5"),("Bekal Desa","FFA726")]
SKILLS = [("Semburan Bara","Api"),("Lingkaran Api","Api"),("Hujan Meteor Kecil","Api"),("Naga Bara Desa","Api"),
 ("Pisau Air","Air"),("Duri Es Sungai","Air"),("Gelombang Pasang","Air"),("Naga Air Danau","Air"),
 ("Sengatan Kilat","Petir"),("Rantai Petir","Petir"),("Badai Halilintar","Petir"),("Garuda Petir","Petir"),
 ("Pukulan Batu","Tanah"),("Dinding Tanah","Tanah"),("Gempa Kecil","Tanah"),("Raksasa Batu","Tanah"),
 ("Pusaran Daun","Angin"),("Tornado Hijau","Angin"),("Ribuan Pisau Angin","Angin"),("Elang Badai","Angin"),
 ("Lempar Kunai","Umum"),("Racun Hutan","Umum"),("Klon Bayangan","Umum"),("Napas Pemulihan","Umum"),
 ("Pukulan Beruntun","Umum"),("Segel Peledak","Umum"),("Langkah Ringan","Umum"),("Tubuh Baja","Umum"),
 ("Mode Alam Desa","Umum"),("Aura Penjaga","Umum"),("Penghalang Gulungan","Umum"),("Fokus Alam","Umum")]
ELEM_COL = {"Api":C("E65100"),"Air":C("1565C0"),"Petir":C("F9A825"),"Tanah":C("6D4C41"),
            "Angin":C("2E7D32"),"Umum":C("6A1B9A")}

def weapon_icon(d, x, y, s, variant, prim, sec):
    prim, sec = C(prim), C(sec)
    if variant == 4:  # shuriken
        for k in range(4):
            a = k*math.pi/2 + .4
            d.polygon([(x,y),(x+math.cos(a)*s,y+math.sin(a)*s),
                       (x+math.cos(a+.7)*s*.45,y+math.sin(a+.7)*s*.45)], fill=prim, outline=sec)
        d.ellipse([x-s*.2,y-s*.2,x+s*.2,y+s*.2], fill=sec)
    elif variant == 7:  # busur
        d.arc([x-s*.7,y-s,x+s*.7,y+s], 300, 60, fill=prim, width=max(3,int(s*.14)))
        d.line([x+s*.35,y-s*.87,x+s*.35,y+s*.87], fill=sec, width=3)
        d.line([x-s*.5,y,x+s*.8,y], fill=sec, width=4)
        d.polygon([(x+s*.8,y),(x+s*.55,y-s*.16),(x+s*.55,y+s*.16)], fill=prim)
    elif variant == 8:  # sabit
        d.pieslice([x-s,y-s,x+s,y+s], 300, 130, fill=prim, outline=sec)
        d.ellipse([x-s*.55,y-s*.75,x+s*.75,y+s*.55], fill=(255,251,235))
        d.line([x-s*.2,y+s*.55,x-s*.55,y+s], fill=sec, width=max(4,int(s*.16)))
    elif variant == 9:  # cakar
        for k in (-1,0,1):
            d.polygon([(x+k*s*.4-s*.1,y+s*.5),(x+k*s*.55,y-s),(x+k*s*.4+s*.18,y+s*.5)], fill=prim, outline=sec)
        d.rounded_rectangle([x-s*.6,y+s*.45,x+s*.6,y+s*.85], radius=8, fill=sec)
    elif variant == 10:  # rantai jangkar
        for k in range(5):
            cx, cy = x-s*.7+k*s*.3, y+s*.6-k*s*.22
            d.ellipse([cx-s*.16,cy-s*.16,cx+s*.16,cy+s*.16], outline=prim, width=5)
        d.line([x+s*.55,y-s*.75,x+s*.55,y+s*.15], fill=sec, width=7)
        d.arc([x+s*.05,y-s*.35,x+s*1.05,y+s*.65], 20, 160, fill=sec, width=8)
    elif variant == 11:  # kipas
        d.pieslice([x-s,y-s*.9,x+s,y+s*1.1], 200, 340, fill=prim, outline=sec)
        for k in range(5):
            a = math.radians(215+k*27)
            d.line([x,y+s*.55,x+math.cos(a)*s*.95,y+s*.55+math.sin(a)*s*.95], fill=sec, width=3)
    elif variant in (6, 15):  # tongkat lentera / naga
        d.line([x-s*.55,y+s,x+s*.35,y-s*.55], fill=prim, width=max(5,int(s*.18)))
        if variant == 6:
            d.rounded_rectangle([x+s*.12,y-s,x+s*.85,y-s*.25], radius=10, fill=sec, outline=prim, width=3)
            d.ellipse([x+s*.32,y-s*.85,x+s*.65,y-s*.4], fill=C("FFF3C4"))
        else:
            d.ellipse([x+s*.05,y-s,x+s*.95,y-s*.3], fill=prim, outline=sec, width=3)
            d.ellipse([x+s*.55,y-s*.82,x+s*.72,y-s*.65], fill=C("FFD54F"))
            d.polygon([(x+s*.2,y-s*.95),(x+s*.05,y-s*1.25),(x+s*.45,y-s*1.05)], fill=sec)
    elif variant == 12:  # tombak
        d.line([x-s*.7,y+s,x+s*.45,y-s*.45], fill=sec, width=max(5,int(s*.16)))
        d.polygon([(x+s*.45,y-s*.45),(x+s*.95,y-s),(x+s*.75,y-s*.1)], fill=prim, outline=sec)
    elif variant == 13:  # kapak
        d.line([x-s*.5,y+s,x+s*.3,y-s*.6], fill=sec, width=max(6,int(s*.2)))
        d.pieslice([x-s*.15,y-s*1.05,x+s*1.05,y+s*.15], 280, 80, fill=prim, outline=sec)
    elif variant == 14:  # pedang kembar
        for sgn in (-1,1):
            d.polygon([(x-sgn*s*.12,y+s*.55),(x+sgn*s*.9,y-s*.85),(x+sgn*s*.95,y-s*.3),(x+sgn*s*.25,y+s*.7)], fill=prim, outline=sec)
        d.ellipse([x-s*.18,y+s*.45,x+s*.18,y+s*.8], fill=sec)
    else:  # bilah-bilah pedang/kunai/belati
        wdt = {0:.22,1:.3,2:.34,3:.48,5:.26}[variant]
        d.polygon([(x-s*.55,y+s*.45),(x+s*.75,y-s*.95),(x+s*.95,y-s*.55),
                   (x-s*.1,y+s*.75)], fill=prim, outline=sec)
        if variant == 2:
            for k in range(3):
                d.arc([x-s*.2+k*s*.3,y-s*.1-k*s*.3,x+s*.35+k*s*.3,y+s*.35-k*s*.3],200,340,fill=sec,width=4)
        if variant == 3:
            d.ellipse([x-s*.05,y-s*.25,x+s*.3,y+s*.1], fill=C("AB47BC"), outline=sec, width=3)
        d.line([x-s*.55,y+s*.45,x-s*.85,y+s*.85], fill=sec, width=max(5,int(s*wdt)))
        d.ellipse([x-s*.95,y+s*.78,x-s*.68,y+s*1.02], fill=sec)

def clothes_icon(d, x, y, s, variant, prim):
    prim = C(prim)
    d.polygon([(x-s*.35,y-s*.8),(x+s*.35,y-s*.8),(x+s*.85,y-s*.25),(x+s*.55,y+s*.05),
               (x+s*.45,y+s*.95),(x-s*.45,y+s*.95),(x-s*.55,y+s*.05),(x-s*.85,y-s*.25)],
              fill=prim, outline=(62,39,35))
    d.polygon([(x-s*.35,y-s*.8),(x,y-s*.25),(x+s*.35,y-s*.8)], fill=(255,243,214))
    d.line([x-s*.45,y+s*.35,x+s*.45,y+s*.35], fill=C("FFD54F"), width=max(4,int(s*.14)))
    if variant % 3 == 0:
        for k in range(3): d.ellipse([x-s*.3+k*s*.3,y+s*.55,x-s*.12+k*s*.3,y+s*.73], fill=(255,255,255,190))
    elif variant % 3 == 1:
        for k in range(3): d.line([x-s*.4,y+s*(.5+k*.16),x+s*.4,y+s*(.5+k*.16)], fill=(255,255,255), width=3)
    else:
        d.polygon([(x,y+s*.45),(x+s*.22,y+s*.75),(x,y+s*1.0),(x-s*.22,y+s*.75)], fill=C("FFD54F"))

def access_icon(d, x, y, s, idx, prim):
    prim = C(prim); kind = idx // 8
    if kind == 0:
        d.rounded_rectangle([x-s,y-s*.42,x+s,y+s*.42], radius=max(2,int(s*.3)), fill=prim, outline=(62,39,35), width=3)
        d.rounded_rectangle([x-s*.42,y-s*.3,x+s*.42,y+s*.3], radius=8, fill=C("CFD8DC"), outline=(62,39,35), width=2)
        d.ellipse([x-s*.13,y-s*.13,x+s*.13,y+s*.13], fill=prim)
    elif kind == 1:
        for sgn in (-1,1):
            d.rounded_rectangle([x+sgn*s*.55-s*.34,y-s*.6,x+sgn*s*.55+s*.34,y+s*.7],
                                radius=max(2,int(s*.25)), fill=prim, outline=(62,39,35), width=3)
            for k in range(3):
                d.line([x+sgn*s*.55-s*.22+k*s*.22,y-s*.6,x+sgn*s*.55-s*.22+k*s*.22,y-s*.95],
                       fill=prim, width=max(4,int(s*.15)))
    elif kind == 2:
        for sgn in (-1,1):
            d.polygon([(x+sgn*s*.5-s*.32,y-s*.7),(x+sgn*s*.5+s*.32,y-s*.7),
                       (x+sgn*s*.5+s*.55,y+s*.55),(x+sgn*s*.5-s*.38,y+s*.55)],
                      fill=prim, outline=(62,39,35))
            d.line([x+sgn*s*.5-s*.38,y+s*.55,x+sgn*s*.5+s*.55,y+s*.55], fill=(62,39,35), width=6)
    else:
        d.arc([x-s*.7,y-s*1.05,x+s*.7,y+s*.35], 15, 165, fill=C("8D6E63"), width=5)
        d.polygon([(x,y-s*.25),(x+s*.55,y+s*.35),(x,y+s),(x-s*.55,y+s*.35)],
                  fill=prim, outline=C("FFD54F"))
        d.ellipse([x-s*.16,y+s*.18,x+s*.16,y+s*.5], fill=(255,255,255))

def potion_icon(d, x, y, s, idx, prim):
    prim = C(prim)
    if idx == 2:
        for k,(dx,dy) in enumerate([(-.4,.3),(0,-.25),(.42,.32)]):
            d.ellipse([x+dx*s-s*.34,y+dy*s-s*.34,x+dx*s+s*.34,y+dy*s+s*.34], fill=prim, outline=(62,39,35), width=3)
            d.ellipse([x+dx*s-s*.14,y+dy*s-s*.2,x+dx*s+s*.05,y+dy*s], fill=(255,255,255))
    elif idx == 3:
        d.rounded_rectangle([x-s*.85,y-s*.55,x+s*.85,y+s*.75], radius=14, fill=C("8D5A2B"), outline=(62,39,35), width=3)
        d.ellipse([x-s*.55,y-s*.85,x+s*.05,y-s*.25], fill=(255,255,255))
        d.ellipse([x+s*.05,y-s*.7,x+s*.6,y-s*.15], fill=C("FF8A65"))
    else:
        d.rounded_rectangle([x-s*.28,y-s,x+s*.28,y-s*.55], radius=6, fill=C("8D6E63"))
        d.ellipse([x-s*.62,y-s*.6,x+s*.62,y+s*.95], fill=prim, outline=(62,39,35), width=3)
        d.ellipse([x-s*.38,y-s*.32,x-s*.05,y+s*.25], fill=(255,255,255,170))
        d.text((x,y+s*.42), "+", font=font(int(s*.8)), fill=(255,255,255), anchor="mm")

def card(d, x, y, w, h, rarity):
    cols = [C("BCAAA4"),C("CFD8DC"),C("FFD54F"),C("CE93D8")]
    d.rounded_rectangle([x,y,x+w,y+h], radius=16, fill=(255,251,235), outline=cols[rarity], width=5)

def title_bar(d, W, text, sub):
    d.rectangle([0,0,W,104], fill=(43,26,14))
    d.text((36,20), text, font=font(42), fill=C("FFD54F"))
    d.text((36,68), sub, font=font(24,False), fill=(255,248,225))

# ---------- 1. Katalog 64 item ----------
W,H = 1840, 1560
img = Image.new("RGB",(W,H),(62,39,35)); d = ImageDraw.Draw(img,"RGBA")
title_bar(d,W,"Katalog Ninja Desa v2.0.0 — 64 Item Bergambar Sendiri-Sendiri",
          "16 senjata • 12 pakaian • 32 aksesori • 4 ramuan — ilustrasi prosedural, bukan tangkapan layar HP")
items = ([(n,"w",i,p,s) for i,(n,p,s) in enumerate(WEAPONS)] +
         [(n,"c",i,p,None) for i,(n,p) in enumerate(CLOTHES)] +
         [(n,"a",i,p,None) for i,(n,p) in enumerate(ACCESS)] +
         [(n,"p",i,p,None) for i,(n,p) in enumerate(POTIONS)])
cw,ch,gap,cols = 214,168,12,8
for i,(name,kind,var,prim,sec) in enumerate(items):
    x = 28+(i%cols)*(cw+gap); y = 126+(i//cols)*(ch+gap)
    rar = min(3, var//4) if kind in ("w","a") else min(3, var//3)
    card(d,x,y,cw,ch, rar)
    cx,cy = x+cw//2, y+66
    if kind=="w": weapon_icon(d,cx,cy,46,var,prim,sec)
    elif kind=="c": clothes_icon(d,cx,cy,46,var,prim)
    elif kind=="a": access_icon(d,cx,cy,46,var,prim)
    else: potion_icon(d,cx,cy,46,var,prim)
    d.text((cx,y+128), name, font=font(19 if len(name)<=18 else 16), fill=(62,39,35), anchor="mm")
    d.text((cx,y+152), f"Lv.{1+var*2} • {['Biasa','Bagus','Langka','Legenda'][rar]}",
           font=font(16,False), fill=(109,76,65), anchor="mm")
img.save(f"{OUT}/ninja-desa-katalog-2.0.0.png")

# ---------- 2. Ikon 32 jurus ----------
W,H = 1840, 1080
img = Image.new("RGB",(W,H),(43,26,62)); d = ImageDraw.Draw(img,"RGBA")
title_bar(d,W,"32 Jurus — Gambar & Animasi Sendiri-Sendiri",
          "Tiap jurus punya motif animasi berbeda (bukan hanya beda warna elemen) — ilustrasi prosedural")
def skill_motif(d,x,y,s,idx,col,frac=1.0):
    t = idx % 4
    if idx>=20: t = (idx-20) % 4
    if t==0:
        for k in range(3):
            d.polygon([(x-s*(.9-k*.25),y+s*(.5-k*.35)),(x+s*(.2+k*.25)*frac,y-s*(.1+k*.3)),
                       (x-s*(.2-k*.2),y+s*(.75-k*.3))], fill=col)
    elif t==1:
        for k in range(3):
            r=s*(.35+k*.3)*frac
            d.ellipse([x-r,y-r,x+r,y+r], outline=col, width=6)
    elif t==2:
        for k in range(5):
            dx=-s*.8+k*s*.4
            d.polygon([(x+dx,y-s*.8),(x+dx+s*.16,y-s*.1),(x+dx,y+s*.5*frac),(x+dx-s*.16,y-s*.1)], fill=col)
    else:
        d.ellipse([x-s*.55,y-s*.75,x+s*.55,y+s*.35], fill=col)
        d.polygon([(x-s*.2,y-s*.7),(x-s*.45,y-s*1.15),(x+s*.1,y-s*.85)], fill=col)
        d.polygon([(x+s*.2,y-s*.7),(x+s*.45,y-s*1.15),(x-s*.1,y-s*.85)], fill=col)
        d.ellipse([x-s*.28,y-s*.42,x-s*.05,y-s*.18], fill=(255,255,255))
        d.ellipse([x+s*.05,y-s*.42,x+s*.28,y-s*.18], fill=(255,255,255))
        d.arc([x-s*.4,y-s*.05,x+s*.4,y+s*.55],15,165,fill=(255,255,255),width=5)
cw,ch,gap = 214,214,12
for i,(name,elem) in enumerate(SKILLS):
    x=28+(i%8)*(cw+gap); y=126+(i//8)*(ch+gap)
    card(d,x,y,cw,ch, min(3,(i%4)))
    d.ellipse([x+cw/2-58,y+14,x+cw/2+58,y+130], fill=ELEM_COL[elem])
    skill_motif(d,x+cw/2,y+72,44,i,(255,255,255))
    d.text((x+cw/2,y+156), name, font=font(20 if len(name)<=17 else 16), fill=(62,39,35), anchor="mm")
    d.text((x+cw/2,y+186), elem, font=font(18,False), fill=ELEM_COL[elem], anchor="mm")
img.save(f"{OUT}/ninja-desa-jurus-2.0.0.png")

# ---------- 3. Strip animasi ----------
W,H = 1840, 1320
img = Image.new("RGB",(W,H),(27,18,11)); d = ImageDraw.Draw(img,"RGBA")
title_bar(d,W,"Strip Animasi Serang — Jurus & Senjata Berbeda-Beda",
          "5 bingkai per animasi (kiri ke kanan) — di game diputar ~0,95 detik + tombol Pratinjau")
rows = [("Naga Bara Menukik","skill",3),("Gelombang Pasang","skill",6),
        ("Rantai Petir Melompat","skill",9),("Gempa Retakan","skill",14),
        ("Tornado Hijau Berjalan","skill",17),("Klon Bayangan Berpisah","skill",22),
        ("Shuriken Bambu Kembali","weapon",4),("Panah Daun Penuntun","weapon",7),
        ("Sabitan Bulan Sabit","weapon",8),("Ayunan Rantai Jangkar","weapon",10),
        ("Tarian Pedang Kembar","weapon",14),("Semburan Naga Awan","weapon",15)]
for r,(label,kind,idx) in enumerate(rows):
    y = 122 + r*98
    d.text((30,y+34), label, font=font(23), fill=C("FFD54F"))
    for f in range(5):
        x = 430 + f*278; frac = (f+1)/5
        d.rounded_rectangle([x,y,x+258,y+88], radius=12, fill=(43,26,62), outline=C("C89B5A"), width=2)
        # target
        tx,ty = x+218,y+44
        d.ellipse([tx-24,ty-24,tx+24,ty+24], fill=(255,255,255))
        d.ellipse([tx-15,ty-15,tx+15,ty+15], fill=C("C62828"))
        d.ellipse([tx-6,ty-6,tx+6,ty+6], fill=(255,255,255))
        px = x+44 + (tx-x-44)*frac
        if kind=="skill":
            col = list(ELEM_COL.values())[idx//4] if idx<20 else C("AB47BC")
            skill_motif(d,px,ty,34,idx,col,0.45+0.55*frac)
        else:
            name,p,s = WEAPONS[idx]
            weapon_icon(d,px,ty,26,idx,p,s)
            for k in range(3):
                d.line([px-34-k*14,ty-14+k*14,px-14-k*14,ty-14+k*14], fill=C(p), width=4)
        if f==4:
            for k in range(8):
                a=k*math.pi/4
                d.line([tx+math.cos(a)*10,ty+math.sin(a)*10,tx+math.cos(a)*34,ty+math.sin(a)*34],
                       fill=C("FFD54F"), width=5)
img.save(f"{OUT}/ninja-desa-animasi-2.0.0.png")

# ---------- 4. Contoh layar toko / profil / desa ----------
W,H = 1840, 760
img = Image.new("RGB",(W,H),(62,39,35)); d = ImageDraw.Draw(img,"RGBA")
title_bar(d,W,"Contoh Layar Detail v2.0.0 — Toko • Profil • Desa",
          "Grid kartu bergambar + panel detail, statistik turunan, desa berlabel — ilustrasi prosedural")
def chibi(d,x,y,s,outfit,weapon_var=None):
    d.ellipse([x-s*.55,y-s*1.5,x+s*.55,y-s*.4], fill=C("FFCC99"), outline=(62,39,35), width=3)
    d.pieslice([x-s*.58,y-s*1.62,x+s*.58,y-s*.55],180,360,fill=C("263238"))
    d.rounded_rectangle([x-s*.58,y-s*1.18,x+s*.58,y-s*.92],radius=8,fill=C("C62828"))
    d.ellipse([x-s*.14,y-s*1.12,x+s*.14,y-s*.88],fill=C("CFD8DC"))
    d.ellipse([x-s*.34,y-s*.78,x-s*.12,y-s*.55],fill=(38,50,56))
    d.ellipse([x+s*.12,y-s*.78,x+s*.34,y-s*.55],fill=(38,50,56))
    d.polygon([(x-s*.5,y-s*.35),(x+s*.5,y-s*.35),(x+s*.62,y+s*.75),(x-s*.62,y+s*.75)],
              fill=C(outfit), outline=(62,39,35))
    d.line([x-s*.5,y+s*.1,x+s*.5,y+s*.1],fill=C("FFD54F"),width=6)
    d.line([x-s*.55,y+s*.75,x-s*.4,y+s*1.25],fill=C("37474F"),width=int(s*.22))
    d.line([x+s*.55,y+s*.75,x+s*.4,y+s*1.25],fill=C("37474F"),width=int(s*.22))
    if weapon_var is not None:
        n,p,sec = WEAPONS[weapon_var]
        weapon_icon(d,x+s*.95,y+s*.15,s*.55,weapon_var,p,sec)
# Toko
x0=30; d.rounded_rectangle([x0,126,x0+590,724],radius=18,fill=C("FFF3D6"),outline=C("C89B5A"),width=4)
d.text((x0+24,142),"Toko Senjata",font=font(34),fill=(62,39,35))
for i in range(8):
    cx=x0+24+(i%4)*104; cy=196+(i//4)*150
    card(d,cx,cy,94,138,min(3,i//2))
    n,p,s=WEAPONS[i*2]; weapon_icon(d,cx+47,cy+52,34,i*2,p,s)
    d.text((cx+47,cy+104),f"Lv.{1+i*5}",font=font(17),fill=(109,76,65),anchor="mm")
    d.text((cx+47,cy+126),f"{150+i*800} emas",font=font(15),fill=C("B7791F"),anchor="mm")
dx=x0+452
d.rounded_rectangle([dx,196,dx+118,496],radius=14,fill=(255,251,235),outline=C("CE93D8"),width=4)
n,p,s=WEAPONS[15]; weapon_icon(d,dx+59,290,52,15,p,s)
d.text((dx+59,382),"Tongkat",font=font(20),fill=(62,39,35),anchor="mm")
d.text((dx+59,408),"Naga Awan",font=font(20),fill=(62,39,35),anchor="mm")
d.text((dx+59,442),"Serang +40",font=font(18),fill=C("4E2A12"),anchor="mm")
d.rounded_rectangle([dx+8,520,dx+110,566],radius=12,fill=C("2E7D32"))
d.text((dx+59,543),"Beli",font=font(22),fill=(255,255,255),anchor="mm")
d.rounded_rectangle([dx+8,578,dx+110,624],radius=12,fill=C("6A1B9A"))
d.text((dx+59,601),"Pratinjau",font=font(19),fill=(255,255,255),anchor="mm")
chibi(d,x0+110,640,44,"37474F",15)
d.text((x0+190,606),"Karakter memakai",font=font(22),fill=(62,39,35))
d.text((x0+190,638),"perlengkapan terpasang",font=font(22),fill=(62,39,35))
# Profil
x0=650; d.rounded_rectangle([x0,126,x0+560,724],radius=18,fill=C("FFF3D6"),outline=C("C89B5A"),width=4)
d.text((x0+24,142),"Profil Ninja",font=font(34),fill=(62,39,35))
d.rectangle([x0+24,196,x0+250,470],fill=C("7E57C2"))
d.ellipse([x0+176,214,x0+232,270],fill=C("FFD54F"))
d.rectangle([x0+24,400,x0+250,470],fill=C("6E8C40"))
chibi(d,x0+137,386,58,"37474F",15)
d.text((x0+137,512),"Raka  Lv.30",font=font(28),fill=(62,39,35),anchor="mm")
d.text((x0+137,546),"Penjaga Desa • Api",font=font(20,False),fill=(109,76,65),anchor="mm")
bars=[("HP 820/900",.91,C("E53935")),("CP 210/260",.8,C("1E88E5")),("XP 420/900",.47,C("FF9800"))]
for i,(lab,fr,col) in enumerate(bars):
    by=206+i*46
    d.rounded_rectangle([x0+282,by,x0+532,by+32],radius=10,fill=(230,220,200))
    d.rounded_rectangle([x0+282,by,x0+282+250*fr,by+32],radius=10,fill=col)
    d.text((x0+407,by+16),lab,font=font(19),fill=(255,255,255),anchor="mm")
stats=[("Serang","128"),("Tahan","96"),("Kelincahan","74"),("Kritikal","18%"),
       ("Hindar","21%"),("Pemurnian","12%")]
for i,(k,v) in enumerate(stats):
    sy=356+i*52
    d.rounded_rectangle([x0+282,sy,x0+532,sy+42],radius=10,fill=(255,251,235),outline=C("BCAAA4"),width=2)
    d.text((x0+298,sy+21),k,font=font(21,False),fill=(93,64,55),anchor="lm")
    d.text((x0+516,sy+21),v,font=font(21),fill=(62,39,35),anchor="rm")
for i in range(6):
    gx=x0+24+(i%3)*82; gy=578+(i//3)*66
    card(d,gx,gy,72,58,min(3,i//2))
    if i==0: weapon_icon(d,gx+36,gy+29,20,15,*WEAPONS[15][1:])
    elif i==1: clothes_icon(d,gx+36,gy+29,20,11,"37474F")
    else: access_icon(d,gx+36,gy+29,20,[7,15,23,31][i-2],ACCESS[[7,15,23,31][i-2]][1])
# Desa
x0=1240; d.rounded_rectangle([x0,126,x0+570,724],radius=18,fill=C("87CEEB"),outline=C("C89B5A"),width=4)
d.ellipse([x0+452,146,x0+522,216],fill=C("FFD54F"))
d.polygon([(x0,470),(x0+180,300),(x0+360,470)],fill=C("46538A"))
d.rectangle([x0,470,x0+570,724],fill=C("7CB342"))
d.polygon([(x0+190,724),(x0+255,470),(x0+330,470),(x0+430,724)],fill=C("C9A86A"))
buildings=[("Misi",70,408),("Akademi",205,400),("Toko",340,430),("Arena",468,400),
           ("Hewan",90,580),("Markas",470,580)]
for name,bx,by in buildings:
    d.rectangle([x0+bx-52,by-58,x0+bx+52,by+34],fill=C("FFF3D6"),outline=(62,39,35),width=3)
    d.polygon([(x0+bx-66,by-58),(x0+bx+66,by-58),(x0+bx+40,by-96),(x0+bx-40,by-96)],fill=C("B71C1C"))
    d.rectangle([x0+bx-16,by-20,x0+bx+16,by+34],fill=C("6D4C41"))
    d.rounded_rectangle([x0+bx-52,by+40,x0+bx+52,by+70],radius=8,fill=(43,26,14))
    d.text((x0+bx,by+55),name,font=font(19),fill=C("FFD54F"),anchor="mm")
for tx,ty in [(24,560),(546,560),(150,320),(420,320)]:
    d.line([x0+tx,ty,x0+tx,ty-44],fill=C("6D4C41"),width=8)
    for dx,dy,r in [(0,-70,42),(-30,-48,30),(30,-48,30)]:
        d.ellipse([x0+tx+dx-r,ty+dy-r,x0+tx+dx+r,ty+dy+r],fill=C("F48FB1"))
chibi(d,x0+285,640,40,"37474F",15)
for i,lab in enumerate(["Jurus","Toko","Tas","Hewan","Profil","Klan"]):
    bx=x0+18+i*90
    d.rounded_rectangle([bx,676,bx+82,714],radius=10,fill=(43,26,14),outline=C("FFD54F"),width=2)
    d.text((bx+41,695),lab,font=font(18),fill=C("FFD54F"),anchor="mm")
img.save(f"{OUT}/ninja-desa-layar-2.0.0.png")
print("pratinjau v2.0.0 selesai")
