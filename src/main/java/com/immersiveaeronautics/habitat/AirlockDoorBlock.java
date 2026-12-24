package com.immersiveaeronautics.habitat;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The airtight tag represents the entire airlock cycle. Only the physical passage changes. */
public final class AirlockDoorBlock extends DoorBlock {
    private static final MapCodec<AirlockDoorBlock> CODEC = simpleCodec(AirlockDoorBlock::new);
    private static final VoxelShape FRAME_Z = Shapes.or(box(0, 0, 4, 2, 16, 12), box(14, 0, 4, 16, 16, 12));
    private static final VoxelShape FRAME_X = Shapes.or(box(4, 0, 0, 12, 16, 2), box(4, 0, 14, 12, 16, 16));
    private static final VoxelShape CLOSED_Z = Shapes.or(FRAME_Z, box(2, 0, 6, 14, 16, 10));
    private static final VoxelShape CLOSED_X = Shapes.or(FRAME_X, box(6, 0, 2, 10, 16, 14));

    public AirlockDoorBlock(Properties properties) {
        super(BlockSetType.IRON, properties);
    }

    @Override public MapCodec<AirlockDoorBlock> codec() { return CODEC; }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean open = state.getValue(OPEN);
        if (state.getValue(FACING).getAxis() == Direction.Axis.Z) return open ? FRAME_Z : CLOSED_Z;
        return open ? FRAME_X : CLOSED_X;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!state.getValue(POWERED)) setOpen(player, level, state, pos, !isOpen(state));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
