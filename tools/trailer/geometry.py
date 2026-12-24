"""Bake the mod's real Java meshes in isolation. No game, save or source files are modified."""
from pathlib import Path
import gzip
import io
import struct
import subprocess
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
WORK = ROOT / "run/trailer"
JAVA = ROOT / "src/main/java/com/immersiveaeronautics"
ASSETS = ROOT / "src/main/resources/assets/immersive_aeronautics/textures"
DATA = ROOT / "src/main/resources/data/immersive_aeronautics/structure/multiblocks"


def extract(source, first, end):
    text = (JAVA / (source + ".java")).read_text(encoding="utf-8")
    start = text.index(first)
    return text[start:text.index(end, start)]


def bake():
    # Reuse only the CPU constructors, without the client atlas, registries and world access.
    # JDK 21 compiles this scratch copy and emits the quads with their original UV winding.
    prefix = """package art;
import java.util.*;
import static art.IndustrialGeometry.Surface.*;
import static art.IndustrialPort.Type.*;
record ResourceLocation(String path) {
    static ResourceLocation fromNamespaceAndPath(String id,String path){return new ResourceLocation(path);}
}
class ImmersiveAeronautics { static final String MOD_ID="immersive_aeronautics"; }
enum MachineKind { COMPRESSOR, HEAT_EXCHANGER, REACTOR, SPACECRAFT }
enum Layout { CARGO, PAIRED, SINGLE, ORIGINAL }
enum Direction { NORTH, SOUTH, WEST, EAST, UP, DOWN;
    int getStepX(){return this==EAST?1:this==WEST?-1:0;}
}
record BlockPos(int getX,int getY,int getZ) {}
record Vec3(double x,double y,double z) {
    Vec3 subtract(Vec3 v){return new Vec3(x-v.x,y-v.y,z-v.z);}
    Vec3 cross(Vec3 v){return new Vec3(y*v.z-z*v.y,z*v.x-x*v.z,x*v.y-y*v.x);}
    Vec3 normalize(){double n=Math.max(1e-10,Math.sqrt(x*x+y*y+z*z));return new Vec3(x/n,y/n,z/n);}
}
record AABB(double minX,double minY,double minZ,double maxX,double maxY,double maxZ){}
"""
    hatch = "class VehicleHatch {\n" + extract("multiblock/VehicleHatch", "private static final AABB RIGHT_FRAME", "private static final AABB CELL") + extract("multiblock/VehicleHatch", "public static AABB frame", "static VoxelShape") + "}\n"
    ports = (JAVA / "multiblock/IndustrialPort.java").read_text(encoding="utf8").split("public record ")[1]
    models = """
class IAMultiblocks {
    static final IndustrialMultiblock COMPRESSOR=IndustrialMultiblock.compressor(),
        HEAT_EXCHANGER=IndustrialMultiblock.heatExchanger(),
        REACTOR_PE=IndustrialMultiblock.reactor(false), REACTOR_PTFE=IndustrialMultiblock.reactor(true);
    static final IndustrialMultiblock SPACECRAFT=hull(true), BOOSTER=hull(false);
    static IndustrialMultiblock hull(boolean main) {
        var ports=fittings(main,true);
        ports.put(main?new BlockPos(3,17,7):new BlockPos(2,9,4),new IndustrialPort(REDSTONE,"redstone",Direction.SOUTH));
        return new IndustrialMultiblock(main?"main":"booster",MachineKind.SPACECRAFT,null,false,ports);
    }
""" + extract("multiblock/SpacecraftMultiblock", "private static Map<BlockPos, IndustrialPort> fittings", "for (BlockPos pos : BlockPos.betweenClosed") + """
        }
        return ports;
    }
}
record IndustrialMultiblock(String getUniqueName,MachineKind kind,BlockPos size,boolean corrosionResistant,
                            Map<BlockPos,IndustrialPort> ports) {
    IndustrialMultiblock {
        if (size!=null) {
            ports=new LinkedHashMap<>(ports);
            for(int i=0;i<2;i++) ports.put(new BlockPos(size.getX()/2,i,size.getZ()-1),
                    new IndustrialPort(i==0?REDSTONE:PANEL,"panel",Direction.SOUTH));
        }
    }
    Map<BlockPos,IndustrialPort> fittings(Layout l){return ports;}
""" + extract("multiblock/IndustrialMultiblock", "static IndustrialMultiblock compressor()", "private static BlockMatcher.Result") + "}\n"
    industry = extract("client/IndustrialGeometry", "final class IndustrialGeometry", "public static void draw") + """
    static void dump() {
        for (var t : List.of(IAMultiblocks.COMPRESSOR, IAMultiblocks.HEAT_EXCHANGER,
                IAMultiblocks.REACTOR_PE, IAMultiblocks.REACTOR_PTFE)) {
            Dump.ports(t.getUniqueName(),t.ports());
            MODELS.get(t).mesh.forEach((m,fs)->{
                for(var f:fs) Dump.face(t.getUniqueName(),m.name(),m.id,m.tint,f.a,f.b,f.c,f.d);
            });
        }
    }
}
"""
    hull = extract("client/HullGeometry", "final class HullGeometry", "public static void draw") + """
    static void dump() {
        Dump.ports("main",CARGO_SHIP.ports);
        for (var group : List.of(CARGO_SHIP.faces,CARGO_SHIP.leaf,CARGO_SHIP.panes,BOOSTER.faces)) {
            var tag=group==BOOSTER.faces?"booster":group==CARGO_SHIP.leaf?"leaf":"main";
            for(var f:group) Dump.face(tag,f.finish.name(),f.finish.texture,f.finish.tint,f.a,f.b,f.c,f.d);
        }
    }
}
"""
    dump = """
public class Dump {
    static void ports(String name,Map<BlockPos,IndustrialPort> entries){
        entries.forEach((b,p)->{
            if (p.type()==FLUID) System.out.printf("port %s %d %d %d %s %s%n",name,b.getX(),b.getY(),b.getZ(),p.face(),p.role());
        });
    }
    static void face(String group,String name,ResourceLocation tex,int tint,Vec3... corners) {
        StringBuilder line=new StringBuilder(group+" "+name+" "+tex.path()+" "+(tint&0xffffff));
        for(var v:corners) line.append(" "+v.x()+" "+v.y()+" "+v.z());
        System.out.println(line);
    }
    public static void main(String[] args) { HullGeometry.dump(); IndustrialGeometry.dump(); }
}
"""
    source = (prefix + hatch + "record " + ports + models + industry + hull + dump)
    # The client uses public fields on Minecraft's vectors. Standalone records use accessors.
    import re
    source = re.sub(r"\.(min[XYZ]|max[XYZ]|x|y|z)\b(?!\()", r".\1()", source)
    WORK.mkdir(exist_ok=True, parents=True)
    (WORK / "Dump.java").write_text(source, encoding="utf8")
    subprocess.run(["javac", "-encoding", "UTF-8", "-d", ".", "Dump.java"], cwd=WORK, check=True)
    result = subprocess.check_output(["java", "-cp", ".", "art.Dump"], cwd=WORK)
    (WORK / "mesh.txt").write_bytes(result)


