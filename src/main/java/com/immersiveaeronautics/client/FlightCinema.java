package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.ApproachReady;
import com.immersiveaeronautics.flight.FlightEntity;
import com.immersiveaeronautics.multiblock.SpacecraftMultiblock;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import static com.immersiveaeronautics.flight.FlightSequence.*;

/** Local rider only. No simulated camera entity, player teleport or global hideGui setting. */
@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID,value=Dist.CLIENT)
public final class FlightCinema {
    private static FlightCinema current;
    private static boolean escapeHeld;
    private static final Component SKIP=Component.translatable("flight.immersive_aeronautics.skip");
    private static final int SKY_BLEND=24;
    private static final int EARTH_ATMOSPHERE=64;
    private static final float DEPARTURE_ANGLE=-36;
    private static final double EXTERIOR_FOV=54;
    private final CameraType original;
    private final OrbitScene orbit=new OrbitScene();
    final int route;
    final Direction facing;
    final boolean mirrored;
    final SpacecraftMultiblock.Layout layout;
    final BlockPos seat;
    final Vec3 center;
    private int id, time, cruise, cruiseDuration, gap;
    private int releaseTick=-1, previousReleaseTick=-1;
    private int orbitLight=LightTexture.FULL_BRIGHT;
    private Shot cabinView;
    private long lastFrame=Util.getMillis();
    private float skyClock;
    private float cabinRoll;
    private boolean skipped, incoming, acknowledged, newLaunch;

    private FlightCinema(FlightEntity f, CameraType original) {
        this.original=original;
        route=f.journey();
        facing=f.facing();
        mirrored=f.mirrored();
        layout=f.layout();
        seat=f.seatOffset();
        var pivot=f.vehicle().pivot(layout);
        center=new Vec3((3-pivot.getX()-.5)*(mirrored?-1:1),14-pivot.getY(),5-pivot.getZ()-.5)
                .yRot(-facing.toYRot()*Mth.DEG_TO_RAD);
    }

    private static FlightEntity local(Minecraft mc) {
        return mc.player!=null && mc.player.getVehicle() instanceof FlightEntity f && f.journey()!=0 && !f.secondary()?f:null;
    }

