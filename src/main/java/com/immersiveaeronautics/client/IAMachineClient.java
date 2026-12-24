package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAContent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID,value=Dist.CLIENT)
public final class IAMachineClient {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event){event.register(IAContent.MACHINE_MENU.get(),MachineScreen::new);}
    private IAMachineClient(){}
}
