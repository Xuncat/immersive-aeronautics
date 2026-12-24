package com.immersiveaeronautics.client;

import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.flight.FlightSequence;
import net.minecraft.client.renderer.RenderType;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

final class FlightRenderer extends EntityRenderer<FlightEntity> {
    FlightRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public ResourceLocation getTextureLocation(FlightEntity flight) { return InventoryMenu.BLOCK_ATLAS; }
    @Override public boolean shouldRender(FlightEntity entity, Frustum view, double x, double y, double z) {
        return view.isVisible(entity.getBoundingBox().inflate(6,19,6));
    }
    @Override public void render(FlightEntity entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
        var vehicle = entity.vehicle();
        var pivot = vehicle.pivot(entity.layout());
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-entity.facing().toYRot()));
        if (entity.mirrored()) pose.scale(-1,1,1);
        pose.translate(-pivot.getX()-.5,-pivot.getY(),-pivot.getZ()-.5);
        HullGeometry.draw(vehicle,pose,buffers,light,OverlayTexture.NO_OVERLAY,entity.layout(),0);
        if (entity.journey()!=0 || entity.newLaunch()) {
            float time=entity.clock()+partial;
            int ignition=entity.journey()!=0?FlightSequence.COUNTDOWN:0;
            boolean thrust=entity.descending()? !entity.secondary() && time>=FlightSequence.APPROACH
                    && entity.journey()!=0 && time<FlightSequence.APPROACH+FlightSequence.LANDING-20
                    : time>ignition-FlightSequence.IGNITION_LEAD && (entity.journey()==0 || time<entity.cruiseStart());
            if (thrust) {
                boolean side=entity.secondary();
                boolean single=side && entity.layout()!=com.immersiveaeronautics.multiblock.SpacecraftMultiblock.Layout.PAIRED;
                pose.translate(side?(single?1.5:2):3,0,side?(single?2.5:3):5);
                if (side) pose.scale(.58f,.58f,.58f);
                if (entity.descending()) pose.scale(.65f,.9f,.65f);
                float power=entity.newLaunch() && !entity.descending()
                        ? (float)FlightSequence.ease((time-ignition+FlightSequence.IGNITION_LEAD)/24) : 1;
                float length=(1.1f+7.4f*power)*(1+.09f*(float)Math.sin(time*1.4));
                float scale=(side?.58f:1)*(entity.descending()?.9f:1);
                var nozzle=entity.nozzlePosition(entity.getPosition(partial));
                var impact=entity.level().clip(new ClipContext(nozzle,nozzle.add(0,-length*scale,0),
                        ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,entity));
                if(impact.getType()==HitResult.Type.BLOCK)
                    length=(float)Math.max(0,(nozzle.y-impact.getLocation().y-.04)/scale);
                if(length>.04f)plume(pose,buffers,length,power);
            }
        }
        pose.popPose();
    }

    /** The bright core widens at ignition while the longer outer plume fades into the particle trail. */
    private static void plume(PoseStack pose, MultiBufferSource buffers,float length,float power) {
        var out=buffers.getBuffer(RenderType.lightning());
        float radius=.4f+1.15f*power;
        ring(pose,out,0,-length*.28f,radius*.86f,radius,0xaaffad43,0x70ff6c18);
        ring(pose,out,-length*.28f,-length,radius,radius*.27f,0x70ff6c18,0x00ff480c);
        ring(pose,out,0,-length*.57f,radius*.65f,radius*.22f,0xdfffeed0,0x40ffac42);
    }

    private static void ring(PoseStack pose,com.mojang.blaze3d.vertex.VertexConsumer out,
                             float top,float bottom,float outer,float inner,int bright,int dim) {
        for(int i=0;i<12;i++) {
            double a=i*Math.PI/6,b=a+Math.PI/6;
            float x1=(float)Math.cos(a),z1=(float)Math.sin(a);
            float x2=(float)Math.cos(b),z2=(float)Math.sin(b);
            out.addVertex(pose.last(),x1*outer,top,z1*outer).setColor(bright);
            out.addVertex(pose.last(),x2*outer,top,z2*outer).setColor(bright);
            out.addVertex(pose.last(),x2*inner,bottom,z2*inner).setColor(dim);
            out.addVertex(pose.last(),x1*inner,bottom,z1*inner).setColor(dim);
        }
    }
}
