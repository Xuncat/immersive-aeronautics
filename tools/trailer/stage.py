"""Set construction. Coordinates are in blocks, Y points up, +Z is the hatch side."""
import math
from math import cos, sin, pi
import random
from functools import lru_cache
import numpy as np
from PIL import Image
from geometry import ASSETS, blocks, meshes

V = lambda *a: np.array(a, dtype=np.float32)
vec = lambda xyz: np.asarray(xyz, dtype=np.float32)
X, Y, Z = np.identity(3, dtype="f")


def unit(v):
    return v / max(np.linalg.norm(v), 1e-9)


def move(x=0., y=0., z=0.):
    a = np.eye(4, dtype="f")
    a[:3, 3] = x, y, z
    return a


def rot(angle, axis=Y):
    x, y, z = unit(vec(axis))
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    v = 1 - c
    return vec(((x*x*v+c, x*y*v-z*s, x*z*v+y*s, 0),
                (y*x*v+z*s, y*y*v+c, y*z*v-x*s, 0),
                (x*z*v-y*s, y*z*v+x*s, z*z*v+c, 0), (0, 0, 0, 1)))


def scale(x, y=None, z=None):
    return np.diag(V(x, x if y is None else y, x if z is None else z, 1))


def transform(m, points):
    return points @ m[:3, :3].T + m[:3, 3]


@lru_cache(None)
def rgb(c):
    return V(c >> 16, (c >> 8) & 255, c & 255) / 255


# Texture layers carry original pixel art or procedurally generated set materials.
TEX = {"solid": 0, "concrete": 1, "rock": 2, "needles": 3, "soil": 4, "copper": 5,
       "ore": 6, "sand": 7, "steel": 8, "grip": 9}
for f in sorted((ASSETS / "block").rglob("*.png")):
    TEX[f.relative_to(ASSETS / "block").as_posix()[:-4]] = len(TEX)


def textures():
    rng = np.random.default_rng(89563)
    layers = np.full((len(TEX), 32, 32, 4), 255, np.uint8)
    for key, i in TEX.items():
        if i == 0:
            continue
        if i < 10:
            a = rng.normal(0., [0, .035, .06, .088, .065, .018, .04, .03, .016, .03][i], (16, 16, 1))
            a = a * .6 + np.repeat(np.repeat(a[::2, ::2], 2, 1), 2, 0)
            a += .83 if i in (2, 3, 4) else .925
            if i in (1, 5, 8, 9):
                a[0] *= .72
                a[:, 0] *= .72
                a[-1] *= 1.035
                a[:, -1] *= 1.035
            if i == 9:
                a[:, 3::4] *= .6
            if i == 6:
                b = np.ones((16, 16, 3)) * (.46, .46, .48)
                for j in range(9):
                    x, y = rng.integers(1, 13, size=2)
                    b[y:y+2, x:x+3] = (.16, .15, .21)
                    b[y:y+1, x:x+2] = (.28, .29, .41)
                    b[y+2, x+1:x+3] = (.69, .61, .55)
                a = b*a
            layers[i, :, :, :3] = np.repeat(np.repeat(np.clip(a*255, 0, 255).astype('u1'), 2, 1), 2, 0)
        else:
            with Image.open(ASSETS / "block" / (key + ".png")) as src:
                layers[i] = np.asarray(src.convert("RGBA").resize((32,32), Image.Resampling.NEAREST))
    return layers


# Positive emission is additive. Negative codes identify functional materials in the shader.
GLASS, METER, FAN, SEA, ICE, BELT, ABLATION, FLUX = range(-1, -9, -1)
IRON = 0x485263
BASE = 0x25313f
DARK = 0x151f2a
GOLD = 0xffaa32
OCHRE = 0xe56c29
IVORY = 0xdedacc
RED = 0xe84a1e
TEAL = 0x229caa
COPPER = 0xce713f
WHITE = 0xffffff
HOT = 0xff8e32
COLD = 0x84f4ff
UV = vec(((0, 1), (1, 1), (1, 0), (0, 0)))
CUBE = vec([
    [(0,0,1),(1,0,1),(1,1,1),(0,1,1)], [(1,0,0),(0,0,0),(0,1,0),(1,1,0)],
    [(1,0,1),(1,0,0),(1,1,0),(1,1,1)], [(0,0,0),(0,0,1),(0,1,1),(0,1,0)],
    [(0,1,1),(1,1,1),(1,1,0),(0,1,0)], [(0,0,0),(1,0,0),(1,0,1),(0,0,1)]])
