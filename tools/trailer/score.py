"""Original score for Earth–Moon. D minor, 96 BPM, 61 bars. All instruments synthesized."""
from functools import lru_cache
from math import sin,cos
import numpy as np
from scipy import signal
from scipy.io import wavfile
from cut import DURATION
from geometry import WORK

SR=48000
N=round(DURATION*SR)
TAU=2*np.pi
B=.625
BAR=4*B
rng=np.random.default_rng(2708)


def clock(length):
    return np.arange(round(SR*length),dtype="f")/SR


def level(db):
    return 10.**(db/20.)


def slope(a,b,t):
    k=np.clip((t-a)/(b-a),0,1)
    return k*k*(3.-2.*k)


def event(t,attack,release):
    return slope(0.,attack,t)*slope(t[-1],t[-1]-release,t)


def hz(note):
    return 440*2**((note-69)/12.)


def filter_(x,cut,kind="low",order=2):
    sos=signal.butter(order,cut,btype=kind,output="sos",fs=SR)
    return signal.sosfilt(sos,x,axis=0).astype("f")


def noise(t,lo,hi):
    return norm(filter_(rng.standard_normal(t.shape,dtype="f"),(lo,hi),"band"))


def norm(x):
    return x/max(1.e-6,float(np.sqrt((x*x).mean())))


def sig(x):
    return x/max(.0001,float(abs(x).max()))


class Track:
    def __init__(self,frames=N):
        self.buf=np.zeros((frames,2),dtype="f")

    def put(self,start,x,db=0,pan=0):
        pos=int(round(start*SR))
        skip=max(0,-pos)
        l=min(len(self.buf)-max(pos,0),len(x)-skip)
        if l<=0:
            return
        a=(1.+pan)*np.pi/4.
        stereo=level(db)*np.array([np.cos(a),np.sin(a)],dtype="f")
        self.buf[max(pos,0):max(pos,0)+l]+=x[skip:skip+l].reshape(l,-1)*stereo

    def reverb(self,tail=3.6,wet=.29,pre=.034):
        t=clock(tail)
        impulse=np.empty((len(t),2),dtype="f")
        for ch in [0,1]:
            a=filter_(rng.normal(size=len(t)).astype("f"),(165,6900),"band",1)*np.exp(-t*10/tail)
            a+=filter_(rng.normal(size=len(t)).astype("f"),(217,1600),"band",2)*np.exp(-t*5/tail)
            a*=slope(pre,pre+.064,t)
            a/=np.sqrt(np.sum(a*a))
            for delay,g in ((.042,.16),(.069,.21),(.117,.13),(.168,.1)):
                a[int(SR*(delay+rng.random()*.016))]+=g
            impulse[:,ch]=a
        for i in (0,1):
            y=signal.oaconvolve(self.buf[:,i],impulse[:,i],mode="full")
            self.buf[:,i]+=y[:len(self.buf)]*wet

    def delay(self,delay=B*.75,wet=.21):
        for j in range(3,0,-1):
            n=int(round(SR*delay*j))
            self.buf[n:]+=wet**j*self.buf[:-n,::(-1 if j%2 else 1)]


@lru_cache(maxsize=70)
def keys(note,bright=False):
    t=clock(4.1 if not bright else 2.1)
    v=hz(note)
    a=np.zeros_like(t)
    for j,g in enumerate([1.,.56,.21,.14,.074,.04,.047,.036,.025,.012,.014]):
        k=j+1
        z=v*k*(1.+.000096*k*k)
        if z>12300:
            break
        p=TAU*z*t
        harmonic=np.sin(p+.12*j)+.58*np.sin(p*1.00147+.04*k)+.37*np.sin(p*.9983-.4)
        a+=harmonic*g*np.exp(-t*(.76+.00086*v)*(.77+k*.36))
    hammer=noise(t,.8*v,4.5*v if v<1800 else 9000)*np.exp(-t*44.)
    a+=hammer*.13
    if bright:
        a+=.975*np.sin(TAU*v*t+.56*np.sin(TAU*v*3.008*t)*np.exp(-8*t))*np.exp(-5.8*t)
        a*=np.exp(-t*3.55)
    return sig(a*event(t,.005 if not bright else .002,.28))


