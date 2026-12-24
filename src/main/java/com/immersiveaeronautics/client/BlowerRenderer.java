package com.immersiveaeronautics.client;

import com.immersiveaeronautics.client.IndustrialGeometry.Surface;
import com.immersiveaeronautics.habitat.BlowerBlock;
import com.immersiveaeronautics.habitat.BlowerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.*;

/** One shaft at the four-block intersection. Coordinates in sixteenths, cabin at +Z. */
public final class BlowerRenderer implements BlockEntityRenderer<BlowerBlockEntity> {
    private final IndustrialGeometry housing = new IndustrialGeometry();
    private final IndustrialGeometry rotor = new IndustrialGeometry();
    private final IndustrialGeometry supply = new IndustrialGeometry();
    private final IndustrialGeometry recovery = new IndustrialGeometry();

    public BlowerRenderer(BlockEntityRendererProvider.Context context) {
        buildMotor();
        buildGuard();
        buildRotor();
        markings(supply, BLUE);
        markings(recovery, AMBER);
    }

    @Override public AABB getRenderBoundingBox(BlowerBlockEntity fan) {
        var box = new AABB(fan.getBlockPos());
        if (fan.getBlockState().getValue(BlowerBlock.PART) != 0) return box;
        var right = fan.getBlockState().getValue(BlowerBlock.FACING).getCounterClockWise();
        return box.expandTowards(right.getStepX(), 1, right.getStepZ());
    }

    @Override public void render(BlowerBlockEntity fan, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        var state = fan.getBlockState();
        if (state.getValue(BlowerBlock.PART) != 0 || fan.getLevel() == null) return;
        var front = state.getValue(BlowerBlock.FACING);
        var right = front.getCounterClockWise();
        var pos = fan.getBlockPos().relative(front);
        if (fan.getLevel().hasChunkAt(pos)) {
            int room = LevelRenderer.getLightColor(fan.getLevel(), pos);
            light = LightTexture.pack(Math.max(LightTexture.block(light),LightTexture.block(room)),
                    Math.max(LightTexture.sky(light),LightTexture.sky(room)));
        }
        pose.pushPose();
        pose.translate(.5 + .5*right.getStepX(), 1, .5 + .5*right.getStepZ());
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        housing.renderMesh(pose, buffers, light, overlay, false);
        var mode = state.getValue(BlowerBlock.EXTRACTING) ? recovery : supply;
        mode.renderMesh(pose, buffers, light, overlay, false);
        pose.mulPose(Axis.ZP.rotationDegrees(fan.angle(partialTick)));
        rotor.renderMesh(pose, buffers, light, overlay, false);
        pose.popPose();
    }

    private static Vec3 point(double radius, int i, double z) {
        double a = Math.PI * (i + .5) / 6;
        return new Vec3(radius * Math.cos(a)/16, radius * Math.sin(a)/16, z/16);
    }

    private static void ring(IndustrialGeometry mesh, Surface metal, double inner, double outer, double z, double end) {
        for (int i=0; i<12; i++) {
            var a = point(outer,i,z);
            var b = point(outer,i+1,z);
            var c = point(outer,i+1,end);
            var d = point(outer,i,end);
            var e = point(inner,i,z);
            var f = point(inner,i+1,z);
            var g = point(inner,i+1,end);
            var h = point(inner,i,end);
            mesh.quad(metal,a,b,c,d);
            mesh.quad(metal,d,c,g,h);
            mesh.quad(metal,b,a,e,f);
            if (inner > 0) mesh.quad(FRAME,f,e,h,g);
        }
    }

    private void buildMotor() {
        housing.box(BLACK,-16,-16,.6,16,16,1.3);
        housing.box(STEEL,-16,-16,1.3,16,16,2.5);
        housing.box(FRAME,-15,-15,2.5,15,15,2.8);
        ring(housing,FRAME,0,9,-5.5,.6);
        for (int i=0; i<3; i++) ring(housing,STEEL,8.9,10.4,-5+i*1.8,-4.2+i*1.8);
        ring(housing,STEEL,0,7.8,-6.2,-5.5);
        ring(housing,RIM,4.25,7.2,-7.36,-6.2);
        ring(housing,STEEL,3.6,4.35,-8,-7.4);
        ring(housing,BLACK,0,4.2,-6.55,-6.22);
        housing.box(FRAME,-6,7,-4,6,11,.3);
        housing.box(STEEL,-6.1,11,-4.1,6.1,12,.4);
        for (int s : new int[]{-1,1}) {
            double foot = s*9.4, terminal = s*3, side = s*11.5;
            housing.box(FRAME,foot-2,-16,-7.3,foot+2,-14,1);
            housing.box(RIM,foot-1.6,-14,-7,foot+1.6,-13.4,.8);
            housing.box(STEEL,foot-1.2,-13.4,-5,foot+1.2,-5,1);
            housing.box(FRAME,side-2.5,-5,-4,side+2.5,5,.9);
            housing.box(STEEL,13.8*s-1,-4,-3.8,13.8*s+1,4,.2);
            housing.box(BRASS,15*s-1,-1.6,-3,15*s+1,1.6,-1);
            housing.box(COPPER,side-.6,4,-2.7,side+.6,12.5,-1.4);
            housing.box(COPPER,7*s-4.6,11.3,-2.7,7*s+4.6,12.5,-1.4);
            housing.box(PE,terminal-2,12,-3.3,terminal+2,14,-.7);
            housing.box(BRASS,terminal-1.4,14,-3,terminal+1.4,15.5,-1);
            housing.box(FRAME,terminal-.8,15.5,-2.75,terminal+.8,16,-1.25);
        }
    }

