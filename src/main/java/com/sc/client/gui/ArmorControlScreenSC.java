package com.sc.client.gui;

import com.sc.client.ArmorKeyBindsSC;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent7;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.network.SCNetwork;
import java.util.List;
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
 * Overall Armor Control Console (Key [K] — Variant M1, 420x256).
 * Modernized evolution of 1.7.10 GuiArmorSC: top telemetry bar (EU/He/Core/Power Mode),
 * 7 tabs ([Шлем][Нагрудник][Поножи][Ботинки][Газы][Режимы][Синг. ур.]),
 * live 3D player armor preview + 4 piece cards + 10 glow LED swatches on left,
 * and clean 2-column chip toggle cards on right.
 */
public final class ArmorControlScreenSC extends Screen {

    private static final int W = 420;
    private static final int H = 256;

    private static final String[] TABS = {"Шлем", "Нагрудник", "Поножи", "Ботинки", "Газы", "Режимы", "Синг. ур."};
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

    private int activeTab = 1; // Chestplate by default
    private int leftPos, topPos;
    private String listeningBindId = null;

    public ArmorControlScreenSC() {
        super(Component.literal("Консоль управления броней"));
    }

    @Override
    protected void init() {
        leftPos = (width - W) / 2;
        topPos = (height - H) / 2;
        Player p = Minecraft.getInstance().player;
        if (p != null) {
            for (int i = 0; i < 4; i++) {
                if (p.getItemBySlot(EQS[i]).getItem() instanceof ItemEnergyArmorSC) {
                    activeTab = i;
                    break;
                }
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private Player player() {
        return Minecraft.getInstance().player;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        // In MC 1.21.1, super.render() calls renderBackground() (menu blur + dim) FIRST —
        // call super.render BEFORE drawing our console so the console is crisp and unblurred on top!
        super.render(g, mouseX, mouseY, partialTick);
        Player p = player();
        if (p == null) return;

        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;

        // Outer sleek obsidian-titanium console frame with cyan-to-violet header line
        g.drawManaged(() -> {
            g.fill(x, y, x + W, y + H, 0xFF101822);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFF1A2532, 0xFF111822);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + 3, CYAN, VIOLET);
            g.fill(x + 6, y + 24, x + W - 6, y + 25, FRAME);
            // Left sidebar container
            g.fill(x + 8, y + 44, x + 124, y + H - 8, FRAME);
            g.fill(x + 9, y + 45, x + 123, y + H - 9, 0xFF0A131C);
            // Right main panel container
            g.fill(x + 128, y + 44, x + W - 8, y + H - 8, FRAME);
            g.fill(x + 129, y + 45, x + W - 9, y + H - 9, 0xFF0A131C);
        });

        // Top Telemetry Bar
        renderTelemetryHeader(g, p, x, y, mx, my);

        // 7 Top Tabs
        int tabW = (W - 16 - 12) / TABS.length;
        for (int t = 0; t < TABS.length; t++) {
            int tx = 8 + t * (tabW + 2);
            boolean act = t == activeTab;
            boolean hot = GuiBigSC.isOver(tx, 28, tabW, 14, mx, my);
            g.fill(x + tx, y + 28, x + tx + tabW, y + 42, act ? CYAN : hot ? 0xFF4C8BA6 : FRAME);
            g.fill(x + tx + 1, y + 29, x + tx + tabW - 1, y + 41, act ? 0xFF133648 : hot ? 0xFF0F2430 : 0xFF0B1620);
            TextFitSC.drawCentered(g, font, TABS[t], x + tx + tabW / 2, y + 31, tabW - 4,
                    act ? 0xFFFFFFFF : hot ? CYAN : DIM);
        }

        // Left Sidebar: 3D Player Preview + 4 Piece Cards + Glow LED Palette
        renderLeftSidebar(g, p, x, y, mx, my);

        // Right Panel Content
        if (activeTab < 4) {
            renderPieceTab(g, p, activeTab, x, y, mx, my);
        } else if (activeTab == 4) {
            renderGasesTab(g, p, x, y);
        } else if (activeTab == 5) {
            renderModesTab(g, p, x, y, mx, my);
        } else {
            renderSingularTab(g, p, x, y);
        }
    }

    private void renderTelemetryHeader(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        g.drawString(font, "Броня [K]", x + 10, y + 9, 0xFFEAF8FF, false);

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

        drawPill(g, x + 70, y + 6, 56, 14, "EU:" + euPct + "%", CYAN, 0xFF0B2230);
        drawPill(g, x + 130, y + 6, 54, 14, "He:" + hePct + "%", hePct > 0 ? 0xFF68E8FF : RED, 0xFF0B2230);

        int heatCol = (overheated || maxHeatPct >= 80) ? RED : maxHeatPct >= 50 ? AMBER : GREEN;
        drawPill(g, x + 188, y + 6, 68, 14,
                overheated ? "ПЕРЕГРЕВ" : ("Нагр:" + maxHeatPct + "%"),
                heatCol, overheated ? 0xFF3A121A : 0xFF111C24);

        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        String coreTxt = core != null
                ? "Ядро:" + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                : "Ядро:нет";
        drawPill(g, x + 260, y + 6, 76, 14, coreTxt,
                core != null ? AMBER : DIM,
                GuiBigSC.isOver(260, 6, 76, 14, mx, my) ? 0xFF332610 : 0xFF1C170D);

        int pMode = ItemEnergyArmorSC.getPowerMode(chest);
        int pmCol = pMode == EnergyArmorAndPasteSC.POWER_COMBAT ? RED
                : pMode == EnergyArmorAndPasteSC.POWER_ECO ? GREEN : CYAN;
        drawPill(g, x + 340, y + 6, 72, 14, ItemEnergyArmorSC.powerModeName(pMode),
                pmCol, GuiBigSC.isOver(340, 6, 72, 14, mx, my) ? 0xFF281822 : 0xFF16131D);
    }

    private void renderLeftSidebar(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        // Live 3D Player Preview in Armor
        int px = x + 12, py = y + 48, pw = 108, ph = 78;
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

        // 4 Clickable Piece Cards
        for (int i = 0; i < 4; i++) {
            int cy = 130 + i * 24;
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

        // Glow LED color dots (10 choices)
        g.drawString(font, "Подсветка:", x + 12, y + 228, DIM, false);
        int curCol = ItemEnergyArmorSC.getGlowColorIndex(p.getItemBySlot(EquipmentSlot.CHEST));
        for (int i = 0; i < EnergyArmorAndPasteSC.GLOW_COLORS.length; i++) {
            int dx = 12 + i * 11;
            int dy = 238;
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
                    x + 270, y + 135, 270, DIM);
            return;
        }
        List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
        String hdr = PIECE_NAMES[slotIdx] + " " + a.getSuit().ruName()
                + " | Чипов: " + chips.size() + "/" + ItemEnergyArmorSC.getMaxChipSlots(piece);
        g.drawString(font, hdr, x + 136, y + 50, CYAN, false);

        if (chips.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Чипы не установлены (вставьте их на Станции обслуживания)",
                    x + 270, y + 130, 270, DIM);
        } else {
            // 2-column sleek chip cards (up to 10 visible cleanly)
            for (int i = 0; i < Math.min(10, chips.size()); i++) {
                ArmorChipKind c = chips.get(i);
                int col = i % 2, row = i / 2;
                int cx = 135 + col * 138;
                int cy = 63 + row * 33;
                int cw = 134, ch = 30;
                boolean disabled = ItemEnergyArmorSC.isChipDisabled(piece, c);
                boolean active = a.canUseChip(piece, c);
                boolean hot = c.toggleable() && GuiBigSC.isOver(cx, cy, cw, ch, mx, my);

                int border = hot ? 0xFFFFFFFF : (!c.toggleable() ? 0xFF3E687A : disabled ? 0xFF384550 : active ? GREEN : AMBER);
                g.fill(x + cx, y + cy, x + cx + cw, y + cy + ch, border);
                g.fill(x + cx + 1, y + cy + 1, x + cx + cw - 1, y + cy + ch - 1, disabled ? 0xFF0C1218 : 0xFF0F202C);
                g.renderItem(new ItemStack(SCContent7.chip(c).get()), x + cx + 3, y + cy + 7);
                TextFitSC.draw(g, font, c.ruName(), x + cx + 22, y + cy + 4, 80, disabled ? DIM : 0xFFEAF8FF);

                String stateLbl = !c.toggleable() ? "ПАСС." : disabled ? "ВЫКЛ" : active ? "ВКЛ" : "НЕТ He";
                int stateCol = !c.toggleable() ? CYAN : disabled ? DIM : active ? GREEN : RED;
                g.drawString(font, stateLbl, x + cx + cw - font.width(stateLbl) - 4, y + cy + 4, stateCol, false);

                String sub = c.requiredGas() != null
                        ? (c.gasShortBadge() + ": " + a.getGasMb(piece, c.requiredGas()) + " mB")
                        : (c.euCost() > 0 ? (c.euCost() + " EU") : "Пассивный");
                TextFitSC.draw(g, font, sub, x + cx + 22, y + cy + 17, 62, DIM);

                // Per-function keybind button on bottom-right of every toggleable chip card (1.7.10 canon!)
                if (c.toggleable()) {
                    String bindId = ArmorKeyBindsSC.keyForChip(c);
                    boolean listening = bindId.equals(listeningBindId);
                    int bx = cx + cw - 48, by = cy + 16, bw = 45, bh = 11;
                    boolean bHot = GuiBigSC.isOver(bx, by, bw, bh, mx, my);
                    int[] curBind = ArmorKeyBindsSC.get(bindId);
                    boolean conflict = !listening && curBind != null && !ArmorKeyBindsSC.conflicts(bindId).isEmpty();
                    String bTxt = listening ? "..." : ("Кл:" + ArmorKeyBindsSC.describe(curBind));
                    int bBorder = listening ? AMBER : conflict ? RED : bHot ? CYAN : 0xFF355C70;
                    int bBg = listening ? 0xFF3D2A0C : bHot ? 0xFF173D50 : 0xFF0A1822;
                    int bFg = listening ? AMBER : conflict ? RED : curBind != null ? CYAN : DIM;
                    g.fill(x + bx, y + by, x + bx + bw, y + by + bh, bBorder);
                    g.fill(x + bx + 1, y + by + 1, x + bx + bw - 1, y + by + bh - 1, bBg);
                    TextFitSC.drawCentered(g, font, bTxt, x + bx + bw / 2, y + by + 2, bw - 2, bFg);
                }
            }
        }

        // Bottom Status Footer
        boolean heOk = a.getGasMb(piece, "liquid_helium") > 0;
        boolean jam = ItemEnergyArmorSC.isJammed(piece);
        boolean over = ItemEnergyArmorSC.isOverheated(piece);
        String foot = listeningBindId != null
                ? "Нажмите клавишу (+Ctrl/Shift/Alt) или кнопку мыши | Esc/Backspace - сброс"
                : jam
                ? "ЭМИ-ПОДАВЛЕНИЕ ПЭ-1! Системы временно отключены"
                : over
                ? "ПЕРЕГРЕВ БРОНИ (" + a.getHeatPercent(piece) + "%)! Остывание до 60%..."
                : heOk
                ? "ЛКМ - ВКЛ/ВЫКЛ | Кнопка [Кл:] - бинд (ПКМ - сброс) | Нагрев: " + a.getHeatPercent(piece) + "%"
                : "НЕТ ЖИДКОГО ГЕЛИЯ (He)! Работает только физическая оболочка";
        TextFitSC.draw(g, font, foot, x + 136, y + 234, 272, listeningBindId != null ? AMBER : (jam || over || !heOk ? RED : GREEN));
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
            if (rowY > 224) break;
            g.drawString(font, PIECE_NAMES[i] + " (" + a.getSuit().ruName() + ")", x + 136, y + rowY, 0xFFE8C272, false);
            rowY += 11;
            for (String gas : a.getUnlockedGases(s)) {
                if (rowY > 232) break;
                int amt = a.getGasMb(s, gas);
                int max = Math.max(1, a.getGasCapacityMb(s, gas));
                int pct = amt * 100 / max;
                int barCol = amt > 0 ? gasMutedBarColor(gas) : 0xFF6E242E;
                int accCol = amt > 0 ? gasAccentColor(gas) : RED;
                // Calm deep bar fill + thin accent bottom edge + dark shadowed light text (zero glare!)
                drawBar(g, x + 136, y + rowY, 270, 11, (float) amt / max, barCol);
                int fillW = Math.round(268 * Math.clamp((float) amt / max, 0.0F, 1.0F));
                if (fillW > 0) g.fill(x + 137, y + rowY + 9, x + 137 + fillW, y + rowY + 10, accCol);
                g.drawString(font, gasRuName(gas), x + 141, y + rowY + 1, 0xFFEAF6FA, true);
                String valStr = amt + " / " + max + " mB (" + pct + "%)";
                g.drawString(font, valStr, x + 402 - font.width(valStr), y + rowY + 1, 0xFFDCEEF5, true);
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
            int bx = 136 + m * 91;
            boolean act = pMode == m;
            drawPill(g, x + bx, y + 81, 88, 18, pmNames[m], act ? CYAN : DIM,
                    act ? 0xFF143C4E : GuiBigSC.isOver(bx, 81, 88, 18, mx, my) ? 0xFF102430 : 0xFF0C1822);
        }

        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        g.drawString(font, "Микрореактор нагрудника (Дейтерий D2):", x + 136, y + 112, AMBER, false);
        if (core != null) {
            int cm = ItemEnergyArmorSC.getCoreMode(chest);
            g.drawString(font, core.ruName() + " | Выработка: +" + core.euPerTick() + " EU/t", x + 136, y + 124, GREEN, false);
            String[] cmNames = {"АВТО (<95%)", "ВКЛ (100%)", "ВЫКЛ"};
            for (int m = 0; m < 3; m++) {
                int bx = 136 + m * 91;
                boolean act = cm == m;
                drawPill(g, x + bx, y + 138, 88, 18, cmNames[m], act ? AMBER : DIM,
                        act ? 0xFF3A2810 : GuiBigSC.isOver(bx, 138, 88, 18, mx, my) ? 0xFF241B0E : 0xFF0C1822);
            }
        } else {
            g.drawString(font, "Энергоядро не установлено в нагрудник", x + 136, y + 126, DIM, false);
        }

        g.drawString(font, "Персональные бинды режимов (ПКМ - сброс):", x + 136, y + 168, CYAN, false);
        drawBindRow(g, x, y, 136, 181, 132, "Цикл мощности:", ArmorKeyBindsSC.BIND_POWER_CYCLE, mx, my);
        drawBindRow(g, x, y, 274, 181, 132, "Цикл ядра:", ArmorKeyBindsSC.BIND_CORE_CYCLE, mx, my);

        g.drawString(font, "Общие клавиши: [K] Консоль | [R] Рывок | [V] НВ (Shift+V HUD)", x + 136, y + 210, DIM, false);
        if (listeningBindId != null) {
            g.drawString(font, "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc - сброс", x + 136, y + 226, AMBER, false);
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
            if (ArmorKeyBindsSC.isModifierKey(keyCode)) {
                return true; // wait for actual non-modifier key (e.g. Ctrl+N)
            }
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

        // Capture middle/side mouse buttons (button >= 2) while listening for a keybind!
        if (listeningBindId != null) {
            if (button >= 2 && button <= 7) {
                ArmorKeyBindsSC.set(listeningBindId, ArmorKeyBindsSC.MOUSE_BASE + button, ArmorKeyBindsSC.modifiersDown());
                listeningBindId = null;
                return true;
            }
            if (button == 1) {
                ArmorKeyBindsSC.clear(listeningBindId);
                listeningBindId = null;
                return true;
            }
            listeningBindId = null;
            return true;
        }

        // Right-click on any keybind button clears its bind directly
        if (button == 1) {
            if (activeTab < 4) {
                ItemStack piece = p.getItemBySlot(EQS[activeTab]);
                if (piece.getItem() instanceof ItemEnergyArmorSC) {
                    List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
                    for (int i = 0; i < Math.min(10, chips.size()); i++) {
                        int cx = 135 + (i % 2) * 138, cy = 63 + (i / 2) * 33;
                        if (chips.get(i).toggleable() && GuiBigSC.isOver(cx + 134 - 48, cy + 16, 45, 11, mx, my)) {
                            ArmorKeyBindsSC.clear(ArmorKeyBindsSC.keyForChip(chips.get(i)));
                            return true;
                        }
                    }
                }
            }
            if (activeTab == 5) {
                if (GuiBigSC.isOver(136, 181, 132, 16, mx, my)) {
                    ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_POWER_CYCLE);
                    return true;
                }
                if (GuiBigSC.isOver(274, 181, 132, 16, mx, my)) {
                    ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_CORE_CYCLE);
                    return true;
                }
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);

        // Top header pills: Core cycle & Power mode cycle
        if (GuiBigSC.isOver(260, 6, 76, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, -1);
            return true;
        }
        if (GuiBigSC.isOver(340, 6, 72, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, -1);
            return true;
        }

        // Top 7 tabs
        int tabW = (W - 16 - 12) / TABS.length;
        for (int t = 0; t < TABS.length; t++) {
            if (GuiBigSC.isOver(8 + t * (tabW + 2), 28, tabW, 14, mx, my)) {
                activeTab = t;
                return true;
            }
        }

        // Left 4 piece cards
        for (int i = 0; i < 4; i++) {
            if (GuiBigSC.isOver(12, 130 + i * 24, 108, 22, mx, my)) {
                activeTab = i;
                return true;
            }
        }

        // Glow LED palette
        for (int i = 0; i < EnergyArmorAndPasteSC.GLOW_COLORS.length; i++) {
            if (GuiBigSC.isOver(12 + i * 11, 238, 9, 8, mx, my)) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_GLOW_COLOR, 1, i);
                return true;
            }
        }

        // Piece tab chip toggles & per-chip keybind buttons
        if (activeTab < 4) {
            ItemStack piece = p.getItemBySlot(EQS[activeTab]);
            if (piece.getItem() instanceof ItemEnergyArmorSC) {
                List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(piece);
                for (int i = 0; i < Math.min(10, chips.size()); i++) {
                    int cx = 135 + (i % 2) * 138, cy = 63 + (i / 2) * 33;
                    ArmorChipKind c = chips.get(i);
                    if (!c.toggleable()) continue;
                    // Click on [Кл:...] button starts keybind listening!
                    if (GuiBigSC.isOver(cx + 134 - 48, cy + 16, 45, 11, mx, my)) {
                        listeningBindId = ArmorKeyBindsSC.keyForChip(c);
                        return true;
                    }
                    if (GuiBigSC.isOver(cx, cy, 134, 30, mx, my)) {
                        SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOGGLE_CHIP, activeTab, c.ordinal());
                        return true;
                    }
                }
            }
        }

        // Modes tab buttons & mode keybind rows
        if (activeTab == 5) {
            for (int m = 0; m < 3; m++) {
                if (GuiBigSC.isOver(136 + m * 91, 81, 88, 18, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, m);
                    return true;
                }
                if (GuiBigSC.isOver(136 + m * 91, 138, 88, 18, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, m);
                    return true;
                }
            }
            if (GuiBigSC.isOver(136, 181, 132, 16, mx, my)) {
                listeningBindId = ArmorKeyBindsSC.BIND_POWER_CYCLE;
                return true;
            }
            if (GuiBigSC.isOver(274, 181, 132, 16, mx, my)) {
                listeningBindId = ArmorKeyBindsSC.BIND_CORE_CYCLE;
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }
}
