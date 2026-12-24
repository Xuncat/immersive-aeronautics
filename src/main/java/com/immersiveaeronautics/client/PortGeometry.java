package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/** Single-cell ports and the temporary casing used at a chunk boundary. */
final class PortGeometry {
    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"block/"+name);
    }
    static final ResourceLocation COMPONENTS=ResourceLocation.fromNamespaceAndPath(
            "immersiveengineering","block/multiblocks/multiblock_components");

    // IE 12.4.2 refinery UVs, normalized so higher-resolution resource packs work too.
    static IndustrialGeometry.Region fluidRegion(boolean input,int x,int y,int width,int height) {
        int u=48+x, v=(input?16:32)+y;
        return new IndustrialGeometry.Region(u/128f,v/128f,(u+width)/128f,(v+height)/128f);
    }
    private static final IndustrialGeometry.Region INPUT=fluidRegion(true,0,0,16,16);
    private static final IndustrialGeometry.Region OUTPUT=fluidRegion(false,0,0,16,16);
    private static final ResourceLocation SIDE=texture("formed_part");
    private static final ResourceLocation REDSTONE=texture("formed/redstone");
    private static final ResourceLocation MOUNT=texture("formed/mount");
    private static final ResourceLocation POWER=texture("formed/power");

    private PortGeometry() {}

    static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, IndustrialPort port) {
        draw(pose,buffers,light,overlay,port,port!=null && port.isFluidInput());
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, IndustrialPort port, boolean input) {
        ResourceLocation marking=port==null?SIDE:switch(port.type()) {
            case REDSTONE -> REDSTONE;
            case SIDE_MOUNT -> MOUNT;
            case ENERGY -> POWER;
            case FLUID -> COMPONENTS;
            default -> SIDE;
        };
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var side = atlas.apply(SIDE);
        var front = atlas.apply(marking);
        var buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for (Direction face : Direction.values()) {
            boolean exposed=port!=null && face==port.face();
            var sprite=exposed?front:side;
            var uv=exposed && port.type()==IndustrialPort.Type.FLUID ? (input?INPUT:OUTPUT) : null;
            float u0=uv==null?sprite.getU0():sprite.getU(uv.au());
            float u1=uv==null?sprite.getU1():sprite.getU(uv.bu());
            float v0=uv==null?sprite.getV0():sprite.getV(uv.cv());
            float v1=uv==null?sprite.getV1():sprite.getV(uv.av());
            pose.pushPose();
            pose.translate(.5,.5,.5);
            if (face.getAxis().isHorizontal()) pose.mulPose(Axis.YP.rotationDegrees(-face.toYRot()));
            else pose.mulPose(Axis.XP.rotationDegrees(face == Direction.UP ? -90 : 90));
            var mat = pose.last();
            vertex(buffer,mat,-.5f,-.5f,u0,v1,light,overlay);
            vertex(buffer,mat, .5f,-.5f,u1,v1,light,overlay);
            vertex(buffer,mat, .5f, .5f,u1,v0,light,overlay);
            vertex(buffer,mat,-.5f, .5f,u0,v0,light,overlay);
            pose.popPose();
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, float x,float y,float u,float v,int light,int overlay) {
        buffer.addVertex(pose,x,y,.5f).setColor(0xffffffff).setUv(u,v).setOverlay(overlay).setLight(light).setNormal(pose,0,0,1);
    }
}
