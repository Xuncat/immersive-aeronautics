package com.immersiveaeronautics.multiblock;

import com.immersiveaeronautics.flight.CabinSeat;
import com.immersiveaeronautics.machine.MachineBlock;
import com.immersiveaeronautics.machine.MachineBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import com.immersiveaeronautics.registry.IASounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Both leaves and both layers of the doorway use one authoritative flag on the vehicle. */
public final class VehicleHatch {
    private static final int TRAVEL_TICKS = 8;
    private static final AABB RIGHT_FRAME = new AABB(1,15,1.2,1.48,17,2.97);
    public static final AABB LEAF = new AABB(0,15,2.36,1,17,2.57);
    public static final double SLIDE = 1.025;
    private static final AABB CELL = new AABB(0,0,0,1,1,1);

    private VehicleHatch() {}

    private static CompoundTag data(MachineBlockEntity machine) {
        return machine.getPersistentData().getCompound(IAMultiblocks.FORMATION);
    }

    private static AABB bounds(CompoundTag tag, String name) {
        return AABB.encapsulatingFullBlocks(BlockPos.of(tag.getLong(name+"Min")), BlockPos.of(tag.getLong(name+"Max")));
    }

    public static boolean open(MachineBlockEntity machine) {
        return machine != null && data(machine).getBoolean("HatchOpen");
    }

    public static float progress(MachineBlockEntity machine, float partialTick) {
        var tag = data(machine);
        if (!tag.contains("HatchChanged")) return open(machine) ? 1 : 0;
        float t = Math.clamp((machine.getLevel().getGameTime() - tag.getLong("HatchChanged") + partialTick)/TRAVEL_TICKS, 0f, 1f);
        t = t*t*(3-2*t);
        return open(machine) ? t : 1-t;
    }

    public static AABB frame(boolean left) {
        return left ? reflect(RIGHT_FRAME) : RIGHT_FRAME;
    }

    private static AABB reflect(AABB box) {
        return new AABB(-box.maxX,box.minY,box.minZ,-box.minX,box.maxY,box.maxZ);
    }

    static VoxelShape shape(FormedPartBlockEntity part) {
        if (part.port()==null || part.port().type()!=IndustrialPort.Type.HATCH) return null;
        var master=part.master();
        if (master==null) return null;
        var facing=master.getBlockState().getValue(MachineBlock.FACING);
        var front=Vec3.atLowerCornerOf(facing.getNormal());
        var rightDirection=IAMultiblocks.mirrored(master)?facing.getClockWise():facing.getCounterClockWise();
        var right=Vec3.atLowerCornerOf(rightDirection.getNormal());
        int pivotY=IAMultiblocks.SPACECRAFT.pivot(SpacecraftMultiblock.layout(master)).getY();
        // Match the renderer's rotation about the controller cell centre.
        var origin=Vec3.atBottomCenterOf(master.getBlockPos()).subtract(front.scale(.5)).subtract(right.scale(.5))
                .subtract(Vec3.atLowerCornerOf(part.getBlockPos())).subtract(0,pivotY,0);
        boolean left=new Vec3(.5,.5,.5).subtract(origin).dot(right)<0;
        var leaf=LEAF.move(progress(master,0)*SLIDE,0,0);
        if (left) leaf=reflect(leaf);
        return Shapes.or(slice(frame(left),origin,right,front),slice(leaf,origin,right,front));
    }

    private static VoxelShape slice(AABB box, Vec3 origin, Vec3 right, Vec3 front) {
        var a=origin.add(right.scale(box.minX)).add(0,box.minY,0).add(front.scale(box.minZ));
        var b=origin.add(right.scale(box.maxX)).add(0,box.maxY,0).add(front.scale(box.maxZ));
        var local=new AABB(a,b);
        return local.intersects(CELL)?Shapes.create(local.intersect(CELL)):Shapes.empty();
    }

    private static boolean blocked(MachineBlockEntity machine, AABB area) {
        return !machine.getLevel().getEntities((Entity)null, area.deflate(.001),
                e -> e.isAlive() && !e.isSpectator()
                        && !(e instanceof CabinSeat seat && !seat.isVehicle() && seat.machine()==machine)).isEmpty();
    }

    static boolean occupied(MachineBlockEntity machine) {
        return data(machine).contains("HatchMin") && (blocked(machine, bounds(data(machine), "Hatch"))
                || blocked(machine, bounds(machine.getPersistentData(), "Cabin")));
    }

    public static boolean toggle(MachineBlockEntity machine, Player player) {
        if (machine == null || machine.getLevel() == null || machine.getLevel().isClientSide) return false;
        var tag = data(machine);
        if (!tag.contains("HatchMin")) return false;
        var level = machine.getLevel();
        boolean closing = open(machine);
        AABB doorway = bounds(tag, "Hatch");
        if (closing && (blocked(machine, doorway) || player.getBoundingBox().intersects(doorway))) {
            player.displayClientMessage(Component.translatable("message.immersive_aeronautics.hatch_blocked"), true);
            return false;
        }
        // Preserve the current slide position even if the player reverses mid-travel.
        float position = tag.contains("HatchChanged")
                ? Math.clamp((level.getGameTime()-tag.getLong("HatchChanged"))/(float)TRAVEL_TICKS,0f,1f) : 1;
        tag.putLong("HatchChanged", level.getGameTime()-Math.round((1-position)*TRAVEL_TICKS));
        tag.putBoolean("HatchOpen", !closing);
        machine.setChanged();
        var state = machine.getBlockState();
        level.sendBlockUpdated(machine.getBlockPos(), state, state, Block.UPDATE_CLIENTS);
        level.playSound(null, BlockPos.of(tag.getLong("HatchMin")),
                IASounds.AIRLOCK.event, SoundSource.BLOCKS, .68f, closing ? .88f : 1f);
        return true;
    }
}
