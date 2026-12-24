package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/** The cabin seat exists only as formed-vehicle geometry; it is never a block or an item. */
@OnlyIn(Dist.CLIENT)
public final class SeatGeometry {
    private static final ResourceLocation CUSHION =
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "block/seat");
    private static final ResourceLocation FRAME =
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "block/sheetmetal_aerospace_alloy");

    private SeatGeometry() {}

    /** Draws the seat at the current pose origin, facing the given horizontal direction. */
    public static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, Direction facing) {
        if (facing == null || facing.getAxis().isVertical()) facing = Direction.NORTH;
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case EAST -> -90;
            case SOUTH -> 180;
            case WEST -> 90;
            default -> 0;
        }));
        pose.translate(-0.5, 0, -0.5);
        box(pose, buffers, light, overlay, 0, 0, 1, 16, 1, 15, sprite(FRAME));
        box(pose, buffers, light, overlay, 1, 1, 2, 15, 5, 14, sprite(CUSHION));
        box(pose, buffers, light, overlay, 1, 5, 12, 15, 15, 14, sprite(CUSHION));
        pose.popPose();
    }

    private static TextureAtlasSprite sprite(ResourceLocation location) {
        return Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(location);
    }

    private static void box(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                            float x0, float y0, float z0, float x1, float y1, float z1, TextureAtlasSprite sprite) {
        VertexConsumer consumer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        PoseStack.Pose last = pose.last();
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        float ax = x0 / 16, ay = y0 / 16, az = z0 / 16, bx = x1 / 16, by = y1 / 16, bz = z1 / 16;
        quad(consumer, last, light, overlay, 0, 1, 0, ax, by, az, bx, by, az, bx, by, bz, ax, by, bz, u0, v0, u1, v1);
        quad(consumer, last, light, overlay, 0, -1, 0, ax, ay, bz, bx, ay, bz, bx, ay, az, ax, ay, az, u0, v0, u1, v1);
        quad(consumer, last, light, overlay, 0, 0, -1, bx, ay, az, ax, ay, az, ax, by, az, bx, by, az, u0, v0, u1, v1);
        quad(consumer, last, light, overlay, 0, 0, 1, ax, ay, bz, bx, ay, bz, bx, by, bz, ax, by, bz, u0, v0, u1, v1);
        quad(consumer, last, light, overlay, -1, 0, 0, ax, ay, az, ax, ay, bz, ax, by, bz, ax, by, az, u0, v0, u1, v1);
        quad(consumer, last, light, overlay, 1, 0, 0, bx, ay, bz, bx, ay, az, bx, by, az, bx, by, bz, u0, v0, u1, v1);
    }

    private static void quad(VertexConsumer consumer, PoseStack.Pose last, int light, int overlay,
                             float nx, float ny, float nz,
                             float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz,
                             float u0, float v0, float u1, float v1) {
        consumer.addVertex(last, ax, ay, az).setColor(255, 255, 255, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(last, nx, ny, nz);
        consumer.addVertex(last, bx, by, bz).setColor(255, 255, 255, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(last, nx, ny, nz);
        consumer.addVertex(last, cx, cy, cz).setColor(255, 255, 255, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(last, nx, ny, nz);
        consumer.addVertex(last, dx, dy, dz).setColor(255, 255, 255, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(last, nx, ny, nz);
    }
}