    private static void markings(IndustrialGeometry mesh, Surface color) {
        mesh.box(color,-3.7,12.6,7.75,3.7,14.25,7.95);
        ring(mesh,color,4.2,5.45,-7.65,-7.34);
    }

    private void buildGuard() {
        ring(housing,BLACK,0,13.4,2.81,3.04);
        ring(housing,FRAME,12.3,13.9,3.05,6.5);
        ring(housing,RIM,12.1,14.46,3.2,3.88);
        ring(housing,STEEL,12.4,14.64,6.46,7.22);
        ring(housing,RIM,13.84,14.64,7.22,7.41);
        ring(housing,BRONZE,12.22,12.9,7.2,7.39);
        for (int sx : new int[]{-1,1}) for (int sy : new int[]{-1,1}) {
            double x = 12.8*sx, y = 12.8*sy;
            housing.box(FRAME,x-1.8,y-1.8,2.8,x+1.8,y+1.8,7.1);
            housing.box(STEEL,11*sx-2,11*sy-2,5.9,11*sx+2,11*sy+2,7.2);
            housing.box(RIM,x-2.35,y-2.35,7.1,x+2.35,y+2.35,7.5);
            housing.box(BLACK,x-1.7,y-1.7,7.5,x+1.7,y+1.7,7.64);
            housing.box(BRASS,x-1.2,y-1.2,7.64,x+1.2,y+1.2,7.86);
            housing.box(FRAME,x-.82,y-.22,7.86,x+.82,y+.22,7.93);
        }
        for (double y : new double[]{-5.8,5.8}) {
            housing.box(BLACK,-12.6,y-.4,7.4,12.6,y+.4,7.82);
            housing.box(RIM,-12.6,y+.28,7.82,12.6,y+.4,7.9);
        }
        housing.box(BLACK,-4.52,12.12,7.3,4.52,14.78,7.75);
        housing.box(BLACK,-5.4,-14.5,7.16,5.4,-12.3,7.76);
        for (int i=-1; i<=1; i++) for (int j=0; j<3; j++) {
            double x = i*3.6 + j*.55 - .54, y = -14.5+j*.73;
            housing.box(AMBER,x-.8,y,7.76,x+.8,y+.73,7.84);
        }
    }

    private static Vec3 blade(double[] row, double t, double dz, int blade) {
        double x = row[0], y = row[1]+t*(row[2]-row[1]);
        double z = 5 + row[3]*(2*t-1) + dz;
        return new Vec3(x/16,y/16,z/16).zRot(blade*(float)Math.PI/2);
    }

    private void buildRotor() {
        // Radius, leading and trailing edge and pitch. All four tips clear the fixed duct.
        double[][] sections = {{1.6,-1.34,1.22,.22},{5.56,-2.58,2.64,.51},{10.08,-2,4.44,.49},{10.92,-1.08,3.24,.38}};
        for (int k=0; k<4; k++) for (int j=0; j<sections.length-1; j++) {
            var a = sections[j];
            var b = sections[j+1];
            var paint = j==2 && k==0 ? AMBER : BLADE;
            rotor.quad(paint,blade(a,.24,.17,k),blade(b,.24,.17,k),blade(b,1,.17,k),blade(a,1,.17,k));
            rotor.quad(STEEL,blade(a,0,.17,k),blade(b,0,.17,k),blade(b,.24,.17,k),blade(a,.24,.17,k));
            rotor.quad(FRAME,blade(a,0,-.17,k),blade(b,0,-.17,k),blade(b,0,.17,k),blade(a,0,.17,k));
            rotor.quad(RIM,blade(a,1,.17,k),blade(b,1,.17,k),blade(b,1,-.17,k),blade(a,1,-.17,k));
            rotor.quad(STEEL,blade(b,0,-.17,k),blade(a,0,-.17,k),blade(a,1,-.17,k),blade(b,1,-.17,k));
            if (j==2) rotor.quad(paint,blade(b,0,-.17,k),blade(b,1,-.17,k),blade(b,1,.17,k),blade(b,0,.17,k));
        }
        ring(rotor,FRAME,0,3.44,3.06,5.66);
        ring(rotor,BRASS,0,3.1,5.66,6.34);
        ring(rotor,FRAME,0,1.82,6.34,6.72);
        rotor.box(RIM,-1,-.3,6.72,1,.3,6.82);
    }
}
