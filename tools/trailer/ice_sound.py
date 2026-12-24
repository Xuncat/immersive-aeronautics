"""A new nineteen-bar cue using the original film's instrument library."""
import numpy as np
from score import (Track,CHORDS,clock,strings,keys,horn,pulse,drumkit,event,
                   noise,filter_,slope,TAU,SR)

def soundtrack():
    bed,lead,beat,room,suit=[Track(int(47.5*SR)) for _ in range(5)]
    kick,snare,hat,_,toms=drumkit()
    for i,key in enumerate('d9 b f c g b A d9 b g a Ds G B e a G D D'.split()):
        a=2.5*i
        root,chord=CHORDS[key]
        strong=i in (4,5,6,12,13,16,17)
        for j,n in enumerate(chord):
            bed.put(a-.22+.046*j,strings(n,2.53,strong),-14 if strong else -18,(-1)**j*.43)
        beat.put(a,pulse(root,2.53,False),-13)
        if i<7 or 8<=i<11 or i in (12,13,16):
            for j,k in enumerate((0,2,1,3,2,4,3,2)):
                at=a+j*.3125
                lead.put(at,keys(chord[k]+12,True),-20-j%3,.36*np.sin(j))
                if j in (0,3,5):
                    beat.put(at,pulse(root+12,.29,True),-17)
                    beat.put(at,kick,-5 if strong else -10)
                beat.put(at,hat,-23,(-1)**j*.22)
            if strong:
                beat.put(a+1.25,snare,-12)
                beat.put(a+1.85,toms[1],-11)
    for a,n,l in [(0,62,1),(1.25,69,1),(2.5,74,2),(10,55,2.2),(12.5,58,1.7),
                  (14.38,62,.6),(15,64,2.3),(17.5,74,2),(20,69,1.5),(22.5,67,1.8),
                  (25,64,2.2),(27.5,62,2),(30,59,2),(32.5,62,2),(35,64,2),
                  (40,67,1.75),(41.87,69,.58),(42.5,74,3.65)]:
        lead.put(a,keys(n),-12,-.19)
        if a>=10:
            lead.put(a,horn(n-12,l),-11,.15)
    bed.reverb(3.9,.3)
    lead.delay(.47,.15)
    lead.reverb(4.3,.31)
    def burst(track,at,length,lo,hi,db,pan=0,attack=.006):
        t=clock(length)
        track.put(at,noise(t,lo,hi)*event(t,attack,length*.76),db,pan)
    def clank(track,at,f,db,pan=0):
        t=clock(.52)
        wave=sum(np.sin(TAU*f*r*t)*np.exp(-t*decay) for r,decay in [(1,19),(2.6,28),(5.22,36)])
        track.put(at,wave*event(t,.002,.21),db,pan)
        burst(track,at,.13,390,4800,db-4,pan)
    t=clock(10.25)
    room.put(0,(noise(t,92,710)*.41+np.sin(TAU*96*t)+.33*np.sin(TAU*192*t))*
             event(t,.6,.56)*(.72+.28*np.sin(TAU*5*t)),-26,-.25)
    for at in np.arange(.12,5,.39):
        clank(room,at,225,-29,.23)
    for at in np.arange(5.4,10,.6):
        clank(room,at,136,-19,.35*np.cos(5.236*at))
        burst(room,at-.24,.29,720,3400,-31,attack=.13)
    burst(room,10.34,1.42,1300,9000,-24)
    for at in np.arange(10.4,11.68,.069):
        burst(room,at,.027,3550,10900,-22,np.sin(at*29)*.5)
    for at in (12.61,13.94,15.8,27.42,28.52,31.46):
        clank(room,at,93,-15)
        clank(room,at+.085,221,-23)
        beat.put(at,kick,-7)
    for at in (12.42,14.78,27.36,30.42):
        burst(room,at,1.1,560,3900,-27,attack=.22)
    t=clock(8.14)
    rate=slope(0,2.8,t)
    rotor=np.sin(TAU*122*np.cumsum(rate)/SR)
    room.put(20.6,(noise(t,65,525)*(.6+.19*rotor)+rotor*.4)*rate*event(t,.2,2.7),-21,.17)
    for at,hz in [(24,880),(24.17,1320),(27.28,960)]:
        t=clock(.22)
        room.put(at,np.sin(TAU*hz*t)*event(t,.008,.18),-22)
    room.reverb(1.14,.24)
    for at in np.arange(25.18,27.5,.4).tolist()+np.arange(28.65,35,.524).tolist():
        burst(suit,at,.21,52,168,-21)
        burst(suit,at,.19,240,1260,-31)
    for at in [28.7,32.2,35.6,40.2]:
        burst(suit,at,1.13,300,1810,-32,attack=.48)
        burst(suit,at+1.29,1.46,160,890,-32,attack=.31)
    for at in (36.55,37.9,39.25):
        clank(suit,at,128,-15)
        burst(suit,at,.28,46,155,-15)
        for k in range(11 if at==39.25 else 3):
            clank(suit,at+.03*k,640+k*104,-25-k*.88,.27*np.sin(k))
    t=clock(47.5)
    music=bed.buf+lead.buf+beat.buf
    music*=.083/music.std()
    duck=1-.55*slope(26.83,27.43,t)*slope(30,28.6,t)-.61*slope(34.6,36,t)*slope(40.6,39.4,t)
    mix=music*duck[:,None]+room.buf+suit.buf
    mix=filter_(mix,30,'high')*event(t,.61,1.7)[:,None]
    return (.94*np.tanh(mix*1.45)).astype('f')
