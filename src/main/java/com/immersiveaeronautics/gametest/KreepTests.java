package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.common.blocks.metal.SampleDrillBlockEntity;
import blusunrize.immersiveengineering.common.register.IEBlocks;
import blusunrize.immersiveengineering.common.register.IEDataComponents;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.*;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.mojang.datafixers.util.Pair;
import io.netty.buffer.Unpooled;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KreepTests {
    @GameTest(template="empty")
    public static void lunarMineralSelection(GameTestHelper h) {
        var recipe = new MineralVein(new ColumnPos(0, 0), Kreep.MINERAL, 32).getMineral(h.getLevel());
        h.assertTrue(recipe != null && recipe.outputs.size() == 2 && recipe.failChance == 0.1f, "KREEP recipe");
        h.assertTrue(recipe.outputs.getFirst().stack().get().is(IAContent.KREEP_ORE.get())
                && recipe.outputs.getFirst().chance() == 0.9f && recipe.outputs.getLast().stack().get().is(IAContent.APATITE.get()),
                "ore and apatite");
        var biomes = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        var feature = ResourceLocation.parse("immersiveengineering:mineral_veins");
        int candidates = 0;
        for (var biome : biomes.holders().toList()) {
            if (!recipe.validBiome(biome)) continue;
            String id = biome.key().location().toString();
            h.assertTrue(id.equals("immersive_aeronautics:lunar_highland") || id.equals("immersive_aeronautics:lunar_mare"),
                    "unexpected KREEP biome " + id);
            h.assertTrue(biome.value().getGenerationSettings().features().stream()
                    .flatMap(set -> set.stream()).anyMatch(f -> f.is(feature)), "IE vein placement in " + id);
            ++candidates;
        }
        h.assertTrue(candidates == 2, "both lunar biomes");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void presenceAndAbundance(GameTestHelper h) {
        var elements = RareEarth.values();
        int[] counts = new int[elements.length];
        int[] leading = new int[elements.length];
        int singles = 0;
        for (int seed = 0; seed < 10000; ++seed) {
            var assay = RareEarthComposition.roll(seed);
            int total = assay.totalPpm();
            h.assertTrue(total >= 20000 && total <= 150000 && total % 100 == 0, "grade preserved");
            if (assay.ppm().size() == 1) ++singles;
            for (var element : assay.ppm().keySet()) ++counts[element.ordinal()];
            ++leading[assay.ppm().entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey().ordinal()];
        }
        h.assertTrue(singles > 0 && elements.length == 15, "single-element deposits possible");
        for (var element : elements) {
            h.assertTrue(Math.abs(counts[element.ordinal()] - element.presence * 100) < 200, "presence " + element);
            h.assertTrue(leading[element.ordinal()] > 0, "even rare constituents can dominate " + element);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void sharedPurpose(GameTestHelper h) {
        var magnet = TagKey.create(RareEarth.REGISTRY.key(), ResourceLocation.parse("immersive_aeronautics:permanent_magnet"));
        var compatible = new RareEarthComposition(Map.of(RareEarth.ND, 30000, RareEarth.PR, 5000));
        var mixed = new RareEarthComposition(Map.of(RareEarth.ND, 30000, RareEarth.PR, 4999, RareEarth.CE, 1));
        h.assertTrue(compatible.supports(magnet) && !mixed.supports(magnet), "all constituents must match, including traces");
        var ore = new ItemStack(IAContent.KREEP_ORE.get());
        ore.set(IADataComponents.RARE_EARTHS, compatible);
        var trace = ore.copy();
        trace.set(IADataComponents.RARE_EARTHS, mixed);
        h.assertTrue(!ItemStack.isSameItemSameComponents(ore, trace), "different assays at equal grade cannot merge");
        for (var element : RareEarth.values())
            h.assertTrue(RareEarth.REGISTRY.wrapAsHolder(element).tags().findAny().isPresent(), "usage tags for " + element);
        h.succeed();
    }

    @GameTest(template="empty", batch="ia_excavator")
    public static void coreAssayPersists(GameTestHelper h) {
        var level = h.getLevel();
        var drill = (SampleDrillBlockEntity)IEBlocks.MetalDevices.SAMPLE_DRILL.get()
                .newBlockEntity(h.absolutePos(BlockPos.ZERO), IEBlocks.MetalDevices.SAMPLE_DRILL.defaultBlockState());
        drill.setLevel(level);
        var a = new MineralVein(new ColumnPos(15, 40), Kreep.MINERAL, 32);
        var b = new MineralVein(new ColumnPos(20, 45), Kreep.MINERAL, 32);
        var info = new MineralWorldInfo(List.of(Pair.of(a, 50), Pair.of(b, 50)));
        var stack = roundTrip(h, drill.createCoreSample(info));
        var readings = stack.get(IADataComponents.CORE_READINGS);
        var assay = Kreep.assay(level, a);
        h.assertTrue(readings.getFirst().composition().orElseThrow().equals(assay)
                && readings.getLast().composition().orElseThrow().equals(Kreep.assay(level, b))
                && !assay.equals(Kreep.assay(level, b)), "overlapping KREEP veins retain individual assays");
        var loaded = MineralVein.readFromNBT(a.writeToNBT());
        h.assertTrue(assay.equals(((Kreep.Assayed)loaded).ia$composition()), "vein save contains the assay");
        loaded.deplete();
        VeinRules.refill(List.of(loaded));
        h.assertTrue(assay.equals(Kreep.assay(level, loaded))
                && assay.equals(Kreep.assay(level, new MineralVein(a.getPos(), Kreep.MINERAL, 32))), "stable across refill and reconstruction");
        for (boolean enabled : new boolean[]{true, false}) {
            try {
                VeinRules.ENABLED.set(enabled);
                var fresh = drill.createCoreSample(info);
                h.assertTrue(fresh.get(IADataComponents.CORE_READINGS).equals(readings), "assays independent of reserve rules");
                var lines = new ArrayList<Component>();
                h.assertTrue(CoreReadings.append(stack, stack.get(IEDataComponents.CORESAMPLE), lines, ChatFormatting.GRAY, level, true)
                        && lines.stream().filter(line -> line.toString().contains("kreep.grade")).count() == 2, "both grades visible");
            } finally {
                VeinRules.ENABLED.set(true);
            }
        }
        h.succeed();
    }

    static ItemStack roundTrip(GameTestHelper h, ItemStack stack) {
        var access = h.getLevel().registryAccess();
        var copy = ItemStack.parseOptional(access, (net.minecraft.nbt.CompoundTag)stack.save(access));
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), access);
        try {
            ItemStack.STREAM_CODEC.encode(buffer, copy);
            var decoded = ItemStack.STREAM_CODEC.decode(buffer);
            h.assertTrue(ItemStack.isSameItemSameComponents(stack, decoded), "NBT and wire round trip");
            return decoded;
        } finally {
            buffer.release();
        }
    }
}