@lru_cache(maxsize=58)
def strings(note,duration,open_):
    """Bowed, mildly detuned voices with an independent swell for each desk."""
    f=hz(note)
    t=clock(duration+1.)
    a=np.zeros((len(t),2),dtype="f")
    for j,detune in enumerate([-.0061,.0046,-.0027,.0014,.0077,-.0082]):
        offset=rng.random()*TAU
        vib=.00107*f*np.sin(t*(24.+rng.random()*8.)+offset)
        main=TAU*f*(1.+detune)*t+vib*.26+offset
        main+=.11*np.sin(t*6.3+offset)
        voice=np.zeros_like(t)
        for k in range(1,13 if open_ else 8):
            if k*f>8700:
                break
            voice+=np.sin(main*k+.21*k)*(1./k**(1.18 if open_ else 1.59))
        voice*=.8+.19*np.sin(t*3.+offset)
        a[:,j%2]+=voice
        a[:,1-j%2]+=voice*.29
    a*=event(t,.44 if open_ else .62,.97)[:,None]
    return .18*norm(a)


@lru_cache(maxsize=60)
def horn(note,length):
    t=clock(length+.44)
    f=hz(note)
    swell=slope(.015,min(.34,length*.38),t)*slope(length+.4,length-.03,t)
    a=np.zeros_like(t)
    for j,detune in enumerate([1.,.9967,1.0043]):
        v=TAU*t*f*detune+.055*f/200.*np.sin(t*32.+j)*slope(.16,.67,t)
        v+=.57*np.exp(-t*21.)+.05*np.sin(t*5.1+j)
        for k,g in enumerate([1.,.82,.69,.46,.3,.25,.156,.082,.06,.04,.03],1):
            a+=np.sin(v*k+.208*k*j)*g*(1. if k<3 else .17+.83*swell)
    env=event(t,min(length*.35,.18),.49)
    return .29*norm(np.tanh(a*.23)*env)


@lru_cache(maxsize=60)
def pulse(note,duration,hard):
    t=clock(duration)
    f=hz(note)
    p=TAU*t*f+.55*np.exp(-t*21.)
    sub=np.sin(p)+.31*np.sin(2.*p)+.24*np.sin(3.*p)+.06*np.sin(5.*p)
    if hard:
        sub+=np.exp(-t*8.)*(.38*np.sin(3.01*p)+.15*np.sin(6.98*p)+.19*np.sin(5.01*p))
    return np.tanh(sub*1.36)*event(t,.014,min(.33,duration*.48))*np.exp(-t*(1.53 if hard else .14))


def drumkit():
    t=clock(1.05)
    k=TAU*(44.*t-1.79*np.exp(-37*t)-.38*np.exp(-108*t))
    kick=.85*np.sin(k)*np.exp(-5.18*t)
    kick+=.23*np.sin(k*1.99)*np.exp(-15.*t)+.31*noise(t,780,4670)*np.exp(-181.*t)
    kick=sig(np.tanh(1.68*kick)*event(t,.001,.28))
    s=TAU*(168*t-.56*np.exp(-t*44))
    snare=np.sin(s)*np.exp(-21*t)+.62*np.sin(1.57*s)*np.exp(-28*t)
    snare+=noise(t,870,3700)*np.exp(-12*t)*.65+noise(t,3180,12800)*np.exp(-19.*t)*.59
    snare=sig(np.tanh(snare*.8)*event(t,.002,.35))
    hat=sig((noise(t,6390,15700)+.29*np.sin(t*55781))*np.exp(-t*48.)*event(t,.002,.2))
    openhat=sig((noise(t,5900,13200)+.21*np.sin(t*52724))*np.exp(-t*10.)*event(t,.004,.2))
    toms=[]
    for f in [58.,83.,117.]:
        p=TAU*(t*f-1.1*np.exp(-18*t))
        y=(np.sin(p)*.76+.33*np.sin(p*1.628)+.17*np.sin(2.2*p))*np.exp(-t*5.73)
        y+=noise(t,370.,1460.)*.32*np.exp(-t*48.)
        toms.append(sig(np.tanh(y*1.74)*event(t,.003,.23)))
    return kick,snare,hat,openhat,toms


