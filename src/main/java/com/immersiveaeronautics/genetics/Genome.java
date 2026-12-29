package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** An immutable seed component. Trait order and mineral IDs are part of the save format. */
public record Genome(Crop crop, int generation, List<Pair> traits, Mineral expressed, Mineral other) {
    private enum Bias {
        WEAK(65, 20, 55, 27, 13, 4, 1), NORMAL(55, 10, 40, 30, 18, 9, 3),
        STRONG(40, 5, 30, 27, 22, 14, 7), SPECIALTY(25, 3, 25, 23, 21, 18, 13);

        private final int absent, negative;
        private final int[] weights;
        Bias(int absent, int negative, int... weights) {
            this.absent = absent;
            this.negative = negative;
            if (weights.length != 5 || java.util.Arrays.stream(weights).sum() != 100)
                throw new IllegalArgumentException("Expected five founder weights totaling 100");
            this.weights = weights;
        }

        int roll(RandomSource random) {
            int kind = random.nextInt(100);
            int pick = random.nextInt(100);
            if (kind < absent) return 0;
            if (kind < absent + negative) return pick < 70 ? -1 : pick < 95 ? -2 : -3;
            for (int i = 0; i < weights.length; i++)
                if ((pick -= weights[i]) < 0) return i + 1;
            throw new IllegalStateException("Incomplete founder weights for " + name());
        }
    }

    public enum Crop implements StringRepresentable {
        // G, Y, W (water efficiency), F, A, S, R
        CANE("minecraft:sugar_cane", Bias.SPECIALTY, Bias.STRONG, Bias.WEAK, Bias.NORMAL,
                Bias.NORMAL, Bias.STRONG, Bias.STRONG),
        HEMP("immersiveengineering:seed", Bias.NORMAL, Bias.SPECIALTY, Bias.NORMAL, Bias.STRONG,
                Bias.STRONG, Bias.NORMAL, Bias.NORMAL),
        OAK("minecraft:oak_sapling", Bias.NORMAL, Bias.STRONG, Bias.NORMAL, Bias.NORMAL,
                Bias.STRONG, Bias.SPECIALTY, Bias.WEAK),
        GLOW_BERRIES("minecraft:glow_berries", Bias.STRONG, Bias.NORMAL, Bias.STRONG, Bias.NORMAL,
                Bias.SPECIALTY, Bias.WEAK, Bias.NORMAL);

        private final ResourceLocation item;
        private final Bias[] biases;
        Crop(String item, Bias... biases) {
            this.item = ResourceLocation.parse(item);
            this.biases = biases;
        }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        public net.minecraft.world.item.Item seedItem() {
            return BuiltInRegistries.ITEM.get(item);
        }

        public net.minecraft.network.chat.Component itemName() {
            return seedItem().getDescription();
        }

        ItemStack sample(Genome g) {
            var result = new ItemStack(seedItem());
            result.set(IADataComponents.GENOME, g);
            return result;
        }

        public static Crop of(ItemStack stack) {
            if (stack.isEmpty()) return null;
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            for (var crop : values()) if (crop.item.equals(id)) return crop;
            return null;
        }
    }

    // Earlier entries dominate later ones. Rarity is deliberately unrelated to dominance.
    public enum Mineral implements StringRepresentable {
        NONE(null, "--"), QUARTZ(Crop.CANE, "Q"), COPPER(Crop.HEMP, "Cu"),
        NICKEL(Crop.HEMP, "Ni"), VANADIUM(Crop.HEMP, "V"),
        GOLDEN_APPLE(Crop.OAK, "Au"), ENCHANTED_APPLE(Crop.OAK, "E"), TOTEM(Crop.OAK, "L"),
        GLOWSTONE(Crop.GLOW_BERRIES, "Gl"), APATITE(Crop.GLOW_BERRIES, "Ap");

        final Crop host;
        public final String symbol;
        Mineral(Crop host, String symbol) { this.host = host; this.symbol = symbol; }
        boolean supports(Crop crop) { return this == NONE || crop == host; }
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Trait { G, Y, W, F, A, S, R }

