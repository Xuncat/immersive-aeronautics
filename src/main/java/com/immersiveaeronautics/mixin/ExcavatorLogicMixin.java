package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.excavator.ExcavatorHandler;
import blusunrize.immersiveengineering.api.excavator.MineralVein;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockLevel;
import com.immersiveaeronautics.excavator.Kreep;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import blusunrize.immersiveengineering.api.excavator.MineralWorldInfo;
import blusunrize.immersiveengineering.api.multiblocks.blocks.env.IMultiblockContext;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.BucketWheelLogic;
import blusunrize.immersiveengineering.common.blocks.multiblocks.logic.ExcavatorLogic;
import com.immersiveaeronautics.excavator.VeinRules;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ExcavatorLogic.class, remap = false)
abstract class ExcavatorLogicMixin {
    @ModifyExpressionValue(method = "fillBucket", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/excavator/MineralMix;getRandomOre(Ljava/util/Random;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack ia$grade(ItemStack ore, @Local(argsOnly = true) MineralVein vein,
                              @Local(argsOnly = true) IMultiblockLevel level) {
        if (!ore.is(IAContent.KREEP_ORE.get()) || !Kreep.MINERAL.equals(vein.getMineralName())
                || !(level.getRawLevel() instanceof ServerLevel server)) return ore;
        // Never attach the vein's assay to IE's shared recipe output.
        var graded = ore.copy();
        graded.set(IADataComponents.RARE_EARTHS, Kreep.assay(server, vein));
        return graded;
    }

    // Reuse IE's normal redstone stop path before the power draw. Don't strand a loaded bucket.
    @ModifyExpressionValue(method = "tickServer", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/multiblocks/blocks/component/RedstoneControl$RSState;isEnabled(Lblusunrize/immersiveengineering/api/multiblocks/blocks/env/IMultiblockContext;)Z"))
    private boolean ia$canRun(boolean allowed, IMultiblockContext<ExcavatorLogic.State> context,
                              @Local BucketWheelLogic.State wheel) {
        if (!allowed || !VeinRules.enabled() || !VeinRules.STOP.getAsBoolean()) return allowed;
        var level = context.getLevel();
        var info = ExcavatorHandler.getMineralWorldInfo(level.getRawLevel(), level.toAbsolute(ExcavatorLogic.WHEEL_CENTER));
        if (!VeinRules.exhausted(info)) return true;
        for (var stack : wheel.digStacks) if (!stack.isEmpty()) return true;
        return false;
    }

    @Inject(method = "computeComparatorValue", cancellable = true, at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/api/excavator/MineralWorldInfo;getAllVeins()Ljava/util/List;"))
    private static void ia$signal(CallbackInfoReturnable<Integer> result, @Local MineralWorldInfo info) {
        if (VeinRules.enabled()) result.setReturnValue(VeinRules.comparator(info));
    }
}
