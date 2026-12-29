package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Crop;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import com.immersiveaeronautics.genetics.Genome.Pair;
import com.immersiveaeronautics.genetics.Genome.Trait;
import com.immersiveaeronautics.genetics.LunarMutation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import static com.immersiveaeronautics.genetics.Genome.Mineral.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LunarMutationTests {
    @GameTest(template="empty")
    public static void founderDistributions(GameTestHelper h) {
        record Bias(int absent, int negative, int... positiveWeights) {}
        var weak = new Bias(65, 20, 55,27,13,4,1);
        var normal = new Bias(55, 10, 40,30,18,9,3);
        var strong = new Bias(40, 5, 30,27,22,14,7);
        var specialty = new Bias(25, 3, 25,23,21,18,13);
        for (var crop : Crop.values()) {
            Bias[] expected = switch (crop) {
                case CANE -> new Bias[]{specialty,strong,weak,normal,normal,strong,strong};
                case HEMP -> new Bias[]{normal,specialty,normal,strong,strong,normal,normal};
                case GLOW_BERRIES -> new Bias[]{strong,normal,strong,normal,specialty,weak,normal};
                case OAK -> new Bias[]{normal,strong,normal,normal,strong,specialty,weak};
            };
            int[][] counts = new int[7][5];
            for (int roll = 0; roll < 100; roll++) {
                int pick = roll;
                var rng = new LegacyRandomSource(1) {
                    int calls;
                    @Override public int nextInt(int bound) {
                        h.assertTrue(bound == 100, "Percentile roll");
                        return switch (calls++ % 4) { case 0 -> 99; case 1, 2 -> pick; default -> 0; };
                    }
                };
                var g = Genome.founder(crop, rng);
                h.assertTrue(rng.calls == 28 && g.generation() == 0 && g.other() == NONE, "Clean founder");
                for (int i = 0; i < 7; i++) {
                    var p = g.traits().get(i);
                    // First allele always positive, second scans absence/negative/positive.
                    var bias = expected[i];
                    int second = pick < bias.absent() ? 0 : pick < bias.absent() + bias.negative() ? -1 : 1;
                    h.assertTrue(p.low() == second, "Founder presence " + crop + " " + i);
                    counts[i][p.high()-1]++;
                }
            }
            for (int i = 0; i < 7; i++)
                h.assertTrue(Arrays.equals(counts[i], expected[i].positiveWeights()),
                        crop + " founder weights " + Trait.values()[i]);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void negativeFounderGrades(GameTestHelper h) {
        int[] counts = new int[3];
        for (int i = 0; i < 100; i++) {
            int grade = i;
            var source = new LegacyRandomSource(17) {
                int calls;
                @Override public int nextInt(int bound) { return calls++ % 2 == 0 ? 25 : grade; }
            };
            var pair = Genome.founder(Crop.GLOW_BERRIES, source).traits().get(Trait.A.ordinal());
            h.assertTrue(pair.low() == pair.high() && pair.low() < 0 && pair.low() >= -3, "Negative starter grade");
            counts[-pair.low() - 1]++;
        }
        h.assertTrue(Arrays.equals(counts, new int[]{70, 25, 5}), "Negative starter distribution");
        h.succeed();
    }

    private static Genome fixed(Crop crop, Mineral m, int score) {
        return new Genome(crop, 4, Collections.nCopies(7, new Pair(score, score)), m, m);
    }

    private static Genome with(Genome g, Trait trait, int low, int high) {
        var pairs = new ArrayList<>(g.traits());
        pairs.set(trait.ordinal(), new Pair(low, high));
        return new Genome(g.crop(), g.generation(), pairs, g.expressed(), g.other());
    }

    // Exhaust the conditional pool, including rare tickets, without a probabilistic test failure.
    private static RandomSource rolls(int gate, int ticket, int direction) {
        return rolls(gate, ticket, direction, 1);
    }

    private static RandomSource rolls(int gate, int ticket, int direction, int size) {
        return new LegacyRandomSource(7) {
            @Override public int nextInt(int bound) {
                return switch (bound) {
                    case 10_000 -> gate;
                    case 80 -> ticket;
                    case 100 -> direction;
                    case 2 -> size - 1;
                    default -> super.nextInt(bound);
                };
            }
        };
    }

    private static void checkPool(GameTestHelper h, Genome g, Map<Mineral, Integer> expected) {
        var counts = new EnumMap<Mineral, Integer>(Mineral.class);
        // Compare with the same inheritance draws. Heterozygous parents need not breed true.
        var inherited = g.cross(g, rolls(399, 0, 0));
        for (int i = 0; i < 80; i++) {
            var child = LunarMutation.cross(g, g, LunarRoutes.MOON, rolls(399, i, 0));
            h.assertTrue(child.generation() == 5 && child.crop() == g.crop(), "One generation");
            if (!child.minerals().equals(g.minerals())) {
                h.assertTrue(child.expressed() == g.expressed() && child.traits().equals(inherited.traits()),
                        "Mineral carrier cannot also change a numeric allele");
                counts.merge(child.other(), 1, Integer::sum);
            }
        }
        h.assertTrue(expected.equals(counts), "Conditional tickets " + counts + " vs " + expected);
        var odds = new LunarMutation(g, g);
        h.assertTrue(Math.abs(odds.mineralPercent() - expected.values().stream().mapToInt(i -> i).sum() * .05)
                < 1e-8, "Displayed mineral chance");
    }

    @GameTest(template="empty")
    public static void oakMutations(GameTestHelper h) {
        var oak = fixed(Crop.OAK, NONE, 3);
        checkPool(h, oak, Map.of(GOLDEN_APPLE, 10));
        checkPool(h, with(oak, Trait.Y, 2, 3), Map.of());
        checkPool(h, with(oak, Trait.A, 2, 3), Map.of());
        var gold = with(fixed(Crop.OAK, GOLDEN_APPLE, 4), Trait.R, 3, 3);
        checkPool(h, gold, Map.of());
        var magic = with(gold, Trait.A, 4, 5);
        var life = with(gold, Trait.S, 4, 5);
        checkPool(h, magic, Map.of(ENCHANTED_APPLE, 1));
        checkPool(h, life, Map.of(TOTEM, 1));
        checkPool(h, with(magic, Trait.S, 4, 5), Map.of(ENCHANTED_APPLE, 1, TOTEM, 1));
        checkPool(h, with(magic, Trait.Y, 3, 4), Map.of());
        checkPool(h, with(life, Trait.G, 3, 4), Map.of());
        var a = LunarMutation.cross(magic, magic, LunarRoutes.MOON, rolls(0, 0, 0));
        var b = LunarMutation.cross(life, life, LunarRoutes.MOON, rolls(0, 0, 0));
        h.assertTrue(a.mineralOutcomes(b).get(new Genome.Minerals(ENCHANTED_APPLE, TOTEM)) == 1
                && a.mineralOutcomes(a).get(new Genome.Minerals(ENCHANTED_APPLE, ENCHANTED_APPLE)) == 1
                && b.mineralOutcomes(b).get(new Genome.Minerals(TOTEM, TOTEM)) == 1, "Oak dominance");
        h.assertTrue(LunarMutation.cross(magic, magic, Level.OVERWORLD, rolls(0, 0, 0)).other() == GOLDEN_APPLE,
                "Ordinary cross created a hidden allele");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void mineralUnlocks(GameTestHelper h) {
        var berries = fixed(Crop.GLOW_BERRIES, NONE, 3);
        checkPool(h, berries, Map.of(GLOWSTONE, 20));
        checkPool(h, with(berries, Trait.Y, 1, 2), Map.of());
        var glow = with(fixed(Crop.GLOW_BERRIES, GLOWSTONE, 4), Trait.R, 3, 3);
        checkPool(h, glow, Map.of(APATITE, 2));
        checkPool(h, with(glow, Trait.S, 3, 3), Map.of());
        checkPool(h, with(glow, Trait.A, 3, 3), Map.of());
        var cane = with(fixed(Crop.CANE, NONE, 3), Trait.W, 2, 2);
        checkPool(h, cane, Map.of(QUARTZ, 40));
        checkPool(h, with(cane, Trait.W, 1, 2), Map.of());
        checkPool(h, with(cane, Trait.G, 2, 3), Map.of());
        var hemp = fixed(Crop.HEMP, NONE, 3);
        checkPool(h, with(hemp, Trait.A, 2, 3), Map.of());
        checkPool(h, hemp, Map.of(COPPER, 20));
        hemp = with(hemp, Trait.A, 3, 4);
        checkPool(h, hemp, Map.of(COPPER, 20));
        checkPool(h, with(hemp, Trait.Y, 3, 4), Map.of(COPPER, 20, NICKEL, 6));
        var nickel = with(fixed(Crop.HEMP, NICKEL, 4), Trait.R, 3, 3);
        checkPool(h, nickel, Map.of(VANADIUM, 1));
        checkPool(h, with(nickel, Trait.S, 3, 4), Map.of());
        checkPool(h, with(nickel, Trait.A, 3, 4), Map.of());
        var carrier = new Genome(Crop.HEMP, 5, nickel.traits(), NICKEL, VANADIUM);
        h.assertTrue(new LunarMutation(carrier, nickel).mineralPercent() == 0
                && new LunarMutation(nickel, carrier).mineralPercent() == 0, "Two fixed lines required");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void lunarCarrierReturnsHome(GameTestHelper h) {
        var low = fixed(Crop.CANE, NONE, 1);
        var high = fixed(Crop.CANE, NONE, 5);
        var carrier = LunarMutation.cross(low, high, LunarRoutes.MOON, rolls(0, 0, 0));
        h.assertTrue(carrier.minerals().equals(new Genome.Minerals(NONE, QUARTZ))
                && carrier.traits().stream().allMatch(p -> p.equals(new Pair(1, 5))), "Threshold uses both parents");
        var random = RandomSource.create(512);
        int fixed = 0;
        for (int i = 0; i < 1024; i++) {
            var child = LunarMutation.cross(carrier, carrier, Level.OVERWORLD, random);
            if (child.expressed() == QUARTZ) fixed++;
            for (var pair : child.traits())
                h.assertTrue((pair.low() == 1 || pair.low() == 5) && (pair.high() == 1 || pair.high() == 5),
                        "The Overworld cannot fill gaps between parental scores");
        }
        h.assertTrue(fixed > 200 && fixed < 310, "Carrier line can be fixed on Earth");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void lunarOnlyAndSingleAllele(GameTestHelper h) {
        var a = fixed(Crop.CANE, NONE, 3);
        var b = with(a, Trait.R, 3, 4);
        var rates = new LunarMutation(a, b);
        h.assertTrue(rates.triggerPercent() == 5 && rates.mineralPercent() == 2.5
                && new LunarMutation(b, a).triggerPercent() == 5, "Quarter score interpolation");
        for (var dim : java.util.List.of(Level.OVERWORLD, Level.NETHER, Level.END)) {
            var baseline = RandomSource.create(91);
            var actual = RandomSource.create(91);
            for (int i = 0; i < 256; i++)
                h.assertTrue(a.cross(b, baseline).equals(LunarMutation.cross(a, b, dim, actual)),
                        "Off-Moon inheritance must not consume extra rolls");
        }
        var ordinary = a.cross(a, rolls(0, 0, 0));
        h.assertTrue(ordinary.equals(LunarMutation.cross(a, a, LunarRoutes.MOON, rolls(400, 0, 0))), "Gate cutoff");
        for (int score = -5; score <= 5; score++) {
            var g = fixed(Crop.CANE, QUARTZ, score);
            var odds = new LunarMutation(g, g);
            h.assertTrue(odds.triggerPercent() > 0 && (score < 1 || odds.triggerPercent() == (1 << (score - 1)))
                    && odds.increasePercent() == 50 + 4*score, "R and S anchors");
            for (int sign : new int[]{-2, -1, 1, 2}) {
                var child = LunarMutation.cross(g, g, LunarRoutes.MOON, rolls(0, 79, sign > 0 ? 0 : 99, Math.abs(sign)));
                int changes = 0;
                for (var pair : child.traits()) {
                    if (pair.equals(new Pair(score, score))) continue;
                    changes++;
                    h.assertTrue(pair.equals(new Pair(score, score + sign)), "Only one inherited allele may change");
                }
                int expected = score + sign < -5 || score + sign > 5 ? 0 : 1;
                h.assertTrue(changes == expected && child.minerals().equals(g.minerals()), "Bounds or reroll");
            }
        }
        h.succeed();
    }
}
