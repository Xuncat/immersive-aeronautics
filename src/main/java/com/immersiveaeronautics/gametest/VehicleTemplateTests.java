package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VehicleTemplateTests {
    private static BlockPos origin(GameTestHelper h) { return h.absolutePos(new BlockPos(6, 1, 6)); }
    private static BlockPos at(BlockPos origin, BlockPos local) { return TemplateMultiblock.withSettingsAndOffset(origin, local, Mirror.NONE, Rotation.NONE); }

    private static void build(GameTestHelper h, IndustrialMultiblock template) {
        BlockPos origin = origin(h);
        for (int x = 0; x < 6; x++) for (int z = 0; z < 10; z++) for (int y = 0; y < 32; y++)
            h.getLevel().setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = at(origin, info.pos());
            h.getLevel().setBlock(pos, info.state(), Block.UPDATE_ALL);
            BlockEntity entity = h.getLevel().getBlockEntity(pos);
            if (entity != null && info.nbt() != null) entity.loadWithComponents(info.nbt(), h.getLevel().registryAccess());
        }
    }

    private static boolean form(GameTestHelper h, IndustrialMultiblock template) {
        return template.createStructure(h.getLevel(), at(origin(h), template.getTriggerOffset()), Direction.SOUTH, h.makeMockPlayer(GameType.SURVIVAL));
    }

    private static MachineBlockEntity master(GameTestHelper h, IndustrialMultiblock template) {
        BlockEntity entity = h.getLevel().getBlockEntity(at(origin(h), template.getMasterFromOriginOffset()));
        h.assertTrue(entity instanceof MachineBlockEntity, "formed vehicle must own the master entity");
        return (MachineBlockEntity) entity;
    }

    @GameTest(template = "empty")
    public static void vehicleTemplatesLoadWithDocumentedLayout(GameTestHelper h) {
        h.assertTrue(MultiblockHandler.getByUniqueName(IAMultiblocks.SPACECRAFT.getUniqueName()) == IAMultiblocks.SPACECRAFT, "spacecraft registered");
        h.assertTrue(MultiblockHandler.getByUniqueName(IAMultiblocks.BOOSTER.getUniqueName()) == IAMultiblocks.BOOSTER, "booster registered");
        h.assertTrue(IAMultiblocks.SPACECRAFT.getSize(h.getLevel()).equals(new BlockPos(6, 32, 10)), "spacecraft is six wide and thirty-two tall");
        h.assertTrue(IAMultiblocks.BOOSTER.getSize(h.getLevel()).equals(new BlockPos(4, 12, 6)), "booster is four wide and twelve tall");
        h.assertTrue(IAMultiblocks.SPACECRAFT.getStructure(h.getLevel()).size() == 804, "documented spacecraft material count");
        h.assertTrue(IAMultiblocks.BOOSTER.getStructure(h.getLevel()).size() == 140, "documented booster material count");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void spacecraftFormsAndTakesPropellantThroughItsPorts(GameTestHelper h) {
        MachineBlockEntity machine = buildShip(h);
        IFluidHandler oxidizer = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at(origin(h), new BlockPos(2, 1, 2)), Direction.NORTH);
        IFluidHandler fuel = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, at(origin(h), new BlockPos(3, 1, 2)), Direction.NORTH);
        h.assertTrue(oxidizer != null && fuel != null, "both propellant ports must expose fluid handling");
        h.assertTrue(oxidizer.fill(new FluidStack(IAFluids.get("dinitrogen_tetroxide"), 1000), EXECUTE) == 1000, "oxidizer port takes N2O4");
        h.assertTrue(oxidizer.fill(new FluidStack(IAFluids.get("udmh"), 1000), EXECUTE) == 0, "oxidizer port refuses fuel");
        h.assertTrue(fuel.fill(new FluidStack(IAFluids.get("udmh"), 1000), EXECUTE) == 1000, "fuel port takes UDMH");
        h.assertTrue(fuel.fill(new FluidStack(IAFluids.get("dinitrogen_tetroxide"), 1000), EXECUTE) == 0, "fuel port refuses oxidizer");
        h.assertTrue(machine.inputTank(0).getFluidAmount() == 1000 && machine.inputTank(1).getFluidAmount() == 1000, "propellant reaches the two separate tanks");
        h.succeed();
    }

    static MachineBlockEntity buildShip(GameTestHelper h) {
        var template = IAMultiblocks.SPACECRAFT;
        build(h, template);
        h.assertTrue(form(h, template), "spacecraft forms from its documented hull");
        return master(h, template);
    }

    @GameTest(template = "empty")
    public static void hatchAndFinsRequireTheirMaterialsAndRestoreThem(GameTestHelper h) {
        var t = IAMultiblocks.SPACECRAFT;
        var level = h.getLevel();
        build(h, t);
        for (BlockPos local : java.util.List.of(new BlockPos(1,15,7), new BlockPos(2,16,7),
                new BlockPos(1,1,0), new BlockPos(4,0,9))) {
            var pos = origin(h).offset(local);
            var original = level.getBlockState(pos);
            h.assertTrue(original.is(IAContent.AEROSPACE_FENCE.get()) || original.is(IAContent.SHEETMETAL_AEROSPACE_ALLOY.get()),
                    "plate or fence is present");
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            h.assertTrue(!form(h,t), "missing gate or fin material rejects formation");
            level.setBlockAndUpdate(pos, original);
        }
        h.assertTrue(form(h,t), "full gate and fins allow formation");
        var machine = master(h,t);
        machine.setRunning(false);
        h.assertTrue(IAMultiblocks.disassemble(level,origin(h).offset(1,1,0)), "fin can dismantle the empty vehicle");
        for (var info : t.getStructure(level))
            h.assertTrue(level.getBlockState(origin(h).offset(info.pos())).is(info.state().getBlock()), "material returned at "+info.pos());
        h.succeed();
    }

    @GameTest(template = "empty", batch = "vehicle_fittings")
    public static void exposedControlAndLowInletsMatchBothTemplates(GameTestHelper h) {
        var level = h.getLevel();
        for (var t : java.util.List.of(IAMultiblocks.SPACECRAFT, IAMultiblocks.BOOSTER)) {
            // The game-test enclosure crosses the free space beside the upper latch at y=8.
            for (int x : new int[]{-1,6}) for (int z : new int[]{4,5}) {
                var outside=origin(h).offset(x,8,z);
                if (level.getBlockState(outside).is(Blocks.BARRIER))
                    level.setBlock(outside,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            build(h,t);
            var trigger = origin(h).offset(t.getTriggerOffset());
            h.assertTrue(level.getBlockState(trigger).is(IAContent.AVIATION_RS_ENGINEERING.get())
                    && level.isEmptyBlock(trigger.south()), "outside redstone face reachable with hammer");
            long fences = t.getStructure(level).stream().filter(i -> i.state().is(IAContent.AEROSPACE_FENCE.get())).count();
            h.assertTrue(fences == (t.hasCabin() ? 12 : 4), "all frame and fin fence pieces counted");
            h.assertTrue(form(h,t), "forms from front");
            var machine = master(h,t);
            level.setBlockAndUpdate(trigger.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(IAMultiblocks.hasRedstoneSignal(level,machine.getBlockPos()), "power reaches the front control");
            level.setBlockAndUpdate(trigger.south(), Blocks.AIR.defaultBlockState());
            h.assertTrue(!IAMultiblocks.hasRedstoneSignal(level,machine.getBlockPos()), "control releases");
            int mounts = 0, inputs = 0;
            for (var pair : t.ports().entrySet()) {
                var port = pair.getValue();
                var local = pair.getKey();
                var pos = origin(h).offset(local);
                if (port.isFluidInput()) {
                    inputs++;
                    h.assertTrue(local.getY() == 1 && level.isEmptyBlock(pos.relative(port.face())), "ground pipe fits");
                    h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,pos,port.face()) != null, "live inlet");
                    h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,pos,port.face().getOpposite()) == null, "no back access");
                }
                if (port.type() == IndustrialPort.Type.SIDE_MOUNT) {
                    mounts++;
                    var part = (FormedPartBlockEntity)level.getBlockEntity(pos);
                    h.assertTrue(part.originalState().is(IAContent.AVIATION_ENGINEERING.get()) && (local.getY()==4 || local.getY()==8)
                            && level.isEmptyBlock(pos.relative(port.face())), "plate "+local+" in "+t.getUniqueName()+" material="+part.originalState()+" outside="+level.getBlockState(pos.relative(port.face())));
                }
            }
            h.assertTrue(inputs == (t.hasCabin() ? 2 : 1) && mounts == (t.hasCabin() ? 8 : 4), "both pairs of centre plates are clear");
            machine.setRunning(false);
            h.assertTrue(IAMultiblocks.disassemble(level,trigger), "disassemble by original control");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void cabinInteriorMustStayEmpty(GameTestHelper h) {
        var template = IAMultiblocks.SPACECRAFT;
        build(h, template);
        h.getLevel().setBlock(at(origin(h), new BlockPos(2, 16, 4)), Blocks.IRON_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(!form(h, template), "a block inside the cabin rejects formation");
        h.getLevel().setBlock(at(origin(h), new BlockPos(2, 16, 4)), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        h.assertTrue(form(h, template), "empty cabin forms");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void standaloneTankContentsMoveIntoTheHullOnForming(GameTestHelper h) {
        var template = IAMultiblocks.SPACECRAFT;
        build(h, template);
        BlockEntity fuelTank = h.getLevel().getBlockEntity(at(origin(h), new BlockPos(2, 5, 4)));
        BlockEntity oxidizerTank = h.getLevel().getBlockEntity(at(origin(h), new BlockPos(2, 10, 4)));
        h.assertTrue(fuelTank instanceof MachineBlockEntity && oxidizerTank instanceof MachineBlockEntity, "template uses standalone insulated tanks");
        ((MachineBlockEntity) fuelTank).inputTank(0).fill(new FluidStack(IAFluids.get("udmh"), 400), EXECUTE);
        ((MachineBlockEntity) oxidizerTank).inputTank(0).fill(new FluidStack(IAFluids.get("dinitrogen_tetroxide"), 600), EXECUTE);
        h.assertTrue(form(h, template), "spacecraft forms with pre-filled tanks");
        MachineBlockEntity machine = master(h, template);
        h.assertTrue(machine.inputTank(1).getFluidAmount() == 400 && machine.inputTank(0).getFluidAmount() == 600, "pre-filled propellant moves into the hull tanks");
        machine.setRunning(false);
        machine.inputTank(0).drain(600, EXECUTE);
        machine.inputTank(1).drain(400, EXECUTE);
        h.assertTrue(IAMultiblocks.disassemble(h.getLevel(), machine.getBlockPos()), "emptied hull disassembles");
        BlockEntity restored = h.getLevel().getBlockEntity(at(origin(h), new BlockPos(2, 5, 4)));
        h.assertTrue(restored instanceof MachineBlockEntity && ((MachineBlockEntity) restored).kind() == MachineKind.TANK, "standalone tank is restored on disassembly");
        h.assertTrue(((MachineBlockEntity)restored).inputTank(0).isEmpty(), "dismantling does not duplicate transferred contents");
        h.succeed();
    }

    @GameTest(template = "empty",batch="tank_refusal")
    public static void overfilledAndWrongStandaloneTanksRemainIntact(GameTestHelper h) {
        var template=IAMultiblocks.SPACECRAFT;
        build(h,template);
        var first=(MachineBlockEntity)h.getLevel().getBlockEntity(at(origin(h),new BlockPos(2,5,4)));
        var second=(MachineBlockEntity)h.getLevel().getBlockEntity(at(origin(h),new BlockPos(2,5,5)));
        first.inputTank(0).fill(new FluidStack(IAFluids.get("air"),500),EXECUTE);
        h.assertTrue(!form(h,template)&&first.inputTank(0).getFluidAmount()==500,"wrong feed stays in its block");
        first.inputTank(0).drain(500,EXECUTE);
        first.inputTank(0).fill(new FluidStack(IAFluids.get("udmh"),8000),EXECUTE);
        int extra = 9;
        for (var info : template.getStructure(h.getLevel())) {
            var be = h.getLevel().getBlockEntity(at(origin(h),info.pos()));
            if (be instanceof MachineBlockEntity tank && tank.kind()==com.immersiveaeronautics.machine.MachineKind.TANK
                    && tank!=first && tank!=second && extra>0) {
                tank.inputTank(0).fill(new FluidStack(IAFluids.get("udmh"),8000),EXECUTE);
                extra--;
            }
        }
        h.assertTrue(extra==0, "ten full standalone tanks");
        second.inputTank(0).fill(new FluidStack(IAFluids.get("udmh"),1),EXECUTE);
        h.assertTrue(!form(h,template),"no overflowing merge");
        h.assertTrue(first.inputTank(0).getFluidAmount()==8000 && second.inputTank(0).getFluidAmount()==1,"all fluids remain available");
        second.inputTank(0).drain(1,EXECUTE);
        h.assertTrue(form(h,template),"exact capacity forms");
        var merged = master(h, template);
        var registry = h.getLevel().registryAccess();
        merged.loadWithComponents(merged.saveWithFullMetadata(registry),registry);
        h.assertTrue(merged.inputTank(1).getFluidAmount()==80000 && merged.inputTank(1).getCapacity()==80000,"80 buckets survive reload");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void boosterHasNoCabinAndRefusesPassengers(GameTestHelper h) {
        var template = IAMultiblocks.BOOSTER;
        build(h, template);
        h.assertTrue(form(h, template), "booster forms from its documented hull");
        MachineBlockEntity machine = master(h, template);
        h.assertTrue(!machine.getPersistentData().contains("SeatPos", net.minecraft.nbt.Tag.TAG_LONG), "a cabin-less booster records no seat");
        h.assertTrue(!machine.seat(h.makeMockPlayer(GameType.SURVIVAL)), "a booster cannot seat a passenger");
        var port=machine.fluidPort("fuel");
        h.assertTrue(port.fill(new FluidStack(IAFluids.get("udmh"),30000),EXECUTE)==0,"side refuses independent fuel");
        machine.inputTank(1).fill(new FluidStack(IAFluids.get("udmh"),28000),EXECUTE); // legacy save
        var registry = h.getLevel().registryAccess();
        machine.loadWithComponents(machine.saveWithFullMetadata(registry),registry);
        h.assertTrue(machine.inputTank(1).getFluidAmount()==28000 && machine.inputTank(1).getCapacity()==28000,"side reload");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void vehiclePartsAreRegistered(GameTestHelper h) {
        h.assertTrue(IAContent.ENGINE_BLOCK.get() != Blocks.AIR && IAContent.GAS_NOZZLE.get() != Blocks.AIR, "engine block and nozzle registered");
        h.assertTrue(IAContent.machineBlock(MachineKind.SPACECRAFT) != Blocks.AIR, "spacecraft controller registered");
        h.assertTrue(new net.minecraft.world.item.ItemStack(IAContent.ENGINE_BLOCK.get()).is(Items.AIR) == false, "engine block has an item form");
        h.succeed();
    }
    @GameTest(template="empty", timeoutTicks=140, batch="sneak_mining")
    public static void sneakPickaxeLeavesOneHoleInAllTemplates(GameTestHelper h) {
        var level = h.getLevel();
        var miner = IndustrialTemplateTests.miner(h);
        miner.setShiftKeyDown(true);
        for (var template : IAMultiblocks.TEMPLATES) {
            build(h,template);
            var target = at(origin(h), template.getTriggerOffset());
            var original = level.getBlockState(target);
            h.assertTrue(form(h,template),"form "+template.getUniqueName());
            h.assertTrue(miner.gameMode.destroyBlock(target) && level.isEmptyBlock(target),"mine one trigger");
            for (var info : template.getStructure(level)) {
                var pos = at(origin(h),info.pos());
                if (!pos.equals(target)) h.assertTrue(level.getBlockState(pos).is(info.state().getBlock()),
                        "restore original "+info.state()+" at "+pos);
            }
            var items = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(target).inflate(1));
            h.assertTrue(items.size()==1 && items.getFirst().getItem().is(original.getBlock().asItem())
                    && items.getFirst().getItem().getCount()==1,"one original trigger drops");
            items.getFirst().discard();
            level.setBlockAndUpdate(target, original);
            h.assertTrue(form(h,template),"replace one block to reform "+template.getUniqueName());
        }
        h.succeed();
    }

    @GameTest(template="empty", timeoutTicks=225, batch="queued_mining")
    public static void pickaxeReturnsEveryBuildingBlockOfAllTemplates(GameTestHelper h) {
        checkNextTemplate(h,0);
    }

    private static void checkNextTemplate(GameTestHelper h,int index) {
        if (index==IAMultiblocks.TEMPLATES.size()) {
            h.succeed();
            return;
        }
        var template=IAMultiblocks.TEMPLATES.get(index);
        var level=h.getLevel();
        build(h,template);
        var blocks=template.getStructure(level);
        var expected=new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
        for (var info : blocks) {
            var original=level.getBlockState(at(origin(h),info.pos()));
            expected.merge(original.getBlock().asItem(),1,Integer::sum);
        }
        h.assertTrue(form(h,template),"formation "+template.getUniqueName());
        var machine=master(h,template);
        var pos=machine.getBlockPos();
        var miner=IndustrialTemplateTests.miner(h);
        h.assertTrue(level.getBlockState(pos).canHarvestBlock(level,pos,miner),"pickaxe tag "+template.getUniqueName());
        h.assertTrue(miner.gameMode.destroyBlock(pos),"pickaxe breaks "+template.getUniqueName());
        h.assertTrue(miner.getMainHandItem().getDamageValue()==1,"one point of durability for the whole structure");
        h.assertTrue(!IAMultiblocks.disassemble(level,pos),"no replay");
        h.runAfterDelay((blocks.size()+7)/8+4,()->{
            var returned=new java.util.HashMap<net.minecraft.world.item.Item,Integer>();
            for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(pos).expandTowards(0, -30, 0).inflate(5))) {
                var stack=e.getItem();
                h.assertTrue(stack.getCount()<=stack.getMaxStackSize(),"valid stack sizes");
                returned.merge(stack.getItem(),stack.getCount(),Integer::sum);
                e.discard();
            }
            h.assertTrue(expected.equals(returned),"complete material list "+template.getUniqueName()+" "+returned);
            for (var info : blocks) h.assertTrue(level.isEmptyBlock(at(origin(h),info.pos())),"no ghost parts");
            checkNextTemplate(h,index+1);
        });
    }
}
