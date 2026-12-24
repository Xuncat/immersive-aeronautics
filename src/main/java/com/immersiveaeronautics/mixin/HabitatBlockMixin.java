package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.habitat.HabitatAir;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class HabitatBlockMixin {
    @Inject(method = "onBlockStateChange", at = @At("TAIL"))
    private void ia$updateChambers(BlockPos pos, BlockState old, BlockState now, CallbackInfo ci) {
        HabitatAir.changed((ServerLevel)(Object)this, pos, old, now);
    }
}
