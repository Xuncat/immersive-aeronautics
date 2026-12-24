"""0.2 film. Run python tools/trailer/ice.py preview or film."""
from pathlib import Path
import sys
sys.path[:0]=['run/trailer-gl','run/trailer-libs']
from math import sin,cos,pi
import numpy as np
from PIL import Image,ImageDraw,ImageFont
from render import Renderer,Frame
from stage import move,rot,scale,X,Y,Z,V,vec,smooth
from effects import steam,sparks
from geometry import WORK
from ice_sets import build,drive

FPS=24
OUT=WORK/'月面冰脉-沉浸航空学0.2'
WORK.mkdir(exist_ok=True,parents=True)
def factory(s,t):
    s.add('hall')
    drive(s,t)
    s.width=10
    s.shadowCenter=(6,1,2)
    s.sun=(-.65,.38,-1)
    s.sunCol=(5.4,3.05,1.43)
    s.ambient=(.34,.51,.72)
    s.haze=.019
    s.air=(.38,.34,.28)
    s.bloom=.32
    for x in (1,4,7.5):
        s.light((x,3.42,3.35),(.48,.81,1),3.6)
        s.light((x,2.9,.38),(1,.46,.11),4)
    steam(s,(.5,1.65,1),t,1,.4,density=.27)
    steam(s,(6,1,-.62),t,4,.53,density=.33)
    if t<2.5:
        u=t/2.5
        s.rig((-2+u*2.62,1.21+u*.98,6.5-u*1.4),(3.5+.28*u,1.46,1.65),34,-3+3*u,2)
    elif t<5:
        u=(t-2.5)/2.5
        s.rig((.95+2.68*u,1.83+.29*u,3.48),(1.7+2.2*u,1.68,1.81),33,5-9*u,3.2)
    elif t<7.5:
        u=(t-5)/2.5
        s.rig((6.18+2.25*u,3.73-.64*u,2.98),(6.93+1.32*u,2.19,1.72),37,-6+7*u,3.1)
    else:
        u=(t-7.5)/2.5
        s.rig((9.87-2*u,2.65-.93*u,4.27-1.09*u),(7.84,1.65,2.47),36,2-4*u,2.8)

def fitting(s,t):
    s.add('hall')
    s.add('fixture',move(5,0,2))
    s.light((4,2.15,2.78),(1,.49,.16),1.58)
    s.light((5.8,2.32,2.12),(.18,.74,1),2.1)
    s.light((5,2.14,1.35),(.48,.77,1),1.65)
    s.sun=(-.45,.36,-1)
    s.width=3.2
    s.shadowCenter=(5,1.53,2)
    s.haze=.024
    s.air=(.24,.29,.35)
    s.bloom=.35
    p=move(5,1,2)@rot(180)
    u=smooth(10,11.35,t)
    s.add('liner',p@scale(1-.09*u,1-.06*u,1-.21*u))
    # The shell closes around the aramid liner, followed by sleeves and oxygen fittings.
    if t>10.34:
        s.add('shell',p,scan=1.02+.8*smooth(10.34,11.65,t) if t<11.65 else 0)
    for k in (-1,1):
        gap=.39*(1-smooth(11.34,12.66,t))
        s.add('arm',p@move(k*(.385+gap),.625,0))
        if t<12.68:
            y=1.02+.72*smooth(10.34,11.65,t)
            x=5+k*.22
            s.add('welder',move(x,y,2.41+.45*smooth(11.76,12.68,t)))
            if 10.34<t<11.7:
                s.light((x,y,2.195),(.33,.66,1),.61+.28*sin(t*53))
                sparks(s,(x,y,2.18),t-10.34,42,65+k,.27,.56,.8)
        s.add('bottle',p@move(k*.092,.12+1.4*(1-smooth(12.35,13.94,t)),.217))
    s.add('head',p@move(0,.77+1.45*(1-smooth(14.2,15.8,t)),0))
    if t<12.5:
        u=(t-10)/2.5
        s.rig((4.5+u*.92,1.31+.28*u,2.96+.74*u),(5,1.38+.13*u,2.09),39,3-u*5,3.7)
    elif t<15:
        u=(t-12.5)/2.5
        s.rig((6.36-u*.91,2.34-.55*u,.91),(5,1.95-.46*u,1.82),36,4-u*4,3.4)
    else:
        u=(t-15)/2.5
        s.rig((5.83-.83*u,1.49+.53*u,4.02-.96*u),(5,1.82+.21*u,2.14),36-u*12,0,3.2)

