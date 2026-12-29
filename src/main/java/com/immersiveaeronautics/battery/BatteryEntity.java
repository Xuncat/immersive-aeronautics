package com.immersiveaeronautics.battery;

import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IAFluids;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.Arrays;
import static com.immersiveaeronautics.battery.BatteryBanks.*;

public final class BatteryEntity extends BlockEntity {
    private int clientMask, clientSignal, revision;
    private long portTick = Long.MIN_VALUE;
    private final int[] used = new int[6];
    Bank removedShare;

    public BatteryEntity(BlockPos pos, BlockState state) {
        super(IAContent.BATTERY_ENTITY.get(), pos, state);
    }

    private Bank bank() {
        return !isRemoved() && level instanceof ServerLevel world ? BatteryBanks.get(world).at(worldPosition) : null;
    }

    Bank share() {
        var bank = bank();
        return removedShare != null ? removedShare : bank == null ? null : bank.share(worldPosition);
    }

    public int mode(Direction side) {
        if (side == null) return 0;
        int mask = clientMask;
        if (level instanceof ServerLevel) {
            var bank = bank();
            mask = bank == null ? 0 : bank.mask(worldPosition);
        }
        return mask >> (3 * side.ordinal()) & 7;
    }

    public int signal() {
        if (!(level instanceof ServerLevel)) return clientSignal;
        var bank = bank();
        return bank == null || !bank.formed ? 0 : bank.signal();
    }

    public Component readout() {
        var b = bank();
        if (b == null || !b.formed) return BatteryBlock.message("loose");
        b.begin(level.getGameTime());
        return BatteryBlock.message("status", b.width(), b.height(), b.depth(), b.energy, b.capacity(),
                b.liquid, b.size * ML, b.lastReceived, b.lastSent, b.size * RATE);
    }

    void refresh() {
        ++revision;
        var world = (ServerLevel)level;
        world.invalidateCapabilities(worldPosition);
        var state = getBlockState();
        world.sendBlockUpdated(worldPosition, state, state, 3);
        world.updateNeighborsAt(worldPosition, state.getBlock());
        world.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        scheduleOutput();
    }

    private void scheduleOutput() {
        if (!(level instanceof ServerLevel world)) return;
        var bank = bank();
        if (bank == null || bank.mask(worldPosition) == 0) return;
        for (var d : Direction.values()) if (mode(d) == 2) {
            world.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
            return;
        }
    }

    @Override public void onLoad() {
        super.onLoad();
        scheduleOutput();
    }

    void push() {
        var world = (ServerLevel)level;
        var b = bank();
        if (b == null || !b.formed) return;
        scheduleOutput();
        if (b.energy == 0) return;
        for (var side : Direction.values()) {
            if (mode(side) != 2) continue;
            var next = worldPosition.relative(side);
            if (!world.hasChunkAt(next) || world.getBlockState(next).is(IAContent.BATTERY.get())) continue;
            var receiver = world.getCapability(Capabilities.EnergyStorage.BLOCK, next, side.getOpposite());
            if (receiver == null || !receiver.canReceive()) continue;
            var out = energyPort(side);
            int offer = out.extractEnergy(PORT_RATE, true);
            if (offer == 0) continue;
            // External callbacks cannot recursively spend this same energy.
            int accepted;
            b.transferring = true;
            try {
                accepted = Math.clamp(receiver.receiveEnergy(offer, false), 0, offer);
            } finally {
                b.transferring = false;
            }
            out.extractEnergy(accepted, false);
        }
    }

    private abstract class Port {
        final int version = revision;
        final Direction side;
        final int setting;
        Port(Direction side, int setting) { this.side = side; this.setting = setting; }
        Bank live() {
            if (version != revision || isRemoved() || mode(side) != setting) return null;
            var b = bank();
            return b != null && b.formed && !b.transferring ? b : null;
        }
        void changed(Bank b, int signal) {
            var world = (ServerLevel)level;
            BatteryBanks.get(world).changed(world, b, signal);
        }
    }

    public IEnergyStorage energyPort(Direction side) {
        int mode = mode(side);
        return mode == 1 || mode == 2 ? new Power(side, mode) : null;
    }

