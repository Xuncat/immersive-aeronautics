package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.flight.LunarRoutes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WaterFluid.class)
abstract class LunarWaterMixin {
    // IE pumps query the fluid directly. The source-creation event alone misses that path.
    @Inject(method="canConvertToSource(Lnet/minecraft/world/level/Level;)Z", at=@At("HEAD"), cancellable=true)
    private void ia$lunarWater(Level level, CallbackInfoReturnable<Boolean> result) {
        if (level.dimension() == LunarRoutes.MOON && IAConfig.FINITE_WATER.get()) result.setReturnValue(false);
    }
}
