"""Blender 4.3: blender -b -t 2 -P tools/makkah/valley.py -- /absolute/output
Bake the distant relief separately from the interactive sanctuary and skyline.
"""
from math import sin, cos, exp, hypot, tau, pi, atan2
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
scene.cycles.samples = 3
scene.cycles.max_bounces = 2
scene.cycles.use_denoising = False
scene.render.resolution_x = 4096
scene.render.resolution_y = 960
scene.render.resolution_percentage = 100
scene.render.film_transparent = True
scene.render.image_settings.file_format = 'PNG'
scene.render.image_settings.color_mode = 'RGBA'
scene.world = bpy.data.worlds.new('Skylight')
scene.world.use_nodes = True
scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.39,.45,.56,1)
scene.view_settings.look = 'AgX - Medium High Contrast'
bpy.ops.object.light_add(type='SUN', rotation=(.23,1.09,-.41))
sun = bpy.context.object.data
sun.energy = 7.4
sun.angle = .085
sun.color = (1,.79,.55)
bpy.ops.object.camera_add(location=(0,-140,82))
camera = scene.camera = bpy.context.object
# Level panoramic camera. The image center looks along the original wadi.
camera.rotation_euler = (pi/2, 0, 0)
camera.data.type = 'PANO'
camera.data.panorama_type = 'EQUIRECTANGULAR'
camera.data.latitude_max = .47
camera.data.latitude_min = -1.01
camera.data.clip_end = 1600

def stone(name, low, high):
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    link = mat.node_tree.links.new
    bs = nodes['Principled BSDF']
    bs.inputs['Roughness'].default_value = .92
    tex = nodes.new('ShaderNodeTexNoise')
    tex.inputs['Scale'].default_value = .085 if name == 'Weathered granite' else .56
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
    bump.inputs['Strength'].default_value = .42
    bump.inputs['Distance'].default_value = .32
    link(tex.outputs[0],bump.inputs['Height'])
    link(bump.outputs[0],bs.inputs['Normal'])
    # Dust softens the far ranges, preserving deep shadows in nearby gullies.
    depth = nodes.new('ShaderNodeCameraData')
    haze = nodes.new('ShaderNodeMapRange')
    haze.inputs['From Min'].default_value = 305
    haze.inputs['From Max'].default_value = 1010
    haze.inputs['To Max'].default_value = .72
    link(depth.outputs['View Distance'], haze.inputs[0])
    air = nodes.new('ShaderNodeEmission')
    air.inputs[0].default_value = (.64,.63,.65,1)
    mix = nodes.new('ShaderNodeMixShader')
    link(haze.outputs[0], mix.inputs[0])
    link(bs.outputs[0], mix.inputs[1])
    link(air.outputs[0], mix.inputs[2])
    link(mix.outputs[0], nodes['Material Output'].inputs['Surface'])
    return mat


rock = stone('Weathered granite', (.042,.031,.029), (.32,.21,.139))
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
    radius = hypot(x, y+140)
    mountain = 0.
    if radius > 236:
        # Three overlapping ranges. Broad shoulders and broken spurs face
        # into the basin. The highest peaks sit behind the lower passes.
        a = atan2(x, y+140)
        warp = noise.noise(Vector((x*.006, y*.006, 7.1)))
        shift = 31*warp + 13*noise.noise(p*.75)
        def range_profile(center, spread):
            d = abs(radius - center + shift) / spread
            return max(0., 1.-d)**1.35
        front = range_profile(374 + 42*sin(4*a+.3) + 28*cos(9*a), 138)
        middle = range_profile(575 + 66*cos(5*a-1) + 25*sin(11*a), 193)
        back = range_profile(843 + 52*sin(7*a), 199)
        shoulder = 57 + 29*sin(6*a+.36) + 21*cos(13*a) + 14*warp
        crest = 119 + 42*cos(5*a+1) + 28*sin(12*a) + 32*warp
        summit = 189 + 43*sin(4*a-.7) + 25*cos(14*a) + 29*warp
        # Keep the winding wadi visible between the closer ridges.
        pass_gap = 1 - .88*exp(-(a/.165)**2)
        mass = max(front*shoulder*pass_gap, middle*crest, back*summit)
        # Narrow drainage cuts follow the fall line down to the alluvial fans.
        cuts = noise.ridged_multi_fractal(Vector((x*.011, y*.011, 1.7)), 1.08, 2.13, 6, 1, 2)
        detail = .74*ridge(x,y) + 9*cuts - 15
        mountain = smooth((radius-236)/86)*max(0.,mass + smooth(mass/35)*detail)
    z = mountain + radius*.016 + 2.15*noise.noise(p*2) + .36*rough + .95*noise.noise(p*3)
    z -= 1.65*(1-smooth((bank-4)/2)) + .32*(1-smooth((bank-8)/1.3))
    z -= .42*(1-smooth(braid/1.65)) * (1-smooth(bank/7))
    z += .24*noise.noise(p*16)
    return z, bank, mountain


