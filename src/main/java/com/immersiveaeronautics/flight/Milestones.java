package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public final class Milestones {
    private Milestones() {}
    public static void award(ServerPlayer player,String id) {
        var progress=player.server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,id));
        if (progress!=null) player.getAdvancements().award(progress,"done");
    }
}
