package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import com.immersiveaeronautics.genetics.Genome.Pair;
import com.immersiveaeronautics.genetics.Genome.Trait;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.EnumMap;

import static com.immersiveaeronautics.genetics.Genome.Mineral.*;

/** Per-cross game odds shared by the vat's status plate and the server. No roll during preview. */
public final class LunarMutation {
    private static final int[] RATE = {1, 3, 6, 13, 25, 50, 100, 200, 400, 800, 1600}; // basis points at R = -5..5
    // At R=3 a trigger has probability 4%. Each of its 80 tickets represents 0.05% per batch.
    private static final int TICKETS = 80;
    private final int rate;
    private final int up;
    private final EnumMap<Mineral, Integer> weights = new EnumMap<>(Mineral.class);

    public LunarMutation(Genome a, Genome b) {
        if (a.crop() != b.crop()) throw new IllegalArgumentException("Different crops");
        int r = sum(a, b, Trait.R) + 20;
        int low = r / 4;
        int high = Math.min(low + 1, RATE.length - 1);
        rate = RATE[low] + (RATE[high] - RATE[low]) * (r % 4) / 4;
        up = 50 + sum(a, b, Trait.S); // percentage, 30..70

        int uptake = sum(a, b, Trait.A);
        if (fixed(a, b, NONE)) {
            switch (a.crop()) {
                case CANE -> {
                    if (sum(a, b, Trait.G) >= 12 && sum(a, b, Trait.W) >= 8) weights.put(QUARTZ, 40);
                }
                case GLOW_BERRIES -> {
                    if (uptake >= 8 && sum(a, b, Trait.Y) >= 8) weights.put(GLOWSTONE, 20);
                }
                case OAK -> {
                    if (uptake >= 12 && sum(a, b, Trait.Y) >= 12) weights.put(GOLDEN_APPLE, 10);
                }
                case HEMP -> {
                    if (uptake >= 12) weights.put(COPPER, 20);
                    if (uptake >= 14 && sum(a, b, Trait.Y) >= 14) weights.put(NICKEL, 6);
                }
            }
        } else if (a.crop() == Genome.Crop.GLOW_BERRIES && fixed(a, b, GLOWSTONE)
                && uptake >= 14 && sum(a, b, Trait.S) >= 14) {
            weights.put(APATITE, 2);
        } else if (a.crop() == Genome.Crop.HEMP && fixed(a, b, NICKEL)
                && uptake >= 16 && sum(a, b, Trait.S) >= 16) {
            weights.put(VANADIUM, 1);
        } else if (a.crop() == Genome.Crop.OAK && fixed(a, b, GOLDEN_APPLE)) {
            if (uptake >= 18 && sum(a, b, Trait.Y) >= 16) weights.put(ENCHANTED_APPLE, 1);
            if (sum(a, b, Trait.S) >= 18 && sum(a, b, Trait.G) >= 16) weights.put(TOTEM, 1);
        }
    }

    private static boolean fixed(Genome a, Genome b, Mineral mineral) {
        return a.expressed() == mineral && a.other() == mineral
                && b.expressed() == mineral && b.other() == mineral;
    }

    // Compare four scores directly, retaining quarter-point thresholds.
    private static int sum(Genome a, Genome b, Trait trait) {
        var left = a.traits().get(trait.ordinal());
        var right = b.traits().get(trait.ordinal());
        return left.sum() + right.sum();
    }

    public double triggerPercent() { return rate / 100.0; }
    public double increasePercent() { return up; }
    public double percent(Mineral allele) {
        return triggerPercent() * weights.getOrDefault(allele, 0) / TICKETS;
    }

    public double mineralPercent() {
        int tickets = 0;
        for (int weight : weights.values()) tickets += weight;
        return triggerPercent() * tickets / TICKETS;
    }

    public static Genome cross(Genome a, Genome b, ResourceKey<Level> dimension, RandomSource random) {
        Genome child = a.cross(b, random);
        if (dimension != LunarRoutes.MOON) return child;
        return new LunarMutation(a, b).apply(child, random);
    }

    private Genome apply(Genome child, RandomSource random) {
        if (random.nextInt(10_000) >= rate) return child;
        int ticket = random.nextInt(TICKETS);
        for (var entry : weights.entrySet()) {
            ticket -= entry.getValue();
            if (ticket < 0)
                return new Genome(child.crop(), child.generation(), child.traits(), child.expressed(), entry.getKey());
        }

        // One numeric allele, one step. An out-of-range attempt is spent, never rerolled.
        int index = random.nextInt(child.traits().size());
        var original = child.traits().get(index);
        boolean first = random.nextBoolean();
        int score = first ? original.low() : original.high();
        int magnitude = 1 + random.nextInt(2);
        int next = score + (random.nextInt(100) < up ? magnitude : -magnitude);
        if (next < -5 || next > 5) return child;
        var changed = new ArrayList<>(child.traits());
        changed.set(index, new Pair(first ? original.high() : original.low(), next));
        return new Genome(child.crop(), child.generation(), changed, child.expressed(), child.other());
    }
}
