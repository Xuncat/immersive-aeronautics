package com.immersiveaeronautics.generator;

import blusunrize.immersiveengineering.api.TargetingInfo;
import blusunrize.immersiveengineering.api.wires.Connection;
import blusunrize.immersiveengineering.api.wires.ConnectionPoint;
import blusunrize.immersiveengineering.api.wires.IImmersiveConnectable;
import blusunrize.immersiveengineering.api.wires.WireType;
import blusunrize.immersiveengineering.api.wires.impl.ImmersiveConnectableBlockEntity;
import blusunrize.immersiveengineering.api.wires.localhandlers.EnergyTransferHandler;
import blusunrize.immersiveengineering.common.blocks.metal.EnergyConnectorBlockEntity;
import com.immersiveaeronautics.habitat.HabitatAir;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import flaxbeard.immersivepetroleum.common.IPDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.Collection;
import java.util.List;

public final class MagnetGeneratorEntity extends ImmersiveConnectableBlockEntity implements EnergyTransferHandler.EnergyConnector {
    private final ConnectionPoint terminal;
    static final int TANK = 8_000, BUFFER = 131_072, POWER = 512;
    private final FuelTank tank = new FuelTank();
    private final Output output = new Output();
    private int energy, exported;
    private long burn, exportTick = Long.MIN_VALUE;

    public MagnetGeneratorEntity(BlockPos pos, BlockState state) {
        super(IAContent.MAGNET_GENERATOR_ENTITY.get(), pos, state);
        terminal = new ConnectionPoint(pos, 0);
    }

    private Direction rear() { return getBlockState().getValue(MagnetGeneratorBlock.FACING).getOpposite(); }
    public IFluidHandler fuelPort(Direction face) { return face == null || face == Direction.UP ? tank : null; }
    public IEnergyStorage outputPort(Direction face) { return face == null || face == rear() ? output : null; }

    // One flush rear terminal. IE owns the cable, including unload, reconnection and drops.
    @Override public boolean canConnect() { return true; }
    @Override public BlockPos getConnectionMaster(WireType type, TargetingInfo hit) { return worldPosition; }
    @Override public ConnectionPoint getTargetedPoint(TargetingInfo hit, Vec3i offset) { return terminal; }
    @Override public Collection<ConnectionPoint> getConnectionPoints() { return List.of(terminal); }
    @Override public Vec3 getConnectionOffset(ConnectionPoint here, ConnectionPoint other, WireType type) {
        return new Vec3(.5, .5, .5).relative(rear(), .5);
    }
    @Override public boolean canConnectCable(WireType type, ConnectionPoint point, Vec3i offset) {
        if (!terminal.equals(point) || !live()) return false;
        String category = type.getCategory();
        return (WireType.LV_CATEGORY.equals(category) || WireType.MV_CATEGORY.equals(category))
                && getLocalNet(0).getConnections(terminal).isEmpty();
    }
    @Override public void connectCable(WireType type, ConnectionPoint here, IImmersiveConnectable other, ConnectionPoint there) {}
    @Override public void removeCable(Connection cable, ConnectionPoint point) {}

    @Override public Collection<ResourceLocation> getRequestedHandlers() { return List.of(EnergyTransferHandler.ID); }
    @Override public boolean isSource(ConnectionPoint point) { return terminal.equals(point); }
    @Override public boolean isSink(ConnectionPoint point) { return false; }
    @Override public int getAvailableEnergy() { return output.extractEnergy(POWER, true); }
    @Override public void extractEnergy(int amount) { output.extractEnergy(amount, false); }

    private boolean live() {
        return level != null && !isRemoved() && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this;
    }

    private final class FuelTank extends FluidTank {
        FuelTank() { super(TANK); }
        @Override public boolean isFluidValid(FluidStack stack) {
            return !stack.isEmpty() && live() && GeneratorFuels.energy(level, stack.getFluid()) > 0;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            return live() && amount > 0 ? super.drain(amount, action) : FluidStack.EMPTY;
        }
        @Override protected void onContentsChanged() { setChanged(); }
    }

