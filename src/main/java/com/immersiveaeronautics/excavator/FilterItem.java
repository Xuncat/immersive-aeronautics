package com.immersiveaeronautics.excavator;

import com.immersiveaeronautics.registry.IAContent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Locale;

import static com.immersiveaeronautics.registry.IADataComponents.*;

public final class FilterItem extends Item {
    // One rock is 1,000,000 mass units. The same scale follows the assay through separation.
    public static final int CAKE=100_000, ROCK=1_000_000;

    public FilterItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static boolean clean(ItemStack stack) {
        return stack.is(IAContent.FILTER.get()) && !stack.has(RARE_EARTHS) && !stack.has(FILTER_RESIDUE);
    }

    public static ItemStack changeState(ItemStack source, boolean broken) {
        return source.transmuteCopy(broken ? IAContent.BROKEN_FILTER.get() : IAContent.FILTER.get(),1);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var mix=stack.get(RARE_EARTHS);
        int residue=stack.getOrDefault(FILTER_RESIDUE,0);
        lines.add(Component.translatable("tooltip.immersive_aeronautics.filter.fill",
                String.format(Locale.ROOT,"%.3f",mix==null?0.0:mix.totalPpm()/1000.0),
                String.format(Locale.ROOT,"%.3f",residue/1000.0)).withStyle(ChatFormatting.GOLD));
        if(mix!=null) KreepOreItem.describeShares(mix,lines,true);
        boolean broken=stack.is(IAContent.BROKEN_FILTER.get());
        lines.add(Component.translatable("tooltip.immersive_aeronautics.filter."+(broken?"repair":"risk"))
                .withStyle(broken?ChatFormatting.RED:ChatFormatting.GRAY));
    }
}