FACES = ("SOUTH", "NORTH", "EAST", "WEST", "UP", "DOWN")


class Mesh:
    def __init__(self):
        self.arr = []
        self.parent = move()
        self.birth = -1000.

    def quads(self, pos, col=WHITE, tex="solid", em=0, repeat=(1, 1), birth=None):
        p = np.asarray(pos, dtype="f").reshape(-1, 4, 3)
        if len(p) == 0:
            return
        a = np.empty((len(p), 4, 11), "f")
        a[:, :, :3] = transform(self.parent, p)
        a[:, :, 3:5] = UV * repeat
        a[:, :, 5:8] = rgb(col) if isinstance(col, int) else col[:, None, :]
        a[:, :, 8] = TEX[tex] if isinstance(tex, str) else tex[:, None]
        a[:, :, 9] = em
        a[:, :, 10] = self.birth if birth is None else birth
        self.arr.append(a)

    def box(self, a, b, col=WHITE, tex="solid", em=0, tile=False, faces=None):
        a, b = vec(a), vec(b)
        dims = b-a
        if tile:
            tile = 1.0 if tile is True else float(tile)
            rep = np.maximum(1, (dims[[[0,1],[0,1],[2,1],[2,1],[0,2],[0,2]]] / tile).round())[:, None]
        else:
            rep = (1, 1)
        if faces:
            tex = np.array([TEX[faces.get(d, tex)] for d in FACES])
        self.quads(a+CUBE*dims, col, tex, em, rep)

    def bar(self, start, end, width, col=IRON, tex="solid", em=0):
        a, b = vec(start), vec(end)
        v = b-a
        w = unit(np.cross(v, Y if abs(unit(v)[1]) < .999 else X)) * width
        d = unit(np.cross(v, w))*width
        self.quads((CUBE-.5) @ np.array([w, v, d]) + (a+b)*.5, col, tex, em)

    def pipe(self, points, r=.125, col=COPPER, clamp=IRON, em=0):
        for a, b in zip(points, points[1:]):
            p, q = vec(a), vec(b)
            self.bar(p, q, 2*r, col, "copper", em)
            for i in range(max(1, int(np.linalg.norm(p-q) / 2.5))):
                k = i / max(1, int(np.linalg.norm(p-q)/2.5))
                center = p + (q-p)*k
                self.bar(center-unit(q-p)*r*.6, center+unit(q-p)*r*.6, 2.65*r, clamp, "steel")
        for p in points:
            self.box(vec(p)-r*1.16, vec(p)+r*1.16, clamp, "steel")

    def drum(self, p, r, height, col, tex="steel", sides=12, em=0, caps=True):
        p = vec(p)
        angle = (np.arange(sides) + .5) * math.tau / sides
        ring = p + np.stack([np.sin(angle), np.zeros_like(angle), np.cos(angle)], 1) * r
        adj, rise = np.roll(ring, -1, axis=0), Y*height
        self.quads(np.stack([ring, adj, adj+rise, ring+rise], 1), col, tex, em,
                   (max(1, round(math.tau*r/sides)), max(1, round(height/1.7))))
        if caps:
            middle = np.broadcast_to(p, ring.shape)
            self.quads(np.stack([ring, adj, middle, middle], 1)+rise, col, tex, em)
            self.quads(np.stack([adj, ring, middle, middle], 1), col, tex, em)

    def finish(self):
        return np.concatenate(self.arr).reshape(-1, 11)


