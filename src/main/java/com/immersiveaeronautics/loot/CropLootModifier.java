package com.immersiveaeronautics.loot;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

public final class CropLootModifier extends LootModifier {
    public static final MapCodec<CropLootModifier> CODEC = RecordCodecBuilder.mapCodec(instance ->
            codecStart(instance).apply(instance, CropLootModifier::new));

    private CropLootModifier(LootItemCondition[] conditions) { super(conditions); }

    @Override protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> drops, LootContext context) {
        var state = context.getParamOrNull(LootContextParams.BLOCK_STATE);
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (state != null && origin != null && FieldCrops.supported(state)
                && (!drops.isEmpty() || state.is(Blocks.OAK_LEAVES))
                && state.getBlock().getLootTable().location().equals(context.getQueriedLootTableId()))
            FieldCrops.drops(context.getLevel(), BlockPos.containing(origin), state, drops);
        return drops;
    }

    @Override public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
