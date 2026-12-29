package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.blocks.multiblocks.process.MultiblockProcess;
import blusunrize.immersiveengineering.common.blocks.multiblocks.process.MultiblockProcessInWorld;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value=MultiblockProcess.class,remap=false)
abstract class CrushingAssayMixin {
    @Inject(method="getRecipeItemOutputs",at=@At("RETURN"),cancellable=true)
    private void ia$crush(CallbackInfoReturnable<List<ItemStack>> result) {
        if (!((Object)this instanceof MultiblockProcessInWorld<?> process) || process.inputItems.isEmpty()) return;
        var input=process.inputItems.getFirst();
        if (!input.is(IAContent.KREEP_ORE.get())) return;
        var assay=input.get(IADataComponents.RARE_EARTHS);
        if (assay==null) return;
        result.setReturnValue(result.getReturnValue().stream().map(output -> {
            if (!output.is(IAContent.KREEP_DUST.get())) return output;
            var dust=output.copy();
            dust.set(IADataComponents.RARE_EARTHS,assay);
            return dust;
        }).toList());
    }
}
