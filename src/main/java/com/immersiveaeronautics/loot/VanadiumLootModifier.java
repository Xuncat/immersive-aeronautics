package com.immersiveaeronautics.loot;

import com.immersiveaeronautics.registry.IAContent;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import java.util.List;

public class VanadiumLootModifier extends LootModifier {
    public static final MapCodec<VanadiumLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            codecStart(inst).and(Codec.FLOAT.fieldOf("chance").forGetter(modifier -> modifier.chance)).apply(inst, VanadiumLootModifier::new));
    private static final List<ResourceLocation> URANIUM_ORE_TABLES = List.of(
            ResourceLocation.fromNamespaceAndPath("immersiveengineering", "blocks/ore_uranium"),
            ResourceLocation.fromNamespaceAndPath("immersiveengineering", "blocks/deepslate_ore_uranium"));
    private final float chance;

    public VanadiumLootModifier(LootItemCondition[] conditions, float chance) { super(conditions); this.chance = chance; }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (!URANIUM_ORE_TABLES.contains(context.getQueriedLootTableId())) return generatedLoot;
        var miner = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        // Roll once per mined block, regardless of how much raw uranium Fortune yielded.
        if (miner instanceof Player && !(miner instanceof FakePlayer)
                && dropsRawUranium(generatedLoot) && context.getRandom().nextFloat() < chance)
            generatedLoot.add(new ItemStack(IAContent.RAW_VANADIUM.get()));
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }

    private static boolean dropsRawUranium(ObjectArrayList<ItemStack> loot) {
        var rawUranium = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("immersiveengineering", "raw_uranium"));
        for (ItemStack stack : loot) if (stack.is(rawUranium)) return true;
        return false;
    }
}
