package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.Phase7MenusSC;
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
import static com.sc.menu.Phase7MenusSC.*;

public final class Phase7ScreensSC {
    private Phase7ScreensSC() {}

    private static final int CYAN = 0xFF61EDFF, GREEN = 0xFF68FFAC;
    private static final int DIM = 0xFF789DAA, GOLD = 0xFFFFCF68;
    private static final int DARK = 0xFF081923, RED = 0xFFFF697D;

    private record Action(int x, int y, int w, int id, String label,
                          String tip, int color, boolean enabled) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, 13, mx, my);
        }
    }

    private abstract static class Base<M extends Phase7MenusSC.Base<?>>
            extends AbstractContainerScreen<M> {
        final List<Action> actions = new ArrayList<>();
        final GuiPowerSC power;
        final List<Component> hover = new ArrayList<>();
        int mx, my;

        Base(M menu, Inventory inv, Component title) {
            super(menu, inv, title);
            imageWidth = SCMenuLayout.W;
            imageHeight = SCMenuLayout.H;
            power = new GuiPowerSC(new GuiPowerSC.PowerView() {
                public boolean isPowerOn() { return on(2); }
                public int getRedstoneMode() { return (int) v(3); }
                public Tier inputTier() { return Tier.LV; }
                public Tier lineTier() { return null; }
                public boolean acceptsAnyVoltage() { return false; }
            });
        }

        final long v(int i) { return menu.value(i); }
        final boolean on(int i) { return v(i) != 0; }
        abstract void panel(GuiGraphics g);

        final void send(int id, int arg) {
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
        }

        final void tip(String s) {
            hover.clear();
            hover.add(Component.literal(s));
        }

        final void text(GuiGraphics g, int x, int y, int w, String s, int color) {
            g.drawString(font, font.plainSubstrByWidth(s, Math.max(0, w)),
                    x, y, color, false);
        }

        final void button(int x, int y, int w, int id, String label,
                          String tooltip, int color, boolean enabled) {
            actions.add(new Action(x, y, w, id, label, tooltip, color, enabled));
        }

        final void tank(GuiGraphics g, int x, int y, int h, int index,
                        String label, int capacity) {
            FluidStack fluid = menu.fluidAt(index).copy();
            GuiTankGaugeSC.drawCompact(g, x, y, 16, h, fluid, capacity, false);
            g.drawCenteredString(font, label, x + 8, y + h + 1, CYAN);
            if (GuiBigSC.isOver(x, y, 16, h + 10, mx, my)) {
                String name = fluid.isEmpty() ? label : fluid.getHoverName().getString();
                tip(name + " · " + fluid.getAmount() + " / " + capacity + " mB");
            }
        }

        final void progress(GuiGraphics g, int x, int y, int w) {
            double f = v(5) > 0 ? Math.clamp((double) v(4) / v(5), 0.0, 1.0) : 0;
            int n = (int) Math.round((w - 2) * f);
            g.fill(x, y, x + w, y + 6, 0xFF284652);
            g.fill(x + 1, y + 1, x + w - 1, y + 5, DARK);
            if (n > 0) g.fillGradient(x + 1, y + 1, x + 1 + n, y + 5, GREEN, CYAN);
            if (GuiBigSC.isOver(x, y, w, 6, mx, my))
                tip("Прогресс · " + v(4) + " / " + v(5) + " (" + (int) (f * 100) + "%)");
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
            if (GuiBigSC.isOver(x, y, w, h, mx, my)) tip(v(0) + " / " + v(1) + " EU");
            if (GuiBigSC.isOver(x, SCMenuLayout.GAUGE_Y,
                    SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, mx, my))
                tip(on(2) ? "Отключить питание" : "Включить питание");
            if (GuiBigSC.isOver(x + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, mx, my))
                tip("Красный камень · " + switch ((int) v(3)) {
                    case 1 -> "Есть сигнал";
                    case 2 -> "Нет сигнала";
                    default -> "Игнорировать";
                });
        }

        @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
            mx = mouseX - leftPos;
            my = mouseY - topPos;
            hover.clear();
            actions.clear();
            GuiBigSC.window(g, leftPos, topPos, true, 4);
            g.pose().pushPose();
            try {
                g.pose().translate(leftPos, topPos, 0);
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
                drawPower(g);
                for (Action a : actions) {
                    boolean hot = a.hit(mx, my);
                    int c = !a.enabled ? DIM : hot ? GOLD : a.color;
                    g.fill(a.x, a.y, a.x + a.w, a.y + 13, c);
                    g.fill(a.x + 1, a.y + 1, a.x + a.w - 1, a.y + 12,
                            hot && a.enabled ? 0xFF215366 : DARK);
                    String s = font.plainSubstrByWidth(a.label, a.w - 4);
                    g.drawString(font, s, a.x + (a.w - font.width(s)) / 2, a.y + 3, c, false);
                    if (hot) tip(a.tip);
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
            if (!hover.isEmpty() && hoveredSlot == null)
                g.renderComponentTooltip(font, hover, mouseX, mouseY);
        }

        @Override public boolean mouseClicked(double x, double y, int button) {
            double rx = x - leftPos, ry = y - topPos;
            if (button == 0) {
                if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                        10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                    send(SCMenuLayout.BTN_REDSTONE, (int) ((v(3) + 1) % 3));
                    return true;
                }
                if (power.mouseClicked(x, y, button, leftPos, topPos,
                        menu.containerId, menu.getMenuBlockPos())) return true;
                for (Action a : actions) if (a.hit(rx, ry)) {
                    if (a.enabled) send(a.id, 0);
                    return true;
                }
            }
            return super.mouseClicked(x, y, button);
        }
    }

    public static final class ArmorStationScreen extends Base<Phase7MenusSC.ArmorStationMenu> {
        private static final String[] GAS = {"He", "O2", "H2", "D2O", "D2", "Kr", "G7", "G8"};
        public ArmorStationScreen(Phase7MenusSC.ArmorStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
        }

        @Override void panel(GuiGraphics g) {
            for (int i = 0; i < 4; i++) {
                int x = 56 + i * 22;
                int index = menu.fluidAt(i).isEmpty() && !menu.fluidAt(i + 4).isEmpty() ? i + 4 : i;
                tank(g, x, 24, 33, index, GAS[index], 16_000);
                if (GuiBigSC.isOver(x, 24, 16, 43, mx, my)) {
                    tip("Газы костюма");
                    for (int j = 0; j < 8; j++) {
                        FluidStack f = menu.fluidAt(j).copy();
                        String name = f.isEmpty() ? GAS[j] : f.getHoverName().getString();
                        hover.add(Component.literal(name + " · " + f.getAmount() + " / 16000 mB"));
                    }
                }
            }
            button(53, 73, 88, BTN_INSTALL_CHIP, "Установить чип",
                    "Установить чип в броню", CYAN, true);
        }
    }

    public static final class SingularStationScreen extends Base<Phase7MenusSC.SingularStationMenu> {
        private static final String[] GAS = {"SM", "He", "D2", "Kr"};
        public SingularStationScreen(Phase7MenusSC.SingularStationMenu menu, Inventory inv, Component title) {
            super(menu, inv, title);
        }

        @Override void panel(GuiGraphics g) {
            for (int i = 0; i < 4; i++)
                tank(g, 12 + i * 20, 23, 22, i, GAS[i], 32_000);
            boolean busy = on(6);
            text(g, 94, 24, 48, "Стаб " + v(7) + "/4", v(7) >= 4 ? GREEN : GOLD);
            g.fill(94, 36, 141, 48, on(8) ? 0xFF164B42 : 0xFF492536);
            text(g, 96, 38, 43, on(8) ? "Рез. +" : "Рез. −", on(8) ? GREEN : RED);
            if (GuiBigSC.isOver(94, 36, 47, 12, mx, my))
                tip(on(8) ? "Резонанс реактора активен" : "Нет резонанса реактора");
            progress(g, 12, 57, 129);
            button(12, 65, 64, BTN_CONVERT, "Экзо -> Синг.", "Преобразовать Экзо в Синг.", CYAN, !busy);
            button(78, 65, 63, BTN_MODERNISE, "Модернизация", "Модернизация", GREEN, !busy);
            button(43, 80, 68, BTN_CANCEL, "Отмена 50%", "Отмена с возвратом 50%", RED, busy);
        }
    }
}
