package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.flight.LunarSun;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelTimeAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelTimeAccess.class)
interface LunarClockMixin {
    // Shared by sky rendering, daylight sensors, shadow rays and solar tracking.
    @Inject(method = "getTimeOfDay", at = @At("HEAD"), cancellable = true)
    private void ia$lunarAngle(float partialTick, CallbackInfoReturnable<Float> result) {
        if (this instanceof Level level && level.dimension() == LunarRoutes.MOON)
            result.setReturnValue(LunarSun.angle(level.getGameTime()));
    }
}
