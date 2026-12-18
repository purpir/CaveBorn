"""Rebuild the polar surface, curling wave and spray tiles for OceanEye."""
from math import sin, cos, log, pi, tau
from pathlib import Path
from random import Random
from PIL import Image, ImageDraw

asset = Path("src/main/resources/assets/caveborn/textures/entity/ocean_eye.png")
atlas = Image.new("RGBA", (256, 256))
random = Random(4581)


def clamp(x):
    return max(0., min(x, 1.))


def mix(a, b, t):
    t = clamp(t)
    return tuple(round(u+(v-u)*t) for u, v in zip(a, b))


def whirlpool(a, r):
    # Angle wraps at the vertical seam. The current winds faster near the drain.
    arc = a - 3.6 * log(.19 + r)
    arc += .042*sin(7*a-13*r) + .019*sin(17*a+35*r)
    eddy = .5 + .5*sin(4*arc+sin(arc)*.5)
    chop = sin(12*arc+1.25*sin(5*a-17*r)) + .6*sin(27*arc+sin(7*a))
    depth = (.25+.72*eddy+.085*chop) * clamp((r-.04)*3.1)
    depth += .12*sin(2*a-r*4) + .04*random.random()
    value = int(clamp(depth)*11)/11
    c = mix((3, 10, 54), (12, 86, 188), value*2)
    c = mix(c, (0, 226, 225), (value-.5)*2)
    crest = .925+.024*sin(a*5)+.013*sin(a*11+1)+.009*sin(a*23+1)
    foam = max((eddy-.91)*9+.26*chop-.43, 1-abs(r-crest)*38, 1-abs(r-.118-.018*sin(4*a))*74)
    foam += random.uniform(-.2,.15)
    foam = clamp(foam)*clamp((r-.05)*18)
    if chop > 1.31 and .20 < r < .88:
        foam = max(foam, .19+.12*random.random())
    c = mix(c,(155,255,255),foam*1.6)
    c = mix(c,(249,255,255),foam*3-1.6)
    alpha = clamp((crest+.052-r)*19) * clamp(1.05-.34*r+foam*.39)
    return *c, round(255*alpha)


for x in range(256):
    u = x/256
    for y in range(128):
        atlas.putpixel((x,y),whirlpool(tau*u, y/127))
    # The crest breaks into small, detached pixel clusters above the curl.
    cap = .78+.065*sin(17*u)+.043*sin(41*u)+.022*cos(113*u)+.021*sin(194*u)
    for y in range(80):
        h = 1-y/79
        ripple = h+.034*sin(u*37+7*h)+.012*sin(u*82-15*h)
        c = mix((5,45,158),(0,178,234),int(ripple*11)/7)
        c = mix(c,(43,252,239),(ripple-.57)*5)
        dist = cap-h+random.uniform(-.018,.018)
        if dist < 0 and random.random() > .36+dist*2.7:
            continue
        if dist<.06 or (dist<.23 and sin(52*ripple+18*u+sin(40*u))>.82):
            c = (245,255,255) if dist<.033 else (144,255,254)
        alpha = clamp(h*2.4) * clamp(1+dist*6) * clamp(sin(pi*u)*5)
        atlas.putpixel((x,128+y), (*c,round(244*alpha)))

d = ImageDraw.Draw(atlas)
d.polygon([(7,209),(13,218),(12,222),(8,223),(4,222),(2,219)],fill="#1b91f0")
d.polygon([(7,209),(9,218),(6,222),(3,219)],fill="#49fbff")
d.line((7,212,5,217,5,219),fill="#ffffff",width=2)
d.polygon([(24,208),(25,214),(31,216),(25,217),(24,223),(22,217),(16,216),(22,214)],fill="#baffff")
d.rectangle((23,214,25,217), fill="#ffffff")
atlas.save(asset)
