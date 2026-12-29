package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.BucketWheelLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.ExcavatorLogic;
import blusunrize.immersiveengineering.common.register.IEBlocks;
import blusunrize.immersiveengineering.common.register.IEDataComponents;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.CoreReadings;
import com.immersiveaeronautics.excavator.Kreep;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.excavator.VeinRules;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.datafixers.util.Pair;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.synth.PerlinSimplexNoise;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ExcavatorTests {
    private static final ResourceLocation ICE = ResourceLocation.parse("immersive_aeronautics:mineral/ia_water_ice");

    @GameTest(template="empty")
    public static void waterIceDepositInLunarMaria(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BlockPos.ZERO);
        var vein = new MineralVein(new ColumnPos(pos.getX(), pos.getZ()), ICE, 32);
        var mix = vein.getMineral(level);
        h.assertTrue(mix != null && mix.weight == 6 && mix.failChance == 0.1f, "lunar water ice deposit");
        h.assertTrue(mix.outputs.size() == 2 && mix.outputs.getFirst().stack().get().is(IAContent.WATER_ICE.get().asItem())
                && mix.outputs.getFirst().chance() == 0.1f
                && mix.outputs.getLast().stack().get().is(IAContent.REGOLITH.get().asItem())
                && mix.outputs.getLast().chance() == 0.9f, "ice blocks and regolith");
        h.assertTrue(mix.spoils.size() == 1 && mix.getRandomSpoil(new java.util.Random(0)).is(IAContent.REGOLITH.get().asItem()),
                "only regolith as spoil");
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        var selected = biomes.holders().filter(mix::validBiome).map(b -> b.key().location()).toList();
        h.assertTrue(selected.equals(List.of(ResourceLocation.parse("immersive_aeronautics:lunar_mare"))),
                "only lunar maria host water ice veins");
        var drill = (SampleDrillBlockEntity)IEBlocks.MetalDevices.SAMPLE_DRILL.get()
                .newBlockEntity(pos, IEBlocks.MetalDevices.SAMPLE_DRILL.defaultBlockState());
        drill.setLevel(level);
        vein.setDepletion(19);
        var info = new MineralWorldInfo(List.of(Pair.of(vein, 100)));
        var sample = drill.createCoreSample(info);
        var reading = sample.get(IADataComponents.CORE_READINGS).getFirst();
        h.assertTrue(sample.get(IEDataComponents.CORESAMPLE).veins().getFirst().mineral().equals(ICE)
                && reading.composition().isEmpty() && reading.remaining() == VeinRules.size(vein).capacity() - 19,
                "ice sample reports reserves without a KREEP assay");
        h.succeed();
    }

    private static MineralVein vein(int x, int z) {
        return new MineralVein(new ColumnPos(x, z), ResourceLocation.parse("immersiveengineering:mineral/ancient_seabed"), 32);
    }

    @GameTest(template="empty")
    public static void sizesPersistAndRespectLimits(GameTestHelper h) {
        h.assertTrue(VeinRules.enabled(), "finite server rule active");
        var counts = new int[4];
        var limits = new int[]{1920,3840,5760,7680};
        for (int i = 0; i < 10000; ++i) {
            var vein = vein(-12345 + i * 64, 100);
            var size = VeinRules.size(vein);
            if (counts[size.ordinal()]++ > 0) continue;
            int limit = limits[size.ordinal()];
            h.assertTrue(size.capacity() == limit, "default capacity " + size);
            vein.setDepletion(limit - 1);
            var loaded = MineralVein.readFromNBT(vein.writeToNBT());
            h.assertTrue(VeinRules.size(loaded) == size && !loaded.isDepleted() && VeinRules.remaining(loaded) == 1, "size and usage survive saving");
            loaded.deplete();
            loaded.deplete();
            h.assertTrue(loaded.isDepleted() && loaded.getDepletion() == limit, "depletion capped at " + limit);
        }
        int[] expected = {2000,5500,2000,500};
        for (int i = 0; i < 4; ++i) h.assertTrue(Math.abs(counts[i] - expected[i]) < 175, "size distribution " + counts[i]);
        h.succeed();
    }

    @GameTest(template="empty")
    public static void waterIceSizesAndSavedTiers(GameTestHelper h) {
        int[] counts = new int[4];
        for (int i = 0; i < 10000; ++i) {
            var vein = new MineralVein(new ColumnPos(-12345 + i * 64, 100), ICE, 32);
            counts[VeinRules.size(vein).ordinal()]++;
        }
        int[] expected = {7000, 2000, 800, 200};
        for (int i = 0; i < counts.length; ++i)
            h.assertTrue(Math.abs(counts[i] - expected[i]) < 5 * Math.sqrt(expected[i] * (1 - expected[i] / 10000.0)),
                    "water ice size " + i + " count " + counts[i]);

        // Simulate a saved tier different from the current roll at this location.
        var vein = new MineralVein(new ColumnPos(37, 81), ICE, 32);
        var saved = VeinRules.size(vein) == VeinRules.Size.SMALL ? VeinRules.Size.GIANT : VeinRules.Size.SMALL;
        ((VeinRules.Sized)vein).ia$restoreSize(saved);
        vein.setDepletion(42);
        var loaded = MineralVein.readFromNBT(vein.writeToNBT());
        h.assertTrue(VeinRules.size(loaded) == saved && VeinRules.remaining(loaded) == saved.capacity() - 42,
                "saved water ice size and depletion override new weights");
        VeinRules.refill(List.of(loaded));
        h.assertTrue(VeinRules.remaining(loaded) == saved.capacity(), "refill retains saved water ice size");
        h.succeed();
    }

    @GameTest(template="empty", batch="ia_excavator")
    public static void initialLossScalesToTier(GameTestHelper h) {
        var level = h.getLevel();
        var all = ExcavatorHandler.getMineralVeinList();
        var random = new LegacyRandomSource(33) {
            @Override public double nextDouble() { return 0.75; }
        };
        synchronized (all) {
            var veins = all.get(level.dimension());
            var before = new HashSet<>(veins);
            double threshold = ExcavatorHandler.mineralNoiseThreshold;
            var noise = ExcavatorHandler.noiseGenerator;
            try {
                // The flat test dimension doesn't run IE's vein placement feature.
                ExcavatorHandler.noiseGenerator = new PerlinSimplexNoise(new LegacyRandomSource(1309L), List.of(0));
                ExcavatorHandler.mineralNoiseThreshold = 0;
                for (int i = 0; i < 10 && veins.size() == before.size(); i++)
                    ExcavatorHandler.generatePotentialVein(level, level, new ChunkPos(450 + 12 * i, 570), random);
                var vein = veins.stream().filter(v -> !before.contains(v)).findFirst().orElseThrow();
                int capacity = VeinRules.size(vein).capacity();
                h.assertTrue(vein.getDepletion() == (int)(capacity * (0.75 * ExcavatorHandler.initialVeinDepletion))
                        && vein.getDepletion() > 0, "IE worldgen initial loss uses tier capacity");
            } finally {
                ExcavatorHandler.mineralNoiseThreshold = threshold;
                ExcavatorHandler.noiseGenerator = noise;
                veins.removeIf(v -> !before.contains(v));
                ExcavatorHandler.resetCache();
            }
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void calendarAndMixedVeins(GameTestHelper h) {
        var first = vein(12,34);
        var second = vein(13,35);
        var veins = List.of(first, second);
        var info = new MineralWorldInfo(List.of(Pair.of(first,1), Pair.of(second,1)));
        first.setDepletion(VeinRules.size(first).capacity());
        second.setDepletion(10);
        h.assertTrue(!VeinRules.exhausted(info) && VeinRules.comparator(info) > 0, "a second vein keeps the wheel running");
        second.setDepletion(VeinRules.size(second).capacity());
        h.assertTrue(VeinRules.exhausted(info) && VeinRules.comparator(info) == 0, "both empty");
        h.assertTrue(VeinRules.period() == 168000 && !VeinRules.due(0) && !VeinRules.due(167999), "no early reset");
        h.assertTrue(VeinRules.due(168000) && VeinRules.due(336000) && !VeinRules.due(168001), "exact global boundaries");
        h.assertTrue(VeinRules.refill(veins) && VeinRules.comparator(info) == 15 && !VeinRules.exhausted(info), "recharged");
        second.setDepletion(9);
        h.assertTrue(VeinRules.refill(veins) && second.getDepletion() == 0 && !VeinRules.refill(veins), "unused stock never stacks");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void drillMeasuresAndRefreshesStock(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(BlockPos.ZERO);
        var drill = (SampleDrillBlockEntity)IEBlocks.MetalDevices.SAMPLE_DRILL.get()
                .newBlockEntity(pos, IEBlocks.MetalDevices.SAMPLE_DRILL.defaultBlockState());
        drill.setLevel(level);
        var vein = vein(pos.getX(),pos.getZ());
        var info = new MineralWorldInfo(List.of(Pair.of(vein,100)));
        vein.setDepletion(17);
        var sample = drill.createCoreSample(info);
        var copy = ItemStack.parseOptional(level.registryAccess(), (net.minecraft.nbt.CompoundTag)sample.save(level.registryAccess()));
        var data = copy.get(IEDataComponents.CORESAMPLE);
        var readings = copy.get(IADataComponents.CORE_READINGS);
        h.assertTrue(readings != null && readings.size() == 1 && readings.getFirst().remaining() == VeinRules.size(vein).capacity() - 17, "drill reading persisted");
        var lines = new ArrayList<Component>();
        h.assertTrue(CoreReadings.append(copy, data, lines, ChatFormatting.GRAY, level, true)
                && lines.stream().anyMatch(c -> c.getString().contains("vein.refill") || c.getString().contains("Refill")), "renewal shown");
        VeinRules.refill(List.of(vein));
        CoreReadings.update(copy, info, level);
        h.assertTrue(copy.get(IADataComponents.CORE_READINGS).getFirst().remaining() == VeinRules.size(vein).capacity()
                && data.veins().getFirst().depletion() == 17, "new stock without overwriting the original sample");
        h.succeed();
    }

    private static TemplateMultiblock template(String name) {
        return (TemplateMultiblock)MultiblockHandler.getMultiblocks().stream()
                .filter(m -> m.getUniqueName().getPath().equals("multiblocks/" + name) || m.getUniqueName().getPath().equals(name))
                .findFirst().orElseThrow(() -> new AssertionError(name));
    }

    private static void place(GameTestHelper h, TemplateMultiblock template, BlockPos trigger, Rotation rotation) {
        for (var part : template.getStructure(h.getLevel())) {
            var pos = trigger.offset(part.pos().subtract(template.getTriggerOffset()).rotate(rotation));
            h.getLevel().setBlock(pos, part.state().rotate(rotation), Block.UPDATE_ALL);
        }
    }

    @SuppressWarnings("unchecked")
    @GameTest(template="line_lab", batch="ia_excavator")
    public static void actualExcavatorStopsAndRestarts(GameTestHelper h) {
        var level = h.getLevel();
        var trigger = h.absolutePos(new BlockPos(10, 8, 12));
        var center = trigger.north(4);
        var body = template("excavator");
        place(h, body, trigger, Rotation.NONE);
        place(h, template("bucket_wheel"), center, Rotation.COUNTERCLOCKWISE_90);
        h.assertTrue(body.createStructure(level, trigger, Direction.SOUTH, h.makeMockPlayer(GameType.SURVIVAL)), "form IE excavator");
        var master = (IMultiblockBE<ExcavatorLogic.State>)level.getBlockEntity(trigger);
        var context = master.getHelper().getContext();
        var wheel = (IMultiblockBE<BucketWheelLogic.State>)level.getBlockEntity(center);
        h.assertTrue(wheel != null && wheel.getHelper().getState() instanceof BucketWheelLogic.State, "form IE bucket wheel");
        var vein = vein(center.getX(),center.getZ());
        var all = ExcavatorHandler.getMineralVeinList();
        synchronized (all) {
            var existing = ExcavatorHandler.getMineralWorldInfo(level,center).getAllVeins().stream().map(Pair::getFirst).toList();
            all.get(level.dimension()).removeAll(existing);
            ExcavatorHandler.addVein(level.dimension(),vein);
            try {
                exercise(h,context,wheel.getHelper().getState(),vein);
                all.remove(level.dimension(),vein);
                vein = new MineralVein(vein.getPos(), Kreep.MINERAL, 32);
                ExcavatorHandler.addVein(level.dimension(),vein);
                mineKreep(h,context,wheel.getHelper().getState(),vein);
                all.remove(level.dimension(),vein);
                vein = new MineralVein(vein.getPos(), ICE, 32);
                ExcavatorHandler.addVein(level.dimension(),vein);
                mineIce(h,context,wheel.getHelper().getState(),vein);
            } finally {
                all.remove(level.dimension(),vein);
                all.putAll(level.dimension(),existing);
                ExcavatorHandler.resetCache();
            }
        }
        h.succeed();
    }

    private static void mineIce(GameTestHelper h, IMultiblockContext<ExcavatorLogic.State> context,
                                BucketWheelLogic.State wheel, MineralVein vein) {
        var logic = new ExcavatorLogic();
        // At 9% per dig a 64-bucket run can miss all the ice.
        final int digs = 256;
        int ice = 0;
        for (int i = 0; i < digs; ++i) {
            wheel.digStacks.set(5, ItemStack.EMPTY);
            wheel.rotation = 42;
            context.getState().getEnergy().receiveEnergy(100000, false);
            logic.tickServer(context);
            var stack = wheel.digStacks.get(5);
            if (stack.is(IAContent.WATER_ICE.get().asItem())) ++ice;
            else h.assertTrue(stack.is(IAContent.REGOLITH.get().asItem()), "other buckets contain regolith");
            h.assertTrue(!stack.has(IADataComponents.RARE_EARTHS), "no inherited KREEP components");
        }
        h.assertTrue(ice > 0 && ice < digs && vein.getDepletion() == digs, "both products draw from the same stock");
        h.assertTrue(VeinRules.refill(List.of(vein)) && vein.getDepletion() == 0, "ice stock refills");
    }

    private static void mineKreep(GameTestHelper h, IMultiblockContext<ExcavatorLogic.State> context,
                                  BucketWheelLogic.State wheel, MineralVein vein) {
        var logic = new ExcavatorLogic();
        var level = h.getLevel();
        var first = ItemStack.EMPTY;
        for (int i = 0; i < 32; ++i) {
            wheel.digStacks.set(5, ItemStack.EMPTY);
            wheel.rotation = 42;
            context.getState().getEnergy().receiveEnergy(100000, false);
            logic.tickServer(context);
            var stack = wheel.digStacks.get(5);
            if (!stack.is(IAContent.KREEP_ORE.get())) {
                h.assertTrue(!stack.has(IADataComponents.RARE_EARTHS), "byproducts stay ungraded");
                continue;
            }
            h.assertTrue(Kreep.assay(level, vein).equals(stack.get(IADataComponents.RARE_EARTHS)), "actual wheel grades the rock");
            if (first.isEmpty()) {
                first = KreepTests.roundTrip(h, stack);
                VeinRules.refill(List.of(vein));
            } else {
                h.assertTrue(ItemStack.isSameItemSameComponents(first, stack), "ore stacks across refills");
                h.assertTrue(!vein.getMineral(level).outputs.getFirst().stack().get().has(IADataComponents.RARE_EARTHS),
                        "shared IE recipe untouched");
                return;
            }
        }
        h.fail("wheel did not mine two KREEP rocks");
    }

    private static void exercise(GameTestHelper h, IMultiblockContext<ExcavatorLogic.State> context,
                                 BucketWheelLogic.State wheel, MineralVein vein) {
        var logic = new ExcavatorLogic();
        var state = context.getState();
        var energy = state.getEnergy();
        energy.receiveEnergy(energy.getMaxEnergyStored(),false);
        int start = energy.getEnergyStored();
        vein.setDepletion(VeinRules.size(vein).capacity());
        logic.tickServer(context);
        h.assertTrue(!state.isActive() && start > 0 && start == energy.getEnergyStored(), "empty vein consumes no FE");
        h.assertTrue(ExcavatorLogic.computeComparatorValue(state, context.getLevel()) == 0, "empty comparator");
        // IE rounds 42 degrees to bucket 1 at the discharge port.
        wheel.digStacks.set(1, new ItemStack(Items.CALCITE));
        wheel.rotation = 42;
        logic.tickServer(context);
        h.assertTrue(state.isActive() && wheel.digStacks.get(1).isEmpty(), "last load discharged");
        logic.tickServer(context);
        h.assertTrue(!state.isActive(), "stopped again");
        wheel.rotation = 0;
        try {
            VeinRules.ENABLED.set(false);
            h.assertTrue(!vein.isDepleted(), "disabled rule honors IE's original limit");
            logic.tickServer(context);
            h.assertTrue(state.isActive(), "disabled rule leaves IE running");
        } finally {
            VeinRules.ENABLED.set(true);
        }
        VeinRules.refill(List.of(vein));
        h.assertTrue(ExcavatorLogic.computeComparatorValue(state, context.getLevel()) == 15, "full comparator");
        energy.extractEnergy(energy.getEnergyStored(),false);
        logic.tickServer(context);
        h.assertTrue(!state.isActive(), "no restart without power");
        energy.receiveEnergy(energy.getMaxEnergyStored(),false);
        var control = state.rsState.getComputerControlState();
        control.addReference();
        control.setEnabled(false);
        logic.tickServer(context);
        h.assertTrue(!state.isActive(), "disabled by control");
        control.removeReference();
        var signal = context.getLevel().toAbsolute(ExcavatorLogic.REDSTONE_POS).west();
        var previous = h.getLevel().getBlockState(signal);
        h.assertTrue(previous.isAir(), "clear space beside redstone port");
        h.getLevel().setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        logic.tickServer(context);
        h.assertTrue(!state.isActive(), "redstone still prevents restart");
        h.getLevel().setBlockAndUpdate(signal, previous);
        logic.tickServer(context);
        h.assertTrue(state.isActive(), "powered restart after refill");
        wheel.rotation = 42;
        logic.tickServer(context);
        h.assertTrue(vein.getDepletion() == 1 && !wheel.digStacks.get(5).isEmpty(), "mining resumed");
    }
}
