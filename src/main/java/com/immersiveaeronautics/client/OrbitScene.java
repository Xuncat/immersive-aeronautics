package com.immersiveaeronautics.client;

import com.immersiveaeronautics.mixin.LevelStarsAccessor;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Plays the same perspective shot even while the client replaces its world and flight entity. */
final class OrbitScene {
    private static final int SPACE=0xff030408;
    private TextureTarget target;

    void draw(Minecraft mc, FlightCinema flight, FlightCinema.Shot camera,
              double fov, float roll, float opacity, float atmosphere, int light,
              float attitude,float drift,boolean exterior,float heat) {
        mc.renderBuffers().bufferSource().endBatch();
        var main = mc.getMainRenderTarget();
        if (target == null) {
            target = new TextureTarget(main.viewWidth, main.viewHeight, true, Minecraft.ON_OSX);
            target.setClearColor(3/255f, 4/255f, 8/255f, 1);
        } else if (target.viewWidth != main.viewWidth || target.viewHeight != main.viewHeight) {
            target.resize(main.viewWidth, main.viewHeight, Minecraft.ON_OSX);
        }

        var projection = new Matrix4f().perspective((float)Math.toRadians(fov),
                target.viewWidth / (float)target.viewHeight, .05f, 192);
        var rotation = new Quaternionf().rotationYXZ((float)Math.toRadians(180 - camera.yaw()),
                (float)Math.toRadians(-camera.pitch()), (float)Math.toRadians(roll)).conjugate();
        var modelView = RenderSystem.getModelViewStack();
        float fogStart = RenderSystem.getShaderFogStart();
        RenderSystem.backupProjectionMatrix();
        modelView.pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        try {
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            FogRenderer.setupNoFog();
            mc.gameRenderer.resetProjectionMatrix(projection);
            var sky=new Quaternionf(rotation);
            if (!exterior) sky.rotateY(-flight.facing.toYRot()*net.minecraft.util.Mth.DEG_TO_RAD)
                    .rotateX(-attitude*net.minecraft.util.Mth.DEG_TO_RAD)
                    .rotateY(flight.facing.toYRot()*net.minecraft.util.Mth.DEG_TO_RAD);
            sky.rotateY(drift*net.minecraft.util.Mth.DEG_TO_RAD);
            drawAtmosphere(mc,new Matrix4f().rotation(sky),atmosphere,heat,drift);
            drawStars(mc, new Matrix4f().rotation(sky), projection, 1-atmosphere);
            if (heat>0) drawEntry(new Matrix4f().rotation(rotation),heat,drift);

            RenderSystem.enableDepthTest();
            Lighting.setupLevel();
            var hull = new PoseStack();
            hull.mulPose(rotation);
            hull.translate(-camera.x(), -camera.y(), -camera.z());
            if (exterior) {
                hull.translate(flight.center.x,flight.center.y,flight.center.z);
                hull.mulPose(Axis.YP.rotationDegrees(-flight.facing.toYRot()));
                hull.mulPose(Axis.XP.rotationDegrees(attitude));
                hull.mulPose(Axis.YP.rotationDegrees(flight.facing.toYRot()));
                hull.translate(-flight.center.x,-flight.center.y,-flight.center.z);
            }
            hull.mulPose(Axis.YP.rotationDegrees(-flight.facing.toYRot()));
            if (flight.mirrored) hull.scale(-1, 1, 1);
            var pivot = IAMultiblocks.SPACECRAFT.pivot(flight.layout);
            hull.translate(-pivot.getX() - .5, -pivot.getY(), -pivot.getZ() - .5);
            HullGeometry.draw(IAMultiblocks.SPACECRAFT, hull, mc.renderBuffers().bufferSource(), light,
                    OverlayTexture.NO_OVERLAY, flight.layout, 0);
            mc.renderBuffers().bufferSource().endBatch();

            main.bindWrite(true);
            // Draw the framebuffer directly in clip space, independent of the world or GUI projection.
            RenderSystem.setProjectionMatrix(new Matrix4f(), VertexSorting.ORTHOGRAPHIC_Z);
            composite(opacity);
        } finally {
            Lighting.setupFor3DItems();
            RenderSystem.setShaderFogStart(fogStart);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.restoreProjectionMatrix();
            main.bindWrite(true);
        }

    }

