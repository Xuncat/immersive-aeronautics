package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.immersiveaeronautics.genetics.Genome;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SaplingBlock.class)
abstract class OakGrowthMixin {
    @WrapOperation(method = "advanceTree", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/grower/TreeGrower;growTree(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;)Z"))
    private boolean ia$grow(TreeGrower grower, ServerLevel level, ChunkGenerator generator, BlockPos pos,
                            BlockState state, RandomSource random, Operation<Boolean> original) {
        if (!state.is(Blocks.OAK_SAPLING)) return original.call(grower, level, generator, pos, state, random);
        return FieldCrops.growOak(level, pos, () -> original.call(grower, level, generator, pos, state, random));
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void ia$slow(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (state.is(Blocks.OAK_SAPLING) && FieldCrops.penalty(level, pos, Genome.Trait.G)) ci.cancel();
    }

    @Inject(method = "performBonemeal", at = @At("HEAD"), cancellable = true)
    private void ia$poorFeed(ServerLevel level, RandomSource random, BlockPos pos, BlockState state, CallbackInfo ci) {
        if (state.is(Blocks.OAK_SAPLING) && FieldCrops.penalty(level, pos, Genome.Trait.F)) ci.cancel();
    }

    @Inject(method = "randomTick", at = @At("RETURN"))
    private void ia$natural(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        ia$advance(level, pos, state, random, Genome.Trait.G);
    }

    @Inject(method = "performBonemeal", at = @At("RETURN"))
    private void ia$fed(ServerLevel level, RandomSource random, BlockPos pos, BlockState state, CallbackInfo ci) {
        ia$advance(level, pos, state, random, Genome.Trait.F);
    }

    @Unique private static void ia$advance(ServerLevel level, BlockPos pos, BlockState state, RandomSource random, Genome.Trait trait) {
        if (!state.is(Blocks.OAK_SAPLING) || state.getValue(SaplingBlock.STAGE) != 0) return;
        var next = level.getBlockState(pos);
        if (next.is(Blocks.OAK_SAPLING) && next.getValue(SaplingBlock.STAGE) == 1 && FieldCrops.extraStep(level, pos, trait))
            ((SaplingBlock)Blocks.OAK_SAPLING).advanceTree(level, pos, next, random);
    }
}
