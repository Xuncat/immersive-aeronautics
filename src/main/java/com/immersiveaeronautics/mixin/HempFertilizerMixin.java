package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.plant.HempBlock;
import com.immersiveaeronautics.genetics.FieldCrops;
import com.immersiveaeronautics.genetics.Genome;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = HempBlock.class, remap = false)
abstract class HempFertilizerMixin {
    @ModifyExpressionValue(method = "growCrops", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/blocks/plant/HempBlock;getBonemealAgeIncrease(Lnet/minecraft/world/level/Level;)I"))
    private int ia$fertilizer(int base, Level level, BlockPos pos, BlockState state) {
        if (!(level instanceof ServerLevel server)) return base;
        if (FieldCrops.penalty(server, pos, Genome.Trait.F)) return Math.max(1, base - 1);
        return FieldCrops.extraStep(server, pos, Genome.Trait.F) ? base + 1 : base;
    }
}
