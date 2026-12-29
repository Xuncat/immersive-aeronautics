package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.common.blocks.metal.ClocheBlockEntity;
import blusunrize.immersiveengineering.common.blocks.plant.HempBlock;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.CropHarvest;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.FieldCrops;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static com.immersiveaeronautics.genetics.Genome.Crop.*;
import static com.immersiveaeronautics.genetics.Genome.Mineral.*;
import static com.immersiveaeronautics.registry.IADataComponents.GENOME;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CropHarvestTests {
    private static ItemStack ie(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:" + id)));
    }

    private static ItemStack seed(Genome.Crop crop, Genome.Mineral left, Genome.Mineral right) {
        var seed = switch (crop) {
            case CANE -> new ItemStack(Items.SUGAR_CANE);
            case HEMP -> ie("seed");
            case OAK -> new ItemStack(Items.OAK_SAPLING);
            case GLOW_BERRIES -> new ItemStack(Items.GLOW_BERRIES);
        };
        seed.set(GENOME, new Genome(crop, 7, Collections.nCopies(7, new Genome.Pair(5, 5)), left, right));
        return seed;
    }

    @GameTest(template="empty")
    public static void harvestPhenotypes(GameTestHelper h) {
        var random = new LegacyRandomSource(42) {
            @Override public int nextInt(int bound) { return 0; }
        };
        var cane = seed(CANE, QUARTZ, QUARTZ);
        var line = cane.get(GENOME);
        h.assertTrue(Math.abs(CropHarvest.growth(line, 2) - 3.36f) < .001f
                && CropHarvest.water(line, 250) == 200, "Growth, fertilizer or water bonus");
        var drops = new ArrayList<>(List.of(cane));
        CropHarvest.fieldHarvest(drops, line, true, random);
        h.assertTrue(cane.getCount() == 2 && drops.size() == 2 && drops.getLast().is(Items.QUARTZ), "Cane harvest");
        for (var mineral : List.of(NONE, COPPER, NICKEL, VANADIUM)) {
            var seed = seed(HEMP, mineral, VANADIUM);
            drops = new ArrayList<>(List.of(ie("seed"), ie("hemp_fiber")));
            CropHarvest.fieldHarvest(drops, seed.get(GENOME), true, random);
            h.assertTrue(ItemStack.matches(drops.getFirst(), seed) && drops.get(1).getCount() == 2 && !drops.get(1).has(GENOME),
                    "Only fiber gets the extra yield");
            h.assertTrue(switch (mineral) {
                case NONE -> drops.size() == 2;
                case COPPER -> drops.getLast().is(ie("dust_copper").getItem());
                case NICKEL -> drops.getLast().is(ie("dust_nickel").getItem());
                case VANADIUM -> drops.getLast().is(IAContent.DUST_VANADIUM.get());
                default -> false;
            }, "Unexpected mineral for " + mineral + "/V");
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void harvestRates(GameTestHelper h) {
        // Sweep each random interval exactly once, including the first failing value.
        var random = new LegacyRandomSource(42) {
            int roll;
            @Override public int nextInt(int bound) { return roll % bound; }
        };
        for (int score : List.of(1, 3, 5)) {
            for (var mineral : List.of(QUARTZ, COPPER, NICKEL, VANADIUM)) {
                boolean cane = mineral == QUARTZ;
                var line = new Genome(cane ? CANE : HEMP, 7, Collections.nCopies(7, new Genome.Pair(score, score)), mineral, mineral);
                int extra = 0, ores = 0;
                for (random.roll = 0; random.roll < 400; random.roll++) {
                    var drops = new ArrayList<>(List.of(cane ? new ItemStack(Items.SUGAR_CANE) : ie("hemp_fiber")));
                    CropHarvest.fieldHarvest(drops, line, true, random);
                    extra += drops.getFirst().getCount() - 1;
                    ores += drops.size() - 1;
                }
                int perScore = switch (mineral) {
                    case QUARTZ -> 8;
                    case VANADIUM -> 4;
                    default -> 40;
                };
                h.assertTrue(extra == 40 * score && ores == perScore * (score + 5), "Harvest rates " + mineral + " " + score);
            }
        }
        h.succeed();
    }

    private static ClocheBlockEntity cloche(GameTestHelper h, int x, ItemStack seed) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(x, 1, 2));
        level.setBlockAndUpdate(pos, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:cloche")).defaultBlockState());
        var c = (ClocheBlockEntity)level.getBlockEntity(pos);
        c.getInventory().set(0, new ItemStack(seed.is(Items.SUGAR_CANE) ? Items.SAND : seed.is(Items.GLOW_BERRIES) ? Items.MOSS_BLOCK : Items.DIRT));
        c.getInventory().set(1, seed);
        c.tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE);
        return c;
    }

    private static void tick(ClocheBlockEntity c) {
        c.energyStorage.setStoredEnergy(c.energyStorage.getMaxEnergyStored());
        c.tickServer();
    }

    /** One simulated hour at 20 TPS. Supply power and empty the output every machine tick. */
    private static void measureHour(GameTestHelper h, ItemStack parent, Item product, int expected, int water, boolean fertilized) {
        var c = cloche(h, 1, parent.copy());
        var slots = c.getInventory();
        if (fertilized) slots.set(2, ie("fertilizer").copyWithCount(16));
        int energy = 0, used = 0, count = 0;
        for (int t = 0; t < 72_000; t++) {
            int before = c.tank.getFluidAmount();
            tick(c);
            used += before - c.tank.getFluidAmount();
            c.tank.fill(new FluidStack(Fluids.WATER, 300), EXECUTE);
            energy += c.energyStorage.getMaxEnergyStored() - c.energyStorage.getEnergyStored();
            for (int i = 3; i < 7; i++) {
                var stack = slots.get(i);
                if (stack.isEmpty()) continue;
                h.assertTrue(!stack.has(GENOME), "Cloche produced a clone");
                if (stack.is(product)) count += stack.getCount();
                slots.set(i, ItemStack.EMPTY);
            }
        }
        int doses = (fertilized ? 16 : 0) - slots.get(2).getCount();
        h.assertTrue(count == expected && used == water && energy == 71_999 * 8 && doses == (fertilized ? 12 : 0)
                        && ItemStack.matches(parent, slots.get(1)),
                product + " per hour: " + count + ", water " + used + ", FE " + energy + ", fertilizer " + doses);
    }

    @GameTest(template="empty")
    public static void clocheHourlyCopper(GameTestHelper h) {
        measureHour(h, seed(HEMP, COPPER, COPPER), ie("dust_copper").getItem(), 230, 2400, true);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheHourlyUnfertilizedCopper(GameTestHelper h) {
        measureHour(h, seed(HEMP, COPPER, COPPER), ie("dust_copper").getItem(), 125, 2400, false);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheHourlyGold(GameTestHelper h) {
        measureHour(h, seed(OAK, GOLDEN_APPLE, GOLDEN_APPLE), Items.GOLDEN_APPLE, 77, 2400, true);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheHourlyGlowstone(GameTestHelper h) {
        measureHour(h, seed(GLOW_BERRIES, GLOWSTONE, GLOWSTONE), Items.GLOWSTONE_DUST, 287, 2400, true);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheHourlyPlainOak(GameTestHelper h) {
        measureHour(h, new ItemStack(Items.OAK_SAPLING), Items.APPLE, 47, 3000, true);
        h.succeed();
    }

    private static int firstHarvest(ClocheBlockEntity c) {
        for (int i = 1; i <= 2500; i++) {
            tick(c);
            if (!c.getInventory().get(3).isEmpty()) return i;
        }
        return -1;
    }

    @GameTest(template="empty")
    public static void berryCloche(GameTestHelper h) {
        var plain = cloche(h, 1, new ItemStack(Items.GLOW_BERRIES));
        h.assertTrue(firstHarvest(plain) == 642 && ItemStack.matches(plain.getInventory().get(3),
                new ItemStack(Items.GLOW_BERRIES)), "IE moss recipe changed");
        var parent = seed(GLOW_BERRIES, GLOWSTONE, APATITE);
        var c = cloche(h, 3, parent.copy());
        var slots = c.getInventory();
        h.assertTrue(firstHarvest(c) == 460 && ItemStack.matches(parent, slots.get(1))
                && slots.get(3).is(Items.GLOW_BERRIES) && !slots.get(3).has(GENOME)
                && ItemStack.matches(slots.get(4), new ItemStack(Items.GLOWSTONE_DUST))
                && slots.get(5).isEmpty(), "Berry mother, anonymous fruit or glowstone");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void signedHarvest(GameTestHelper h) {
        var rng = new LegacyRandomSource(29) {
            int roll;
            @Override public int nextInt(int bound) { return roll % bound; }
        };
        for (int score : List.of(-5, -1, 0, 1, 5)) {
            var line = new Genome(GLOW_BERRIES, 8, Collections.nCopies(7, new Genome.Pair(score, score)), APATITE, APATITE);
            int berries = 0, dust = 0;
            for (rng.roll = 0; rng.roll < 100; rng.roll++) {
                var drops = new ArrayList<>(List.of(new ItemStack(Items.GLOW_BERRIES)));
                CropHarvest.applyBonuses(drops, line, rng);
                for (var stack : drops) {
                    h.assertTrue(!stack.isEmpty(), "Empty output can block the cloche");
                    if (stack.is(Items.GLOW_BERRIES)) berries += stack.getCount();
                    else if (stack.is(IAContent.DUST_APATITE.get())) dust += stack.getCount();
                    else h.fail("Unexpected berry byproduct " + stack);
                }
            }
            h.assertTrue(berries == 100 + score * 10 && dust == 10 + 2 * score
                    && CropHarvest.water(line, 250) == 250 - 10 * score
                    && Math.abs(CropHarvest.growth(line, 1) - (1 + .08f * score)) < .001,
                    "Signed harvest score " + score);
        }
        var cancel = new Genome(CANE, 0, Collections.nCopies(7, new Genome.Pair(-2, 2)), NONE, NONE);
        h.assertTrue(CropHarvest.growth(cancel, 1.6f) == 1.6f && CropHarvest.water(cancel, 250) == 250,
                "Opposite alleles did not cancel");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void negativeYieldDoesNotStall(GameTestHelper h) {
        var seed = new ItemStack(Items.GLOW_BERRIES);
        var pairs = new ArrayList<>(Collections.nCopies(7, new Genome.Pair(0, 0)));
        pairs.set(Genome.Trait.Y.ordinal(), new Genome.Pair(-5, -5));
        seed.set(GENOME, new Genome(GLOW_BERRIES, 3, pairs, NONE, NONE));
        var machine = cloche(h, 1, seed.copy());
        for (int i = 0; i < 642; i++) tick(machine);
        var tag = machine.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(!tag.contains("ia_harvest") && ItemStack.matches(seed, machine.getInventory().get(1))
                && machine.fertilizerAmount == 6000 - 641, "Yield loss stalled the IE cloche");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void berryVine(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 5, 2));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var berry = seed(GLOW_BERRIES, GLOWSTONE, APATITE);
        var roof = pos.above();
        level.setBlockAndUpdate(roof, Blocks.STONE.defaultBlockState());
        var hit = new BlockHitResult(roof.getCenter().add(0, -.5, 0), Direction.DOWN, roof, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, berry.copy(), hit);
        h.assertTrue(((BlockItem)berry.getItem()).place(context).consumesAction(), "Cannot plant vine");
        var head = level.getBlockState(pos).setValue(GrowingPlantHeadBlock.AGE, 1);
        level.setBlockAndUpdate(pos, head);
        head.randomTick(level, pos, new LegacyRandomSource(31) {
            @Override public double nextDouble() { return .12; }
        });
        h.assertTrue(level.getBlockState(pos).is(Blocks.CAVE_VINES_PLANT)
                && level.getBlockState(pos.below()).is(Blocks.CAVE_VINES), "G bonus or tip conversion failed");
        for (var p : List.of(pos, pos.below())) {
            var ripe = level.getBlockState(p).setValue(CaveVines.BERRIES, true);
            level.setBlockAndUpdate(p, ripe);
            var loot = Block.getDrops(ripe, level, p, null);
            h.assertTrue(loot.stream().anyMatch(s -> s.is(Items.GLOW_BERRIES) && berry.get(GENOME).equals(s.get(GENOME)))
                    && loot.stream().anyMatch(s -> s.is(Items.GLOWSTONE_DUST)), "Mined vine lost its line " + loot);
            CaveVines.use(player, ripe, level, p);
            CaveVines.use(player, level.getBlockState(p), level, p);
            h.assertTrue(!CaveVines.hasGlowBerries(level.getBlockState(p)), "Vine stayed ripe");
            int fruit = 0, powder = 0;
            for (var entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(1))) {
                var item = entity.getItem();
                if (item.is(Items.GLOW_BERRIES) && berry.get(GENOME).equals(item.get(GENOME))) fruit++;
                if (item.is(Items.GLOWSTONE_DUST)) powder += item.getCount();
                entity.discard();
            }
            h.assertTrue(fruit == 1 && powder == 1, "Picked vine " + fruit + " fruit stacks and " + powder + " dust");
        }
        level.removeBlock(pos.below(), false);
        h.assertTrue(level.getBlockState(pos).is(Blocks.CAVE_VINES) && FieldCrops.vineGrowth(level, pos, .1) > .13,
                "Shortened vine lost its line");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheKeepsParentOnly(GameTestHelper h) {
        var plain = cloche(h, 1, new ItemStack(Items.SUGAR_CANE));
        int time = firstHarvest(plain);
        var output = plain.getInventory().get(3);
        h.assertTrue(time == 562 && plain.tank.getFluidAmount() == 750 && output.is(Items.SUGAR_CANE)
                && output.getCount() == 1 && !output.has(GENOME), "Plain cane " + time + " ticks, " + plain.tank.getFluidAmount() + " mB");
        var seed = seed(CANE, NONE, QUARTZ);
        var improved = cloche(h, 3, seed.copy());
        int fast = firstHarvest(improved);
        h.assertTrue(fast >= 402 && fast <= 403 && improved.tank.getFluidAmount() == 800
                && ItemStack.matches(improved.getInventory().get(1), seed)
                && ItemStack.isSameItemSameComponents(improved.getInventory().get(3), output)
                && improved.getInventory().get(4).isEmpty(), "Carrier " + fast + " ticks, " + improved.tank.getFluidAmount() + " mB");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheFertilizerAndSeedChange(GameTestHelper h) {
        var plain = cloche(h, 1, new ItemStack(Items.SUGAR_CANE));
        plain.getInventory().set(2, ie("fertilizer"));
        int baseline = firstHarvest(plain);
        h.assertTrue(baseline >= 352 && baseline <= 353, "IE fertilizer baseline " + baseline);
        var improved = cloche(h, 3, seed(CANE, QUARTZ, QUARTZ));
        var slots = improved.getInventory();
        slots.set(2, ie("fertilizer"));
        int fast = firstHarvest(improved);
        h.assertTrue(fast == 220 && slots.get(2).isEmpty(), "Improved fertilizer " + fast);
        for (int i = 3; i < 7; i++) slots.set(i, new ItemStack(Items.COBBLESTONE, 64));
        for (int i = 0; i < 240; i++) tick(improved);
        slots.set(1, new ItemStack(Items.SUGAR_CANE));
        for (int i = 3; i < 7; i++) slots.set(i, ItemStack.EMPTY);
        h.assertTrue(firstHarvest(improved) == baseline - 1 && !slots.get(3).has(GENOME)
                && slots.get(3).getCount() == 1 && slots.get(4).isEmpty(), "Seed swap leaked a bonus or pending output");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheBackpressure(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess();
        var seed = seed(HEMP, COPPER, NICKEL);
        var c = cloche(h, 1, seed.copy());
        for (int i = 3; i < 7; i++) c.getInventory().set(i, new ItemStack(Items.COBBLESTONE, 64));
        for (int i = 0; i < 850; i++) tick(c);
        var saved = c.saveWithoutMetadata(lookup);
        h.assertTrue(saved.contains("ia_harvest"), "Blocked harvest was lost");
        var loaded = cloche(h, 3, seed.copy());
        loaded.loadWithComponents(saved, lookup);
        for (int i = 0; i < 20; i++) tick(loaded);
        h.assertTrue(saved.get("ia_harvest").equals(loaded.saveWithoutMetadata(lookup).get("ia_harvest")), "Blocked reroll");
        var slots = loaded.getInventory();
        for (int i = 3; i < 7; i++) slots.set(i, ItemStack.EMPTY);
        tick(loaded);
        var outputs = slots.subList(3, 7);
        h.assertTrue(outputs.stream().anyMatch(s -> s.is(ie("hemp_fiber").getItem()) && !s.has(GENOME))
                && outputs.stream().anyMatch(s -> s.is(ie("dust_copper").getItem()) && s.getCount() == 1)
                && ItemStack.matches(slots.get(1), seed)
                && outputs.stream().noneMatch(s -> s.has(GENOME))
                && !loaded.saveWithoutMetadata(lookup).contains("ia_harvest"), "Incomplete or duplicated harvest");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheLegacySeedAndNextBatch(GameTestHelper h) {
        var lookup = h.getLevel().registryAccess();
        var parent = seed(HEMP, NICKEL, VANADIUM);
        var c = cloche(h, 1, parent.copy());
        var slots = c.getInventory();
        for (int i = 3; i < 7; i++) slots.set(i, new ItemStack(Items.COBBLESTONE, 64));
        for (int i = 0; i < 650; i++) tick(c);
        var saved = c.saveWithoutMetadata(lookup);
        h.assertTrue(saved.contains("ia_harvest"), "Expected pending hemp harvest");
        // Model an old, already rolled harvest with a guaranteed recorded seed.
        saved.put("ia_harvest", ItemStack.CODEC.listOf().encodeStart(
                lookup.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                List.of(ie("hemp_fiber"), parent, ie("dust_nickel"))).getOrThrow());
        c.loadWithComponents(saved, lookup);
        for (int i = 3; i < 7; i++) slots.set(i, ItemStack.EMPTY);
        tick(c);
        h.assertTrue(ItemStack.matches(parent, slots.get(1)) && ItemStack.matches(ie("seed"), slots.get(4))
                && ItemStack.matches(ie("dust_nickel"), slots.get(5)), "Legacy seed or parent changed incorrectly");
        for (int i = 3; i < 7; i++) slots.set(i, ItemStack.EMPTY);
        int elapsed = firstHarvest(c);
        h.assertTrue(elapsed == 573 && ItemStack.matches(parent, slots.get(1))
                && slots.subList(3, 7).stream().noneMatch(s -> s.has(GENOME))
                && slots.subList(3, 7).stream().anyMatch(s -> s.is(ie("dust_nickel").getItem())),
                "Parent lost its bonuses after unloading " + elapsed);
        h.succeed();
    }

    private static void plant(GameTestHelper h, BlockPos pos, ItemStack seed) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var soil = pos.below();
        var hit = new BlockHitResult(soil.getCenter().add(0, .5, 0), Direction.UP, soil, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, seed.copy(), hit);
        h.assertTrue(((BlockItem)seed.getItem()).place(context).consumesAction(), "Failed to plant " + seed);
    }

    @GameTest(template="empty")
    public static void oakFruitRates(GameTestHelper h) {
        var rng = new LegacyRandomSource(5) {
            int roll;
            @Override public int nextInt(int bound) { return roll % bound; }
        };
        for (var allele : List.of(NONE, GOLDEN_APPLE, ENCHANTED_APPLE, TOTEM)) {
            for (int score : List.of(1, 3, 5)) {
                var line = new Genome(OAK, 3, Collections.nCopies(7, new Genome.Pair(score, score)), allele, TOTEM);
                int rare = 0;
                for (rng.roll = 0; rng.roll < 400; rng.roll++) {
                    var result = CropHarvest.oakFruit(line, rng);
                    if (result == Items.APPLE) continue;
                    rare++;
                    h.assertTrue(result == switch (allele) {
                        case GOLDEN_APPLE -> Items.GOLDEN_APPLE;
                        case ENCHANTED_APPLE -> Items.ENCHANTED_GOLDEN_APPLE;
                        case TOTEM -> Items.TOTEM_OF_UNDYING;
                        default -> Items.AIR;
                    }, "Recessive fruit leaked " + allele);
                }
                int expected = allele == NONE ? 0 : (score + 5) * (allele == GOLDEN_APPLE ? 40 : 2);
                h.assertTrue(rare == expected, "Oak fruit odds " + allele + " " + score + " " + rare);
            }
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void clocheOak(GameTestHelper h) {
        var plain = cloche(h, 1, new ItemStack(Items.OAK_SAPLING));
        int base = firstHarvest(plain);
        var normal = plain.getInventory();
        h.assertTrue(base == 2402 && ItemStack.matches(normal.get(3), new ItemStack(Items.OAK_LOG, 4))
                && ItemStack.matches(normal.get(4), new ItemStack(Items.OAK_SAPLING))
                && ItemStack.matches(normal.get(5), new ItemStack(Items.APPLE)) && normal.get(6).isEmpty(),
                "Plain oak recipe " + base + " " + normal);
        var parent = seed(OAK, GOLDEN_APPLE, ENCHANTED_APPLE);
        var c = cloche(h, 3, parent.copy());
        int fast = firstHarvest(c);
        var out = c.getInventory();
        h.assertTrue(fast == 1717 && c.tank.getFluidAmount() == 800 && ItemStack.matches(parent, out.get(1))
                && out.get(3).is(Items.OAK_LOG) && out.get(3).getCount() >= 4 && out.get(3).getCount() <= 5
                && ItemStack.matches(out.get(4), new ItemStack(Items.OAK_SAPLING))
                && ItemStack.matches(out.get(5), new ItemStack(Items.GOLDEN_APPLE)) && out.get(6).isEmpty(),
                "Cloche fruit replacement " + fast + " " + out);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void oakField(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 18, 2));
        var parent = seed(OAK, GOLDEN_APPLE, TOTEM);
        level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
        plant(h, pos, parent);
        var sapling = (SaplingBlock)Blocks.OAK_SAPLING;
        var ready = sapling.defaultBlockState().setValue(SaplingBlock.STAGE, 1);
        level.setBlockAndUpdate(pos, ready);
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        sapling.advanceTree(level, pos, ready, new LegacyRandomSource(42));
        h.assertTrue(level.getBlockState(pos).is(sapling)
                && ItemStack.matches(Block.getDrops(ready, level, pos, null).getFirst(), parent), "Blocked oak lost pedigree");
        level.removeBlock(pos.above(), false);
        var unrelated = pos.offset(3, 4, 3);
        level.setBlockAndUpdate(unrelated, Blocks.OAK_LEAVES.defaultBlockState());
        sapling.performBonemeal(level, new LegacyRandomSource(42), pos, ready);
        h.assertTrue(level.getBlockState(pos).is(Blocks.OAK_LOG), "Tree did not grow");
        int fruits = 0, leaves = 0;
        for (var leaf : BlockPos.betweenClosed(pos.offset(-3, 1, -3), pos.offset(3, 10, 3))) {
            var state = level.getBlockState(leaf);
            if (!state.is(Blocks.OAK_LEAVES)) continue;
            var seeds = new ArrayList<>(List.of(new ItemStack(Items.OAK_SAPLING)));
            FieldCrops.drops(level, leaf, state, seeds);
            if (leaf.equals(unrelated)) {
                h.assertTrue(!seeds.getFirst().has(GENOME), "Neighbour canopy inherited an unrelated line");
                continue;
            }
            h.assertTrue(ItemStack.matches(parent, seeds.getFirst()), "Missing leaf pedigree " + leaf);
            var sheared = Block.getDrops(state, level, leaf, null, null, new ItemStack(Items.SHEARS));
            h.assertTrue(sheared.size() == 1 && sheared.getFirst().is(Items.OAK_LEAVES), "Shears created fruit");
            boolean mine = ++leaves % 2 == 0;
            if (mine) level.removeBlock(leaf, false);
            for (var stack : Block.getDrops(state, level, leaf, null)) {
                if (stack.is(Items.GOLDEN_APPLE)) fruits += stack.getCount();
                h.assertTrue(!stack.is(Items.APPLE) && !stack.is(Items.TOTEM_OF_UNDYING), "Unexpected fruit");
                if (stack.is(Items.OAK_SAPLING)) h.assertTrue(parent.get(GENOME).equals(stack.get(GENOME)), "Bad seed");
            }
            if (!mine) level.removeBlock(leaf, false);
        }
        h.assertTrue(leaves > 10 && fruits == 1, "Expected one fruit per tree, got " + fruits + " on " + leaves + " leaves");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void oakDecayAfterSave(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 40, 2));
        var parent = seed(OAK, GOLDEN_APPLE, GOLDEN_APPLE);
        level.setBlockAndUpdate(pos.below(), Blocks.DIRT.defaultBlockState());
        plant(h, pos, parent);
        var sapling = (SaplingBlock)Blocks.OAK_SAPLING;
        var random = new LegacyRandomSource(72);
        for (int i = 0; i < 2; i++) sapling.advanceTree(level, pos, level.getBlockState(pos), random);
        var chunks = new java.util.HashSet<net.minecraft.world.level.chunk.LevelChunk>();
        var leaves = new ArrayList<BlockPos>();
        for (var p : BlockPos.betweenClosed(pos.offset(-3, 0, -3), pos.offset(3, 12, 3))) {
            if (level.getBlockState(p).is(Blocks.OAK_LOG)) level.removeBlock(p, false);
            if (level.getBlockState(p).is(Blocks.OAK_LEAVES)) {
                chunks.add(level.getChunkAt(p));
                leaves.add(p.immutable());
            }
        }
        for (var chunk : chunks) {
            var tag = chunk.writeAttachmentsToNBT(level.registryAccess());
            h.assertTrue(tag != null && tag.contains("immersive_aeronautics:field_crops"), "Missing canopy attachment");
            chunk.readAttachmentsFromNBT(level.registryAccess(), tag);
        }
        for (var p : leaves) {
            var decaying = level.getBlockState(p).setValue(LeavesBlock.DISTANCE, 7);
            level.setBlock(p, decaying, 2);
            decaying.randomTick(level, p, random);
        }
        int fruits = 0;
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4, 14, 4))) {
            var stack = entity.getItem();
            if (stack.is(Items.GOLDEN_APPLE)) fruits += stack.getCount();
            if (stack.is(Items.OAK_SAPLING)) h.assertTrue(parent.get(GENOME).equals(stack.get(GENOME)), "Decay lost pedigree");
            h.assertTrue(!stack.is(Items.APPLE), "Unexpected extra apple after decay");
            entity.discard();
        }
        h.assertTrue(fruits == 1, "Expected one golden apple after decay, got " + fruits);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fieldCane(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.SAND.defaultBlockState());
        level.setBlockAndUpdate(pos.below().east(), Blocks.WATER.defaultBlockState());
        var cane = seed(CANE, QUARTZ, QUARTZ);
        plant(h, pos, cane);
        var ripe = level.getBlockState(pos).setValue(SugarCaneBlock.AGE, 15);
        level.setBlockAndUpdate(pos, ripe);
        ripe.randomTick(level, pos, level.random);
        var chunk = level.getChunkAt(pos);
        var tag = chunk.writeAttachmentsToNBT(level.registryAccess());
        h.assertTrue(tag != null && tag.contains("immersive_aeronautics:field_crops"), "No saved plants");
        chunk.readAttachmentsFromNBT(level.registryAccess(), tag);
        var top = level.getBlockState(pos.above());
        level.removeBlock(pos.above(), false);
        var drops = Block.getDrops(top, level, pos.above(), null);
        h.assertTrue(!drops.isEmpty() && cane.get(GENOME).equals(drops.getFirst().get(GENOME)), "Cut cane lost its line");
        var root = Block.getDrops(level.getBlockState(pos), level, pos, null);
        h.assertTrue(root.size() == 1 && ItemStack.matches(root.getFirst(), cane), "Replant exploit");
        level.removeBlock(pos, false);
        plant(h, pos, new ItemStack(Items.SUGAR_CANE));
        h.assertTrue(!Block.getDrops(level.getBlockState(pos), level, pos, null).getFirst().has(GENOME), "Stale cane record");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fieldHemp(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.FARMLAND.defaultBlockState());
        var seed = seed(HEMP, NICKEL, VANADIUM);
        plant(h, pos, seed);
        var hemp = (HempBlock)level.getBlockState(pos).getBlock();
        var immature = Block.getDrops(level.getBlockState(pos), level, pos, null);
        h.assertTrue(immature.size() == 1 && ItemStack.matches(immature.getFirst(), seed), "Immature hemp");
        for (int i = 0; i < 4 && level.isEmptyBlock(pos.above()); i++)
            hemp.growCrops(level, pos, level.getBlockState(pos));
        for (var p : List.of(pos.above(), pos)) {
            var drops = Block.getDrops(level.getBlockState(p), level, p, null);
            h.assertTrue(drops.stream().anyMatch(s -> s.is(ie("dust_nickel").getItem()))
                    && drops.stream().anyMatch(s -> s.is(seed.getItem()))
                    && drops.stream().filter(s -> s.is(seed.getItem())).allMatch(s -> seed.get(GENOME).equals(s.get(GENOME))),
                    "Wrong hemp drops " + level.getBlockState(p) + " " + drops);
        }
        h.succeed();
    }
}
