"""Run from the project root with Pillow, NumPy and PyAV installed."""
from pathlib import Path
from functools import lru_cache
from math import pi, sin, cos
import sys
sys.path.insert(0, 'run/trailer-libs')
import av
import numpy as np
from PIL import Image, ImageDraw, ImageFont

dest = Path('run/trailer/沉浸航空学-0.2-一束金丝')
dest.parent.mkdir(exist_ok=True)
items = Path('src/main/resources/assets/immersive_aeronautics/textures/item')
moon = Image.open('docs/验证/evidence/lunar-02-suit.png').convert('RGB')
gold, white, cyan = '#ffc455','#fff4df','#74e4eb'
W,H=1280,720
y,x=np.mgrid[:H,:W]
light=np.exp(-((x-888)**2+(y-350)**2)/126000)
bg=Image.fromarray((np.array([8,16,25])+light[:,:,None]*[25,34,39]).astype('uint8'))
grid=ImageDraw.Draw(bg,'RGBA')
for k in range(0,W,40):
    grid.line((k,0,k,H),fill=(138,185,196,14))
for k in range(0,H,40):
    grid.line((0,k,W,k),fill=(138,185,196,14))
for k in range(0,W,160):
    for j in range(0,H,160):
        grid.rectangle((k-1,j-1,k+1,j+1),fill='#34424b')

@lru_cache(None)
def font(size):
    return ImageFont.truetype('C:/Windows/Fonts/msyhbd.ttc',size)

@lru_cache(None)
def asset(name):
    if name=='plate_ptfe':
        plate=Image.new('RGBA',(16,16))
        pen=ImageDraw.Draw(plate)
        pen.polygon([(1,10),(9,2),(15,5),(15,7),(7,15),(1,12)],fill='#7e919a')
        pen.polygon([(1,10),(9,2),(15,5),(7,13)],fill='#edf1ec')
        return plate
    return Image.open(items/(name+'.png')).convert('RGBA')

def ease(z):
    z=max(0,min(1,z))
    return z*z*(3-2*z)

def label(x,y,text,size,c=white,anchor='lm'):
    d.text((x,y),text,font=font(size),fill=c,anchor=anchor)

def icon(name,x,y,size):
    if size<2: return
    s=round(size)
    sprite=asset(name).resize((s,s),Image.Resampling.NEAREST)
    im.paste(sprite,(round(x-s/2),round(y-s/2)),sprite)

def roller(x,y,r,t):
    for dr,c in [(0,'#070f17'),(5,'#80969f'),(10,'#344754'),(21,'#152435')]:
        d.ellipse((x-r+dr,y-r+dr,x+r-dr,y+r-dr),fill=c)
    for k in range(6):
        a=k*pi/3+t*pi
        u,v=x+(r-17)*cos(a),y+(r-17)*sin(a)
        d.rectangle((u-3,v-3,u+3,v+3),fill=gold)
    d.rectangle((x-9,y-9,x+9,y+9),fill='#9fb8bc')

def machine(i,t):
    # A cutaway of the spinning head, then a shuttle laying one row at a time.
    reveal=ease(t/.55)*(1-ease((t-2.55)/.6))
    if i==0:
        for j in range(12):
            y=280+j*12
            d.line((685,y,884,y,1010,294+j*4,1114,294+j*4),fill='#b87826',width=4)
            a=685+(t*220+j*8)%190
            d.line((a,y,a+22,y),fill='#fff396',width=4)
        for k in range(5):
            d.rectangle((594+16*k,245,607+16*k,450),fill=['#344553','#61727b'][k%2])
        d.rectangle((674,264,702,429),fill=gold)
        roller(1006,396,62,t)
        roller(1006,233,62,-t)
        roller(1118,316,66,t)
    else:
        for j in range(23):
            x=720+j*14
            d.line((x,188,x,518),fill='#a2732c',width=5)
        rows=int(23*ease(t/2.65))
        for j in range(rows):
            y=196+j*14
            d.line((710,y,1040,y),fill=gold,width=12)
            for k in range(j%2,23,2):
                x=720+k*14
                d.rectangle((x-5,y-6,x+5,y+6),fill='#ffe592')
        u=880-176*cos(t*pi*5)
        y=196+rows*14
        d.rectangle((u-42,y-10,u+42,y+10),fill=cyan)
        for x in (667,1094):
            roller(x,351,44,t)
    d.rectangle((550,135,1220,565),fill=(12,23,32,int(255*(1-reveal))))
    if i==1:
        for y in (289,411):
            icon('aramid_fiber',880,y,130*(1-ease(t/.6)))
    for y in ([289,411] if i==0 else [350]):
        icon(['aramid_fiber','aramid_fabric'][i],880,y,(130 if i==0 else 154)*ease((t-2.58)/.56))

