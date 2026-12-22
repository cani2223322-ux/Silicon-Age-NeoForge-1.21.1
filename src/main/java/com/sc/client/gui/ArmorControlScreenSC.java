package com.sc.client.gui;

import com.sc.client.ArmorKeyBindsSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent7;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.ToolModulesSC;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Overall Armor & Equipment Control Console (Key [K] — Variant M2, 434x262).
 * Features:
 * - Top telemetry bar (EU / He / Heat / Core / Power Mode)
 * - 7 Armor tabs + dynamic 8th Tool/Weapon/EMP tab ([Клинок]/[Бур]/[Пила]/[Оружие]/[ПЭ-1])
 * - Compact 2-column chip cards fitting up to 14 chips simultaneously (all L5 chestplate slots!)
 * - Full hover tooltip on EVERY armor & tool chip explaining exactly what it does
 * - Per-function keybind buttons ([Кл:]) powered by ArmorKeyBindsSC
 */
public final class ArmorControlScreenSC extends Screen {

    private static final int W = 434;
    private static final int H = 262;

    private static final String[] BASE_TABS = {"Шлем", "Нагрудник", "Поножи", "Ботинки", "Газы", "Режимы", "Синг. ур."};
    private static final EquipmentSlot[] EQS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String[] PIECE_NAMES = {"Шлем", "Нагрудник", "Поножи", "Ботинки"};

    private static final int CYAN = 0xFF5CEBFF;
    private static final int VIOLET = 0xFFB870FF;
    private static final int GREEN = 0xFF64FFAC;
    private static final int AMBER = 0xFFFFC54D;
    private static final int RED = 0xFFFF697E;
    private static final int DIM = 0xFF839CAB;
    private static final int FRAME = 0xFF28485C;

    private int activeTab = 1;
    private int leftPos, topPos;
    private String listeningBindId = null;

    public ArmorControlScreenSC() {
        super(Component.literal("Консоль управления бронёй и снаряжением"));
    }

    private int heldToolHand(Player p) {
        if (ToolModulesSC.isModularEquipment(p.getMainHandItem())) return 0;
        if (ToolModulesSC.isModularEquipment(p.getOffhandItem())) return 1;
        return -1;
    }

    private int heldOffhandExtra(Player p) {
        return ToolModulesSC.isModularEquipment(p.getMainHandItem())
                && ToolModulesSC.isModularEquipment(p.getOffhandItem()) ? 1 : -1;
    }

    private ItemStack toolStackForTab(Player p, int tabIdx) {
        if (tabIdx == 7) {
            int h = heldToolHand(p);
            return h == 0 ? p.getMainHandItem() : h == 1 ? p.getOffhandItem() : ItemStack.EMPTY;
        }
        if (tabIdx == 8 && heldOffhandExtra(p) == 1) {
            return p.getOffhandItem();
        }
        return ItemStack.EMPTY;
    }

    private int toolHandForTab(Player p, int tabIdx) {
        if (tabIdx == 7) return heldToolHand(p);
        if (tabIdx == 8) return heldOffhandExtra(p);
        return -1;
    }

    @Override
    protected void init() {
        leftPos = (width - W) / 2;
        topPos = (height - H) / 2;
        Player p = Minecraft.getInstance().player;
        if (p != null) {
            boolean foundArmor = false;
            for (int i = 0; i < 4; i++) {
                if (p.getItemBySlot(EQS[i]).getItem() instanceof ItemEnergyArmorSC) {
                    activeTab = i;
                    foundArmor = true;
                    break;
                }
            }
            if (!foundArmor && heldToolHand(p) >= 0) {
                activeTab = 7;
            }
        }
    }

    @Override public boolean isPauseScreen() { return false; }

    private Player player() { return Minecraft.getInstance().player; }

