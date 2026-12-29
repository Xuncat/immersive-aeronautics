package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.GermplasmArchive;
import com.immersiveaeronautics.excavator.CoreReadings.Reading;
import com.immersiveaeronautics.excavator.RareEarthComposition;
import java.util.List;
import net.minecraft.network.codec.ByteBufCodecs;
import com.immersiveaeronautics.fluid.TemperatureTier;
import net.minecraft.core.component.DataComponentType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class IADataComponents {
	private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
			DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, ImmersiveAeronautics.MOD_ID);

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<TemperatureTier>> TEMPERATURE_TIER =
			COMPONENTS.register("temperature_tier", () -> DataComponentType.<TemperatureTier>builder()
					.persistent(TemperatureTier.CODEC)
					.networkSynchronized(TemperatureTier.STREAM_CODEC)
					.build());

	public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.immersiveaeronautics.fluid.BucketContents>> BUCKET_CONTENTS =
			COMPONENTS.register("bucket_contents", () -> DataComponentType.<com.immersiveaeronautics.fluid.BucketContents>builder()
					.persistent(com.immersiveaeronautics.fluid.BucketContents.CODEC)
					.networkSynchronized(com.immersiveaeronautics.fluid.BucketContents.STREAM_CODEC)
					.build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GermplasmArchive.Ref>> GERMPLASM =
            COMPONENTS.register("germplasm", () -> DataComponentType.<GermplasmArchive.Ref>builder()
                    .persistent(GermplasmArchive.Ref.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(GermplasmArchive.Ref.CODEC)).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Genome>> GENOME =
            COMPONENTS.register("genome", () -> DataComponentType.<Genome>builder()
                    .persistent(Genome.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Genome.CODEC)).build());

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<SimpleFluidContent>> TANK_CONTENTS =
            COMPONENTS.register("tank_contents", () -> DataComponentType.<SimpleFluidContent>builder()
                    .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> GENERATOR_BURN =
            COMPONENTS.register("generator_burn", () -> DataComponentType.<Long>builder()
                    .persistent(com.mojang.serialization.Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG).build());

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> EXTRACTION_STAGE =
            COMPONENTS.register("extraction_stage", () -> DataComponentType.<Integer>builder()
                    .persistent(com.mojang.serialization.Codec.intRange(0, 236))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<RareEarthComposition>> RARE_EARTHS =
            COMPONENTS.register("rare_earths", () -> DataComponentType.<RareEarthComposition>builder()
                    .persistent(RareEarthComposition.CODEC).networkSynchronized(RareEarthComposition.STREAM).build());

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<Integer>> FILTER_RESIDUE =
            COMPONENTS.register("filter_residue", () -> DataComponentType.<Integer>builder()
                    .persistent(com.mojang.serialization.Codec.intRange(0, 999999))
                    .networkSynchronized(ByteBufCodecs.VAR_INT).build());

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<List<Reading>>> CORE_READINGS =
            COMPONENTS.register("core_readings", () -> DataComponentType.<List<Reading>>builder()
                    .persistent(Reading.CODEC.listOf())
                    .networkSynchronized(Reading.STREAM.apply(ByteBufCodecs.list())).build());

	private IADataComponents() {}

	public static void register(IEventBus bus) {
		COMPONENTS.register(bus);
	}
}
