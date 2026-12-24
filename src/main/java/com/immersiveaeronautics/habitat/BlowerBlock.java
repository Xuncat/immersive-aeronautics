package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.fluid.BucketInteraction;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;

public final class BlowerBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty EXTRACTING = BooleanProperty.create("extracting");
    // Seen from the cabin: 0/1 are the lower row, 2/3 the upper row. Only part 0 drives the fan.
    public static final IntegerProperty PART = IntegerProperty.create("part", 0, 3);
    private final Map<BlockState, VoxelShape> shapes;

    public BlowerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(EXTRACTING, false).setValue(PART, 0));
        shapes = getShapeForEachState(BlowerBlock::shape);
    }

    @Override protected MapCodec<BlowerBlock> codec() { return simpleCodec(BlowerBlock::new); }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.immersive_aeronautics.blower_placement").withStyle(ChatFormatting.GRAY));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(FACING, EXTRACTING, PART);
    }

    static BlockPos corner(BlockPos origin, Direction front, int part) {
        return origin.relative(front.getCounterClockWise(), part & 1).above(part >> 1);
    }

    public static BlockPos origin(BlockPos pos, BlockState state) {
        int part = state.getValue(PART);
        return pos.relative(state.getValue(FACING).getClockWise(), part & 1).below(part >> 1);
    }

    static boolean matches(BlockState state, Direction front, int part) {
        return state.is(IAContent.BLOWER.get()) && state.getValue(FACING) == front && state.getValue(PART) == part;
    }

    // Local coordinates are measured from the shaft, looking at the +Z face.
    private static VoxelShape shape(BlockState state) {
        var front = state.getValue(FACING);
        var right = front.getCounterClockWise();
        int part = state.getValue(PART);
        int dx = (part & 1) == 0 ? 1 : -1;
        int dy = part < 2 ? 1 : -1;
        // Full-width seal, recessed guard and smaller motor housing.
        VoxelShape result = Shapes.empty();
        for (var b : new int[][]{{16,16,0,3}, {15,15,3,8}, {11,11,-6,0}, {8,8,-8,-6}, {16,5,-4,0}}) {
            int x = 8 + right.getStepX()*dx*8, y = 8 + dy*8, z = 8 + right.getStepZ()*dx*8;
            int x0 = x - right.getStepX()*dx*b[0] + front.getStepX()*b[2];
            int x1 = x + front.getStepX()*b[3];
            int z0 = z - right.getStepZ()*dx*b[0] + front.getStepZ()*b[2];
            int z1 = z + front.getStepZ()*b[3];
            result = Shapes.or(result, box(Math.min(x0,x1), Math.min(y,y-dy*b[1]), Math.min(z0,z1),
                    Math.max(x0,x1), Math.max(y,y-dy*b[1]), Math.max(z0,z1)));
        }
        return result;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shapes.get(state);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        var player = context.getPlayer();
        var front = context.getHorizontalDirection().getOpposite();
        var root = defaultBlockState().setValue(FACING, front);
        var collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        for (int i = 0; i < 4; i++) {
            var pos = corner(context.getClickedPos(), front, i);
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.hasChunkAt(pos)) return null;
            var at = BlockPlaceContext.at(context, pos, context.getClickedFace());
            if (!level.getBlockState(pos).canBeReplaced(at)
                    || !level.isUnobstructed(root.setValue(PART, i), pos, collision)) return null;
            if (player != null && (!level.mayInteract(player, pos)
                    || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand()))) return null;
        }
        return root;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        var front = state.getValue(FACING);
        for (int i = 1; i < 4; i++)
            level.setBlock(corner(pos, front, i), state.setValue(PART, i), UPDATE_ALL);
        for (int i = 0; i < 4; i++) level.invalidateCapabilities(corner(pos, front, i));
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        if (level.isClientSide || next.is(this)) return;
        var root = origin(pos, state);
        var front = state.getValue(FACING);
        // The broken quarter owns the normal loot roll. Removing siblings never rolls loot.
        for (int i = 0; i < 4; i++) {
            var other = corner(root, front, i);
            if (!other.equals(pos) && level.hasChunkAt(other) && matches(level.getBlockState(other), front, i))
                level.removeBlock(other, false);
        }
    }

    // A quarter unloaded when the other half was destroyed must not survive as a second machine.
    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        var root = origin(pos, state);
        var front = state.getValue(FACING);
        for (int i = 0; i < 4; i++) {
            var other = corner(root, front, i);
            if (!level.hasChunkAt(other)) {
                level.scheduleTick(pos, this, 40);
                return;
            }
            if (!matches(level.getBlockState(other), front, i)) {
                level.removeBlock(pos, false);
                return;
            }
        }
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state : rotate(state, mirror.getRotation(state.getValue(FACING)))
                .setValue(PART, state.getValue(PART) ^ 1);
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlowerBlockEntity(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (state.getValue(PART) != 0) return null;
        return createTickerHelper(type, IAContent.BLOWER_ENTITY.get(), (world, pos, current, fan) -> {
            if (world.isClientSide) fan.animate();
            else fan.tick();
        });
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (world.getBlockEntity(pos) instanceof BlowerBlockEntity fan) {
            var result = BucketInteraction.interact(world, player, hand, stack, fan.gasPort(hit.getDirection()));
            if (result != null) return result;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos,
            Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof BlowerBlockEntity fan)
            player.displayClientMessage(fan.readout(), true);
        return InteractionResult.sidedSuccess(world.isClientSide);
    }
}
