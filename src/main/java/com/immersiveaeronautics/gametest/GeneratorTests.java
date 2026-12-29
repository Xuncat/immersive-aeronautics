package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.IEProperties;
import blusunrize.immersiveengineering.api.wires.ConnectionPoint;
import blusunrize.immersiveengineering.api.wires.GlobalWireNetwork;
import blusunrize.immersiveengineering.api.wires.IImmersiveConnectable;
import blusunrize.immersiveengineering.api.wires.WireType;
import blusunrize.immersiveengineering.common.register.IEBlocks;
import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.generator.GeneratorFuels;
import com.immersiveaeronautics.generator.MagnetGeneratorBlock;
import com.immersiveaeronautics.generator.MagnetGeneratorEntity;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import flaxbeard.immersivepetroleum.common.IPDataComponents;
import flaxbeard.immersivepetroleum.common.blocks.tileentities.GasGeneratorTileEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GeneratorTests {
    private enum Wiring { LV, MV, EXTERNAL, PETROLEUM_EXTERNAL }

    @GameTest(template="empty")
    public static void portableDirectLV(GameTestHelper h) { wireGenerator(h, Wiring.LV); }

    @GameTest(template="empty")
    public static void portableDirectMV(GameTestHelper h) { wireGenerator(h, Wiring.MV); }

    @GameTest(template="empty")
    public static void portableExternalConnector(GameTestHelper h) { wireGenerator(h, Wiring.EXTERNAL); }

    @GameTest(template="empty")
    public static void petroleumExternalConnector(GameTestHelper h) { wireGenerator(h, Wiring.PETROLEUM_EXTERNAL); }

    private static void useTool(Player player, Item tool, BlockPos target, Direction face) {
        var hit = new BlockHitResult(target.getCenter().relative(face, .5), face, target, false);
        tool.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static void wireGenerator(GameTestHelper h, Wiring wiring) {
        boolean lv = wiring == Wiring.LV;
        boolean external = wiring == Wiring.EXTERNAL || wiring == Wiring.PETROLEUM_EXTERNAL;
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 4, 2));
        var start = external ? pos.south() : pos;
        var end = pos.south(5);
        var connector = IEBlocks.Connectors.getEnergyConnector(lv ? "LV" : "MV", false).defaultBlockState();
        Block block = wiring == Wiring.PETROLEUM_EXTERNAL
                ? BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersivepetroleum:gas_generator"))
                : IAContent.MAGNET_GENERATOR.get();
        world.setBlockAndUpdate(pos, block.defaultBlockState());
        var generator = (IImmersiveConnectable)world.getBlockEntity(pos);
        var point = new ConnectionPoint(pos, 0);
        var charged = new ItemStack(block);
        charged.set(IPDataComponents.POWER_DATA, new IPDataComponents.PowerData(8192));
        if (generator instanceof GasGeneratorTileEntity original) {
            original.setFacing(Direction.SOUTH);
            original.readOnPlacement(h.makeMockPlayer(GameType.CREATIVE), charged);
        } else block.setPlacedBy(world, pos, block.defaultBlockState(), null, charged);
        var output = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
        h.assertTrue(output != null && output.getEnergyStored() == 8192, "start with a charged output face");
        if (external) world.setBlockAndUpdate(start, connector.setValue(IEProperties.FACING_ALL, Direction.NORTH));
        var fan = IAContent.BLOWER.get();
        world.setBlockAndUpdate(end.below(2), fan.defaultBlockState());
        fan.setPlacedBy(world, end.below(2), fan.defaultBlockState(), null, new ItemStack(fan));
        var load = world.getCapability(Capabilities.EnergyStorage.BLOCK, end.below(), Direction.UP);
        world.setBlockAndUpdate(end, connector.setValue(IEProperties.FACING_ALL, Direction.DOWN));
        h.runAfterDelay(5, () -> {
            h.assertTrue(load != null && load.getEnergyStored() == 0, "empty remote load");
            h.assertTrue(!generator.canConnectCable(WireType.STEEL, point, Vec3i.ZERO)
                    && !generator.canConnectCable(WireType.REDSTONE, point, Vec3i.ZERO), "no HV or signal wire");
            if (!external) {
                var offset = generator.getConnectionOffset(point, new ConnectionPoint(end, 0), lv ? WireType.COPPER : WireType.ELECTRUM);
                var shape = world.getBlockState(pos).getShape(world, pos);
                h.assertTrue(offset.x == .5 && offset.y == .5 && offset.z == shape.max(Direction.Axis.Z)
                        && offset.z == 1, "wire ends flush with the rear panel");
            }
            var player = h.makeMockPlayer(GameType.CREATIVE);
            var coil = BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:wirecoil_"
                    + (lv ? "copper" : "electrum")));
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(coil));
            var net = GlobalWireNetwork.getNetwork(world);
            if (!external) {
                // Start at the load, then cut at the generator. Reconnect in the other direction.
                useTool(player, coil, end, Direction.UP);
                useTool(player, coil, start, Direction.SOUTH);
                h.assertTrue(net.getLocalNet(start).getConnections(point).size() == 1, "load-first wiring");
                var cutter = BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:wirecutter"));
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(cutter));
                useTool(player, cutter, start, Direction.SOUTH);
                h.assertTrue(net.getLocalNet(start).getConnections(point).isEmpty()
                        && generator.canConnectCable(WireType.COPPER, point, Vec3i.ZERO)
                        && generator.canConnectCable(WireType.ELECTRUM, point, Vec3i.ZERO), "cut frees the terminal");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(coil));
            }
            useTool(player, coil, start, Direction.SOUTH);
            useTool(player, coil, end, Direction.UP);
            h.assertTrue(net.getLocalNet(start) == net.getLocalNet(end), "coil did not link endpoints");
            if (!external) h.assertTrue(!generator.canConnectCable(WireType.COPPER, point, Vec3i.ZERO),
                    "only one wire on the terminal");
            h.runAfterDelay(12, () -> {
                int received = load.getEnergyStored();
                int stored = output.getEnergyStored();
                h.assertTrue(external ? received == 0 && stored == 8192 : received > 0 && stored < 8192,
                        wiring + " remote FE=" + received + " generator FE=" + stored);
                world.removeBlock(start, false);
                h.assertTrue(net.getLocalNet(end).getConnections(new ConnectionPoint(end, 0)).isEmpty(),
                        "removing the source detaches the cable");
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void portableUpgrade(GameTestHelper h) {
        var world = h.getLevel();
        var base = BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersivepetroleum:gas_generator"));
        var circuit = BuiltInRegistries.ITEM.get(ResourceLocation.parse("immersiveengineering:component_electronic_adv"));
        var plate = IAContent.PLATE_AEROSPACE_ALLOY.get();
        var motor = IAContent.HIGH_PERFORMANCE_MOTOR.get();
        var block = IAContent.MAGNET_GENERATOR.get();
        AviationMaterialTests.craft(h, block.asItem(), 1, 3,
                null, circuit, null, plate, base, plate, null, motor, null);
        var old = new ItemStack(base);
        old.set(IPDataComponents.TANK_DATA, new IPDataComponents.TankData(
                new FluidStack(IAFluids.get("immersivepetroleum:gasoline"), 8000)));
        old.set(IPDataComponents.POWER_DATA, new IPDataComponents.PowerData(75));
        var grid = CraftingInput.of(3, 3, List.of(ItemStack.EMPTY, new ItemStack(circuit), ItemStack.EMPTY,
                new ItemStack(plate), old, new ItemStack(plate), ItemStack.EMPTY, new ItemStack(motor), ItemStack.EMPTY));
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, grid, world).orElseThrow().value();
        var upgrade = recipe.assemble(grid, world.registryAccess());
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        var state = block.defaultBlockState().setValue(MagnetGeneratorBlock.FACING, Direction.EAST);
        world.setBlockAndUpdate(pos, state);
        block.setPlacedBy(world, pos, state, null, upgrade);
        var tank = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        var power = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.WEST);
        h.assertTrue(tank != null && tank.getFluidInTank(0).getAmount() == 8000 && power != null
                && power.getEnergyStored() == 75 && !power.canReceive(), "upgrade carries fuel and FE");
        h.assertTrue(world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.EAST) == null
                && world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.WEST) == null, "directional ports");
        world.setBlockAndUpdate(pos.east(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.runAfterDelay(4, () -> {
            h.assertTrue(power.getEnergyStored() == 75 && tank.getFluidInTank(0).getAmount() == 8000, "redstone stops engine");
            world.removeBlock(pos.east(), false);
            h.runAfterDelay(5, () -> {
                int stored = power.getEnergyStored();
                h.assertTrue(stored > 75 && world.getBlockState(pos).getValue(MagnetGeneratorBlock.RUNNING), "outdoor generation");
                var source = (MagnetGeneratorEntity)world.getBlockEntity(pos);
                h.assertTrue(power.extractEnergy(900, true) == 512 && power.extractEnergy(300, false) == 300
                        && source.getAvailableEnergy() == 212, "FE pull reduces the remaining wire budget");
                source.extractEnergy(200);
                h.assertTrue(power.extractEnergy(900, false) == 12 && source.getAvailableEnergy() == 0,
                        "wire output and FE share 512 FE/t");
                var drop = Block.getDrops(world.getBlockState(pos), world, pos, world.getBlockEntity(pos)).getFirst();
                int amount = tank.getFluidInTank(0).getAmount();
                world.removeBlock(pos, false);
                world.setBlockAndUpdate(pos, state);
                block.setPlacedBy(world, pos, state, null, drop);
                h.assertTrue(tank.drain(1, EXECUTE).isEmpty() && power.extractEnergy(1, false) == 0
                        && tank.fill(new FluidStack(IAFluids.get("immersivepetroleum:gasoline"), 1), EXECUTE) == 0,
                        "stale handles closed");
                var restored = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.WEST);
                var refilled = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
                h.assertTrue(restored.getEnergyStored() == stored - 512 && refilled.getFluidInTank(0).getAmount() == amount,
                        "portable inventory survives pickup");
                h.succeed();
            });
        });
    }

    @GameTest(template="empty")
    public static void portableFullBuffer(GameTestHelper h) {
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 3, 5));
        var block = IAContent.MAGNET_GENERATOR.get();
        var state = block.defaultBlockState();
        world.setBlockAndUpdate(pos, state);
        var out = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
        var full = new ItemStack(block);
        full.set(IPDataComponents.POWER_DATA, new IPDataComponents.PowerData(out.getMaxEnergyStored()));
        block.setPlacedBy(world, pos, state, null, full);
        var tank = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        tank.fill(new FluidStack(IAFluids.get("immersiveengineering:biodiesel"), 100), EXECUTE);
        h.runAfterDelay(4, () -> {
            h.assertTrue(tank.getFluidInTank(0).getAmount() == 100 && !world.getBlockState(pos)
                    .getValue(MagnetGeneratorBlock.RUNNING), "no fuel spent with a full buffer");
            out.extractEnergy(512, false);
            h.runAfterDelay(3, () -> {
                var drop = Block.getDrops(world.getBlockState(pos), world, pos, world.getBlockEntity(pos)).getFirst();
                h.assertTrue(tank.getFluidInTank(0).getAmount() == 99, "one mB consumed");
                world.removeBlock(pos, false);
                world.setBlockAndUpdate(pos, state);
                block.setPlacedBy(world, pos, state, null, drop);
                var restored = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
                restored.extractEnergy(512, false);
                h.runAfterDelay(3, () -> {
                    var fuel = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
                    h.assertTrue(fuel.getFluidInTank(0).getAmount() == 99
                            && restored.getEnergyStored() == restored.getMaxEnergyStored(), "remaining half cycle survives pickup");
                    h.succeed();
                });
            });
        });
    }

    @GameTest(template="empty")
    public static void portableFuelBalance(GameTestHelper h) {
        var world = h.getLevel();
        var pos = h.absolutePos(new BlockPos(4, 3, 4));
        world.setBlockAndUpdate(pos, IAContent.MAGNET_GENERATOR.get().defaultBlockState());
        var tank = world.getCapability(Capabilities.FluidHandler.BLOCK, pos, Direction.UP);
        String[] ids = {"immersivepetroleum:diesel", "immersivepetroleum:diesel_sulfur",
                "immersivepetroleum:kerosene", "immersiveengineering:biodiesel", "immersiveengineering:high_power_biodiesel",
                "immersiveengineering:creosote", "immersivepetroleum:gasoline", "immersivepetroleum:benzol",
                "immersivepetroleum:naphtha", "immersiveengineering:plantoil", "immersiveengineering:ethanol", "methanol"};
        long[] expected = {322*4096, 285*4096, 208*4096, 250*4096, 275*4096, 20*4096,
                1024000, 1024000, 683000, 768000, 512000, 409600};
        for (int i = 0; i < ids.length; i++) {
            var fluid = IAFluids.get(ids[i]);
            h.assertTrue(GeneratorFuels.energy(world, fluid) == expected[i]
                    && tank.fill(new FluidStack(fluid, 9000), SIMULATE) == 8000, "fuel "+ids[i]);
        }
        h.assertTrue(tank.fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 0, "no water");
        h.assertTrue(tank.fill(new FluidStack(IAFluids.get("methanol"), 5), EXECUTE) == 5
                && tank.fill(new FluidStack(IAFluids.get("immersiveengineering:ethanol"), 1), SIMULATE) == 0, "no mixing");
        h.runAfterDelay(9, () -> {
            var out = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.SOUTH);
            h.assertTrue(out.getEnergyStored() == 2048 && tank.getFluidInTank(0).isEmpty(), "no rounding losses");
            h.succeed();
        });
    }
}
