package com.immersiveaeronautics.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.neoforged.neoforge.fluids.FluidStack;

/** Vanilla bucket pickup must never remove a source that requires a different material. */
public final class WorldLiquid extends LiquidBlock {
    public WorldLiquid(FlowingFluid fluid) {
        super(fluid, Properties.ofFullCopy(Blocks.WATER).noLootTable());
    }

    @Override
    public ItemStack pickupBlock(Player player, LevelAccessor level, BlockPos pos, BlockState state) {
        var source = state.getFluidState();
        if (!source.isSource()) return ItemStack.EMPTY;
        var stack = new FluidStack(source.getType(), BucketRules.CAPACITY);
        var result = stack.getFluidType().getBucket(stack);
        if (result.isEmpty() || !level.setBlock(pos, Blocks.AIR.defaultBlockState(), 11)) return ItemStack.EMPTY;
        return result;
    }
}
