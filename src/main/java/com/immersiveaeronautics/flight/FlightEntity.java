package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineMenu;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** The entity is anchored at the controller block center, so all eight template transforms match the static model. */
public final class FlightEntity extends Entity {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, ImmersiveAeronautics.MOD_ID);
    public static final Supplier<EntityType<FlightEntity>> TYPE = TYPES.register("flight", () ->
            EntityType.Builder.<FlightEntity>of(FlightEntity::new,MobCategory.MISC).sized(1,1)
                    .clientTrackingRange(12).updateInterval(1).fireImmune().build("immersive_aeronautics:flight"));
    public static final Supplier<EntityType<CabinSeat>> CABIN_SEAT = TYPES.register("cabin_seat", () ->
            EntityType.Builder.<CabinSeat>of(CabinSeat::new,MobCategory.MISC).sized(.88f,.94f)
                    .clientTrackingRange(5).fireImmune().build("immersive_aeronautics:cabin_seat"));
    private static final EntityDataAccessor<Integer> MODEL = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> SEAT = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.BLOCK_POS);
    public static final int TRIAL = 4, MOON = 5, HOME = 6;
    // Old in-flight snapshots retain their original path. All attached bodies use the same clock.
    private int ascentTicks=120;
    private double slowdown=.35;

    public static int climbDuration(int stock,int cost) {
        return 108+(int)Math.round(24d*cost/Math.max(cost,stock));
    }
    private static final EntityDataAccessor<Integer> JOURNEY = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CLOCK = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> CRUISE_DURATION = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LAST_RELEASE = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> PAD_Y = SynchedEntityData.defineId(FlightEntity.class, EntityDataSerializers.INT);
    private boolean ready;
    private boolean diveApproach;

    // A separate flag leaves old in-flight saves, tests and ordinary local flights on their original clock.
    private void startJourney(int destination) {
        startJourney(destination, FlightSequence.CRUISE);
    }

    private void startJourney(int destination, int cruiseDuration) {
        route = destination;
        entityData.set(JOURNEY, (ascentTicks << 8) | destination);
        entityData.set(CRUISE_DURATION, cruiseDuration);
    }
    public int journey() { return entityData.get(JOURNEY) & 255; }
    public int cruiseStart() { return FlightSequence.COUNTDOWN + (entityData.get(JOURNEY) >>> 8); }
    public int cruiseDuration() { return entityData.get(CRUISE_DURATION); }
    public int clock() { return entityData.get(CLOCK); }
    public int lastRelease() { return entityData.get(LAST_RELEASE); }
    public int padY() { return entityData.get(PAD_Y); }
    public BlockPos seatOffset() { return entityData.get(SEAT); }
    void confirmApproach(net.minecraft.world.entity.player.Player rider) {
        if (descending() && rider.getUUID().equals(pilot)) ready = true;
    }

    private FlightBody body;
    private UUID pilot;
    private int route, elapsed, height, waiting;
    private BlockPos target;
    private boolean releasing;
    private UUID launchVehicle;
    private Direction outward;
    private BoosterSeparation separation;
    private int separationTicks;
    private Vec3 nextPosition=Vec3.ZERO;
    private int steps;

    public FlightEntity(EntityType<? extends FlightEntity> type, Level level) {
        super(type,level);
        noPhysics = true;
        setNoGravity(true);
        setInvulnerable(true);
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener(ApproachReady::register);
        LunarTerrain.register(bus);
        LunarRoutes.register();
        NeoForge.EVENT_BUS.addListener(FlightEntity::onMount);
    }

    private static void onMount(EntityMountEvent event) {
        if (event.getEntityBeingMounted() instanceof FlightEntity ship && !ship.level().isClientSide
                && event.isDismounting() && !ship.releasing && ship.isAlive() && event.getEntityMounting().isAlive()
                && !event.getEntityMounting().isRemoved()) event.setCanceled(true);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(JOURNEY,0);
        builder.define(CLOCK,0);
        builder.define(CRUISE_DURATION,FlightSequence.LEGACY_CRUISE);
        builder.define(LAST_RELEASE,-1);
        builder.define(PAD_Y,0);
        builder.define(MODEL,0);
        builder.define(SEAT,BlockPos.ZERO);
    }

    // Bits 0..4 already exist in saved flights. An absent layout bit means the single-lock model.
    private static final int PAIRED = 32;
    private static final int NEW_LAUNCH = 64;
    private static final int CARGO = 128;
    public boolean newLaunch() { return (entityData.get(MODEL)&NEW_LAUNCH)!=0; }
    public SpacecraftMultiblock.Layout layout() {
        if ((entityData.get(MODEL)&CARGO)!=0) return SpacecraftMultiblock.Layout.CARGO;
        return (entityData.get(MODEL)&PAIRED)!=0 ? SpacecraftMultiblock.Layout.PAIRED : SpacecraftMultiblock.Layout.SINGLE;
    }
    public SpacecraftMultiblock vehicle() { return secondary() ? IAMultiblocks.BOOSTER : IAMultiblocks.SPACECRAFT; }
    public boolean secondary() { return (entityData.get(MODEL)&8)!=0; }
    public boolean mirrored() { return (entityData.get(MODEL)&4)!=0; }
    public Direction facing() { return Direction.from2DDataValue(entityData.get(MODEL)&3); }
    public boolean descending() { return (entityData.get(MODEL)&16)!=0; }
    public int flightTicks() { return elapsed; }
    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance<192*192; }
    @Override protected boolean canAddPassenger(Entity passenger) { return false; }
    @Override protected void positionRider(Entity rider, Entity.MoveFunction move) {
        var offset = entityData.get(SEAT);
        move.accept(rider,getX()+offset.getX(),getY()+offset.getY(),getZ()+offset.getZ());
        rider.fallDistance = 0;
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int count) {
        nextPosition=new Vec3(x,y,z);
        steps=Math.max(1,Math.min(3,count));
    }

    private static FlightEntity from(ServerLevel level,MachineBlockEntity machine,boolean secondary) {
        var body = FlightBody.capture(level,machine);
        if (body==null) return null;
        var flight = new FlightEntity(TYPE.get(),level);
        flight.body = body;
        flight.height = IAConfig.HEIGHT.get();
        var base = body.master();
        flight.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        flight.entityData.set(PAD_Y,base.getY());
        flight.entityData.set(MODEL,NEW_LAUNCH | machine.getBlockState().getValue(MachineBlock.FACING).get2DDataValue()
                | (IAMultiblocks.mirrored(machine)?4:0) | (secondary?8:0)
                | switch (SpacecraftMultiblock.layout(machine)) {
                    case CARGO -> PAIRED | CARGO;
                    case PAIRED -> PAIRED;
                    default -> 0;
                });
        if (!secondary)
            flight.entityData.set(SEAT,BlockPos.of(machine.getPersistentData().getLong("SeatPos")).subtract(base));
        return flight;
    }

    public static boolean isPilot(MachineBlockEntity m, ServerPlayer p) {
        return p.getVehicle() instanceof CabinSeat seat && seat.machine() == m;
    }

    private static boolean refuse(ServerPlayer p,String reason) {
        ImmersiveAeronautics.LOGGER.debug("Flight refused: {}",reason);
        if(p.containerMenu instanceof MachineMenu controls)controls.showRefusal(reason);
        p.displayClientMessage(Component.translatable("flight.immersive_aeronautics."+reason),true);
        return false;
    }

    /** Only a matching plate on an already formed neighbor counts. Air, ordinary blocks and unrelated machines are ignored. */
    public static List<MachineBlockEntity> attached(MachineBlockEntity m) {
        var level = m.getLevel();
        var result = new ArrayList<MachineBlockEntity>();
        if (level == null || !SpacecraftMultiblock.upgraded(m) || IAMultiblocks.formedTemplate(m)!=IAMultiblocks.SPACECRAFT) return result;
        Direction front = m.getBlockState().getValue(MachineBlock.FACING);
        var layout = SpacecraftMultiblock.layout(m);
        if (layout == SpacecraftMultiblock.Layout.CARGO) layout = SpacecraftMultiblock.Layout.PAIRED;
        Direction left = IAMultiblocks.mirrored(m) ? front.getCounterClockWise() : front.getClockWise();
        for (Direction side : new Direction[]{left,left.getOpposite()}) {
            // Main controller is on the forward half of the centre pair at (3,13,5).
            var plate = m.getBlockPos().below(9).relative(side,side==left ? 3 : 2);
            var booster = joint(m,plate,side);
            if (IAMultiblocks.formedTemplate(booster)!=IAMultiblocks.BOOSTER
                    || booster.getBlockState().getValue(MachineBlock.FACING)!=front
                    || SpacecraftMultiblock.layout(booster)!=layout) continue;
            if (layout==SpacecraftMultiblock.Layout.PAIRED) {
                var back = plate.relative(front.getOpposite());
                // Both halves of both locks must belong to this same pair of controllers.
                if (joint(m,back,side)!=booster || joint(m,plate.above(4),side)!=booster
                        || joint(m,back.above(4),side)!=booster) continue;
            }
            result.add(booster);
        }
        return result;
    }

    private static MachineBlockEntity joint(MachineBlockEntity m, BlockPos plate, Direction side) {
        var level=m.getLevel();
        var other=plate.relative(side);
        if (level.hasChunkAt(plate) && level.hasChunkAt(other)
                && level.getBlockEntity(plate) instanceof FormedPartBlockEntity a && a.masterPos().equals(m.getBlockPos())
                && a.port()!=null && a.port().type()==IndustrialPort.Type.SIDE_MOUNT && a.port().face()==side
                && level.getBlockEntity(other) instanceof FormedPartBlockEntity b
                && b.port()!=null && b.port().type()==IndustrialPort.Type.SIDE_MOUNT && b.port().face()==side.getOpposite())
            return b.master();
        return null;
    }

    public static boolean depart(MachineBlockEntity m,ServerPlayer p,int route) {
        if (!(m.getLevel() instanceof ServerLevel level) || p.level()!=level || !p.isAlive()
                || route<TRIAL || route>HOME || !isPilot(m,p) || IAMultiblocks.formedTemplate(m)!=IAMultiblocks.SPACECRAFT)
            return refuse(p,"pilot");
        if (!SpacecraftMultiblock.upgraded(m)) return refuse(p,"legacy");
        if (VehicleHatch.open(m)) return refuse(p,"close");
        if (route==HOME) {
            if (level.dimension()!=LunarRoutes.MOON || !m.getPersistentData().contains("EarthHome")) return refuse(p,"blocked");
        } else if (!m.isRunning() || level.dimension()!=Level.OVERWORLD || IAMultiblocks.hasRedstoneSignal(level,m.getBlockPos()))
            return refuse(p,"locked");
        var boosters = route == HOME ? List.<MachineBlockEntity>of() : attached(m);
        if (route != HOME && boosters.size() != 2) {
            if (p.containerMenu instanceof MachineMenu controls) controls.showRefusal("side_pair");
            return false;
        }
        int cost = (route==TRIAL?IAConfig.TEST_COST:IAConfig.MOON_COST).get();
        int stock=Integer.MAX_VALUE;
        for (int slot=0;slot<2;slot++) {
            var stack = m.inputTank(slot).getFluid();
            var expected=IAFluids.get(slot==0?"dinitrogen_tetroxide":"udmh");
            if (stack.getAmount()<cost || stack.getFluid()!=expected) {
                int missing=cost-(stack.getFluid()==expected?stack.getAmount():0);
                if(p.containerMenu instanceof MachineMenu controls)controls.showRefusal("empty");
                p.displayClientMessage(Component.translatable("flight.immersive_aeronautics.shortfall",
                        new net.neoforged.neoforge.fluids.FluidStack(expected,1).getHoverName(),missing),true);
                return false;
            }
            stock=Math.min(stock,stack.getAmount());
        }
        if (route==HOME) {
            var flight=from(level,m,false);
            if (flight==null || !flight.clearAbove(level,p)) return refuse(p,"overhead");
            flight.target=BlockPos.of(m.getPersistentData().getLong("EarthHome"));
            var home=level.getServer().overworld();
            if (!flight.body.clear(home,flight.target,null) || !flight.clearFlightPath(home,flight.target))
                return refuse(p,"blocked");
            flight.pilot=p.getUUID();
            flight.ascentTicks=FlightSequence.climb(120);
            flight.startJourney(HOME);
            debitLeg(m,flight.body,cost,level);
            return board(level,p,flight,List.of(flight));
        }
        var main = from(level,m,false);
        if (main==null) return refuse(p,"incomplete");
        if (!main.clearAbove(level,p)) return refuse(p,"overhead");
        main.ascentTicks=climbDuration(stock,cost);
        main.slowdown=.2+.2*cost/stock;
        main.route=route;
        if (route==MOON) {
            main.ascentTicks=FlightSequence.climb(main.ascentTicks);
            main.startJourney(route);
        }
        main.pilot=p.getUUID();
        main.target=route==MOON ? LunarRoutes.arrival(level,main.body) : m.getBlockPos();
        if (main.target==null) return refuse(p,"blocked");
        var group = new ArrayList<FlightEntity>();
        group.add(main);
        for (var booster : boosters) {
            if (!booster.isRunning() || IAMultiblocks.hasRedstoneSignal(level,booster.getBlockPos()))
                return refuse(p,"locked");
            var side = from(level,booster,true);
            if (side==null) return refuse(p,"incomplete");
            if (!side.clearAbove(level,p)) return refuse(p,"side_blocked");
            // Keep pre-upgrade reserves in the recovered tank blocks, outside the propulsion system.
            side.body.storeBoosterReserve(level, booster.inputTank(1).getFluid().copy());
            side.ascentTicks=main.ascentTicks;
            side.slowdown=main.slowdown;
            side.launchVehicle=main.getUUID();
            var flank=main.facing().getClockWise();
            var offset=booster.getBlockPos().subtract(m.getBlockPos());
            side.outward=offset.getX()*flank.getStepX()+offset.getZ()*flank.getStepZ()>0?flank:flank.getOpposite();
            if (route==MOON) side.startJourney(route);
            side.target = booster.getBlockPos();
            group.add(side);
        }
        debitLeg(m,main.body,cost,level);
        return board(level,p,main,group);
    }

    private static void debitLeg(MachineBlockEntity m, FlightBody body, int cost, ServerLevel level) {
        // Debit the snapshot only. A rejected spawn or mounting event leaves the original tanks untouched.
        var data=body.masterData();
        var reserved=new MachineBlockEntity(m.getBlockPos(),m.getBlockState());
        reserved.loadWithComponents(data.copy(),level.registryAccess());
        for(int i=0;i<2;i++) reserved.inputTank(i).drain(cost,EXECUTE);
        data.put("inputs",reserved.saveWithFullMetadata(level.registryAccess()).get("inputs"));
    }

    private static boolean board(ServerLevel level,ServerPlayer p,FlightEntity main,List<FlightEntity> group) {
        for (var flight : group) if (!level.addFreshEntity(flight)) {
            group.forEach(Entity::discard);
            return refuse(p,"spawn");
        }
        if (!p.startRiding(main,true)) {
            group.forEach(Entity::discard);
            return refuse(p,"spawn");
        }
        p.closeContainer();
        for (var flight : group) flight.body.remove(level);
        if (main.journey()==0) main.ignite(level);
        return true;
    }

    private void ignite(ServerLevel level) {
        if(newLaunch() && !descending()){
            level.playSound(null,blockPosition(),SoundEvents.GENERIC_EXPLODE.value(),SoundSource.PLAYERS,1.35f,.7f);
            level.playSound(null,blockPosition(),SoundEvents.FIREWORK_ROCKET_LAUNCH,SoundSource.PLAYERS,1.7f,.65f);
            return;
        }
        level.playSound(null,blockPosition(),SoundEvents.FIREWORK_ROCKET_LAUNCH,SoundSource.PLAYERS,1f,.55f);
    }

    private void releaseBooster(ServerLevel level,double speed) {
        descend();
        if(outward==null){
            level.playSound(null,blockPosition(),SoundEvents.IRON_TRAPDOOR_OPEN,SoundSource.BLOCKS,1,.6f);
            level.sendParticles(ParticleTypes.CLOUD,getX(),getY(),getZ(),18,.6,1,.6,.1);
            return;
        }
        var pad=body.master();
        var path=BoosterSeparation.start(getY()-pad.getY(),speed,height);
        Vec3 from=position();
        for(int tick=1;tick<=path.duration();tick++){
            Vec3 next=path.position(pad,outward,tick);
            if(!body.sweepClear(level,from,next)){
                path=new BoosterSeparation(path.lift(),path.speed(),0);
                break;
            }
            from=next;
        }
        separation=path;
        if(launchVehicle!=null && level.getEntity(launchVehicle) instanceof FlightEntity main)
            main.entityData.set(LAST_RELEASE,main.elapsed);
        level.playSound(null,blockPosition(),SoundEvents.PISTON_CONTRACT,SoundSource.BLOCKS,1.6f,.72f);
        for(double y:new double[]{getY()-4.5,getY()-.5})
            level.sendParticles(ParticleTypes.POOF,getX()-outward.getStepX()*1.65,y,getZ()-outward.getStepZ()*1.65,13,.25,.22,.25,.09);
    }

    // The new level receives exactly one moving hull. On rejected spawn/mount the caller docks it immediately.
    boolean approach(ServerLevel level, ServerPlayer player, BlockPos dock) {
        FlightEntity incoming=new FlightEntity(TYPE.get(),level);
        incoming.body=body;
        incoming.pilot=pilot;
        incoming.target=dock;
        incoming.height=height;
        incoming.ascentTicks=ascentTicks;
        incoming.entityData.set(MODEL,entityData.get(MODEL));
        incoming.entityData.set(SEAT,seatOffset());
        incoming.startJourney(route, cruiseDuration());
        incoming.diveApproach=true;
        incoming.descend();
        incoming.moveTo(dock.getX()+.5,dock.getY()+height,dock.getZ()+.5,0,0);
        if (!level.addFreshEntity(incoming)) return false;
        if (player.startRiding(incoming,true)) return true;
        incoming.discard();
        return false;
    }

    boolean clearFlightPath(ServerLevel level,BlockPos destination) {
        var shift=destination.subtract(body.master());
        // Use the occupied columns, so the landing gantry may stay alongside the door.
        var caps = new java.util.HashMap<Long,BlockPos>();
        for (var raw : body.blocks()) {
            var pos = BlockPos.of(((CompoundTag)raw).getLong("Pos")).offset(shift);
            caps.merge(pos.atY(0).asLong(),pos,(a,b) -> a.getY()>b.getY()?a:b);
        }
        for (var cap : caps.values()) {
            if (cap.getY()+height>=level.getMaxBuildHeight()) return false;
            for (int i=1;i<=height;i++) if (!level.isEmptyBlock(cap.above(i))) {
                ImmersiveAeronautics.LOGGER.debug("Occupied flight column at {} by {}",cap.above(i),level.getBlockState(cap.above(i)));
                return false;
            }
        }
        return true;
    }

    private boolean clearAbove(ServerLevel level,ServerPlayer p) {
        if (!clearFlightPath(level,body.master())) return false;
        if (!secondary()) {
            var data=body.flightData();
            var cabin=AABB.encapsulatingFullBlocks(BlockPos.of(data.getLong("CabinMin")),BlockPos.of(data.getLong("CabinMax")));
            if (!level.getEntities(p,cabin.inflate(.001),e -> e instanceof LivingEntity && !e.isSpectator()).isEmpty()) return false;
        }
        return true;
    }
    @Override public void tick() {
        super.tick();
        if (level().isClientSide) {
            if (steps>0) setPos(position().lerp(nextPosition,1.0/steps--));
            return;
        }
        if (!(level() instanceof ServerLevel level) || body==null) { discard(); return; }
        ServerPlayer player = pilot==null?null:level.getPlayerByUUID(pilot) instanceof ServerPlayer sp?sp:null;
        if (player!=null && (!player.isAlive() || !hasPassenger(player))) player=null;
        boolean arriving = journey()!=0 && descending() && !secondary() && route!=0;
        if (!secondary() && player==null && !arriving) {
            route=0;
            entityData.set(JOURNEY,0);
            descend();
        }
        if (arriving && player!=null && !ready) return;
        elapsed++;
        boolean trip=journey()!=0;
        entityData.set(CLOCK,elapsed);
        int climbTime=elapsed-(trip?FlightSequence.COUNTDOWN:0);
        if (!descending() && climbTime<=0) {
            if (!secondary() && climbTime%20==0) {
                if (climbTime==0) ignite(level);
                else level.playSound(null,blockPosition(),SoundEvents.NOTE_BLOCK_HAT.value(),SoundSource.BLOCKS,1f,1f);
            }
            if (climbTime>-20 && elapsed%2==0) exhaust(level);
            if (newLaunch() && climbTime>=-FlightSequence.IGNITION_LEAD && elapsed%2==0) padDust(level,climbTime);
            return;
        }
        if (!trip && player!=null && elapsed%10==0 && (arriving?getY()>target.getY():getY()>body.master().getY())) {
            player.displayClientMessage(Component.translatable("flight.immersive_aeronautics."+
                    (descending()?"descent":"climb"),blockPosition().getY()),true);
        }
        if (!descending()) {
            double t = Math.min(1,climbTime/(double)ascentTicks);
            double dy = height*(newLaunch()?FlightSequence.ascent(t,slowdown):t*(1+slowdown*(1-t)));
            double previousY=getY();
            setPos(getX(),body.master().getY()+dy,getZ());
            if(newLaunch() && climbTime<=34 && elapsed%2==0)padDust(level,climbTime);
            if (secondary() && climbTime >= ascentTicks / 2) {
                releaseBooster(level,getY()-previousY);
            } else if (climbTime>=ascentTicks) {
                if (trip && !secondary() && climbTime<ascentTicks+cruiseDuration()) return;
                if ((route==MOON || route==HOME) && player!=null && !secondary()) {
                    releasing=true;
                    if (LunarRoutes.transfer(this,body,target,player,route)) { discard(); return; }
                    releasing=false;
                    route=0;
                    entityData.set(JOURNEY,0);
                    refuse(player,"blocked");
                }
                descend();
            }
        } else {
            BlockPos dock=arriving?target:body.master();
            if(separation!=null){
                int nextTick=Math.min(separationTicks+1,separation.duration());
                Vec3 next=separation.position(dock,outward,nextTick);
                if(!body.sweepClear(level,position(),next))return;
                separationTicks=nextTick;
                setPos(next);
            }else{
                double y = arriving ? dock.getY()+height*(diveApproach?FlightSequence.descent(elapsed,journey()==HOME):FlightSequence.legacyDescent(elapsed))
                        : Math.max(dock.getY(),getY()-(secondary()?1.2:.65));
                setPos(getX(),y,getZ());
            }
            if (arriving && diveApproach && elapsed==FlightSequence.APPROACH) ignite(level);
            if (getY()<=dock.getY() && (elapsed%5==0 || elapsed<6)) {
                if (!body.clear(level,dock,player)) {
                    if (player!=null) {
                        if (waiting%40==0) refuse(player,"waiting");
                        // A solo player must be able to clear the obstruction. Keep the hull in escrow.
                        waiting+=5;
                        if (waiting>=100) {
                            var outside=LunarRoutes.exit(level,player,dock);
                            if(outside!=null) {
                                releasing=true;
                                player.stopRiding();
                                player.teleportTo(outside.x,outside.y,outside.z);
                                player.fallDistance=0;
                                pilot=null;
                            }
                        }
                    }
                    return;
                }
                releasing=true;
                if (player!=null) player.stopRiding();
                var landed = body.place(level,dock,secondary());
                if (arriving && landed!=null) {
                    LunarRoutes.finish(landed,player,route);
                    level.sendParticles(ParticleTypes.CLOUD,getX(),getY()-vehicle().pivot(layout()).getY(),getZ(),45,3,.25,3,.06);
                } else if (player!=null && landed!=null && level.dimension()==LunarRoutes.MOON) {
                    // A newly obstructed home pad returns the pilot to the sealed lunar cabin.
                    landed.seat(player);
                } else if (player!=null && landed!=null) {
                    LunarRoutes.standInCabin(landed,player);
                    if (route==TRIAL) Milestones.award(player,"trial");
                }
                level.playSound(null,blockPosition(),SoundEvents.IRON_GOLEM_STEP,SoundSource.BLOCKS,1,.75f);
                discard();
                return;
            }
        }
        if (elapsed%2==0 && (!arriving || elapsed>FlightSequence.APPROACH)) exhaust(level);
    }

    private void padDust(ServerLevel level,int climbTime) {
        double y=body.master().getY()-vehicle().pivot(layout()).getY()+.22;
        double spread=1.2+Math.max(0,climbTime)*.14;
        double bell=climbTime<0?FlightSequence.ease((climbTime+FlightSequence.IGNITION_LEAD)/12.0)
                :1-FlightSequence.ease(climbTime/35.0);
        int count=(int)(bell*(secondary()?10:26));
        if(count>0)level.sendParticles(ParticleTypes.CLOUD,getX(),y,getZ(),count,spread,.18,spread,.06);
        if(climbTime>=-2 && climbTime<18)
            level.sendParticles(ParticleTypes.FLAME,getX(),y+.08,getZ(),secondary()?5:10,spread*.65,.1,spread*.65,.035);
    }

    public Vec3 nozzlePosition(Vec3 anchor) {
        var front=facing();
        var left=mirrored()?front.getCounterClockWise():front.getClockWise();
        double offset=secondary() && layout()!=SpacecraftMultiblock.Layout.PAIRED ? 0 : .5;
        return anchor.add(offset*(left.getStepX()-front.getStepX()),-vehicle().pivot(layout()).getY(),
                offset*(left.getStepZ()-front.getStepZ()));
    }

    private void exhaust(ServerLevel level) {
        var nozzle=nozzlePosition(position());
        double x=nozzle.x,y=nozzle.y,z=nozzle.z;
        if (!descending()) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,x,y,z,3,.5,.35,.5,.02);
        else if (journey()!=0 && !secondary() && getY()<target.getY()+4)
            level.sendParticles(ParticleTypes.CLOUD,x,y,z,6,2,.15,2,.05);
        if (!descending()) level.sendParticles(ParticleTypes.FLAME,x,y-.5,z,8,.55,.55,.55,.05);
        else if (journey()!=0 && !secondary() && elapsed<FlightSequence.APPROACH+FlightSequence.LANDING-20) {
            int flames=elapsed<=FlightSequence.APPROACH+4?14:7;
            level.sendParticles(ParticleTypes.FLAME,x,y-2,z,flames,.42,.60,.42,.035);
        }
        if (!descending() && !newLaunch() && elapsed%16==0) level.playSound(null,blockPosition(),SoundEvents.FIRECHARGE_USE,
                SoundSource.BLOCKS,1.2f,.55f);
    }

    private void descend() { entityData.set(MODEL,entityData.get(MODEL)|16); }

    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if (body!=null) tag.put("Hull",body.data);
        if (pilot!=null) tag.putUUID("Pilot",pilot);
        if (target!=null) tag.putLong("Target",target.asLong());
        tag.putInt("Route",route);
        tag.putBoolean("Journey",journey()!=0);
        tag.putInt("CruiseDuration",cruiseDuration());
        tag.putInt("Time",elapsed);
        tag.putBoolean("DiveApproach",diveApproach);
        tag.putInt("Travel",height);
        tag.putInt("AscentTicks",ascentTicks);
        tag.putDouble("Slowdown",slowdown);
        tag.putInt("Model",entityData.get(MODEL));
        tag.putLong("Seat",entityData.get(SEAT).asLong());
        if(launchVehicle!=null)tag.putUUID("LaunchVehicle",launchVehicle);
        if(outward!=null)tag.putString("Outward",outward.getName());
        if(separation!=null){
            tag.put("BoosterSeparation",separation.save());
            tag.putInt("SeparationTicks",separationTicks);
        }
        tag.putInt("LastRelease",lastRelease());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Hull")) body=FlightBody.read(tag.getCompound("Hull"));
        if (tag.hasUUID("Pilot")) pilot=tag.getUUID("Pilot");
        target=BlockPos.of(tag.getLong("Target"));
        route=tag.getInt("Route");
        elapsed=tag.getInt("Time");
        diveApproach=tag.getBoolean("DiveApproach");
        height=tag.getInt("Travel");
        if(tag.contains("AscentTicks")){
            ascentTicks=Math.clamp(tag.getInt("AscentTicks"),108,132);
            slowdown=Math.clamp(tag.getDouble("Slowdown"),.2,.4);
        }
        entityData.set(JOURNEY,0);
        entityData.set(CLOCK,0);
        if (tag.getBoolean("Journey")) {
            ascentTicks=Math.clamp(tag.getInt("AscentTicks"),216,264);
            int duration=tag.getInt("CruiseDuration");
            startJourney(route,duration>0?duration:FlightSequence.LEGACY_CRUISE);
            entityData.set(CLOCK,elapsed);
        }
        entityData.set(MODEL,tag.getInt("Model"));
        entityData.set(SEAT,BlockPos.of(tag.getLong("Seat")));
        entityData.set(CLOCK,elapsed);
        if(body!=null)entityData.set(PAD_Y,body.master().getY());
        launchVehicle=tag.hasUUID("LaunchVehicle")?tag.getUUID("LaunchVehicle"):null;
        outward=Direction.byName(tag.getString("Outward"));
        separation=outward!=null && tag.contains("BoosterSeparation")?BoosterSeparation.read(tag.getCompound("BoosterSeparation")):null;
        separationTicks=tag.getInt("SeparationTicks");
        entityData.set(LAST_RELEASE,tag.contains("LastRelease")?tag.getInt("LastRelease"):-1);
    }
}