def machine_models():
    groups, ports = meshes()
    result = {}
    for group, faces in groups.items():
        m = Mesh()
        for name, tex, col, quad in faces:
            val = {"LAMP": 6, "GLASS": GLASS, "FAN": FAN, "LEVEL": METER, "PANEL": METER,
                   "PRESSURE": METER, "REACTION": METER, "FLOW": METER, "CONTROL": METER,
                   "HEADER": METER, "TERMINAL": METER}.get(name, 0)
            # Slightly stronger enamel and bronze colour under film lighting.
            col = {"PAINT": 0xff6333, "LAMP": COLD, "BRASS": 0xffbc56}.get(name, col)
            m.quads(quad, col, tex, val)
            if group == "booster":
                m.quads(quad * (1, 1, -1), col, tex, val)
        for p, direction, role in ports.get(group, []):
            if group == "main":
                p -= (3, 0, 5)
            m.box(p, p+1, WHITE, "formed_part", 0, faces={direction: "fluid_input"})
        if group == "main":
            for a, b, mat in [((0,0,1), (16,1,15), "sheetmetal_aerospace_alloy"),
                              ((1,1,2), (15,5,14), "seat"), ((1,5,12), (15,15,14), "seat")]:
                m.box(vec(a)/16+(-1,15,-1), vec(b)/16+(-1,15,-1), WHITE, mat)
        result[group] = m.finish()
    return result


def assembly(main):
    m = Mesh()
    entries = blocks("spacecraft" if main else "booster")
    assert len(entries) == (804 if main else 140)
    for n, (pos, name) in enumerate(entries):
        p = pos - ((3, 0, 5) if main else (2, 0, 3))
        m.birth = n / len(entries)
        if name == "crate":
            m.box(p, p+1, COPPER, "grip")
        elif name == "aerospace_alloy_fence":
            m.box(p+(.34,0,.34), p+(.66,1,.66), WHITE, name)
        else:
            tex = name if name in TEX else name+"_side"
            others = {face: name+suffix for face,suffix in [("UP","_top"), ("DOWN","_bottom"),
                        ("SOUTH","_front")] if name+suffix in TEX}
            m.box(p+.003, p+.997, WHITE, tex, faces=others)
    return m.finish()


def rail(m, a, b, col=GOLD):
    a, b = vec(a), vec(b)
    for k in (.54, 1.06):
        m.bar(a+Y*k,b+Y*k,.082, col)
    for t in np.linspace(0, 1, int(np.linalg.norm(a-b)/2)+2):
        p = a+(b-a)*t
        m.bar(p,p+Y*1.08,.094, col)


def tower(m, x, z, w, h, col, lamp=True):
    for i in [-1,1]:
        for j in [-1,1]:
            v = V(x+i*w*.5,0,z+j*w*.5)
            m.bar(v,v+Y*h, w*.075, col, "steel")
            f = v - X*i*w
            m.bar(v,f,.22,BASE)
            for k in range(round(h/w)):
                a = h*k / round(h/w)
                b = h*(k+1)/round(h/w)
                c = RED if k%4==3 else col
                m.bar(v+Y*a,f+Y*b, w*.039,c)
                m.bar(v+Y*a,v+Y*b-Z*j*w, w*.039,c)
                if j == 1:
                    m.bar(v+Y*b,v+Y*b-Z*j*w,w*.06,c)
                if i == 1:
                    m.bar(v+Y*b,f+Y*b,w*.06,c)
    if lamp:
        m.bar((x,h,z),(x,h+2.4,z),.12,BASE)
        m.box((x-.14,h+2.4,z-.14),(x+.14,h+2.72,z+.14),0xff3014,"solid",10)


def flood(m,x,y,z,wide=2):
    m.box((x-wide*.5-.25,y-.46,z-.45),(x+wide*.5+.25,y+.46,z),BASE,"steel")
    for i in range(wide):
        a = x-wide*.5+i
        m.box((a+.045,y-.35,z),(a+.955,y+.35,z+.036),0xffe7b4,"solid",7)


