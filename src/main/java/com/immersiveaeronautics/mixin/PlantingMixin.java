package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
abstract class PlantingMixin {
    @Inject(method = "setPlacedBy", at = @At("TAIL"))
    private void ia$plant(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack, CallbackInfo ci) {
        if (level instanceof ServerLevel server && FieldCrops.supported(state))
            FieldCrops.planted(server, pos, state, stack);
    }
}
