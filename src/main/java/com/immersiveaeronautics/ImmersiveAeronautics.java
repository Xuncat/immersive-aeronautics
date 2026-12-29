package com.immersiveaeronautics;

import com.immersiveaeronautics.flight.LunarSun;
import com.immersiveaeronautics.compat.RecipeCompatibility;
import com.immersiveaeronautics.compat.RequiredApis;
import com.immersiveaeronautics.excavator.VeinRules;
import com.immersiveaeronautics.excavator.CoreReadings;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(ImmersiveAeronautics.MOD_ID)
public class ImmersiveAeronautics {
	public static final String MOD_ID = "immersive_aeronautics";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public ImmersiveAeronautics(IEventBus bus, ModContainer container) {
		RequiredApis.verify();
		RequiredApis.link("content registration", () -> register(bus, container));
		LOGGER.info("[{}] 初始化完成", MOD_ID);
	}

	private static void register(IEventBus bus, ModContainer container) {
		container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON, IAConfig.SPEC);
		container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER, VeinRules.SPEC);
		NeoForge.EVENT_BUS.addListener(VeinRules::onTick);
		NeoForge.EVENT_BUS.addListener(LunarSun::refreshClientLight);
		NeoForge.EVENT_BUS.addListener(CoreReadings::refreshInventory);
		com.immersiveaeronautics.flight.FlightEntity.register(bus);
		com.immersiveaeronautics.excavator.RareEarth.register(bus);
		com.immersiveaeronautics.genetics.FieldCrops.register(bus);
		NeoForge.EVENT_BUS.addListener(com.immersiveaeronautics.genetics.CropDiscoveries::login);
		com.immersiveaeronautics.registry.IADataComponents.register(bus);
		com.immersiveaeronautics.registry.IAFluids.register(bus);
		com.immersiveaeronautics.registry.IASounds.register(bus);
		com.immersiveaeronautics.registry.IAContent.register(bus);
		com.immersiveaeronautics.registry.IALootModifiers.register(bus);
		com.immersiveaeronautics.registry.IARecipes.register(bus);
		RecipeCompatibility.register(bus);
		bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
				event.enqueueWork(com.immersiveaeronautics.habitat.HullPassage::register));
		com.immersiveaeronautics.multiblock.IAMultiblocks.register(bus);
		bus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(
				() -> RequiredApis.link("multiblock setup", com.immersiveaeronautics.multiblock.IAMultiblocks::init)));
	}
}
