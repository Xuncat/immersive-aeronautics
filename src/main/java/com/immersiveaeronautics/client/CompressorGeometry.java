package com.immersiveaeronautics.client;

import com.immersiveaeronautics.client.SheetGeometry.Patch;
import com.immersiveaeronautics.multiblock.CompressorBody;
import com.immersiveaeronautics.multiblock.IndustrialBody.Drum;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.COMPRESSOR;
import static com.immersiveaeronautics.client.IndustrialGeometry.v;
import static com.immersiveaeronautics.client.SheetGeometry.HEIGHT;
import static com.immersiveaeronautics.client.SheetGeometry.WIDTH;

/** Moving fans and octagonal tanks supplement the static sheet metal. */
final class CompressorGeometry {
    private CompressorGeometry() {}

    static void receivers(IndustrialGeometry mesh) {
        receiver(mesh,CompressorBody.RECEIVER,1,56,8,58,66);
        receiver(mesh,CompressorBody.HEADER,0,112,7,104,8);
    }

    // The shared rotor is built once. Local +Z points towards the operator.
    private static final IndustrialGeometry ROTOR = rotor();

    private static final IndustrialGeometry NEEDLE=new IndustrialGeometry();
    static {
        NEEDLE.box(IndustrialGeometry.Surface.STOCK_BLACK,-.33,-.55,0,.33,2.8,.2);
    }

    static void dial(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float fraction) {
        pose.pushPose();
        pose.translate(40/16.,25/16.,42.05/16.);
        pose.mulPose(Axis.ZP.rotationDegrees(65-130*fraction));
        NEEDLE.renderMesh(pose,buffers,light,overlay,false);
        pose.popPose();
    }

    private static IndustrialGeometry rotor() {
        var mesh=new IndustrialGeometry();
        var blade=new Patch(116,80).crop(4,5);
        var edge=new Patch(120,80).crop(1,5);
        var dark=new Patch(121,80).crop(4,5);
        for (int i=0;i<5;i++) {
            float angle=i*(float)(2*Math.PI/5);
            // Pitched steel blade. Both tips stay inside the six-pixel radius of the opening.
            Vec3 a=v(-.75,1.35,.6).zRot(angle), b=v(.85,1.35,.2).zRot(angle);
            Vec3 c=v(2.75,5.1,-.275).zRot(angle), d=v(-.35,5.8,.5).zRot(angle);
            Vec3 back=v(0,0,-.6);
            mesh.quad(COMPRESSOR,a,b,c,d,blade);
            mesh.quad(COMPRESSOR,d.add(back),c.add(back),b.add(back),a.add(back),dark);
            mesh.quad(COMPRESSOR,a,d,d.add(back),a.add(back),edge);
            mesh.quad(COMPRESSOR,c,b,b.add(back),c.add(back),dark);
            mesh.quad(COMPRESSOR,d,c,c.add(back),d.add(back),edge);
        }
        return mesh;
    }

    static void drawFans(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float ticks) {
        for (int x : CompressorBody.FAN_CENTERS) {
            pose.pushPose();
            pose.translate(x/16.,24/16.,(CompressorBody.FAN_BACK+CompressorBody.FAN_FRONT)/32.);
            pose.mulPose(Axis.ZP.rotationDegrees(-7.2f*ticks));
            ROTOR.renderMesh(pose,buffers,light,overlay,false);
            pose.popPose();
        }
    }

    private static Vec3 point(Drum tank, int x, int i) {
        double angle=(i+.5)*Math.PI/4;
        return v(x,tank.a()+tank.radius()*Math.cos(angle),tank.depth()+tank.radius()*Math.sin(angle));
    }

    private static void receiver(IndustrialGeometry mesh, Drum tank, int x, int y,
                                 int facetHeight, int capX, int capY) {
        var left=v(tank.start(),tank.a(),tank.depth());
        var right=v(tank.end(),tank.a(),tank.depth());

        for (int i=0; i<8; i++) {
            Vec3 a=point(tank,tank.start(),i), b=point(tank,tank.start(),i+1);
            Vec3 c=point(tank,tank.end(),i+1), d=point(tank,tank.end(),i);
            // Sample the highlight, belly and underside separately on the exposed upper cylinder.
            int row=tank==CompressorBody.HEADER ? switch (i) {
                case 1,5 -> 1;
                case 2,4 -> 2;
                case 3 -> 3;
                default -> 0;
            } : 0;
            var strip=new Patch(x,y+row*facetHeight).crop(tank.end()-tank.start(),facetHeight);
            mesh.quad(COMPRESSOR,b,c,d,a,strip);
            // Project the cap onto the YZ plane so that the steel grain meets at each seam.
            cap(mesh,left,b,a,capX,capY);
            cap(mesh,right,d,c,capX,capY);
        }
    }

    private static void cap(IndustrialGeometry mesh, Vec3 center, Vec3 a, Vec3 b, int x, int y) {
        float ua=x+(float)(a.z()-center.z())*16, va=y-(float)(a.y()-center.y())*16;
        float ub=x+(float)(b.z()-center.z())*16, vb=y-(float)(b.y()-center.y())*16;
        var uv=new IndustrialGeometry.Region(x/WIDTH,y/HEIGHT,ua/WIDTH,va/HEIGHT,ua/WIDTH,va/HEIGHT,ub/WIDTH,vb/HEIGHT);
        mesh.quad(COMPRESSOR,center,a,a,b,uv);
    }
}
