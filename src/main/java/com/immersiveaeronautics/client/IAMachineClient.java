package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.machine.MachineMenu;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID,value=Dist.CLIENT)
public final class IAMachineClient {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event){
        event.register(IAContent.ANALYZER_MENU.get(), AnalyzerScreen::new);
        event.register(IAContent.GERMPLASM_MENU.get(), GermplasmScreen::new);
        event.<MachineMenu, AbstractContainerScreen<MachineMenu>>register(IAContent.MACHINE_MENU.get(),
                (menu,inventory,title)->menu.machine.kind()==com.immersiveaeronautics.machine.MachineKind.BREEDER
                        ?new BreederScreen(menu,inventory,title):menu.machine.settler()!=null
                        ?new SettlerScreen(menu,inventory,title):new MachineScreen(menu,inventory,title));
    }
    private IAMachineClient(){}
}
