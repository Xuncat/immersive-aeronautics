package com.immersiveaeronautics.excavator;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registered separately from items so data packs can tag constituents of the same stack. */
public enum RareEarth implements StringRepresentable {
    CE("Ce", "cerium", 65),
    LA("La", "lanthanum", 65),
    ND("Nd", "neodymium", 45),
    Y("Y", "yttrium", 45),
    PR("Pr", "praseodymium", 25),
    SM("Sm", "samarium", 25),
    GD("Gd", "gadolinium", 25),
    DY("Dy", "dysprosium", 25),
    ER("Er", "erbium", 12),
    YB("Yb", "ytterbium", 12),
    EU("Eu", "europium", 12),
    TB("Tb", "terbium", 6),
    HO("Ho", "holmium", 6),
    TM("Tm", "thulium", 6),
    LU("Lu", "lutetium", 6);

    public static final Codec<RareEarth> CODEC = StringRepresentable.fromEnum(RareEarth::values);
    private static final ResourceKey<Registry<RareEarth>> KEY = ResourceKey.createRegistryKey(
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "rare_earth"));
    private static final DeferredRegister<RareEarth> ELEMENTS = DeferredRegister.create(KEY, ImmersiveAeronautics.MOD_ID);
    public static final Registry<RareEarth> REGISTRY = ELEMENTS.makeRegistry(builder -> builder.sync(true));

    public final String symbol;
    private final String id;
    public final int presence;

    RareEarth(String symbol, String id, int presence) {
        this.symbol = symbol;
        this.id = id;
        this.presence = presence;
    }

    @Override public String getSerializedName() { return id; }

    public static void register(IEventBus bus) {
        for (var element : values()) ELEMENTS.register(element.id, () -> element);
        ELEMENTS.register(bus);
    }
}
