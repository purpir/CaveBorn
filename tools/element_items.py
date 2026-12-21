"""Generate animated element and particle sprites and two titanium parts."""
from math import cos, sin, pi, hypot
from pathlib import Path
from PIL import Image, ImageDraw

out = Path("src/main/resources/assets/caveborn/textures/item")
preview = Path("build")
preview.mkdir(exist_ok=True)
palettes = {
    "fire": "190d23 481329 842034 df3020 ff6917 ffc52b fff285 fffff0",
    "water": "080f30 102559 163d94 1160d4 119afc 22e4fa 94fff7 ffffff",
    "ice": "130f32 24245d 3e4492 566bd7 759fff 89e9ff d2ffff ffffff",
    "grass": "071d24 0b3933 096240 10a050 6bdd37 befa42 efff92 fffff4",
    "moon": "140c2e 2d1554 542691 864ccd bb87fa e1baff fce6ff ffffff",
    "zombie": "071427 102840 174353 336636 65a541 9ad75b ddff89 f2fff9",
    "skeleton": "100e21 261d43 403765 72698f a4a2bb d2d2df f2f0e2 ffffff"
}
gold = "180d20 4e2330 86412a c27731 f8b850 ffe19a fff9da".split()
gold = ["#" + c for c in gold]


def frame(draw, p):
    def octagon(n, k, color):
        m = 31 - n
        draw.polygon([(k,n),(31-k,n),(m,k),(m,31-k),(31-k,m),(k,m),(n,31-k),(n,k)], color)
    for n, k, shade in [(1,7,0),(2,7,4),(3,8,2),(4,8,0)]:
        octagon(n,k,gold[shade])
    draw.line((7,2,24,2),gold[5])
    draw.line((2,7,2,24),gold[4])
    draw.line((7,29,24,29),gold[3])
    draw.line((29,7,29,24),gold[3])
    # Corner clasps and four inset stones.
    for i in range(4):
        def xy(x,y):
            for _ in range(i):
                x,y = 31-y,x
            return x,y
        def path(c,*pts):
            draw.polygon([xy(*v) for v in pts],c)
        path(gold[0],(2,2),(7,2),(9,4),(6,5),(5,6),(4,9),(2,7))
        path(gold[3],(3,3),(7,3),(4,5),(3,7))
        draw.line([xy(3,6),xy(6,3)],gold[5])
        draw.line([xy(7,3),xy(11,3)],gold[3])
        draw.line([xy(3,7),xy(3,11)],gold[3])
        draw.point(xy(3,3),gold[6])
        draw.point(xy(4,4),gold[5])
        path(gold[0],(10,2),(14,0),(17,0),(21,2),(16,6),(15,6))
        path(gold[4],(12,2),(15,1),(16,1),(19,2),(16,5),(15,5))
        path(gold[1],(14,2),(17,2),(16,4),(15,4))
        draw.line([xy(15,2),xy(16,2)],p[6])
        draw.line([xy(15,3),xy(16,3)],p[4])