    private final class Output implements IEnergyStorage {
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return BUFFER; }
        @Override public boolean canReceive() { return false; }
        @Override public boolean canExtract() { return true; }
        @Override public int receiveEnergy(int amount, boolean simulate) { return 0; }
        @Override public int extractEnergy(int amount, boolean simulate) {
            if (!live() || amount <= 0) return 0;
            // IE wires, adjacent receivers and FE pulls share one per-tick limit.
            long now = level.getGameTime();
            int sent = now == exportTick ? exported : 0;
            int taken = Math.min(Math.min(energy, amount), POWER - sent);
            if (!simulate && taken > 0) {
                exportTick = now;
                exported = sent + taken;
                energy -= taken;
                setChanged();
            }
            return taken;
        }
    }

    private boolean generate(ServerLevel world) {
        if (energy == BUFFER || world.hasNeighborSignal(worldPosition)
                || !HabitatAir.allowsCombustion(world, worldPosition)) return false;
        int target = Math.min(POWER, BUFFER - energy);
        // Charge only the whole mB needed now. Carry unused fractions across ticks, saves and pickups.
        long missing = target * 1000L - burn;
        if (missing > 0 && !tank.isEmpty()) {
            long rate = GeneratorFuels.energy(world, tank.getFluid().getFluid());
            if (rate > 0) {
                int used = (int)Math.min(tank.getFluidAmount(), Math.ceilDiv(missing, rate));
                burn += rate * tank.drain(used, IFluidHandler.FluidAction.EXECUTE).getAmount();
            }
        }
        int produced = (int)Math.min(target, burn / 1000);
        if (produced <= 0) return false;
        burn -= produced * 1000L;
        energy += produced;
        setChanged();
        return true;
    }

    void tick(ServerLevel world) {
        boolean running = generate(world);
        if (getBlockState().getValue(MagnetGeneratorBlock.RUNNING) != running)
            world.setBlockAndUpdate(worldPosition, getBlockState().setValue(MagnetGeneratorBlock.RUNNING, running));
        int offer = output.extractEnergy(POWER, true);
        if (offer == 0) return;
        var pos = worldPosition.relative(rear());
        // A mounted IE connector must not turn the same terminal into a second wire output.
        if (!world.hasChunkAt(pos) || world.getBlockEntity(pos) instanceof EnergyConnectorBlockEntity) return;
        var receiver = world.getCapability(Capabilities.EnergyStorage.BLOCK, pos, rear().getOpposite());
        if (receiver != null && receiver.canReceive())
            output.extractEnergy(Math.clamp(receiver.receiveEnergy(offer, false), 0, offer), false);
    }

    Component readout(ServerLevel world) {
        String state = !HabitatAir.allowsCombustion(world, worldPosition) ? "air"
                : world.hasNeighborSignal(worldPosition) ? "paused" : energy == BUFFER ? "full"
                : getBlockState().getValue(MagnetGeneratorBlock.RUNNING) ? "running" : "idle";
        var fuel = tank.isEmpty() ? Component.translatable("gui.immersive_aeronautics.generator.empty")
                : tank.getFluid().getHoverName();
        return Component.translatable("gui.immersive_aeronautics.generator",
                Component.translatable("gui.immersive_aeronautics.generator." + state),
                fuel, tank.getFluidAmount(), TANK, energy, BUFFER);
    }

    void pack(ItemStack stack) {
        if (!tank.isEmpty()) stack.set(IPDataComponents.TANK_DATA, new IPDataComponents.TankData(tank.getFluid().copy()));
        if (energy > 0) stack.set(IPDataComponents.POWER_DATA, new IPDataComponents.PowerData(energy));
        if (burn > 0) stack.set(IADataComponents.GENERATOR_BURN, burn);
    }

    void unpack(ItemStack stack) {
        var fuel = stack.get(IPDataComponents.TANK_DATA);
        if (fuel != null) tank.setFluid(fuel.fs().copyWithAmount(Math.min(TANK, fuel.fs().getAmount())));
        var power = stack.get(IPDataComponents.POWER_DATA);
        energy = power == null ? 0 : Math.clamp(power.energy(), 0, BUFFER);
        burn = Math.max(0L, stack.getOrDefault(IADataComponents.GENERATOR_BURN, 0L));
        setChanged();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!tank.isEmpty()) tag.put("fuel", tank.getFluid().save(registries));
        tag.putInt("energy", energy);
        tag.putLong("burn", burn);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank.setFluid(FluidStack.parseOptional(registries, tag.getCompound("fuel")));
        energy = Math.clamp(tag.getInt("energy"), 0, BUFFER);
        burn = Math.max(0L, tag.getLong("burn"));
    }
}
