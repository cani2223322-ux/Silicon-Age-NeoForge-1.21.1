package com.sc.client.gui;

import com.sc.client.ArmorHudAndKeysSC;
import com.sc.client.ArmorHudConfigSC;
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
import org.joml.Matrix4f;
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
    private float uiScale = 1.0F;
    private String listeningBindId = null;
    private boolean fieldTrustPopupOpen = false;
    private String fieldTrustInput = "";

    // Direct interactive HUD drag & resize right inside the [K] armor menu
    private ArmorHudAndKeysSC.HudLayout liveHud = null;
    private boolean hudDragging = false;
    private boolean hudResizing = false;
    private double hudDragOffX = 0.0;
    private double hudDragOffY = 0.0;
    private double hudResizeStartX = 0.0;
    private double hudResizeStartY = 0.0;
    private float hudResizeStartScale = 1.0F;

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

    private void updateLayout() {
        uiScale = Math.clamp(Math.min((width - 12.0F) / W, (height - 12.0F) / H), 0.45F, 1.0F);
        leftPos = Math.round((width - W * uiScale) * 0.5F);
        topPos = Math.round((height - H * uiScale) * 0.5F);
    }

    @Override
    protected void init() {
        updateLayout();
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

        updateLayout();
        int x = 0, y = 0;
        double mx = (mouseX - leftPos) / uiScale;
        double my = (mouseY - topPos) / uiScale;

        g.pose().pushPose();
        g.pose().translate(leftPos, topPos, 0.0F);
        g.pose().scale(uiScale, uiScale, 1.0F);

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

        g.pose().popPose();

        // Render live interactive Armor HUD right inside the [K] menu so player can drag & resize it with mouse!
        if (ArmorHudConfigSC.isVisible()) {
            liveHud = ArmorHudAndKeysSC.renderArmorHud(g, p, width, height, true);
            if (liveHud != null) {
                renderInteractiveHudOverlay(g, liveHud, mouseX, mouseY);
            }
        } else {
            liveHud = null;
            hudDragging = false;
            hudResizing = false;
        }

        // Floating rich hover tooltips over every armor & tool chip card (screen coords)
        if (!hudDragging && !hudResizing && !isOverHudBody(mouseX, mouseY)) {
            renderHoverTooltips(g, p, mouseX, mouseY, mx, my);
        }
    }

    private boolean isOverHudBody(double mouseX, double mouseY) {
        if (liveHud == null) return false;
        return mouseX >= liveHud.drawX() - 2 && mouseX <= liveHud.drawX() + liveHud.scaledW() + 2
                && mouseY >= liveHud.drawY() - 2 && mouseY <= liveHud.drawY() + liveHud.scaledH() + 2;
    }

    private boolean isOverHudResizeHandle(double mouseX, double mouseY) {
        if (liveHud == null) return false;
        int hx = liveHud.drawX() + liveHud.scaledW() - 7;
        int hy = liveHud.drawY() + liveHud.scaledH() - 7;
        return mouseX >= hx && mouseX <= hx + 11 && mouseY >= hy && mouseY <= hy + 11;
    }

    private void renderInteractiveHudOverlay(GuiGraphics g, ArmorHudAndKeysSC.HudLayout hl, int mouseX, int mouseY) {
        int lx = hl.drawX() - 1;
        int ly = hl.drawY() - 1;
        int lw = hl.scaledW() + 2;
        int lh = hl.scaledH() + 2;
        boolean overHandle = hudResizing || isOverHudResizeHandle(mouseX, mouseY);
        boolean overBody = hudDragging || overHandle || isOverHudBody(mouseX, mouseY);

        int borderCol = (hudDragging || hudResizing) ? AMBER : overBody ? CYAN : 0x665CEBFF;
        g.fill(lx, ly, lx + lw, ly + 1, borderCol);
        g.fill(lx, ly + lh - 1, lx + lw, ly + lh, borderCol);
        g.fill(lx, ly, lx + 1, ly + lh, borderCol);
        g.fill(lx + lw - 1, ly, lx + lw, ly + lh, borderCol);

        // Bottom-right resize handle (drag with LMB to scale HUD, RMB to reset to Auto)
        int rx = lx + lw - 7;
        int ry = ly + lh - 7;
        int hCol = overHandle ? AMBER : overBody ? CYAN : 0xAA5CEBFF;
        g.fill(rx, ry, rx + 8, ry + 8, hCol);
        g.fill(rx + 1, ry + 1, rx + 7, ry + 7, 0xFF0A141E);
        g.fill(rx + 2, ry + 5, rx + 6, ry + 6, hCol);
        g.fill(rx + 5, ry + 2, rx + 6, ry + 6, hCol);

        if (overBody) {
            int pct = Math.round(hl.scale() * 100.0F);
            String tag;
            if (hudResizing) {
                tag = "Масштаб HUD: " + pct + "%";
            } else if (hudDragging) {
                tag = "X:" + Math.round(ArmorHudConfigSC.getPosX() * 100.0F)
                        + "% Y:" + Math.round(ArmorHudConfigSC.getPosY() * 100.0F) + "%";
            } else if (overHandle) {
                tag = "Тяни угол: масштаб (" + pct + "%) | ПКМ: Авто";
            } else {
                tag = "Тяни: позиция | Угол/Колесо: масштаб (" + pct + "%)";
            }
            int tw = font.width(tag) + 6;
            int tx = Math.clamp(lx, 4, Math.max(4, width - tw - 4));
            int ty = (ly + lh + 13 <= height - 4) ? (ly + lh + 2) : Math.max(4, ly - 12);
            g.fill(tx, ty, tx + tw, ty + 11, 0xDD0A141E);
            g.drawString(font, tag, tx + 3, ty + 2, (hudDragging || hudResizing || overHandle) ? AMBER : CYAN, false);
        }
    }

    private void renderTelemetryHeader(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        TextFitSC.draw(g, font, "Консоль", x + 8, y + 9, 44, 0xFFEAF8FF);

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

        drawPill(g, x + 54, y + 6, 48, 14, "EU:" + euPct + "%", CYAN, 0xFF0B2230);
        drawPill(g, x + 105, y + 6, 46, 14, "He:" + hePct + "%", hePct > 0 ? 0xFF68E8FF : RED, 0xFF0B2230);

        int heatCol = (overheated || maxHeatPct >= 80) ? RED : maxHeatPct >= 50 ? AMBER : GREEN;
        drawPill(g, x + 154, y + 6, 54, 14,
                overheated ? "ПЕРЕГРЕВ" : ("Т:" + maxHeatPct + "%"),
                heatCol, overheated ? 0xFF3A121A : 0xFF111C24);

        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        String coreTxt = core != null
                ? "Ядро:" + ItemEnergyArmorSC.coreModeName(ItemEnergyArmorSC.getCoreMode(chest))
                : "Ядро:нет";
        drawPill(g, x + 211, y + 6, 68, 14, coreTxt,
                core != null ? AMBER : DIM,
                GuiBigSC.isOver(211, 6, 68, 14, mx, my) ? 0xFF332610 : 0xFF1C170D);

        int pMode = ItemEnergyArmorSC.getPowerMode(chest);
        int pmCol = pMode == EnergyArmorAndPasteSC.POWER_COMBAT ? RED
                : pMode == EnergyArmorAndPasteSC.POWER_ECO ? GREEN : CYAN;
        drawPill(g, x + 282, y + 6, 64, 14, ItemEnergyArmorSC.powerModeName(pMode),
                pmCol, GuiBigSC.isOver(282, 6, 64, 14, mx, my) ? 0xFF281822 : 0xFF16131D);

        boolean hudOn = ArmorHudConfigSC.isVisible();
        drawPill(g, x + 349, y + 6, 48, 14, hudOn ? "HUD:ВКЛ" : "HUD:ВЫК",
                hudOn ? GREEN : RED,
                GuiBigSC.isOver(349, 6, 48, 14, mx, my) ? (hudOn ? 0xFF163D2B : 0xFF3D161E) : (hudOn ? 0xFF0E291D : 0xFF261015));

        drawPill(g, x + 400, y + 6, 26, 14, "Поз",
                AMBER, GuiBigSC.isOver(400, 6, 26, 14, mx, my) ? 0xFF3A2A10 : 0xFF1C170D);
    }

    private void renderLeftSidebar(GuiGraphics g, Player p, int x, int y, double mx, double my) {
        int px = x + 12, py = y + 48, pw = 108, ph = 80;
        g.fill(px, py, px + pw, py + ph, 0xFF193546);
        g.fill(px + 1, py + 1, px + pw - 1, py + ph - 1, 0xFF060E16);

        float yawDeg = ((Util.getMillis() % 30000L) / 50.0F) * 0.6F;
        if (p.isPassenger() || p.getPose() != net.minecraft.world.entity.Pose.STANDING) {
            Gui3DShowcaseSC.renderArmorMannequin3D(
                    g, px, py, pw, ph, yawDeg, -8.0F, (Util.getMillis() % 10000L) * 0.04F, true, true,
                    p.getItemBySlot(EquipmentSlot.HEAD),
                    p.getItemBySlot(EquipmentSlot.CHEST),
                    p.getItemBySlot(EquipmentSlot.LEGS),
                    p.getItemBySlot(EquipmentSlot.FEET));
        } else {
            Quaternionf camQuat = new Quaternionf().rotateX((float) Math.toRadians(-8.0F));
            Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).mul(camQuat);
            float scale = 28.0F / Math.max(0.1F, p.getScale());
            Matrix4f m = g.pose().last().pose();
            int sx0 = Math.round(m.m00() * (px + 1) + m.m30());
            int sy0 = Math.round(m.m11() * (py + 1) + m.m31());
            int sx1 = Math.round(m.m00() * (px + pw - 1) + m.m30());
            int sy1 = Math.round(m.m11() * (py + ph - 1) + m.m31());
            g.enableScissor(sx0, sy0, sx1, sy1);
            float savedBodyRot = p.yBodyRot, savedBodyRotO = p.yBodyRotO;
            float savedHeadRot = p.yHeadRot, savedHeadRotO = p.yHeadRotO;
            float savedYRot = p.getYRot(), savedYRotO = p.yRotO;
            float savedXRot = p.getXRot(), savedXRotO = p.xRotO;
            try {
                float bodyYaw = 180.0F + yawDeg;
                p.yBodyRot = bodyYaw;
                p.yBodyRotO = bodyYaw;
                p.yHeadRot = bodyYaw;
                p.yHeadRotO = bodyYaw;
                p.setYRot(bodyYaw);
                p.yRotO = bodyYaw;
                p.setXRot(0.0F);
                p.xRotO = 0.0F;
                g.flush();
                InventoryScreen.renderEntityInInventory(
                        g, px + pw * 0.5F, py + ph * 0.92F, scale,
                        new Vector3f(0.0F, 0.0F, 0.0F), rot, camQuat, p);
                g.flush();
            } finally {
                p.yBodyRot = savedBodyRot;
                p.yBodyRotO = savedBodyRotO;
                p.yHeadRot = savedHeadRot;
                p.yHeadRotO = savedHeadRotO;
                p.setYRot(savedYRot);
                p.yRotO = savedYRotO;
                p.setXRot(savedXRot);
                p.xRotO = savedXRotO;
                g.disableScissor();
            }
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
        } else if (tool.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                && ToolModulesSC.hasChip(tool, ToolChipKind.SHIELD_ENERGY_FIELD)) {
            boolean fieldOn = ToolModulesSC.isChipActive(tool, ToolChipKind.SHIELD_ENERGY_FIELD);
            modeBtnTxt = fieldOn ? "Поле: ВКЛ" : "Поле: ВЫКЛ";
        } else if (tool.getItem() instanceof com.sc.item.EnergyBowSC.ItemEnergyBowSC) {
            modeBtnTxt = "Режим: " + com.sc.item.EnergyBowSC.ItemEnergyBowSC.activeModeShortRu(tool);
        }
        if (!modeBtnTxt.isEmpty()) {
            boolean hot = GuiBigSC.isOver(334, 48, 86, 14, mx, my);
            int pillCol = modeBtnTxt.equals("Поле: ВКЛ") ? GREEN : AMBER;
            int pillBg = modeBtnTxt.equals("Поле: ВКЛ") ? (hot ? 0xFF143A28 : 0xFF0C2418) : (hot ? 0xFF3A2810 : 0xFF1D150A);
            drawPill(g, x + 334, y + 48, 86, 14, modeBtnTxt, pillCol, pillBg);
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

        boolean hasFieldChip = tool.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                && ToolModulesSC.hasChip(tool, ToolChipKind.SHIELD_ENERGY_FIELD);
        int maxCards = hasFieldChip ? 10 : 12;

        if (total == 0) {
            TextFitSC.drawCentered(g, font, "Модули не установлены — вставьте чипы в Станции обслуживания!",
                    x + 276, y + 136, 280, DIM);
        } else if (!fieldTrustPopupOpen || !hasFieldChip) {
            for (int i = 0; i < Math.min(maxCards, total); i++) {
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

        if (hasFieldChip) {
            int rad = com.sc.item.EnergyShieldSC.getFieldRadius(tool);
            boolean priv = com.sc.item.EnergyShieldSC.isFieldPrivate(tool);
            int trustCnt = com.sc.item.EnergyShieldSC.getFieldTrusted(tool).size();
            boolean rHot = GuiBigSC.isOver(135, 200, 92, 18, mx, my);
            boolean pHot = GuiBigSC.isOver(231, 200, 96, 18, mx, my);
            boolean tHot = GuiBigSC.isOver(331, 200, 90, 18, mx, my);
            drawPill(g, x + 135, y + 200, 92, 18, "Радиус: " + rad + " бл.", CYAN, rHot ? 0xFF163444 : 0xFF0C1E2A);
            drawPill(g, x + 231, y + 200, 96, 18, priv ? "Приват: ВКЛ" : "Приват: ВЫКЛ",
                    priv ? RED : DIM, priv ? (pHot ? 0xFF421620 : 0xFF280E14) : (pHot ? 0xFF1B2B36 : 0xFF0F1922));
            drawPill(g, x + 331, y + 200, 90, 18, "Доступ: " + trustCnt,
                    fieldTrustPopupOpen ? AMBER : GREEN,
                    fieldTrustPopupOpen ? 0xFF3A2810 : (tHot ? 0xFF143428 : 0xFF0C2018));

            if (fieldTrustPopupOpen) {
                renderShieldFieldTrustPopup(g, p, tool, x, y, mx, my);
            }
        }

        // Bottom: Mode bind + Greatsword action / Singular Blade form cycle button
        drawBindRow(g, x, y, 135, 224, 140, "Цикл режима:", ArmorKeyBindsSC.BIND_TOOL_MODE, mx, my);
        if (tool.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC
                && !com.sc.item.GreatswordCombatSC.activeGreatswordActions(tool).isEmpty()) {
            boolean hot = GuiBigSC.isOver(282, 224, 138, 16, mx, my);
            drawPill(g, x + 282, y + 224, 138, 16,
                    "Приём: " + com.sc.item.GreatswordCombatSC.selectedActionNameRu(tool),
                    VIOLET, hot ? 0xFF2E1848 : 0xFF170D24);
        } else if (tool.getItem() instanceof ItemBladeSC
                && !(tool.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC)
                && ToolModulesSC.isChipActive(tool, ToolChipKind.BLADE_SINGULAR)) {
            boolean hot = GuiBigSC.isOver(282, 224, 138, 16, mx, my);
            drawPill(g, x + 282, y + 224, 138, 16, "Форма: " + ItemBladeSC.getForm(tool).ruName(),
                    VIOLET, hot ? 0xFF2E1848 : 0xFF170D24);
        } else {
            TextFitSC.draw(g, font, "Наведите на модуль для описания", x + 282, y + 228, 140, DIM);
        }
        String foot = fieldTrustPopupOpen
                ? "Введите ник + Enter или нажмите на игрока рядом | ЛКМ по нику - удалить"
                : listeningBindId != null
                ? "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc - сброс"
                : "ЛКМ по карточке - ВКЛ/ВЫКЛ | [Кл:] - бинд (ПКМ - сброс)";
        TextFitSC.draw(g, font, foot, x + 136, y + 244, 286,
                (listeningBindId != null || fieldTrustPopupOpen) ? AMBER : GREEN);
    }

    private void renderShieldFieldTrustPopup(GuiGraphics g, Player p, ItemStack shield, int x, int y, double mx, double my) {
        int px = 135, py = 74, pw = 286, ph = 122;
        g.fill(x + px, y + py, x + px + pw, y + py + ph, AMBER);
        g.fill(x + px + 1, y + py + 1, x + px + pw - 1, y + py + ph - 1, 0xFF0A141E);

        g.drawString(font, "Доступ к приватному полю щита (" + com.sc.item.EnergyShieldSC.getFieldTrusted(shield).size()
                + "/" + com.sc.item.EnergyShieldSC.MAX_FIELD_TRUSTED + ")", x + px + 6, y + py + 5, AMBER, false);
        boolean closeHot = GuiBigSC.isOver(px + pw - 16, py + 3, 13, 12, mx, my);
        drawPill(g, x + px + pw - 16, y + py + 3, 13, 12, "X", RED, closeHot ? 0xFF421620 : 0xFF220E14);

        // Text input box + Add button
        g.fill(x + px + 6, y + py + 19, x + px + 214, y + py + 35, CYAN);
        g.fill(x + px + 7, y + py + 20, x + px + 213, y + py + 34, 0xFF050C12);
        String shown = fieldTrustInput.isEmpty() ? "Введите ник игрока..." : (fieldTrustInput + "_");
        TextFitSC.draw(g, font, shown, x + px + 10, y + py + 23, 200, fieldTrustInput.isEmpty() ? DIM : 0xFFFFFFFF);
        boolean addHot = GuiBigSC.isOver(px + 218, py + 19, 62, 16, mx, my);
        drawPill(g, x + px + 218, y + py + 19, 62, 16, "+ Добавить", GREEN, addHot ? 0xFF18422C : 0xFF0E261A);

        // Nearby players quick-add row
        List<String> nearby = collectNearbyPlayerNames(p, shield);
        g.drawString(font, "Рядом:", x + px + 6, y + py + 41, DIM, false);
        if (nearby.isEmpty()) {
            g.drawString(font, "нет других игроков", x + px + 46, y + py + 41, 0xFF526674, false);
        } else {
            for (int i = 0; i < Math.min(3, nearby.size()); i++) {
                int bx = px + 46 + i * 78;
                boolean hot = GuiBigSC.isOver(bx, py + 38, 74, 14, mx, my);
                drawPill(g, x + bx, y + py + 38, 74, 14, "+" + nearby.get(i), CYAN, hot ? 0xFF183A4C : 0xFF0E222E);
            }
        }

        // Trusted list (up to 12 in 3x4 grid, click to remove)
        List<String> trusted = com.sc.item.EnergyShieldSC.getFieldTrusted(shield);
        if (trusted.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Список пуст — в приватном режиме выталкиваются все чужие",
                    x + px + pw / 2, y + py + 76, pw - 14, DIM);
        } else {
            for (int i = 0; i < Math.min(12, trusted.size()); i++) {
                int col = i % 3, row = i / 3;
                int tx = px + 6 + col * 92;
                int ty = py + 56 + row * 15;
                boolean hot = GuiBigSC.isOver(tx, ty, 88, 13, mx, my);
                drawPill(g, x + tx, y + ty, 88, 13, trusted.get(i) + " [x]",
                        hot ? RED : 0xFFE6F4FC, hot ? 0xFF3C141E : 0xFF13222E);
            }
        }
    }

    private List<String> collectNearbyPlayerNames(Player self, ItemStack shield) {
        List<String> out = new ArrayList<>();
        if (minecraft == null || minecraft.level == null) return out;
        List<String> existing = com.sc.item.EnergyShieldSC.getFieldTrusted(shield);
        for (Player other : minecraft.level.players()) {
            if (other == self || other.isSpectator()) continue;
            if (other.distanceToSqr(self) > 32.0 * 32.0) continue;
            String n = other.getGameProfile().getName();
            boolean already = false;
            for (String e : existing) {
                if (e.equalsIgnoreCase(n)) { already = true; break; }
            }
            if (!already) out.add(n);
            if (out.size() >= 3) break;
        }
        return out;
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
        } else if (activeTab >= 7 && !fieldTrustPopupOpen) {
            ItemStack tool = toolStackForTab(p, activeTab);
            if (!tool.isEmpty()) {
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                List<EmpModuleKind> eMods = tool.getItem() instanceof ItemEmpGunSC gun ? gun.getInstalledModules(tool) : List.of();
                int total = tChips.size() + eMods.size();
                boolean hasField = tool.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                        && ToolModulesSC.hasChip(tool, ToolChipKind.SHIELD_ENERGY_FIELD);
                for (int i = 0; i < Math.min(hasField ? 10 : 12, total); i++) {
                    int cx = 135 + (i % 2) * 145, cy = 74 + (i / 2) * 25;
                    if (GuiBigSC.isOver(cx, cy, 141, 23, mx, my)) {
                        List<Component> lines = new ArrayList<>();
                        if (i < tChips.size()) {
                            ToolChipKind tc = tChips.get(i);
                            boolean disabled = ToolModulesSC.isChipDisabled(tool, tc);
                            lines.add(Component.literal(tc.ruName() + " [T" + tc.tier() + "]").withStyle(ChatFormatting.GOLD));
                            lines.add(Component.literal(tc.ruSummary()).withStyle(ChatFormatting.WHITE));
                            if (tc == ToolChipKind.SHIELD_ENERGY_FIELD) {
                                int r = com.sc.item.EnergyShieldSC.getFieldRadius(tool);
                                long euT = com.sc.item.EnergyShieldSC.fieldEuPerTick(tool);
                                int heatS = com.sc.item.EnergyShieldSC.fieldHeatPerSec(tool);
                                boolean priv = com.sc.item.EnergyShieldSC.isFieldPrivate(tool);
                                lines.add(Component.literal("Радиус: " + r + " бл. | Расход: " + euT
                                        + " EU/t | Нагрев: +" + heatS + "/с").withStyle(ChatFormatting.AQUA));
                                lines.add(Component.literal("Приватная зона: " + (priv ? "ВКЛ (+65% EU, +нагрев)" : "ВЫКЛ")
                                        + " | Доверенных: " + com.sc.item.EnergyShieldSC.getFieldTrusted(tool).size())
                                        .withStyle(priv ? ChatFormatting.RED : ChatFormatting.GRAY));
                            } else if (tc.euCost() > 0) {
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
        if (GuiBigSC.isOver(349, 6, 48, 14, mx, my)) {
            List<Component> lines = List.of(
                    Component.literal("HUD брони: " + (ArmorHudConfigSC.isVisible() ? "ВКЛ" : "ВЫКЛ")
                            + " (" + ArmorHudConfigSC.styleNameRu() + ")").withStyle(ChatFormatting.AQUA),
                    Component.literal("ЛКМ - скрыть/показать HUD | ПКМ - сменить вид (3D / Компакт)").withStyle(ChatFormatting.YELLOW)
            );
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (GuiBigSC.isOver(400, 6, 26, 14, mx, my)) {
            List<Component> lines = List.of(
                    Component.literal("Позиция и масштаб HUD брони").withStyle(ChatFormatting.GOLD),
                    Component.literal("Открыть редактор перетаскивания HUD на экране").withStyle(ChatFormatting.YELLOW)
            );
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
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
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        int pMode = ItemEnergyArmorSC.getPowerMode(chest);
        g.drawString(font, "Режим мощности костюма:", x + 136, y + 49, CYAN, false);
        String[] pmNames = {"СТАНДАРТ", "ЭКОНОМ (-25%)", "БОЙ (макс.)"};
        for (int m = 0; m < 3; m++) {
            int bx = 136 + m * 95;
            boolean act = pMode == m;
            drawPill(g, x + bx, y + 60, 92, 16, pmNames[m], act ? CYAN : DIM,
                    act ? 0xFF143C4E : GuiBigSC.isOver(bx, 60, 92, 16, mx, my) ? 0xFF102430 : 0xFF0C1822);
        }

        ArmorCoreKind core = ItemEnergyArmorSC.getCore(chest);
        String coreHdr = core != null
                ? ("Ядро (D2): " + core.ruName() + " (+" + core.euPerTick() + " EU/t)")
                : "Микрореактор нагрудника (D2): не установлен";
        TextFitSC.draw(g, font, coreHdr, x + 136, y + 82, 282, core != null ? AMBER : DIM);
        if (core != null) {
            int cm = ItemEnergyArmorSC.getCoreMode(chest);
            String[] cmNames = {"АВТО (<95%)", "ВКЛ (100%)", "ВЫКЛ"};
            for (int m = 0; m < 3; m++) {
                int bx = 136 + m * 95;
                boolean act = cm == m;
                drawPill(g, x + bx, y + 94, 92, 16, cmNames[m], act ? AMBER : DIM,
                        act ? 0xFF3A2810 : GuiBigSC.isOver(bx, 94, 92, 16, mx, my) ? 0xFF241B0E : 0xFF0C1822);
            }
        } else {
            g.drawString(font, "Установите энергоядро в нагрудник на Станции обслуживания", x + 136, y + 97, DIM, false);
        }

        g.drawString(font, "Бинды режимов (ПКМ - сброс):", x + 136, y + 116, CYAN, false);
        drawBindRow(g, x, y, 136, 128, 138, "Мощность:", ArmorKeyBindsSC.BIND_POWER_CYCLE, mx, my);
        drawBindRow(g, x, y, 280, 128, 138, "Ядро:", ArmorKeyBindsSC.BIND_CORE_CYCLE, mx, my);

        g.fill(x + 136, y + 149, x + 418, y + 150, FRAME);
        g.drawString(font, "HUD брони (вид, масштаб, позиция на экране):", x + 136, y + 154, CYAN, false);

        // Row 1: Visibility toggle, 2 styles toggle, interactive mouse drag editor
        boolean hudVis = ArmorHudConfigSC.isVisible();
        drawPill(g, x + 136, y + 166, 76, 16, hudVis ? "HUD: ВКЛ" : "HUD: ВЫКЛ",
                hudVis ? GREEN : RED,
                GuiBigSC.isOver(136, 166, 76, 16, mx, my) ? (hudVis ? 0xFF163D2B : 0xFF3D161E) : 0xFF0C1822);

        drawPill(g, x + 216, y + 166, 112, 16, "Вид: " + ArmorHudConfigSC.styleNameRu(),
                CYAN, GuiBigSC.isOver(216, 166, 112, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);

        drawPill(g, x + 332, y + 166, 86, 16, "Двигать мышкой",
                AMBER, GuiBigSC.isOver(332, 166, 86, 16, mx, my) ? 0xFF3A2810 : 0xFF1C170D);

        // Row 2: Scale controls + 4 corner presets
        g.drawString(font, "Масштаб:", x + 136, y + 190, DIM, false);
        drawPill(g, x + 186, y + 186, 18, 16, "-", AMBER,
                GuiBigSC.isOver(186, 186, 18, 16, mx, my) ? 0xFF3A2810 : 0xFF0C1822);
        int scPct = Math.round((ArmorHudConfigSC.isAutoScale()
                ? ArmorHudAndKeysSC.getLastComputedScale()
                : ArmorHudConfigSC.getManualScale()) * 100.0F);
        String scTxt = ArmorHudConfigSC.isAutoScale() ? ("Авто (" + scPct + "%)") : ("Руч. " + scPct + "%");
        drawPill(g, x + 207, y + 186, 76, 16, scTxt,
                ArmorHudConfigSC.isAutoScale() ? CYAN : AMBER,
                GuiBigSC.isOver(207, 186, 76, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 286, y + 186, 18, 16, "+", AMBER,
                GuiBigSC.isOver(286, 186, 18, 16, mx, my) ? 0xFF3A2810 : 0xFF0C1822);

        drawPill(g, x + 312, y + 186, 24, 16, "СЛ", CYAN,
                GuiBigSC.isOver(312, 186, 24, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 339, y + 186, 24, 16, "СП", CYAN,
                GuiBigSC.isOver(339, 186, 24, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 366, y + 186, 24, 16, "НЛ", CYAN,
                GuiBigSC.isOver(366, 186, 24, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 393, y + 186, 25, 16, "НП", CYAN,
                GuiBigSC.isOver(393, 186, 25, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);

        // Row 3: Fine directional nudges + readout + Reset
        g.drawString(font, "Сдвиг:", x + 136, y + 210, DIM, false);
        drawPill(g, x + 176, y + 206, 22, 16, "<", 0xFFEAF8FF,
                GuiBigSC.isOver(176, 206, 22, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 201, y + 206, 22, 16, "^", 0xFFEAF8FF,
                GuiBigSC.isOver(201, 206, 22, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 226, y + 206, 22, 16, "v", 0xFFEAF8FF,
                GuiBigSC.isOver(226, 206, 22, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);
        drawPill(g, x + 251, y + 206, 22, 16, ">", 0xFFEAF8FF,
                GuiBigSC.isOver(251, 206, 22, 16, mx, my) ? 0xFF14384A : 0xFF0C1822);

        String posTxt = "X:" + Math.round(ArmorHudConfigSC.getPosX() * 100.0F)
                + "% Y:" + Math.round(ArmorHudConfigSC.getPosY() * 100.0F) + "%";
        TextFitSC.draw(g, font, posTxt, x + 278, y + 210, 72, DIM);

        drawPill(g, x + 354, y + 206, 64, 16, "Сброс HUD", RED,
                GuiBigSC.isOver(354, 206, 64, 16, mx, my) ? 0xFF3D161E : 0xFF1E1014);

        if (listeningBindId != null) {
            TextFitSC.draw(g, font, "Нажмите клавишу (+Ctrl/Shift/Alt) или M3-M5 | Esc - сброс", x + 136, y + 232, 282, AMBER);
        } else {
            TextFitSC.draw(g, font, "[K] Консоль | [R] Рывок | [V] НВ | [Shift+V] Скрыть HUD", x + 136, y + 232, 282, DIM);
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
        if (fieldTrustPopupOpen) {
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                fieldTrustPopupOpen = false;
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
                if (!fieldTrustInput.isEmpty()) {
                    fieldTrustInput = fieldTrustInput.substring(0, fieldTrustInput.length() - 1);
                }
                return true;
            }
            if (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                Player p = player();
                int hand = p != null ? toolHandForTab(p, activeTab) : -1;
                if (hand >= 0 && !fieldTrustInput.trim().isEmpty()) {
                    SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_ADD_TRUSTED, 0, fieldTrustInput.trim());
                    fieldTrustInput = "";
                }
                return true;
            }
            return true;
        }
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
    public boolean charTyped(char codePoint, int modifiers) {
        if (fieldTrustPopupOpen) {
            if ((Character.isLetterOrDigit(codePoint) || codePoint == '_' || codePoint == '-')
                    && fieldTrustInput.length() < 24) {
                fieldTrustInput += codePoint;
            }
            return true;
        }
        return super.charTyped(codePoint, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Player p = player();
        if (p == null) return false;
        updateLayout();
        double mx = (mouseX - leftPos) / uiScale;
        double my = (mouseY - topPos) / uiScale;

        if (listeningBindId != null) {
            if (button >= 2 && button <= 7) {
                ArmorKeyBindsSC.set(listeningBindId, ArmorKeyBindsSC.MOUSE_BASE + button, ArmorKeyBindsSC.modifiersDown());
            } else if (button == 1) {
                ArmorKeyBindsSC.clear(listeningBindId);
            }
            listeningBindId = null;
            return true;
        }

        // Right-click on HUD resize corner resets scale to Auto
        if (button == 1 && isOverHudResizeHandle(mouseX, mouseY)) {
            ArmorHudConfigSC.setAutoScale(true);
            return true;
        }

        // Right-click clears bind directly (or switches HUD style on HUD header pill)
        if (button == 1) {
            if (GuiBigSC.isOver(349, 6, 48, 14, mx, my)) {
                ArmorHudConfigSC.toggleStyle();
                return true;
            }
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
                if (GuiBigSC.isOver(136, 128, 138, 16, mx, my)) { ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_POWER_CYCLE); return true; }
                if (GuiBigSC.isOver(280, 128, 138, 16, mx, my)) { ArmorKeyBindsSC.clear(ArmorKeyBindsSC.BIND_CORE_CYCLE); return true; }
            } else if (activeTab >= 7) {
                if (fieldTrustPopupOpen) return true;
                ItemStack tool = toolStackForTab(p, activeTab);
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                boolean hasFieldChip = tool.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                        && ToolModulesSC.hasChip(tool, ToolChipKind.SHIELD_ENERGY_FIELD);
                for (int i = 0; i < Math.min(hasFieldChip ? 10 : 12, tChips.size()); i++) {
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

        // Header buttons & tabs stay clickable even if default (0,0) HUD overlaps top-left at high guiScale
        if (GuiBigSC.isOver(349, 6, 48, 14, mx, my)) {
            ArmorHudConfigSC.toggleVisible();
            return true;
        }
        if (GuiBigSC.isOver(400, 6, 26, 14, mx, my)) {
            Minecraft.getInstance().setScreen(new HudPositionScreenSC(this));
            return true;
        }
        if (GuiBigSC.isOver(211, 6, 68, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, -1);
            return true;
        }
        if (GuiBigSC.isOver(282, 6, 64, 14, mx, my)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, -1);
            return true;
        }

        String[] tabsEarly = currentTabs(p);
        int gapEarly = 2;
        int tabWEarly = (W - 16 - gapEarly * (tabsEarly.length - 1)) / tabsEarly.length;
        for (int t = 0; t < tabsEarly.length; t++) {
            if (GuiBigSC.isOver(8 + t * (tabWEarly + gapEarly), 28, tabWEarly, 14, mx, my)) {
                activeTab = t;
                fieldTrustPopupOpen = false;
                return true;
            }
        }

        // Direct mouse resize or drag of the live Armor HUD right inside [K]
        if (liveHud != null) {
            if (isOverHudResizeHandle(mouseX, mouseY)) {
                hudResizing = true;
                hudResizeStartX = mouseX;
                hudResizeStartY = mouseY;
                hudResizeStartScale = liveHud.scale();
                return true;
            }
            if (isOverHudBody(mouseX, mouseY)) {
                hudDragging = true;
                hudDragOffX = mouseX - liveHud.drawX();
                hudDragOffY = mouseY - liveHud.drawY();
                return true;
            }
        }

        for (int i = 0; i < 4; i++) {
            if (GuiBigSC.isOver(12, 132 + i * 24, 108, 22, mx, my)) {
                activeTab = i;
                fieldTrustPopupOpen = false;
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
                if (GuiBigSC.isOver(136 + m * 95, 60, 92, 16, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, m);
                    return true;
                }
                if (GuiBigSC.isOver(136 + m * 95, 94, 92, 16, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, m);
                    return true;
                }
            }
            if (GuiBigSC.isOver(136, 128, 138, 16, mx, my)) { listeningBindId = ArmorKeyBindsSC.BIND_POWER_CYCLE; return true; }
            if (GuiBigSC.isOver(280, 128, 138, 16, mx, my)) { listeningBindId = ArmorKeyBindsSC.BIND_CORE_CYCLE; return true; }

            // HUD settings row 1
            if (GuiBigSC.isOver(136, 166, 76, 16, mx, my)) { ArmorHudConfigSC.toggleVisible(); return true; }
            if (GuiBigSC.isOver(216, 166, 112, 16, mx, my)) { ArmorHudConfigSC.toggleStyle(); return true; }
            if (GuiBigSC.isOver(332, 166, 86, 16, mx, my)) {
                Minecraft.getInstance().setScreen(new HudPositionScreenSC(this));
                return true;
            }

            // HUD settings row 2 (scale & corners)
            if (GuiBigSC.isOver(186, 186, 18, 16, mx, my)) {
                ArmorHudConfigSC.adjustScale(-0.05F, ArmorHudAndKeysSC.getLastComputedScale());
                return true;
            }
            if (GuiBigSC.isOver(207, 186, 76, 16, mx, my)) {
                ArmorHudConfigSC.setAutoScale(true);
                return true;
            }
            if (GuiBigSC.isOver(286, 186, 18, 16, mx, my)) {
                ArmorHudConfigSC.adjustScale(0.05F, ArmorHudAndKeysSC.getLastComputedScale());
                return true;
            }
            if (GuiBigSC.isOver(312, 186, 24, 16, mx, my)) { ArmorHudConfigSC.setCorner(0); return true; }
            if (GuiBigSC.isOver(339, 186, 24, 16, mx, my)) { ArmorHudConfigSC.setCorner(1); return true; }
            if (GuiBigSC.isOver(366, 186, 24, 16, mx, my)) { ArmorHudConfigSC.setCorner(2); return true; }
            if (GuiBigSC.isOver(393, 186, 25, 16, mx, my)) { ArmorHudConfigSC.setCorner(3); return true; }

            // HUD settings row 3 (fine arrows & reset)
            if (GuiBigSC.isOver(176, 206, 22, 16, mx, my)) { ArmorHudConfigSC.nudge(-0.05F, 0.0F); return true; }
            if (GuiBigSC.isOver(201, 206, 22, 16, mx, my)) { ArmorHudConfigSC.nudge(0.0F, -0.05F); return true; }
            if (GuiBigSC.isOver(226, 206, 22, 16, mx, my)) { ArmorHudConfigSC.nudge(0.0F, 0.05F); return true; }
            if (GuiBigSC.isOver(251, 206, 22, 16, mx, my)) { ArmorHudConfigSC.nudge(0.05F, 0.0F); return true; }
            if (GuiBigSC.isOver(354, 206, 64, 16, mx, my)) { ArmorHudConfigSC.reset(); return true; }
        } else if (activeTab >= 7) {
            int hand = toolHandForTab(p, activeTab);
            ItemStack tool = toolStackForTab(p, activeTab);
            if (hand >= 0 && !tool.isEmpty()) {
                boolean hasFieldChip = tool.getItem() instanceof com.sc.item.EnergyShieldSC.ItemEnergyShieldSC
                        && ToolModulesSC.hasChip(tool, ToolChipKind.SHIELD_ENERGY_FIELD);

                if (GuiBigSC.isOver(334, 48, 86, 14, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_MODE, hand, 0);
                    return true;
                }
                if (hasFieldChip) {
                    if (GuiBigSC.isOver(135, 200, 92, 18, mx, my)) {
                        SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_CYCLE_RADIUS, 0, "");
                        return true;
                    }
                    if (GuiBigSC.isOver(231, 200, 96, 18, mx, my)) {
                        SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_TOGGLE_PRIVATE, 0, "");
                        return true;
                    }
                    if (GuiBigSC.isOver(331, 200, 90, 18, mx, my)) {
                        fieldTrustPopupOpen = !fieldTrustPopupOpen;
                        return true;
                    }
                    if (fieldTrustPopupOpen) {
                        int px = 135, py = 74, pw = 286;
                        if (GuiBigSC.isOver(px + pw - 16, py + 3, 13, 12, mx, my)) {
                            fieldTrustPopupOpen = false;
                            return true;
                        }
                        if (GuiBigSC.isOver(px + 218, py + 19, 62, 16, mx, my)) {
                            if (!fieldTrustInput.trim().isEmpty()) {
                                SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_ADD_TRUSTED, 0, fieldTrustInput.trim());
                                fieldTrustInput = "";
                            }
                            return true;
                        }
                        List<String> nearby = collectNearbyPlayerNames(p, tool);
                        for (int i = 0; i < Math.min(3, nearby.size()); i++) {
                            int bx = px + 46 + i * 78;
                            if (GuiBigSC.isOver(bx, py + 38, 74, 14, mx, my)) {
                                SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_ADD_TRUSTED, 0, nearby.get(i));
                                return true;
                            }
                        }
                        List<String> trusted = com.sc.item.EnergyShieldSC.getFieldTrusted(tool);
                        for (int i = 0; i < Math.min(12, trusted.size()); i++) {
                            int col = i % 3, row = i / 3;
                            int tx = px + 6 + col * 92;
                            int ty = py + 56 + row * 15;
                            if (GuiBigSC.isOver(tx, ty, 88, 13, mx, my)) {
                                SCNetwork.sendShieldFieldConfig(hand, SCNetwork.FIELD_CFG_REMOVE_TRUSTED, 0, trusted.get(i));
                                return true;
                            }
                        }
                        return true;
                    }
                }
                boolean hasGsAct = tool.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC
                        && !com.sc.item.GreatswordCombatSC.activeGreatswordActions(tool).isEmpty();
                boolean hasBladeForm = tool.getItem() instanceof ItemBladeSC
                        && !(tool.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC)
                        && ToolModulesSC.isChipActive(tool, ToolChipKind.BLADE_SINGULAR);
                if ((hasGsAct || hasBladeForm) && GuiBigSC.isOver(282, 224, 138, 16, mx, my)) {
                    SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_MODE, hand, 1);
                    return true;
                }
                if (GuiBigSC.isOver(135, 224, 140, 16, mx, my)) {
                    listeningBindId = ArmorKeyBindsSC.BIND_TOOL_MODE;
                    return true;
                }
                List<ToolChipKind> tChips = ToolModulesSC.getInstalledChips(tool);
                for (int i = 0; i < Math.min(hasFieldChip ? 10 : 12, tChips.size()); i++) {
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

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && liveHud != null) {
            if (hudResizing) {
                float dx = (float) (mouseX - hudResizeStartX) / Math.max(1, liveHud.logicalW());
                float dy = (float) (mouseY - hudResizeStartY) / Math.max(1, liveHud.logicalH());
                float delta = Math.abs(dx) >= Math.abs(dy) ? dx : dy;
                ArmorHudConfigSC.setManualScale(hudResizeStartScale + delta);
                return true;
            }
            if (hudDragging) {
                int margin = 4;
                int minX = margin;
                int maxX = Math.max(minX, width - liveHud.scaledW() - margin);
                int minY = margin;
                int maxY = Math.max(minY, height - liveHud.scaledH() - margin);
                float nx = maxX > minX ? (float) ((mouseX - hudDragOffX - minX) / (maxX - minX)) : 0.0F;
                float ny = maxY > minY ? (float) ((mouseY - hudDragOffY - minY) / (maxY - minY)) : 0.0F;
                ArmorHudConfigSC.setPosition(nx, ny);
                return true;
            }
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && (hudDragging || hudResizing)) {
            hudDragging = false;
            hudResizing = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY != 0.0 && liveHud != null && (isOverHudBody(mouseX, mouseY) || isOverHudResizeHandle(mouseX, mouseY))) {
            ArmorHudConfigSC.adjustScale(scrollY > 0 ? 0.05F : -0.05F, liveHud.scale());
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }
}
