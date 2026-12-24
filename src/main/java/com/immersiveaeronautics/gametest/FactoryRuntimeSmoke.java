package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Opt-in development fixture only: -Pfactory_smoke. Never touches a normal launched game. */
@EventBusSubscriber(modid=ImmersiveAeronautics.MOD_ID)
public final class FactoryRuntimeSmoke {
    private static ServerPlayer player;
    private static MachineBlockEntity machine;
    private static int ticks;
    private static boolean reloaded;
    @SubscribeEvent public static void reload(net.neoforged.neoforge.event.server.ServerStartedEvent event){
        if(!Boolean.getBoolean("ia.factorySmokeReload"))return;
        var level=event.getServer().overworld();var pos=new BlockPos(32,180,32).offset(IAMultiblocks.COMPRESSOR.getMasterFromOriginOffset());level.getChunkAt(pos);
        if(!(level.getBlockEntity(pos) instanceof MachineBlockEntity saved)||!saved.isFormed()||saved.isRunning()||saved.outputTank(0).getFluidAmount()!=300||TemperatureTier.of(saved.outputTank(0).getFluid())!=TemperatureTier.COOL||saved.coolantTank().getFluidAmount()!=300)throw new IllegalStateException("Real server restart lost factory state");
        reloaded=true;ticks=0;ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_RESTART passed: formed master, paused, 300mB COOL product, 300mB refrigerant");
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(!Boolean.getBoolean("ia.factorySmoke")||!(event.getEntity() instanceof ServerPlayer joined))return;
        player=joined;var level=joined.serverLevel();var template=IAMultiblocks.COMPRESSOR;BlockPos origin=new BlockPos(32,180,32);
        for(int x=-2;x<8;x++)for(int z=-2;z<6;z++)for(int y=0;y<4;y++)level.setBlock(origin.offset(x,y,z),Blocks.AIR.defaultBlockState(),3);
        for(var info:template.getStructure(level))level.setBlock(origin.offset(info.pos()),info.state(),3);
        if(!template.createStructure(level,origin.offset(template.getTriggerOffset()),Direction.SOUTH,joined))throw new IllegalStateException("Runtime compressor formation failed");
        machine=(MachineBlockEntity)level.getBlockEntity(origin.offset(template.getMasterFromOriginOffset()));
        machine.coolantTank().fill(new FluidStack(IAFluids.get("ammonia"),300),EXECUTE);machine.inputTank(0).fill(new FluidStack(IAFluids.get("ammonia"),300),EXECUTE);
        for(int i=0;i<32;i++)machine.energyPort().receiveEnergy(8192,false);
        joined.setGameMode(GameType.CREATIVE);joined.getAbilities().flying=true;joined.onUpdateAbilities();joined.teleportTo(origin.getX()+2.5,origin.getY()+1,origin.getZ()+5.5);ticks=0;
        ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_SERVER scene formed at {}",machine.getBlockPos());
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event){
        if(reloaded){if(++ticks==40)event.getServer().halt(false);return;}
        if(player==null||machine==null||!Boolean.getBoolean("ia.factorySmoke"))return;
        ticks++;
        if(ticks==80){
            if(machine.outputTank(0).getFluidAmount()!=300||TemperatureTier.of(machine.outputTank(0).getFluid())!=TemperatureTier.COOL)throw new IllegalStateException("Runtime cooling failed");
            MachineBlock.open(player.level(),machine.getBlockPos(),player);
            ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_SERVER processed 300mB ammonia, opened menu");
        }
        if(machine.ambientIntake() && machine.isRunning())machine.invertRedstone();
        if(ticks==300&& machine.ambientIntake() && !machine.isRunning())ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_SERVER menu toggle received; server state synchronized");
        if(ticks==320){event.getServer().saveEverything(false,true,true);ImmersiveAeronautics.LOGGER.info("FACTORY_SMOKE_SERVER saved real world with completed batch");}
        if(ticks==460)event.getServer().halt(false);
    }
    private FactoryRuntimeSmoke(){}
}
