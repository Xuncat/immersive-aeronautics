package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Samples belong to the operator. Nothing is stored in the block or shared with another viewer. */
public final class AnalyzerMenu extends AbstractContainerMenu {
    public static final int WIDTH = 242, PANEL = 148;
    private final SimpleContainer samples = new SimpleContainer(2);
    private final ContainerLevelAccess access;

    public static int sampleX(int index) { return 72 + 55 * index; }

    public AnalyzerMenu(int id, Inventory inventory, BlockPos pos) {
        super(IAContent.ANALYZER_MENU.get(), id);
        access = ContainerLevelAccess.create(inventory.player.level(), pos.immutable());
        for (int i = 0; i < 2; i++)
            addSlot(new Slot(samples, i, sampleX(i), 12) {
                @Override public boolean mayPlace(ItemStack stack) { return Genome.accepts(stack); }
                @Override public int getMaxStackSize() { return 1; }
            });
        int tray = (WIDTH - 176) / 2 + 8;
        for (int row = 0; row < 3; row++)
            for (int col = 0; col < 9; col++)
                addSlot(new Slot(inventory, 9 + row * 9 + col, tray + col * 18, PANEL + 8 + row * 18));
        for (int col = 0; col < 9; col++)
            addSlot(new Slot(inventory, col, tray + col * 18, PANEL + 66));
    }

    @Override public boolean stillValid(Player player) {
        return stillValid(access, player, IAContent.GENE_ANALYZER.get());
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) clearContainer(player, samples);
    }

    public Genome genome(int index) { return samples.getItem(index).get(IADataComponents.GENOME); }

    public boolean canSample(int index) {
        return index >= 0 && index < 2 && samples.getItem(index).getCount() == 1
                && Genome.accepts(samples.getItem(index)) && genome(index) == null;
    }

    @Override public boolean clickMenuButton(Player player, int index) {
        if (player.level().isClientSide || player.isSpectator() || !stillValid(player) || !canSample(index)) return false;
        if (!player.getAbilities().instabuild) {
            int paper = player.getInventory().findSlotMatchingItem(new ItemStack(Items.PAPER));
            if (paper < 0) return false;
            player.getInventory().removeItem(paper, 1);
        }
        var item = samples.getItem(index).copy();
        item.set(IADataComponents.GENOME, Genome.founder(Genome.Crop.of(item), player.getRandom()));
        samples.setItem(index, item);
        broadcastChanges();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        var from = slot.getItem();
        if (from.isEmpty()) return ItemStack.EMPTY;
        var original = from.copy();
        if (index < 2) {
            if (!moveItemStackTo(from, 2, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            if (!Genome.accepts(from)) return ItemStack.EMPTY;
            for (int i = 0; i < 2; i++) {
                if (!getSlot(i).hasItem()) {
                    getSlot(i).setByPlayer(from.split(1));
                    break;
                }
            }
            if (original.getCount() == from.getCount()) return ItemStack.EMPTY;
        }
        if (from.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        slot.onTake(player, from);
        return original;
    }
}
