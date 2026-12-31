package com.sc.client.gui;

import com.sc.block.ArmorStationsAndBlocksSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.item.ToolModulesSC;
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
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Wide 444x266 Service Station GUI (Variant A2-v3: MV | Нано / Квант + Меч / Инструменты / ПЭ-1).
 * Left: 3D Mannequin or 3D Spinning Equipment + 4 armor slots + 3 equipment slots (Меч, Бур, Пила).
 * Right: tabbed console [Сборка] [Чипы] [Баки] with 3x4 (12-cell) chip matrix and full hover tooltips.
 */
public class ArmorStationViewSC extends ScaledContainerScreenSC<Phase7MenusSC.ArmorStationMenu> {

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
    private static final int[] EQUIP_SLOTS = ArmorStationsAndBlocksSC.EQUIP_SLOTS;

    private static final int CYAN = 0xFF6CEEFF;
    private static final int GREEN = 0xFF66FFAE;
    private static final int AMBER = 0xFFFFC54D;
    private static final int RED = 0xFFFF6E7E;
    private static final int DIM = 0xFF7D9BA8;
    private static final int FRAME = 0xFF285568;
    private static final int CARD_BG = 0xFF0A1924;

    private static final int HOLO_X = 10, HOLO_Y = 22, HOLO_W = 128, HOLO_H = 92;
    private static final int PANEL_X = 146, PANEL_R = 402;
    private static final int TAB_X = 146, TAB_Y = 22, TAB_W = 84, TAB_H = 14;

