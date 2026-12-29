package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.immersiveaeronautics.genetics.Genome;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SugarCaneBlock.class)
abstract class CaneGrowthMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean ia$growth(ServerLevel level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        int age = state.getValue(SugarCaneBlock.AGE);
        if (age > 0 && age < 15 && FieldCrops.extraStep(level, pos, Genome.Trait.G))
            state = state.setValue(SugarCaneBlock.AGE, age + 1);
        return original.call(level, pos, state, flags);
    }
}
