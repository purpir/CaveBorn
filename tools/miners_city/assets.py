"""Rebuild CaveBorn's original control panels, sprites, equipment and audio with Blender 4.5 in background mode."""
import bpy, json, os, ctypes as ct, numpy as np
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]/'src/main/resources'
A=ROOT/'assets/caveborn'
def write(file,data):
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_text(json.dumps(data,indent=2)+'\n')
def blank(w=16,h=16):
    global pixels
    pixels=np.zeros((h,w,4),dtype='float32')
def rect(x,y,X,Y,c):
    pixels[y:Y+1,x:X+1]=[int(c[i:i+2],16)/255 for i in [0,2,4]]+[1]
def dot(x,y,c): rect(x,y,x,y,c)
def save(file,outline=False):
    if outline:
        for y,x in zip(*np.where(pixels[:,:,3]>0)):
            for a,b in [(0,1),(0,-1),(1,0),(-1,0)]:
                if 0<=a+y<16 and 0<=b+x<16 and pixels[y+a,x+b,3]==0: dot(x+b,y+a,D)
    h,w,_=pixels.shape
    image=bpy.data.images.new(file.stem,width=w,height=h,alpha=True)
    image.pixels=pixels[::-1].ravel()
    file.parent.mkdir(parents=True,exist_ok=True)
    image.filepath_raw=str(file)
    image.file_format='PNG'
    image.save()
    bpy.data.images.remove(image)
D,S,M,L,W='141926 293244 526273 9eadb1 fff3cb'.split()
B,C,G,Y='58312a ad5c35 f99c47 ffda65'.split()
T,AQ,H,P,R='205157 46d5c9 caffee ca7af5 fc5747'.split()
panels={
'map':'10100/11111/10101/11111/00101','restore':'00100/01110/11111/00100/00100',
'lift':'00100/01110/00000/01110/00100','summon':'01110/11011/11111/01110/01010',
'generator':'00110/01100/11111/00110/01100','breaker':'00100/10101/10001/10001/01110',
'door':'11111/10001/10101/10101/10101','gate':'10101/11111/01110/11111/10001',
'socket':'00100/01010/10001/01010/00100','treasure':'10101/11111/01110/00000/01110',
'vault':'01110/10001/11111/11011/11111','crusher':'10101/11111/00000/01010/11111',
'train':'11111/10001/11111/01010/10001','switch':'10001/01010/00100/00100/00100'}
for i,(node,pattern) in enumerate(panels.items()):
    blank()
    name='city_'+node
    accent=[AQ,H,Y,R,Y,AQ,G,P,P,Y,G,R,AQ,Y][i]
    for j,c in enumerate([B,G,C,S,D]): rect(j,j,15-j,15-j,c)
    for x in [1,13]:
        for y in [1,13]:
            rect(x,y,x+1,y+1,M)
            dot(x,y,L)
    for y,row in enumerate(pattern.split('/')):
        for x,v in enumerate(row):
            if v=='1':
                rect(3+x*2,3+y*2,4+x*2,4+y*2,accent)
                dot(3+x*2,3+y*2,W)
    save(A/f'textures/block/{name}.png')
    model='caveborn:block/'+name
    write(A/f'models/block/{name}.json',{'parent':'minecraft:block/cube_all','textures':{'all':model}})
    write(A/f'blockstates/{name}.json',{'variants':{'':{'model':model}}})
