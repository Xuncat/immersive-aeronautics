package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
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

    public static final DeferredHolder<DataComponentType<?>,DataComponentType<SimpleFluidContent>> TANK_CONTENTS =
            COMPONENTS.register("tank_contents", () -> DataComponentType.<SimpleFluidContent>builder()
                    .persistent(SimpleFluidContent.CODEC).networkSynchronized(SimpleFluidContent.STREAM_CODEC).build());

	private IADataComponents() {}

	public static void register(IEventBus bus) {
		COMPONENTS.register(bus);
	}
}
