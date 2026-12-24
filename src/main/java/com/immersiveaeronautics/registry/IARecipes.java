package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.recipe.FactoryRecipe;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

public final class IARecipes {
    private static final DeferredRegister<RecipeType<?>> TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, ImmersiveAeronautics.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ImmersiveAeronautics.MOD_ID);
    public static final Supplier<RecipeType<FactoryRecipe>> TYPE = TYPES.register("factory", () -> new RecipeType<>() {});
    public static final Supplier<RecipeSerializer<FactoryRecipe>> SERIALIZER = SERIALIZERS.register("factory", () -> new RecipeSerializer<>() {
        @Override public MapCodec<FactoryRecipe> codec() { return FactoryRecipe.CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, FactoryRecipe> streamCodec() {
            return ByteBufCodecs.fromCodecWithRegistries(FactoryRecipe.CODEC.codec());
        }
    });
    public static void register(IEventBus bus) { TYPES.register(bus); SERIALIZERS.register(bus); }
    private IARecipes() {}
}
