"""Blender 4.3: blender -b -t 2 -P tools/makkah/valley.py -- /absolute/output
Bake the distant relief separately from the interactive sanctuary and skyline.
"""
from math import sin, cos, exp, hypot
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
scene.cycles.samples = 5
scene.cycles.max_bounces = 2
scene.cycles.use_denoising = False
scene.render.resolution_x = 1440
scene.render.resolution_y = 1280
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.use_nodes = True
scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.33,.385,.46,1)
scene.view_settings.look = 'AgX - Medium High Contrast'
bpy.ops.object.light_add(type='SUN', rotation=(.12,1.01,-.13))
sun = bpy.context.object.data
sun.energy = 7.4
sun.angle = .04
sun.color = (1,.81,.6)
bpy.ops.object.camera_add(location=(0,-140,82))
camera = scene.camera = bpy.context.object
camera.rotation_euler = Vector((0,140,-20)).to_track_quat('-Z','Y').to_euler()
camera.data.lens = 32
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
    # Dust softens the far ranges, preserving deep shadows in nearby gullies.
    depth = nodes.new('ShaderNodeCameraData')
    haze = nodes.new('ShaderNodeMapRange')
    haze.inputs['From Min'].default_value = 270
    haze.inputs['From Max'].default_value = 890
    haze.inputs['To Max'].default_value = .65
    link(depth.outputs['View Z Depth'], haze.inputs[0])
    air = nodes.new('ShaderNodeEmission')
    air.inputs[0].default_value = (.67,.62,.57,1)
    mix = nodes.new('ShaderNodeMixShader')
    link(haze.outputs[0], mix.inputs[0])
    link(bs.outputs[0], mix.inputs[1])
    link(air.outputs[0], mix.inputs[2])
    link(mix.outputs[0], nodes['Material Output'].inputs['Surface'])
    return mat


rock = stone('Weathered granite', (.015,.014,.015), (.175,.145,.125))
sand = stone('Alluvial fan', (.135,.09,.048), (.49,.33,.19))
gravel = stone('Dry gravel bed', (.12,.09,.065), (.41,.31,.21))
scree = stone('Broken shale', (.068,.047,.032), (.39,.30,.19))


def smooth(x):
    a = min(1., max(0., x))
    return a*a*(3-2*a)


def channel(y):
    # A broad bend enters at lower right, then doubles back around the terrace.
    return 17*cos((y-93)*.055) + 7*sin(y*.039) + 1.8*sin(.17*y)


def ridge(x, y):
    p = Vector((x*.015, y*.012, 3.7))
    r = noise.ridged_multi_fractal(p, 1.04, 2.11, 7, 1, 2)
    cracks = noise.ridged_multi_fractal(Vector((x*.065+y*.017, y*.048, .58)), 1.1, 2, 5, 1, 2)
    return 14*r + 5*cracks + 2*noise.noise(p*9)


def relief(x, y):
    p = Vector((x*.018, y*.014, 3.7))
    rough = noise.noise(p*6)
    lateral = x - channel(y) + 1.35*rough
    width = 5.8 + 1.45*sin(y*.137) + .75*sin(y*.317)
    bank = abs(lateral)*4.7/width
    braid = abs(lateral + 3.4*sin(.18*y) + 1.7*rough)
    # An uninterrupted plain extends under the two nearer mountain meshes.
    # The high ranges start beyond the furthest street.
    mountain = 0.
    if y > 145:
        peaks = 0.
        for px, py, height, width in spurs:
            peaks += height * exp(-((x-px)**2 + .68*(y-py)**2)/(width*width))
        # Long diagonal fans open a sight line through the pass. The village
        # stops short of the nearest toe, even at the outer edges of the frame.
        edge = 155 + 105*exp(-((x-8)/67)**2) + 14*sin(x*.038) + 16*noise.noise(p*2)
        pass_gap = smooth((abs(x - 24*sin(y*.021)) + (y-435)*.42 + 18)/98)
        mountain = smooth((y-edge)/164) * (.25 + .75*pass_gap) * (peaks + ridge(x,y)*1.34)
    z = mountain + max(y,0)*.022 + 2.15*noise.noise(p*2) + .36*rough + .95*noise.noise(p*3)
    z -= 1.65*(1-smooth((bank-4)/2)) + .32*(1-smooth((bank-8)/1.3))
    z -= .42*(1-smooth(braid/1.65)) * (1-smooth(bank/7))
    z += .24*noise.noise(p*16)
    return z, bank, mountain


spurs = [(-114,345,95,64), (132,412,80,72), (-255,391,60,78),
         (248,345,62,71), (36,585,72,115)]
