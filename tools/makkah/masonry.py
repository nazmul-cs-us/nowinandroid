"""Blender 4.3: blender -b -t 2 -P tools/makkah/masonry.py -- /absolute/output
Orthographic stone relief for the timber-roofed phase of the Makkah timeline.
"""
import bpy
import random
import sys
from pathlib import Path

out = Path(sys.argv[sys.argv.index("--") + 1])
out.mkdir(exist_ok=True, parents=True)
bpy.ops.wm.read_factory_settings(use_empty=True)
scene = bpy.context.scene
scene.render.engine = "CYCLES"
scene.cycles.samples = 10
scene.cycles.max_bounces = 2
scene.cycles.use_denoising = False
scene.render.resolution_x = scene.render.resolution_y = 768
scene.render.resolution_percentage = 100
scene.render.image_settings.color_mode = 'RGB'
scene.view_settings.view_transform = 'AgX'
scene.world = bpy.data.worlds.new("Desert bounce")
scene.world.color = (.46, .38, .29)
rng = random.Random(630)
verts, faces, colors = [], [], []

def block(x, y, w, h, depth, tint):
    start = len(verts)
    for z in (-.14, depth):
        for a, b in ((0,0), (1,0), (1,1), (0,1)):
            verts.append((x + a*w + rng.uniform(-.024,.024),
                          y + b*h + rng.uniform(-.025,.025), z + rng.uniform(-.03,.03)))
    for face in ((3,2,1,0), (4,5,6,7), (0,1,5,4), (1,2,6,5), (2,3,7,6), (3,0,4,7)):
        faces.append(tuple(start+i for i in face))
        colors.append(tint)

block(-10,-10,20,20,-.09,0)
for row in range(31):
    x = -9 + rng.random()*.65
    while x < 8.2:
        w = rng.uniform(.43,1.15)
        block(x, -8.27 + row*.55, w-.013, .54, rng.uniform(.03,.14), rng.randrange(1,9))
        x += w
mesh = bpy.data.meshes.new("Irregular ashlar")
mesh.from_pydata(verts, [], faces)
wall = bpy.data.objects.new("Masonry", mesh)
scene.collection.objects.link(wall)
bevel = wall.modifiers.new("Worn edges", 'BEVEL')
bevel.width = .054
bevel.segments = 2
for i in range(9):
    mat = bpy.data.materials.new("Stone %d" % i)
    mat.use_nodes = True
    nodes, link = mat.node_tree.nodes, mat.node_tree.links.new
    shader = nodes.get("Principled BSDF")
    noise = nodes.new("ShaderNodeTexNoise")
    noise.inputs["Scale"].default_value = 84
    noise.inputs["Detail"].default_value = 5
    ramp = nodes.new("ShaderNodeValToRGB")
    factor = .5 + i*.065
    for key, value, col in zip(ramp.color_ramp.elements, [.31,.69], [(.18,.077,.029),(.83,.56,.32)]):
        key.position = value
        key.color = (*[v * factor for v in col], 1)
    bump = nodes.new("ShaderNodeBump")
    bump.inputs["Strength"].default_value = .57
    bump.inputs["Distance"].default_value = .085
    link(noise.outputs["Fac"], ramp.inputs[0])
    link(ramp.outputs[0], shader.inputs["Base Color"])
    link(noise.outputs["Fac"], bump.inputs["Height"])
    link(bump.outputs[0], shader.inputs["Normal"])
    mesh.materials.append(mat)
for face, i in zip(mesh.polygons, colors):
    face.material_index = i
bpy.ops.object.light_add(type='SUN', rotation=(-.91,.53,0))
bpy.context.object.data.energy = 8
bpy.context.object.data.angle = .16
bpy.ops.object.camera_add(location=(0,0,12))
scene.camera = bpy.context.object
scene.camera.data.type = 'ORTHO'
scene.camera.data.ortho_scale = 16
scene.render.filepath = str(out / "makkah-stone.png")
bpy.ops.render.render(write_still=True)
