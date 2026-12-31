"""Generate a complete procedural Hijaz valley and export the orbit mesh."""
from math import cos, pi, sin, tau
from pathlib import Path
import struct
import sys

import bpy
import numpy as np

out = Path(sys.argv[sys.argv.index('--') + 1])
out.mkdir(parents=True, exist_ok=True)
bpy.ops.wm.read_factory_settings(use_empty=True)

scene = bpy.context.scene
COLUMNS, ROWS = 1024, 26
EYE, ORBIT, FOCAL, HORIZON = 82., 28., .68, .37
# Bake the same periodic height field used for the mesh at higher resolution.
# The horizontal coordinate wraps once, the vertical runs from summit to camp.
W, H = 4096, 512
rng = np.random.default_rng(630)
u = np.arange(W)[None, :] / W
v = np.linspace(0, 1, H)[:, None]
a = tau * (u - .5)


def field(nx, ny, x=u, y=v):
    values = rng.standard_normal((ny+2, nx))
    xx, yy = x*nx, y*ny
    i, j = np.floor(xx).astype(int), np.floor(yy).astype(int)
    def blend(t):
        return t*t*(3-2*t)
    s, t = blend(xx-i), blend(yy-j)
    left, right = i % nx, (i+1) % nx
    return ((1-t)*((1-s)*values[j,left]+s*values[j,right])
            + t*((1-s)*values[j+1,left]+s*values[j+1,right]))


# Irregular spurs descend on either side of the main wadi. Secondary passes
# have independent ranges and elevations, including across the UV seam.
gap = np.exp(-((np.sin((a+.075)/2)/.091)**2))
spur = .5+.5*np.cos(6*a+.9*np.sin(4*a)+.5)
range_m = 630 + 660*gap + 220*(1-spur) + 80*np.sin(3*a)
warp = u + .024*v*np.sin(8*a) + .012*field(24,3) + .0013*field(91,9)
ribs = np.zeros((H,W))
for k in range(7):
    f = 40*2**k
    ribs += (.62**k)*(.65-np.abs(field(f, 2**k*6, warp)))
ridge = (.192 + .095*spur + .034*np.sin(13*a))*(1-.73*gap)
ridge = np.maximum(ridge,.04)
t = v * (ROWS-1)/16
slope = np.maximum(0, 1-t)
height = range_m * ridge * slope**2.6
height += ribs * 16 * slope**1.5
height = np.maximum(height, 0)
toe = 280 + 400*gap + 65*(1-spur)
radius = np.where(t<=1, toe + (range_m-toe)*slope, 59+(toe-59)*np.maximum(0,1-(t-1)*16/9)**2)
height += .18*field(64,23)*np.minimum(1,t)
# Normals from tangents of the cylindrical height field, with a low sun.
dr = np.gradient(radius, axis=0)
dz = np.gradient(height, axis=0)
def azimuth(data):
    return (np.roll(data,-1,1)-np.roll(data,1,1))*W/(2*tau)
nr = -dz / dr
nt = -(azimuth(height)+nr*azimuth(radius))/radius
light = (nr*(-.78*np.cos(a)-.43*np.sin(a)) +
         nt*(.78*np.sin(a)-.43*np.cos(a)) + .45)/np.sqrt(1+nr*nr+nt*nt)
sand = np.clip((t-.58+.10*ribs)*2.85+gap*.45,0,1)
grain = rng.standard_normal((H,W))*9 + field(800,130)*6 + ribs*7
haze = np.clip((radius-460)/1130,0,1)**1.6
# Work in metres on the flats so gravel remains round in the foreground.
x = radius*np.sin(a)
y = radius*np.cos(a)-ORBIT
def gravel(freq):
    return field(freq, freq, (x+1650)/3300, (y+1650)/3300)

grit = gravel(280)
pebbles = gravel(760)
bank = np.abs(x-21*np.sin(y*.022)-9*np.sin(y*.049)+grit*1.1)
width = 5+.023*np.abs(y)
bed = bank / width
channel = np.exp(-bed**3)*np.clip(y/65,0,1)
debris = np.maximum(0, .63*grit+.52*pebbles+.5*gravel(92)-.42)
stones = np.clip(debris*1.45,0,1)*(1-channel)
grain += sand*(grit*5 + pebbles*7 - stones*49 + channel*23 - 18*np.exp(-((bed-1.35)/.34)**2))
color = np.ones((H,W,4),dtype=np.float32)
for c in range(3):
    rock = (48,42,41)[c] + (132,108,81)[c]*np.maximum(0,light)
    floor = (207,172,129)[c]+15*(light-.45)
    value = rock*(1-sand)+floor*sand+grain
    color[:,:,c] = np.clip((value*(1-haze)+(162,169,180)[c]*haze)/255,0,1)
atlas = bpy.data.images.new('Baked granite', width=W, height=H)
atlas.pixels.foreach_set(color[::-1].ravel())
atlas.filepath_raw = str(out/'makkah-pass.png')
atlas.file_format = 'PNG'
atlas.save()
vertices, tex = [], []
for i in range(COLUMNS):
    col = i*W//COLUMNS
    angle = a[0,col]
    for j in range(ROWS):
        row = round(j*(H-1)/(ROWS-1))
        r = radius[row,col]
        vertices.append((sin(angle)*r, cos(angle)*r-ORBIT, height[row,col]))
        tex.append((i/COLUMNS, 1-(row+.5)/H))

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
for face in mesh.polygons:
    seam = face.index >= (COLUMNS-1)*ROWS
    for index in face.loop_indices:
        x, y = tex[mesh.loops[index].vertex_index]
        uv.data[index].uv = (1. if seam and x == 0 else x, y)
obj = bpy.data.objects.new('Hijaz pass', mesh)
scene.collection.objects.link(obj)
mat = bpy.data.materials.new('Sunlit granite')
mat.use_nodes = True
nodes = mat.node_tree.nodes
texture = nodes.new('ShaderNodeTexImage')
texture.image = atlas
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
