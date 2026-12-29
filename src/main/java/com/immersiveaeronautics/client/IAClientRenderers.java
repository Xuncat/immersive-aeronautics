package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;

@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class IAClientRenderers {
    @SubscribeEvent
    public static void dimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(LunarRoutes.MOON.location(), new DimensionSpecialEffects.OverworldEffects() {
            @Override
            public float getCloudHeight() {
                return Float.NaN;
            }
        });
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(com.immersiveaeronautics.flight.FlightEntity.TYPE.get(), FlightRenderer::new);
        event.registerEntityRenderer(com.immersiveaeronautics.flight.FlightEntity.CABIN_SEAT.get(),
                net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerBlockEntityRenderer(IAMultiblocks.PART_ENTITY.get(), FormedPartRenderer::new);
        event.registerBlockEntityRenderer(IAContent.MACHINE_ENTITY.get(), MachineRenderer::new);
        event.registerBlockEntityRenderer(IAContent.BATTERY_ENTITY.get(), BatteryRenderer::new);
        event.registerBlockEntityRenderer(IAContent.AIRLOCK_ENTITY.get(), AirlockDoorRenderer::new);
        event.registerBlockEntityRenderer(IAContent.BLOWER_ENTITY.get(), BlowerRenderer::new);
    }

    private IAClientRenderers() {}
}
