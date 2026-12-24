"""Edit decision list in seconds. At 96 BPM each bar lasts 2.5 seconds."""
from bisect import bisect_right
from math import sin, cos, exp, pi, radians
import numpy as np
from render import Frame
from stage import X,Y,Z,V,vec,move,rot,scale,unit,transform
from effects import plume, sparks, steam, blast

EDL=[
    (0,"call"),(5,"island"),(10,"ore"),(12.5,"alloy"),(15,"forge"),
    (17.5,"air"),(637/30,"cold"),(25,"reactors"),(30,"plant"),
    (32.5,"foundation"),(35,"stack"),(40,"form"),(42.5,"sides"),(45,"join"),
    (47.5,"feed"),(50,"pad"),(52.5,"door"),(55,"board"),(57.5,"plan"),
    (60,"clock"),(62,"fins"),(64,"burn"),(67.5,"rise"),(72.5,"track"),(75,"stage"),
    (80,"sky"),(85,"window"),(90,"orbit"),(95,"moon"),(97.5,"approach"),
    (100,"touch"),(105,"leap"),(110,"home"),(115,"dig"),(117.5,"stow"),
    (120,"leave"),(125,"fall"),(127.5,"heat"),(130,"turn"),(132.5,"clouds"),
    (135,"land"),(140,"souvenir"),(145,"title"),(152.5,"end")]
DURATION=EDL[-1][0]
TIMES=[a for a,_ in EDL]


def shot(t):
    index=max(0,min(len(TIMES)-2,bisect_right(TIMES,t)-1))
    a,key=EDL[index]
    b=TIMES[index+1]
    return key,t-a,(t-a)/(b-a)


def mix(a,b,t):
    if isinstance(a,(list,tuple)):
        a,b=vec(a),vec(b)
    return (1.-t)*a+t*b


def ramp(t):
    return max(0.,min(1.,t))


def ease(t):
    t=ramp(t)
    return t*t*(3.-2.*t)


def arc(center,r,y,angle):
    a=radians(angle)
    return V(*center)+V(r*sin(a),y,r*cos(a))


def shake(t,level):
    return level*V(.65*sin(t*47.1)+.27*sin(t*108.),sin(t*84.35)+.74*cos(t*59.52),.53*sin(t*67.22))


def dusk(s,stage):
    s.sun=(.76,.217,-.59)
    s.sunCol=mix((4.86,1.64,.63),(4.52,2.79,1.82),stage)
    s.horizon=mix((.86,.285,.119),(.89,.74,.68),stage)
    s.zenith=mix((.016,.031,.119),(.038,.145,.326),stage)
    s.ambient=mix((.128,.176,.336),(.325,.465,.693),stage)
    s.air=mix((.154,.118,.18),(.181,.278,.401),stage)
    s.haze=.00285-stage*.00125
    s.sunRadius=.048
    s.bloom=.32


def earth(s):
    s.haze=.00161
    s.ambient=(.33,.475,.69)
    s.air=(.166,.25,.37)
    s.sun=(.88,.52,.13)
    s.sunCol=(3.8,2.85,1.9)


def lunar(s):
    s.vacuum()
    s.sun=(.94,.285,.13)
    s.earthDir=(-.39,.38,-1.)
    s.earthSize=.137
    s.brightness=.91
    s.ambient=(.166,.245,.393)
    s.haze=.00012


def chimneys(s):
    for j,(x,h) in enumerate([(-46,25),(-41,22),(-32,28)]):
        steam(s,(x,h+.36,-26),s.time,seed=31+3*j,scale=2.3,color=(.54,.51,.57),density=.23,drift=1.25)


def base(s,arm=False):
    earth(s)
    s.site(arm)
    s.add("die",move(-32,2.5,9))


def interior(s):
    s.cabin=1.
    s.ambient=(.29,.42,.54)
    s.width=5.6
    s.shadowCenter=(0,16,0)
    s.near=.015
    s.light((0,17.30,.31),(.46,.79,1.),1.81)
    s.light((0,15.92,.4),(1.,.351,.096),.61)
    s.light((.32,16.37,-.68),(.24,.81,1.),.27)


