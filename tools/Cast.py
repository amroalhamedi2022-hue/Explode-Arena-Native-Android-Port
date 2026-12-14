"""Blender 4.3 background render. Run from project root with -- worker girl skater fatman predator brute."""
import bpy, math, sys, os
from math import sin,cos,pi
from mathutils import Vector, Quaternion
bpy.ops.wm.read_factory_settings(use_empty=True)
s=bpy.context.scene
s.render.engine='CYCLES'
s.cycles.samples=32
s.cycles.max_bounces=2
s.cycles.use_denoising=False
s.render.film_transparent=True
s.render.resolution_x=4096
s.render.resolution_y=384
s.render.resolution_percentage=100
s.render.image_settings.color_mode='RGBA'
s.view_settings.view_transform='Standard'
s.world=bpy.data.worlds.new("daylight")
s.world.use_nodes=True
s.world.node_tree.nodes['Background'].inputs[0].default_value=(.38,.45,.54,1)
s.world.node_tree.nodes['Background'].inputs[1].default_value=.74
def obj(data,pos):
 o=bpy.data.objects.new(data.name,data)
 s.collection.objects.link(o)
 o.location=pos
 return o
angle=.41
camera=bpy.data.cameras.new("orthographic")
camera.type='ORTHO'
camera.ortho_scale=64
s.camera=obj(camera,(0,-32*cos(angle),32*sin(angle)))
s.camera.rotation_euler=(pi/2-angle,0,0)
for d,energy,tint in [((-4,-4,7),3.3,(1,.91,.81)),((3,4,5),2.4,(.65,.8,1))]:
 lamp=bpy.data.lights.new("sun",'SUN')
 lamp.angle=.32
 lamp.energy=energy
 lamp.color=tint
 obj(lamp,d).rotation_euler=Vector(d).to_track_quat('Z','Y').to_euler()
colors=['b91921','008c9f','d6a35e','39271e','241b17','15161c','ffe6ac','e7ac40','663a1e','ff3433','12bccc','ecf4f3','382827','614027','313e49','dd9454','e2a342','edbe61','0a4754','12332c','28744b','65a445','ff9c19','ceb783']
mats=[]
for n,c in enumerate(colors):
 m=bpy.data.materials.new(c);m.use_nodes=True
 bs=m.node_tree.nodes.get('Principled BSDF')
 bs.inputs['Base Color'].default_value=tuple((v/255.)**2.2 for v in bytes.fromhex(c))+(1,)
 bs.inputs['Roughness'].default_value=.29 if n in (5,7,14) else .64
 if n in (7,14): bs.inputs['Metallic'].default_value=.6
 if n==22:
  bs.inputs['Emission Color'].default_value=(1,.215,.008,1)
  bs.inputs['Emission Strength'].default_value=3
 if n in (0,1,9,10,19,20,21):
  nodes=m.node_tree.nodes;links=m.node_tree.links
  tex=nodes.new('ShaderNodeTexNoise');tex.inputs['Scale'].default_value=380
  bump=nodes.new('ShaderNodeBump');bump.inputs['Strength'].default_value=.28;bump.inputs['Distance'].default_value=.006
  links.new(tex.outputs['Fac'],bump.inputs['Height']);links.new(bump.outputs['Normal'],bs.inputs['Normal'])
 mats.append(m)
# Reuse a unit mesh. Merge the transformed parts into one mesh per sheet.
bpy.ops.mesh.primitive_uv_sphere_add(segments=16, ring_count=10)
unit=bpy.context.object
verts=[v.co.copy() for v in unit.data.vertices]
faces=[tuple(p.vertices) for p in unit.data.polygons]
bpy.data.objects.remove(unit,do_unlink=True)
def ball(c,x,y,z,w,d,h,q=None):
 start=len(V);p=Vector((x,y,z))
 for v in verts:
  r=Vector((v.x*w,v.y*d,v.z*h))
  if q:r=q@r
  V.append(origin+rot@(p+r))
 F.extend(tuple(k+start for k in f) for f in faces)
 C.extend([c]*len(faces))
