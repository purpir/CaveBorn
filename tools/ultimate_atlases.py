"""Generate three pixel-art atlases for the elemental sword's area effects."""
from math import sin, cos, pi, tau
from pathlib import Path
from random import Random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path("src/main/resources/assets/caveborn/textures/entity")
rng = Random(8802)
random = np.random.default_rng(42)
Y, X = np.mgrid[:256, :256] - 127.5
R = np.hypot(X, Y)/127.5
A = np.arctan2(Y, X)


def rgba(v, colors, alpha=255):
    # Discrete palette steps preserve the highlights at Minecraft's texture scale.
    v = np.clip(np.round(v*24)/24, 0, 1)
    colors = [bytes.fromhex(c) for c in colors.split()]
    channels = [np.interp(v, np.linspace(0, 1, len(colors)), c) for c in zip(*colors)]
    return Image.fromarray(np.dstack([*channels, np.broadcast_to(np.clip(alpha, 0, 255), v.shape)]).astype('uint8'))


def cells(n, warp):
    x = X + warp*(np.sin(Y/9)+.42*np.cos(X/4)+.24*np.sin(3*Y))
    y = Y + warp*(np.sin(X/11)+.4*np.sin(Y/3)+.22*np.sin(4*X))
    first = np.full_like(R, 500)
    second = first.copy()
    for a,b in random.uniform(-150,150,(n,2)):
        d = np.hypot(x-a,y-b)
        second = np.minimum(second,np.maximum(first,d))
        first = np.minimum(first,d)
    return second-first


def glow(im, art, blur=3):
    haze = art.filter(ImageFilter.GaussianBlur(blur))
    im.alpha_composite(haze)
    im.alpha_composite(art)


def polar(a, r):
    return round(127.5+cos(a)*r),round(127.5+sin(a)*r)


def star(d,x,y,r,color):
    d.polygon([(x+cos(i*pi/4)*r*(.24 if i%2 else 1),y+sin(i*pi/4)*r*(.24 if i%2 else 1))
               for i in range(8)],fill=color)


def snowflake(d, x, y, r, color, w=1):
    for i in range(6):
        a=i*pi/3
        def p(t,delta=0):
            return round(x+r*t*cos(a+delta)),round(y+r*t*sin(a+delta))
        d.line((p(0),p(1)),fill=color,width=w)
        for side in (-1,1):
            d.line([p(.12),p(.37,side*.52),p(.56)],fill=color,width=w)
            d.line([p(.57),p(.82,side*.26)],fill=color,width=w)
            d.line([p(.74),p(.9,side*.14)],fill=color,width=w)


