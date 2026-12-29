package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.ImmersiveAeronautics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

/** A bounded six-neighbour search. Permeable blocks can leak but never store breathable gas. */
final class Chamber {
    static final TagKey<Block> AIRTIGHT = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(ImmersiveAeronautics.MOD_ID, "airtight"));
    static final int MAX_VOLUME = 4096;
    static final int PER_CELL = 10;
    static final Direction[] SIDES = Direction.values();

    enum State { SEALED, BLOCKED, OPEN, UNLOADED, LIMIT }

    final Set<BlockPos> interior = new HashSet<>();
    final Set<ChunkPos> chunks = new HashSet<>();
    final List<BlockPos> cells = new ArrayList<>();
    private final Map<BlockPos,List<BlockPos>> orders = new HashMap<>();
    State state;
    int amount;
    int nextBreath;

    static Chamber scan(ServerLevel level, BlockPos outlet) {
        var room = new Chamber();
        room.state = room.search(level, outlet);
        if (room.state == State.SEALED) room.orders.put(outlet, room.cells);
        return room;
    }

    private State search(ServerLevel level, BlockPos outlet) {
        var visited = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        visited.add(outlet);
        queue.add(outlet);
        boolean missing = false;
        while (!queue.isEmpty()) {
            var pos = queue.remove();
            if (level.isOutsideBuildHeight(pos)) return State.OPEN;
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) {
                missing = true;
                continue;
            }
            chunks.add(chunk.getPos());
            var block = chunk.getBlockState(pos);
            if (pos.equals(outlet) && !block.isAir()) return State.BLOCKED;
            if (block.is(AIRTIGHT) || (HullPassage.dynamic(block)
                    && HullPassage.seals(chunk.getBlockEntity(pos)))) continue;
            // WORLD_SURFACE includes transparent windows. Skylight alone would reject glass roofs.
            if (pos.getY() > chunk.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()))
                return State.OPEN;
            interior.add(pos);
            if (interior.size() > MAX_VOLUME) return missing ? State.UNLOADED : State.LIMIT;
            if (block.isAir()) cells.add(pos);
            for (var side : SIDES) {
                var next = pos.relative(side);
                if (visited.add(next)) queue.add(next);
            }
        }
        return missing ? State.UNLOADED : State.SEALED;
    }

    boolean loaded(ServerLevel level) {
        for (var chunk : chunks)
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null) return false;
        return true;
    }

    // Each additional fan has its own wavefront, but all use the same cell inventory.
    List<BlockPos> from(BlockPos outlet) {
        return orders.computeIfAbsent(outlet, start -> {
            var queue = new ArrayDeque<BlockPos>();
            var visited = new HashSet<BlockPos>();
            var air = new HashSet<>(cells);
            var order = new ArrayList<BlockPos>(cells.size());
            visited.add(start);
            queue.add(start);
            while (!queue.isEmpty()) {
                var pos = queue.remove();
                if (air.contains(pos)) order.add(pos);
                for (var side : SIDES) {
                    var next = pos.relative(side);
                    if (interior.contains(next) && visited.add(next)) queue.add(next);
                }
            }
            return order;
        });
    }

    int capacity() { return cells.size() * PER_CELL; }
}
