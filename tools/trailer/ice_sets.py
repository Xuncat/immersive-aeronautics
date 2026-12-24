"""Film geometry in block units. All moving textile parts use the beta workshop meshes."""
import gzip
import json
from math import sin,cos,pi
import numpy as np
from PIL import Image
from geometry import ASSETS, ROOT
from stage import (Mesh,move,rot,scale,X,Y,Z,IRON,DARK,BASE,GOLD,IVORY,WHITE,COPPER,
                   COLD,HOT,TEAL,OCHRE,METER,GLASS,pilot,rgb)

def workshop(models):
    with gzip.open(ROOT/'src/main/resources/ia_workshop/meshes.json.gz') as f:
        data=json.load(f)
    for kind in ('spinner','loom'):
        for group in data['workshop_layout_'+kind]:
            name=group['name']
            a=np.array(group['vertices'],dtype='f').reshape(-1,8)
            v=np.zeros((len(a),11),'f')
            v[:,:5]=a[:,:5]
            v[:,5:8]=rgb(0xffb631 if name in 'roll bobbin filament winding beam evenWarp oddWarp web'.split() else WHITE)
            v[:,8]={'evenWarp':-2,'oddWarp':-3,'winding':-4,'filament':-5,'web':-6}.get(name,-1)
            v[:,10]=-1000
            if name=='conveyor':
                v[:,8]=9
                v[:,9]=-6
                v[:,5:8]=rgb(BASE)
            models[kind+'/'+name]=v

def drive(s,t):
    # Pivots, lifts and traverse follow WorkshopGeometry.draw at 20 ticks/second.
    pick=t*5*pi/3
    lift=.140625*sin(pick)
    transforms={'traverse':move(.296875*sin(t*pi/2)),'tensionBar':move(0,.04375*sin(t*pi)),
        'frontHeddles':move(0,lift),'backHeddles':move(0,-lift),
        'shuttle':move(1.4*(1-cos(pick))),'reed':move(0,0,.08*cos(pick)**8)}
    for name,axis,x,y,z,p in [('drawingRoll',X,0,23,26,40),('idler',X,0,17,26,-36),
          ('lowerGuide',Z,42,19,0,40),('upperGuide',Z,49,30,0,-40),
          ('bobbin',X,0,22,29,90),('roll',X,0,23,40,120),('beam',X,0,32,9,144)]:
        c=np.array([x,y,z])/16
        transforms[name]=move(*c)@rot(t*7200/p,axis)@move(*-c)
    for kind,x,names in [('spinner',0,'body conveyor filament tensionBar drawingRoll idler lowerGuide upperGuide winding bobbin traverse'),
                         ('loom',5,'body conveyor beam roll reed frontHeddles evenWarp backHeddles oddWarp web shuttle')]:
        for part in names.split():
            s.add(kind+'/'+part,move(x)@transforms.get(part,move()))

def hangar(models):
    m=Mesh()
    m.box((-18,-1,-10),(23,0,12),IRON,'grip',tile=True)
    for z in (-5,9):
        for i in range(-5,10):
            x=i*2
            m.box((x,0,z),(x+2,1.25,z+.3),BASE,'aviation_engineering')
            m.box((x,1.25,z),(x+.18,8,z+.18),IRON,'steel',tile=True)
            m.box((x,5,z),(x+2,8,z+.2),BASE,'grip')
            m.bar((x,1.25,z),(x+2,5,z),.09,BASE)
            m.bar((x,4.88,z+.24),(x+1.86,4.88,z+.24),.064,HOT,em=6)
            if i%2==0:
                m.bar((x,5,-5),(x,5,9),.26,BASE)
                m.bar((x,4.83,1),(x,4.83,4),.08,COLD,em=4)
    for x in range(-12,21,3):
        m.drum((x,0,-9),1.25,5+x%5,IRON,'steel')
        for y in (1,3.8,5):
            m.drum((x,y,-9),1.32,.14,COPPER)
    for j in range(4):
        m.pipe([(-9,.5,-3+j*.5),(-6,.5,-3+j*.5),(-6,3.5+j*.26,-3+j*.5),
                (16,3.5+j*.26,-3+j*.5),(16,0,-3+j*.5)],.094,COPPER if j%2 else IRON)
    for x in (-1,11):
        m.box((x,0,-1),(x+.82,2.8,3),IRON,'aviation_engineering',tile=True)
    for x in range(44):
        m.box((x*.26,.006,3.34),(x*.26+.18,.013,3.46),GOLD)
    models['hall']=m.finish()
    # Assembly fixture at origin, facing +Z. A seam head closes the two side plates.
    m=Mesh()
    m.box((-1,0,-.58),(1,.83,.6),BASE,'aviation_engineering',tile=True)
    m.box((-.93,.83,-.52),(.93,.9,.52),IRON,'grip')
    m.box((-.4,.9,-.34),(.4,.99,.34),DARK,'steel')
    for k in (-1,1):
        m.box((k*.88-.08,.86,-.4),(k*.88+.08,2.55,-.15),IRON,'steel')
        m.bar((k*.88,1.12,-.14),(k*.88,2.44,-.14),.048,COLD,em=4)
        for y in (1.2,1.6):
            m.bar((k*.8,y,-.24),(k*.8,y,.22),.077,COPPER)
    for k in (-1,1):
        m.box((k*.83-.15,2.47,-.42),(k*.83+.15,2.63,.12),BASE,'steel')
        m.box((k*.83-.13,2.44,-.14),(k*.83+.13,2.47,.1),IVORY,em=3)
    models['fixture']=m.finish()
    m=Mesh()
    for k in range(12):
        m.box((-.25,0,k*.024-.144),(.25,.76,k*.024-.121),[0xd88521,0xfab445,0xffde77][k%3],'grip')
    models['liner']=m.finish()
    m=Mesh()
    m.box((-.075,-.038,-.18),(.075,.038,.07),COPPER,'steel')
    m.box((-.031,-.026,-.25),(.031,.026,-.18),COLD,em=4)
    models['welder']=m.finish()

