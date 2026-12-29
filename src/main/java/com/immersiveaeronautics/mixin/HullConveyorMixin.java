package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.metal.ConveyorBeltBlockEntity;
import com.immersiveaeronautics.habitat.HullPassage;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ConveyorBeltBlockEntity.class, remap = false)
abstract class HullConveyorMixin {
    @Inject(method = "getCollisionShape", at = @At("HEAD"), cancellable = true)
    private void ia$seal(CollisionContext context, CallbackInfoReturnable<VoxelShape> result) {
        if (context instanceof EntityCollisionContext entity && entity.getEntity() instanceof ItemEntity) return;
        if (HullPassage.sleeved((ConveyorBeltBlockEntity<?>)(Object)this)) result.setReturnValue(Shapes.block());
    }

    // IE omits the key when a player takes the cover off. Clear the old client cover too.
    @Inject(method = "readCustomNBT", at = @At("HEAD"))
    private void ia$clearSleeve(CompoundTag tag, boolean packet, HolderLookup.Provider lookup, CallbackInfo ci) {
        var belt = (ConveyorBeltBlockEntity<?>)(Object)this;
        if (HullPassage.sleeved(belt) && tag.contains("conveyorBeltSubtypeNBT")
                && !tag.getCompound("conveyorBeltSubtypeNBT").contains("cover"))
            belt.getConveyorInstance().setCover(Blocks.AIR);
    }
}
