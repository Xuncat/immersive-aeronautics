package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.api.crafting.ArcFurnaceRecipe;
import com.immersiveaeronautics.registry.IAContent;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=ArcFurnaceRecipe.class,remap=false)
abstract class ArcAssayMixin {
    @Inject(method="generateActualOutput",at=@At("RETURN"))
    private void ia$reduce(ItemStack input, NonNullList<ItemStack> additives, long seed,
                           CallbackInfoReturnable<NonNullList<ItemStack>> result) {
        if (!input.is(IAContent.PRECIPITATE.get()) || !input.has(IADataComponents.RARE_EARTHS)) return;
        result.getReturnValue().replaceAll(stack -> {
            if (!stack.is(IAContent.RARE_EARTH_METAL.get())) return stack;
            var metal=stack.copy();
            metal.set(IADataComponents.RARE_EARTHS,input.get(IADataComponents.RARE_EARTHS));
            return metal;
        });
    }
}