    private static void update(Minecraft mc,FlightEntity f) {
        if (current==null || current.route!=f.journey() || (!f.descending() && current.id!=f.getId())) {
            var original=current==null?mc.options.getCameraType():current.original;
            end(mc);
            current=new FlightCinema(f,original);
        }
        if (current.id!=f.getId()) {
            mc.gui.setOverlayMessage(Component.empty(),false);
            current.acknowledged=false;
        }
        current.id=f.getId();
        current.incoming=f.descending();
        current.time=f.clock();
        current.cruise=f.cruiseStart();
        current.cruiseDuration=f.cruiseDuration();
        current.newLaunch=f.newLaunch();
        if(current.releaseTick!=f.lastRelease()){
            current.previousReleaseTick=current.releaseTick;
            current.releaseTick=f.lastRelease();
        }
        current.gap=0;
        if (!mc.options.getCameraType().isFirstPerson()) mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    private static void end(Minecraft mc) {
        if (current!=null) {
            current.orbit.close(mc);
            mc.options.setCameraType(current.original);
        }
        current=null;
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        end(Minecraft.getInstance());
        escapeHeld=false;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        var f=local(mc);
        if (f==null) {
            // The respawn packet replaces both the local player and the level. Keep only visual data.
            if (current!=null) {
                ++current.gap;
                boolean loading=mc.screen instanceof ReceivingLevelScreen;
                if (mc.getConnection()==null || !loading && (!current.crossing() || current.gap>MAX_WAIT
                        || mc.player!=null && (mc.player.getVehicle() instanceof FlightEntity
                        || mc.player.getVehicle() instanceof com.immersiveaeronautics.flight.CabinSeat))) end(mc);
            }
            return;
        }
        update(mc,f);
        if (current.incoming && !current.acknowledged && !(mc.screen instanceof ReceivingLevelScreen)
                && mc.level!=null && mc.level.hasChunkAt(f.blockPosition())) {
            PacketDistributor.sendToServer(new ApproachReady(f.getId()));
            current.acknowledged=true;
        }
    }

    private boolean crossing() { return !incoming && time>=cruise+cruiseDuration-40 || incoming && time<5; }
    private boolean external() { return exterior(incoming,earthSide(),time,cruise,skipped); }
    private boolean earthSide() { return (route==FlightEntity.MOON)!=incoming; }
    private boolean space() { return incoming?time<LANDING_SHOT:time>=cruise-(earthSide()?EARTH_ATMOSPHERE:0); }

    public static boolean consumeEscape(int action) {
        if (action==GLFW.GLFW_RELEASE) { escapeHeld=false; return false; }
        if (action==GLFW.GLFW_REPEAT) return escapeHeld;
        var mc=Minecraft.getInstance();
        if (current==null || !current.external() || mc.getOverlay()!=null
                || mc.screen!=null && !(mc.screen instanceof ReceivingLevelScreen)) return false;
        current.skipped=true;
        escapeHeld=true;
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        return true;
    }

    public record Shot(double x,double y,double z,float yaw,float pitch) {}

    public static Shot camera(Entity rider,float partial) {
        var mc=Minecraft.getInstance();
        if (rider!=mc.player) return null;
        var f=local(mc);
        if (f==null) return null;
        update(mc,f);
        if (!current.external()) return null;
        float tick=f.clock()+partial;
        var origin=f.getPosition(partial);
        var shot=current.incoming?current.arrivalCamera(tick):current.climbCamera(tick,origin.y-f.padY());
        return new Shot(origin.x+shot.x,origin.y+shot.y,origin.z+shot.z,shot.yaw,shot.pitch);
    }

    private Shot follow(float angle,double distance,double dy) {
        float yaw=facing.toYRot()+angle;
        double theta=Math.toRadians(yaw);
        return new Shot(center.x+Math.sin(theta)*distance,center.y+dy,center.z-Math.cos(theta)*distance,
                yaw,(float)Math.toDegrees(Math.atan2(dy,distance)));
    }

    private Shot climbCamera(float tick,double liftFromPad) {
        if(newLaunch){
            float tracking=smooth((tick-COUNTDOWN-18)/44);
            float climb=smooth((tick-PAD_SHOT)/(cruise-PAD_SHOT));
            float separation=Math.max(releaseFraming(tick,releaseTick),releaseFraming(tick,previousReleaseTick));
            float angle=Mth.lerp(climb,32,DEPARTURE_ANGLE);
            double distance=Mth.lerp(climb,32,43)+9*separation;
            var shot=follow(Mth.lerp(separation,angle,10),distance,Mth.lerp(tracking,-10,-5)+5*separation);
            double padHold=Math.min(liftFromPad,12)*(1-tracking);
            float pitch=(float)Math.toDegrees(Math.atan2(shot.y-center.y-padHold+4*(1-tracking),distance));
            return new Shot(shot.x,shot.y-padHold,shot.z,shot.yaw,pitch);
        }
        float progress=Math.clamp((tick-PAD_SHOT)/(LIFTOFF_END-PAD_SHOT),0,1);
        float track=smooth(progress);
        float lift=Mth.sin(Mth.PI*progress);
        return follow(Mth.lerp(track,12,DEPARTURE_ANGLE),Mth.lerp(track,34,43),Mth.lerp(track,-8,-5)+16*lift*lift);
    }

    private Shot arrivalCamera(float tick) {
        float landing=smooth((tick-LANDING_SHOT)/(APPROACH+LANDING-LANDING_SHOT));
        return follow(Mth.lerp(landing,DEPARTURE_ANGLE,-44),Mth.lerp(landing,43,36),Mth.lerp(landing,16,10));
    }

    private static float releaseFraming(float tick,int release) {
        if(release<0)return 0;
        float age=tick-release;
        return smooth(age/5)*(1-smooth((age-24)/16));
    }

    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov event) {
        if (current!=null && current.external() && event.usedConfiguredFov()) event.setFOV(EXTERIOR_FOV);
    }
    @SubscribeEvent public static void hands(RenderHandEvent event) {
        if (current!=null && current.external()) event.setCanceled(true);
    }
    @SubscribeEvent public static void shake(ViewportEvent.ComputeCameraAngles event) {
        if (current==null || current.external()) return;
        double t=current.time+event.getPartialTick();
        double impact=current.incoming?APPROACH+LANDING-4:COUNTDOWN;
        double scale=Minecraft.getInstance().options.screenEffectScale().get();
        double launch=current.incoming?0:1-smooth((float)(t-COUNTDOWN)/(current.cruise-COUNTDOWN));
        if (t<COUNTDOWN) launch=0;
        double reentry=heat(current.earthSide(),current.incoming,t);
        double touchdown=Math.max(0,1-Math.abs(t-impact)/19)*(current.earthSide()?1:.25);
        double amplitude=scale*(.35*launch+1.5*reentry+.35*touchdown);
        event.setPitch(event.getPitch()+(float)(Math.sin(t*1.7)*amplitude));
        event.setRoll(event.getRoll()+(float)(Math.cos(t*1.25)*amplitude*.6));
        current.cabinRoll=event.getRoll();
    }

