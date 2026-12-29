package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.metal.conveyors.ConveyorBase;
import com.immersiveaeronautics.habitat.HullPassage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ConveyorBase.class, remap = false)
abstract class HullBeltPlacementMixin {
    @Inject(method = "setCover", at = @At("RETURN"))
    private void ia$placedCover(CallbackInfo ci) {
        HullPassage.changed(((ConveyorBase)(Object)this).getBlockEntity());
    }
}