def industrial(s,key,d,u,t):
    earth(s)
    s.site()
    s.sun=(.36,.66,.72)
    s.air=(.106,.157,.18)
    s.ambient=(.177,.26,.386)
    s.haze=.0043
    s.width=12.
    s.shadowCenter=(-32,2,9)
    s.bloom=.41
    flicker=1.+.04*sin(t*22.1)+.09*sin(t*12.43)
    s.light((-36.3,1.78,9),(1.,.298,.045),18*flicker)
    s.light((-34.3,2.64,9.45),(1.,.36,.09),3.1*flicker)
    s.add("die",move(-32,2.53 if key!="forge" else 1.13+1.4*(1.-ease((d-.42)*2.5)+ease((d-1.14)*1.67)),9))
    if key=="ore":
        s.rig(mix((-33.45,1.55,10.64),(-35.74,1.93,10.3),u),(-34.-1.99*u,1.37,9.03),42+u*5,-5+u*3,4.9)
        for i in range(-1,4):
            s.add("ore",move(-33.65+1.3*i-2.52*u,1.023,9) @ rot(12*i+5))
        sparks(s,(-36.44,1.26,9.17),t,65,241,.42)
    if key=="alloy":
        s.rig(mix((-35.5,1.36,10.7),(-33.76,1.51,10.48),u),(-36.05+u*2.64,1.21,9.05),44,2-u*3,5.6)
        x=-36.15+u*2.74
        s.add("ingot",move(x,1.01,9.))
        s.light((x,1.48,9.12),(1.,.267,.024),1.15)
        sparks(s,(-36.47,1.13,9.21),t,78,218,.54)
        steam(s,(x,1.31,9),t,scale=.22,density=.19,drift=-.5)
    if key=="forge":
        bump=exp(-max(d-.82,0.)*10.)*float(d>.82)
        s.rig(V(-32.42+.81*u,1.42+.38*u,11.19)+shake(t,bump*.047),(-32,1.24,9),42,-1.65+4*u,3.)
        x=-32.-1.09*(1.-ease(d/.68))+1.6*ease((d-1.2)/1.52)
        if d<.79:
            s.add("ingot",move(x,1.011,9) @ scale(1,1-ease((d-.68)/.11)*.62,1))
        else:
            s.add("plate",move(x,1.012,9))
        if d>.77:
            sparks(s,(-32,1.11,9.45),d-.77,153,78,.84,1.,min(1.,max(0.,1.4-d)*2))
            steam(s,(-32,1.16,9.27),d,scale=.33,density=.23)
        s.light((x,1.44,9.45),(1.,.27,.016),1.58*(1.-ease((d-.73)/1.3))+bump*6.)
        s.flash=bump*.18
    if key in ("air","cold","reactors","plant"):
        s.shadowCenter=(-30,2,0)
        s.width=17.
        s.sun=(.63,.35,-.53)
        s.brightness=1.02
        for x in (-39,-31,-26,-20):
            s.light((x+1.25,3.59,2.3),(.54,.82,1.) if x==-20 or x==-31 else (1.,.51,.195),6.36)
    if key=="air":
        s.rig(mix((-37.49,1.52,1.95),(-34.63,2.62,5.23),u),mix((-37.23,1.43,.89),(-38.3,1.59,.51),u),43-8*u,-4+5*u,3.4)
        steam(s,(-40.7,1.29,.18),t,2,.49,(.55,.66,.77),.18,-1.12)
    if key=="cold":
        s.rig(mix((-34.67,4.33,2.24),(-28.76,2.38,4.67),u),(-31.56,2.06-.47*u,.12),36+u*3,3.-u*5,4.)
        steam(s,(-29.6,1.46,.14),t,13,.53,(.63,.81,1.),.48,.61)
        steam(s,(-33,1.45,.21),t,37,.42,(.69,.84,1.),.43,-.16)
    if key=="reactors":
        s.rig(mix((-27.6,1.7,4.81),(-20.75,3.92,7.51),u),mix((-25.5,2.14,.92),(-19.96,2.15,.68),u),40-7*u,2.4-u*5,3.8)
        steam(s,(-22.41,2.52,.05),t,44,.51,(.62,.69,.78),.26,-.25)
    if key=="plant":
        s.rig(mix((-14.39,5.47,4.68),(-17.87,6.51,5.04),u),(-30.46,1.36,-.91),39,-4+u*2,1.)
        s.width=28
        s.haze=.006
        steam(s,(-29.6,1.47,.15),t,2,.54)
        steam(s,(-18,2.43,0),t,3,.42)


