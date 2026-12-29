package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.FluidPipeBlockEntity;
import com.immersiveaeronautics.habitat.HullPassage;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {FluidPipeBlockEntity.class, ConveyorBeltBlockEntity.class}, remap = false)
abstract class HullCoverMixin {
    // A right click swaps the cover without changing the block state.
    @Inject(method = "interact", at = @At("RETURN"))
    private void ia$coverInteraction(CallbackInfoReturnable<ItemInteractionResult> result) {
        if (result.getReturnValue().consumesAction()) HullPassage.changed((BlockEntity)(Object)this);
    }
}