def icon(name, t):
    image = Image.new("RGBA",(32,32))
    d = ImageDraw.Draw(image)
    p = ["#"+c for c in palettes[name].split()]
    frame(d,p)
    a = 2*pi*t/16
    def point(c,x,y):
        d.point((round(x),round(y)),p[c])
    def poly(c,*coords):
        d.polygon(coords,p[c])
    def line(c,*coords,w=1):
        d.line(coords,p[c],width=w)
    def star(x,y,bright):
        x,y=round(x),round(y)
        if bright > .55:
            line(5,x-1,y,x+1,y)
            line(5,x,y-1,x,y+1)
        point(7 if bright > .2 else 4,x,y)
    for x in range(5,27):
        for y in range(5,27):
            r = hypot(x-15.5,y-16)
            if r < 11.6:
                point(2 if r < 7+sin(a) else 1 if r < 10+.4*sin(a) else 0,x,y)
    if name == "fire":
        dx = round(2*sin(a))
        dy = round(1.3*cos(a*2))
        poly(3,7,18,10,12+dy,10,16,14,12,16+dx,6,20,11,21,15,24,12-dy,24,19,21,23,17,25,12,24,9,22)
        poly(4,8,19,11,15,11,18,16,13,16+dx,7,19,11,19,18,23,15-dy,22,21,18,24,13,24,10,22)
        poly(5,11,20,14,16,14,19,17,15+dy,17,12+dy,20,17,21,20,18,24,14,24)
        poly(6,13,21,17,16+dy,18,20,20,19,18,23,16,24,14,23)
        poly(7,15,22,17,19,18,22,16,23)
        for i,x in enumerate((8,12,21,24)):
            h=(t+5*i)%16
            point(6 if h<9 else 4,x+sin(a+i),15-h*.48)
    if name == "water":
        poly(3,16,6,19,11,23,16,24,19,22,23,18,25,13,25,9,22,8,18,10,14)
        poly(4,16,6,19,13,22,16,21,21,16,24,11,23,9,19,10,15)
        poly(5,16,7,14,14,12,17,12,21,10,20,10,16)
        line(7,15,10,11,16,11,18,w=2)
        for x in range(10,24):
            y=round(18+1.6*sin(a+x*.46))
            line(5,x,y,x,min(23,24-abs(x-16)//2))
            point(6,x,y)
        poly(3,13,21,17,22,22,19,20,22,17,23,15,23)
        line(7,18,24,22,21)
        for i,x in enumerate([8,22,24]):
            y=14-((t+i*6)%16)//3
            d.ellipse((x-1,y-1,x+1,y+1),p[4])
            point(7,x,y-1)
    if name == "ice":
        for i in range(6):
            b=pi/3*i-pi/2
            def pos(r,s=0):
                return round(15.5+cos(b)*r-sin(b)*s),round(15.5+sin(b)*r+cos(b)*s)
            for c,w in ((3,2),(6,1)):
                line(c,*pos(0),*pos(9),w=w)
                for side in (-1,1):
                    line(c,*pos(5),*pos(7,side*3),w=w)
            star(*pos(9),cos(a-b))
        poly(4,12,16,16,12,19,16,16,19)
        poly(7,13,16,16,13,18,16,16,18)
        line(5,16,15,16,16)
        for x in range(6,26):
            for y in range(6,26):
                if x+y in (12+t*2,13+t*2) and image.getpixel((x,y))[1]>80:
                    point(7,x,y)
    if name == "grass":
        poly(3,8,23,9,16,13,11,23,8,22,17,18,22,12,22,8,25)
        poly(4,9,21,10,16,13,12,22,9,16,15)
        poly(5,10,18,12,14,15,12,22,9,14,14)
        poly(4,12,21,17,19,21,14,19,19,16,21)
        line(6,8,24,21,11,w=2)
        line(6,13,19,13,15)
        line(5,16,16,20,16)
        line(7,14,18,19,13)
        for i in range(5):
            b=a+i*2*pi/5
            star(15.5+9*cos(b),15.5+8*sin(b),sin(3*b))
    if name == "moon":
        for i in range(6):
            b=a+pi*i/3
            point(4,15.5+10*cos(b),15.5+9*sin(b))
        for x in range(6,26):
            for y in range(6,26):
                r=hypot(x-15.5,y-15.5)
                h=hypot(x-19.5,y-12)
                if r<9 and h>8:
                    point(4 if r>8 else 7 if h<9.5 else 6 if y<17 else 5,x,y)
        poly(5,19,8,20,12,23,13,20,14,19,18,18,14,15,13,18,12)
        line(7,19,11,19,15)
        line(7,18,13,20,13)
        star(23,18,cos(a))
        star(13,9,-cos(a))
    if name == "skeleton":
        # Ivory skull with a split brow, a shaded jaw and flickering violet eyes.
        poly(0,7,12,11,7,20,7,24,12,24,18,21,21,20,25,11,25,10,21,7,18)
        poly(4,8,12,12,8,19,8,23,12,23,18,20,20,19,24,12,24,11,20,8,18)
        poly(5,8,12,12,8,19,8,22,12,22,17,19,20,12,20,8,17)
        poly(6,9,12,12,8,17,8,15,12,10,14)
        line(7,10,12,13,9,15,9)
        line(3,18,8,16,10,17,11,15,13)
        for x in (9,17):
            d.rounded_rectangle((x,14,x+5,18),1,p[0])
            d.line((x+1,16,x+3,16),"#7447be")
            d.point((x+2,16),"#f9eaff" if sin(a)>.2 else "#b983ff")
        line(1,15,19,16,19,16,18)
        line(2,12,21,19,21)
        for x in (12,14,16,18):
            line(6,x,22,x,23)
        star(7,10+sin(a),cos(a))
        star(24,20+cos(a),-cos(a))
    if name == "zombie":
        # A broken green mask with blue light behind the eye sockets.
        poly(0,8,11,11,8,20,8,23,11,23,20,20,21,20,24,11,24,11,21,8,20)
        poly(3,9,11,11,9,20,9,22,11,22,19,19,20,19,23,12,23,12,20,9,19)
        poly(4,9,11,11,9,19,9,21,11,21,18,18,19,18,21,12,21,12,19,9,18)
        poly(5,9,11,11,9,17,9,14,12,12,12,11,14,9,14)
        line(6,10,11,12,9,15,9)
        line(2,18,9,16,11,17,12,16,13)
        for x in (10,17):
            d.rectangle((x,14,x+4,17),p[0])
            d.line((x+1,15,x+3,15),"#31caff")
            d.point((x+2,15),"#ffffff" if cos(a) > 0 else "#75eaff")
        line(2,15,18,16,18)
        line(1,12,20,19,20)
        for x in (13,16,18):
            line(1,x,21,x,22)
        for i,x in enumerate((7,24,21)):
            star(x,21-((t+5*i)%16)*.75,sin(a+i*2))
    return image


def mob_particle(t, colors):
    image = Image.new("RGBA",(16,16))
    d = ImageDraw.Draw(image)
    a = 2*pi*t/16
    dx = round(1.5*sin(a))
    edge, shade, flame, core, light, spark = colors
    d.polygon([(2,10),(4,6),(5,8),(9+dx,1),(10,7),(13,5),(12,11),(9,14),(5,14)],edge)
    d.polygon([(3,10),(5,9),(9+dx,3),(8,10),(12,7),(11,11),(9,13),(5,13)],shade)
    d.polygon([(4,10),(8,6),(7,10),(10,9),(9,12),(6,13)],flame)
    d.polygon([(5,10),(7,8),(9,10),(7,12)],core)
    d.line((6,10,7,9,7,11),light)
    for i,x in enumerate((3,12,14)):
        d.point((x,2+(t+5*i)%16//3),spark if sin(a+i*2)>0 else shade)
    return image


def titanium():
    colors = ["#"+s for s in "383643 5b5e69 82858f a4a7ae c8cbd1 e6e8ea ffffff".split()]
    for name in ("nugget","stick"):
        img = Image.new("RGBA",(16,16))
        d = ImageDraw.Draw(img)
        if name == "nugget":
            d.polygon([(3,8),(7,4),(11,4),(13,6),(13,9),(9,13),(5,13),(3,11)],colors[0])
            d.polygon([(4,8),(7,5),(11,5),(12,6),(12,9),(9,12),(5,12),(4,11)],colors[2])
            d.polygon([(4,8),(7,5),(11,5),(12,6),(9,9),(5,9)],colors[4])
            d.line((5,8,8,5,10,5),colors[6])
            d.line((10,9,12,7),colors[3])
            d.line((5,10,8,10),colors[3])
            d.line((9,10,9,11),colors[1])
        else:
            for i,c in [(-2,0),(-1,4),(0,3),(1,2),(2,0)]:
                d.line((1+max(i,0),14+min(i,0),14+min(i,0),1+max(i,0)),colors[c])
            for i in (3,7,11):
                d.line((i,14-i,i+1,13-i),colors[6])
            d.line((1,13,1,14,2,14),colors[0])
            d.line((13,1,14,1,14,2),colors[0])
        img.save(out/f"titanium_{name}.png")


titanium()
for mob, colors in {
    "zombie": ("#0e2930","#339555","#aeef58","#56e5ee","#f3ffff","#ddff89"),
    "skeleton": ("#251c3b","#999aba","#fffbe7","#bb88ff","#ffffff","#f4eaff")
}.items():
    particle = Image.new("RGBA",(16,16*16))
    for t in range(16):
        particle.paste(mob_particle(t, colors),(0,t*16))
    particle.save(out/f"{mob}_particle.png")
    (out/f"{mob}_particle.png.mcmeta").write_text('{"animation": {"frametime": 2}}\n',encoding="utf-8")
for name in palettes:
    sheet = Image.new("RGBA",(32,32*16))
    for t in range(16):
        sheet.paste(icon(name,t),(0,t*32))
    path=out/f"{name}_element.png"
    sheet.save(path)
    path.with_suffix(".png.mcmeta").write_text('{"animation": {"frametime": 2}}\n',encoding="utf-8")

frames = []
for t in range(16):
    row=Image.new("RGB",(1+35*len(palettes),36),"#161422")
    for i,name in enumerate(palettes):
        with Image.open(out/f"{name}_element.png") as sheet:
            tile=sheet.crop((0,t*32,32,t*32+32))
            row.paste(tile,(2+i*35,2),tile)
    frames.append(row.resize((row.width*5,180), Image.Resampling.NEAREST))
frames[0].save(preview/"element-items.gif",save_all=True,append_images=frames[1:],duration=100,loop=0,disposal=2)
frames[0].save(preview/"element-items.png")
row=Image.new("RGB",(60,20),"#161422")
for i,name in enumerate(("ingot","nugget","stick")):
    with Image.open(out/f"titanium_{name}.png") as sprite:
        row.paste(sprite,(2+20*i,2),sprite)
row.resize((480,160),Image.Resampling.NEAREST).save(preview/"titanium-items.png")
