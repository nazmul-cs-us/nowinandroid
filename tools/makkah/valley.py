"""Blender 4.3: blender -b -t 2 -P tools/makkah/valley.py -- /absolute/output
Bake the distant relief separately from the interactive sanctuary and skyline.
"""
import math
import random
import sys
from pathlib import Path

import bpy
from mathutils import Vector, noise

out = Path(sys.argv[sys.argv.index('--') + 1])
out.mkdir(exist_ok=True, parents=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
rng = random.Random(630)
noise.seed_set(630)
scene.render.engine = 'CYCLES'
scene.cycles.samples = 4
scene.cycles.max_bounces = 2
scene.cycles.use_denoising = False
scene.render.resolution_x = 1190
scene.render.resolution_y = 1020
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.use_nodes = True
scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.45,.58,.8,1)
scene.view_settings.look = 'AgX - Medium High Contrast'
bpy.ops.object.light_add(type='SUN', rotation=(.38,-.96,-.38))
sun = bpy.context.object.data
sun.energy = 6.5
sun.angle = .04
sun.color = (1,.81,.6)
bpy.ops.object.camera_add(location=(0,-140,53))
camera = scene.camera = bpy.context.object
camera.rotation_euler = Vector((0,140,-36)).to_track_quat('-Z','Y').to_euler()
camera.data.lens = 34
camera.data.clip_end = 1600

def stone(name, low, high):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    link = mat.node_tree.links.new
    bs = nodes['Principled BSDF']
    bs.inputs['Roughness'].default_value = .92
    tex = nodes.new('ShaderNodeTexNoise')
    tex.inputs['Scale'].default_value = .56
    tex.inputs['Detail'].default_value = 6
    tex.inputs['Roughness'].default_value = .72
    link(nodes.new('ShaderNodeTexCoord').outputs['Object'],tex.inputs[0])
    ramp = nodes.new('ShaderNodeValToRGB')
    for stop, value, color in zip(ramp.color_ramp.elements, (.28,.72), (low,high)):
        stop.position = value
        stop.color = (*color,1)
    link(tex.outputs[0],ramp.inputs[0])
    link(ramp.outputs[0],bs.inputs['Base Color'])
    bump = nodes.new('ShaderNodeBump')
    bump.inputs['Strength'].default_value = .65
    bump.inputs['Distance'].default_value = .32
    link(tex.outputs[0],bump.inputs['Height'])
    link(bump.outputs[0],bs.inputs['Normal'])
    return mat

rock = stone('Fractured rock',(.054,.031,.022),(.43,.29,.18))
sand = stone('Alluvial sand',(.31,.18,.092),(.65,.45,.26))
def relief(x,y):
    river = 12 * math.sin(y*.031) + 8 * math.sin(y*.054)
    slope = max(0, min(1, (abs(x-river) - 42 + .155*y)/83))
    p = Vector((x*.016,y*.010,3.7))
    ridge = noise.ridged_multi_fractal(p, 1.12, 2.12, 7, 1, 2)
    return max(0,y-180)*.135 + slope * (15 + 22*ridge + 9*math.sin(x*.071+y*.023)) + .42*noise.noise(p*5)

verts, faces = [], []
cols = 441
for j in range(510):
    y = -109 + j*.94 + .00055*j*j
    for i in range(cols):
        x = (i-220) * (.66 + .0023*j)
        verts.append((x,y,relief(x,y)))
        if i and j:
            k = len(verts)-1
            faces.append((k-cols-1,k-cols,k,k-1))
mesh = bpy.data.meshes.new('Wadi')
mesh.from_pydata(verts,[],faces)
mesh.update()
obj = bpy.data.objects.new('Valley and mountain passes',mesh)
scene.collection.objects.link(obj)
mesh.materials.append(rock)
mesh.materials.append(sand)
for f in mesh.polygons:
    f.material_index = int(f.center.z < 1.4 + rng.random()*1.8)
# Scatter rock fragments in a single mesh, away from the sanctuary.
verts, faces = [], []
for _ in range(5300):
    x,y = rng.uniform(-72,72),rng.uniform(-76,140)
    if math.hypot(x,y)<20: continue
    z = relief(x,y)
    r = .09 + rng.random()**5 * 1.2
    k = len(verts)
    verts.extend([(x-r,y,z-.08),(x+.5*r,y-r,z-.08),(x+r,y+r,z-.08),(x,y+.25*r,z+r*.65)])
    faces.extend((k+a,k+b,k+3) for a,b in [(0,1),(1,2),(2,0)])
mesh = bpy.data.meshes.new('Talus')
mesh.from_pydata(verts,[],faces)
mesh.materials.append(rock)
scene.collection.objects.link(bpy.data.objects.new('Boulders',mesh))
scene.render.filepath = str(out/'makkah-valley.png')
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Valley.blend'),compress=True)
bpy.ops.render.render(write_still=True)
