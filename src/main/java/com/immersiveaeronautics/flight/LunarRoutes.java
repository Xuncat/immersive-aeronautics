package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.immersiveaeronautics.habitat.RoomBreathing;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Set;

public final class LunarRoutes {
    private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID,"moon");
    public static final ResourceKey<Level> MOON=ResourceKey.create(Registries.DIMENSION,ID);
    private static final String TIMER="IA_OutsideTicks";
    private LunarRoutes() {}
    // Integrated servers store a second copy of the local player in level.dat.
    // Commit the player and both worlds together after the flight entity has been discarded.
    private static net.minecraft.server.MinecraftServer pending;
    static void register() {
        NeoForge.EVENT_BUS.addListener(LunarRoutes::tick);
        NeoForge.EVENT_BUS.addListener(LunarRoutes::fall);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) -> {
            if (e.getFrom()==MOON && e.getEntity() instanceof ServerPlayer player) clear(player);
        });
        NeoForge.EVENT_BUS.addListener(LunarRoutes::commitTrip);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent e)->{
            if(pending==e.getServer())pending=null;
        });
    }
    private static void checkpoint(ServerPlayer player){
        if(player.server.isSingleplayer()) pending=player.server;
    }
    private static void commitTrip(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event){
        var server=event.getServer();
        if(pending!=server)return;
        pending=null;
        server.saveEverything(true,true,false);
    }

    static int ground(ServerLevel world,int x,int z) {
        world.getChunk(x>>4,z>>4);
        return world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
    }

    /** Map only the horizontal axes. Floor keeps negative coordinates in the correct cell. */
    public static BlockPos project(DimensionType from,DimensionType to,BlockPos origin) {
        double scale=from.coordinateScale()/to.coordinateScale();
        return BlockPos.containing(origin.getX()*scale,origin.getY(),origin.getZ()*scale);
    }

    static BlockPos arrival(ServerLevel from,FlightBody body) {
        var target=from.dimension()==MOON ? from.getServer().overworld() : from.getServer().getLevel(MOON);
        if(target==null)return null;
        var center=project(from.dimensionType(),target.dimensionType(),body.master());
        if(!target.getWorldBorder().isWithinBounds(center))return null;
        var pos=body.landing(target,center);
        if(pos!=null)return pos;
        for(int distance:new int[]{16,32}) {
            for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL) {
                pos=body.landing(target,center.relative(direction,distance));
                if(pos!=null)return pos;
            }
        }
        return null;
    }

    private static boolean safe(ServerLevel level,ServerPlayer p,Vec3 v) {
        var pos=BlockPos.containing(v);
        var box=p.getDimensions(Pose.STANDING).makeBoundingBox(v.x,v.y,v.z);
        return level.isInWorldBounds(pos.above()) && level.getWorldBorder().isWithinBounds(pos)
                && level.noCollision(p,box) && !level.containsAnyLiquid(box)
                && level.getBlockState(pos.below()).isCollisionShapeFullBlock(level,pos.below());
    }
    static Vec3 exit(ServerLevel level,ServerPlayer p,BlockPos center) {
        for(var side:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            var pos=center.relative(side,7);
            var v=Vec3.atBottomCenterOf(pos.atY(ground(level,pos.getX(),pos.getZ())));
            if (safe(level,p,v)) return v;
        }
        return null;
    }
    private static boolean cross(ServerPlayer p,ServerLevel target,Vec3 v) {
        p.closeContainer();
        return p.teleportTo(target,v.x,v.y,v.z,Set.of(),p.getYRot(),0) && p.level()==target;
    }
    static boolean transfer(FlightEntity flight, FlightBody body, BlockPos target, ServerPlayer p, int route) {
        boolean outbound=route==FlightEntity.MOON;
        var level=outbound?p.server.getLevel(MOON):p.server.overworld();
        if (target==null || level==null || !body.clear(level,target,null)
                || flight.journey()!=0 && !flight.clearFlightPath(level,target)) return false;
        if ((outbound || !body.flightData().contains("EarthHome"))
                && !target.equals(body.landing(level,target))) return false;
        var data=body.flightData();
        var seat=BlockPos.of(data.getLong("SeatPos")).offset(target.subtract(body.master()));
        var at=Vec3.atBottomCenterOf(seat);
        // Recheck the destination immediately before crossing. Never debit or build a second ship.
        p.stopRiding();
        if (!cross(p,level,at)) {
            if (p.level()==flight.level()) p.startRiding(flight,true);
            return false;
        }
        if (outbound) data.putLong("EarthHome",body.master().asLong());
        else data.remove("EarthHome");
        if (flight.journey()==0 || !flight.approach(level,p,target))
            finish(body.place(level,target,false),p,route);
        checkpoint(p);
        return true;
    }

    static void finish(MachineBlockEntity docked,ServerPlayer p,int route) {
        if (p==null) return;
        if (route==FlightEntity.MOON) {
            if (!docked.seat(p)) {
                ImmersiveAeronautics.LOGGER.warn("Moon landing completed without seat at {}",docked.getBlockPos());
                standInCabin(docked,p);
            }
            p.displayClientMessage(Component.translatable("flight.immersive_aeronautics.safe"),true);
            Milestones.award(p,"moon");
        } else {
            standInCabin(docked,p);
            Milestones.award(p,"home");
        }
        checkpoint(p);
    }

    static void standInCabin(MachineBlockEntity docked,ServerPlayer p) {
        var at=CabinSeat.standingPosition(docked,p);
        p.teleportTo(at.x,at.y,at.z);
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        clear(p);
    }

    // Only the walking modifier belongs to us. Apply it before vanilla subtracts the safe distance,
    // leaving landing blocks, equipment and other damage multipliers intact.
    private static void fall(net.neoforged.neoforge.event.entity.living.LivingFallEvent event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.player.Player player)) return;
        var gravity = player.getAttribute(Attributes.GRAVITY);
        var lunar = gravity == null ? null : gravity.getModifier(ID);
        if (lunar != null) event.setDistance((float)(event.getDistance() * (1 + lunar.amount())));
    }

    private static void clear(ServerPlayer p) {
        RoomBreathing.update(p, false);
        var t=p.getPersistentData();
        t.remove(TIMER);
        var gravity=p.getAttribute(Attributes.GRAVITY);
        if(gravity!=null) gravity.removeModifier(ID);
    }
    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Milestones.tick(p);
        var tag=p.getPersistentData();
        var gravity=p.getAttribute(Attributes.GRAVITY);
        if (p.level().dimension()!=MOON || !p.isAlive()) {
            RoomBreathing.update(p, false);
            if (tag.contains(TIMER)||gravity!=null && gravity.hasModifier(ID)) clear(p);
            return;
        }
        if (p.getVehicle() instanceof FlightEntity) {
            clear(p);
            return;
        }
        var cabin=p.level().getEntitiesOfClass(CabinSeat.class,p.getBoundingBox().inflate(12),
                seat->seat.machine()!=null && seat.machine().containsCabin(p.blockPosition()));
        if (!cabin.isEmpty()) {
            clear(p);
            return;
        }
        if (gravity!=null) {
            double amount=IAConfig.GRAVITY.get()-1;
            var mod=gravity.getModifier(ID);
            if (mod==null || mod.amount()!=amount) gravity.addOrUpdateTransientModifier(
                    new AttributeModifier(ID,amount,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        boolean exempt = p.isCreative() || p.isSpectator();
        boolean supplied = !exempt && HabitatAir.breathe(p.serverLevel(), p);
        RoomBreathing.update(p, supplied);
        Milestones.outside(p, supplied);
        if (exempt || supplied || OxygenTankItem.breathe(p)) {
            tag.remove(TIMER);
            return;
        }
        if (!tag.contains(TIMER)) p.displayClientMessage(Component.translatable("flight.immersive_aeronautics.exposure"),true);
        int count=tag.getInt(TIMER)+1;
        if (count>=IAConfig.DAMAGE_TICKS.get()) {
            if (IAConfig.DAMAGE.get()>0) p.hurt(p.damageSources().generic(),IAConfig.DAMAGE.get().floatValue());
            count=0;
        }
        tag.putInt(TIMER,count);
    }
}
