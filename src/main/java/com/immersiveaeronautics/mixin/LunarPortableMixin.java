package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.habitat.HabitatAir;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import flaxbeard.immersivepetroleum.common.blocks.tileentities.GasGeneratorTileEntity;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = GasGeneratorTileEntity.class, remap = false)
abstract class LunarPortableMixin {
    // IP's own redstone stop path also pauses the already paid-for part of the fuel cycle.
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean ia$stopWithoutAir(boolean stopped) {
        var generator = (GasGeneratorTileEntity)(Object)this;
        return stopped || generator.getLevel() instanceof ServerLevel level
                && !HabitatAir.allowsCombustion(level, generator.getBlockPos());
    }
}
