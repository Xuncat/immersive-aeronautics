package com.immersiveaeronautics.machine;

import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.GermplasmArchive;
import net.minecraft.server.level.ServerLevel;
import com.immersiveaeronautics.genetics.LunarMutation;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

import java.util.function.BooleanSupplier;

/** Two retained parents, one fertilizer lane, and three independent specimen cups. */
public final class BreedingVat {
    public static final int TICKS = 200, FE = 64, WATER = 250;
    public static final ResourceLocation FERTILIZER = ResourceLocation.parse("immersiveengineering:fertilizer");

    private BreedingVat() {}

    public static Genome parent(ItemStack stack) {
        var genes = stack.get(IADataComponents.GENOME);
        return genes != null && genes.generation() < Integer.MAX_VALUE && Genome.accepts(stack) ? genes : null;
    }

    static boolean accepts(ItemStackHandler slots, int slot, ItemStack stack) {
        if (slot >= 4 && slot < 7) return GermplasmArchive.isCrate(stack);
        if (slot == 2) return !stack.isEmpty() && FERTILIZER.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
        if (slot != 0 && slot != 1) return false;
        var candidate = parent(stack);
        var mate = parent(slots.getStackInSlot(1 - slot));
        return candidate != null && (mate == null || candidate.crop() == mate.crop());
    }

    static boolean water(FluidStack fluid) {
        return fluid.getFluid() == Fluids.WATER && TemperatureTier.of(fluid) == TemperatureTier.AMBIENT;
    }

    static String work(MachineBlockEntity machine, BooleanSupplier pay) {
        var slots = machine.inventory();
        var level = (ServerLevel)machine.getLevel();
        // Slot 3 holds one paid, rolled child when every matching crate was at its per-line limit.
        var pending = slots.getStackInSlot(3);
        if (!pending.isEmpty()) {
            if (!deliver(slots, level, pending)) return "cups_full";
            slots.setStackInSlot(3, ItemStack.EMPTY);
            return "done";
        }
        var a = parent(slots.getStackInSlot(0));
        var b = parent(slots.getStackInSlot(1));
        if (a == null || b == null || a.crop() != b.crop()) return "parents";
        if (!accepts(slots, 2, slots.getStackInSlot(2))) return "fertilizer";
        var supply = machine.inputTank(0);
        if (supply.getFluidAmount() < WATER || !water(supply.getFluid())) return "irrigation";
        boolean space = false;
        for (int i = 4; i < 7; i++) {
            var stack = slots.getStackInSlot(i);
            if (stack.isEmpty() || GermplasmArchive.compatible(level, stack, a.crop())) {
                space = true;
                break;
            }
        }
        if (!space) return "cups_full";
        if (!pay.getAsBoolean()) return "power";
        if (machine.progress() < TICKS) return "working";

        // Roll once on the paid completion tick. Blocked deliveries never reroll.
        // Never copy a parent's unrelated components (name, enchantments, inventory, etc.).
        var child = new ItemStack(slots.getStackInSlot(0).getItem());
        child.set(IADataComponents.GENOME, LunarMutation.cross(a, b, machine.getLevel().dimension(), machine.getLevel().random));
        slots.extractItem(2, 1, false);
        supply.drain(WATER, IFluidHandler.FluidAction.EXECUTE);
        if (!deliver(slots, level, child)) slots.setStackInSlot(3, child);
        machine.discovery(child.get(IADataComponents.GENOME));
        return "done";
    }

    private static boolean deliver(ItemStackHandler slots, ServerLevel level, ItemStack child) {
        int empty = -1;
        for (int i = 4; i < 7; i++) {
            var stack = slots.getStackInSlot(i);
            if (stack.isEmpty() && empty < 0) empty = i;
            if (!GermplasmArchive.isCrate(stack)) continue;
            var crate = stack.copy();
            if (GermplasmArchive.insert(level, crate, child, false).isEmpty()) {
                slots.setStackInSlot(i, crate);
                return true;
            }
        }
        if (empty < 0) return false;
        slots.setStackInSlot(empty, child);
        return true;
    }
}
