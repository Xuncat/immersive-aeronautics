"""Deterministic, depth-tested steam, dust, sparks, exhaust and re-entry effects."""
import numpy as np
import moderngl as gl
from stage import unit, vec, V, X,Y,Z


def plume(s, pos, power, boosters=False, direction=(0,-1,0), entry=False):
    if power<.004:
        return
    s.fx.append(("jet",pos,power,boosters,direction,entry))
    if not entry:
        s.light(vec(pos)+vec(direction)*1.1,(1,.33,.072),power*160)
        for sign in (-1,1):
            if boosters:
                s.light(vec(pos)+X*5.*sign+vec(direction)*.55,(1,.37,.13),power*72)


def steam(s,at,t,seed=0,scale=1.,color=(.54,.63,.69),density=.32,drift=1.3):
    rng=np.random.default_rng(981+seed)
    for i in range(24):
        age=(i/24.*3.3+t)%3.3
        size=(.31+age*.44)*scale
        k=age/3.3
        pos=vec(at)+scale*V(drift*age**1.4,age*(1.53-k*.4),0)+rng.normal(size=[3])*.28*size
        opacity=(1.-k)*density*min(1.,age*6)
        s.fx.append(("p",[*pos,0,0,0,*color,size,1.,opacity,0,i+seed]))


def sparks(s,p,t,count=70,seed=113,scale=1.,spread=1.,flash=1.):
    rng=np.random.default_rng(seed)
    for i in range(count):
        vel=V(*rng.normal((1.2,1.6,.7),(2.7,1.67,2.8)))*spread
        age=(t+rng.uniform(0,.91))%.91
        if age>t:
            continue
        loc=vec(p)+(vel*age-Y*(5.1*age**2))*scale
        opacity=min(1.,max(0.,1.-age)**1.5)*flash
        s.fx.append(("p",[*loc,*(vel-Y*10.2*age),11,2.7+.8*age,.32,rng.uniform(.008,.027)*scale,rng.uniform(1.4,6.),opacity,1,i]))


def blast(s,t,power=1.,moon=False):
    if t<0 or t>8.:
        return
    rng=np.random.default_rng(463)
    for i in range(156):
        offset=rng.uniform(0,2.19)
        a=t-offset
        if a<0 or a>5.8:
            continue
        start=0. if moon else 5.*rng.integers(-1,2)
        theta=rng.random()*6.283
        r=a*rng.uniform(4.,10.)**.88
        dx,dz=np.cos(theta)*r,np.sin(theta)*r
        y=rng.uniform(.16,1.2)*a+.3
        size=(1.1+a*rng.uniform(1.15,2.57))*(.59 if moon else 1.)
        k=min(1.,a/5.8)
        bright=np.exp(-a*1.37)*max(0.,1.-t*.14)*power
        pos=(start+dx,y*.54 if moon else y,dz)
        color=V(.38,.38,.43) if moon else V(.55,.62,.74)
        color=color+V(1.88,.57,.13)*bright
        opacity=min(1.,a*11.)*(1-k)**1.8*(.34 if moon else .42)*(.61 if dz>0 and not moon else 1.)
        s.fx.append(("p",[*pos,0,0,0,*color,size,.65 if moon else .98,opacity,0,i]))


class Effects:
    def __init__(self,r,shader):
        self.r=r
        c=r.ctx
        self.jet=c.program(vertex_shader=shader("full.vert"),fragment_shader=shader("jet.frag"))
        self.quad=c.vertex_array(self.jet,[])
        self.p=c.program(vertex_shader=shader("particle.vert"),fragment_shader=shader("particle.frag"))
        self.buf=c.buffer(reserve=14*4*4096)
        self.vao=c.vertex_array(self.p,[(self.buf,"3f 3f 3f 4f 1f /i","origin","axis","tint","shape","index")])

    def draw(self,s,vp,view,uniforms):
        c=self.r.ctx
        c.enable_only(gl.BLEND)
        c.blend_func=gl.ONE,gl.ONE_MINUS_SRC_ALPHA
        particles=[]
        for item in s.fx:
            if item[0]=="p":
                particles.append(item[1])
            if item[0]=="jet":
                _,pos,power,boosters,direction,entry=item
                sources=np.zeros((3,4),dtype="f")
                sources[0]=[*pos,1.53 if entry else 2.01]
                if boosters:
                    sources[1]=[*(vec(pos)-5*X),1.15]
                    sources[2]=[*(vec(pos)+5*X),1.15]
                self.jet["sources"].write(sources)
                uniforms(self.jet,inv=np.linalg.inv(vp),zTex=3,cloud=5,eye=s.pos,power=power,
                         entry=float(entry),direction=unit(vec(direction)),clockT=s.time)
                self.quad.render(vertices=3)
        if particles:
            data=vec(particles)
            data=data[np.argsort(data[:,:3]@view[2,:3])]
            self.buf.write(np.ascontiguousarray(data,dtype="f"))
            uniforms(self.p,vp=vp,zTex=3,cloud=5,sun=unit(vec(s.sun)),eye=s.pos,clockT=s.time,
                     rightCam=view[0,:3],upCam=view[1,:3],nearP=s.near,farP=s.far,pixel=(1/self.r.w,1/self.r.h))
            self.vao.render(mode=gl.TRIANGLE_STRIP,vertices=4,instances=len(data))
        c.enable_only(0)
