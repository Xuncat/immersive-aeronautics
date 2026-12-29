package com.immersiveaeronautics.genetics;

import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

import static com.immersiveaeronautics.genetics.Genome.Trait.*;

/** Field harvests propagate a line. Both cultivation methods use the same production bonuses. */
public final class CropHarvest {
    private CropHarvest() {}

    public static Genome recorded(ItemStack seed) {
        var genome = seed.get(IADataComponents.GENOME);
        return genome != null && Genome.accepts(seed) ? genome : null;
    }

    // Each inherited allele contributes independently. A missing allele contributes zero.
    private static int steps(Genome genome, Genome.Trait trait) {
        return genome.traits().get(trait.ordinal()).sum();
    }

    public static float growth(Genome line, float base) {
        if (line == null) return base;
        float fertilizer = Math.max(0, base - 1) * steps(line, F) / 25f;
        return (base + fertilizer) * (1 + steps(line, G) / 25f);
    }

    public static int water(Genome line, int base) {
        return line == null ? base : Math.clamp(base - (long)base * steps(line, W) / 50, 1, Integer.MAX_VALUE);
    }

    public static int adjustment(Genome line, RandomSource random, Genome.Trait trait) {
        if (line == null) return 0;
        int sum = steps(line, trait);
        int bound = trait == Y ? 20 : 25;
        return sum != 0 && random.nextInt(bound) < Math.abs(sum) ? Integer.signum(sum) : 0;
    }

    private static Item ie(String id) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("immersiveengineering", id));
    }

    /** One fruit position per tree or per cloche batch. The expressed allele alone gets a roll. */
    public static Item oakFruit(Genome line, RandomSource random) {
        int units = 10 + steps(line, A);
        return switch (line.expressed()) {
            case GOLDEN_APPLE -> random.nextInt(20) < units ? Items.GOLDEN_APPLE : Items.APPLE;
            case ENCHANTED_APPLE -> random.nextInt(400) < units ? Items.ENCHANTED_GOLDEN_APPLE : Items.APPLE;
            case TOTEM -> random.nextInt(400) < units ? Items.TOTEM_OF_UNDYING : Items.APPLE;
            default -> Items.APPLE;
        };
    }

    public static void oakLeaves(List<ItemStack> drops, Genome line, boolean fruiting, RandomSource random) {
        // Shears and Silk Touch recover a leaf block, never a second fruit or a clone.
        for (var stack : drops) if (stack.is(Items.OAK_LEAVES)) return;
        drops.removeIf(s -> s.is(Items.APPLE));
        if (fruiting) {
            drops.add(new ItemStack(oakFruit(line, random)));
            int yield = adjustment(line, random, Y);
            if (yield > 0) drops.add(new ItemStack(Items.OAK_SAPLING));
            if (yield < 0) {
                for (var seed : drops) if (seed.is(Items.OAK_SAPLING)) {
                    seed.shrink(1);
                    break;
                }
                drops.removeIf(ItemStack::isEmpty);
            }
        }
        fieldHarvest(drops, line, false, random);
    }

    public static void fieldHarvest(List<ItemStack> drops, Genome line, boolean mature, RandomSource random) {
        for (var stack : drops)
            if (Genome.Crop.of(stack) == line.crop()) stack.set(IADataComponents.GENOME, line);
        if (mature) applyBonuses(drops, line, random);
    }

    /** Operate on private copies only. IE can share TagOutput instances across machines. */
    public static void applyBonuses(List<ItemStack> drops, Genome line, RandomSource random) {
        Item produce = switch (line.crop()) {
            case CANE -> Items.SUGAR_CANE;
            case HEMP -> ie("hemp_fiber");
            case OAK -> Items.OAK_LOG;
            case GLOW_BERRIES -> Items.GLOW_BERRIES;
        };
        ItemStack main = ItemStack.EMPTY;
        for (var stack : drops) if (stack.is(produce)) main = stack;
        if (main.isEmpty()) return;
        int change = adjustment(line, random, Y);
        if (change < 0) main.shrink(1);
        else if (change > 0 && main.getCount() < main.getMaxStackSize()) main.grow(1);
        if (main.isEmpty()) drops.removeIf(ItemStack::isEmpty);

        if (line.crop() == Genome.Crop.OAK) {
            for (int i = 0; i < drops.size(); i++) {
                if (!drops.get(i).is(Items.APPLE)) continue;
                drops.set(i, new ItemStack(oakFruit(line, random)));
                break;
            }
            return;
        }

        // One roll per productive harvest, independent of yield, Fortune and the number of seed drops.
        int units = 10 + steps(line, A);
        Item mineral = switch (line.expressed()) {
            case NONE, GOLDEN_APPLE, ENCHANTED_APPLE, TOTEM -> null;
            case GLOWSTONE -> random.nextInt(20) < units ? Items.GLOWSTONE_DUST : null;
            case APATITE -> random.nextInt(100) < units ? IAContent.DUST_APATITE.get() : null;
            case QUARTZ -> random.nextInt(100) < units ? Items.QUARTZ : null;
            case COPPER -> random.nextInt(20) < units ? ie("dust_copper") : null;
            case NICKEL -> random.nextInt(20) < units ? ie("dust_nickel") : null;
            case VANADIUM -> random.nextInt(200) < units ? IAContent.DUST_VANADIUM.get() : null;
        };
        if (mineral != null && mineral != Items.AIR) drops.add(new ItemStack(mineral));
    }
}
