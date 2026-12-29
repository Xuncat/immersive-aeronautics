package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.IEProperties;
import blusunrize.immersiveengineering.api.wires.Connection;
import blusunrize.immersiveengineering.api.wires.ConnectionPoint;
import blusunrize.immersiveengineering.api.wires.GlobalWireNetwork;
import blusunrize.immersiveengineering.api.wires.WireType;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBlock;
import blusunrize.immersiveengineering.common.blocks.metal.FeedthroughBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.FluidPipeBlockEntity;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.BasicConveyor;
import blusunrize.immersiveengineering.common.blocks.multiblocks.FeedthroughMultiblock;
import blusunrize.immersiveengineering.common.register.IEBlocks;
import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.habitat.BlowerBlock;
import com.immersiveaeronautics.habitat.BlowerBlockEntity;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.immersiveaeronautics.habitat.AirlockDoorEntity;
import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HabitatTests {
    private static FluidStack oxygen(int amount) { return new FluidStack(IAFluids.get("oxygen"), amount); }

    private record Fan(BlockPos pos, IFluidHandler gas, IEnergyStorage power) {
        int buffer() { return gas.getFluidInTank(0).getAmount(); }
        void hammer(GameTestHelper h) {
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            player.setPos(pos.east().getCenter());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(
                    BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:hammer"))));
            var hit = new BlockHitResult(pos.getCenter(), Direction.EAST, pos, false);
            var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
            h.assertTrue(NeoForge.EVENT_BUS.post(event).isCanceled(), "IE hammer interaction consumed");
        }
    }

    private static Fan install(GameTestHelper h, BlockPos pos, Direction front, int amount, int energy) {
        var level = h.getLevel();
        var block = IAContent.BLOWER.get();
        var state = block.defaultBlockState().setValue(BlowerBlock.FACING, front);
        level.setBlockAndUpdate(pos, state);
        block.setPlacedBy(level, pos, state, null, new ItemStack(block));
        var gas = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, front.getOpposite());
        var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos.above(), Direction.UP);
        h.assertTrue(gas != null && power != null, "rear fluid and top power ports share a controller");
        if (amount > 0) h.assertTrue(gas.fill(oxygen(amount), EXECUTE) == amount, "prime fan");
        power.receiveEnergy(energy, false);
        return new Fan(pos, gas, power);
    }

    private static BlockPos start(GameTestHelper h) {
        return h.absolutePos(new BlockPos(5, 3, 5));
    }

    private static IFluidHandler smallTank(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
        return h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.EAST);
    }

    private static void pipe(GameTestHelper h, BlockPos pos) {
        var block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private static void cover(GameTestHelper h, BlockPos pos, boolean remove) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(remove);
        var held = remove ? ItemStack.EMPTY : new ItemStack(IAContent.CABIN_WALL.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var part = h.getLevel().getBlockEntity(pos);
        var action = part instanceof FluidPipeBlockEntity pipe
                ? pipe.interact(Direction.NORTH, player, InteractionHand.MAIN_HAND, held, .5f, .5f, .5f)
                : ((ConveyorBeltBlockEntity<?>)part).interact(Direction.NORTH, player, InteractionHand.MAIN_HAND, held, .5f, .5f, .5f);
        h.assertTrue(action.consumesAction() && held.isEmpty(), "IE installs one wall or removes it empty-handed");
    }

    private static void checkRemoval(GameTestHelper h, BlockPos c, BlockPos wall) {
        var air = HabitatAir.get(h.getLevel());
        h.assertTrue(air.oxygenAt(c) == 10, "sleeve seals the room during transport");
        cover(h, wall, true);
        h.runAfterDelay(20, () -> {
            h.assertTrue(air.oxygenAt(c) < 10, "removing a cover vents the cached room");
            cover(h, wall, false);
            h.runAfterDelay(15, () -> {
                h.assertTrue(air.oxygenAt(c) == 10, "replacing the sleeve seals the room again");
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void sealedPipeFeedsTank(GameTestHelper h) {
        var c = start(h);
        var wall = c.south();
        enclose(h, List.of(c));
        install(h, c.west(), Direction.EAST, 100, 2000);
        var tank = smallTank(h, wall.south());
        pipe(h, wall);
        cover(h, wall, false);
        h.runAfterDelay(12, () -> {
            var port = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, wall, Direction.NORTH);
            h.assertTrue(port != null && port.fill(oxygen(50), EXECUTE) == 50
                    && tank.getFluidInTank(0).getAmount() == 50, "covered IE pipe delivers fluid through the wall");
            checkRemoval(h, c, wall);
        });
    }

    @GameTest(template="empty", timeoutTicks=130)
    public static void sealedBeltPassesOnlyItems(GameTestHelper h) {
        var level = h.getLevel();
        var c = start(h);
        var wall = c.south(2);
        enclose(h, List.of(c, c.south()));
        install(h, c.west(), Direction.EAST, 100, 2000);
        var belt = IEBlocks.MetalDevices.CONVEYORS.get(BasicConveyor.TYPE).defaultBlockState()
                .setValue(ConveyorBlock.FACING, Direction.SOUTH);
        for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(wall.south(i), belt);
        cover(h, wall, false);
        var item = new ItemEntity(level, wall.getX()+.5, wall.getY()+.2, wall.getZ()-.75, new ItemStack(Items.IRON_INGOT));
        item.setDeltaMovement(0, 0, 0);
        level.addFreshEntity(item);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(Block.isShapeFullBlock(belt.getCollisionShape(level, wall, CollisionContext.of(player)))
                && !Block.isShapeFullBlock(belt.getCollisionShape(level, wall, CollisionContext.of(item))),
                "only dropped items fit through the rubber curtain");
        h.runAfterDelay(36, () -> {
            h.assertTrue(item.getZ() > wall.getZ()+1, "ingot crossed the sealed belt");
            checkRemoval(h, c, wall);
        });
    }

    private static void feedthrough(GameTestHelper h, Block core, int expected) {
        var level = h.getLevel();
        var c = start(h);
        var wall = c.south(2);
        var inside = c.west().south();
        var outside = wall.south().east(2);
        enclose(h, List.of(c, c.south(), inside));
        var fan = install(h, c.west(), Direction.EAST, 100, 0);
        level.setBlockAndUpdate(wall, core.defaultBlockState());
        var connector = IEBlocks.Connectors.getEnergyConnector("LV", false).defaultBlockState();
        level.setBlockAndUpdate(outside.north(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(outside, connector.setValue(IEProperties.FACING_ALL, Direction.NORTH));
        level.setBlockAndUpdate(inside, connector.setValue(IEProperties.FACING_ALL, Direction.NORTH));
        level.setBlockAndUpdate(wall.north(), connector.setValue(IEProperties.FACING_ALL, Direction.SOUTH));
        level.setBlockAndUpdate(wall.south(), connector.setValue(IEProperties.FACING_ALL, Direction.NORTH));
        h.runAfterDelay(4, () -> {
            h.assertTrue(FeedthroughMultiblock.instance.createStructure(level, wall.north(), Direction.SOUTH,
                    h.makeMockPlayer(GameType.SURVIVAL)), "form IE LV feedthrough");
            var middle = (FeedthroughBlockEntity)level.getBlockEntity(wall);
            h.assertTrue(middle.offset == 0 && middle.stateForMiddle.is(core), "IE retains the original wall");
            // Allow IE to register the newly formed multiblock in its wire network first.
            h.runAfterDelay(5, () -> {
                var net = GlobalWireNetwork.getNetwork(level);
                net.addConnection(new Connection(WireType.COPPER, middle.getPositivePoint(), new ConnectionPoint(outside, 0), net));
                net.addConnection(new Connection(WireType.COPPER, middle.getNegativePoint(), new ConnectionPoint(inside, 0), net));
                h.assertTrue(net.getLocalNet(inside) == net.getLocalNet(outside), "same LV network across wall");
                var source = level.getCapability(Capabilities.EnergyStorage.BLOCK, outside, Direction.NORTH);
                h.assertTrue(source != null, "outside LV input");
                for (int i = 1; i <= 8; i++) h.runAfterDelay(i, () -> source.receiveEnergy(256, false));
                h.runAfterDelay(25, () -> {
                    h.assertTrue(fan.power.getEnergyStored() > 0, "power reaches fan via both wires and feedthrough, source buffer " + source.getEnergyStored());
                    h.assertTrue(HabitatAir.get(level).oxygenAt(c) == expected, "only the airtight center stops air");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void sealedElectricalFeedthrough(GameTestHelper h) {
        feedthrough(h, IAContent.CABIN_WALL.get(), 10);
    }

    @GameTest(template="empty")
    public static void stoneElectricalFeedthroughLeaks(GameTestHelper h) {
        feedthrough(h, Blocks.STONE, 0);
    }

    @GameTest(template="empty")
    public static void machineNeedsBothPressureAndOxygen(GameTestHelper h) {
        var level = h.getLevel();
        var c = start(h);
        var part = c.south();
        enclose(h, List.of(c, part));
        level.setBlockAndUpdate(part, Blocks.IRON_BLOCK.defaultBlockState());
        var fan = install(h, c.west(), Direction.EAST, 10, 2000);
        h.runAfterDelay(10, () -> {
            h.assertTrue(HabitatAir.hasSealedOxygen(level, part) && HabitatAir.get(level).oxygenAt(part) == 0,
                    "permeable machinery belongs to the oxygenated room without storing gas");
            fan.hammer(h);
            h.runAfterDelay(10, () -> {
                h.assertTrue(!HabitatAir.hasSealedOxygen(level, part) && fan.buffer() == 10,
                        "recovering the last oxygen stops machinery in an intact room");
                fan.hammer(h);
                h.runAfterDelay(10, () -> {
                    h.assertTrue(HabitatAir.hasSealedOxygen(level, part), "restoring oxygen permits a restart");
                    level.setBlockAndUpdate(c.above(), Blocks.AIR.defaultBlockState());
                    h.assertTrue(!HabitatAir.hasSealedOxygen(level, part) && HabitatAir.get(level).oxygenAt(c) > 0,
                            "a breach stops machinery before the residual oxygen dissipates");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void outdoorDieselStillWorksOffMoon(GameTestHelper h) {
        var fuel = new FluidStack(BuiltInRegistries.FLUID.get(ResourceLocation.parse("immersiveengineering:biodiesel")), 1000);
        var generator = FluidWorldTests.formIE(h, "diesel_generator", fuel);
        var load = install(h, generator.masterPos().offset(0, 1, 2), Direction.WEST, 0, 0);
        h.assertTrue(generator.port().fill(fuel, EXECUTE) == 1000, "fuel IE diesel generator");
        h.runAfterDelay(15, () -> {
            h.assertTrue(load.power.getEnergyStored() > 0 && generator.port().getFluidInTank(0).getAmount() < 1000,
                    "off the Moon an outdoor diesel engine delivers FE and uses fuel");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void portableGeneratorDrivesBlower(GameTestHelper h) {
        var level = h.getLevel();
        var pos = start(h);
        var load = install(h, pos.south(), Direction.WEST, 0, 0);
        level.setBlockAndUpdate(pos, IAContent.MAGNET_GENERATOR.get().defaultBlockState());
        var fuel = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var oil = new FluidStack(IAFluids.get("immersiveengineering:plantoil"), 4);
        h.assertTrue(fuel.fill(oil, EXECUTE) == 4, "four mB plant oil");
        h.runAfterDelay(10, () -> {
            h.assertTrue(load.power.getEnergyStored() == 3072 && fuel.getFluidInTank(0).isEmpty(),
                    "rear output delivers the entire plant oil budget to the blower");
            h.succeed();
        });
    }

    private static void tankRoundTrip(GameTestHelper h, boolean large, int pipes) {
        var level = h.getLevel();
        var source = large ? FluidWorldTests.formIE(h, "sheetmetal_tank", oxygen(1000)).masterPos() : start(h);
        var tank = large ? level.getCapability(Capabilities.FluidHandler.BLOCK, source, Direction.EAST)
                : smallTank(h, source);
        h.assertTrue(tank != null && tank.fill(oxygen(1000), EXECUTE) == 1000, "prime passive side of tank");
        var a = source.east(pipes + 2);
        enclose(h, List.of(a, a.east()));
        var fan = install(h, a.west(), Direction.EAST, 0, 2000);
        for (int i = 1; i <= pipes; i++) pipe(h, source.east(i));
        var air = HabitatAir.get(level);
        h.runAfterDelay(18, () -> {
            h.assertTrue(air.oxygenAt(a) == 10 && air.oxygenAt(a.east()) == 10 && fan.buffer() == 0,
                    "fan fills two cells from the tank");
            h.assertTrue(tank.getFluidInTank(0).getAmount() == 980 && fan.power.getEnergyStored() == 1840,
                    "no prefetch or idle work after the room is full");
            fan.hammer(h);
            h.runAfterDelay(22, () -> {
                var returned = tank.getFluidInTank(0);
                h.assertTrue(air.oxygenAt(a) == 0 && air.oxygenAt(a.east()) == 0 && fan.buffer() == 0
                        && returned.getFluid() == IAFluids.get("oxygen") && returned.getAmount() == 1000,
                        "recovery returns everything through the same connection");
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void blowerDirectSmallTank(GameTestHelper h) { tankRoundTrip(h, false, 0); }

    @GameTest(template="empty")
    public static void blowerPipedSmallTank(GameTestHelper h) { tankRoundTrip(h, false, 2); }

    @GameTest(template="empty")
    public static void blowerOnePipeSheetmetalTank(GameTestHelper h) { tankRoundTrip(h, true, 1); }

    @GameTest(template="empty")
    public static void blowerPipedSheetmetalTank(GameTestHelper h) { tankRoundTrip(h, true, 2); }

    private static void placeFan(GameTestHelper h, BlockPos pos, Direction front, boolean fits) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.relative(front, 2).getBottomCenter());
        player.setYRot(front.getOpposite().toYRot());
        var stack = new ItemStack(IAContent.BLOWER.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
        var result = stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(result.consumesAction() == fits && stack.getCount() == (fits ? 1 : 2),
                "one click costs exactly one fan only when all four cells fit: " + front);
    }

    @GameTest(template="empty")
    public static void blowerRejectsTankLegAndHeightLimit(GameTestHelper h) {
        var level = h.getLevel();
        var tank = FluidWorldTests.formIE(h, "sheetmetal_tank", oxygen(1000));
        var pos = tank.masterPos().east();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var wall = level.getBlockState(pos.above());
        var leg = level.getBlockState(pos.north());
        placeFan(h, pos, Direction.EAST, false);
        h.assertTrue(level.isEmptyBlock(pos) && level.getBlockState(pos.above()) == wall
                && level.getBlockState(pos.north()) == leg && level.getBlockEntity(tank.masterPos()) == tank.master(),
                "2x2 placement leaves the tank intact");
        var top = pos.atY(level.getMaxBuildHeight()-1);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(top.getCenter(), Direction.UP, top, false);
        var context = new BlockPlaceContext(player, InteractionHand.MAIN_HAND, new ItemStack(IAContent.BLOWER.get()), hit);
        h.assertTrue(IAContent.BLOWER.get().getStateForPlacement(context) == null, "no partial fan above build limit");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void blowerOneClickAndOneDropAllFacings(GameTestHelper h) {
        var level = h.getLevel();
        var pos = start(h);
        var block = IAContent.BLOWER.get();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        int broken = 0;
        for (var front : Direction.Plane.HORIZONTAL) {
            var right = pos.relative(front.getCounterClockWise());
            var corners = List.of(pos, right, pos.above(), right.above());
            level.setBlockAndUpdate(right.above(), Blocks.STONE.defaultBlockState());
            placeFan(h, pos, front, false);
            h.assertTrue(level.getBlockState(right.above()).is(Blocks.STONE)
                    && corners.subList(0, 3).stream().allMatch(level::isEmptyBlock), "blocked diagonal keeps all four cells");
            level.removeBlock(right.above(), false);
            placeFan(h, pos, front, true);
            var gas = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, front.getOpposite());
            var power = level.getCapability(Capabilities.EnergyStorage.BLOCK, right.above(), Direction.UP);
            h.assertTrue(gas != null && power != null && gas.fill(oxygen(400), EXECUTE) == 400, "ports on outer faces");
            for (int i=0; i<4; i++) {
                var p = corners.get(i);
                var state = level.getBlockState(p);
                h.assertTrue(state.is(block) && state.getValue(BlowerBlock.PART) == i
                        && state.getValue(BlowerBlock.FACING) == front && BlowerBlock.origin(p,state).equals(pos)
                        && !Block.isShapeFullBlock(state.getCollisionShape(level,p)), "quarter and recessed shape " + i);
                h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK,p,front.getOpposite()) == gas
                        && level.getCapability(Capabilities.FluidHandler.BLOCK,p,front) == null
                        && level.getCapability(Capabilities.EnergyStorage.BLOCK,p,i<2 ? Direction.DOWN : Direction.UP) == power,
                        "one shared buffer and power store");
            }
            new Fan(right.above(),gas,power).hammer(h);
            h.assertTrue(corners.stream().allMatch(p -> level.getBlockState(p).getValue(BlowerBlock.EXTRACTING))
                    && gas.drain(1,SIMULATE).getAmount()==1, "hammer on a remote corner reverses the whole fan");
            level.destroyBlock(corners.get(broken++), true);
            var drops = level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2),
                    e -> e.getItem().is(block.asItem()));
            h.assertTrue(drops.size()==1 && drops.getFirst().getItem().getCount()==1
                    && corners.stream().allMatch(level::isEmptyBlock) && gas.drain(1,EXECUTE).isEmpty(),
                    "breaking any part clears the exact frame, closes cached ports and drops one fan");
            drops.getFirst().discard();
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void blowerChecksEntitiesAndKeepsNeighbors(GameTestHelper h) {
        var level = h.getLevel();
        var pos = start(h);
        var other = pos.east(2);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(other.below(), Blocks.STONE.defaultBlockState());
        var mob = net.minecraft.world.entity.EntityType.COW.create(level);
        mob.setPos(pos.east().getBottomCenter());
        level.addFreshEntity(mob);
        placeFan(h,pos,Direction.SOUTH,false);
        h.assertTrue(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.east()),"entity inside second column blocks placement");
        mob.discard();
        placeFan(h,pos,Direction.SOUTH,true);
        placeFan(h,other,Direction.SOUTH,true);
        var gas = level.getCapability(Capabilities.FluidHandler.BLOCK,other,Direction.NORTH);
        gas.fill(oxygen(41),EXECUTE);
        level.removeBlock(pos.east().above(),false);
        h.assertTrue(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.east())
                && level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2)).isEmpty(),
                "non-dropping removal clears only the matching quarters");
        h.runAfterDelay(5,()->{
            var far = level.getCapability(Capabilities.FluidHandler.BLOCK,other.east().above(),Direction.NORTH);
            h.assertTrue(far == gas && far.getFluidInTank(0).getAmount()==41, "adjacent fan remains independent");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void blowerSharedStrokeAndAnimation(GameTestHelper h) {
        var level = h.getLevel();
        var a = start(h);
        var pos = a.north();
        var cells = new java.util.ArrayList<BlockPos>();
        for (int x=0;x<2;x++) for (int y=0;y<2;y++) for (int z=0;z<4;z++) cells.add(a.offset(x,y,z));
        enclose(h,cells);
        for (int x=0;x<2;x++) for (int y=0;y<2;y++) level.removeBlock(pos.offset(x,y,0),false);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        placeFan(h,pos,Direction.SOUTH,true);
        var tank = smallTank(h,pos.east().above().north());
        tank.fill(oxygen(500),EXECUTE);
        var fan = (BlowerBlockEntity)level.getBlockEntity(pos);
        var power = level.getCapability(Capabilities.EnergyStorage.BLOCK,pos.east(),Direction.EAST);
        power.receiveEnergy(2048,false);
        var air = HabitatAir.get(level);
        h.runAfterDelay(8,()->{
            h.assertTrue(fan.running() && fan.getUpdateTag(level.registryAccess()).getBoolean("running")
                    && power.getEnergyStored() >= 2048-320, "one paid stroke per five ticks, animation active");
        });
        h.runAfterDelay(29,()->{
            h.assertTrue(!fan.running() && power.getEnergyStored()==2048-640
                    && tank.getFluidInTank(0).getAmount()==340 && cells.stream().allMatch(p->air.oxygenAt(p)==10),
                    "all four parts seal, upper rear tank supplies 160 mB, full room stops rotor");
            new Fan(pos.above(),fan.gasPort(Direction.NORTH),power).hammer(h);
        });
        h.runAfterDelay(37,()->h.assertTrue(fan.running() && cells.stream().mapToInt(air::oxygenAt).sum()<160,
                "recovery drives the rotor while transferring air"));
        h.runAfterDelay(60,()->{
            h.assertTrue(!fan.running() && tank.getFluidInTank(0).getAmount()==500 && power.getEnergyStored()==2048-1280,
                    "recovery uses the same upper port and stops in vacuum");
            h.succeed();
        });
    }

    @GameTest(template="empty", timeoutTicks=140)
    public static void twoRoomsShareOneSheetmetalTank(GameTestHelper h) {
        var level = h.getLevel();
        var source = FluidWorldTests.formIE(h, "sheetmetal_tank", oxygen(1000)).masterPos();
        var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, source, Direction.EAST);
        h.assertTrue(tank.fill(oxygen(1000), EXECUTE) == 1000, "one central oxygen tank");
        var branch = source.east(3);
        var a = branch.east(2);
        var b = branch.north(3);
        enclose(h, List.of(a, b));
        var one = install(h, a.west(), Direction.EAST, 0, 1000);
        var two = install(h, b.south(), Direction.NORTH, 0, 1000);
        for (int i = 1; i <= 3; i++) pipe(h, source.east(i));
        pipe(h, branch.north());
        var air = HabitatAir.get(level);
        h.succeedWhen(() -> {
            h.assertTrue(air.oxygenAt(a) == 10 && air.oxygenAt(b) == 10, "both branches receive oxygen");
            h.assertTrue(one.buffer() == 0 && two.buffer() == 0 && tank.getFluidInTank(0).getAmount() == 980,
                    "two separate rooms draw exactly 20 mB from the same pipe network");
        });
    }

    @GameTest(template="empty")
    public static void blowerInspectionAndPowerLimit(GameTestHelper h) {
        var level = h.getLevel();
        var a = start(h);
        enclose(h, List.of(a, a.east(), a.east(2), a.east(3), a.east(4), a.east(5)));
        var tank = smallTank(h, a.west(2));
        tank.fill(oxygen(1000), EXECUTE);
        var fan = install(h, a.west(), Direction.EAST, 0, 160);
        var label = ((BlowerBlockEntity)level.getBlockEntity(fan.pos)).readout();
        h.assertTrue(label.getString().contains(Component.translatable("gui.immersive_aeronautics.blower_sealed").getString())
                && tank.getFluidInTank(0).getAmount() == 1000 && fan.buffer() == 0, "inspect supply without taking gas");
        h.runAfterDelay(12, () -> {
            var air = HabitatAir.get(level);
            h.assertTrue(tank.getFluidInTank(0).getAmount() == 950 && fan.buffer() == 0 && fan.power.getEnergyStored() == 0
                    && air.oxygenAt(a.east(4)) == 10 && air.oxygenAt(a.east(5)) == 0, "one powered stroke draws at most 50 mB");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void blowerDrawsOnlyMissingOxygenWhenReady(GameTestHelper h) {
        var a = start(h);
        var level = h.getLevel();
        enclose(h, List.of(a));
        var tank = smallTank(h, a.west(2));
        tank.fill(oxygen(1000), EXECUTE);
        var fan = install(h, a.west(), Direction.EAST, 3, 0);
        h.runAfterDelay(7, () -> {
            h.assertTrue(tank.getFluidInTank(0).getAmount() == 1000 && fan.buffer() == 3, "no power, no pull");
            level.removeBlock(a.above(), false);
            fan.power.receiveEnergy(1000, false);
            h.runAfterDelay(10, () -> {
                h.assertTrue(tank.getFluidInTank(0).getAmount() == 1000 && fan.buffer() == 3, "no pull during leak");
                level.setBlockAndUpdate(a.above(), IAContent.CABIN_WALL.get().defaultBlockState());
                h.runAfterDelay(24, () -> {
                    h.assertTrue(tank.getFluidInTank(0).getAmount() == 993 && fan.buffer() == 0
                            && HabitatAir.get(level).oxygenAt(a) == 10, "use the 3 mB buffer before drawing the missing 7 mB");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void incompatiblePipedGasRemainsInTank(GameTestHelper h) {
        var a = start(h);
        var level = h.getLevel();
        enclose(h, List.of(a));
        var tank = smallTank(h, a.west(3));
        tank.fill(new FluidStack(IAFluids.get("nitrogen"), 300), EXECUTE);
        var fan = install(h, a.west(), Direction.EAST, 0, 1000);
        pipe(h, a.west(2));
        h.runAfterDelay(9, () -> {
            h.assertTrue(tank.drain(300, EXECUTE).getAmount() == 300, "pipe did not remove nitrogen");
            tank.fill(TemperatureTier.apply(oxygen(200), TemperatureTier.CRYOGENIC), EXECUTE);
            h.runAfterDelay(9, () -> {
                h.assertTrue(tank.drain(200, EXECUTE).getAmount() == 200 && fan.power.getEnergyStored() == 1000
                        && HabitatAir.get(level).oxygenAt(a) == 0, "cold gas rejected without loss");
                tank.fill(oxygen(4), EXECUTE);
                h.runAfterDelay(9, () -> {
                    h.assertTrue(tank.getFluidInTank(0).isEmpty() && HabitatAir.get(level).oxygenAt(a) == 4,
                            "a partial supply still reaches the room");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void blowerPreservesLegacyBuffer(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a));
        var fan = install(h, a.west(), Direction.EAST, 0, 2000);
        var level = h.getLevel();
        var be = level.getBlockEntity(fan.pos);
        var saved = be.saveWithFullMetadata(level.registryAccess());
        saved.putInt("oxygen", 4000);
        be.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(fan.buffer() == 4000 && fan.gas.fill(oxygen(1), EXECUTE) == 0, "keep old stock, refuse more");
        h.runAfterDelay(8, () -> {
            h.assertTrue(fan.buffer() == 3990 && HabitatAir.get(level).oxygenAt(a) == 10, "legacy stock remains usable");
            fan.hammer(h);
            h.runAfterDelay(8, () -> {
                h.assertTrue(fan.buffer() == 3990 && HabitatAir.get(level).oxygenAt(a) == 10, "no recovery above capacity");
                h.assertTrue(fan.gas.drain(3000, EXECUTE).getAmount() == 3000, "recover excess from rear");
                h.runAfterDelay(8, () -> {
                    h.assertTrue(fan.buffer() == 1000 && HabitatAir.get(level).oxygenAt(a) == 0, "resume at new limit");
                    h.succeed();
                });
            });
        });
    }

    private static void enclose(GameTestHelper h, List<BlockPos> cells) {
        var level = h.getLevel();
        for (var cell : cells) {
            level.setBlockAndUpdate(cell, Blocks.AIR.defaultBlockState());
            for (var side : Direction.values()) {
                var adjacent = cell.relative(side);
                if (!cells.contains(adjacent))
                    level.setBlockAndUpdate(adjacent, IAContent.CABIN_WALL.get().defaultBlockState());
            }
        }
    }

    @GameTest(template="empty")
    public static void blowerPortsModeAndPersistence(GameTestHelper h) {
        var level = h.getLevel();
        var fan = install(h, start(h), Direction.EAST, 0, 1000);
        h.assertTrue(level.getRecipeManager().byKey(IAContent.BLOWER.getId().withPrefix("crafting/")).isPresent(),
                "blower recipe available");
        h.assertTrue(level.getCapability(Capabilities.FluidHandler.BLOCK, fan.pos, Direction.EAST) == null
                && level.getCapability(Capabilities.EnergyStorage.BLOCK, fan.pos, Direction.WEST) == null, "separate interfaces");
        h.assertTrue(fan.gas.fill(new FluidStack(IAFluids.get("nitrogen"), 10), EXECUTE) == 0
                && fan.gas.fill(TemperatureTier.apply(oxygen(10), TemperatureTier.CRYOGENIC), EXECUTE) == 0,
                "reject nitrogen and cryogenic oxygen");
        h.assertTrue(fan.gas.fill(oxygen(60), SIMULATE) == 60 && fan.buffer() == 0, "simulate fill");
        fan.gas.fill(oxygen(60), EXECUTE);
        h.assertTrue(fan.gas.drain(60, EXECUTE).isEmpty(), "cannot drain in supply mode");
        fan.hammer(h);
        var be = level.getBlockEntity(fan.pos);
        var saved = be.saveWithFullMetadata(level.registryAccess());
        h.assertTrue(fan.gas.fill(oxygen(10), EXECUTE) == 0 && fan.gas.drain(60, SIMULATE).getAmount() == 60
                && fan.buffer() == 60, "cached handler reverses on toggle");
        fan.gas.drain(60, EXECUTE);
        be.loadWithComponents(saved, level.registryAccess());
        h.assertTrue(fan.buffer() == 60 && fan.power.getEnergyStored() == 1000
                && level.getBlockState(fan.pos).getValue(BlowerBlock.EXTRACTING), "save and reload fan");
        fan.hammer(h);
        h.assertTrue(fan.gas.fill(oxygen(10), EXECUTE) == 10, "switch back");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void supplyFollowsBendsAndPreservesBlocks(GameTestHelper h) {
        var a = start(h);
        var cells = List.of(a, a.east(), a.east().south(), a.east().south(2), a.south(2));
        enclose(h, cells);
        h.getLevel().setBlockAndUpdate(a.above(), IAContent.REINFORCED_AVIATION_GLASS.get().defaultBlockState());
        var fan = install(h, a.west(), Direction.EAST, 23, 1000);
        h.runAfterDelay(8, () -> {
            var level = h.getLevel();
            var air = HabitatAir.get(level);
            h.assertTrue(fan.buffer() == 0 && fan.power.getEnergyStored() < 1000, "powered transfer");
            int[] expected = {10, 10, 3, 0, 0};
            var copy = HabitatAir.load(air.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
            for (int i=0; i<cells.size(); i++) {
                var pos = cells.get(i);
                h.assertTrue(air.oxygenAt(pos) == expected[i] && copy.oxygenAt(pos) == expected[i]
                        && level.getBlockState(pos).isAir(), "outlet order and save round trip at " + i);
            }
            h.succeed();
        });
    }

    private static void placeDoor(GameTestHelper h, BlockPos pos, Block door, Direction facing) {
        var level = h.getLevel();
        level.setBlockAndUpdate(pos.below(), IAContent.CABIN_WALL.get().defaultBlockState());
        level.removeBlock(pos, false);
        level.removeBlock(pos.above(), false);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.relative(facing.getOpposite()).getBottomCenter());
        player.setYRot(facing.toYRot());
        var stack = new ItemStack(door);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(pos.getBottomCenter(), Direction.UP, pos.below(), false);
        var result = stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        h.assertTrue(result.consumesAction() && stack.isEmpty() && level.getBlockState(pos).is(door)
                && level.getBlockState(pos).getValue(DoorBlock.FACING) == facing
                && level.getBlockState(pos.above()).is(door)
                && level.getBlockState(pos.above()).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER,
                "one door item places both halves facing " + facing);
    }

    private static void useDoor(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        var state = level.getBlockState(pos);
        var face = state.getValue(DoorBlock.FACING).getOpposite();
        var target = pos.getCenter().relative(face.getClockWise(), 0.44).relative(face, 0.25);
        var hit = new BlockHitResult(target, face, pos, false);
        h.assertTrue(state.useWithoutItem(level, h.makeMockPlayer(GameType.SURVIVAL), hit).consumesAction(),
                "use the rail on either half");
    }

    @GameTest(template="empty")
    public static void airlockPassagePowerAndLoot(GameTestHelper h) {
        var level = h.getLevel();
        var door = IAContent.AIRLOCK_DOOR.get();
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var pick = new ItemStack(Items.IRON_PICKAXE);
        int duration = AirlockDoorEntity.DURATION;
        for (var facing : Direction.Plane.HORIZONTAL) {
            var pos = start(h).relative(facing, 2);
            placeDoor(h, pos, door, facing);
            var motion = (AirlockDoorEntity) level.getBlockEntity(pos);
            var passage = new AABB(pos).deflate(0.2, 0, 0.2).expandTowards(0, 0.8, 0)
                    .expandTowards(facing.getStepX(), 0, facing.getStepZ())
                    .expandTowards(-facing.getStepX(), 0, -facing.getStepZ());
            var signal = pos.above().relative(facing.getClockWise());
            h.assertTrue(!level.noCollision(player, passage), "closed panel stops passage");
            useDoor(h, pos.above());
            h.assertTrue(motion.step() == 0 && !level.noCollision(player, passage), "lock releases before movement");
            h.runAfterDelay(9, () -> {
                for (var half : List.of(pos, pos.above())) {
                    var center = half.getCenter();
                    var gap = center.relative(facing.getCounterClockWise(), .22);
                    var leaf = center.relative(facing.getClockWise(), .22);
                    h.assertTrue(level.noCollision(player, AABB.ofSize(gap,.08,.1,.08))
                            && !level.noCollision(player, AABB.ofSize(leaf,.08,.1,.08)),
                            "both halves slide to the same side facing " + facing);
                }
            });
            h.runAfterDelay(duration+1, () -> {
                h.assertTrue(level.noCollision(player, passage), "player fits through both halves facing " + facing);
                useDoor(h, pos);
                h.assertTrue(!level.getBlockState(pos.above()).getValue(DoorBlock.OPEN), "lower rail closes upper half");
            });
            h.runAfterDelay(duration+9, () -> {
                int before = motion.step();
                h.assertTrue(before > 0 && before < duration && !level.noCollision(player, passage), "closing panel has collision");
                level.setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.assertTrue(motion.step() == before, "power reverses a moving door without a jump");
                useDoor(h, pos);
            });
            h.runAfterDelay(2*duration+10, () -> {
                h.assertTrue(level.noCollision(player, passage) && level.getBlockState(pos).getValue(DoorBlock.POWERED),
                        "power at the top holds the whole passage open");
                level.removeBlock(signal, false);
                h.assertTrue(!level.getBlockState(pos).getValue(DoorBlock.OPEN), "power loss closes the door");
            });
            h.runAfterDelay(3*duration+11, () -> {
                h.assertTrue(motion.step()==0 && !level.noCollision(player, passage), "the panel reseals the opening");
                var drops = Block.getDrops(level.getBlockState(pos), level, pos, motion, player, pick);
                h.assertTrue(drops.size() == 1 && drops.getFirst().is(door.asItem()) && drops.getFirst().getCount() == 1
                        && Block.getDrops(level.getBlockState(pos.above()), level, pos.above(), null, player, pick).isEmpty(),
                        "only lower half drops one item");
                level.removeBlock(pos, false);
                h.assertTrue(level.isEmptyBlock(pos.above()) && level.getBlockEntity(pos)==null,
                        "removing the lower half clears the frame and mechanism");
            });
        }
        h.runAfterDelay(3*duration+12, h::succeed);
    }

    @GameTest(template="empty")
    public static void airlockSealsWhileOpenAndVentsWhenBroken(GameTestHelper h) {
        var level = h.getLevel();
        var a = start(h);
        var door = a.east();
        var outside = door.east();
        enclose(h, List.of(a, a.above(), outside, outside.above()));
        placeDoor(h, door, IAContent.AIRLOCK_DOOR.get(), Direction.EAST);
        useDoor(h, door);
        var fan = install(h, a.west(), Direction.EAST, 100, 1000);
        var air = HabitatAir.get(level);
        h.runAfterDelay(15, () -> {
            h.assertTrue(air.oxygenAt(a) == 10 && air.oxygenAt(a.above()) == 10 && fan.buffer() == 80
                    && air.oxygenAt(door) == 0 && air.oxygenAt(door.above()) == 0
                    && air.oxygenAt(outside) == 0 && air.oxygenAt(outside.above()) == 0,
                    "an open airlock keeps two rooms separate");
            useDoor(h, door.above());
            level.removeBlock(outside.above(2), false);
        });
        h.runAfterDelay(27, () -> useDoor(h, door));
        h.runAfterDelay(42, () -> {
            h.assertTrue(level.getBlockState(door).getValue(DoorBlock.OPEN)
                    && air.oxygenAt(a) == 10 && air.oxygenAt(a.above()) == 10
                    && fan.buffer() == 80 && fan.power.getEnergyStored() == 840,
                    "opening onto a breach does not vent or refill");
            level.removeBlock(door.above(), false);
            h.assertTrue(level.isEmptyBlock(door), "breaking the upper half removes the seal");
        });
        h.runAfterDelay(57, () -> {
            h.assertTrue(air.oxygenAt(a) < 10 && fan.buffer() == 80, "breach vents and stops supply");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void ordinaryIronDoorCannotSealHabitat(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a, a.above()));
        placeDoor(h, a.south(), Blocks.IRON_DOOR, Direction.SOUTH);
        var fan = install(h, a.north(), Direction.SOUTH, 100, 1000);
        h.runAfterDelay(14, () -> {
            h.assertTrue(fan.buffer() == 100 && fan.power.getEnergyStored() == 1000
                    && HabitatAir.get(h.getLevel()).oxygenAt(a) == 0, "even a closed iron door leaks");
            h.succeed();
        });
    }

    @GameTest(template="empty")
    public static void leakBlocksSupplyAndRepairResumes(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a));
        var level = h.getLevel();
        level.setBlockAndUpdate(a.above(), Blocks.OAK_SLAB.defaultBlockState());
        var fan = install(h, a.west(), Direction.EAST, 100, 1000);
        h.runAfterDelay(11, () -> {
            h.assertTrue(fan.buffer() == 100 && fan.power.getEnergyStored() == 1000
                    && HabitatAir.get(level).oxygenAt(a) == 0, "slab cannot seal a roof");
            level.setBlockAndUpdate(a.above(), Blocks.WHITE_CONCRETE.defaultBlockState());
            h.runAfterDelay(25, () -> {
                h.assertTrue(fan.buffer() == 90 && HabitatAir.get(level).oxygenAt(a) == 10, "repair fills exactly once");
                level.removeBlock(a.above(), false);
                h.runAfterDelay(15, () -> {
                    int left = HabitatAir.get(level).oxygenAt(a);
                    h.assertTrue(left > 0 && left < 10 && fan.buffer() == 90, "gradual loss without automatic replenishment");
                    level.setBlockAndUpdate(a.above(), IAContent.CABIN_WALL.get().defaultBlockState());
                    h.runAfterDelay(26, () -> {
                        h.assertTrue(HabitatAir.get(level).oxygenAt(a) == 10 && fan.buffer() == 80 + left, "top up only lost gas");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void sharedVolumeAndRecoveryToTank(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a, a.east(), a.east(2)));
        var one = install(h, a.west(), Direction.EAST, 20, 2000);
        var two = install(h, a.east(3), Direction.WEST, 20, 2000);
        var level = h.getLevel();
        h.runAfterDelay(10, () -> {
            h.assertTrue(one.buffer() + two.buffer() == 10, "two fans share 30 mB capacity");
            one.hammer(h);
            two.hammer(h);
            var back = one.pos.west();
            level.setBlockAndUpdate(back, IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
            var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, back, Direction.EAST);
            h.runAfterDelay(20, () -> {
                int stored = tank.getFluidInTank(0).getAmount();
                h.assertTrue(stored + one.buffer() + two.buffer() == 40 && HabitatAir.get(level).oxygenAt(a) == 0,
                        "no duplication or venting on recovery");
                int left = two.gas.drain(1000, EXECUTE).getAmount();
                h.assertTrue(stored + left == 40, "active output and manual extraction");
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void powerLossAndFullBufferDoNotDestroyOxygen(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a));
        var fan = install(h, a.west(), Direction.EAST, 1000, 0);
        var air = HabitatAir.get(h.getLevel());
        h.assertTrue(fan.gas.getTankCapacity(0) == 1000 && fan.gas.fill(oxygen(1), EXECUTE) == 0,
                "one bucket buffer");
        h.runAfterDelay(7, () -> {
            h.assertTrue(air.oxygenAt(a) == 0 && fan.buffer() == 1000, "no work without FE");
            fan.power.receiveEnergy(160, false);
            h.runAfterDelay(8, () -> {
                h.assertTrue(air.oxygenAt(a) == 10 && fan.power.getEnergyStored() == 0, "stored air survives outage");
                fan.gas.fill(oxygen(10), EXECUTE);
                fan.hammer(h);
                fan.power.receiveEnergy(1000, false);
                h.runAfterDelay(8, () -> {
                    h.assertTrue(fan.buffer() == 1000 && air.oxygenAt(a) == 10 && fan.power.getEnergyStored() == 1000,
                            "backpressure preserves air and FE");
                    fan.gas.drain(4, EXECUTE);
                    h.runAfterDelay(7, () -> {
                        h.assertTrue(fan.buffer() == 1000 && air.oxygenAt(a) == 6, "recover only available space");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void unloadedVentPausesWithoutFetchingChunks(GameTestHelper h) {
        var level = h.getLevel();
        var pos = new BlockPos(1600000, 80, 1600000);
        var fan = new BlowerBlockEntity(pos, IAContent.BLOWER.get().defaultBlockState());
        fan.setLevel(level);
        var missing = Component.translatable("gui.immersive_aeronautics.blower_unloaded");
        h.assertTrue(fan.readout().getString().contains(missing.getString()), "unavailable chunk is not a leak");
        h.assertTrue(level.getChunkSource().getChunkNow(pos.getX() >> 4, (pos.getZ()-1) >> 4) == null,
                "inspection cannot request a chunk");
        h.succeed();
    }

    @GameTest(template="empty")
    public static void partitionAndRejoinKeepIndependentInventories(GameTestHelper h) {
        var a = start(h);
        var level = h.getLevel();
        var air = HabitatAir.get(level);
        enclose(h, List.of(a, a.east(), a.east(2)));
        var fan = install(h, a.west(), Direction.EAST, 10, 2000);
        h.runAfterDelay(7, () -> {
            level.setBlockAndUpdate(a.east(), IAContent.CABIN_WALL.get().defaultBlockState());
            var second = install(h, a.east(3), Direction.WEST, 40, 2000);
            h.runAfterDelay(8, () -> {
                h.assertTrue(air.oxygenAt(a) == 10 && air.oxygenAt(a.east()) == 0
                        && air.oxygenAt(a.east(2)) == 10 && second.buffer() == 30, "separate sealed pockets");
                fan.hammer(h);
                h.runAfterDelay(7, () -> {
                    h.assertTrue(fan.buffer() == 10 && air.oxygenAt(a) == 0 && air.oxygenAt(a.east(2)) == 10,
                            "recovery cannot cross a sealed bulkhead");
                    fan.gas.drain(10, EXECUTE);
                    fan.hammer(h);
                    level.removeBlock(a.east(), false);
                    h.runAfterDelay(8, () -> {
                        h.assertTrue(air.oxygenAt(a) == 10 && air.oxygenAt(a.east()) == 10
                                && air.oxygenAt(a.east(2)) == 10 && second.buffer() == 10, "only new capacity filled");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void blockedVentAndAutomaticOutput(GameTestHelper h) {
        var a = start(h);
        var level = h.getLevel();
        enclose(h, List.of(a));
        level.setBlockAndUpdate(a, Blocks.STONE.defaultBlockState());
        var fan = install(h, a.west(), Direction.EAST, 10, 2000);
        h.runAfterDelay(9, () -> {
            h.assertTrue(fan.buffer() == 10 && fan.power.getEnergyStored() == 2000, "solid outlet stalls supply");
            level.removeBlock(a, false);
            h.runAfterDelay(25, () -> {
                h.assertTrue(fan.buffer() == 0 && HabitatAir.get(level).oxygenAt(a) == 10, "cleared outlet");
                var back = fan.pos.west();
                level.setBlockAndUpdate(back, IAContent.machineBlock(MachineKind.TANK).defaultBlockState());
                var tank = level.getCapability(Capabilities.FluidHandler.BLOCK, back, Direction.EAST);
                fan.hammer(h);
                h.runAfterDelay(14, () -> {
                    var recovered = tank.getFluidInTank(0);
                    h.assertTrue(recovered.getFluid() == IAFluids.get("oxygen") && recovered.getAmount() == 10
                            && fan.buffer() == 0 && HabitatAir.get(level).oxygenAt(a) == 0, "rear output fills existing tank");
                    level.removeBlock(fan.pos, false);
                    h.assertTrue(fan.power.receiveEnergy(200, false) == 0, "stale connection closed");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void breathingUsesHeadCellAndLeavesBottleAlone(GameTestHelper h) {
        var a = start(h);
        enclose(h, List.of(a, a.east()));
        var level = h.getLevel();
        var fan = install(h, a.west(), Direction.EAST, 10, 1000);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var bottle = OxygenTankItem.full();
        player.setItemInHand(InteractionHand.MAIN_HAND, bottle);
        h.runAfterDelay(8, () -> {
            player.setPos(a.east().getCenter().add(0, -player.getEyeHeight(), 0));
            h.assertTrue(!HabitatAir.breathe(level, player), "wavefront has not reached player");
            player.setPos(a.getCenter().add(0, -player.getEyeHeight(), 0));
            for (int i=0; i<IAConfig.BREATH_INTERVAL.get(); i++)
                h.assertTrue(HabitatAir.breathe(level, player), "room oxygen without suit");
            h.assertTrue(HabitatAir.get(level).oxygenAt(a) == 9 && OxygenTankItem.amount(bottle) == 1000
                    && fan.buffer() == 0, "one mB consumed only from room");
            level.removeBlock(fan.pos, false);
            h.runAfterDelay(15, () -> {
                h.assertTrue(HabitatAir.get(level).oxygenAt(a) < 9, "venting continues without the fan");
                h.succeed();
            });
        });
    }
}
