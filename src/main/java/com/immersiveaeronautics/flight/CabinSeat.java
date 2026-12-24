package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.multiblock.IAMultiblocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The hull renders the chair. This entity provides its hitbox and vanilla riding behavior. */
public final class CabinSeat extends Entity {
    private BlockPos controller;

    public CabinSeat(EntityType<? extends CabinSeat> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        setInvulnerable(true);
    }

    public void attach(MachineBlockEntity machine, BlockPos seat) {
        controller = machine.getBlockPos();
        setPos(Vec3.atBottomCenterOf(seat));
    }

    public MachineBlockEntity machine() {
        if (controller != null && level().hasChunkAt(controller)
                && level().getBlockEntity(controller) instanceof MachineBlockEntity machine
                && IAMultiblocks.formedTemplate(machine) == IAMultiblocks.SPACECRAFT
                && blockPosition().equals(machine.seatPos())) return machine;
        return null;
    }

    @Override public void tick() {
        super.tick();
        if (!level().isClientSide && (controller == null || level().hasChunkAt(controller) && machine() == null)) discard();
    }

    @Override public boolean isPickable() { return !isRemoved(); }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (isVehicle() || player.isPassenger() || player.isSpectator()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        var machine = machine();
        if (machine != null && !machine.hasPassenger() && machine.containsCabin(player.blockPosition())
                && player.startRiding(this)) return InteractionResult.CONSUME;
        return InteractionResult.PASS;
    }

    @Override protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && !isVehicle();
    }

    @Override protected void positionRider(Entity rider, MoveFunction move) {
        move.accept(rider, getX(), getY(), getZ());
        rider.resetFallDistance();
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        var machine = machine();
        return machine == null ? position() : standingPosition(machine, passenger);
    }

    public static Vec3 standingPosition(MachineBlockEntity machine, LivingEntity passenger) {
        var data = machine.getPersistentData();
        BlockPos a = BlockPos.of(data.getLong("CabinMin"));
        BlockPos b = BlockPos.of(data.getLong("CabinMax"));
        BlockPos seat = machine.seatPos();
        for (BlockPos cell : BlockPos.betweenClosed(a.atY(seat.getY()), b.atY(seat.getY()))) {
            if (cell.equals(seat)) continue;
            var at = Vec3.atBottomCenterOf(cell);
            var box = passenger.getDimensions(Pose.STANDING).makeBoundingBox(at);
            if (machine.getLevel().noCollision(passenger, box)) return at;
        }
        return Vec3.atBottomCenterOf(seat);
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        if (controller != null) tag.putLong("Controller",controller.asLong());
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        controller = tag.contains("Controller") ? BlockPos.of(tag.getLong("Controller")) : null;
    }
}