def build(s,key,d,u,t):
    base(s,key in ("pad","door","join","feed"))
    s.sun=(.84,.44,.51)
    s.width=32.
    s.shadowCenter=(0,12,0)
    s.sunCol=(4.26,2.81,1.53)
    s.brightness=.905
    if key=="foundation":
        s.add("raw",phase=.014+.19*u)
        s.rig(arc((0,0,0),10.+u,5.3+6.4*u,42.-26.*u),(0,1.+3.6*u,0),44,4-u*4,2.)
        s.width=18.
    if key=="stack":
        s.add("raw",phase=.204+.834*(.45*u+.55*ease(u)))
        s.rig(arc((0,0,0),mix(19.,42.,u),mix(14.,35.,u),13.+59.*u),
              (0,mix(5.,16.9,u),0),41.+6.*u,-3+u*6)
    if key=="form":
        scan=.02+34*ease((d-.16)/1.8)
        if scan<33:
            s.add("raw",phase=2.,scan=-scan)
        s.ship(scan=scan)
        s.rig(arc((0,0,0),44.-u,15.-2*u,58.-25*u),(0,16.,0),48.,2.-2*u)
        s.flash=exp(-((d-1.86)/.16)**2)*.032
    if key=="sides":
        s.ship()
        scan=.01+14*ease((d-1.59)/.78)
        for sign in (-1,1):
            m=move(sign*5,0,0) @ scale(-sign,1,1)
            if scan<13:
                s.add("side",m,phase=ramp(d/1.49)*1.05,scan=-scan)
            if d>1.59:
                s.add("booster",m,scan=scan)
        s.rig(arc((0,0,0),19.5-u*1.4,9.-5.52*u,22.-u*19),(0,5.93,0),44.,-.6+u*1.6)
    if key=="join":
        s.ship(boosters=True)
        s.rig(mix((3.19,4.96,5.98),(4.07,9.19,4.73),u),(3.01,4.25+4.51*u,1.19),38.,-6+u*9,3.6)
        s.light((3.24,4.62+d*1.57,2.48),(1.,.5,.13),1.6)
        if d<.88:
            sparks(s,(3.04,4.69,1.32),d,30,123,.34)
        if d>1.78:
            sparks(s,(3.04,8.65,1.32),d-1.78,30,243,.39)
    if key=="feed":
        s.ship(boosters=True)
        s.width=12.
        s.shadowCenter=(0,1.5,-4)
        s.rig(mix((1.9,2.45,-8.),(-1.55,1.87,-6.3),u),(.04,1.43,-3.05),38,-3+6*u,3.4)
        s.light((.43,2.2,-4.34),(1.,.38,.095),3.81)
        s.light((-.45,1.8,-4.03),(.09,.71,1.),3.2)
        steam(s,(-.44,1.52,-3.35),t,7,.31,(.62,.82,1.),.45,.12)
    if key=="pad":
        s.ship(boosters=True)
        dusk(s,.77)
        s.rig(arc((0,0,0),48.+u*2.,23.+u*6,43.-18.*u),(-2.,16.5,0.),45.-u*1.,-1.3+u*1.3,1.02)
        chimneys(s)
    if key=="door":
        opening=ease((d-.59)/.57)
        s.ship(boosters=True,door=opening)
        s.rig((.1-.12*u,16.29-.23*u,6.8-u*3.91),(0,16.17,-1.),54,-2.6+u*2.6,1.56,4.-2.2*u)
        interior(s)


