"""Build the Hijaz pass from its reference view and export the orbit mesh."""
from math import atan, cos, exp, pi, sin, tan, tau
from pathlib import Path
import struct
import sys

import bpy
from mathutils import Vector, noise

out = Path(sys.argv[sys.argv.index('--') + 1])
out.mkdir(parents=True, exist_ok=True)
source = Path(__file__).resolve().parents[2] / 'core/images/src/commonMain/composeResources/files/makkah-pass.png'
bpy.ops.wm.read_factory_settings(use_empty=True)
noise.seed_set(630)
scene = bpy.context.scene
COLUMNS, ROWS = 1024, 26
EYE, ORBIT, FOCAL, HORIZON = 82., 28., .68, .37
# Skyline, summit range and foot of each slope. Coordinates measured on
# a 768 x 512 reference. Range in metres is inferred from overlapping spurs.
guide = [
    (0,55,264,380),(20,66,271,369),(32,73,283,359),(43,73,290,354),
    (50,81,300,350),(65,85,322,343),(73,93,336,340),(97,109,360,330),
    (104,111,387,323),(115,138,444,311),(121,137,680,298),
    (134,136,945,289),(144,137,1120,275),(162,132,1250,262),
    (183,131,1320,255),(187,127,1330,253),(202,129,1350,249),
    (211,126,1380,245),(232,125,1420,238),(261,131,1490,233),
    (277,129,1500,228),(309,138,1600,218),(322,140,1530,216),
    (346,135,1220,220),(370,131,990,228),(396,129,915,236),
    (417,132,830,241),(431,134,765,245),(453,111,734,247),
    (471,102,708,251),(487,99,684,254),(500,103,672,258),
    (522,101,660,260),(546,86,634,265),(557,82,626,267),
    (570,73,615,271),(593,70,608,277),(608,69,599,280),
    (622,61,590,282),(633,67,582,285),(650,65,570,293),
    (671,68,555,302),(688,63,540,309),(706,74,525,316),
    (718,74,509,327),(735,88,483,332),(768,95,450,348),
]


def sample(u):
    x = u*768
    for a,b in zip(guide, guide[1:]):
        if x <= b[0]:
            t = (x-a[0])/(b[0]-a[0])
            return [p+(q-p)*t for p,q in zip(a[1:],b[1:])]
    return guide[-1][1:]


def ray(angle):
    # Camera-project the front pass. Continue around the far side with
    # asymmetric spurs using the same rock material, closing at +/- pi.
    edge = atan(.5/FOCAL)
    if abs(angle) <= edge:
        return .5 + FOCAL*tan(angle), 0.
    t = (abs(angle)-edge)/(pi-edge)
    u = abs(1-((2.5*t) % 2))
    return (u if angle > 0 else 1-u), min(1., t*7)


vertices, tex = [], []
for i in range(COLUMNS):
    a = (i/COLUMNS-.5)*tau
    u, hidden = ray(a)
    ridge, distance, toe = sample(u)
    base = Vector((sin(a)*4, cos(a)*4, .4))
    rough = noise.fractal(base*3, 1, 2, 5)
    ridge = (ridge + 3 + 2.6*rough + 5*exp(-((u-.422)/.027)**2))/512
    toe /= 512
    # Recover depth on each ray from the ground intersection and silhouette.
    cosine = cos(atan((u-.5)/FOCAL))
    # Beyond the pictured faces, separate the relief from the texture.
    # Asymmetric saddles and fluted spurs have different heights and widths.
    toe += hidden*(.58+.038*sin(a*5+.8)+.016*cos(a*9)+rough*.012-toe)
    ridge += hidden*(.19+.047*sin(a*7)+.019*cos(a*16)+rough*.031-ridge)
    cosine += hidden*(.925-cosine)
    distance += hidden*(825+180*sin(4*a)+60*rough-distance)
    foot = EYE*FOCAL*1.5/(toe-HORIZON)
    distance = max(foot+38, distance)
    for j in range(ROWS):
        # More samples near the crest and ravines than on the valley floor.
        t = j/16
        if j <= 16:
            v = ridge+(toe-ridge)*t
            cut = noise.ridged_multi_fractal(base*2 + Vector((t, t*.7, t*.5)), 1, 2, 5, 1, 2)
            depth = distance*(1-t) + foot*t
            depth += sin(pi*t)*(distance-foot)*(.075*(cut-1)+.035*rough)
            z = EYE+(HORIZON-v)*depth/(FOCAL*1.5)
            z *= 1 + hidden*(.13*sin(7*a)+.09*cos(11*a)+.09*rough)
            # Offset secondary ribs as they descend. Keep the photographed
            # side registered to the reference camera.
            z += hidden*(1-t)**2 * (14*sin(22*a+2*t)+18*sin(9*a+1)+11*rough)
        elif j <= 23:
            v = toe+(.997-toe)*(j-16)/7
            depth = EYE*FOCAL*1.5/(v-HORIZON)
            z = .6*sin(pi*(j-16)/7)*rough
        else:
            # Extend the gravel apron below the opening camera's field.
            depth = 97 if j == 24 else 68
            v = .935 if j == 24 else .84
            z = 0
        r = depth/cosine
        vertices.append((sin(a)*r, cos(a)*r-ORBIT, z))
        # Break up mirrored markings on the inferred slopes. Vary the
        # texture azimuth with height while preserving the traced skyline.
        edge = atan(.5/FOCAL)
        phase = ((a % tau)-edge)*5/(tau-2*edge)
        # A winding seam follows the gullies rather than the crest normal.
        bend = min(t,1.) * (.14+.06*sin(a*4+t*2)) + .008*rough
        angle_u = abs(1-((phase+bend) % 2))
        side_u = .03 + .93*angle_u
        side_u += (.5-side_u)*.38*max(0.,min(1.,(t-.66)*2.3))
        sample_u = u + hidden*(side_u-u)
        # Leave room for UV interpolation across steep saddles on the reverse.
        crest = (sample(sample_u)[0]+4+12*hidden)/512
        side_v = .24 + .04*sin(a*4) + .04*rough
        side_v += (toe - side_v)*min(1., t)
        if t > 1:
            side_v = v
        sample_v = max(crest,v + hidden*(side_v-v))
        tex.append((sample_u, 1-sample_v))

