package com.immersiveaeronautics.fluid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/** Immutable component payload; FluidStack itself cannot back a data component. */
public record BucketContents(Holder<Fluid> fluid, int amount, DataComponentPatch components) {
    public static final Codec<BucketContents> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            FluidStack.FLUID_NON_EMPTY_CODEC.fieldOf("fluid").forGetter(BucketContents::fluid),
            Codec.intRange(1,BucketRules.CAPACITY).fieldOf("amount").forGetter(BucketContents::amount),
            DataComponentPatch.CODEC.optionalFieldOf("components", DataComponentPatch.EMPTY)
                    .forGetter(BucketContents::components)).apply(inst, BucketContents::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, BucketContents> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.holderRegistry(Registries.FLUID), BucketContents::fluid,
            ByteBufCodecs.VAR_INT, BucketContents::amount,
            DataComponentPatch.STREAM_CODEC, BucketContents::components, BucketContents::new);

    public static BucketContents of(FluidStack stack) { return new BucketContents(stack.getFluidHolder(), stack.getAmount(),stack.getComponentsPatch()); }

    public FluidStack toStack() { return new FluidStack(fluid, amount,components); }
}