verts, faces, materials = [], [], []
# A closed mesh so the two ends of the panorama share the same geometry.
cols = 1920
for j in range(460):
    radius = 33 + 1.05*j + .00345*j*j
    for i in range(cols):
        a = tau*i/cols
        x, y = radius*sin(a), radius*cos(a)-140
        z, bank, mountain = relief(x, y)
        verts.append((x,y,z))
        if j:
            k = j*cols+i
            n = j*cols+(i+1)%cols
            faces.append((k-cols,n-cols,n,k))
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
    f.use_smooth = True

# Broken fragments with irregular crowns and partly buried bases.
verts, faces = [], []
for _ in range(59000):
    a = rng.uniform(-pi, pi)
    r = rng.uniform(46, 326)
    x, y = r*sin(a), r*cos(a)-140
    if rng.random() < .14:
        x = channel(y)+rng.choice((-1,1))*rng.uniform(2,10)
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

# Make the channel open out into the encampment, with a steep shoulder
# beside each pass and a continuous apron of rubble below it.
for name in ('West bank', 'East bank'):
    mesh = bpy.data.objects[name].data
    for v in mesh.vertices:
        x, y, z = v.co
        side = 1 if x > 0 else -1
        near = max(0, min(1, (205-y)/238))
        v.co.x += side * (near*near*58 + 6*sin(.033*y))
        v.co.z += (12 if side < 0 else 17)*exp(-((y-40)/54)**2)*min(1, (v.index%300)/88)
        v.co.z -= 26*max(0, min(1,(y-170)/90))
    mesh.update()

bpy.ops.wm.save_as_mainfile(filepath=str(out/'Valley.blend'),compress=True)
for bank in banks:
    bank.hide_render = True
scene.render.filepath = str(out/'makkah-valley.png')
bpy.ops.render.render(write_still=True)
for bank in banks:
    bank.hide_render = False
# Only clip the buried rock. Using the whole mountain range as a holdout
# cuts silhouettes out of the banks when the camera moves past the valley.
floor.hide_render = True
boulders.hide_render = True
bpy.ops.mesh.primitive_plane_add(size=2000, location=(0, 0, -1))
bpy.context.object.is_holdout = True
# Feather the low scree into the projected gravel, including the inner
# edges of the pass that are higher in the frame than the near slopes.
for mat in bpy.data.objects['West bank'].data.materials:
    nodes = mat.node_tree.nodes
    link = mat.node_tree.links.new
    output = next(node for node in nodes if node.type == 'OUTPUT_MATERIAL')
    surface = output.inputs['Surface']
    original = surface.links[0].from_socket
    axes = nodes.new('ShaderNodeSeparateXYZ')
    link(nodes.new('ShaderNodeNewGeometry').outputs['Position'], axes.inputs[0])
    fade = nodes.new('ShaderNodeMapRange')
    fade.inputs['From Min'].default_value = 1
    fade.inputs['From Max'].default_value = 24
    fade.interpolation_type = 'SMOOTHSTEP'
    link(axes.outputs['Z'], fade.inputs[0])
    blend = nodes.new('ShaderNodeMixShader')
    link(fade.outputs[0], blend.inputs[0])
    link(nodes.new('ShaderNodeBsdfTransparent').outputs[0], blend.inputs[1])
    link(original, blend.inputs[2])
    link(blend.outputs[0], surface)
scene.render.filepath = str(out/'makkah-banks.png')
bpy.ops.render.render(write_still=True)
