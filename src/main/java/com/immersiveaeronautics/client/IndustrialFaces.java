package com.immersiveaeronautics.client;

import com.immersiveaeronautics.client.IndustrialGeometry.Face;
import com.immersiveaeronautics.client.IndustrialGeometry.Region;
import com.immersiveaeronautics.client.IndustrialGeometry.Surface;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Resolve coplanar panels once when constructing the six standard machines. */
final class IndustrialFaces {
    private IndustrialFaces() {}
    private static final double EPS = 1e-8;
    private static final Region FULL = new Region(0,0,1,1);

    private record Plane(long x, long y, long z, long offset) {
        static Plane of(Face f) {
            Vec3 n=f.normal();
            return new Plane(Math.round(n.x/EPS), Math.round(n.y/EPS), Math.round(n.z/EPS),
                    Math.round(n.dot(f.a())/EPS));
        }
    }

    private record Vertex(Vec3 p, float u, float v) {
        Vertex lerp(Vertex b, double t) {
            return new Vertex(p.lerp(b.p,t), (float)(u+(b.u-u)*t), (float)(v+(b.v-v)*t));
        }
    }

    // The last material in draw order owns any shared patch. Plane keys
    // include orientation, so a hidden back face cannot erase the exterior.
    static void trim(Map<Surface,List<Face>> mesh) {
        var planes=new HashMap<Plane,List<Face>>();
        for (Surface surface : new ArrayList<>(mesh.keySet()).reversed()) {
            var result=new ArrayList<Face>();
            for (Face face : mesh.get(surface).reversed()) {
                var covers=planes.computeIfAbsent(Plane.of(face),k->new ArrayList<>());
                List<Face> parts=List.of(face);
                for (Face cover : covers) {
                    var rest=new ArrayList<Face>();
                    for (Face part : parts) subtract(part,cover,rest);
                    parts=rest;
                    if (parts.isEmpty()) break;
                }
                result.addAll(parts);
                covers.add(face);
            }
            mesh.put(surface,result.reversed());
        }
    }

    // Cut a convex face along each edge of the covering panel, keeping
    // the outside strips and interpolating atlas coordinates at the cuts.
    private static void subtract(Face face, Face cover, List<Face> result) {
        Region r=face.region()==null?FULL:face.region();
        var polygon=new ArrayList<Vertex>(4);
        polygon.add(new Vertex(face.a(),r.au(),r.av()));
        polygon.add(new Vertex(face.b(),r.bu(),r.bv()));
        if (!face.b().equals(face.c())) polygon.add(new Vertex(face.c(),r.cu(),r.cv()));
        polygon.add(new Vertex(face.d(),r.du(),r.dv()));
        var loop=List.of(cover.a(),cover.b(),cover.c(),cover.d());
        int start=result.size();
        for (int i=0;i<4;i++) {
            Vec3 a=loop.get(i),b=loop.get((i+1)%4);
            if (a.equals(b)) continue; // triangle at a drum end
            Vec3 axis=cover.normal().cross(b.subtract(a)).normalize();
            var inner=new ArrayList<Vertex>();
            var outer=new ArrayList<Vertex>();
            boolean inside=false,outside=false;
            for (int j=0;j<polygon.size();j++) {
                Vertex p=polygon.get(j),q=polygon.get((j+1)%polygon.size());
                double d=p.p.subtract(a).dot(axis),e=q.p.subtract(a).dot(axis);
                if (d>=-EPS) inner.add(p);
                if (d<=EPS) outer.add(p);
                if (d>EPS) inside=true;
                if (d<-EPS) outside=true;
                if ((d>EPS && e<-EPS) || (d<-EPS && e>EPS)) {
                    Vertex cut=p.lerp(q,d/(d-e));
                    inner.add(cut);
                    outer.add(cut);
                }
            }
            if (!inside) {
                // No intersection. Preserve the original quad, unsplit.
                result.subList(start,result.size()).clear();
                result.add(face);
                return;
            }
            if (!outside) continue;
            for (int j=1;j+1<outer.size();j+=2) {
                // A final triangle repeats B, as in IndustrialGeometry.cap.
                Vertex p=outer.getFirst(),q=outer.get(j);
                Vertex s=j+2<outer.size()?outer.get(j+1):q;
                Vertex t=outer.get(Math.min(j+2,outer.size()-1));
                result.add(new Face(p.p,q.p,s.p,t.p,face.normal(),
                        new Region(p.u,p.v,q.u,q.v,s.u,s.v,t.u,t.v)));
            }
            polygon=inner;
        }
    }
}
