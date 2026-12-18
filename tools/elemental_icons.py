"""Build the 12 native-resolution skill glyphs and an enlarged contact sheet."""
from pathlib import Path
from math import cos, sin, pi
from PIL import Image, ImageDraw

folder = Path("src/main/resources/assets/caveborn/textures/gui/elemental")
folder.mkdir(exist_ok=True, parents=True)
Image.new("RGBA",(1,1),"white").save(folder/"white.png")
names = "slash rush volcano tide return maelstrom spear guard zero whip seed forest".split()
palettes = [
    "260f24 53182c 982036 f04319 ff9624 ffe46a fffff0",
    "091937 102d61 104aa2 008cf3 20e6ec 9cfff2 ffffff",
    "18163b 282669 3f41a6 688bf6 8adfff d2ffff ffffff",
    "101d27 0e3833 105641 21a757 87e437 eaff72 ffffe0"
]
sheet=Image.new("RGB",(32*3,32*4),"#111423")
def line(c,*pts,w=1):
    d.line(pts,fill=p[c],width=w)
def poly(c,*pts):
    d.polygon(pts,fill=p[c])
def dot(x,y,c=6):
    d.point((x,y),fill=p[c])
def star(x,y,c=5,r=2):
    line(c,x-r,y,x+r,y)
    line(c,x,y-r,x,y+r)
    dot(x,y)
def polar(x,y,a,r):
    return round(x+r*cos(a)),round(y+r*sin(a))
def drop(x,y,r):
    poly(3,x,y-r*2,x+r,y,x+r-1,y+r-1,x,y+r,x-r,y+1)
    poly(4,x,y-r*2,x,y+r-1,x-r,y+1)
    line(6,x-r+1,y,x,y-r-1)
def leaf(x,y,a,r):
    q=polar(x,y,a,r)
    u=polar(x,y,a+.65,r*.6)
    v=polar(x,y,a-.65,r*.6)
    poly(3,x,y,*q,*u)
    poly(4,x,y,*q,*v)
    line(5,x,y,*q)
