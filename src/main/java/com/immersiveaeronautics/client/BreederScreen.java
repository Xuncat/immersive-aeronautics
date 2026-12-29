package com.immersiveaeronautics.client;

import blusunrize.immersiveengineering.client.gui.info.EnergyInfoArea;
import blusunrize.immersiveengineering.client.gui.info.FluidInfoArea;
import com.immersiveaeronautics.flight.LunarRoutes;
import com.immersiveaeronautics.genetics.Genome;
import com.immersiveaeronautics.genetics.LunarMutation;
import com.immersiveaeronautics.machine.BreedingVat;
import com.immersiveaeronautics.machine.MachineMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static com.immersiveaeronautics.client.PanelArt.*;

final class BreederScreen extends AbstractContainerScreen<MachineMenu> {
    private final List<Component> tips = new ArrayList<>();
    private EnergyInfoArea energy;
    private int mx, my;

    BreederScreen(MachineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = menu.width();
        imageHeight = menu.height();
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("gui.immersive_aeronautics.vat." + key, args);
    }

    private static Component gene(String key) {
        return Component.translatable("gui.immersive_aeronautics.genes." + key);
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        tips.clear();
        mx = x - leftPos;
        my = y - topPos;
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (!tips.isEmpty() && menu.getCarried().isEmpty()) g.renderComponentTooltip(font, tips, x, y);
    }
    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    private static Component value(Genome genome, int col) {
        if (genome == null) return Component.literal("-");
        return col == 7 ? Component.literal(GeneReadout.symbols(genome.minerals()))
                : GeneReadout.pair(genome.traits().get(col), false);
    }

    private static String percent(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString() + "%";
    }

    // Small amber stencil on the status strip, separate from the ordinary inheritance chart.
    private void lunarPlate(GuiGraphics g, Genome a, Genome b) {
        var odds = a != null && b != null && a.crop() == b.crop() ? new LunarMutation(a, b) : null;
        well(g, 135, 104, 79, 16);
        g.fill(139, 109, 142, 112, GOLD);
        g.fill(147, 109, 150, 112, GOLD);
        g.fill(140, 108, 143, 110, GOLD);
        g.fill(146, 108, 149, 110, GOLD);
        g.fill(144, 112, 145, 113, GOLD);
        g.fill(143, 114, 146, 116, GOLD);
        g.fill(142, 116, 147, 117, GOLD);
        text(g, font, tr("moon", odds == null ? "—" : percent(odds.triggerPercent())), 151, 108, 61, GOLD, true);
        if (!over(135, 104, 79, 16)) return;
        tips.add(tr("lunar").copy().withStyle(ChatFormatting.GOLD));
        if (odds == null) {
            tips.add(tr("match"));
            return;
        }
        tips.add(tr("trigger", percent(odds.triggerPercent())));
        if (a.crop() == Genome.Crop.OAK) {
            tips.add(tr("oak", percent(odds.percent(Genome.Mineral.GOLDEN_APPLE))));
            for (var allele : List.of(Genome.Mineral.ENCHANTED_APPLE, Genome.Mineral.TOTEM))
                if (GeneReadout.known(allele)) tips.add(tr(allele.getSerializedName(), percent(odds.percent(allele))));
        } else if (a.crop() == Genome.Crop.GLOW_BERRIES) {
            tips.add(tr("glowstone", percent(odds.percent(Genome.Mineral.GLOWSTONE))));
            if (GeneReadout.known(Genome.Mineral.APATITE))
                tips.add(tr("apatite", percent(odds.percent(Genome.Mineral.APATITE))));
        } else {
            tips.add(tr("mineral", percent(odds.mineralPercent())));
        }
        tips.add(tr("increase", percent(odds.increasePercent())));
        tips.add(tr("limit"));
    }