def volcano():
    lava = "150f20 2f1523 4a1b22 82201d db2509 ff5405 ffa112 ffee63 fffff1"
    crust = cells(100,2.4)
    cracks = Image.new("L",(256,256))
    d=ImageDraw.Draw(cracks)
    for i in range(12):
        a=tau*i/12
        prev=polar(a,0)
        for j in range(1,11):
            angle=a+rng.uniform(-.09,.09)
            point=polar(angle,j*12+.5)
            d.line([prev,point],fill=240,width=max(1,6-j//2))
            if j in (3,6,8):
                d.line([point,polar(angle+.14,12*j+7),polar(angle+.23,12*j+16)],190,2)
            prev=point
    core = np.asarray(cracks)/255.
    heat = np.asarray(cracks.filter(ImageFilter.GaussianBlur(4)))/255.
    broken = np.exp(-crust*.34)*(.59+.14*np.sin(6*A+R*22))
    rim = .94+.012*np.sin(21*A)+.008*np.sin(49*A)
    pool = np.exp(-abs(R-rim)*40)+np.exp(-R**2*52)*.31
    v = .045+.12*random.random(R.shape)+broken+.26*heat+.57*core+.75*pool
    return rgba(v,lava, np.minimum(244,178+v*126)*np.clip((rim+.043-R)*27,0,1))


def glacier():
    facet = cells(76,.25)
    v = .13+.17*np.sin(6*A+np.cos(21*R))+.2*np.sin(21*R)
    v += .17*abs(np.cos(12*A))+.33*np.exp(-facet*.48)+.09*random.random(R.shape)
    base=rgba(v,"122453 233c91 1472bc 25b6ea 75e9ff dbffff",
              (167+59*v)*np.clip((.995-R)*18,0,1))
    art=Image.new("RGBA",base.size)
    d=ImageDraw.Draw(art)
    for r in (28,83,108,119):
        d.ellipse((128-r,128-r,128+r,128+r),outline="#96faff",width=1)
    for i in range(12):
        a=i*pi/6
        if i%2:
            d.line([polar(a,31),polar(a,104)],"#49cafa",2)
            snowflake(d,*polar(a,75),15,"#c6fbff")
        d.polygon([polar(a,96),polar(a+.052,111),polar(a,125),polar(a-.052,111)],
                  fill="#2981da",outline="#d7ffff")
        star(d,*polar(a,111),5,"white")
    snowflake(d,128,128,107,"#6deaff",5)
    snowflake(d,128,128,107,"#efffff",2)
    for i in range(130):
        star(d,*polar(rng.random()*tau,rng.uniform(9,115)),rng.choice([1,1,1,2,3]),"#b2f6ff")
    glow(base,art)
    return base


def forest():
    v=.28+.13*np.sin(9*A-14*R)+.17*np.cos(23*R+np.sin(8*A))+.15*random.random(R.shape)
    v+=.2*np.sin(6*A+5*R)**8+.33*np.exp(-abs(R-.94)*49)
    base=rgba(v,"06152a 063439 06574a 139a57 7fca47 fff898",
              (150+v*83)*np.clip((.99-R)*19,0,1))
    art=Image.new("RGBA",base.size)
    d=ImageDraw.Draw(art)
    for i in range(9):
        a=i*tau/9
        for direction in (1,-1):
            line=[]
            for j in range(46):
                u=j/45
                radius=u*120
                angle=a+.48*u+direction*.22*sin(u*7)
                line.append(polar(angle,radius))
                if j%3==0 and j>10:
                    side=(-1)**j
                    d.polygon([line[-1],polar(angle+side*.12,radius+4),
                               polar(angle+side*.14,radius+9),polar(angle+side*.035,radius+5)],
                              fill=rng.choice(["#58c739","#9eda47","#2baa76"]))
            d.line(line,fill="#9cf674",width=1)
        for side in (1,-1):
            d.line([polar(a+.48+side*j*.006,118+4*sin(j*.092)) for j in range(65)],"#cafa72",2)
        star(d,*polar(a+.48,119),6,"#fffbb5")
        d.polygon([polar(a,8),polar(a-.19,20),polar(a,47),polar(a+.19,20)],
                  fill="#268f4f",outline="#d9fd68")
    for i in range(240):
        star(d,*polar(rng.random()*tau,rng.uniform(10,118)),rng.choice([1,1,1,2,3]),"#fcff99")
    glow(base,art,2)
    return base


def flame(offset):
    y,x=np.mgrid[:128,:128]
    h=1-y/127
    s=x/128
    p=s*5+.20*np.sin(h*12+s*tau*2+offset)+.09*np.sin(h*22-s*tau*4)
    tongues=.56+.21*np.sin(tau*p)+.11*np.sin(p*tau*2+.5)+.08*np.sin(3*p*tau)
    depth=tongues-h+.05*random.random(h.shape)
    return rgba(.13+.57*(1-h)+.44*depth,
                "ab0720 ff2803 ff6000 ffbd12 fff787 fffff2",
                255*np.clip(depth*10+1,0,1)*np.clip(1.55-h,0,1))


def crystal():
    y,x=np.mgrid[:128,:128]
    u=x%32/32
    v=.16+.5*(1-y/128)+.21*np.cos(x//32*2.7)+.12*(u<y/128)
    v+=.33*(u<.07)+.19*(u>.93)+.34*(y<8)
    v+=.11*np.maximum(np.sin(y*.21+x*.18),0)**12
    return rgba(v,"24246b 3c55cb 338ae9 45c9fa 95faff ffffff",239)


def bark():
    y,x=np.mgrid[:128,:128]
    grain=x+1.6*np.sin(y*.06)+1.4*np.sin(y*.09+x*.19)
    v=.24+.11*np.sin(grain*.42)+.11*np.sin(grain*.22)+.04*random.random(y.shape)
    v+=.44*(np.cos(grain*tau/32+y*.034)>.76)
    return rgba(v,"20152a 482837 905433 759632 91cf4c e5ff6e")


def tile(kind,index):
    sprite=Image.new("RGBA",(64,64))
    d=ImageDraw.Draw(sprite)
    colors=["ff3204 ffa009 ffff99","226aff 30eaff ffffff","52eb46 e4fd4c fffbc2"][kind]
    y,x=np.mgrid[:64,:64]
    if index==0:
        if kind==0:
            d.polygon([(6,39),(10,15),(35,3),(58,18),(55,45),(34,61),(11,51)],"#411120","#ff6813",3)
            d.polygon([(13,17),(34,6),(52,19),(30,28)],"#9a2416")
            d.line([(8,40),(23,33),(28,21),(40,22),(55,42)],"#ffba1f",3)
            d.line([(21,32),(32,44),(33,58)],"#fd4205",3)
        if kind==1:
            d.polygon([(11,31),(47,1),(54,30),(19,62)],"#3076f0","#9efbff",3)
            d.polygon([(11,31),(47,1),(28,36),(19,62)],"#89ecff")
            d.polygon([(28,36),(47,1),(53,30)],"#ffffff")
        if kind==2:
            petal=rgba(.94-.65*np.sin(y/65*pi)+.1*np.cos(x*.31),
                       "881771 dc2d71 ff7384 ffb578 fff9b9",
                       255*(abs(x-32)<(28*np.sin(y*pi/64)**.72)))
            return petal
    if index==1:
        glow_value=np.clip(1-np.hypot(x-32,y-32)/32,0,1)
        sprite=rgba(glow_value,colors,255*glow_value**2)
        d=ImageDraw.Draw(sprite)
        star(d,32,32,19,"#fffeda")
        d.ellipse((28,28,36,36),fill="white")
    if index==2:
        if kind==0:
            return flame(2).crop((0,0,64,128)).resize((64,64),Image.Resampling.NEAREST)
        if kind==1:
            snowflake(d,32,32,30,"#76deff",5)
            snowflake(d,32,32,30,"white",2)
        if kind==2:
            d.polygon([(32,0),(57,21),(53,39),(32,63),(9,40),(8,23)],"#17984a")
            d.polygon([(32,0),(57,21),(53,39),(32,63)],"#8be03f")
            d.line((32,0,32,63),"#eaff77",3)
            for i in range(3):
                d.line([(13,18+10*i),(32,31+10*i),(50,18+10*i)],"#bafe64",2)
    if index==3:
        crest=.4+.1*np.sin(x*tau/64)+.03*np.sin(11*x*tau/64)
        g=np.exp(-abs(y/64-crest)*9)
        return rgba(g**.62,colors,255*g**.63)
    return sprite


for idx,(name,field,material) in enumerate([
    ("volcano_heart",volcano,lambda:flame(0)),
    ("absolute_zero",glacier,crystal),
    ("forest_awakening",forest,bark)
]):
    atlas=Image.new("RGBA",(256,384))
    atlas.paste(field(),(0,0))
    atlas.paste(material(),(0,256))
    for j in range(4):
        atlas.paste(tile(idx,j),(128+64*(j%2),256+64*(j//2)))
    atlas.save(ROOT/(name+".png"))
