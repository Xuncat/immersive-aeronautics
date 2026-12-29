package com.immersiveaeronautics.battery;

import com.immersiveaeronautics.fluid.BucketInteraction;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

public final class BatteryBlock extends BaseEntityBlock {
    public BatteryBlock(Properties properties) {
        super(properties);
        var state = stateDefinition.any();
        for (var property : PipeBlock.PROPERTY_BY_DIRECTION.values()) state = state.setValue(property, false);
        registerDefaultState(state);
    }

    @Override protected MapCodec<BatteryBlock> codec() { return simpleCodec(BatteryBlock::new); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new BatteryEntity(pos, state); }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        PipeBlock.PROPERTY_BY_DIRECTION.values().forEach(builder::add);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        var state = defaultBlockState();
        for (var side : Direction.values())
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side),
                    ctx.getLevel().getBlockState(ctx.getClickedPos().relative(side)).is(this));
        return state;
    }

    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbor, LevelAccessor world,
                                               BlockPos pos, BlockPos other) {
        return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), neighbor.is(this));
    }

    @Override protected boolean skipRendering(BlockState state, BlockState neighbor, Direction side) {
        return neighbor.is(this) || super.skipRendering(state, neighbor, side);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof BatteryEntity cell) cell.push();
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override protected int getAnalogOutputSignal(BlockState state, Level world, BlockPos pos) {
        return world.getBlockEntity(pos) instanceof BatteryEntity cell ? cell.signal() : 0;
    }

    static Component message(String key, Object... args) {
        return Component.translatable("battery.immersive_aeronautics." + key, args);
    }

    public static void interact(BatteryEntity cell, Direction side, Player player, boolean hammer) {
        if (!(cell.getLevel() instanceof ServerLevel world)) return;
        if (!hammer) {
            player.displayClientMessage(cell.readout(), true);
            return;
        }
        String result = BatteryBanks.get(world).hammer(world, cell.getBlockPos(), side);
        if ("formed".equals(result) && player instanceof net.minecraft.server.level.ServerPlayer builder)
            com.immersiveaeronautics.flight.Milestones.award(builder, "bank");
        player.displayClientMessage(message(result), true);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.getBlockEntity(pos) instanceof BatteryEntity cell) interact(cell, hit.getDirection(), player, false);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof BatteryEntity cell) {
            var result = BucketInteraction.interact(level, player, hand, stack, cell.fluidPort(hit.getDirection()));
            if (result != null) return result;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this) && level instanceof ServerLevel world) {
            if (level.getBlockEntity(pos) instanceof BatteryEntity cell) cell.removedShare = cell.share();
            BatteryBanks.get(world).remove(world, pos);
        }
        super.onRemove(state, level, pos, next, moving);
    }

    // Loot may be evaluated before removal (explosion) or afterwards (player mining).
    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        var drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof BatteryEntity cell) {
            var unit = cell.share();
            if (unit != null && unit.liquid > 0) for (var stack : drops) if (stack.is(asItem())) {
                CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
                    tag.putInt("iaElectrolyte", (int)unit.liquid);
                    tag.putInt("iaCharge", (int)unit.energy);
                });
                break;
            }
        }
        return drops;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level instanceof ServerLevel world && stack.has(DataComponents.CUSTOM_DATA)) {
            var tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
            BatteryBanks.get(world).restore(pos, tag.getInt("iaElectrolyte"), tag.getInt("iaCharge"));
        }
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(message("hint"));
        if (stack.has(DataComponents.CUSTOM_DATA)) {
            var tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
            lines.add(message("stored", tag.getInt("iaCharge"), tag.getInt("iaElectrolyte")));
        }
    }
}