def link(c,a,b,r,t=1):
 v=Vector(b)-Vector(a)
 ball(c,*((Vector(a)+Vector(b))*.5),r,r*t,v.length*.5+.55*r,v.to_track_quat('Z','Y'))
def figure(ch,i,walking):
 global origin,rot
 # Atlas groups right, facing camera, left, away.
 group=i//8
 theta=[pi/2,0,-pi/2,pi][group]
 phase=i%8*pi/4
 run=1 if walking else 0
 reach=cos(phase)*run
 lift=abs(sin(phase))*.072*run
 breath=(1-run)*.032*sin(phase)
 origin=Vector((i*2-31,0,0))+Vector((0,sin(angle),cos(angle)))*(.31 if not walking else -2.69)
 rot=Quaternion((0,0,1),theta+.045*reach+.055*breath)
 girl=ch=='girl';fat=ch=='fatman';sk=ch=='skater';work=ch=='worker'
 suit=0 if not work else 1
 pants=1 if girl else 0
 size=1.21 if fat else .9 if girl else 1.
 waist=1.01+lift
 shoulder=1.60+lift+breath
 crown=2.02+lift+breath
 for side in [-1,1]:
  u=side*reach
  swing=max(0,sin(phase)*side)*run
  ankle=(side*.19*size,.30*u,.175+.235*swing)
  knee=(side*.19*size,.135*u-.185*swing-.052,.56+.11*swing+.045*lift)
  link(pants,(side*.16*size,0,waist),knee,.164*size)
  link(2 if fat else pants,knee,ankle,.102 if fat else .136*size)
  if not fat:
   for j in range(2):
    ball(pants,knee[0],knee[1],knee[2]+j*.057,.165,.16,.066,Quaternion((0,1,0),.15*side))
  ball(3,ankle[0],ankle[1],ankle[2]+.075,.145,.15,.13)
  shoe=1 if fat else 0 if girl else 4
  ball(5,ankle[0],ankle[1]-.085,ankle[2]-.10,.159,.249,.053)
  ball(shoe,ankle[0],ankle[1]-.09,ankle[2]-.026,.154,.232,.112)
  for j in range(2):ball(13 if shoe==4 else 6,ankle[0],ankle[1]-.175+.055*j,ankle[2]+.068,.085,.015,.014)
  elbow=(side*.428*size,-u*.215,shoulder-.27)
  wrist=(side*.44*size,-.15-u*.37,shoulder-.5+.13*abs(u))
  sleeve=2 if fat else 1
  link(sleeve,(side*.31*size,0,shoulder),elbow,.119*size)
  link(sleeve,elbow,wrist,.107*size)
  ball(3 if work else 2,*wrist,.105,.117,.128)
  ball(13 if work else 15,wrist[0]-side*.07,wrist[1]-.073,wrist[2]+.008,.055,.06,.072)
 ball(pants,0,0,waist,.36*size,.255*size,.22)
 ball(1,0,-.012,waist+.335,.374*size,.278*size,.46)
 ball(1,0,0,shoulder-.035,.425*size,.255*size,.195)
 for j in range(3):ball(1,0,-.025,waist+.115+j*.075,.362*size,.26*size,.094,Quaternion((0,1,0),.07*cos(phase+j)))
 if fat:
  ball(1,0,-.065,waist+.29,.463,.361,.385)
  for j in range(4):ball(7,0,-.425+.015*abs(j-1),waist+.21+j*.072,.022,.013,.022)
 if work or sk:
  # Canvas collar, button placket, belt loops and stitched pocket.
  for side in [-1,1]:
   link(18,(.19*side,-.12,shoulder+.10),(.07*side,-.28,shoulder-.08),.063)
   ball(13,side*.23,-.212,waist+.048,.026,.024,.075)
  for j in range(4):ball(7,0,-.284,shoulder-.11-j*.083,.022,.025,.022)
  if work:
   ball(18,.18,-.26,shoulder-.16,.092,.029,.11)
   ball(10,.18,-.28,shoulder-.10,.095,.018,.024)
   ball(7,.18,-.303,shoulder-.131,.017,.015,.017)
 if sk:
  ball(12,0,.206,waist+.35,.31,.167,.365)
  ball(0,0,.34,waist+.31,.23,.063,.244)
  ball(4,0,.384,waist+.4,.23,.02,.026)
  for side in [-1,1]:link(0,(.27*side,-.19,shoulder+.02),(.21*side,-.22,waist+.01),.087)
 if girl:
  for j in range(14):
   x=cos(j*pi/7);y=sin(j*pi/7)
   link(0,(.23*x,.19*y,waist+.09),(.398*x,.34*y,waist-.17+.025*x*reach),.104)
 ball(4,0,0,waist+.045,.369*size,.27*size,.075)
 ball(7,0,-.266*size,waist+.045,.083,.024,.066)
 ball(2,0,0,shoulder+.165,.149,.145,.15)
 ball(1,0,0,shoulder+.115,.26,.22,.082)
 # Head, ears, brows, cheek and nose planes
 face=2
 ball(face,0,-.035,crown,.343,.317,.348)
 ball(face,0,-.124,crown-.126,.277,.244,.19)
 ball(8,0,.087,crown+.055,.355,.29,.318)
 for side in [-1,1]:
  ball(15,.335*side,0,crown-.027,.06,.071,.096)
  ball(8,.272*side,-.12,crown+.07,.062,.087,.127)
  if sk:
   ball(5,.152*side,-.324,crown+.005,.153,.051,.098)
   ball(14,.15*side,-.37,crown+.04,.095,.012,.017)
  else:
   ball(11,.13*side,-.328,crown+.01,.077,.035,.063)
   ball(5,.13*side,-.357,crown+.009,.036,.016,.052)
   ball(11,.13*side-.011,-.375,crown+.027,.011,.007,.011)
   link(3,(side*.055,-.344,crown+.082),(side*.216,-.282,crown+.119),.031)
 ball(15,0,-.355,crown-.062,.078,.079,.067)
 ball(4,0,-.351,crown-.156,.097,.012,.02)
 if work or fat:
  for side in [-1,1]:ball(8,side*.077,-.352,crown-.125,.085,.026,.035)
 if girl:
  for side in [-1,1]:
   for j in range(5):
    link(16+j%2,(side*(.38+j*.013),-.02,crown+.096),
         (side*(.56+.022*j),.091-.035*j,crown+.05+j*.057+.048*sin(phase)),.046)
    link(16+j%2,(side*.02,-.202,crown+.389-j*.019),
         (side*.28,-.214,crown+.20-j*.034),.056)
  ball(16,0,.014,crown+.206,.372,.35,.222)
  for side in [-1,1]:
   link(16,(side*.22,-.25,crown+.26),(side*.32,-.165,crown+.023),.082)
   ball(0,side*.371,.045,crown+.116,.069,.097,.082)
   link(16,(side*.415,.04,crown+.12),(side*.55,.14+.045*reach,crown+.18+.045*sin(phase)),.124)
 else:
  ball(0,0,.016,crown+.238,.378,.35,.218)
  ball(0,0,-.015,crown+.161,.388,.367,.082)
  if fat:
   for j in range(28):
    x=cos(j*pi/14);y=sin(j*pi/14)
    link(0,(.364*x,.344*y,crown+.25),(.15*x,.15*y,crown+.428),.036)
   ball(6,0,-.018,crown+.16,.397,.372,.048)
   ball(0,0,.085,crown+.472,.095,.101,.098)
  else:
   ball(0,0,-.322,crown+.144,.348,.25,.043)
   ball(7,0,-.328,crown+.269,.081,.025,.07)
   ball(9,0,0,crown+.453,.054,.054,.031)