    private void chart(GuiGraphics g, Genome a, Genome b) {
        // The two rows are the installed parents, never a preview of a rolled child.
        well(g, 9, 48, 205, 53);
        g.fill(11, 50, 212, 99, 0xffdecfab);
        g.fill(11, 66, 212, 82, 0xffd2c49f);
        for (int i = 0; i < 2; ++i)
            text(g, font, Component.literal(i == 0 ? "A" : "B"), 12, 69 + i * 16, 13, 0xff755031, true);
        for (int col = 0; col < 8; col++) {
            int x = 26 + col * 21;
            int width = col == 7 ? 39 : 21;
            String key = col == 7 ? "M" : Genome.Trait.values()[col].name();
            boolean hover = over(x, 50, width, 49);
            if (hover) g.fill(x, 50, x + width, 99, 0xfff0dfb2);
            g.fill(x, 50, x + 1, 99, 0x6046382a);
            text(g, font, Component.literal(key), x + 1, 54, width - 1, 0xff755031, true);
            for (int i = 0; i < 2; ++i)
                GeneReadout.draw(g, font, value(i == 0 ? a : b, col), x + 1, 69 + i * 16, width - 2, 0xff40362c);
            if (!hover) continue;
            tips.add(gene(col == 7 && GeneReadout.oak(a, b) ? "fruit" : key).copy().withStyle(ChatFormatting.GOLD));
            if (a == null || b == null || a.crop() != b.crop()) {
                tips.add(tr("match"));
                continue;
            }
            tips.add(gene("distribution"));
            if (col == 7)
                GeneReadout.distribution(tips, a, b);
            else
                a.traits().get(col).outcomes(b.traits().get(col)).forEach((p, n) ->
                        tips.add(GeneReadout.pair(p, true).append("    " + n * 25 + "%")));
        }
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        var m = menu.machine;
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        IndustrialArt.background(g, imageWidth, menu.panelHeight(), true);
        for (int i = 0; i < menu.machineSlots(); ++i) {
            var slot = menu.getSlot(i);
            IndustrialArt.slot(g, slot.x - 1, slot.y - 1, i < 2 ? IN : i == 2 ? GOLD : OUT);
            if (!slot.hasItem() && over(slot.x, slot.y, 16, 16))
                tips.add(tr(i < 2 ? "match" : i == 2 ? "feed" : "cups"));
        }
        text(g, font, tr("parents"), 9, 9, 56, WHITE, true);
        text(g, font, tr("food"), 66, 9, 43, WHITE, true);
        text(g, font, tr("young"), 134, 9, 60, WHITE, true);
        IndustrialArt.arrow(g, 100, 29, 32, (int)m.workTicks(partial), m.duration());
        if (over(99, 21, 35, 18)) tips.add(tr("cost", BreedingVat.WATER, BreedingVat.TICKS));
        var water = m.inputTank(0);
        IndustrialArt.tank(g, 196, 10, 18, 32, water, IN);
        if (over(196, 10, 18, 32)) {
            tips.add(tr("water"));
            FluidInfoArea.fillTooltip(water.getFluid(), water.getCapacity(), tips::add);
        }
        well(g, 220, 10, 9, 48);
        if (energy == null && m.energyPort() != null) energy = new EnergyInfoArea(221, 11, m.energyPort());
        if (energy != null) {
            energy.draw(g);
            energy.fillTooltip(mx, my, tips);
        }
        var a = BreedingVat.parent(menu.getSlot(0).getItem());
        var b = BreedingVat.parent(menu.getSlot(1).getItem());
        chart(g, a, b);
        boolean moon = m.getLevel().dimension() == LunarRoutes.MOON;
        if (moon) lunarPlate(g, a, b);
        IndustrialArt.redstone(g, 218, 105, m.powered());
        lamp(g, 11, 109, m.status().equals("working") ? GREEN : m.isRunning() ? GOLD : RED);
        var message = m.statusMessage();
        int available = moon ? 109 : 190;
        text(g, font, message, 23, 108, available, WHITE, false);
        if (font.width(message) > available && over(10, 104, available + 13, 17)) tips.add(message);
        if (over(216, 104, 16, 16)) tips.add(tr("pause"));
        g.pose().popPose();
    }
}
