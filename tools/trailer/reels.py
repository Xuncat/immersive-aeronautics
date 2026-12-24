"""Render each scene to a high-quality RGB intermediate for flexible grading and titles."""
from pathlib import Path
from fractions import Fraction
import time
import av
import numpy as np
from PIL import Image

from cut import EDL, TIMES, sequence, DURATION
from geometry import WORK

FPS=30
WIDTH,HEIGHT=1920,1080
FRAMES=int(DURATION*FPS)
REEL=WORK / "masters"


def clip(i):
    return REEL / f"{i:02}-{EDL[i][1]}.mp4"


def span(i):
    return range(round(TIMES[i]*FPS),round(TIMES[i+1]*FPS))


def render(shots, samples, replace):
    from render import Renderer
    REEL.mkdir(exist_ok=True,parents=True)
    r=Renderer(WIDTH,HEIGHT,4096)
    print(f"Output {FRAMES} frames at {FPS} fps, {samples} subframes",flush=True)
    start=time.monotonic()
    count=0
    for i in shots:
        path=clip(i)
        if path.is_file() and not replace:
            with av.open(str(path)) as f:
                assert f.streams.video[0].frames==len(span(i))
            continue
        tmp=path.with_suffix(".rendering.mp4")
        t0=time.monotonic()
        with av.open(str(tmp),"w") as target:
            stream=target.add_stream("libx264rgb",rate=FPS)
            stream.pix_fmt="rgb24"
            stream.width,stream.height=WIDTH,HEIGHT
            stream.options={"crf":"8","preset":"veryfast","threads":"4","g":"30"}
            for j,n in enumerate(span(i)):
                im=r.frame(sequence,(n+.5)/FPS,samples=samples,fps=FPS)
                frame=av.VideoFrame.from_ndarray(np.asarray(im),format="rgb24")
                frame.pts=j
                frame.time_base=Fraction(1,FPS)
                for packet in stream.encode(frame):
                    target.mux(packet)
                count+=1
                if (j+1)%60==0:
                    print(path.stem,j+1,"of",len(span(i)),round(time.monotonic()-t0,2),"s",flush=True)
            for packet in stream.encode():
                target.mux(packet)
        with av.open(str(tmp)) as check:
            assert check.streams.video[0].frames==len(span(i))
        tmp.replace(path)
        print("DONE",path.stem,round(time.monotonic()-t0,2),"s",count,"frames,",
              round(count/(time.monotonic()-start),2),"fps",round(path.stat().st_size/1e6,2),"MB",flush=True)


def frames(shots=range(len(EDL)-1)):
    for i in shots:
        with av.open(str(clip(i))) as src:
            video=src.streams.video[0]
            video.thread_type="AUTO"
            video.codec_context.thread_count=3
            assert video.frames==len(span(i))
            k=0
            for k,frame in enumerate(src.decode(video=0),1):
                yield (span(i).start+k-1), Image.fromarray(frame.to_ndarray(format="rgb24"))
            assert k==len(span(i))


if __name__=="__main__":
    import argparse
    opts=argparse.ArgumentParser()
    opts.add_argument("--shots",type=int,nargs="+",default=range(len(EDL)-1))
    opts.add_argument("--samples",type=int,default=8)
    opts.add_argument("--replace",action="store_true")
    settings=opts.parse_args()
    render(settings.shots,settings.samples,settings.replace)
