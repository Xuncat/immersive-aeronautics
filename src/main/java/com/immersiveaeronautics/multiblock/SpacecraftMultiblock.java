package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.neoforged.neoforge.fluids.FluidStack;
import java.util.HashMap;
import java.util.Map;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import static com.immersiveaeronautics.multiblock.IndustrialPort.Type.*;

/** Vehicle hulls. Forming takes over the standalone tanks' contents instead of hiding them. */
public final class SpacecraftMultiblock extends IndustrialMultiblock {
    /** Original and single-lock saves keep their own geometry until dismantled. */
    public enum Layout { ORIGINAL, SINGLE, PAIRED, CARGO }

    private final BlockPos cabinMin, cabinMax;
    private final int oxidizerFromY;
    private final boolean hasCabin;

    public SpacecraftMultiblock(String name, BlockPos master, BlockPos trigger, BlockPos size,
                                Map<BlockPos, IndustrialPort> ports, BlockPos cabinMin, BlockPos cabinMax, int oxidizerFromY) {
        super(name, MachineKind.SPACECRAFT, master, trigger, size, false, ports);
        this.cabinMin = cabinMin;
        this.cabinMax = cabinMax;
        this.oxidizerFromY = oxidizerFromY;
        this.hasCabin = !cabinMax.equals(BlockPos.ZERO);
    }

    static SpacecraftMultiblock spacecraft() {
        return new SpacecraftMultiblock("spacecraft", new BlockPos(3, 13, 5), new BlockPos(3, 17, 7), new BlockPos(6, 32, 10),
                fittings(true, true), new BlockPos(2, 15, 4), new BlockPos(3, 24, 5), 8);
    }

    static SpacecraftMultiblock booster() {
        return new SpacecraftMultiblock("booster", new BlockPos(2, 9, 3), new BlockPos(2, 9, 4), new BlockPos(4, 12, 6),
                fittings(false, true), BlockPos.ZERO, BlockPos.ZERO, Integer.MAX_VALUE);
    }

    private static Map<BlockPos, IndustrialPort> fittings(boolean cabin, boolean paired) {
        Map<BlockPos, IndustrialPort> ports = new HashMap<>();
        if (paired) {
            int center = cabin ? 5 : 3;
            for (int y : new int[]{4, 8}) for (int z = center-1; z <= center; z++) {
                if (cabin) ports.put(new BlockPos(0,y,z), new IndustrialPort(SIDE_MOUNT,"side_mount",Direction.WEST));
                ports.put(new BlockPos(cabin ? 5 : 3,y,z), new IndustrialPort(SIDE_MOUNT,"side_mount",Direction.EAST));
            }
            if (cabin) {
                ports.put(new BlockPos(2,1,2), new IndustrialPort(FLUID,"oxidizer",Direction.NORTH));
                ports.put(new BlockPos(3,1,2), new IndustrialPort(FLUID,"fuel",Direction.NORTH));
            } else ports.put(new BlockPos(0,1,2), new IndustrialPort(FLUID,"fuel",Direction.WEST));
        } else {
            int z = cabin ? 5 : 2;
            ports.put(new BlockPos(0, 1, z), new IndustrialPort(FLUID, "fuel", Direction.WEST));
            ports.put(new BlockPos(0, 4, z), new IndustrialPort(SIDE_MOUNT, "side_mount", Direction.WEST));
            ports.put(new BlockPos(cabin ? 5 : 2, 4, z), new IndustrialPort(SIDE_MOUNT, "side_mount", Direction.EAST));
            if (cabin) ports.put(new BlockPos(0, 1, 4), new IndustrialPort(FLUID, "oxidizer", Direction.WEST));
            ports.put(cabin ? new BlockPos(3,17,7) : new BlockPos(1,6,3), new IndustrialPort(REDSTONE,"redstone",Direction.SOUTH));
        }
        if (cabin) {
            ports.put(new BlockPos(2, 17, 7), new IndustrialPort(PANEL, "panel", Direction.SOUTH));
            ports.put(new BlockPos(3, 16, 3), new IndustrialPort(PANEL, "cockpit", Direction.SOUTH));
            for (BlockPos pos : BlockPos.betweenClosed(1, 15, 6, 4, 16, 7)) {
                boolean frame = pos.getX() == 1 || pos.getX() == 4;
                ports.put(pos.immutable(), new IndustrialPort(HATCH, frame ? "hatch_frame" : "hatch", Direction.SOUTH));
            }
        }
        return ports;
    }

