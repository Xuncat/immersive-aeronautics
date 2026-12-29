package com.immersiveaeronautics.recipe;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.FilterItem;
import com.immersiveaeronautics.excavator.RareEarth;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import com.immersiveaeronautics.registry.IARecipes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.crafting.ICustomIngredient;
import net.neoforged.neoforge.common.crafting.IngredientType;

import java.util.Map;
import java.util.stream.Stream;

/** IE tests the actual metal lot, including when inserting into the arc furnace. */
public enum MagnetMetalIngredient implements ICustomIngredient {
    INSTANCE;

    private static final TagKey<RareEarth> MAGNET = TagKey.create(RareEarth.REGISTRY.key(),
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "permanent_magnet"));

    @Override public boolean test(ItemStack stack) {
        if (!stack.is(IAContent.RARE_EARTH_METAL.get())) return false;
        var mix = stack.get(IADataComponents.RARE_EARTHS);
        return mix != null && mix.totalPpm() == FilterItem.CAKE
                && mix.qualifies(MAGNET, RareEarthComposition.MAGNET_PERMILLE);
    }

    @Override public Stream<ItemStack> getItems() {
        // One representative full lot for recipe viewers. Matching never compares against this ratio.
        var example = new ItemStack(IAContent.RARE_EARTH_METAL.get());
        example.set(IADataComponents.RARE_EARTHS,
                new RareEarthComposition(Map.of(RareEarth.PR, 25_000, RareEarth.ND, 75_000)));
        return Stream.of(example);
    }

    @Override public boolean isSimple() { return false; }
    @Override public IngredientType<?> getType() { return IARecipes.MAGNET_METAL.get(); }
}