def predator(i,large):
 global origin,rot
 # One source unit spans eight logical pixels. Keep the two collision anchors unchanged.
 phase=(i%8)*pi/4
 yaw=[pi/2,0,-pi/2,pi][i//8]
 rot=Quaternion((0,0,1),yaw+.06*cos(phase))
 origin=Vector(((i-15.5)*3,0,0))+Vector((0,sin(angle),cos(angle)))*(-1.16 if not large else -1.31)
 z=.064*abs(sin(phase))
 ball(19,0,.016,1.17+z,.49,.41,.65)
 # Overlapping carapace shields, tendon joints and articulated claws.
 for j in range(4):
  ball(20,0,.11,1.01+z+j*.204,.55-j*.012,.423,.216,Quaternion((1,0,0),.18))
  ball(21,0,-.25,.92+z+j*.16,.334,.127,.131)
 for side in [-1,1]:
  step=side*cos(phase); high=max(0,side*sin(phase))
  hip=(side*.263,.08,1+z)
  knee=(side*.385,-.16-.24*step,.65+high*.17)
  heel=(side*.303,.35*step,.178+.302*high)
  link(19,hip,knee,.21)
  link(21,knee,heel,.146)
  ball(20,*knee,.18,.19,.20)
  ball(19,heel[0],heel[1]-.075,heel[2],.205,.259,.133)
  for toe in range(-1,2):
   link(23,(heel[0]+toe*.1,heel[1]-.2,heel[2]),(heel[0]+toe*.126,heel[1]-.392,heel[2]-.09),.051)
  elbow=(side*.68,.09-.232*step,1.06+z)
  claw=(side*.625,-.26-.28*step,.784+z+.17*abs(step))
  link(19,(side*.414,0,1.55+z),elbow,.154)
  link(20,elbow,claw,.153)
  ball(20,side*.50,0,1.51+z,.258,.258,.285)
  link(21,(side*.5,0,1.53+z),(side*.78,.193,1.828+z),.111)
  for j in [-1,1]:
   link(23,(claw[0]+j*.073,claw[1],claw[2]),(claw[0]+j*.067,claw[1]-.124,claw[2]-.239),.066)
 head=1.856+z
 ball(19,0,-.286,head,.49,.437,.419)
 ball(20,0,-.218,head+.122,.517,.485,.353)
 ball(5,0,-.529,head-.18,.32,.24,.166)
 for side in [-1,1]:
  ball(5,side*.264,-.609,head+.016,.21,.118,.108,Quaternion((0,1,0),-.38*side))
  ball(22,side*.259,-.703,head+.02,.134,.053,.049,Quaternion((0,1,0),-.38*side))
  link(21,(side*.04,-.698,head+.045),(side*.445,-.429,head+.218),.077)
  link(20,(side*.335,-.486,head-.106),(side*.197,-.794,head-.25),.101)
  link(23,(side*.2,-.802,head-.226),(side*.085,-.842,head-.099),.05)
  for j in range(3):
   link(21,(side*(.13+j*.122),-.119,head+.204),(side*(.19+j*.187),.23,head+.561-.12*j),.08)
  if large:
   for j in range(3):
    link(21,(side*.50,.046,1.71-j*.12),(side*(.94-.07*j),.426,2.085-j*.214),.125)
  for j in range(3):
   ball(21,side*.415,.24,1.15+j*.215+z,.082,.146,.147)
 ball(21,0,-.402,head+.322,.095,.32,.123)
for name in sys.argv[sys.argv.index('--')+1:]:
 V=[];F=[];C=[]
 if name in ('predator','brute'):
  big=name=='brute'
  s.render.resolution_x=4096 if big else 3840
  s.render.resolution_y=144 if big else 120
  camera.ortho_scale=96
  for i in range(32):predator(i,big)
 else:
  camera.ortho_scale=64
  s.render.resolution_x=4096;s.render.resolution_y=384
  for move in [False,True]:
   for i in range(32):figure(name,i,move)
 mesh=bpy.data.meshes.new(name);mesh.from_pydata(V,[],F)
 for mat in mats:mesh.materials.append(mat)
 mesh.polygons.foreach_set("material_index",C)
 mesh.polygons.foreach_set("use_smooth",[True]*len(C))
 body=obj(mesh,(0,0,0))
 s.render.filepath=os.path.abspath('app/src/main/assets/anim/hd/cast/'+name+'.png')
 bpy.ops.render.render(write_still=True)
 bpy.data.objects.remove(body,do_unlink=True)
 bpy.data.meshes.remove(mesh)
