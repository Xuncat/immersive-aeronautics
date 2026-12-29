package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.FeedthroughBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.FluidPipeBlockEntity;
import com.immersiveaeronautics.habitat.HullPassage;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = {FluidPipeBlockEntity.class, ConveyorBeltBlockEntity.class, FeedthroughBlockEntity.class}, remap = false)
abstract class HullDataMixin {
    @Inject(method = "readCustomNBT", at = @At("RETURN"))
    private void ia$reloadHousing(CallbackInfo ci) {
        HullPassage.changed((BlockEntity)(Object)this);
    }
}