# Continue over the crest into a closed outer slope in the editable model.
# The app views the ring from inside and needs only the inward faces.
for i in range(COLUMNS):
    x,y,z = vertices[i*ROWS]
    vertices.append((x*1.55, (y+ORBIT)*1.55-ORBIT, 0))
    tex.append((tex[i*ROWS][0], .44))
faces = []
for i in range(COLUMNS):
    k, n = i*ROWS, ((i+1)%COLUMNS)*ROWS
    for j in range(ROWS-1):
        faces.append((k+j, k+j+1, n+j+1, n+j))
    faces.append((k,n,COLUMNS*ROWS+(i+1)%COLUMNS,COLUMNS*ROWS+i))

mesh = bpy.data.meshes.new('Granite escarpments')
mesh.from_pydata(vertices, [], faces)
mesh.update()
uv = mesh.uv_layers.new(name='Rock')
for loop in mesh.loops:
    uv.data[loop.index].uv = tex[loop.vertex_index]
obj = bpy.data.objects.new('Hijaz pass', mesh)
scene.collection.objects.link(obj)
mat = bpy.data.materials.new('Sunlit granite')
mat.use_nodes = True
nodes = mat.node_tree.nodes
texture = nodes.new('ShaderNodeTexImage')
texture.image = bpy.data.images.load(str(source))
texture.image.pack()
emission = nodes.new('ShaderNodeEmission')
mat.node_tree.links.new(texture.outputs[0], emission.inputs[0])
mat.node_tree.links.new(emission.outputs[0], nodes['Material Output'].inputs[0])
mesh.materials.append(mat)
bpy.ops.object.camera_add(location=(0,-ORBIT,EYE), rotation=(pi/2,0,0))
camera = scene.camera = bpy.context.object
camera.data.lens = camera.data.sensor_width*FOCAL
camera.data.shift_y = (HORIZON-.5)/1.5
camera.data.clip_end = 5000
scene.render.resolution_x, scene.render.resolution_y = 1536,1024
scene.render.resolution_percentage = 100
scene.world = bpy.data.worlds.new('Morning')
scene.world.use_nodes = True
scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.36,.57,.81,1)
scene.view_settings.view_transform = 'Standard'
scene.render.engine = 'CYCLES'
scene.cycles.samples = 2
scene.cycles.use_denoising = False
bpy.ops.wm.save_as_mainfile(filepath=str(out/'Hijaz-Pass.blend'), compress=True)
with (out/'makkah-pass.mesh').open('wb') as stream:
    stream.write(struct.pack('<4sHH', b'WAD1', COLUMNS, ROWS))
    for i in range(COLUMNS*ROWS):
        x,y,z = mesh.vertices[i].co
        u,v = tex[i]
        stream.write(struct.pack('<hhhHH',round(10*x),round(10*y),round(10*z),round(65535*u),round(65535*(1-v))))
scene.render.filepath = str(out/'Pass.png')
bpy.ops.render.render(write_still=True)
