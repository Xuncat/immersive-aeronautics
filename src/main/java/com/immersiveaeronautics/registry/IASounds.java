package com.immersiveaeronautics.registry;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public enum IASounds {
    AIRLOCK, BLOWER, BREATH, BREEDER, COMPRESSOR, COUNTDOWN, EMPTY, EXCHANGER, GENERATOR, IGNITION,
    LOOM, REACTOR, RELEASE, SETTLER, SPINNER, THRUST, TOUCHDOWN, WARNING;

    public final SoundEvent event = SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, name().toLowerCase(java.util.Locale.ROOT)));

    public static void register(IEventBus bus) {
        var register = DeferredRegister.create(Registries.SOUND_EVENT, ImmersiveAeronautics.MOD_ID);
        for (var sound : values()) register.register(sound.event.getLocation().getPath(), () -> sound.event);
        register.register(bus);
    }
}
