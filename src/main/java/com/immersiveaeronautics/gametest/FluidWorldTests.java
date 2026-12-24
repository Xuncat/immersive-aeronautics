package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.fluid.FluidUtils;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.SheetmetalTankLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.bottling_machine.BottlingMachineLogic;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FluidWorldTests {
    private static ItemStack filled(String path, int amount) {
        var f = IAFluids.get(path);
        Item item = BucketRules.allows(f,BucketMaterial.METAL) ? Items.BUCKET :
                BucketRules.allows(f,BucketMaterial.PLASTIC) ? IAContent.PLASTIC_BUCKET.get() : IAContent.COATED_BUCKET.get();
        return PortableBucket.withContents(new ItemStack(item),new FluidStack(f,amount));
    }

    @GameTest(template="empty")
    public static void allMaterialsRespectWorldPlacement(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(6,2,6));
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        int liquids=0, gases=0;
        for (var entry : IAFluids.entries()) {
            ItemStack original=filled(entry.path(),1000);
            var empty=PortableBucket.exchange(level,pos,original);
            if(entry.gas()){
                gases++;
                h.assertTrue(empty.isEmpty() && level.isEmptyBlock(pos) && entry.flowing()==null, "gas stays in bucket");
                continue;
            }
            liquids++;
            h.assertTrue(!empty.isEmpty() && level.getFluidState(pos).isSourceOfType(entry.source().get()),"source "+entry.path());
            h.assertTrue(entry.flowing().get()!=entry.source().get().getSource() &&
                    entry.flowing().get().getSource()==entry.source().get(),"paired flowing state");
            if(BucketRules.isUnstable(entry.source().get())){
                var state=level.getBlockState(pos);
                h.assertTrue(((WorldLiquid)state.getBlock()).pickupBlock(null,level,pos,state).isEmpty()
                        && !level.isEmptyBlock(pos),"vanilla bucket cannot delete a restricted source");
            }
            var restored=PortableBucket.exchange(level,pos,empty);
            h.assertTrue(ItemStack.isSameItemSameComponents(original,restored) && level.isEmptyBlock(pos),"round trip "+entry.path());
        }
        h.assertTrue(liquids==10 && gases==13,"expected material count");h.succeed();
    }

    @GameTest(template="empty")
    public static void partialAndColdBucketsAreLossless(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(6,2,6));
        level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        var partial=filled("methanol",700);
        var cold=TemperatureTier.apply(new FluidStack(IAFluids.get("liquid_air"),1000),TemperatureTier.CRYOGENIC);
        var stack=PortableBucket.withContents(new ItemStack(Items.BUCKET),cold);
        var saved=ItemStack.parse(level.registryAccess(),stack.save(level.registryAccess())).orElseThrow();
        h.assertTrue(PortableBucket.exchange(level,pos,partial).isEmpty() && PortableBucket.contents(partial).getAmount()==700,"partial bucket unchanged");
        h.assertTrue(PortableBucket.exchange(level,pos,saved).isEmpty() && level.isEmptyBlock(pos),"world cannot erase stack components");
        var cap=saved.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(cap!=null && cap.drain(300,SIMULATE).getAmount()==300 && cap.getFluidInTank(0).getAmount()==1000,"simulation");
        h.assertTrue(TemperatureTier.of(cap.drain(300,EXECUTE))==TemperatureTier.CRYOGENIC,"saved temperature");
        h.assertTrue(cap.fill(new FluidStack(IAFluids.get("liquid_air"),300),EXECUTE)==0,"no mixing temperature tiers");
        h.assertTrue(cap.drain(1000,EXECUTE).getAmount()==700 && cap.getContainer().is(Items.BUCKET),"returns metal bucket");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void spreadCannotCreateExtraBuckets(GameTestHelper h) {
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(6,3,6));
        for(var p:BlockPos.betweenClosed(pos.offset(-2,-1,-2),pos.offset(2,0,2))){
            boolean floor=p.getY()<pos.getY() || Math.abs(p.getX()-pos.getX())==2 || Math.abs(p.getZ()-pos.getZ())==2;
            level.setBlockAndUpdate(p,(floor?Blocks.STONE:Blocks.AIR).defaultBlockState());
        }
        var empty=PortableBucket.exchange(level,pos,filled("methanol",1000));
        h.runAfterDelay(12,()->{
            var edge=level.getFluidState(pos.east());
            h.assertTrue(!edge.isEmpty()&&!edge.isSource(),"liquid spreads to a flowing cell");
            h.assertTrue(PortableBucket.exchange(level,pos.east(),empty).isEmpty(),"no pickup of flowing material");
            var state=level.getBlockState(pos);
            var bucket=((WorldLiquid)state.getBlock()).pickupBlock(null,level,pos,state);
            h.assertTrue(PortableBucket.contents(bucket).getAmount()==1000 && level.isEmptyBlock(pos),"vanilla bucket picks up one source");
            h.succeed();
        });
    }

    record Machine(IFluidHandler port, IMultiblockBE<?> master, BlockPos masterPos) {}

    static Machine formIE(GameTestHelper h,String name,FluidStack stack) {
        TemplateMultiblock template=(TemplateMultiblock)MultiblockHandler.getMultiblocks().stream()
                .filter(m->m.getUniqueName().getNamespace().equals("immersiveengineering")
                        && m.getUniqueName().getPath().endsWith("/"+name)).findFirst().orElseThrow();
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(5,1,5));
        for(var info:template.getStructure(level)) {
            var pos=origin.offset(info.pos());
            level.setBlock(pos,info.state(),Block.UPDATE_ALL);
            if(info.nbt()!=null&&level.getBlockEntity(pos)!=null)level.getBlockEntity(pos).loadWithComponents(info.nbt(),level.registryAccess());
        }
        h.assertTrue(template.createStructure(level,origin.offset(template.getTriggerOffset()),Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)),"form IE "+name);
        var masterPos=origin.offset(template.getMasterFromOriginOffset());
        var master=(IMultiblockBE<?>) level.getBlockEntity(masterPos);
        for(var info:template.getStructure(level))for(Direction side:Direction.values()){
            var port=level.getCapability(Capabilities.FluidHandler.BLOCK,origin.offset(info.pos()),side);
            if(port!=null && port.fill(stack,SIMULATE)==stack.getAmount()) return new Machine(port,master,masterPos);
        }
        throw new IllegalStateException("No accepting IE port: "+name);
    }

    @GameTest(template="empty")
    public static void ieSheetmetalTankStoresAndReturnsContents(GameTestHelper h) {
        var sample=new FluidStack(IAFluids.get("methanol"),1000);
        var machine=formIE(h,"sheetmetal_tank",sample);
        var tank=((SheetmetalTankLogic.State)machine.master().getHelper().getState()).tank;
        h.assertTrue(machine.port().fill(sample,EXECUTE)==1000 && tank.getFluidAmount()==1000,"actual IE tank accepts liquid");
        var filled=FluidUtils.fillFluidContainer(tank,new ItemStack(Items.BUCKET),ItemStack.EMPTY,h.makeMockPlayer(GameType.SURVIVAL));
        h.assertTrue(FluidStack.isSameFluidSameComponents(PortableBucket.contents(filled),sample)
                && PortableBucket.contents(filled).getAmount()==1000 && tank.isEmpty(),"IE tank to metal bucket");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void ieBottlerChecksBucketMaterial(GameTestHelper h) {
        var sample=new FluidStack(IAFluids.get("hydrofluoric_acid"),1000);
        var machine=formIE(h,"bottling_machine",sample);
        h.assertTrue(machine.port().fill(sample,EXECUTE)==1000,"IE bottler accepts liquid");
        var tank=((BottlingMachineLogic.State)machine.master().getHelper().getState()).tank;
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var rejected=FluidUtils.fillFluidContainer(tank,new ItemStack(Items.BUCKET),ItemStack.EMPTY,player);
        h.assertTrue(rejected.isEmpty() && tank.getFluidAmount()==1000,"IE rejects wrong material without loss");
        var filled=FluidUtils.fillFluidContainer(tank,new ItemStack(IAContent.PLASTIC_BUCKET.get()),ItemStack.EMPTY,player);
        h.assertTrue(PortableBucket.contents(filled).getAmount()==1000 && tank.isEmpty(),"IE filling utility uses container capability");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void creativeCanPlaceTheSameLiquidTwice(GameTestHelper h) {
        var level=h.getLevel();
        var player=h.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild=true;
        var hand=net.minecraft.world.InteractionHand.MAIN_HAND;
        var bucket=PortableBucket.withContents(new ItemStack(IAContent.COATED_BUCKET.get()),new FluidStack(IAFluids.get("methanol"),1000));
        player.setItemInHand(hand,bucket.copy());
        for(int x=1;x<=3;x+=2) {
            var floor=h.absolutePos(new BlockPos(x,1,1));
            level.setBlock(floor,Blocks.STONE.defaultBlockState(),Block.UPDATE_ALL);
            player.setPos(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5);
            player.setXRot(90);
            var result=bucket.getItem().use(level,player,hand);
            player.setItemInHand(hand,result.getObject());
            h.assertTrue(level.getFluidState(floor.above()).isSourceOfType(IAFluids.get("methanol")),"world pour "+x);
            h.assertTrue(ItemStack.matches(player.getMainHandItem(),bucket),"same coated bucket after "+x);
        }
        h.succeed();
    }
}
