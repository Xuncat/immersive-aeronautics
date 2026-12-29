package com.immersiveaeronautics.client;

import com.immersiveaeronautics.genetics.AnalyzerMenu;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.Genome.Mineral;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

import static com.immersiveaeronautics.client.PanelArt.*;
import static com.immersiveaeronautics.genetics.AnalyzerMenu.*;

final class AnalyzerScreen extends AbstractContainerScreen<AnalyzerMenu> {
    private static final int INK = 0xff40362c, NOTE = 0xff765330;
    private final List<Component> tips = new ArrayList<>();
    private int mx, my;

    AnalyzerScreen(AnalyzerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = WIDTH;
        imageHeight = PANEL + 89;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.immersive_aeronautics.genes." + key, args);
    }

    private boolean hasPaper() {
        return minecraft.player.getAbilities().instabuild ||
                minecraft.player.getInventory().findSlotMatchingItem(new ItemStack(Items.PAPER)) >= 0;
    }

    private static boolean button(int i, double x, double y) {
        return x >= sampleX(i) + 19 && x < sampleX(i) + 51 && y >= 12 && y < 28;
    }

    @Override public boolean mouseClicked(double x, double y, int key) {
        if (key == 0 && menu.getCarried().isEmpty())
            for (int i = 0; i < 2; i++)
                if (menu.canSample(i) && button(i, x - leftPos, y - topPos) && hasPaper()) {
                    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, i);
                    return true;
                }
        return super.mouseClicked(x, y, key);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        tips.clear();
        mx = mouseX - leftPos;
        my = mouseY - topPos;
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
        if (!tips.isEmpty() && menu.getCarried().isEmpty()) g.renderComponentTooltip(font, tips, mouseX, mouseY);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    private void headers(GuiGraphics g) {
        text(g, font, tr("instrument"), 8, 15, 60, WHITE, true);
        for (int i = 0; i < 2; i++) {
            int x = sampleX(i);
            IndustrialArt.slot(g, x - 1, 11, GOLD);
            var data = menu.genome(i);
            boolean over = button(i, mx, my);
            if (menu.canSample(i)) {
                boolean ready = hasPaper();
                bevel(g, x + 19, 12, 32, 16, ready && over ? GOLD : 0xff98948f, 0xff222121, 0xff514d46);
                text(g, font, tr("sample"), x + 19, 15, 32, ready ? WHITE : GREY, true);
                if (over) tips.add(tr(ready ? "record" : "paper"));
            } else {
                String side = i == 0 ? "A" : "B";
                var label = Component.literal(data == null ? side : side + " G" + data.generation());
                text(g, font, label, x + 19, 15, 32, data == null ? GREY : GOLD, true);
                if (over && data != null) tips.add(tr("tag", data.generation()));
            }
        }
        text(g, font, tr("offspring"), 181, 15, 52, WHITE, true);
    }

    private void parent(GuiGraphics g, Genome data, int i, int y, int row, boolean hover) {
        if (data == null) return;
        int x = sampleX(i);
        Component label = row == 7 ? Component.literal(GeneReadout.symbols(data.minerals()))
                : GeneReadout.pair(data.traits().get(row), false);
        GeneReadout.draw(g, font, label, x, y, 50, INK);
        if (hover && row == 7) {
            String slot = i == 0 ? "A" : "B";
            if (!GeneReadout.known(data.expressed()) && !GeneReadout.known(data.other())) {
                tips.add(tr("unidentified", slot));
            } else {
                var expressed = GeneReadout.name(data.crop(), data.expressed());
                tips.add(data.expressed() == data.other() ? tr("fixed", slot, expressed)
                        : tr("carrier", slot, expressed, GeneReadout.name(data.crop(), data.other())));
            }
        }
    }

    private void sheet(GuiGraphics g, Genome a, Genome b, boolean match) {
        well(g, 8, 32, 226, 93);
        g.fill(10, 34, 232, 123, 0xffddcfab);
        for (int row = 0; row < 8; row++) {
            int y = 35 + row * 11;
            boolean hover = mx >= 10 && mx < 232 && my >= y - 1 && my < y + 10;
            if (hover || row % 2 == 1) g.fill(10, y - 1, 232, y + 10, hover ? 0xfff0dfb2 : 0xffd3c5a2);
            String locus = row == 7 ? "M" : Genome.Trait.values()[row].name();
            text(g, font, Component.literal(locus), 12, y, 10, NOTE, true);
            String label = row == 7 && GeneReadout.oak(a, b) ? "fruit" : locus;
            text(g, font, tr(label), 24, y, 44, INK, false);
            if (hover && (a != null || b != null))
                tips.add(tr(row == 4 && GeneReadout.oak(a, b) ? "oak_uptake" : label + "_hint").copy().withStyle(ChatFormatting.GOLD));
            parent(g, a, 0, y, row, hover);
            parent(g, b, 1, y, row, hover);
            if (!match) continue;
            if (row < 7) {
                var left = a.traits().get(row);
                var right = b.traits().get(row);
                GeneReadout.draw(g, font, GeneReadout.range(left, right), 182, y, 49, NOTE);
                if (hover) {
                    tips.add(tr("distribution"));
                    left.outcomes(right).forEach((p, n) -> tips.add(GeneReadout.pair(p, true).append("    " + n * 25 + "%")));
                }
            } else {
                var chances = a.mineralOutcomes(b);
                int active = 0;
                for (var entry : chances.entrySet())
                    if (entry.getKey().expressed() != Mineral.NONE) active += entry.getValue();
                text(g, font, Component.literal(active * 25 + "%"), 182, y, 49, NOTE, true);
                if (hover) {
                    tips.add(tr("distribution"));
                    GeneReadout.distribution(tips, a, b);
                }
            }
        }
        for (int x : new int[]{69, 124, 179}) g.fill(x, 34, x + 1, 123, 0x6046382a);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        var a = menu.genome(0);
        var b = menu.genome(1);
        boolean both = a != null && b != null, match = both && a.crop() == b.crop();
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        IndustrialArt.background(g, WIDTH, PANEL, true);
        headers(g);
        sheet(g, a, b, match);
        var status = tr(match ? "compare" : both ? "mixed" : menu.canSample(0) || menu.canSample(1)
                ? hasPaper() ? "plain" : "paper" : a == null && b == null ? "empty" : "single");
        lamp(g, 11, 131, match ? GREEN : both ? RED : GOLD);
        text(g, font, status, 23, 130, 208, WHITE, false);
        if (mx >= 10 && mx < 232 && my >= 127 && my < 142) tips.add(status);
        g.pose().popPose();
    }
}