    private String[] currentTabs(Player p) {
        ItemStack t1 = toolStackForTab(p, 7);
        ItemStack t2 = toolStackForTab(p, 8);
        if (!t1.isEmpty() && !t2.isEmpty()) {
            String[] out = new String[9];
            System.arraycopy(BASE_TABS, 0, out, 0, 7);
            out[7] = ToolModulesSC.getEquipmentCategoryRu(t1);
            out[8] = ToolModulesSC.getEquipmentCategoryRu(t2);
            return out;
        }
        if (!t1.isEmpty()) {
            String[] out = new String[8];
            System.arraycopy(BASE_TABS, 0, out, 0, 7);
            out[7] = ToolModulesSC.getEquipmentCategoryRu(t1);
            return out;
        }
        return BASE_TABS;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        Player p = player();
        if (p == null) return;

        String[] tabs = currentTabs(p);
        if (activeTab >= tabs.length) activeTab = 1;

        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;

        g.drawManaged(() -> {
            g.fill(x, y, x + W, y + H, 0xFF101822);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFF1A2532, 0xFF111822);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + 3, CYAN, VIOLET);
            g.fill(x + 6, y + 24, x + W - 6, y + 25, FRAME);
            g.fill(x + 8, y + 44, x + 124, y + H - 8, FRAME);
            g.fill(x + 9, y + 45, x + 123, y + H - 9, 0xFF0A131C);
            g.fill(x + 128, y + 44, x + W - 8, y + H - 8, FRAME);
            g.fill(x + 129, y + 45, x + W - 9, y + H - 9, 0xFF0A131C);
        });

        renderTelemetryHeader(g, p, x, y, mx, my);

        int gap = 2;
        int tabW = (W - 16 - gap * (tabs.length - 1)) / tabs.length;
        for (int t = 0; t < tabs.length; t++) {
            int tx = 8 + t * (tabW + gap);
            boolean act = t == activeTab;
            boolean isToolTab = t >= 7;
            boolean hot = GuiBigSC.isOver(tx, 28, tabW, 14, mx, my);
            int actBorder = isToolTab ? AMBER : CYAN;
            g.fill(x + tx, y + 28, x + tx + tabW, y + 42, act ? actBorder : hot ? 0xFF4C8BA6 : FRAME);
            g.fill(x + tx + 1, y + 29, x + tx + tabW - 1, y + 41,
                    act ? (isToolTab ? 0xFF3A280E : 0xFF133648) : hot ? 0xFF0F2430 : 0xFF0B1620);
            TextFitSC.drawCentered(g, font, tabs[t], x + tx + tabW / 2, y + 31, tabW - 4,
                    act ? 0xFFFFFFFF : isToolTab ? AMBER : hot ? CYAN : DIM);
        }

        renderLeftSidebar(g, p, x, y, mx, my);

        if (activeTab < 4) {
            renderPieceTab(g, p, activeTab, x, y, mx, my);
        } else if (activeTab == 4) {
            renderGasesTab(g, p, x, y);
        } else if (activeTab == 5) {
            renderModesTab(g, p, x, y, mx, my);
        } else if (activeTab == 6) {
            renderSingularTab(g, p, x, y);
        } else {
            renderToolTab(g, p, x, y, mx, my);
        }

        // Floating rich hover tooltips over every armor & tool chip card!
        renderHoverTooltips(g, p, mouseX, mouseY, mx, my);
    }

    private void renderTelemetryHeader(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        g.drawString(font, "Консоль [K]", x + 10, y + 9, 0xFFEAF8FF, false);

        long totalEu = 0, maxEu = 0;
        int totalHe = 0, maxHe = 0;
        int maxHeatPct = 0;
        boolean overheated = false;
        for (EquipmentSlot eq : EQS) {
            ItemStack s = p.getItemBySlot(eq);
            if (s.getItem() instanceof ItemEnergyArmorSC a) {
                totalEu += a.getEnergy(s);
                maxEu += a.getMaxEnergy(s);
                totalHe += a.getGasMb(s, "liquid_helium");
                maxHe += a.getGasCapacityMb(s, "liquid_helium");
                maxHeatPct = Math.max(maxHeatPct, a.getHeatPercent(s));
                overheated |= ItemEnergyArmorSC.isOverheated(s);
            }
        }
        int euPct = maxEu > 0 ? (int) (totalEu * 100L / maxEu) : 0;
        int hePct = maxHe > 0 ? (totalHe * 100 / maxHe) : 0;

        drawPill(g, x + 76, y + 6, 56, 14, "EU:" + euPct + "%", CYAN, 0xFF0B2230);
        drawPill(g, x + 136, y + 6, 54, 14, "He:" + hePct + "%", hePct > 0 ? 0xFF68E8FF : RED, 0xFF0B2230);

        int heatCol = (overheated || maxHeatPct >= 80) ? RED : maxHeatPct >= 50 ? AMBER : GREEN;
        drawPill(g, x + 194, y + 6, 68, 14,
                overheated ? "ПЕРЕГРЕВ" : ("Нагр:" + maxHeatPct + "%"),
                heatCol, overheated ? 0xFF3A121A : 0xFF111C24);

        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        String coreTxt = core != null
                ? "Ядро:" + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                : "Ядро:нет";
        drawPill(g, x + 266, y + 6, 80, 14, coreTxt,
                core != null ? AMBER : DIM,
                GuiBigSC.isOver(266, 6, 80, 14, mx, my) ? 0xFF332610 : 0xFF1C170D);

        int pMode = ItemEnergyArmorSC.getPowerMode(chest);
        int pmCol = pMode == EnergyArmorAndPasteSC.POWER_COMBAT ? RED
                : pMode == EnergyArmorAndPasteSC.POWER_ECO ? GREEN : CYAN;
        drawPill(g, x + 350, y + 6, 76, 14, ItemEnergyArmorSC.powerModeName(pMode),
                pmCol, GuiBigSC.isOver(350, 6, 76, 14, mx, my) ? 0xFF281822 : 0xFF16131D);
    }

    private void renderLeftSidebar(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        int px = x + 12, py = y + 48, pw = 108, ph = 80;
        g.fill(px, py, px + pw, py + ph, 0xFF193546);
        g.fill(px + 1, py + 1, px + pw - 1, py + ph - 1, 0xFF060E16);

        float yaw = ((Util.getMillis() % 18000L) / 50.0F) % 360.0F;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).rotateY((float) Math.toRadians(yaw * 0.6F));
        g.enableScissor(px + 1, py + 1, px + pw - 1, py + ph - 1);
        try {
            g.flush();
            InventoryScreen.renderEntityInInventory(
                    g, px + pw * 0.5F, py + ph * 0.92F, 28.0F,
                    new Vector3f(0.0F, 0.0F, 0.0F), rot, null, p);
            g.flush();
        } finally {
            g.disableScissor();
        }

        for (int i = 0; i < 4; i++) {
            int cy = 132 + i * 24;
            ItemStack s = p.getItemBySlot(EQS[i]);
            boolean act = activeTab == i;
            boolean hot = GuiBigSC.isOver(12, cy, 108, 22, mx, my);
            g.fill(x + 12, y + cy, x + 120, y + cy + 22, act ? CYAN : hot ? 0xFF4B8CA6 : FRAME);
            g.fill(x + 13, y + cy + 1, x + 119, y + cy + 21, act ? 0xFF123244 : 0xFF0C1824);
            if (!s.isEmpty()) g.renderItem(s, x + 15, y + cy + 3);

            if (s.getItem() instanceof ItemEnergyArmorSC a) {
                int pct = (int) (a.getEnergy(s) * 100L / Math.max(1L, a.getMaxEnergy(s)));
                boolean ok = a.canOperate(s);
                g.drawString(font, PIECE_NAMES[i], x + 34, y + cy + 3, 0xFFEAF8FF, false);
                g.drawString(font, pct + "%", x + 92, y + cy + 3, ok ? CYAN : AMBER, false);
                drawBar(g, x + 34, y + cy + 14, 82, 4, pct / 100.0F, ok ? CYAN : RED);
            } else {
                g.drawString(font, PIECE_NAMES[i] + " (нет)", x + 34, y + cy + 7, DIM, false);
            }
        }

        g.drawString(font, "Подсветка:", x + 12, y + 232, DIM, false);
        int curCol = ItemEnergyArmorSC.getGlowColorIndex(p.getItemBySlot(EquipmentSlot.CHEST));
        for (int i = 0; i < EnergyArmorAndPasteSC.GLOW_COLORS.length; i++) {
            int dx = 12 + i * 11;
            int dy = 242;
            int rgb = EnergyArmorAndPasteSC.GLOW_COLORS[i];
            int fill = rgb == 0 ? 0xFF39D8FF : (0xFF000000 | rgb);
            g.fill(x + dx, y + dy, x + dx + 9, y + dy + 8, i == curCol ? 0xFFFFFFFF : FRAME);
            g.fill(x + dx + 1, y + dy + 1, x + dx + 8, y + dy + 7, fill);
        }
    }

    private void renderPieceTab(GuiGraphics g, Player p, int slotIdx, int x, int y, double mx, double my) {
        ItemStack piece = p.getItemBySlot(EQS[slotIdx]);
        if (!(piece.getItem() instanceof ItemEnergyArmorSC a)) {
            TextFitSC.drawCentered(g, font, "На слоте \"" + PIECE_NAMES[slotIdx] + "\" нет энергоброни Silicon Age",
                    x + 276, y + 135, 280, DIM);
            return;
        }
        List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
        String hdr = PIECE_NAMES[slotIdx] + " " + a.getSuit().ruName()
                + " | Чипов: " + chips.size() + "/" + ItemEnergyArmorSC.getMaxChipSlots(piece)
                + " (наведите на чип для описания)";
        TextFitSC.draw(g, font, hdr, x + 136, y + 49, 286, CYAN);

        if (chips.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Чипы не установлены (вставьте их на Станции обслуживания)",
                    x + 276, y + 132, 280, DIM);
        } else {
            // 7 rows x 2 cols = 14 compact cards (fits EVERY slot even on Singular L5 Chestplate!)
            for (int i = 0; i < Math.min(14, chips.size()); i++) {
                ArmorChipKind c = chips.get(i);
                int col = i % 2, row = i / 2;
                int cx = 135 + col * 145;
                int cy = 62 + row * 25;
                int cw = 141, ch = 23;
                boolean disabled = ItemEnergyArmorSC.isChipDisabled(piece, c);
                boolean active = a.canUseChip(piece, c);
                boolean instant = ArmorKeyBindsSC.isInstantSkill(c);
                boolean hot = GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

                int border = hot ? 0xFFFFFFFF : (!c.toggleable() ? 0xFF3E687A : disabled ? 0xFF384550 : active ? GREEN : AMBER);
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, border);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, disabled ? 0xFF0C1218 : 0xFF0F202C);
                g.renderItem(new ItemStack(SCContent7.chip(c).get()), x + cx + 2, y + cy + 3);
                TextFitSC.draw(g, font, c.ruName(), x + cx + 20, y + cy + 3, 76, disabled ? DIM : 0xFFEAF8FF);

                String stateLbl = !c.toggleable() ? "ПАСС" : instant ? "ПУСК" : disabled ? "ВЫКЛ" : active ? "ВКЛ" : "НЕТ";
                int stateCol = !c.toggleable() ? CYAN : instant ? AMBER : disabled ? DIM : active ? GREEN : RED;
                g.drawString(font, stateLbl, x + cx + cw - font.width(stateLbl) - 3, y + cy + 3, stateCol, false);

                if (c.toggleable()) {
                    String bindId = ArmorKeyBindsSC.keyForChip(c);
                    boolean listening = bindId.equals(listeningBindId);
                    int bx = cx + cw - 46, by = cy + 12, bw = 44, bh = 10;
                    boolean bHot = GuiBigSC.isOver(bx, by, bw, bh, mx, my);
                    int[] curBind = ArmorKeyBindsSC.get(bindId);
                    boolean conflict = !listening && curBind != null && !ArmorKeyBindsSC.conflicts(bindId).isEmpty();
                    String bTxt = listening ? "..." : ("Кл:" + ArmorKeyBindsSC.describe(curBind));
                    int bBorder = listening ? AMBER : conflict ? RED : bHot ? CYAN : 0xFF355C70;
                    int bBg = listening ? 0xFF3D2A0C : bHot ? 0xFF173D50 : 0xFF0A1822;
                    int bFg = listening ? AMBER : conflict ? RED : curBind != null ? CYAN : DIM;
                    g.fill(x + bx, y + by, x + bx + bw, y + by + bh, bBorder);
                    g.fill(x + bx + 1, y + by + 1, x + bx + bw - 1, y + by + bh - 1, bBg);
                    TextFitSC.drawCentered(g, font, bTxt, x + bx + bw / 2, y + by + 1, bw - 2, bFg);
                }

                String sub = c.requiredGas() != null
                        ? (c.gasShortBadge() + ":" + a.getGasMb(piece, c.requiredGas()))
                        : (c.euCost() > 0 ? (c.euCost() + " EU") : "Пасс.");
                TextFitSC.draw(g, font, sub, x + cx + 20, y + cy + 13, 68, DIM);
            }
        }

        boolean heOk = a.getGasMb(piece, "liquid_helium") > 0;
        boolean jam = ItemEnergyArmorSC.isJammed(piece);
        boolean over = ItemEnergyArmorSC.isOverheated(piece);
        String foot = listeningBindId != null
                ? "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc/Backspace - сброс"
                : jam ? "ЭМИ-ПОДАВЛЕНИЕ ПЭ-1! Системы временно отключены"
                : over ? "ПЕРЕГРЕВ БРОНИ (" + a.getHeatPercent(piece) + "%)! Остывание до 60%..."
                : heOk ? "ЛКМ - ВКЛ/ВЫКЛ | [Кл:] - бинд (ПКМ - сброс) | Нагрев: " + a.getHeatPercent(piece) + "%"
                : "НЕТ ЖИДКОГО ГЕЛИЯ (He)! Работает только физическая оболочка";
        TextFitSC.draw(g, font, foot, x + 136, y + 240, 286, listeningBindId != null ? AMBER : (jam || over || !heOk ? RED : GREEN));
    }

    private void renderToolTab(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        ItemStack tool = toolStackForTab(p, activeTab);
        if (tool.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Возьмите в руку Клинок, Щит, Бур, Пилу, Оружие или ПЭ-1",
                    x + 276, y + 135, 280, DIM);
            return;
        }
        g.renderItem(tool, x + 136, y + 48);
        String hdr = tool.getHoverName().getString() + " [T" + ToolModulesSC.getEquipmentTier(tool) + "]";
        TextFitSC.draw(g, font, hdr, x + 156, y + 49, 170, AMBER);

        // Quick mode toggle pill on top-right
        String modeBtnTxt = "";
        if (tool.getItem() instanceof ItemBladeSC) {
            modeBtnTxt = ItemBladeSC.isActive(tool) ? "Клинок: ВКЛ" : "Клинок: ВЫКЛ";
        } else if (tool.getItem() instanceof ItemDrillSC d) {
            int sz = 2 * d.getAreaRadius(tool) + 1;
            modeBtnTxt = "Зона: " + sz + "x" + sz;
        } else if (tool.getItem() instanceof ItemEmpGunSC gun) {
            modeBtnTxt = "Режим: " + gun.getMode(tool).ruName;
        }
        if (!modeBtnTxt.isEmpty()) {
            boolean hot = GuiBigSC.isOver(334, 48, 86, 14, mx, my);
            drawPill(g, x + 334, y + 48, 86, 14, modeBtnTxt, AMBER, hot ? 0xFF3A2810 : 0xFF1D150A);
        }

        // Telemetry line: EU + Heat + Slots
        int euPct = 0;
        if (tool.getItem() instanceof IEnergyItemSC euItem) {
            euPct = (int) (euItem.getEnergy(tool) * 100L / Math.max(1L, euItem.getMaxEnergy(tool)));
        }
        String statLine = "EU: " + euPct + "% | Нагрев: " + ToolModulesSC.getHeatPercent(tool)
                + "% | Модули: " + ToolModulesSC.getUsedSlots(tool) + "/" + ToolModulesSC.getMaxSlots(tool);
        g.drawString(font, statLine, x + 156, y + 60, CYAN, false);

        List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
        List<EmpModuleKind> eMods = tool.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(tool) : List.of();
        int total = tChips.size() + eMods.size();

        if (total == 0) {
            TextFitSC.drawCentered(g, font, "Модули не установлены — вставьте чипы в Станции обслуживания!",
                    x + 276, y + 136, 280, DIM);
        } else {
            for (int i = 0; i < Math.min(12, total); i++) {
                int col = i % 2, row = i / 2;
                int cx = 135 + col * 145;
                int cy = 74 + row * 25;
                int cw = 141, ch = 23;
                boolean hot = GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

                if (i < tChips.size()) {
                    ToolChipKind tc = tChips.get(i);
                    boolean disabled = ToolModulesSC.isChipDisabled(tool, tc);
                    int border = hot ? 0xFFFFFFFF : (!tc.toggleable() ? 0xFF3E687A : disabled ? 0xFF384550 : tc.isAction() ? AMBER : GREEN);
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, border);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, disabled ? 0xFF0C1218 : 0xFF0F202C);
                    g.renderItem(new ItemStack(SCContent7.toolChip(tc).get()), x + cx + 2, y + cy + 3);
                    TextFitSC.draw(g, font, tc.ruName(), x + cx + 20, y + cy + 3, 76, disabled ? DIM : 0xFFEAF8FF);

                    String stLbl = !tc.toggleable() ? "ПАСС" : tc.isAction() ? (disabled ? "ВЫКЛ" : "АКТ.") : (disabled ? "ВЫКЛ" : "ВКЛ");
                    int stCol = !tc.toggleable() ? CYAN : disabled ? DIM : tc.isAction() ? AMBER : GREEN;
                    g.drawString(font, stLbl, x + cx + cw - font.width(stLbl) - 3, y + cy + 3, stCol, false);

                    if (tc.toggleable() || tc.isAction()) {
                        String bindId = ArmorKeyBindsSC.keyForToolChip(tc);
                        boolean listening = bindId.equals(listeningBindId);
                        int bx = cx + cw - 46, by = cy + 12, bw = 44, bh = 10;
                        boolean bHot = GuiBigSC.isOver(bx, by, bw, bh, mx, my);
                        int[] curBind = ArmorKeyBindsSC.get(bindId);
                        String bTxt = listening ? "..." : ("Кл:" + ArmorKeyBindsSC.describe(curBind));
                        g.fill(x + bx, y + by, x + bx + bw, y + by + bh, listening ? AMBER : bHot ? CYAN : 0xFF355C70);
                        g.fill(x + bx + 1, y + by + 1, x + bx + bw - 1, y + by + bh - 1, listening ? 0xFF3D2A0C : 0xFF0A1822);
                        TextFitSC.drawCentered(g, font, bTxt, x + bx + bw / 2, y + by + 1, bw - 2,
                                listening ? AMBER : curBind != null ? CYAN : DIM);
                    }
                    String sub = tc.euCost() > 0 ? (tc.euCost() + " EU") : "Пасс.";
                    TextFitSC.draw(g, font, sub, x + cx + 20, y + cy + 13, 68, DIM);
                } else {
                    EmpModuleKind mod = eMods.get(i - tChips.size());
                    g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, hot ? 0xFFFFFFFF : GREEN);
                    g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, 0xFF0E241C);
                    g.renderItem(new ItemStack(SCContent7.empModule(mod).get()), x + cx + 2, y + cy + 3);
                    TextFitSC.draw(g, font, ToolModulesSC.empModuleRuName(mod), x + cx + 20, y + cy + 7, 114, GREEN);
                }
            }
        }

        // Bottom: Mode bind + Form cycle button (for Singular blade with BLADE_SINGULAR)
        drawBindRow(g, x, y, 135, 224, 140, "Цикл режима:", ArmorKeyBindsSC.BIND_TOOL_MODE, mx, my);
        if (tool.getItem() instanceof ItemBladeSC && ToolModulesSC.isChipActive(tool, ToolChipKind.BLADE_SINGULAR)) {
            boolean hot = GuiBigSC.isOver(282, 224, 138, 16, mx, my);
            drawPill(g, x + 282, y + 224, 138, 16, "Форма: " + ItemBladeSC.getForm(tool).ruName(),
                    VIOLET, hot ? 0xFF2E1848 : 0xFF170D24);
        } else {
            TextFitSC.draw(g, font, "Наведите на модуль для описания", x + 282, y + 228, 140, DIM);
        }
        String foot = listeningBindId != null
                ? "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc - сброс"
                : "ЛКМ по карточке - ВКЛ/ВЫКЛ | [Кл:] - назначить бинд (ПКМ - сброс)";
        TextFitSC.draw(g, font, foot, x + 136, y + 244, 286, listeningBindId != null ? AMBER : GREEN);
    }

    private void renderHoverTooltips(GuiGraphics g, Player p, int mouseX, int mouseY, double mx, double my) {
        if (activeTab < 4) {
            ItemStack piece = p.getItemBySlot(EQS[activeTab]);
            if (piece.getItem() instanceof ItemEnergyArmorSC a) {
                List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
                for (int i = 0; i < Math.min(14, chips.size()); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 62 + (i / 2) * 25;
                    if (GuiBigSC.isOver(cx, cy, 141, 23, mx, my)) {
                        ArmorChipKind c = chips.get(i);
                        boolean disabled = ItemEnergyArmorSC.isChipDisabled(piece, c);
                        List<Component> lines = new ArrayList<>();
                        lines.add(Component.literal(c.ruName() + " [T" + c.tier() + "]").withStyle(ChatFormatting.AQUA));
                        lines.add(Component.literal(c.ruSummary()).withStyle(ChatFormatting.WHITE));
                        if (c.requiredGas() != null) {
                            lines.add(Component.literal("Газ: " + gasRuName(c.requiredGas())
                                    + " (" + a.getGasMb(piece, c.requiredGas()) + " mB)").withStyle(ChatFormatting.GOLD));
                        }
                        if (c.euCost() > 0) {
                            lines.add(Component.literal("Энергия: " + c.euCost() + " EU"
                                    + (c.heat() > 0 ? (" | Нагрев: +" + c.heat()) : "")).withStyle(ChatFormatting.GRAY));
                        }
                        if (c.toggleable()) {
                            String bind = ArmorKeyBindsSC.describe(ArmorKeyBindsSC.get(ArmorKeyBindsSC.keyForChip(c)));
                            lines.add(Component.literal("Состояние: " + (disabled ? "ВЫКЛ" : "ВКЛ")
                                    + " | Бинд: " + bind).withStyle(disabled ? ChatFormatting.RED : ChatFormatting.GREEN));
                            lines.add(Component.literal(ArmorKeyBindsSC.isInstantSkill(c)
                                    ? "Активное умение — запускается по бинду (ЛКМ: вкл/выкл предохранитель)"
                                    : "ЛКМ - переключить | [Кл:] - бинд (ПКМ - сброс)").withStyle(ChatFormatting.YELLOW));
                        } else {
                            lines.add(Component.literal("Пассивное улучшение — работает постоянно").withStyle(ChatFormatting.DARK_AQUA));
                        }
                        g.renderComponentTooltip(font, lines, mouseX, mouseY);
                        return;
                    }
                }
            }
        } else if (activeTab >= 7) {
            ItemStack tool = toolStackForTab(p, activeTab);
            if (!tool.isEmpty()) {
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                List<EmpModuleKind> eMods = tool.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(tool) : List.of();
                int total = tChips.size() + eMods.size();
                for (int i = 0; i < Math.min(12, total); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 74 + (i / 2) * 25;
                    if (GuiBigSC.isOver(cx, cy, 141, 23, mx, my)) {
                        List<Component> lines = new ArrayList<>();
                        if (i < tChips.size()) {
                            ToolChipKind tc = tChips.get(i);
                            boolean disabled = ToolModulesSC.isChipDisabled(tool, tc);
                            lines.add(Component.literal(tc.ruName() + " [T" + tc.tier() + "]").withStyle(ChatFormatting.GOLD));
                            lines.add(Component.literal(tc.ruSummary()).withStyle(ChatFormatting.WHITE));
                            if (tc.euCost() > 0) {
                                lines.add(Component.literal("Расход: " + tc.euCost() + " EU").withStyle(ChatFormatting.GRAY));
                            }
                            if (tc.toggleable() || tc.isAction()) {
                                String bind = ArmorKeyBindsSC.describe(ArmorKeyBindsSC.get(ArmorKeyBindsSC.keyForToolChip(tc)));
                                lines.add(Component.literal("Состояние: " + (disabled ? "ВЫКЛ" : "ВКЛ")
                                        + " | Бинд: " + bind).withStyle(disabled ? ChatFormatting.RED : ChatFormatting.GREEN));
                                lines.add(Component.literal(tc.isAction()
                                        ? "Активное действие — срабатывает по бинду [Кл:]"
                                        : "ЛКМ - переключить | [Кл:] - бинд (ПКМ - сброс)").withStyle(ChatFormatting.YELLOW));
                            }
                        } else {
                            EmpModuleKind mod = eMods.get(i - tChips.size());
                            lines.add(Component.literal(ToolModulesSC.empModuleRuName(mod)).withStyle(ChatFormatting.GREEN));
                            lines.add(Component.literal(ToolModulesSC.empModuleRuDesc(mod)).withStyle(ChatFormatting.WHITE));
                            lines.add(Component.literal("Пассивный модуль ПЭ-1").withStyle(ChatFormatting.DARK_AQUA));
                        }
                        g.renderComponentTooltip(font, lines, mouseX, mouseY);
                        return;
                    }
                }
            }
        }
    }

    private static String gasRuName(String gas) {
        return switch (gas) {
            case "liquid_helium" -> "Жидкий гелий (He)";
            case "deuterium" -> "Дейтерий (D2)";
            case "oxygen" -> "Кислород (O2)";
            case "hydrogen" -> "Водород (H2)";
            case "argon" -> "Аргон (Ar)";
            case "krypton" -> "Криптон (Kr)";
            case "heavy_water" -> "Тяжёлая вода (D2O)";
            case "singular_matter" -> "Синг. материя (СМ)";
            default -> gas;
        };
    }

    private static int gasMutedBarColor(String gas) {
        return switch (gas) {
            case "liquid_helium" -> 0xFF287C94;
            case "deuterium" -> 0xFF9C6622;
            case "oxygen" -> 0xFF2F6996;
            case "hydrogen" -> 0xFF2B5B99;
            case "argon" -> 0xFF4F4296;
            case "krypton" -> 0xFF287A54;
            case "heavy_water" -> 0xFF267370;
            case "singular_matter" -> 0xFF7A3594;
            default -> 0xFF2A6C82;
        };
    }

    private static int gasAccentColor(String gas) {
        return switch (gas) {
            case "liquid_helium" -> 0xFF66D6EB;
            case "deuterium" -> 0xFFF2AF52;
            case "oxygen" -> 0xFF7AC2F5;
            case "hydrogen" -> 0xFF6BAEEB;
            case "argon" -> 0xFF9E92F0;
            case "krypton" -> 0xFF66DB9E;
            case "heavy_water" -> 0xFF62CCC6;
            case "singular_matter" -> 0xFFD47BF0;
            default -> 0xFF66D6EB;
        };
    }

    private void renderGasesTab(GuiGraphics g, Player p, int x, int y) {
        g.drawString(font, "Газы и охлаждение по всему костюму", x + 136, y + 50, 0xFF9CE4F5, false);
        int rowY = 64;
        for (int i = 0; i < 4; i++) {
            ItemStack s = p.getItemBySlot(EQS[i]);
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) continue;
            if (rowY > 230) break;
            g.drawString(font, PIECE_NAMES[i] + " (" + a.getSuit().ruName() + ")", x + 136, y + rowY, 0xFFE8C272, false);
            rowY += 11;
            for (String gas : a.getUnlockedGases(s)) {
                if (rowY > 238) break;
                int amt = a.getGasMb(s, gas);
                int max = Math.max(1, a.getGasCapacityMb(s, gas));
                int pct = amt * 100 / max;
                int barCol = amt > 0 ? gasMutedBarColor(gas) : 0xFF6E242E;
                int accCol = amt > 0 ? gasAccentColor(gas) : RED;
                drawBar(g, x + 136, y + rowY, 282, 11, (float) amt / max, barCol);
                int fillW = Math.round(280 * Math.clamp((float) amt / max, 0.0F, 1.0F));
                if (fillW > 0) g.fill(x + 137, y + rowY + 9, x + 137 + fillW, y + rowY + 10, accCol);
                g.drawString(font, gasRuName(gas), x + 141, y + rowY + 1, 0xFFEAF6FA, true);
                String valStr = amt + " / " + max + " mB (" + pct + "%)";
                g.drawString(font, valStr, x + 414 - font.width(valStr), y + rowY + 1, 0xFFDCEEF5, true);
                rowY += 13;
            }
            rowY += 3;
        }
    }

    private void renderModesTab(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        g.drawString(font, "Режимы питания и Энергоядра", x + 136, y + 50, CYAN, false);
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        int pMode = ItemEnergyArmorSC.getPowerMode(chest);
        g.drawString(font, "Режим мощности костюма:", x + 136, y + 68, 0xFFEAF8FF, false);
        String[] pmNames = {"СТАНДАРТ", "ЭКОНОМ (-25% расх.)", "БОЙ (макс. мощь)"};
        for (int m = 0; m < 3; m++) {
            int bx = 136 + m * 95;
            boolean act = pMode == m;
            drawPill(g, x + bx, y + 81, 92, 18, pmNames[m], act ? CYAN : DIM,
                    act ? 0xFF143C4E : GuiBigSC.isOver(bx, 81, 92, 18, mx, my) ? 0xFF102430 : 0xFF0C1822);
        }

        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        g.drawString(font, "Микрореактор нагрудника (Дейтерий D2):", x + 136, y + 112, AMBER, false);
        if (core != null) {
            int cm = ItemEnergyArmorSC.getCoreMode(chest);
            g.drawString(font, core.ruName() + " | Выработка: +" + core.euPerTick() + " EU/t", x + 136, y + 124, GREEN, false);
            String[] cmNames = {"АВТО (<95%)", "ВКЛ (100%)", "ВЫКЛ"};
            for (int m = 0; m < 3; m++) {
                int bx = 136 + m * 95;
                boolean act = cm == m;
                drawPill(g, x + bx, y + 138, 92, 18, cmNames[m], act ? AMBER : DIM,
                        act ? 0xFF3A2810 : GuiBigSC.isOver(bx, 138, 92, 18, mx, my) ? 0xFF241B0E : 0xFF0C1822);
            }
        } else {
            g.drawString(font, "Энергоядро не установлено в нагрудник", x + 136, y + 126, DIM, false);
        }

        g.drawString(font, "Персональные бинды режимов (ПКМ - сброс):", x + 136, y + 168, CYAN, false);
        drawBindRow(g, x, y, 136, 181, 138, "Цикл мощности:", ArmorKeyBindsSC.BIND_POWER_CYCLE, mx, my);
        drawBindRow(g, x, y, 280, 181, 138, "Цикл ядра:", ArmorKeyBindsSC.BIND_CORE_CYCLE, mx, my);

        g.drawString(font, "Общие клавиши: [K] Консоль | [R] Рывок | [V] НВ (Shift+V HUD)", x + 136, y + 212, DIM, false);
        if (listeningBindId != null) {
            g.drawString(font, "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc - сброс", x + 136, y + 228, AMBER, false);
        }
    }

    private void drawBindRow(GuiGraphics g, int x, int y, int rx, int ry, int rw,
                             String label, String bindId, double mx, double my) {
        boolean listening = bindId.equals(listeningBindId);
        int[] cur = ArmorKeyBindsSC.get(bindId);
        boolean hot = GuiBigSC.isOver(rx, ry, rw, 16, mx, my);
        g.fill(x + rx, y + ry, x + rx + rw, y + ry + 16, listening ? AMBER : hot ? CYAN : FRAME);
        g.fill(x + rx + 1, y + ry + 1, x + rx + rw - 1, y + ry + 15, listening ? 0xFF3A280C : 0xFF0C1822);
        String txt = listening ? "Нажмите клавишу..." : (label + " " + ArmorKeyBindsSC.describe(cur));
        TextFitSC.drawCentered(g, font, txt, x + rx + rw / 2, y + ry + 4, rw - 6, listening ? AMBER : cur != null ? CYAN : DIM);
    }

    private void renderSingularTab(GuiGraphics g, Player p, int x, int y) {
        g.drawString(font, "Сингулярный уровень и Сет-бонус", x + 136, y + 50, VIOLET, false);
        int singCount = 0;
        int ry = 68;
        for (int i = 0; i < 4; i++) {
            ItemStack s = p.getItemBySlot(EQS[i]);
            if (s.getItem() instanceof ItemEnergyArmorSC a) {
                boolean isSing = a.getSuit() == ArmorSuit.SINGULAR;
                if (isSing) singCount++;
                String line = PIECE_NAMES[i] + ": " + a.getSuit().ruName()
                        + (isSing ? (" L" + a.getSingularLevel(s) + "/5 | Схема " + ItemEnergyArmorSC.getScheme(s).ruName()) : "")
                        + " | Слотов: " + ItemEnergyArmorSC.getInstalledChips(s).size()
                        + "/" + ItemEnergyArmorSC.getMaxChipSlots(s);
                g.drawString(font, line, x + 136, y + ry, isSing ? VIOLET : 0xFFEAF8FF, false);
                ry += 16;
            }
        }
        g.drawString(font, "Сингулярный комплект: " + singCount + " / 4", x + 136, y + 148,
                singCount == 4 ? GREEN : DIM, false);
        g.drawString(font, "Повышение уровня L1 -> L5 и выбор 14 схем окраски -", x + 136, y + 166, DIM, false);
        g.drawString(font, "на Сингулярной станции обслуживания (SV).", x + 136, y + 178, DIM, false);
    }

    private void drawPill(GuiGraphics g, int x, int y, int w, int h, String txt, int fg, int bg) {
        g.fill(x, y, x + w, y + h, fg);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, bg);
        TextFitSC.drawCentered(g, font, txt, x + w / 2, y + (h - 8) / 2, w - 4, fg);
    }

    private void drawBar(GuiGraphics g, int x, int y, int w, int h, float frac, int col) {
        g.fill(x, y, x + w, y + h, 0xFF1E3645);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF071018);
        int fill = Math.round((w - 2) * Math.clamp(frac, 0.0F, 1.0F));
        if (fill > 0) g.fill(x + 1, y + 1, x + 1 + fill, y + h - 1, col);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (listeningBindId != null) {
            if (ArmorKeyBindsSC.isModifierKey(keyCode)) return true;
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE
                    || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE
                    || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE) {
                ArmorKeyBindsSC.clear(listeningBindId);
            } else {
                ArmorKeyBindsSC.set(listeningBindId, keyCode, ArmorKeyBindsSC.modifiersDown());
            }
            listeningBindId = null;
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Player p = player();
        if (p == null) return false;
        double mx = mouseX - leftPos, my = mouseY - topPos;

        if (listeningBindId != null) {
            if (button >= 2 && button <= 7) {
                ArmorKeyBindsSC.set(listeningBindId, ArmorKeyBindsSC.MOUSE_BASE + button, ArmorKeyBindsSC.modifiersDown());
            } else if (button == 1) {
                ArmorKeyBindsSC.clear(listeningBindId);
            }
            listeningBindId = null;
            return true;
        }

        // Right-click clears bind directly
        if (button == 1) {
            if (activeTab < 4) {
                ItemStack piece = p.getItemBySlot(EQS[activeTab]);
                if (piece.getItem() instanceof ItemEnergyArmorSC) {
                    List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
                    for (int i = 0; i < Math.min(14, chips.size()); i++) {
                        int cx = 135 + (i % 2) * 145, cy = 62 + (i / 2) * 25;
                        if (chips.get(i).toggleable() && GuiBigSC.isOver(cx + 141 - 46, cy + 12, 44, 10, mx, my)) {
                            ArmorKeyBindsSC.clear(ArmorKeyBindsSC.keyForChip(chips.get(i)));
                            return true;
                        }
                    }
                }
            } else if (activeTab == 5) {
                if (GuiBigSC.isOver(136, 181, 138, 16, mx, my)) { ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_POWER_CYCLE); return true; }
                if (GuiBigSC.isOver(280, 181, 138, 16, mx, my)) { ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_CORE_CYCLE); return true; }
            } else if (activeTab >= 7) {
                ItemStack tool = toolStackForTab(p, activeTab);
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                for (int i = 0; i < Math.min(12, tChips.size()); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 74 + (i / 2) * 25;
                    if (GuiBigSC.isOver(cx + 141 - 46, cy + 12, 44, 10, mx, my)) {
                        ArmorKeyBindsSC.clear(ArmorKeyBindsSC.keyForToolChip(tChips.get(i)));
                        return true;
                    }
                }
                if (GuiBigSC.isOver(135, 224, 140, 16, mx, my)) {
                    ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_TOOL_MODE);
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        if (GuiBigSC.isOver(266, 6, 80, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, -1);
            return true;
        }
        if (GuiBigSC.isOver(350, 6, 76, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, -1);
            return true;
        }

        String[] tabs = currentTabs(p);
        int gap = 2;
        int tabW = (W - 16 - gap * (tabs.length - 1)) / tabs.length;
        for (int t = 0; t < tabs.length; t++) {
            if (GuiBigSC.isOver(8 + t * (tabW + gap), 28, tabW, 14, mx, my)) {
                activeTab = t;
                return true;
            }
        }

        for (int i = 0; i < 4; i++) {
            if (GuiBigSC.isOver(12, 132 + i * 24, 108, 22, mx, my)) {
                activeTab = i;
                return true;
            }
        }

        for (int i = 0; i < EnergyArmorAndPasteSC.GLOW_COLORS.length; i++) {
            if (GuiBigSC.isOver(12 + i * 11, 242, 9, 8, mx, my)) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_GLOW_COLOR, 1, i);
                return true;
            }
        }

        if (activeTab < 4) {
            ItemStack piece = p.getItemBySlot(EQS[activeTab]);
            if (piece.getItem() instanceof ItemEnergyArmorSC) {
                List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
                for (int i = 0; i < Math.min(14, chips.size()); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 62 + (i / 2) * 25;
                    ArmorChipKind c = chips.get(i);
                    if (!c.toggleable()) continue;
                    if (GuiBigSC.isOver(cx + 141 - 46, cy + 12, 44, 10, mx, my)) {
                        listeningBindId = ArmorKeyBindsSC.keyForChip(c);
                        return true;
                    }
                    if (GuiBigSC.isOver(cx, cy, 141, 23, mx, my)) {
                        SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOGGLE_CHIP, activeTab, c.ordinal());
                        return true;
                    }
                }
            }
        } else if (activeTab == 5) {
            for (int m = 0; m < 3; m++) {
                if (GuiBigSC.isOver(136 + m * 95, 81, 92, 18, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, m);
                    return true;
                }
                if (GuiBigSC.isOver(136 + m * 95, 138, 92, 18, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, m);
                    return true;
                }
            }
            if (GuiBigSC.isOver(136, 181, 138, 16, mx, my)) { listeningBindId = ArmorKeyBindsSC.BIND_POWER_CYCLE; return true; }
            if (GuiBigSC.isOver(280, 181, 138, 16, mx, my)) { listeningBindId = ArmorKeyBindsSC.BIND_CORE_CYCLE; return true; }
        } else if (activeTab >= 7) {
            int hand = toolHandForTab(p, activeTab);
            ItemStack tool = toolStackForTab(p, activeTab);
            if (hand >= 0 && !tool.isEmpty()) {
                if (GuiBigSC.isOver(334, 48, 86, 14, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_MODE, hand, 0);
                    return true;
                }
                if (tool.getItem() instanceof ItemBladeSC && ToolModulesSC.isChipActive(tool, ToolChipKind.BLADE_SINGULAR)
                        && GuiBigSC.isOver(282, 224, 138, 16, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_MODE, hand, 1);
                    return true;
                }
                if (GuiBigSC.isOver(135, 224, 140, 16, mx, my)) {
                    listeningBindId = ArmorKeyBindsSC.BIND_TOOL_MODE;
                    return true;
                }
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                for (int i = 0; i < Math.min(12, tChips.size()); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 74 + (i / 2) * 25;
                    ToolChipKind tc = tChips.get(i);
                    if (!tc.toggleable() && !tc.isAction()) continue;
                    if (GuiBigSC.isOver(cx + 141 - 46, cy + 12, 44, 10, mx, my)) {
                        listeningBindId = ArmorKeyBindsSC.keyForToolChip(tc);
                        return true;
                    }
                    if (GuiBigSC.isOver(cx, cy, 141, 23, mx, my)) {
                        SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_TOGGLE, hand, tc.ordinal());
                        return true;
                    }
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }
}