    private void composite(float opacity) {
        // Framebuffer UVs run from the bottom left.
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, target.getColorTextureId());
        var quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int alpha = Math.round(opacity * 255);
        quad.addVertex(-1, 1, 0).setUv(0, 1).setColor(255, 255, 255, alpha);
        quad.addVertex(-1, -1, 0).setUv(0, 0).setColor(255, 255, 255, alpha);
        quad.addVertex(1, -1, 0).setUv(1, 0).setColor(255, 255, 255, alpha);
        quad.addVertex(1, 1, 0).setUv(1, 1).setColor(255, 255, 255, alpha);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.enableDepthTest();
    }

    private static void drawAtmosphere(Minecraft mc,Matrix4f view,float amount,float heat,float drift) {
        var color=mc.level==null?new net.minecraft.world.phys.Vec3(.2,.4,.66):
                mc.level.getSkyColor(mc.gameRenderer.getMainCamera().getPosition(),0);
        int daylight=FastColor.ARGB32.color(255,(int)(color.x*255),(int)(color.y*255),(int)(color.z*255));
        RenderSystem.disableDepthTest();
        RenderSystem.disableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var sky=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        // A surrounding mesh gives the horizon a direction, including during the cabin pitch-over.
        for(int lat=-90;lat<90;lat+=6) for(int lon=0;lon<360;lon+=6) {
            int low=skyColor(lat,lon,amount,heat,daylight,drift);
            int high=skyColor(lat+6,lon,amount,heat,daylight,drift);
            skyVertex(sky,view,lat,lon,low);
            skyVertex(sky,view,lat+6,lon,high);
            skyVertex(sky,view,lat+6,lon+6,high);
            skyVertex(sky,view,lat,lon+6,low);
        }
        BufferUploader.drawWithShader(sky.buildOrThrow());
    }

    private static int skyColor(int lat,int lon,float amount,float heat,int daylight,float drift) {
        float altitude=(lat+90)/180f;
        int sky=FastColor.ARGB32.lerp(altitude,0xff10254a,daylight);
        float clouds=(float)Math.max(0,Math.sin(Math.toRadians(lon*5+drift*12))
                *Math.cos(Math.toRadians(lat*11+drift*5))-.5);
        sky=FastColor.ARGB32.lerp(clouds*.7f,sky,0xffdedede);
        sky=FastColor.ARGB32.lerp(amount,SPACE,sky);
        return FastColor.ARGB32.lerp(heat*.55f,sky,0xffff6c18);
    }

    private static void skyVertex(com.mojang.blaze3d.vertex.BufferBuilder mesh,Matrix4f view,
                                  int lat,int lon,int color) {
        double y=Math.toRadians(lat),x=Math.toRadians(lon);
        mesh.addVertex(view,(float)(80*Math.cos(y)*Math.sin(x)),(float)(80*Math.sin(y)),
                (float)(80*Math.cos(y)*Math.cos(x))).setColor(color);
    }

    private static void drawEntry(Matrix4f view,float heat,float drift) {
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var streaks=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
        for(int i=0;i<32;i++) {
            double angle=i*Math.PI/16;
            float x=(float)Math.sin(angle)*24,z=(float)Math.cos(angle)*24;
            float dx=(float)Math.cos(angle)*.12f,dz=-(float)Math.sin(angle)*.12f;
            float y=48-(drift*240+i*17)%96;
            int bright=FastColor.ARGB32.color(Math.round(heat*180),0xff,0xad,0x43);
            streaks.addVertex(view,x-dx,y,z-dz).setColor(0x00ff6c18);
            streaks.addVertex(view,x+dx,y,z+dz).setColor(0x00ff6c18);
            streaks.addVertex(view,x+dx,y-12,z+dz).setColor(bright);
            streaks.addVertex(view,x-dx,y-12,z-dz).setColor(bright);
        }
        BufferUploader.drawWithShader(streaks.buildOrThrow());
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }

    private static void drawStars(Minecraft mc, Matrix4f view, Matrix4f projection, float brightness) {
        var stars = ((LevelStarsAccessor)mc.levelRenderer).ia$stars();
        if (stars==null) return;
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(.76f, .82f, .94f, brightness);
        stars.bind();
        try {
            stars.drawWithShader(view, projection, GameRenderer.getPositionShader());
        } finally {
            VertexBuffer.unbind();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.disableBlend();
            RenderSystem.enableDepthTest();
        }
    }

    void close(Minecraft mc) {
        if (target != null) {
            target.destroyBuffers();
            target = null;
            mc.getMainRenderTarget().bindWrite(true);
        }
    }
}
