package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT)
public final class RecipeCompatibilityToast {
    private static final SystemToast.SystemToastId ID = new SystemToast.SystemToastId(7000L);
    private static int pending;
    private static boolean shown;

    private RecipeCompatibilityToast() {}

    public static void receive(int count) {
        pending = count;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (shown || pending <= 0) return;
        var client = Minecraft.getInstance();
        if (client.player == null || client.screen != null) return;

        shown = true;
        var title = Component.translatable("message.immersive_aeronautics.compatibility_title");
        var message = Component.translatable("message.immersive_aeronautics.compatibility_skipped", pending);
        client.getToasts().addToast(SystemToast.multiline(client, ID, title, message));
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        pending = 0;
        shown = false;
    }
}