write(A/'blockstates/helmet_light.json',{'variants':{'':{'model':'minecraft:block/air'}}})
icons='lamp_helmet wallrun_boots miner_crown universal_lockpick ore_pack royal_pickaxe mechanical_drill generator_fuse drill_core engineer_blueprint ancient_solar_crystal warehouse_key warden_seal engineer_seal borer_seal'.split()
for i,name in enumerate(icons):
    blank()
    if i==0:
        rect(4,3,11,5,G); rect(2,5,13,9,C);rect(2,6,3,12,G)
        rect(3,5,11,7,Y);rect(1,9,14,10,G);rect(6,4,10,8,S);rect(7,5,9,7,H);dot(8,6,W)
    if i==1:
        for x,y in [(2,3),(9,2)]:
            rect(x,y,x+3,y+8,B);rect(x,y,x+3,y+1,C);rect(x,y+3,x+3,y+4,AQ)
            rect(x,y+7,x+5,y+9,M);rect(x,y+7,x+4,y+7,G);rect(x,y+10,x+5,y+10,T)
    if i==2:
        rect(2,7,13,12,C);rect(2,8,13,10,Y);rect(2,12,13,12,G)
        for x in [2,7,12]:
            rect(x,4,x+1,8,G);rect(x,3,x+1,4,Y)
        rect(6,8,9,10,P);rect(7,7,8,11,P);dot(7,8,W)
    if i==3 or i==11:
        c=G if i==11 else AQ
        for k in range(9): rect(2+k,12-k,3+k,13-k,L)
        rect(2,10,3,12,c);dot(4,9,c)
        rect(9,2,13,6,c);rect(10,3,12,5,D);dot(10,2,W);rect(11,6,12,7,c)
    if i==4:
        rect(5,2,10,4,G);rect(2,4,13,13,B);rect(3,5,12,12,C);rect(3,5,12,7,G)
        rect(4,8,11,11,S);rect(6,7,8,9,Y);rect(3,12,12,13,T)
    if i in (5,6):
        for k in range(11): rect(1+k,13-k,2+k,14-k,C if k%3 else Y)
        if i==5:
            for k in range(9):
                rect(3+k,1,4+k,2,Y);rect(13,2+k,14,3+k,G)
            rect(6,3,11,3,G);rect(12,4,12,8,C);rect(9,3,12,6,G);rect(10,4,11,5,P);dot(11,4,W)
        else:
            rect(3,6,9,12,T);rect(4,7,8,11,AQ);rect(5,8,7,10,S)
            for k in range(8):
                rect(7+k,1+7-k,7+k,min(11,1+2*(7-k)),M if k%2 else L)
            rect(6,5,10,6,G);rect(10,6,11,10,C)
    if i==7:
        rect(5,2,10,13,L);rect(6,4,9,11,T);rect(7,5,8,10,AQ)
        for y in [2,11]: rect(4,y,11,y+2,C);rect(4,y,11,y,G)
    if i==9:
        rect(3,3,12,12,AQ);rect(4,4,11,11,T)
        for y in [2,12]: rect(2,y,13,y+1,L);dot(3,y,W)
        rect(5,6,8,9,H);rect(6,7,7,8,T);rect(9,6,10,6,H);rect(9,8,10,8,H)
    if i==10:
        for k in range(12):
            r=min(4,k,11-k)
            rect(7-r,k+2,8+r,k+2,G);rect(7-r,k+2,7,k+2,Y)
        rect(5,6,6,9,W);rect(9,5,10,8,C);dot(13,3,W);dot(2,10,Y)
    if i==8 or i>=12:
        for k in range(12):
            r=min(5,2+k,13-k)
            rect(7-r,k+2,8+r,k+2,G if k<6 else C)
        rect(4,4,11,11,S);rect(5,5,10,10,T)
        if i==8:
            for a in [1,12]: rect(a,6,a+2,9,M);rect(6,a,9,a+2,L)
        pattern=panels[{8:'breaker',12:'vault',13:'generator',14:'crusher'}[i]]
        for y,row in enumerate(pattern.split('/')):
            for x,v in enumerate(row):
                if v=='1':dot(5+x,5+y,{8:AQ,12:Y,13:P,14:R}[i])
    save(A/f'textures/item/{name}.png',True)
    model='caveborn:item/'+name
    write(A/f'models/item/{name}.json',{'parent':'minecraft:item/'+('handheld' if i in (5,6) else 'generated'),'textures':{'layer0':model}})
    write(A/f'items/{name}.json',{'model':{'type':'minecraft:model','model':model}})
for name in icons[:3]:
    blank(64,32)
    if name=='wallrun_boots':
        for y,c in enumerate([C,B,AQ,S,T]): rect(0,27+y,15,27+y,c)
        rect(0,16,11,19,S)
    else:
        for y,c in enumerate([M,G,Y,C,C,B,S] if name=='lamp_helmet' else [G,Y,C]):
            rect(0,(8 if name=='lamp_helmet' else 12)+y,31,(8 if name=='lamp_helmet' else 12)+y,c)
        if name=='lamp_helmet':
            rect(8,0,15,7,G);rect(10,9,13,12,S);rect(11,10,12,11,H)
        else:
            for x in range(0,32,4):rect(x,10,x+1,12,G)
            rect(11,11,12,13,P)
    save(A/f'textures/entity/equipment/humanoid/{name}.png')
    write(A/f'equipment/{name}.json',{'layers':{'humanoid':[{'texture':'caveborn:'+name}]}})