def pad():
    m = Mesh()
    m.box((-51,-4,-29), (14,-.16,18), 0x787978,"concrete",tile=2.)
    m.box((-50,-.17,-27), (-11,0,16), 0x5a6267,"concrete",tile=True)
    m.box((-11,-.4,-10),(11,-.024,10), BASE,"grip",tile=True)
    m.box((-9,-.13,-7),(9,0,7), 0x797976,"concrete",tile=True)
    for x in (-5,0,5):
        r = 1.92 if x else 2.9
        m.box((x-r,.002,-r),(x+r,.009,r),0x2b3035,"grip",tile=True)
    for side in (-1,1):
        for k in range(-9,9):
            p = V(k,.012,side*6.75)
            m.quads([p,p+X*.48,p+X*.84-Z*.45*side,p+X*.36-Z*.45*side],GOLD)
        m.box((-9,0,side*5.69-.065),(9,.01,side*5.69+.065),IVORY)
        for z in range(-9,10,3):
            m.box((side*10-.29,0,z-.12),(side*10+.29,.15,z+.12),HOT,"solid",6)
        for k in range(6):
            x = side*(1.6+k*.65)
            m.box((x-.14,-.16,10.2),(x+.14,-.154,17),0x4c5761,"grip",tile=True)
        rail(m,(14,-.1,side*12),(14,-.1,side*3))
    for x,z in ((-6,8.2),(-6,12.2)):
        tower(m,x,z,3,27,IRON,False)
        for y in [1,5,10,14.47,19,24,27]:
            m.box((x-1.8,y,z-1.8),(x+1.8,y+.31,z+1.8),IRON,"grip",tile=True)
            if y != 14.47:
                rail(m,(x-1.8,y+.3,z+1.8),(x+1.8,y+.3,z+1.8),RED if y>19 else GOLD)
        for i in (-1,1):
            m.box((x+i*1.5-.13,27.3,z-.13),(x+i*1.5+.13,27.66,z+.13),0xff3014,"solid",9)
    for z in (8.,11.):
        m.pipe([(-7.8,0,z),(-7.8,24,z),(-6,24,z)],.23,COPPER)
    m.bar((-6,27.24,7),(-6,27.24,13),.45,IRON)
    flood(m,-6,26,14.01,3)
    tower(m, 11.5,-10,1.4,21,IRON)
    tower(m,-15,-15,1.6,25,IRON)
    for x,z in ((11,10), (11,-10),(-17,15),(-30,13)):
        m.bar((x,-.3,z),(x,7.8,z),.22,BASE)
        flood(m,x,8,z)
    for j in (-1,1):
        x = j*.5
        m.pipe([(x,1.5,-3.09),(x,1.5,-6-j*.5), (x,.38,-6-j*.5),
                (x,.38,-11-j*.5),(-19,.38,-11-j*.5)], .18, COPPER if j>0 else TEAL)
        for i in (3.4, 4.7, 5.26):
            m.box((x-.22,1.28,-i-.03),(x+.22,1.72,-i+.03),COLD if j<0 else HOT,"solid",2.2)
    rail(m,(-50,0,16),(13,0,16))
    for k in range(-49,14,3):
        m.box((k,0,16),(k+.28,.25,16.2),COLD,"solid",3.)
    return m.finish()


def bridge():
    # Whole boarding arm retracts into the tower before the countdown.
    m = Mesh()
    m.box((-6,14.65,5.1),(1.2,14.98,7.35), IRON,"grip",tile=True)
    m.box((-1.2,14.65,3.04),(1.2,14.98,6.4), IRON,"grip",tile=True)
    for a,b in [((-6,14.98,5.14),(-1.2,14.98,5.14)),((-6,14.98,7.31),(1.16,14.98,7.31)),
                ((1.16,14.98,7.31),(1.16,14.98,3.15)),((-1.16,14.98,5.14),(-1.16,14.98,3.15))]:
        rail(m,a,b)
        m.bar(vec(a)-.14*Y,vec(b)-.14*Y,.1,GOLD,"solid",1.)
    return m.finish()


MACHINES = [("industrial_compressor",-41,0,-1.5), ("industrial_heat_exchanger",-33,0,-2.5),
            ("chemical_reactor_pe",-27,0,-1.5), ("chemical_reactor_ptfe",-21,0,-1.5)]


