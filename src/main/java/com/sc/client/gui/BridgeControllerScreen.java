package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeCoreSC;
import com.sc.bridge.BridgeItemsAndMenuSC;
import com.sc.bridge.BridgeItemsAndMenuSC.BridgeControllerMenu;
import com.sc.client.render.FactoryHighlightRendererSC;
import com.sc.energy.Tier;
import com.sc.init.SCContent5;
import com.sc.init.SCContent8;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * #11 Ground Bridge (5x5) & #12 Space Bridge (7x7) — GUI Variant 1 ("Пульт Звёздных Врат с вкладками"):
 * - Wide 316x264 console in classic 1.7.10 dark-green / emerald palette.
 * - 3 tabs: "Портал" | "Газы и Энергия" | "Схема кольца".
 * - Tab 0 ("Портал"): 2.5D emerald ring visualizer, Calibrate/Open/Close controls, Target X/Y/Z
 *   & Dimension selectors, jump EU/gas cost readout, 6 compact vertical gas gauges with full Russian
 *   tooltips, and Coordinator / Link Module slots with holographic icon ghosts.
 * - Tab 1 ("Газы и Энергия"): full Russian gas tank table with 2-click safe drain (X) and capacitor/port summary.
 * - Tab 2 ("Схема кольца"): frontal 5x5 / 7x7 ring blueprint with real block icons, module LEDs,
 *   Russian error diagnostics, and "Подсветить в мире".
 * Pure GuiGraphics, batched g.drawManaged(), shader-safe, 100% Russian.
 */
public final class BridgeControllerScreen extends AbstractContainerScreen<BridgeControllerMenu> {

    private static final ResourceLocation TEX_RING_ON =
            SiliconAgeMod.id("textures/gui/scenes/bridge_ring_on.png");
    private static final ResourceLocation TEX_RING_OFF =
            SiliconAgeMod.id("textures/gui/scenes/bridge_ring_off.png");

    private static final int SX = SCMenuLayout.Q_SCREEN_X;        // 8
    private static final int SY = SCMenuLayout.Q_SCREEN_Y;        // 34
    private static final int SW = SCMenuLayout.Q_SCREEN_W;        // 268
    private static final int SH = SCMenuLayout.Q_SCREEN_H_SHORT;  // 136
    private static final int TAB_Y = SCMenuLayout.Q_TAB_Y;        // 20
    private static final int TAB_H = SCMenuLayout.Q_TAB_H;        // 14
    private static final int POWER_DX = SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X; // 68

    // 1.7.10 Emerald / Dark-Green palette
    private static final int EMERALD = 0xFF2EE87A;
    private static final int EMERALD_SOFT = 0xFF66F0A0;
    private static final int EMERALD_DIM = 0xFF1D6E42;
    private static final int EMERALD_DARK = 0xFF0E2B1E;
    private static final int SOFT_AMBER = 0xFFE6B44C;
    private static final int SOFT_RED = 0xFFE2646C;
    private static final int TEXT_MAIN = 0xFFE6F6EC;
    private static final int TEXT_DIM = 0xFF84A896;
    private static final int PANEL_DARK = 0xFF071510;
    private static final int CARD_BG = 0xFF0B1E17;
    private static final int CARD_BORDER = 0xFF23523C;
    private static final int BTN_BG = 0xFF102A20;
    private static final int BTN_HOVER = 0xFF194533;
    private static final int BTN_DISABLED = 0xFF0A1712;

    private static final String[] TABS = {"Портал", "Газы и Энергия", "Схема кольца"};
    private static final String[] GAS_SHORT = {"He", "Ar", "Kr", "D", "D2", "SM"};
    private static final String[] GAS_RU = {
            "Жидкий гелий", "Аргон", "Криптон",
            "Дейтерий", "Тяжёлая вода", "Сингулярная материя"
    };
    private static final int[] GAS_COLORS = {
            0xFF56D8F0, 0xFF9C7CF0, 0xFF42E696,
            0xFFE8A642, 0xFF4A9CE8, 0xFFD94CF0
    };
    private static final String[] DIM_NAMES = {
            "Верхний мир", "Незер", "Край", "Подложка"
    };

    private final GuiPowerSC power;
    private final GuiBigSC.ClearArmState clearArm = new GuiBigSC.ClearArmState();
    private final ItemStack ghostCoord = new ItemStack(SCContent8.COORDINATOR.get());
    private final ItemStack ghostMod = new ItemStack(SCContent8.BRIDGE_LINK_MODULE.get());
    private final ItemStack iconCoil = new ItemStack(SCContent5.GRAVITY_COIL.get());
    private final ItemStack iconCtrl = new ItemStack(SCContent8.BRIDGE_CONTROLLER.get());
    private final ItemStack iconFocuser = new ItemStack(SCContent8.BRIDGE_FOCUSER.get());
    private final ItemStack iconEPort = new ItemStack(SCContent8.BRIDGE_ENERGY_PORT.get());
    private final ItemStack iconGPort = new ItemStack(SCContent8.BRIDGE_GAS_PORT.get());

