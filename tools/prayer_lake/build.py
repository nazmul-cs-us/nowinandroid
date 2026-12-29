"""blender -b -t 2 -P tools/prayer_lake/build.py -- /path/to/output"""
import bpy, math, random, struct, sys
from pathlib import Path
from mathutils import Vector

out = Path(sys.argv[sys.argv.index('--') + 1])
out.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
rng = random.Random(912)
triangles = []
def color(hexcode):
    return tuple(bytes.fromhex(hexcode))

def face(a,b,c,tint):
    points = [Vector(p) for p in (a,b,c)]
    n = (points[1]-points[0]).cross(points[2]-points[0]).normalized()
    if n.y > 0:
        points.reverse()
        n.negate()
    triangles.append((points, color(tint), n.x))

def finish(name, start):
    chunk = triangles[start:]
    m = bpy.data.meshes.new(name)
    m.from_pydata([p for points,_,_ in chunk for p in points], [],
                  [(i,i+1,i+2) for i in range(0,len(chunk)*3,3)])
    obj = bpy.data.objects.new(name,m)
    scene.collection.objects.link(obj)
    attr = m.color_attributes.new(name='Stone',type='BYTE_COLOR',domain='POINT')
    for i,(_,rgb,nx) in enumerate(chunk):
        for j in range(3):
            attr.data[3*i+j].color_srgb = [v/255 for v in rgb]+[1]
    material = bpy.data.materials.new(name)
    material.use_nodes=True
    nodes = material.node_tree.nodes
    node = nodes.new('ShaderNodeVertexColor')
    node.layer_name='Stone'
    material.node_tree.links.new(node.outputs['Color'],nodes.get('Principled BSDF').inputs['Base Color'])
    m.materials.append(material)

# The drawing order is back to front, so the mobile renderer needs no depth buffer.
for layer,(depth,peaks,rock) in enumerate([
    (51,[(-.55,.14),(-.34,.08),(-.23,.157),(-.14,.107),(-.04,.137),(.1,.06),(.22,.14),(.5,.08)],['8da6bf','9cb3c8','748faa']),
    (32,[(-.5,.06),(-.32,.105),(-.24,.074),(-.14,.11),(-.074,.194),(-.032,.148),(.008,.168),(.09,.09),(.156,.132),(.27,.04),(.4,.16)],['567896','6689a2','496988']),
    (20,[(-.6,.22),(-.27,.09),(-.21,.118),(-.135,.065),(-.04,.04),(.05,.01),(.15,.076),(.255,.15),(.36,.062),(.6,.14)],['315972','3e6579','487681'])
]):
    start=len(triangles)
    def ridge(x):
        for (a,z),(b,w) in zip(peaks,peaks[1:]):
            if a<=x<=b: return z+(w-z)*(x-a)/(b-a)
        return .12
    rows=[]
    for j in range(6):
        row=[]
        for i in range(-43,44):
            x=i*.016 + rng.uniform(-.006,.006)
            y=depth*(1-j*.052+rng.uniform(-.019,.019))
            h=(ridge(x+.007*j)+rng.uniform(-.013,.013))*(1-j/5)
            row.append((x*y,y,max(0,h*y+1.35*(1-j/5))))
        if j:
            for i in range(86):
                a,b=rows[-1][i:i+2];c,d=row[i:i+2]
                for tri in ([(a,b,c),(c,b,d)] if rng.random()<.5 else [(a,b,d),(a,d,c)]):
                    altitude=sum((p[2]-1.35)/p[1] for p in tri)/3
                    snow=layer<2 and altitude > .082+layer*.014+rng.uniform(-.023,.022)
                    tint=rng.choice(['fbf2de','d7e4ec','b6cfe3','f2f6f8'] if snow else rock)
                    face(*tri,tint)
        rows.append(row)
    finish(['Glacial divide','Granite summit','Blue foothills'][layer],start)

for side in [-1,1]:
    start=len(triangles)
    for j in range(3):
        y=13-j*2.6
        tip=(.038+.058*j+(.034 if side<0 else 0))
        def bank(x):
            return min(1.74, (x-tip)*5.3)+.05+.13*math.sin(x*54+j)
        for i in range(32):
            x=tip+i*.02
            a=(side*x*y,y,0); b=(side*(x+.02)*y,y,0)
            c=(a[0],y,bank(x)); d=(b[0],y,bank(x+.02))
            for tri in [(a,b,c),(b,c,d)]: face(*tri,['224b53','163943','112e36'][j])
        for i in range(96):
            x=tip+.006+i*.0068
            base=max(.02,bank(x)-.16)
            h=rng.uniform(.18,.82)*min(1,(x-tip)*14)
            w=h*rng.uniform(.13,.26)
            pos=side*x*y
            tint=rng.choice([['2e6062','1f5355'],['123b42','19454a'],['0a2936','0f333a']][j])
            for dy in (0,.32):
                face((pos-w*(1-dy),y-.02,base+dy*h),(pos+w*(1-dy),y-.02,base+dy*h),
                     (pos,y-.05,base+(.72+dy)*h),tint)
    finish('Western pines' if side<0 else 'Eastern pines',start)

# Quantized, preordered triangles for the cross-platform canvas (centimetres, sRGB, normal X).
with (out/'alpine.terrain').open('wb') as f:
    f.write(b'ALP1')
    for points,rgb,nx in triangles:
        for p in points: f.write(struct.pack('<hhh',*(round(v*100) for v in p)))
        f.write(struct.pack('<BBBb',*rgb,round(127*nx)))
bpy.ops.mesh.primitive_plane_add(size=160,location=(0,0,-.02))
water=bpy.context.object
water.name='Lake • animated in app'
mat=bpy.data.materials.new('Glacial water')
mat.diffuse_color=(.035,.23,.27,1)
water.data.materials.append(mat)
bpy.ops.object.light_add(type='SUN',rotation=(.45,-.9,-.6))
bpy.context.object.data.energy=3
bpy.ops.object.camera_add(location=(0,0,1.35),rotation=(math.pi/2,0,0))
scene.camera=bpy.context.object
scene.camera.data.lens=43
scene.camera.data.shift_y=-.06
scene.world=bpy.data.worlds.new('Mountain air')
scene.world.color=(.48,.73,.92)
scene.render.resolution_x=1000
scene.render.resolution_y=1280
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Prayer-Lake.blend'))
bpy.ops.export_scene.gltf(filepath=str(out/'Prayer-Lake.glb'),export_format='GLB',export_cameras=True,export_lights=True)
print(len(triangles),'faces')