def recipe(name,pattern,keys):
    write(ROOT/f'data/caveborn/recipe/{name}.json',{'type':'minecraft:crafting_shaped','pattern':pattern,'key':keys,'result':{'id':'caveborn:'+name}})
recipe('mechanical_drill',[' BT','ICT','II '],dict(B='caveborn:engineer_blueprint',C='caveborn:drill_core',I='minecraft:iron_ingot',T='caveborn:titanium_ingot'))
recipe('generator_fuse',[' C ','GRG',' C '],dict(C='minecraft:copper_ingot',R='minecraft:redstone',G='minecraft:glass'))
write(ROOT/'data/caveborn/recipe/solar_crystal_from_ancient.json',{'type':'minecraft:crafting_shapeless','ingredients':['caveborn:ancient_solar_crystal'],'result':{'id':'caveborn:solar_crystal','count':4}})

# Original cue in D minor. Detuned, decaying partials over a quiet mechanical pulse.
class Info(ct.Structure):
    _fields_=[('frames',ct.c_int64)]+[(s,ct.c_int) for s in 'rate channels format sections seekable'.split()]
directory=Path(bpy.app.binary_path).parent/'blender.shared'
dll=ct.CDLL(str(directory/'sndfile.dll'))
dll.sf_open.restype=ct.c_void_p
dll.sf_open.argtypes=[ct.c_char_p,ct.c_int,ct.POINTER(Info)]
dll.sf_writef_float.argtypes=[ct.c_void_p,ct.c_void_p,ct.c_int64]
dll.sf_writef_float.restype=ct.c_int64
dll.sf_close.argtypes=[ct.c_void_p]
rate=32000
def export(name,a):
    info=Info(0,rate,1,0x200060,0,0)
    audio=np.ascontiguousarray(a,dtype='float32')
    path=A/f'sounds/{name}.ogg'
    path.parent.mkdir(parents=True,exist_ok=True)
    file=ct.c_void_p(dll.sf_open(os.fsencode(path),0x20,ct.byref(info)))
    assert file.value
    for start in range(0,len(audio),4096):
        chunk=audio[start:start+4096]
        assert dll.sf_writef_float(file,ct.c_void_p(chunk.ctypes.data),len(chunk))==len(chunk)
    dll.sf_close(file)
a=np.zeros(56*rate)
def note(at,key,volume,duration=4):
    t=np.arange(int(rate*duration))/rate
    f=440*2**((key-69)/12)*np.pi*2
    voice=(np.sin(f*t)+.46*np.sin(2.003*f*t)+.21*np.sin(3.008*f*t)+.06*np.sin(5.2*f*t))
    voice*=volume*np.exp(-5*t/duration)*np.minimum(1,t*120)
    a[int(at*rate):int(at*rate)+len(t)]+=voice
for bar,bass in enumerate([38,34,41,36,38,34,33,38]):
    at=bar*6
    note(at,bass-12,.075,9)
    note(at,bass,.062,8)
    for k,key in enumerate([[62,69,65,64,57,60],[58,65,69,72,65,64],[60,65,69,76,72,69],[55,60,67,65,64,60]][bar%4]):
        note(at+k*.75,key,.095 if k%2==0 else .058)
        if bar>3 and k%2:note(at+k*.75+.375,key+12,.024,3)
    for k in range(4): note(at+k*1.5,83 if k%2 else 71,.022,.28)
for delay in [.205,.375,.63,.95]:
    n=int(delay*rate)
    a[n:]+=a[:-n]*.29
export('last_shift',a)
t=np.arange(rate*3)/rate
export('generator_alarm',.26*np.sin(2*np.pi*370*t+15*np.cos(2*np.pi*t))*np.sin(np.pi*t)**4)
write(A/'sounds.json',{name:{'sounds':[{'name':'caveborn:'+name,'stream':name=='last_shift'}]} for name in ['last_shift','generator_alarm']})