    private int activeTab = 0;

    public BridgeControllerScreen(BridgeControllerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.QW;  // 316
        imageHeight = SCMenuLayout.QH; // 264
        power = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0; }
            @Override public int getRedstoneMode() { return (int) menu.value(3); }
            @Override public Tier inputTier() { return Tier.SV; }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return true; }
        });
    }

    // ------------------------------------------------------------------ Synced Accessors

    private long energy() { return menu.value(0); }
    private long maxEnergy() { return Math.max(1L, menu.value(1)); }
    private boolean isCalibrated() { return menu.value(4) != 0; }
    private boolean isOpen() { return menu.value(5) != 0; }
    private int lifeTicks() { return (int) menu.value(6); }
    private int coolTicks() { return (int) menu.value(7); }
    private boolean isValid() { return menu.value(8) != 0; }
    private boolean isSpace() { return menu.value(9) == BridgeCoreSC.SPACE; }
    private int ringSize() { return menu.value(10) == BridgeCoreSC.SPACE_RING ? 7 : 5; }
    private Direction.Axis ringAxis() { return menu.value(11) == 1 ? Direction.Axis.Z : Direction.Axis.X; }
    private int capsCount() { return (int) menu.value(12); }
    private int gasPorts() { return Math.max(1, (int) menu.value(13)); }
    private int stabilisers() { return (int) menu.value(14); }
    private int flags() { return (int) menu.value(15); }
    private boolean hasNav() { return (flags() & 1) != 0; }
    private boolean hasMass() { return (flags() & 2) != 0; }
    private boolean hasCooler() { return (flags() & 4) != 0; }
    private boolean hasShield() { return (flags() & 8) != 0; }
    private boolean hasTarget() { return (flags() & 16) != 0; }
    private int dimIdx() { return (flags() >> 5) & 7; }
    private int probIdx() { return (flags() >> 8) & 15; }
    private int targetX() { return (int) menu.value(16); }
    private int targetY() { return (int) menu.value(17); }
    private int targetZ() { return (int) menu.value(18); }
    private long estEuCost() { return menu.value(19); }

    private int tankCap(int i) {
        return BridgeCoreSC.tankCapacity(i, gasPorts());
    }

    // ------------------------------------------------------------------ Rendering

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        drawWideWindow(g, x, y);
        drawTabs(g, x, y, rx, ry);
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        if (activeTab == 0) {
            renderPortalTab(g, x, y, rx, ry, anim);
        } else if (activeTab == 1) {
            renderGasEnergyTab(g, x, y, rx, ry);
        } else {
            renderBlueprintTab(g, x, y, rx, ry);
        }

        drawFooterStatusCard(g, x, y);

        float frac = (float) Math.clamp((double) energy() / maxEnergy(), 0.0D, 1.0D);
        GuiEnergyGaugeSC.draw(g,
                x + SCMenuLayout.Q_GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.Q_GAUGE_H, frac);
        power.drawButtons(g, x + POWER_DX, y, mouseX, mouseY);
        power.drawGaugeOffOverlay(g, font, x + POWER_DX, y);
    }

    private void drawWideWindow(GuiGraphics g, int x, int y) {
        int w = imageWidth;
        int h = imageHeight;
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, 0xFF19231E);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB5C4BC);
            g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xFFE6F2EC);
            g.fill(x + 1, y + 1, x + 2, y + h - 2, 0xFFDBEAE2);
            g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF5F7067);
            g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF687970);
            g.fill(x + 4, y + 4, x + w - 4, y + 16, 0xFF1B2B23);
            g.fill(x + 4, y + 16, x + w - 4, y + 17, 0xFFEAF5EE);

            int sep = SCMenuLayout.Q_SEPARATOR_Y;
            g.fill(x + 7, y + sep, x + w - 7, y + sep + 1, 0xFF4F6258);
            g.fill(x + 7, y + sep + 1, x + w - 7, y + sep + 2, 0xFFE8F4ED);

            // 9x4 player inventory slots (9, 182 / 240)
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    pocket(g, x + 9 + c * 18, y + 182 + r * 18);
                }
            }
            for (int c = 0; c < 9; c++) {
                pocket(g, x + 9 + c * 18, y + 240);
            }

            // Upgrades 2x2 card (181..230, 181..256)
            g.fill(x + 181, y + 181, x + 230, y + 256, 0xFF3A5246);
            g.fill(x + 182, y + 182, x + 229, y + 255, 0xFF102019);
            g.fill(x + 183, y + 183, x + 228, y + 193, 0xFF183126);
            for (int i = 0; i < 4; i++) {
                pocket(g, x + 187 + (i % 2) * 20, y + 196 + (i / 2) * 20);
            }

            // Bottom-right Bridge Status card (234..309, 181..256)
            g.fill(x + 234, y + 181, x + 309, y + 256, 0xFF3A5246);
            g.fill(x + 235, y + 182, x + 308, y + 255, 0xFF102019);
            g.fill(x + 236, y + 183, x + 307, y + 193, 0xFF183126);
        });

        g.drawString(font, title, x + 9, y + 6, TEXT_MAIN, false);
        int bw = 24;
        int bx = x + w - 7 - bw;
        g.fill(bx, y + 5, bx + bw, y + 15, EMERALD_DIM);
        TextFitSC.drawCentered(g, font, "SV", bx + bw / 2, y + 6, bw - 2, 0xFFFFFFFF);
        g.drawString(font, "Инвентарь", x + 9, y + 174, 0xFF203028, false);
        TextFitSC.drawCentered(g, font, "Модули", x + 205, y + 184, 44, TEXT_MAIN);
    }

    private static void pocket(GuiGraphics g, int px, int py) {
        g.fill(px - 1, py - 1, px + 17, py + 17, 0xFF47574F);
        g.fill(px, py, px + 17, py + 17, 0xFFE4F0E9);
        g.fill(px, py, px + 16, py + 16, 0xFF83968C);
    }

    private void drawTabs(GuiGraphics g, int x, int y, int rx, int ry) {
        int count = TABS.length;
        for (int i = 0; i < count; i++) {
            int tx0 = SX + (SW * i) / count;
            int tx1 = SX + (SW * (i + 1)) / count - (i < count - 1 ? 2 : 0);
            int tw = tx1 - tx0;
            boolean sel = i == activeTab;
            boolean over = rx >= tx0 && rx < tx1 && ry >= TAB_Y && ry < TAB_Y + TAB_H;
            int brd = sel ? EMERALD : over ? 0xFF3E8C62 : 0xFF264536;
            int fill = sel ? EMERALD_DARK : over ? 0xFF143124 : 0xFF0A1A14;
            g.fill(x + tx0, y + TAB_Y, x + tx1, y + TAB_Y + TAB_H, brd);
            g.fill(x + tx0 + 1, y + TAB_Y + 1, x + tx1 - 1, y + TAB_Y + TAB_H - (sel ? 0 : 1), fill);
            TextFitSC.drawCentered(g, font, TABS[i], x + tx0 + tw / 2, y + TAB_Y + 3, tw - 4,
                    sel ? 0xFFFFFFFF : over ? TEXT_MAIN : TEXT_DIM);
        }
    }

    private void drawFooterStatusCard(GuiGraphics g, int x, int y) {
        TextFitSC.drawCentered(g, font, "Мост", x + 271, y + 184, 70, TEXT_MAIN);

        boolean valid = isValid();
        boolean open = isOpen();
        String ringTxt = valid ? (isSpace() ? "Косм. 7x7" : "Наз. 5x5") : "Нет кольца";
        g.fill(x + 239, y + 199, x + 243, y + 203, valid ? EMERALD : SOFT_RED);
        TextFitSC.draw(g, font, ringTxt, x + 246, y + 197, 60, valid ? EMERALD_SOFT : SOFT_RED);

        String calTxt = open ? ("Вихрь " + (lifeTicks() / 20) + "с")
                : coolTicks() > 0 ? ("Охл. " + (coolTicks() / 20) + "с")
                : isCalibrated() ? "Калибр. OK" : "Не калибр.";
        int calCol = open ? EMERALD : coolTicks() > 0 ? SOFT_AMBER : isCalibrated() ? EMERALD_SOFT : TEXT_DIM;
        g.fill(x + 239, y + 213, x + 243, y + 217, calCol);
        TextFitSC.draw(g, font, calTxt, x + 246, y + 211, 60, calCol);

        TextFitSC.draw(g, font, "Конд.: " + capsCount(), x + 239, y + 225, 67, TEXT_DIM);
        TextFitSC.draw(g, font, "Стаб.: " + stabilisers() + "/4", x + 239, y + 238, 67, TEXT_DIM);
    }

    // ------------------------------------------------------------------ Tab 0: Портал

    private void renderPortalTab(GuiGraphics g, int x, int y, int rx, int ry, float anim) {
        int c1x = x + SX + 4;   // 12, w=78 -> 90
        int c2x = x + SX + 86;  // 94, w=98 -> 192
        int c3x = x + SX + 188; // 196, w=76 -> 272
        int topY = y + SY + 4;  // 38, h=128 -> 166

        boolean valid = isValid();
        boolean cal = isCalibrated();
        boolean open = isOpen();
        int cool = coolTicks();

        g.drawManaged(() -> {
            // Card 1: 2.5D Stargate Ring & Portal Actions
            g.fill(c1x, topY, c1x + 78, topY + 128, open ? EMERALD : CARD_BORDER);
            g.fill(c1x + 1, topY + 1, c1x + 77, topY + 127, CARD_BG);

            // Card 2: Target Coordinates & Dimension
            g.fill(c2x, topY, c2x + 98, topY + 128, CARD_BORDER);
            g.fill(c2x + 1, topY + 1, c2x + 97, topY + 127, CARD_BG);

            // Card 3: 6 Compact Gases & Coordinator/Module Slots
            g.fill(c3x, topY, c3x + 76, topY + 128, CARD_BORDER);
            g.fill(c3x + 1, topY + 1, c3x + 75, topY + 127, CARD_BG);

            // Card 1 buttons: Calibrate (15..87, 125..140), Open (15..50, 144..161), Close (52..87, 144..161)
            drawBtnBg(g, c1x + 3, topY + 87, 72, 15, x, y, rx, ry, !cal && valid, EMERALD);
            drawBtnBg(g, c1x + 3, topY + 106, 35, 17, x, y, rx, ry, cal && !open && cool == 0 && valid, EMERALD);
            drawBtnBg(g, c1x + 40, topY + 106, 35, 17, x, y, rx, ry, open, SOFT_RED);

            // Card 2 buttons: Dimension cycle (98..188, 52..65)
            drawBtnBg(g, c2x + 4, topY + 14, 90, 13, x, y, rx, ry, isSpace(), EMERALD);
            // X / Y / Z rows: -/+ buttons at topY + 32, 48, 64
            for (int row = 0; row < 3; row++) {
                int ryRow = topY + 32 + row * 16;
                g.fill(c2x + 20, ryRow, c2x + 78, ryRow + 13, PANEL_DARK);
                drawBtnBg(g, c2x + 4, ryRow, 14, 13, x, y, rx, ry, true, EMERALD);
                drawBtnBg(g, c2x + 80, ryRow, 14, 13, x, y, rx, ry, true, EMERALD);
            }
            // "Сюда" & "Подсв." buttons (topY + 82, h = 14)
            drawBtnBg(g, c2x + 4, topY + 82, 43, 14, x, y, rx, ry, true, EMERALD);
            drawBtnBg(g, c2x + 51, topY + 82, 43, 14, x, y, rx, ry, true, EMERALD);

            // Card 3 divider & slot pockets
            g.fill(c3x + 3, topY + 89, c3x + 73, topY + 90, CARD_BORDER);
            pocket(g, x + BridgeControllerMenu.SLOT_COORD_X, y + BridgeControllerMenu.SLOT_ROW_Y);
            pocket(g, x + BridgeControllerMenu.SLOT_MOD_X, y + BridgeControllerMenu.SLOT_ROW_Y);
        });

        // 2.5D Emerald Ring Icon (66x66 inside Card 1)
        RenderSystem.enableBlend();
        g.blit(open ? TEX_RING_ON : TEX_RING_OFF, c1x + 6, topY + 3, 66, 66, 0, 0, 96, 96, 96, 96);
        if (open) {
            int pulseAlpha = 40 + (int) (35 * (0.5F + 0.5F * Math.sin(anim * 0.25F)));
            int glow = (pulseAlpha << 24) | 0x002EE87A;
            g.fill(c1x + 6, topY + 3, c1x + 72, topY + 4, glow);
            g.fill(c1x + 6, topY + 68, c1x + 72, topY + 69, glow);
        }
        RenderSystem.disableBlend();

        // Card 1 status line & button labels
        String status = open ? ("ВИХРЬ " + (lifeTicks() / 20) + "с")
                : cool > 0 ? ("ОХЛАЖД. " + (cool / 20) + "с")
                : !valid ? "НЕТ КОЛЬЦА"
                : cal ? "ГОТОВ" : "НЕ КАЛИБР.";
        int stCol = open ? EMERALD : cool > 0 ? SOFT_AMBER : valid ? EMERALD_SOFT : SOFT_RED;
        TextFitSC.drawCentered(g, font, status, c1x + 39, topY + 73, 72, stCol);

        TextFitSC.drawCentered(g, font, "Калибр.", c1x + 39, topY + 91, 68, (!cal && valid) ? TEXT_MAIN : TEXT_DIM);
        TextFitSC.drawCentered(g, font, "Откр.", c1x + 20, topY + 111, 32,
                (cal && !open && cool == 0 && valid) ? EMERALD_SOFT : TEXT_DIM);
        TextFitSC.drawCentered(g, font, "Закр.", c1x + 57, topY + 111, 32, open ? SOFT_RED : TEXT_DIM);

        // Card 2 labels & coordinates
        TextFitSC.drawCentered(g, font, "Цель телепорта", c2x + 49, topY + 3, 92, EMERALD_SOFT);
        int di = Math.clamp(dimIdx(), 0, DIM_NAMES.length - 1);
        TextFitSC.drawCentered(g, font, DIM_NAMES[di], c2x + 49, topY + 17, 86, isSpace() ? TEXT_MAIN : TEXT_DIM);

        String[] axes = {"X: " + targetX(), "Y: " + targetY(), "Z: " + targetZ()};
        for (int row = 0; row < 3; row++) {
            int ryRow = topY + 32 + row * 16;
            TextFitSC.drawCentered(g, font, "-", c2x + 11, ryRow + 3, 12, EMERALD_SOFT);
            TextFitSC.drawCentered(g, font, axes[row], c2x + 49, ryRow + 3, 56, hasTarget() ? TEXT_MAIN : TEXT_DIM);
            TextFitSC.drawCentered(g, font, "+", c2x + 87, ryRow + 3, 12, EMERALD_SOFT);
        }
        TextFitSC.drawCentered(g, font, "Сюда", c2x + 25, topY + 85, 40, TEXT_MAIN);
        TextFitSC.drawCentered(g, font, "Подсв.", c2x + 72, topY + 85, 40, EMERALD_SOFT);

        // Jump cost summary
        String costEu = "Пуск: " + formatEu(estEuCost()) + " EU";
        String costGas = isSpace() ? "Kr 100 | Ar 400 | D 250 | SM 100" : "Kr 50 | Ar 200 mB";
        TextFitSC.drawCentered(g, font, costEu, c2x + 49, topY + 102, 92, SOFT_AMBER);
        TextFitSC.drawCentered(g, font, costGas, c2x + 49, topY + 114, 92, TEXT_DIM);

        // Card 3: 6 compact gas gauges + holographic ghosts in Coordinator/Module slots
        TextFitSC.drawCentered(g, font, "Газы (6)", c3x + 38, topY + 3, 70, EMERALD_SOFT);
        for (int i = 0; i < 6; i++) {
            int gx = c3x + 3 + i * 12;
            FluidStack fs = menu.fluidAt(i).copy();
            int cap = Math.max(tankCap(i), fs.getAmount());
            GuiTankGaugeSC.drawCompact(g, gx, topY + 14, 10, 62, fs, cap, false);
            TextFitSC.drawCentered(g, font, GAS_SHORT[i], gx + 5, topY + 78, 12, TEXT_DIM);
        }
        TextFitSC.drawCentered(g, font, "Коорд. / Мод.", c3x + 38, topY + 91, 70, TEXT_DIM);

        if (!menu.slots.get(0).hasItem()) {
            drawGhostItem(g, ghostCoord, x + BridgeControllerMenu.SLOT_COORD_X, y + BridgeControllerMenu.SLOT_ROW_Y);
        }
        if (!menu.slots.get(1).hasItem()) {
            drawGhostItem(g, ghostMod, x + BridgeControllerMenu.SLOT_MOD_X, y + BridgeControllerMenu.SLOT_ROW_Y);
        }
    }

    private void drawGhostItem(GuiGraphics g, ItemStack stack, int px, int py) {
        g.renderFakeItem(stack, px, py);
        g.fill(px, py, px + 16, py + 16, 0x9912281F);
    }

    // ------------------------------------------------------------------ Tab 1: Газы и Энергия

    private void renderGasEnergyTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int leftX = x + SX + 4;   // 12, w = 184 -> 196
        int rightX = x + SX + 192; // 200, w = 72 -> 272
        int topY = y + SY + 4;    // 38, h = 128 -> 166

        g.drawManaged(() -> {
            g.fill(leftX, topY, leftX + 184, topY + 128, CARD_BORDER);
            g.fill(leftX + 1, topY + 1, leftX + 183, topY + 127, CARD_BG);

            g.fill(rightX, topY, rightX + 72, topY + 128, CARD_BORDER);
            g.fill(rightX + 1, topY + 1, rightX + 71, topY + 127, CARD_BG);

            for (int i = 0; i < 6; i++) {
                int rowY = topY + 5 + i * 20;
                FluidStack fs = menu.fluidAt(i).copy();
                int cap = Math.max(tankCap(i), fs.getAmount());
                float frac = cap > 0 ? Math.clamp((float) fs.getAmount() / cap, 0.0F, 1.0F) : 0.0F;

                g.fill(leftX + 4, rowY + 10, leftX + 162, rowY + 17, PANEL_DARK);
                int fw = Math.round(156 * frac);
                if (fw > 0) {
                    g.fill(leftX + 5, rowY + 11, leftX + 5 + fw, rowY + 16, GAS_COLORS[i]);
                }

                boolean armed = clearArm.isArmed(i);
                int bx = leftX + 166;
                int by = rowY + 3;
                boolean over = rx >= (bx - x) && rx < (bx - x + 13) && ry >= (by - y) && ry < (by - y + 13);
                g.fill(bx, by, bx + 13, by + 13, armed ? SOFT_RED : over ? 0xFF426B54 : CARD_BORDER);
                g.fill(bx + 1, by + 1, bx + 12, by + 12, armed ? 0xFF48181D : over ? BTN_HOVER : BTN_BG);
            }
        });

        for (int i = 0; i < 6; i++) {
            int rowY = topY + 5 + i * 20;
            FluidStack fs = menu.fluidAt(i).copy();
            int cap = Math.max(tankCap(i), fs.getAmount());
            TextFitSC.draw(g, font, GAS_RU[i], leftX + 5, rowY, 96, TEXT_MAIN);
            String amt = fs.getAmount() + "/" + cap + " мБ";
            TextFitSC.drawRight(g, font, amt, leftX + 162, rowY, 64, TEXT_DIM);
            TextFitSC.drawCentered(g, font, "X", leftX + 172, rowY + 6, 11,
                    clearArm.isArmed(i) ? 0xFFFFFFFF : fs.isEmpty() ? TEXT_DIM : SOFT_RED);
        }

        // Right summary card
        TextFitSC.drawCentered(g, font, "Энергия", rightX + 36, topY + 4, 66, EMERALD_SOFT);
        TextFitSC.drawCentered(g, font, formatEu(energy()), rightX + 36, topY + 16, 66, TEXT_MAIN);
        TextFitSC.drawCentered(g, font, "/ " + formatEu(maxEnergy()), rightX + 36, topY + 26, 66, TEXT_DIM);

        TextFitSC.draw(g, font, "Конд.: " + capsCount(), rightX + 5, topY + 42, 62, TEXT_MAIN);
        TextFitSC.draw(g, font, "Газ.порт: " + gasPorts(), rightX + 5, topY + 54, 62, TEXT_MAIN);
        TextFitSC.draw(g, font, "Удерж.:", rightX + 5, topY + 68, 62, TEXT_DIM);
        TextFitSC.draw(g, font, (isSpace() ? "20k" : "5k") + " EU/t", rightX + 5, topY + 79, 62, SOFT_AMBER);
        TextFitSC.draw(g, font, "Охлажд.:", rightX + 5, topY + 94, 62, TEXT_DIM);
        TextFitSC.draw(g, font, hasCooler() ? "3x (He)" : "1x баз.", rightX + 5, topY + 105, 62,
                hasCooler() ? EMERALD_SOFT : TEXT_DIM);
    }

    // ------------------------------------------------------------------ Tab 2: Схема кольца

    private void renderBlueprintTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int leftX = x + SX + 4;    // 12, w = 114 -> 126
        int rightX = x + SX + 122; // 130, w = 142 -> 272
        int topY = y + SY + 4;     // 38, h = 128 -> 166

        boolean valid = isValid();
        boolean space = isSpace();
        int n = ringSize();

        g.drawManaged(() -> {
            g.fill(leftX, topY, leftX + 114, topY + 128, CARD_BORDER);
            g.fill(leftX + 1, topY + 1, leftX + 113, topY + 127, CARD_BG);

            g.fill(rightX, topY, rightX + 142, topY + 128, CARD_BORDER);
            g.fill(rightX + 1, topY + 1, rightX + 141, topY + 127, CARD_BG);

            // Diagnostic status banner
            g.fill(rightX + 4, topY + 4, rightX + 138, topY + 20, valid ? EMERALD_DARK : 0xFF331418);

            // Highlight button at bottom of right card
            drawBtnBg(g, rightX + 6, topY + 108, 130, 15, x, y, rx, ry, true, EMERALD);
        });

        // Left: Frontal elevation schematic of 5x5 or 7x7 ring
        TextFitSC.drawCentered(g, font, space ? "Космич. мост 7x7" : "Наземн. мост 5x5",
                leftX + 57, topY + 3, 108, EMERALD_SOFT);

        int cell = space ? 11 : 14;
        int cols = space ? 9 : 5;
        int rows = space ? 9 : 6;
        int ox = leftX + (114 - cols * cell) / 2;
        int oy = topY + 18 + (104 - rows * cell) / 2;
        int midC = cols / 2;
        int r = n / 2;

        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int cx = ox + col * cell;
                int cy = oy + row * cell;
                int u = col - midC;
                int v = (rows - 1) - row; // v=0 podium, v=1..n ring, v=n+1 top focusers

                boolean isRing = v >= 1 && v <= n && Math.abs(u) <= r && (v == 1 || v == n || Math.abs(u) == r);
                boolean isInner = v >= 2 && v < n && Math.abs(u) < r;
                boolean isFoc = space && Math.abs(u) == r + 1 && (v == 0 || v == n + 1);
                boolean isCtrl = v == 0 && u == 0;
                boolean isEPort = v == 0 && u == -1;
                boolean isGPort = v == 0 && u == 1;

                if (isInner) {
                    g.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, isOpen() ? 0xAA2EE87A : 0x55123826);
                } else if (isRing) {
                    g.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, 0xFF1D4D34);
                    renderMiniItem(g, iconCoil, cx, cy, cell);
                } else if (isFoc) {
                    g.fill(cx + 1, cy + 1, cx + cell - 1, cy + cell - 1, 0xFF286E48);
                    renderMiniItem(g, iconFocuser, cx, cy, cell);
                } else if (isCtrl) {
                    renderMiniItem(g, iconCtrl, cx, cy, cell);
                } else if (isEPort) {
                    renderMiniItem(g, iconEPort, cx, cy, cell);
                } else if (isGPort) {
                    renderMiniItem(g, iconGPort, cx, cy, cell);
                }
            }
        }

        // Right: Russian diagnostics + module readiness LEDs
        String diag = valid ? "СХЕМА СОБРАНА (" + n + "x" + n + ")" : problemText(probIdx());
        TextFitSC.drawCentered(g, font, diag, rightX + 71, topY + 8, 130, valid ? EMERALD_SOFT : SOFT_RED);

        drawLed(g, rightX + 6, topY + 26, "Кольцо " + n + "x" + n, valid || probIdx() != 1);
        drawLed(g, rightX + 74, topY + 26, space ? "Фокус. 4/4" : "Фокус. --", !space || valid || probIdx() != 4);
        drawLed(g, rightX + 6, topY + 41, "Энергопорт", valid || probIdx() != 5);
        drawLed(g, rightX + 74, topY + 41, "Газопорт (" + gasPorts() + ")", valid || probIdx() != 6);
        drawLed(g, rightX + 6, topY + 56, "Навигатор", hasNav());
        drawLed(g, rightX + 74, topY + 56, "Компенсатор", hasMass());
        drawLed(g, rightX + 6, topY + 71, "Охладитель", hasCooler());
        drawLed(g, rightX + 74, topY + 71, "Щит портала", hasShield());

        TextFitSC.draw(g, font, "Конденсаторы: " + capsCount() + " (+500M EU)", rightX + 6, topY + 86, 130, TEXT_DIM);
        TextFitSC.draw(g, font, "Стабилизаторы: " + stabilisers() + "/4 (+25% вр.)", rightX + 6, topY + 96, 130, TEXT_DIM);

        TextFitSC.drawCentered(g, font, "Подсветить в мире", rightX + 71, topY + 112, 124, EMERALD_SOFT);
    }

    private void drawLed(GuiGraphics g, int lx, int ly, String label, boolean on) {
        g.fill(lx, ly + 2, lx + 5, ly + 7, on ? EMERALD : 0xFF3A4E44);
        TextFitSC.draw(g, font, label, lx + 8, ly, 58, on ? TEXT_MAIN : TEXT_DIM);
    }

    private void renderMiniItem(GuiGraphics g, ItemStack stack, int x, int y, int cell) {
        float sc = cell / 16.0F;
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.renderFakeItem(stack, 0, 0);
        g.pose().popPose();
    }

    private static String problemText(int idx) {
        return switch (idx) {
            case 1 -> "Неполное кольцо катушек";
            case 2 -> "Внутри кольца есть блоки";
            case 3 -> "Занята зона перед кольцом";
            case 4 -> "Нужны 4 фокусировщика 7x7";
            case 5 -> "Нужен энергопорт у подиума";
            case 6 -> "Нужен газопорт у подиума";
            default -> "Структура не собрана";
        };
    }

    // ------------------------------------------------------------------ Helpers & Buttons

    private void drawBtnBg(GuiGraphics g, int bx, int by, int bw, int bh,
                           int winX, int winY, int rx, int ry, boolean enabled, int accent) {
        boolean over = enabled && rx >= (bx - winX) && rx < (bx - winX + bw)
                && ry >= (by - winY) && ry < (by - winY + bh);
        g.fill(bx, by, bx + bw, by + bh, enabled ? (over ? accent : CARD_BORDER) : 0xFF1A2B22);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1,
                enabled ? (over ? BTN_HOVER : BTN_BG) : BTN_DISABLED);
    }

    private static String formatEu(long eu) {
        if (eu >= 1_000_000_000L) return String.format(Locale.ROOT, "%.2fG", eu / 1_000_000_000.0D);
        if (eu >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", eu / 1_000_000.0D);
        if (eu >= 1_000L) return String.format(Locale.ROOT, "%.1fk", eu / 1_000.0D);
        return Long.toString(eu);
    }

    // ------------------------------------------------------------------ Labels, Tooltips & Input

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // Drawn directly in renderBg via crisp TextFitSC
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        renderBridgeTooltips(g, mouseX, mouseY);
        renderTooltip(g, mouseX, mouseY);
    }

    private void renderBridgeTooltips(GuiGraphics g, int mouseX, int mouseY) {
        int rx = mouseX - leftPos;
        int ry = mouseY - topPos;

        List<Component> powerTip = power.tooltip(rx - POWER_DX, ry);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }
        List<Component> lines = new ArrayList<>();

        // Right energy bar tooltip
        if (rx >= SCMenuLayout.Q_GAUGE_X && rx < SCMenuLayout.Q_GAUGE_X + SCMenuLayout.GAUGE_W
                && ry >= SCMenuLayout.POWER_GAUGE_Y && ry < SCMenuLayout.POWER_GAUGE_Y + SCMenuLayout.Q_GAUGE_H) {
            lines.add(Component.literal("Энергия моста").withStyle(ChatFormatting.GREEN));
            lines.add(Component.literal(formatEu(energy()) + " / " + formatEu(maxEnergy()) + " EU")
                    .withStyle(ChatFormatting.WHITE));
            lines.add(Component.literal("Конденсаторы: " + capsCount() + " (+500M EU)")
                    .withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        // Tab 0 compact gas gauge tooltips (full Russian fluid names!)
        if (activeTab == 0) {
            int c3RelX = SX + 188;
            int topRelY = SY + 4;
            for (int i = 0; i < 6; i++) {
                int gx = c3RelX + 3 + i * 12;
                if (rx >= gx && rx < gx + 11 && ry >= topRelY + 14 && ry < topRelY + 78) {
                    FluidStack fs = menu.fluidAt(i).copy();
                    int cap = Math.max(tankCap(i), fs.getAmount());
                    lines.add(Component.literal(GAS_RU[i]).withStyle(ChatFormatting.GREEN));
                    lines.add(Component.literal(fs.getAmount() + " / " + cap + " мБ")
                            .withStyle(ChatFormatting.WHITE));
                    g.renderComponentTooltip(font, lines, mouseX, mouseY);
                    return;
                }
            }
            // Coordinate step hint
            int c2RelX = SX + 86;
            if (rx >= c2RelX + 4 && rx < c2RelX + 94 && ry >= topRelY + 32 && ry < topRelY + 78) {
                lines.add(Component.literal("Изменение координат цели").withStyle(ChatFormatting.GREEN));
                lines.add(Component.literal("ЛКМ: +/- 10 | Shift: +/- 100 | Ctrl: +/- 1000")
                        .withStyle(ChatFormatting.GRAY));
                g.renderComponentTooltip(font, lines, mouseX, mouseY);
                return;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int rx = (int) mouseX - leftPos;
        int ry = (int) mouseY - topPos;

        if (power.mouseClicked(mouseX, mouseY, button, leftPos + POWER_DX, topPos,
                menu.containerId, menu.getMenuBlockPos())) {
            return true;
        }

        // Tabs
        int count = TABS.length;
        for (int i = 0; i < count; i++) {
            int tx0 = SX + (SW * i) / count;
            int tx1 = SX + (SW * (i + 1)) / count - (i < count - 1 ? 2 : 0);
            if (rx >= tx0 && rx < tx1 && ry >= TAB_Y && ry < TAB_Y + TAB_H) {
                activeTab = i;
                menu.setClientTab(i);
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), BridgeItemsAndMenuSC.BTN_TAB, i);
                return true;
            }
        }

        int topRelY = SY + 4;
        if (activeTab == 0) {
            int c1 = SX + 4;
            int c2 = SX + 86;
            if (over(c1 + 3, topRelY + 87, 72, 15, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_CALIBRATE, 0); return true; }
            if (over(c1 + 3, topRelY + 106, 35, 17, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_OPEN, 0); return true; }
            if (over(c1 + 40, topRelY + 106, 35, 17, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_CLOSE, 0); return true; }

            if (over(c2 + 4, topRelY + 14, 90, 13, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_CYCLE_DIM, 0); return true; }

            int step = hasControlDown() ? 1000 : hasShiftDown() ? 100 : 10;
            int[] adjBtn = {BridgeItemsAndMenuSC.BTN_ADJ_X, BridgeItemsAndMenuSC.BTN_ADJ_Y, BridgeItemsAndMenuSC.BTN_ADJ_Z};
            for (int row = 0; row < 3; row++) {
                int ryRow = topRelY + 32 + row * 16;
                if (over(c2 + 4, ryRow, 14, 13, rx, ry)) { send(adjBtn[row], -step); return true; }
                if (over(c2 + 80, ryRow, 14, 13, rx, ry)) { send(adjBtn[row], step); return true; }
            }
            if (over(c2 + 4, topRelY + 82, 43, 14, rx, ry)) { send(BridgeItemsAndMenuSC.BTN_TARGET_SELF, 0); return true; }
            if (over(c2 + 51, topRelY + 82, 43, 14, rx, ry)) { highlightBridgeInWorld(); return true; }
        } else if (activeTab == 1) {
            int left = SX + 4;
            for (int i = 0; i < 6; i++) {
                int rowY = topRelY + 5 + i * 20;
                if (over(left + 166, rowY + 3, 13, 13, rx, ry)) {
                    if (clearArm.click(i)) {
                        send(BridgeItemsAndMenuSC.BTN_CLEAR_GAS_BASE + i, 0);
                    }
                    return true;
                }
            }
        } else if (activeTab == 2) {
            int right = SX + 122;
            if (over(right + 6, topRelY + 108, 130, 15, rx, ry)) {
                highlightBridgeInWorld();
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void highlightBridgeInWorld() {
        BlockPos c = menu.getMenuBlockPos();
        int n = ringSize();
        int r = n / 2;
        Direction.Axis ax = ringAxis();
        List<BlockPos> list = new ArrayList<>();
        for (int v = 1; v <= n; v++) {
            for (int u = -r; u <= r; u++) {
                if (v == 1 || v == n || Math.abs(u) == r) {
                    list.add(ax == Direction.Axis.X ? c.offset(u, v, 0) : c.offset(0, v, u));
                }
            }
        }
        if (isSpace()) {
            for (int u : new int[]{-r - 1, r + 1}) {
                for (int v : new int[]{0, n + 1}) {
                    list.add(ax == Direction.Axis.X ? c.offset(u, v, 0) : c.offset(0, v, u));
                }
            }
        }
        FactoryHighlightRendererSC.highlight(list, 0xFF2EE87A, 15_000L);
    }

    private static boolean over(int x, int y, int w, int h, int rx, int ry) {
        return rx >= x && rx < x + w && ry >= y && ry < y + h;
    }

    private void send(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }
}