def habitat(s,t):
    s.vacuum()
    s.width=14
    s.shadowCenter=(0,1,2)
    s.earthDir=(-.54,.29,-1)
    s.earthSize=.144
    s.sun=(.91,.33,.52)
    s.sunCol=(3.12,2.82,2.6)
    s.ambient=(.29,.38,.57)
    s.add('base02')
    pressure=smooth(20.5,24,t)
    s.add('oxygen',move(-2.55,1.27,-4.01))
    for j in range(10):
        if pressure*10>=j+1:
            s.add('ready',move(-2.79+.053*j,1.14,-3.963)@scale(.047,.47,.3))
    opened=smooth(27.38,28.51,t)-smooth(30.43,31.46,t)
    s.add('airdoor',move(opened*1.14,0,0))
    for k in (-1,1):
        s.add('ready' if t>=24 else 'standby',move(0,2.25,k*.37))
    s.add('rotor',move(-1.15,1.24,-4.15)@rot(-380*max(0,t-21)*smooth(21,23.62,t),Z))
    s.light((-2.83,2.53,-3.05),(.48,.79,1),3)
    s.light((-.92,1.45,-3.39),(.07,.72,1),pressure*1.8)
    s.light((2.48,2.5,-2.46),(1,.42,.16),5.3)
    s.light((0,2.34,-.69),(.28,.89,1) if pressure==1 else (1,.39,.12),2.3)
    s.light((0,2.3,.7),(.32,.75,1),2.22)
    if 21<t<27:
        for k in range(3):
            steam(s,(-1.6+k*.41,1.19,-4),t,100+k,.19,(.44,.73,.95),.21*pressure,.45)
    for x,z,h in [(-1.38,7.7,.16),(-.38,7.7,.34),(.62,7.7,.105),(-1.38,8.7,.071),(-2.38,7.7,.043),(.62,8.7,.054)]:
        if x==-.38 and t>=39.25: continue
        s.add('ice',move(x,h-1,z))
    if t<20:
        u=(t-17.5)/2.5
        s.rig((7-3*u,1.3+1.1*u,14-3*u),(0,2.39,0),40,-2+u*2,1.5)
    elif t<25:
        u=(t-20)/5
        s.rig((-3.7+2.6*u,1.76-.52*u,-1.59+.27*sin(u*pi)-.27*u),
              (-3.39+2.24*smooth(0,.84,u),1.52-.28*u,-4.1),41,4-4*u,2.3)
    elif t<27.5:
        u=(t-25)/2.5
        s.pilot(move(0,.017,-2.9+2.09*u)@rot(180),walk=24*sin(t*7.8),arms=(0,42*smooth(.52,1,u)))
        s.rig((1.8-.86*u,1.65+.26*u,-4.1+1.41*u),(0,1.4,-1.85+1.56*u),52,-2+2*u,2)
    elif t<35:
        z=-.81+1.16*max(0,t-28.47)
        s.pilot(move(0,.034+.035*abs(sin(t*6)),z)@rot(180),walk=31*sin(t*6) if t>28.47 else 0,
                head=-14*smooth(33,34.8,t),arms=(0,42*(1-smooth(27.5,28.5,t))))
        if t<32.5:
            u=(t-27.5)/5
            s.rig((.37+2.67*u,.91-.41*u,3.5+max(z,0)*.84),(0,1.2,max(0,z)),46,-1+3*u,2.1)
        else:
            u=(t-32.5)/2.5
            s.rig((-3.6+.84*u,.54+.84*u,9.42),(0,.99,z+.71),44,-3+3*u,1.9)
    else:
        mine(s,t)

def mine(s,t):
    swing=0
    for impact in (36.55,37.9,39.25):
        a=t-impact
        swing+=smooth(-1.14,-.34,a)-smooth(-.31,0,a)
        if 0<a<1.42:
            rng=np.random.default_rng(int(impact*100))
            for j in range(19):
                v=rng.uniform([-1,.36,-1],[1,1.51,1])
                p=V(-.38,.33,7.49)+v*a-Y*.91*a*a
                if p[1]>0:
                    s.add('ice',move(*p)@rot(j*126+a*165,X)@scale((.026+j%4*.017)*(1-a/1.42)))
    reach=smooth(40.22,41.85,t)
    lift=29*smooth(39.25,39.74,t)*(1-smooth(40,40.22,t))
    s.pilot(move(0,.02,6.74)@rot(180),arms=(8,50+77*swing+31*reach+lift),
            head=-26+22*smooth(40.65,42.4,t),tool=t<40)
    if t>=39.25:
        f=smooth(40.11,41.55,t)
        a=t-39.25
        s.add('ice',move(-.414,(.24+.09*sin(4*a))*(1-f)+1.43*f,7.56-.24*f)@rot(110*min(a,2.3))@scale(.29-.065*f))
    if t<37.5:
        u=(t-35)/2.5
        s.rig((-2.61+.55*u,1.69-.76*u,8.95),(0,1.05,7.19),43,3-5*u,2.2)
    elif t<40:
        u=(t-37.5)/2.5
        s.rig((-1.55+.37*u,.64-.21*u,8.25),(-.38,.43,7.47),38,3,3.6)
    elif t<42.5:
        u=(t-40)/2.5
        s.rig((-1.49+.64*u,.51+1.42*u,8.76),(-.33,.28+1.27*reach+.13*u,7.45-.48*u),39,1,2)
    else:
        u=(t-42.5)/5
        s.earthDir=(-.37,.34,-1)
        s.rig((2.49+2*u,.66+u*.73,11+u*5),(-2.53,1.92,4.13),42,0,1.1)

