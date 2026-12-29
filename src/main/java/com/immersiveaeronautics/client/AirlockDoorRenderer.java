package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.habitat.AirlockDoorEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.AABB;

/** Local +Z faces the installer. Both halves slide towards +X behind the right jamb. */
public final class AirlockDoorRenderer implements BlockEntityRenderer<AirlockDoorEntity> {
    private static final RenderType UPPER = surface("airlock_door_upper");
    private static final RenderType LOWER = surface("airlock_door_lower");
    private static final RenderType STEEL = surface("airlock_frame");

    private static RenderType surface(String name) {
        return RenderType.entityCutout(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,
                "textures/block/" + name + ".png"));
    }

    private final BlockEntityRenderDispatcher dispatcher;

    public AirlockDoorRenderer(BlockEntityRendererProvider.Context context) {
        dispatcher = context.getBlockEntityRenderDispatcher();
    }

    @Override public AABB getRenderBoundingBox(AirlockDoorEntity door) {
        return new AABB(door.getBlockPos()).expandTowards(0, 1, 0);
    }

    @Override public void render(AirlockDoorEntity door, float partial, PoseStack stack,
                                 MultiBufferSource buffers, int light, int overlay) {
        float phase = door.phase(partial);
        float left = 2 + AirlockDoorEntity.travel(phase);
        if (left >= 14) return;
        var front = door.getBlockState().getValue(DoorBlock.FACING).getOpposite();
        var level = door.getLevel();
        if (level == null) return;
        // The sill is recessed and can be much darker than the occupied side of the hatch.
        var side = dispatcher.camera.getPosition().subtract(door.getBlockPos().getCenter());
        boolean inFront = side.x * front.getStepX() + side.z * front.getStepZ() > 0;
        var room = door.getBlockPos().above().relative(inFront ? front : front.getOpposite());
        if (level.hasChunkAt(room)) {
            int nearby = LevelRenderer.getLightColor(level, room);
            light = LightTexture.pack(Math.max(LightTexture.block(light), LightTexture.block(nearby)),
                    Math.max(LightTexture.sky(light), LightTexture.sky(nearby)));
        }
        stack.pushPose();
        stack.translate(.5, 0, .5);
        stack.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        stack.scale(1/16f, 1/16f, 1/16f);
        stack.translate(-8, 0, -8);
        var pose = stack.last();
        // Clip the UVs by exactly the distance travelled. The window never scales or crosses the jamb.
        panel(buffers.getBuffer(LOWER), pose, left, 0, light, overlay);
        panel(buffers.getBuffer(UPPER), pose, left, 16, light, overlay);
        var metal = buffers.getBuffer(STEEL);
        for (int y = 0; y <= 16; y += 16) {
            vertex(metal,pose,left,y,6,  4,16, -1,0,light,overlay);
            vertex(metal,pose,left,y,10, 8,16, -1,0,light,overlay);
            vertex(metal,pose,left,y+16,10, 8,0, -1,0,light,overlay);
            vertex(metal,pose,left,y+16,6,  4,0, -1,0,light,overlay);
        }
        // Riveted pulls span the joint between the two texture tiles. Clip them into the same pocket.
        float x = left+1;
        if (x < 14) {
            float end = Math.min(14, x+1);
            for (int y = 12; y <= 18; y += 6) {
                fitting(metal, pose, x, end, y, y+1, 10, 11.5f, false, light, overlay);
                fitting(metal, pose, x, end, y, y+1, 4.5f, 6, false, light, overlay);
            }
            fitting(metal, pose, x, end, 13, 18, 10.75f, 11.5f, true, light, overlay);
            fitting(metal, pose, x, end, 13, 18, 4.5f, 5.25f, true, light, overlay);
        }
        // The two locking dogs retract into the strike before the leaf starts moving.
        float lock = 1.5f * Math.max(0, 1 - phase / 2);
        if (lock > 0) {
            for (int y = 7; y <= 23; y += 16) {
                fitting(metal, pose, 2, 2+lock, y, y+2, 10.02f, 11.5f, false, light, overlay);
                fitting(metal, pose, 2, 2+lock, y, y+2, 4.5f, 5.98f, false, light, overlay);
            }
        }
        stack.popPose();
    }

    private static void fitting(VertexConsumer out, PoseStack.Pose pose, float x0, float x1,
                                int y0, int y1, float z0, float z1, boolean brass, int light, int overlay) {
        int u = brass ? 10 : 4;
        face(out,pose,x0,x1,y0,y1,z1,u,u+2,6,8,1,light,overlay);
        face(out,pose,x1,x0,y0,y1,z0,u,u+2,6,8,-1,light,overlay);
        for (int sign = -1; sign <= 1; sign += 2) {
            float x = sign < 0 ? x0 : x1;
            float a = sign < 0 ? z0 : z1, b = sign < 0 ? z1 : z0;
            vertex(out,pose,x,y0,a,7,8,sign,0,light,overlay);
            vertex(out,pose,x,y0,b,9,8,sign,0,light,overlay);
            vertex(out,pose,x,y1,b,9,6,sign,0,light,overlay);
            vertex(out,pose,x,y1,a,7,6,sign,0,light,overlay);
            int y = sign < 0 ? y0 : y1;
            int v = sign < 0 ? 14 : 0;
            cap(out,pose,x0,y,a,4,v,sign,light,overlay);
            cap(out,pose,x1,y,a,6,v,sign,light,overlay);
            cap(out,pose,x1,y,b,6,v+1,sign,light,overlay);
            cap(out,pose,x0,y,b,4,v+1,sign,light,overlay);
        }
    }

    private static void cap(VertexConsumer out, PoseStack.Pose pose, float x, int y, float z,
                            int u, int v, int ny, int light, int overlay) {
        out.addVertex(pose,x,y,z).setColor(0xffffffff).setUv(u/16f,v/16f)
                .setOverlay(overlay).setLight(light).setNormal(pose,0,ny,0);
    }

    private static void panel(VertexConsumer out, PoseStack.Pose pose, float left, int y, int light, int overlay) {
        face(out,pose,left,14,y,y+16,10,2,16-left,0,16,1,light,overlay);
        face(out,pose,14,left,y,y+16,6,16-left,2,0,16,-1,light,overlay);
    }

    private static void face(VertexConsumer out, PoseStack.Pose pose, float x0, float x1, int y0, int y1,
                             float z, float u0, float u1, int v0, int v1, int normal, int light, int overlay) {
        vertex(out,pose,x0,y0,z,u0,v1,0,normal,light,overlay);
        vertex(out,pose,x1,y0,z,u1,v1,0,normal,light,overlay);
        vertex(out,pose,x1,y1,z,u1,v0,0,normal,light,overlay);
        vertex(out,pose,x0,y1,z,u0,v0,0,normal,light,overlay);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, float x, float y, float z, float u,
                               float v, int nx, int nz, int light, int overlay) {
        out.addVertex(pose,x,y,z).setColor(0xffffffff).setUv(u/16,v/16)
                .setOverlay(overlay).setLight(light).setNormal(pose,nx,0,nz);
    }
}
