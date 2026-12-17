package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.Phase7MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * № 42. Станция обслуживания брони, MV.
 * Вариант 2. Голограмма бойца с газовыми магистралями.
 */
public class ArmorStationViewSC
        extends AbstractContainerScreen<Phase7MenusSC.ArmorStationMenu> {

    private static final String[] GAS = {
            "He", "O2", "H2", "Ar", "Kr", "D2O", "D2", "СМ"
    };

    private static final String[] GAS_NAMES = {
            "Гелий", "Кислород", "Водород", "Аргон",
            "Криптон", "Тяжёлая вода", "Дейтерий", "СМ"
    };

    private static final String[] ARMOR_NAMES = {
            "Шлем", "Нагрудник", "Поножи", "Ботинки"
    };

    private static final int CAPACITY = 16_000;
    private static final int TANK_X = 122, TANK_Y = 26;
    private static final int TANK_W = 16, TANK_H = 32;
    private static final int TANK_STEP_X = 22, TANK_STEP_Y = 44;

    private static final int INSTALL_X = 12, INSTALL_Y = 97;
    private static final int INSTALL_W = 38, INSTALL_H = 13;

    private static final int CYAN = 0xFF72EFFF;
    private static final int GREEN = 0xFF66FFBC;
    private static final int DIM = 0xFF397E96;
    private static final int DARK = 0xFF0A2635;

    private final GuiPowerSC powerWidget;

    public ArmorStationViewSC(
            Phase7MenusSC.ArmorStationMenu menu,
            Inventory inv,
            Component title
    ) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;

        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0L; }
            @Override public int getRedstoneMode() {
                return (int) Math.clamp(menu.value(3), 0L, 2L);
            }
            @Override public Tier inputTier() { return Tier.MV; }
            @Override public Tier lineTier() { return null; }
            @Override public boolean acceptsAnyVoltage() { return false; }
        });
    }

    private boolean powerOn() {
        return menu.value(2) != 0L;
    }

    private static int tankX(int index) {
        return TANK_X + index % 4 * TANK_STEP_X;
    }

    private static int tankY(int index) {
        return TANK_Y + index / 4 * TANK_STEP_Y;
    }

    private static boolean overInstall(double mx, double my) {
        return GuiBigSC.isOver(INSTALL_X, INSTALL_Y, INSTALL_W, INSTALL_H, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        double mx = mouseX - x;
        double my = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.MV);

        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);

        TextFitSC.drawCentered(g, font, "Броня", x + 30, y + 20, 36, GuiHoloSC.LABEL);
        TextFitSC.drawCentered(g, font, "Чип", x + 30, y + 64, 36, GuiHoloSC.LABEL);

        for (int i = 0; i < 6; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }

        g.fill(x + 51, y + 24, x + 52, y + 111, 0xFF194254);
        drawInstallButton(g, x + INSTALL_X, y + INSTALL_Y, overInstall(mx, my));

        LVMachineViewHelperSC.drawCard(g, x + 54, y + 24, 63, 88);

        for (int i = 0; i < 8; i++) {
            int tx = x + tankX(i);
            int ty = y + tankY(i);
            FluidStack fluid = menu.fluidAt(i).copy();

            GuiTankGaugeSC.drawCompact(g, tx, ty, TANK_W, TANK_H, fluid, CAPACITY, false);
            TextFitSC.drawCentered(g, font, GAS[i], tx + 8, ty + 33, 20,
                    fluid.isEmpty() ? GuiHoloSC.LABEL : CYAN);
        }

        drawManifold(g, x, y, anim);
        drawSoldier(g, x + 82, y + 29, anim);
    }

    private void drawInstallButton(GuiGraphics g, int x, int y, boolean hot) {
        boolean ready = menu.getSlot(4).hasItem();
        int border = hot ? CYAN : ready ? 0xFF47BE94 : 0xFF28586E;
        int bg = hot ? 0xFF164659 : ready ? 0xFF103A32 : 0xFF0A1B27;

        g.fill(x, y, x + INSTALL_W, y + INSTALL_H, border);
        g.fill(x + 1, y + 1, x + INSTALL_W - 1, y + INSTALL_H - 1, bg);
        TextFitSC.drawCentered(g, font, "Установить", x + INSTALL_W / 2,
                y + 3, INSTALL_W - 2, hot ? 0xFFFFFFFF : ready ? GREEN : CYAN);
    }

    private void drawManifold(GuiGraphics g, int x, int y, float anim) {
        int bus = x + 112;
        boolean supplied = false;

        for (int i = 0; i < 8; i++) {
            int tx = x + tankX(i) + 8;
            int ty = y + tankY(i) - 2;
            boolean live = powerOn() && !menu.fluidAt(i).isEmpty();
            supplied |= live;

            g.fill(bus, ty, tx + 1, ty + 1, live ? 0xFF258FA5 : 0xFF1D495A);
            g.fill(tx, ty, tx + 1, ty + 2, live ? CYAN : DIM);

            if (live) {
                int p = (int) (anim * 1.6F + i * 7) % (tx - bus);
                g.fill(tx - p - 1, ty, tx - p + 1, ty + 1, 0xFFB8FAFF);
            }
        }

        g.fill(bus, y + 24, bus + 1, y + 99, supplied ? 0xFF32ACBD : 0xFF205064);
        int[] ports = {36, 54, 80, 98};
        int[] ends = {92, 102, 95, 96};

        for (int i = 0; i < 4; i++) {
            int py = y + ports[i];
            int end = x + ends[i];
            boolean live = supplied && menu.getSlot(i).hasItem();
            g.fill(end, py, bus + 1, py + 1, live ? CYAN : DIM);
            g.fill(bus - 1, py - 1, bus + 2, py + 2, live ? GREEN : DIM);

            if (live) {
                int p = (int) (anim * 1.3F + i * 4) % (bus - end);
                g.fill(bus - p - 1, py - 1, bus - p + 1, py + 2, 0xFFA8FFFF);
            }
        }
    }

    private static void plate(GuiGraphics g, int x, int y, int w, int h, boolean fitted) {
        int edge = fitted ? GREEN : DIM;
        int body = fitted ? 0xFF167978 : DARK;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, fitted ? 0x335AFFD6 : 0x1838CFFF);
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, body);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, fitted ? CYAN : 0xFF285C72);
    }

    private void drawSoldier(GuiGraphics g, int cx, int y, float anim) {
        boolean helmet = menu.getSlot(0).hasItem();
        boolean chest = menu.getSlot(1).hasItem();
        boolean legs = menu.getSlot(2).hasItem();
        boolean boots = menu.getSlot(3).hasItem();

        // Голографическая проекционная платформа.
        g.fill(cx - 22, y + 75, cx + 23, y + 77, 0xFF16475B);
        g.fill(cx - 17, y + 77, cx + 18, y + 79, 0xFF287A91);
        g.fill(cx - 13, y + 76, cx + 14, y + 77, CYAN);

        // Шлем, забрало и шейное соединение.
        plate(g, cx - 7, y, 14, 3, helmet);
        plate(g, cx - 9, y + 2, 18, 12, helmet);
        g.fill(cx - 7, y + 5, cx + 7, y + 9, 0xFF061B29);
        g.fill(cx - 6, y + 6, cx + 6, y + 8, helmet ? 0xFFC0FFFF : DIM);
        plate(g, cx - 5, y + 12, 10, 4, helmet);
        g.fill(cx - 4, y + 16, cx + 4, y + 18, DIM);

        // Нагрудник и энергетическое ядро.
        plate(g, cx - 11, y + 18, 22, 16, chest);
        plate(g, cx - 9, y + 34, 18, 6, chest);
        g.fill(cx - 4, y + 22, cx + 4, y + 30, 0xFF082934);
        g.fill(cx - 2, y + 24, cx + 2, y + 28, chest ? GREEN : DIM);

        for (int side : new int[]{-1, 1}) {
            int arm = side < 0 ? cx - 20 : cx + 12;
            int leg = side < 0 ? cx - 11 : cx + 2;
            int foot = side < 0 ? cx - 14 : cx + 2;

            plate(g, arm, y + 18, 8, 10, chest);
            plate(g, arm + 1, y + 29, 6, 9, chest);
            plate(g, arm, y + 39, 8, 9, chest);

            plate(g, leg, y + 44, 9, 11, legs);
            plate(g, leg + 1, y + 56, 7, 9, legs);
            plate(g, foot, y + 66, 12, 8, boots);
        }

        plate(g, cx - 11, y + 41, 22, 4, legs);

        for (int row = 2; row < 74; row += 4)
            g.fill(cx - 21, y + row, cx + 21, y + row + 1, 0x18030E18);

        if (powerOn()) {
            int scan = (int) (anim * 0.9F) % 74;
            g.fill(cx - 23, y + scan, cx + 24, y + scan + 2, 0x3852EFFF);
            g.fill(cx - 21, y + scan, cx + 22, y + scan + 1, 0x887BFFFF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labels(g, font,
                Component.translatableWithFallback("sc.gui.upgrades", "Улучшения"),
                playerInventoryTitle);
        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, 6, 4);
        if (!upg[0].isEmpty())
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        if (hoveredSlot != null) {
            renderTooltip(g, mouseX, mouseY);
            return;
        }

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;
        List<Component> powerTip = powerWidget.tooltip(mx, my);

        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            g.renderTooltip(font, Component.literal(
                    "Энергия: " + menu.value(0) + " / " + menu.value(1) + " EU"), mouseX, mouseY);
            return;
        }

        for (int i = 0; i < 8; i++) {
            if (!GuiBigSC.isOver(tankX(i), tankY(i), TANK_W, TANK_H + 10, mx, my)) continue;
            FluidStack fluid = menu.fluidAt(i).copy();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(GAS_NAMES[i] + " (" + GAS[i] + ")")
                    .withStyle(ChatFormatting.AQUA));
            String amount = String.format(Locale.ROOT, "%,d", fluid.getAmount()).replace(',', ' ');
            lines.add(Component.literal(amount + " mB / 16 000 mB"));
            if (fluid.isEmpty()) lines.add(Component.literal("Пусто").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        if (overInstall(mx, my)) {
            g.renderTooltip(font, Component.literal("Установить чип в броню"), mouseX, mouseY);
        } else if (GuiBigSC.isOver(54, 24, 63, 88, mx, my)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Состояние брони").withStyle(ChatFormatting.AQUA));
            for (int i = 0; i < 4; i++) {
                boolean fitted = menu.getSlot(i).hasItem();
                lines.add(Component.literal(ARMOR_NAMES[i] + (fitted ? ": установлено" : ": пусто"))
                        .withStyle(fitted ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            double mx = mouseX - leftPos;
            double my = mouseY - topPos;
            int id = -1;

            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, mx, my)) {
                id = SCMenuLayout.BTN_REDSTONE;
            } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.GAUGE_Y,
                    SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, mx, my)) {
                id = SCMenuLayout.BTN_POWER;
            } else if (overInstall(mx, my)) {
                id = Phase7MenusSC.BTN_INSTALL_CHIP;
            }

            if (id >= 0) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, 0);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
