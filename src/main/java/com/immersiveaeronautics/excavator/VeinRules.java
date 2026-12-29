package com.immersiveaeronautics.excavator;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.common.IESaveData;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Collection;
import java.util.Locale;

public final class VeinRules {
    private static final ResourceLocation WATER_ICE = ResourceLocation.fromNamespaceAndPath(
            ImmersiveAeronautics.MOD_ID, "mineral/ia_water_ice");
    private static final ModConfigSpec.Builder CONFIG = new ModConfigSpec.Builder();
    public static final ModConfigSpec.BooleanValue ENABLED = CONFIG
            .comment("Use finite vein tiers and weekly refills in all dimensions. IE infinite yield takes priority.")
            .define("excavator.enabled", true);
    public static final ModConfigSpec.BooleanValue STOP = CONFIG
            .comment("Stop after unloading the last bucket when every vein in reach is exhausted.")
            .define("excavator.stopWhenDepleted", true);
    public static final ModConfigSpec.IntValue DAYS = CONFIG
            .comment("Game days of 24000 ticks between global refills. Sleeping does not advance this clock.")
            .defineInRange("excavator.renewalDays", 7, 1, 36500);

    public enum Size {
        SMALL(1920, 20, 70), MEDIUM(3840, 55, 20), LARGE(5760, 20, 8), GIANT(7680, 5, 2);

        public final String key = name().toLowerCase(Locale.ROOT);
        private final ModConfigSpec.IntValue capacity, weight, waterIceWeight;

        Size(int limit, int chance, int iceChance) {
            capacity = CONFIG.defineInRange("excavator.capacity." + key, limit, 1, Integer.MAX_VALUE);
            weight = CONFIG.defineInRange("excavator.weight." + key, chance, 0, 1000000);
            waterIceWeight = CONFIG.defineInRange("excavator.waterIceWeight." + key, iceChance, 0, 1000000);
        }

        private int weight(boolean waterIce) {
            return (waterIce ? waterIceWeight : weight).getAsInt();
        }

        public int capacity() { return capacity.getAsInt(); }
    }

    private static final Size[] SIZES = Size.values();
    public static final ModConfigSpec SPEC = CONFIG.build();

    private VeinRules() {}

    public static boolean enabled() {
        return SPEC.isLoaded() && ENABLED.getAsBoolean() && ExcavatorHandler.mineralVeinYield > 0;
    }

    public interface Sized {
        Size ia$size();
        void ia$restoreSize(Size size);
    }

    public static Size size(MineralVein vein) {
        return ((Sized)vein).ia$size();
    }

    public static Size fromIndex(int index) {
        return index >= 0 && index < SIZES.length ? SIZES[index] : null;
    }

    // Never consume worldgen RNG. The same vein gives the same roll at every drill location.
    public static Size roll(MineralVein vein) {
        var pos = vein.getPos();
        int hash = Mth.murmurHash3Mixer(Mth.murmurHash3Mixer(pos.x()) ^ pos.z());
        hash = Mth.murmurHash3Mixer(hash ^ vein.getMineralName().hashCode());
        boolean waterIce = WATER_ICE.equals(vein.getMineralName());
        int total = 0;
        for (Size size : SIZES) total += size.weight(waterIce);
        if (total == 0) return Size.MEDIUM;
        int roll = Math.floorMod(hash, total);
        for (Size size : SIZES)
            if ((roll -= size.weight(waterIce)) < 0) return size;
        return Size.MEDIUM;
    }

    public static int remaining(MineralVein vein) {
        return Math.max(0, size(vein).capacity() - Math.max(0, vein.getDepletion()));
    }

    public static boolean exhausted(MineralWorldInfo info) {
        if (info == null || info.getAllVeins().isEmpty()) return false;
        for (var entry : info.getAllVeins())
            if (!entry.getFirst().isDepleted()) return false;
        return true;
    }

    public static int comparator(MineralWorldInfo info) {
        long available = 0, capacity = 0;
        for (var entry : info.getAllVeins()) {
            var vein = entry.getFirst();
            available += remaining(vein);
            capacity += size(vein).capacity();
        }
        return capacity == 0 ? 0 : (int)Math.ceil(15.0 * available / capacity);
    }

    public static long period() { return 24000L * DAYS.getAsInt(); }
    public static boolean due(long now) { return now > 0 && now % period() == 0; }

    public static void onTick(ServerTickEvent.Post event) {
        if (!enabled() || !event.getServer().tickRateManager().runsNormally()) return;
        long now = event.getServer().overworld().getGameTime();
        if (!due(now)) return;
        // IE stores the whole world's veins here, including unloaded chunks. Use its worldgen lock.
        var veins = ExcavatorHandler.getMineralVeinList();
        synchronized (veins) {
            if (refill(veins.values())) IESaveData.markInstanceDirty();
        }
    }

    public static boolean refill(Collection<MineralVein> veins) {
        boolean changed = false;
        for (MineralVein vein : veins) {
            if (vein.getDepletion() == 0) continue;
            vein.setDepletion(0);
            changed = true;
        }
        return changed;
    }
}
