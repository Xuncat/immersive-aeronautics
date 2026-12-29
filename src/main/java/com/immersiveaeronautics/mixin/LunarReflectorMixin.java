package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveconvergence.api.multiblock.blocks.env.IMultiblockContext;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mctmods.immersivetechnology.common.multiblocks.metal.logic.SolarReflectorLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SolarReflectorLogic.class, remap = false)
abstract class LunarReflectorMixin {
    // Only the reflector's running flag depends on daylight. Keep the tower link overnight:
    // the receiver already stops heat input at night and continues to dissipate stored heat.
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lmctmods/immersivetechnology/common/multiblocks/metal/logic/SolarReflectorLogic$State;getSolarCollectorStrength()D"))
    private double ia$lunarReflection(double strength, IMultiblockContext<SolarReflectorLogic.State> context) {
        var level = context.getLevel().getRawLevel();
        return level.dimension() == LunarRoutes.MOON && !level.isDay() ? 0 : strength;
    }
}
