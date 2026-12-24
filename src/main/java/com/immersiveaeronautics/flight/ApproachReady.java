package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Acknowledge only the local rider's new entity. This cannot select a destination or skip flight. */
public record ApproachReady(int entityId) implements CustomPacketPayload {
    private static final Type<ApproachReady> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "approach_ready"));

    @Override public Type<ApproachReady> type() { return TYPE; }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE,
                StreamCodec.composite(ByteBufCodecs.VAR_INT, ApproachReady::entityId, ApproachReady::new),
                (message, context) -> {
                    if (context.player().getVehicle() instanceof FlightEntity f && f.getId() == message.entityId)
                        f.confirmApproach(context.player());
                });
    }
}