def launch(s,key,d,u,t):
    if key in ("board","plan","clock"):
        base(s)
        s.ship(boosters=True,door=1.-ease((d-1.26)*1.8) if key=="board" else 0)
        interior(s)
        if key=="board":
            s.rig((-.07-.41*u,16.14+.36*u,2.78-u*2.19),(.42,16.35,-1.71),57,-1.1+1.71*u,1.38)
        if key=="plan":
            s.rig((-.41+u*.73,16.55,.41-u*.78),(.48,16.48,-.958),49-6*u,-2.3+u*2.3,1.38)
            s.brightness=1.-.78*ease((d-.02)/.57)
        if key=="clock":
            s.rig((-.29,16.52,-.04),(-.44,16.42,-2.9),60-u*5,0.,1.65)
            s.brightness=.74
            s.light((-.32,16.65,-.67),(1.,.117,.013),3.5*exp(-4.*(d%1.)))
    if key in ("fins","burn","rise","track","stage"):
        base(s)
        dusk(s,.71)
        s.sun=(.78,.33,-.38)
        s.sunCol=(4.68,2.43,1.28)
        s.air=(.125,.211,.36)
        s.haze=.00142
        # Lift is continuous between angles. After the split both modules coast sideways,
        # following the same 3.5 block lateral travel as BoosterSeparation.
        t0=75.47
        # Slow the separation close-up so both vehicles stay in frame during the slide.
        delta=t-t0
        split=max(0.,delta)*(.45+.24*ease((delta-2.)/2.))
        v0=t0-64.48
        lift=max(0.,v0+min(0.,delta)+split)
        h=.646*lift**2
        mountH=.646*v0**2
        offset=3.5*ease(split/1.12)
        sideY=h if split<=0. else mountH+1.292*v0*min(.8,split)*(1.-min(.8,split)/1.6)-max(0.,split-.8)**2*1.96
        s.ship(move(0,h,0))
        for i in (-1,1):
            s.add("booster",move(i*(5+offset),sideY,0) @ scale(-i,1,1),2)
        s.width=28.
        s.shadowCenter=(0,h+11.,0)
        fire=ease((t-63.48)/.68)
        plume(s,(0,h,0),fire*(.96+.055*sin(t*38.)),t<t0)
        if key=="fins":
            s.rig((9.2-2.9*u,1.05+.51*u,6.8+u),(.4,3.25,1.75),50,2.9*u,1.68)
            steam(s,(6.3,.17,1.14),t,9,.51,(.83,.84,.75),.46,1.23)
            s.brightness=.62
        if key=="burn":
            s.rig(V(7.-2.*u,1.1+2.*u,9.+6.12*u)+shake(t,.061),(.0,2.95+h,1.4),52,-6+u*4,1.44)
            blast(s,t-63.95,.88)
            s.flash=.096*exp(-2.*d)
            s.bloom=.39
            for i in (-1,1):
                sparks(s,(i*4.,.24,1.1),t,count=49,seed=99+i,scale=2.,spread=1.6)
        if key=="rise":
            s.rig(arc((0,0,0),41.8+u*1.75,10+13*u,19+u*12)+shake(t,.082*(1.-u)),(0,h+13.8-2.*u,0),49.-u*7.5,-2+5*u,1.3)
            s.width=52.
            blast(s,t-64.6)
            chimneys(s)
        if key=="track":
            s.rig(arc((0,h,0),14.4+2.*u,12.9-4.6*u,49.-28.*u)+shake(t,.018),(2.84,h+5.36,0),42.+u*2,8.-5.*u,1.24)
            s.haze=.00279
        if key=="stage":
            s.rig(arc((0,h,0),39.+u*9.,7.-8.7*u,18.-31.*u)+shake(t,.019),(0,h+12.9-8.3*u,0),55.+2.5*u,4.-9.*u,.39)
            s.zenith=(.026,.146,.365)
            s.haze=.00089
            if split>0:
                for sign in (-1,1):
                    steam(s,(sign*(3.+offset),sideY+6.9,1.),t,91+sign,1.31,(.71,.77,.89),.3*max(0.,1.-split*.77),sign*.23)
        if key in ("fins","burn"):
            # Light from the exhaust reflecting off the launch pad.
            s.light((0,1.,2.8),(1.,.36,.052),fire*27.)
            for x in (-5.,5.):
                s.light((x,.86,1.6),(1.,.22,.03),fire*14.)
    if key=="sky":
        s.vacuum(False)
        s.earthSize=0.
        s.atmosphere=1.-ease((d-.3)/4.74)
        s.horizon=(.18,.465,.83)
        s.zenith=(.003,.05,.19)
        s.sun=(.59,.37,-.82)
        s.ship()
        plume(s,(0,0,0),1.-ease((d-3.3)/1.51))
        s.rig(arc((0,0,0),28.+9*u,-9.-8.*u,40.-33.*u),(0,12.,0.),57.-u*8.,-8.-19.*u,0.)


