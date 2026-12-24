package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.common.blocks.wooden.FluidSorterBlockEntity;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.List;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AramidTests {
    private static final String NAPHTHA="immersivepetroleum:naphtha";
    private static final String HYDROGEN="immersivetechnology:hydrogen";
    private static final String ACID="immersivetechnology:sulfuric_acid";

    private static FluidStack fluid(String name,int amount) {
        return new FluidStack(IAFluids.get(name),amount);
    }

    private static void feed(GameTestHelper h,MachineBlockEntity machine,String id,int amount) {
        h.assertTrue(machine.fluidPort("input").fill(fluid(id,amount),EXECUTE)==amount,"feed "+id);
    }

    private static void catalyst(GameTestHelper h,MachineBlockEntity m,Item item) {
        var remainder=ItemHandlerHelper.insertItem(m.itemPort("input"),new ItemStack(item),false);
        h.assertTrue(remainder.isEmpty() && m.inventory().getStackInSlot(3).is(item),"route catalyst "+item);
    }

    private static void charge(GameTestHelper h,IEnergyStorage port,int energy) {
        for(int left=energy;left>0;left-=8192)
            h.assertTrue(port.receiveEnergy(left,false)==Math.min(left,8192),"charge for exact batches");
    }

    private static void powerAt(GameTestHelper h,BlockPos pos,Direction face,int energy) {
        var socket=h.absolutePos(pos);
        var port=h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK,socket,face);
        h.assertTrue(port!=null && h.getLevel().isEmptyBlock(socket.relative(face)),"accessible power socket at "+pos);
        charge(h,port,energy);
    }

    private static void feedAt(GameTestHelper h,BlockPos pos,Direction face,String name,int amount) {
        var socket=h.absolutePos(pos);
        var port=h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,socket,face);
        h.assertTrue(port!=null && h.getLevel().isEmptyBlock(socket.relative(face))
                && port.fill(fluid(name,amount),EXECUTE)==amount,"external "+name+" port at "+pos);
    }

    @GameTest(template="empty")
    public static void reformingNeedsCatalystAndBothOutlets(GameTestHelper h) {
        var m=TextileTests.form(h,IAMultiblocks.REACTOR_PE,3);
        charge(h,m.energyPort(),30720);
        feed(h,m,NAPHTHA,1000);
        h.assertTrue(m.matchedReaction()==null,"naphtha alone cannot start");
        feed(h,m,"minecraft:water",500);
        catalyst(h,m,IAContent.CHROMIUM_CATALYST.get());
        h.assertTrue(m.matchedReaction()==null,"IP cracking mix must never trigger reforming");
        m.inputTank(1).drain(500,EXECUTE);
        m.outputTank(1).setFluid(fluid(HYDROGEN,15900));
        m.tickServer();
        h.assertTrue(m.blockedOutputs()==2 && m.activeRecipe()==null && m.inputTank(0).getFluidAmount()==1000
                && m.energyPort().getEnergyStored()==30720 && m.outputTank(0).isEmpty(),"no partial output when hydrogen backs up");
        m.fluidPort("output").drain(fluid(HYDROGEN,15900),EXECUTE);
        for(int i=0;i<120;i++)m.tickServer();
        h.assertTrue(FluidStack.matches(m.outputTank(0).getFluid(),fluid("mixed_aromatics",600))
                && FluidStack.matches(m.outputTank(1).getFluid(),fluid(HYDROGEN,300))
                && m.inventory().getStackInSlot(3).is(IAContent.CHROMIUM_CATALYST.get())
                && m.energyPort().getEnergyStored()==0 && !m.hasReactionFeed(),"one reforming batch after clearing outlet");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void dopeNeedsPtfeAndWetSpinningNeedsFreeSpace(GameTestHelper h) {
        var pe=TextileTests.form(h,IAMultiblocks.REACTOR_PE,1);
        var lined=TextileTests.form(h,IAMultiblocks.REACTOR_PTFE,5);
        for(var m:List.of(pe,lined)) {
            feed(h,m,ACID,200);
            feed(h,m,"ammonia",200);
            h.assertTrue(m.matchedReaction()==null,"partial dope must wait");
            feed(h,m,"mixed_aromatics",600);
        }
        h.assertTrue(pe.matchedReaction()==null && lined.matchedReaction()!=null,"only PTFE can process acid dope");
        var spin=TextileTests.form(h,IAMultiblocks.SPINNER,9);
        charge(h,spin.energyPort(),9600);
        feed(h,spin,"aramid_spinning_dope",250);
        spin.inventory().setStackInSlot(4,new ItemStack(IAContent.ARAMID_FIBER.get(),63));
        spin.tickServer();
        h.assertTrue(spin.blockedOutputs()==16 && spin.inputTank(0).getFluidAmount()==250,"reserve space for two bundles");
        spin.itemPort("output").extractItem(0,64,false);
        for(int i=0;i<100;i++)spin.tickServer();
        h.assertTrue(ItemStack.matches(spin.itemPort("output").extractItem(0,64,false),new ItemStack(IAContent.ARAMID_FIBER.get(),2))
                && spin.energyPort().getEnergyStored()==0,"wet spin one batch");
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=1340)
    public static void twoReformingBatchesFeedAmmoniaAndWeaveEightFabric(GameTestHelper h) {
        var line=aramidLine(h);
        h.runAfterDelay(1300,()->{
            verifyAramid(h,line);
            h.succeed();
        });
    }

    static List<MachineBlockEntity> aramidLine(GameTestHelper h) {
        var level=h.getLevel();
        var reform=TextileTests.form(h,IAMultiblocks.REACTOR_PE,new BlockPos(1,2,5));
        var ammonia=TextileTests.form(h,IAMultiblocks.REACTOR_PE,new BlockPos(2,1,1));
        var dope=TextileTests.form(h,IAMultiblocks.REACTOR_PTFE,new BlockPos(7,1,4));
        var spin=TextileTests.form(h,IAMultiblocks.SPINNER,new BlockPos(12,2,5));
        var loom=TextileTests.form(h,IAMultiblocks.LOOM,new BlockPos(17,2,4));
        catalyst(h,reform,IAContent.CHROMIUM_CATALYST.get());
        catalyst(h,ammonia,IAContent.IRON_CATALYST.get());
        feedAt(h,new BlockPos(1,4,7),Direction.WEST,NAPHTHA,2000);
        feedAt(h,new BlockPos(2,3,3),Direction.WEST,"nitrogen",200);
        feedAt(h,new BlockPos(7,3,6),Direction.WEST,ACID,400);
        powerAt(h,new BlockPos(4,5,6),Direction.EAST,61440);
        powerAt(h,new BlockPos(5,4,2),Direction.EAST,10240);
        powerAt(h,new BlockPos(10,4,5),Direction.EAST,81920);
        powerAt(h,new BlockPos(15,3,5),Direction.NORTH,76800);
        powerAt(h,new BlockPos(19,3,4),Direction.NORTH,64000);
        // Split the shared reactor outlet. Send hydrogen north along an isolated IE pipe,
        // aromatics east into the lined reactor. Raising both textile machines aligns the ports.
        var routerPos=h.absolutePos(new BlockPos(5,3,6));
        var routerBlock=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_sorter"));
        level.setBlockAndUpdate(routerPos,routerBlock.defaultBlockState());
        var router=(FluidSorterBlockEntity)level.getBlockEntity(routerPos);
        router.filters[Direction.NORTH.ordinal()][0]=fluid(HYDROGEN,1000);
        router.filters[Direction.EAST.ordinal()][0]=fluid("mixed_aromatics",1000);
        var pipe=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        // Route hydrogen north and around to the shared inlet on the west side.
        for(int z=4;z<=5;z++)level.setBlockAndUpdate(h.absolutePos(new BlockPos(5,3,z)),pipe.defaultBlockState());
        for(int x=1;x<=4;x++)level.setBlockAndUpdate(h.absolutePos(new BlockPos(x,3,4)),pipe.defaultBlockState());
        level.setBlockAndUpdate(h.absolutePos(new BlockPos(1,3,3)),pipe.defaultBlockState());
        // Ammonia joins the aromatic feed one level above its outlet.
        for(int z=2;z<=6;z++)level.setBlockAndUpdate(h.absolutePos(new BlockPos(6,2,z)),pipe.defaultBlockState());
        level.setBlockAndUpdate(h.absolutePos(new BlockPos(6,3,6)),pipe.defaultBlockState());
        level.setBlockAndUpdate(h.absolutePos(new BlockPos(11,2,5)),pipe.defaultBlockState());
        return List.of(reform,ammonia,dope,spin,loom);
    }

    static void verifyAramid(GameTestHelper h,List<MachineBlockEntity> line) {
        var spin=line.get(3);
        var loom=line.get(4);
        for(var m:line) {
            h.assertTrue(m.energyPort().getEnergyStored()==0 && !m.hasStoredFluids() && !m.hasReactionFeed()
                    && m.activeRecipe()==null,"material or energy left at "+m.getBlockPos()+" "+m.status()
                    +" FE="+m.energyPort().getEnergyStored()+" in="+m.inputTank(0).getFluid()+" out="+m.outputTank(0).getFluid());
        }
        var result=loom.itemPort("output").extractItem(0,64,false);
        h.assertTrue(ItemStack.matches(result,new ItemStack(IAContent.ARAMID_FABRIC.get(),8))
                && spin.inventory().getStackInSlot(4).isEmpty(),"two buckets to eight fabric without hand transfer");
    }

    @GameTest(template="empty")
    public static void aramidConveyorsKeepTheLeatherPattern(GameTestHelper h) {
        var belt=BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:conveyor_basic"));
        var iron=Items.IRON_INGOT;
        AviationMaterialTests.craft(h,belt,8,3,null,IAContent.ARAMID_FABRIC.get(),null,iron,Items.REDSTONE,iron);
        AviationMaterialTests.craft(h,belt,8,3,Items.LEATHER,Items.LEATHER,Items.LEATHER,iron,Items.REDSTONE,iron);
        h.succeed();
    }
}
