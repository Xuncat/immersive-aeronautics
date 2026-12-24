package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.client.FlightCinema;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class FlightKeyMixin {
    // The normal NeoForge Key event arrives after Minecraft has already opened the pause menu.
    @Inject(method="keyPress", at=@At("HEAD"), cancellable=true)
    private void ia$skip(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (key==GLFW.GLFW_KEY_ESCAPE && window==Minecraft.getInstance().getWindow().getWindow()
                && FlightCinema.consumeEscape(action)) ci.cancel();
    }
}
