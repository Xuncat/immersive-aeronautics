package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.flight.*;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID)
public final class FlightSmokeServer {
    static volatile boolean finished;
    private static ServerPlayer pilot;
    private static MachineBlockEntity ship;
    private static int ticks,returnAt;
    private static boolean launched,returned;
    private static final BlockPos BASE=new BlockPos(1200,192,1200);
    private static int held;
    private static BlockPos expectedHome=BASE.offset(3,13,5);

    @SubscribeEvent public static void holdApproach(ServerTickEvent.Pre event) throws ReflectiveOperationException {
        if(!Boolean.getBoolean("ia.cabinWaitSmoke") || pilot==null
                || !(pilot.getVehicle() instanceof FlightEntity flight) || !flight.descending()
                || flight.journey()!=FlightEntity.MOON || held>FlightSequence.MAX_WAIT+40) return;
        var ready=FlightEntity.class.getDeclaredField("ready");
        ready.setAccessible(true);
        held++;
        if(held==FlightSequence.MAX_WAIT+2)
            require(flight.clock()==0,"approach remains held beyond the old 30 second timeout");
        ready.setBoolean(flight,held>FlightSequence.MAX_WAIT+40);
    }

    static void require(boolean ok,String text) {
        if(!ok) throw new IllegalStateException("CABIN_SMOKE "+text);
        ImmersiveAeronautics.LOGGER.info("CABIN_SMOKE {}",text);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(Boolean.getBoolean("ia.cabinSmoke") && event.getEntity() instanceof ServerPlayer p) {
            pilot=p;
            if(Boolean.getBoolean("ia.cabinResumeSmoke")) {
                launched=true;
                returned=true;
                returnAt=-500;
            }
        }
    }
    private static MachineBlockEntity build(IndustrialMultiblock template,BlockPos base,Mirror mirror) {
        var level=pilot.server.overworld();
        for(var info:template.getStructure(level)) {
            var at=TemplateMultiblock.withSettingsAndOffset(base,info.pos(),mirror,Rotation.NONE);
            level.setBlock(at,info.state().mirror(mirror),Block.UPDATE_ALL);
            if(info.nbt()!=null && level.getBlockEntity(at)!=null)
                level.getBlockEntity(at).loadWithComponents(info.nbt(),level.registryAccess());
        }
        var trigger=TemplateMultiblock.withSettingsAndOffset(base,template.getTriggerOffset(),mirror,Rotation.NONE);
        require(template.createStructure(level,trigger,Direction.SOUTH,pilot),"formed "+template.getUniqueName());
        var master=TemplateMultiblock.withSettingsAndOffset(base,template.getMasterFromOriginOffset(),mirror,Rotation.NONE);
        var machine=(MachineBlockEntity)level.getBlockEntity(master);
        machine.setRunning(true);
        return machine;
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(pilot==null || pilot.isRemoved()) return;
        ticks++;
        if(ticks==30 && !Boolean.getBoolean("ia.cabinResumeSmoke")) {
            pilot.setGameMode(GameType.CREATIVE);
            pilot.teleportTo(pilot.server.overworld(),1202,207,1210,180,0);
            var level=pilot.server.overworld();
            for(var at:BlockPos.betweenClosed(BASE.offset(-5,-1,-3),BASE.offset(11,-1,13)))
                level.setBlock(at,Blocks.SMOOTH_STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
            ship=build(IAMultiblocks.SPACECRAFT,BASE,Mirror.NONE);
            for(int i=0;i<2;i++) ship.inputTank(i).fill(new FluidStack(IAFluids.get(i==0?"dinitrogen_tetroxide":"udmh"),50000),EXECUTE);
            for(boolean right:new boolean[]{false,true}) {
                var side=build(IAMultiblocks.BOOSTER,BASE.offset(right?9:-4,0,2),right?Mirror.FRONT_BACK:Mirror.NONE);
                side.inputTank(1).fill(new FluidStack(IAFluids.get("udmh"),28000),EXECUTE);
            }
            require(FlightEntity.attached(ship).size()==2,"two real boosters attached");
            require(ship.seat(pilot),"pilot seated");
        }
        if(ticks==100 && !Boolean.getBoolean("ia.cabinResumeSmoke"))
            require(launched=FlightEntity.depart(ship,pilot,FlightEntity.MOON),"Earth departure accepted");
        if(launched && pilot.level().dimension()==LunarRoutes.MOON && pilot.getVehicle() instanceof CabinSeat seat && returnAt==0) {
            require(seat.machine()!=null,"Moon landing restored seat and hull");
            ship=seat.machine();
            require(ship.inputTank(0).getFluidAmount()==26000 && ship.inputTank(1).getFluidAmount()==26000,
                    "Moon landing charged only the outbound leg");
            var level=pilot.serverLevel();
            var template=IAMultiblocks.SPACECRAFT;
            var master=ship.getBlockPos();
            var pad=BASE.offset(template.getMasterFromOriginOffset());
            var projected=LunarRoutes.project(pilot.server.overworld().dimensionType(),level.dimensionType(),pad);
            require(master.atY(0).distManhattan(projected.atY(0))<=32,"scaled lunar landing at "+master);
            var fuel=ship.inputTank(1).drain(26000,EXECUTE);
            var oxidizer=ship.inputTank(0).drain(26000,EXECUTE);
            pilot.stopRiding();
            ship.setRunning(false);
            require(!IAMultiblocks.disassemble(level,master),"occupied cabin protected");
            pilot.teleportTo(master.getX()+9.5,master.getY()+2,master.getZ()+0.5);
            require(IAMultiblocks.disassemble(level,master),"dismantled empty lunar ship");
            var trigger=master.subtract(template.getMasterFromOriginOffset()).offset(template.getTriggerOffset());
            require(template.createStructure(level,trigger,Direction.SOUTH,pilot),"reassembled on the Moon");
            ship=(MachineBlockEntity)level.getBlockEntity(master);
            require(ship.getPersistentData().getLong("EarthHome")==pad.asLong(),"exact Earth pad recovered");
            if(Boolean.getBoolean("ia.cabinFallbackSmoke")) {
                // Simulate a legacy save which already lost its pad. Provide a clear deck above the old boosters.
                ship.getPersistentData().remove("EarthHome");
                var earth=pilot.server.overworld();
                var deck=LunarRoutes.project(level.dimensionType(),earth.dimensionType(),master).atY(228);
                for(var at:BlockPos.betweenClosed(deck.offset(-6,0,-6),deck.offset(6,0,6)))
                    earth.setBlock(at,Blocks.SMOOTH_STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
                expectedHome=deck.above(1+template.getMasterFromOriginOffset().getY());
                require(!expectedHome.equals(pad),"expect scaled fallback pad "+expectedHome);
            }
            require(ship.inputTank(0).fill(oxidizer,EXECUTE)==26000 && ship.inputTank(1).fill(fuel,EXECUTE)==26000,
                    "reloaded the same reserves");
            ship.setRunning(true);
            require(ship.seat(pilot),"pilot seated after reassembly");
            returnAt=ticks+60;
        }
        if(returnAt>0 && ticks==returnAt-20) {
            var fuel=ship.inputTank(1).drain(3000,EXECUTE);
            require(!FlightEntity.depart(ship,pilot,FlightEntity.HOME)
                            && ship.inputTank(0).getFluidAmount()==26000 && ship.inputTank(1).getFluidAmount()==23000
                            && pilot.getVehicle() instanceof CabinSeat,
                    "underfunded return preserves both tanks and the seat");
            require(ship.inputTank(1).fill(fuel,EXECUTE)==3000,"Moon refuelling restores the return reserve");
            pilot.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        }
        if(returnAt>0 && ticks==returnAt) require(returned=FlightEntity.depart(ship,pilot,FlightEntity.HOME),"Moon return accepted");
        if(!finished && returned && ticks>returnAt+200 && pilot.level().dimension()==Level.OVERWORLD && !pilot.isPassenger()) {
            var machine=(MachineBlockEntity)pilot.level().getBlockEntity(expectedHome);
            require(machine!=null && machine.inputTank(0).getFluidAmount()==2000
                    && machine.inputTank(1).getFluidAmount()==2000,"round trip restored hull and charged each leg");
            finished=true;
        }
        if(ticks>3600) throw new IllegalStateException("CABIN_SMOKE round trip timed out");
    }
}
