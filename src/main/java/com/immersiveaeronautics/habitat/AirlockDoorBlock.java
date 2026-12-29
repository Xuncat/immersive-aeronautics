package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.registry.IASounds;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The airtight tag represents the entire airlock cycle. Only the physical passage changes. */
public final class AirlockDoorBlock extends DoorBlock implements EntityBlock {
    private static final MapCodec<AirlockDoorBlock> CODEC = simpleCodec(AirlockDoorBlock::new);
    // Reuse collision shapes across doors and both halves. The frame stays clear of a standing player in both directions.
    private static final VoxelShape[][] PASSAGE = new VoxelShape[4][AirlockDoorEntity.DURATION+1];
    static {
        for (var facing : Direction.Plane.HORIZONTAL) {
            boolean alongX = facing.getAxis() == Direction.Axis.Z;
            var frame = alongX ? Shapes.or(box(0, 0, 4, 2, 16, 12), box(14, 0, 4, 16, 16, 12))
                    : Shapes.or(box(4, 0, 0, 12, 16, 2), box(4, 0, 14, 12, 16, 16));
            boolean positive = facing.getClockWise().getAxisDirection() == Direction.AxisDirection.POSITIVE;
            for (int i = 0; i <= AirlockDoorEntity.DURATION; ++i) {
                double offset = AirlockDoorEntity.travel(i);
                double min = positive ? 2 + offset : 2;
                double max = positive ? 14 : 14 - offset;
                PASSAGE[facing.get2DDataValue()][i] = min >= max ? frame : Shapes.or(frame,
                        alongX ? box(min, 0, 6, max, 16, 10) : box(6, 0, min, 10, 16, max));
            }
        }
    }

    private static final BlockSetType IRON = BlockSetType.IRON;
    private static final BlockSetType AIRLOCK = new BlockSetType("immersive_aeronautics:airlock",
            false, false, false, IRON.pressurePlateSensitivity(), IRON.soundType(),
            IASounds.AIRLOCK.event, IASounds.AIRLOCK.event, IRON.trapdoorClose(), IRON.trapdoorOpen(),
            IRON.pressurePlateClickOff(), IRON.pressurePlateClickOn(), IRON.buttonClickOff(), IRON.buttonClickOn());

    public AirlockDoorBlock(Properties properties) {
        super(AIRLOCK, properties);
    }

    @Override public MapCodec<AirlockDoorBlock> codec() { return CODEC; }

    @Override public AirlockDoorEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? new AirlockDoorEntity(pos, state) : null;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var base = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
        int step = level.getBlockEntity(base) instanceof AirlockDoorEntity door ? door.step()
                : state.getValue(OPEN) ? AirlockDoorEntity.DURATION : 0;
        return PASSAGE[state.getValue(FACING).get2DDataValue()][step];
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!state.getValue(POWERED)) setOpen(player, level, state, pos, !isOpen(state));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
