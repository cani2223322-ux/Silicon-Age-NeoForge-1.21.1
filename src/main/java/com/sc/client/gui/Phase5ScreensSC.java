package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.Phase5MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.fluids.FluidStack;
import static com.sc.menu.Phase5MenusSC.*;

public final class Phase5ScreensSC {
    private Phase5ScreensSC() {}

    private static final int CYAN = 0xFF61EDFF, GREEN = 0xFF68FFAC;
    private static final int DIM = 0xFF789DAA, GOLD = 0xFFFFCF68;
    private static final int DARK = 0xFF081923, RED = 0xFFFF697D;

    private record Action(int x, int y, int w, int h, int id, int arg,
                          String text, String tip, boolean active, boolean enabled) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private abstract static class Base<M extends Phase5MenusSC.Base<?>>
            extends AbstractContainerScreen<M> {
        final List<Action> actions = new ArrayList<>();
        private final GuiPowerSC power;
        private String hover;
        private int mx, my;

        Base(M menu, Inventory inv, Component title, boolean powered) {
            super(menu, inv, title);
            imageWidth = SCMenuLayout.W;
            imageHeight = SCMenuLayout.H;
            power = powered ? new GuiPowerSC(new GuiPowerSC.PowerView() {
                public boolean isPowerOn() { return on(2); }
                public int getRedstoneMode() { return (int) v(3); }
                // Phase5 snapshot does not transmit voltage tiers.
                public Tier inputTier() { return Tier.LV; }
                public Tier lineTier() { return null; }
                public boolean acceptsAnyVoltage() { return false; }
            }) : null;
        }

        final long v(int i) { return menu.value(i); }
        final boolean on(int i) { return v(i) != 0; }
        abstract void panel(GuiGraphics g);

        final void send(int id, int arg) {
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
        }

        final void text(GuiGraphics g, int x, int y, int w, String s, int color) {
            g.drawString(font, font.plainSubstrByWidth(s, Math.max(0, w)),
                    x, y, color, false);
        }

        final void bar(GuiGraphics g, int x, int y, int w, int h,
                       long amount, long max, int color) {
            g.fill(x, y, x + w, y + h, 0xFF284652);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, DARK);
            double f = max > 0 ? Math.clamp((double) amount / max, 0.0, 1.0) : 0;
            int n = (int) Math.round((w - 2) * f);
            if (n > 0) g.fill(x + 1, y + 1, x + 1 + n, y + h - 1, color);
        }

        final void button(int x, int y, int w, String label, String tip,
                          int id, int arg, boolean active, boolean enabled) {
            actions.add(new Action(x, y, w, 13, id, arg, label, tip, active, enabled));
        }

        final void toggle(int x, int y, int w, String label, int id, int state) {
            button(x, y, w, label, label, id, 0, on(state), true);
        }

        final void adjust(GuiGraphics g, int x, int y, int w, int index, int id) {
            int n = Math.clamp(v(index), 1, 128);
            button(x, y, 13, "-", "Уменьшить", id, Math.max(1, n - 1), false, n > 1);
            button(x + w - 13, y, 13, "+", "Увеличить", id,
                    Math.min(128, n + 1), false, n < 128);
            g.drawCenteredString(font, Integer.toString(n), x + w / 2, y + 3, CYAN);
        }

        final void tank(GuiGraphics g, int x, int y, int w, int h, int index, String name) {
            FluidStack fluid = menu.fluidAt(index).copy();
            // Capacity is absent from snapshot. Display an explicitly labelled scale.
            int amount = fluid.getAmount();
            int scale = Math.max(1000, amount);
            GuiTankGaugeSC.drawCompact(g, x, y, w, h, fluid, scale, false);
            if (GuiBigSC.isOver(x, y, w, h, mx, my))
                hover = name + " · " + amount + " mB · шкала " + scale + " mB";
        }

