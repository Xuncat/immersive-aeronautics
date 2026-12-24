package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.MachineMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID,value=Dist.CLIENT)
public final class FactoryClientSmoke {
    private static int ticks;
    private static boolean captured,toggled,verified;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("ia.factorySmoke"))return;
        Minecraft minecraft=Minecraft.getInstance();
        if(!(minecraft.screen instanceof MachineScreen)||minecraft.player==null||!(minecraft.player.containerMenu instanceof MachineMenu menu))return;
        minecraft.getToasts().clear();
        ticks++;
        if(ticks==100){
            var window=minecraft.getWindow();
            double scale=window.getGuiScale();
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(window.getWindow(),
                    ((window.getGuiScaledWidth()-menu.width())/2+129)*scale,
                    ((window.getGuiScaledHeight()-menu.height())/2+31)*scale);
        }
        if(ticks<120)return;
        var output=menu.machine.outputTank(0);
        if(output.getFluidAmount()!=300||TemperatureTier.of(output.getFluid())!=TemperatureTier.COOL)return;
        if(!captured){captured=true;Screenshot.grab(minecraft.gameDirectory,"factory-smoke.png",minecraft.getMainRenderTarget(),message->ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_CLIENT screenshot {}",message.getString()));ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_CLIENT menu synchronized: 300mB COOL");}
        if(!toggled&&ticks>=130){toggled=true;minecraft.gameMode.handleInventoryButtonClick(menu.containerId,MachineMenu.INTAKE);}
        if(toggled&&!verified&&menu.machine.ambientIntake()){verified=true;ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_CLIENT server acknowledged menu toggle");}
        if(verified&&ticks>=220)minecraft.stop();
    }
    private FactoryClientSmoke(){}
}
