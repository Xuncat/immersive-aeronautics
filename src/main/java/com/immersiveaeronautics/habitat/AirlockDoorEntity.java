package com.immersiveaeronautics.habitat;

import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** One clock on the sill drives the entire leaf. No ticking or per-frame block updates. */
public final class AirlockDoorEntity extends BlockEntity {
    public static final int DURATION = 16;
    private int origin;
    private long started;

    public AirlockDoorEntity(BlockPos pos, BlockState state) {
        super(IAContent.AIRLOCK_ENTITY.get(), pos, state);
        origin = state.getValue(DoorBlock.OPEN) ? DURATION : 0;
    }

    private int direction() {
        return getBlockState().getValue(DoorBlock.OPEN) ? 1 : -1;
    }

    public int step() {
        if (level == null) return origin;
        long elapsed = Math.clamp(level.getGameTime() - started, 0L, (long) DURATION);
        return Math.clamp(origin + direction() * elapsed, 0, DURATION);
    }

    public float phase(float partialTick) {
        return Math.clamp(step() + direction() * partialTick, 0f, DURATION);
    }

    /** Two ticks for the locking dogs, then a smooth twelve-pixel traverse. */
    public static float travel(float phase) {
        float t = Math.clamp((phase - 2) / (DURATION - 2), 0f, 1f);
        return 12 * t * t * (3 - 2 * t);
    }

    @Override public void setBlockState(BlockState state) {
        if (level != null && state.getValue(DoorBlock.OPEN) != getBlockState().getValue(DoorBlock.OPEN)) {
            origin = step();
            started = level.getGameTime();
        }
        super.setBlockState(state);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup);
        tag.putInt("Origin", origin);
        tag.putLong("Started", started);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup);
        if (tag.contains("Origin")) {
            origin = Math.clamp(tag.getInt("Origin"), 0, DURATION);
            started = tag.getLong("Started");
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }
}
