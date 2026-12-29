package com.immersiveaeronautics.client;

import com.immersiveaeronautics.ImmersiveAeronautics;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.List;

/** Both instruments use the viewing player's discoveries, including when inspecting someone else's line. */
final class GeneReadout {
    private GeneReadout() {}

    // These hidden leaf advancements are only synced to a player after completion.
    static boolean known(Mineral allele) {
        if (allele != Mineral.ENCHANTED_APPLE && allele != Mineral.TOTEM && allele != Mineral.APATITE) return true;
        var connection = Minecraft.getInstance().getConnection();
        return connection != null && connection.getAdvancements().get(ResourceLocation.fromNamespaceAndPath(
                ImmersiveAeronautics.MOD_ID, "crop_" + allele.getSerializedName())) != null;
    }

    private static MutableComponent score(int value, boolean tooltip) {
        var text = Component.literal(value == 0 ? "--" : Integer.toString(value));
        return value < 0 ? text.withColor(tooltip ? 0xff7777 : 0x992824) : text;
    }

    static MutableComponent pair(Genome.Pair pair, boolean tooltip) {
        return Component.empty().append(score(pair.low(), tooltip)).append("/").append(score(pair.high(), tooltip));
    }

    private static MutableComponent mean(int sum) {
        var text = Component.literal(sum % 2 == 0 ? Integer.toString(sum / 2) : Double.toString(sum / 2.0));
        return sum < 0 ? text.withColor(0x992824) : text;
    }

    static Component range(Genome.Pair a, Genome.Pair b) {
        if (a.low() == 0 && a.high() == 0 && b.low() == 0 && b.high() == 0) return Component.literal("--");
        int low = a.low() + b.low(), high = a.high() + b.high();
        return low == high ? mean(low) : Component.empty().append(mean(low)).append("~").append(mean(high));
    }

    // Preserve per-allele colours and fit e.g. "-5/--" into the narrow vat columns.
    static void draw(GuiGraphics g, Font font, Component label, int x, int y, int width, int ink) {
        int size = font.width(label);
        float scale = size > width ? (float)width / size : 1;
        g.pose().pushPose();
        g.pose().translate(x + (int)((width - size * scale) / 2), y, 0);
        g.pose().scale(scale, 1, 1);
        g.drawString(font, label, 0, 0, ink, false);
        g.pose().popPose();
    }

    private static String symbol(Mineral allele) {
        return known(allele) ? allele.symbol : "?";
    }

    static String symbols(Genome.Minerals pair) {
        return symbol(pair.expressed()) + "/" + symbol(pair.other());
    }

    static Component name(Genome.Crop crop, Mineral allele) {
        String key = !known(allele) ? "unknown" : crop == Genome.Crop.OAK && allele == Mineral.NONE
                ? "apple" : allele.getSerializedName();
        return Component.translatable("gui.immersive_aeronautics.genes." + key);
    }

    static boolean oak(Genome a, Genome b) {
        return a != null && a.crop() == Genome.Crop.OAK || b != null && b.crop() == Genome.Crop.OAK;
    }

    static void distribution(List<Component> tips, Genome a, Genome b) {
        // Merge visually identical outcomes so unknown homozygotes cannot be distinguished by row count.
        record Row(String symbols, Component name) {}
        var rows = new LinkedHashMap<Row, Integer>();
        a.mineralOutcomes(b).forEach((pair, n) -> rows.merge(
                new Row(symbols(pair), name(a.crop(), pair.expressed())), n, Integer::sum));
        rows.forEach((row, n) -> tips.add(Component.literal(row.symbols() + "    " + n * 25 + "%  ").append(row.name())));
    }
}
