package com.immersiveaeronautics.multiblock;

import blusunrize.immersiveengineering.api.multiblocks.ClientMultiblocks;
import com.immersiveaeronautics.client.HullGeometry;
import com.immersiveaeronautics.client.IndustrialGeometry;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.LinkedHashMap;
import java.util.Map;

/** Material list plus a real formed render for IE/IP's manual and projector. */
@OnlyIn(Dist.CLIENT)
final class IndustrialManualData implements ClientMultiblocks.MultiblockManualData {
    private final IndustrialMultiblock multiblock;

    IndustrialManualData(IndustrialMultiblock multiblock) { this.multiblock = multiblock; }

    @Override
    public NonNullList<ItemStack> getTotalMaterials() {
        NonNullList<ItemStack> result = NonNullList.create();
        if (Minecraft.getInstance().level == null) return result;
        Map<Item, Integer> totals = new LinkedHashMap<>();
        for (var info : multiblock.getStructure(Minecraft.getInstance().level)) {
            Item item = info.state().getBlock().asItem();
            if (item != Items.AIR) totals.merge(item, 1, Integer::sum);
        }
        totals.forEach((item, count) -> result.add(new ItemStack(item, count)));
        return result;
    }

    @Override
    public boolean canRenderFormedStructure() { return true; }

    @Override
    public void renderFormedStructure(PoseStack pose, MultiBufferSource buffers) {
        if (Minecraft.getInstance().level == null) return;
        if (multiblock instanceof SpacecraftMultiblock vehicle) {
            HullGeometry.draw(vehicle,pose,buffers,0xF000F0,OverlayTexture.NO_OVERLAY);
            return;
        }
        IndustrialGeometry.draw(multiblock, pose, buffers, 0xF000F0, OverlayTexture.NO_OVERLAY);
    }
}