def scene(t):
    s=Frame(time=t)
    if t<10: factory(s,t)
    elif t<17.5: fitting(s,t)
    else: habitat(s,t)
    s.fade=smooth(0,.57,t)*(1-smooth(46.5,47.5,t))
    return s

def preview():
    r=Renderer(640,360,1536,build())
    for j,ts in enumerate([[1,3.4,4.8,6,8,9.8,10.35,11.2,12.4,13.2,15.76,17.4],
                          [18.6,20.45,23.8,26,27.8,29.65,31.7,34.3,36,37.91,39.6,45]]):
        sheet=Image.new('RGB',(1200,900))
        for i,t in enumerate(ts):
            p=r.frame(scene,t)
            sheet.paste(p.resize((400,225)),(400*(i%3),225*(i//3)))
        sheet.save(WORK/f'ice{j}.jpg',quality=92)

if __name__=='__main__' and 'preview' in sys.argv:
    preview()

def shoot(tail=False):
    import av
    r=Renderer(1920,1080,3072,build())
    with av.open(str(WORK/('ice-tail.mp4' if tail else 'ice-negative.mp4')),'w') as out:
        v=out.add_stream('libx264',rate=FPS)
        v.width,v.height,v.pix_fmt=1920,1080,'yuv420p'
        v.options={'preset':'veryfast','crf':'11','threads':'6'}
        start=39*FPS if tail else 0
        for n in range(start,int(47.5*FPS)):
            if n%60==0: print('shot',n//60,flush=True)
            pic=r.frame(scene,(n+.5)/FPS,samples=4,fps=FPS)
            f=av.VideoFrame.from_image(pic)
            f.pts=n-start
            out.mux(v.encode(f))
        out.mux(v.encode())

if __name__=='__main__' and ('film' in sys.argv or 'tail' in sys.argv):
    shoot('tail' in sys.argv)

def titles():
    layer=Image.new('RGBA',(1920,1080))
    d=ImageDraw.Draw(layer)
    for x in range(1150):
        d.line((x,0,x,1080),fill=(3,10,23,round(210*(1-smooth(260,1150,x)))))
    def line(y,size,text,color):
        font=ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc',size)
        d.text((123,y),text,font=font,fill=color,anchor='lm')
    line(355,33,'I M M E R S I V E    A E R O N A U T I C S','#aee9ff')
    line(483,136,'沉浸航空学','#fff5e4')
    line(633,63,'月 面 冰 脉   /   0.2','#ffbb62')
    line(741,30,'0.2.0-beta.1     ·     Minecraft 1.21.1     ·     NeoForge','#dce9f6')
    return layer

def finish(use_tail):
    import av
    from ice_sound import soundtrack
    mix=soundtrack()
    title=titles()
    # Deepen lunar shadows, keep the gold highlight rolloff on the factory reels.
    lut=[round(255*(i/255)**1.12) for i in range(256)]
    names=['ice-negative']+(['ice-tail'] if use_tail else [])
    with av.open(str(OUT)+'.mp4','w',options={'movflags':'+faststart'}) as out:
        v=out.add_stream('libx264',rate=FPS)
        v.width,v.height,v.pix_fmt=1920,1080,'yuv420p'
        v.options={'preset':'fast','crf':'16','threads':'6'}
        a=out.add_stream('aac',rate=48000)
        a.layout='stereo'
        a.bit_rate=256000
        n=0
        for name in names:
            with av.open(str(WORK/(name+'.mp4'))) as src:
                src.streams.video[0].thread_type='AUTO'
                for raw in src.decode(video=0):
                    if use_tail and name=='ice-negative' and n==39*FPS: break
                    t=n/FPS
                    im=raw.to_image().point(lut*3)
                    if t>=42.5:
                        amount=smooth(42.5,43.2,t)*(1-smooth(46.5,47.4,t))
                        im.paste(title,(0,0),title.getchannel('A').point(lambda x:x*amount))
                    if n==44*FPS: im.save(str(OUT)+'-封面.jpg',quality=97)
                    f=av.VideoFrame.from_image(im)
                    f.pts=n
                    out.mux(v.encode(f))
                    af=av.AudioFrame.from_ndarray(mix[n*2000:n*2000+2000].T.copy(),format='fltp',layout='stereo')
                    af.sample_rate=48000
                    af.pts=n*2000
                    out.mux(a.encode(af))
                    n+=1
        assert n==1140
        out.mux(v.encode())
        out.mux(a.encode())

if __name__=='__main__' and 'finish' in sys.argv:
    finish('patch-tail' in sys.argv)
