package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GrowingPlantHeadBlock.class)
abstract class VineGrowthMixin {
    @ModifyExpressionValue(method = "randomTick", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/block/GrowingPlantHeadBlock;growPerTickProbability:D"))
    private double ia$vineChance(double base, BlockState state, ServerLevel level, BlockPos pos) {
        return state.is(Blocks.CAVE_VINES) ? FieldCrops.vineGrowth(level, pos, base) : base;
    }
}
