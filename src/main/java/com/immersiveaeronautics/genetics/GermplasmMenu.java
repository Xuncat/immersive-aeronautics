package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;
import java.util.List;

/** Per-viewer query. Only the visible rows are sent, in 16-bit menu words. */
public final class GermplasmMenu extends AbstractContainerMenu {
    public static final int WIDTH = 304, PANEL = 149, ROWS = 5, HIDDEN = 15;
    public static final int DEPOSIT = 1, PREV = 2, NEXT = 3, RESET = 4, MODE = 5, MINERAL = 6,
            MATCH = 7, NONNEGATIVE = 8, UNKNOWN = 9, PURE = 10, BACK = 11,
            INCREASE = 20, DECREASE = 30, COMPARE = 40, TAKE = 100;
    private static final int CROP = 0, TOTAL = 1, LINES = 3, HITS = 5, PAGE = 7, TOKEN = 9,
            METRIC = 10, SPECIAL = 11, TEST = 12, FLAGS = 13, FILTER = 14, RESULTS = 21, WORDS = 8;
    private static final int CLEAN = 1, UNDISCOVERED = 2, FIXED = 4;
    private static final List<Mineral> SECRET = List.of(Mineral.APATITE, Mineral.ENCHANTED_APPLE, Mineral.TOTEM);
    private final SimpleContainerData data = new SimpleContainerData(RESULTS + WORDS * ROWS);
    private final GermplasmArchive.Lot[] visible = new GermplasmArchive.Lot[ROWS];
    private final GermplasmCrate.Cabinet cabinet;
    private final Player viewer;
    private int version = -1, known;
    private GermplasmArchive source;
    private boolean dirty = true;

    public GermplasmMenu(int id, Inventory inv, BlockPos pos) {
        super(IAContent.GERMPLASM_MENU.get(), id);
        viewer = inv.player;
        cabinet = viewer.level().getBlockEntity(pos) instanceof GermplasmCrate.Cabinet c ? c : null;
        for (int i = 0; i < 36; i++)
            addSlot(new Slot(inv, (i + 9) % 36, (WIDTH - 162) / 2 + i % 9 * 18,
                    PANEL + (i < 27 ? 8 + i / 9 * 18 : 66)));
        addDataSlots(data);
        refresh();
    }

    public static MutableComponent tr(String key, Object... args) {
        return Component.translatable("gui.immersive_aeronautics.archive." + key, args);
    }

    @Override public boolean stillValid(Player player) {
        return cabinet != null && !cabinet.isRemoved() && cabinet.getLevel() == player.level()
                && player.level().getBlockEntity(cabinet.getBlockPos()) == cabinet
                && player.canInteractWithBlock(cabinet.getBlockPos(), 4);
    }

    private int number(int i) { return (data.get(i) & 65535) | (data.get(i + 1) << 16); }
    private void number(int i, int value) {
        data.set(i, value & 65535);
        data.set(i + 1, value >>> 16);
    }
    public int total() { return number(TOTAL); }
    public int lines() { return number(LINES); }
    public int hits() { return number(HITS); }
    public int page() { return number(PAGE); }
    public int pages() { return Math.max(1, (hits() + ROWS - 1) / ROWS); }
    public int mode() { return data.get(METRIC); }
    public int special() { return data.get(SPECIAL) - 1; }
    public int match() { return data.get(TEST); }
    public boolean clean() { return (data.get(FLAGS) & CLEAN) != 0; }
    public boolean unknown() { return (data.get(FLAGS) & UNDISCOVERED) != 0; }
    public boolean pure() { return (data.get(FLAGS) & FIXED) != 0; }
    public Genome.Crop crop() { return data.get(CROP) <= 0 ? null : Genome.Crop.values()[data.get(CROP) - 1]; }
    public int threshold(int i) { return data.get(FILTER + i) % 22 - 11; } // half steps, -11 = off
    public int operator(int i) { return data.get(FILTER + i) / 22; }
    private static int row(int r) { return RESULTS + r * WORDS; }
    public int count(int r) { return data.get(row(r)); }
    public int generation(int r) { return number(row(r) + 1); }
    public int mineral(int r, int side) { return (data.get(row(r) + 3) >> (side * 4)) & 15; }
    public Genome.Pair pair(int r, int i) {
        int encoded = (data.get(row(r) + 4 + i / 2) >> ((i % 2) * 7)) & 127;
        return new Genome.Pair(encoded / 11 - 5, encoded % 11 - 5);
    }
    public int takeButton(int r, boolean inventory) { return TAKE + data.get(TOKEN) * 16 + r + (inventory ? 8 : 0); }

