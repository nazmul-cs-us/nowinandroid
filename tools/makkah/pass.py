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
COLUMNS, ROWS = 512, 53
EYE, FOCAL, HORIZON = 124., .82, .32
# Bake the same periodic height field used for the mesh at higher resolution.
# The horizontal coordinate wraps once, the vertical runs from summit to camp.
# Shift the log spacing so the last row closes at the foundation (r=0).
# The camp and the far peaks share the same material and coordinates.
W, H = 4096, 1024
rng = np.random.default_rng(630)
spacing, far = 50., 1700.
u = np.arange(W, dtype=np.float32)[None, :] / W
v = np.linspace(0, 1, H, dtype=np.float32)[:, None]
a = tau * (u - .5)
radius = spacing * np.expm1((1-v) * np.log1p(far/spacing))
x = radius*np.sin(a)
y = radius*np.cos(a)
noise = rng.standard_normal((1024, 1024), dtype=np.float32)


def field(x, y, scale):
    # Sample the same rock in metres at every bearing, including the seam.
    xx = (x*.81 - y*.59)/scale + 403
    yy = (x*.59 + y*.81)/scale + 581
    i, j = np.floor(xx).astype(np.int32), np.floor(yy).astype(np.int32)
    def smooth(t):
        return t*t*(3-2*t)
    s, t = smooth(xx-i.astype(np.float32)), smooth(yy-j.astype(np.float32))
    return ((1-t)*((1-s)*noise[j%1024, i%1024]+s*noise[j%1024, (i+1)%1024])
            + t*((1-s)*noise[(j+1)%1024, i%1024]+s*noise[(j+1)%1024, (i+1)%1024]))


# Offset the saddles between successive ranges. The trail disappears around
# a spur, while the rear divide remains visible through the pass.
def ridge(distance, breadth, summit, opening, spread):
    saddle = np.sin((a-opening)*.5) / spread
    gap = np.exp(-saddle*saddle)
    crest = distance*(1+.09*np.sin(a*9+distance)+.06*np.cos(a*17))
    profile = np.maximum(0, 1-np.abs((radius-crest)/breadth))
    return summit*profile*(1-.98*gap)*(.91+.13*np.cos(13*a+distance))

mass = np.maximum.reduce([
    ridge(1400, 540, 347, -.18, .081),
    ridge(730, 395, 230, .09, .116),
    ridge(390, 182, 127, -.046, .207),
    ridge(185, 104, 63, .064, .261),
])
folds = field(x, y, 76)
warp = field(x, y, 27)
xx = x + 17*folds + 4*warp
yy = y + 14*warp
fracture = np.zeros_like(mass)
for wavelength in (112, 58, 31, 15, 7, 3.4, 1.7, .83):
    n = field(xx, yy, wavelength)
    # Avoid aliasing on distant summits where texels are several metres wide.
    weight = np.clip(1.7 - radius*.003/wavelength, 0, 1)
    fracture += (.70-np.abs(n))*wavelength**.82*weight
    xx, yy = xx*.8+yy*.6, yy*.8-xx*.6

# Recess the alluvial bed below the spurs. Loose material collects at
# the break in slope, leaving a narrower, worn trail through the wash.
grit = field(x, y, 5.8)
chips = field(x, y, 1.3)
bend = 25*np.sin((y-152)*.025) + 11*np.sin((y-155)*.041) + 6*np.cos(y*.009)
bank = x - bend + 1.1*grit
width = 10+.026*np.abs(y)
bed = np.abs(bank)/width
runoff = np.clip((y-45)/90, 0, 1) * np.clip((800-y)/300, 0, 1)
# Keep the cut smooth at mesh scale. Small stones can roughen the trail
# without carving a needle-shaped notch through a whole hillside.
clearance = 1-runoff*np.exp(-(.32*np.abs(x-bend)/width)**2.5)
rock = np.maximum(0, mass + np.sqrt(mass/180)*(.78*fracture + 11*folds) + 1.4*warp)
relief = rock*clearance*np.clip((radius-75)/65, 0, 1)
talus = np.clip((relief-4+2*grit)/17, 0, 1)
# Keep the settlement and caravan routes on level ground. Retain
# the fine relief in the lighting even where the ground is flat.
height = relief + .73*chips*talus + (.16*grit+.083*chips+1.4*warp+2)*clearance

# World-space surface normals and sun visibility. Probe the actual mesh
# towards the west so neighbouring cliffs cast shadows across the pass.
nr = -np.gradient(height, axis=0)/np.gradient(radius, axis=0)
nt = -(np.roll(height,-1,1)-np.roll(height,1,1))*W/(2*tau*np.maximum(radius,.1))
sx, sy, sz = -.94, -.33, .66
light = (nr*(sy*np.cos(a)+sx*np.sin(a)) +
         nt*(sx*np.cos(a)-sy*np.sin(a)) + sz)/np.sqrt(1+nr*nr+nt*nt)