def assembly(i,t):
    start=ease(t/.68)
    close=ease((t-2.3)/.68)
    offsets=[('aramid_fabric',0,-1),('insulating_liner',-1,0),
             ('insulating_liner',1,0),('plate_ptfe',0,0),('chemical_resistant_seal',0,1)]
    if i==3:
        offsets=[('suit_liner',0,0),('composite_plating',-1,0),
                 ('composite_plating',1,0),('oxygen_tank',0,-1)]
    for k,(name,a,b) in enumerate(offsets):
        p=ease((t-.38-.17*k)/.5) if k else start
        x=880+a*149*(1-close)
        y=350+b*149*(1-close)*(start if not k else 1)
        r=int(69*p*(1-close))
        if r>0:
            d.rectangle((x-r,y-r,x+r,y+r),outline='#637985',width=2)
        size=(112*p if k else 154-42*p)*(1-close)
        icon(name,x,y,size)
    icon(['suit_liner','space_suit'][i-2],880,350,154*ease((t-2.74)/.44))

copy=[
 ('SPINNING','一束金丝','250 mB 芳纶纺丝原液','湿法纺出两束芳纶纤维'),
 ('WEAVING','经纬交错','工业编织机交错经纬','两束纤维织成一块芳纶布'),
 ('REINFORCEMENT','把布藏进内衬','用芳纶布做增强层','合成气密防护内衬'),
 ('ASSEMBLY','装入氧气瓶','内衬两侧装上复合护板','接入空氧气瓶，制成航天服上装'),
 ('OXYGEN','出门前，充满氧','从隔热储罐补给常温氧气','上装可储存 1,000 mB')]

