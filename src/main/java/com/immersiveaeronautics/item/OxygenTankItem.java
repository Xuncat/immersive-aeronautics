package com.immersiveaeronautics.item;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.network.chat.Component;
import com.immersiveaeronautics.registry.IASounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

import java.util.List;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

public final class OxygenTankItem extends Item {
    public static final int CAPACITY = 1000;
    public static final int LOW = 150;
    private static final String BREATH = "IA_BreathTicks";

    public OxygenTankItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static final class Handler extends FluidHandlerItemStack {
        public Handler(ItemStack stack) {
            super(IADataComponents.TANK_CONTENTS, stack, CAPACITY);
        }
        @Override public boolean canFillFluidType(FluidStack fluid) {
            return fluid.getFluid() == IAFluids.get("oxygen") && TemperatureTier.of(fluid) == TemperatureTier.AMBIENT;
        }
        @Override public boolean isFluidValid(int tank, FluidStack fluid) {
            return tank == 0 && canFillFluidType(fluid);
        }
    }

    public static ItemStack full() {
        var stack = new ItemStack(IAContent.OXYGEN_TANK.get());
        new Handler(stack).fill(new FluidStack(IAFluids.get("oxygen"), CAPACITY), EXECUTE);
        return stack;
    }

    // A second click on a full bottle must not pour the gas back into the machine.
    public static int refill(ItemStack stack, IFluidHandler source) {
        var bottle = new Handler(stack);
        var gas = source.drain(CAPACITY, SIMULATE);
        int accepted = bottle.fill(gas, SIMULATE);
        if (accepted == 0) return 0;
        return bottle.fill(source.drain(gas.copyWithAmount(accepted), EXECUTE), EXECUTE);
    }

    public static int amount(ItemStack stack) {
        if (!stack.is(IAContent.OXYGEN_TANK.get()) && !stack.is(IAContent.SPACE_SUIT.get())) return 0;
        var content = stack.getOrDefault(IADataComponents.TANK_CONTENTS, SimpleFluidContent.EMPTY);
        return content.is(IAFluids.get("oxygen")) ? content.getAmount() : 0;
    }

    public static int primary(Player player) {
        return amount(player.getItemBySlot(EquipmentSlot.CHEST));
    }

    public static int spare(Player player) {
        int total = 0;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.is(IAContent.OXYGEN_TANK.get())) total += amount(stack);
        }
        return total;
    }

    public static int reserve(Player player) {
        return primary(player) + spare(player);
    }

    // A second chestplate in a backpack is not connected to the worn pressure suit.
    private static ItemStack source(Player player) {
        if (primary(player) > 0) return player.getItemBySlot(EquipmentSlot.CHEST);
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (stack.is(IAContent.OXYGEN_TANK.get()) && amount(stack) > 0) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static boolean breathe(Player player) {
        if (!SpaceGearItem.sealed(player)) return false;
        var stack = source(player);
        if (stack.isEmpty()) return false;
        var data = player.getPersistentData();
        int ticks = data.getInt(BREATH) + 1;
        if (ticks >= IAConfig.BREATH_INTERVAL.get()) {
            data.remove(BREATH);
            new Handler(stack).drain(1, EXECUTE);
            player.getInventory().setChanged();
            int left = reserve(player);
            if (left == LOW || left == 0) {
                player.playNotifySound((left == 0 ? IASounds.EMPTY : IASounds.WARNING).event, SoundSource.PLAYERS, .55f, 1);
                player.displayClientMessage(Component.translatable(left == 0
                        ? "gui.immersive_aeronautics.no_oxygen" : "gui.immersive_aeronautics.low_oxygen"), true);
            }
        } else data.putInt(BREATH, ticks);
        return true;
    }

    @Override public boolean isBarVisible(ItemStack stack) { return amount(stack) > 0; }
    @Override public int getBarWidth(ItemStack stack) { return Math.max(1, Math.round(13f * amount(stack) / CAPACITY)); }
    @Override public int getBarColor(ItemStack stack) { return amount(stack) <= LOW ? 0xff823b : 0x62dbe7; }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("gui.immersive_aeronautics.oxygen_level", amount(stack), CAPACITY));
        lines.add(Component.translatable("gui.immersive_aeronautics.oxygen_hint"));
        lines.add(Component.translatable("gui.immersive_aeronautics.empty_cylinder"));
    }
}
