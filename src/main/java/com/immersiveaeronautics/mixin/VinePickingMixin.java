package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CaveVines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(CaveVines.class)
interface VinePickingMixin {
    // Both vine blocks pick directly, bypassing block loot. Leave sound, state and game events to vanilla.
    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Block;popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V"))
    private static void ia$pick(Level level, BlockPos pos, ItemStack berry, Operation<Void> original) {
        if (!(level instanceof ServerLevel server)) {
            original.call(level, pos, berry);
            return;
        }
        var drops = new ArrayList<>(List.of(berry));
        FieldCrops.drops(server, pos, server.getBlockState(pos), drops);
        for (var stack : drops) original.call(level, pos, stack);
    }
}