def frame(n):
    global im,d
    i=min(5,n//120)
    t=n/30-i*4
    im=bg.copy()
    d=ImageDraw.Draw(im,'RGBA')
    if i<5:
        tag,title,line1,line2=copy[i]
        label(74,77,'沉浸航空学     /     0.2',25,gold)
        label(1206,77,'IMMERSIVE   AERONAUTICS',18,'#a0b5bc','rm')
        if i<2: machine(i,t)
        elif i<4: assembly(i,t)
        else:
            r=77+int(64*ease(t/.6))
            icon('space_suit',880,345,2*r)
            p=ease((t-.35)/2.85)
            for j in range(40):
                x=642+j*12
                d.rectangle((x,531,x+8,557),fill=cyan if j<40*p else '#344553')
            label(880,495,f'{int(p*1000):,} mB',27,cyan,'mm')
        shift=int(26*(1-ease(t/.38)))
        label(75+shift,220,f'0{i+1}   /   '+tag,21,gold)
        label(70+shift,302,title,55)
        label(75,397,line1,27)
        label(75,445,line2,27,'#b1cbd0')
        d.line((75,641,1205,641),fill='#445566',width=3)
        a=75+1130*n/600
        d.line((75,641,a,641),fill=gold,width=4)
        d.rectangle((a-6,635,a+6,647),fill=gold)
    else:
        w=moon.width*(.57-.057*ease(t/5))
        h=w*H/W
        x,y=moon.width*.375,moon.height*.547
        im=moon.resize((W,H),Image.Resampling.BICUBIC,(x-w/2,y-h/2,x+w/2,y+h/2))
        d=ImageDraw.Draw(im,'RGBA')
        for x in range(900):
            d.line((x,0,x,H),fill=(5,13,22,int(247*(1-ease((x-240)/655)))))
        label(75,209,'IMMERSIVE   AERONAUTICS',23,gold)
        label(70,306,'沉浸航空学',84)
        label(75,414,'从一束金丝，到一次月面行走',32)
        label(75,516,'0.2.0-beta.1    /    Minecraft 1.21.1',24,cyan)
        if t<.35: d.rectangle((0,0,W,H),fill=(116,228,235,int(218*(1-ease(t/.35)))))
        if t>4.35: d.rectangle((0,0,W,H),fill=(0,0,0,int(255*ease((t-4.35)/.6))))
    return im

# Original 120 BPM score. Shuttle ticks turn into a two-note oxygen chime.
sr=48000
mix=np.zeros((25*sr,2))
rng=np.random.default_rng(22)
def note(at,hz,length,level,pan=0,kind='tone'):
    j=int(at*sr)
    buf=mix[j:j+int(length*sr)]
    t=np.arange(len(buf))/sr
    phase=2*pi*hz*t
    sound=np.sin(phase)+.23*np.sin(phase*2.003)+.1*np.sin(phase*3)
    attack=.012
    if kind=='pad':
        sound+=np.sin(phase*1.004)
        attack=.46
    if kind=='hit':
        sound=np.sin(phase+12*(1-np.exp(-42*t)))
        attack=.002
    if kind=='tick':
        sound=rng.normal(size=len(t))
        attack=.001
    env=np.minimum(t/attack,1)*np.exp(-4*t/length)*np.minimum((length-t)*20,1)
    buf+=(env*level*sound)[:,None]*[1-pan,1+pan]

for bar,root in enumerate([146.83,174.61,130.81,196,146.83,174.61,130.81,196,174.61,196,146.83,146.83]):
    at=2*bar
    chord=[1,1.189 if root==146.83 else 1.26,1.498,2.244]
    for j,f in enumerate(chord):
        note(at,root*f,4,.035,.16*j-.25,'pad')
    note(at,root/2,2.4,.19)
    if bar<10:
        for j,k in enumerate([0,2,1,3,2,1,0,2]):
            note(at+j/4,root*2*chord[k],.68,.056,sin(j)*.54)
            note(at+j/4,0,.083,.046,(-1)**j*.42,'tick')
        for j in (0,1,1.75):
            note(at+j,52,.4,.26,0,'hit')
for at in (3,7,11,15,19,19.5,20):
    note(at,880 if at<19.5 else 1174.66,1.65,.092)
mix[-sr:]*=np.linspace(1,0,sr)[:,None]
mix=np.tanh(mix*1.65).astype('float32')
with av.open(str(dest)+'.mp4','w',options={'movflags':'+faststart'}) as out:
    v=out.add_stream('libx264',rate=30)
    v.width,v.height,v.pix_fmt=W,H,'yuv420p'
    v.options={'preset':'veryfast','crf':'15'}
    a=out.add_stream('aac',rate=sr)
    a.layout='stereo'
    a.bit_rate=192000
    for n in range(750):
        pic=frame(n)
        if n==670: pic.save(str(dest)+'-封面.jpg',quality=97)
        f=av.VideoFrame.from_image(pic)
        f.pts=n
        out.mux(v.encode(f))
        af=av.AudioFrame.from_ndarray(mix[n*1600:n*1600+1600].T.copy(),format='fltp',layout='stereo')
        af.sample_rate=sr
        af.pts=n*1600
        out.mux(a.encode(af))
    out.mux(v.encode())
    out.mux(a.encode())
