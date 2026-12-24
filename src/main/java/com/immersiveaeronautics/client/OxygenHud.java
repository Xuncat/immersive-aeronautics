package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.habitat.RoomBreathing;
import com.immersiveaeronautics.item.SpaceGearItem;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID, value=Dist.CLIENT)
public final class OxygenHud {
    private OxygenHud() {}

    @SubscribeEvent public static void render(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || player.level().dimension() != LunarRoutes.MOON || mc.options.hideGui
                || player.isCreative() || player.isSpectator() || !player.isAlive()) return;
        // The server applies lunar gravity exactly while the player is outside.
        var gravity = player.getAttribute(Attributes.GRAVITY);
        if (gravity == null || !gravity.hasModifier(LunarRoutes.MOON.location())) return;

        var g = event.getGuiGraphics();
        if (RoomBreathing.supplied(player)) {
            var label = Component.translatable("gui.immersive_aeronautics.habitat_oxygen");
            g.fill(7, 7, 21 + mc.font.width(label), 24, 0xda12191e);
            g.fill(7, 7, 9, 24, 0xff83d6a2);
            g.drawString(mc.font, label, 14, 11, 0xff83d6a2, false);
            return;
        }
        int primary = OxygenTankItem.primary(player);
        int spare = OxygenTankItem.spare(player);
        int oxygen = primary + spare;
        boolean sealed = SpaceGearItem.sealed(player);
        int color = !sealed || oxygen == 0 ? 0xffff7466 : oxygen <= OxygenTankItem.LOW ? 0xffffbd59 : 0xff7ee2ec;
        var label = !sealed ? Component.translatable("gui.immersive_aeronautics.unsealed")
                : oxygen == 0 ? Component.translatable("gui.immersive_aeronautics.no_oxygen")
                : Component.translatable(oxygen <= OxygenTankItem.LOW ? "gui.immersive_aeronautics.low_reserve"
                        : "gui.immersive_aeronautics.oxygen_reserve", primary, spare);
        int width = Math.max(90, mc.font.width(label) + 14);
        g.fill(7, 7, 7 + width, 30, 0xda12191e);
        g.fill(7, 7, 9, 30, color);
        g.drawString(mc.font, label, 14, 11, color, false);
        int length = width - 12;
        g.fill(14, 23, 14 + length, 26, 0xff394347);
        if (sealed && oxygen > 0) {
            int bottles = player.getInventory().countItem(IAContent.OXYGEN_TANK.get());
            int fill = Math.clamp(length * oxygen / (OxygenTankItem.CAPACITY * (1 + bottles)), 1, length);
            g.fill(14, 23, 14 + fill, 26, color);
        }
    }
}
