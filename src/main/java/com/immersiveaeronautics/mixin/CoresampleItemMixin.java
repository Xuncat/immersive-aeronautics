package com.immersiveaeronautics.mixin;

import blusunrize.immersiveengineering.common.items.CoresampleItem;
import com.immersiveaeronautics.excavator.CoreReadings;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = CoresampleItem.class, remap = false)
abstract class CoresampleItemMixin {
    @WrapOperation(method = "appendHoverText", at = @At(value = "INVOKE",
            target = "Lblusunrize/immersiveengineering/common/items/CoresampleItem;getCoresampleInfo(Lblusunrize/immersiveengineering/common/items/CoresampleItem$ItemData;Ljava/util/List;Lnet/minecraft/ChatFormatting;Lnet/minecraft/world/level/Level;ZZ)V"))
    private void ia$readings(CoresampleItem.ItemData sample, List<Component> lines, ChatFormatting color,
                             Level level, boolean details, boolean age, Operation<Void> original, ItemStack stack) {
        if (!details || !CoreReadings.append(stack, sample, lines, color, level, age))
            original.call(sample, lines, color, level, details, age);
    }
}
