package com.immersiveaeronautics.flight;

import com.immersiveaeronautics.machine.MachineBlockEntity;
import com.immersiveaeronautics.multiblock.*;
import com.immersiveaeronautics.machine.MachineKind;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtUtils;
import net.neoforged.neoforge.fluids.FluidStack;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;

/** The moving entity owns the formed proxies and the original construction manifest until docking. */
final class FlightBody {
    final CompoundTag data;
    private FlightBody(CompoundTag data) { this.data = data; }
    static FlightBody read(CompoundTag tag) { return new FlightBody(tag); }
    ListTag blocks() { return data.getList("Blocks",Tag.TAG_COMPOUND); }
    BlockPos master() { return BlockPos.of(data.getLong("Master")); }
    private static BlockPos pos(CompoundTag tag) { return BlockPos.of(tag.getLong("Pos")); }

    static FlightBody capture(ServerLevel level, MachineBlockEntity machine) {
        var data = new CompoundTag();
        var formation = machine.getPersistentData().getCompound("IAFormation");
        var originals = formation.getList("Parts",Tag.TAG_COMPOUND);
        var template = IAMultiblocks.formedTemplate(machine);
        if (template == null) return null;
        if (!(template instanceof SpacecraftMultiblock vehicle) || !vehicle.matchesManifest(machine, originals.size())) return null;
        var states = new ListTag();
        var seen = new HashSet<BlockPos>();
        for (int i=0; i<originals.size(); i++) {
            var p = pos(originals.getCompound(i));
            if (!seen.add(p) || !level.hasChunkAt(p)) return null;
            if (!p.equals(machine.getBlockPos()) && (!(level.getBlockEntity(p) instanceof FormedPartBlockEntity part)
                    || !machine.getBlockPos().equals(part.masterPos()))) return null;
            var state = IAMultiblocks.snapshot(level,p);
            if (p.equals(machine.getBlockPos())) data.putInt("Index",i);
            states.add(state);
        }
        if (!data.contains("Index")) return null;
        data.putLong("Master",machine.getBlockPos().asLong());
        data.put("Blocks",states);
        return new FlightBody(data);
    }

    CompoundTag masterData() { return blocks().getCompound(data.getInt("Index")).getCompound("BlockEntity"); }
    CompoundTag flightData() { return masterData().getCompound("NeoForgeData"); }

