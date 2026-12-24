package com.immersiveaeronautics.fluid;

import com.immersiveaeronautics.item.OxygenTankItem;
import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

/** Manual filling and emptying through the same validation machines and pipes use. */
public final class BucketInteraction {
    private BucketInteraction() {}

    public static ItemInteractionResult interact(Level level, Player player, InteractionHand hand, ItemStack stack, IFluidHandler handler) {
        if (handler == null) return null;
        if (stack.getItem() instanceof OxygenTankItem || stack.is(IAContent.SPACE_SUIT.get()))
            return refillOxygen(level, player, stack, handler);
        if (!BucketRules.isBucket(stack)) return null;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        FluidStack contents = PortableBucket.contents(stack);
        if (contents.isEmpty()) return fill(player, hand, stack, handler, BucketRules.materialOf(stack));
        return empty(player, hand, stack, handler, contents);
    }

    public static ItemInteractionResult refillOxygen(Level level, Player player, ItemStack stack, IFluidHandler handler) {
        if (!level.isClientSide) {
            if (OxygenTankItem.amount(stack) < OxygenTankItem.CAPACITY && OxygenTankItem.refill(stack, handler) == 0)
                return refuse(player, "oxygen_hint");
            player.displayClientMessage(Component.translatable("gui.immersive_aeronautics.oxygen_level",
                    OxygenTankItem.amount(stack), OxygenTankItem.CAPACITY), true);
        }
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult fill(Player player, InteractionHand hand, ItemStack stack, IFluidHandler handler, BucketMaterial material) {
        FluidStack available = handler.drain(BucketRules.CAPACITY, SIMULATE);
        if (available.isEmpty()) return refuse(player,"bucket_empty");
        if (!BucketRules.allows(available.getFluid(), material)) {
            var options = Component.empty();
            for (var candidate : BucketMaterial.values()) {
                if (!BucketRules.allows(available.getFluid(), candidate)) continue;
                if (!options.getSiblings().isEmpty()) options.append(" / ");
                options.append(Component.translatable(candidate.translationKey()));
            }
            player.displayClientMessage(Component.translatable("message.immersive_aeronautics.bucket_material_rejected",
                    available.getHoverName(), options), true);
            return ItemInteractionResult.CONSUME;
        }
        FluidStack drained = handler.drain(BucketRules.CAPACITY, EXECUTE);
        if (drained.isEmpty()) return refuse(player,"bucket_empty");
        ItemStack filled = PortableBucket.withContents(stack, drained);
        replaceHand(player, hand, stack, filled);
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult empty(Player player, InteractionHand hand, ItemStack stack, IFluidHandler handler, FluidStack contents) {
        int accepted = handler.fill(contents, SIMULATE);
        if (accepted <= 0) return refuse(player,"bucket_full");
        accepted = handler.fill(contents.copyWithAmount(accepted), EXECUTE);
        if (accepted <= 0) return refuse(player,"bucket_full");
        // Vanilla creative pouring preserves the exact stack, even when only part of a bucket fits.
        if (player.getAbilities().instabuild) return ItemInteractionResult.SUCCESS;
        int remaining = contents.getAmount() - accepted;
        ItemStack result = PortableBucket.withContents(stack, contents.copyWithAmount(remaining));
        replaceHand(player, hand, stack, result);
        return ItemInteractionResult.SUCCESS;
    }

    private static ItemInteractionResult refuse(Player player,String key){
        player.displayClientMessage(Component.translatable("gui.immersive_aeronautics."+key),true);
        return ItemInteractionResult.CONSUME;
    }

    private static void replaceHand(Player player, InteractionHand hand, ItemStack held, ItemStack replacement) {
        if (held.getCount() == 1) {
            player.setItemInHand(hand, replacement);
            return;
        }
        held.shrink(1);
        if (!player.getInventory().add(replacement)) player.drop(replacement, false);
    }
}
