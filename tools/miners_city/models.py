"""Run from the root with blender -b --factory-startup -P tools/miners_city/models.py.
One Blender collection per character, empties are joint pivots. 16 units = 1 block.
The exporter reads actual mesh bounds in joint space; use axis-aligned boxes."""
import bpy, json, random
from pathlib import Path
from mathutils import Vector

ROOT = Path(__file__).resolve().parents[2]
ART = ROOT / 'src/main/resources/assets/caveborn'
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
palette = '141925 272937 424653 626571 8b969a c1c7bb f5eac9 452d2a 694236 a96239 e69048 f8c25b fff59a 5c2331 b13836 f46037 193040 23545b 328481 62dbbf b8fff6 46345d 8052ac eb98ff 434833 7c9f46 daff72 a16f50 583425 91532f e3a06d ffffff'.split()
materials = []
def color(code):
    return [int(code[i:i+2],16)/255 for i in (0,2,4)]
for code in palette:
    m=bpy.data.materials.new('Ore '+code)
    m.diffuse_color=[c**2.2 for c in color(code)]+[1]
    materials.append(m)
vertices=[(a,b,c) for a in (-.5,.5) for b in (-.5,.5) for c in (-.5,.5)]
faces=[(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]
models={}
def model(name):
    global collection, base, joints
    base=Vector(((len(models)%5)*68, (len(models)//5)*84, 0))
    collection=bpy.data.collections.new(name)
    scene.collection.children.link(collection)
    joints={}
    models[name]=(base,joints)
    joint('body',0,0,0)
def joint(name,x,y,z):
    global pivot
    pivot=bpy.data.objects.new(collection.name+'.'+name,None)
    pivot.empty_display_size=0.6
    collection.objects.link(pivot)
    pivot.location=base+Vector((x,z,y))
    joints[name]=pivot
def box(x,y,z,w,h,d,c):
    mesh=bpy.data.meshes.new('Block')
    mesh.from_pydata(vertices,[],faces)
    mesh.materials.append(materials[c])
    obj=bpy.data.objects.new(pivot.name+'.'+palette[c],mesh)
    collection.objects.link(obj)
    obj.parent=pivot
    obj.location=base+Vector((x,z,y))-pivot.location
    obj.scale=(w,d,h)

def lamp(x,y,z,c=12):
    box(x,y,z,4,4,1.5,1)
    box(x,y,z-1,3,3,1,10 if c==12 else 18)
    box(x,y,z-1.6,2,2,.5,c)

def humanoid(name,coat,trim,eye=12,style='miner'):
    model(name)
    machine=style in ['robot','warden','king']
    infected=style=='blight'
    citizen=style in ['resident','smith','trader','engineer']
    skin=2 if machine else (24 if infected else 27 if citizen else 17)
    box(0,18,0,9,12,5,coat)
    box(0,19,-2.8,6,8,1,2 if machine else 8)
    box(0,13,0,10,2,6,7)
    box(0,13,-3.3,3,2,1,trim)
    box(0,22,0,10,2,6,trim)
    for s in (-1,1):
        box(3*s,18,-3.4,1.5,10,1,trim)
        box(s*4.6,14,-1,2,3,3,9)
        for h in (15,20):
            box(s*3,h,-4,1,1,.5,5)
    if machine:
        lamp(0,19,-4,eye)
        for s in (-1,1):
            box(s*3,22,4,3,10,3,2)
            box(s*3,26,4,4,1,4,trim)
    elif style=='powder':
        for s in (-3,0,3):
            box(s,20,4,2.7,10,3,14)
            box(s,20,4,2.8,3,3.2,6)
            box(s,26,4,1,2,1,0)
    elif infected:
        for x,y,z in [(3,24,3),(-4,22,4),(1,20,5),(-1,25,4)]:
            box(x,y,z,2,7,2,25)
            box(x,y+3,z,3,2,3,26)
    else:
        box(0,18,3.8,8,9,3,7)
        box(0,20,4,8.5,3,4,9)
        box(0,19,6,2,2,1,trim)
    if style=='king':
        box(0,14,4,12,18,1,13)
        for s in (-1,1): box(5*s,14,4.6,1,18,1,11)
        box(0,5,4,12,1,1.5,11)
    joint('head',0,23,0)
    box(0,27,0,8,8,8,skin)
    box(0,27,-4,8,2,1,0)
    for s in (-1,1):
        box(2*s,27,-4.6,2,1.5,.5,eye if not citizen else 6)
        if citizen: box(2*s,27,-4.9,1,1.5,.3,0)
        box(4.4*s,27,0,1,3,3,trim)
    if style in ['mad','engineer','trader']:
        for s in (-1,1):
            box(2.2*s,27,-4.9,3.9,4,1,trim)
            box(2.2*s,27,-5.5,2.5,2.5,1,eye)
        box(0,30,0,9,3,9,5 if style=='mad' else coat)
        if style=='mad':
            for s in (-1,1): box(4*s,31,1,3,5,6,6)
            box(0,32,1,4,5,5,5)
    elif style=='king':
        box(0,30,0,10,2,10,11)
        for s in (-4,0,4):
            box(s,32,-4,2,4 if s else 6,2,11)
            box(s,32,4,2,4,2,10)
        box(0,31,-5.2,2,3,1,23)
    else:
        box(0,30,0,9,3,9,trim)
        box(0,29,-1,10,1,11,trim)
        lamp(0,30,-5,eye)
    if citizen:
        box(0,25,-4.7,2,3,2,30)
        box(0,23.5,-4,6,3,1,28 if style!='smith' else 3)
    else:
        box(0,24.5,-4.2,5,3,2,1)
        for k in (-1.5,0,1.5): box(k,24.5,-5.3,.7,2,.5,4)
        if style=='king': box(0,22,-4,3,4,1,10)
    for s in (-1,1):
        a='l' if s==1 else 'r'
        joint('leg_'+a,2.3*s,12,0)
        box(2.3*s,7,0,4,10,4,16 if not machine else 2)
        box(2.3*s,6,-2,3,3,1,trim)
        box(2.3*s,2,-.5,4.5,4,5.5,7 if not machine else 1)
        box(2.3*s,1,-1,4.6,1,6,3)
        joint('arm_'+a,6.6*s,22,0)
        box(6.6*s,18,0,4,11,4,coat)
        box(6.6*s,12,0,4,3,4,skin)
        box(6.6*s,14,0,4.5,2,4.5,trim)
        box(6.6*s,22,0,6 if machine else 4.5,4,6,trim)
        if machine:
            box(6.6*s,22,-3.2,3,2,1,coat)
            box(6.6*s,11,0,5,5,5,2)
        if style=='warden' and s==1:
            box(8,15,-4,9,18,3,1)
            box(8,15,-6,7,14,2,trim)
            lamp(8,15,-7,eye)
        if s==-1 and style in ['miner','king','smith','powder']:
            box(-7,12,-4,2,2,17,8)
            box(-7,12,-12,3,4,3,trim)
            if style=='smith': box(-7,12,-12,5,9,5,3)
            elif style=='powder':
                box(-7,13,-10,5,6,5,14)
                box(-7,13,-10,5.2,2,5.2,6)
            else:
                for t in (1,-1):
                    box(-7,12+t*3.5,-12,2,5,2,trim)
                    box(-7,12+t*6,-11,2,2,2,11 if machine else 5)
                    box(-7,12+t*7,-10,1,2,1,5)
        if s==1 and style in ['mad','engineer']:
            box(7,15,-3,3,11,3,3)
            for k in (-1,1): box(7+k*2,22,-3,2,5,3,trim)
        if infected: box(s*8,18,-2,2,4,2,26)

humanoid('lost_miner',16,10)
humanoid('powder_miner',13,14,15,'powder')
humanoid('rust_automaton',3,9,12,'robot')
humanoid('blighted_miner',24,25,26,'blight')
humanoid('warehouse_warden',16,10,15,'warden')
humanoid('mad_engineer',17,11,20,'mad')
humanoid('miner_king',21,11,23,'king')
humanoid('miner_resident',17,10,12,'resident')
humanoid('city_trader',21,11,19,'trader')
humanoid('city_smith',7,3,12,'smith')
humanoid('city_engineer',16,10,20,'engineer')

model('cave_stalker')
box(0,22,0,6,17,4,0)
for i in range(5): box(0,26-i*2,-2,9-i,1,2,17)
for s in (-1,1):
    joint('leg_'+('l' if s>0 else 'r'),2*s,16,0)
    box(2*s,9,0,3,15,3,1)
    box(2*s,2,-1,3,4,5,0)
    joint('arm_'+('l' if s>0 else 'r'),5*s,29,0)
    box(s*5,18,0,3,23,3,1)
    for i in range(3): box(4*s+s*i,6,-1-i,1,6,1,19)
joint('head',0,29,0)
box(0,33,-2,8,9,7,1)
for s in (-1,1):
    box(2*s,33,-6,3,1,1,20)
    box(3*s,38,0,2,5,2,18)
    box(4*s,41,0,1,3,1,19)
    box(2*s,30,-6,1,3,1,5)
model('gear_spider')
box(0,7,3,12,8,12,2)
box(0,10,4,10,4,9,9)
box(0,7,-5,9,7,6,1)
for s in (-1,1):
    for i in (1,3): box(s*i,8,-8,1.5,2,1,15)
    box(s*3,4,-8,1.5,4,2,10)
    for i in range(4):
        z=-5+i*4
        joint('foot'+str(2*i+int(s>0)),4*s,8,z)
        box(s*8,9,z,9,2,2,10)
        box(s*12,8,z,3,4,3,3)
        box(s*13,4,z,2,8,2,1)
        box(s*13,2,z,2.3,2,2.3,10)
model('deep_borer')
for i in range(6):
    joint('ring'+str(i),0,11,i*7-13)
    z=i*7-13
    box(0,11,z,17-i,16-i,7,2)
    box(0,11,z,19-i,18-i,3,10 if i%2==0 else 8)
    for s in (-1,1):
        box(s*(9-i*.5),11,z,3,4,5,3)
        box(s*(9-i*.5),11,z-1,3.2,2,2,12)
        box(s*4,4,z,4,7,4,1)
    box(0,20-i*.5,z,4,3,3,11)
joint('head',0,11,-16)
for i in range(5):
    box(0,11,-17-i*3,15-i*3,15-i*3,3,4 if i%2 else 3)
    box(0,11,-18-i*3,16-i*3,16-i*3,1,11 if i%2 else 10)

bpy.context.view_layer.update()
# Match Minecraft's downward Y, its model origin at 24 and its negative Z front.
out={}
for name,(base,joints) in models.items():
    out[name]={}
    for key,p in joints.items():
        x,z,y=p.matrix_world.translation-base
        data={'pivot':[x,24-y,z],'boxes':[]}
        for obj in p.children:
            corners=[p.matrix_world.inverted() @ obj.matrix_world @ Vector(v) for v in obj.bound_box]
            lo=[min(c[i] for c in corners) for i in range(3)]
            hi=[max(c[i] for c in corners) for i in range(3)]
            data['boxes'].append([round(v,3) for v in [lo[0],-hi[2],lo[1],hi[0]-lo[0],hi[2]-lo[2],hi[1]-lo[1],materials.index(obj.active_material)]])
        out[name][key]=data
(ART/'miners_city.json').write_text(json.dumps(out,separators=(',',':')))
rng=random.Random(741)
image=bpy.data.images.new('Patinated metals',width=1024,height=256,alpha=True)
pixels=[]
for y in reversed(range(256)):
    for x in range(1024):
        k=y//64*8+x//128
        factor=rng.choice([.79,.93,.97,1,1,1,1.07,1.16]) if k not in [12,20,23,26] else 1
        pixels.extend([min(1,v*factor) for v in color(palette[k])]+[1])
image.pixels=pixels
image.filepath_raw=str(ART/'textures/entity/miners_city.png')
image.file_format='PNG'
image.save()
scene.render.engine='BLENDER_EEVEE_NEXT'
scene.world=bpy.data.worlds.new('Deepworks')
scene.world.color=(0.015,0.023,0.046)
for v,energy in [((.4,-.4,.4),2),((.8,.3,-.5),1.2)]:
    bpy.ops.object.light_add(type='SUN',rotation=v)
    bpy.context.object.data.energy=energy
bpy.ops.object.camera_add(location=(190,-440,340))
cam=bpy.context.object
cam.rotation_euler=(Vector((135,78,15))-cam.location).to_track_quat('-Z','Y').to_euler()
cam.data.type='ORTHO'
cam.data.ortho_scale=355
scene.camera=cam
scene.render.resolution_x=1500
scene.render.resolution_y=820
scene.render.resolution_percentage=100
bpy.ops.wm.save_as_mainfile(filepath=str(ROOT/'tools/miners_city/miners.blend'),compress=True)
print('Exported',len(out),'models',sum(len(v['boxes']) for m in out.values() for v in m.values()),'cuboids')