def refinery():
    m = Mesh()
    # Integrated factory, cable trays and supply racks.
    for key, x, _, z in MACHINES:
        w = 5 if key == "industrial_compressor" else 3
        m.box((x-.46,.001,z-1),(x+w+.46,.017,3.12),0x36444d,"concrete",tile=True)
        m.bar((x-.5,.018,3.12),(x+w+.5,.018,3.12),.042,GOLD)
        m.pipe([(x+w*.5,.6,-5),(x+w*.5,1.5,-5),(x+w*.5,1.5,z-.06)],.13,TEAL)
        for off in (-.36,.36):
            m.bar((x+w/2+off,0,-4.2),(x+w/2+off,6.1,-4.2),.13,IRON)
    for u,v,y,b in [(-36,-33,1.5,1.5),(-30,-27,1.5,2.5),(-24,-21,2.5,2.5),(-18,-14,2.5,3.5)]:
        m.pipe([(u+.02,y,0),(u+1.4,y,0),(u+1.4,b,0),(v,b,0)] if y!=b else
               [(u+.02,y,0),(v,b,0)], .175, COPPER if u!=-30 else TEAL)
    for x in range(-47,-13,6):
        for z in (-6, 5.8):
            for k in (-.23,.23):
                m.bar((x+k,0,z),(x+k,10,z),.18,BASE,"steel")
            for y in np.arange(0,10,.9):
                m.bar((x-.2,y,z),(x+.2,y+.8,z),.08,IRON)
            m.box((x-.4,0,z-.4),(x+.4,.47,z+.4),IRON,"concrete")
            if z<0:
                m.bar((x-1.6,4.71,z),(x+1.6,4.71,z),.18,BASE)
                m.bar((x,7.8,z),(x,7.8,6),.22,IRON)
                m.bar((x,6,z),(x,7.8,z+2),.23,IRON)
                m.bar((x,6,6),(x,7.8,4),.23,IRON)
                flood(m,x,5.9,-5,2)
        m.bar((x,10,-6),(x,10,5.8),.24,BASE)
        m.box((x-.16,7.52,-1),(x+.16,7.69,2),0xffdbac,"solid",5)
    for z in (-6,5.8):
        for y in (7.6,9.9):
            m.bar((-47,y,z),(-17,y,z),.32,BASE,"steel")
        for x in range(-47,-17,2):
            m.bar((x,7.6,z),(x+2,9.9,z),.15,IRON)
    for i in range(4):
        x1 = -47 + 8*i
        m.box((x1,10,-6.3),(x1+5.1,10.17,5.95),0x4e5d64,"grip",tile=2.)
    for j in range(4):
        y = 2.9+j*.48
        m.pipe([(-49,y,-4.54),(-17,y,-4.54),(-17,y,-15-j*.48),(-10,y,-15-j*.48)],
               .175,[COPPER,IRON,TEAL,IVORY][j])
    for i,x in enumerate([-48,-42,-36,-30,-24,-18,-12]):
        z = -17 if i % 2 else -21
        h = 7 + (i*5)%11
        m.drum((x,0,z),2.48,h,0x8f9694)
        m.drum((x,h,z),2.14,.67,IRON)
        for y in [1, h*.5, h-.55]:
            m.drum((x,y,z),2.55,.38,RED if y==h-.55 else BASE, caps=False)
        m.pipe([(x+1.4,0,z+2.4),(x+1.4,h+1,z+2.4),(x,h+1,z),(x,h+.4,z)],.185)
        m.bar((x-1,h+.68,z),(x-1,h+1.4,z),.16,RED,"solid",6)
        if i in [0,2,4,6]:
            tower(m,x,-12,2.3,h+3,IRON)
        if i in [0,2,3]:
            for j in range(2):
                q = x+.9*j
                m.bar((q,0,z+2.64),(q,h+1,z+2.64),.09,GOLD)
                for t in range(1,h*2):
                    m.bar((x,t/2,z+2.64),(x+.9,t/2,z+2.64),.05,BASE)
    for x,h in [(-46,25),(-41,22),(-32,28)]:
        z = -26
        m.drum((x,0,z),1.25,h,IVORY)
        for j in range(3):
            m.drum((x,h-2-j*3,z),1.28,1.45,RED,caps=False)
        m.drum((x,h,z),1.32,.6,IRON)
        m.drum((x,h+.61,z),.97,.05,DARK)
        m.box((x-.1,h+.8,z+1),(x+.1,h+1.11,z+1.16),RED,"solid",7)
    for x in (-47,-32,-17):
        tower(m,x,14,1.1,11,IRON,False)
        for y in [9.1,10.5]:
            m.bar((x,y,12.1),(x,y,15.9),.24,BASE)
            for z in [12.42,15.58]:
                m.bar((x,y,z),(x,y+.44,z),.19,TEAL)
                if x > -47:
                    last = V(x,y+.45,z)
                    for t in np.linspace(0,1,15)[1:]:
                        v = V(x-15*t,y+.45-4.95*t*(1-t),z)
                        m.bar(last,v,.047,DARK)
                        last=v
    for x in (-15,-13):
        for j in range(3):
            m.box((x,j,-.5),(x+1,j+1,.5),WHITE,"insulated_tank_side",faces={"SOUTH":"insulated_tank_front","UP":"insulated_tank_top"})
        m.pipe([(x+.5,2.93,0),(x+.5,4,0),(x+.5,4,-8),(x+.5,.4,-8)],.12,TEAL if x==-15 else COPPER)
    return m.finish()


