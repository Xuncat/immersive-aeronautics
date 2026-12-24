"""Flight communications shared between the sound mix, caption burn-in and SRT."""
from pathlib import Path
import numpy as np
from scipy.signal import resample_poly
from scipy.io import wavfile
from score import SR, N, Track, slope, norm, filter_, event, clock, noise, rng
from geometry import WORK

# In, out, channel, take, line. The final flag selects graphic numerals during countdown.
LINES=[
    (.84,4.40,"base","short","远航一号，听得到吗？"),
    (47.81,49.77,"computer","tank","主船加注完成。"),
    (50.02,52.32,"computer","ready","返航燃料已预留。"),
    (55.76,57.48,"computer","door","舱门已锁定。"),
    (58.06,59.77,"computer","orbit","目标，月球。"),
    (60.,60.78,"control","four","四"),
    (61.,61.78,"control","three","三"),
    (62.,62.78,"control","two","二"),
    (63.,63.78,"control","one","一"),
    (63.95,65.04,"control","fire","点火！"),
    (75.71,77.53,"computer","sep","两侧分离。"),
    (84.81,86.66,"computer","cruise","进入巡航。"),
    (103.65,105.18,"computer","touch","接触月面。"),
    (110.14,112.03,"pilot","answer","地面，收到。"),
    (112.51,114.68,"pilot","home","我看见家了。"),
    (116.99,119.92,"pilot","sample","月壤装舱，请求返航。"),
    (120.21,121.93,"base","go","允许返航。"),
    (125.41,127.18,"computer","entry","开始再入。"),
    (132.73,134.59,"computer","level","姿态正常。"),
    (139.62,142.86,"base","end","远航一号，欢迎回家。"),
]


def synthesize(takes):
    """Optional regeneration on a Chinese Windows installation with System.Speech."""
    import subprocess, json
    folder=WORK / "radio"
    folder.mkdir(parents=True,exist_ok=True)
    names={"pilot":"Kangkang","control":"Yaoyao","computer":"Huihui","base":"Yaoyao"}
    entries=[{"who":names[ch],"id":key,"text":("返航燃料，已预留。" if key=="ready" else text+("。" if len(text)==1 else ""))}
             for _,_,ch,key,text in takes]
    (folder / "takes.json").write_text(json.dumps(entries,ensure_ascii=False),encoding="utf-8")
    ps=r"""
$ErrorActionPreference="Stop"
Add-Type -AssemblyName System.Speech
$v=[System.Speech.Synthesis.SpeechSynthesizer]::new()
try {
  foreach($line in (Get-Content -LiteralPath "takes.json" -Raw -Encoding UTF8 | ConvertFrom-Json)) {
    $v.SelectVoice("Microsoft "+$line.who)
    $v.Rate=-1
    $v.SetOutputToWaveFile((Join-Path (Get-Location) ($line.who+"-"+$line.id+".wav")))
    $v.Speak($line.text)
    $v.SetOutputToNull()
  }
} finally { $v.Dispose() }
"""
    subprocess.run(["pwsh","-NoProfile","-Command",ps],cwd=folder,check=True)


def take(channel,name,duration):
    speaker,speed,lo,hi={
        "base":("Yaoyao",.957,305,3610),
        "computer":("Huihui",1.08,185,5290),
        "control":("Yaoyao",.94,330,3820),
        "pilot":("Kangkang",.811,270,2880)
    }[channel]
    path=WORK / "radio" / f"{speaker}-{name}.wav"
    sr,a=wavfile.read(path)
    x=a.astype("f")/32768.
    edge=np.flatnonzero(abs(x)>.0033)
    x=x[max(0,edge[0]-int(sr*.027)):edge[-1]+int(sr*.046)]
    rate=max(speed,len(x)/(sr*(duration-.10)))
    x=resample_poly(x,SR,round(sr*rate)).astype("f")
    x=filter_(x,(lo,hi),"band",3)
    x=norm(x)
    # Narrow bandwidth, saturate the voice channel, add a faint delayed reflection.
    x=np.tanh(x*.71)
    x=filter_(x,(lo,hi),"band",2)
    x=norm(x)
    t=np.arange(len(x),dtype="f")/SR
    x=x*event(t,.012,.029)
    if channel!="computer":
        x=x*(.89+.09*np.sin(145*t)+.02*np.sin(411*t))
        x+=noise(t,1450,4210)*.019*event(t,.01,.055)
    return x


def radio_mix():
    bus=Track()
    gain=np.zeros(N,dtype="f")
    for start,end,channel,name,text in LINES:
        x=take(channel,name,end-start)
        dt=len(x)/SR
        print(f"{name:10s} {start:6.2f}–{start+dt:.2f}   {text}")
        db=-15.84 if channel=="computer" else -15.22
        if name in ("short","answer","home","end"):
            db-=1.95
        if name in ("fire","sep","entry","level"):
            db+=.9
        bus.put(start,x,db)
        bus.put(start+.062,x,db-20.,-.64)
        bus.put(start+.096,x,db-23.,.58)
        fade=.25
        a=round((start-fade)*SR)
        t=clock(dt+fade+.44)
        gain[a:a+len(t)]=np.maximum(gain[a:a+len(t)],event(t,fade,.44))
        if channel=="computer":
            t=clock(.126)
            bus.put(start-.134,np.sin(t*2*np.pi*954.)*event(t,.008,.096),-26.8)
        else:
            t=clock(dt+.33)
            tail=filter_(noise(t,430,6500),(1850,4600),"band")
            amp=.095+.42*np.exp(-((t-.063)*26)**2)+.41*np.exp(-((t-t[-1]+.076)*26)**2)
            bus.put(start-.147,tail*amp*event(t,.004,.021),-23.1)
            if channel not in ("control",) and name not in ("answer",):
                t=clock(.065)
                bus.put(start+dt+.043,np.sin(t*2*np.pi*1150.)*event(t,.002,.016),-26.)
    return bus.buf,gain


def subtitle(path):
    def stamp(sec):
        n=int(round(sec*1000))
        return f"{n//3600000:02d}:{n//60000%60:02d}:{n//1000%60:02d},{n%1000:03d}"
    lines=[f"{j}\n{stamp(a)} --> {stamp(b)}\n{text}\n" for j,(a,b,_,_,text) in enumerate(LINES,1)]
    Path(path).write_text("\n".join(lines),encoding="utf-8-sig")


if __name__=="__main__":
    import sys
    if "--synthesize" in sys.argv:
        synthesize(LINES)
    audio,duck=radio_mix()
    wavfile.write(WORK / "comms.wav",SR,audio)
    np.save(WORK / "duck.npy",duck)
