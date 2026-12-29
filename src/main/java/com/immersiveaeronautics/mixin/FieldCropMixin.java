package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockBehaviour.class)
abstract class FieldCropMixin {
    @Inject(method = "onPlace", at = @At("TAIL"))
    private void ia$added(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved, CallbackInfo ci) {
        if (level instanceof ServerLevel server && !old.is(state.getBlock()) && FieldCrops.supported(state))
            FieldCrops.placed(server, pos, state);
    }

    @Inject(method = "onRemove", at = @At("HEAD"))
    private void ia$removed(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved, CallbackInfo ci) {
        if (level instanceof ServerLevel server && !next.is(state.getBlock()) && FieldCrops.supported(state)
                && !(FieldCrops.vine(state) && FieldCrops.vine(next)))
            FieldCrops.removed(server, pos);
    }
}
