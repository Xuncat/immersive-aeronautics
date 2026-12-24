package com.immersiveaeronautics.gametest;

import blusunrize.immersiveengineering.api.crafting.FermenterRecipe;
import blusunrize.immersiveengineering.api.multiblocks.MultiblockHandler;
import blusunrize.immersiveengineering.api.multiblocks.TemplateMultiblock;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockBE;
import blusunrize.immersiveengineering.api.multiblocks.blocks.logic.IMultiblockState;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(IAMultiblocks.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FermenterIntegrationTests {
    private record Port(BlockPos pos, Direction face, IFluidHandler fluid) {}
    private record Fermenter(IMultiblockBE<?> master, IItemHandler input, List<IEnergyStorage> power, Port output) {}

    /** Builds IE's own synchronized template. The machine is never instantiated from a private logic class. */
    private static Fermenter build(GameTestHelper h) {
        TemplateMultiblock template = (TemplateMultiblock) MultiblockHandler.getMultiblocks().stream()
                .filter(mb -> mb.getUniqueName().getNamespace().equals("immersiveengineering")
                        && (mb.getUniqueName().getPath().equals("fermenter") || mb.getUniqueName().getPath().endsWith("/fermenter")))
                .findFirst().orElseThrow(() -> new IllegalStateException("IE fermenter template is not registered"));
        BlockPos origin = h.absolutePos(new BlockPos(6, 1, 6));
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = origin.offset(info.pos());
            h.getLevel().setBlock(pos, info.state(), Block.UPDATE_ALL);
            if (info.nbt() != null && h.getLevel().getBlockEntity(pos) != null)
                h.getLevel().getBlockEntity(pos).loadWithComponents(info.nbt(), h.getLevel().registryAccess());
        }
        h.assertTrue(template.createStructure(h.getLevel(), origin.offset(template.getTriggerOffset()), Direction.SOUTH,
                h.makeMockPlayer(GameType.SURVIVAL)), "IE's actual hammer template forms the fermenter");
        var entity = h.getLevel().getBlockEntity(origin.offset(template.getMasterFromOriginOffset()));
        h.assertTrue(entity instanceof IMultiblockBE<?>, "IE formed master exposes its public multiblock API");
        IItemHandler input = null;
        List<IEnergyStorage> power = new ArrayList<>();
        Port output = null;
        for (var info : template.getStructure(h.getLevel())) {
            BlockPos pos = origin.offset(info.pos());
            for (Direction face : Direction.values()) {
                IItemHandler item = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
                if (input == null && item != null && ItemHandlerHelper.insertItem(item, new ItemStack(Items.PORKCHOP), true).isEmpty()) input = item;
                IEnergyStorage energy = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, pos, face);
                if (energy != null && energy.canReceive()) power.add(energy);
                IFluidHandler fluid = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, pos, face);
                if (fluid != null && fluid.getTanks() > 0 && output == null && h.getLevel().isEmptyBlock(pos.relative(face))
                        && h.getLevel().isEmptyBlock(pos.relative(face, 2))) output = new Port(pos, face, fluid);
            }
        }
        h.assertTrue(input != null, "real input hatch accepts meat through its sided item capability");
        h.assertTrue(!power.isEmpty(), "real power connector accepts energy through its sided capability");
        h.assertTrue(output != null, "real fluid output exposes a side with room for pipe and insulated tank");
        return new Fermenter((IMultiblockBE<?>) entity, input, power, output);
    }

    private static void power(Fermenter machine) {
        for (IEnergyStorage port : machine.power()) port.receiveEnergy(32000, false);
    }

    private static int meat(IItemHandler handler) {
        int count = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) if (handler.getStackInSlot(slot).is(Items.PORKCHOP))
            count += handler.getStackInSlot(slot).getCount();
        return count;
    }

    private static void assertEthanolRetained(GameTestHelper h) {
        var apple = FermenterRecipe.findRecipe(h.getLevel(), new ItemStack(Items.APPLE));
        h.assertTrue(apple != null && apple.value().fluidOutput.getFluid() != IAFluids.get("ammonia"),
                "IE's existing apple fermentation still produces its original ethanol");
    }

    @GameTest(template = "empty", timeoutTicks = 240)
    public static void realFermenterMeatThroughIEPipeIntoInsulatedTank(GameTestHelper h) {
        Fermenter machine = build(h);
        assertEthanolRetained(h);
        BlockPos pipePos = machine.output().pos().relative(machine.output().face());
        Block pipe = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("immersiveengineering:fluid_pipe"));
        h.getLevel().setBlock(pipePos, pipe.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos tankPos = pipePos.relative(machine.output().face());
        h.getLevel().setBlock(tankPos, IAContent.machineBlock(MachineKind.TANK).defaultBlockState(), Block.UPDATE_ALL);
        MachineBlockEntity tank = (MachineBlockEntity) h.getLevel().getBlockEntity(tankPos);
        h.getLevel().updateNeighborsAt(pipePos, pipe);
        h.getLevel().invalidateCapabilities(pipePos);
        h.assertTrue(ItemHandlerHelper.insertItem(machine.input(), new ItemStack(Items.PORKCHOP), false).isEmpty(),
                "exactly one meat enters the actual IE hatch");
        h.onEachTick(() -> {
            power(machine);
            if (tank.inputTank(0).getFluidAmount() == 300) {
                h.assertTrue(tank.inputTank(0).getFluid().getFluid() == IAFluids.get("ammonia"), "actual fermenter routes ammonia through actual IE pipe");
                h.assertTrue(TemperatureTier.of(tank.inputTank(0).getFluid()) == TemperatureTier.AMBIENT, "meat ammonia arrives at ambient temperature");
                h.assertTrue(meat(machine.input()) == 0, "the one input meat was consumed exactly once");
                h.assertTrue(machine.output().fluid().getFluidInTank(0).isEmpty(), "all 300 mB arrived in tank with no duplicate in fermenter");
                h.succeed();
            }
            if (h.getTick() == 220) h.fail("real fermentation stalled: meat=" + meat(machine.input())
                    + " IE-fluid=" + machine.output().fluid().getFluidInTank(0) + " tank=" + tank.inputTank(0).getFluid()
                    + " output=" + machine.output().pos() + " face=" + machine.output().face() + " pipe=" + pipePos + " tankPos=" + tankPos);
        });
    }

    /** Uses only the public save/load contract to seed the final 100 mB of free tank space. */
    private static int replaceAmount(Tag tree, String fluid, int amount) {
        if (tree instanceof CompoundTag compound) {
            int changed = 0;
            if (compound.getString("id").equals(fluid) && compound.contains("amount", Tag.TAG_INT)) {
                compound.putInt("amount", amount);
                changed++;
            }
            for (String key : List.copyOf(compound.getAllKeys())) changed += replaceAmount(compound.get(key), fluid, amount);
            return changed;
        }
        if (tree instanceof ListTag list) {
            int changed = 0;
            for (Tag child : list) changed += replaceAmount(child, fluid, amount);
            return changed;
        }
        return 0;
    }

    @GameTest(template = "empty", timeoutTicks = 300)
    public static void realFermenterRejectsMeatWhenWholeOutputCannotFit(GameTestHelper h) {
        Fermenter machine = build(h);
        assertEthanolRetained(h);
        h.assertTrue(ItemHandlerHelper.insertItem(machine.input(), new ItemStack(Items.PORKCHOP), false).isEmpty(), "first meat enters the actual input");
        long[] blockedSince = {-1};
        int[] amount = {0};
        h.onEachTick(() -> {
            power(machine);
            IFluidHandler output = machine.output().fluid();
            if (blockedSince[0] < 0 && output.getFluidInTank(0).getAmount() == 300) {
                h.assertTrue(meat(machine.input()) == 0, "first meat completed before seeding blocked output");
                IMultiblockState state = machine.master().getHelper().getState();
                CompoundTag saved = new CompoundTag();
                state.writeSaveNBT(saved, h.getLevel().registryAccess());
                amount[0] = output.getTankCapacity(0) - 100;
                h.assertTrue(replaceAmount(saved, "immersive_aeronautics:ammonia", amount[0]) == 1,
                        "public serialized state contains exactly one ammonia tank fixture: " + saved);
                state.readSaveNBT(saved, h.getLevel().registryAccess());
                h.assertTrue(output.getFluidInTank(0).getAmount() == amount[0], "public state reload fills all but 100 mB of real output tank");
                h.assertTrue(ItemHandlerHelper.insertItem(machine.input(), new ItemStack(Items.PORKCHOP), false).isEmpty(), "second meat enters full-output scenario");
                blockedSince[0] = h.getTick();
            } else if (blockedSince[0] >= 0 && h.getTick() - blockedSince[0] >= 100) {
                h.assertTrue(meat(machine.input()) == 1, "less than one whole 300 mB batch of space must not consume meat");
                h.assertTrue(output.getFluidInTank(0).getAmount() == amount[0], "blocked batch creates no partial fluid or duplicate output");
                h.assertTrue(TemperatureTier.of(output.getFluidInTank(0)) == TemperatureTier.AMBIENT, "blocked output fixture preserves temperature");
                h.succeed();
            }
            if (h.getTick() == 280) h.fail("blocked-output setup stalled: meat=" + meat(machine.input()) + " output=" + output.getFluidInTank(0));
        });
    }
}