verts, faces, materials = [], [], []
# Increase vertex spacing with distance from the camera.
cols = 641
for j in range(820):
    y = -54 + j*.26 + .00086*j*j
    for i in range(cols):
        x = (i-cols//2)*(.285 + .00023*j + .00000155*j*j)
        z, bank, mountain = relief(x, y)
        verts.append((x,y,z))
        if i and j:
            k = len(verts)-1
            faces.append((k-cols-1,k-cols,k,k-1))
            materials.append(0 if mountain>6+rng.random()*3 else
                             3 if mountain>1+rng.random()*3 else
                             2 if bank < 4.7+rng.random() else 1)
mesh = bpy.data.meshes.new('Wadi')
mesh.from_pydata(verts,[],faces)
mesh.update()
obj = bpy.data.objects.new('Valley and mountain passes',mesh)
scene.collection.objects.link(obj)
for mat in (rock, sand, gravel, scree):
    mesh.materials.append(mat)
mesh.polygons.foreach_set("material_index", materials)
for f in mesh.polygons:
    f.use_smooth = f.material_index in (1,2)

# Broken fragments with irregular crowns and partly buried bases.
verts, faces = [], []
for _ in range(33000):
    y = rng.uniform(-40,242)
    x = rng.uniform(-124,124) if rng.random()<.7 else channel(y)+rng.choice((-1,1))*rng.uniform(2,10)
    if hypot(x, y-84) < 12:
        continue
    z, bank, mountain = relief(x, y)
    if mountain > 4:
        continue
    r = (.045+rng.random()**6*1.15) * (.48 if bank<4 else 1.)
    k = len(verts)
    a = rng.random()*6.28
    for j in range(5):
        t = a+j*1.257
        verts.append((x+cos(t)*r, y+sin(t)*r*.75, z-r*.26))
    for j in range(5):
        t = a+j*1.257+.3
        verts.append((x+cos(t)*r*.6, y+sin(t)*r*.42, z+r*rng.uniform(.25,.82)))
        n = (j+1)%5
        faces.append((k+j,k+n,k+5+n,k+5+j))
    faces.append(tuple(range(k+5,k+10)))
mesh = bpy.data.meshes.new('Talus')
mesh.from_pydata(verts,[],faces)
mesh.materials.append(rock)
scene.collection.objects.link(bpy.data.objects.new('Boulders',mesh))

# Render the two banks independently of the floor. The holdout trims the
# submerged toes so no rectangular edge travels with a ridge during playback.
floor = obj
boulders = bpy.data.objects['Boulders']
banks = []
for side in (-1, 1):
    verts, faces = [], []
    cols = 300
    for j in range(540):
        y = -42 + j*.79
        edge = (23 + 10*sin(.055*y + side*1.8) + 5*sin(.084*y)
                + .052*y + 9*noise.noise(Vector((side, y*.074, 2.1))))
        for i in range(cols):
            u = i * (.43 + .001*y)
            x = side*(edge+u)
            # Short rocky outcrops alternate with long fans of scree.
            peak = (24*exp(-((y-42*side-79)/27)**2) +
                    40*exp(-((y+43*side-194)/56)**2))
            factor = smooth((u+4)/38)
            z = -9 + smooth(u/23)*10 + factor*(peak + ridge(x,y)*.84)
            z += 2.1*noise.noise(Vector((x*.19,y*.21,2.3)))
            z -= 78*smooth((y-246)/108)
            verts.append((x,y,z))
            if i and j:
                k = len(verts)-1
                face = (k-cols-1,k-cols,k,k-1)
                faces.append(face if side>0 else face[::-1])
    mesh = bpy.data.meshes.new('Flanking ridge')
    mesh.from_pydata(verts, [], faces)
    mesh.update()
    bank = bpy.data.objects.new('West bank' if side<0 else 'East bank', mesh)
    scene.collection.objects.link(bank)
    mesh.materials.append(rock)
    mesh.materials.append(scree)
    for face in mesh.polygons:
        face.material_index = int(face.center.z < 6+rng.random()*4)
    banks.append(bank)

bpy.ops.wm.save_as_mainfile(filepath=str(out/'Valley.blend'),compress=True)
for bank in banks:
    bank.hide_render = True
scene.render.filepath = str(out/'makkah-valley.png')
bpy.ops.render.render(write_still=True)
for bank in banks:
    bank.hide_render = False
floor.is_holdout = True
boulders.hide_render = True
scene.render.filepath = str(out/'makkah-banks.png')
bpy.ops.render.render(write_still=True)
