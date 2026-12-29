package com.immersiveaeronautics.client;

import com.immersiveaeronautics.genetics.GermplasmMenu;
import com.immersiveaeronautics.genetics.Genome;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

import java.util.ArrayList;
import java.util.List;

import static com.immersiveaeronautics.client.PanelArt.*;
import static com.immersiveaeronautics.genetics.GermplasmMenu.*;

final class GermplasmScreen extends AbstractContainerScreen<GermplasmMenu> {
    private static final int INK = 0xff40362c, NOTE = 0xff765330;
    private static final int[] BUTTONS = {MODE, MINERAL, MATCH, PURE, NONNEGATIVE, UNKNOWN, RESET};
    private static final int[] EDGES = {9, 53, 113, 154, 187, 231, 265, 296};
    private final List<Component> tips = new ArrayList<>();
    private int mx, my;

    GermplasmScreen(GermplasmMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = WIDTH;
        imageHeight = PANEL + 89;
    }

    private boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void send(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }

    @Override public boolean mouseClicked(double x, double y, int key) {
        mx = (int)x - leftPos;
        my = (int)y - topPos;
        if (key != 0 && key != 1) return super.mouseClicked(x, y, key);
        int id = -1;
        if (over(9, 9, 18, 18)) id = DEPOSIT;
        if (over(217, 128, 18, 14)) id = PREV;
        if (over(278, 128, 18, 14)) id = NEXT;
        for (int i = 0; i < BUTTONS.length; i++)
            if (over(EDGES[i], 30, EDGES[i + 1] - EDGES[i] - 1, 14))
                id = BUTTONS[i] == MINERAL && key == 1 ? BACK : BUTTONS[i];
        for (int i = 0; i < 7; i++)
            if (over(10 + i * 31, 47, 31, 18))
                id = (hasShiftDown() ? COMPARE : key == 1 ? DECREASE : INCREASE) + i;
        for (int i = 0; i < ROWS; i++)
            if (menu.count(i) > 0 && over(10, 65 + 12 * i, 284, 12)) id = menu.takeButton(i, hasShiftDown());
        if (id < 0) return super.mouseClicked(x, y, key);
        send(id);
        return true;
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0 && x >= leftPos + 10 && x < leftPos + 294 && y >= topPos + 65 && y < topPos + 125) {
            send(dy > 0 ? PREV : NEXT);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        tips.clear();
        mx = x - leftPos;
        my = y - topPos;
        super.render(g, x, y, partial);
        renderTooltip(g, x, y);
        if (!tips.isEmpty() && menu.getCarried().isEmpty()) g.renderComponentTooltip(font, tips, x, over(10, 65, 284, 60) ? topPos + PANEL + 13 : y);
    }

    @Override protected void renderLabels(GuiGraphics g, int x, int y) {}

    private Component label(int button) {
        return switch (button) {
            case MODE -> tr("metric" + menu.mode());
            case MINERAL -> menu.special() < 0 ? tr("any")
                    : GeneReadout.name(menu.crop(), Genome.Mineral.values()[menu.special()]);
            case MATCH -> tr("match" + menu.match());
            case PURE -> tr("pure");
            case NONNEGATIVE -> tr("clean");
            case UNKNOWN -> tr("unknown");
            default -> tr("reset");
        };
    }

    private void button(GuiGraphics g, int x, int y, int width, Component text, boolean selected) {
        boolean hover = over(x, y, width, 14);
        bevel(g, x, y, width, 14, selected ? 0xff292626 : 0xffaaa6a0,
                selected ? 0xffaba599 : 0xff262324, selected ? 0xff3a3431 : 0xff565252);
        text(g, font, text, x + 2, y + 3, width - 4, hover || selected ? GOLD : WHITE, true);
    }

