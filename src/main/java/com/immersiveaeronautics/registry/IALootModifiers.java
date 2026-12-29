package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.loot.CropLootModifier;
import com.immersiveaeronautics.loot.VanadiumLootModifier;
import com.mojang.serialization.MapCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import java.util.function.Supplier;

public final class IALootModifiers {
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> MODIFIERS = DeferredRegister.create(NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS, ImmersiveAeronautics.MOD_ID);
    public static final Supplier<MapCodec<? extends IGlobalLootModifier>> VANADIUM_FROM_URANIUM = MODIFIERS.register("vanadium_from_uranium", () -> VanadiumLootModifier.CODEC);
    public static final Supplier<MapCodec<? extends IGlobalLootModifier>> FIELD_CROPS =
            MODIFIERS.register("field_crops", () -> CropLootModifier.CODEC);
    public static void register(IEventBus bus) { MODIFIERS.register(bus); }
    private IALootModifiers() {}
}
