from PIL import Image, ImageDraw, ImageFont
import math, os
W,H=1600,1040
img=Image.new("RGB",(W,H),(27,18,11)); d=ImageDraw.Draw(img)
def font(sz,bold=True):
    for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]:
        if os.path.exists(p): return ImageFont.truetype(p,sz)
    return ImageFont.load_default()
def rr(box,fill,outline=None,width=3,r=18):
    d.rounded_rectangle(box,radius=r,fill=fill,outline=outline,width=width)
def txt(s,x,y,sz=26,col=(255,248,225),anchor="la"):
    d.text((x,y),s,font=font(sz),fill=col,anchor=anchor)
def sky(x0,y0,w,h):
    for i in range(12):
        f=i/11; col=(int(42+(255-42)*f),int(26+(138-26)*f),int(74+(80-74)*f))
        d.rectangle([x0,y0+i*h/12,x0+w,y0+(i+1)*h/12+1],fill=col)
    d.rectangle([x0,y0+h*0.62,x0+w,y0+h],fill=(93,122,53))
    for i in range(6):
        cx=x0+70+i*w/5.4; cy=y0+58
        d.ellipse([cx-13,cy-16,cx+13,cy+16],fill=(255,112,67))
        d.ellipse([cx-7,cy-10,cx+7,cy+10],fill=(255,213,79))
def chibi(x,y,s,outfit=(21,101,192),hair=(38,50,56),band=(198,40,40),flip=1):
    d.ellipse([x-44*s,y+62*s,x+44*s,y+82*s],fill=(0,0,0))
    d.line([x-12*s,y+38*s,x-20*s,y+72*s],fill=(38,50,56),width=int(15*s))
    d.line([x+14*s,y+38*s,x+26*s*flip,y+72*s],fill=(38,50,56),width=int(15*s))
    d.polygon([(x-34*s,y+44*s),(x-26*s,y-22*s),(x+26*s,y-22*s),(x+34*s,y+44*s)],fill=outfit)
    d.line([x-28*s,y+18*s,x+28*s,y+18*s],fill=(255,213,79),width=int(8*s))
    d.line([x+24*s*flip,y-12*s,x+54*s*flip,y+13*s],fill=outfit,width=int(15*s))
    d.polygon([(x+58*s*flip,y+8*s),(x+94*s*flip,y-2*s),(x+60*s*flip,y+22*s)],fill=(207,216,220))
    d.ellipse([x-46*s,y-108*s,x+46*s,y-16*s],fill=(255,204,153))
    for i in range(-2,3):
        d.polygon([(x+(i*17-13)*s,y-92*s),(x+i*19*s,y-132*s),(x+(i*17+15)*s,y-90*s)],fill=hair)
    d.pieslice([x-46*s,y-108*s,x+46*s,y-64*s],180,360,fill=hair)
    d.rounded_rectangle([x-47*s,y-88*s,x+47*s,y-66*s],radius=8*s,fill=band)
    d.rectangle([x-15*s,y-86*s,x+15*s,y-68*s],fill=(236,239,241))
    d.ellipse([x-20*s,y-55*s,x-10*s,y-45*s],fill=(38,50,56))
    d.ellipse([x+10*s,y-55*s,x+20*s,y-45*s],fill=(38,50,56))
    d.arc([x-11*s,y-48*s,x+11*s,y-28*s],15,165,fill=(141,85,36),width=max(2,int(4*s)))
def building(x,y,label,roof):
    d.polygon([(x-56,y),(x,y+24),(x,y+66),(x-56,y+42)],fill=(243,226,199))
    d.polygon([(x,y+24),(x+56,y),(x+56,y+42),(x,y+66)],fill=(227,205,163))
    d.polygon([(x-68,y+3),(x,y-42),(x+68,y+3),(x,y+30)],fill=roof)
    d.rectangle([x-14,y+30,x+14,y+66],fill=(93,64,55))
    w=max(92,d.textlength(label,font=font(19))+24)
    rr([x-w/2,y-82,x+w/2,y-48],(78,42,18),(255,213,79))
    txt(label,x,y-65,17 if len(label)>10 else 19,(255,248,225),"mm")