# D minor, Bb major 7, F add9, C suspended. The final tonic opens into D major.
CHORDS={
    "d":(26, [50,57,62,65,69]), "d9":(26,[45,53,57,62,64]),
    "b":(34, [46,53,57,62,65]), "f":(29,[48,53,57,60,67]),
    "c":(36,[48,55,60,64,67]), "g":(31,[43,50,58,62,65]),
    "a":(33,[45,52,57,62,64]), "A":(33,[45,52,57,61,64]),
    "e":(28,[47,52,55,62,64]), "B":(35,[47,54,59,62,66]),
    "G":(31,[43,50,59,62,69]), "D":(26,[50,57,62,66,69]),
    "Ds":(26,[50,57,62,64,69]), "F#":(30,[42,49,57,62,66]),
}
ORDER=("""
d9 d9 d9 b d9 a b c
d b f c d b g a
d b f c g b a A
- -
d b f c d b g c
d9 b f c a g b a
d9 d9 b a d9 A
d b g A B G D a
G a D G D
""").split()
assert len(ORDER)==61, len(ORDER)


def music():
    bed,solo,arps,low,drums,hits=(Track() for j in range(6))
    kick,snare,hat,openhat,toms=drumkit()
    for bar,key in enumerate(ORDER):
        t=BAR*bar
        if key=="-":
            continue
        root,notes=CHORDS[key]
        strong=bar in [*range(13,21),*range(26,34),*range(48,58)]
        soft=bar<2 or 34<=bar<=47 or bar>=58
        volume=-12.7 if strong else -18.2 if soft else -15.5
        if bar<2:
            volume=-24
        for j,n in enumerate(notes):
            bed.put(t-.24+.013*j,strings(n,BAR,strong),volume-abs(j-1)*.48,[-.43,.32,-.23,.52,-.18][j])
        if strong:
            bed.put(t-.16,strings(root+12,BAR,True),volume+.65,.11)
        low.put(t,pulse(root,BAR+.1,False),-11.1 if strong else (-18.7 if soft else -14.1))
        if (4<=bar<23 or strong):
            accents=[0,1.5,2.5,3.5] if bar%2==0 else [0,.75,1.5,2.,2.75,3.5]
            for tick in accents:
                n=root+(12 if tick not in (2.5,3.5) else 19)
                low.put(t+B*tick,pulse(n,B*.44,True),(-13.7 if strong else -17.9)-tick*.6)
        if 4<=bar<23 or strong or 38<=bar<42 or 45<=bar<48:
            pattern=[0,2,3,2,1,3,4,2] if bar%2==0 else [1,3,2,4,2,1,2,3]
            for j,v in enumerate(pattern):
                if not strong and ((j+bar)%3==1):
                    continue
                n=notes[v]+(12 if j%4!=0 else 0)
                arps.put(t+j*.5*B+rng.uniform(-.009,.009),keys(n,True),
                         (-16.4 if strong else -20.)+rng.uniform(-1.7,.85)-j%2,.41*sin(j*5.4))
                if strong and j%2==1:
                    arps.put(t+(j*.5+.25)*B,keys(notes[1]+12,True),-22.5,.37*cos(j*3.6))
        if not (4<=bar<22 or strong or (bar==23 or bar==46)):
            continue
        loud=-2.3 if strong else -5.7
        for tick in ([0,1.5,2,3.25] if bar%4==3 else [0,1.5,2.5] if strong else [0,2.5]):
            drums.put(t+B*tick,kick,loud-(2.8 if tick%1 else 0))
        for tick in ([1,3] if strong else [2]):
            hits.put(t+B*tick+.009,snare,loud-4.,-.1)
            hits.put(t+B*tick+.04,snare,loud-11.3,.37)
            drums.put(t+B*tick,toms[2],loud-8.)
        for j in range(8):
            drums.put(t+B*j*.5+(.011 if j%2 else 0),hat,loud-(15.1 if j%2 else 20.)+rng.uniform(-1,1),.36*(-1)**j)
        if strong:
            for tick in [1.5,3.5]:
                drums.put(t+B*tick,openhat,loud-17.,-.16)
        if bar%4==1 or bar in (12,23,47,51,55):
            for j,tick in enumerate([2.5,3.,3.25,3.5,3.75]):
                hits.put(t+B*tick,toms[[0,2,1,0,1][j]],loud-4.-j%2*2.,-.42+j*.177)
    # Bell statement, industrial answer, reprise outside the lunar atmosphere.
    for bar,phrase,db in [
        (0,[(0,74),(2.5,76),(6.5,69)],-22.),
        (2,[(0,62),(1.5,65),(2,69),(3.5,72),(4.5,69),(6.,65),(7.5,64)],-12.7),
        (8,[(0,74),(1,76),(2.,77),(3.5,81),(5.5,77),(6.75,72),(7.5,69)],-15.),
        (20,[(0,67),(1.5,69),(2.5,74),(4.,77),(5.5,76),(6.,74),(8.,69),(11.,73),(12.,76)],-14.3),
        (34,[(0,74),(1.5,76),(2,77),(4.,81),(6.5,77),(7.5,76),(10,72),(11.,69),(12.,67),(14.5,64)],-12.5),
        (38,[(1,69),(2.5,72),(4.,74),(6.,70),(7.5,69),(10.,65),(12.,64),(14.,57)],-14.),
        (42,[(0,62),(1.5,69),(2.5,74),(6.,76),(8.,77),(12.,76),(14.,69)],-15.5),
        (56,[(0,71),(2.,69),(4.,64),(6.,69),(8.,74),(9.5,76),(10.,78),(12.,81),(14.,78),(15.,76),(16.,74)],-12.6),
    ]:
        for tick,n in phrase:
            solo.put(bar*BAR+B*tick,keys(n),db+rng.uniform(-1.3,.6),rng.uniform(-.28,.31))
            solo.put(bar*BAR+B*tick+.034,keys(n-12),db-5.6,rng.uniform(-.3,.3))
    for bar,phrase in [
        (13,[(0,53,3.),(3,57,1.),(4,58,2.),(6,62,2.),(8,57,3.),(11,60,1.),(12,64,2.),(14.,62,2.)]),
        (17,[(0,65,4.),(4,64,2.),(6,67,2.),(8,64,3.),(11,60,1.),(12,58,3.)]),
        (26,[(0,62,2.),(2,64,1.),(3,65,1.),(4,69,3.),(7,65,1.),(8,60,2.5),(10.5,65,1.5),(12,67,3.25)]),
        (30,[(0,69,3.),(3,72,1.),(4,74,3.),(7,72,1.),(8,70,2.),(10,69,2.),(12,67,3.5)]),
        (48,[(0,62,3.),(3,65,1.),(4,69,3.),(7.,70,1.),(8,67,2.),(10,65,1.),(11,62,1.),(12,61,3.)]),
        (52,[(0,62,2.),(2.,64,1.),(3.,66,1.),(4,71,3.),(7,69,1.),(8,66,2.),(10,69,2.),(12,64,3.)]),
        (56,[(0,62,3.),(4,64,3.),(8,66,3.5),(12,67,3.5),(16,62,2.)]),
    ]:
        db=-10.7 if 26<=bar<56 else -14.5
        for tick,n,length in phrase:
            solo.put(bar*BAR+B*tick,horn(n,B*length),db,.14)
            solo.put(bar*BAR+B*tick+.022,horn(n-12,B*length),db-3.7,-.28)
    for bar in [2,4,7,10,13,17,20,26,30,34,38,42,48,52,56,58]:
        t=clock(3.22)
        shimmer=noise(t,4200,15200)*np.exp(-t*1.8)*event(t,.003,.5)
        hits.put(bar*BAR,shimmer,-30.8 if bar not in (34,42) else -37.5,-.31)
        hits.put(bar*BAR+.085,shimmer,-35.5,.51)
    # Impulse responses have different early reflections for the pit, hall and percussion.
    bed.reverb(4.6,.29)
    solo.delay(B*.76,.178)
    solo.reverb(4.8,.32,.046)
    arps.delay(B*.75,.22)
    arps.reverb(2.9,.198)
    hits.reverb(2.8,.31,.021)
    dry=bed.buf+arps.buf+solo.buf
    sub=low.buf+drums.buf+hits.buf
    secs=clock(DURATION)
    gain=1.-.97*slope(59.34,60.,secs)*(1.-slope(64.,65.,secs))
    gain*=slope(0,1.32,secs)*slope(152.36,149.21,secs)
    return filter_((dry+sub)*gain[:,None],25,"high")


if __name__=="__main__":
    WORK.mkdir(parents=True,exist_ok=True)
    track=music()
    print(float(np.max(abs(track))),float(np.sqrt(np.mean(track**2))),flush=True)
    wavfile.write(WORK / "composition.wav",SR,track)
