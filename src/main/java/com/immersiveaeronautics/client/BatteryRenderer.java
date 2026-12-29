package com.immersiveaeronautics.client;

import com.immersiveaeronautics.battery.BatteryEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.CAP_IN;
import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.CAP_OUT;
import static com.immersiveaeronautics.client.IndustrialGeometry.v;

/** Shallow, interchangeable fittings. The casing and straps are baked chunk geometry. */
final class BatteryRenderer implements BlockEntityRenderer<BatteryEntity> {
    private final IndustrialGeometry inlet = power(CAP_IN), outlet = power(CAP_OUT);
    private static final Direction[] SIDES = Direction.values();

    BatteryRenderer(BlockEntityRendererProvider.Context context) {}

    // On the 16px IE capacitor face only the copper contact and two polarity marks
    // belong to the connector. All surrounding metal comes from the cell itself.
    private static IndustrialGeometry power(IndustrialGeometry.Surface sprite) {
        var mesh = new IndustrialGeometry();
        strip(mesh, sprite, 5, 6);
        strip(mesh, sprite, 7, 9);
        strip(mesh, sprite, 10, 11);
        return mesh;
    }

    private static void strip(IndustrialGeometry mesh, IndustrialGeometry.Surface sprite, int top, int bottom) {
        mesh.quad(sprite, v(7,16-bottom,0), v(9,16-bottom,0), v(9,16-top,0), v(7,16-top,0),
                new IndustrialGeometry.Region(7/16f,top/16f,9/16f,bottom/16f));
    }

    @Override public AABB getRenderBoundingBox(BatteryEntity cell) {
        return new AABB(cell.getBlockPos()).inflate(.08);
    }

    @Override public void render(BatteryEntity cell, float partial, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        // Single trays are recessed by one pixel. A joined bank has a flush outer skin.
        boolean single = cell.getBlockState() == cell.getBlockState().getBlock().defaultBlockState();
        for (var side : SIDES) {
            int mode = cell.mode(side);
            if (mode == 0) continue;
            int faceLight = LevelRenderer.getLightColor(cell.getLevel(), cell.getBlockPos().relative(side));
            pose.pushPose();
            pose.translate(.5,.5,.5);
            if (side.getAxis().isVertical()) pose.mulPose(Axis.XP.rotationDegrees(-90 * side.getStepY()));
            else pose.mulPose(Axis.YP.rotationDegrees(-side.toYRot()));
            if (mode <= 2) {
                pose.translate(-.5,-.5,(single ? 7.04 : 8.04)/16);
                (mode == 1 ? inlet : outlet).renderMesh(pose,buffers,faceLight,overlay,false);
            } else {
                pose.translate(0,0,(single ? 8 : 8.5)/16.);
                // Keep the mating axis centered. The flush casing exposes only half the collar depth.
                if (!single) pose.scale(1,1,.5f);
                WorkshopFittings.fluidSocket(mode == 3,pose,buffers,faceLight,overlay);
            }
            pose.popPose();
        }
    }
}
