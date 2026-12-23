#!/usr/bin/env python3
"""Generator aset raster orisinal Ninja Desa v2.4.0.

Semua gambar digambar sendiri dengan PIL (supersampling, gradasi,
tekstur noise, bayangan lembut, detail berlapis) dan diekspor WebP
ke assets/art/. Seed tetap per nama aset -> hasil deterministik dan
bisa dibuat ulang dari source tanpa file biner. Tidak ada aset dari
game/internet lain.

Pakai: python3 tools/generate_assets.py [--only bg,building,char,...]
"""
import argparse, hashlib, json, math, os, random, sys
from PIL import Image, ImageDraw, ImageFilter, ImageEnhance

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "assets", "art")
MANIFEST = os.path.join(ROOT, "asset-manifest.json")

def rng_for(name):
    return random.Random(int(hashlib.sha256(name.encode()).hexdigest()[:12], 16))

def C(hexs, a=255):
    h = hexs.lstrip('#')
    return (int(h[0:2],16), int(h[2:4],16), int(h[4:6],16), a)

def mix(c1, c2, f):
    return tuple(int(c1[i] + (c2[i]-c1[i])*f) for i in range(3)) + (c1[3] if len(c1)>3 else 255,)

def shade(c, f):
    if f >= 0: return mix(c, (255,255,255,255), f)
    return mix(c, (0,0,0,255), -f)

class P:
    """Pembungkus ImageDraw dengan skala supersampling."""
    def __init__(self, img, ss=2):
        self.img = img; self.d = ImageDraw.Draw(img, 'RGBA'); self.ss = ss
    def _b(self, box): return [v*self.ss for v in box]
    def _p(self, pts): return [(x*self.ss, y*self.ss) for x,y in pts]
    def ell(self, box, fill=None, outline=None, width=1):
        x0,y0,x1,y1=box
        if x1<x0: x0,x1=x1,x0
        if y1<y0: y0,y1=y1,y0
        self.d.ellipse(self._b([x0,y0,x1,y1]), fill=fill, outline=outline, width=max(1,int(width*self.ss)))
    def circ(self, x, y, r, fill=None, outline=None, width=1):
        self.ell([x-r,y-r,x+r,y+r], fill, outline, width)
    def rect(self, box, fill=None, outline=None, width=1):
        self.d.rectangle(self._b(box), fill=fill, outline=outline, width=max(1,int(width*self.ss)))
    def rrect(self, box, rad, fill=None, outline=None, width=1):
        x0,y0,x1,y1=box
        if x1<x0: x0,x1=x1,x0
        if y1<y0: y0,y1=y1,y0
        rad=max(0,min(rad,(x1-x0)/3,(y1-y0)/3))
        self.d.rounded_rectangle(self._b([x0,y0,x1,y1]), radius=rad*self.ss, fill=fill,
                                 outline=outline, width=max(1,int(width*self.ss)))
    def poly(self, pts, fill=None, outline=None, width=1):
        self.d.polygon(self._p(pts), fill=fill, outline=outline, width=max(1,int(width*self.ss)))
    def line(self, pts, fill, width=1, joint='curve'):
        self.d.line(self._p(pts), fill=fill, width=max(1,int(width*self.ss)), joint=joint)
        for x,y in (pts[0], pts[-1]): self.circ(x,y,width/2,fill)
    def arc(self, box, a0, a1, fill, width=1):
        self.d.arc(self._b(box), a0, a1, fill=fill, width=max(1,int(width*self.ss)))
    def pie(self, box, a0, a1, fill=None, outline=None, width=1):
        self.d.pieslice(self._b(box), a0, a1, fill=fill, outline=outline, width=max(1,int(width*self.ss)))
    def chord(self, box, a0, a1, fill=None, outline=None, width=1):
        self.d.chord(self._b(box), a0, a1, fill=fill, outline=outline, width=max(1,int(width*self.ss)))

def canvas(w, h, ss=2, bg=(0,0,0,0)):
    img = Image.new('RGBA', (w*ss, h*ss), bg)
    return img, P(img, ss)

def finish(img, w, h):
    return img.resize((w,h), Image.LANCZOS)

def gradient(w, h, top, mid, bot, ss=1):
    img = Image.new('RGBA', (w*ss, h*ss))
    d = ImageDraw.Draw(img)
    for y in range(h*ss):
        f = y/(h*ss-1)
        col = mix(top, mid, f*2) if f < 0.5 else mix(mid, bot, f*2-1)
        d.line([(0,y),(w*ss,y)], fill=col)
    return img

def radial(w, h, center, edge, cx=0.5, cy=0.42):
    small = Image.new('RGBA', (128,128))
    px = small.load()
    for y in range(128):
        for x in range(128):
            dist = min(1.0, math.hypot(x/128-cx, (y/128-cy)*h/w)*1.9)
            px[x,y] = mix(center, edge, dist**0.8)
    return small.resize((w,h), Image.BICUBIC)

def grain(img, rng, alpha=14, scale=3):
    w,h = img.size
    nw,nh = max(2,w//scale), max(2,h//scale)
    noise = Image.frombytes('L', (nw,nh), rng.randbytes(nw*nh))
    noise = noise.resize((w,h), Image.BILINEAR)
    # grain hanya di area bergambar; area transparan tetap bersih
    # (kalau tidak, WebP menyimpan noise di seluruh kanvas sprite)
    from PIL import ImageChops
    a = ImageChops.multiply(img.split()[3], Image.new('L',(w,h),alpha))
    overlay = Image.merge('RGBA', (noise, noise, noise, a))
    img.alpha_composite(overlay)
    return img

def vignette(img, strength=90):
    w,h = img.size
    mask = radial(w, h, (0,0,0,0), (10,5,20,strength), 0.5, 0.46)
    img.alpha_composite(mask)
    return img

def glow(img, x, y, r, color, ss=1):
    # blur hanya pada potongan sekitar cahaya (jauh lebih cepat)
    pad = int(r*ss*1.8)+4
    cx,cy = int(x*ss), int(y*ss)
    box = (max(0,cx-pad), max(0,cy-pad),
           min(img.size[0],cx+pad), min(img.size[1],cy+pad))
    layer = Image.new('RGBA', (box[2]-box[0], box[3]-box[1]), (0,0,0,0))
    d = ImageDraw.Draw(layer)
    d.ellipse([cx-box[0]-r*ss, cy-box[1]-r*ss, cx-box[0]+r*ss, cy-box[1]+r*ss], fill=color)
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(r*ss*0.55)), (box[0],box[1]))

def soft_shadow(img, x, y, rx, ry, alpha=110, ss=2):
    padx, pady = int(rx*ss*1.35)+4, int(ry*ss*2.6)+4
    cx,cy = int(x*ss), int(y*ss)
    box = (max(0,cx-padx), max(0,cy-pady),
           min(img.size[0],cx+padx), min(img.size[1],cy+pady))
    layer = Image.new('RGBA', (box[2]-box[0], box[3]-box[1]), (0,0,0,0))
    d = ImageDraw.Draw(layer)
    d.ellipse([cx-box[0]-rx*ss, cy-box[1]-ry*ss, cx-box[0]+rx*ss, cy-box[1]+ry*ss],
              fill=(20,10,5,alpha))
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(ry*ss*0.7)), (box[0],box[1]))

def cloud(p, rng, x, y, s, col, alpha=200):
    padx, pady = int(s*2.6*p.ss)+30, int(s*1.3*p.ss)+30
    cx,cy = int(x*p.ss), int(y*p.ss)
    box = (max(0,cx-padx), max(0,cy-pady),
           min(p.img.size[0],cx+padx), min(p.img.size[1],cy+pady))
    layer = Image.new('RGBA', (box[2]-box[0], box[3]-box[1]), (0,0,0,0))
    lp = P(layer, p.ss)
    _cloud_draw(lp, rng, x-box[0]/p.ss, y-box[1]/p.ss, s, col, alpha)
    p.img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(9*p.ss)), (box[0],box[1]))
    # inti awan lebih tegas di tengah
    _cloud_draw(p, rng, x, y, s*0.62, shade(col,0.18), int(alpha*0.75))

def _cloud_draw(p, rng, x, y, s, col, alpha=200):
    for i in range(16):
        cx = x + rng.uniform(-1,1)*s*1.5
        cy = y + rng.uniform(-0.32,0.32)*s
        r = s*rng.uniform(0.35,0.8)
        p.ell([cx-r*1.7, cy-r*0.55, cx+r*1.7, cy+r*0.55],
              fill=col[:3]+(int(alpha*rng.uniform(0.35,0.8)),))
    for i in range(8):
        cx = x + rng.uniform(-1,1)*s*1.2; cy = y - s*rng.uniform(0.1,0.45)
        r = s*rng.uniform(0.25,0.5)
        p.ell([cx-r*1.6, cy-r*0.5, cx+r*1.6, cy+r*0.5],
              fill=shade(col,0.35)[:3]+(int(alpha*0.55),))

