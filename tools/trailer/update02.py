"""Build the 40-second update trailer from the local reels and score."""
from pathlib import Path
import sys
sys.path.insert(0, "run/trailer-libs")
import av
import numpy as np
from scipy.io import wavfile
from PIL import Image, ImageDraw, ImageFont

root = Path("run/trailer")
dest = root / "沉浸航空学-0.2-从工厂到月球"
# Each shot lasts one bar at 96 BPM.
shots = [(30,0),(8,0),(5,16),(7,25),(None,0),(10,36),(13,0),(21,30),
         (22,14),(24,30),(27,24),(31,18),(33,0),(37,0),(40,68),(41,35)]
cards = {
    0: ("IMMERSIVE AERONAUTICS    /    0.2", "去月球，先建一座工厂"),
    1: ("01    /    INDUSTRY", "六套工业多方块，重新布局"),
    2: ("02    /    AIR SEPARATION", "压缩空气，分离出四路产物"),
    3: ("03    /    CHEMISTRY", "两种内衬反应釜，十九道反应"),
    4: ("04    /    实机画面", "隔热储罐满了？红色端口可排掉多余流体"),
    5: ("05    /    ASSEMBLY", "按手册图纸，逐层搭建火箭"),
    6: ("06    /    STAGING", "挂载两枚次级火箭"),
    9: ("07    /    SEPARATION", "双侧分离"),
    11: ("08    /    LUNAR GRAVITY", "在低重力下，跳得更远"),
    12: ("09    /    SAMPLE RETURN", "带一块月岩回家"),
}
def font(size):
    return ImageFont.truetype("C:/Windows/Fonts/msyhbd.ttc", size)

def overlay(index):
    end = index >= 14
    layer = Image.new("RGBA",(1920,1080))
    d = ImageDraw.Draw(layer)
    if end:
        d.rectangle((0,0,1920,1080),fill=(3,11,24,145))
        for y,s,label,color in [(357,34,"IMMERSIVE   AERONAUTICS","#ffc56b"),
                (500,132,"沉浸航空学","white"),(648,51,"0.2.0-beta.1   /   从工厂到月球","#ffc56b"),
                (763,31,"Minecraft 1.21.1    ·    NeoForge    ·    沉浸工程附属","white")]:
            d.text((960,y),label,font=font(s),anchor="mm",fill=color)
    elif index in cards:
        for y in range(600,1080):
            d.line((0,y,1920,y),fill=(4,12,24,int(227*((y-600)/480)**1.3)))
        tag,title = cards[index]
        d.rectangle((116,841,124,961),fill="#ffb347")
        d.text((153,851),tag,font=font(30),anchor="lm",fill="#ffca79")
        d.text((150,927),title,font=font(64),anchor="lm",fill="white")
    return layer

def frames(shot,start):
    if shot is None:
        im = Image.open("run/vent-probe/client/screenshots/vent-drops-tank105.png").convert("RGB")
        for j in range(75):
            w = im.width*(.84-.001*j)
            x,y = im.width*.5,im.height*.46
            yield im.resize((1920,1080),Image.Resampling.BICUBIC,
                            (x-w/2,y-w*9/32,x+w/2,y+w*9/32))
    else:
        with av.open(str(next((root/"masters").glob(f"{shot:02}-*.mp4")))) as src:
            src.streams.video[0].thread_type="AUTO"
            for j,frame in enumerate(src.decode(video=0)):
                if j>=start+75: break
                if j>=start: yield frame.to_image()

sr,music = wavfile.read(root/"composition.wav",mmap=True)
assert sr==48000
parts=[]
for a,b in [(10,25),(65,80),(142.5,152.5)]:
    p=music[int(sr*a):int(sr*b)].copy()
    p[:2400]*=np.linspace(0,1,2400)[:,None]
    p[-2400:]*=np.linspace(1,0,2400)[:,None]
    parts.append(p)
mix=np.concatenate(parts)
t=np.arange(sr*40)/sr
rng=np.random.default_rng(2)
for beat in [0,12.5,17.5,22.5,35]:
    u=np.maximum(t-beat,0)
    mix+=(.09*np.sin(2*np.pi*(44*u+2*(1-np.exp(-20*u))))*np.exp(-4*u))[:,None]
from scipy.signal import butter,sosfilt
noise=sosfilt(butter(2,320,fs=sr,output="sos"),rng.normal(size=t.size))
mix+=(noise*.53*np.clip((t-17.5)*3,0,1)*np.clip((23-t)/2,0,1))[:,None]
mix=np.tanh(mix*(.14/mix.std()))*.92
with av.open(str(dest)+".mp4","w",options={"movflags":"+faststart"}) as out:
    v=out.add_stream("libx264",rate=30)
    v.width,v.height,v.pix_fmt=1920,1080,"yuv420p"
    v.options={"preset":"veryfast","crf":"17"}
    audio=out.add_stream("aac",rate=sr)
    audio.layout="stereo"
    audio.bit_rate=192000
    for i,shot in enumerate(shots):
        print(i,flush=True)
        layer=overlay(i)
        count=0
        for j,im in enumerate(frames(*shot)):
            n=i*75+j
            count+=1
            if i in cards or i>=14:
                rect=layer.getbbox()
                patch=layer.crop(rect)
                if i<14 and j<6:
                    patch.putalpha(patch.getchannel("A").point(lambda x:x*(j+1)/6))
                im.paste(patch,rect,patch)
            if i==14 and j==44: im.save(str(dest)+"-封面.jpg",quality=96)
            if n>1184: im=Image.blend(im,Image.new("RGB",im.size),(n-1184)/15)
            f=av.VideoFrame.from_image(im)
            f.pts=n
            out.mux(v.encode(f))
            af=av.AudioFrame.from_ndarray(np.ascontiguousarray(mix[n*1600:n*1600+1600].T,dtype="float32"),format="fltp",layout="stereo")
            af.sample_rate=sr
            af.pts=n*1600
            out.mux(audio.encode(af))
        assert count==75
    out.mux(v.encode())
    out.mux(audio.encode())
