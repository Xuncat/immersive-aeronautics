package com.immersiveaeronautics.habitat;

import blusunrize.immersiveengineering.common.blocks.metal.*;
import blusunrize.immersiveengineering.common.blocks.metal.conveyors.ConveyorBase;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** IE retains ownership of the connections, covers, saved data and drops. */
public final class HullPassage {
    private HullPassage() {}

    public static void register() {
        FluidPipeBlockEntity.validPipeCovers.add(block -> block == IAContent.CABIN_WALL.get());
        ConveyorBase.validCoveyorCovers.add(block -> block == IAContent.CABIN_WALL.get());
    }

    static boolean dynamic(BlockState state) {
        var block = state.getBlock();
        return block instanceof FluidPipeBlock || block instanceof ConveyorBlock || block instanceof FeedthroughBlock;
    }

    static boolean seals(BlockEntity part) {
        if (part instanceof FluidPipeBlockEntity pipe) return pipe.cover == IAContent.CABIN_WALL.get();
        if (part instanceof ConveyorBeltBlockEntity<?> belt) return sleeved(belt);
        return part instanceof FeedthroughBlockEntity insulator && insulator.offset == 0
                && insulator.stateForMiddle.is(Chamber.AIRTIGHT);
    }

    public static boolean sleeved(ConveyorBeltBlockEntity<?> belt) {
        var conveyor = belt.getConveyorInstance();
        return conveyor != null && conveyor.getCover() == IAContent.CABIN_WALL.get();
    }

    public static void changed(BlockEntity part) {
        if (part != null && part.getLevel() instanceof ServerLevel level && !part.isRemoved())
            HabitatAir.coverChanged(level, part.getBlockPos());
    }
}