shade = np.zeros_like(height)
for distance in np.geomspace(2., 360., 17):
    step = np.float32(distance)
    px, py = x + sx*step, y + sy*step
    j = np.rint((1-np.log1p(np.hypot(px, py)/spacing)/np.log1p(far/spacing))*(H-1))
    i = np.rint((np.arctan2(px,py)/tau+.5)*W)
    blocker = height[np.clip(j.astype(int),0,H-1),i.astype(int)%W]
    shade = np.maximum(shade,(blocker-height)/step * np.clip(step/np.maximum(.01*radius,.01),0,1))
sun = np.clip((sz+.14-shade)/.24,0,1)
lit = np.clip(light,0,1)*sun
haze = np.clip(1-np.exp(-np.maximum(radius-180,0)/1290),0,.8)
debris = np.clip((chips+.5*grit-.94)*2,0,1)
stream = np.exp(-bed**3)*runoff
track = np.exp(-((bank/width-.57+.32*np.sin(.034*y))/.27)**2)*runoff
grain = rng.standard_normal((H,W),dtype=np.float32)*5 + 3*warp + 5*grit
grain += (26*np.roll(debris,-1,1)-43*debris-28*np.roll(debris,1,1))*(1-.73*track)*(1-talus)
grain += (track*31 - stream*16 + chips*6 - 18*np.exp(-((bed-1.24)/.22)**2))*(1-talus)
# Pebble edges in the foreground subtend less than a metre. A shared
# mask across the sunward lip, body and cast shadow keeps them grounded.
scree = field(x, y, .49)
stones = np.clip((scree+.34*chips+.15*grit-1.14)*3.7,0,1)
grain += (42*np.roll(stones,-1,1) - 62*stones - 48*np.roll(stones,2,1)) * (
    1-.85*track) * np.clip((360-radius)/180,0,1)
# At camp scale resolve fine gravel in metres. Reduce radial streaks
# where many longitudes meet at the centre of the floor.
fine = field(x, y, .21)
grain += np.clip(1-radius/135,0,1)*(8*fine - 23*np.maximum(fine-1,0))
grain *= np.clip(radius/5,0,1)
color = np.ones((H,W,4),dtype=np.float32)
for c in range(3):
    stone = (39,34,33)[c] + (114,95,78)[c]*lit + 9*sun
    sand = (85,67,57)[c] + (115,91,62)[c]*np.clip(.45*sun+lit,0,1)
    value = stone*talus + sand*(1-talus) + grain*(.62+.38*sun)
    color[:,:,c] = np.clip((value*(1-haze)+(185,180,180)[c]*haze)/255,0,1)
atlas = bpy.data.images.new('Baked granite', width=W, height=H)
atlas.pixels.foreach_set(color[::-1].ravel())
atlas.filepath_raw = str(out/'makkah-pass.png')
atlas.file_format = 'PNG'
atlas.save()
# Smooth sub-cell displacement before sampling the coarser mobile mesh.
# The high resolution normals and self-shadows stay in the material.
for stride in (1, 2, 4, 6):
    height[stride:-stride] = (.5*height[stride:-stride]
        + .25*(height[:-2*stride]+height[2*stride:]))
height *= np.clip((radius-68)/22, 0, 1)
vertices, tex = [], []
for i in range(COLUMNS):
    col = i*W//COLUMNS
    angle = a[0,col]
    for j in range(ROWS):
        row = round(j*(H-1)/(ROWS-1))
        r = radius[row,0]
        vertices.append((sin(angle)*r, cos(angle)*r, height[row,col]))
        tex.append((i/COLUMNS, 1-(row+.5)/H))

# Continue over the crest into a closed outer slope in the editable model.
# The app views the ring from inside and needs only the inward faces.
for i in range(COLUMNS):
    x,y,z = vertices[i*ROWS]
    vertices.append((x*1.55, y*1.55, 0))
    tex.append((tex[i*ROWS][0], .44))
faces = []
for i in range(COLUMNS):
    k, n = i*ROWS, ((i+1)%COLUMNS)*ROWS
    for j in range(ROWS-2):
        faces.append((k+j, k+j+1, n+j+1, n+j))
    faces.append((k+ROWS-2, k+ROWS-1, n+ROWS-2))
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
bpy.ops.object.camera_add(location=(0,-365,EYE), rotation=(pi/2,0,0))
camera = scene.camera = bpy.context.object
camera.data.lens = camera.data.sensor_width*FOCAL
camera.data.shift_y = HORIZON-.5
camera.data.clip_end = 5000
scene.render.resolution_x, scene.render.resolution_y = 786,1000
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
