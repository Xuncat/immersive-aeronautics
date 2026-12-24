"""Off-screen deferred renderer for the trailer. No desktop or game capture."""
from dataclasses import dataclass, field
from pathlib import Path
from math import tan, radians
import numpy as np
import moderngl as gl
from PIL import Image
import stage
from stage import X, Y, Z, vec, V, unit, move, rot, scale
from geometry import WORK

HERE = Path(__file__).parent


@dataclass
class Frame:
    time: float = 0.
    pos: tuple = (25, 13, 43)
    look: tuple = (0, 14, 0)
    fov: float = 44.
    roll: float = 0.
    near: float = .15
    far: float = 1200.
    focus: float = 0.
    aperture: float = 1.2
    sun: tuple = (.84,.49,.33)
    sunCol: tuple = (3.6,2.43,1.43)
    zenith: tuple = (.048,.218,.425)
    horizon: tuple = (.69,.78,.83)
    air: tuple = (.38,.54,.69)
    ambient: tuple = (.40,.65,.96)
    grade: tuple = (1.02,.96,.99)
    atmosphere: float = 1.
    earthDir: tuple = (-.28,.36,-1.)
    earthSize: float = 0.
    moonDir: tuple = (.2,.34,-1.)
    moonSize: float = 0.
    haze: float = .0052
    sunRadius: float = .034
    brightness: float = 1.
    cabin: float = 0.
    scorch: float = 0.
    bloom: float = .28
    flash: float = 0.
    shadowCenter: tuple = (0,8,0)
    width: float = 44.
    objects: list = field(default_factory=list)
    lights: list = field(default_factory=list)
    fx: list = field(default_factory=list)
    fade: float = 1.

    def add(self, name, transform=None, tag=1, phase=2., scan=0.):
        self.objects.append((name, transform if transform is not None else move(), tag, phase, scan))

    def light(self, place, color, strength):
        self.lights.append((vec(place),vec(color)*strength))

    def rig(self, a, b, fov, roll=0., aperture=1.2, focus=0.):
        self.pos,self.look,self.fov,self.roll,self.aperture,self.focus = a,b,fov,roll,aperture,focus
        r=np.linalg.norm(vec(b)-vec(a))
        self.near=max(.017,min(.48,r*.026))

    def ship(self, m=None, boosters=False, door=0., scan=0.):
        if m is None:
            m=move()
        self.add("main",m,2,scan=scan)
        for i in [-1,1]:
            self.add("leaf",m @ scale(i,1,1) @ move(door*1.025),2,scan=scan)
            if boosters:
                self.add("booster",m @ move(5*i) @ scale(-i,1,1),2,scan=scan)

    def site(self, arm=False):
        for group in ("earth", "ocean"):
            self.add(group,tag=0)
        for group in ("pad", "plant"):
            self.add(group)
        for key,x,y,z in stage.MACHINES:
            self.add(key,move(x,y,z))
        self.add("press",move(-32,0,9))
        if arm:
            self.add("bridge")

    def vacuum(self, moon=True):
        self.ambient=(.21,.29,.43)
        self.air=(.038,.058,.12)
        self.horizon=self.air
        self.haze=.00047 if moon else 0.
        self.atmosphere=0.
        self.sun=(.89,.37,.23)
        self.sunCol=(3.62,3.43,3.29)
        self.sunRadius=.014
        self.earthSize=.117
        self.width=73.
        if moon:
            self.add("moon",tag=0)

    def pilot(self, matrix, walk=0., arms=(0.,0.), head=0., tool=False):
        hip=matrix @ move(0,.75,0)
        self.add("body",hip,5)
        self.add("head",hip @ move(0,.75,0) @ rot(head,X),5)
        for i,k in enumerate((-1,1)):
            self.add("leg",hip @ move(k*.125) @ rot(k*walk,X),5)
            arm=hip @ move(k*.375,.625) @ rot(arms[i]-k*walk*.62,X) @ rot(k*5.,Z)
            self.add("arm",arm,5)
            if tool and k==1:
                self.add("pick",arm @ move(0.,-.54,-.075) @ rot(-111.,X) @ scale(1.17),5)


def view(pos, look, roll):
    f=unit(vec(look)-vec(pos))
    right=unit(np.cross(f,Y if abs(f[1])<.9999 else -Z))
    up=np.cross(right,f)
    a=move()
    a[:3,:3]=vec([right,up,-f])
    return rot(roll,Z) @ a @ move(*(-vec(pos)))


def perspective(scene, aspect):
    near,far=scene.near,scene.far
    f=1/tan(radians(scene.fov)*.5)
    return vec([[f/aspect,0,0,0], [0,f,0,0], [0,0,(near+far)/(near-far),2*near*far/(near-far)], [0,0,-1,0]])