    public record Pair(int low, int high) {
        static final Codec<Pair> CODEC = Codec.intRange(-5, 5).listOf(2, 2)
                .xmap(v -> new Pair(v.getFirst(), v.getLast()), p -> List.of(p.low, p.high));

        public Pair {
            if (low > high) { int temp = low; low = high; high = temp; }
            if (low < -5 || high > 5) throw new IllegalArgumentException("Trait outside -5..5");
        }

        public int sum() { return low + high; }

        int draw(RandomSource random) { return random.nextBoolean() ? low : high; }

        /** Counts out of four, keeping the same ordering as the parent display. */
        public Map<Pair, Integer> outcomes(Pair mate) {
            var counts = new LinkedHashMap<Pair, Integer>();
            for (int a : new int[]{low, high})
                for (int b : new int[]{mate.low, mate.high})
                    counts.merge(new Pair(a, b), 1, Integer::sum);
            return counts;
        }
    }

    private static final int COUNT = Trait.values().length;
    private static final Codec<Mineral> MINERAL = StringRepresentable.fromEnum(Mineral::values);
    private static final Codec<List<Pair>> TRAITS = Pair.CODEC.listOf(COUNT, COUNT);
    public static final Codec<Genome> CODEC = RecordCodecBuilder.<Genome>create(b -> b.group(
            StringRepresentable.fromEnum(Crop::values).fieldOf("crop").forGetter(Genome::crop),
            Codec.intRange(0, Integer.MAX_VALUE).fieldOf("generation").forGetter(Genome::generation),
            TRAITS.fieldOf("traits").forGetter(Genome::traits),
            MINERAL.fieldOf("mineral_a").forGetter(Genome::expressed),
            MINERAL.fieldOf("mineral_b").forGetter(Genome::other)
    ).apply(b, Genome::new)).validate(g -> g.compatible()
            ? DataResult.success(g) : DataResult.error(() -> "Mineral allele unavailable to this crop"));

    public Genome {
        traits = List.copyOf(traits);
        if (generation < 0 || traits.size() != COUNT) throw new IllegalArgumentException("Invalid pedigree");
        if (expressed.compareTo(other) > 0) { var temp = expressed; expressed = other; other = temp; }
    }

    private boolean compatible() { return expressed.supports(crop) && other.supports(crop); }

    public static boolean accepts(ItemStack stack) {
        var crop = Crop.of(stack);
        var data = stack.get(IADataComponents.GENOME);
        return crop != null && (data == null || data.crop == crop && data.compatible());
    }

    /** Only an explicit sampling action rolls the ordinary founder scores. No mineral lottery here. */
    public static Genome founder(Crop crop, RandomSource random) {
        var pairs = new ArrayList<Pair>();
        for (var bias : crop.biases)
            pairs.add(new Pair(bias.roll(random), bias.roll(random)));
        return new Genome(crop, 0, pairs, Mineral.NONE, Mineral.NONE);
    }

    private void requireMate(Genome mate) {
        if (crop != mate.crop || !compatible() || !mate.compatible())
            throw new IllegalArgumentException("Incompatible samples");
    }

    public Genome cross(Genome mate, RandomSource random) {
        requireMate(mate);
        var pairs = new ArrayList<Pair>();
        for (int i = 0; i < COUNT; i++)
            pairs.add(new Pair(traits.get(i).draw(random), mate.traits.get(i).draw(random)));
        return new Genome(crop, Math.incrementExact(Math.max(generation, mate.generation)), pairs,
                random.nextBoolean() ? expressed : other, random.nextBoolean() ? mate.expressed : mate.other);
    }

    public record Minerals(Mineral expressed, Mineral other) {
        public Minerals {
            if (expressed.compareTo(other) > 0) { var temp = expressed; expressed = other; other = temp; }
        }
    }

    public Minerals minerals() { return new Minerals(expressed, other); }

    public Map<Minerals, Integer> mineralOutcomes(Genome mate) {
        requireMate(mate);
        var counts = new LinkedHashMap<Minerals, Integer>();
        for (var a : List.of(expressed, other))
            for (var b : List.of(mate.expressed, mate.other))
                counts.merge(new Minerals(a, b), 1, Integer::sum);
        return counts;
    }
}