for i,name in enumerate(names):
    p=["#"+c for c in palettes[i//3].split()]
    im=Image.new("RGBA",(32,32))
    d=ImageDraw.Draw(im)
    gold="#ffda86" if i%3==2 else "#9a98b4"
    for j,c in enumerate(["#080818",gold,p[2],p[0]]):
        e=31-j
        d.polygon([(j,5),(5,j),(26,j),(e,5),(e,26),(26,e),(5,e),(j,26)],fill=c)
    for r in range(12,0,-1):
        d.ellipse((16-r,16-r,16+r,16+r),fill=p[1 if r>6 else 2])
    for x,y in [(4,4),(27,27),(4,27),(27,4)]:
        d.rectangle((x-1,y-1,x+1,y+1),fill=p[2])
        dot(x,y,5)
    line(4,8,2,23,2)
    line(4,8,29,23,29)
    for x,y in [(16,2),(16,29),(2,16),(29,16)]:
        poly(0,x-2,y,x,y-2,x+2,y,x,y+2)
        dot(x,y,5)
    if i==0:
        poly(3,4,26,10,17,7,18,16,10,15,14,24,7,28,5,24,14,18,21,11,24)
        poly(4,4,26,15,20,11,20,21,13,19,17,27,6,24,16,17,23)
        line(6,5,26,16,23,21,19,25,13,27,6)
        line(5,6,22,12,16,17,14)
        star(10,10)
        dot(21,24,4)
    if i==1:
        for x,y in [(5,19),(11,24),(5,26)]:
            poly(3,x,y,x+8,y-10,x+6,y-4)
            line(4,x,y,x+7,y-7)
        poly(4,9,20,20,7,27,5,25,12,13,24)
        poly(6,9,20,20,7,27,5,12,22)
        line(5,7,16,16,25,w=2)
        line(6,10,22,6,26,w=2)
        star(21,21)
    if i==2:
        for s in (-1,1):
            poly(3,16,24,16+s*11,14,16+s*9,21,16+s*12,24)
            poly(4,16,24,16+s*7,10,16+s*6,20,16+s*10,19)
            line(5,16,23,16+s*7,22,16+s*10,26)
            line(5,16,23,16+s*3,25,16+s*2,27)
        line(6,16,5,16,21,w=2)
        poly(5,13,12,19,12,16,24)
        line(4,10,9,13,11,19,11,22,9,w=2)
        star(16,21,6,3)
    if i==3:
        poly(3,4,23,9,19,12,11,16,7,22,6,26,9,27,15,23,12,19,13,18,17,20,21,27,22,23,25,11,25)
        poly(4,5,23,11,20,15,12,20,9,26,11,21,11,17,14,16,20,20,23,26,23,19,25)
        line(6,5,22,9,19,13,10,17,7,23,7,26,10,27,14,w=2)
        line(5,5,25,13,22,16,18)
        star(8,10)
        dot(23,16)
    if i==4:
        for b in [0,pi]:
            for j in range(22):
                a=b+.15+j*.10
                line(4,*polar(16,16,a,10),*polar(16,16,a+.1,10),w=2)
                dot(*polar(16,16,a,11),5)
        poly(5,5,17,5,25,13,24)
        poly(5,18,8,26,7,26,15)
        drop(16,17,4)
        dot(18,19)
    if i==5:
        for j in range(4):
            for k in range(32):
                a=j*pi/2+k*.086
                r=2+k/3
                line(3,*polar(16,16,a,r*.5),*polar(16,16,a,r),w=2)
                line(5 if k<21 else 4,*polar(16,16,a,r),*polar(16,16,a+.09,r),w=2)
        star(16,16,6,3)
    if i==6:
        poly(3,6,26,11,14,27,5,19,21)
        poly(4,6,26,11,14,27,5,13,19)
        line(6,6,26,27,5,w=2)
        line(5,6,25,11,14,26,5)
        line(4,14,25,24,16)
        star(10,10)
        star(23,22,5,1)
    if i==7:
        poly(4,6,10,16,6,26,10,24,20,16,27,8,20)
        poly(2,8,11,16,8,24,11,22,19,16,24,10,19)
        line(6,6,10,16,6,26,10)
        for x,y in [(11,14),(21,14),(16,16)]:
            poly(4,x-2,y,x,y-5,x+2,y,x,y+5)
            line(6,x,y-4,x,y+2)
        line(6,9,21,16,27,23,21)
    if i==8:
        for j in range(6):
            a=j*pi/3+pi/2
            line(4,16,16,*polar(16,16,a,11),w=3)
            for s in [-1,1]:
                line(5,*polar(16,16,a,6),*polar(16,16,a+.39*s,10))
            line(6,16,16,*polar(16,16,a,11))
        star(16,16,6,4)
    if i==9:
        line(3,5,26,8,20,19,17,24,12,21,7,16,7,10,13,11,20,19,25,25,22,w=4)
        line(5,5,26,8,20,19,17,24,12,21,7,16,7,10,13,11,20,19,25,25,22)
        for x,y in [(9,13),(15,18),(22,15),(21,24)]:
            d.polygon([(x-2,y),(x-4,y-5),(x+1,y-1)],fill="#ff6972")
        leaf(16,7,3.3,7)
    if i==10:
        for s in [-1,1]:
            leaf(16,25,-1.57+s*.87,15)
            leaf(16,26,-1.57+s*1.35,11)
        poly(4,11,15,16,6,21,15,16,21)
        poly(5,12,15,16,6,16,20)
        star(16,14,6,3)
        star(8,9,4,1)
        star(24,9,4,1)
    if i==11:
        for s in [-1,1]:
            line(4,16,14,16+s*2,22,16+s*9,25,w=2)
            line(5,16,24,16+s*5,27)
            line(5,16,19,16+s*6,13,w=2)
            for x,y in [(5,12),(8,15),(3,9),(0,8)]:
                d.ellipse((16+s*x-4,y-3,16+s*x+4,y+3),fill=p[3])
                line(4,16+s*x-3,y-2,16+s*x+2,y-2)
        line(5,16,11,16,25,w=2)
        star(16,11,6,3)
        star(8,15,5,1)
        star(24,15,5,1)
    im.save(folder/(name+".png"))
    sheet.paste(im,(i%3*32,i//3*32),im)
# Sprite for the block atlas (model particles and resource-pack fallback).
im=Image.new("RGBA",(32,32))
d=ImageDraw.Draw(im)
p=["#"+c for c in palettes[0].split()]
line(0,3,28,12,19,w=4)
line(2,3,28,12,19,w=2)
poly(0,9,20,20,6,30,1,26,12,12,23)
poly(3,10,20,21,6,30,1,15,19)
line(5,12,19,27,5)
line(4,14,21,26,11,30,1)
poly(0,4,16,6,13,12,18,18,23,16,27,11,22)
line(5,6,14,8,19,14,24,17,25,w=2)
star(11,20,4,3)
star(5,27,5,2)
im.save(folder.parent.parent/"item/elemental_sword.png")
Path("build").mkdir(exist_ok=True)
sheet.resize((480,640),Image.Resampling.NEAREST).save("build/elemental-icons.png")
