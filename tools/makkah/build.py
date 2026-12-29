"""Generate the illustrative, animated Makkah blockout and shared mobile instance list.
Run blender -b -t 2 -P tools/makkah/build.py -- /absolute/output/directory
"""
import bpy, math, random, sys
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
    if kind in ('A','T'):
        bpy.ops.mesh.primitive_uv_sphere_add(segments=10,ring_count=6,radius=w*.42,location=(x,y,0))
        cap=bpy.context.object
        for v in cap.data.vertices: v.co.z+=h
        cap.data.materials.append(material('Lead',(.24,.32,.34)))
        animate(cap,13.8 if kind=='A' else start)
add('K',0,0,16,14,16,0,0)
# Leave four paths open through the settlement.
for i in range(-11,12):
    for j in range(-11,12):
        if not i or not j or max(abs(i),abs(j))<=5 or math.hypot(i,j)>11.4 or rng.random()<.17:continue
        add('H',i*9+rng.uniform(-.6,.6),j*9+rng.uniform(-.6,.6),rng.uniform(5,8),rng.uniform(5,8),
            rng.uniform(4,12),rng.uniform(2.2,4.1) if max(abs(i),abs(j))<=7 else rng.uniform(5,15),rng.randrange(5))
for k in range(4):
    for i in range(12):
        x,y=-36+6*i,36
        for _ in range(k):x,y=-y,x
        add('A',x,y,6,6,7,8+(i/12)*1.9,4)
    add('T',42*(-1 if k<2 else 1),42*(-1 if k%2 else 1),4,4,26,14+k*.6,4)
(out/'makkah.city').write_text('\n'.join(rows))
bpy.ops.object.light_add(type='SUN',rotation=(.5,-.6,-.3))
bpy.context.object.data.energy=3
bpy.ops.object.camera_add(location=(105,-155,114))
cam=scene.camera=bpy.context.object
cam.rotation_euler=(-cam.location).to_track_quat('-Z','Y').to_euler()
scene.frame_end=480
scene.frame_set(480)
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Makkah-City.blend'))
bpy.ops.export_scene.gltf(filepath=str(out/'Makkah-City.glb'),export_format='GLB',export_cameras=True,export_lights=True,export_force_sampling=False)
