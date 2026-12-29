package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.flight.LunarSun;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class LunarSkyMixin {
    @Shadow private int skyDarken;

    // The Moon shares world weather data with Earth. Ignore its rain and thunder locally.
    @Inject(method = "getRainLevel", at = @At("HEAD"), cancellable = true)
    private void ia$dryMoon(float delta, CallbackInfoReturnable<Float> result) {
        if (((Level)(Object)this).dimension() == LunarRoutes.MOON) result.setReturnValue(0f);
    }

    @Inject(method = "updateSkyBrightness", at = @At("TAIL"))
    private void ia$lunarLight(CallbackInfo callback) {
        Level level = (Level)(Object)this;
        if (level.dimension() == LunarRoutes.MOON)
            skyDarken = LunarSun.skyDarken(level.getGameTime(), skyDarken);
    }
}