def suit(models):
    # Rebuild the front, back and side pixel panels from the mod's armor UV layout.
    img=Image.open(ASSETS/'models/armor/space_suit_layer_1.png').convert('RGB')
    for name,u,v,w,h,l,bottom in [('head',0,0,8,8,8,0),('body',16,16,8,12,4,0),
                               ('arm',40,16,4,12,4,-10),('leg',0,16,4,12,4,-12)]:
        m=Mesh()
        m.parent=scale(1/16)
        m.box((-w/2,bottom,-l/2),(w/2,bottom+h,l/2),0xaeb7b8,'steel')
        for angle,offset,width,depth in [(0,l,w,l),(90,0,l,w),(180,2*l+w,w,l),(-90,l+w,l,w)]:
            m.parent=scale(1/16)@rot(angle)
            for j in range(h):
                for k in range(width):
                    r,g,b=img.getpixel((u+offset+k,v+l+j))
                    x,y=k-width/2,bottom+h-1-j
                    m.box((x,y,-depth/2-.12),(x+1,y+1,-depth/2+.01),(r<<16)+(g<<8)+b)
        m.parent=scale(1/16)
        if name=='head':
            m.box((-3.99,1.85,-4.24),(3.99,6.18,-4.13),DARK)
            for j in range(8):
                m.box((-3.8,2+j*.49,-4.31),(3.8,2.49+j*.49,-4.24),
                      [0x682510,0x963715,0xac4810,0xd86c23,0xf49538,0xf6b861,0xe28d36,0xcc6319][j],'solid',GLASS)
            m.box((-3.31,5.4,-4.35),(.7,5.75,-4.31),0xffeaa4,em=.56)
            for k in (-1,1):
                m.box((k*4.3-.4,1.6,-1.8),(k*4.3+.4,5.4,1.8),IRON,'steel')
                m.box((k*3.5-.5,6.5,-4.3),(k*3.5+.5,7.35,-4.12),COLD,em=3)
        if name=='body':
            m.box((-3,2,2.2),(3,11,3.28),IRON,'steel')
            m.bar((-2,10.5,3.42),(2,10.5,3.42),.46,COLD,em=3)
            m.bar((-1.1,6,-2.18),(1.1,6,-2.18),.42,COLD,em=2)
        models[name]=m.finish()
    m=Mesh()
    for r,y,h,c in [(.089,0,.52,IVORY),(.094,.07,.04,TEAL),(.094,.41,.04,TEAL),(.05,.52,.07,IRON)]:
        m.drum((0,y,0),r,h,c)
    models['bottle']=m.finish()
    models['shell']=models['body']
    bottles=[]
    for k in (-1,1):
        b=models['bottle'].copy()
        b[:,:3]+=[k*.092,.12,.217]
        bottles.append(b)
    models['body']=np.concatenate([models['shell'],*bottles])