    /** Pre-refit saves retain their original port locations and their exact dismantling snapshots. */
    public Map<BlockPos, IndustrialPort> legacyInputs() {
        return hasCabin ? Map.of(new BlockPos(0,10,4), new IndustrialPort(FLUID,"oxidizer",Direction.WEST),
                new BlockPos(0,5,4), new IndustrialPort(FLUID,"fuel",Direction.WEST))
                : Map.of(new BlockPos(0,3,2), new IndustrialPort(FLUID,"fuel",Direction.WEST));
    }

    public Map<BlockPos, IndustrialPort> fittings(Layout layout) {
        return switch (layout) {
            case ORIGINAL -> legacyInputs();
            case SINGLE -> Map.copyOf(fittings(hasCabin, false));
            case PAIRED, CARGO -> ports();
        };
    }

    public BlockPos pivot(Layout layout) {
        return !hasCabin && layout != Layout.PAIRED ? new BlockPos(1,6,2) : masterFromOrigin;
    }

    public static Layout layout(MachineBlockEntity machine) {
        if (!upgraded(machine)) return Layout.ORIGINAL;
        var formation = machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
        if (formation.getBoolean("CargoHull") || IAMultiblocks.OLD_TEST_ID.equals(formation.getString("Template")))
            return Layout.CARGO;
        return formation.getBoolean("PairedMounts")
                ? Layout.PAIRED : Layout.SINGLE;
    }

    public boolean matchesManifest(MachineBlockEntity machine, int count) {
        return switch (layout(machine)) {
            case ORIGINAL -> count > 0;
            case SINGLE -> count == (hasCabin ? 788 : 44);
            case PAIRED -> count == (hasCabin ? 788 : getStructure(machine.getLevel()).size());
            case CARGO -> hasCabin && count == getStructure(machine.getLevel()).size();
        };
    }

    public static boolean upgraded(MachineBlockEntity machine) {
        return machine != null && machine.getPersistentData().getCompound(IAMultiblocks.FORMATION).getBoolean("FacetedHull");
    }

