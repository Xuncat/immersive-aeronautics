package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.DieselGeneratorLogic;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DieselGeneratorLogic.class, remap = false)
abstract class LunarDieselMixin {
    // Use IE's stop path before both the fuel countdown and FE distribution.
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/multiblocks/blocks/component/RedstoneControl$RSState;isEnabled(Lblusunrize/immersiveengineering/api/multiblocks/blocks/env/IMultiblockContext;)Z"))
    private boolean ia$hasAir(boolean enabled, IMultiblockContext<DieselGeneratorLogic.State> context) {
        if (!enabled) return false;
        var machine = context.getLevel();
        if (!(machine.getRawLevel() instanceof ServerLevel level))
            return true;
        return HabitatAir.allowsCombustion(level, machine.toAbsolute(DieselGeneratorLogic.REDSTONE_POS));
    }
}
