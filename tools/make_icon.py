from PIL import Image, ImageDraw
import os
# Ikon orisinal: wajah chibi + ikat kepala merah di latar festival.
for name, size in [("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)]:
    img = Image.new("RGB",(size,size),(42,26,74))
    d = ImageDraw.Draw(img)
    s=size/192
    d.rectangle([0,130*s,size,size],fill=(93,64,55))
    for i,col in enumerate([(255,213,79),(255,138,101),(129,212,250)]):
        cx,cy=(40+i*56)*s,38*s
        for k in range(8):
            import math
            a=k*math.pi/4
            d.ellipse([cx+math.cos(a)*20*s-4*s,cy+math.sin(a)*20*s-4*s,cx+math.cos(a)*20*s+4*s,cy+math.sin(a)*20*s+4*s],fill=col)
    d.ellipse([36*s,52*s,156*s,172*s],fill=(255,204,153))
    d.pieslice([30*s,38*s,162*s,118*s],180,360,fill=(38,50,56))
    d.rectangle([34*s,76*s,158*s,100*s],fill=(198,40,40))
    d.rectangle([80*s,79*s,112*s,97*s],fill=(236,239,241))
    d.ellipse([90*s,82*s,102*s,94*s],fill=(120,144,156))
    d.ellipse([62*s,116*s,74*s,130*s],fill=(38,50,56))
    d.ellipse([118*s,116*s,130*s,130*s],fill=(38,50,56))
    d.arc([78*s,124*s,114*s,152*s],15,165,fill=(141,85,36),width=max(2,int(5*s)))
    os.makedirs(f"res/mipmap-{name}",exist_ok=True)
    img.save(f"res/mipmap-{name}/ic_launcher.png")
print("icons ok")
