package com.immersiveaeronautics.genetics;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.Shapes;

import java.util.Map;

public final class AnalyzerBlock extends HorizontalDirectionalBlock {
    private static final MapCodec<AnalyzerBlock> CODEC = simpleCodec(AnalyzerBlock::new);
    private final Map<BlockState, VoxelShape> shapes;

    public AnalyzerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        shapes = getShapeForEachState(AnalyzerBlock::outline);
    }

    private static VoxelShape outline(BlockState state) {
        var front = state.getValue(FACING);
        var shape = box(0, 0, 0, 16, 6, 16);
        // Cabinet, electron tube, slide, rack, optical head and lens in north-facing model units.
        for (int[] part : new int[][]{{1, 6, 3, 8, 14, 12}, {3, 6, 12, 6, 11, 15},
                {8, 6, 2, 15, 7, 10}, {9, 6, 10, 14, 13, 14}, {9, 10, 4, 14, 13, 10},
                {10, 9, 5, 13, 10, 7}, {9, 13, 4, 14, 16, 8}}) {
            int x = part[0], z = part[2], x2 = part[3], z2 = part[5];
            for (var facing = Direction.NORTH; facing != front; facing = facing.getClockWise()) {
                int left = 16 - z2, right = 16 - z;
                z = x;
                z2 = x2;
                x = left;
                x2 = right;
            }
            shape = Shapes.or(shape, box(x, part[1], z, x2, part[4], z2));
        }
        return shape;
    }

    @Override protected MapCodec<AnalyzerBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                        Player player, BlockHitResult hit) {
        if (!level.isClientSide)
            player.openMenu(new SimpleMenuProvider((id, inventory, user) -> new AnalyzerMenu(id, inventory, pos),
                    Component.translatable(getDescriptionId())), buf -> buf.writeBlockPos(pos));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