    private void toolbar(GuiGraphics g) {
        IndustrialArt.slot(g, 9, 9, GOLD);
        if (over(9, 9, 18, 18)) tips.add(tr("deposit"));
        text(g, font, title, 32, 14, 98, WHITE, false);
        text(g, font, menu.crop() == null ? tr("unbound") : menu.crop().itemName(), 131, 14, 68, GOLD, true);
        var summary = tr("summary", menu.lines(), menu.total());
        text(g, font, summary, 201, 14, 94, WHITE, true);
        if (over(201, 10, 94, 16)) tips.add(summary);
        for (int i = 0; i < BUTTONS.length; i++) {
            int code = BUTTONS[i], w = EDGES[i + 1] - EDGES[i] - 1;
            boolean selected = switch (code) {
                case PURE -> menu.pure();
                case NONNEGATIVE -> menu.clean();
                case UNKNOWN -> menu.unknown();
                case MINERAL -> menu.special() >= 0;
                default -> false;
            };
            var name = label(code);
            button(g, EDGES[i], 30, w, name, selected);
            if (over(EDGES[i], 30, w, 14)) {
                tips.add(name);
                if (code != RESET) tips.add(tr("help" + code));
            }
        }
    }

    private String symbol(int id) { return id == HIDDEN ? "?" : Genome.Mineral.values()[id].symbol; }

    private void sheet(GuiGraphics g) {
        well(g, 8, 45, 288, 82);
        g.fill(10, 47, 294, 125, 0xffddcfab);
        g.fill(10, 47, 294, 65, 0xffc3af85);
        for (int i = 0; i < 7; i++) {
            int x = 10 + i * 31;
            int value = menu.threshold(i);
            String label = Genome.Trait.values()[i].name();
            if (over(x, 47, 31, 18)) {
                g.fill(x, 47, x + 31, 65, 0xffebd9aa);
                tips.add(Component.translatable("gui.immersive_aeronautics.genes." + label));
                tips.add(tr("filter"));
                tips.add(tr("operator"));
            }
            String op = switch (menu.operator(i)) { case 1 -> "≤"; case 2 -> "="; default -> "≥"; };
            String limit = value == -11 ? "·" : op + (value % 2 == 0 ? Integer.toString(value / 2) : Double.toString(value / 2.0));
            text(g, font, Component.literal(label), x, 48, 31, INK, true);
            text(g, font, Component.literal(limit), x, 56, 31, value == -11 ? NOTE : 0xff822e1b, true);
        }
        text(g, font, Component.literal("M"), 227, 52, 40, INK, true);
        text(g, font, tr("qty"), 267, 52, 27, INK, true);
        for (int r = 0; r < ROWS; r++) {
            int y = 65 + r * 12;
            boolean hover = menu.count(r) > 0 && over(10, y, 284, 12);
            if (hover || r % 2 == 1) g.fill(10, y, 294, y + 12, hover ? 0xfff5e5b9 : 0xffd3c5a2);
            if (menu.count(r) == 0) continue;
            for (int i = 0; i < 7; i++)
                GeneReadout.draw(g, font, GeneReadout.pair(menu.pair(r, i), false), 11 + 31 * i, y + 2, 29, INK);
            String minerals = symbol(menu.mineral(r, 0)) + "/" + symbol(menu.mineral(r, 1));
            text(g, font, Component.literal(minerals), 227, y + 2, 40, NOTE, true);
            text(g, font, Component.literal(Integer.toString(menu.count(r))), 267, y + 2, 27, INK, true);
            if (hover) {
                tips.add(tr("generation", menu.generation(r), menu.count(r)));
                tips.add(tr("take"));
            }
        }
        for (int i = 1; i <= 8; i++) {
            int x = i == 8 ? 267 : 10 + i * 31;
            g.fill(x, 47, x + 1, 125, 0x4846382a);
        }
        if (menu.hits() == 0) text(g, font, tr(menu.total() == 0 ? "empty" : "none"), 12, 91, 280, NOTE, true);
    }

    @Override protected void renderBg(GuiGraphics g, float partial, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0);
        IndustrialArt.background(g, WIDTH, PANEL, true);
        toolbar(g);
        sheet(g);
        text(g, font, tr("hits", menu.hits()), 10, 131, 204, WHITE, false);
        button(g, 217, 128, 18, Component.literal("<"), false);
        button(g, 278, 128, 18, Component.literal(">"), false);
        var page = Component.literal((menu.page() + 1) + "/" + menu.pages());
        GeneReadout.draw(g, font, page, 235, 131, 43, WHITE);
        if (over(235, 128, 43, 14)) tips.add(page);
        g.pose().popPose();
    }
}
