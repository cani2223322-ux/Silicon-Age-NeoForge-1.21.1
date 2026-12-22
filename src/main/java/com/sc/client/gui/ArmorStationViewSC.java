package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Wide 412x258 Armor Service Station GUI (Variant A2-v2: MV | Нано / Квант).
 * Pinned left 3D armor mannequin + 4 piece slots; right tabbed console: [Сборка] [Чипы] [Баки].
 */
public class ArmorStationViewSC extends AbstractContainerScreen<Phase7MenusSC.ArmorStationMenu> {

    private static final int W = Phase7MenusSC.WIDE_W;
    private static final int H = Phase7MenusSC.WIDE_H;
    private static final int POWER_SHIFT = W - SCMenuLayout.W;

    private static final String[] TABS = {"Сборка", "Чипы", "Баки"};
    private static final String[] GAS_IDS = {
            "liquid_helium", "deuterium", "oxygen", "hydrogen", "argon", "krypton", "heavy_water"
    };
    private static final String[] GAS_SHORT = {"He", "D2", "O2", "H2", "Ar", "Kr", "D2O"};
    private static final String[] GAS_RU = {
            "Жидкий гелий (He)", "Дейтерий (D2)", "Кислород (O2)", "Водород (H2)",
            "Аргон (Ar)", "Криптон (Kr)", "Тяжёлая вода (D2O)"
    };
    private static final int[] GAS_COLORS = {
            0xFF56E4FF, 0xFFFFA838, 0xFF7EC8FF, 0xFF42A8FF, 0xFF8B7CFF, 0xFF60E89A, 0xFF4CD4C8
    };
    private static final String[] SLOT_NAMES = {"Шлем", "Нагрудник", "Поножи", "Ботинки"};

    private static final int CYAN = 0xFF6CEEFF;
    private static final int GREEN = 0xFF66FFAE;
    private static final int AMBER = 0xFFFFC54D;
    private static final int RED = 0xFFFF6E7E;
    private static final int DIM = 0xFF7D9BA8;
    private static final int FRAME = 0xFF285568;
    private static final int CARD_BG = 0xFF0A1924;

    private static final int HOLO_X = 10, HOLO_Y = 24, HOLO_W = 124, HOLO_H = 102;
    private static final int TAB_X = 140, TAB_Y = 22, TAB_W = 75, TAB_H = 14;

    private final GuiPowerSC powerWidget;
    private int selectedSlot = 1; // Chestplate by default
    private float yaw3D = -22.0F;
    private float pitch3D = 6.0F;
    private boolean drag3D = false;
    private boolean userRotated3D = false;

