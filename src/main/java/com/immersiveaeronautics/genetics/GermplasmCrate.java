package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.items.IItemHandler;

import java.util.List;

public final class GermplasmCrate extends HorizontalDirectionalBlock implements EntityBlock {
    private static final MapCodec<GermplasmCrate> CODEC = simpleCodec(GermplasmCrate::new);

    public GermplasmCrate(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @Override protected MapCodec<GermplasmCrate> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> states) {
        states.add(FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }
    @Override public Cabinet newBlockEntity(BlockPos pos, BlockState state) { return new Cabinet(pos, state); }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof Cabinet cabinet
                && cabinet.ref() != null && cabinet.ref().samples() > 0) {
            var stack = new ItemStack(this);
            stack.applyComponents(cabinet.collectComponents());
            popResource(level, pos, stack);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                        Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof Cabinet)
            player.openMenu(new SimpleMenuProvider((id, inv, user) -> new GermplasmMenu(id, inv, pos),
                    Component.translatable(getDescriptionId())), buf -> buf.writeBlockPos(pos));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
                                          List<Component> tips, TooltipFlag flag) {
        var ref = stack.get(IADataComponents.GERMPLASM);
        if (ref != null && ref.samples() > 0) {
            for (var crop : Genome.Crop.values()) if (crop.getSerializedName().equals(ref.crop()))
                tips.add(crop.itemName().copy().withStyle(ChatFormatting.GOLD));
            tips.add(GermplasmMenu.tr("summary", ref.lines(), ref.samples()).withStyle(ChatFormatting.GRAY));
        }
        tips.add(GermplasmMenu.tr("hint").withStyle(ChatFormatting.GRAY));
    }

    public static final class Cabinet extends BlockEntity implements IItemHandler {
        public Cabinet(BlockPos pos, BlockState state) {
            super(IAContent.GERMPLASM_ENTITY.get(), pos, state);
        }

        GermplasmArchive.Ref ref() { return components().get(IADataComponents.GERMPLASM.get()); }
        GermplasmArchive archive() {
            return level instanceof ServerLevel server ? GermplasmArchive.find(server, ref()) : null;
        }
        private void update(GermplasmArchive.Ref ref) {
            setComponents(DataComponentMap.builder().addAll(components()).set(IADataComponents.GERMPLASM.get(), ref).build());
            setChanged();
        }
        ItemStack withdraw(GermplasmArchive.Lot lot) {
            var archive = archive();
            if (archive == null || isRemoved()) return ItemStack.EMPTY;
            var result = archive.take(lot);
            if (!result.isEmpty()) update(archive.summary(ref().id()));
            return result;
        }

        @Override public int getSlots() { return 1; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack extractItem(int slot, int count, boolean simulate) { return ItemStack.EMPTY; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && !isRemoved() && GermplasmArchive.accepts(stack)
                    && (ref() == null || ref().samples() == 0 || ref().crop().equals(Genome.Crop.of(stack).getSerializedName()));
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (slot != 0 || isRemoved() || !(level instanceof ServerLevel server)) return stack;
            var crate = new ItemStack(IAContent.GERMPLASM_CRATE.get());
            if (ref() != null) crate.set(IADataComponents.GERMPLASM, ref());
            var remainder = GermplasmArchive.insert(server, crate, stack, simulate);
            if (!simulate && remainder.getCount() < stack.getCount()) update(crate.get(IADataComponents.GERMPLASM));
            return remainder;
        }
    }
}
