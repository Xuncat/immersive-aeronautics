package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.client.FlightCinema;
import com.immersiveaeronautics.flight.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.HashSet;
import java.util.Set;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID,value=Dist.CLIENT)
public final class FlightSmokeClient {
    private static final Set<String> shots=new HashSet<>();
    private static int ticks,done;
    private static boolean initialized;
    private static final Set<Integer> skipped=new HashSet<>();
    private static long loadingSince;
    private static int lastRoute;
    private static final java.util.Map<Integer,Integer> lookAt=new java.util.HashMap<>();
    private static final Set<Integer> checkedLook=new HashSet<>();
    private static void shot(Minecraft mc,String name) {
        if(shots.add(name)) Screenshot.grab(mc.gameDirectory,name+".png",mc.getMainRenderTarget(),
                text->ImmersiveAeronautics.LOGGER.info("CABIN_SMOKE screenshot {}",text.getString()));
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post event) {
        if(!Boolean.getBoolean("ia.cabinSmoke")) return;
        var mc=Minecraft.getInstance();
        if(mc.player!=null && mc.player.getVehicle() instanceof FlightEntity f) lastRoute=f.journey();
        if(mc.screen instanceof ReceivingLevelScreen && ticks>300) {
            if(loadingSince==0) loadingSince=net.minecraft.Util.getMillis();
            String tag="loading-"+(lastRoute==FlightEntity.HOME?"home":"moon");
            shot(mc,tag);
            if(net.minecraft.Util.getMillis()-loadingSince>250) shot(mc,tag+"-moving");
        } else loadingSince=0;
        if(mc.player==null || !(mc.player.getVehicle() instanceof FlightEntity f)) return;
        int t=f.clock();
        String prefix=f.journey()+"-";
        if(!f.descending()) {
            if(t>=40 && t<60) shot(mc,prefix+"countdown");
            if(t>=110 && t<130) shot(mc,prefix+"liftoff");
            if(t>=210 && t<230) shot(mc,prefix+"ascent-cabin");
            if(t>=f.cruiseStart()+150) shot(mc,prefix+"coast");
        } else {
            if(t>=20 && t<40) shot(mc,prefix+"arrival");
            if(t>=64 && t<76) shot(mc,prefix+"entry");
            if(t>=112 && t<128) shot(mc,prefix+"reentry-cabin");
            if(t>=168 && t<184) shot(mc,prefix+"levelled");
            if(t>=240 && t<260) shot(mc,prefix+"landing");
        }
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if(!Boolean.getBoolean("ia.cabinSmoke")) return;
        var mc=Minecraft.getInstance();
        ticks++;
        mc.options.pauseOnLostFocus=false;
        if(mc.screen instanceof BackupConfirmScreen s) for(var widget:s.children())
            if(widget instanceof net.minecraft.client.gui.components.Button b && b.getMessage().toString().contains("backupJoinSkipButton")) {b.onPress();break;}
        if(mc.player!=null && !initialized) {
            initialized=true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if(mc.player!=null && mc.player.getVehicle() instanceof FlightEntity f) {
            int t=f.clock();
            if(!f.descending() && t>=220 && !lookAt.containsKey(f.journey())) {
                lookAt.put(f.journey(),ticks);
                mc.player.setYRot(225);mc.player.setXRot(-12);
                ImmersiveAeronautics.LOGGER.info("CABIN_SMOKE set look route={} clock={} yaw={}",f.journey(),t,mc.player.getYRot());
            }
            if(!f.descending() && lookAt.containsKey(f.journey()) && ticks>=lookAt.get(f.journey())+10 && checkedLook.add(f.journey())) {
                float yaw=mc.gameRenderer.getMainCamera().getYRot();
                ImmersiveAeronautics.LOGGER.info("CABIN_SMOKE check look route={} clock={} player={} camera={}",f.journey(),t,mc.player.getYRot(),yaw);
                FlightSmokeServer.require(FlightCinema.camera(mc.player,0)==null
                        && mc.options.getCameraType().isFirstPerson()
                        && Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw-225))<.1,"cabin free-look after launch");
            }
            if(Boolean.getBoolean("ia.cabinSkipSmoke") && !f.descending() && t>=110 && skipped.add(f.journey())) {
                for(int action:new int[]{1,2,0}) mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),256,1,action,0);
                FlightSmokeServer.require(mc.screen==null && FlightCinema.camera(mc.player,0)==null,
                        "Esc and held repeat return to cabin without opening a screen");
                for(int action:new int[]{1,0}) mc.keyboardHandler.keyPress(mc.getWindow().getWindow(),256,1,action,0);
                FlightSmokeServer.require(mc.screen instanceof PauseScreen,"second Esc opens the pause menu");
                mc.setScreen(null);
            }
            if(Boolean.getBoolean("ia.cabinSkipSmoke") && f.descending() && t==240)
                FlightSmokeServer.require(FlightCinema.camera(mc.player,0)==null,"cabin preference survives the dimension handoff");
        }
        if(FlightSmokeServer.finished && ++done>30) {
            FlightSmokeServer.require(mc.options.getCameraType()==CameraType.THIRD_PERSON_BACK,"original camera restored");
            shot(mc,"home-restored");
            mc.stop();
        }
        if(ticks>4000) {FlightSmokeServer.require(false,"client timeout");mc.stop();}
    }
}
