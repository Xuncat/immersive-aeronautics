package com.immersiveaeronautics.excavator;

import com.immersiveaeronautics.registry.IADataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class KreepOreItem extends Item {
    private static final String PREFIX = "tooltip.immersive_aeronautics.kreep.";

    public KreepOreItem(Properties properties) { super(properties); }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var mix = stack.get(IADataComponents.RARE_EARTHS);
        if (mix == null) lines.add(Component.translatable(PREFIX + "unassayed").withStyle(ChatFormatting.GRAY));
        else if(stack.is(com.immersiveaeronautics.registry.IAContent.KREEP_ORE.get())
                || stack.is(com.immersiveaeronautics.registry.IAContent.KREEP_DUST.get())) describe(mix, lines);
        else describeLot(mix,lines);
    }

    public static void describeLiquid(net.neoforged.neoforge.fluids.FluidStack fluid, List<Component> lines) {
        var mix=fluid.get(IADataComponents.RARE_EARTHS);
        if(mix==null)return;
        int marker=fluid.getOrDefault(IADataComponents.EXTRACTION_STAGE,0);
        if(marker>0)lines.add(Component.translatable(PREFIX+"stage",marker/16,marker%16).withStyle(ChatFormatting.YELLOW));
        lines.add(Component.translatable(PREFIX+"per_bucket").withStyle(ChatFormatting.GRAY));
        describeLot(mix,lines);
    }

    public static void describeLot(RareEarthComposition mix,List<Component> lines) {
        describe(mix,lines,true);
    }

    static void describe(RareEarthComposition mix,List<Component> lines) {
        describe(mix,lines,false);
    }

    private static void describe(RareEarthComposition mix, List<Component> lines, boolean processed) {
        int total = mix.totalPpm();
        if(processed)lines.add(Component.translatable(PREFIX+"yield",total,mix.ppm().size()).withStyle(ChatFormatting.GOLD));
        else lines.add(Component.translatable(PREFIX + "grade", String.format(Locale.ROOT, "%.2f", total / 10000.0),
                mix.ppm().size()).withStyle(ChatFormatting.GOLD));
        describeShares(mix,lines,processed);
    }

    static void describeShares(RareEarthComposition mix,List<Component> lines,boolean processed) {
        int total=mix.totalPpm();
        lines.add(Component.translatable(PREFIX + "shares").withStyle(ChatFormatting.GRAY));
        var sorted = new ArrayList<>(mix.ppm().entrySet());
        sorted.sort(Map.Entry.comparingByValue(Comparator.reverseOrder()));
        for (int i = 0; i < sorted.size(); i += 3) {
            var line = Component.empty();
            for (int j = i; j < Math.min(i + 3, sorted.size()); ++j) {
                var entry = sorted.get(j);
                if (j > i) line.append("  ");
                var element = entry.getKey();
                line.append(Component.translatable("rare_earth.immersive_aeronautics." + element.getSerializedName(),
                                element.symbol).withStyle(ChatFormatting.AQUA))
                        .append(String.format(Locale.ROOT, " %.2f%%", 100.0 * entry.getValue() / total));
            }
            lines.add(line);
        }
        int before=lines.size();
        for(var tag:RareEarth.REGISTRY.getTagNames().sorted(Comparator.comparing(t->t.location())).toList()) {
            var id=tag.location();
            int minimum=switch(id.getPath()) {
                case "polishing" -> 750;
                case "permanent_magnet" -> RareEarthComposition.MAGNET_PERMILLE;
                case "magnet_additive" -> 980;
                case "phosphor" -> 990;
                case "laser_dopant" -> 995;
                case "scintillator" -> 999;
                default -> 1000;
            };
            var name=Component.translatableWithFallback("tag."+id.getNamespace()+".rare_earth."+id.getPath(),id.getPath());
            if(processed && mix.qualifies(tag,minimum))
                lines.add(Component.translatable(PREFIX+"qualified",name,
                        String.format(Locale.ROOT,"%.2f",100.0*mix.effectivePpm(tag)/total)).withStyle(ChatFormatting.GREEN));
            else if(!processed && mix.supports(tag))
                lines.add(Component.translatable(PREFIX+"use",name).withStyle(ChatFormatting.GREEN));
        }
        if(lines.size()==before)lines.add(Component.translatable(PREFIX+"separate").withStyle(ChatFormatting.GRAY));
    }
}