        private void drawPower(GuiGraphics g) {
            int x = SCMenuLayout.GAUGE_X, y = SCMenuLayout.POWER_GAUGE_Y;
            int w = SCMenuLayout.GAUGE_W, h = SCMenuLayout.POWER_GAUGE_H;
            GuiBigSC.frame(g, x, y, w, h);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, DARK);
            double f = v(1) > 0 ? Math.clamp((double) v(0) / v(1), 0.0, 1.0) : 0;
            int fill = (int) Math.round((h - 2) * f);
            if (fill > 0) g.fillGradient(x + 2, y + h - 1 - fill,
                    x + w - 2, y + h - 1, CYAN, 0xFF167DAB);
            for (int i = 1; i < 10; i++) {
                int sy = y + i * h / 10;
                g.fill(x + 1, sy, x + w - 1, sy + 1, 0x88081923);
            }
            power.drawButtons(g, 0, 0, mx, my);
            power.drawGaugeOffOverlay(g, font, 0, 0);
            if (GuiBigSC.isOver(x, y, w, h, mx, my))
                hover = v(0) + " / " + v(1) + " EU";
            if (GuiBigSC.isOver(x, SCMenuLayout.GAUGE_Y,
                    SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, mx, my))
                hover = on(2) ? "Отключить питание" : "Включить питание";
            if (GuiBigSC.isOver(x + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, mx, my))
                hover = "Красный камень · " + switch ((int) v(3)) {
                    case 1 -> "Есть сигнал";
                    case 2 -> "Нет сигнала";
                    default -> "Игнорировать";
                };
        }

        @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
            mx = mouseX - leftPos;
            my = mouseY - topPos;
            hover = null;
            actions.clear();
            GuiBigSC.window(g, leftPos, topPos, true, 4);
            g.pose().pushPose();
            try {
                g.pose().translate(leftPos, topPos, 0);
                // GuiBigSC supplied with the project has no screen() or pockets().
                int x = SCMenuLayout.SCREEN_X, y = SCMenuLayout.SCREEN_Y;
                int w = SCMenuLayout.SCREEN_W, h = SCMenuLayout.SCREEN_H;
                GuiBigSC.frame(g, x, y, w, h);
                g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, DARK, 0xFF103442);
                for (int i = 3; i < h - 1; i += 4)
                    g.fill(x + 1, y + i, x + w - 1, y + i + 1, 0x123DEAFF);
                for (int i = 0; i < menu.slots.size() - 40; i++) {
                    Slot s = menu.slots.get(i);
                    GuiBigSC.pocket(g, s.x, s.y);
                }
                panel(g);
                if (power != null) drawPower(g);
                for (Action a : actions) {
                    boolean hot = a.hit(mx, my);
                    int c = !a.enabled ? DIM : hot ? GOLD : a.active ? GREEN : CYAN;
                    g.fill(a.x, a.y, a.x + a.w, a.y + a.h, c);
                    g.fill(a.x + 1, a.y + 1, a.x + a.w - 1, a.y + a.h - 1,
                            hot && a.enabled ? 0xFF215366 : DARK);
                    String s = font.plainSubstrByWidth(a.text, a.w - 4);
                    g.drawString(font, s, a.x + (a.w - font.width(s)) / 2, a.y + 3, c, false);
                    if (hot) hover = a.tip;
                }
            } finally {
                g.pose().popPose();
            }
        }

        @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
            text(g, 7, 6, imageWidth - 14, title.getString(), CYAN);
            GuiBigSC.labels(g, font, null, playerInventoryTitle);
        }

        @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
            super.render(g, mouseX, mouseY, partial);
            renderTooltip(g, mouseX, mouseY);
            if (hover != null && hoveredSlot == null)
                g.renderTooltip(font, Component.literal(hover), mouseX, mouseY);
        }

        @Override public boolean mouseClicked(double x, double y, int button) {
            double rx = x - leftPos, ry = y - topPos;
            if (button == 0) {
                if (power != null) {
                    // Phase5 expects an explicit redstone mode, not a zero argument.
                    if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                            10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                        send(SCMenuLayout.BTN_REDSTONE, (int) ((v(3) + 1) % 3));
                        return true;
                    }
                    if (power.mouseClicked(x, y, button, leftPos, topPos,
                            menu.containerId, menu.getMenuBlockPos())) return true;
                }
                for (Action a : actions) if (a.hit(rx, ry)) {
                    if (a.enabled) send(a.id, a.arg);
                    return true;
                }
            }
            return super.mouseClicked(x, y, button);
        }
    }

    public static final class FieldGeneratorScreen extends Base<FieldGeneratorMenu> {
        public FieldGeneratorScreen(FieldGeneratorMenu menu, Inventory inv, Component title) {
            super(menu, inv, title, true);
        }
        @Override void panel(GuiGraphics g) {
            text(g, 12, 24, 132, (on(10) ? "Поле активно" : "Ожидание")
                    + " · " + v(11), on(10) ? GREEN : DIM);
            button(12, 37, 62, "Режим " + v(4), "Режим поля", BTN_MODE, 0, true, true);
            adjust(g, 78, 37, 62, 5, BTN_RANGE);
            toggle(12, 53, 62, "Мобы", BTN_MOB, 6);
            toggle(78, 53, 62, "Снаряды", BTN_PROJECTILE, 7);
            toggle(12, 69, 62, "Взрывы", BTN_EXPLOSION, 8);
            toggle(78, 69, 62, "Радиация", BTN_RADIATION, 9);
        }
    }

    public static final class ReplicatorScreen extends Base<ReplicatorMenu> {
        public ReplicatorScreen(ReplicatorMenu menu, Inventory inv, Component title) {
            super(menu, inv, title, true);
        }
        @Override void panel(GuiGraphics g) {
            boolean idle = !on(9) && !on(10);
            text(g, 15, 25, 105, on(9) ? "Сканирование" :
                    on(10) ? "Репликация" : "Ожидание", idle ? DIM : GREEN);
            tank(g, 123, 24, 16, 57, 0, "Материя");
            button(72, 38, 47, "Скан", "Сканировать", BTN_SCAN, 0, on(9), idle);
            button(72, 53, 47, "Мод " + v(4), "Режим репликации",
                    BTN_MODE, (int) ((v(4) + 1) % 3), true, true);
            button(72, 68, 13, "<", "Предыдущий образец", BTN_PREV, 0, false, idle && v(5) > 0);
            button(106, 68, 13, ">", "Следующий образец", BTN_NEXT, 0, false, idle && v(5) > 0);
            text(g, 87, 71, 18, v(6) < 0 ? "-" : Long.toString(v(6) + 1), CYAN);
            bar(g, 15, 85, 124, 6, v(7), v(8), CYAN);
        }
    }

    public static final class FarmScreen extends Base<FarmMenu> {
        public FarmScreen(FarmMenu menu, Inventory inv, Component title) {
            super(menu, inv, title, false);
        }
        @Override void panel(GuiGraphics g) {
            text(g, 15, 25, 108, "Тип " + v(0) + " · " + v(4), CYAN);
            tank(g, 126, 28, 14, 56, 0, "Вода");
            button(72, 38, 50, "Мод " + v(1), "Режим фермы",
                    BTN_MODE, (int) ((v(1) + 1) % 3), true, true);
            adjust(g, 72, 54, 50, 2, BTN_LIMIT);
            toggle(72, 70, 50, "Откорм", BTN_FATTEN, 3);
        }
    }

    public static final class QuarryScreen extends Base<QuarryMenu> {
        public QuarryScreen(QuarryMenu menu, Inventory inv, Component title) {
            super(menu, inv, title, false);
        }
        @Override void panel(GuiGraphics g) {
            tank(g, 147, 25, 19, 58, 0, "Насос");
            tank(g, 170, 25, 19, 58, 1, "Промывка");
            text(g, 15, 67, 125, (on(0) ? "EXO " : "") + "Y " + v(3)
                    + " · " + v(4), on(2) ? GOLD : CYAN);
            button(15, 76, 80, on(2) ? "Готово" : on(1) ? "Стоп" : "Запуск",
                    "Управление карьером", BTN_RUN, 0, on(1), !on(2));
        }
    }
}