def coasting(s,key,d,u,t):
    s.vacuum(False)
    if key=="window":
        s.ship()
        s.earthSize=.414-u*.215
        s.earthDir=(-.16+.05*u,.089-.121*u,-1.)
        s.sun=(-.73,.26,-.33)
        s.rig((-.48+.26*u,16.41+.029*u,-.18-.655*u),mix((.7,16.64,-2.35),(-.91,16.13,-3.),ease(u)),62.-17*u,-2.+u*7,1.22,1.6)
        interior(s)
    if key=="orbit":
        s.ship(rot(-56-10*u,Z) @ rot(11.-32*u) @ move(0,-15,0))
        s.earthDir=(.215,-.405-.19*u,-1.)
        s.earthSize=.566-u*.102
        s.rig((7.8-7.4*u,5.61-5.7*u,23.5+11.6*u),(0,.0,0.),47.-2.*u,-11.+u*5,.26)
        s.shadowCenter=(0,0,0)
        s.width=27.
    if key=="moon":
        s.sun=(-.81,.47,-.27)
        s.earthSize=0.
        s.moonDir=(.21,.08,-1.)
        s.moonSize=.195+.132*u
        s.ship(rot(46+u*6,Y) @ rot(-68,Z) @ move(0,-14,0))
        s.rig((4.-4.*u,6.,46.+15*u),(10.+u*4.,2.,0),45.-u*4.,4.-10*u,.24)
        # The camera's optical axis points right, so keep the Moon in the right third.
        s.moonDir=(.515,.134,-1.)


def on_moon(s,key,d,u,t):
    lunar(s)
    if key in ("call","home"):
        # The opening call and its later reply match in camera position and subject.
        s.pilot(move(8.6,0,.52) @ rot(13.),head=9.+8.*ease(u))
        s.earthDir=(-.271,.339,-1.)
        s.earthSize=.123
        s.sun=(.74,.263,-.64)
        s.shadowCenter=(8,0,0)
        if key=="call":
            s.rig((8.74+u*.92,1.51-.88*u,4.7+2.08*u),(7.65,2.26+.06*u,0),39.+4.*u,1.1-u,.14)
            s.fade=ease(d/.92)*(1.-ease((d-4.48)/.52))
        else:
            s.rig((9.66+u*1.6,.63+u*1.93,6.78+u*5.63),(7.65-u*1.97,2.32+u*.88,0),43.+u*5.,0.,.3)
    if key=="approach":
        h=41.5-29.*u
        s.ship(move(0,h,0))
        plume(s,(0,h,0),.81)
        s.rig((15.+u*4.,h+56.4-5.*u,22.-u*8.),(2.,h+14.41,.0),46+4*u,17.-26.*u,.52)
        s.shadowCenter=(0,20,0)
    if key=="touch":
        h=12.5*(1.-ease(min(1.,.49+.51*d/3.72)))*1.94
        s.ship(move(0,h,0))
        s.earthDir=(-.89,.461,-1.)
        s.earthSize=.137
        plume(s,(0,h,0),.49*(1.-ease((d-3.22)/.73)))
        blast(s,d-1.36,.46,True)
        s.rig(arc((0,0,0),44.-u*4.,14.-6.41*u,29.-14.*u),(-3.78,14.87+.81*h,0.),48.,4.*(1.-u),.17)
    if key=="leap":
        t1=ramp((d-.87)/3.18)
        y=4.36*4.*t1*(1.-t1)
        x=-4.6+u*10.5
        walk=sin(d*7.5)*36.*(1.-ease(t1*8)) + 34.*sin(pi*t1)*cos(t1*pi)
        if d>4.05:
            walk=sin((d-4.05)*7.5)*34.
        s.ship(door=1.)
        s.pilot(move(x,y,6.72) @ rot(-83.),walk=walk,arms=(18*sin(t1*pi),-33*sin(pi*t1)),head=13.*cos(pi*t1))
        s.rig((x+3.-3.*u,1.28+2.49*sin(t1*pi),13.76+u*1.5),(x+.96,y+.98,6.72),35+6.*u,-4.+7.*u,1.18)
        if d>4.05:
            sparks(s,(x,.024,6.72),d-4.05,21,391,.27,1.,.09)
    if key=="dig":
        s.ship(door=1.)
        swing=.27+.73*ease((d-.01)/.41)-ease((d-.58)/.22)+ease((d-.88)/.28)-ease((d-1.28)/.24)+.27*ease((d-1.61)/.73)
        s.pilot(move(6.,0,4.3) @ rot(29),arms=(4.,46.+61.*swing),head=-26.,tool=True)
        pick=1.-ease((d-1.51)/.38)
        s.add("sample",move(5.65+u*.02,.012+(1.-pick)*.31,3.1) @ rot(26.*u) @ scale(.49+.51*pick))
        s.rig((9.54-.36*u,1.+.53*u,2.07),(5.94,1.19,3.6),46.+2.*u,-6.+5*u,2.37)
        for j in (.76,1.48):
            if d>j:
                sparks(s,(5.8,.53,3.15),d-j,37,36,.23,.83,.164)
    if key=="stow":
        s.ship(door=1.-ease((d-.39)/1.36))
        interior(s)
        s.rig((-.65+.19*u,16.04+.19*u,.83-.58*u),(.99,15.51,-.08),46.+4*u,3.1-4.6*u,2.1)
        if d<1.35:
            s.add("sample",move(.19+.51*ease(d/1.41),15.45,-.32+u*.61) @ rot(14.+u*63.) @ scale(.64*(1.-ease((d-.85)/.5))))
        else:
            s.light((.81,15.63,-.14),(.03,.89,.79),.082*exp(-max(0.,d-1.61)*3.15))
    if key=="leave":
        h=(max(0.,d-.56)**2)*2.29
        s.ship(move(0,h,0))
        plume(s,(0,h,0),.89*ease(d/.58))
        blast(s,d-.22,.77,True)
        s.rig(arc((0,0,0),36.+u*7.,4.5+u*4.,-13.+24.*u),(1.47,13.+h*.76,0),56.-7.*u,-3.+9*u,.35)
        s.earthDir=(.57,.59,-1.)
        s.earthSize=.13