def meshes():
    path = WORK / "mesh.txt"
    if not path.exists() or any(f.stat().st_mtime > path.stat().st_mtime for f in [Path(__file__), *JAVA.glob("client/*Geometry.java"), *JAVA.glob("multiblock/*.java")]):
        bake()
    groups, ports = {}, {}
    for line in path.read_text().splitlines():
        tag, name, tex, tint, *v = line.split()
        if tag == "port":
            ports.setdefault(name, []).append((np.array([int(tex), int(tint), int(v[0])]), *v[1:]))
        else:
            coords = np.asarray(v, dtype="f").reshape(4, 3)
            groups.setdefault(tag, []).append((name, tex.removeprefix("block/"), int(tint), coords))
    return groups, ports


def blocks(template="spacecraft"):
    """Read the checked-in, big-endian StructureTemplate (tags 3, 8, 9, 10)."""
    stream = io.BytesIO(gzip.decompress((DATA / (template + ".nbt")).read_bytes()))

    def num(t="B"):
        return struct.unpack(">" + t, stream.read(struct.calcsize(t)))[0]

    def tag(n):
        if n == 3:
            return num("i")
        if n == 8:
            return stream.read(num("H")).decode()
        if n == 9:
            kind = num()
            return [tag(kind) for _ in range(num("i"))]
        if n == 10:
            result = {}
            while kind := num():
                key = tag(8)
                result[key] = tag(kind)
            return result
        raise ValueError(n)

    assert num() == 10 and tag(8) == ""
    data = tag(10)
    palette = [item["Name"].split(":")[1] for item in data["palette"]]
    return [(np.array(b["pos"]), palette[b["state"]]) for b in data["blocks"]]


if __name__ == "__main__":
    bake()
    print({key: len(faces) for key, faces in meshes()[0].items()})
    print(len(blocks()), len(blocks("booster")))
