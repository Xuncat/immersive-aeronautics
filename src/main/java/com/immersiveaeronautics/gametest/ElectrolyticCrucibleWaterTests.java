package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Exercises the runtime-only IT crucible through IE's public multiblock/capability APIs. */
@GameTestHolder(ImmersiveAeronautics.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElectrolyticCrucibleWaterTests {
    private static final ResourceLocation HYDROGEN = ResourceLocation.fromNamespaceAndPath("immersivetechnology", "hydrogen");
    private static final ResourceLocation OXYGEN = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "oxygen");
    private record FluidPort(IFluidHandler handler) {}
    private record MachinePorts(List<FluidPort> fluids, List<IEnergyStorage> energy) {}

    private static TemplateMultiblock template() {
        return (TemplateMultiblock) MultiblockHandler.getMultiblocks().stream()
                .filter(m -> m.getUniqueName().equals(ResourceLocation.fromNamespaceAndPath("immersivetechnology", "multiblocks/electrolytic_crucible_battery")))
                .findFirst().orElseThrow(() -> new AssertionError("IT electrolytic crucible template is not registered"));
    }

    private static MachinePorts form(GameTestHelper h) {
        TemplateMultiblock t = template();
        BlockPos origin = h.absolutePos(new BlockPos(6, 1, 6));
        for (var info : t.getStructure(h.getLevel())) {
            BlockPos pos = origin.offset(info.pos());
            h.getLevel().setBlock(pos, info.state(), Block.UPDATE_ALL);
            if (info.nbt() != null && h.getLevel().getBlockEntity(pos) != null)
                h.getLevel().getBlockEntity(pos).loadWithComponents(info.nbt(), h.getLevel().registryAccess());
        }
        h.assertTrue(t.createStructure(h.getLevel(), origin.offset(t.getTriggerOffset()), Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)), "IT template forms through IE's public API");
        List<FluidPort> fluids = new ArrayList<>();
        List<IEnergyStorage> energy = new ArrayList<>();
        for (var info : t.getStructure(h.getLevel())) for (Direction side : Direction.values()) {
            BlockPos pos = origin.offset(info.pos());
            IFluidHandler fluid = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, side);
            if (fluid != null) fluids.add(new FluidPort(fluid));
            IEnergyStorage storage = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
            if (storage != null && energy.stream().noneMatch(existing -> existing == storage)) energy.add(storage);
        }
        h.assertTrue(!fluids.isEmpty(), "formed IT machine exposes fluid capabilities");
        h.assertTrue(!energy.isEmpty(), "formed IT machine exposes energy capability");
        return new MachinePorts(fluids, energy);
    }

    private static int amount(MachinePorts machine, ResourceLocation fluidId) {
        int result = 0;
        Set<IFluidHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (FluidPort port : machine.fluids()) if (seen.add(port.handler())) {
            for (int tank = 0; tank < port.handler().getTanks(); tank++) {
                FluidStack stack = port.handler().getFluidInTank(tank);
                if (!stack.isEmpty() && fluidId.equals(BuiltInRegistries.FLUID.getKey(stack.getFluid())))
                    result += stack.getAmount();
            }
        }
        return result;
    }

    private static String tankState(MachinePorts machine) {
        StringBuilder state = new StringBuilder();
        Set<IFluidHandler> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (FluidPort port : machine.fluids()) if (seen.add(port.handler())) {
            for (int tank = 0; tank < port.handler().getTanks(); tank++) {
                FluidStack stack = port.handler().getFluidInTank(tank);
                if (!stack.isEmpty()) {
                    if (!state.isEmpty()) state.append(", ");
                    state.append(BuiltInRegistries.FLUID.getKey(stack.getFluid())).append(":")
                            .append(stack.getAmount()).append("/").append(port.handler().getTankCapacity(tank));
                }
            }
        }
        return state.isEmpty() ? "empty" : state.toString();
    }

    private static FluidPort portHolding(MachinePorts machine, ResourceLocation fluidId) {
        return machine.fluids().stream().filter(port -> {
            for (int tank = 0; tank < port.handler().getTanks(); tank++) {
                FluidStack stack = port.handler().getFluidInTank(tank);
                if (!stack.isEmpty() && fluidId.equals(BuiltInRegistries.FLUID.getKey(stack.getFluid()))) return true;
            }
            return false;
        }).findFirst().orElseThrow(() -> new AssertionError("no public output port holds " + fluidId));
    }

    private static FluidPort waterInput(GameTestHelper h, MachinePorts machine, int amount) {
        FluidStack water = new FluidStack(Fluids.WATER, amount);
        return machine.fluids().stream()
                .filter(p -> p.handler().fill(water.copy(), IFluidHandler.FluidAction.SIMULATE) >= amount)
                .findFirst().orElseThrow(() -> new AssertionError("no public port accepts " + amount + " mB water"));
    }

    @GameTest(template = "empty", timeoutTicks = 700)
    public static void formedCrucibleElectrolyzesWaterToHydrogenAndOxygenAndMeasuresOneBatch(GameTestHelper h) {
        MachinePorts machine = form(h);
        FluidPort input = waterInput(h, machine, 1000);
        int initialWater = input.handler().getFluidInTank(0).getAmount();
        ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_BASELINE input before injection={}mB", initialWater);
        h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000, "inject exact water recipe batch");
        IEnergyStorage power = machine.energy().getFirst();
        int[] activeTicks = {0};
        int[] energyAccepted = {0};
        int[] initialStored = {power.getEnergyStored()};
        h.onEachTick(() -> {
            activeTicks[0]++;
            energyAccepted[0] += power.receiveEnergy(2048, false);
            int hydrogen = amount(machine, HYDROGEN);
            int oxygen = amount(machine, OXYGEN);
            if (hydrogen >= 2000 && oxygen >= 1000) {
                int elapsed = activeTicks[0];
                int consumedFe = energyAccepted[0] + initialStored[0] - power.getEnergyStored();
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_BASELINE one batch: poweredTicks={}, inputBefore={}mB, acceptedFE={}, netConsumedFE={}, storedAfter={}FE, H2={}mB, O2={}mB",
                        elapsed, initialWater, energyAccepted[0], consumedFe, power.getEnergyStored(), hydrogen, oxygen);
                h.assertTrue(elapsed >= 160 && elapsed <= 162, "nominal 160-tick batch should complete within the measured public-tick window");
                h.assertTrue(consumedFe >= 327680 && consumedFe <= 329728,
                        "nominal 327680 FE batch should match measured net energy within one 2048 FE tick");
                h.succeed();
            }
            if (h.getTick() == 680) h.fail("electrolyzer did not settle both outputs; H2=" + hydrogen + " O2=" + oxygen);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 2300)
    public static void fullHydrogenOutputBehaviorIsMeasuredAndDrainAllowsNextBatch(GameTestHelper h) {
        MachinePorts machine = form(h);
        FluidPort input = waterInput(h, machine, 5000);
        int initialWater = input.handler().getFluidInTank(0).getAmount();
        int addWater = 5000 - initialWater;
        h.assertTrue(addWater >= 0 && input.handler().fill(new FluidStack(Fluids.WATER, addWater), EXECUTE) == addWater,
                "buffer exactly five batches before measuring the full output");
        IEnergyStorage power = machine.energy().getFirst();
        long[] stableSince = {-1};
        int[] phase = {0};
        int[] acceptedDuringRun = {0};
        h.onEachTick(() -> {
            acceptedDuringRun[0] += power.receiveEnergy(2048, false);
            int hydrogen = amount(machine, HYDROGEN);
            int oxygen = amount(machine, OXYGEN);
            int water = input.handler().getFluidInTank(0).getAmount();
            if (phase[0] == 0 && hydrogen == 10000 && oxygen == 5000 && water == 0) {
                if (stableSince[0] < 0) stableSince[0] = h.getTick();
                if (h.getTick() - stableSince[0] >= 20) {
                    ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_BLOCKAGE stable full hydrogen output: H2={}mB O2={}mB tanks={}",
                            hydrogen, oxygen, tankState(machine));
                    h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                            "inject one exact batch after H2 output is saturated");
                    phase[0] = 1;
                }
            } else if (phase[0] == 1 && hydrogen == 10000 && oxygen == 6000 && water == 0) {
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_BLOCKAGE full-H2 batch result: H2={}mB O2={}mB; secondary output advanced while H2 remained full",
                        hydrogen, oxygen);
                FluidStack drained = portHolding(machine, HYDROGEN).handler().drain(new FluidStack(
                        BuiltInRegistries.FLUID.get(HYDROGEN), 2000), EXECUTE);
                h.assertTrue(drained.getAmount() == 2000, "drain 2000 mB hydrogen to return headroom");
                h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                        "inject a new batch after output space returns");
                phase[0] = 2;
            } else if (phase[0] == 2 && hydrogen == 10000 && oxygen == 7000 && water == 0) {
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_BLOCKAGE after drain: H2={}mB O2={}mB acceptedFE={}",
                        hydrogen, oxygen, acceptedDuringRun[0]);
                h.succeed();
            }
            if (h.getTick() == 2250) h.fail("output-capacity sequence stalled in phase " + phase[0] + ": H2=" + hydrogen
                    + " O2=" + oxygen + " inputWater=" + water + " tanks=" + tankState(machine));
        });
    }

    @GameTest(template = "empty", timeoutTicks = 3800)
    public static void fullOxygenOutputBehaviorAndDrainRecoveryAreMeasured(GameTestHelper h) {
        MachinePorts machine = form(h);
        FluidPort input = waterInput(h, machine, 1000);
        int initialWater = input.handler().getFluidInTank(0).getAmount();
        h.assertTrue(initialWater <= 1000 && input.handler().fill(new FluidStack(Fluids.WATER, 1000 - initialWater), EXECUTE) == 1000 - initialWater,
                "start with exactly one water batch");
        IEnergyStorage power = machine.energy().getFirst();
        int[] phase = {0};
        int[] batchesInPhase = {0};
        int[] targetHydrogen = {2000};
        int[] targetOxygen = {1000};
        long[] blockedSince = {-1};
        int[] accepted = {0};
        h.onEachTick(() -> {
            accepted[0] += power.receiveEnergy(2048, false);
            int hydrogen = amount(machine, HYDROGEN);
            int oxygen = amount(machine, OXYGEN);
            int water = input.handler().getFluidInTank(0).getAmount();
            if (phase[0] <= 1 && hydrogen == targetHydrogen[0] && oxygen == targetOxygen[0] && water == 0) {
                batchesInPhase[0]++;
                if (batchesInPhase[0] < 5) {
                    targetHydrogen[0] += 2000;
                    targetOxygen[0] += 1000;
                    h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                            "inject one controlled batch before output capacity is reached");
                } else if (phase[0] == 0) {
                    ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE setup: H2={}mB O2={}mB", hydrogen, oxygen);
                    FluidStack drained = portHolding(machine, HYDROGEN).handler().drain(
                            new FluidStack(BuiltInRegistries.FLUID.get(HYDROGEN), 10000), EXECUTE);
                    h.assertTrue(drained.getAmount() == 10000, "empty hydrogen while preserving the 5000 mB oxygen fill");
                    phase[0] = 1;
                    batchesInPhase[0] = 0;
                    targetHydrogen[0] = 2000;
                    targetOxygen[0] = 6000;
                    h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                            "start a second controlled five-batch group");
                } else {
                    ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE both tanks full after ten batches: H2={}mB O2={}mB", hydrogen, oxygen);
                    FluidStack drained = portHolding(machine, HYDROGEN).handler().drain(
                            new FluidStack(BuiltInRegistries.FLUID.get(HYDROGEN), 10000), EXECUTE);
                    h.assertTrue(drained.getAmount() == 10000, "free hydrogen while preserving the full oxygen output");
                    phase[0] = 2;
                    targetHydrogen[0] = 2000;
                    targetOxygen[0] = 10000;
                    batchesInPhase[0] = 0;
                    h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                            "probe one batch with oxygen full and hydrogen space available");
                }
            } else if (phase[0] == 2 && hydrogen == 2000 && oxygen == 10000 && water == 0) {
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE full O2 result: H2={}mB O2={}mB; hydrogen advanced while oxygen stayed full",
                        hydrogen, oxygen);
                FluidStack drained = portHolding(machine, OXYGEN).handler().drain(
                        new FluidStack(BuiltInRegistries.FLUID.get(OXYGEN), 1000), EXECUTE);
                h.assertTrue(drained.getAmount() == 1000, "free one oxygen output unit after the full-O2 batch");
                h.assertTrue(input.handler().fill(new FluidStack(Fluids.WATER, 1000), EXECUTE) == 1000,
                        "inject a new batch after oxygen space returns");
                phase[0] = 3;
                targetHydrogen[0] = 4000;
                targetOxygen[0] = 10000;
            } else if (phase[0] == 2 && hydrogen == 0 && oxygen == 10000 && water == 1000) {
                if (blockedSince[0] < 0) blockedSince[0] = h.getTick();
                if (h.getTick() - blockedSince[0] >= 320) {
                    ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE full O2 held the batch: H2={}mB O2={}mB input={}mB; waiting for drain",
                            hydrogen, oxygen, water);
                    FluidStack drained = portHolding(machine, OXYGEN).handler().drain(
                            new FluidStack(BuiltInRegistries.FLUID.get(OXYGEN), 1000), EXECUTE);
                    h.assertTrue(drained.getAmount() == 1000, "free oxygen space for the pending batch");
                    phase[0] = 4;
                    targetHydrogen[0] = 2000;
                    targetOxygen[0] = 10000;
                }
            } else if (phase[0] == 3 && hydrogen == targetHydrogen[0] && oxygen == targetOxygen[0] && water == 0) {
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE after drain: H2={}mB O2={}mB acceptedFE={}",
                        hydrogen, oxygen, accepted[0]);
                h.succeed();
            } else if (phase[0] == 4 && hydrogen == targetHydrogen[0] && oxygen == targetOxygen[0] && water == 0) {
                ImmersiveAeronautics.LOGGER.info("IA_ELECTROLYSIS_OXYGEN_BLOCKAGE recovered pending batch after O2 drain: H2={}mB O2={}mB acceptedFE={}",
                        hydrogen, oxygen, accepted[0]);
                h.succeed();
            }
            if (h.getTick() == 3750) h.fail("oxygen-full sequence stalled in phase " + phase[0] + ": H2=" + hydrogen
                    + " O2=" + oxygen + " water=" + water + " tanks=" + tankState(machine));
        });
    }

    @GameTest(template = "empty")
    public static void electrolyzeWaterRecipeLoadsWithTechnologySerializer(GameTestHelper h) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "electrolyze_water");
        var recipe = h.getLevel().getRecipeManager().byKey(id);
        h.assertTrue(recipe.isPresent(), "water electrolysis data recipe must load");
        h.assertTrue(BuiltInRegistries.RECIPE_SERIALIZER.getKey(recipe.orElseThrow().value().getSerializer())
                .equals(ResourceLocation.fromNamespaceAndPath("immersivetechnology", "electrolytic_crucible_battery")),
                "water recipe must use the IT electrolytic crucible serializer");
        h.succeed();
    }
}
