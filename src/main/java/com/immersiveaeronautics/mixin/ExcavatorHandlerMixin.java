package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import com.immersiveaeronautics.excavator.VeinRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ExcavatorHandler.class, remap = false)
abstract class ExcavatorHandlerMixin {
    // Keep IE's random initial_depletion roll, but multiply it by this vein's limit.
    @ModifyExpressionValue(method = "generatePotentialVein", at = @At(value = "FIELD",
            target = "Lblusunrize/immersiveengineering/api/excavator/ExcavatorHandler;mineralVeinYield:I"))
    private static int ia$initialCapacity(int original, @Local MineralVein vein) {
        return VeinRules.enabled() ? VeinRules.size(vein).capacity() : original;
    }
}