def foundry():
    m = Mesh()
    # Furnace and stamping press. The local origin is the centre of the die.
    m.box((-10,0,-2.6),(-5,5,2.6),IRON,"grip",tile=True)
    for i in range(4):
        m.box((-10.2,i*1.31,-2.72),(-4.96,i*1.31+.18,2.72),BASE,"steel",tile=True)
    m.box((-5.05,.61,-1.21),(-4.57,3.05,1.21),DARK,"steel")
    m.box((-4.57,.87,-1.07),(-4.55,2.87,1.07),HOT,"solid",19.)
    for i in range(-4,5):
        m.box((i-1,.0,-.77),(i-.73,1.04,.77),BASE,"steel")
    m.box((-5,.77,-.75),(5,1.,.75),DARK,"grip",BELT,tile=True)
    for side in (-1,1):
        z = .74*side
        m.bar((-4.8,.94,z),(5,.94,z),.124,IRON)
        for x in np.arange(-4.8,5,.4):
            m.box((x-.08,.82,z-.09),(x+.08,.97,z+.09),GOLD,"steel")
        for x in [-1.12,1.12]:
            m.box((x-.23,0,side*1.14-.28),(x+.23,4.28,side*1.14+.28),IRON,"steel",tile=1.5)
            for y in [.1,3.35]:
                m.box((x-.32,y,side*1.14-.37),(x+.32,y+.3,side*1.14+.37),OCHRE,"grip")
            m.bar((x,1.26,side*1.45),(x,2.82,side*1.45),.047,HOT,"solid",2.)
    m.box((-1.4,3.7,-1.4),(1.4,4.4,1.4),BASE,"steel")
    m.drum((0,3.61,0),1,1.32,OCHRE)
    m.box((-.7,.57,-.8),(.7,1.01,.8),IRON,"steel")
    return m.finish()


def die():
    m = Mesh()
    m.drum((0,.2,0),.49,2.7,0xafb7c1)
    m.drum((0,.2,0),.63,.7,BASE)
    m.drum((0,.57,0),.675,.16,RED)
    m.box((-.72,0,-.79),(.72,.35,.79),IRON,"steel")
    for x in range(-3,3):
        p = V(.22*x,.06,.791)
        m.quads([p,p+X*.12,p+X*.23+Y*.22,p+X*.11+Y*.22],GOLD)
    return m.finish()


def props():
    result = {}
    for tag, mat, col, dim in [("ingot","steel",0xff9751,(.87,.24,.47)),
                              ("plate","steel",0xb4c7d7,(1.03,.085,.93)),
                              ("ore","ore",WHITE,(.75,.75,.75)),
                              ("sample","regolith",WHITE,(.63,.63,.63))]:
        m = Mesh()
        x,y,z = dim
        m.box((-x/2,0,-z/2),(x/2,y,z/2),col,mat,2.6 if tag=="ingot" else 0)
        if tag=="ingot":
            m.box((-x*.44,y,-z*.41),(x*.44,y+.044,z*.41),0xffca7c,mat,1.1)
        result[tag] = m.finish()
    return result