def station(models):
    m=Mesh()
    def wall(a,b):
        m.box(a,b,WHITE,'cabin_wall',tile=True)
    wall((-5,-.32,-5),(5,.01,.18))
    wall((-5,3,-5),(5,3.32,.18))
    wall((-5,0,-5),(5,3,-4.72))
    for k in (-1,1):
        x=4.8*k
        wall((x-.19,0,-5),(x+.19,3,.12))
        wall((min(k*.57,x),0,-.18),(max(k*.57,x),3,.11))
        for r in (.62,2.6,4.67):
            x=k*r
            m.box((x-.085,0,.11),(x+.085,3.48,.32),BASE,'steel',tile=True)
            m.box((x-.088,2.42,.32),(x+.088,2.6,.335),HOT,em=4)
            m.bar((x,2.84,-4.7),(x,2.84,-.22),.092,COLD,em=2.3)
        for side in (1,-1):
            z=.13 if side==1 else -.24
            x=k*1.66
            m.box((x-.81,1.1,z-.04),(x+.81,2.11,z+.04),BASE,'steel')
            m.box((x-.72,1.19,z-.05),(x+.72,2.02,z+.05),0x386586,'grip',.38)
            m.bar((x-.67,1.91,z+side*.068),(x+.67,1.91,z+side*.068),.034,COLD,em=2)
            m.box((k*.52-.052,0,z-.02),(k*.52+.052,2.19,z+.02),IRON,'airlock_frame',tile=True)
        m.pipe([(k*3.7,0,.32),(k*3.7,2.59,.32),(k*4.35,2.59,.32),(k*4.35,3.66,.32),(k*4.35,3.66,-3)],.113)
        for z in range(6):
            m.box((k*.89-.058,.015,z),(k*.89+.058,.04,z+.62),COLD,em=1.42)
        for j in range(2):
            m.drum((k*(3+j),3.31,-2),.47,1.04,IRON)
            m.drum((k*(3+j),4.29,-2),.49,.07,IVORY)
        m.bar((k*3,3.31,-3),(k*3,5.8,-3),.094,IRON)
        m.box((k*3-.07,5.75,-3.07),(k*3+.07,5.89,-2.93),HOT,em=5)
    wall((-.57,2.16,-.18),(.57,3,.11))
    m.box((-.57,2.15,-.29),(.57,2.34,.34),BASE,'steel')
    m.box((-4.97,3.04,.18),(4.97,3.3,.35),IVORY,'steel',tile=True)
    for z in range(6):
        m.box((-.82,.012,z),(.82,.027,z+1),BASE,'grip')
    # Supply plumbing and two-block rotor housing at rear of habitat.
    for y in (0,1):
        m.box((-3.95,y,-4.66),(-2.95,y+1,-3.66),WHITE,'insulated_tank_side',
              faces={'SOUTH':'insulated_tank_front','UP':'insulated_tank_top'})
    m.pipe([(-3.45,2,-4.12),(-3.45,2.52,-4.12),(-1.15,2.52,-4.12),(-1.15,2.52,-4.61),(-1.15,1.24,-4.61)],.086,TEAL)
    m.box((-2.15,.24,-4.63),(-.15,2.24,-4.27),BASE,'steel')
    for k in (-1,1):
        x=-1.15+k*.95
        m.bar((x,.24,-4.08),(x,2.24,-4.08),.125,IRON)
        m.bar((x,.6,-4.006),(x,1.86,-4.006),.037,COLD,em=3)
        m.bar((-2.15,1.24+k*.95,-4.08),(-.15,1.24+k*.95,-4.08),.125,IRON)
    for j in range(16):
        a=j*pi/8
        m.bar(*[(-1.15+.86*cos(b),1.24+.86*sin(b),-4.085) for b in (a,a+pi/8)],.085,0x8498a1)
    for x in (1.32,2.35,3.38):
        m.box((x,0,-4.65),(x+1,2.32,-3.88),WHITE,'aviation_engineering',tile=True)
        m.box((x+.12,1.25,-3.88),(x+.88,2,-3.855),WHITE,'formed/signal_on',METER)
    models['base02']=m.finish()
    m=Mesh()
    for j in range(4):
        m.parent=rot(j*90,Z)
        m.box((-.105,0,-.045),(.105,.63,.045),IRON,'steel')
        m.box((-.17,.28,-.04),(.11,.74,.059),0x92b5be,'steel')
        m.box((-.2,.65,-.043),(.13,.74,.062),TEAL)
    m.parent=rot(90,X)
    m.drum((0,-.1,0),.25,.22,BASE)
    m.drum((0,.12,0),.172,.024,TEAL,em=.7)
    models['rotor']=m.finish()
    m=Mesh()
    m.box((-.31,-.195,-.032),(.31,.195,.032),DARK,'steel')
    for j,row in enumerate(('1110000','1010000','1010111','1010001','1110111','0000100','0000111')):
        for i,c in enumerate(row):
            if c=='1':
                m.box((-.119+i*.034,.114-j*.034,.033),(-.085+i*.034,.148-j*.034,.04),COLD,em=3)
    models['oxygen']=m.finish()
    m=Mesh()
    for i,name in enumerate(('lower','upper')):
        m.box((-.5,1.08*i,-.07),(.5,1.08*(i+1),.07),WHITE,'airlock_door_'+name)
    models['airdoor']=m.finish()
    m=Mesh()
    m.box((-.5,0,-.5),(.5,1,.5),WHITE,'water_ice',.14)
    models['ice']=m.finish()
    m=Mesh()
    m.box((-.5,-.5,-.5),(.5,.5,.5),WHITE,'steel')
    models['piece']=m.finish()
    for key,c in [('ready',COLD),('standby',HOT)]:
        m=Mesh()
        m.box((-.39,-.033,-.02),(.39,.033,.02),c,em=5)
        models[key]=m.finish()

def build():
    models={'pick':pilot()['pick']}
    for fn in (workshop,hangar,suit,station):
        fn(models)
    return models