    private int discoveries() {
        int mask = 0;
        if (viewer instanceof ServerPlayer player) {
            for (var allele : SECRET) {
                var id = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "crop_" + allele.getSerializedName());
                var adv = player.server.getAdvancements().get(id);
                if (adv != null && player.getAdvancements().getOrStartProgress(adv).isDone()) mask |= 1 << allele.ordinal();
            }
        }
        return mask;
    }

    private int symbol(Mineral m) {
        return SECRET.contains(m) && (known & 1 << m.ordinal()) == 0 ? HIDDEN : m.ordinal();
    }

    private boolean matches(Genome g) {
        int a = symbol(g.expressed()), b = symbol(g.other());
        if (unknown() && a != HIDDEN && b != HIDDEN) return false;
        if (pure() && g.expressed() != g.other()) return false;
        int target = special();
        if (target >= 0 && !switch (match()) {
            case 1 -> a == target;
            case 2 -> a == target && b == target;
            default -> a == target || b == target;
        }) return false;
        for (int i = 0; i < 7; i++) {
            var pair = g.traits().get(i);
            if (clean() && pair.low() < 0 || pure() && pair.low() != pair.high()) return false;
            int limit = threshold(i);
            if (limit == -11) continue;
            int v = switch (mode()) {
                case 1 -> 2 * pair.low();
                case 2 -> 2 * pair.high();
                default -> pair.sum();
            };
            if (operator(i) == 0 ? v < limit : operator(i) == 1 ? v > limit : v != limit) return false;
        }
        return true;
    }

    private void show(int r, GermplasmArchive.Lot lot) {
        visible[r] = lot;
        int start = row(r);
        data.set(start, lot == null ? 0 : lot.count);
        if (lot == null) return;
        var g = lot.key;
        number(start + 1, lot.generations.firstKey());
        data.set(start + 3, symbol(g.expressed()) | symbol(g.other()) << 4);
        for (int i = 0; i < 7; i++) {
            var pair = g.traits().get(i);
            int v = (pair.low() + 5) * 11 + pair.high() + 5;
            int word = start + 4 + i / 2;
            data.set(word, (i % 2 == 0) ? v : data.get(word) | v << 7);
        }
    }

    private void refresh() {
        if (cabinet == null || viewer.level().isClientSide || cabinet.isRemoved()) return;
        var archive = cabinet.archive();
        int mask = discoveries();
        int current = archive == null ? 0 : archive.revision();
        if (!dirty && archive == source && version == current && mask == known) return;
        source = archive;
        version = current;
        known = mask;
        dirty = false;
        var crop = archive == null ? null : archive.crop();
        data.set(CROP, crop == null ? 0 : crop.ordinal() + 1);
        if (special() >= 0) {
            var m = Mineral.values()[special()];
            if (crop == null || !m.supports(crop) || symbol(m) == HIDDEN) data.set(SPECIAL, 0);
        }
        number(TOTAL, archive == null ? 0 : archive.samples());
        number(LINES, archive == null ? 0 : archive.lots().size());
        // Clamp to the last page after an extraction. Keep only five references regardless of archive size.
        do {
            int start = page() * ROWS, hits = 0;
            Arrays.fill(visible, null);
            if (archive != null) for (var lot : archive.lots()) {
                if (!matches(lot.key)) continue;
                if (hits >= start && hits - start < ROWS) visible[hits - start] = lot;
                hits++;
            }
            number(HITS, hits);
            if (page() < pages()) break;
            number(PAGE, pages() - 1);
        } while (true);
        for (int r = 0; r < ROWS; r++) show(r, visible[r]);
        data.set(TOKEN, (data.get(TOKEN) + 1) & 32767);
    }

    @Override public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    private boolean withdraw(Player player, int action) {
        int r = action & 7;
        if ((action >>> 4) != data.get(TOKEN) || r >= ROWS || visible[r] == null) return false;
        var lot = visible[r];
        var next = lot.next();
        var item = next.crop().sample(next);
        boolean inventory = (action & 8) != 0;
        var inv = player.getInventory();
        if (inventory) {
            if (inv.getFreeSlot() < 0 && inv.getSlotWithRemainingSpace(item) < 0) return false;
        } else if (!getCarried().isEmpty() && (!ItemStack.isSameItemSameComponents(getCarried(), item)
                || getCarried().getCount() >= getCarried().getMaxStackSize())) return false;
        var taken = cabinet.withdraw(lot);
        if (taken.isEmpty()) return false;
        if (inventory) inv.placeItemBackInInventory(taken);
        else if (getCarried().isEmpty()) setCarried(taken);
        else getCarried().grow(1);
        return true;
    }

    private void cycleMineral(int step) {
        if (crop() == null) return;
        int value = data.get(SPECIAL);
        var all = Mineral.values();
        do {
            value = Math.floorMod(value + step, all.length + 1);
        } while (value != 0 && (!all[value - 1].supports(crop()) || symbol(all[value - 1]) == HIDDEN));
        data.set(SPECIAL, value);
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (player != viewer || player.isSpectator() || !stillValid(player) || player.level().isClientSide) return false;
        refresh();
        if (button >= TAKE) return withdraw(player, button - TAKE);
        if (button == DEPOSIT) {
            var stack = getCarried();
            var rest = cabinet.insertItem(0, stack, false);
            if (rest.getCount() == stack.getCount()) return false;
            setCarried(rest);
            return true;
        }
        int next = 0;
        switch (button) {
            case PREV -> next = Math.max(0, page() - 1);
            case NEXT -> next = Math.min(pages() - 1, page() + 1);
            case RESET -> { for (int i = METRIC; i < RESULTS; i++) data.set(i, 0); }
            case MODE -> data.set(METRIC, (mode() + 1) % 3);
            case MINERAL, BACK -> cycleMineral(button == MINERAL ? 1 : -1);
            case MATCH -> data.set(TEST, (match() + 1) % 3);
            case NONNEGATIVE -> data.set(FLAGS, data.get(FLAGS) ^ CLEAN);
            case UNKNOWN -> data.set(FLAGS, data.get(FLAGS) ^ UNDISCOVERED);
            case PURE -> data.set(FLAGS, data.get(FLAGS) ^ FIXED);
            default -> {
                if (button < INCREASE || button > COMPARE + 6 || button % 10 >= 7) return false;
                int i = button % 10, op = operator(i), value = threshold(i);
                if (button >= COMPARE) op = (op + 1) % 3;
                else if (value == -11) value = button < DECREASE ? 0 : 10;
                else if (button < DECREASE) value = value == 10 ? -11 : value + 1;
                else value = value == -10 ? -11 : value - 1;
                data.set(FILTER + i, op * 22 + value + 11);
            }
        }
        number(PAGE, next);
        dirty = true;
        refresh();
        return true;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (player != viewer || player.isSpectator() || player.level().isClientSide || !stillValid(player)
                || index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = getSlot(index);
        var stack = slot.getItem();
        var rest = cabinet.insertItem(0, stack, false);
        if (rest.getCount() == stack.getCount()) return ItemStack.EMPTY;
        slot.setByPlayer(rest);
        return stack;
    }
}