def return_leg(s,key,d,u,t):
    if key in ("fall","heat","turn","clouds"):
        s.vacuum(False)
        s.sun=(.66,.47,-.42)
        s.earthDir=(-.21,-.79,-1.)
        s.earthSize=.67+u*.12
        s.sunCol=(4.1,2.65,1.47)
        if key=="fall":
            s.ship(rot(133.+u*40.,Z) @ rot(23.-u*5.) @ move(0,-15,0))
            s.rig((6.+u*3.4,2.,38.5+.6*u),(-.4,.4,0.),52.-u,-21.+u*11,.47)
            s.shadowCenter=(0,0,0)
        if key=="heat":
            s.ship()
            s.atmosphere=.36+.51*u
            s.earthSize=.589
            s.earthDir=(-.21,.55,-1.)
            s.sun=(-.4,.147,-.83)
            s.horizon=(1.52,.28,.063)
            s.zenith=(.026,.026,.059)
            s.rig(V(-.34,16.43,-.4)+shake(t,.0135),(-.35,16.37,-2.6),69.,-8.+u*18.+sin(t*32.)*.87,1.05)
            interior(s)
            s.light((-.21,16.84,-1.51),(1.,.17,.031),(9.+2.9*sin(t*32.))*ease(d/.53))
            s.light((0.,16.54,-.58),(1.,.166,.029),2.1*ease(d/.86))
            sparks(s,(-.4,16.12,-1.91),t,76,92,.61,1.48)
            s.bloom=.47
        if key=="turn":
            # Real reusable stages use attitude-control jets for the flip, then
            # light the main engines once the vehicle is nearly aligned. Carry
            # the attitude through the next shot instead of completing a 180°
            # turn in this cut.
            k=ease(u)
            theta0=164.*(1.-ease(.55))
            theta=164.*(1.-ease(.55*u))
            body=rot(theta,Z) @ rot(17.)
            m=body @ move(0,-15,0)
            s.ship(m)
            s.earthDir=mix((-.21,.55,-1.),(-.21,-.79,-1.),k)
            s.earthSize=.589*(1.-k)
            s.sun=mix((-.4,.147,-.83),(.66,.47,-.42),k)
            s.zenith=mix((.026,.026,.059),(.036,.087,.23),k)
            s.horizon=mix((1.52,.28,.063),(.87,.43,.24),k)
            s.atmosphere=.87+.13*k
            s.scorch=.33*(1.-k)
            direction=transform(body,Y)
            plume(s,direction*13.,.78*(1.-k),direction=-direction,entry=True)
            s.rig((5.+4*u,-2.3,41.),(0,0,0),56.-u*5.,9.-17*u,.078)
        if key=="clouds":
            k=ease(u)
            s.atmosphere=1.
            s.earthSize=0.
            dusk(s,.38)
            targetSun,targetSunCol,targetHorizon,targetZenith,targetAmbient,targetAir=s.sun,s.sunCol,s.horizon,s.zenith,s.ambient,s.air
            s.sun=mix((.66,.47,-.42),targetSun,k)
            s.sunCol=mix((4.1,2.65,1.47),targetSunCol,k)
            s.horizon=mix((.87,.43,.24),targetHorizon,k)
            s.zenith=mix((.036,.087,.23),targetZenith,k)
            s.ambient=mix((.21,.29,.43),targetAmbient,k)
            s.air=mix((.038,.058,.12),targetAir,k)
            s.haze=.0037*k
            s.sunRadius=.014+(.048-.014)*k
            s.bloom=.28+.04*k
            theta0=164.*(1.-ease(.55))
            theta=theta0*(1.-k)
            body=rot(theta,Z) @ rot(17.)
            m=body @ move(0,-15.*(1.-u),0)
            s.ship(m)
            direction=transform(body,Y)
            burn=ease((u-.56)/.44)
            plume(s,m[:3,3],.78*burn,direction=-direction)
            s.rig(mix((9.,-2.3,41.),(19.,-12.,23.),u),
                  mix((0.,0.,0.),(0.,3.,0.),u),51.+6*u,-8.+6*u,.078+.142*u)
            cloudDensity=.61*ease(u/.32)
            for j in range(4):
                steam(s,(2.5*(j-2),d*15.-21.,4.+j),t,85+j,5.9,(.84,.69,.67),cloudDensity,.211)
    if key in ("land","souvenir","title"):
        base(s)
        dusk(s,.094)
        s.sun=(.55,.21,-.81)
        s.sunRadius=.046
        s.bloom=.356
        chimneys(s)
        if key=="land":
            h=18.2*(1.-ramp(d/3.74))**2.37
            s.ship(move(0,h,0))
            plume(s,(0,h,0),.86*(1.-ease((d-3.01)/.77)))
            blast(s,d-1.77,.54)
            s.rig(arc((0,0,0),42.+u*4.,20.-5.7*u,34.-15.*u),(-2.34,h+14.7,0),46.,-3.+3.*u,.41)
            s.width=46.
            s.haze=.00162
            s.air=(.096,.084,.14)
            s.light((7.,13.,9.),(1.,.55,.22),129.)
        if key=="souvenir":
            s.ship()
            s.add("ore",move(-34.61,1.02,9.2) @ rot(11.))
            s.add("sample",move(-33.68,1.02,9.19) @ rot(-14.))
            s.rig(mix((-35.25,1.71,11.51),(-33.55,1.5,11.58),u),
                  (-34.33+.67*u,1.4,9.19),39.,-2.+2.7*u,5.4)
            s.light((-33.,2.28,10.2),(.45,.68,1.),.96)
            s.light((-35.6,1.92,9.54),(1.,.35,.09),2.2)
            s.shadowCenter=(-33,2.,9.)
            s.width=12.
        if key=="title":
            s.ship()
            s.sun=(-.54,.23,-.69)
            s.sunRadius=.061
            s.brightness=.68-.28*ease(u)
            s.haze=.00159
            s.rig(arc((0,0,0),50.+u*6.,13.+u*4.,33.-9*u),(-21.,15.1,2.),43.-u*2.5,-.9+u*.9,.62)
            s.light((7.,13.,10.),(1.,.54,.31),246.)
            s.fade=1.-ease((d-6.43)/.96)


def sequence(t):
    t=min(DURATION-.0001,max(t,0.))
    key,d,u=shot(t)
    s=Frame(time=t)
    if key=="island":
        base(s)
        dusk(s,.015)
        s.sun=(.49,.179,-.864)
        s.rig(mix((-54.,18.2,40.),(-42.,15.81,29.1),u),(-21.2,7.61,0),40.,-1.61+u*2.1,.71)
        s.brightness=.59
        s.fade=ease(d/.34)
        chimneys(s)
    elif key=="call" or 97.5<=t<125:
        on_moon(s,key,d,u,t)
    elif t<32.5:
        industrial(s,key,d,u,t)
    elif t<55:
        build(s,key,d,u,t)
    elif t<85:
        launch(s,key,d,u,t)
    elif t<97.5:
        coasting(s,key,d,u,t)
    else:
        return_leg(s,key,d,u,t)
    return s
