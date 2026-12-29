package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import com.immersiveaeronautics.excavator.CoreReadings;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SampleDrillBlockEntity.class, remap = false)
abstract class SampleDrillMixin {
    @Inject(method = "createCoreSample", at = @At("RETURN"))
    private void ia$measure(MineralWorldInfo info, CallbackInfoReturnable<ItemStack> result) {
        if (((SampleDrillBlockEntity)(Object)this).getLevel() instanceof net.minecraft.server.level.ServerLevel level)
            CoreReadings.update(result.getReturnValue(), info, level);
    }
}
