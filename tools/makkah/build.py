"""Generate the illustrative, animated Makkah layout and shared mobile instance list.
Run blender -b -t 2 -P tools/makkah/build.py -- /absolute/output/directory
"""
import bpy, math, random, sys
from mathutils import Vector
from pathlib import Path
out=Path(sys.argv[sys.argv.index('--')+1])
out.mkdir(parents=True,exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene=bpy.context.scene
rng=random.Random(630)
rows=[]
palette={}
def material(name,colour):
    if name not in palette:
        m=bpy.data.materials.new(name)
        m.diffuse_color=(*colour,1)
        palette[name]=m
    return palette[name]

def add(kind,x,y,w,d,h,start,shade):
    rows.append(','.join(str(v if isinstance(v,str) else round(v,3)) for v in (kind,x,y,w,d,h,start,shade)))
    def animate(ob,birth):
        ob.name=kind
        ob.scale.z=.001
        ob.keyframe_insert('scale',index=2,frame=round(birth*24)+1)
        ob.scale.z=1
        ob.keyframe_insert('scale',index=2,frame=round((birth+1.8)*24)+1)
    bpy.ops.mesh.primitive_cube_add(size=1,location=(x,y,0))
    ob=bpy.context.object
    for v in ob.data.vertices:
        v.co.x*=w;v.co.y*=d;v.co.z=(v.co.z+.5)*h
    ob.data.materials.append(material('Kaaba',(.03,.025,.024)) if kind=='K' else
        material('Limestone'+str(shade),(.52+.058*shade,.32+.054*shade,.17+.045*shade)))
    animate(ob,start)
    if kind in ('A','T','G'):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=10,ring_count=6,radius=w*.42,location=(x,y,0))
        cap=bpy.context.object
        for v in cap.data.vertices: v.co.z+=h
        cap.data.materials.append(material('Lead',(.24,.32,.34)))
        animate(cap,16.8 if kind=='A' else start)
add('K',0,0,16,14,16,1.2,0)
# Leave four paths open through the settlement.
for i in range(-11,12):
    for j in range(-11,12):
        if not i or not j or max(abs(i),abs(j))<=5 or math.hypot(i,j)>11.4 or rng.random()<.17:continue
        add('H',i*9+rng.uniform(-1.3,1.3),j*9+rng.uniform(-1.3,1.3),rng.uniform(5,8),rng.uniform(5,8),
            rng.uniform(4,12),rng.uniform(5.6,7.2) if max(abs(i),abs(j))<=7 else rng.uniform(6,18),rng.randrange(5))
for k in range(4):
    for i in range(12):
        x,y=-36+6*i,36
        for _ in range(k):x,y=-y,x
        add('A',x,y,6,6,7,11.6+(i/12)*.82,4)
    add('T',42*(-1 if k<2 else 1),42*(-1 if k%2 else 1),4,4,26,16.1+k*.4,4)
# Temporary inner settlement, displaced when the arcades expand.
for i in range(24):
    if i % 6 == 0: continue
    a = math.tau * i/24
    radius = rng.uniform(31,37)
    add('V', math.cos(a)*radius, math.sin(a)*radius, rng.uniform(4,7),
        rng.uniform(5,7), rng.uniform(3,7), rng.uniform(5.4,6.9), rng.randrange(5))
    house = bpy.context.object
    house.keyframe_insert('scale', index=2, frame=264)
    house.scale.z=.001
    house.keyframe_insert('scale', index=2, frame=302)
# Main tower with stepped wings and perimeter blocks beyond the sanctuary.
add('C',66,-80,18,18,93,26.45,0)
for side in (-1,1):
    for step in (1,2):
        add('W',66+side*step*11,-80+side*step*9,13,13,59-step*9,25+step*.55,0)
for i in range(84):
    angle=i*2.4
    radius=106+rng.uniform(0,60)
    add('W',radius*math.cos(angle),radius*math.sin(angle),rng.uniform(7,14),
        rng.uniform(8,16),rng.uniform(12,38),rng.uniform(23,32),0)
# Buildings beyond the old core follow lanes radiating from the sanctuary.
# Export the same coordinates to the interactive renderer.
for ring, count in enumerate((61, 73, 83, 97)):
    for j in range(count):
        a=math.tau*(j+rng.uniform(-.18,.18))/count
        if abs(math.sin(a*2)) < .075: continue
        r=111+ring*13+rng.uniform(-1.4,1.4)
        x,y=r*math.cos(a),r*math.sin(a)
        if math.hypot(x-66,y+80)<30: continue
        add('D',x,y,rng.uniform(7,10),rng.uniform(7,10),rng.uniform(5,14),
            7.2+ring*.91+rng.random()*2, rng.randrange(5))

# The second enclosure grows outside the Ottoman portico.
for k in range(4):
    for j in range(16):
        x,y=-48+6*j,48
        for _ in range(k): x,y=-y,x
        add('G',x,y,6,6,8,16.55+j*.035,3)
    for side in (-1,1):
        x,y=side*29,64
        for _ in range(k): x,y=-y,x
        add('T',x,y,3.4,3.4,31,23.3+k*.22,4)
(out/'makkah.city').write_text('\n'.join(rows))
bpy.ops.object.light_add(type='SUN',rotation=(.5,-.6,-.3))
bpy.context.object.data.energy=3
bpy.ops.object.camera_add()
cam=scene.camera=bpy.context.object
cam.data.type='ORTHO'
scene.render.fps=24
scene.frame_end=973
# Seconds, revolutions, elevation, pixels per metre at the reference tile height.
shots=[(0,.035,.41,1.18),(2,.07,.43,2.2),(5,.104,.46,6.1),
       (10,.126,.50,5.15),(11.5,.129,.51,5.05),(14,.137,.62,2.95),
       (16,.144,.64,2.92),(19.5,.17,.555,3.42),(22,.176,.564,3.32),
       (24,.196,.67,2.32),(26,.257,.59,2.12),(28.5,.389,.46,2.02),
       (30,.393,.46,2.05),(31.8,.483,.52,1.96),
       (34.5,.60,.77,1.43),(37,.665,.74,1.36),(40.5,.724,.60,1.68)]
for seconds,turn,tilt,scale in shots:
    frame=round(seconds*24)+1
    a=math.tau*turn
    cam.location=Vector((-math.sin(a)*math.cos(tilt),-math.cos(a)*math.cos(tilt),math.sin(tilt)))*310
    cam.rotation_euler=(-cam.location).to_track_quat('-Z','Y').to_euler()
    cam.rotation_euler.z=-a
    cam.data.ortho_scale=500/scale
    cam.keyframe_insert('location',frame=frame)
    cam.keyframe_insert('rotation_euler',frame=frame)
    cam.data.keyframe_insert('ortho_scale',frame=frame)
track=[]
for frame in range(1,scene.frame_end+1):
    scene.frame_set(frame)
    track.append(f"{-cam.rotation_euler.z/math.tau:.6f},{math.pi/2-cam.rotation_euler.x:.6f},{500/cam.data.ortho_scale:.5f}")
(out/'makkah.camera').write_text('\n'.join(track))
scene.frame_set(470)
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Makkah-City.blend'),compress=True)
