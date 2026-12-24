"""Render a small proof strip or table of shots to locate framing and continuity issues."""
from PIL import Image, ImageDraw
from geometry import WORK
from cut import EDL, TIMES


def sheet(paths, name, columns=3,w=448):
    h=w*9//16
    out=Image.new("RGB",(w*columns,(h+20)*((len(paths)+columns-1)//columns)),(19,23,31))
    pen=ImageDraw.Draw(out)
    for i,(key,path) in enumerate(paths):
        with Image.open(path) as f:
            x,y=(i%columns)*w,(i//columns)*(h+20)
            out.paste(f.resize((w,h)),(x,y))
            pen.text((x+6,y+h+2),key,fill=(225,231,235))
    out.save(WORK / (name+".jpg"),quality=92)


def proof(a,b,name="pre"):
    sheet([(f"{i} {EDL[i][1]}  {j}",WORK / f"{name}{i:02}-{j}.jpg") for i in range(a,b) for j in range(3)],f"review{a}")


if __name__=="__main__":
    from cut import sequence
    from render import Renderer
    import sys
    a,b=map(int,sys.argv[1:3])
    r=Renderer(768,432)
    for i in range(a,b):
        dt=TIMES[i+1]-TIMES[i]
        for j,f in enumerate([.035,.53,.973]):
            r.frame(sequence,TIMES[i]+dt*f).save(WORK / f"pre{i:02}-{j}.jpg",quality=93)
    for i in range(a,b,5):
        proof(i,min(i+5,b))
