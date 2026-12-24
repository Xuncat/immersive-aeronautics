"""In-process H.264 and AAC muxing. Video is delivered as 8-bit BT.709 limited range."""
from fractions import Fraction
import av
import numpy as np

RATE = 48000


def write(path, images, w, h, fps, soundtrack, crf=16, preset="medium", title="地月往返 · 沉浸航空学"):
    with av.open(str(path), mode="w", format="mp4", options={"movflags":"+faststart"}) as out:
        out.metadata.update(title=title, artist="Immersive Aeronautics", comment="模组宣传片 · 三维演绎")
        video=out.add_stream("libx264",rate=fps)
        video.width=w
        video.height=h
        video.pix_fmt="yuv420p"
        video.codec_context.colorspace=1
        video.codec_context.color_primaries=1
        video.codec_context.color_trc=1
        video.codec_context.color_range=1
        video.options={"crf":str(crf),"preset":preset,"maxrate":"24M","bufsize":"48M",
                       "g":str(2*fps),"threads":"6","x264-params":"aq-mode=3:aq-strength=0.86"}
        if soundtrack is not None:
            audio=out.add_stream("aac",rate=RATE)
            audio.layout="stereo"
            audio.bit_rate=256000
            at=0
        for j,im in enumerate(images):
            frame=av.VideoFrame.from_ndarray(np.asarray(im),format="rgb24")
            frame=frame.reformat(format="yuv420p",dst_colorspace="ITU709")
            frame.pts=j
            frame.time_base=Fraction(1,fps)
            for packet in video.encode(frame):
                out.mux(packet)
            if soundtrack is not None:
                while at < min(len(soundtrack), (j+1)*RATE//fps):
                    chunk=np.ascontiguousarray(soundtrack[at:at+1024].T,dtype="f")
                    sound=av.AudioFrame.from_ndarray(chunk,format="fltp",layout="stereo")
                    sound.sample_rate=RATE
                    sound.pts=at
                    sound.time_base=Fraction(1,RATE)
                    at+=sound.samples
                    for packet in audio.encode(sound):
                        out.mux(packet)
        for packet in video.encode():
            out.mux(packet)
        if soundtrack is not None:
            assert at==len(soundtrack)==(j+1)*RATE//fps
            for packet in audio.encode():
                out.mux(packet)


if __name__ == "__main__":
    from render import Renderer, Frame, WORK, rot, Z, move
    import time
    def shot(t):
        s=Frame(time=t)
        s.vacuum(False)
        s.ship(rot(-56,Z) @ move(0,-15,0))
        s.earthDir=(.27,-.48,-1)
        s.earthSize=.55
        s.rig((7-t*1.6,4,29),(0,0,0),45,-9)
        return s
    r=Renderer(1920,1080)
    audio=np.sin(2*np.pi*440*np.arange(RATE)/RATE)*.05
    path=WORK / "mux-test.mp4"
    t=time.monotonic()
    write(path,(r.frame(shot,i/30,1) for i in range(30)),1920,1080,30,np.stack([audio,audio],1))
    print("elapsed",time.monotonic()-t)
    with av.open(str(path)) as inp:
        frames=list(inp.decode(video=0))
        assert len(frames)==30
        print(inp.streams.video[0],len(frames),frames[-1].time)
        frames[14].to_image().save(WORK / "orbital-test.jpg",quality=96)
    with av.open(str(path)) as inp:
        samples=sum(s.samples for s in inp.decode(audio=0))
        print(inp.streams.audio[0],samples)
        assert RATE<=samples<RATE+1024
