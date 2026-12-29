package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe;
import blusunrize.immersiveengineering.api.crafting.CrusherRecipe;
import blusunrize.immersiveengineering.common.blocks.multiblocks.process.MultiblockProcessInWorld;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.excavator.*;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;
import static com.immersiveaeronautics.excavator.RareEarth.*;
import static com.immersiveaeronautics.excavator.Separation.*;
import static com.immersiveaeronautics.registry.IADataComponents.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SeparationTests {
    private static final RareEarthComposition PAIR=new RareEarthComposition(Map.of(PR,40000,ND,40000));

    @GameTest(template="empty")
    public static void gapsAndTraceBalance(GameTestHelper h){
        h.assertTrue(required(PAIR,3)==10 && required(PAIR,4)==0,"adjacent cut or one phase");
        h.assertTrue(required(new RareEarthComposition(Map.of(CE,1,ND,30000)),3)==5,"missing Pr");
        h.assertTrue(required(new RareEarthComposition(Map.of(LA,3000,LU,100)),6)==1,"wide gap");
        var magnet=TagKey.create(RareEarth.REGISTRY.key(),ResourceLocation.parse("immersive_aeronautics:permanent_magnet"));
        var alloy=new RareEarthComposition(Map.of(ND,72000,PR,24000,CE,3000,LA,1000));
        h.assertTrue(alloy.qualifies(magnet,950) && !alloy.qualifies(magnet,961) && alloy.effectivePpm(magnet)==96000,
                "impurities add no usable material");
        for(int i=0;i<150;i++){
            var feed=RareEarthComposition.roll(i);
            for(int cut=1;cut<15;cut++){
                int need=required(feed,cut);
                for(int stage=1;stage<=need;stage++){
                    var split=split(feed,cut,stage,need);
                    for(var e:feed.ppm().entrySet())
                        h.assertTrue(e.getValue()==split.light().ppm().getOrDefault(e.getKey(),0)
                                +split.heavy().ppm().getOrDefault(e.getKey(),0),"mass per element");
                    if(stage==need)h.assertTrue(split.leftPurity()==1000 && split.rightPurity()==1000,"pure terminal cut");
                }
            }
        }
        h.succeed();
    }

    private static MachineBlockEntity machine(GameTestHelper h, MachineKind kind){
        var m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(kind).defaultBlockState());
        m.setLevel(h.getLevel());
        m.setFormed(true,true);
        for(int i=0;i<32;i++)m.energyPort().receiveEnergy(8192,false);
        return m;
    }
    private static void tick(MachineBlockEntity m,int ticks){for(int i=0;i<ticks;i++)m.tickServer();}
    private static void feed(GameTestHelper h,MachineBlockEntity m,FluidStack lot){
        h.assertTrue(m.fluidPort("input").fill(lot,EXECUTE)==1000,"solution inlet");
        h.assertTrue(m.fluidPort("coolant").fill(new FluidStack(IAFluids.get("extractant"),200),EXECUTE)==200,"solvent");
        h.assertTrue(m.fluidPort("water").fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==1000,"makeup");
    }

    @GameTest(template="line_lab")
    public static void legacySettlerCanBeRecovered(GameTestHelper h){
        var legacy=IAMultiblocks.LEGACY_SETTLER;
        h.assertTrue(!IAMultiblocks.TEMPLATES.contains(legacy),"only the large settler is projected");
        var base=new BlockPos(3,1,4);
        var machine=TextileTests.form(h,legacy,base);
        h.assertTrue(IAMultiblocks.formedTemplate(machine)==legacy,"old formation keeps its five-bay model");
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(),machine.getBlockPos()),"old tank disassembles");
        for(var part:legacy.getStructure(h.getLevel()))
            h.assertTrue(h.getLevel().getBlockState(h.absolutePos(base).offset(part.pos())).is(part.state().getBlock()),
                    "recover old material at "+part.pos());
        h.succeed();
    }

    @GameTest(template="line_lab")
    public static void settlerSwitchMount(GameTestHelper h){
        var m=TextileTests.form(h,IAMultiblocks.SETTLER,4);
        var level=h.getLevel();
        var control=h.absolutePos(new BlockPos(4,1,4)).offset(IAMultiblocks.SETTLER.getTriggerOffset());
        var lever=Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE,AttachFace.WALL)
                .setValue(LeverBlock.FACING,Direction.SOUTH).setValue(LeverBlock.POWERED,true);
        h.assertTrue(lever.canSurvive(level,control.south()),"lever can attach to the compact control");
        level.setBlockAndUpdate(control.south(),lever);
        h.assertTrue(m.powered() && !m.isRunning(),"mounted lever pauses the settler");
        level.removeBlock(control.south(),false);
        h.assertTrue(!m.powered() && m.isRunning(),"removing the lever resumes work");
        h.succeed();
    }

    @GameTest(template="line_lab",timeoutTicks=300)
    public static void settlerPipeRouting(GameTestHelper h){
        var level=h.getLevel();
        var base=new BlockPos(4,1,4);
        var origin=h.absolutePos(base);
        var machine=TextileTests.form(h,IAMultiblocks.SETTLER,base);
        h.assertTrue(IAMultiblocks.SETTLER.getSize(level).equals(new BlockPos(9,4,3))
                && IAMultiblocks.SETTLER.getSize(null).equals(new BlockPos(9,4,3)),"world and projector bounds");
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(machine.getBlockPos().getCenter());
        new MachineMenu(1,player.getInventory(),machine).clickMenuButton(player,MixerSettler.CUT+3);
        var power=level.getCapability(Capabilities.EnergyStorage.BLOCK,origin.offset(4,1,0),Direction.NORTH);
        h.assertTrue(power!=null && power.canReceive(),"power on the fifth rear bay");
        for(int i=0;i<16;i++)power.receiveEnergy(8192,false);

        // Physical positions, independent of the role map used by the renderer.
        record Socket(BlockPos pos,Direction face) {
            BlockPos pipe(){return pos.relative(face);}
        }
        var ports=java.util.List.of(new Socket(origin.offset(0,1,1),Direction.WEST),
                new Socket(origin.offset(2,1,0),Direction.NORTH),new Socket(origin.offset(0,1,0),Direction.NORTH),
                new Socket(origin.offset(8,1,1),Direction.EAST),new Socket(origin.offset(7,1,0),Direction.NORTH));
        var feeds=java.util.List.of(liquor(PAIR),new FluidStack(IAFluids.get("extractant"),50),new FluidStack(Fluids.WATER,1000));
        var pipe=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        var cap=Capabilities.FluidHandler.BLOCK;
        for(int i=0;i<ports.size();i++){
            var socket=ports.get(i);
            var port=level.getCapability(cap,socket.pos(),socket.face());
            h.assertTrue(port!=null,"missing socket "+i);
            for(var side:Direction.values())if(side!=socket.face())
                h.assertTrue(level.getCapability(cap,socket.pos(),side)==null,"leak on "+side+" at "+i);
            for(int f=0;f<feeds.size();f++)
                h.assertTrue(port.fill(feeds.get(f),SIMULATE)==(i==f?feeds.get(f).getAmount():0),"wrong filter "+i+"/"+f);
            if(i>=feeds.size())level.setBlockAndUpdate(socket.pipe().relative(socket.face()),
                    IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
            level.setBlockAndUpdate(socket.pipe(),pipe.defaultBlockState());
            level.updateNeighborsAt(socket.pipe(),pipe);
            level.invalidateCapabilities(socket.pipe());
        }
        h.runAfterDelay(5,()->{
            for(int i=0;i<feeds.size();i++){
                var socket=ports.get(i);
                var inlet=level.getCapability(cap,socket.pipe(),socket.face());
                var feed=feeds.get(i).copy();
                while(!feed.isEmpty()){
                    int accepted=inlet.fill(feed,EXECUTE);
                    h.assertTrue(accepted>0,"IE pipe blocked at inlet "+i);
                    feed.shrink(accepted);
                }
                h.assertTrue(level.getCapability(cap,socket.pos(),socket.face()).drain(1,SIMULATE).isEmpty(),
                        "input allows extraction "+i);
            }
        });
        h.succeedWhen(()->{
            for(int i=0;i<2;i++){
                var socket=ports.get(i+3);
                var receiver=(MachineBlockEntity)level.getBlockEntity(socket.pipe().relative(socket.face()));
                var fluid=receiver.inputTank(0).getFluid();
                h.assertTrue(fluid.getAmount()==1000 && machine.outputTank(i).isEmpty(),"waiting for outlet "+i);
                h.assertTrue(fluid.get(RARE_EARTHS).ppm().get(PR)==(i==0?38200:1800),"phase or assay mismatch "+i);
            }
        });
    }

    @GameTest(template="line_lab")
    public static void settlerInterlocksAndPersistence(GameTestHelper h){
        var m=TextileTests.form(h,IAMultiblocks.SETTLER,4);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(m.getBlockPos().getCenter());
        var menu=new MachineMenu(1,player.getInventory(),m);
        h.assertTrue(menu.clickMenuButton(player,MixerSettler.CUT+3) && !menu.clickMenuButton(player,99),"validated cut");
        h.assertTrue(m.fluidPort("input").fill(new FluidStack(Fluids.WATER,1000),EXECUTE)==0,"reject wrong feed");
        feed(h,m,liquor(PAIR));
        m.tickServer();
        h.assertTrue(m.status().equals("power"),"no free work");
        for(int i=0;i<16;i++)m.energyPort().receiveEnergy(8192,false);
        tick(m,19);
        h.assertTrue(!menu.clickMenuButton(player,MixerSettler.LESS),"running controls locked");
        m.outputTank(1).setFluid(liquor(PAIR));
        int energy=m.energyPort().getEnergyStored();
        tick(m,3);
        h.assertTrue(m.progress()==19 && m.energyPort().getEnergyStored()==energy && m.inputTank(1).getFluidAmount()==200,
                "no debit with blocked heavy phase");
        m.outputTank(1).drain(1000,EXECUTE);
        var saved=m.saveWithFullMetadata(h.getLevel().registryAccess());
        m.loadWithComponents(saved,h.getLevel().registryAccess());
        h.assertTrue(m.progress()==19 && m.settler().cut()==3,"resume saved work");
        tick(m,5*TICKS-19);
        var a=m.fluidPort("output").drain(1000,EXECUTE);
        var b=m.fluidPort("return").drain(1000,EXECUTE);
        h.assertTrue(a.get(RARE_EARTHS).ppm().get(PR)==38200 && b.get(RARE_EARTHS).ppm().get(PR)==1800,
                "95% target stops at stage five, retains loss in tails");
        h.assertTrue(m.inputTank(1).getFluidAmount()==150 && m.inputTank(0).isEmpty() && m.inputTank(2).isEmpty(),"paid five stages");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void internalLoopKeepsEmulsionSeparateFromContinuousFeed(GameTestHelper h){
        var m=machine(h,MachineKind.SETTLER);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(m.getBlockPos().getCenter());
        var menu=new MachineMenu(1,player.getInventory(),m);
        menu.clickMenuButton(player,MixerSettler.CUT+3);
        feed(h,m,liquor(PAIR));
        tick(m,TICKS);
        var next=liquor(new RareEarthComposition(Map.of(PR,12000,ND,38000)));
        h.assertTrue(m.fluidPort("input").fill(next.copyWithAmount(8000),EXECUTE)==8000,
                "fresh solution blocks the internal return after stage one");
        for(int stage=1;stage<5;stage++){
            var loop=m.returnTank().getFluid();
            h.assertTrue(loop.getAmount()==LOT && loop.getOrDefault(EXTRACTION_STAGE,0)==48+stage
                    && PAIR.equals(loop.get(RARE_EARTHS)) && m.outputTank(0).isEmpty() && m.outputTank(1).isEmpty(),
                    "emulsion stays inside the machine at stage "+stage);
            if(stage==2){
                var saved=m.saveWithFullMetadata(h.getLevel().registryAccess());
                m.loadWithComponents(saved,h.getLevel().registryAccess());
            }
            tick(m,TICKS);
        }
        h.assertTrue(m.returnTank().isEmpty() && m.inputTank(0).getFluidAmount()==8000
                && FluidStack.isSameFluidSameComponents(m.inputTank(0).getFluid(),next)
                && m.inputTank(1).getFluidAmount()==150 && m.inputTank(2).isEmpty(),
                "settle only the original lot and its five solvent charges");
        h.assertTrue(m.outputTank(0).getFluid().get(RARE_EARTHS).ppm().get(PR)==38200
                && m.outputTank(1).getFluid().get(RARE_EARTHS).ppm().get(PR)==1800,"phases preserved");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void loopStallsWithoutMixingOrRepaying(GameTestHelper h){
        var m=machine(h,MachineKind.SETTLER);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(m.getBlockPos().getCenter());
        var menu=new MachineMenu(1,player.getInventory(),m);
        menu.clickMenuButton(player,MixerSettler.CUT+3);
        feed(h,m,liquor(PAIR));
        m.inputTank(1).drain(190,EXECUTE);
        tick(m,TICKS);
        int remaining=m.energyPort().getEnergyStored();
        tick(m,15);
        h.assertTrue(m.progress()==TICKS && m.status().equals("solvent") && m.returnTank().getFluidAmount()==LOT
                && m.energyPort().getEnergyStored()==remaining,"pause after one paid pass");
        m.fluidPort("coolant").fill(new FluidStack(IAFluids.get("extractant"),40),EXECUTE);
        m.outputTank(0).setFluid(liquor(PAIR));
        tick(m,10);
        h.assertTrue(m.status().equals("room") && m.energyPort().getEnergyStored()==remaining,"blocked light phase");
        m.outputTank(0).drain(LOT,EXECUTE);
        m.invertRedstone();
        tick(m,10);
        h.assertTrue(m.progress()==TICKS && m.fluidPort("input").drain(LOT,EXECUTE).isEmpty(),
                "automation cannot extract circulating liquid");
        m.invertRedstone();
        tick(m,TICKS*4);
        h.assertTrue(m.returnTank().isEmpty() && m.inputTank(1).isEmpty()
                && m.outputTank(0).getFluidAmount()==LOT && m.outputTank(1).getFluidAmount()==LOT
                && m.energyPort().getEnergyStored()==remaining-4*TICKS*FE,"resume without recharging stage one");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void cascadeAndTailRecovery(GameTestHelper h){
        var first=machine(h,MachineKind.SETTLER);
        var second=machine(h,MachineKind.SETTLER);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(first.getBlockPos().getCenter());
        var a=new MachineMenu(1,player.getInventory(),first);
        var b=new MachineMenu(2,player.getInventory(),second);
        a.clickMenuButton(player,MixerSettler.CUT+3);
        a.clickMenuButton(player,MixerSettler.CASCADE);
        b.clickMenuButton(player,MixerSettler.CUT+3);
        feed(h,first,liquor(PAIR));
        tick(first,TICKS);
        var carry=first.fluidPort("output").drain(1000,EXECUTE);
        h.assertTrue(carry.getOrDefault(EXTRACTION_STAGE,0)==49 && carry.get(RARE_EARTHS).equals(PAIR)
                && first.inputTank(2).getFluidAmount()==1000 && first.outputTank(1).isEmpty(),"first stage passes intact emulsion");
        var changed=plan(carry,3,950,12,0,false);
        h.assertTrue(changed.prior()==1 && changed.step()==5 && changed.cost()==40,"pay only unfinished work");
        var other=liquor(new RareEarthComposition(Map.of(PR,10000,ND,50000,DY,5000)));
        other.set(EXTRACTION_STAGE,49);
        h.assertTrue(plan(other,4,950,12,0,false).prior()==0,"new cut discards work");
        feed(h,second,carry);
        tick(second,4*TICKS);
        var tails=second.fluidPort("return").drain(1000,EXECUTE);
        h.assertTrue(!tails.has(EXTRACTION_STAGE) && tails.get(RARE_EARTHS).ppm().get(PR)==1800,"cascade equals recirculation");
        h.assertTrue(first.fluidPort("input").fill(tails,EXECUTE)==1000,"tail reuse");
        var limited=plan(tails,3,1000,1,0,false);
        h.assertTrue(limited.step()==1 && limited.result().rightPurity()<1000,"cap overrides target");
        h.succeed();
    }

    @GameTest(template="line_lab",timeoutTicks=265)
    public static void adjacentSettlersTransferEmulsion(GameTestHelper h){
        var first=TextileTests.form(h,IAMultiblocks.SETTLER,1);
        var last=TextileTests.form(h,IAMultiblocks.SETTLER,10);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        for(var machine:java.util.List.of(first,last)){
            player.setPos(machine.getBlockPos().getCenter());
            var menu=new MachineMenu(1,player.getInventory(),machine);
            h.assertTrue(menu.clickMenuButton(player,MixerSettler.CUT+3),"choose split");
            if(machine==first)menu.clickMenuButton(player,MixerSettler.CASCADE);
            for(int i=0;i<16;i++)machine.energyPort().receiveEnergy(8192,false);
            machine.fluidPort("coolant").fill(new FluidStack(IAFluids.get("extractant"),100),EXECUTE);
        }
        first.fluidPort("input").fill(liquor(PAIR),EXECUTE);
        last.fluidPort("water").fill(new FluidStack(Fluids.WATER,1000),EXECUTE);
        h.succeedWhen(()->{
            h.assertTrue(last.outputTank(1).getFluidAmount()==1000,"waiting for automatic transfer and split");
            h.assertTrue(first.outputTank(0).isEmpty() && last.inputTank(0).isEmpty(),"no residual emulsion");
            h.assertTrue(first.inputTank(1).getFluidAmount()==90 && last.inputTank(1).getFluidAmount()==60,
                    "the two machines share five stages");
            h.assertTrue(last.outputTank(0).getFluid().get(RARE_EARTHS).ppm().get(PR)==38200,"same material as one machine");
        });
    }

    @GameTest(template="empty")
    public static void lotIsolationAndAlternateTargets(GameTestHelper h){
        var reactor=machine(h,MachineKind.REACTOR);
        var port=reactor.fluidPort("input");
        var feed=liquor(PAIR);
        var other=liquor(new RareEarthComposition(Map.of(PR,1000,ND,49000)));
        h.assertTrue(port.fill(feed.copyWithAmount(100),EXECUTE)==100 && port.fill(other,EXECUTE)==0,
                "different lots cannot pay for each other");
        var left=plan(other,3,950,12,1,false);
        var right=plan(other,3,950,12,2,false);
        h.assertTrue(left.step()>right.step(),"side-specific purity matters");
        var unfinished=plan(feed,3,1000,12,0,true).product(3,PAIR);
        h.assertTrue(port.fill(unfinished,EXECUTE)==0,"no direct precipitation of unfinished emulsion");
        var decant=plan(unfinished,3,1000,1,0,false);
        h.assertTrue(!decant.forward() && decant.step()==1 && decant.cost()==0,"already paid stage can be decanted");
        var mixer=machine(h,MachineKind.SETTLER);
        feed(h,mixer,feed);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(mixer.getBlockPos().getCenter());
        var menu=new MachineMenu(1,player.getInventory(),mixer);
        menu.clickMenuButton(player,MixerSettler.CUT+3);
        tick(mixer,23);
        mixer.invertRedstone();
        h.assertTrue(menu.clickMenuButton(player,MixerSettler.CUT+4) && mixer.progress()==0,"changing cut resets work");
        mixer.invertRedstone();
        tick(mixer,10);
        h.assertTrue(mixer.status().equals("oneside") && mixer.inputTank(1).getFluidAmount()==200,"no pointless solvent burn");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void fromRockToMetal(GameTestHelper h){
        var rock=new ItemStack(IAContent.KREEP_ORE.get());
        rock.set(RARE_EARTHS,PAIR);
        var crusher=CrusherRecipe.findRecipe(h.getLevel(),rock);
        h.assertTrue(crusher!=null,"crushing recipe");
        var dust=new MultiblockProcessInWorld<CrusherRecipe>(crusher,rock){
            ItemStack product(){return getRecipeItemOutputs(h.getLevel(),null).getFirst();}
        }.product();
        h.assertTrue(dust.is(IAContent.KREEP_DUST.get()) && PAIR.equals(dust.get(RARE_EARTHS))
                && !crusher.value().output.get().has(RARE_EARTHS),"crusher preserves assay without changing shared output");
        var leach=machine(h,MachineKind.REACTOR);
        leach.itemPort("input").insertItem(3,new ItemStack(IAContent.FILTER.get()),false);
        leach.itemPort("input").insertItem(0,dust,false);
        leach.fluidPort("input").fill(new FluidStack(Fluids.WATER,750),EXECUTE);
        leach.fluidPort("input").fill(new FluidStack(IAFluids.get("immersivetechnology:sulfuric_acid"),250),EXECUTE);
        tick(leach,120);
        var liquid=leach.fluidPort("output").drain(1000,EXECUTE);
        h.assertTrue(solution(liquid) && PAIR.equals(liquid.get(RARE_EARTHS)),"leaching");
        var mixer=machine(h,MachineKind.SETTLER);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(mixer.getBlockPos().getCenter());
        new MachineMenu(1,player.getInventory(),mixer).clickMenuButton(player,MixerSettler.CUT+3);
        feed(h,mixer,liquid);
        tick(mixer,5*TICKS);
        var light=mixer.fluidPort("output").drain(LOT,EXECUTE);
        var precipitation=machine(h,MachineKind.REACTOR);
        var cartridge=new ItemStack(IAContent.FILTER.get());
        cartridge.set(RARE_EARTHS,new RareEarthComposition(Map.of(PR,57300,ND,2700)));
        precipitation.itemPort("input").insertItem(3,cartridge,false);
        precipitation.fluidPort("input").fill(light,EXECUTE);
        precipitation.fluidPort("input").fill(new FluidStack(IAFluids.get("ammonia"),100),EXECUTE);
        tick(precipitation,80);
        var solid=precipitation.itemPort("output").extractItem(0,1,false);
        h.assertTrue(solid.is(IAContent.PRECIPITATE.get()) && solid.get(RARE_EARTHS).ppm().equals(Map.of(PR,95500,ND,4500)),"precipitate");
        var additives=NonNullList.withSize(1,ItemStack.EMPTY);
        additives.set(0,new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:coal_coke"))));
        var arc=ArcFurnaceRecipe.findRecipe(h.getLevel(),solid,additives);
        h.assertTrue(arc!=null,"arc reduction");
        var metal=arc.value().generateActualOutput(solid,additives,0).getFirst();
        h.assertTrue(metal.is(IAContent.RARE_EARTH_METAL.get()) && solid.get(RARE_EARTHS).equals(metal.get(RARE_EARTHS))
                && !arc.value().getBaseOutputs().getFirst().has(RARE_EARTHS),"metal retains assay, recipe remains clean");
        h.succeed();
    }
}
