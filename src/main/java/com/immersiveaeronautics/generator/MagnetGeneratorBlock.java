package com.immersiveaeronautics.generator;

import com.immersiveaeronautics.fluid.BucketInteraction;
import com.immersiveaeronautics.registry.IAContent;
import com.mojang.serialization.MapCodec;
import flaxbeard.immersivepetroleum.common.IPDataComponents;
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
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.List;

public final class MagnetGeneratorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty RUNNING = BlockStateProperties.LIT;
    private static final VoxelShape NORTH = box(0, 0, 1, 16, 16, 16);
    private static final VoxelShape SOUTH = box(0, 0, 0, 16, 16, 15);
    private static final VoxelShape EAST = box(0, 0, 0, 15, 16, 16);
    private static final VoxelShape WEST = box(1, 0, 0, 16, 16, 16);

    public MagnetGeneratorBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(RUNNING, false));
    }

    @Override protected MapCodec<MagnetGeneratorBlock> codec() { return simpleCodec(MagnetGeneratorBlock::new); }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, RUNNING);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            default -> WEST;
        };
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(FACING)));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MagnetGeneratorEntity(pos, state);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level instanceof ServerLevel server ? createTickerHelper(type, IAContent.MAGNET_GENERATOR_ENTITY.get(),
                (world, pos, current, generator) -> generator.tick(server)) : null;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof MagnetGeneratorEntity generator) {
            var tank = generator.fuelPort(null);
            var result = BucketInteraction.interact(level, player, hand, stack, tank);
            if (result != null) return result;
            if (FluidUtil.getFluidHandler(stack).isPresent()) {
                if (!level.isClientSide) FluidUtil.interactWithFluidHandler(player, hand, tank);
                return ItemInteractionResult.SUCCESS;
            }
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof MagnetGeneratorEntity generator)
            player.displayClientMessage(generator.readout(server), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(RUNNING) || random.nextInt(4) != 0) return;
        var front = state.getValue(FACING);
        var exhaust = pos.getCenter().relative(front.getClockWise(), 5.5/16).relative(front.getOpposite(), 6.0/16);
        level.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, exhaust.x, pos.getY()+.76, exhaust.z, 0, .035, 0);
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MagnetGeneratorEntity generator)
            for (var drop : drops) if (drop.is(asItem())) generator.pack(drop);
        return drops;
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MagnetGeneratorEntity generator)
            generator.unpack(stack);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.immersive_aeronautics.generator").withStyle(ChatFormatting.GRAY));
        var fuel = stack.get(IPDataComponents.TANK_DATA);
        if (fuel != null) lines.add(Component.translatable("tooltip.immersive_aeronautics.generator_fuel",
                fuel.fs().getHoverName(), fuel.fs().getAmount(), MagnetGeneratorEntity.TANK));
        var charge = stack.get(IPDataComponents.POWER_DATA);
        if (charge != null) lines.add(Component.literal(charge.energy() + " FE"));
    }
}
