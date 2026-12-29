package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.IAConfig;
import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.*;

/** One oxygen inventory per dimension. A chamber is only an index, never a second copy of its gas. */
public final class HabitatAir extends SavedData {
    private static final Factory<HabitatAir> FACTORY = new Factory<>(HabitatAir::new, HabitatAir::load);
    private static final String KEY = ImmersiveAeronautics.MOD_ID + "_habitat_air";
    private final Map<BlockPos, Integer> oxygen = new HashMap<>();
    private final Map<BlockPos, Chamber> sealed = new HashMap<>();
    private final Map<ChunkPos, Set<Chamber>> byChunk = new HashMap<>();
    private final Map<ChunkPos, Set<BlockPos>> pending = new HashMap<>();

    public static HabitatAir get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, KEY);
    }

    public int oxygenAt(BlockPos pos) { return oxygen.getOrDefault(pos, 0); }

    private static HabitatAir existing(ServerLevel level) {
        return level.getDataStorage().get(FACTORY, KEY);
    }

    /**
     * The index includes permeable machine parts even though only air cells store oxygen.
     * A breach drops the index immediately, before the remaining gas has finished venting.
     * Reuse the blower/leak checks so outdoor engines never flood-fill the Moon every tick.
     */
    public static boolean hasSealedOxygen(ServerLevel level, BlockPos part) {
        var air = existing(level);
        if (air == null) return false;
        var room = air.sealed.get(part);
        return room != null && room.amount > 0 && room.loaded(level);
    }

    public static boolean allowsCombustion(ServerLevel level, BlockPos pos) {
        return level.dimension() != com.immersiveaeronautics.flight.LunarRoutes.MOON || hasSealedOxygen(level, pos);
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(HabitatAir::tick);
        NeoForge.EVENT_BUS.addListener(HabitatAir::unload);
        NeoForge.EVENT_BUS.addListener(HabitatAir::reload);
    }

    private static void reload(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) return;
        for (var level : event.getPlayerList().getServer().getAllLevels()) {
            var air = existing(level);
            if (air == null) continue;
            // A pack may have changed the airtight tag without setting a single block.
            air.sealed.clear();
            air.byChunk.clear();
            air.oxygen.keySet().forEach(air::schedule);
        }
    }

    private static void unload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var air = existing(level);
        if (air == null || air.sealed.isEmpty()) return;
        var rooms = air.byChunk.get(event.getChunk().getPos());
        if (rooms != null) List.copyOf(rooms).forEach(air::forget);
    }

    // Invalidate on actual server changes including commands, pistons and explosions.
    public static void changed(ServerLevel level, BlockPos pos, BlockState old, BlockState now) {
        if (old.isAir() == now.isAir() && old.is(Chamber.AIRTIGHT) == now.is(Chamber.AIRTIGHT)
                && !HullPassage.dynamic(old) && !HullPassage.dynamic(now)) return;
        var air = existing(level);
        if (air == null) return;
        if (!now.isAir() && air.oxygen.remove(pos) != null) {
            air.unschedule(pos);
            air.setDirty();
        }
        air.invalidateBoundary(pos);
    }

    static void coverChanged(ServerLevel level, BlockPos pos) {
        var air = existing(level);
        if (air != null) air.invalidateBoundary(pos);
    }

    private void invalidateBoundary(BlockPos pos) {
        if (sealed.isEmpty()) return;
        forget(sealed.get(pos));
        for (var side : Chamber.SIDES) forget(sealed.get(pos.relative(side)));
    }

    private void forget(Chamber room) {
        if (room == null) return;
        for (var chunk : room.chunks) {
            var rooms = byChunk.get(chunk);
            rooms.remove(room);
            if (rooms.isEmpty()) byChunk.remove(chunk);
        }
        for (var pos : room.interior) {
            sealed.remove(pos);
            if (oxygen.containsKey(pos)) schedule(pos);
        }
    }

    private void schedule(BlockPos pos) {
        pending.computeIfAbsent(new ChunkPos(pos), key -> new HashSet<>()).add(pos);
    }

    private void unschedule(BlockPos pos) {
        var chunk = new ChunkPos(pos);
        var cells = pending.get(chunk);
        if (cells != null && cells.remove(pos) && cells.isEmpty()) pending.remove(chunk);
    }

    Chamber inspect(ServerLevel level, BlockPos outlet) {
        var cached = sealed.get(outlet);
        if (cached != null) {
            if (!cached.loaded(level)) forget(cached);
            else if (level.getBlockState(outlet).isAir()) return cached;
        }
        var room = Chamber.scan(level, outlet);
        if (room.state == Chamber.State.SEALED) {
            for (var chunk : room.chunks) byChunk.computeIfAbsent(chunk, key -> new HashSet<>()).add(room);
            for (var pos : room.interior) sealed.put(pos, room);
            for (var pos : room.cells) {
                room.amount += oxygen.getOrDefault(pos, 0);
                unschedule(pos);
            }
        }
        return room;
    }

    /** Positive amount adds oxygen, negative amount recovers it. Return the signed quantity moved. */
    int transfer(Chamber room, BlockPos outlet, int request) {
        if (room.state != Chamber.State.SEALED || sealed.get(outlet) != room) return 0;
        int left = Math.clamp(request, -room.amount, room.capacity() - room.amount);
        if (left == 0) return 0;
        int moved = 0;
        for (var pos : room.from(outlet)) {
            int stored = oxygen.getOrDefault(pos, 0);
            int delta = Math.clamp(left, -stored, Chamber.PER_CELL - stored);
            if (delta == 0) continue;
            put(pos, stored + delta);
            moved += delta;
            left -= delta;
            if (left == 0) break;
        }
        room.amount += moved;
        return moved;
    }

    private void put(BlockPos pos, int amount) {
        if (amount == 0) {
            oxygen.remove(pos);
            unschedule(pos);
        } else oxygen.put(pos, amount);
        setDirty();
    }

    public static boolean breathe(ServerLevel level, Player player) {
        var air = existing(level);
        var head = BlockPos.containing(player.getEyePosition());
        if (air == null || !air.oxygen.containsKey(head) || !level.getBlockState(head).isAir()) return false;
        var data = player.getPersistentData();
        int ticks = data.getInt("IA_RoomBreathTicks") + 1;
        if (ticks >= IAConfig.BREATH_INTERVAL.get()) {
            var room = air.sealed.get(head);
            if (room == null) air.put(head, air.oxygen.get(head) - 1);
            else {
                // Draw evenly from occupied cells so standing still does not exhaust a single voxel.
                for (int i = 0; i < room.cells.size(); i++) {
                    var pos = room.cells.get(room.nextBreath);
                    room.nextBreath = (room.nextBreath + 1) % room.cells.size();
                    var amount = air.oxygen.get(pos);
                    if (amount != null) {
                        air.put(pos, amount - 1);
                        room.amount--;
                        break;
                    }
                }
            }
            ticks = 0;
        }
        data.putInt("IA_RoomBreathTicks", ticks);
        return true;
    }

    private static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 10 != 0) return;
        var air = existing(level);
        if (air != null && !air.pending.isEmpty()) air.checkLeaks(level);
    }

    // Gas survives removal of a fan. Recheck connected pockets after a change, even if no fan remains.
    void checkLeaks(ServerLevel level) {
        // Never fetch or individually walk cells of unloaded bases.
        var todo = new HashSet<BlockPos>();
        pending.forEach((chunk, cells) -> {
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null) todo.addAll(cells);
        });
        var queue = new ArrayDeque<BlockPos>();
        for (var start : List.copyOf(todo)) {
            if (!todo.remove(start) || sealed.containsKey(start)) continue;
            var room = inspect(level, start);
            if (room.state == Chamber.State.SEALED) continue;
            if (room.state == Chamber.State.BLOCKED) {
                put(start, 0);
                continue;
            }
            queue.add(start);
            while (!queue.isEmpty()) {
                var pos = queue.remove();
                if (room.state != Chamber.State.UNLOADED) put(pos, oxygen.get(pos) - 1);
                for (var side : Chamber.SIDES) {
                    var next = pos.relative(side);
                    if (todo.remove(next) && !sealed.containsKey(next)) queue.add(next);
                }
            }
        }
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] positions = new long[oxygen.size()];
        byte[] amounts = new byte[positions.length];
        int i = 0;
        for (var entry : oxygen.entrySet()) {
            positions[i] = entry.getKey().asLong();
            amounts[i++] = entry.getValue().byteValue();
        }
        tag.putLongArray("positions", positions);
        tag.putByteArray("oxygen", amounts);
        return tag;
    }

    public static HabitatAir load(CompoundTag tag, HolderLookup.Provider registries) {
        var air = new HabitatAir();
        long[] positions = tag.getLongArray("positions");
        byte[] amounts = tag.getByteArray("oxygen");
        for (int i = 0; i < Math.min(positions.length, amounts.length); i++)
            if (amounts[i] > 0 && amounts[i] <= Chamber.PER_CELL)
                air.oxygen.put(BlockPos.of(positions[i]), (int)amounts[i]);
        air.oxygen.keySet().forEach(air::schedule);
        return air;
    }
}
