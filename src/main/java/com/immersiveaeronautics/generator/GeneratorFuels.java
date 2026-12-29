package com.immersiveaeronautics.generator;

import blusunrize.immersiveengineering.api.energy.GeneratorFuel;
import blusunrize.immersiveengineering.common.config.IEServerConfig;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;

/** FE per bucket, numerically equal to milli-FE per mB. Never register these extras for IE's diesel engine. */
public final class GeneratorFuels {
    private static final TagKey<Fluid> GASOLINE = common("gasoline"), BENZOL = common("benzol"),
            NAPHTHA = common("naphtha"), OIL = common("plantoil"), ETHANOL = common("ethanol");

    private static final TagKey<Fluid> SULFUR_DIESEL = common("diesel_sulfur");
    private static final ResourceLocation SULFUR_RECIPE = ResourceLocation.parse("immersivepetroleum:fuels/diesel_sulfur");

    private static TagKey<Fluid> common(String name) {
        return TagKey.create(Registries.FLUID, ResourceLocation.fromNamespaceAndPath("c", name));
    }

    public static long energy(Level level, Fluid fluid) {
        var recipe = GeneratorFuel.getRecipeFor(level, fluid, null);
        // IP tags sulfurous diesel as both diesel and diesel_sulfur. Prefer the more specific recipe.
        if (fluid.is(SULFUR_DIESEL)) {
            var holder = level.getRecipeManager().byKey(SULFUR_RECIPE).orElse(null);
            if (holder != null && holder.value() instanceof GeneratorFuel specific && specific.matches(fluid))
                recipe = specific;
        }
        if (recipe != null)
            return (long)recipe.getBurnTime() * IEServerConfig.MACHINES.dieselGen_output.get();
        if (fluid.is(GASOLINE) || fluid.is(BENZOL)) return 1_024_000;
        if (fluid.is(NAPHTHA)) return 683_000;
        if (fluid.is(OIL)) return 768_000;
        if (fluid.is(ETHANOL)) return 512_000;
        if (fluid == IAFluids.get("methanol")) return 409_600;
        return 0;
    }

    private GeneratorFuels() {}
}