def pilot():
    # Original pixel-scale player skin, joint pivots at the shoulders, hips and neck.
    parts = {}
    def paint(m, a, b, col, em=0):
        m.box(vec(a)/16,vec(b)/16,col,"solid",em)
    m = Mesh()
    paint(m,(-4,0,-2),(4,12,2),0xb4401e)
    paint(m,(-4.1,1,-2.12),(4.1,3,2.12),DARK)
    paint(m,(-4.1,5,-2.07),(4.1,6,2.07),IVORY)
    for i in (-1,1):
        paint(m,(i*2.6-.5,2,-2.16),(i*2.6+.5,12,2.16),IRON)
    paint(m,(-3,3,2),(3,11,4),BASE)
    paint(m,(-2.3,5,4),(2.3,10,4.5),IRON)
    paint(m,(-1.8,8,4.5),(1.8,8.6,4.6),COLD,1.)
    paint(m,(-4,10,-2.3),(4,12,2.3),BASE)
    parts["body"] = m.finish()
    m = Mesh()
    paint(m,(-4,0,-4),(4,8,4),0xe5a061)
    paint(m,(-4.06,.55,-3.5),(4.06,7,4.07),0x261f22)
    paint(m,(-4.15,2,-4.3),(4.15,5.6,4.16),DARK)
    paint(m,(-3.6,2.4,-4.41),(3.6,5,-4.31),TEAL)
    paint(m,(-4.4,5,-4.8),(4.4,7.4,4.5),GOLD)
    paint(m,(-3.5,7.38,-3.7),(3.5,8.3,3.7),OCHRE)
    paint(m,(-1.15,7.4,-4.2),(1.15,8.6,4.2),GOLD)
    for s in (-4.5,4.5):
        paint(m,(s-.56,1,-1.7),(s+.55,5,1.7),IRON)
        paint(m,(s-.58,2,-.9),(s+.57,4,.9),IVORY)
    parts["head"] = m.finish()
    m = Mesh()
    paint(m,(-2,-12,-2),(2,0,2),BASE)
    paint(m,(-2.02,-8,-2.02),(2.02,-4,2.02),IRON)
    paint(m,(-2.06,-10,-2.03),(2.06,-9,2.03),OCHRE)
    paint(m,(-2.07,-12,-2.6),(2.07,-10,2.1),DARK)
    parts["leg"] = m.finish()
    m = Mesh()
    paint(m,(-2,-10,-2),(2,2,2),OCHRE)
    paint(m,(-2.08,-3,-2.08),(2.08,-2,2.08),IVORY)
    paint(m,(-2.1,-10,-2.1),(2.1,-7,2.1),BASE)
    paint(m,(-1.91,-10.1,-2.13),(1.91,-9.1,2.13),IRON)
    parts["arm"] = m.finish()
    m = Mesh()
    m.bar((0,-.4,.5),(0,.45,-.5),.09,0x855538,"steel")
    m.bar((0,.19,-.83),(0,.75,-.22),.13,0xbcd7db,"steel")
    for p in [(0,.19,-.83),(0,.75,-.22)]:
        m.bar(p,vec(p)+V(0,-.15,.12),.115,IRON)
    parts["pick"] = m.finish()
    return parts


def smooth(a, b, x):
    t = np.clip((x-a)/(b-a), 0., 1.)
    return t*t*(3-2*t)


