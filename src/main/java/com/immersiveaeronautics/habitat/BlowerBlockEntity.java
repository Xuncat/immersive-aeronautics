package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.IAConfig;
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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import java.util.Locale;

public final class BlowerBlockEntity extends BlockEntity {
    private static final int CAPACITY = 1000;
    private static final int LEGACY_CAPACITY = 4000;
    private static final int PERIOD = 5;
    private static final int RATE = 50;
    private final Power power = new Power();
    private final GasPort port = new GasPort();
    private int buffer;
    private long retryAt;
    private boolean running;
    private float angle, speed;

    public BlowerBlockEntity(BlockPos pos, BlockState state) {
        super(IAContent.BLOWER_ENTITY.get(), pos, state);
    }

    private Direction front() { return getBlockState().getValue(BlowerBlock.FACING); }
    private boolean extracting() { return getBlockState().getValue(BlowerBlock.EXTRACTING); }
    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel world) world.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    private BlowerBlockEntity controller() {
        if (isRemoved() || level == null) return null;
        if (getBlockState().getValue(BlowerBlock.PART) == 0) return this;
        var root = BlowerBlock.origin(worldPosition, getBlockState());
        return level.hasChunkAt(root) && BlowerBlock.matches(level.getBlockState(root), front(), 0)
                && level.getBlockEntity(root) instanceof BlowerBlockEntity fan ? fan : null;
    }

    private BlockPos corner(int part) { return BlowerBlock.corner(worldPosition, front(), part); }

    // One air circuit per fan, even if a partition divides the space in front of it.
    private BlockPos outlet(ServerLevel world) {
        for (int i = 0; i < 4; i++) {
            var pos = corner(i).relative(front());
            if (!world.hasChunkAt(pos) || world.isEmptyBlock(pos)) return pos;
        }
        return worldPosition.relative(front());
    }
    private int cost() { return (int)Math.ceil(32 * PERIOD * IAConfig.ENERGY.get()); }

    public IEnergyStorage energyPort(Direction side) {
        if (side != null) {
            int part = getBlockState().getValue(BlowerBlock.PART);
            var vertical = part < 2 ? Direction.DOWN : Direction.UP;
            var horizontal = (part & 1) == 0 ? front().getClockWise() : front().getCounterClockWise();
            if (side != vertical && side != horizontal) return null;
        }
        var fan = controller();
        return fan == null ? null : fan.power;
    }

    public IFluidHandler gasPort(Direction side) {
        if (side != null && side != front().getOpposite()) return null;
        var fan = controller();
        return fan == null ? null : fan.port;
    }

    public void toggle(Player player) {
        if (!(level instanceof ServerLevel world)) return;
        var fan = controller();
        if (fan == null || !fan.complete(world)) return;
        fan.setRunning(world, false);
        boolean mode = !fan.extracting();
        for (int i = 0; i < 4; i++) {
            var pos = fan.corner(i);
            world.setBlockAndUpdate(pos, world.getBlockState(pos).setValue(BlowerBlock.EXTRACTING, mode));
            world.invalidateCapabilities(pos);
        }
        fan.retryAt = 0;
        player.displayClientMessage(fan.readout(), true);
    }

    private boolean complete(ServerLevel world) {
        for (int i = 1; i < 4; i++) {
            var pos = corner(i);
            if (!world.hasChunkAt(pos) || !BlowerBlock.matches(world.getBlockState(pos), front(), i)) return false;
        }
        return true;
    }

    private IFluidHandler rearPort(ServerLevel world, int part) {
        var back = corner(part).relative(front().getOpposite());
        if (world.getChunkSource().getChunkNow(back.getX() >> 4, back.getZ() >> 4) == null) return null;
        return world.getCapability(Capabilities.FluidHandler.BLOCK, back, front());
    }

    private boolean drawOxygen(ServerLevel world, int amount, boolean execute) {
        // IE pipes can return a different fluid on a typed drain. Check the simulated stack first.
        var oxygen = new FluidStack(IAFluids.get("oxygen"), amount);
        for (int i = 0; i < 4; i++) {
            var source = rearPort(world, i);
            if (source != null && !FluidUtil.tryFluidTransfer(port, source, oxygen, execute).isEmpty()) return true;
        }
        return false;
    }

    void tick() {
        if (!(level instanceof ServerLevel world) || (world.getGameTime() + worldPosition.asLong()) % PERIOD != 0) return;
        setRunning(world, complete(world) && transfer(world));
    }

    private boolean transfer(ServerLevel world) {
        boolean recovery = extracting();
        if (recovery && buffer > 0) {
            for (int i = 0; i < 4; i++) {
                var target = rearPort(world, i);
                if (target != null && !FluidUtil.tryFluidTransfer(target, port, RATE, true).isEmpty()) break;
            }
            if (buffer >= CAPACITY) return false;
        }
        if (power.getEnergyStored() < cost() || world.getGameTime() < retryAt) return false;
        var air = HabitatAir.get(world);
        var outlet = outlet(world);
        var room = air.inspect(world, outlet);
        if (room.state != Chamber.State.SEALED) {
            retryAt = world.getGameTime() + 20;
            return false;
        }
        int request;
        if (recovery) {
            request = -Math.min(RATE, CAPACITY - buffer);
        } else {
            int demand = Math.min(RATE, room.capacity() - room.amount);
            if (demand > buffer) drawOxygen(world, demand - buffer, true);
            request = Math.min(demand, buffer);
        }
        int moved = air.transfer(room, outlet, request);
        if (moved != 0) {
            buffer -= moved;
            power.spend(cost());
            setChanged();
        }
        return moved != 0;
    }

    private void setRunning(ServerLevel world, boolean active) {
        if (running == active) return;
        running = active;
        world.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 2);
    }

    // Only transitions cross the network. Spin up, coast and reverse locally around the same shaft.
    void animate() {
        float target = running ? (extracting() ? 9 : -9) : 0;
        speed += Math.clamp(target - speed, -1.5f, 1.5f);
        angle = (angle + speed) % 360;
    }

    public float angle(float partialTick) { return angle + speed * partialTick; }
    public boolean running() { return running; }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag = new CompoundTag();
        tag.putBoolean("running", running);
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    private static Component message(String key, Object... args) {
        return Component.translatable("gui.immersive_aeronautics.blower_" + key, args);
    }

    public Component readout() {
        if (!(level instanceof ServerLevel world)) return Component.empty();
        var fan = controller();
        if (fan == null || !fan.complete(world)) return message("unloaded");
        if (fan != this) return fan.readout();
        var room = HabitatAir.get(world).inspect(world, outlet(world));
        String status;
        if (room.state != Chamber.State.SEALED) status = room.state.name().toLowerCase(Locale.ROOT);
        else if (extracting() && room.amount == 0) status = "empty";
        else if (!extracting() && room.amount == room.capacity()) status = "full";
        else if (extracting() && buffer >= CAPACITY) status = "backed_up";
        else if (power.getEnergyStored() < cost()) status = "no_power";
        else if (!extracting() && buffer == 0 && !drawOxygen(world, 1, false)) status = "no_oxygen";
        else status = "sealed";
        int capacity = room.state == Chamber.State.SEALED ? room.capacity() : 0;
        return message("status", message(extracting() ? "extract" : "supply"), message(status),
                capacity == 0 ? 0 : 100 * room.amount / capacity, capacity / Chamber.PER_CELL, buffer, power.getEnergyStored());
    }

    private final class Power extends EnergyStorage {
        Power() { super(16000, 2048, 0); }

        @Override public int receiveEnergy(int amount, boolean simulate) {
            if (isRemoved()) return 0;
            int accepted = super.receiveEnergy(Math.max(0, amount), simulate);
            if (accepted > 0 && !simulate) setChanged();
            return accepted;
        }
        void spend(int amount) { energy -= amount; }
        void restore(int amount) { energy = Math.clamp(amount, 0, capacity); }
    }

    // A cached capability must still respect a later hammer toggle.
    private final class GasPort implements IFluidHandler {
        @Override public int getTanks() { return 1; }
        @Override public int getTankCapacity(int tank) { return CAPACITY; }
        @Override public FluidStack getFluidInTank(int tank) {
            return buffer == 0 ? FluidStack.EMPTY : new FluidStack(IAFluids.get("oxygen"), buffer);
        }
        @Override public boolean isFluidValid(int tank, FluidStack stack) {
            return stack.getFluid() == IAFluids.get("oxygen") && TemperatureTier.of(stack) == TemperatureTier.AMBIENT;
        }
        @Override public int fill(FluidStack stack, FluidAction action) {
            if (isRemoved() || extracting() || buffer >= CAPACITY || stack.isEmpty() || !isFluidValid(0, stack)) return 0;
            int accepted = Math.min(stack.getAmount(), CAPACITY - buffer);
            if (action.execute() && accepted > 0) {
                buffer += accepted;
                setChanged();
            }
            return accepted;
        }
        @Override public FluidStack drain(FluidStack stack, FluidAction action) {
            return isFluidValid(0, stack) ? drain(stack.getAmount(), action) : FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount, FluidAction action) {
            if (isRemoved() || !extracting() || amount <= 0 || buffer == 0) return FluidStack.EMPTY;
            int extracted = Math.min(amount, buffer);
            if (action.execute()) {
                buffer -= extracted;
                setChanged();
            }
            return new FluidStack(IAFluids.get("oxygen"), extracted);
        }
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (getBlockState().getValue(BlowerBlock.PART) != 0) return;
        tag.putInt("energy", power.getEnergyStored());
        tag.putInt("oxygen", buffer);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        running = tag.getBoolean("running");
        power.restore(tag.getInt("energy"));
        // Keep existing saves drainable. New input and room recovery stop at one bucket.
        buffer = Math.clamp(tag.getInt("oxygen"), 0, LEGACY_CAPACITY);
    }
}