def foliage(p, rng, x, y, r, cols, n=90, flat=0.78):
    for i in range(n):
        a = rng.uniform(0, math.tau); dist = r*math.sqrt(rng.random())
        cx = x + math.cos(a)*dist; cy = y + math.sin(a)*dist*flat
        cr = r*rng.uniform(0.14,0.34)
        col = rng.choice(cols)
        if rng.random() < 0.34: col = shade(col, -0.26)
        p.ell([cx-cr, cy-cr*0.72, cx+cr, cy+cr*0.72],
              fill=col[:3]+(rng.randrange(150,245),))
    for i in range(n//3):
        a = rng.uniform(0, math.tau); dist = r*math.sqrt(rng.random())*0.85
        cx = x + math.cos(a)*dist; cy = y + math.sin(a)*dist*flat - r*0.12
        cr = r*rng.uniform(0.05,0.13)
        p.ell([cx-cr, cy-cr*0.7, cx+cr, cy+cr*0.7],
              fill=shade(rng.choice(cols),0.4)[:3]+(190,))

def tree(p, rng, x, y, s, leaf_cols, trunk=C('#5d3a1e')):
    # batang bercabang bertekstur
    p.poly([(x-16*s,y),(x-7*s,y-150*s),(x+8*s,y-150*s),(x+18*s,y)], fill=trunk)
    for bx,by,ex,ey,w in [(-6,-120,-95,-205,13),(4,-135,85,-225,12),(0,-150,-35,-255,10),(6,-145,45,-265,9)]:
        p.line([(x+bx*s,y+by*s),(x+ex*s*0.6,y+(by+ey)/2*s),(x+ex*s,y+ey*s)], shade(trunk,-0.12), w*s)
    for i in range(26):
        yy = y - rng.uniform(0,150)*s
        p.line([(x+rng.uniform(-13,13)*s,yy),(x+rng.uniform(-15,15)*s,yy-26*s)],
               shade(trunk,rng.uniform(-0.3,0.25))[:3]+(170,), 2.4*s)
    for cx,cy,r in [(-95,-225,105),(85,-245,110),(-25,-285,125),(45,-300,95),(0,-215,90)]:
        foliage(p, rng, x+cx*s, y+cy*s, r*s, leaf_cols, n=70)

def pine(p, rng, x, y, s, col=C('#1e5631')):
    p.rect([x-9*s,y-90*s,x+9*s,y], fill=C('#4a2f1a'))
    for i in range(5):
        w = (120-i*19)*s; yy = y-(70+i*58)*s
        pts = [(x-w,yy),(x,yy-105*s),(x+w,yy)]
        p.poly(pts, fill=shade(col,-0.08*i))
        for j in range(26):
            fx = x+rng.uniform(-w,w)*0.9
            fy = yy-rng.uniform(0,80)*s*(1-abs(fx-x)/max(1,w))
            p.line([(fx,fy),(fx+rng.uniform(-16,16)*s,fy+13*s)],
                   shade(col,rng.uniform(-0.25,0.35))[:3]+(180,), 3*s)

def mountains(p, rng, w, base, hmax, col, snow=False, seed_off=0):
    pts = [(-60, base)]
    x = -60
    peaks = []
    while x < w+60:
        pw = rng.uniform(260,520); ph = rng.uniform(hmax*0.45,hmax)
        peaks.append((x+pw/2, base-ph, pw, ph))
        pts += [(x+pw*0.28, base-ph*0.55),(x+pw/2, base-ph),(x+pw*0.74, base-ph*0.5),(x+pw, base)]
        x += pw*0.82
    p.poly(pts, fill=col)
    for px,py,pw,ph in peaks:
        p.poly([(px,py),(px+pw*0.24,base-ph*0.5),(px+pw*0.5,base),(px+pw*0.1,base)],
               fill=shade(col,-0.16)[:3]+(150,))
        for i in range(12):
            sx = px+rng.uniform(-pw*0.3,pw*0.3); sy = py+rng.uniform(0,ph*0.75)
            p.line([(sx,sy),(sx+rng.uniform(-40,40),sy+rng.uniform(30,90))],
                   shade(col,rng.uniform(-0.3,0.3))[:3]+(110,), 5)
        if snow:
            sw = min(58, pw*0.16)
            p.poly([(px-sw,py+sw*0.95),(px,py),(px+sw,py+sw*0.95),(px+sw*0.45,py+sw*0.68),
                    (px+4,py+sw*1.08),(px-sw*0.4,py+sw*0.66)],
                   fill=C('#f4f8ff',235))

def grass_field(p, rng, w, top, h, cols, flowers=260, blades=2600):
    for i in range(blades):
        x = rng.uniform(0,w); y = top + (rng.random()**1.4)*h
        s = 0.5 + (y-top)/max(1,h)*1.5
        col = rng.choice(cols)
        p.line([(x,y),(x+rng.uniform(-7,7)*s,y-rng.uniform(10,26)*s)],
               col[:3]+(rng.randrange(120,230),), 2.6*s)
    for i in range(flowers):
        x = rng.uniform(0,w); y = top + (rng.random()**1.3)*h
        s = 0.6 + (y-top)/max(1,h)*1.6
        col = rng.choice([C('#ffd54f'),C('#f48fb1'),C('#ffffff'),C('#ff8a65'),C('#ce93d8')])
        for k in range(5):
            a = k*math.tau/5
            p.circ(x+math.cos(a)*5*s, y+math.sin(a)*5*s, 4.2*s, col[:3]+(225,))
        p.circ(x,y,3.4*s,C('#ff9800',235))

def stone_path(p, rng, cx, top, bot, wtop, wbot, col=C('#c9a86a')):
    p.poly([(cx-wtop,top),(cx+wtop,top),(cx+wbot,bot),(cx-wbot,bot)], fill=col)
    rows = 15
    for i in range(rows):
        f = i/rows; y = top+(bot-top)*f; hw = wtop+(wbot-wtop)*f
        sh = 16+f*44
        n = 5+int(f*5)
        for j in range(n):
            sx = cx-hw + (j+rng.uniform(0.15,0.85))*(2*hw/n)
            sw = hw/n*rng.uniform(0.62,0.92)
            c = shade(col, rng.uniform(-0.16,0.16))
            p.ell([sx-sw,y,sx+sw,y+sh], fill=c, outline=shade(col,-0.36)[:3]+(190,), width=4)
            p.ell([sx-sw*0.5,y+sh*0.16,sx+sw*0.22,y+sh*0.44], fill=shade(c,0.16)[:3]+(90,))
    for i in range(500):
        f = rng.random(); y = top+(bot-top)*f; hw = wtop+(wbot-wtop)*f
        x = cx+rng.uniform(-hw,hw)
        p.circ(x,y,rng.uniform(1.5,4.5), shade(col,rng.uniform(-0.35,0.3))[:3]+(150,))

def lantern(p, x, y, s, col=C('#ff7043')):
    glow(p.img, x, y, 52*s, (255,170,60,70), p.ss)
    p.line([(x,y-46*s),(x,y-26*s)], C('#3e2723'), 4*s)
    p.ell([x-24*s,y-28*s,x+24*s,y+30*s], fill=col)
    p.ell([x-15*s,y-24*s,x+8*s,y+24*s], fill=shade(col,0.32)[:3]+(170,))
    for i in range(-2,3):
        p.arc([x+(i*9-11)*s,y-28*s,x+(i*9+11)*s,y+30*s], 90, 270,
              shade(col,-0.3)[:3]+(190,), 2.6*s)
    p.rrect([x-13*s,y-34*s,x+13*s,y-24*s], 4*s, fill=C('#5d4037'))
    p.rrect([x-13*s,y+26*s,x+13*s,y+36*s], 4*s, fill=C('#5d4037'))
    p.line([(x,y+36*s),(x,y+58*s)], C('#c62828'), 4*s)
    p.circ(x,y+62*s,5*s,C('#ffd54f'))

def lantern_string(p, rng, x0, x1, y, sag=70, n=11):
    pts = []
    for i in range(41):
        f = i/40
        pts.append((x0+(x1-x0)*f, y+math.sin(f*math.pi)*sag))
    p.line(pts, C('#3e2723',220), 4)
    cols = [C('#ef5350'),C('#ffb74d'),C('#ffee58'),C('#81c784'),C('#64b5f6'),C('#ba68c8')]
    for i in range(n):
        f = (i+0.5)/n
        x = x0+(x1-x0)*f; yy = y+math.sin(f*math.pi)*sag
        lantern(p, x, yy+44, rng.uniform(0.62,0.8), cols[i%len(cols)])

def banner_flags(p, rng, x0, x1, y, sag=56, n=13):
    pts = [(x0+(x1-x0)*i/40, y+math.sin(i/40*math.pi)*sag) for i in range(41)]
    p.line(pts, C('#4e342e',220), 4)
    cols = [C('#e65100'),C('#1565c0'),C('#f9a825'),C('#6d4c41'),C('#2e7d32')]
    for i in range(n):
        f=(i+0.5)/n; x=x0+(x1-x0)*f; yy=y+math.sin(f*math.pi)*sag
        w=30; h=54
        p.poly([(x-w/2,yy),(x+w/2,yy),(x,yy+h)], fill=cols[i%5])
        p.poly([(x-w/2,yy),(x,yy+h),(x-w/6,yy)], fill=shade(cols[i%5],0.25)[:3]+(160,))

def distant_houses(p, rng, y, n=9, scale=1.0, dark=C('#4a2c4a')):
    x = -40
    for i in range(n):
        w = rng.uniform(150,280)*scale; h = rng.uniform(90,170)*scale
        wall = shade(dark, rng.uniform(-0.05,0.22))
        p.rect([x,y-h,x+w,y], fill=wall)
        p.poly([(x-24*scale,y-h),(x+w/2,y-h-rng.uniform(60,105)*scale),(x+w+24*scale,y-h)],
               fill=shade(dark,-0.18))
        for j in range(int(w//42)):
            if rng.random()<0.75:
                wx = x+18+j*42*scale; wy = y-h+rng.uniform(24,h-44)
                glow(p.img, wx+9*scale, wy+12*scale, 26*scale, (255,190,80,60), p.ss)
                p.rrect([wx,wy,wx+18*scale,wy+24*scale],3*scale,fill=C('#ffd98a',235))
        x += w*rng.uniform(0.86,1.05)

def water(p, rng, box, col=C('#2e7fb8'), shine=C('#bfe9ff')):
    x0,y0,x1,y1 = box
    p.rect(box, fill=col)
    for i in range(90):
        y = rng.uniform(y0+8,y1-8); x = rng.uniform(x0,x1-160)
        ln = rng.uniform(50,220)
        p.line([(x,y),(x+ln,y+rng.uniform(-4,4))],
               mix(col,shine,rng.uniform(0.25,0.8))[:3]+(rng.randrange(70,190),),
               rng.uniform(3,8))
    for i in range(260):
        x=rng.uniform(x0,x1); y=rng.uniform(y0,y1)
        p.circ(x,y,rng.uniform(1.5,4), shine[:3]+(rng.randrange(60,180),))

def save(img, name, quality=86):
    path = os.path.join(OUT, name)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, 'WEBP', quality=quality, method=4)
    return path

# ================= LATAR =================
def background(theme):
    """Latar lukisan 2560x1440. theme: village/festival/0..7 daerah misi."""
    name = f"bg_{theme}.webp"
    rng = rng_for(name)
    W,H,SS = 2560,1440,1
    palettes = {
        'village': ('#2a1a5e','#b84a7a','#ffb36b'),
        'festival': ('#1d1445','#7a2a72','#ff8a5c'),
        '0': ('#274b73','#7fb2d9','#ffe3b3'),
        '1': ('#123524','#2e7d5b','#cdeac0'),
        '2': ('#1c4e80','#5aa7d6','#ffe9c4'),
        '3': ('#0d1026','#2a2f55','#6a5a8c'),
        '4': ('#160f38','#5c2470','#ff9e57'),
        '5': ('#33415e','#8fa8c8','#ffe8d6'),
        '6': ('#27356e','#7a6bb8','#ffc4a3'),
        '7': ('#241447','#8c3a5e','#ffb36b'),
    }
    top,mid,bot = palettes[theme]
    img = gradient(W,H,C(top),C(mid),C(bot),SS)
    p = P(img,SS)
    # bintang / kunang-kunang langit
    if theme in ('village','festival','3','4','6','7'):
        for i in range(420):
            x=rng.uniform(0,W); y=rng.uniform(0,H*0.5)
            p.circ(x,y,rng.uniform(1,3.2), (255,255,240,rng.randrange(50,210)))
    # matahari / bulan
    if theme in ('3','4','6'):
        glow(img, 2050, 250, 300, (220,230,255,80), SS)
        p.circ(2050,250,105,C('#f6f1dc'))
        for i in range(16):
            p.circ(2050+rng.uniform(-75,75),250+rng.uniform(-75,75),rng.uniform(8,26),
                   C('#ddd3b8',170))
    elif theme != '1':
        glow(img, 1980, 430, 430, (255,190,90,110), SS)
        p.circ(1980,430,128,C('#fff0c0'))
        p.circ(1980,430,104,C('#ffe082'))
    for i in range(13):
        cloud(p, rng, rng.uniform(-100,W+100), rng.uniform(60,430),
              rng.uniform(58,128), mix(C(mid),C('#ffffff'),0.42),
              alpha=120 if theme=='3' else 165)
    # burung jauh
    for i in range(14):
        x=rng.uniform(100,W-100); y=rng.uniform(120,430); s=rng.uniform(9,20)
        p.arc([x-s,y-s*0.5,x,y+s*0.5],200,340,C('#2a1a3a',190),3.4)
        p.arc([x,y-s*0.5,x+s,y+s*0.5],200,340,C('#2a1a3a',190),3.4)
    # gunung berlapis berkabut
    mountains(p, rng, W, 900, 560, mix(C(top),C('#8fa8c8'),0.38), snow=theme in ('5','7'))
    for i in range(5):
        cloud(p, rng, rng.uniform(0,W), rng.uniform(700,840), rng.uniform(70,130),
              C('#ffffff'), alpha=42)
    mountains(p, rng, W, 1010, 430, mix(C(top),C('#5a7a6a'),0.42), snow=theme=='5')
    if theme == '3':
        # gua: dinding batu menutup langit/gunung
        img = gradient(W,H,C('#141830'),C('#232845'),C('#3a3358'),SS); p = P(img,SS)
        for i in range(46):
            x=rng.uniform(-80,W); ln=rng.uniform(180,620); wd=rng.uniform(50,150)
            col = shade(C('#454b73'),rng.uniform(-0.25,0.2))
            p.poly([(x,-20),(x+wd,-20),(x+wd/2,ln)],fill=col)
            p.poly([(x+wd*0.5,-20),(x+wd,-20),(x+wd/2,ln)],fill=shade(col,-0.22)[:3]+(170,))
            for j in range(7):
                p.line([(x+rng.uniform(8,wd-8),rng.uniform(0,ln*0.6)),
                        (x+wd/2+rng.uniform(-14,14),ln*rng.uniform(0.6,0.95))],
                       shade(col,rng.uniform(-0.35,0.3))[:3]+(120,),4)
        for i in range(26):
            x=rng.uniform(0,W); y=rng.uniform(60,700)
            glow(img,x,y,rng.uniform(40,110),(120,200,255,55),SS)
            p.circ(x,y,rng.uniform(2,5),C('#bfe9ff',220))
    # tanah dasar
    ground_cols = {'3':('#2c2a44','#45406a'),'5':('#dfe9f5','#aebfd8'),
                   '4':('#4a2c4a','#6d4258'),'6':('#3a5a52','#5a7a62')}
    g0,g1 = ground_cols.get(theme, ('#3f7a3a','#79a852'))
    gimg = gradient(W,560,C(g1),mix(C(g1),C(g0),0.5),C(g0),SS)
    img.alpha_composite(gimg,(0,880)); p = P(img,SS)
    # bukit tanah berlapis
    for i,(yy,col) in enumerate([(900,mix(C(g1),C('#ffffff'),0.12)),(990,C(g1)),(1100,mix(C(g1),C(g0),0.45))]):
        pts=[(-60,H),(-60,yy)]
        for x in range(0,W+120,160):
            pts.append((x,yy+math.sin(x/420+i*2.1)*36+rng.uniform(-12,12)))
        pts.append((W+60,H))
        p.poly(pts,fill=col[:3]+(235,))
    if theme in ('village','festival','4','7','0'):
        distant_houses(p, rng, 985, n=11, scale=1.05,
                       dark=C('#50304e') if theme!='0' else C('#5a6a7a'))
    # elemen khas daerah
    if theme == 'village':
        # sungai + jembatan kiri, plaza batu tengah, sakura besar
        grass_field(p,rng,W,1080,350,[C('#4e8c3a'),C('#67a84b'),C('#8fbf5f')],flowers=300)
        p.ell([-260,1040,820,1520],fill=C('#8a9a5a'))
        p.ell([-220,1076,780,1490],fill=C('#a8b878'))
        water(p,rng,(-40,1100,720,1470),C('#3a7fb8'))
        for i in range(9):
            p.rrect([60+i*74,1128-math.sin(i/8*math.pi)*46,128+i*74,1160-math.sin(i/8*math.pi)*46],
                    10,fill=C('#8d5a2b'))
        for i in range(6):
            x=90+i*118; y=1120-math.sin(i/5*math.pi)*46
            p.line([(x,y),(x,y-92)],C('#6d3b12'),11); p.circ(x,y-100,13,C('#c62828'))
        stone_path(p,rng,1420,980,1460,330,760)
        tree(p,rng,240,1180,1.55,[C('#f48fb1'),C('#f8bbd0'),C('#ec7fa8'),C('#ffd7e8')])
        tree(p,rng,2360,1150,1.35,[C('#f48fb1'),C('#f8bbd0'),C('#e573a0')])
        pine(p,rng,760,1030,1.0); pine(p,rng,2050,1010,0.85)
        lantern_string(p,rng,120,2440,300,sag=120,n=15)
        banner_flags(p,rng,240,2320,470,sag=90,n=17)
        for i in range(240):  # kelopak beterbangan
            x=rng.uniform(0,W); y=rng.uniform(240,1250)
            p.ell([x-9,y-5,x+9,y+5],fill=C('#ffc7dd',rng.randrange(110,220)))
    elif theme == 'festival':
        stone_path(p,rng,1280,1000,1460,420,820,C('#b89a72'))
        for sx in (260,880,1500,2120):
            # kios festival
            p.rrect([sx-190,1010,sx+190,1180],14,fill=C('#7a4a26'))
            for i in range(7):
                p.poly([(sx-220+i*64,1018),(sx-156+i*64,1018),(sx-120+i*64,920),(sx-184+i*64,920)],
                       fill=C('#c62828') if i%2==0 else C('#fff3d6'))
            for i in range(9):
                p.circ(sx-150+i*38,1090+rng.uniform(-16,16),22,
                       rng.choice([C('#ef5350'),C('#ffb74d'),C('#ffee58'),C('#81c784')]))
            lantern(p,sx-205,980,0.9); lantern(p,sx+205,980,0.9,C('#ffb74d'))
        tree(p,rng,130,1120,1.25,[C('#f48fb1'),C('#f8bbd0'),C('#ec7fa8')])
        tree(p,rng,2440,1120,1.25,[C('#f48fb1'),C('#f8bbd0'),C('#ec7fa8')])
        lantern_string(p,rng,60,2500,260,sag=130,n=17)
        banner_flags(p,rng,180,2380,470,sag=90,n=19)
        for i in range(9):  # kembang api
            x=rng.uniform(200,W-200); y=rng.uniform(120,430)
            col=rng.choice([C('#ffd54f'),C('#ff8a80'),C('#82b1ff'),C('#b9f6ca'),C('#ea80fc')])
            for k in range(18):
                a=k*math.tau/18; r=rng.uniform(60,120)
                p.line([(x+math.cos(a)*18,y+math.sin(a)*18),(x+math.cos(a)*r,y+math.sin(a)*r)],
                       col[:3]+(210,),4)
                p.circ(x+math.cos(a)*r,y+math.sin(a)*r,5,col[:3]+(235,))
        grass_field(p,rng,W,1160,270,[C('#4e8c3a'),C('#67a84b')],flowers=180)
    elif theme == '0':
        stone_path(p,rng,1280,1020,1460,380,780)
        for tx in (300,1280,2260):  # target latihan
            p.line([(tx,1130),(tx,880)],C('#8d5a2b'),22)
            for r,col in [(120,'#fff8ec'),(90,'#c62828'),(58,'#fff8ec'),(28,'#c62828')]:
                p.circ(tx,830,r,C(col)); p.circ(tx,830,r,C('#6d3b12',120),outline=C('#6d3b12',140),width=4)
        tree(p,rng,180,1150,1.2,[C('#66bb6a'),C('#43a047'),C('#a5d6a7')])
        tree(p,rng,2400,1150,1.2,[C('#f48fb1'),C('#f8bbd0')])
        banner_flags(p,rng,300,2260,420,sag=80,n=15)
        grass_field(p,rng,W,1070,360,[C('#558b3a'),C('#74ac4e'),C('#9cc46a')],flowers=300)
    elif theme == '1':
        for layer,(yy,sc,col) in enumerate([(1010,0.8,'#2e6b4a'),(1120,1.05,'#2e7d32'),(1260,1.35,'#43a047')]):
            x=-40
            while x<W+60:
                h=rng.uniform(520,820)*sc; wd=rng.uniform(34,58)*sc
                lean=rng.uniform(-26,26)
                p.rrect([x,yy-h,x+wd,yy],wd*0.4,fill=shade(C(col),rng.uniform(-0.14,0.16)))
                p.rrect([x+wd*0.14,yy-h,x+wd*0.4,yy],wd*0.2,fill=shade(C(col),0.34)[:3]+(150,))
                for ry in range(int(yy-h+70),int(yy),int(96*sc)):
                    p.line([(x-3,ry),(x+wd+3,ry)],shade(C(col),-0.32),7*sc)
                for j in range(7):
                    ly=yy-h+rng.uniform(0,h*0.55)
                    side=rng.choice([-1,1])
                    p.poly([(x+wd/2,ly),(x+wd/2+side*rng.uniform(90,190)*sc,ly-rng.uniform(24,70)*sc),
                            (x+wd/2+side*26*sc,ly+34*sc)],
                           fill=shade(C(col),rng.uniform(0.08,0.4))[:3]+(225,))
                x+=wd*rng.uniform(1.25,2.0)
        stone_path(p,rng,1280,1160,1460,300,680,C('#a8a284'))
        for i in range(320):
            x=rng.uniform(0,W); y=rng.uniform(300,1300)
            p.ell([x-11,y-5,x+11,y+5],fill=C('#a5d6a7',rng.randrange(100,215)))
        grass_field(p,rng,W,1180,250,[C('#2e7d32'),C('#43a047'),C('#66bb6a')],flowers=90)
    elif theme == '2':
        water(p,rng,(-40,1010,W+40,1470),C('#2f86c4'))
        for i in range(26):  # batu sungai
            x=rng.uniform(0,W); y=rng.uniform(1030,1400); r=rng.uniform(36,110)
            p.ell([x-r,y-r*0.42,x+r,y+r*0.42],fill=shade(C('#8fa3ad'),rng.uniform(-0.2,0.2)))
            p.ell([x-r*0.6,y-r*0.34,x+r*0.35,y-r*0.02],fill=C('#c3d3da',170))
            foliage(p,rng,x+r*0.4,y-r*0.3,r*0.34,[C('#66bb6a'),C('#43a047')],n=22)
        # jembatan kayu melengkung
        for i in range(17):
            f=i/16; x=330+f*1900; y=1060-math.sin(f*math.pi)*150
            p.rrect([x-62,y,x+62,y+34],9,fill=shade(C('#9a6535'),rng.uniform(-0.14,0.14)))
        for i in range(11):
            f=i/10; x=360+f*1840; y=1046-math.sin(f*math.pi)*150
            p.line([(x,y),(x,y-104)],C('#6d3b12'),13); p.circ(x,y-114,15,C('#c62828'))
        pts=[(360+i*184,936-math.sin(i/10*math.pi)*150) for i in range(11)]
        p.line(pts,C('#8d5a2b'),13)
        tree(p,rng,170,1080,1.15,[C('#66bb6a'),C('#81c784'),C('#a5d6a7')])
        tree(p,rng,2420,1080,1.15,[C('#f48fb1'),C('#f8bbd0')])
        for i in range(50):  # alang-alang tepi
            x=rng.choice([rng.uniform(0,420),rng.uniform(2140,W)]); y=rng.uniform(1180,1430)
            for j in range(6):
                p.line([(x,y),(x+rng.uniform(-30,30),y-rng.uniform(80,170))],
                       C('#5a9c4a',220),5)
    elif theme == '3':
        for i in range(34):  # stalagmit + kristal
            x=rng.uniform(-40,W); h=rng.uniform(120,430); wd=rng.uniform(60,170)
            col=shade(C('#4a5078'),rng.uniform(-0.2,0.2))
            p.poly([(x,1460),(x+wd/2,1460-h),(x+wd,1460)],fill=col)
            p.poly([(x+wd/2,1460-h),(x+wd,1460),(x+wd*0.66,1460)],fill=shade(col,-0.24)[:3]+(170,))
        for i in range(30):
            x=rng.uniform(60,W-60); y=rng.uniform(1080,1410); h=rng.uniform(90,300)
            col=rng.choice([C('#7fd4ff'),C('#b39dff'),C('#7ff0d4'),C('#ffb3e2')])
            glow(img,x,y-h/2,h*0.75,col[:3]+(52,),SS)
            p.poly([(x-34,y),(x,y-h),(x+34,y)],fill=col[:3]+(225,))
            p.poly([(x,y-h),(x+34,y),(x+8,y)],fill=shade(col,-0.28)[:3]+(200,))
            p.line([(x,y-h+16),(x-8,y-24)],(255,255,255,190),6)
        water(p,rng,(-40,1300,W+40,1470),C('#2a4a7a'),C('#9fd8ff'))
        for i in range(200):
            p.circ(rng.uniform(0,W),rng.uniform(500,1350),rng.uniform(1.5,4),C('#cfe9ff',rng.randrange(60,200)))
    elif theme == '4':
        stone_path(p,rng,1280,1040,1460,460,860,C('#9a7a5e'))
        for sx in (300,950,1610,2260):
            p.rrect([sx-250,940,sx+250,1190],16,fill=C('#6d4525'))
            for i in range(8):
                p.poly([(sx-285+i*72,952),(sx-213+i*72,952),(sx-170+i*72,838),(sx-242+i*72,838)],
                       fill=rng.choice([C('#c62828'),C('#1565c0'),C('#2e7d32'),C('#ef6c00')]) if i%2==0 else C('#fff3d6'))
            for i in range(14):
                p.circ(sx-205+i*32,1052+rng.uniform(-20,26),24,
                       rng.choice([C('#ef5350'),C('#ffb74d'),C('#ffee58'),C('#81c784'),C('#ba68c8')]))
            for i in range(6):
                p.rrect([sx-215+i*74,1110,sx-155+i*74,1172],8,fill=shade(C('#a06a35'),rng.uniform(-0.15,0.15)))
            lantern(p,sx-268,900,1.0); lantern(p,sx+268,900,1.0,C('#ffb74d'))
        lantern_string(p,rng,40,2520,240,sag=150,n=19)
        lantern_string(p,rng,200,2360,520,sag=110,n=15)
        for i in range(260):
            p.circ(rng.uniform(0,W),rng.uniform(700,1400),rng.uniform(1.5,4),C('#ffd98a',rng.randrange(50,170)))
    elif theme == '5':
        for i in range(16):
            pine(p,rng,rng.uniform(-40,W),rng.uniform(1000,1240),rng.uniform(0.7,1.25),C('#2a5a4a'))
            # salju di pohon digambar ulang sebagian
        stone_path(p,rng,1280,1100,1460,340,760,C('#cfdce8'))
        for i in range(60):  # gundukan salju
            x=rng.uniform(0,W); y=rng.uniform(1020,1430); r=rng.uniform(50,180)
            p.ell([x-r,y-r*0.3,x+r,y+r*0.3],fill=C('#f2f7fc',235))
            p.ell([x-r*0.55,y-r*0.3,x+r*0.3,y-r*0.02],fill=(255,255,255,200))
        for i in range(9):
            cloud(p,rng,rng.uniform(0,W),rng.uniform(760,1080),rng.uniform(180,320),C('#ffffff'),alpha=105)
        for i in range(900):
            p.circ(rng.uniform(0,W),rng.uniform(0,H),rng.uniform(1.5,5),(255,255,255,rng.randrange(70,225)))
    elif theme == '6':
        water(p,rng,(-40,980,W+40,1470),C('#3a6ea8'),C('#ffd9c4'))
        glow(img,2050,1180,330,(255,220,190,70),SS)
        for i in range(70):  # teratai
            x=rng.uniform(40,W-40); y=rng.uniform(1030,1410); r=rng.uniform(34,96)
            p.pie([x-r,y-r*0.42,x+r,y+r*0.42],18,342,fill=shade(C('#3e8c4a'),rng.uniform(-0.15,0.2)))
            p.arc([x-r*0.7,y-r*0.3,x+r*0.7,y+r*0.3],20,340,C('#2e6b34',170),4)
            if rng.random()<0.55:
                for k in range(6):
                    a=k*math.tau/6
                    p.ell([x+math.cos(a)*20-15,y-16+math.sin(a)*9-11,x+math.cos(a)*20+15,y-16+math.sin(a)*9+11],
                          fill=C('#ffb7d5',235))
                p.circ(x,y-16,11,C('#ffd54f'))
        for i in range(44):  # alang-alang + capung
            x=rng.choice([rng.uniform(0,360),rng.uniform(2200,W)]); y=rng.uniform(1150,1440)
            for j in range(5):
                p.line([(x,y),(x+rng.uniform(-26,26),y-rng.uniform(110,230))],C('#4a8c5a',225),5)
            p.circ(x,y-rng.uniform(120,220),7,C('#8d5a2b'))
        tree(p,rng,190,1060,1.2,[C('#f48fb1'),C('#f8bbd0'),C('#ec7fa8')])
        tree(p,rng,2380,1060,1.1,[C('#66bb6a'),C('#81c784')])
        for i in range(160):
            p.circ(rng.uniform(0,W),rng.uniform(900,1400),rng.uniform(1.5,4),C('#ffe9b8',rng.randrange(60,190)))
    elif theme == '7':
        stone_path(p,rng,1280,1080,1460,360,800,C('#a88a6e'))
        # gerbang raksasa orisinal
        for gx in (930,1630):
            p.rrect([gx-62,430,gx+62,1120],22,fill=C('#8e2424'))
            p.rrect([gx-62,430,gx-16,1120],18,fill=C('#b23a3a',200))
            for yy in range(500,1100,110):
                p.line([(gx-62,yy),(gx+62,yy)],C('#5e1414',190),8)
            p.rrect([gx-86,1090,gx+86,1160],14,fill=C('#6d6d64'))
            lantern(p,gx+(150 if gx<1280 else -150),760,1.15)
        p.rrect([760,330,1800,440],30,fill=C('#a52c2c'))
        p.rrect([760,330,1800,378],26,fill=C('#c94a4a',190))
        p.rrect([850,560,1710,650],24,fill=C('#8e2424'))
        p.poly([(700,345),(1280,205),(1860,345),(1740,392),(820,392)],fill=C('#4a2c3a'))
        for i in range(17):
            x=790+i*62
            p.line([(x,352-abs(i-8)*-4),(x+30,392)],C('#2e1a26',170),6)
        p.circ(1280,385,58,C('#ffd54f')); p.circ(1280,385,42,C('#fff3c4'))
        for k in range(5):
            a=-math.pi/2+k*math.tau/5
            p.circ(1280+math.cos(a)*24,385+math.sin(a)*24,12,
                   [C('#e65100'),C('#1565c0'),C('#f9a825'),C('#6d4c41'),C('#2e7d32')][k])
        pine(p,rng,260,1120,1.35); pine(p,rng,2320,1120,1.35)
        tree(p,rng,560,1160,0.95,[C('#f48fb1'),C('#f8bbd0')])
        tree(p,rng,2020,1160,0.95,[C('#f48fb1'),C('#f8bbd0')])
        banner_flags(p,rng,420,2140,700,sag=70,n=13)
        grass_field(p,rng,W,1160,270,[C('#4e8c3a'),C('#67a84b')],flowers=220)
        for i in range(200):
            p.circ(rng.uniform(0,W),rng.uniform(500,1350),rng.uniform(1.5,4.5),
                   rng.choice([C('#ffb74d',170),C('#ffd54f',170),C('#ffc7dd',170)]))
    grain(img,rng,alpha=11,scale=3)
    vignette(img,78)
    return save(img,name,quality=84)

# ================= BANGUNAN =================
BUILDINGS = [  # idx sama dengan BUILDINGS di MainActivity + event=10
    ('misi','#c62828','#f3e2c2'),('akademi','#1565c0','#eef2e4'),('toko','#ef6c00','#f7e8c8'),
    ('arena','#6a1b9a','#efe2f2'),('hewan','#2e7d32','#eef3da'),('latihan','#00838f','#e8f2ec'),
    ('markas','#ad1457','#f6e6da'),('perjalanan','#5d7a2a','#f2ecd8'),('pandai','#37474f','#e6ddd2'),
    ('berburu','#33691e','#eef0dc'),('event','#7b1fa2','#f6e8f4'),
]
def roof_tiles(p,rng,pts,col):
    # bentuk atap sebagai mask, sisik genteng terisi di dalamnya
    mask = Image.new('L', p.img.size, 0)
    ImageDraw.Draw(mask).polygon([(x*p.ss,y*p.ss) for x,y in pts], fill=255)
    layer = Image.new('RGBA', p.img.size, (0,0,0,0))
    lp = P(layer, p.ss)
    x0=min(q[0] for q in pts); x1=max(q[0] for q in pts)
    y0=min(q[1] for q in pts); y1=max(q[1] for q in pts)
    lp.poly(pts, fill=col)
    # lereng kiri terang, kanan teduh
    cx=(x0+x1)/2
    lp.poly([(x0,y1),(cx,y0),(cx,y1)], fill=shade(col,0.16)[:3]+(150,))
    lp.poly([(cx,y0),(x1,y1),(cx,y1)], fill=shade(col,-0.20)[:3]+(160,))
    rows=8
    for i in range(rows):
        f=i/rows; y=y0+(y1-y0)*f; rh=(y1-y0)/rows
        n=16
        for j in range(n):
            x=x0+(j+(0.5 if i%2 else 0))*(x1-x0)/n
            tw=(x1-x0)/n
            c=shade(col, rng.uniform(-0.13,0.13))
            lp.pie([x-tw*0.58,y-rh*0.35,x+tw*0.58,y+rh*1.25],0,180,fill=c)
            lp.arc([x-tw*0.58,y-rh*0.35,x+tw*0.58,y+rh*1.25],0,180,
                   shade(col,-0.34)[:3]+(190,),5)
            lp.arc([x-tw*0.34,y-rh*0.12,x+tw*0.30,y+rh*0.86],180,330,
                   shade(col,0.34)[:3]+(130,),5)
        lp.line([(x0,y+rh*0.92),(x1,y+rh*0.92)],shade(col,-0.30)[:3]+(150,),6)
    for i in range(220):
        x=rng.uniform(x0,x1); y=rng.uniform(y0,y1)
        lp.circ(x,y,rng.uniform(2,6),shade(col,rng.uniform(-0.3,0.3))[:3]+(80,))
    layer.putalpha(Image.composite(layer.split()[3], Image.new('L',p.img.size,0), mask))
    p.img.alpha_composite(layer)
    p.poly(pts, outline=shade(col,-0.38), width=7)

def wood_wall(p,rng,box,col):
    x0,y0,x1,y1=box
    p.rect(box,fill=col)
    x=x0
    while x<x1:
        wd=rng.uniform(44,66)
        p.rect([x,y0,min(x+wd,x1),y1],fill=shade(col,rng.uniform(-0.07,0.07))[:3]+(120,))
        p.line([(x,y0),(x,y1)],C('#8d5a2b',150),4)
        for i in range(7):
            gx=x+rng.uniform(6,wd-6)
            p.line([(gx,y0+rng.uniform(0,(y1-y0)*0.5)),(gx+rng.uniform(-5,5),y1-rng.uniform(0,(y1-y0)*0.4))],
                   C('#a06a35',52),2.6)
        x+=wd
    p.rect([x0,y0,x1,y0+16],fill=C('#8d5a2b',210))
    p.rect([x0,y1-16,x1,y1],fill=C('#8d5a2b',210))

def stone_base(p,rng,box):
    x0,y0,x1,y1=box
    p.rrect(box,18,fill=C('#8d8d84'))
    y=y0+8
    while y<y1-16:
        x=x0+rng.uniform(-30,10)
        while x<x1-30:
            wd=rng.uniform(70,140); ht=rng.uniform(30,46)
            c=shade(C('#9a9a90'),rng.uniform(-0.18,0.16))
            p.rrect([x,y,min(x+wd,x1-6),min(y+ht,y1-6)],16,fill=c,outline=C('#5f5f56',170),width=4)
            p.ell([x+10,y+5,x+wd*0.55,y+ht*0.45],fill=shade(c,0.22)[:3]+(130,))
            x+=wd+8
        y+=44

def window_glow(p,x,y,w=86,h=104,frame=C('#6d3b12')):
    glow(p.img,x+w/2,y+h/2,w*0.95,(255,190,80,66),p.ss)
    p.rrect([x-10,y-10,x+w+10,y+h+10],12,fill=frame)
    grad=gradient(int(w),int(h),C('#ffeec0'),C('#ffd98a'),C('#ffb74d'),p.ss)
    p.img.alpha_composite(grad,(int(x*p.ss),int(y*p.ss)))
    for i in range(1,3):
        p.line([(x+w*i/3,y),(x+w*i/3,y+h)],frame,7)
    for i in range(1,3):
        p.line([(x,y+h*i/3),(x+w,y+h*i/3)],frame,7)
    p.line([(x+12,y+h-14),(x+w*0.55,y+12)],(255,255,255,120),11)

def building(idx):
    key,roof_c,wall_c = BUILDINGS[idx]
    name=f"building_{idx}_{key}.webp"
    rng=rng_for(name); S=1024; SS=2
    img,p=canvas(S,S,SS)
    roof,wall=C(roof_c),C(wall_c)
    soft_shadow(img,512,918,400,52,120,SS)
    if idx==3:  # Arena: gerbang + ring, bukan rumah
        for gx in (238,786):
            p.rrect([gx-52,300,gx+52,880],20,fill=C('#8e2424'))
            p.rrect([gx-52,300,gx-8,880],16,fill=C('#c94a4a',190))
            for yy in range(380,860,96): p.line([(gx-52,yy),(gx+52,yy)],C('#5e1414',190),7)
            stone_base(p,rng,[gx-88,852,gx+88,930])
            lantern(p,gx+(128 if gx<512 else -128),560,1.05)
        p.rrect([130,238,894,330],28,fill=C('#a52c2c'))
        p.rrect([130,238,894,282],24,fill=C('#c94a4a',190))
        p.rrect([210,430,814,508],22,fill=C('#8e2424'))
        roof_tiles(p,rng,[(86,252),(512,118),(938,252),(830,306),(194,306)],C('#4a2c3a'))
        p.circ(512,284,54,C('#ffd54f')); p.circ(512,284,38,C('#fff3c4'))
        # ring arena
        p.ell([196,742,828,946],fill=C('#c9a86a'))
        p.ell([238,766,786,922],fill=C('#e2c491'))
        for r in (250,190,120):
            p.ell([512-r,844-r*0.36,512+r,844+r*0.36],outline=C('#a67c44',190),width=7)
        for i in range(500):
            a=rng.uniform(0,math.tau); rr=math.sqrt(rng.random())
            p.circ(512+math.cos(a)*rr*290,844+math.sin(a)*rr*92,rng.uniform(2,6),
                   shade(C('#c9a86a'),rng.uniform(-0.3,0.3))[:3]+(150,))
        banner_flags(p,rng,238,786,520,sag=64,n=9)
        for sx in (150,874):
            p.line([(sx,880),(sx,560)],C('#5d4037'),13)
            p.poly([(sx,560),(sx+(150 if sx<512 else -150),596),(sx,668)],fill=C('#6a1b9a'))
            p.circ(sx+(52 if sx<512 else -52),606,24,C('#ffd54f'))
        grain(img,rng,alpha=9,scale=3)
        return save(finish(img,S,S),name,quality=88)
    if idx==10:  # Event: panggung festival
        stone_base(p,rng,[120,790,904,930])
        p.rrect([150,700,874,810],16,fill=C('#7a4a26'))
        for x in range(170,860,58):
            p.line([(x,706),(x,804)],C('#5d3517',170),5)
        for gx in (190,834):
            p.rrect([gx-34,330,gx+34,720],16,fill=C('#6d3b12'))
            lantern(p,gx,430,1.0,C('#ba68c8'))
        roof_tiles(p,rng,[(96,360),(512,150),(928,360),(806,430),(218,430)],roof)
        p.rrect([212,430,812,700],14,fill=C('#4a1a5e',235))
        for i in range(9):  # tirai panggung
            x=232+i*66
            p.poly([(x,436),(x+58,436),(x+44,692),(x+14,692)],
                   fill=shade(C('#7b1fa2'),rng.uniform(-0.18,0.14))[:3]+(225,))
        p.circ(512,560,104,C('#ffd54f')); p.circ(512,560,80,C('#fff3c4'))
        for k in range(5):
            a=-math.pi/2+k*math.tau/5
            p.circ(512+math.cos(a)*42,560+math.sin(a)*42,21,
                   [C('#e65100'),C('#1565c0'),C('#f9a825'),C('#6d4c41'),C('#2e7d32')][k])
        lantern_string(p,rng,190,834,470,sag=58,n=9)
        banner_flags(p,rng,150,874,660,sag=44,n=11)
        for i in range(7):  # kembang api kecil
            x=rng.uniform(120,904); y=rng.uniform(60,300)
            col=rng.choice([C('#ffd54f'),C('#ff8a80'),C('#82b1ff'),C('#ea80fc')])
            for k in range(14):
                a=k*math.tau/14; r=rng.uniform(38,78)
                p.line([(x+math.cos(a)*12,y+math.sin(a)*12),(x+math.cos(a)*r,y+math.sin(a)*r)],col[:3]+(215,),4)
        grain(img,rng,alpha=9,scale=3)
        return save(finish(img,S,S),name,quality=88)
    # rumah dasar dua lantai / menara markas lebih tinggi
    tall = idx==6
    top_y = 300 if tall else 430
    stone_base(p,rng,[150,800,874,932])
    # sisi kanan teduh
    p.poly([(742,top_y+90),(880,top_y+30),(880,830),(742,884)],fill=shade(wall,-0.20))
    wood_wall(p,rng,[196,top_y,742,884],wall)
    # balok sudut
    for x in (196,742):
        p.rect([x-16,top_y-6,x+16,888],fill=C('#7a4a21'))
        for yy in range(top_y+60,880,120): p.circ(x,yy,8,C('#ffd54f'))
    if tall:
        wood_wall(p,rng,[286,250,650,470],shade(wall,0.05))
        roof_tiles(p,rng,[(220,292),(468,120),(716,292),(640,352),(296,352)],roof)
        window_glow(p,424,318,88,104)
        p.line([(468,120),(468,52)],C('#5d4037'),10)
        p.poly([(468,52),(612,84),(468,128)],fill=C('#ad1457'))
        p.circ(516,88,22,C('#ffd54f'))
    # atap utama
    roof_tiles(p,rng,[(104,top_y+66),(512,top_y-196),(920,top_y+66),(800,top_y+150),(224,top_y+150)],roof)
    p.line([(392,top_y-168),(632,top_y-168)],shade(roof,-0.36),30)
    for i in range(9):
        p.circ(408+i*26,top_y-168,13,shade(roof,0.22))
    p.circ(512,top_y-212,24,C('#ffd54f')); p.circ(512,top_y-212,14,C('#fff3c4'))
    # pintu + noren + tangga
    p.rrect([442,650,582,884],16,fill=C('#4e342e'))
    p.rrect([458,666,566,884],12,fill=C('#6d4c41'))
    for i in range(5):
        p.line([(470+i*22,676),(470+i*22,874)],C('#4e342e',150),4)
    p.rrect([442,650,582,724],14,fill=shade(roof,-0.05))
    for i in range(3):
        p.line([(489+i*47,652),(489+i*47,722)],shade(roof,-0.32),6)
    p.circ(512,686,22,C('#fff3d6')); p.circ(512,686,12,shade(roof,0.25))
    p.circ(552,790,10,C('#ffd54f'))
    stone_base(p,rng,[408,884,616,936])
    window_glow(p,262,610,96,118)
    window_glow(p,634,610,96,118)
    lantern(p,404,700,0.82); lantern(p,622,700,0.82,C('#ffb74d'))
    # tanaman pot
    for px in (286,706):
        p.poly([(px-44,884),(px+44,884),(px+30,936),(px-30,936)],fill=C('#b5533c'))
        foliage(p,rng,px,852,58,[C('#43a047'),C('#66bb6a'),C('#2e7d32')],n=46)
        for i in range(9):
            p.circ(px+rng.uniform(-44,44),852+rng.uniform(-36,30),8,
                   rng.choice([C('#f48fb1'),C('#ffd54f'),C('#ffffff')]))
    # ---- properti unik per bangunan ----
    if idx==0:  # Misi: papan pengumuman penuh kertas
        p.rrect([86,560,300,880],14,fill=C('#6d4525'))
        p.rrect([104,580,282,852],10,fill=C('#8d5a2b'))
        for i in range(14):
            x=rng.uniform(116,224); y=rng.uniform(592,790); w=rng.uniform(42,66); h=rng.uniform(52,84)
            p.rrect([x,y,x+w,y+h],5,fill=C('#fff8e6'),outline=C('#c9a86a'),width=3)
            for j in range(4):
                p.line([(x+8,y+14+j*14),(x+w-8,y+14+j*14)],C('#8d6e63',180),3.4)
            p.circ(x+w/2,y+8,6,C('#c62828'))
        p.poly([(70,566),(193,492),(316,566)],fill=C('#8e2424'))
    elif idx==1:  # Akademi: gulungan raksasa + buku
        p.rrect([96,540,196,900],44,fill=C('#fff3d6'))
        p.ell([96,514,196,586],fill=C('#e8dcc4')); p.ell([116,532,176,570],fill=C('#c89b5a'))
        p.rrect([96,690,196,736],10,fill=C('#1565c0'))
        for j in range(6):
            p.line([(118,610+j*22),(176,610+j*22)],C('#6d4c41',190),5)
            p.line([(118,760+j*20),(176,760+j*20)],C('#6d4c41',160),5)
        for i,col in enumerate([C('#c62828'),C('#2e7d32'),C('#f9a825')]):
            p.rrect([760,820-i*52,916,872-i*52],10,fill=col)
            p.rrect([776,832-i*52,900,846-i*52],5,fill=C('#fff8e6',220))
    elif idx==2:  # Toko: tenda + peti + barang
        for i in range(8):
            p.poly([(196+i*68,596),(264+i*68,596),(244+i*68,520),(216+i*68,520)],
                   fill=C('#ef6c00') if i%2==0 else C('#fff3d6'))
        for i in range(10):
            p.circ(240+i*56,880,30,rng.choice([C('#ef5350'),C('#ffb74d'),C('#ffee58'),C('#81c784'),C('#ba68c8')]))
            p.ell([222+i*56,858,252+i*56,882],fill=(255,255,255,110))
        for bx in (120,806):
            p.rrect([bx,792,bx+118,900],12,fill=C('#a06a35'))
            p.line([(bx,846),(bx+118,846)],C('#6d3b12'),8)
            p.line([(bx+59,792),(bx+59,900)],C('#6d3b12'),8)
            p.circ(bx+59,846,13,C('#ffd54f'))
    elif idx==4:  # Hewan: kandang + jejak + mangkuk
        for x in range(92,330,42):
            p.rrect([x,700,x+22,910],9,fill=C('#8d5a2b'))
        p.rrect([82,742,340,776],10,fill=C('#a06a35'))
        p.rrect([82,838,340,872],10,fill=C('#a06a35'))
        foliage(p,rng,210,690,86,[C('#66bb6a'),C('#43a047')],n=54)
        p.ell([726,856,900,922],fill=C('#1565c0')); p.ell([750,862,876,902],fill=C('#64b5f6'))
        for px,py in [(660,640),(716,690),(648,736)]:
            p.ell([px-24,py-6,px+24,py+34],fill=C('#2e7d32',220))
            for dx,dy in [(-30,-22),(-10,-34),(12,-34),(30,-20)]:
                p.circ(px+dx,py+dy,11,C('#2e7d32',220))
    elif idx==5:  # Latihan: boneka jerami + target
        p.line([(180,920),(180,610)],C('#8d5a2b'),20)
        p.line([(92,690),(268,690)],C('#8d5a2b'),16)
        p.ell([118,566,242,760],fill=C('#e3c878'))
        for i in range(70):
            x=rng.uniform(126,234); y=rng.uniform(580,746)
            p.line([(x,y),(x+rng.uniform(-18,18),y+rng.uniform(18,44))],
                   shade(C('#e3c878'),rng.uniform(-0.3,0.25))[:3]+(200,),4)
        p.rrect([118,650,242,690],10,fill=C('#00838f'))
        p.circ(180,612,34,C('#f3d9a4')); p.circ(168,606,6,C('#263238')); p.circ(192,606,6,C('#263238'))
        p.line([(760,920),(760,700)],C('#8d5a2b'),18)
        for r,col in [(104,'#fff8ec'),(78,'#c62828'),(50,'#fff8ec'),(24,'#c62828')]:
            p.circ(760,640,r,C(col))
        p.line([(700,580),(796,664)],C('#6d4c41'),8)
        p.poly([(796,664),(766,652),(778,686)],fill=C('#cfd8dc'))
    elif idx==7:  # Perjalanan: papan arah + peta + gerobak
        p.line([(180,920),(180,540)],C('#6d3b12'),22)
        for i,(yy,dirn,col) in enumerate([(580,1,'#8d5a2b'),(680,-1,'#a06a35'),(780,1,'#7a4a21')]):
            if dirn>0: pts=[(120,yy),(300,yy),(344,yy+34),(300,yy+68),(120,yy+68)]
            else: pts=[(240,yy),(60,yy),(16,yy+34),(60,yy+68),(240,yy+68)]
            p.poly(pts,fill=C(col))
            p.circ(180,yy+34,10,C('#ffd54f'))
        p.rrect([724,620,936,800],12,fill=C('#f3e2b8'),outline=C('#a06a35'),width=8)
        for i in range(7):
            pts=[(744+i*8,780-i*18),(800,730-i*14),(856,756-i*16),(916,690-i*10)]
            p.line(pts,C('#8d6e63',170),4)
        p.circ(790,690,13,C('#c62828')); p.circ(884,742,13,C('#1565c0'))
        p.rrect([716,842,944,912],14,fill=C('#8d5a2b'))
        p.circ(764,922,34,C('#5d4037')); p.circ(896,922,34,C('#5d4037'))
        p.circ(764,922,13,C('#c89b5a')); p.circ(896,922,13,C('#c89b5a'))
    elif idx==8:  # Pandai Besi: cerobong asap, tungku, landasan
        p.rrect([742,180,838,470],16,fill=C('#78909c'))
        for yy in range(220,460,52): p.line([(742,yy),(838,yy)],C('#546e7a'),8)
        for i in range(10):
            x=790+i*22; y=160-i*17; r=26+i*9
            cloud(p,rng,x,y,r*0.62,C('#eceff1'),alpha=150)
        glow(img,812,760,190,(255,120,40,96),SS)
        p.rrect([716,650,922,900],20,fill=C('#4e342e'))
        p.ell([756,706,882,846],fill=C('#ff7043'))
        p.ell([782,736,856,832],fill=C('#ffd54f'))
        for i in range(26):
            x=rng.uniform(756,882); y=rng.uniform(690,850)
            p.circ(x,y,rng.uniform(3,9),rng.choice([C('#fff3c4'),C('#ffb74d'),C('#ff7043')]))
        p.poly([(96,852),(300,852),(238,900),(238,936),(158,936),(158,900)],fill=C('#546e7a'))
        p.poly([(96,852),(300,852),(262,878),(130,878)],fill=C('#90a4ae'))
        p.line([(150,760),(238,846)],C('#8d5a2b'),17)
        p.rrect([196,724,300,778],12,fill=C('#78909c'))
    elif idx==9:  # Rumah Berburu: tanduk, jaring, kulit
        for side in (-1,1):
            cx=512+side*150
            pts=[(cx,300)]
            for i in range(1,7):
                pts.append((cx+side*i*34,300-i*30+math.sin(i)*16))
            p.line(pts,C('#e8dcc4'),17)
            for i in range(2,7,2):
                bx,by=pts[i]
                p.line([(bx,by),(bx+side*16,by-58)],C('#e8dcc4'),11)
        # jaring
        for i in range(7):
            p.line([(96+i*30,600),(96+i*30,850)],C('#d7ccc8',200),4)
            p.line([(96,600+i*42),(276,600+i*42)],C('#d7ccc8',200),4)
        for i in range(7):
            for j in range(7):
                p.circ(96+i*30,600+j*42,5,C('#a1887f'))
        # kulit hewan di jemuran
        p.line([(724,610),(936,610)],C('#6d3b12'),9)
        p.poly([(748,610),(912,610),(884,800),(830,756),(786,812),(756,740)],fill=C('#c89b72'))
        for i in range(18):
            x=rng.uniform(770,880); y=rng.uniform(640,770); r=rng.uniform(10,30)
            p.ell([x-r,y-r*0.6,x+r,y+r*0.6],fill=C('#a67c52',130))
    grain(img,rng,alpha=9,scale=3)
    return save(finish(img,S,S),name,quality=88)

# ================= KARAKTER BERLAPIS =================
ELEM_COLS=[C('#e65100'),C('#1565c0'),C('#f9a825'),C('#6d4c41'),C('#2e7d32')]
ELEM_LIGHT=[C('#ffab73'),C('#64b5f6'),C('#ffe082'),C('#bcaaa4'),C('#81c784')]
def glyph(p,x,y,r,element,col):
    if element<0: element=4
    if element==0:  # api
        p.poly([(x,y-r),(x+r*0.72,y+r*0.25),(x+r*0.3,y+r),(x-r*0.3,y+r),(x-r*0.72,y+r*0.25)],fill=col)
        p.poly([(x,y-r*0.28),(x+r*0.34,y+r*0.42),(x,y+r*0.82),(x-r*0.34,y+r*0.42)],fill=shade(col,0.45)[:3]+(210,))
    elif element==1:  # tetes air
        p.poly([(x,y-r),(x+r*0.72,y+r*0.35),(x+r*0.4,y+r),(x-r*0.4,y+r),(x-r*0.72,y+r*0.35)],fill=col)
        p.ell([x-r*0.42,y-r*0.05,x-r*0.05,y+r*0.62],fill=(255,255,255,150))
    elif element==2:  # petir
        p.poly([(x+r*0.28,y-r),(x-r*0.55,y+r*0.28),(x-r*0.02,y+r*0.28),(x-r*0.3,y+r),
                (x+r*0.62,y-r*0.18),(x+r*0.05,y-r*0.18)],fill=col)
    elif element==3:  # batu/gunung
        p.poly([(x-r,y+r*0.85),(x-r*0.35,y-r*0.55),(x,y-r),(x+r*0.42,y-r*0.4),(x+r,y+r*0.85)],fill=col)
        p.poly([(x,y-r),(x+r*0.42,y-r*0.4),(x+r,y+r*0.85),(x+r*0.2,y+r*0.85)],fill=shade(col,-0.25)[:3]+(180,))
    else:  # daun angin
        p.poly([(x-r*0.8,y+r*0.8),(x-r*0.55,y-r*0.5),(x+r*0.85,y-r*0.85),(x+r*0.5,y+r*0.55)],fill=col)
        p.line([(x-r*0.62,y+r*0.68),(x+r*0.62,y-r*0.62)],shade(col,-0.3),max(3,r*0.14))

def char_geometry(pose):
    # koordinat kanvas 1024, kaki ~y=920, kepala tengah ~(512,330)
    lean={0:0,1:46,2:-40,3:0}[pose]
    return lean

def thick(p,pts,col,w):
    p.line(pts,col,w)
    for x,y in pts: p.circ(x,y,w/2,col)

def char_layer(gender,pose,layer,element=0):
    name=f"char_{layer}_g{gender}_p{pose}" + (f"_e{element}" if layer in ('scarf','headband','plate') else "") + ".webp"
    rng=rng_for(name); S=1024; SS=2
    img,p=canvas(S,S,SS)
    lean=char_geometry(pose)
    cx=512+lean; hy=330  # tengah kepala
    skin=C('#ffcf9e'); skin_d=C('#e8a87c')
    gray=C('#f2f2f2')  # lapisan tint: terang -> warna asli, gelap -> bayangan
    if layer=='scarf':
        col=ELEM_COLS[element]; light=ELEM_LIGHT[element]
        sway=26 if pose==1 else 0
        # syal berkibar ke belakang (kiri)
        p.poly([(cx-40,hy+150),(cx-330-sway,hy+230),(cx-392-sway,hy+360),(cx-120,hy+300),(cx-30,hy+230)],fill=shade(col,-0.22))
        p.poly([(cx-36,hy+132),(cx-288-sway,hy+196),(cx-336-sway,hy+310),(cx-104,hy+262),(cx-24,hy+206)],fill=col)
        p.poly([(cx-36,hy+132),(cx-220-sway,hy+176),(cx-250-sway,hy+252),(cx-90,hy+224)],fill=light[:3]+(165,))
        for i in range(6):  # motif + rumbai
            glyph(p,cx-120-i*38,hy+214+((i%2)*26),17,element,(255,255,255,175))
            fx=cx-336-sway+i*10
            p.line([(fx,hy+306),(fx-22,hy+382)],shade(col,-0.3),9)
        # lilitan leher
        p.ell([cx-116,hy+196,cx+116,hy+272],fill=col)
        p.ell([cx-116,hy+196,cx+116,hy+238],fill=light[:3]+(190,))
        for i in range(7):
            glyph(p,cx-84+i*28,hy+232,11,element,(255,255,255,170))
    elif layer=='body':
        soft_shadow(img,512,936,250,34,105,SS)
        # kaki: celana gelap, balutan, sandal
        step=64 if pose==1 else 0
        for side,foot in [(-1,(cx-118,902)),(1,(cx+128+step,902))]:
            hip=(cx+side*62,700); knee=(cx+side*92+(step//2 if side>0 else 0),812)
            thick(p,[hip,knee,foot],C('#37474f'),86)
            thick(p,[knee,foot],C('#eceff1'),66)
            for i in range(4):
                yy=820+i*22
                p.line([(foot[0]-34,yy),(foot[0]+34,yy+18)],C('#b0bec5'),9)
                p.line([(foot[0]+34,yy),(foot[0]-34,yy+18)],C('#90a4ae'),9)
            p.ell([foot[0]-66,foot[1]+6,foot[0]+72,foot[1]+40],fill=C('#6d4c41'))
            p.line([(foot[0]-40,foot[1]+10),(foot[0],foot[1]-22)],C('#8d5a2b'),13)
            p.line([(foot[0]+42,foot[1]+10),(foot[0],foot[1]-22)],C('#8d5a2b'),13)
        # lengan kulit (sleeve digambar lapisan outfit)
        if pose==1:
            thick(p,[(cx-118,560),(cx-212,650),(cx-238,748)],skin,72)
            thick(p,[(cx+118,560),(cx+258,470),(cx+352,392)],skin,72)
            p.circ(cx-242,758,42,skin); p.circ(cx+362,386,44,skin)
        elif pose==2:
            thick(p,[(cx-118,560),(cx-238,612),(cx-292,540)],skin,72)
            thick(p,[(cx+118,560),(cx+226,660),(cx+252,756)],skin,72)
            p.circ(cx-298,532,42,skin); p.circ(cx+256,766,42,skin)
        else:
            thick(p,[(cx-118,560),(cx-216,656),(cx-240,756)],skin,72)
            thick(p,[(cx+118,560),(cx+216,656),(cx+244,756)],skin,72)
            p.circ(cx-244,766,42,skin); p.circ(cx+248,766,42,skin)
        for hx,hy2 in [(cx-244,766),(cx+248,766)] if pose==0 else []:
            for i in range(4):
                p.line([(hx-24+i*16,hy2+26),(hx-20+i*16,hy2+46)],skin_d,8)
        # leher + kepala besar
        p.rrect([cx-44,hy+150,cx+44,hy+240],30,fill=skin_d)
        p.circ(cx-196,hy+36,44,skin); p.circ(cx+196,hy+36,44,skin)
        p.ell([cx-218,hy+8,cx-174,hy+64],fill=skin_d)
        p.ell([cx+174,hy+8,cx+218,hy+64],fill=skin_d)
        # wajah: gradasi kulit
        face=radial(440,440,C('#ffe3ba'),C('#f2b183'),0.42,0.36)
        mask=Image.new('L',(440*SS,440*SS),0)
        ImageDraw.Draw(mask).ellipse([0,0,440*SS,440*SS],fill=255)
        face_big=face.resize((440*SS,440*SS),Image.BICUBIC)
        img.paste(face_big,(int((cx-220)*SS),int((hy-220)*SS)),mask)
        p=P(img,SS)
        # hidung, pipi
        p.line([(cx+8,hy+62),(cx-6,hy+92)],skin_d,10)
        p.ell([cx-168,hy+72,cx-92,hy+118],fill=C('#ff9d8a',105))
        p.ell([cx+92,hy+72,cx+168,hy+118],fill=C('#ff9d8a',105))
        if pose in (2,3):
            for side in (-1,1):
                ex=cx+side*82
                p.line([(ex-34,hy+6),(ex+34,hy+62)],C('#263238'),17)
                p.line([(ex+34,hy+6),(ex-34,hy+62)],C('#263238'),17)
            p.ell([cx-30,hy+104,cx+30,hy+146],fill=C('#8d5524'))
            for i in range(3):
                a=i*2.1
                sx=cx+math.cos(a)*150; sy=hy-238+math.sin(a)*36
                glyph(p,sx,sy,26,2,C('#ffd54f'))
        else:
            # alis + mata besar beriris
            for side in (-1,1):
                ex=cx+side*82
                p.line([(ex-52,hy-38),(ex+46,hy-50 if pose==1 else hy-42)],C('#4e342e'),16)
                p.ell([ex-42,hy-24,ex+42,hy+76],fill=(255,255,255,255))
                iris=radial(120,140,ELEM_LIGHT[element] if False else C('#7a4a21'),C('#2a1608'),0.5,0.4)
                m=Image.new('L',(84*SS,100*SS),0)
                ImageDraw.Draw(m).ellipse([0,0,84*SS,100*SS],fill=255)
                img.paste(iris.resize((84*SS,100*SS),Image.BICUBIC),
                          (int((ex-42)*SS),int((hy-24)*SS)),m)
                p=P(img,SS)
                p.ell([ex-20,hy+2,ex+20,hy+58],fill=C('#160c04'))
                p.circ(ex-15,hy+6,13,(255,255,255,255))
                p.circ(ex+16,hy+44,8,C('#b3e5fc',235))
                p.arc([ex-44,hy-28,ex+44,hy+78],180,360,C('#263238'),13)
                if gender==1:
                    for i in range(3):
                        p.line([(ex+side*(34+i*7),hy-16+i*10),(ex+side*(58+i*8),hy-34+i*8)],C('#263238'),11)
            # mulut senyum terbuka kecil
            p.pie([cx-34,hy+84,cx+34,hy+140],10,170,fill=C('#8d5524'))
            p.ell([cx-20,hy+114,cx+20,hy+138],fill=C('#e57373'))
    elif layer=='outfit':
        # torso jubah berlapis (tint abu terang)
        p.poly([(cx-168,806),(cx-138,596),(cx-70,548),(cx+70,548),(cx+138,596),(cx+168,806),
                (cx+96,846),(cx,812),(cx-96,846)],fill=gray)
        p.poly([(cx-168,806),(cx-138,596),(cx-70,548),(cx-30,548),(cx-58,846),(cx-96,846)],
               fill=C('#d9d9d9',210))
        p.poly([(cx+138,596),(cx+168,806),(cx+96,846),(cx+58,700),(cx+84,580)],
               fill=C('#bdbdbd',190))
        # kerah V + dada dalam
        p.poly([(cx-84,548),(cx,668),(cx+84,548),(cx+44,548),(cx,632),(cx-44,548)],fill=C('#ffffff'))
        p.poly([(cx-52,548),(cx,640),(cx+52,548)],fill=C('#e8e8e8'))
        for i in range(6):
            p.line([(cx-76+i*13,566+i*18),(cx-52+i*13,574+i*18)],C('#9e9e9e'),9)
            p.line([(cx+76-i*13,566+i*18),(cx+52-i*13,574+i*18)],C('#9e9e9e'),9)
        # lipatan kain
        for fx in (-118,-72,72,118):
            p.line([(cx+fx,636),(cx+fx*1.14,800)],C('#a8a8a8',190),11)
            p.line([(cx+fx+14,636),(cx+fx*1.14+14,800)],(255,255,255,150),7)
        # pola dada titik/garis (ikut tint)
        for i in range(5):
            for j in range(3):
                p.circ(cx-96+i*48,700+j*34,9,C('#c4c4c4',170))
        p.line([(cx-160,792),(cx+160,792)],C('#8f8f8f'),16)
        # lengan baju lebar
        if pose==1:
            thick(p,[(cx-118,606),(cx-200,684)],gray,118)
            thick(p,[(cx+118,606),(cx+244,500)],gray,118)
            thick(p,[(cx+196,530),(cx+268,478)],C('#cfcfcf'),104)
        elif pose==2:
            thick(p,[(cx-118,606),(cx-224,652)],gray,118)
            thick(p,[(cx+118,606),(cx+212,692)],gray,118)
        else:
            thick(p,[(cx-118,606),(cx-204,690)],gray,118)
            thick(p,[(cx+118,606),(cx+204,690)],gray,118)
        # sabuk, gesper, kantong, gulungan
        p.rrect([cx-150,712,cx+150,762],18,fill=C('#6b6b6b'))
        p.rrect([cx-150,712,cx+150,732],14,fill=C('#9a9a9a'))
        p.circ(cx,737,32,C('#e8e8e8')); p.circ(cx,737,20,C('#bdbdbd'))
        p.rrect([cx-176,762,cx-84,842],18,fill=C('#8a8a8a'))
        p.rrect([cx-176,762,cx-84,796],14,fill=C('#666666'))
        p.circ(cx-130,818,13,C('#e8e8e8'))
        p.ell([cx+96,756,cx+158,844],fill=C('#f5f5f5'))
        p.ell([cx+104,746,cx+150,782],fill=C('#dcdcdc'))
        p.arc([cx+112,752,cx+142,778],0,360,C('#9e9e9e'),7)
        p.line([(cx+127,756),(cx+127,838)],C('#b5b5b5'),13)
        if gender==1:  # rok jubah
            p.poly([(cx-168,806),(cx+168,806),(cx+196,884),(cx-196,884)],fill=C('#e2e2e2',235))
            for fx in (-130,-64,0,64,130):
                p.line([(cx+fx,812),(cx+fx*1.18,880)],C('#b0b0b0',190),10)
    elif layer=='hair':
        if gender==1:
            # rambut panjang belakang + poni
            p.poly([(cx-226,hy+210),(cx-238,hy-120),(cx-120,hy-238),(cx+120,hy-238),
                    (cx+238,hy-120),(cx+226,hy+250),(cx+150,hy+190),(cx+168,hy-60),
                    (cx-168,hy-60),(cx-150,hy+190)],fill=gray)
            # lubang wajah: gambar ulang area wajah transparan tidak bisa;
            # poni saja di atas, sisi rambut di samping wajah
            img2=Image.new('RGBA',img.size,(0,0,0,0)); p2=P(img2,SS)
            p2.ell([cx-196,hy-196,cx+196,hy+196],fill=(0,0,0,255))
            # hapus tengah dengan mask
            alpha=img.split()[3]
            cut=Image.new('L',img.size,0)
            ImageDraw.Draw(cut).ellipse([(cx-188)*SS,(hy-188)*SS,(cx+188)*SS,(hy+188)*SS],fill=255)
            from PIL import ImageChops
            alpha=ImageChops.subtract(alpha,cut)
            img.putalpha(alpha); p=P(img,SS)
            for i in range(-3,4):
                p.ell([cx+i*56-52,hy-238,cx+i*56+52,hy-104],fill=gray)
            p.ell([cx-190,hy-252,cx+60,hy-168],fill=(255,255,255,190))
            for i in range(30):
                x=cx+rng.uniform(-215,215); y=hy+rng.uniform(-230,-120)
                p.line([(x,y),(x+rng.uniform(-12,12),y+rng.uniform(70,150))],
                       rng.choice([C('#a8a8a8',165),C('#ffffff',150)]),9)
            # kuncir samping + pita (tint rambut, pita abu terang)
            thick(p,[(cx+196,hy-150),(cx+268,hy+40),(cx+238,hy+250)],gray,92)
            thick(p,[(cx+196,hy-150),(cx+240,hy+30)],C('#ffffff',200),40)
            p.poly([(cx+196,hy-176),(cx+292,hy-236),(cx+286,hy-140)],fill=C('#e8e8e8'))
            p.poly([(cx+196,hy-176),(cx+268,hy-104),(cx+196,hy-104)],fill=C('#c9c9c9'))
            p.circ(cx+196,hy-176,24,C('#ffffff'))
        else:
            spikes=[(-190,-120,-128,-292),(-128,-190,-62,-306),(-56,-220,6,-312),
                    (22,-220,86,-304),(96,-196,168,-296),(160,-140,222,-238)]
            for x0,y0,x1,y1 in spikes:
                p.poly([(cx+x0-52,hy+y0+70),(cx+x1,hy+y1),(cx+x0+66,hy+y0+62)],fill=gray)
                p.poly([(cx+x0-18,hy+y0+52),(cx+x1,hy+y1+34),(cx+x0+30,hy+y0+48)],
                       fill=(255,255,255,205))
            p.ell([cx-222,hy-262,cx+222,hy-64],fill=gray)
            p.ell([cx-176,hy-262,cx+40,hy-176],fill=(255,255,255,105))
            for i in range(15):
                x=cx+rng.uniform(-190,190); y=hy+rng.uniform(-240,-140)
                p.line([(x,y),(x+rng.uniform(-14,14),y-rng.uniform(20,52))],
                       C('#c9c9c9',150),9)
            # helai samping
            thick(p,[(cx-196,hy-120),(cx-216,hy+60)],gray,54)
            thick(p,[(cx+196,hy-120),(cx+216,hy+60)],gray,54)
    elif layer=='headband':
        # ekor ikat berkibar
        p.poly([(cx-196,hy-96),(cx-330,hy+30),(cx-292,hy+86),(cx-188,hy-30)],fill=C('#d8d8d8'))
        p.poly([(cx-190,hy-64),(cx-300,hy+66),(cx-262,hy+104),(cx-182,hy+4)],fill=C('#bdbdbd'))
        p.rrect([cx-224,hy-158,cx+224,hy-62],34,fill=gray)
        p.rrect([cx-224,hy-158,cx+224,hy-118],30,fill=(255,255,255,215))
        for i in range(12):
            x=cx-200+i*36
            p.line([(x,hy-148),(x+14,hy-74)],C('#c2c2c2',170),6)
        pass  # plat logam di lapisan 'plate' agar tidak ikut tint kain
    elif layer=='plate':
        p.rrect([cx-92,hy-150,cx+92,hy-70],20,fill=C('#cfd8dc'))
        p.rrect([cx-92,hy-150,cx+92,hy-122],18,fill=(255,255,255,225))
        p.rrect([cx-92,hy-150,cx+92,hy-70],20,outline=C('#78909c'),width=7)
        glyph(p,cx,hy-110,30,element,C('#455a64'))
        for dx in (-68,68):
            p.circ(cx+dx,hy-110,11,C('#90a4ae')); p.circ(cx+dx-3,hy-114,4,(255,255,255,230))
    elif layer in ('gloves','shoes','amulet'):
        if layer=='gloves':
            hands=[(cx-244,766),(cx+248,766)] if pose==0 else \
                  [(cx-242,758),(cx+362,386)] if pose==1 else [(cx-298,532),(cx+256,766)]
            for hx,hy2 in hands:
                p.circ(hx,hy2,58,gray)
                p.ell([hx-52,hy2-58,hx+20,hy2+6],fill=(255,255,255,190))
                for i in range(4):
                    p.circ(hx-36+i*24,hy2-48,17,C('#d4d4d4'))
                    p.circ(hx-40+i*24,hy2-54,7,(255,255,255,220))
                glyph(p,hx,hy2+8,24,element,C('#9e9e9e'))
                p.arc([hx-58,hy2-58,hx+58,hy2+58],20,160,C('#a8a8a8'),10)
        elif layer=='shoes':
            step=64 if pose==1 else 0
            for foot in [(cx-118,902),(cx+128+step,902)]:
                p.ell([foot[0]-78,foot[1]-16,foot[0]+86,foot[1]+42],fill=gray)
                p.ell([foot[0]-60,foot[1]-16,foot[0]+30,foot[1]+14],fill=(255,255,255,190))
                p.line([(foot[0]-78,foot[1]+34),(foot[0]+86,foot[1]+34)],C('#7a7a7a'),13)
                for i in range(3):
                    p.line([(foot[0]-42+i*34,foot[1]-8),(foot[0]-16+i*34,foot[1]+18)],C('#ffffff'),9)
                p.poly([(foot[0]+52,foot[1]-22),(foot[0]+104,foot[1]-52),(foot[0]+88,foot[1]+8)],fill=C('#e2e2e2'))
        else:
            p.line([(cx-86,hy+196),(cx,hy+322)],C('#8a8a8a'),11)
            p.line([(cx+86,hy+196),(cx,hy+322)],C('#8a8a8a'),11)
            glow(img,cx,hy+356,86,(255,220,120,80),SS)
            p.circ(cx,hy+356,40,gray)
            p.ell([cx-38,hy+318,cx+6,hy+376],fill=(255,255,255,210))
            glyph(p,cx,hy+356,25,element,C('#8f8f8f'))
            p.circ(cx,hy+356,40,outline=C('#a8a8a8'),width=7)
    if pose==3:
        img=img.rotate(72, resample=Image.BICUBIC, center=(512*SS,900*SS))
    grain(img,rng,alpha=7,scale=3)
    return save(finish(img,S,S),name,quality=90)

# ================= SENJATA =================
WEAPON_PRI=['#cfd8dc','#d7b98a','#81d4fa','#ffd54f','#aed581','#4fc3f7','#8d5a2b','#6d4c41',
 '#eceff1','#b0bec5','#78909c','#66bb6a','#9ccc65','#bcaaa4','#43a047','#8e6bc8',
 '#2e7d32','#1565c0','#263238','#fff8e1','#ffd54f','#eceff1','#6d4c41','#ad1457',
 '#66bb6a','#29b6f6','#ffb74d','#7e57c2']
WEAPON_SEC=['#5d4037','#2e7d32','#01579b','#6a1b9a','#558b2f','#01579b','#ffb74d','#43a047',
 '#6a1b9a','#37474f','#263238','#ffd54f','#33691e','#5d4037','#ffd54f','#ffd54f',
 '#ffd54f','#cfd8dc','#ce93d8','#ffc107','#263238','#7e57c2','#ffd54f','#29b6f6',
 '#ffffff','#ffecb3','#c62828','#ffd54f']
def blade(p,rng,x,y,length,wid,col,curve=0):
    pts=[(x,y-wid/2),(x+length*0.72,y-wid/2+curve),(x+length,y+curve),(x+length*0.72,y+wid/2+curve),(x,y+wid/2)]
    p.poly(pts,fill=col)
    p.poly([(x,y),(x+length*0.72,y+curve),(x+length,y+curve),(x+length*0.72,y+wid/2+curve),(x,y+wid/2)],
           fill=shade(col,-0.22)[:3]+(190,))
    p.line([(x+8,y-wid*0.22),(x+length*0.8,y-wid*0.22+curve)],(255,255,255,215),7)
    for i in range(12):
        bx=x+rng.uniform(10,length*0.85)
        p.line([(bx,y-wid*0.3+curve*bx/length),(bx+26,y+wid*0.24+curve*bx/length)],
               shade(col,rng.uniform(-0.3,0.3))[:3]+(110,),4)
def grip(p,x,y,length,col):
    p.rrect([x-length,y-24,x,y+24],16,fill=col)
    for i in range(6):
        p.line([(x-length+14+i*length/6,y-22),(x-length+34+i*length/6,y+22)],shade(col,-0.35),8)
        p.line([(x-length+34+i*length/6,y-22),(x-length+14+i*length/6,y+22)],shade(col,0.25)[:3]+(170,),6)
    p.circ(x-length-8,y,22,C('#ffd54f')); p.circ(x-length-8,y,11,C('#fff3c4'))
def weapon(variant):
    name=f"weapon_{variant}.webp"
    rng=rng_for(name); S=640; SS=2
    img,p=canvas(S,S,SS)
    pri=C(WEAPON_PRI[variant%28]); sec=C(WEAPON_SEC[variant%28])
    soft_shadow(img,320,560,240,28,90,SS)
    kind=variant%16
    # varian eksklusif memakai bentuk dasar berbeda warna/ornamen
    if variant>=16: kind=[0,1,8,6,1,7,13,14,0,4,11,12,1,8,12,11,14][variant-16]  # +v2.5.0 Lv.60-100
    glow(img,360,300,250,pri[:3]+(42,),SS)
    if kind==0:  # kunai
        grip(p,250,360,150,C('#5d4037'))
        p.arc([52,330,132,410],0,360,C('#78909c'),15)
        blade(p,rng,262,360,320,86,pri)
        glyph(p,330,360,26,variant%5,sec)
    elif kind==1:  # katana/pedang
        grip(p,196,380,150,sec)
        p.ell([190,338,230,422],fill=C('#ffd54f'))
        blade(p,rng,220,380,404,56,pri,curve=-30)
        for i in range(5): glyph(p,300+i*62,368-i*6,15,(variant+i)%5,sec[:3]+(200,))
    elif kind==4:  # shuriken
        for k in range(4):
            a=k*math.pi/2+0.4
            tip=(320+math.cos(a)*252,320+math.sin(a)*252)
            l=(320+math.cos(a+0.5)*86,320+math.sin(a+0.5)*86)
            r=(320+math.cos(a-0.5)*86,320+math.sin(a-0.5)*86)
            p.poly([l,tip,r],fill=pri)
            p.poly([(320,320),tip,r],fill=shade(pri,-0.24)[:3]+(190,))
        p.circ(320,320,74,sec); p.circ(320,320,40,C('#fff3d6'))
        glyph(p,320,320,30,variant%5,pri)
    elif kind==6:  # tongkat lentera/naga
        thick(p,[(190,540),(330,320),(430,130)],C('#7a4a21'),42)
        for i in range(7):
            x=210+i*34; y=500-i*56
            p.line([(x-24,y),(x+24,y-14)],C('#5d3517'),9)
        if variant in (15,19):
            p.ell([382,52,540,196],fill=pri)
            p.poly([(500,84),(586,52),(548,128)],fill=pri)
            p.circ(462,112,17,(255,255,255,255)); p.circ(466,114,9,C('#263238'))
            for i in range(5):
                p.poly([(404+i*24,66),(424+i*24,14),(448+i*24,70)],fill=sec)
            p.arc([430,140,530,206],10,160,C('#ffffff',220),9)
        else:
            lantern(p,452,150,1.55,sec)
        glyph(p,300,360,30,variant%5,pri)
    elif kind==7:  # busur
        p.arc([150,40,560,600],-72,72,C('#6d4c41'),34)
        p.arc([150,40,560,600],-72,72,pri,15)
        p.line([(382,86),(382,554)],C('#eceff1',235),6)
        p.line([(382,320),(586,320)],C('#8d5a2b'),13)
        p.poly([(586,320),(528,296),(540,320),(528,344)],fill=pri)
        p.poly([(382,320),(326,282),(340,320),(326,358)],fill=sec)
        for yy in (120,320,520): foliage(p,rng,430 if yy==320 else 386,yy,44,[sec,shade(sec,0.3)],n=26)
    elif kind==8:  # sabit
        grip(p,230,470,150,sec)
        p.arc([170,60,610,500],-96,66,pri,64)
        p.arc([196,86,584,474],-96,66,(255,255,255,190),15)
        p.arc([170,60,610,500],-96,66,shade(pri,-0.3)[:3]+(160,),10)
        glyph(p,300,190,34,variant%5,sec)
    elif kind==9:  # cakar
        p.rrect([150,250,330,410],36,fill=sec)
        for i in range(3):
            blade(p,rng,320,282+i*52,272,40,pri,curve=(i-1)*22)
        for i in range(4): p.circ(196+i*36,330,15,C('#ffd54f'))
    elif kind==10:  # rantai jangkar
        pts=[(150+ i*38,470-math.sin(i/9*math.pi)*230) for i in range(10)]
        for x,y in pts:
            p.arc([x-27,y-27,x+27,y+27],0,360,C('#78909c'),13)
        p.line([(500,250),(500,470)],pri,34)
        p.arc([400,330,600,530],0,180,pri,36)
        p.poly([(400,430),(348,486),(424,500)],fill=pri)
        p.poly([(600,430),(652,486),(576,500)],fill=pri)
        p.circ(500,224,34,sec)
    elif kind==11:  # kipas
        for i in range(9):
            a=math.radians(-76+i*19)
            tip=(320+math.cos(a)*286,470+math.sin(a)*286)
            l=(320+math.cos(a-0.16)*80,470+math.sin(a-0.16)*80)
            r=(320+math.cos(a+0.16)*80,470+math.sin(a+0.16)*80)
            p.poly([l,tip,r],fill=shade(pri,(-0.16 if i%2 else 0.10)))
            p.line([(320,470),tip],C('#6d4c41'),9)
        for rr in (150,220,282):
            p.arc([320-rr,470-rr,320+rr,470+rr],184,356,sec[:3]+(210,),8)
        glyph(p,320,300,52,variant%5,sec)
        grip(p,320,540,10,sec)
    elif kind==12:  # tombak
        thick(p,[(120,540),(430,230)],C('#7a9c4a'),36)
        for i in range(6):
            x=160+i*48; y=500-i*48
            p.line([(x-20,y+20),(x+20,y-20)],C('#558b2f'),10)
        p.poly([(430,230),(560,96),(586,70),(520,226),(470,282)],fill=pri)
        p.line([(452,214),(552,104)],(255,255,255,220),9)
        foliage(p,rng,438,238,52,[sec,shade(sec,0.3)],n=30)
    elif kind==13:  # kapak
        thick(p,[(220,560),(360,220)],C('#8d5a2b'),44)
        p.poly([(330,120),(560,70),(596,250),(470,360),(352,300)],fill=pri)
        p.poly([(470,360),(596,250),(560,70),(520,220)],fill=shade(pri,-0.24)[:3]+(190,))
        p.arc([430,90,620,380],-60,80,(255,255,255,210),13)
        glyph(p,452,226,40,variant%5,sec)
    elif kind==14:  # pedang kembar
        grip(p,210,250,140,sec); blade(p,rng,224,250,360,52,pri,curve=-22)
        grip(p,210,430,140,pri); blade(p,rng,224,430,360,52,sec,curve=22)
        foliage(p,rng,300,340,58,[C('#66bb6a'),C('#a5d6a7')],n=34)
    else:  # belati
        grip(p,240,350,140,sec)
        blade(p,rng,254,350,300,72,pri,curve=-18)
        p.ell([228,306,276,394],fill=C('#ffd54f'))
        glyph(p,330,342,26,variant%5,sec)
    # kilau + permata varian
    for i in range(16):
        x=rng.uniform(90,560); y=rng.uniform(70,540)
        glyph(p,x,y,rng.uniform(8,18),2,C('#fff3c4',rng.randrange(90,200)))
    grain(img,rng,alpha=7,scale=3)
    return save(finish(img,S,S),name,quality=90)

# ================= HEWAN & MUSUH =================
def pet(pid):
    name=f"pet_{pid}.webp"; rng=rng_for(name); S=1024; SS=2
    img,p=canvas(S,S,SS)
    cols=[C('#ff8a65'),C('#4fc3f7'),C('#81c784'),C('#ff7043'),C('#a1887f'),C('#ba68c8')]
    col=cols[pid]; light=shade(col,0.42); dark=shade(col,-0.32)
    soft_shadow(img,512,910,300,40,105,SS)
    glow(img,512,520,360,col[:3]+(38,),SS)
    if pid==4:  # kura gunung
        for side in (-1,1):
            p.ell([512+side*250-92,760,512+side*250+92,880],fill=dark)
            for i in range(3): p.poly([(512+side*250-60+i*52,866),(512+side*250-34+i*52,910),(512+side*250-8+i*52,866)],fill=C('#fff3d6'))
        p.ell([176,330,848,880],fill=C('#6d7a4a'))
        p.ell([226,382,798,826],fill=C('#8a9a5a'))
        for ring in range(4):
            p.ell([512-(300-ring*62),606-(238-ring*48),512+(300-ring*62),606+(238-ring*48)],
                  outline=C('#55663a',200),width=13)
        for i in range(10):
            a=i*math.tau/10
            p.line([(512+math.cos(a)*70,606+math.sin(a)*52),(512+math.cos(a)*292,606+math.sin(a)*226)],
                   C('#55663a',190),11)
        for i in range(50):
            x=rng.uniform(270,760); y=rng.uniform(430,790)
            p.circ(x,y,rng.uniform(5,15),shade(C('#8a9a5a'),rng.uniform(-0.3,0.35))[:3]+(150,))
        foliage(p,rng,430,392,120,[C('#66bb6a'),C('#43a047'),C('#f48fb1')],n=60)
        p.circ(856,560,104,col); p.ell([806,596,920,668],fill=light)
        p.circ(884,536,17,C('#263238')); p.circ(890,528,6,(255,255,255,255))
        p.arc([850,584,922,646],10,130,C('#5d4037'),10)
        p.ell([820,584,878,624],fill=C('#ff9d8a',140))
    elif pid==1:  # burung sungai
        thick(p,[(430,760),(360,920)],C('#fb8c00'),26); thick(p,[(570,760),(650,920)],C('#fb8c00'),26)
        for fx in (360,650):
            for dx in (-46,0,46): p.line([(fx,916),(fx+dx,952)],C('#fb8c00'),15)
        p.ell([282,330,742,820],fill=col)
        p.ell([360,470,664,790],fill=C('#e1f5fe'))
        for i in range(8):
            p.arc([386,510+i*34,638,610+i*34],15,165,C('#b3e5fc',190),9)
        for side in (-1,1):
            cx=512+side*238
            p.poly([(cx,420),(cx+side*190,560),(cx+side*120,790),(cx-side*30,700)],fill=dark)
            for i in range(6):
                p.line([(cx+side*20,470+i*48),(cx+side*(150-i*12),560+i*36)],shade(col,0.28)[:3]+(190,),13)
        p.circ(512,330,196,col)
        p.ell([392,300,632,500],fill=C('#e1f5fe'))
        for i in range(5):
            p.poly([(462+i*26,168),(486+i*30,54),(526+i*24,166)],fill=shade(col,0.18))
        p.poly([(462,402),(562,402),(512,506)],fill=C('#fb8c00'))
        p.line([(512,402),(512,492)],C('#e65100'),8)
        for side in (-1,1):
            ex=512+side*92
            p.circ(ex,330,42,(255,255,255,255)); p.circ(ex,336,27,C('#263238'))
            p.circ(ex-9,322,10,(255,255,255,255))
            p.ell([ex-52,392,ex+52,438],fill=C('#ff9d8a',135))
        for i in range(4):
            p.poly([(452+i*42,790),(512+i*20,940),(548+i*30,790)],fill=dark)
    elif pid==2:  # katak daun
        for side in (-1,1):
            p.ell([512+side*286-150,700,512+side*286+150,900],fill=dark)
            for i in range(4):
                tx=512+side*286-110+i*72
                p.circ(tx,896,30,col)
            p.circ(512+side*150,300,92,col)
            p.circ(512+side*150,292,62,(255,255,255,255))
            p.circ(512+side*150,300,38,C('#263238')); p.circ(512+side*136,282,13,(255,255,255,255))
        p.ell([216,330,808,880],fill=col)
        p.ell([330,540,694,856],fill=C('#e8f5d8'))
        for i in range(46):
            x=rng.uniform(270,760); y=rng.uniform(390,760)
            p.circ(x,y,rng.uniform(9,30),shade(col,rng.uniform(-0.28,0.3))[:3]+(150,))
        p.arc([352,470,672,640],12,168,C('#33691e'),15)
        p.ell([300,540,410,606],fill=C('#ff9d8a',140)); p.ell([614,540,724,606],fill=C('#ff9d8a',140))
        foliage(p,rng,512,330,120,[C('#66bb6a'),C('#a5d6a7'),C('#f48fb1')],n=54)
        for side in (-1,1):
            thick(p,[(512+side*220,650),(512+side*330,800)],col,74)
            for i in range(4): p.circ(512+side*330-54+i*36,824,24,col)
    else:
        # kucing / rubah / naga: badan berkaki empat chibi
        tail_col=dark
        if pid==3:
            p.poly([(760,700),(980,520),(946,830),(790,860)],fill=col)
            p.poly([(900,586),(980,520),(946,700)],fill=C('#fff3d6'))
        elif pid==5:
            thick(p,[(740,760),(900,830),(962,700)],col,72)
            p.poly([(962,700),(1010,610),(930,640),(986,560),(900,650)],fill=C('#ffd54f'))
            for side in (-1,1):
                cx=512+side*230
                p.poly([(cx,430),(cx+side*300,250),(cx+side*250,520),(cx+side*330,470),(cx+side*120,650)],
                       fill=C('#ce93d8',225))
                for i in range(4):
                    p.line([(cx,470),(cx+side*(260-i*36),300+i*72)],C('#8e6bc8',190),11)
        else:
            thick(p,[(750,720),(920,620),(946,430)],col,64)
            for i in range(5):
                p.line([(820+i*24,650-i*46),(884+i*18,620-i*46)],dark,17)
        for side in (-1,1):
            thick(p,[(512+side*170,720),(512+side*196,896)],col,96)
            p.ell([512+side*196-72,866,512+side*196+78,926],fill=dark)
            for i in range(3):
                p.poly([(512+side*196-48+i*44,912),(512+side*196-26+i*44,948),(512+side*196-4+i*44,912)],fill=C('#fff3d6'))
        p.ell([252,470,772,850],fill=col)
        p.ell([350,610,674,836],fill=light[:3]+(205,))
        for i in range(38):
            x=rng.uniform(300,730); y=rng.uniform(520,800)
            p.circ(x,y,rng.uniform(5,17),shade(col,rng.uniform(-0.28,0.32))[:3]+(140,))
        if pid==5:
            for i in range(7):
                p.arc([356,600+i*32,668,690+i*32],15,165,C('#ce93d8',200),10)
            for i in range(6):
                p.poly([(330+i*66,500),(364+i*66,402),(398+i*66,500)],fill=C('#ffd54f'))
        # kepala
        p.circ(512,390,238,col)
        p.ell([356,430,668,626],fill=light)
        if pid==0:
            for side in (-1,1):
                p.poly([(512+side*196,286),(512+side*238,74),(512+side*76,196)],fill=col)
                p.poly([(512+side*176,252),(512+side*202,128),(512+side*104,196)],fill=C('#ffb7c9'))
            for i in range(7):
                x=392+i*40
                p.line([(x,196),(x+8,282)],dark,17)
            p.circ(512,574,20,C('#ffd54f')); p.arc([486,548,538,600],0,360,C('#c89b5a'),8)
            p.rrect([404,520,620,562],18,fill=C('#c62828'))
        elif pid==3:
            for side in (-1,1):
                p.poly([(512+side*210,300),(512+side*272,44),(512+side*66,190)],fill=col)
                p.poly([(512+side*190,252),(512+side*226,110),(512+side*104,192)],fill=C('#3e2723'))
            p.poly([(420,500),(604,500),(512,650)],fill=C('#fff3d6'))
        else:
            for side in (-1,1):
                p.poly([(512+side*150,206),(512+side*232,42),(512+side*262,220)],fill=C('#ffd54f'))
                p.ell([512+side*226-54,300,512+side*226+54,430],fill=C('#ce93d8'))
            p.ell([410,486,614,606],fill=light)
            for i in range(5):
                p.poly([(446+i*34,574),(462+i*34,622),(478+i*34,574)],fill=(255,255,255,255))
            p.circ(478,516,13,dark); p.circ(546,516,13,dark)
        for side in (-1,1):
            ex=512+side*104
            p.ell([ex-46,344,ex+46,452],fill=(255,255,255,255))
            p.ell([ex-32,356,ex+32,442],fill=C('#2e7d32') if pid!=5 else C('#6a1b9a'))
            p.ell([ex-14,368,ex+14,432],fill=C('#160c04'))
            p.circ(ex-13,380,12,(255,255,255,255)); p.circ(ex+15,424,8,C('#b3e5fc'))
            p.arc([ex-48,340,ex+48,456],180,360,C('#263238'),13)
            p.ell([ex-72,470,ex+40,522],fill=C('#ff9d8a',135))
        if pid!=5:
            p.poly([(488,500),(536,500),(512,534)],fill=C('#8d5524'))
            p.arc([452,500,512,574],8,150,C('#5d4037'),11)
            p.arc([512,500,572,574],30,172,C('#5d4037'),11)
            if pid==0:
                for side in (-1,1):
                    for i in range(3):
                        p.line([(512+side*92,506+i*24),(512+side*238,486+i*34)],(255,255,255,210),7)
    grain(img,rng,alpha=7,scale=3)
    return save(finish(img,S,S),name,quality=90)

def enemy(area,boss):
    name=f"enemy_{area}_{'boss' if boss else 'mob'}.webp"
    rng=rng_for(name); S=1024; SS=2
    img,p=canvas(S,S,SS)
    cols=[C('#a1887f'),C('#7cb342'),C('#4fc3f7'),C('#7986cb'),C('#ffb74d'),C('#90a4ae'),C('#ff8a65'),C('#9575cd')]
    col=cols[area]; light=shade(col,0.42); dark=shade(col,-0.34)
    soft_shadow(img,512,918,320,42,115,SS)
    glow(img,512,540,390,col[:3]+(52 if boss else 34,),SS)
    if boss:
        p.circ(512,540,392,col[:3]+(26,))
        p.arc([120,148,904,932],0,360,col[:3]+(190,),13)
        for k in range(10):
            a=k*math.tau/10
            glyph(p,512+math.cos(a)*392,540+math.sin(a)*392,30,k%5,col[:3]+(215,))
    # kaki/cakar
    for side in (-1,1):
        thick(p,[(512+side*170,730),(512+side*220,896)],dark,110)
        p.ell([512+side*220-92,862,512+side*220+96,930],fill=dark)
        for i in range(3):
            p.poly([(512+side*220-64+i*56,914),(512+side*220-36+i*56,962),(512+side*220-8+i*56,914)],fill=C('#fff3d6'))
    # ekor/sayap belakang per daerah
    if area==3:
        for side in (-1,1):
            cx=512+side*240
            p.poly([(cx,470),(cx+side*330,250),(cx+side*270,560),(cx+side*340,520),(cx+side*150,720)],fill=C('#39406e',235))
            for i in range(4):
                p.line([(cx,520),(cx+side*(300-i*42),300+i*92)],C('#7986cb',190),12)
    elif area==5:
        for side in (-1,1):
            cx=512+side*230
            p.poly([(cx,450),(cx+side*320,300),(cx+side*230,640),(cx+side*90,620)],fill=C('#eceff1',235))
            for i in range(6):
                p.line([(cx,500),(cx+side*(280-i*30),340+i*52)],C('#b0bec5',200),12)
    elif area==6:
        thick(p,[(760,760),(930,860),(970,680)],col,84)
        p.poly([(970,680),(1016,560),(924,620),(984,500),(888,640)],fill=C('#ffd54f'))
    else:
        thick(p,[(752,740),(922,640),(950,460)],col,72)
        p.circ(952,446,48,light)
    # badan besar bertekstur
    p.ell([232,430,792,880],fill=col)
    p.ell([344,590,680,856],fill=light[:3]+(215,))
    for i in range(90):
        x=rng.uniform(280,750); y=rng.uniform(480,840)
        p.circ(x,y,rng.uniform(5,20),shade(col,rng.uniform(-0.3,0.34))[:3]+(135,))
    for i in range(7):
        p.arc([366,596+i*36,658,700+i*36],15,165,shade(col,-0.18)[:3]+(170,),10)
    # lengan besar
    for side in (-1,1):
        thick(p,[(512+side*238,560),(512+side*356,700),(512+side*330,830)],col,118)
        p.circ(512+side*330,842,66,dark)
        for i in range(3):
            p.poly([(512+side*330-44+i*44,884),(512+side*330-22+i*44,934),(512+side*330+i*44,884)],fill=C('#fff3d6'))
    # kepala
    p.circ(512,372,252,col)
    p.ell([344,420,680,624],fill=light)
    # ciri daerah
    if area==0:
        for i in range(9):
            p.line([(330+i*46,190),(350+i*46,560)],C('#8d6e63',150),8)
        p.circ(512,700,104,(255,255,255,255)); p.circ(512,700,74,C('#c62828')); p.circ(512,700,40,(255,255,255,255)); p.circ(512,700,18,C('#c62828'))
        p.line([(360,250),(664,470)],C('#5d4037',180),10)
    elif area==1:
        for side in (-1,1):
            p.poly([(512+side*220,300),(512+side*292,58),(512+side*72,196)],fill=col)
            p.poly([(512+side*200,252),(512+side*240,122),(512+side*104,196)],fill=C('#33691e'))
        foliage(p,rng,512,170,150,[C('#66bb6a'),C('#43a047'),C('#a5d6a7')],n=70)
    elif area==2:
        p.poly([(512,96),(640,300),(512,250),(384,300)],fill=C('#29b6f6'))
        for side in (-1,1):
            p.circ(512+side*330,760,96,C('#ff7043'))
            p.pie([512+side*330-96,664,512+side*330+96,856],-38,38 if side>0 else 218,fill=C('#e64a19'))
            p.arc([512+side*238-70,250,512+side*238+70,390],0,360,C('#0288d1'),16)
    elif area==3:
        for i in range(5):
            p.poly([(360+i*76,206),(398+i*76,66),(436+i*76,206)],fill=C('#b3e5fc',235))
            p.line([(398+i*76,86),(390+i*76,190)],(255,255,255,210),8)
        for side in (-1,1):
            p.poly([(512+side*214,300),(512+side*300,120),(512+side*92,210)],fill=C('#39406e'))
    elif area==4:
        lantern(p,512,120,1.25,C('#ffb74d'))
        p.circ(512,700,86,C('#ffc107')); p.arc([462,650,562,750],0,360,C('#f9a825'),13)
        glyph(p,512,700,42,2,C('#8d6e00'))
        for side in (-1,1):
            p.poly([(512+side*220,300),(512+side*286,110),(512+side*84,200)],fill=col)
            p.poly([(512+side*198,254),(512+side*232,158),(512+side*106,202)],fill=C('#ffccbc'))
    elif area==5:
        for side in (-1,1):
            p.arc([512+side*238-116,128,512+side*238+116,360],90,330,C('#eceff1'),34)
            p.arc([512+side*238-116,128,512+side*238+116,360],90,330,C('#b0bec5',170),12)
        p.ell([392,150,632,286],fill=C('#f4f8ff'))
    elif area==6:
        for i in range(8):
            x=330+i*52
            p.ell([x,600+(i%2)*70,x+92,676+(i%2)*70],fill=(255,255,255,165) if i%2 else C('#ffab91',190))
        for side in (-1,1):
            p.line([(512+side*120,520),(512+side*320,470)],(255,255,255,225),13)
            p.line([(512+side*120,556),(512+side*310,596)],(255,255,255,225),13)
        foliage(p,rng,512,176,128,[C('#f48fb1'),C('#ffb7d5'),C('#66bb6a')],n=58)
    else:
        p.ell([332,206,692,596],fill=C('#fff3d6'))
        p.ell([332,206,692,596],outline=C('#c89b5a'),width=14)
        for side in (-1,1):
            p.poly([(512+side*180,220),(512+side*300,60),(512+side*282,300)],fill=C('#ffd54f'))
        glyph(p,512,252,54,4,C('#6a1b9a'))
    # mata garang + mulut bergigi (topeng daerah 7 tetap)
    for side in (-1,1):
        ex=512+side*104
        p.line([(ex-58,300),(ex+52,330)],C('#263238'),20)
        p.ell([ex-48,336,ex+48,448],fill=(255,255,255,255))
        p.ell([ex-32,350,ex+32,436],fill=C('#c62828') if boss else C('#37474f'))
        p.ell([ex-13,364,ex+13,424],fill=C('#160c04'))
        p.circ(ex-14,374,12,(255,255,255,255))
        p.ell([ex-76,464,ex+44,518],fill=C('#ff9d8a',120))
    p.pie([412,486,612,622],6,174,fill=C('#5d2a1a'))
    for i in range(6):
        x=438+i*30
        p.poly([(x,520),(x+15,574),(x+30,520)],fill=(255,255,255,255))
    p.ell([462,566,562,612],fill=C('#e57373'))
    if boss:
        # mahkota, zirah, jubah, sabuk permata
        for side in (-1,1):
            p.poly([(512+side*250,500),(512+side*392,880),(512+side*210,900),(512+side*170,560)],fill=dark[:3]+(225,))
        p.poly([(356,238),(356,96),(448,190),(512,62),(576,190),(668,96),(668,238)],fill=C('#ffd54f'))
        p.rrect([356,222,668,268],14,fill=C('#f9a825'))
        for i,col2 in enumerate([C('#e65100'),C('#1565c0'),C('#f9a825'),C('#6d4c41'),C('#2e7d32')]):
            p.circ(404+i*54,244,19,col2)
        for i in range(3):
            p.ell([360,596+i*76,664,700+i*76],fill=dark[:3]+(150,))
        p.rrect([336,792,688,852],20,fill=C('#4e342e'))
        glyph(p,512,822,38,area%5,C('#ffd54f'))
        glyph(p,512,690,66,area%5,col)
    grain(img,rng,alpha=8,scale=3)
    return save(finish(img,S,S),name,quality=90)

# ================= IKON =================
ITEM_IDS={-1:[0,1,2,3,95,96],
 0:[10,11,12,13]+list(range(34,46))+[70,71,72,73,82,83,84,85,97,98,99,100,105,106,107,108,109],
 1:[14,15,16,17]+list(range(46,54))+[74,75,76,77,86,87,88,101,102,103,104,110,111,112,113,114],
 2:[18,19,20,21,54,55,56,57,89,93,115,116,117,118,119],
 3:[22,23,24,25,58,59,60,61,90,94,120,121,122,123,124],
 4:[26,27,28,29,62,63,64,65,91,125,126,127,128,129],
 5:[30,31,32,33,66,67,68,69,78,79,80,81,92,130,131,132,133,134],
 6:list(range(135,147))}
SLOT_PRI={0:WEAPON_PRI,
 1:['#90a4ae','#2e7d32','#ad1457','#6a1b9a','#f48fb1','#1565c0','#ef6c00','#7e7aa8','#558b2f','#263238','#f9a825','#37474f','#43a047','#0d47a1','#212121','#fff3d6','#78909c','#00695c','#4a148c','#8d5a2b','#0277bd','#5e35b1','#283593'],
 2:['#bcaaa4','#1565c0','#c62828','#ffd54f','#f48fb1','#29b6f6','#fb8c00','#66bb6a','#8e6bc8','#ffc107'],
 3:['#d7ccc8','#8d5a2b','#78909c','#f9a825','#e65100','#b3e5fc','#546e7a','#6a1b9a','#795548','#ffd54f'],
 4:['#a1887f','#42a5f5','#37474f','#66bb6a','#f48fb1','#1e88e5','#fb8c00','#00acc1','#5e35b1'],
 5:['#66bb6a','#29b6f6','#8d6e63','#ab47bc','#f48fb1','#ffb74d','#4fc3f7','#8e6bc8','#43a047','#cfd8dc','#263238','#ffd54f','#00838f'],
 6:['#43a047','#8d6e63','#ffb74d','#78909c','#5e35b1','#ef6c00','#29b6f6','#ab47bc','#26a69a','#a1887f','#ffd54f','#7b1fa2'],
 -1:['#e53935','#b71c1c','#1e88e5','#ffa726','#ad1457','#4527a0']}
SLOT_SEC={0:WEAPON_SEC,
 1:['#eceff1','#a5d6a7','#ffd54f','#ffd54f','#ffffff','#b3e5fc','#ffecb3','#d1c4e9','#dce775','#e65100','#263238','#ffd54f','#ffd54f','#cfd8dc','#ce93d8','#ffc107','#eceff1','#80cbc4','#ffd54f','#d7ccc8','#b3e5fc','#d1c4e9','#ffd54f'],
 2:['#8d6e63','#bbdefb','#ffcdd2','#8d6e00','#ffffff','#ffffff','#ffecb3','#ffd54f','#ffd54f','#6a1b9a'],
 3:['#8d6e63','#5d4037','#37474f','#263238','#ffd54f','#ffffff','#cfd8dc','#ffd54f','#bcaaa4','#263238'],
 4:['#6d4c41','#ffffff','#263238','#ffffff','#ffffff','#b3e5fc','#ffecb3','#b2ebf2','#ffd54f'],
 5:['#c8e6c9','#b3e5fc','#d7ccc8','#f3e5f5','#ffffff','#ffecb3','#e1f5fe','#ffd54f','#ffecb3','#1565c0','#ce93d8','#6a1b9a','#b2ebf2'],
 6:['#c8e6c9','#d7ccc8','#fff3e0','#eceff1','#d1c4e9','#ffe0b2','#e1f5fe','#f3e5f5','#e0f2f1','#efebe9','#fff8e1','#f3e5f5'],
 -1:['#ffcdd2','#ff8a80','#bbdefb','#ffecb3','#f8bbd0','#d1c4e9']}
def icon_frame(p,rng,pri,sec,rarity):
    S=512
    bg=radial(S,S,mix(pri,C('#fff8e6'),0.55),shade(pri,-0.42),0.5,0.4)
    p.img.alpha_composite(bg.resize((S*p.ss,S*p.ss),Image.BICUBIC))
    for i in range(90):
        x=rng.uniform(30,S-30); y=rng.uniform(30,S-30)
        p.circ(x,y,rng.uniform(2,7),sec[:3]+(rng.randrange(40,130),))
    glow(p.img,256,240,210,sec[:3]+(54,),p.ss)
    frame=[C('#bcaaa4'),C('#cfd8dc'),C('#ffd54f'),C('#ce93d8')][rarity]
    p.rrect([14,14,S-14,S-14],42,outline=C('#4e2a12'),width=18)
    p.rrect([30,30,S-30,S-30],34,outline=frame,width=11)
    p.rrect([48,48,S-48,S-48],26,outline=(255,255,255,130),width=5)
    for cx,cy in [(52,52),(S-52,52),(52,S-52),(S-52,S-52)]:
        p.circ(cx,cy,17,frame); p.circ(cx-5,cy-5,6,(255,255,255,230))
    for i in range(rarity+1):
        glyph(p,256+(i-rarity/2)*44,472,17,2,frame)
def item_icon(item_id):
    slot=next(s for s,ids in ITEM_IDS.items() if item_id in ids)
    variant=ITEM_IDS[slot].index(item_id)
    name=f"icon_item_{item_id}.webp"; rng=rng_for(name); S=512; SS=2
    img,p=canvas(S,S,SS)
    pri=C(SLOT_PRI[slot][variant%len(SLOT_PRI[slot])])
    sec=C(SLOT_SEC[slot][variant%len(SLOT_SEC[slot])])
    rarity=3 if item_id>=105 or item_id>=70 and item_id not in (82,83,84,85,86,87,88,89,90,91,92,93,94) else min(3,variant//4)
    icon_frame(p,rng,pri,sec,rarity)
    soft_shadow(img,256,438,150,24,100,SS)
    if slot==0:
        # pakai sprite senjata yang sama, diperbesar miring
        wpath=os.path.join(OUT,f"weapon_{variant}.webp")
        if os.path.exists(wpath):
            w=Image.open(wpath).convert('RGBA').crop((46,46,594,594))
            w=w.resize((486*SS,486*SS),Image.LANCZOS).rotate(24,resample=Image.BICUBIC)
            img.alpha_composite(w,(13*SS,2*SS)); p=P(img,SS)
    elif slot==1:  # jubah
        p.poly([(150,430),(176,190),(226,128),(286,128),(336,190),(362,430),(300,458),(256,430),(212,458)],fill=pri)
        p.poly([(150,430),(176,190),(226,128),(246,128),(224,458),(212,458)],fill=shade(pri,0.22)[:3]+(180,))
        p.poly([(362,430),(336,190),(286,128),(300,458)],fill=shade(pri,-0.24)[:3]+(180,))
        p.poly([(206,128),(256,252),(306,128),(272,128),(256,196),(240,128)],fill=C('#fff3d6'))
        thick(p,[(188,210),(116,330)],pri,74); thick(p,[(324,210),(396,330)],pri,74)
        p.rrect([176,322,336,366],16,fill=C('#4e342e'))
        p.circ(256,344,27,C('#ffd54f')); glyph(p,256,344,17,variant%5,sec)
        pat=variant%6
        for i in range(5):
            for j in range(3):
                x=196+i*30; y=386+j*26
                if pat==1: p.line([(x-12,y),(x+12,y)],sec,7)
                elif pat==2: p.circ(x,y,8,sec[:3]+(220,))
                elif pat==3: p.arc([x-14,y-10,x+14,y+14],0,180,sec,7)
                elif pat==4: glyph(p,x,y,12,2,sec)
                elif pat==5: glyph(p,x,y,13,0,sec)
        glyph(p,256,282,34,variant%5,sec)
    elif slot==2:  # ikat kepala
        p.poly([(150,300),(92,430),(150,448),(196,340)],fill=shade(pri,-0.18))
        p.poly([(362,300),(420,430),(362,448),(316,340)],fill=shade(pri,-0.28))
        p.rrect([92,196,420,316],44,fill=pri)
        p.rrect([92,196,420,248],40,fill=shade(pri,0.3)[:3]+(200,))
        for i in range(9):
            x=122+i*34; p.line([(x,214),(x+16,300)],shade(pri,-0.2)[:3]+(170,),8)
        p.rrect([186,214,326,300],22,fill=C('#cfd8dc'))
        p.rrect([186,214,326,244],20,fill=(255,255,255,220))
        p.rrect([186,214,326,300],22,outline=C('#78909c'),width=8)
        glyph(p,256,257,36,variant%5,sec if sec!=C('#ffffff') else pri)
        for dx in (-52,52): p.circ(256+dx,257,11,C('#90a4ae'))
        if variant>=7:
            for i in range(5):
                p.poly([(176+i*40,204),(196+i*40,120),(216+i*40,204)],fill=C('#ffd54f'))
    elif slot==3:  # sarung tangan
        for cx,rot in [(196,0),(322,0)]:
            p.rrect([cx-74,196,cx+74,430],52,fill=pri)
            p.ell([cx-66,196,cx+22,320],fill=shade(pri,0.3)[:3]+(180,))
            for i in range(4):
                p.rrect([cx-66+i*36,132,cx-34+i*36,238],24,fill=pri)
                p.circ(cx-50+i*36,160,13,shade(pri,0.35))
            p.rrect([cx-74,382,cx+74,436],20,fill=sec)
            glyph(p,cx,310,40,variant%5,sec)
            for i in range(6):
                p.line([(cx-60+i*24,396),(cx-48+i*24,424)],shade(sec,-0.3),7)
    elif slot==4:  # sepatu sepasang
        for cx in (178,338):
            p.poly([(cx-86,404),(cx-70,250),(cx+16,214),(cx+54,320),(cx+104,378),(cx+104,420),(cx-86,420)],fill=pri)
            p.ell([cx-70,250,cx+30,356],fill=shade(pri,0.28)[:3]+(170,))
            p.line([(cx-86,420),(cx+104,420)],C('#4e342e'),20)
            for i in range(4):
                p.line([(cx-44+i*30,286+i*8),(cx-16+i*30,330+i*8)],C('#fff3d6'),11)
            p.poly([(cx+54,320),(cx+138,252),(cx+118,368)],fill=sec[:3]+(225,))
            glyph(p,cx+6,366,24,variant%5,sec)
    elif slot==5:  # jimat liontin
        p.arc([116,36,396,316],18,162,C('#6d4c41'),15)
        for i in range(13):
            a=math.radians(18+i*12)
            p.circ(256+math.cos(a)*140,176+math.sin(a)*140,10,C('#c89b5a'))
        glow(img,256,330,150,pri[:3]+(80,),SS)
        p.circ(256,330,112,pri)
        p.ell([182,252,282,386],fill=shade(pri,0.38)[:3]+(190,))
        p.circ(256,330,112,outline=C('#ffd54f'),width=13)
        p.circ(256,330,88,outline=(255,255,255,150),width=6)
        glyph(p,256,330,58,variant%5,sec)
        for k in range(8):
            a=k*math.tau/8
            p.circ(256+math.cos(a)*112,330+math.sin(a)*112,13,C('#ffd54f'))
    elif slot==6:  # item punggung: sayap/tas/perisai/lentera
        kind=variant%4
        if kind==0:  # sayap berlapis
            for side in (-1,1):
                for i in range(5):
                    y=170+i*52; ln=190-i*22
                    p.poly([(256,y),(256+side*ln,y-46),(256+side*(ln-30),y+34),(256,y+44)],fill=shade(pri,0.12*i-0.2))
                    p.line([(256,y+6),(256+side*(ln-24),y-22)],sec,8)
            p.rrect([226,190,286,420],30,fill=shade(pri,-0.3))
            glyph(p,256,300,44,variant%5,sec)
        elif kind==1:  # tas/guci punggung
            p.rrect([156,170,356,446],52,fill=pri)
            p.rrect([156,170,356,258],48,fill=shade(pri,0.3)[:3]+(210,))
            p.rrect([196,292,316,404],30,fill=sec)
            p.rrect([196,292,316,340],26,fill=shade(sec,-0.2))
            for x in (196,316): thick(p,[(x,196),(x,430)],C('#4e342e'),20)
            p.circ(256,366,34,C('#ffd54f')); glyph(p,256,366,22,variant%5,pri)
            p.rrect([216,116,296,176],24,fill=C('#8d5a2b'))
        elif kind==2:  # lentera/matahari
            glow(img,256,286,190,pri[:3]+(120,),SS)
            for i in range(12):
                a=i*math.tau/12
                p.poly([(256+math.cos(a)*118,286+math.sin(a)*118),
                        (256+math.cos(a+0.16)*196,286+math.sin(a+0.16)*196),
                        (256+math.cos(a+0.32)*118,286+math.sin(a+0.32)*118)],fill=pri)
            p.circ(256,286,118,pri); p.ell([196,206,286,340],fill=shade(pri,0.4)[:3]+(190,))
            p.circ(256,286,118,outline=C('#ffd54f'),width=12)
            glyph(p,256,286,58,variant%5,sec)
            thick(p,[(256,168),(256,96)],C('#4e342e'),16)
        else:  # perisai/roda segel
            p.poly([(256,96),(396,160),(396,320),(256,456),(116,320),(116,160)],fill=pri)
            p.poly([(256,96),(396,160),(396,320),(256,456),(256,96)],fill=shade(pri,-0.24)[:3]+(190,))
            p.poly([(256,140),(356,186),(356,306),(256,408),(156,306),(156,186)],outline=sec,width=14)
            for i in range(5):
                a=-math.pi/2+i*math.tau/5
                glyph(p,256+math.cos(a)*86,276+math.sin(a)*86,30,i,sec)
            p.circ(256,276,52,C('#ffd54f')); glyph(p,256,276,34,variant%5,pri)
    else:  # ramuan
        if variant==3:
            p.rrect([130,220,382,430],30,fill=C('#a06a35'))
            p.rrect([130,220,382,282],26,fill=C('#c62828'))
            for i in range(5):
                p.circ(176+i*40,352,30,rng.choice([C('#fff3d6'),C('#ffb74d'),C('#81c784')]))
            glyph(p,256,252,26,4,C('#ffffff'))
        else:
            p.rrect([226,104,286,168],14,fill=C('#8d5a2b'))
            p.rrect([210,160,302,214],16,fill=C('#6d3b12'))
            p.poly([(210,214),(302,214),(366,330),(340,446),(172,446),(146,330)],fill=C('#dff3ff',190))
            p.poly([(168,330),(344,330),(330,436),(182,436)],fill=pri)
            p.ell([196,286,262,420],fill=(255,255,255,110))
            for i in range(22):
                p.circ(rng.uniform(196,320),rng.uniform(340,428),rng.uniform(4,13),(255,255,255,170))
            p.circ(256,382,42,C('#fff3d6')); glyph(p,256,382,27,0 if variant<2 else 1,pri)
            p.line([(176,330),(336,330)],shade(pri,0.4),10)
    grain(img,rng,alpha=8,scale=3)
    return save(finish(img,S,S),name,quality=90)

def skill_icon(sid):
    name=f"icon_skill_{sid}.webp"; rng=rng_for(name); S=512; SS=2
    img,p=canvas(S,S,SS)
    element=sid//4 if sid<20 else -1
    pri=ELEM_COLS[element] if element>=0 else (C('#b45309') if 46<=sid<=51 else C('#6d28d9') if sid>=52 else C('#7b1fa2') if sid>=38 else C('#5d7a2a'))
    sec=ELEM_LIGHT[element] if element>=0 else C('#ffd54f')
    rarity=3 if sid>=32 and not 46<=sid<=57 else 2 if sid>=46 else min(2,sid//14)
    icon_frame(p,rng,pri,sec,rarity)
    glow(img,256,256,190,pri[:3]+(90,),SS)
    # motif besar per jurus: elemen + bentuk khas id
    kind=sid%4 if sid<20 else sid
    if sid<20:
        glyph(p,256,256,150,element,pri)
        glyph(p,256,256,96,element,sec[:3]+(225,))
        if kind==1:
            p.arc([96,96,416,416],0,360,sec,20); p.arc([140,140,372,372],0,360,(255,255,255,190),11)
        elif kind==2:
            for i in range(7):
                x=116+i*47; y=120+((i*53)%90)
                glyph(p,x,y+170,34,element,sec[:3]+(220,))
                p.line([(x-26,y),(x,y+118)],sec[:3]+(170,),9)
        elif kind==3:
            p.arc([106,126,406,426],200,520,pri,34)
            p.circ(390,210,52,pri); p.circ(404,196,13,(255,255,255,255))
            p.poly([(420,176),(486,146),(452,226)],fill=sec)
            for i in range(5):
                p.poly([(150+i*42,150),(176+i*42,92),(202+i*42,150)],fill=sec[:3]+(220,))
    else:
        motifs={20:0,21:4,22:4,23:4,24:2,25:0,26:4,27:3,28:4,29:4,30:3,31:4,
                32:4,33:4,34:4,35:2,36:4,37:2,38:2,39:1,40:2,41:4,42:4,43:0,44:3,45:1,
                46:3,47:4,48:3,49:4,50:2,51:3,52:4,53:2,54:4,55:1,56:1,57:4}
        glyph(p,256,256,142,motifs.get(sid,4),pri)
        glyph(p,256,256,88,motifs.get(sid,4),sec[:3]+(225,))
        if sid in (22,27,29,30,39,45):  # perisai/cermin
            p.poly([(256,86),(392,140),(392,286),(256,436),(120,286),(120,140)],outline=sec,width=24)
            p.line([(196,150),(300,360)],(255,255,255,170),18)
        elif sid in (23,28):  # pemulihan
            p.rrect([226,150,286,362],22,fill=C('#ffffff',235))
            p.rrect([150,226,362,286],22,fill=C('#ffffff',235))
        elif sid==41:  # rantai waktu: jam
            p.circ(256,256,150,outline=sec,width=24)
            p.line([(256,256),(256,150)],sec,20); p.line([(256,256),(348,300)],sec,20)
            for k in range(12):
                a=k*math.tau/12
                p.circ(256+math.cos(a)*150,256+math.sin(a)*150,13,C('#ffd54f'))
        elif sid==44:  # gembok chakra
            p.arc([166,120,346,330],180,360,sec,30)
            p.rrect([146,246,366,430],34,fill=pri)
            p.circ(256,326,36,C('#fff3d6')); p.rrect([244,326,268,392],12,fill=C('#fff3d6'))
        elif sid in (33,34):  # rantai/klon
            for i in range(6):
                x=120+i*56; y=180+math.sin(i)*70
                p.arc([x-34,y-34,x+34,y+34],0,360,sec,15)
            if sid==34:
                for dx in (-110,0,110):
                    p.circ(256+dx,330,52,pri[:3]+(220,)); p.circ(256+dx,330,30,sec[:3]+(220,))
        elif sid in (21,43):  # racun
            for i in range(9):
                x=140+i*30; y=170+((i*47)%180)
                p.circ(x,y,rng.uniform(16,34),C('#9ccc65',215))
                p.circ(x-8,y-8,7,(255,255,255,190))
        elif sid==42:  # akar penghisap
            for i in range(7):
                x=120+i*46
                p.line([(256,430),(x,300),(x+rng.uniform(-30,30),150)],C('#6d4c41'),17)
                foliage(p,rng,x,150,42,[C('#66bb6a'),C('#a5d6a7')],n=24)
        elif 46<=sid<=51:  # taijutsu: kepalan/kaki/kuda-kuda orisinal
            p.ell([176,206,336,366],fill=C('#ffcc99'))
            for i in range(4):
                p.circ(196+i*40,196,34,C('#ffcc99'))
            for i in range(3):
                p.arc([116+i*20,116+i*20,396-i*20,396-i*20],-40,140,sec,15)
            if sid in (47,50):
                for i in range(5):
                    a=-0.6+i*0.5
                    p.line([(256,256),(256+math.cos(a)*170,256+math.sin(a)*170)],C('#ffd54f',220),13)
            if sid in (48,51):
                p.poly([(116,436),(216,300),(256,436)],fill=C('#78909c'))
                p.poly([(256,436),(316,300),(406,436)],fill=C('#546e7a'))
        elif sid>=52:  # genjutsu: kabut/bulan/cermin orisinal
            for i in range(9):
                x=126+i*33; y=300+math.sin(i*1.7)*52
                p.circ(x,y,52,C('#b39ddb',190))
            p.circ(346,156,58,C('#fff8e1')); p.circ(376,140,48,pri)
            if sid in (55,56):
                p.ell([176,116,336,396],outline=C('#ffd54f'),width=20)
                p.line([(216,170),(300,340)],(255,255,255,200),16)
            if sid==53:
                p.poly([(196,326),(226,166),(286,166),(316,326)],fill=C('#ffd54f'))
                p.rrect([176,316,336,352],14,fill=C('#8d5a2b'))
            if sid==54:
                for k in range(6):
                    a=k*math.tau/6
                    p.ell([256+math.cos(a)*96-42,226+math.sin(a)*96-28,
                           256+math.cos(a)*96+42,226+math.sin(a)*96+28],fill=C('#f48fb1',230))
                p.circ(256,226,38,C('#ffd54f'))
        elif sid in (35,38,40):  # segel/kritikal bintang
            for k in range(5):
                a=-math.pi/2+k*math.tau/5
                glyph(p,256+math.cos(a)*128,256+math.sin(a)*128,44,k,ELEM_COLS[k])
            glyph(p,256,256,58,2,C('#ffd54f'))
    for i in range(18):
        glyph(p,rng.uniform(80,432),rng.uniform(80,432),rng.uniform(9,20),2,C('#fff3c4',rng.randrange(90,200)))
    grain(img,rng,alpha=8,scale=3)
    return save(finish(img,S,S),name,quality=90)

def ui_textures():
    rng=rng_for('ui_parchment.webp'); S=1024; SS=1
    img=radial(S,S,C('#fff6dc'),C('#e8cf9e'),0.5,0.42); p=P(img,SS)
    for i in range(2600):
        x=rng.uniform(0,S); y=rng.uniform(0,S)
        p.line([(x,y),(x+rng.uniform(-42,42),y+rng.uniform(-8,8))],
               rng.choice([C('#d9bd8a',70),C('#fffdf2',80),C('#c9a86a',60)]),2.4)
    for i in range(26):
        x=rng.uniform(0,S); y=rng.uniform(0,S); r=rng.uniform(30,130)
        p.ell([x-r,y-r*0.5,x+r,y+r*0.5],fill=C('#d9b878',26))
    grain(img,rng,alpha=12,scale=3)
    save(img,'ui_parchment.webp',quality=88)
    rng=rng_for('ui_wood.webp')
    img=gradient(S,S,C('#8d5a2b'),C('#6d3b12'),C('#4e2a12'),1); p=P(img,1)
    y=0
    while y<S:
        h=rng.uniform(70,120)
        p.rect([0,y,S,y+h],fill=shade(C('#7a4a21'),rng.uniform(-0.14,0.14))[:3]+(130,))
        for i in range(46):
            gy=y+rng.uniform(4,h-4)
            pts=[(x,gy+math.sin(x/130+i)*5) for x in range(0,S+80,80)]
            p.line(pts,rng.choice([C('#5d3517',130),C('#a06a35',120),C('#c89b5a',80)]),3)
        for i in range(4):
            x=rng.uniform(0,S); p.ell([x-26,y+h/2-13,x+26,y+h/2+13],outline=C('#4e2a12',150),width=5)
        p.line([(0,y+h),(S,y+h)],C('#3e2110',220),7)
        y+=h
    grain(img,rng,alpha=11,scale=3)
    save(img,'ui_wood.webp',quality=88)
    # kilau tombol (overlay transparan)
    img,p=canvas(512,256,2)
    grad=gradient(512,256,(255,255,255,120),(255,255,255,36),(255,255,255,0),2)
    img.alpha_composite(grad)
    p.ell([36,18,476,104],fill=(255,255,255,86))
    save(finish(img,512,256),'ui_gloss.webp',quality=90)

def _job(spec):
    fn, args = spec
    return globals()[fn](*args)

def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('--only',default='')
    ap.add_argument('--jobs',type=int,default=2)
    args=ap.parse_args()
    only=set(args.only.split(',')) if args.only else None
    def want(k): return only is None or k in only
    os.makedirs(OUT,exist_ok=True)
    jobs=[]
    if want('weapon'):
        for v in range(33): jobs.append(('weapon',(v,)))
    if want('newweapon'):
        for v in range(28,33): jobs.append(('weapon',(v,)))
    if want('bg'):
        for theme in ['village','festival','0','1','2','3','4','5','6','7']:
            jobs.append(('background',(theme,)))
    if want('building'):
        for i in range(11): jobs.append(('building',(i,)))
    if want('char'):
        for gender in (0,1):
            for pose in (0,1,2,3):
                for layer in ('body','outfit','hair'):
                    jobs.append(('char_layer',(gender,pose,layer)))
                for e in range(5):
                    jobs.append(('char_layer',(gender,pose,'scarf',e)))
                    jobs.append(('char_layer',(gender,pose,'headband',e)))
                    jobs.append(('char_layer',(gender,pose,'plate',e)))
        for pose in (0,1,2,3):
            for layer in ('gloves','shoes','amulet'):
                jobs.append(('char_layer',(0,pose,layer,4)))
    if want('pet'):
        for i in range(6): jobs.append(('pet',(i,)))
    if want('enemy'):
        for a in range(8):
            jobs.append(('enemy',(a,False))); jobs.append(('enemy',(a,True)))
    if want('icon'):
        for ids in ITEM_IDS.values():
            for i in ids: jobs.append(('item_icon',(i,)))
        for i in range(66): jobs.append(('skill_icon',(i,)))
    if want('newicon'):
        for i in range(135,147): jobs.append(('item_icon',(i,)))
        for i in range(58,66): jobs.append(('skill_icon',(i,)))
    if args.jobs>1 and len(jobs)>1:
        from concurrent.futures import ProcessPoolExecutor
        with ProcessPoolExecutor(max_workers=args.jobs) as ex:
            for i,_ in enumerate(ex.map(_job,jobs,chunksize=1)):
                if i%25==0: print('aset',i,'/',len(jobs),flush=True)
    else:
        for spec in jobs: _job(spec)
    if want('ui'):
        ui_textures()
    # manifest hash semua aset (untuk staging tanpa biner)
    entries={}
    total=0
    for root,_,files in os.walk(OUT):
        for f in sorted(files):
            path=os.path.join(root,f)
            data=open(path,'rb').read()
            rel=os.path.relpath(path,ROOT)
            entries[rel]={'bytes':len(data),'sha256':hashlib.sha256(data).hexdigest()}
            total+=len(data)
    with open(MANIFEST,'w',encoding='utf-8') as fh:
        json.dump({'version':'2.8.0','generator':'tools/generate_assets.py',
                   'count':len(entries),'totalBytes':total,'assets':entries},fh,indent=1,sort_keys=True)
        fh.write('\n')
    print(f"SELESAI {len(entries)} aset, {total/1048576:.1f} MB -> {OUT}")

if __name__=='__main__':
    main()
