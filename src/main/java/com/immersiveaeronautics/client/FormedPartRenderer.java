package com.immersiveaeronautics.client;

import com.immersiveaeronautics.multiblock.FormedPartBlockEntity;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.multiblock.IndustrialPort;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;

/** The original state belongs to the dismantling snapshot, never to the formed facade. */
public final class FormedPartRenderer implements BlockEntityRenderer<FormedPartBlockEntity> {
    public FormedPartRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(FormedPartBlockEntity part, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        if (part.originalState().isAir()) return;
        if (IAMultiblocks.formedTemplate(part.master()) != null) {
            if (!part.transitItem().isEmpty()) renderTransfer(part,partialTick,pose,buffers,overlay);
            return;
        }
        // A part can arrive before its controller on a chunk edge. Show a neutral casing until then.
        var port=part.port();
        if(port!=null && part.getLevel()!=null)
            light=LevelRenderer.getLightColor(part.getLevel(),part.getBlockPos().relative(port.face()));
        if(port!=null && port.type()==IndustrialPort.Type.FLUID && !port.isFluidInput())
            port=null;
        PortGeometry.draw(pose,buffers,light,overlay,port);
    }

    private void renderTransfer(FormedPartBlockEntity part, float partialTick, PoseStack pose,
                                MultiBufferSource buffers, int overlay) {
        var port = part.port();
        if (port==null || port.type()!=IndustrialPort.Type.ITEM || part.getLevel()==null) return;
        var face = port.face();
        int light = LevelRenderer.getLightColor(part.getLevel(),part.getBlockPos().relative(face));
        float progress = part.transitProgress(partialTick);
        float offset = .45f-.58f*(port.role().equals("input") ? progress : 1-progress);
        var client = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(.5+offset*face.getStepX(),.28,.5+offset*face.getStepZ());
        pose.mulPose(client.gameRenderer.getMainCamera().rotation());
        pose.scale(.38f,.38f,.38f);
        client.getItemRenderer().renderStatic(part.transitItem(),ItemDisplayContext.FIXED,light,overlay,
                pose,buffers,part.getLevel(),0);
        pose.popPose();
    }
}
