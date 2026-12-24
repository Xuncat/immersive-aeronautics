package com.immersiveaeronautics.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;

import static com.immersiveaeronautics.client.IndustrialGeometry.Surface.*;

/** A schematic thermometer, not a numerical fluid temperature readout. */
final class ExchangerGeometry {
    private ExchangerGeometry() {}
    private static final IndustrialGeometry COLUMN=new IndustrialGeometry();
    static {
        COLUMN.box(STOCK_BLUE,55,22,48,56,29,48.04);
    }

    static void draw(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float fraction) {
        pose.pushPose();
        pose.translate(0,22/16.,0);
        pose.scale(1,.22f+.78f*fraction,1);
        pose.translate(0,-22/16.,0);
        COLUMN.renderMesh(pose,buffers,light,overlay,false);
        pose.popPose();
    }
}
