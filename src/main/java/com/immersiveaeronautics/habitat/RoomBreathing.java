package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/** Only a change of breathing source needs to cross the network. Never send the room map. */
public record RoomBreathing(boolean active) implements CustomPacketPayload {
    private static final Type<RoomBreathing> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "room_breathing"));
    private static final Set<ServerPlayer> INSIDE = Collections.newSetFromMap(new WeakHashMap<>());
    private static final String FLAG = "IA_RoomBreathing";

    @Override public Type<RoomBreathing> type() { return TYPE; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, ByteBufCodecs.BOOL.map(RoomBreathing::new, RoomBreathing::active),
                (payload, context) -> context.player().getPersistentData().putBoolean(FLAG, payload.active()));
    }

    public static void update(ServerPlayer player, boolean active) {
        if (player instanceof FakePlayer) return;
        if (active ? INSIDE.add(player) : INSIDE.remove(player))
            PacketDistributor.sendToPlayer(player, new RoomBreathing(active));
    }

    public static boolean supplied(Player player) {
        return player.getPersistentData().getBoolean(FLAG);
    }
}
