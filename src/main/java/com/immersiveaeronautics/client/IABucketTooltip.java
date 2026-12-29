package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.fluid.BucketContents;
import com.immersiveaeronautics.fluid.BucketRules;
import com.immersiveaeronautics.fluid.TemperatureTier;
import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = ImmersiveAeronautics.MOD_ID, value = Dist.CLIENT)
public final class IABucketTooltip {
	private IABucketTooltip() {}

	@SubscribeEvent
	public static void onTooltip(ItemTooltipEvent event) {
		ItemStack stack = event.getItemStack();
        var genome = stack.get(IADataComponents.GENOME);
        if (genome != null)
            event.getToolTip().add(Component.translatable("gui.immersive_aeronautics.genes.tag", genome.generation())
                    .withStyle(net.minecraft.ChatFormatting.GOLD));
        var tank=stack.get(IADataComponents.TANK_CONTENTS.get());
        if(tank!=null && stack.getItem() instanceof net.minecraft.world.item.BlockItem){
            var fluid=tank.copy();
            event.getToolTip().add(Component.translatable("gui.immersive_aeronautics.level",fluid.getHoverName(),
                    fluid.getAmount(),com.immersiveaeronautics.machine.MachineBlockEntity.BARREL_CAPACITY,
                    Component.translatable("gui.immersive_aeronautics."+TemperatureTier.of(fluid).getSerializedName())));
        }
		if (!BucketRules.isBucket(stack))
			return;
		BucketContents contents = stack.get(IADataComponents.BUCKET_CONTENTS.get());
		if (contents == null || contents.amount() <= 0)
			return;
		// Legacy metal buckets only stored the fluid component. Preserve anvil names.
		if (stack.is(Items.BUCKET) && !stack.has(DataComponents.CUSTOM_NAME)
				&& stack.getHoverName().equals(Items.BUCKET.getDefaultInstance().getHoverName())
				&& !event.getToolTip().isEmpty()) {
			event.getToolTip().set(0, Component.translatable("item.immersive_aeronautics.iron_contents",
					contents.toStack().getHoverName()).withStyle(event.getToolTip().getFirst().getStyle()));
		}
		event.getToolTip().add(Component.translatable("tooltip.immersive_aeronautics.bucket_contents",
				contents.amount(),BucketRules.CAPACITY));
		com.immersiveaeronautics.excavator.KreepOreItem.describeLiquid(contents.toStack(),event.getToolTip());
		var tier = TemperatureTier.of(contents.toStack());
		if (tier != TemperatureTier.AMBIENT)
			event.getToolTip().add(Component.translatable("tooltip.immersive_aeronautics." + tier.getSerializedName()));
	}
}