    static boolean isCargoCrate(BlockState state) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())
                .equals(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("immersiveengineering", "crate"));
    }

    private static boolean isStandaloneTank(BlockState state) {
        return state.is(IAContent.machineBlock(MachineKind.TANK));
    }

    @Override
    protected void form(Level level, BlockPos origin, Rotation rotation, Mirror mirror, Direction side) {
        if (hasCabin) {
            for (BlockPos inside : BlockPos.betweenClosed(cabinMin.below(), cabinMax)) {
                BlockPos pos = withSettingsAndOffset(origin, inside, mirror, rotation);
                if (!level.isEmptyBlock(pos))
                    throw new InvalidAssembly("cabin_blocked",pos);
            }
        }
        Map<BlockPos, FluidStack> tankContents = new HashMap<>();
        for (StructureBlockInfo info : getStructure(level)) {
            if (hasCabin && isCargoCrate(info.state())) {
                var cratePos = withSettingsAndOffset(origin, info.pos(), mirror, rotation);
                if (!(level.getBlockEntity(cratePos) instanceof blusunrize.immersiveengineering.common.blocks.wooden.WoodenCrateBlockEntity crate)
                        || crate.isSealed() || crate.getLootTable() != null || !crate.isEmpty())
                    throw new InvalidAssembly("empty_crate", cratePos);
            }
            if (!isStandaloneTank(info.state())) continue;
            BlockPos pos = withSettingsAndOffset(origin, info.pos(), mirror, rotation);
            if (level.getBlockEntity(pos) instanceof MachineBlockEntity tank && !tank.inputTank(0).isEmpty())
                tankContents.put(info.pos(), tank.inputTank(0).getFluid().copy());
        }
        int[] totals = new int[2];
        FluidStack[] types = new FluidStack[2];
        for (var entry : tankContents.entrySet()) {
            int slot = entry.getKey().getY() >= oxidizerFromY ? 0 : 1;
            var fluid = entry.getValue();
            totals[slot] += fluid.getAmount();
            if (totals[slot] > (hasCabin ? IAConfig.MAIN_CAPACITY : IAConfig.SIDE_CAPACITY)
                    || fluid.getFluid() != com.immersiveaeronautics.registry.IAFluids.get(slot == 0 ? "dinitrogen_tetroxide" : "udmh")
                    || types[slot] != null && !FluidStack.isSameFluidSameComponents(types[slot],fluid))
                throw new InvalidAssembly("tank_invalid",withSettingsAndOffset(origin,entry.getKey(),mirror,rotation));
            types[slot] = fluid;
        }
        super.form(level, origin, rotation, mirror, side);
        BlockPos master = withSettingsAndOffset(origin, masterFromOrigin, mirror, rotation);
        if (!(level.getBlockEntity(master) instanceof MachineBlockEntity machine)) return;
        var formation = machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
        // Once fluid belongs to the master, dismantling must not refill the old standalone tanks.
        if (!tankContents.isEmpty()) {
            for (var part : formation.getList("Parts", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
                var saved = ((net.minecraft.nbt.CompoundTag)part).getCompound("BlockEntity");
                if (saved.contains("inputs")) saved.remove("inputs");
            }
        }
        formation.putBoolean("FacetedHull", true);
        formation.putBoolean("PairedMounts", true);
        if (hasCabin) {
            if(level instanceof net.minecraft.server.level.ServerLevel server) ReturnPads.restore(server,machine);
            formation.putBoolean("CargoHull", true);
            formation.putLong("HatchMin", withSettingsAndOffset(origin, new BlockPos(2,15,6), mirror, rotation).asLong());
            formation.putLong("HatchMax", withSettingsAndOffset(origin, new BlockPos(3,16,7), mirror, rotation).asLong());
            machine.getPersistentData().putLong("SeatPos", withSettingsAndOffset(origin, seatFromOrigin(), mirror, rotation).asLong());
            machine.getPersistentData().putLong("CabinMin", withSettingsAndOffset(origin, cabinMin, mirror, rotation).asLong());
            machine.getPersistentData().putLong("CabinMax", withSettingsAndOffset(origin, cabinMax, mirror, rotation).asLong());
            machine.getPersistentData().putString("SeatFacing", rotation.rotate(mirror.mirror(Direction.NORTH)).getName());
        }
        for (Map.Entry<BlockPos, FluidStack> entry : tankContents.entrySet()) {
            boolean oxidizer = entry.getKey().getY() >= oxidizerFromY;
            machine.inputTank(oxidizer ? 0 : 1).fill(entry.getValue(), EXECUTE);
        }
        machine.setChanged();
        level.sendBlockUpdated(master, machine.getBlockState(), machine.getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
    }

    @Override
    public float getManualScale() { return hasCabin ? 3.15f : 7.5f; }

    public boolean hasCabin() { return hasCabin; }
    public BlockPos seatFromOrigin() { return new BlockPos(2, 15, 4); }

    /** The template id survives reloads and also identifies pre-renderer saves. */
    public static SpacecraftMultiblock formedVehicle(MachineBlockEntity machine) {
        return IAMultiblocks.formedTemplate(machine) instanceof SpacecraftMultiblock vehicle ? vehicle : null;
    }

}