    private final class Power extends Port implements IEnergyStorage {
        Power(Direction side, int mode) { super(side, mode); }
        @Override public int getEnergyStored() {
            var b = live();
            return b == null ? 0 : (int)Math.min(b.energy, Integer.MAX_VALUE);
        }
        @Override public int getMaxEnergyStored() {
            var b = live();
            return b == null ? 0 : (int)Math.min(b.capacity(), Integer.MAX_VALUE);
        }
        @Override public boolean canExtract() { return setting == 2 && live() != null; }
        @Override public boolean canReceive() { return setting == 1 && live() != null; }
        @Override public int receiveEnergy(int amount, boolean simulate) { return setting == 1 ? transfer(amount, simulate) : 0; }
        @Override public int extractEnergy(int amount, boolean simulate) { return setting == 2 ? transfer(amount, simulate) : 0; }

        private int transfer(int request, boolean simulate) {
            var b = live();
            if (b == null || request <= 0) return 0;
            long tick = level.getGameTime();
            b.begin(tick);
            if (portTick != tick) {
                portTick = tick;
                Arrays.fill(used, 0);
            }
            boolean input = setting == 1;
            long available = input ? b.capacity() - b.energy : b.energy;
            long budget = RATE * b.size - (input ? b.received : b.sent);
            int amount = (int)Math.min(Math.min(available, budget), Math.min(request, PORT_RATE - used[side.ordinal()]));
            if (amount > 0 && !simulate) {
                int previous = b.signal();
                used[side.ordinal()] += amount;
                if (input) {
                    b.received += amount;
                    b.energy += amount;
                } else {
                    b.sent += amount;
                    b.energy -= amount;
                }
                changed(b, previous);
            }
            return amount;
        }
    }

    public IFluidHandler fluidPort(Direction side) {
        int mode = mode(side);
        return mode == 3 || mode == 4 ? new Electrolyte(side, mode) : null;
    }

    private final class Electrolyte extends Port implements IFluidHandler {
        Electrolyte(Direction side, int mode) { super(side, mode); }
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int tank) {
            var b = live();
            return tank != 0 || b == null || b.liquid == 0 ? FluidStack.EMPTY :
                    new FluidStack(IAFluids.get("battery_electrolyte"), (int)Math.min(Integer.MAX_VALUE, b.liquid));
        }
        @Override public int getTankCapacity(int tank) {
            var b = live();
            return tank == 0 && b != null ? (int)Math.min(Integer.MAX_VALUE, ML * b.size) : 0;
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && stack.getFluid() == IAFluids.get("battery_electrolyte")
                    && TemperatureTier.of(stack) == TemperatureTier.AMBIENT;
        }
        @Override public int fill(FluidStack stack, FluidAction action) {
            var b = live();
            if (setting != 3 || b == null || !isFluidValid(0, stack)) return 0;
            int amount = (int)Math.min(stack.getAmount(), ML * b.size - b.liquid);
            if (amount > 0 && action.execute()) {
                int before = b.signal();
                b.liquid += amount;
                changed(b, before);
            }
            return amount;
        }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            return isFluidValid(0, stack) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int request, FluidAction action) {
            var b = live();
            if (setting != 4 || b == null || request <= 0) return FluidStack.EMPTY;
            long locked = (b.energy + FE_PER_ML - 1) / FE_PER_ML;
            int amount = (int)Math.min(request, b.liquid - locked);
            if (amount <= 0) return FluidStack.EMPTY;
            if (action.execute()) {
                int before = b.signal();
                b.liquid -= amount;
                changed(b, before);
            }
            return new FluidStack(IAFluids.get("battery_electrolyte"), amount);
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        var bank = bank();
        tag.putInt("ports", bank == null ? 0 : bank.mask(worldPosition));
        tag.putInt("signal", signal());
        return tag;
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider lookup) {
        clientMask = tag.getInt("ports");
        clientSignal = tag.getInt("signal");
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void onDataPacket(net.minecraft.network.Connection connection, ClientboundBlockEntityDataPacket packet,
                                       HolderLookup.Provider lookup) {
        handleUpdateTag(packet.getTag(), lookup);
    }
}
