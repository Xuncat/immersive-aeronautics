package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.flight.LunarRoutes;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;
import com.immersiveaeronautics.registry.*;
import com.immersiveaeronautics.multiblock.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.UUID;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RouteAndPortTests {
    @GameTest(template="empty")
    public static void petroleumScansStayOffTheMoon(GameTestHelper h) {
        var biomes=h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        var reservoir=net.minecraft.resources.ResourceLocation.parse("immersivepetroleum:reservoir");
        for(String id:new String[]{"minecraft:plains","immersive_aeronautics:lunar_mare","immersive_aeronautics:lunar_highland"}){
            var biome=biomes.get(net.minecraft.resources.ResourceLocation.parse(id));
            boolean scans=biome.getGenerationSettings().features().stream()
                    .flatMap(set->set.stream()).anyMatch(feature->feature.is(reservoir));
            h.assertTrue(scans==id.equals("minecraft:plains"),"reservoir feature scope "+id);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void lunarCoordinates(GameTestHelper h) {
        var types=h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE);
        var moon=types.get(LunarRoutes.MOON.location());
        var earth=types.get(net.minecraft.world.level.Level.OVERWORLD.location());
        var center=LunarRoutes.project(earth,moon,new BlockPos(800,76,-801));
        h.assertTrue(center.equals(new BlockPos(100,76,-101)),"8:1 with floor for negative Z");
        h.assertTrue(LunarRoutes.project(moon,earth,center).equals(new BlockPos(800,76,-808)),"scaled fallback");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void missingReactorRecipeStopsAdmission(GameTestHelper h) {
        var m=TextileTests.form(h,IAMultiblocks.REACTOR_PE,new BlockPos(2,1,3));
        var lookup=h.getLevel().registryAccess();
        var tag=m.saveWithFullMetadata(lookup);
        tag.putString("recipeLock","immersive_aeronautics:reactor_nitrosodimethylamine");
        m.loadWithComponents(tag,lookup);
        m.tickServer();
        h.assertTrue(m.status().equals("lostlock") && m.lockedRecipe()==null,"PTFE lock not available in PE");
        var feed=new FluidStack(IAFluids.get("ammonia"),200);
        h.assertTrue(m.fluidPort("input").fill(feed,EXECUTE)==0,"reject feeds until reset");
        h.assertTrue(m.cycleRecipeLock() && m.recipeLock().isEmpty(),"manual unlock");
        h.assertTrue(m.fluidPort("input").fill(feed,EXECUTE)==200,"automatic mode restored");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void lockedReactorWaitsForAllFeeds(GameTestHelper h) {
        var m=TextileTests.form(h,IAMultiblocks.REACTOR_PTFE,new BlockPos(7,1,4));
        String id="immersive_aeronautics:reactor_nitrosodimethylamine";
        var port=m.fluidPort("input");
        for(int i=m.reactions().size();i>0 && !id.equals(m.recipeLock());i--)m.cycleRecipeLock();
        h.assertTrue(id.equals(m.recipeLock()) && m.reactionSuggestion().hints().size()==3,"select empty reactor by id");
        h.assertTrue(port.fill(new FluidStack(IAFluids.get("ammonia"),200),EXECUTE)==0,"reject unrelated fluid");
        var clay=new ItemStack(net.minecraft.world.item.Items.CLAY_BALL);
        h.assertTrue(!m.itemPort("input").insertItem(0,clay,false).isEmpty(),"reject unrelated item");
        port.fill(new FluidStack(IAFluids.get("nitrogen_dioxide"),200),EXECUTE);
        m.energyPort().receiveEnergy(8192,false);
        m.tickServer();
        h.assertTrue(m.progress()==0 && m.matchedReaction()==null,"no single feed reaction");
        var lookup=h.getLevel().registryAccess();
        m.loadWithComponents(m.saveWithFullMetadata(lookup),lookup);
        h.assertTrue(id.equals(m.recipeLock()) && m.matchedReaction()==null,"lock survives reload");
        port.fill(new FluidStack(IAFluids.get("dimethylamine"),100),EXECUTE);
        port.fill(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,100),EXECUTE);
        m.tickServer();
        h.assertTrue(m.progress()==1 && !m.cycleRecipeLock(),"selection frozen mid batch");
        for(int i=1;i<24;i++)m.tickServer();
        h.assertTrue(m.outputTank(0).getFluid().getFluid()==IAFluids.get("nitrosodimethylamine"),"correct product");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fullFeedReservesOtherTanks(GameTestHelper h) {
        var m=TextileTests.form(h,IAMultiblocks.REACTOR_PTFE,new BlockPos(7,1,4));
        var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,h.absolutePos(new BlockPos(7,3,6)),Direction.WEST);
        int x=port.fill(new FluidStack(IAFluids.get("mixed_aromatics"),16000),EXECUTE);
        h.assertTrue(port.fill(new FluidStack(IAFluids.get("mixed_aromatics"),600),SIMULATE)==0,"simulate overflow");
        int y=port.fill(new FluidStack(IAFluids.get("mixed_aromatics"),600),EXECUTE);
        int z=port.fill(new FluidStack(IAFluids.get("ammonia"),200),EXECUTE);
        int a=port.fill(new FluidStack(IAFluids.get("immersivetechnology:sulfuric_acid"),200),EXECUTE);
        h.assertTrue(x==16000 && y==0 && z==200 && a==200 && m.matchedReaction()!=null,"preserve three different feeds");
        h.assertTrue(port.drain(1000,EXECUTE).isEmpty(),"no backflow");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void reassemblyKeepsExactReturnPad(GameTestHelper h) {
        var t=IAMultiblocks.SPACECRAFT;
        var level=h.getLevel();
        var o=h.absolutePos(new BlockPos(6,1,6));
        var trigger=o.offset(t.getTriggerOffset());
        var master=o.offset(t.getMasterFromOriginOffset());
        for(var info:t.getStructure(level)) level.setBlockAndUpdate(o.offset(info.pos()),info.state());
        var engineer=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"engineer"));
        engineer.setShiftKeyDown(true);
        h.assertTrue(t.createStructure(level,trigger,Direction.SOUTH,h.makeMockPlayer(GameType.SURVIVAL)),"form");
        var m=(MachineBlockEntity)level.getBlockEntity(master);
        m.getPersistentData().putLong("EarthHome",new BlockPos(100,85,100).asLong());
        var seat=new com.immersiveaeronautics.flight.CabinSeat(
                com.immersiveaeronautics.flight.FlightEntity.CABIN_SEAT.get(),level);
        seat.attach(m,m.seatPos());
        h.assertTrue(level.addFreshEntity(seat),"empty seat entity present");
        var occupant=new net.minecraft.world.entity.decoration.ArmorStand(level,seat.getX(),seat.getY(),seat.getZ());
        h.assertTrue(level.addFreshEntity(occupant),"occupant present");
        h.assertTrue(!IAMultiblocks.mine(level,master,engineer,true),"standing occupant blocks dismantling");
        occupant.discard();
        var clicked=t.getStructure(level).stream().filter(i->!o.offset(i.pos()).equals(master)).findFirst().orElseThrow();
        var pos=o.offset(clicked.pos());
        h.assertTrue(IAMultiblocks.mine(level,pos,engineer,true),"mine with empty seat");
        level.setBlockAndUpdate(pos,clicked.state());
        h.assertTrue(t.createStructure(level,trigger,Direction.SOUTH,h.makeMockPlayer(GameType.SURVIVAL)),"reform");
        var m2=(MachineBlockEntity)level.getBlockEntity(master);
        h.assertTrue(m2!=m && m2.getPersistentData().getLong("EarthHome")==new BlockPos(100,85,100).asLong(),"restore exact pad");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void detachedPortsRejectTransfers(GameTestHelper h) {
        var level=h.getLevel();
        var t=IAMultiblocks.REACTOR_PE;
        var base=new BlockPos(2,1,3);
        var m=TextileTests.form(h,t,base);
        var o=h.absolutePos(base);
        var p=t.ports().entrySet().stream().filter(e->e.getValue().type()==IndustrialPort.Type.ITEM && e.getValue().role().equals("input")).findFirst().orElseThrow();
        var pos=o.offset(p.getKey());
        var handler=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,p.getValue().face());
        var power=t.ports().entrySet().stream().filter(e->e.getValue().type()==IndustrialPort.Type.ENERGY).findFirst().orElseThrow();
        var energy=level.getCapability(Capabilities.EnergyStorage.BLOCK,o.offset(power.getKey()),power.getValue().face());
        var liquid=level.getCapability(Capabilities.FluidHandler.BLOCK,o.offset(0,2,2),Direction.WEST);
        var ammonia=new FluidStack(IAFluids.get("ammonia"),200);
        h.assertTrue(handler!=null && energy.receiveEnergy(100,true)==100 && liquid.fill(ammonia,SIMULATE)==200,"obtain live ports");
        h.assertTrue(IAMultiblocks.disassemble(level,m.getBlockPos()),"unform");
        var again=TextileTests.form(h,t,base);
        var clay=new ItemStack(net.minecraft.world.item.Items.CLAY_BALL);
        h.assertTrue(!handler.insertItem(0,clay,true).isEmpty() && !handler.insertItem(0,clay,false).isEmpty(),"return entire stack");
        h.assertTrue(energy.receiveEnergy(100,false)==0 && liquid.fill(ammonia,EXECUTE)==0,"reject energy and fluid");
        h.assertTrue(m.inventory().getStackInSlot(0).isEmpty() && again.inventory().getStackInSlot(0).isEmpty(),"neither inventory modified");
        var fresh=level.getCapability(Capabilities.ItemHandler.BLOCK,pos,p.getValue().face());
        h.assertTrue(fresh.insertItem(0,clay,false).isEmpty() && again.inventory().getStackInSlot(0).getCount()==1,"fresh port works");
        h.succeed();
    }
}
