package com.immersiveaeronautics.excavator;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.common.items.CoresampleItem;
import blusunrize.immersiveengineering.common.register.IEDataComponents;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Extra readings in the same order as IE's sample. Keep the original survey and its timestamp intact. */
public final class CoreReadings {
    private static final String PREFIX = "tooltip.immersive_aeronautics.vein.";

    public record Reading(int tier, int remaining, Optional<RareEarthComposition> composition) {
        public static final Codec<Reading> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 3).fieldOf("tier").forGetter(Reading::tier),
                Codec.INT.fieldOf("remaining").forGetter(Reading::remaining),
                RareEarthComposition.CODEC.optionalFieldOf("rare_earths").forGetter(Reading::composition)
        ).apply(i, Reading::new));
        public static final StreamCodec<ByteBuf, Reading> STREAM = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Reading::tier, ByteBufCodecs.VAR_INT, Reading::remaining,
                ByteBufCodecs.optional(RareEarthComposition.STREAM), Reading::composition, Reading::new);
    }

    private CoreReadings() {}

    public static void update(ItemStack stack, MineralWorldInfo info, ServerLevel level) {
        if (info == null || info.getAllVeins().isEmpty()) return;
        var sample = stack.get(IEDataComponents.CORESAMPLE);
        if (sample == null || sample.veins().size() != info.getAllVeins().size()) return;
        if (!VeinRules.enabled() && sample.veins().stream().noneMatch(v -> Kreep.MINERAL.equals(v.mineral()))) return;
        var readings = new ArrayList<Reading>();
        for (var pair : info.getAllVeins()) {
            var vein = pair.getFirst();
            if (!vein.getMineralName().equals(sample.veins().get(readings.size()).mineral())) return;
            var mix = Kreep.MINERAL.equals(vein.getMineralName()) ? Kreep.assay(level, vein) : null;
            readings.add(new Reading(VeinRules.size(vein).ordinal(), VeinRules.remaining(vein), Optional.ofNullable(mix)));
        }
        if (!readings.equals(stack.get(IADataComponents.CORE_READINGS)))
            stack.set(IADataComponents.CORE_READINGS, List.copyOf(readings));
    }

    // Query IE's persistent index without loading any chunks. No packets for unchanged quantities.
    public static void refreshInventory(PlayerTickEvent.Post event) {
        // With IE's own reserves, the assay recorded by the drill never needs a stock refresh.
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0 || !VeinRules.enabled()) return;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof CoresampleItem)) continue;
            var data = stack.get(IEDataComponents.CORESAMPLE);
            if (data == null || data.veins().isEmpty() || data.position().dimension() == null) continue;
            var level = player.server.getLevel(data.position().dimension());
            if (level != null) update(stack, ExcavatorHandler.getMineralWorldInfo(level, data.position().position()), level);
        }
    }

    public static boolean append(ItemStack stack, CoresampleItem.ItemData sample, List<Component> lines,
                                 ChatFormatting color, Level level, boolean showAge) {
        var values = stack.get(IADataComponents.CORE_READINGS);
        if (level == null || values == null || values.isEmpty()
                || values.size() != sample.veins().size()) return false;
        if (!VeinRules.enabled()) {
            if (values.stream().noneMatch(v -> v.composition().isPresent())) return false;
            CoresampleItem.getCoresampleInfo(sample, lines, color, level, true, showAge && level.isClientSide);
            for (var value : values) value.composition().ifPresent(mix -> KreepOreItem.describe(mix, lines));
            return true;
        }
        var base = new ArrayList<Component>();
        // Ask IE for the mineral names, location and age without its global-capacity yield estimate.
        // IE's timestamp formatter calls client-only I18n, even on a dedicated server.
        CoresampleItem.getCoresampleInfo(sample, base, color, level, false, showAge && level.isClientSide);
        if (base.size() < values.size()) return false;
        var result = new ArrayList<Component>();
        for (int i = 0; i < values.size(); ++i) {
            var value = values.get(i);
            var size = VeinRules.fromIndex(value.tier());
            if (size == null) return false;
            result.add(base.get(i));
            result.add(Component.translatable(PREFIX + "stock", Component.translatable(PREFIX + size.key),
                    value.remaining(), size.capacity()).withStyle(value.remaining() == 0 ? ChatFormatting.RED : ChatFormatting.AQUA));
            result.add(Component.translatable("desc.immersiveengineering.info.coresample.saturation",
                    String.format(Locale.ROOT, "%.2f", sample.veins().get(i).saturation() * 100)).withStyle(ChatFormatting.DARK_GRAY));
            value.composition().ifPresent(mix -> KreepOreItem.describe(mix, result));
        }
        long period = VeinRules.period();
        long seconds = (period - Math.floorMod(level.getGameTime(), period) + 19) / 20;
        result.add(Component.translatable(PREFIX + "refill", seconds / 60, seconds % 60).withStyle(ChatFormatting.YELLOW));
        result.addAll(base.subList(values.size(), base.size()));
        lines.addAll(result);
        return true;
    }
}