    void storeBoosterReserve(ServerLevel level, FluidStack reserve) {
        if (reserve.isEmpty()) return;
        for (var entry : flightData().getCompound("IAFormation").getList("Parts", Tag.TAG_COMPOUND)) {
            var part = (CompoundTag) entry;
            var saved = part.getCompound("BlockEntity");
            var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), part.getCompound("State"));
            if (!state.is(IAContent.machineBlock(MachineKind.TANK))) continue;
            var tank = new MachineBlockEntity(pos(part), state);
            reserve.shrink(tank.inputTank(0).fill(reserve, EXECUTE));
            saved.put("inputs", tank.saveWithFullMetadata(level.registryAccess()).get("inputs"));
            if (reserve.isEmpty()) break;
        }
    }

    void remove(ServerLevel level) {
        for (var entry : blocks()) {
            var p = pos((CompoundTag)entry);
            level.removeBlockEntity(p);
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.invalidateCapabilities(p);
        }
        for (var entry : blocks()) level.updateNeighborsAt(pos((CompoundTag)entry), Blocks.AIR);
    }

    /** Find the lowest dock position that supports the actual footprint, including the fins. */
    BlockPos landing(ServerLevel level,BlockPos base) {
        var delta=base.subtract(master());
        var feet=new java.util.HashMap<BlockPos,Integer>();
        for(var entry:blocks()){
            var p=pos((CompoundTag)entry).offset(delta);
            feet.merge(p.atY(0),p.getY()-base.getY(),Math::min);
        }
        int height=Integer.MIN_VALUE,low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
        for(var entry:feet.entrySet()){
            var p=entry.getKey();
            if(!level.getWorldBorder().isWithinBounds(p))return null;
            int ground=LunarRoutes.ground(level,p.getX(),p.getZ());
            if(ground<=level.getMinBuildHeight())return null;
            var surface=p.atY(ground-1);
            if(!level.getFluidState(surface).isEmpty() || level.getBlockState(surface).is(net.minecraft.tags.BlockTags.LOGS))return null;
            low=Math.min(low,ground);
            high=Math.max(high,ground);
            if(high-low>4)return null;
            height=Math.max(height,ground-entry.getValue());
        }
        var result=base.atY(height);
        return clear(level,result,null)?result:null;
    }

    boolean clear(ServerLevel level, BlockPos destination, Entity except) {
        BlockPos delta = destination.subtract(master());
        for (var entry : blocks()) {
            BlockPos p = pos((CompoundTag)entry).offset(delta);
            if (!level.isInWorldBounds(p) || !level.getWorldBorder().isWithinBounds(p) || !level.isEmptyBlock(p)) return false;
        }
        var stored = flightData();
        if (stored.contains("CabinMin")) {
            var min = BlockPos.of(stored.getLong("CabinMin")).offset(delta).below();
            var max = BlockPos.of(stored.getLong("CabinMax")).offset(delta);
            for (var p : BlockPos.betweenClosed(min,max)) if (!level.isEmptyBlock(p)) return false;
        }
        return level.getEntities(except,new AABB(destination).inflate(5,14,5),
                e -> e.isAlive() && !e.isSpectator() && e instanceof net.minecraft.world.entity.LivingEntity)
                .stream().noneMatch(e -> {
                    for (var entry : blocks())
                        if (e.getBoundingBox().intersects(new AABB(pos((CompoundTag)entry).offset(delta)))) return true;
                    return false;
                });
    }

    boolean sweepClear(ServerLevel level,Vec3 from,Vec3 to) {
        Vec3 anchor=Vec3.atBottomCenterOf(master());
        Vec3 start=from.subtract(anchor), end=to.subtract(anchor);
        double edge=.0001;
        for(var entry:blocks()){
            var p=pos((CompoundTag)entry);
            var min=BlockPos.containing(p.getX()+Math.min(start.x,end.x)+edge,
                    p.getY()+Math.min(start.y,end.y)+edge,p.getZ()+Math.min(start.z,end.z)+edge);
            var max=BlockPos.containing(p.getX()+Math.max(start.x,end.x)+1-edge,
                    p.getY()+Math.max(start.y,end.y)+1-edge,p.getZ()+Math.max(start.z,end.z)+1-edge);
            for(var cell:BlockPos.betweenClosed(min,max))
                if(!level.isInWorldBounds(cell)||!level.getWorldBorder().isWithinBounds(cell)
                        ||!level.hasChunkAt(cell)||!level.isEmptyBlock(cell))return false;
        }
        return true;
    }

    private static void shift(CompoundTag tag, String key, BlockPos delta) {
        if (tag.contains(key,Tag.TAG_LONG)) tag.putLong(key,BlockPos.of(tag.getLong(key)).offset(delta).asLong());
    }

    private static void moveBlock(CompoundTag entry, BlockPos delta) {
        shift(entry,"Pos",delta);
        var tag = entry.getCompound("BlockEntity");
        BlockPos p = pos(entry);
        for (var be : java.util.List.of(tag,tag.getCompound("OriginalBlockEntity"))) {
            if (!be.contains("id")) continue;
            be.putInt("x",p.getX()); be.putInt("y",p.getY()); be.putInt("z",p.getZ());
        }
        shift(tag,"Master",delta);
    }

    MachineBlockEntity place(ServerLevel level, BlockPos destination, boolean separate) {
        var copy = read(data.copy());
        BlockPos delta = destination.subtract(master());
        var stored = copy.flightData();
        var form = stored.getCompound("IAFormation");
        var original = form.getList("Parts",Tag.TAG_COMPOUND);
        for (var entry : original) moveBlock((CompoundTag)entry,delta);
        if (separate) {
            IAMultiblocks.restore(level,original);
            return null;
        }
        for (String key : new String[]{"Origin","RedstonePos","HatchMin","HatchMax"}) shift(form,key,delta);
        for (String key : new String[]{"SeatPos","CabinMin","CabinMax"}) shift(stored,key,delta);
        for (var entry : copy.blocks()) moveBlock((CompoundTag)entry,delta);
        IAMultiblocks.restore(level,copy.blocks());
        return (MachineBlockEntity)level.getBlockEntity(destination);
    }
}
