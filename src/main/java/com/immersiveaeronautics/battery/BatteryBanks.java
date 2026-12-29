package com.immersiveaeronautics.battery;

import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;

/** A single dimension ledger owns the charge, even when the block that gets mined is
 * in another chunk. Only topology changes visit every cell. No permanent chunk tickets. */
final class BatteryBanks extends SavedData {
    private static final Direction[] SIDES = Direction.values();
    static final int ML = 2000, FE_PER_ML = 1000, RATE = 256, PORT_RATE = 4096;
    private static final Factory<BatteryBanks> FACTORY = new Factory<>(BatteryBanks::new, BatteryBanks::load);
    private final Map<BlockPos, Bank> cells = new HashMap<>();
    private final Set<Bank> banks = new HashSet<>();

    static BatteryBanks get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "immersive_aeronautics_batteries");
    }

    static final class Bank {
        final BlockPos min, max;
        final long size;
        final boolean formed;
        final Map<BlockPos, Integer> ports = new HashMap<>();
        long liquid, energy;
        long tick = Long.MIN_VALUE, received, sent, lastReceived, lastSent;
        boolean transferring;

        Bank(BlockPos min, BlockPos max, boolean formed) {
            this.min = min.immutable();
            this.max = max.immutable();
            this.formed = formed;
            size = (long)width() * height() * depth();
        }

        boolean contains(BlockPos p) {
            return p.getX() >= min.getX() && p.getX() <= max.getX()
                    && p.getY() >= min.getY() && p.getY() <= max.getY()
                    && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
        }
        int width() { return max.getX() - min.getX() + 1; }
        int height() { return max.getY() - min.getY() + 1; }
        int depth() { return max.getZ() - min.getZ() + 1; }
        long capacity() { return liquid * FE_PER_ML; }
        int signal() { return energy == 0 ? 0 : (int)Math.ceil(15.0 * energy / capacity()); }
        int mask(BlockPos pos) { return ports.getOrDefault(pos, 0); }
        boolean exterior(BlockPos pos, Direction side) {
            return pos.get(side.getAxis()) == (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ?
                    max : min).get(side.getAxis());
        }

        void begin(long now) {
            if (tick != now) {
                lastReceived = tick == now - 1 ? received : 0;
                lastSent = tick == now - 1 ? sent : 0;
                tick = now;
                received = sent = 0;
            }
        }

        // Integer remainders travel with individual mB. Shares sum exactly even at full charge.
        Bank share(BlockPos pos) {
            if (size == 1 || liquid == 0) return this;
            long i = pos.getX() - min.getX() + (long)width() * (pos.getY() - min.getY()
                    + (long)height() * (pos.getZ() - min.getZ()));
            long q = liquid / size, r = liquid % size;
            long start = i * q + Math.min(i, r);
            Bank unit = new Bank(pos, pos, false);
            unit.liquid = q + (i < r ? 1 : 0);
            double fractional = (double)(energy % liquid) / liquid;
            unit.energy = unit.liquid * (energy / liquid)
                    + Math.round((start + unit.liquid) * fractional) - Math.round(start * fractional);
            return unit;
        }
    }

    Bank at(BlockPos pos) { return cells.get(pos); }

    private void index(Bank bank) {
        banks.add(bank);
        for (var pos : BlockPos.betweenClosed(bank.min, bank.max)) cells.put(pos.immutable(), bank);
    }

    void restore(BlockPos pos, int liquid, int energy) {
        if (liquid <= 0 || cells.containsKey(pos)) return;
        var unit = new Bank(pos, pos, false);
        unit.liquid = Math.min(ML, liquid);
        unit.energy = Math.clamp((long)energy, 0, unit.capacity());
        index(unit);
        setDirty();
    }

    // Find the six extremes through the clicked cell. A solid box must fill the
    // volume and have no protrusions on any face. Never load chunks to test a build.
    String hammer(ServerLevel level, BlockPos pos, Direction side) {
        BlockPos min = pos, max = pos;
        for (var dir : SIDES) {
            BlockPos end = pos;
            while (true) {
                var next = end.relative(dir);
                if (!level.hasChunkAt(next)) return "unloaded";
                if (!level.getBlockState(next).is(IAContent.BATTERY.get())) break;
                end = next;
            }
            min = new BlockPos(Math.min(end.getX(),min.getX()), Math.min(end.getY(),min.getY()), Math.min(end.getZ(),min.getZ()));
            max = new BlockPos(Math.max(end.getX(),max.getX()), Math.max(end.getY(),max.getY()), Math.max(end.getZ(),max.getZ()));
        }
        var box = new Bank(min, max, true);
        if (!box.exterior(pos, side)) return "internal";
        Set<Bank> old = new HashSet<>();
        for (var p : BlockPos.betweenClosed(min, max)) {
            if (!level.hasChunkAt(p)) return "unloaded";
            if (!level.getBlockState(p).is(IAContent.BATTERY.get())) return "shape";
            for (var dir : SIDES) if (box.exterior(p, dir)) {
                var outside = p.relative(dir);
                if (!level.hasChunkAt(outside)) return "unloaded";
                if (level.getBlockState(outside).is(IAContent.BATTERY.get())) return "shape";
            }
            var part = at(p);
            if (part != null) old.add(part);
        }
        var current = at(pos);
        if (current != null && current.formed && min.equals(current.min) && max.equals(current.max)) {
            int mask = current.mask(pos);
            int shift = side.ordinal()*3;
            int mode = ((mask >> shift & 7) + 1) % 5;
            mask = (mask & ~(7 << shift)) | (mode << shift);
            if (mask == 0) current.ports.remove(pos);
            else current.ports.put(pos.immutable(), mask);
            setDirty();
            refresh(level, pos);
            return "port" + mode;
        }
        // A merge may swallow an old interface. Keep only faces still on the outside.
        for (var bank : old) {
            if (!box.contains(bank.min) || !box.contains(bank.max)) return "shape";
            box.energy += bank.energy;
            box.liquid += bank.liquid;
            bank.begin(level.getGameTime());
            box.begin(level.getGameTime());
            box.received += bank.received;
            box.sent += bank.sent;
            bank.ports.forEach((p, mask) -> {
                int keep = 0;
                for (var dir : SIDES) if (box.exterior(p, dir)) keep |= mask & (7 << dir.ordinal()*3);
                if (keep != 0) box.ports.put(p, keep);
            });
        }
        banks.removeAll(old);
        index(box);
        setDirty();
        for (var p : BlockPos.betweenClosed(min, max)) refresh(level, p.immutable());
        return "formed";
    }

    void remove(ServerLevel level, BlockPos pos) {
        var bank = at(pos);
        if (bank == null) return;
        banks.remove(bank);
        for (var p : BlockPos.betweenClosed(bank.min, bank.max)) {
            cells.remove(p);
            if (!p.equals(pos) && bank.liquid > 0) {
                var unit = bank.share(p);
                if (unit.liquid > 0) index(unit);
            }
        }
        setDirty();
        for (var p : BlockPos.betweenClosed(bank.min, bank.max))
            if (!p.equals(pos) && level.hasChunkAt(p)) refresh(level, p.immutable());
    }

    private static void refresh(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof BatteryEntity unit) unit.refresh();
    }

    void changed(ServerLevel level, Bank bank, int before) {
        setDirty();
        if (bank.signal() == before) return;
        for (var pos : bank.ports.keySet()) if (level.hasChunkAt(pos)) {
            var state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 2);
        }
        // Comparators can only read the horizontal perimeter.
        for (var face : Direction.Plane.HORIZONTAL) {
            if ((face == Direction.EAST && bank.width() == 1) || (face == Direction.SOUTH && bank.depth() == 1)) continue;
            var axis = face.getAxis();
            int edge = (face.getAxisDirection() == Direction.AxisDirection.POSITIVE ? bank.max : bank.min).get(axis);
            for (var p : BlockPos.betweenClosed(bank.min.relative(axis, edge - bank.min.get(axis)),
                                                bank.max.relative(axis, edge - bank.max.get(axis)))) {
                if (axis == Direction.Axis.Z && (p.getX() == bank.min.getX() || p.getX() == bank.max.getX())) continue;
                if (level.hasChunkAt(p)) level.updateNeighbourForOutputSignal(p.immutable(), IAContent.BATTERY.get());
            }
        }
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        ListTag list = new ListTag();
        for (var b : banks) {
            CompoundTag record = new CompoundTag();
            record.putLong("min", b.min.asLong());
            record.putLong("max", b.max.asLong());
            record.putBoolean("formed", b.formed);
            record.putLong("energy", b.energy);
            record.putLong("liquid", b.liquid);
            ListTag ports = new ListTag();
            b.ports.forEach((pos, mask) -> {
                CompoundTag port = new CompoundTag();
                port.putLong("pos", pos.asLong());
                port.putInt("mask", mask);
                ports.add(port);
            });
            record.put("ports", ports);
            list.add(record);
        }
        tag.put("banks", list);
        return tag;
    }

    static BatteryBanks load(CompoundTag tag, HolderLookup.Provider lookup) {
        var data = new BatteryBanks();
        for (var entry : tag.getList("banks", Tag.TAG_COMPOUND)) {
            var record = (CompoundTag)entry;
            var bank = new Bank(BlockPos.of(record.getLong("min")), BlockPos.of(record.getLong("max")), record.getBoolean("formed"));
            bank.liquid = Math.clamp(record.getLong("liquid"), 0L, bank.size * ML);
            bank.energy = Math.clamp(record.getLong("energy"), 0L, bank.capacity());
            for (var e : record.getList("ports", Tag.TAG_COMPOUND)) {
                var port = (CompoundTag)e;
                bank.ports.put(BlockPos.of(port.getLong("pos")), port.getInt("mask"));
            }
            data.index(bank);
        }
        return data;
    }
}
