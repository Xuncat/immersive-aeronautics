package com.immersiveaeronautics.gametest;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.*;
import com.immersiveaeronautics.machine.*;
import com.immersiveaeronautics.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BucketTests {
    private static MachineBlockEntity tank(GameTestHelper h){
        MachineBlockEntity m=new MachineBlockEntity(h.absolutePos(new BlockPos(1,1,1)),IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
        m.setLevel(h.getLevel());return m;
    }
    private static Player playerHolding(GameTestHelper h,ItemStack stack){
        Player player=h.makeMockPlayer(GameType.SURVIVAL);player.setItemInHand(InteractionHand.MAIN_HAND,stack);return player;
    }
    private static BucketContents contents(ItemStack stack){return stack.get(IADataComponents.BUCKET_CONTENTS.get());}
    private static ItemStack filled(Item item,String fluid,int amount){
        ItemStack stack=new ItemStack(item);stack.set(IADataComponents.BUCKET_CONTENTS.get(),BucketContents.of(new FluidStack(IAFluids.get(fluid),amount)));return stack;
    }
    private static void interact(GameTestHelper h,Player player,MachineBlockEntity tank){
        BucketInteraction.interact(h.getLevel(),player,InteractionHand.MAIN_HAND,player.getItemInHand(InteractionHand.MAIN_HAND),tank.directFluidPort(null));
    }

    @GameTest(template="empty") public static void bucketsAreRegisteredWithMaterials(GameTestHelper h){
        h.assertTrue(BucketRules.materialOf(new ItemStack(Items.BUCKET))==BucketMaterial.METAL,"vanilla bucket is the plain metal container");
        h.assertTrue(BucketRules.materialOf(new ItemStack(IAContent.PLASTIC_BUCKET.get()))==BucketMaterial.PLASTIC,"plastic bucket material");
        h.assertTrue(BucketRules.materialOf(new ItemStack(IAContent.COATED_BUCKET.get()))==BucketMaterial.COATED_METAL,"coated bucket material");
        h.assertTrue(!BucketRules.isBucket(new ItemStack(Items.IRON_INGOT)),"other items are not buckets");
        h.succeed();
    }

    @GameTest(template="empty") public static void materialRulesFollowChemicalStability(GameTestHelper h){
        h.assertTrue(!BucketRules.isUnstable(IAFluids.get("ammonia"))&&BucketRules.allows(IAFluids.get("ammonia"),BucketMaterial.METAL),"stable fluids use plain metal");
        h.assertTrue(BucketRules.isUnstable(IAFluids.get("udmh")),"hydrazines are unstable");
        h.assertTrue(!BucketRules.allows(IAFluids.get("udmh"),BucketMaterial.METAL),"hydrazines reject plain metal");
        h.assertTrue(BucketRules.allows(IAFluids.get("udmh"),BucketMaterial.PLASTIC)&&BucketRules.allows(IAFluids.get("udmh"),BucketMaterial.COATED_METAL),"hydrazines accept plastic and coated metal");
        h.assertTrue(!BucketRules.allows(IAFluids.get("dinitrogen_tetroxide"),BucketMaterial.PLASTIC),"strong oxidizers reject plastic");
        h.assertTrue(BucketRules.allows(IAFluids.get("dinitrogen_tetroxide"),BucketMaterial.COATED_METAL),"strong oxidizers accept coated metal");
        h.assertTrue(BucketRules.allows(IAFluids.get("hydrofluoric_acid"),BucketMaterial.PLASTIC)&&BucketRules.allows(IAFluids.get("hydrofluoric_acid"),BucketMaterial.COATED_METAL),"coating protects both materials");
        h.assertTrue(BucketRules.allows(IAFluids.get("immersivetechnology:nitric_acid"),BucketMaterial.COATED_METAL),"external nitric acid uses coated metal");
        h.succeed();
    }

    @GameTest(template="empty") public static void plainFluidFillsMetalBucket(GameTestHelper h){
        var m=tank(h);m.inputTank(0).fill(new FluidStack(IAFluids.get("ammonia"),500),EXECUTE);
        var player=playerHolding(h,new ItemStack(Items.BUCKET));
        interact(h,player,m);
        FluidStack filledContents=contents(player.getItemInHand(InteractionHand.MAIN_HAND))==null?FluidStack.EMPTY:contents(player.getItemInHand(InteractionHand.MAIN_HAND)).toStack();
        h.assertTrue(filledContents.getFluid()==IAFluids.get("ammonia")&&filledContents.getAmount()==500,"bucket takes exactly what the tank held");
        h.assertTrue(m.inputTank(0).isEmpty(),"tank must be emptied by the fill");
        h.succeed();
    }

    @GameTest(template="empty") public static void unstableFluidRejectsPlainMetalBucket(GameTestHelper h){
        var m=tank(h);m.inputTank(0).fill(new FluidStack(IAFluids.get("udmh"),500),EXECUTE);
        var player=playerHolding(h,new ItemStack(Items.BUCKET));
        interact(h,player,m);
        h.assertTrue(contents(player.getItemInHand(InteractionHand.MAIN_HAND))==null,"rejected bucket stays empty");
        h.assertTrue(m.inputTank(0).getFluidAmount()==500,"rejected attempt must not drain the tank");
        h.succeed();
    }

    @GameTest(template="empty") public static void plasticBucketAcceptsHydrazine(GameTestHelper h){
        var m=tank(h);m.inputTank(0).fill(new FluidStack(IAFluids.get("udmh"),500),EXECUTE);
        var player=playerHolding(h,new ItemStack(IAContent.PLASTIC_BUCKET.get()));
        interact(h,player,m);
        FluidStack hydrazine=contents(player.getItemInHand(InteractionHand.MAIN_HAND))==null?FluidStack.EMPTY:contents(player.getItemInHand(InteractionHand.MAIN_HAND)).toStack();
        h.assertTrue(hydrazine.getFluid()==IAFluids.get("udmh")&&hydrazine.getAmount()==500,"plastic bucket must take hydrazine");
        h.assertTrue(player.getItemInHand(InteractionHand.MAIN_HAND).is(IAContent.PLASTIC_BUCKET.get()),"container keeps its own material");
        h.succeed();
    }

    @GameTest(template="empty") public static void filledBucketEmptiesBackIntoTank(GameTestHelper h){
        var m=tank(h);
        var player=playerHolding(h,filled(Items.BUCKET,"ammonia",300));
        interact(h,player,m);
        h.assertTrue(m.inputTank(0).getFluidAmount()==300,"tank receives the bucket contents");
        h.assertTrue(contents(player.getItemInHand(InteractionHand.MAIN_HAND))==null&&player.getItemInHand(InteractionHand.MAIN_HAND).is(Items.BUCKET),"emptied bucket returns the same container");
        h.succeed();
    }

    @GameTest(template="empty") public static void partialPourKeepsRemainderInBucket(GameTestHelper h){
        var m=tank(h);m.inputTank(0).fill(new FluidStack(IAFluids.get("ammonia"),11500),EXECUTE);
        var player=playerHolding(h,filled(Items.BUCKET,"ammonia",1000));
        interact(h,player,m);
        h.assertTrue(m.inputTank(0).getFluidAmount()==12000,"tank fills to its fixed capacity");
        BucketContents left=contents(player.getItemInHand(InteractionHand.MAIN_HAND));
        h.assertTrue(left!=null&&left.amount()==500,"bucket keeps what the tank could not take");
        h.succeed();
    }

    @GameTest(template="empty") public static void bucketContentsSurviveSaveAndLoad(GameTestHelper h){
        var restored=ItemStack.parse(h.getLevel().registryAccess(),filled(IAContent.COATED_BUCKET.get(),"dinitrogen_tetroxide",750).save(h.getLevel().registryAccess())).orElseThrow();
        BucketContents contents=contents(restored);
        h.assertTrue(contents!=null&&contents.toStack().getFluid()==IAFluids.get("dinitrogen_tetroxide")&&contents.amount()==750,"contents must survive a round trip");
        h.assertTrue(BucketRules.materialOf(restored)==BucketMaterial.COATED_METAL,"material must survive a round trip");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void bothPortableBucketsCollectAndPourWater(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(1,1,1));
        var water=net.minecraft.world.level.material.Fluids.WATER;
        for (var item : new Item[]{IAContent.PLASTIC_BUCKET.get(),IAContent.COATED_BUCKET.get()}) {
            var bucket=new ItemStack(item);
            level.setBlock(pos,water.getFlowing(3,false).createLegacyBlock(),3);
            h.assertTrue(PortableBucket.exchange(level,pos,bucket).isEmpty(),"no flowing water pickup");
            level.setBlock(pos,water.defaultFluidState().createLegacyBlock(),3);
            var full=PortableBucket.exchange(level,pos,bucket);
            h.assertTrue(full.is(item) && PortableBucket.contents(full).getAmount()==1000 && level.isEmptyBlock(pos),"collect source");
            var empty=PortableBucket.exchange(level,pos,full);
            h.assertTrue(empty.is(item) && PortableBucket.contents(empty).isEmpty() && level.getFluidState(pos).isSource(),"place water");
            var cap = new PortableBucket.Handler(empty);
            h.assertTrue(cap.fill(new FluidStack(water,1000),EXECUTE)==1000 && cap.drain(1000,EXECUTE).getAmount()==1000,"water capability");
        }
        var vanilla=PortableBucket.withContents(new ItemStack(Items.BUCKET), new FluidStack(water,1000));
        h.assertTrue(vanilla.is(Items.WATER_BUCKET) && PortableBucket.withContents(vanilla,FluidStack.EMPTY).is(Items.BUCKET),"vanilla water bucket");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void creativeTabHasValidFilledContainers(GameTestHelper h) {
        var buckets=IAContent.filledBuckets();
        h.assertTrue(buckets.size()==28,"coated water and one coated bucket per fluid");
        var seen=new java.util.HashSet<String>();
        for (var bucket : buckets) {
            var fluid=PortableBucket.contents(bucket);
            var material=BucketRules.materialOf(bucket);
            h.assertTrue(material==BucketMaterial.COATED_METAL && fluid.getAmount()==1000 && BucketRules.allows(fluid.getFluid(),material),"full and compatible");
            h.assertTrue(seen.add(material+"/"+net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid.getFluid())),"unique stack");
        }
        for (var entry : IAFluids.entries())
            h.assertTrue(buckets.stream().anyMatch(b -> PortableBucket.contents(b).getFluid()==entry.source().get()),entry.path());
        h.succeed();
    }
    @GameTest(template="empty")
    public static void auditBucketsAcrossMaterialsAndPorts(GameTestHelper h) {
        var all = java.util.EnumSet.allOf(BucketMaterial.class);
        var metal = java.util.EnumSet.of(BucketMaterial.METAL,BucketMaterial.COATED_METAL);
        var coated = java.util.EnumSet.of(BucketMaterial.COATED_METAL);
        var special = java.util.EnumSet.of(BucketMaterial.PLASTIC,BucketMaterial.COATED_METAL);
        for (var entry : IAFluids.entries()) {
            var suitable = switch(entry.path()) {
                case "dinitrogen_tetroxide","nitrogen_dioxide","aramid_spinning_dope" -> coated;
                case "udmh","nitrosodimethylamine" -> special;
                case "hydrofluoric_acid","tetrafluoroethylene","battery_electrolyte" -> special;
                case "molten_polyethylene","molten_ptfe" -> metal;
                default -> all;
            };
            for (var item : new Item[]{Items.BUCKET,IAContent.PLASTIC_BUCKET.get(),IAContent.COATED_BUCKET.get()}) {
                var empty=new ItemStack(item);
                var fluid=entry.source().get();
                var material=BucketRules.materialOf(empty);
                boolean compatible=suitable.contains(material);
                String id=entry.path()+"/"+material;
                h.assertTrue(BucketRules.allows(fluid,material)==compatible,"source "+id);
                if(entry.flowing()!=null)
                    h.assertTrue(BucketRules.allows(entry.flowing().get(),material)==compatible,"flowing "+id);
                var sample=TemperatureTier.apply(new FluidStack(fluid,640),TemperatureTier.COOL);
                var handler=new PortableBucket.Handler(empty);
                h.assertTrue(handler.fill(sample,SIMULATE)==(compatible?640:0),"automation "+id);
                var storage=tank(h);
                storage.inputTank(0).setFluid(sample);
                var player=playerHolding(h,empty);
                interact(h,player,storage);
                var held=PortableBucket.contents(player.getMainHandItem());
                h.assertTrue(storage.inputTank(0).getFluidAmount()==(compatible?0:640),"tank "+id);
                h.assertTrue(compatible?FluidStack.matches(held,sample):held.isEmpty(),"bucket "+id);
                if(compatible) {
                    interact(h,player,storage);
                    h.assertTrue(FluidStack.matches(storage.inputTank(0).getFluid(),sample) && player.getMainHandItem().is(item),"return "+id);
                }
            }
        }
        for (var name:java.util.List.of("hydrogen","carbon_dioxide","chlorine","sulfuric_acid","nitric_acid")) {
            var fluid=IAFluids.get("immersivetechnology:"+name);
            var suitable=name.equals("hydrogen")||name.equals("carbon_dioxide")?all:coated;
            for(var material:all) h.assertTrue(BucketRules.allows(fluid,material)==suitable.contains(material),"external "+name);
        }
        for (String name : java.util.List.of("immersivepetroleum:petroleum_gas","immersiveengineering:ethanol","immersiveengineering:acetaldehyde")) {
            var fluid=IAFluids.get(name);
            for(var material:all) h.assertTrue(BucketRules.allows(fluid,material),"other feed "+name+' '+material);
        }
        for(var material:all) {
            h.assertTrue(BucketRules.allows(net.minecraft.world.level.material.Fluids.WATER,material),"water "+material);
            h.assertTrue(BucketRules.allows(net.minecraft.world.level.material.Fluids.LAVA,material)==metal.contains(material),"melt "+material);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void creativePourKeepsTheOriginalStack(GameTestHelper h) {
        var player=h.makeMockPlayer(GameType.CREATIVE);
        player.getAbilities().instabuild=true;
        for(var stack : IAContent.filledBuckets()) {
            var storage=tank(h);
            var sample=PortableBucket.contents(stack);
            player.setItemInHand(InteractionHand.MAIN_HAND,stack.copy());
            for (int i=0;i<2;i++) interact(h,player,storage);
            h.assertTrue(storage.inputTank(0).getFluidAmount()==2000,"two pours "+sample);
            storage.inputTank(0).setFluid(sample.copyWithAmount(11940));
            interact(h,player,storage);
            h.assertTrue(storage.inputTank(0).getFluidAmount()==12000,"partial deposit");
            h.assertTrue(ItemStack.matches(player.getMainHandItem(),stack),"creative retains contents "+sample);
        }
        var cold=TemperatureTier.apply(new FluidStack(IAFluids.get("air"),650),TemperatureTier.CRYOGENIC);
        var bucket=PortableBucket.withContents(new ItemStack(IAContent.PLASTIC_BUCKET.get()),cold);
        player.setItemInHand(InteractionHand.MAIN_HAND,bucket.copy());
        var tank=tank(h);
        interact(h,player,tank);
        h.assertTrue(FluidStack.matches(cold,tank.inputTank(0).getFluid()) && ItemStack.matches(player.getMainHandItem(),bucket),"retain temperature and amount");
        h.succeed();
    }
    @GameTest(template="empty")
    public static void oldMetalBucketLoadsAsIron(GameTestHelper h){
        var fluid=TemperatureTier.apply(new FluidStack(IAFluids.get("air"),650),TemperatureTier.CRYOGENIC);
        var bucket=PortableBucket.withContents(new ItemStack(Items.BUCKET),fluid);
        h.assertTrue(bucket.is(Items.BUCKET) && bucket.getMaxStackSize()==1,"filled vanilla bucket is not stackable");
        var nbt=(net.minecraft.nbt.CompoundTag)bucket.save(h.getLevel().registryAccess());
        nbt.putString("id","immersive_aeronautics:filled_metal_bucket");
        var patch=nbt.getCompound("components");
        patch.remove("minecraft:item_name");
        patch.remove("minecraft:max_stack_size");
        var loaded=ItemStack.parse(h.getLevel().registryAccess(),nbt).orElseThrow();
        h.assertTrue(loaded.is(Items.BUCKET) && FluidStack.matches(PortableBucket.contents(loaded),fluid),"legacy ID and data");
        var handler=loaded.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(handler!=null && FluidStack.matches(fluid,handler.drain(1000,EXECUTE)),"legacy bucket drains once");
        h.assertTrue(ItemStack.matches(handler.getContainer(),new ItemStack(Items.BUCKET)),"returns clean vanilla bucket");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void barrelConnectionsAndColdDrop(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,3,2));
        var block=IAContent.machineBlock(MachineKind.TANK);
        level.setBlockAndUpdate(pos,block.defaultBlockState());
        level.setBlockAndUpdate(pos.below(),block.defaultBlockState());
        var m=(MachineBlockEntity)level.getBlockEntity(pos);
        var lower=(MachineBlockEntity)level.getBlockEntity(pos.below());
        var cold=TemperatureTier.apply(new FluidStack(IAFluids.get("air"),2600),TemperatureTier.CRYOGENIC);
        var input=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,Direction.UP);
        h.assertTrue(input.fill(cold,EXECUTE)==2600 && input.drain(1,SIMULATE).isEmpty(),"top intake");
        h.assertTrue(m.directFluidPort(Direction.DOWN).fill(cold,SIMULATE)==0,"bottom output");
        for(var face:Direction.Plane.HORIZONTAL){
            var side=level.getCapability(Capabilities.FluidHandler.BLOCK,pos,face);
            h.assertTrue(side!=null && side.fill(cold,SIMULATE)==2600 && side.drain(350,SIMULATE).getAmount()==350,"side pipe "+face);
        }
        level.setBlockAndUpdate(pos.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        m.tickServer();
        h.assertTrue(lower.inputTank(0).isEmpty(),"redstone pauses push");
        level.removeBlock(pos.east(),false);
        m.tickServer();
        h.assertTrue(FluidStack.matches(lower.inputTank(0).getFluid(),cold.copyWithAmount(1000)),"one bucket per tick");
        var p=h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(m.toggleSide(Direction.UP,p) && input.fill(cold,SIMULATE)==0,"cached port obeys reconfiguration");
        var drops=Block.getDrops(level.getBlockState(pos),level,pos,m);
        h.assertTrue(drops.size()==1 && drops.getFirst().has(IADataComponents.TANK_CONTENTS.get()),"tank drops with contents");
        level.removeBlock(pos,false);
        level.setBlockAndUpdate(pos,block.defaultBlockState());
        block.setPlacedBy(level,pos,block.defaultBlockState(),p,drops.getFirst());
        var restored=(MachineBlockEntity)level.getBlockEntity(pos);
        h.assertTrue(FluidStack.matches(restored.inputTank(0).getFluid(),cold.copyWithAmount(1600)),"remaining cold fluid restored exactly");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void insulatedTankOverflow(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,3,2));
        level.setBlockAndUpdate(pos,IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
        var tank=(MachineBlockEntity)level.getBlockEntity(pos);
        var player=h.makeMockPlayer(GameType.SURVIVAL);
        var pipe=tank.directFluidPort(Direction.WEST);
        var gas=new FluidStack(IAFluids.get("nitrogen"),13000);
        h.assertTrue(pipe.fill(gas,SIMULATE)==12000,"default stops at capacity");
        tank.toggleSide(Direction.DOWN,player);
        h.assertTrue(tank.directFluidPort(Direction.DOWN)==null,"vent is not a pipe");
        h.assertTrue(pipe.fill(gas,SIMULATE)==13000 && tank.inputTank(0).isEmpty(),"simulate overflow");
        h.assertTrue(pipe.fill(gas,EXECUTE)==13000 && pipe.getFluidInTank(0).getAmount()==12000,"store first");
        h.assertTrue(tank.directFluidPort(Direction.UP).fill(gas,EXECUTE)==13000,"full tank accepts excess");
        h.assertTrue(tank.directFluidPort(null).fill(gas,EXECUTE)==0,"manual fill protected");
        h.assertTrue(pipe.fill(new FluidStack(IAFluids.get("air"),500),EXECUTE)==0,"other gas refused");
        var named=gas.copy();
        named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("sample"));
        h.assertTrue(pipe.fill(named,EXECUTE)==0,"components mismatch");
        h.assertTrue(pipe.fill(TemperatureTier.apply(gas.copy(),TemperatureTier.CRYOGENIC),EXECUTE)==0,"temperature mismatch");
        level.setBlockAndUpdate(pos.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(pipe.fill(gas,EXECUTE)==0,"powered vent paused");
        level.removeBlock(pos.east(),false);
        h.assertTrue(pipe.fill(gas,EXECUTE)==13000,"resume");
        tank.toggleSide(Direction.DOWN,player);
        h.assertTrue(pipe.fill(gas,EXECUTE)==0 && FluidStack.matches(pipe.getFluidInTank(0),gas.copyWithAmount(12000)),"closed keeps stock");
        tank.toggleSide(Direction.DOWN,player);
        h.assertTrue(tank.directFluidPort(Direction.DOWN)!=null,"cycle to input");
        pipe.drain(12000,EXECUTE);
        tank.toggleSide(Direction.UP,player);
        tank.toggleSide(Direction.UP,player);
        var water=new FluidStack(net.minecraft.world.level.material.Fluids.WATER,12500);
        var lower=tank.directFluidPort(Direction.DOWN);
        h.assertTrue(lower.fill(water,EXECUTE)==12500,"top vents liquid from bottom feed");
        pipe.drain(250,EXECUTE);
        level.setBlockAndUpdate(pos.east(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(lower.fill(water,SIMULATE)==250 && lower.fill(water,EXECUTE)==250,"power allows refill only");
        h.assertTrue(FluidStack.matches(pipe.getFluidInTank(0),water.copyWithAmount(12000)),"liquid reserve");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void consecutiveBucketClicksRefreshReadout(GameTestHelper h){
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(2,2,2));
        var state=IAContent.machineBlock(MachineKind.TANK).defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        var m=(MachineBlockEntity)level.getBlockEntity(pos);
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.WEST,pos,false);
        var held=filled(IAContent.COATED_BUCKET.get(),"air",1000);
        var player=playerHolding(h,held);
        player.getAbilities().instabuild=true;
        var copy=tank(h);
        for(int i=1;i<=3;i++){
            state.useItemOn(held,level,player,InteractionHand.MAIN_HAND,hit);
            copy.loadWithComponents(m.getUpdateTag(level.registryAccess()),level.registryAccess());
            var lines=copy.getOverlayText(state,player,hit,false);
            h.assertTrue(lines!=null && lines[0].getString().contains(String.valueOf(i*1000)),"readout after click "+i);
        }
        h.succeed();
    }
}