    @SubscribeEvent public static void afterLevel(RenderLevelStageEvent event) {
        var mc=Minecraft.getInstance();
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_LEVEL || current==null
                || mc.screen instanceof ReceivingLevelScreen) return;
        // The game's first-person hand pass follows AFTER_LEVEL, so it appears over the cabin scene.
        current.drawScene(mc,event.getPartialTick().getGameTimeDeltaPartialTick(true),false);
    }
    @SubscribeEvent public static void hud(RenderGuiEvent.Pre event) {
        var mc=Minecraft.getInstance();
        if (current==null || mc.screen instanceof ReceivingLevelScreen) return;
        current.drawHud(mc,event.getGuiGraphics(),event.getPartialTick().getGameTimeDeltaPartialTick(false),false);
        if (current.external()) event.setCanceled(true);
    }
    @SubscribeEvent public static void loading(ScreenEvent.Render.Pre event) {
        if (event.getScreen() instanceof ReceivingLevelScreen && current!=null) {
            var mc=Minecraft.getInstance();
            event.getGuiGraphics().flush();
            current.drawScene(mc,0,true);
            current.drawHud(mc,event.getGuiGraphics(),0,true);
            event.setCanceled(true); // Keep the vanilla screen ticking and closing normally.
        }
    }

    private static float smooth(float fraction) {
        float t=Math.clamp(fraction,0,1);
        return t*t*(3-2*t);
    }

    private Shot cabin(Minecraft mc,FlightEntity flight,float partial) {
        var camera=mc.gameRenderer.getMainCamera();
        if (flight!=null && camera.getEntity()==mc.player && !camera.isDetached()) {
            var eye=camera.getPosition().subtract(flight.getPosition(partial));
            cabinView=new Shot(eye.x,eye.y,eye.z,camera.getYRot(),camera.getXRot());
        }
        if (cabinView!=null) return cabinView;
        float yaw=mc.player==null?facing.toYRot()-180:mc.player.getViewYRot(partial);
        float pitch=mc.player==null?0:mc.player.getViewXRot(partial);
        return new Shot(seat.getX(),seat.getY()+1.62,seat.getZ(),yaw,pitch);
    }

    private float orbitOpacity(float tick) {
        if (incoming) return 1-smooth((tick-LEVEL_OUT-16)/(LANDING_SHOT-LEVEL_OUT-16));
        int atmosphere=earthSide()?EARTH_ATMOSPHERE:0;
        return smooth((tick-cruise+atmosphere)/(atmosphere+SKY_BLEND));
    }

    private void drawScene(Minecraft mc,float partial,boolean loading) {
        float tick=time+partial;
        long now=Util.getMillis();
        skyClock+=Math.clamp((now-lastFrame)/50f,0,2);
        lastFrame=now;
        if (space() || loading || gap>0) {
            var flight=loading?null:local(mc);
            float opacity=flight==null?1:orbitOpacity(tick);
            if (opacity>0) {
                boolean outside=external() && !loading && gap==0;
                var shot=outside?arrivalCamera(tick):cabin(mc,flight,partial);
                if (flight!=null) orbitLight=mc.getEntityRenderDispatcher().getPackedLightCoords(flight,partial);
                float atmosphere=earthSide()?(incoming?smooth((tick-ENTRY_END)/(LEVEL_OUT-ENTRY_END)):1-opacity):0;
                float heat=heat(earthSide(),incoming,tick);
                double fov=outside?EXTERIOR_FOV:mc.options.fov().get();
                orbit.draw(mc,this,shot,fov,outside?0:cabinRoll,opacity,atmosphere,orbitLight,
                        attitude(earthSide(),incoming,tick),skyClock*.015f,outside,heat);
            }
        }
    }

    private void drawHud(Minecraft mc,GuiGraphics g,float partial,boolean loading) {
        float tick=time+partial;
        if (!incoming && time<COUNTDOWN) {
            int seconds=(COUNTDOWN-time+19)/20;
            g.drawCenteredString(mc.font,Component.translatable("flight.immersive_aeronautics.countdown",seconds),
                    g.guiWidth()/2,g.guiHeight()/3,0xffffd89d);
        }
        if (external()) g.drawString(mc.font,SKIP,g.guiWidth()-mc.font.width(SKIP)-10,9,0xffdedede,true);
        if (!external()) {
            String phase=loading || gap>0?"crossing":incoming?
                    (time>=LANDING_SHOT?"landing":earthSide() && time>=ENTRY_END && time<LEVEL_OUT?"reentry":"approach"):
                    time<COUNTDOWN?"ready":time<cruise?"ascent":"coast";
            g.drawCenteredString(mc.font,Component.translatable("flight.immersive_aeronautics.phase."+phase),
                    g.guiWidth()/2,g.guiHeight()-42,0xffdedede);
            float hot=heat(earthSide(),incoming,tick);
            if (hot>0) g.drawCenteredString(mc.font,Component.translatable("flight.immersive_aeronautics.heating",
                    Math.round(hot*100)),g.guiWidth()/2,g.guiHeight()-54,0xffffad43);
        }
    }
}
