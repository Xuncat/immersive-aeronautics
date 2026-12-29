package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Crop;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import com.immersiveaeronautics.genetics.Genome.Trait;
import com.immersiveaeronautics.genetics.LunarMutation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;

import static com.immersiveaeronautics.genetics.Genome.Crop.*;
import static com.immersiveaeronautics.genetics.Genome.Mineral.*;
import static com.immersiveaeronautics.genetics.Genome.Trait.*;

/** Timings measure occupied machine ticks. Field propagation, travel and sorting have no time cost here. */
@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BreedingBalance {
    private static final int RUNS = 2048;
    private record Goal(Trait trait, int minimum) {
        int copies(Genome g) {
            var p = g.traits().get(trait.ordinal());
            return (p.low() >= minimum ? 1 : 0) + (p.high() >= minimum ? 1 : 0);
        }
    }

    private static final class Trial {
        final RandomSource rng;
        int paper, home, moon;
        Trial(RandomSource rng) { this.rng = rng; }

        Genome cross(Genome a, Genome b) {
            if (++home > 10_000) throw new IllegalStateException("Selection stalled");
            return a.cross(b, rng);
        }

        // Use identical field-grown copies. Keep only strict improvements that preserve every target.
        Genome select(Genome parent, List<Goal> goals) {
            int missing = missing(parent, goals);
            if (missing < 0) throw new IllegalStateException("Lost a donor");
            while (missing > 0) {
                var child = cross(parent, parent);
                int next = missing(child, goals);
                if (next >= 0 && next < missing) {
                    parent = child;
                    missing = next;
                }
            }
            return parent;
        }

        int missing(Genome g, List<Goal> goals) {
            int missing = 0;
            for (var goal : goals) {
                int n = goal.copies(g);
                if (n == 0) return -1;
                missing += 2 - n;
            }
            return missing;
        }

        Genome prepare(Crop crop, List<Goal> goals) {
            var donors = new EnumMap<Trait, Genome>(Trait.class);
            while (donors.size() < goals.size()) {
                if (++paper > 10_000) throw new IllegalStateException("No founder");
                var g = Genome.founder(crop, rng);
                for (var goal : goals)
                    if (goal.copies(g) > 0) donors.putIfAbsent(goal.trait, g);
            }
            Genome line = null;
            for (int i = 0; i < goals.size(); i++) {
                var goal = goals.get(i);
                if (line != null && goal.copies(line) == 2) continue;
                var donor = select(donors.get(goal.trait), List.of(goal));
                line = line == null ? donor : select(cross(line, donor), goals.subList(0, i + 1));
            }
            return line;
        }

        Genome unlock(Genome parent, Mineral target) {
            if (new LunarMutation(parent, parent).percent(target) <= 0)
                throw new IllegalStateException("Unreachable " + target);
            while (++moon <= 100_000) {
                var carrier = LunarMutation.cross(parent, parent, LunarRoutes.MOON, rng);
                var allele = carrier.other();
                // The two hidden oak alleles look alike. Test either one until it expresses.
                if (allele != target && !(parent.expressed() == GOLDEN_APPLE && allele != GOLDEN_APPLE)) continue;
                Genome child;
                do {
                    child = cross(carrier, carrier);
                } while (child.expressed() != allele);
                if (allele == target && child.other() == target) return child;
            }
            throw new IllegalStateException("No carrier " + target);
        }
    }

    private static String stats(int[] values) {
        Arrays.sort(values);
        return values[RUNS / 2 - 1] + "/" + values[(int)Math.ceil(RUNS * 0.9) - 1];
    }

    private static void sample(Crop crop, Mineral target, Mineral prerequisite, Goal... goals) {
        var rng = RandomSource.create(0x5eedL + target.ordinal());
        int[] paper = new int[RUNS], home = new int[RUNS], moon = new int[RUNS], total = new int[RUNS];
        int within64 = 0;
        for (int i = 0; i < RUNS; i++) {
            var trial = new Trial(rng);
            var line = trial.prepare(crop, List.of(goals));
            if (prerequisite != NONE) line = trial.unlock(line, prerequisite);
            trial.unlock(line, target);
            paper[i] = trial.paper;
            if (paper[i] <= 64) within64++;
            home[i] = trial.home;
            moon[i] = trial.moon;
            total[i] = trial.home + trial.moon;
        }
        System.out.println("BALANCE " + target + " R>=" + goals[goals.length - 1].minimum + " n=" + RUNS + " within64=" + within64
                + " p50/p90 paper=" + stats(paper) + " home=" + stats(home)
                + " moon=" + stats(moon) + " total=" + stats(total));
    }

    @GameTest(template="empty")
    public static void sampleBreedingCosts(GameTestHelper h) {
        for (int minimum = 3; minimum <= 5; minimum++) sampleRoutes(new Goal(R, minimum));
        h.succeed();
    }

    private static void sampleRoutes(Goal r) {
        sample(CANE, QUARTZ, NONE, new Goal(G, 3), new Goal(W, 2), r);
        sample(HEMP, COPPER, NONE, new Goal(A, 3), r);
        sample(HEMP, NICKEL, NONE, new Goal(A, 4), new Goal(Y, 4), r);
        sample(HEMP, VANADIUM, NICKEL, new Goal(A, 4), new Goal(Y, 4), new Goal(S, 4), r);
        sample(GLOW_BERRIES, GLOWSTONE, NONE, new Goal(A, 2), new Goal(Y, 2), r);
        sample(GLOW_BERRIES, APATITE, GLOWSTONE, new Goal(A, 4), new Goal(Y, 2), new Goal(S, 4), r);
        sample(OAK, GOLDEN_APPLE, NONE, new Goal(A, 3), new Goal(Y, 3), r);
        sample(OAK, ENCHANTED_APPLE, GOLDEN_APPLE, new Goal(A, 5), new Goal(Y, 4), r);
        sample(OAK, TOTEM, GOLDEN_APPLE, new Goal(S, 5), new Goal(G, 4), new Goal(A, 3), new Goal(Y, 3), r);
    }
}
