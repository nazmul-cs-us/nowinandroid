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

def face(a,b,c,tint, relight=1.0):
    points = [Vector(p) for p in (a,b,c)]
    n = (points[1]-points[0]).cross(points[2]-points[0]).normalized()
    if n.y > 0:
        points.reverse()
        n.negate()
    triangles.append((points, color(tint), n.x * relight))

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
# Broken ridgelines in projected space. Keep the high point just below the
# compass hint. Each ridge has its own depth so the passes open during a pan.
def mix(a, b, t):
    t = max(0, min(1, t))
    return bytes(round(x+(y-x)*t) for x,y in zip(color(a), color(b))).hex()

def profile(peaks, x):
    for (a,z),(b,w) in zip(peaks, peaks[1:]):
        if a <= x <= b:
            return z+(w-z)*(x-a)/(b-a)
    return peaks[0 if x < peaks[0][0] else -1][1]

def crags(x):
    return (.006*math.sin(126*x)+.004*math.sin(251*x+.7)
            +.003*math.sin(419*x)+.002*math.cos(619*x))

ranges = [
    ('Glacial divide', 51, [(-.62,.12),(-.43,.18),(-.31,.109),(-.25,.16),
        (-.213,.135),(-.17,.146),(-.045,.064),(.135,.12),(.205,.17),
        (.25,.145),(.29,.18),(.36,.097),(.52,.16),(.65,.095)]),
    ('Granite summit', 32, [(-.62,.09),(-.36,.067),(-.26,.106),(-.215,.093),
        (-.125,.16),(-.097,.157),(-.082,.193),(-.067,.202),(-.04,.191),(-.019,.192),(.003,.168),
        (.038,.143),(.063,.165),(.096,.149),(.118,.111),(.25,.055),(.62,.10)]),
    ('Moraine', 23, [(-.64,.135),(-.34,.156),(-.27,.095),(-.16,.072),
        (-.08,.031),(.028,.067),(.075,.069),(.25,.123),(.34,.115),(.6,.17)]),
    ('Blue foothills', 18, [(-.62,.15),(-.41,.132),(-.34,.098),(-.285,.098),
        (-.18,.049),(-.1,.045),(.015,.004),(.19,.05),(.37,.118),(.63,.145)])
]
for layer,(name,depth,peaks) in enumerate(ranges):
    start = len(triangles)
    # Follow the same rock ribs from summit to scree. The snowy gullies
    # taper into blue atmospheric haze at the foot of the mountain.
    cols, steps = [(180,4),(260,9),(140,2),(140,2)][layer]
    rows = []
    for j in range(steps+1):
        row = []
        t = j/steps
        y = depth*(1-.14*t)
        for i in range(cols+1):
            u = 1.3*(i/cols-.5)
            drift = .084*math.tanh((u+.045)*22) + .009*math.sin(49*u)
            drift += .032*math.sin(6*t+9*u)
            x = u + t*drift + rng.uniform(-.0009,.0009)
            crest = profile(peaks,u) + crags(u+layer)*(.6 if layer>=2 else 1)
            z = (1.35+depth*crest)*(1-t)
            if layer < 2:
                z += depth*.013*math.sin(t*math.pi)*math.cos(73*u+9*t)
            row.append((x*y, y, z))
        if j:
            for i in range(cols):
                a,b = rows[-1][i:i+2]
                c,d = row[i:i+2]
                u = 1.3*((i+.5)/cols-.5)
                # Broad sun-facing planes and fine rock flutes share one light.
                slope = (profile(peaks,u+.009)-profile(peaks,u-.009))/.018
                flute = math.sin(185*u)+.55*math.cos(420*u)
                light = .47+.39*slope+.21*flute
                for tri in [(a,b,c),(c,b,d)]:
                    h = sum((p[2]-1.35)/p[1] for p in tri)/3
                    if layer < 2:
                        lit = light+rng.uniform(-.08,.08)
                        snow = h > .114+.023*flute+.017*math.sin(91*u+8*t)-.027*lit
                        tint = mix('809fbc','fff5e5',lit) if snow else mix('374e70','cd9981',lit)
                        tint = mix(tint,'bdd6df',(.49 if layer==0 else .035)+.74*t*t)
                    else:
                        tint = mix('7797ae','b5ced4',t) if layer==2 else mix('426c84','85adbb',t)
                    # Distant haze diffuses the moving sun, particularly on
                    # the low forested slopes below the snow line.
                    face(*tri, tint, (.25, .52, .06, .06)[layer])
        rows.append(row)
    finish(name,start)

for side in [-1,1]:
    start=len(triangles)
    for j in range(3):
        y=13-j*2.6
        tip=(.038+.058*j+(.034 if side<0 else 0))
        def bank(x):
            return min(1.64, (x-tip)*4.5)+.04+.07*math.sin(x*39+j)
        for i in range(32):
            x=tip+i*.02
            a=(side*x*y,y,0); b=(side*(x+.02)*y,y,0)
            c=(a[0],y,bank(x)); d=(b[0],y,bank(x+.02))
            for tri in [(a,b,c),(b,c,d)]: face(*tri,['224b53','163943','112e36'][j])
        for i in range(96):
            x=tip+.006+i*.0068
            base=max(.02,bank(x)-.16)
            h=rng.uniform(.09,.52)*min(1,(x-tip)*14)
            w=h*rng.uniform(.10,.19)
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