def shader(filename):
    return (HERE / filename).read_text(encoding="utf-8").replace("#include sky",(HERE / "sky.glsl").read_text(encoding="utf-8"))


def uniforms(prog, **kw):
    for k,v in kw.items():
        if k in prog:
            if isinstance(v,np.ndarray) and v.ndim==2:
                prog[k].write(np.ascontiguousarray(v.T,dtype="f"))
            elif isinstance(v, (tuple,list,np.ndarray)):
                prog[k].value=tuple(float(x) for x in v)
            else:
                prog[k].value=float(v) if isinstance(v,np.floating) else v


class Renderer:
    def __init__(self,w=960,h=540,shadow=3072,models=None):
        self.w,self.h=w,h
        self.ctx=c=gl.create_standalone_context(require=430)
        print(c.info["GL_RENDERER"],w,h,flush=True)
        def program(vert,frag):
            return c.program(vertex_shader=shader(vert),fragment_shader=shader(frag))
        self.opaque=program("mesh.vert","mesh.frag")
        self.depth=program("mesh.vert","shadow.frag")
        self.light=program("full.vert","light.frag")
        self.post=program("full.vert","finish.frag")
        self.lightQuad=c.vertex_array(self.light,[])
        self.postQuad=c.vertex_array(self.post,[])
        self.models=({**stage.machine_models(),**stage.pilot(),**stage.props()}
                     if models is None else models)
        self.vaos={}
        self.shadowmap=c.depth_texture((shadow,shadow))
        self.shadowmap.compare_func="<="
        self.shadowmap.repeat_x=self.shadowmap.repeat_y=False
        self.shadowmap.filter=(gl.LINEAR,gl.LINEAR)
        self.sf=c.framebuffer(depth_attachment=self.shadowmap)
        def color(components=4,dtype="f2"):
            tex=c.texture((w,h),components,dtype=dtype)
            tex.filter=(gl.NEAREST,gl.NEAREST)
            tex.repeat_x=tex.repeat_y=False
            return tex
        self.surf=color()
        self.norm=color()
        self.z=c.depth_texture((w,h))
        self.z.compare_func=""
        self.z.filter=(gl.NEAREST,gl.NEAREST)
        self.z.repeat_x=self.z.repeat_y=False
        self.gb=c.framebuffer((self.surf,self.norm),self.z)
        self.hdr=color()
        self.hdf=c.framebuffer([self.hdr])
        self.output=color()
        self.final=c.framebuffer([self.output])
        a=stage.textures()
        self.atlas=c.texture_array((32,32,len(a)),4,a.tobytes())
        self.atlas.build_mipmaps()
        self.atlas.filter=(gl.NEAREST_MIPMAP_LINEAR,gl.NEAREST)
        noise=np.random.default_rng(4148).integers(0,256,(96,96,96),dtype="u1")
        self.cloud=c.texture3d(noise.shape,1,noise.tobytes())
        self.cloud.filter=(gl.LINEAR,gl.LINEAR)
        uniforms(self.opaque,atlas=0,workshop=7)
        if models is not None:
            with Image.open(stage.ASSETS/'block/formed/workshop_preview.png') as art:
                self.workshop=c.texture(art.size,4,art.convert('RGBA').tobytes())
            self.workshop.build_mipmaps()
            self.workshop.filter=(gl.NEAREST_MIPMAP_LINEAR,gl.NEAREST)
            self.workshop.use(7)
        uniforms(self.light,surfaceTex=1,normalTex=2,zTex=3,shadows=4,cloud=5,pixel=(1/w,1/h))
        uniforms(self.post,hdr=6,zTex=3,pixel=(1/w,1/h))
        self.shadow_state=None

    def upload(self,name):
        if name in self.vaos:
            return self.vaos[name]
        a=self.models.pop(name) if name in self.models else stage.construct(name)
        vbo=self.ctx.buffer(np.ascontiguousarray(a,dtype="f"))
        ibo=self.ctx.buffer((np.arange(len(a)//4,dtype="u4")[:,None]*4+np.array([0,1,2,0,2,3],dtype="u4")).tobytes())
        self.vaos[name]=[
            self.ctx.vertex_array(pr,[(vbo,"3f 2f 3f 1f 1f 1f","position","coord","tint","layer","mode","birth")],
                                  index_buffer=ibo,skip_errors=True) for pr in (self.opaque,self.depth)]
        return self.vaos[name]

    def draw(self,s,depth,vp):
        prog=self.depth if depth else self.opaque
        uniforms(prog,vp=vp,clockT=s.time)
        for name,m,tag,phase,scan in s.objects:
            if depth and name=="ocean":
                continue
            uniforms(prog,model=m,tag=tag,phase=phase,scan=scan)
            self.upload(name)[int(depth)].render()

    def sample(self,s,dx,dy,weight):
        p=perspective(s,self.w/self.h)
        p[0,2],p[1,2]=2*dx/self.w,2*dy/self.h
        vp=p @ view(s.pos,s.look,s.roll)
        sun=unit(vec(s.sun))
        center=vec(s.shadowCenter)
        lightVP=scale(1/s.width,1/s.width,-1/240.) @ view(center+sun,center,0.)
        c=self.ctx
        c.enable_only(gl.DEPTH_TEST)
        self.atlas.use(0)
        key=(lightVP.tobytes(),tuple((name,m.tobytes(),phase,scan) for name,m,_,phase,scan in s.objects))
        if key!=self.shadow_state:
            self.sf.use()
            self.sf.clear(depth=1.)
            self.draw(s,True,lightVP)
            self.shadow_state=key
        self.gb.use()
        self.gb.clear(depth=1.)
        self.draw(s,False,vp)
        c.enable_only(0)
        self.hdf.use()
        for i,tex in enumerate([self.surf,self.norm,self.z,self.shadowmap,self.cloud],1):
            tex.use(i)
        pr=self.light
        uniforms(pr,**{k:getattr(s,k) for k in ("air","horizon","sunCol","ambient","zenith","earthSize",
                   "moonSize","atmosphere","haze","sunRadius","cabin","scorch","brightness")},
                 clockT=s.time,eye=s.pos,inv=np.linalg.inv(vp),earthDir=unit(vec(s.earthDir)),
                 moonDir=unit(vec(s.moonDir)),sun=sun,lightVP=lightVP)
        lights=np.zeros((8,2,3),dtype="f")
        if s.lights:
            lights[:len(s.lights)]=s.lights
        for i,key in enumerate(["lights","colors"]):
            pr[key].write(lights[:,i,:].copy())
        self.lightQuad.render(vertices=3)
        if s.fx:
            if not hasattr(self, "effects"):
                from effects import Effects
                self.effects=Effects(self,shader)
            self.effects.draw(s,vp,view(s.pos,s.look,s.roll),uniforms)
        self.hdr.use(6)
        self.hdr.build_mipmaps(0, min(7, int(np.log2(min(self.w,self.h)))))
        self.hdr.filter=(gl.LINEAR_MIPMAP_LINEAR,gl.LINEAR)
        self.final.use()
        uniforms(self.post,grade=s.grade,bloom=s.bloom,aperture=s.aperture*self.w/1920.,
                 focus=s.focus if s.focus else np.linalg.norm(vec(s.look)-vec(s.pos)),nearP=s.near,
                 farP=s.far,weight=weight*s.fade,flash=s.flash)
        c.enable_only(gl.BLEND)
        c.blend_func=gl.ONE,gl.ONE
        self.postQuad.render(vertices=3)
        c.enable_only(0)

    def frame(self,fn,t,samples=1,fps=30):
        self.final.use()
        self.final.clear()
        for j in range(samples):
            # Stratified subframe exposures reduce texture shimmer during close tracking shots.
            if samples==4:
                xy=[(-.375,-.125),(.125,-.375),(.375,.125),(-.125,.375)][j]
            elif samples==8:
                xy=[(-.4375,.0625),(.3125,-.4375),(-.1875,.4375),(.0625,-.1875),
                    (.4375,-.0625),(-.3125,-.3125),(.1875,.3125),(-.0625,.1875)][j]
            else:
                xy=((j+.5)/samples-.5,(((j*5)%samples+.5)/samples-.5)) if samples>1 else (0.,0.)
            tt=t+(.5+j-samples*.5)*.48/(fps*samples)
            self.sample(fn(tt),*xy,1/samples)
        raw=self.final.read(components=3,alignment=1)
        return Image.frombytes("RGB",(self.w,self.h),raw).transpose(Image.Transpose.FLIP_TOP_BOTTOM)


def test(t):
    s = Frame(time=t)
    if t==0:
        s.site(True)
        s.ship(boosters=True)
    elif t==1:
        s.site()
        s.rig((-35,2.95,5.76),(-38,1.47,.6),32,aperture=4)
    elif t==2:
        s.vacuum()
        s.ship()
        s.rig((8.,1.3,43),(9,12,0),47)
        s.earthDir=(.46,.31,-1)
        s.earthSize=.16
        s.pilot(move(7,0,35))
    else:
        s.vacuum(False)
        s.ship(rot(-56,Z) @ move(0,-15,0))
        s.earthDir=(.27,-.48,-1)
        s.earthSize=.55
        s.rig((6,4,25),(0,0,0),45,-9)
    return s


if __name__=="__main__":
    r=Renderer()
    for i in range(4):
        r.frame(test,i).save(WORK / f"take{i}.jpg",quality=96)