txt("Ninja Desa: Jalan Elemen — pratinjau tata letak v1.0",800,26,38,(255,213,79),"ma")
# Panel desa (kiri atas, besar)
x0,y0,w,h=36,92,752,452
sky(x0,y0,w,h)
labels=[("Misi",(142,36,36)),("Akademi",(21,101,192)),("Toko",(239,108,0)),("Arena",(106,27,154)),("Hewan",(46,125,50)),("Latihan",(0,131,143)),("Markas",(173,20,87)),("Perjalanan",(78,52,46)),("Pandai Besi",(198,40,40)),("Rumah Berburu",(93,64,55))]
for i,(lab,roof) in enumerate(labels):
    bx=x0+92+(i%5)*142; by=y0+168+(i//5)*172
    building(bx,by,lab,roof)
chibi(x0+376,y0+392,0.72)
rr([x0+14,y0+12,x0+330,y0+76],(43,26,14),(255,213,79))
txt("Raka  Lv.12",x0+34,y0+20,25)
d.rectangle([x0+34,y0+50,x0+310,y0+64],fill=(229,57,53))
txt("Desa isometrik — bangunan bisa diketuk",x0+w/2,y0+h+10,25,(255,213,79),"ma")
# Panel battle (kanan atas)
x0,y0,w,h=812,92,752,452
sky(x0,y0,w,h)
d.rectangle([x0,y0+h*0.62,x0+w,y0+h],fill=(122,74,33))
for i in range(10):
    d.rectangle([x0+i*76,y0+92,x0+i*76+76,y0+126],fill=(198,40,40) if i%2==0 else (255,243,224))
chibi(x0+170,y0+300,1.05)
chibi(x0+582,y0+300,1.05,(198,40,40),(183,28,28),(33,33,33),-1)
cx,cy=x0+376,y0+252
d.ellipse([cx-34,cy-34,cx+34,cy+34],fill=(230,81,0),outline=(255,255,255),width=3)
txt("Api",cx,cy,24,(255,255,255),"mm")
for i in range(8):
    a=-math.pi/2+i*math.pi/4; sx=cx+math.cos(a)*104; sy=cy+math.sin(a)*84
    d.ellipse([sx-34,sy-34,sx+34,sy+34],fill=(255,243,214),outline=(188,170,164),width=2)
    cols=[(230,81,0),(21,101,192),(249,168,37),(109,76,65),(46,125,50),(97,97,97),(106,27,154),(0,131,143)]
    d.ellipse([sx-17,sy-24,sx+17,sy+10],fill=cols[i])
    txt("Jurus",sx,sy+22,15,(62,39,35),"ma")
rr([x0+14,y0+12,x0+300,y0+92],(43,26,14),(255,213,79))
txt("Raka Lv.12",x0+30,y0+18,23)
d.rectangle([x0+30,y0+48,x0+280,y0+62],fill=(229,57,53))
d.rectangle([x0+30,y0+66,x0+280,y0+78],fill=(30,136,229))
rr([x0+w-190,y0+h-58,x0+w-24,y0+h-8],(46,125,50),(78,42,18))
txt("AKSI!",x0+w-107,y0+h-33,28,(255,255,255),"mm")
txt("Pertarungan — menu jurus melingkar di tengah",x0+w/2,y0+h+10,25,(255,213,79),"ma")
# Panel bawah: slot karakter + fitur
x0,y0,w,h=36,604,752,372
sky(x0,y0,w,h)
chibi(x0+130,y0+220,1.15)
rr([x0+250,y0+44,x0+716,y0+300],(255,243,214),(109,59,18),5)
txt("Pilih Karakter",x0+282,y0+62,30,(78,42,18))
for i,(lab,sub) in enumerate([("Raka  Lv.12","Laki-laki • Api • Misi 14/40"),("Slot 2: Buat Karakter",""),("Slot 3: Buat Karakter","")]):
    yy=y0+112+i*62
    rr([x0+282,yy,x0+684,yy+52],(255,224,130) if i==0 else (255,251,235),(198,40,40) if i==0 else (188,170,164),3)
    txt(lab,x0+304,yy+12,24,(62,39,35))
rr([x0+470,y0+312,x0+716,y0+362],(46,125,50),(78,42,18))
txt("▶ MAIN",x0+593,y0+337,28,(255,255,255),"mm")
txt("3 slot karakter, tersimpan offline",x0+w/2,y0+h+10,25,(255,213,79),"ma")
# Fitur kanan bawah
x0,y0=812,604
rr([x0,y0,x0+752,y0+372],(255,243,214),(109,59,18),5)
txt("Fitur v1.0",x0+36,y0+28,36,(78,42,18))
feats=["40 misi + ujian kenaikan tingkat","32 jurus, 5 elemen, Energi Alam, talent","Hewan pendamping naik level & bisa ditangkap","Toko, tas, pandai besi, arena, berburu bos","PvP WiFi lokal 1 lawan 1 (host otoritatif)","Full offline: tanpa login, iklan, server"]
for i,f in enumerate(feats):
    txt("•  "+f,x0+40,y0+92+i*46,25,(93,64,55))
txt("Ilustrasi tata letak dari desain game (bukan tangkapan layar HP).",800,1008,22,(188,170,164),"ma")
out="/home/hatch/workspace/your_files/ninja-desa-pratinjau.png"
img.save(out)
print(out, img.size)