def terrain(moon):
    rng = np.random.default_rng(1921 if moon else 2128)
    # Near field in individual blocks, far mountains in steps of four.
    m = Mesh()
    for step, radius in ([(1, 110),(4, 410)] if moon else [(1,80),(4,500)]):
        x, z = np.meshgrid(np.arange(-radius, radius, step), np.arange(-radius, radius, step))
        dist = np.hypot(x,z)
        edge = np.maximum(abs(x),abs(z))
        # Keep the far field aligned to the same world-space noise.
        def noise(s, seed):
            field = np.random.default_rng(seed).uniform(-1,1, (512,512))
            a,b = x/s, z/s
            i,j = np.floor(a).astype("i"), np.floor(b).astype("i")
            u,v = smooth(0,1,a-i), smooth(0,1,b-j)
            l = (1-u)*field[i%512,j%512]+u*field[(i+1)%512,j%512]
            r = (1-u)*field[i%512,(j+1)%512]+u*field[(i+1)%512,(j+1)%512]
            return l*(1-v)+r*v
        if moon:
            hills = smooth(18.,124.,dist)
            h = (noise(9,1)*1.8+noise(23,2)*3.2+noise(52,8)*5)*smooth(10,55,dist)
            h += (10+noise(36,5)*10+noise(71,4)*11+noise(17,6)*4)*hills
            for size in [18, 42, 87]:
                a,b = x//size,z//size
                def rand(n):
                    return np.mod(np.sin(a*43.72+b*54.031+n*345.29)*425.2,1)
                r = size*(.142+.201*rand(size+2))
                d = np.hypot((x%size)-size*(.34+.32*rand(size)), (z%size)-size*(.34+.32*rand(size+1)))/r
                h += r*(.15*np.maximum(0,1-abs(d-1)*4.5)-.32*np.maximum(0,1-d*d))*smooth(10,22,dist)
            h = np.round(h)
            texture = np.where(noise(7,327)>.29, TEX["lunar_dust"], TEX["regolith"])
            texture[(h>10) & (noise(16,67)>.42)] = TEX["anorthosite"]
            tone = np.ones((*x.shape,3))
            mask = edge>=108 if step==4 else edge>=0
        else:
            near = np.maximum(abs(x+18)-33, abs(z+5)-24)
            h = np.minimum(-2,-2-(near-2)*.49+noise(9,45)*2.5)
            p = smooth(62,242,dist)
            base = (-35 + (81+noise(50,19)*34+noise(128,29)*39+noise(19,51)*10+noise(14,17)*6)*p)
            h = np.round(np.maximum(h,base))
            mask = (h>=-4) & (edge>=79 if step==4 else (near>=-3))
            texture = np.select([h>77,h>56,h<-2],[TEX["sand"],TEX["rock"],TEX["sand"]],TEX["soil"])
            tone = np.where((h>77)[...,None], (.94,.98,1.),np.where((h>56)[...,None],
                    (.42,.43,.46),np.where((h<-2)[...,None],(.70,.58,.39),(.23,.43,.23))))
        tone *= np.clip(.99 + rng.normal(0,.037,(*x.shape,1)),.8,1.)
        # Build only exposed voxel faces.
        xyz = np.stack([x,h,z],2)
        m.quads(xyz[mask][:,None]+(CUBE[4]-Y)*step,tone[mask],texture[mask])
        for i,shift in enumerate([(-1,0),(1,0),(0,-1),(0,1)]):
            adjacent = np.roll(h,shift,(0,1))
            use = mask & (adjacent<h)
            lower = np.maximum(adjacent, -6) if not moon else adjacent
            if step == 4:
                use |= mask & (edge<(114 if moon else 86))
                lower = np.where(edge<(114 if moon else 86),np.minimum(h-14,lower),lower)
            dh = np.maximum(h[use]-lower[use],1)[:,None,None]
            scale = (X+Z)*step+Y*dh
            m.quads(xyz[use][:,None]+(CUBE[i]-Y)*scale,tone[use]*.9,texture[use],repeat=np.concatenate([np.ones_like(dh),np.ceil(dh/step)],axis=2))
        if not moon:
            # Tiered conifers with individual trunks and asymmetrical branch tips.
            trees = mask & (h>-3) & (h<49) & (rng.random(h.shape)<(.09 if step==4 else .13))
            if step==1:
                trees &= (near>0)
            p = xyz[trees]
            n = len(p)
            height = rng.uniform(3.,9.,(n,1))
            offset = (-.32*X-.32*Z)
            arr = p[:,None,None] + offset + CUBE[None]*((X+Z)*.64+Y*height[:,None,None])
            m.quads(arr, 0x472c20, "rock")
            shade = rng.uniform(.62,1.14,(n,1))*np.array([.10,.33,.21])
            for j,(y,w) in enumerate([(.24,.27),(.48,.195),(.68,.115),(.86,.057)]):
                ww = np.ceil(height*w*2)*.5
                arr = p[:,None,None] + (height*y)[:,None,None]*Y + (CUBE-.5*(X+Z))*(ww[:,None,None]*2*(X+Z)+np.ceil(height*.21)[:,None,None]*Y)
                m.quads(arr, (shade*(.78+.115*j)).repeat(6,0),"needles")
    return m.finish()


def sea():
    m = Mesh()
    m.quads((CUBE[4]-Y)*2600-1300*(X+Z)-Y*4.01, WHITE, "solid", SEA)
    return m.finish()


def construct(name):
    if name == "earth":
        return terrain(False)
    if name == "moon":
        return terrain(True)
    if name == "raw":
        return assembly(True)
    if name == "side":
        return assembly(False)
    return {"pad":pad, "bridge":bridge, "plant":refinery, "press":foundry, "die":die, "ocean":sea}[name]()
