package com.immersiveaeronautics.multiblock;

import com.immersiveconvergence.api.multiblock.process.QueueProcessor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Convergence owns ordering, per-tick work, the final payout and server-stop draining.
 * Only the queue's own worker may clear the detached IA shells. */
final class MiningQueue extends QueueProcessor {
    // Keep the original block entities live if the miner leaves during a long teardown.
    private static final TicketType<BlockPos> TICKET =
            TicketType.create("immersive_aeronautics:disassembly", BlockPos::compareTo, 200);
    private final Set<ChunkPos> chunks = new HashSet<>();
    private final BlockPos origin;
    private final ServerLevel world;
    private final Map<BlockPos, BlockEntity> targets = new HashMap<>();
    private boolean ticking;

    private MiningQueue(ServerLevel world, Set<BlockPos> positions, ServerPlayer miner,
                        boolean drop, BlockPos clicked, List<ItemStack> materials, BlockPos master) {
        super(world, List.copyOf(positions), miner, drop, clicked.immutable(), materials, master);
        this.world = world;
        this.origin = master.immutable();
        chunks.add(new ChunkPos(clicked));
        for (var pos : positions) {
            targets.put(pos, world.getBlockEntity(pos));
            chunks.add(new ChunkPos(pos));
        }
        for (var chunk : chunks) world.getChunkSource().addRegionTicket(TICKET, chunk, 0, origin);
    }

    static void enqueue(ServerLevel world, Set<BlockPos> positions, ServerPlayer miner,
                        boolean drop, BlockPos clicked, List<ItemStack> materials, BlockPos master) {
        pendingQueues.add(new MiningQueue(world, positions, miner, drop, clicked, materials, master));
    }

    @Override public void tick() {
        ticking = true;
        try {
            super.tick();
        } finally {
            ticking = false;
            if (isEmpty())
                for (var chunk : chunks) world.getChunkSource().removeRegionTicket(TICKET, chunk, 0, origin);
        }
    }

    private static MiningQueue at(Level level, BlockPos pos) {
        for (var queue : pendingQueues)
            if (queue instanceof MiningQueue job && job.world == level && job.targets.containsKey(pos)) return job;
        return null;
    }

    private boolean worker(Player player) {
        return ticking && player instanceof FakePlayer && player.isCreative();
    }

    static boolean removing(Level level, BlockPos pos, Player player) {
        var job = at(level, pos);
        return job != null && job.worker(player) && level.getBlockEntity(pos) == job.targets.get(pos);
    }

    static boolean handleBreak(ServerLevel level, BlockEvent.BreakEvent event) {
        var pos = event.getPos();
        var job = at(level, pos);
        if (job == null) return false;
        // Don't let repeated clicks replay the job, or the worker damage a replacement block.
        boolean original = level.getBlockEntity(pos) == job.targets.get(pos);
        boolean worker = job.worker(event.getPlayer());
        if (!original && !worker) return false;
        if (!original || !worker) event.setCanceled(true);
        return true;
    }
}
