package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.flight.LunarSun;
import com.immersiveconvergence.api.multiblock.blocks.env.IMultiblockContext;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import mctmods.immersivetechnology.common.multiblocks.metal.logic.SolarCollectorLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = SolarCollectorLogic.class, remap = false)
abstract class LunarCollectorMixin {
    // Scale only newly generated FE, after IT checks shading and before its normal storage/output logic.
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lmctmods/immersivetechnology/common/multiblocks/metal/logic/SolarCollectorLogic;energyPerTick(I)I"))
    private int ia$lunarYield(int generated, IMultiblockContext<SolarCollectorLogic.State> context) {
        return context.getLevel().getRawLevel().dimension() == LunarRoutes.MOON
                ? LunarSun.collectorOutput(generated) : generated;
    }
}