    private final GuiPowerSC powerWidget;
    private int selectedSlot = 1; // Chestplate by default; can be 0..3 or 6..8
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
        int idx = ArmorStationsAndBlocksSC.isEquipmentSlotIndex(selectedSlot) ? selectedSlot : 1;
        return menu.getSlot(idx).getItem();
    }

    private static String slotName(int idx) {
        return switch (idx) {
            case 0 -> "Шлем";
            case 1 -> "Нагрудник";
            case 2 -> "Поножи";
            case 3 -> "Ботинки";
            case ArmorStationsAndBlocksSC.SLOT_COMBAT -> "Клинок/Оружие";
            case ArmorStationsAndBlocksSC.SLOT_SHIELD -> "Энергощит";
            case ArmorStationsAndBlocksSC.SLOT_DRILL -> "Бур";
            case ArmorStationsAndBlocksSC.SLOT_SAW -> "Пила/Инстр.";
            default -> "Слот";
        };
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
        g.drawString(font, "Станция обслуживания брони и снаряжения", x + 10, y + 7, 0xFFEAF8FF, false);
        drawBadge(g, x + 314, y + 5, 122, 12, "MV | Нано / Квант", 0xFF3E3219, AMBER);

        // Standard right EU column + GuiPowerSC
        int gx = x + SCMenuLayout.GAUGE_X + POWER_SHIFT;
        GuiEnergyGaugeSC.draw(g, gx, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, 136,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));
        powerWidget.drawButtons(g, x + POWER_SHIFT, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x + POWER_SHIFT, y);

        // Pinned Left Panel: 3D Mannequin (if armor selected) or 3D Spinning Item (if tool/blade selected)
        LVMachineViewHelperSC.drawCard(g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H);
        float effYaw = userRotated3D ? yaw3D : (yaw3D + anim * 0.9F) % 360.0F;
        ItemStack sel = selectedStack();
        if (selectedSlot >= 6 && !sel.isEmpty()) {
            Gui3DShowcaseSC.renderSpinningItem3D(
                    g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H,
                    effYaw, pitch3D, anim, powerOn(), CYAN, sel
            );
        } else {
            Gui3DShowcaseSC.renderArmorMannequin3D(
                    g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H,
                    effYaw, pitch3D, anim, powerOn(),
                    menu.getSlot(0).getItem(),
                    menu.getSlot(1).getItem(),
                    menu.getSlot(2).getItem(),
                    menu.getSlot(3).getItem()
            );
        }

        // Armor slots 0..3
        for (int i = 0; i < 4; i++) {
            Slot s = menu.getSlot(i);
            int sx = x + s.x, sy = y + s.y;
            if (i == selectedSlot) g.fill(sx - 2, sy - 2, sx + 18, sy + 18, CYAN);
            GuiHoloSC.slot(g, sx, sy, s.hasItem());
        }

        // Equipment row: Меч / Щит / Бур / Пила (slots 6, 9, 7, 8)
        g.drawString(font, "Меч / Щит / Инстр.", x + 16, y + 140, DIM, false);
        int[] eqIds = {
                ArmorStationsAndBlocksSC.SLOT_COMBAT,
                ArmorStationsAndBlocksSC.SLOT_SHIELD,
                ArmorStationsAndBlocksSC.SLOT_DRILL,
                ArmorStationsAndBlocksSC.SLOT_SAW
        };
        String[] eqShort = {"Меч", "Щит", "Бур", "Пила"};
        for (int j = 0; j < eqIds.length; j++) {
            int slotIdx = eqIds[j];
            Slot s = menu.getSlot(slotIdx);
            int sx = x + s.x, sy = y + s.y;
            if (slotIdx == selectedSlot) g.fill(sx - 2, sy - 2, sx + 18, sy + 18, AMBER);
            GuiHoloSC.slot(g, sx, sy, s.hasItem());
            TextFitSC.drawCentered(g, font, eqShort[j], sx + 8, sy + 18, 26,
                    slotIdx == selectedSlot ? AMBER : DIM);
        }

        // Caption above upgrades
        String caption;
        if (sel.getItem() instanceof ItemEnergyArmorSC a) {
            caption = slotName(selectedSlot) + " " + a.getSuit().ruName()
                    + " (" + ItemEnergyArmorSC.getInstalledChips(sel).size()
                    + "/" + ItemEnergyArmorSC.getMaxChipSlots(sel) + ")";
        } else if (ToolModulesSC.isModularEquipment(sel)) {
            caption = ToolModulesSC.getEquipmentCategoryRu(sel) + " T" + ToolModulesSC.getEquipmentTier(sel)
                    + " (" + ToolModulesSC.getUsedSlots(sel) + "/" + ToolModulesSC.getMaxSlots(sel) + ")";
        } else {
            caption = slotName(selectedSlot) + ": пусто";
        }
        TextFitSC.drawCentered(g, font, caption, x + 74, y + 186, 130, sel.isEmpty() ? DIM : CYAN);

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
        g.fill(x + PANEL_X, y + 36, x + PANEL_R, y + 174, FRAME);
        g.fill(x + PANEL_X + 1, y + 37, x + PANEL_R - 1, y + 173, CARD_BG);

        switch (tab()) {
            case 0 -> renderAssemblyTab(g, x, y, mx, my);
            case 1 -> renderChipsTab(g, x, y, mx, my);
            default -> renderTanksTab(g, x, y, mx, my, anim);
        }

        // Bottom-left Upgrades label & Bottom-right summary
        TextFitSC.drawCentered(g, font, "Улучшения (4)", x + 56, y + 203, 96, 0xFF23323C);
        renderBottomRightSummary(g, x, y);
    }

    private void renderAssemblyTab(GuiGraphics g, int x, int y, double mx, double my) {
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        boolean isTool = ToolModulesSC.isModularEquipment(sel);

        if (isTool) {
            // Tool / Blade / Weapon / EMP Assembly Telemetry Card
            g.fill(x + 151, y + 40, x + 397, y + 132, 0xFF1F4658);
            g.fill(x + 152, y + 41, x + 396, y + 131, 0xFF07131C);
            g.renderItem(sel, x + 156, y + 46);
            TextFitSC.draw(g, font, sel.getHoverName().getString(), x + 176, y + 46, 214, CYAN);
            int tier = ToolModulesSC.getEquipmentTier(sel);
            int used = ToolModulesSC.getUsedSlots(sel);
            int max = ToolModulesSC.getMaxSlots(sel);
            g.drawString(font, "Тир: T" + tier + " | Слоты чипов: " + used + " / " + max,
                    x + 176, y + 57, AMBER, false);

            if (sel.getItem() instanceof IEnergyItemSC euItem) {
                long e = euItem.getEnergy(sel);
                long em = Math.max(1L, euItem.getMaxEnergy(sel));
                int pct = (int) (e * 100L / em);
                g.drawString(font, "Заряд EU: " + fmt(e) + " / " + fmt(em) + " (" + pct + "%)",
                        x + 156, y + 74, CYAN, false);
                drawMiniBar(g, x + 156, y + 84, 234, 6, (float) e / em, CYAN);
            }
            int heatPct = ToolModulesSC.getHeatPercent(sel);
            g.drawString(font, "Нагрев: " + heatPct + "%", x + 156, y + 95,
                    heatPct >= 75 ? RED : heatPct >= 45 ? AMBER : GREEN, false);

            String modeLine = "";
            if (sel.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC) {
                modeLine = "Двуручник: " + (ItemBladeSC.isActive(sel) ? "ВКЛ" : "ВЫКЛ")
                        + " | Приём: " + com.sc.item.GreatswordCombatSC.selectedActionNameRu(sel);
            } else if (sel.getItem() instanceof ItemBladeSC) {
                modeLine = "Клинок: " + (ItemBladeSC.isActive(sel) ? "ВКЛ" : "ВЫКЛ")
                        + " | Форма: " + ItemBladeSC.getForm(sel).ruName();
            } else if (sel.getItem() instanceof ItemDrillSC d) {
                int sz = 2 * d.getAreaRadius(sel) + 1;
                modeLine = "Зона: " + sz + "x" + sz + (d.isSilkMode(sel) ? " | Шёлк" : "");
            } else if (sel.getItem() instanceof ItemSawSC sw) {
                modeLine = "Валка: " + (sw.isTreeMode(sel) ? "ВКЛ" : "ВЫКЛ");
            } else if (sel.getItem() instanceof ItemEmpGunSC gun) {
                modeLine = "Режим ЭМИ: " + gun.getMode(sel).ruName;
            }
            if (!modeLine.isEmpty()) {
                g.drawString(font, modeLine, x + 156, y + 107, 0xFFD0F0FF, false);
            }
            TextFitSC.draw(g, font, "Кладите чип/модуль в слот ниже -> [Установить]", x + 156, y + 120, 236, DIM);
        } else {
            boolean isChest = armor != null && armor.getSlotType() == ArmorItem.Type.CHESTPLATE;
            ArmorCoreKind core = armor != null ? ItemEnergyArmorSC.getCore(sel) : null;

            g.fill(x + 151, y + 40, x + 397, y + 90, 0xFF1F4658);
            g.fill(x + 152, y + 41, x + 396, y + 89, 0xFF07131C);
            g.drawString(font, "Энергоядро (только нагрудник)", x + 156, y + 44, CYAN, false);

            if (isChest && core != null) {
                g.renderItem(new ItemStack(SCContent7.core(core).get()), x + 156, y + 58);
                g.drawString(font, core.ruName() + " (+" + core.euPerTick() + " EU/t)", x + 178, y + 57, AMBER, false);
                int d2 = armor.getGasMb(sel, "deuterium");
                int d2Cap = Math.max(1, armor.getGasCapacityMb(sel, "deuterium"));
                drawMiniBar(g, x + 178, y + 68, 130, 6, (float) d2 / d2Cap, 0xFFFFA838);
                g.drawString(font, "D2 " + (d2 * 100 / d2Cap) + "%", x + 314, y + 67, 0xFFFFD080, false);

                int mode = ItemEnergyArmorSC.getCoreMode(sel);
                String[] mNames = {"АВТО", "ВКЛ", "ВЫКЛ"};
                for (int m = 0; m < 3; m++) {
                    int bx = 178 + m * 38;
                    boolean act = mode == m;
                    drawBtn(g, x + bx, y + 76, 36, 11, mNames[m],
                            act ? CYAN : FRAME, act ? 0xFF154659 : 0xFF0D202D, act ? 0xFFFFFFFF : DIM,
                            GuiBigSC.isOver(bx, 76, 36, 11, mx, my));
                }
                drawBtn(g, x + 300, y + 76, 88, 11, "Извлечь ядро",
                        0xFF6B3A42, 0xFF28141A, RED, GuiBigSC.isOver(300, 76, 88, 11, mx, my));
            } else {
                String msg = !isChest
                        ? "Выберите нагрудник слева для установки ядра"
                        : "Ядро не установлено (положите ядро в слот ниже)";
                TextFitSC.draw(g, font, msg, x + 156, y + 60, 236, DIM);
            }

            // Middle Card: Armor Telemetry + Mandatory He Coolant
            g.fill(x + 151, y + 94, x + 397, y + 132, 0xFF1F4658);
            g.fill(x + 152, y + 95, x + 396, y + 131, 0xFF07131C);
            if (armor != null) {
                long eu = armor.getEnergy(sel);
                long maxEu = Math.max(1L, armor.getMaxEnergy(sel));
                int he = armor.getGasMb(sel, "liquid_helium");
                int heCap = Math.max(1, armor.getGasCapacityMb(sel, "liquid_helium"));
                boolean active = armor.canOperate(sel);
                g.drawString(font, "Заряд: " + (eu * 100L / maxEu) + "% | Барьер EU: "
                        + (active ? "АКТИВЕН" : "ОТКЛ (нужен EU+He)"),
                        x + 156, y + 99, active ? GREEN : AMBER, false);
                g.drawString(font, "Жидкий гелий (He): " + he + " / " + heCap + " mB",
                        x + 156, y + 111, he > 0 ? CYAN : RED, false);
                drawMiniBar(g, x + 156, y + 122, 234, 5, (float) he / heCap, he > 0 ? CYAN : RED);
            } else {
                g.drawString(font, "Положите броню, меч, бур, пилу или ПЭ-1 слева", x + 156, y + 109, DIM, false);
            }
        }

        // Bottom Action Strip with slot 4 (Module/Chip/Core/EMP input)
        Slot modSlot = menu.getSlot(4);
        GuiHoloSC.slot(g, x + modSlot.x, y + modSlot.y, modSlot.hasItem());
        drawBtn(g, x + 178, y + 139, 96, 14, "Установить",
                modSlot.hasItem() ? GREEN : FRAME, 0xFF0E2B2A,
                modSlot.hasItem() ? GREEN : DIM,
                GuiBigSC.isOver(178, 139, 96, 14, mx, my));
        drawBtn(g, x + 280, y + 139, 116, 14, "Зарядить / Заправить",
                powerOn() ? CYAN : FRAME, 0xFF102A3A, powerOn() ? CYAN : DIM,
                GuiBigSC.isOver(280, 139, 116, 14, mx, my));
        TextFitSC.draw(g, font, "Станция MV: Нано / Квант (T1-T2), оружие и ПЭ-1", x + 154, y + 160, 240, DIM);
    }

    private void renderChipsTab(GuiGraphics g, int x, int y, double mx, double my) {
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        boolean isTool = ToolModulesSC.isModularEquipment(sel);

        if (isTool) {
            List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(sel);
            List<EmpModuleKind> eMods = sel.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(sel) : List.of();
            int used = tChips.size() + eMods.size();
            int maxSlots = ToolModulesSC.getMaxSlots(sel);
            g.drawString(font, "Модули: " + slotName(selectedSlot) + " (" + used + "/" + maxSlots + " сл.) - T1-T2",
                    x + 152, y + 40, AMBER, false);

            // 3x4 Matrix (12 cells: covers all tool/weapon/EMP slots cleanly)
            for (int idx = 0; idx < 12; idx++) {
                int col = idx % 4, row = idx / 4;
                int cx = 151 + col * 62;
                int cy = 51 + row * 28;
                int cw = 59, ch = 25;
                boolean hot = GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

                if (idx < tChips.size()) {
                    ToolChipKind chip = tChips.get(idx);
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, hot ? AMBER : CYAN);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, hot ? 0xFF173545 : 0xFF0D2330);
                    g.renderItem(new ItemStack(SCContent7.toolChip(chip).get()), x + cx + 2, y + cy + 4);
                    g.drawString(font, "x", x + cx + cw - 8, y + cy + 2, hot ? RED : DIM, false);
                    TextFitSC.draw(g, font, chip.ruName(), x + cx + 20, y + cy + 12, cw - 22, 0xFFEAF8FF);
                } else if (idx - tChips.size() < eMods.size()) {
                    EmpModuleKind mod = eMods.get(idx - tChips.size());
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, hot ? AMBER : GREEN);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, hot ? 0xFF1B3A2C : 0xFF0E241C);
                    g.renderItem(new ItemStack(SCContent7.empModule(mod).get()), x + cx + 2, y + cy + 4);
                    g.drawString(font, "x", x + cx + cw - 8, y + cy + 2, hot ? RED : DIM, false);
                    TextFitSC.draw(g, font, mod.name(), x + cx + 20, y + cy + 12, cw - 22, GREEN);
                } else if (idx < maxSlots) {
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF285568);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF081620);
                    TextFitSC.drawCentered(g, font, "Свободно", x + cx + cw / 2, y + cy + 9, cw - 4, DIM);
                } else {
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF1D2933);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF070F16);
                    TextFitSC.drawCentered(g, font, "---", x + cx + cw / 2, y + cy + 9, cw - 4, 0xFF4A606E);
                }
            }

            Slot modSlot = menu.getSlot(4);
            GuiHoloSC.slot(g, x + modSlot.x, y + modSlot.y, modSlot.hasItem());
            drawBtn(g, x + 178, y + 139, 90, 14, "Установить",
                    modSlot.hasItem() ? GREEN : FRAME, 0xFF0E2B2A, modSlot.hasItem() ? GREEN : DIM,
                    GuiBigSC.isOver(178, 139, 90, 14, mx, my));
            drawBtn(g, x + 274, y + 139, 86, 14, "Снять все",
                    used > 0 ? RED : FRAME, 0xFF24141A, used > 0 ? RED : DIM,
                    GuiBigSC.isOver(274, 139, 86, 14, mx, my));
            TextFitSC.draw(g, font, "Наведите на чип для описания | ЛКМ — снять", x + 154, y + 160, 240, DIM);
            return;
        }

        List<ArmorChipKind> installed = armor != null ? ItemEnergyArmorSC.getInstalledChips(sel) : List.of();
        int maxSlots = armor != null ? ItemEnergyArmorSC.getMaxChipSlots(sel) : 0;

        String hdr = armor != null
                ? "Чипы: " + slotName(selectedSlot) + " (" + installed.size() + "/" + maxSlots + " откр.) - T1-T2"
                : "Выберите броню или инструмент слева";
        g.drawString(font, hdr, x + 152, y + 40, CYAN, false);

        // 3x4 Hybrid Chip Matrix (12 cells — covers Nano 4/6 and Quantum 7/9!)
        for (int idx = 0; idx < 12; idx++) {
            int col = idx % 4, row = idx / 4;
            int cx = 151 + col * 62;
            int cy = 51 + row * 28;
            int cw = 59, ch = 25;
            boolean hot = GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

            if (armor != null && idx < installed.size()) {
                ArmorChipKind chip = installed.get(idx);
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, hot ? AMBER : CYAN);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, hot ? 0xFF173545 : 0xFF0D2330);
                g.renderItem(new ItemStack(SCContent7.chip(chip).get()), x + cx + 2, y + cy + 4);
                g.drawString(font, "x", x + cx + cw - 8, y + cy + 2, hot ? RED : DIM, false);
                String badge = chip.gasShortBadge();
                if (!badge.isEmpty()) {
                    g.drawString(font, badge, x + cx + 20, y + cy + 13, gasColor(chip.requiredGas()), false);
                } else {
                    g.drawString(font, "T" + chip.tier(), x + cx + 20, y + cy + 13, CYAN, false);
                }
            } else if (armor != null && idx < maxSlots) {
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF285568);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF081620);
                TextFitSC.drawCentered(g, font, "Свободно", x + cx + cw / 2, y + cy + 9, cw - 4, DIM);
            } else {
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, 0xFF1D2933);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF070F16);
                String lockTxt = armor == null ? "---" : (idx < 9 ? "Квант" : "Экзо/Синг");
                TextFitSC.drawCentered(g, font, lockTxt, x + cx + cw / 2, y + cy + 9, cw - 4, 0xFF4A606E);
            }
        }

        Slot modSlot = menu.getSlot(4);
        GuiHoloSC.slot(g, x + modSlot.x, y + modSlot.y, modSlot.hasItem());
        drawBtn(g, x + 178, y + 139, 90, 14, "Установить",
                modSlot.hasItem() ? GREEN : FRAME, 0xFF0E2B2A, modSlot.hasItem() ? GREEN : DIM,
                GuiBigSC.isOver(178, 139, 90, 14, mx, my));
        drawBtn(g, x + 274, y + 139, 86, 14, "Снять все",
                !installed.isEmpty() ? RED : FRAME, 0xFF24141A, !installed.isEmpty() ? RED : DIM,
                GuiBigSC.isOver(274, 139, 86, 14, mx, my));

        if (armor != null) {
            int he = armor.getGasMb(sel, "liquid_helium");
            int heCap = Math.max(1, armor.getGasCapacityMb(sel, "liquid_helium"));
            int pct = he * 100 / heCap;
            drawMiniBar(g, x + 152, y + 159, 244, 9, (float) he / heCap, he > 0 ? CYAN : RED);
            TextFitSC.drawCentered(g, font, "Жидкий гелий (He): " + pct + "%", x + 274, y + 160, 236, 0xFFFFFFFF);
        }
    }

    private void renderTanksTab(GuiGraphics g, int x, int y, double mx, double my, float anim) {
        g.drawString(font, "Буфер станции (трубы / капсулы)", x + 152, y + 40, CYAN, false);

        int cap = tankCap();
        for (int i = 0; i < 7; i++) {
            int tx = x + 154 + i * 30;
            int ty = y + 51;
            FluidStack fluid = menu.fluidAt(i).copy();
            GuiTankGaugeSC.drawCompact(g, tx, ty, 20, 44, fluid, cap, false);
            TextFitSC.drawCentered(g, font, GAS_SHORT[i], tx + 10, ty + 45, 26,
                    fluid.isEmpty() ? DIM : GAS_COLORS[i]);
        }

        Slot capSlot = menu.getSlot(5);
        TextFitSC.drawCentered(g, font, "Капс.", x + capSlot.x + 8, y + 45, 24, DIM);
        GuiHoloSC.slot(g, x + capSlot.x, y + capSlot.y, capSlot.hasItem());

        g.fill(x + 151, y + 107, x + 397, y + 108, FRAME);
        ItemStack sel = selectedStack();
        ItemEnergyArmorSC armor = sel.getItem() instanceof ItemEnergyArmorSC a ? a : null;
        g.drawString(font, "Баки детали (динамические):", x + 152, y + 111, CYAN, false);

        drawBtn(g, x + 306, y + 109, 90, 11,
                autoFill() ? "Автозапр: ВКЛ" : "Автозапр: ВЫКЛ",
                autoFill() ? GREEN : FRAME, autoFill() ? 0xFF0E2C24 : 0xFF19222A,
                autoFill() ? GREEN : DIM,
                GuiBigSC.isOver(306, 109, 90, 11, mx, my));

        if (armor != null) {
            List<String> unlocked = armor.getUnlockedGases(sel);
            for (int i = 0; i < Math.min(4, unlocked.size()); i++) {
                String gas = unlocked.get(i);
                int amt = armor.getGasMb(sel, gas);
                int max = Math.max(1, armor.getGasCapacityMb(sel, gas));
                int gy = y + 123 + i * 11;
                String lbl = gasName(gas) + ": " + (amt * 100 / max) + "%";
                drawMiniBar(g, x + 152, gy, 244, 9, (float) amt / max, gasColor(gas));
                TextFitSC.draw(g, font, lbl, x + 155, gy + 1, 238, 0xFFFFFFFF);
            }
        } else {
            g.drawString(font, "Выберите деталь брони слева (инструменты не требуют газов)", x + 152, y + 132, DIM, false);
        }
    }

    private void renderBottomRightSummary(GuiGraphics g, int x, int y) {
        g.fill(x + 318, y + 183, x + 436, y + 258, 0xFF35434E);
        g.fill(x + 319, y + 184, x + 435, y + 257, 0xFF0B1822);
        g.drawString(font, "Сводка MV", x + 324, y + 188, CYAN, false);
        g.drawString(font, "Питание: " + (powerOn() ? "ВКЛ" : "ВЫКЛ"), x + 324, y + 201, powerOn() ? GREEN : RED, false);
        g.drawString(font, "EU: " + fmt(menu.value(0)), x + 324, y + 213, 0xFFEAF8FF, false);
        g.drawString(font, "Автозапр: " + (autoFill() ? "ДА" : "НЕТ"), x + 324, y + 225, autoFill() ? GREEN : DIM, false);
        TextFitSC.draw(g, font, "Экзо/Синг -> Синг. ст.", x + 324, y + 241, 108, AMBER);
    }

    private void drawWideWindow(GuiGraphics g, int x, int y) {
        g.drawManaged(() -> {
            g.fill(x, y, x + W, y + H, 0xFF242D35);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFA8B5C0, 0xFF84939F);
            g.fill(x + 1, y + 1, x + W - 1, y + 3, 0xFFD8E1E8);
            g.fill(x + 1, y + 3, x + 3, y + H - 3, 0xFFD8E1E8);
            g.fill(x + W - 3, y + 3, x + W - 1, y + H - 1, 0xFF53616D);
            g.fill(x + 3, y + H - 3, x + W - 3, y + H - 1, 0xFF53616D);
            g.fill(x + 4, y + 4, x + W - 4, y + 18, 0xFF202C36);
            g.fill(x + 6, y + 20, x + 405, y + 178, 0xFF1F3846);
            g.fill(x + 7, y + 21, x + 404, y + 177, 0xFF07131C);
            g.fill(x + 7, y + 180, x + W - 7, y + 181, 0xFF53616D);
            g.fill(x + 7, y + 181, x + W - 7, y + 182, 0xFFD8E1E8);
            for (int i = 0; i < 4; i++) {
                GuiBigSC.pocket(g, x + Phase7MenusSC.WIDE_UPG_X + i * 20, y + Phase7MenusSC.WIDE_UPG_Y);
            }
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
            int r = (((color >> 16) & 0xFF) * 55) / 100;
            int gr = (((color >> 8) & 0xFF) * 55) / 100;
            int b = ((color & 0xFF) * 55) / 100;
            int body = 0xFF000000 | (r << 16) | (gr << 8) | b;
            g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, body);
            g.fill(x + 1, y + h - 2, x + 1 + fill, y + h - 1, color);
        }
    }

    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderScaled(g, mouseX, mouseY, partialTick);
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
        if (GuiBigSC.isOver(gx, SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W, 136, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Энергия станции").withStyle(ChatFormatting.AQUA),
                    Component.literal(fmt(menu.value(0)) + " / " + fmt(menu.value(1)) + " EU").withStyle(ChatFormatting.WHITE)
            ), mouseX, mouseY);
            return;
        }
        if (GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal(selectedSlot >= 6 ? "3D-превью снаряжения" : "3D-манекен брони").withStyle(ChatFormatting.AQUA),
                    Component.literal("ЛКМ - вращать | ПКМ - сброс ракурса").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }
        if (tab() == 1) {
            ItemStack sel = selectedStack();
            if (sel.getItem() instanceof ItemEnergyArmorSC) {
                List<ArmorChipKind> installed = ItemEnergyArmorSC.getInstalledChips(sel);
                for (int idx = 0; idx < installed.size() && idx < 12; idx++) {
                    int cx = 151 + (idx % 4) * 62, cy = 51 + (idx / 4) * 28;
                    if (GuiBigSC.isOver(cx, cy, 59, 25, mx, my)) {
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
            } else if (ToolModulesSC.isModularEquipment(sel)) {
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(sel);
                List<EmpModuleKind> eMods = sel.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(sel) : List.of();
                int total = tChips.size() + eMods.size();
                for (int idx = 0; idx < total && idx < 12; idx++) {
                    int cx = 151 + (idx % 4) * 62, cy = 51 + (idx / 4) * 28;
                    if (GuiBigSC.isOver(cx, cy, 59, 25, mx, my)) {
                        List<Component> lines = new ArrayList<>();
                        if (idx < tChips.size()) {
                            ToolChipKind c = tChips.get(idx);
                            lines.add(Component.literal(c.ruName() + " [T" + c.tier() + "]").withStyle(ChatFormatting.AQUA));
                            lines.add(Component.literal(c.ruSummary()).withStyle(ChatFormatting.GRAY));
                            if (c.euCost() > 0) lines.add(Component.literal("Расход: " + c.euCost() + " EU").withStyle(ChatFormatting.GOLD));
                        } else {
                            EmpModuleKind m = eMods.get(idx - tChips.size());
                            lines.add(Component.literal(ToolModulesSC.empModuleRuName(m)).withStyle(ChatFormatting.GREEN));
                            lines.add(Component.literal(ToolModulesSC.empModuleRuDesc(m)).withStyle(ChatFormatting.GRAY));
                        }
                        lines.add(Component.literal("ЛКМ - извлечь модуль").withStyle(ChatFormatting.YELLOW));
                        g.renderComponentTooltip(font, lines, mouseX, mouseY);
                        return;
                    }
                }
            }
        }
        if (tab() == 2) {
            int cap = tankCap();
            for (int i = 0; i < 7; i++) {
                if (GuiBigSC.isOver(154 + i * 30, 51, 20, 52, mx, my)) {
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

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;

        if (GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            if (button == 0) { drag3D = true; userRotated3D = true; return true; }
            if (button == 1) { yaw3D = -22F; pitch3D = 6F; userRotated3D = false; return true; }
        }
        if (button == 0 && powerWidget.mouseClicked(mouseX, mouseY, button,
                x + POWER_SHIFT, y, menu.containerId, menu.getMenuBlockPos())) {
            return true;
        }
        if (button == 0) {
            // Select any of the 7 equipment slots (0..3 armor, 6..8 blade/drill/saw)
            for (int slotIdx : EQUIP_SLOTS) {
                Slot s = menu.getSlot(slotIdx);
                if (GuiBigSC.isOver(s.x - 2, s.y - 2, 20, 20, mx, my)) {
                    selectedSlot = slotIdx;
                    break;
                }
            }
            for (int t = 0; t < TABS.length; t++) {
                if (GuiBigSC.isOver(TAB_X + t * (TAB_W + 2), TAB_Y, TAB_W, TAB_H, mx, my)) {
                    switchTab(t);
                    return true;
                }
            }
            if (tab() == 0) {
                ItemStack sel = selectedStack();
                if (ItemEnergyArmorSC.getCore(sel) != null) {
                    for (int m = 0; m < 3; m++) {
                        if (GuiBigSC.isOver(178 + m * 38, 76, 36, 11, mx, my)) {
                            sendBtn(Phase7MenusSC.BTN_CORE_MODE, (selectedSlot << 4) | m);
                            return true;
                        }
                    }
                    if (GuiBigSC.isOver(300, 76, 88, 11, mx, my)) {
                        sendBtn(Phase7MenusSC.BTN_EJECT_CORE, selectedSlot);
                        return true;
                    }
                }
                if (GuiBigSC.isOver(178, 139, 96, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_INSTALL_CHIP, selectedSlot);
                    return true;
                }
                if (GuiBigSC.isOver(280, 139, 116, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_CHARGE_ALL, 0);
                    return true;
                }
            }
            if (tab() == 1) {
                ItemStack sel = selectedStack();
                if (sel.getItem() instanceof ItemEnergyArmorSC) {
                    List<ArmorChipKind> installed = ItemEnergyArmorSC.getInstalledChips(sel);
                    for (int idx = 0; idx < installed.size() && idx < 12; idx++) {
                        int cx = 151 + (idx % 4) * 62, cy = 51 + (idx / 4) * 28;
                        if (GuiBigSC.isOver(cx, cy, 59, 25, mx, my)) {
                            sendBtn(Phase7MenusSC.BTN_EJECT_CHIP, (selectedSlot << 8) | installed.get(idx).ordinal());
                            return true;
                        }
                    }
                } else if (ToolModulesSC.isModularEquipment(sel)) {
                    List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(sel);
                    List<EmpModuleKind> eMods = sel.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(sel) : List.of();
                    int total = tChips.size() + eMods.size();
                    for (int idx = 0; idx < total && idx < 12; idx++) {
                        int cx = 151 + (idx % 4) * 62, cy = 51 + (idx / 4) * 28;
                        if (GuiBigSC.isOver(cx, cy, 59, 25, mx, my)) {
                            if (idx < tChips.size()) {
                                sendBtn(Phase7MenusSC.BTN_EJECT_TOOL_CHIP, (selectedSlot << 8) | tChips.get(idx).ordinal());
                            } else {
                                sendBtn(Phase7MenusSC.BTN_EJECT_EMP_MOD, (selectedSlot << 8) | eMods.get(idx - tChips.size()).ordinal());
                            }
                            return true;
                        }
                    }
                }
                if (GuiBigSC.isOver(178, 139, 90, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_INSTALL_CHIP, selectedSlot);
                    return true;
                }
                if (GuiBigSC.isOver(274, 139, 86, 14, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_REMOVE_ALL_CHIPS, selectedSlot);
                    return true;
                }
            }
            if (tab() == 2) {
                if (GuiBigSC.isOver(306, 109, 90, 11, mx, my)) {
                    sendBtn(Phase7MenusSC.BTN_TOGGLE_AUTOFILL, 0);
                    return true;
                }
            }
        }
        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    @Override protected boolean onScaledMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (drag3D && button == 0) {
            yaw3D = (yaw3D + (float) dragX * 2.0F) % 360.0F;
            pitch3D = Math.clamp(pitch3D - (float) dragY * 1.1F, -28.0F, 28.0F);
            return true;
        }
        return super.onScaledMouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override protected boolean onScaledMouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) drag3D = false;
        return super.onScaledMouseReleased(mouseX, mouseY, button);
    }
}