    public ArmorStationViewSC(Phase7MenusSC.ArmorStationMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0L; }
            @Override public int getRedstoneMode() { return (int) Math.clamp(menu.value(3), 0L, 2L); }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.isSyncedAcceptsAnyVoltage(); }
        });
    }

    private boolean powerOn() { return menu.value(2) != 0L; }
    private boolean autoFill() { return menu.value(4) != 0L; }
    private int tankCap() { return (int) Math.max(16_000L, menu.value(5)); }
    private int tab() { return menu.getActiveTab(); }

    private void sendBtn(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }

    private void switchTab(int next) {
        menu.setClientTab(next);
        sendBtn(Phase7MenusSC.BTN_SELECT_TAB, next);
    }

    private ItemStack selectedStack() {
        return menu.getSlot(Math.clamp(selectedSlot, 0, 3)).getItem();
    }

    private static String fmt(long v) {
        return String.format(Locale.ROOT, "%,d", v).replace(',', ' ');
    }

    private static String gasName(String id) {
        for (int i = 0; i < GAS_IDS.length; i++) if (GAS_IDS[i].equals(id)) return GAS_RU[i];
        return id;
    }

    private static int gasColor(String id) {
        for (int i = 0; i < GAS_IDS.length; i++) if (GAS_IDS[i].equals(id)) return GAS_COLORS[i];
        return CYAN;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        drawWideWindow(g, x, y);

        // Title bar
        g.drawString(font, "Станция обслуживания брони", x + 10, y + 7, 0xFFEAF8FF, false);
        drawBadge(g, x + 286, y + 5, 118, 12, "MV | Нано / Квант", 0xFF3E3219, AMBER);

        // Standard right EU column + GuiPowerSC (shifted cleanly to W=412 right edge)
        int gx = x + SCMenuLayout.GAUGE_X + POWER_SHIFT;
        GuiEnergyGaugeSC.draw(g, gx, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, 130,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));
        powerWidget.drawButtons(g, x + POWER_SHIFT, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x + POWER_SHIFT, y);

        // Pinned Left Panel: 3D Armor Mannequin + 4 piece slots
        LVMachineViewHelperSC.drawCard(g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H);
        float effYaw = userRotated3D ? yaw3D : (yaw3D + anim * 0.9F) % 360.0F;
        Gui3DShowcaseSC.renderArmorMannequin3D(
                g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H,
                effYaw, pitch3D, anim, powerOn(),
                menu.getSlot(0).getItem(),
                menu.getSlot(1).getItem(),
                menu.getSlot(2).getItem(),
                menu.getSlot(3).getItem()
        );

        for (int i = 0; i < 4; i++) {
            Slot s = menu.getSlot(i);
            boolean sel = i == selectedSlot;
            int sx = x + s.x, sy = y + s.y;
            if (sel) {
                g.fill(sx - 2, sy - 2, sx + 18, sy + 18, CYAN);
            }
            GuiHoloSC.slot(g, sx, sy, s.hasItem());
        }

        // Piece caption below 4 slots
        ItemStack sel = selectedStack();
        String caption;
        if (sel.getItem() instanceof ItemEnergyArmorSC a) {
            caption = SLOT_NAMES[selectedSlot] + " " + a.getSuit().ruName()
                    + " (" + ItemEnergyArmorSC.getInstalledChips(sel).size()
                    + "/" + ItemEnergyArmorSC.getMaxChipSlots(sel) + " сл.)";
        } else {
            caption = SLOT_NAMES[selectedSlot] + ": пусто";
        }
        TextFitSC.drawCentered(g, font, caption, x + 72, y + 151, 124, sel.isEmpty() ? DIM : CYAN);

        // Right Tab Strip: [Сборка] [Чипы] [Баки]
        for (int t = 0; t < TABS.length; t++) {
            int tx = x + TAB_X + t * (TAB_W + 2);
            boolean active = t == tab();
            boolean hot = GuiBigSC.isOver(TAB_X + t * (TAB_W + 2), TAB_Y, TAB_W, TAB_H, mx, my);
            int border = active ? CYAN : hot ? 0xFF4798B3 : FRAME;
            int bg = active ? 0xFF123648 : hot ? 0xFF0E2532 : 0xFF091620;
            g.fill(tx, y + TAB_Y, tx + TAB_W, y + TAB_Y + TAB_H, border);
            g.fill(tx + 1, y + TAB_Y + 1, tx + TAB_W - 1, y + TAB_Y + TAB_H - (active ? 0 : 1), bg);
            TextFitSC.drawCentered(g, font, TABS[t], tx + TAB_W / 2, y + TAB_Y + 3, TAB_W - 4,
                    active ? 0xFFFFFFFF : hot ? CYAN : DIM);
        }

        // Right Tab Body Container
        g.fill(x + 140, y + 36, x + 370, y + 162, FRAME);
        g.fill(x + 141, y + 37, x + 369, y + 161, CARD_BG);

        switch (tab()) {
            case 0 -> renderAssemblyTab(g, x, y, mx, my);
            case 1 -> renderChipsTab(g, x, y, mx, my);
            default -> renderTanksTab(g, x, y, mx, my, anim);
        }

        // Bottom-left Upgrades label & pockets + Bottom-right quick status
        TextFitSC.drawCentered(g, font, "Улучшения (4)", x + 56, y + 188, 96, 0xFF23323C);
        renderBottomRightSummary(g, x, y);
    }

    private void renderAssemblyTab(GuiGraphics g, int x, int y, double mx, double my) {
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        boolean isChest = armor != null && armor.getSlotType() == net.minecraft.world.item.ArmorItem.Type.CHESTPLATE;
        ArmorCoreKind core = armor != null ? ItemEnergyArmorSC.getCore(sel) : null;

        // Top Card: Energy Core (Chestplate Micro-Reactor)
        g.fill(x + 145, y + 40, x + 365, y + 90, 0xFF1F4658);
        g.fill(x + 146, y + 41, x + 364, y + 89, 0xFF07131C);
        g.drawString(font, "Энергоядро (только нагрудник)", x + 150, y + 44, CYAN, false);

        if (isChest && core != null) {
            g.renderItem(new ItemStack(SCContent7.core(core).get()), x + 150, y + 58);
            g.drawString(font, core.ruName() + " (+" + core.euPerTick() + " EU/t)", x + 172, y + 57, AMBER, false);
            int d2 = armor.getGasMb(sel, "deuterium");
            int d2Cap = Math.max(1, armor.getGasCapacityMb(sel, "deuterium"));
            drawMiniBar(g, x + 172, y + 68, 118, 6, (float) d2 / d2Cap, 0xFFFFA838);
            g.drawString(font, "D2 " + (d2 * 100 / d2Cap) + "%", x + 294, y + 67, 0xFFFFD080, false);

            // Core mode pills: [АВТО] [ВКЛ] [ВЫКЛ] + [Снять]
            int mode = ItemEnergyArmorSC.getCoreMode(sel);
            String[] mNames = {"АВТО", "ВКЛ", "ВЫКЛ"};
            for (int m = 0; m < 3; m++) {
                int bx = 172 + m * 36;
                boolean act = mode == m;
                drawBtn(g, x + bx, y + 76, 34, 11, mNames[m],
                        act ? CYAN : FRAME, act ? 0xFF154659 : 0xFF0D202D, act ? 0xFFFFFFFF : DIM,
                        GuiBigSC.isOver(bx, 76, 34, 11, mx, my));
            }
            drawBtn(g, x + 286, y + 76, 74, 11, "Извлечь ядро",
                    0xFF6B3A42, 0xFF28141A, RED, GuiBigSC.isOver(286, 76, 74, 11, mx, my));
        } else {
            String msg = !isChest
                    ? "Выберите нагрудник слева для установки ядра"
                    : "Ядро не установлено (положите ядро в слот ниже)";
            TextFitSC.draw(g, font, msg, x + 150, y + 60, 210, DIM);
        }

        // Middle Card: Armor Telemetry + Mandatory He Coolant
        g.fill(x + 145, y + 94, x + 365, y + 123, 0xFF1F4658);
        g.fill(x + 146, y + 95, x + 364, y + 122, 0xFF07131C);
        if (armor != null) {
            long eu = armor.getEnergy(sel);
            long maxEu = Math.max(1L, armor.getMaxEnergy(sel));
            int he = armor.getGasMb(sel, "liquid_helium");
            int heCap = Math.max(1, armor.getGasCapacityMb(sel, "liquid_helium"));
            boolean active = armor.canOperate(sel);
            g.drawString(font, "Заряд: " + (eu * 100L / maxEu) + "% | Барьер EU: "
                    + (active ? "АКТИВЕН" : "ОТКЛ (нужен EU+He)"),
                    x + 150, y + 98, active ? GREEN : AMBER, false);
            g.drawString(font, "Жидкий гелий (He): " + he + " / " + heCap + " mB",
                    x + 150, y + 109, he > 0 ? CYAN : RED, false);
            drawMiniBar(g, x + 150, y + 118, 210, 3, (float) he / heCap, he > 0 ? CYAN : RED);
        } else {
            g.drawString(font, "Положите Нано или Квантовую броню в слоты слева", x + 150, y + 104, DIM, false);
        }

        // Bottom Action Strip with slot 4 (Core/Chip input)
        Slot modSlot = menu.getSlot(4);
        GuiHoloSC.slot(g, x + modSlot.x, y + modSlot.y, modSlot.hasItem());
        drawBtn(g, x + 168, y + 129, 84, 14, "Установить",
                menu.getSlot(4).hasItem() ? GREEN : FRAME, 0xFF0E2B2A,
                menu.getSlot(4).hasItem() ? GREEN : DIM,
                GuiBigSC.isOver(168, 129, 84, 14, mx, my));
        drawBtn(g, x + 258, y + 129, 106, 14, "Зарядить / Заправить",
                powerOn() ? CYAN : FRAME, 0xFF102A3A, powerOn() ? CYAN : DIM,
                GuiBigSC.isOver(258, 129, 106, 14, mx, my));
        TextFitSC.draw(g, font, "Станция MV обслуживает только Нано и Квант (до T2)", x + 146, y + 149, 220, DIM);
    }

    private void renderChipsTab(GuiGraphics g, int x, int y, double mx, double my) {
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        List<ArmorChipKind> installed = armor != null ? ItemEnergyArmorSC.getInstalledChips(sel) : List.of();
        int maxSlots = armor != null ? ItemEnergyArmorSC.getMaxChipSlots(sel) : 0;

        String hdr = armor != null
                ? "Чипы: " + SLOT_NAMES[selectedSlot] + " (" + installed.size() + "/" + maxSlots + " откр.) - T1-T2"
                : "Выберите элемент брони слева";
        g.drawString(font, hdr, x + 146, y + 40, CYAN, false);

        // 2x4 Hybrid Chip Matrix (8 cells: installed / open / locked higher-tier)
        for (int idx = 0; idx < 8; idx++) {
            int col = idx % 4, row = idx / 4;
            int cx = 145 + col * 56;
            int cy = 51 + row * 36;
            int cw = 53, ch = 33;
            boolean hot = GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

            if (armor != null && idx < installed.size()) {
                ArmorChipKind chip = installed.get(idx);
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, hot ? AMBER : CYAN);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, hot ? 0xFF173545 : 0xFF0D2330);
                g.renderItem(new ItemStack(SCContent7.chip(chip).get()), x + cx + 3, y + cy + 2);
                g.drawString(font, "x", x + cx + cw - 8, y + cy + 2, hot ? RED : DIM, false);
                String badge = chip.gasShortBadge();
                if (!badge.isEmpty()) {
                    g.drawString(font, badge, x + cx + 22, y + cy + 6, gasColor(chip.requiredGas()), false);
                }
                TextFitSC.drawCentered(g, font, chip.ruName(), x + cx + cw / 2, y + cy + 21, cw - 4, 0xFFEAF8FF);
            } else if (armor != null && idx < maxSlots) {
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF285568);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF081620);
                TextFitSC.drawCentered(g, font, "Свободно", x + cx + cw / 2, y + cy + 13, cw - 4, DIM);
            } else {
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF1D2933);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF070F16);
                String lockTxt = armor == null ? "---" : (idx < 5 ? "Квант" : "Экзо/Синг");
                TextFitSC.drawCentered(g, font, lockTxt, x + cx + cw / 2, y + cy + 13, cw - 4, 0xFF4A606E);
            }
        }

        // Bottom strip: Chip slot (slot 4) + [Установить] + [Снять все] + He bar
        Slot modSlot = menu.getSlot(4);
        GuiHoloSC.slot(g, x + modSlot.x, y + modSlot.y, modSlot.hasItem());
        drawBtn(g, x + 168, y + 129, 76, 14, "Установить",
                modSlot.hasItem() ? GREEN : FRAME, 0xFF0E2B2A, modSlot.hasItem() ? GREEN : DIM,
                GuiBigSC.isOver(168, 129, 76, 14, mx, my));
        drawBtn(g, x + 248, y + 129, 68, 14, "Снять все",
                !installed.isEmpty() ? RED : FRAME, 0xFF24141A, !installed.isEmpty() ? RED : DIM,
                GuiBigSC.isOver(248, 129, 68, 14, mx, my));

        // Mandatory Liquid Helium bar always visible at bottom of Chips tab
        if (armor != null) {
            int he = armor.getGasMb(sel, "liquid_helium");
            int heCap = Math.max(1, armor.getGasCapacityMb(sel, "liquid_helium"));
            int pct = he * 100 / heCap;
            drawMiniBar(g, x + 145, y + 149, 220, 9, (float) he / heCap, he > 0 ? CYAN : RED);
            TextFitSC.drawCentered(g, font, "Жидкий гелий (He): " + pct + "%", x + 255, y + 150, 210, 0xFFFFFFFF);
        }
    }

    private void renderTanksTab(GuiGraphics g, int x, int y, double mx, double my, float anim) {
        g.drawString(font, "Буфер станции (трубы / капсулы)", x + 146, y + 40, CYAN, false);

        // 7 Standard Vertical Gas Buffer Tubes (He, D2, O2, H2, Ar, Kr, D2O)
        int cap = tankCap();
        for (int i = 0; i < 7; i++) {
            int tx = x + 146 + i * 28;
            int ty = y + 51;
            FluidStack fluid = menu.fluidAt(i).copy();
            GuiTankGaugeSC.drawCompact(g, tx, ty, 20, 42, fluid, cap, false);
            TextFitSC.drawCentered(g, font, GAS_SHORT[i], tx + 10, ty + 43, 26,
                    fluid.isEmpty() ? DIM : GAS_COLORS[i]);
        }

        // Fluid Capsule Slot (slot 5)
        Slot capSlot = menu.getSlot(5);
        TextFitSC.drawCentered(g, font, "Капс.", x + capSlot.x + 8, y + 45, 24, DIM);
        GuiHoloSC.slot(g, x + capSlot.x, y + capSlot.y, capSlot.hasItem());

        // Dynamic Piece Tanks (only unlocked gases for selected piece!)
        g.fill(x + 145, y + 104, x + 365, y + 105, FRAME);
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        g.drawString(font, "Баки детали (динамические):", x + 146, y + 108, CYAN, false);

        drawBtn(g, x + 276, y + 106, 88, 11,
                autoFill() ? "Автозапр: ВКЛ" : "Автозапр: ВЫКЛ",
                autoFill() ? GREEN : FRAME, autoFill() ? 0xFF0E2C24 : 0xFF19222A,
                autoFill() ? GREEN : DIM,
                GuiBigSC.isOver(276, 106, 88, 11, mx, my));

        if (armor != null) {
            List<String> unlocked = armor.getUnlockedGases(sel);
            for (int i = 0; i < Math.min(4, unlocked.size()); i++) {
                String gas = unlocked.get(i);
                int amt = armor.getGasMb(sel, gas);
                int max = Math.max(1, armor.getGasCapacityMb(sel, gas));
                int gy = y + 120 + i * 10;
                int col = gasColor(gas);
                String lbl = gasName(gas) + ": " + (amt * 100 / max) + "%";
                drawMiniBar(g, x + 146, gy, 218, 8, (float) amt / max, col);
                TextFitSC.draw(g, font, lbl, x + 149, gy, 212, 0xFFFFFFFF);
            }
        } else {
            g.drawString(font, "Выберите деталь брони слева", x + 146, y + 126, DIM, false);
        }
    }

    private void renderBottomRightSummary(GuiGraphics g, int x, int y) {
        g.fill(x + 294, y + 175, x + 404, y + 250, 0xFF35434E);
        g.fill(x + 295, y + 176, x + 403, y + 249, 0xFF0B1822);
        g.drawString(font, "Сводка MV", x + 300, y + 180, CYAN, false);
        g.drawString(font, "Питание: " + (powerOn() ? "ВКЛ" : "ВЫКЛ"), x + 300, y + 193, powerOn() ? GREEN : RED, false);
        g.drawString(font, "EU: " + fmt(menu.value(0)), x + 300, y + 205, 0xFFEAF8FF, false);
        g.drawString(font, "Автозапр: " + (autoFill() ? "ДА" : "НЕТ"), x + 300, y + 217, autoFill() ? GREEN : DIM, false);
        TextFitSC.draw(g, font, "Экзо/Синг -> Синг. ст.", x + 300, y + 233, 100, AMBER);
    }

    private void drawWideWindow(GuiGraphics g, int x, int y) {
        g.drawManaged(() -> {
            g.fill(x, y, x + W, y + H, 0xFF242D35);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFA8B5C0, 0xFF84939F);
            g.fill(x + 1, y + 1, x + W - 1, y + 3, 0xFFD8E1E8);
            g.fill(x + 1, y + 3, x + 3, y + H - 3, 0xFFD8E1E8);
            g.fill(x + W - 3, y + 3, x + W - 1, y + H - 1, 0xFF53616D);
            g.fill(x + 3, y + H - 3, x + W - 3, y + H - 1, 0xFF53616D);
            // Title bar
            g.fill(x + 4, y + 4, x + W - 4, y + 18, 0xFF202C36);
            // Main dark holo screen
            g.fill(x + 6, y + 20, x + 373, y + 165, 0xFF1F3846);
            g.fill(x + 7, y + 21, x + 372, y + 164, 0xFF07131C);
            // Divider
            g.fill(x + 7, y + 168, x + W - 7, y + 169, 0xFF53616D);
            g.fill(x + 7, y + 169, x + W - 7, y + 170, 0xFFD8E1E8);
            // 4 upgrade pockets
            for (int i = 0; i < 4; i++) {
                GuiBigSC.pocket(g, x + Phase7MenusSC.WIDE_UPG_X + i * 20, y + Phase7MenusSC.WIDE_UPG_Y);
            }
            // Player inventory 9x3 + hotbar
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 9; c++) {
                    GuiBigSC.pocket(g, x + Phase7MenusSC.WIDE_INV_X + c * 18, y + Phase7MenusSC.WIDE_INV_Y + r * 18);
                }
            }
            for (int c = 0; c < 9; c++) {
                GuiBigSC.pocket(g, x + Phase7MenusSC.WIDE_INV_X + c * 18, y + Phase7MenusSC.WIDE_HOTBAR_Y);
            }
        });
    }

    private void drawBadge(GuiGraphics g, int x, int y, int w, int h, String txt, int bg, int fg) {
        g.fill(x, y, x + w, y + h, fg);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        TextFitSC.drawCentered(g, font, txt, x + w / 2, y + 2, w - 4, fg);
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String label,
                         int border, int bg, int fg, boolean hot) {
        g.fill(x, y, x + w, y + h, hot ? 0xFFFFFFFF : border);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, hot ? 0xFF194B60 : bg);
        TextFitSC.drawCentered(g, font, label, x + w / 2, y + (h - 8) / 2, w - 4, hot ? 0xFFFFFFFF : fg);
    }

    private void drawMiniBar(GuiGraphics g, int x, int y, int w, int h, float frac, int color) {
        g.fill(x, y, x + w, y + h, 0xFF1C3544);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF061018);
        int fill = Math.round((w - 2) * Math.clamp(frac, 0.0F, 1.0F));
        if (fill > 0) {
            // Soften bar body by 55% so white/light overlay text is razor-sharp without glare
            int r = (((color >> 16) & 0xFF) * 55) / 100;
            int gr = (((color >> 8) & 0xFF) * 55) / 100;
            int b = ((color & 0xFF) * 55) / 100;
            int body = 0xFF000000 | (r << 16) | (gr << 8) | b;
            g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, body);
            g.fill(x + 1, y + h - 2, x + 1 + fill, y + h - 1, color);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        renderExtraTooltips(g, mouseX, mouseY);
    }

    private void renderExtraTooltips(GuiGraphics g, int mouseX, int mouseY) {
        if (hoveredSlot != null && hoveredSlot.hasItem()) return;
        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;

        List<Component> pTip = powerWidget.tooltip(mx - POWER_SHIFT, my);
        if (!pTip.isEmpty()) {
            g.renderComponentTooltip(font, pTip, mouseX, mouseY);
            return;
        }
        int gx = SCMenuLayout.GAUGE_X + POWER_SHIFT;
        if (GuiBigSC.isOver(gx, SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W, 130, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Энергия станции").withStyle(ChatFormatting.AQUA),
                    Component.literal(fmt(menu.value(0)) + " / " + fmt(menu.value(1)) + " EU").withStyle(ChatFormatting.WHITE)
            ), mouseX, mouseY);
            return;
        }
        if (GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("3D-манекен брони").withStyle(ChatFormatting.AQUA),
                    Component.literal("ЛКМ - вращать | ПКМ - сброс ракурса").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }
        if (tab() == 1) {
            ItemStack sel = selectedStack();
            if (sel.getItem() instanceof ItemEnergyArmorSC) {
                List<ArmorChipKind> installed = ItemEnergyArmorSC.getInstalledChips(sel);
                for (int idx = 0; idx < installed.size() && idx < 8; idx++) {
                    int cx = 145 + (idx % 4) * 56, cy = 51 + (idx / 4) * 36;
                    if (GuiBigSC.isOver(cx, cy, 53, 33, mx, my)) {
                        ArmorChipKind c = installed.get(idx);
                        List<Component> lines = new ArrayList<>();
                        lines.add(Component.literal(c.ruName() + " [T" + c.tier() + "]").withStyle(ChatFormatting.AQUA));
                        lines.add(Component.literal(c.ruSummary()).withStyle(ChatFormatting.GRAY));
                        if (c.requiredGas() != null) {
                            lines.add(Component.literal("Газ: " + gasName(c.requiredGas())).withStyle(ChatFormatting.GOLD));
                        }
                        lines.add(Component.literal("ЛКМ - извлечь чип (избыток газа вернётся в буфер)").withStyle(ChatFormatting.YELLOW));
                        g.renderComponentTooltip(font, lines, mouseX, mouseY);
                        return;
                    }
                }
            }
        }
        if (tab() == 2) {
            int cap = tankCap();
            for (int i = 0; i < 7; i++) {
                if (GuiBigSC.isOver(146 + i * 28, 51, 20, 50, mx, my)) {
                    FluidStack f = menu.fluidAt(i).copy();
                    g.renderComponentTooltip(font, List.of(
                            Component.literal(GAS_RU[i]).withStyle(ChatFormatting.AQUA),
                            Component.literal(fmt(f.getAmount()) + " / " + fmt(cap) + " mB").withStyle(ChatFormatting.WHITE)
                    ), mouseX, mouseY);
                    return;
                }
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;

        // 3D Mannequin rotation / reset
        if (GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            if (button == 0) { drag3D = true; userRotated3D = true; return true; }
            if (button == 1) { yaw3D = -22F; pitch3D = 6F; userRotated3D = false; return true; }
        }

        // Power & Redstone buttons (always via GuiPowerSC!)
        if (button == 0 && powerWidget.mouseClicked(mouseX, mouseY, button,
                x + POWER_SHIFT, y, menu.containerId, menu.getMenuBlockPos())) {
            return true;
        }

        if (button == 0) {
            // Select piece by clicking around slots 0..3
            for (int i = 0; i < 4; i++) {
                Slot s = menu.getSlot(i);
                if (GuiBigSC.isOver(s.x - 2, s.y - 2, 20, 20, mx, my)) {
                    selectedSlot = i;
                    break;
                }
            }
            // Tab switches
            for (int t = 0; t < TABS.length; t++) {
                if (GuiBigSC.isOver(TAB_X + t * (TAB_W + 2), TAB_Y, TAB_W, TAB_H, mx, my)) {
                    switchTab(t);
                    return true;
                }
            }
            // Tab 0 actions
            if (tab() == 0) {
                ItemStack sel = selectedStack();
                if (ItemEnergyArmorSC.getCore(sel) != null) {
                    for (int m = 0; m < 3; m++) {
                        if (GuiBigSC.isOver(172 + m * 36, 76, 34, 11, mx, my)) {
                            sendBtn(Phase7MenusSC.BTN_CORE_MODE, (selectedSlot << 4) | m);
                            return true;
                        }
                    }
                    if (GuiBigSC.isOver(286, 76, 74, 11, mx, my)) {
                        sendBtn(Phase7MenusSC.BTN_EJECT_CORE, selectedSlot);
                        return true;
                    }
                }
                if (GuiBigSC.isOver(168, 129, 84, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_INSTALL_CHIP, selectedSlot);
                    return true;
                }
                if (GuiBigSC.isOver(258, 129, 106, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_CHARGE_ALL, 0);
                    return true;
                }
            }
            // Tab 1 actions
            if (tab() == 1) {
                ItemStack sel = selectedStack();
                if (sel.getItem() instanceof ItemEnergyArmorSC) {
                    List<ArmorChipKind> installed = ItemEnergyArmorSC.getInstalledChips(sel);
                    for (int idx = 0; idx < installed.size() && idx < 8; idx++) {
                        int cx = 145 + (idx % 4) * 56, cy = 51 + (idx / 4) * 36;
                        if (GuiBigSC.isOver(cx, cy, 53, 33, mx, my)) {
                            sendBtn(Phase7MenusSC.BTN_EJECT_CHIP, (selectedSlot << 8) | installed.get(idx).ordinal());
                            return true;
                        }
                    }
                }
                if (GuiBigSC.isOver(168, 129, 76, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_INSTALL_CHIP, selectedSlot);
                    return true;
                }
                if (GuiBigSC.isOver(248, 129, 68, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_REMOVE_ALL_CHIPS, selectedSlot);
                    return true;
                }
            }
            // Tab 2 actions
            if (tab() == 2) {
                if (GuiBigSC.isOver(276, 106, 88, 11, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_TOGGLE_AUTOFILL, 0);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (drag3D && button == 0) {
            yaw3D = (yaw3D + (float) dragX * 2.0F) % 360.0F;
            pitch3D = Math.clamp(pitch3D - (float) dragY * 1.1F, -28.0F, 28.0F);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) drag3D = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }
}
