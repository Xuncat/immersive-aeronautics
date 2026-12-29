package com.immersiveaeronautics.mixin;

import com.immersiveaeronautics.genetics.FieldCrops;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Set;

@Mixin(TreeFeature.class)
abstract class OakCanopyMixin {
    // TreeFeature keeps separate sets for roots, trunks, foliage and decorators, in that order.
    @Inject(method = "place", at = @At("RETURN"))
    private void ia$leaves(FeaturePlaceContext<TreeConfiguration> context, CallbackInfoReturnable<Boolean> result,
                           @Local(ordinal = 2) Set<BlockPos> foliage) {
        if (result.getReturnValueZ() && context.level() instanceof ServerLevel level)
            FieldCrops.oakCanopy(level, context.origin(), foliage);
    }
}
