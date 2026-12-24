package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Own grayscale fluid sprites, tinted per fluid. */
@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class IAFluidClient {

	private IAFluidClient() {}

	@SubscribeEvent
	public static void registerExtensions(RegisterClientExtensionsEvent event) {
		for (IAFluids.Entry entry : IAFluids.entries()) {
			String group = entry.gas() ? "gas" : entry.path().startsWith("molten_") ? "melt" : "fluid";
			var still = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "fluid/"+group+"_still");
			var flow = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "fluid/"+group+"_flow");
			event.registerFluidType(new IClientFluidTypeExtensions() {
				@Override
				public ResourceLocation getStillTexture() {
					return still;
				}

				@Override
				public ResourceLocation getFlowingTexture() {
					return flow;
				}

				@Override
				public int getTintColor() {
					return entry.color();
				}
			}, entry.type().get());
		}
	}
}
