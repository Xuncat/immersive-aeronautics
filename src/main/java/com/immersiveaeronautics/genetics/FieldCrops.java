package com.immersiveaeronautics.genetics;

import blusunrize.immersiveengineering.common.blocks.plant.HempBlock;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** Sparse chunk storage. Planted blocks and generated trees keep their original block types. */
public final class FieldCrops {
    private FieldCrops() {}

    // For oak leaves the saved grown flag marks the single fruit-bearing leaf.
    private record Plant(BlockPos pos, Genome genome, boolean grown) {
        static final Codec<Plant> CODEC = RecordCodecBuilder.create(b -> b.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Plant::pos),
                Genome.CODEC.fieldOf("line").forGetter(Plant::genome),
                Codec.BOOL.fieldOf("grown").forGetter(Plant::grown)).apply(b, Plant::new));
    }

    private static final Codec<Map<BlockPos, Plant>> CODEC = Plant.CODEC.listOf().xmap(entries -> {
        Map<BlockPos, Plant> map = new HashMap<>();
        for (var plant : entries) map.put(plant.pos(), plant);
        return map;
    }, map -> List.copyOf(map.values()));

    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, ImmersiveAeronautics.MOD_ID);
    private static final Supplier<AttachmentType<Map<BlockPos, Plant>>> PLANTS = TYPES.register("field_crops",
            () -> AttachmentType.<Map<BlockPos, Plant>>builder(() -> new HashMap<>())
                    .serialize(CODEC, plants -> !plants.isEmpty()).build());
    // Player mining calculates loot after removal. Pistons and destroyBlock can do the reverse.
    private static final Supplier<AttachmentType<Map<BlockPos, Plant>>> REMOVED = TYPES.register("removed_crops",
            () -> AttachmentType.<Map<BlockPos, Plant>>builder(() -> new HashMap<>()).build());

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        NeoForge.EVENT_BUS.addListener(FieldCrops::beforeGrowth);
        NeoForge.EVENT_BUS.addListener(FieldCrops::grew);
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post event) -> {
            if (event.getLevel() instanceof ServerLevel level) {
                var removed = level.getExistingDataOrNull(REMOVED);
                if (removed != null) removed.clear();
            }
        });
    }

    public static boolean supported(BlockState state) {
        return crop(state) != null;
    }

    private static Genome.Crop crop(BlockState state) {
        if (vine(state)) return Genome.Crop.GLOW_BERRIES;
        if (state.is(Blocks.SUGAR_CANE)) return Genome.Crop.CANE;
        if (state.getBlock() instanceof HempBlock) return Genome.Crop.HEMP;
        if (state.is(Blocks.OAK_SAPLING) || state.is(Blocks.OAK_LEAVES)) return Genome.Crop.OAK;
        return null;
    }

    public static boolean vine(BlockState state) {
        return state.is(Blocks.CAVE_VINES) || state.is(Blocks.CAVE_VINES_PLANT);
    }

    public static double vineGrowth(ServerLevel level, BlockPos pos, double base) {
        var plant = at(level, pos);
        return plant == null ? base : base * CropHarvest.growth(plant.genome(), 1);
    }

    private static Plant at(ServerLevel level, BlockPos pos) {
        var map = level.getChunkAt(pos).getExistingDataOrNull(PLANTS);
        return map == null ? null : map.get(pos);
    }

    private static void put(ServerLevel level, BlockPos pos, Genome genome, boolean grown) {
        var chunk = level.getChunkAt(pos);
        var plant = new Plant(pos.immutable(), genome, grown);
        chunk.getData(PLANTS).put(plant.pos(), plant);
        chunk.setUnsaved(true);
    }

    public static void planted(ServerLevel level, BlockPos pos, BlockState state, ItemStack stack) {
        var line = CropHarvest.recorded(stack);
        if (line != null && line.crop() == crop(state))
            put(level, pos, line, false);
    }

    public static void placed(ServerLevel level, BlockPos pos, BlockState state) {
        var removed = level.getExistingDataOrNull(REMOVED);
        if (removed != null) removed.remove(pos);
        // Includes bonemeal, which bypasses the natural growth event.
        if (state.getBlock() instanceof HempBlock && state.getValue(HempBlock.HALF) == DoubleBlockHalf.UPPER)
            copyAbove(level, pos, Genome.Crop.HEMP);
    }

    public static void removed(ServerLevel level, BlockPos pos) {
        var chunk = level.getChunkAt(pos);
        var plants = chunk.getExistingDataOrNull(PLANTS);
        if (plants == null) return;
        var old = plants.remove(pos);
        if (old == null) return;
        chunk.setUnsaved(true);
        level.getData(REMOVED).put(old.pos(), old);
    }

    // TreeGrower temporarily removes the sapling, even on failed growth. Only the matching
    // synchronous feature may supply leaves, so touching canopies never share a pedigree.
    private record GrowingOak(ServerLevel level, BlockPos root, Genome line) {}
    private static final ThreadLocal<GrowingOak> GROWING = new ThreadLocal<>();

    public static boolean growOak(ServerLevel level, BlockPos root, BooleanSupplier grow) {
        var plant = at(level, root);
        if (plant == null || plant.genome().crop() != Genome.Crop.OAK) return grow.getAsBoolean();
        var previous = GROWING.get();
        GROWING.set(new GrowingOak(level, root.immutable(), plant.genome()));
        try {
            return grow.getAsBoolean();
        } finally {
            if (previous == null) GROWING.remove();
            else GROWING.set(previous);
            if (level.getBlockState(root).is(Blocks.OAK_SAPLING)) put(level, root, plant.genome(), false);
        }
    }

    public static void oakCanopy(ServerLevel level, BlockPos root, Set<BlockPos> foliage) {
        var oak = GROWING.get();
        if (oak == null || oak.level() != level || !oak.root().equals(root)) return;
        var leaves = foliage.stream().filter(p -> level.getBlockState(p).is(Blocks.OAK_LEAVES)).toList();
        if (leaves.isEmpty()) return;
        int fruit = level.random.nextInt(leaves.size());
        for (int i = 0; i < leaves.size(); i++) put(level, leaves.get(i), oak.line(), i == fruit);
    }

    private static void copyAbove(ServerLevel level, BlockPos pos, Genome.Crop crop) {
        var lower = at(level, pos.below());
        if (lower != null && lower.genome().crop() == crop) put(level, pos, lower.genome(), true);
    }

    private static void beforeGrowth(CropGrowEvent.Pre event) {
        if (event.getResult() != CropGrowEvent.Pre.Result.DEFAULT || !(event.getLevel() instanceof ServerLevel level)) return;
        var state = event.getState();
        if ((state.is(Blocks.SUGAR_CANE) || state.getBlock() instanceof HempBlock)
                && penalty(level, event.getPos(), Genome.Trait.G))
            event.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);
    }

    private static void grew(CropGrowEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var state = event.getState();
        var pos = event.getPos();
        if (vine(state)) {
            var above = at(level, pos.above());
            if (above != null && above.genome().crop() == Genome.Crop.GLOW_BERRIES)
                put(level, pos, above.genome(), true);
        } else if (state.is(Blocks.SUGAR_CANE)) {
            // Vanilla posts only when a new segment has actually grown. Hand-placed cane never qualifies.
            copyAbove(level, pos, Genome.Crop.CANE);
        } else if (state.getBlock() instanceof HempBlock hemp
                && state.getValue(HempBlock.HALF) == DoubleBlockHalf.LOWER && !hemp.isMaxAge(state)
                && extraStep(level, pos, Genome.Trait.G)) {
            level.setBlock(pos, state.cycle(HempBlock.AGE), 2);
        }
    }

    public static boolean extraStep(ServerLevel level, BlockPos pos, Genome.Trait trait) {
        var plant = at(level, pos);
        return plant != null && plant.genome().traits().get(trait.ordinal()).sum() > 0
                && CropHarvest.adjustment(plant.genome(), level.random, trait) > 0;
    }

    public static boolean penalty(ServerLevel level, BlockPos pos, Genome.Trait trait) {
        var plant = at(level, pos);
        return plant != null && plant.genome().traits().get(trait.ordinal()).sum() < 0
                && CropHarvest.adjustment(plant.genome(), level.random, trait) < 0;
    }

    public static void drops(ServerLevel level, BlockPos pos, BlockState state, List<ItemStack> stacks) {
        var plant = at(level, pos);
        if (plant == null && !supported(level.getBlockState(pos))) {
            var removed = level.getExistingDataOrNull(REMOVED);
            if (removed != null) plant = removed.remove(pos);
        }
        if (plant == null || plant.genome().crop() != crop(state)) return;
        if (state.is(Blocks.OAK_LEAVES)) {
            CropHarvest.oakLeaves(stacks, plant.genome(), plant.grown(), level.random);
            return;
        }
        if (vine(state)) {
            CropHarvest.fieldHarvest(stacks, plant.genome(), net.minecraft.world.level.block.CaveVines.hasGlowBerries(state), level.random);
            return;
        }
        boolean mature = state.getBlock() instanceof HempBlock hemp ? hemp.isMaxAge(state) : plant.grown();
        CropHarvest.fieldHarvest(stacks, plant.genome(), mature, level.random);
    }
}
