package com.sc.client.gui;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity;
import com.sc.block.BlockQuarrySC.QuarryBlockEntity.ExoOreChance;
import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.machine.QuarryModuleKind;
import com.sc.menu.Phase5MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static com.sc.menu.Phase5MenusSC.*;
import static com.sc.menu.Phase5MenusSC.QuarryMenu.*;

/**
 * Wide 316x264 multi-tab console for Silicon Quarry (LV-EV, Variant G) and
 * Exo Drilling Rig (XV, Variant B), matching 1.7.10 full-height/short-height tab
 * layout, scrollable Exo ore probability + haul table, and soft low-glare industrial palette.
 */
public class QuarryViewSC extends ScaledContainerScreenSC<Phase5MenusSC.QuarryMenu> {

    private static final ResourceLocation TEX_QUARRY_ON =
            SiliconAgeMod.id("textures/gui/scenes/quarry_pit_on.png");
    private static final ResourceLocation TEX_QUARRY_OFF =
            SiliconAgeMod.id("textures/gui/scenes/quarry_pit_off.png");
    private static final ResourceLocation TEX_EXO_ON =
            SiliconAgeMod.id("textures/gui/scenes/exo_drill_on.png");
    private static final ResourceLocation TEX_EXO_OFF =
            SiliconAgeMod.id("textures/gui/scenes/exo_drill_off.png");

    private static final int GHOST_X = 61;
    private static final int GHOST_Y = 74;

    // Exo ore probability list geometry (on TAB_MAP_LENS for XV, inside x=8..276, y=34..170)
    private static final int LIST_X = 98;
    private static final int LIST_Y = 54;
    private static final int LIST_W = 166;
    private static final int LIST_ROW_H = 16;
    private static final int LIST_VISIBLE = 7;
    private static final int SB_X = 266;
    private static final int SB_W = 6;
    private static final int SB_H = LIST_VISIBLE * LIST_ROW_H;

    // Soft, eye-friendly industrial palette (no harsh neon borders)
    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int ACCENT_VIOLET = 0xFFB08AD8;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int LCD_BG = 0xFF0D1A25;
    private static final int LCD_BORDER = 0xFF2D4353;
    private static final int BTN_BORDER = 0xFF3E5261;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER_BG = 0xFF1E3240;
    private static final int BTN_ACTIVE_BG = 0xFF183440;
    private static final int BTN_ACTIVE_EXO_BG = 0xFF271B38;

    private static final String[] QUARRY_TABS = {
            "Карьер", "Зона", "Карта", "Выход", "Функц.", "Модули", "Баки"
    };
    private static final String[] EXO_TABS = {
            "Буровая", "Луч", "Линзы", "Выход", "Функц.", "Модули"
    };
    private static final String[] POWER_MODES = {"Эконом", "Стандарт", "Турбо"};
    private static final String[] FILTER_MODES = {"Выкл", "Белый", "Чёрный"};
    private static final String[] OUT_SIDES = {"Авто", "Низ", "Верх", "Север", "Юг", "Запад", "Восток"};
    private static final String[] REPLACE_MODES = {"Воздух", "Булыжник", "Земля", "Стекло"};
    private static final String[] SHOW_MODES = {"Всегда", "С ключом", "В меню", "Скрыто"};

    public static BlockPos openPos;

    private record Btn(int x, int y, int w, int h, int id, int arg,
                       String label, String tip, boolean active, boolean enabled, boolean riveted) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC powerWidget;
    private EditBox trustInput;
    private boolean accessOverlay;
    private int funcPage;
    private int trustPage;
    private int lensMode; // 0 = chances (%), 1 = hauled log
    private int lensScroll;
    private int lensMaxScroll;
    private int lensTotalRows;
    private boolean draggingScroll;
    private List<Component> hoverLines;

    public QuarryViewSC(Phase5MenusSC.QuarryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.QW;
        imageHeight = SCMenuLayout.QH;
        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return powered(); }
            @Override public int getRedstoneMode() { return redstone(); }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.isSyncedAcceptsAnyVoltage(); }
        });
    }

    @Override
    protected void init() {
        super.init();
        openPos = menu.getMenuBlockPos();
        trustInput = new EditBox(font, leftPos + 16, topPos + 226, 178, 16, Component.literal("Ник"));
        trustInput.setMaxLength(32);
        trustInput.setBordered(true);
        trustInput.setVisible(false);
        addRenderableWidget(trustInput);
        menu.setActiveTab(menu.getActiveTab());
    }

    @Override
    public void removed() {
        if (menu.getMenuBlockPos().equals(openPos)) {
            openPos = null;
        }
        super.removed();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (trustInput != null) {
            boolean show = accessOverlay && menu.getActiveTab() == TAB_MAIN;
            trustInput.setVisible(show);
            trustInput.active = show;
            if (!show && trustInput.isFocused()) {
                trustInput.setFocused(false);
            }
        }
    }

    private long v(int idx) { return menu.value(idx); }
    private boolean on(int idx) { return v(idx) != 0L; }
    private boolean exo() { return menu.isExo(); }
    private boolean powered() { return on(Q_POWER); }
    private int redstone() { return Math.clamp(v(Q_REDSTONE), 0, 2); }
    private boolean running() { return on(Q_RUNNING); }
    private boolean done() { return on(Q_DONE); }
    private int accent() { return exo() ? ACCENT_VIOLET : ACCENT_CYAN; }
    private int powerShiftX() { return SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X; }

    private boolean isActivelyMining() {
        return powered() && running() && !done() && (exo() || on(Q_HAS_HEAD));
    }

    private boolean isLineTooStrong() {
        Tier line = menu.getSyncedLineTier();
        return !menu.isSyncedAcceptsAnyVoltage()
                && line != null
                && menu.getSyncedInputTier().excessTiersOf(line) > 0;
    }

    private void send(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }

    private void selectTab(int tab) {
        accessOverlay = false;
        draggingScroll = false;
        menu.setActiveTab(tab);
        send(BTN_Q_TAB, tab);
    }

    private void addBtn(int x, int y, int w, int h, int id, int arg,
                        String label, String tip, boolean active, boolean enabled, boolean riveted) {
        buttons.add(new Btn(x, y, w, h, id, arg, label, tip, active, enabled, riveted));
    }

    private void setHover(String text) {
        hoverLines = List.of(Component.literal(text));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        buttons.clear();
        hoverLines = null;

        int tab = menu.getActiveTab();
        boolean showInv = menu.showsInventoryOnTab(tab);
        int screenH = showInv ? SCMenuLayout.Q_SCREEN_H_SHORT : SCMenuLayout.Q_SCREEN_H_FULL;

        GuiBigSC.windowSized(g, x, y, SCMenuLayout.QW, SCMenuLayout.QH,
                SCMenuLayout.Q_SEPARATOR_Y, showInv,
                SCMenuLayout.Q_INV_X, SCMenuLayout.Q_INV_Y, SCMenuLayout.Q_HOTBAR_Y);
        GuiBigSC.titleBarSized(g, font, x, y, SCMenuLayout.QW, title, menu.getBaseTier());

        drawTabStrip(g, x, y, rx, ry);

        GuiHoloSC.screen(g, x + SCMenuLayout.Q_SCREEN_X, y + SCMenuLayout.Q_SCREEN_Y,
                SCMenuLayout.Q_SCREEN_W, screenH);
        GuiHoloSC.glint(g, x + SCMenuLayout.Q_SCREEN_X + 2, y + SCMenuLayout.Q_SCREEN_Y + 2,
                SCMenuLayout.Q_SCREEN_W - 4, screenH - 4);

        drawRightColumn(g, x, y, mouseX, mouseY, rx, ry);

        if (tab == TAB_MAIN && accessOverlay) {
            drawAccessOverlay(g, x, y);
        } else {
            switch (tab) {
                case TAB_MAIN -> drawMainTab(g, x, y, anim, rx, ry);
                case TAB_ZONE -> drawZoneTab(g, x, y, rx, ry);
                case TAB_MAP_LENS -> drawMapOrLensTab(g, x, y, anim, rx, ry);
                case TAB_OUTPUT -> drawOutputTab(g, x, y, rx, ry);
                case TAB_FUNCS -> drawFuncsTab(g, x, y);
                case TAB_MODULES -> drawModulesTab(g, x, y, rx, ry);
                case TAB_TANKS -> drawTanksTab(g, x, y, rx, ry);
                default -> drawMainTab(g, x, y, anim, rx, ry);
            }
        }

        drawButtons(g, x, y, rx, ry);

        if (!powered() && isLineTooStrong()) {
            powerWidget.drawOvervoltageWarning(
                    g, font,
                    x + SCMenuLayout.Q_SCREEN_X + 10,
                    y + SCMenuLayout.Q_SCREEN_Y + 46,
                    SCMenuLayout.Q_SCREEN_W - 20
            );
        }
    }

    private void drawRightColumn(GuiGraphics g, int x, int y, int mouseX, int mouseY, int rx, int ry) {
        int shiftX = powerShiftX();
        int gx = x + SCMenuLayout.Q_GAUGE_X;
        int gy = y + SCMenuLayout.Q_SCREEN_Y;
        int gw = SCMenuLayout.GAUGE_W;
        int gh = SCMenuLayout.Q_GAUGE_H;

        float frac = LVMachineViewHelperSC.fraction(v(Q_ENERGY), v(Q_MAX_ENERGY));
        GuiEnergyGaugeSC.draw(g, gx, gy, gw, gh, frac);
        powerWidget.drawButtons(g, x + shiftX, y, mouseX, mouseY);

        if (!powered()) {
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, 0x990B121A);
            String off = "OFF";
            int tw = font.width(off);
            g.drawString(font, off, gx + (gw - tw) / 2, gy + (gh - font.lineHeight) / 2,
                    isLineTooStrong() ? SOFT_RED : 0xFFB0BDC7, false);
        }

        if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X, SCMenuLayout.Q_SCREEN_Y, gw, gh, rx, ry)) {
            setHover(formatEu(v(Q_ENERGY)) + " / " + formatEu(v(Q_MAX_ENERGY)) + " EU");
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X, SCMenuLayout.GAUGE_Y,
                SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            setHover(powered() ? "Отключить питание" : "Включить питание");
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            setHover("Красный камень: " + switch (redstone()) {
                case 1 -> "Есть сигнал";
                case 2 -> "Нет сигнала";
                default -> "Игнорировать";
            });
        }

        ItemStack bat = menu.getSlot(SLOT_BATTERY).getItem();
        long charge = 0L, cap = 0L;
        if (!bat.isEmpty()) {
            IEnergyItemSC eu = bat.getCapability(SCCapabilities.EU_ITEM);
            if (eu != null) {
                charge = eu.getEnergy(bat);
                cap = eu.getMaxEnergy(bat);
            }
        }
        boolean moving = charge > 0L && v(Q_ENERGY) < v(Q_MAX_ENERGY);
        GuiBatterySlotSC.draw(g, x + shiftX, y + (SCMenuLayout.Q_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, charge, cap, false, moving);
    }

    private void drawTabStrip(GuiGraphics g, int x, int y, int rx, int ry) {
        String[] names = exo() ? EXO_TABS : QUARRY_TABS;
        int count = names.length;
        int startX = SCMenuLayout.Q_SCREEN_X;
        int totalW = SCMenuLayout.Q_SCREEN_W;
        int tabY = SCMenuLayout.Q_TAB_Y;
        int tabH = SCMenuLayout.Q_TAB_H;
        int cur = menu.getActiveTab();

        for (int i = 0; i < count; i++) {
            int tx0 = startX + (i * totalW) / count;
            int tx1 = startX + ((i + 1) * totalW) / count - (i < count - 1 ? 1 : 0);
            int tw = tx1 - tx0;
            boolean active = i == cur;
            boolean hot = GuiBigSC.isOver(tx0, tabY, tw, tabH, rx, ry);

            int sx = x + tx0;
            int sy = y + tabY;
            int border = active ? (exo() ? 0xFF7B5EA3 : 0xFF4F8296) : (hot ? 0xFF5D7080 : 0xFF2D3A45);
            int topFill = active ? (exo() ? 0xFF332347 : 0xFF233B4A) : (hot ? 0xFF3C4A56 : 0xFF2E3842);
            int botFill = active ? (exo() ? 0xFF1D132B : 0xFF13242E) : 0xFF212931;

            g.fill(sx, sy, sx + tw, sy + tabH + (active ? 1 : 0), border);
            g.fillGradient(sx + 1, sy + 1, sx + tw - 1, sy + tabH + (active ? 1 : -1), topFill, botFill);
            int rivet = active ? accent() : 0xFF5A6A78;
            g.fill(sx + 2, sy + 2, sx + 3, sy + 3, rivet);
            g.fill(sx + tw - 3, sy + 2, sx + tw - 2, sy + 3, rivet);
            if (active) {
                g.fill(sx + 1, sy + 1, sx + tw - 1, sy + 3, accent());
            }

            int textCol = active ? TEXT_MAIN : (hot ? 0xFFD0DCE6 : 0xFF9EB0BE);
            TextFitSC.drawCentered(g, font, names[i], sx + tw / 2, sy + 4, tw - 4, textCol);
        }
    }

    private void drawMainTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        boolean mining = isActivelyMining();

        // 1. Dynamic vertical depth ruler (x=13..24, y=41..129)
        int rulerX = x + 13;
        int rulerY = y + 41;
        int rulerH = 88;
        g.fill(rulerX, rulerY, rulerX + 11, rulerY + rulerH, 0xFF07111A);
        g.fill(rulerX + 10, rulerY, rulerX + 11, rulerY + rulerH, LCD_BORDER);
        for (int ty = 3; ty < rulerH - 2; ty += 7) {
            int len = (ty % 14 == 3) ? 5 : 3;
            g.fill(rulerX + 10 - len, rulerY + ty, rulerX + 10, rulerY + ty + 1, 0xFF476475);
        }
        long topY = v(Q_BLOCK_Y) - 1;
        long botY = v(Q_BOTTOM_Y);
        long curY = v(Q_LAYER_Y);
        float depthFrac = exo()
                ? (mining ? 0.5F + 0.35F * (float) Math.sin(anim * 0.15F) : 0.88F)
                : (topY > botY ? (float) Math.clamp((double) (topY - curY) / (topY - botY), 0.0, 1.0) : 0.0F);
        int markerY = rulerY + 2 + Math.round(depthFrac * (rulerH - 6));
        g.fill(rulerX + 1, markerY, rulerX + 10, markerY + 2, mining ? accent() : SOFT_AMBER);
        if (GuiBigSC.isOver(13, 41, 11, 88, rx, ry)) {
            setHover(exo() ? "Глубина квантового луча: слой Бедрока"
                    : "Текущий слой Y: " + curY + " (дно Y: " + botY + ")");
        }

        // 2. Large 2.5D scene viewport (x=27..155, y=41..129 -> 128x88)
        int vx = x + 27;
        int vy = y + 41;
        int vw = 128;
        int vh = 88;
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, LCD_BORDER);
        ResourceLocation tex = exo()
                ? (mining ? TEX_EXO_ON : TEX_EXO_OFF)
                : (mining ? TEX_QUARRY_ON : TEX_QUARRY_OFF);
        g.blit(tex, vx, vy, vw, vh, 0.0F, 0.0F, 160, 108, 160, 108);

        if (mining) {
            int cx = vx + vw / 2;
            float pulse = 0.5F + 0.5F * (float) Math.sin(anim * 0.42F);
            int beamAlpha = (int) (70 + 80 * pulse);
            int beamColor = exo()
                    ? ((beamAlpha << 24) | 0xD87EFF)
                    : ((beamAlpha << 24) | 0xF5C95B);
            g.fill(cx - 1, vy + 34, cx + 2, vy + vh - 8, beamColor);
            int travel = (int) ((anim * 1.8F) % 36);
            if (exo()) {
                int ry1 = vy + 32 + (travel % 32);
                g.fill(cx - 11, ry1, cx + 12, ry1 + 1, 0x9970E0F5);
                int ry2 = vy + 32 + ((travel + 16) % 32);
                g.fill(cx - 8, ry2, cx + 9, ry2 + 1, 0x88CE80F0);
            } else {
                int sp1 = vy + vh - 10 - (travel % 16);
                int sp2 = vy + vh - 10 - ((travel + 7) % 14);
                g.fill(cx - 5 - (travel % 5), sp1, cx - 4 - (travel % 5), sp1 + 1, 0xFFEED070);
                g.fill(cx + 4 + ((travel + 2) % 5), sp2, cx + 5 + ((travel + 2) % 5), sp2 + 1, 0xFFE5A838);
            }
        }

        // 3. Spacious right telemetry cards (x=160..271, w=111)
        int tx = x + 160;
        int tw = 111;
        String statusStr;
        int statusCol;
        if (!powered()) {
            statusStr = "Питание выкл";
            statusCol = SOFT_RED;
        } else if (done()) {
            statusStr = "Завершено";
            statusCol = SOFT_AMBER;
        } else if (!running()) {
            statusStr = "На паузе";
            statusCol = SOFT_AMBER;
        } else if (!exo() && !on(Q_HAS_HEAD)) {
            statusStr = "Нет головки";
            statusCol = SOFT_RED;
        } else {
            statusStr = exo() ? "Извлечение" : "Бурение";
            statusCol = SOFT_GREEN;
        }

        drawLcdRow(g, tx, y + 41, tw, 15, "Статус", statusStr, statusCol);
        drawLcdRow(g, tx, y + 58, tw, 15, exo() ? "Слой" : "Слой Y",
                exo() ? "Бедрок" : Long.toString(v(Q_LAYER_Y)), accent());
        drawLcdRow(g, tx, y + 75, tw, 15, "Добыто", formatEu(v(Q_MINED)), TEXT_MAIN);
        drawLcdRow(g, tx, y + 92, tw, 15, "Расход", "-" + formatCompact(v(Q_LAST_EU)) + " EU/t",
                mining ? SOFT_AMBER : TEXT_DIM);

        // Head durability / Exo stability card (y=109..129 -> h=20)
        int cy = y + 109;
        g.fill(tx, cy, tx + tw, cy + 20, LCD_BORDER);
        g.fill(tx + 1, cy + 1, tx + tw - 1, cy + 19, LCD_BG);
        if (exo()) {
            int pct = powered() ? 100 : 0;
            TextFitSC.draw(g, font, "Стабильность: " + pct + "%", tx + 4, cy + 3, tw - 8, ACCENT_VIOLET);
            g.fill(tx + 4, cy + 14, tx + tw - 4, cy + 17, 0xFF1A1426);
            int bw = Math.round((tw - 8) * (pct / 100.0F));
            if (bw > 0) g.fill(tx + 4, cy + 14, tx + 4 + bw, cy + 17, ACCENT_VIOLET);
        } else {
            long headMax = v(Q_HEAD_MAX);
            long headDmg = v(Q_HEAD_DMG);
            if (!on(Q_HAS_HEAD)) {
                TextFitSC.draw(g, font, "Головка: нет", tx + 4, cy + 6, tw - 8, SOFT_RED);
            } else if (headMax < 0) {
                TextFitSC.draw(g, font, "Головка: вечная", tx + 4, cy + 3, tw - 8, ACCENT_CYAN);
                g.fill(tx + 4, cy + 14, tx + tw - 4, cy + 17, ACCENT_CYAN);
            } else {
                float rem = headMax > 0 ? (float) Math.clamp(1.0 - (double) headDmg / headMax, 0.0, 1.0) : 0.0F;
                int pct = Math.round(rem * 100.0F);
                int barCol = pct > 50 ? SOFT_GREEN : (pct > 20 ? SOFT_AMBER : SOFT_RED);
                TextFitSC.draw(g, font, "Головка: " + pct + "%", tx + 4, cy + 3, tw - 8, barCol);
                g.fill(tx + 4, cy + 14, tx + tw - 4, cy + 17, 0xFF14222D);
                int bw = Math.round((tw - 8) * rem);
                if (bw > 0) g.fill(tx + 4, cy + 14, tx + 4 + bw, cy + 17, barCol);
            }
        }

        // 4. Riveted action button row (y=138..156 -> h=18, spacious & readable)
        int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
        String runLabel = done() ? "Готово" : (running() ? "Пауза" : "Старт");
        addBtn(13, 138, 48, 18, BTN_RUN, 0, runLabel,
                running() ? "Приостановить работу" : "Запустить работу", running() && !done(), !done(), true);
        addBtn(64, 138, 46, 18, BTN_Q_RESET, 0, "Сброс",
                "Сбросить прогресс бурения к верхнему слою", false, true, true);
        int xp = (int) v(Q_STORED_XP);
        addBtn(113, 138, 56, 18, BTN_Q_TAKE_XP, 0, "XP: " + xp,
                "Забрать накопленный опыт (" + xp + " XP)", xp > 0, xp > 0, true);
        addBtn(172, 138, 52, 18, BTN_Q_POWER_MODE, 0, POWER_MODES[pm],
                "Режим мощности: " + POWER_MODES[pm], pm == 2, true, true);
        addBtn(227, 138, 44, 18, -100, 0, "Доступ",
                "Управление списком доверенных игроков", accessOverlay, true, true);

        // 5. Spacious lower fluid / telemetry section (y=164..248)
        int capPump = Math.max(1000, (int) v(Q_PUMP_CAP));
        int capWash = Math.max(1000, (int) v(Q_WASH_CAP));
        if (exo()) {
            FluidStack wash = menu.fluidAt(4).copy();
            drawHorizontalFluidBar(g, x + 13, y + 168, 198, 22, wash, capWash, "Вода промывки", 0xFF4295D6, false);
            if (GuiBigSC.isOver(13, 168, 198, 22, rx, ry)) {
                setHover("Вода промывки: " + wash.getAmount() + " / " + capWash + " mB");
            }
            addBtn(215, 168, 56, 22, BTN_Q_CLEAR_WASH, 0, "Слив",
                    "Слить воду из бака промывки", false, !wash.isEmpty(), true);

            // Exo summary panel below wash bar
            g.fill(x + 13, y + 198, x + 271, y + 248, LCD_BORDER);
            g.fill(x + 14, y + 199, x + 270, y + 247, LCD_BG);
            boolean stab = isInstalled(QuarryModuleKind.STABILIZER) && !isDisabled(QuarryModuleKind.STABILIZER);
            boolean deep = isInstalled(QuarryModuleKind.DEEP_SCAN) && !isDisabled(QuarryModuleKind.DEEP_SCAN);
            TextFitSC.draw(g, font, "Сводка Экзо-буровой XV", x + 20, y + 204, 240, ACCENT_VIOLET);
            TextFitSC.draw(g, font, "Открыто линз: " + v(Q_UNLOCKED_LENSES) + " из 8   |   Усиление линз: "
                    + (stab ? "x7" : "x5"), x + 20, y + 219, 246, TEXT_MAIN);
            TextFitSC.draw(g, font, "Глубокий скан: " + (deep ? "все руды модов (#c:ores)" : "базовый пул руд"),
                    x + 20, y + 233, 246, deep ? SOFT_GREEN : TEXT_DIM);
        } else {
            TextFitSC.draw(g, font, "Отсеки насоса и бак промывки", x + 14, y + 164, 250, TEXT_DIM);
            int unlocked = (int) v(Q_UNLOCKED_TANKS);
            for (int i = 0; i < 4; i++) {
                int bx = 13 + (i % 2) * 131;
                int by = 176 + (i / 2) * 23;
                FluidStack fs = menu.fluidAt(i).copy();
                boolean locked = i >= unlocked;
                int col = fluidBarColor(fs, 0xFF4CA8CC);
                String lbl = locked ? ("Отсек " + (i + 1) + " (закрыт)")
                        : (fs.isEmpty() ? ("Насос " + (i + 1) + ": пусто")
                        : (fluidDisplayName(fs) + " " + Math.round(100.0F * fs.getAmount() / capPump) + "%"));
                drawHorizontalFluidBar(g, x + bx, y + by, 127, 19, fs, capPump, lbl, col, locked);
                if (GuiBigSC.isOver(bx, by, 127, 19, rx, ry)) {
                    setHover(locked
                            ? "Отсек насоса " + (i + 1) + ": закрыт на тире " + menu.getBaseTier().name()
                            : "Насос " + (i + 1) + ": " + fluidDisplayName(fs) + " (" + fs.getAmount() + " / " + capPump + " mB)");
                }
            }
            FluidStack wash = menu.fluidAt(4).copy();
            String washLbl = "Вода промывки: " + wash.getAmount() + " / " + capWash + " mB";
            drawHorizontalFluidBar(g, x + 13, y + 224, 258, 22, wash, capWash, washLbl, 0xFF4295D6, false);
            if (GuiBigSC.isOver(13, 224, 258, 22, rx, ry)) {
                setHover("Вода промывки (для модуля Промывка): " + wash.getAmount() + " / " + capWash + " mB");
            }
        }
    }

    private void drawAccessOverlay(GuiGraphics g, int x, int y) {
        g.fill(x + 12, y + 40, x + 272, y + 250, 0xFF0B1620);
        GuiBigSC.frame(g, x + 12, y + 40, 260, 210);
        String owner = parseOwner();
        TextFitSC.draw(g, font, "Доступ · Владелец: " + (owner.isEmpty() ? "-" : owner),
                x + 18, y + 47, 196, accent());
        addBtn(222, 44, 44, 15, -100, 0, "Назад", "Вернуться на главный экран", false, true, true);

        List<String> trusted = parseTrusted();
        int maxPerPage = 7;
        int totalPages = Math.max(1, (trusted.size() + maxPerPage - 1) / maxPerPage);
        trustPage = Math.clamp(trustPage, 0, totalPages - 1);

        if (trusted.isEmpty()) {
            TextFitSC.draw(g, font, "Нет доверенных игроков - введите ник ниже", x + 18, y + 76, 240, TEXT_DIM);
        } else {
            int start = trustPage * maxPerPage;
            for (int i = 0; i < maxPerPage && start + i < trusted.size(); i++) {
                String name = trusted.get(start + i);
                int rowY = 68 + i * 19;
                g.fill(x + 16, y + rowY, x + 244, y + rowY + 16, LCD_BG);
                TextFitSC.draw(g, font, name, x + 22, y + rowY + 4, 216, TEXT_MAIN);
                addBtn(247, rowY, 19, 16, -200 - (start + i), 0, "x",
                        "Удалить " + name, false, true, false);
            }
        }
        if (totalPages > 1) {
            addBtn(16, 206, 24, 14, -101, -1, "<", "Пред. стр.", false, trustPage > 0, false);
            TextFitSC.drawCentered(g, font, (trustPage + 1) + "/" + totalPages, x + 56, y + 209, 28, TEXT_MAIN);
            addBtn(72, 206, 24, 14, -101, 1, ">", "След. стр.", false, trustPage < totalPages - 1, false);
        }
        addBtn(198, 226, 68, 16, -102, 0, "Добавить", "Добавить игрока по нику", true, true, true);
    }

    private void drawZoneTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int showMode = Math.clamp(v(Q_SHOW_MODE), 0, 3);
        int vflags = (int) v(Q_VFLAGS);
        boolean dashOn = (vflags & 1) != 0;
        boolean planeOn = (vflags & 2) != 0;
        int brightPct = Math.clamp(v(Q_BRIGHTNESS), 1, 4) * 25;
        int colFrame = (int) (v(Q_COLOR_FRAME) & 0xFFFFFF);
        int colPlane = (int) (v(Q_COLOR_PLANE) & 0xFFFFFF);

        if (exo()) {
            TextFitSC.draw(g, font, "Параметры квантового луча XV", x + 14, y + 42, 250, ACCENT_VIOLET);
            int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
            drawLcdRow(g, x + 14, y + 58, 256, 16, "Режим мощности", POWER_MODES[pm], SOFT_AMBER);
            drawLcdRow(g, x + 14, y + 77, 256, 16, "Активные линзы", v(Q_UNLOCKED_LENSES) + " из 8 слотов", ACCENT_VIOLET);
            boolean stab = isInstalled(QuarryModuleKind.STABILIZER) && !isDisabled(QuarryModuleKind.STABILIZER);
            boolean deep = isInstalled(QuarryModuleKind.DEEP_SCAN) && !isDisabled(QuarryModuleKind.DEEP_SCAN);
            drawLcdRow(g, x + 14, y + 96, 256, 16, "Стабилизатор", stab ? "x7 усиление (+50% EU)" : "Не установлен (x5)", stab ? SOFT_GREEN : TEXT_DIM);
            drawLcdRow(g, x + 14, y + 115, 256, 16, "Глубокий скан", deep ? "Руды всех модов (#c:ores)" : "Только базовые руды", deep ? ACCENT_CYAN : TEXT_DIM);

            addBtn(14, 140, 124, 18, BTN_Q_POWER_MODE, 0, "Режим: " + POWER_MODES[pm],
                    "Переключить режим мощности луча", pm == 2, true, true);
            addBtn(144, 140, 126, 18, BTN_Q_RESET, 0, "Сбросить цикл",
                    "Сбросить накопленный прогресс цикла", false, true, true);

            TextFitSC.draw(g, font, "Отображение луча в мире (1.7.10)", x + 14, y + 168, 250, TEXT_DIM);
            addBtn(14, 182, 92, 18, BTN_Q_SHOW_ZONE, 0, "Луч: " + SHOW_MODES[showMode],
                    "Когда показывать 3D-луч: " + SHOW_MODES[showMode], showMode != 3, true, false);
            addBtn(110, 182, 52, 18, BTN_Q_VFLAG, 1, "Кольца", "Бегущие кольца по лучу", dashOn, true, false);
            addBtn(166, 182, 48, 18, BTN_Q_VFLAG, 2, "Ореол", "Широкое свечение луча", planeOn, true, false);
            addBtn(218, 182, 52, 18, BTN_Q_BRIGHT, 0, "Ярк " + brightPct + "%",
                    "Яркость луча: " + brightPct + "%", false, true, false);

            addBtn(14, 206, 124, 18, BTN_Q_COLOR_FRAME, 0, "Цвет колец",
                    "Переключить цвет бегущих колец луча", false, true, false);
            addBtn(144, 206, 126, 18, BTN_Q_COLOR_PLANE, 0, "Цвет ядра луча",
                    "Переключить цвет ядра и свечения", false, true, false);
            g.fill(x + 15, y + 226, x + 137, y + 232, 0xFF000000 | colFrame);
            g.fill(x + 145, y + 226, x + 269, y + 232, 0xFF000000 | colPlane);
            return;
        }

        // LV-EV: Full-height spacious Area tab (y=34..256)
        if (on(Q_HAS_CARD)) {
            TextFitSC.draw(g, font, "Активна Карта зоны (задаёт точные границы)", x + 14, y + 41, 254, SOFT_AMBER);
        } else {
            TextFitSC.draw(g, font, "Область выработки: " + v(Q_SIZE_X) + "x" + v(Q_SIZE_Z)
                    + " (максимум " + v(Q_MAX_SIZE) + ")", x + 14, y + 41, 254, ACCENT_CYAN);
        }

        drawStepperRow(g, x, y, 56, "Ширина X", v(Q_SIZE_X), BTN_Q_SIZE_X, 8, 1);
        drawStepperRow(g, x, y, 76, "Длина Z", v(Q_SIZE_Z), BTN_Q_SIZE_Z, 8, 1);
        drawStepperRow(g, x, y, 96, "Смещение X", v(Q_OFF_X), BTN_Q_OFF_X, 8, 1);
        drawStepperRow(g, x, y, 116, "Смещение Z", v(Q_OFF_Z), BTN_Q_OFF_Z, 8, 1);
        drawStepperRow(g, x, y, 136, "Дно Y", v(Q_BOTTOM_Y), BTN_Q_BOTTOM_Y, 16, 1);

        // Geometry row
        addBtn(14, 160, 56, 18, BTN_Q_RESET_OFF, 0, "Центр", "Сбросить смещение X/Z в 0", false, true, true);
        String shapeLbl = v(Q_SHAPE) == 0 ? "Квадрат" : "Круг";
        addBtn(74, 160, 88, 18, BTN_Q_SHAPE, 0, "Форма: " + shapeLbl,
                "Форма выработки: " + shapeLbl, false, true, true);
        int rep = Math.clamp(v(Q_REPLACE), 0, 3);
        addBtn(166, 160, 104, 18, BTN_Q_REPLACE, 0, "Замена: " + REPLACE_MODES[rep],
                "Замена выкопанных блоков: " + REPLACE_MODES[rep], rep != 0, true, true);

        // 1.7.10 world visualization section (calm, low-glare styling)
        g.fill(x + 14, y + 184, x + 270, y + 185, LCD_BORDER);
        TextFitSC.draw(g, font, "Отображение зоны в мире (1.7.10)", x + 14, y + 189, 254, TEXT_DIM);

        addBtn(14, 202, 86, 17, BTN_Q_SHOW_ZONE, 0, "3D: " + SHOW_MODES[showMode],
                "Режим показа 3D-голограммы: " + SHOW_MODES[showMode], showMode != 3, true, false);
        addBtn(104, 202, 54, 17, BTN_Q_VFLAG, 1, "Пунктир", "Бегущий лазерный пунктир", dashOn, true, false);
        addBtn(162, 202, 50, 17, BTN_Q_VFLAG, 2, "Сетка", "Плоскость-сканер на текущем слое", planeOn, true, false);
        addBtn(216, 202, 54, 17, BTN_Q_BRIGHT, 0, "Ярк " + brightPct + "%",
                "Яркость голограммы: " + brightPct + "%", false, true, false);

        addBtn(14, 224, 124, 18, BTN_Q_COLOR_FRAME, 0, "Цвет рамки и ромбов",
                "Переключить цвет лазерной рамки и угловых ромбов", false, true, false);
        addBtn(144, 224, 126, 18, BTN_Q_COLOR_PLANE, 0, "Цвет сетки слоя",
                "Переключить цвет плоскости сканирования", false, true, false);
        g.fill(x + 15, y + 244, x + 137, y + 249, 0xFF000000 | colFrame);
        g.fill(x + 145, y + 244, x + 269, y + 249, 0xFF000000 | colPlane);
    }

    private void drawStepperRow(GuiGraphics g, int x, int y, int rowY,
                                String label, long val, int btnId, int bigStep, int smallStep) {
        TextFitSC.draw(g, font, label, x + 14, y + rowY + 4, 78, TEXT_MAIN);
        addBtn(96, rowY, 28, 16, btnId, -bigStep, "-" + bigStep, "Уменьшить на " + bigStep, false, true, false);
        addBtn(127, rowY, 22, 16, btnId, -smallStep, "-" + smallStep, "Уменьшить на " + smallStep, false, true, false);
        g.fill(x + 152, y + rowY, x + 214, y + rowY + 16, LCD_BORDER);
        g.fill(x + 153, y + rowY + 1, x + 213, y + rowY + 15, LCD_BG);
        TextFitSC.drawCentered(g, font, Long.toString(val), x + 183, y + rowY + 4, 56, accent());
        addBtn(217, rowY, 22, 16, btnId, smallStep, "+" + smallStep, "Увеличить на " + smallStep, false, true, false);
        addBtn(242, rowY, 28, 16, btnId, bigStep, "+" + bigStep, "Увеличить на " + bigStep, false, true, false);
    }

    private void drawMapOrLensTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        if (exo()) {
            drawExoLensesTab(g, x, y, rx, ry);
            return;
        }

        // LV-EV: Large full-height 8x8 layer scan map (152x152)
        int mx = x + 16;
        int my = y + 46;
        int cell = 19;
        int mapSize = cell * 8;
        g.fill(mx - 1, my - 1, mx + mapSize + 1, my + mapSize + 1, LCD_BORDER);
        g.fill(mx, my, mx + mapSize, my + mapSize, 0xFF050D14);

        long lo = v(Q_MAP_LO);
        long hi = v(Q_MAP_HI);
        for (int idx = 0; idx < 64; idx++) {
            int code = (int) (idx < 32 ? ((lo >>> (idx * 2)) & 3L) : ((hi >>> ((idx - 32) * 2)) & 3L));
            int cx = mx + (idx % 8) * cell;
            int cy = my + (idx / 8) * cell;
            int col = switch (code) {
                case 1 -> 0xFF283A47;
                case 2 -> 0xFFD9AE48;
                case 3 -> 0xFF2F80C8;
                default -> 0xFF091520;
            };
            g.fill(cx + 1, cy + 1, cx + cell, cy + cell, col);
        }

        if (isActivelyMining()) {
            int scanY = my + (int) ((anim * 2.0F) % mapSize);
            g.fill(mx, scanY, mx + mapSize, scanY + 2, 0x5572BED4);
        }

        int rx0 = x + 176;
        int rw = 94;
        drawLcdRow(g, rx0, y + 46, rw, 16, "Слой Y", Long.toString(v(Q_LAYER_Y)), ACCENT_CYAN);
        drawLcdRow(g, rx0, y + 66, rw, 16, "Руд", Long.toString(v(Q_SCAN_ORES)), SOFT_AMBER);
        drawLcdRow(g, rx0, y + 86, rw, 16, "Зона", v(Q_SIZE_X) + "x" + v(Q_SIZE_Z), TEXT_MAIN);
        drawLcdRow(g, rx0, y + 106, rw, 16, "Сканер", on(Q_HAS_SCANNER) ? "Авто" : "Ручной",
                on(Q_HAS_SCANNER) ? SOFT_GREEN : TEXT_DIM);

        g.fill(rx0 + 2, y + 132, rx0 + 10, y + 140, 0xFFD9AE48);
        TextFitSC.draw(g, font, "Руды", rx0 + 14, y + 132, 76, SOFT_AMBER);
        g.fill(rx0 + 2, y + 146, rx0 + 10, y + 154, 0xFF2F80C8);
        TextFitSC.draw(g, font, "Жидкости", rx0 + 14, y + 146, 76, ACCENT_CYAN);
        g.fill(rx0 + 2, y + 160, rx0 + 10, y + 168, 0xFF283A47);
        TextFitSC.draw(g, font, "Порода", rx0 + 14, y + 160, 76, TEXT_DIM);

        addBtn(176, 180, 94, 20, BTN_Q_SCAN, 0, "Сканировать",
                "Просканировать текущий слой Y", true, true, true);
        TextFitSC.draw(g, font, "Карта показывает распределение руд и жидкостей на активном слое.",
                x + 16, y + 210, 254, TEXT_DIM);
    }

    /**
     * 1.7.10-parity Exo Rig Lenses tab: 8 lens slots on left + scrollable ore probability / haul table on right.
     */
    private void drawExoLensesTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int unlocked = (int) Math.max(4, v(Q_UNLOCKED_LENSES));
        TextFitSC.draw(g, font, "Линзы (" + unlocked + "/8)", x + 15, y + 40, 78, ACCENT_VIOLET);

        // 4x2 lens pockets on left
        for (int i = 0; i < 8; i++) {
            int sx = LENS_X + (i % 4) * 18;
            int sy = LENS_Y + (i / 4) * 18;
            if (i < unlocked) {
                Slot slot = menu.getSlot(48 + i);
                GuiHoloSC.slot(g, x + sx, y + sy, slot.hasItem());
            } else {
                drawLockedPocket(g, x + sx, y + sy);
                if (GuiBigSC.isOver(sx, sy, 16, 16, rx, ry)) {
                    setHover("Слот закрыт: установите модуль Резонатор");
                }
            }
        }

        // Left summary below lenses (y=94..166)
        boolean stab = isInstalled(QuarryModuleKind.STABILIZER) && !isDisabled(QuarryModuleKind.STABILIZER);
        TextFitSC.draw(g, font, "Бонус: " + (stab ? "x7" : "x5"), x + 16, y + 95, 74, SOFT_GREEN);
        TextFitSC.draw(g, font, "Добыто: " + formatCompact(v(Q_MINED)), x + 16, y + 107, 74, TEXT_MAIN);

        // Compact top-4 hauled icons below left summary
        Map<ResourceLocation, Integer> hauledMap = parseHauledMap();
        if (!hauledMap.isEmpty()) {
            TextFitSC.draw(g, font, "Топ добычи:", x + 16, y + 120, 74, TEXT_DIM);
            int idx = 0;
            for (var e : hauledMap.entrySet()) {
                if (idx >= 4) break;
                int hx = x + 16 + (idx % 2) * 38;
                int hy = y + 132 + (idx / 2) * 18;
                Block b = BuiltInRegistries.BLOCK.get(e.getKey());
                ItemStack icon = new ItemStack(b);
                if (!icon.isEmpty()) g.renderItem(icon, hx, hy);
                TextFitSC.draw(g, font, formatCompact(e.getValue()), hx + 17, hy + 4, 22, TEXT_MAIN);
                idx++;
            }
        } else {
            TextFitSC.draw(g, font, "Линзы повышают", x + 16, y + 124, 76, TEXT_DIM);
            TextFitSC.draw(g, font, "шанс нужной руды", x + 16, y + 135, 76, TEXT_DIM);
        }

        // Right scrollable list: ore chances (%) OR full hauled log
        List<ExoOreChance> chances = menu.computeExoChancesClient();
        long totalWeight = 0L;
        Map<ResourceLocation, ExoOreChance> chanceById = new LinkedHashMap<>();
        for (ExoOreChance c : chances) {
            totalWeight += c.weight();
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(c.block());
            if (id != null) chanceById.put(id, c);
        }
        totalWeight = Math.max(1L, totalWeight);

        List<Map.Entry<ResourceLocation, Integer>> hauledList = new ArrayList<>(hauledMap.entrySet());
        lensTotalRows = lensMode == 0 ? chances.size() : hauledList.size();
        lensMaxScroll = Math.max(0, lensTotalRows - LIST_VISIBLE);
        lensScroll = Math.clamp(lensScroll, 0, lensMaxScroll);

        String listHeader = (lensMode == 0 ? "Шансы руд (" : "Добыто руд (") + lensTotalRows + ")";
        TextFitSC.draw(g, font, listHeader, x + LIST_X, y + 40, 108, ACCENT_VIOLET);
        addBtn(208, 37, 64, 13, -108, 0, lensMode == 0 ? "Шансы %" : "Добыто",
                "Переключить список: Шансы добычи / Лог добытых руд", true, true, false);

        // List background frame
        g.fill(x + LIST_X - 2, y + LIST_Y - 1, x + LIST_X + LIST_W, y + LIST_Y + SB_H + 1, LCD_BORDER);
        g.fill(x + LIST_X - 1, y + LIST_Y, x + LIST_X + LIST_W - 1, y + LIST_Y + SB_H, PANEL_DARK);

        if (lensTotalRows == 0) {
            TextFitSC.draw(g, font, lensMode == 1 ? "Пока ничего не добыто" : "Нет доступных руд",
                    x + LIST_X + 6, y + LIST_Y + 10, LIST_W - 12, TEXT_DIM);
        } else {
            int visible = Math.min(LIST_VISIBLE, lensTotalRows - lensScroll);
            for (int i = 0; i < visible; i++) {
                int rowY = LIST_Y + i * LIST_ROW_H;
                boolean hotRow = GuiBigSC.isOver(LIST_X, rowY, LIST_W - 2, LIST_ROW_H, rx, ry);
                if (hotRow) {
                    g.fill(x + LIST_X - 1, y + rowY, x + LIST_X + LIST_W - 1, y + rowY + LIST_ROW_H, 0xFF172736);
                } else if (i % 2 == 1) {
                    g.fill(x + LIST_X - 1, y + rowY, x + LIST_X + LIST_W - 1, y + rowY + LIST_ROW_H, 0xFF0D1924);
                }

                if (lensMode == 0) {
                    ExoOreChance c = chances.get(lensScroll + i);
                    ItemStack st = new ItemStack(c.block());
                    if (!st.isEmpty()) g.renderItem(st, x + LIST_X, y + rowY);
                    String pctStr = String.format(Locale.ROOT, "%.1f%%", c.weight() * 100.0 / totalWeight);
                    String oreName = st.isEmpty() ? c.block().getName().getString() : st.getHoverName().getString();
                    String prefix = pctStr + (c.lensCount() > 0 ? (" x" + c.multiplier()) : "");
                    int col = c.lensCount() > 0 ? SOFT_GREEN : TEXT_MAIN;
                    TextFitSC.draw(g, font, prefix + "  " + oreName,
                            x + LIST_X + 18, y + rowY + 4, LIST_W - 22, col);

                    if (hotRow) {
                        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(c.block());
                        int cnt = id == null ? 0 : hauledMap.getOrDefault(id, 0);
                        List<Component> tip = new ArrayList<>();
                        tip.add(Component.literal(oreName));
                        tip.add(Component.literal("Шанс добычи: " + pctStr));
                        if (c.lensCount() > 0) {
                            tip.add(Component.literal("Линз: " + c.lensCount() + " (множитель x" + c.multiplier() + ")"));
                        }
                        tip.add(Component.literal("Уже добыто: " + cnt + " шт."));
                        hoverLines = tip;
                    }
                } else {
                    var he = hauledList.get(lensScroll + i);
                    Block b = BuiltInRegistries.BLOCK.get(he.getKey());
                    ItemStack st = new ItemStack(b);
                    if (!st.isEmpty()) g.renderItem(st, x + LIST_X, y + rowY);
                    String oreName = st.isEmpty() ? he.getKey().getPath() : st.getHoverName().getString();
                    ExoOreChance c = chanceById.get(he.getKey());
                    String pctStr = c != null
                            ? String.format(Locale.ROOT, "%.1f%%", c.weight() * 100.0 / totalWeight)
                            : "0.0%";
                    int col = (c != null && c.lensCount() > 0) ? SOFT_GREEN : TEXT_MAIN;
                    TextFitSC.draw(g, font, "x" + formatCompact(he.getValue()) + "  " + oreName,
                            x + LIST_X + 18, y + rowY + 4, LIST_W - 22, col);

                    if (hotRow) {
                        List<Component> tip = new ArrayList<>();
                        tip.add(Component.literal(oreName));
                        tip.add(Component.literal("Добыто: " + he.getValue() + " шт."));
                        tip.add(Component.literal("Текущий шанс: " + pctStr));
                        hoverLines = tip;
                    }
                }
            }
        }

        // Scrollbar on far right (x=SB_X..SB_X+SB_W)
        g.fill(x + SB_X, y + LIST_Y - 1, x + SB_X + SB_W, y + LIST_Y + SB_H + 1, LCD_BORDER);
        g.fill(x + SB_X + 1, y + LIST_Y, x + SB_X + SB_W - 1, y + LIST_Y + SB_H, PANEL_DARK);
        if (lensMaxScroll > 0) {
            int thumbH = Math.max(16, SB_H * LIST_VISIBLE / Math.max(1, lensTotalRows));
            int thumbY = LIST_Y + (SB_H - thumbH) * lensScroll / lensMaxScroll;
            g.fill(x + SB_X + 1, y + thumbY, x + SB_X + SB_W - 1, y + thumbY + thumbH,
                    draggingScroll ? ACCENT_VIOLET : 0xFF5A7387);
        }
    }

    private void drawOutputTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int fm = Math.clamp(v(Q_FILTER_MODE), 0, 2);
        int os = Math.clamp(v(Q_OUT_SIDE), 0, 6);
        addBtn(14, 40, 124, 16, BTN_Q_FILTER_MODE, 0, "Фильтр: " + FILTER_MODES[fm],
                "Режим фильтра предметов (Выкл / Белый / Чёрный)", fm != 0, true, true);
        addBtn(144, 40, 126, 16, BTN_Q_OUT_SIDE, 0, "Выход: " + OUT_SIDES[os],
                "Сторона автовыгрузки предметов", os != 0, true, true);

        TextFitSC.draw(g, font, "Образцы фильтра (ЛКМ задать, ПКМ очистить):", x + 16, y + 61, 250, TEXT_DIM);
        for (int i = 0; i < 9; i++) {
            int gx = GHOST_X + i * 18;
            int gy = GHOST_Y;
            ItemStack ghost = menu.syncedGhostAt(i);
            GuiHoloSC.slot(g, x + gx, y + gy, !ghost.isEmpty());
            if (!ghost.isEmpty()) {
                g.renderItem(ghost, x + gx, y + gy);
            }
            if (GuiBigSC.isOver(gx, gy, 16, 16, rx, ry)) {
                setHover(ghost.isEmpty()
                        ? "Слот фильтра " + (i + 1) + ": кликните предметом"
                        : ghost.getHoverName().getString() + " (ПКМ - очистить)");
            }
        }

        TextFitSC.draw(g, font, "Выходной буфер (27 слотов):", x + 61, y + 96, 180, TEXT_DIM);
        for (int i = 0; i < 27; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }
    }

    private void drawFuncsTab(GuiGraphics g, int x, int y) {
        int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
        addBtn(14, 42, 82, 16, BTN_Q_POWER_MODE, 0, "Режим: " + POWER_MODES[pm],
                "Режим мощности", pm == 2, true, true);

        long fMods = v(Q_FORTUNE_MODS);
        long fCap = Math.min(v(Q_FORTUNE_CAP), Math.max(fMods, 0));
        addBtn(102, 42, 18, 16, BTN_Q_FORTUNE, -1, "-", "Уменьшить предел удачи", false, fMods > 0, false);
        g.fill(x + 122, y + 42, x + 186, y + 58, LCD_BORDER);
        g.fill(x + 123, y + 43, x + 185, y + 57, LCD_BG);
        TextFitSC.drawCentered(g, font, "Удача " + fCap + "/" + fMods, x + 154, y + 46, 60, SOFT_AMBER);
        addBtn(188, 42, 18, 16, BTN_Q_FORTUNE, 1, "+", "Увеличить предел удачи", false, fMods > 0, false);

        List<QuarryModuleKind> list = applicableModules();
        int perPage = 16;
        int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        funcPage = Math.clamp(funcPage, 0, pages - 1);

        addBtn(214, 42, 18, 16, -105, -1, "<", "Предыдущая страница", false, funcPage > 0, false);
        TextFitSC.drawCentered(g, font, (funcPage + 1) + "/" + pages, x + 242, y + 46, 20, TEXT_MAIN);
        addBtn(252, 42, 18, 16, -105, 1, ">", "Следующая страница", false, funcPage < pages - 1, false);

        int start = funcPage * perPage;
        for (int i = 0; i < perPage && start + i < list.size(); i++) {
            QuarryModuleKind k = list.get(start + i);
            int col = i % 2;
            int row = i / 2;
            int bx = 14 + col * 130;
            int by = 66 + row * 22;
            boolean inst = isInstalled(k);
            boolean enabled = inst && !isDisabled(k);
            String name = moduleRussianName(k);
            addBtn(bx, by, 126, 18, BTN_Q_TOGGLE_MOD, k.ordinal(),
                    name,
                    inst ? (enabled ? name + ": включён (клик - выключить)" : name + ": отключён (клик - включить)")
                            : name + ": модуль не установлен",
                    enabled, inst, false);
        }
    }

    private void drawModulesTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int unlocked = (int) v(Q_UNLOCKED_MODS);
        TextFitSC.draw(g, font, "Слоты модулей (открыто " + unlocked + " из 18)", x + 61, y + 40, 180, accent());

        for (int i = 0; i < 18; i++) {
            int sx = MOD_X + (i % 9) * 18;
            int sy = MOD_Y + (i / 9) * 18;
            if (i < unlocked) {
                Slot s = menu.getSlot(27 + i);
                GuiHoloSC.slot(g, x + sx, y + sy, s.hasItem());
            } else {
                drawLockedPocket(g, x + sx, y + sy);
                if (GuiBigSC.isOver(sx, sy, 16, 16, rx, ry)) {
                    setHover("Слот откроется на более высоком тире карьера");
                }
            }
        }

        g.fill(x + 14, y + 100, x + 270, y + 101, LCD_BORDER);
        if (!exo()) {
            TextFitSC.drawCentered(g, font, "Головка", x + HEAD_X + 8, y + 114, 44, SOFT_AMBER);
            GuiHoloSC.slot(g, x + HEAD_X, y + TOOLS_Y, menu.getSlot(45).hasItem());

            TextFitSC.drawCentered(g, font, "Сканер", x + SCANNER_X + 8, y + 114, 44, ACCENT_CYAN);
            GuiHoloSC.slot(g, x + SCANNER_X, y + TOOLS_Y, menu.getSlot(46).hasItem());

            TextFitSC.drawCentered(g, font, "Карта", x + CARD_X + 8, y + 114, 44, SOFT_GREEN);
            GuiHoloSC.slot(g, x + CARD_X, y + TOOLS_Y, menu.getSlot(47).hasItem());
        } else {
            TextFitSC.drawCentered(g, font, "Сканер руд", x + SCANNER_X + 8, y + 114, 80, ACCENT_VIOLET);
            GuiHoloSC.slot(g, x + SCANNER_X, y + TOOLS_Y, menu.getSlot(46).hasItem());
        }

        // 4 machine upgrades right of tools
        TextFitSC.drawCentered(g, font, "Улучшения EU / Трансф.", x + Q_UPG_X + 35, y + 114, 96, TEXT_MAIN);
        for (int i = 0; i < 4; i++) {
            Slot s = menu.getSlot(FIRST_UPGRADE_SLOT + i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }
    }

    private void drawTanksTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int unlocked = (int) v(Q_UNLOCKED_TANKS);
        int capPump = Math.max(1000, (int) v(Q_PUMP_CAP));
        int capWash = Math.max(1000, (int) v(Q_WASH_CAP));

        TextFitSC.draw(g, font, "Отсеки насоса (открыто " + unlocked + "/4) и бак воды промывки",
                x + 16, y + 42, 250, ACCENT_CYAN);

        int startX = 22;
        int stepX = 50;
        int tankY = 74;

        for (int i = 0; i < 4; i++) {
            int tx = startX + i * stepX;
            boolean locked = i >= unlocked;
            FluidStack fs = menu.fluidAt(i).copy();
            TextFitSC.drawCentered(g, font, "Насос " + (i + 1), x + tx + 15, y + 60, 44, locked ? TEXT_DIM : ACCENT_CYAN);
            GuiTankGaugeSC.draw(g, x + tx, y + tankY, fs, capPump, null, locked);
            TextFitSC.drawCentered(g, font, locked ? "Закрыт" : (formatCompact(fs.getAmount()) + " mB"),
                    x + tx + 15, y + tankY + 76, 46, locked ? TEXT_DIM : TEXT_MAIN);
            if (!locked) {
                addBtn(tx + 2, tankY + 90, 28, 15, BTN_Q_CLEAR_PUMP, i, "Слив",
                        "Слить отсек насоса " + (i + 1), false, !fs.isEmpty(), false);
            }
            if (GuiBigSC.isOver(tx, tankY, GuiTankGaugeSC.WIDTH, GuiTankGaugeSC.HEIGHT, rx, ry)) {
                setHover(locked
                        ? "Отсек насоса " + (i + 1) + ": закрыт на тире " + menu.getBaseTier().name()
                        : "Насос " + (i + 1) + ": " + fluidDisplayName(fs) + " (" + fs.getAmount() + " / " + capPump + " mB)");
            }
        }

        int wx = startX + 4 * stepX;
        FluidStack wash = menu.fluidAt(4).copy();
        TextFitSC.drawCentered(g, font, "Промывка", x + wx + 15, y + 60, 48, 0xFF66B8FF);
        GuiTankGaugeSC.draw(g, x + wx, y + tankY, wash, capWash, Fluids.WATER, false);
        TextFitSC.drawCentered(g, font, formatCompact(wash.getAmount()) + " mB",
                x + wx + 15, y + tankY + 76, 46, TEXT_MAIN);
        addBtn(wx + 2, tankY + 90, 28, 15, BTN_Q_CLEAR_WASH, 0, "Слив",
                "Слить бак воды промывки", false, !wash.isEmpty(), false);
        if (GuiBigSC.isOver(wx, tankY, GuiTankGaugeSC.WIDTH, GuiTankGaugeSC.HEIGHT, rx, ry)) {
            setHover("Вода промывки: " + wash.getAmount() + " / " + capWash + " mB");
        }

        g.fill(x + 16, y + 196, x + 268, y + 244, LCD_BORDER);
        g.fill(x + 17, y + 197, x + 267, y + 243, LCD_BG);
        TextFitSC.draw(g, font, "Ёмкость каждого отсека насоса: " + formatEu(capPump) + " mB",
                x + 24, y + 206, 240, TEXT_MAIN);
        TextFitSC.draw(g, font, "Ёмкость бака промывки: " + formatEu(capWash) + " mB",
                x + 24, y + 224, 240, TEXT_DIM);
    }

    private void drawLcdRow(GuiGraphics g, int x, int y, int w, int h, String label, String val, int valCol) {
        g.fill(x, y, x + w, y + h, LCD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, LCD_BG);
        int ty = y + Math.max(2, (h - font.lineHeight) / 2);
        int lw = Math.min(w / 2, font.width(label) + 3);
        TextFitSC.draw(g, font, label, x + 4, ty, lw, TEXT_DIM);
        int vw = Math.max(12, w - lw - 8);
        String fit = font.plainSubstrByWidth(val, vw);
        g.drawString(font, fit, x + w - 4 - font.width(fit), ty, valCol, false);
    }

    private void drawHorizontalFluidBar(GuiGraphics g, int x, int y, int w, int h,
                                        FluidStack fs, int cap, String label, int barCol, boolean locked) {
        g.fill(x, y, x + w, y + h, locked ? 0xFF23303B : LCD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, locked ? 0xFF0C141B : PANEL_DARK);
        if (!locked && !fs.isEmpty() && cap > 0) {
            float frac = (float) Math.clamp((double) fs.getAmount() / cap, 0.0, 1.0);
            int fillW = Math.round((w - 2) * frac);
            if (fillW > 0) {
                g.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, (barCol & 0x00FFFFFF) | 0x88000000);
                g.fill(x + 1, y + 1, x + 1 + fillW, y + 2, barCol);
            }
        }
        TextFitSC.drawCentered(g, font, label, x + w / 2, y + Math.max(2, (h - font.lineHeight) / 2),
                w - 8, locked ? TEXT_DIM : TEXT_MAIN);
    }

    private void drawLockedPocket(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF1D2832);
        g.fill(x, y, x + 16, y + 16, 0xFF0C141C);
        g.fill(x + 6, y + 4, x + 10, y + 5, TEXT_DIM);
        g.fill(x + 5, y + 5, x + 6, y + 8, TEXT_DIM);
        g.fill(x + 10, y + 5, x + 11, y + 8, TEXT_DIM);
        g.fill(x + 4, y + 8, x + 12, y + 13, 0xFF475866);
        g.fill(x + 7, y + 9, x + 9, y + 11, PANEL_DARK);
    }

    private void drawButtons(GuiGraphics g, int x, int y, int rx, int ry) {
        for (Btn b : buttons) {
            boolean hot = b.hit(rx, ry);
            int sx = x + b.x;
            int sy = y + b.y;
            if (b.riveted) {
                int border = !b.enabled ? 0xFF28333D
                        : hot ? 0xFF7B9AB0
                        : b.active ? (exo() ? 0xFF7B5EA3 : 0xFF4F8296)
                        : 0xFF4B5D6C;
                int top = !b.enabled ? 0xFF1A2229
                        : hot ? 0xFF2E4252
                        : b.active ? (exo() ? 0xFF322247 : 0xFF1E3E4E)
                        : 0xFF2B3742;
                int bot = !b.enabled ? 0xFF12181E
                        : b.active ? (exo() ? 0xFF1E132E : 0xFF122632)
                        : 0xFF1B242C;
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fillGradient(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, top, bot);
                g.fill(sx + 2, sy + 2, sx + 3, sy + 3, border);
                g.fill(sx + b.w - 3, sy + 2, sx + b.w - 2, sy + 3, border);
            } else {
                // Soft low-glare flat button with calm status dot (no harsh neon outline)
                int border = !b.enabled ? 0xFF27323C
                        : hot ? 0xFF6B8A9E
                        : b.active ? (exo() ? 0xFF6F5396 : 0xFF427A8A)
                        : BTN_BORDER;
                int bg = !b.enabled ? 0xFF101820
                        : hot ? BTN_HOVER_BG
                        : b.active ? (exo() ? BTN_ACTIVE_EXO_BG : BTN_ACTIVE_BG)
                        : BTN_BG;
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, bg);
                if (b.w >= 46 && b.enabled) {
                    int dot = b.active ? SOFT_GREEN : 0xFF465A69;
                    g.fill(sx + 4, sy + b.h / 2 - 2, sx + 7, sy + b.h / 2 + 1, dot);
                }
            }
            int tc = !b.enabled ? TEXT_DIM : hot ? 0xFFF2F8FC : b.active ? TEXT_MAIN : 0xFFC2D4E0;
            int padLeft = (!b.riveted && b.w >= 46 && b.enabled) ? 6 : 0;
            TextFitSC.drawCentered(g, font, b.label, sx + padLeft + (b.w - padLeft) / 2,
                    sy + Math.max(2, (b.h - font.lineHeight) / 2), b.w - padLeft - 4, tc);
            if (hot) setHover(b.tip);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (menu.showsInventoryOnTab(menu.getActiveTab())) {
            g.drawString(font, playerInventoryTitle, SCMenuLayout.Q_INV_X, SCMenuLayout.Q_INV_Y - 10, 0xFF24313B, false);
        }
    }

    @Override protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderScaled(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (hoverLines != null && !hoverLines.isEmpty() && hoveredSlot == null) {
            g.renderComponentTooltip(font, hoverLines, mouseX, mouseY);
        }
    }

    @Override protected boolean onScaledMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (exo() && menu.getActiveTab() == TAB_MAP_LENS && lensMaxScroll > 0) {
            double rx = mouseX - leftPos;
            double ry = mouseY - topPos;
            if (GuiBigSC.isOver(LIST_X - 4, LIST_Y - 4, LIST_W + SB_W + 10, SB_H + 8, rx, ry)) {
                int step = scrollY > 0 ? -1 : 1;
                lensScroll = Math.clamp(lensScroll + step, 0, lensMaxScroll);
                return true;
            }
        }
        return super.onScaledMouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override protected boolean onScaledMouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingScroll && button == 0 && lensMaxScroll > 0) {
            updateScrollFromY(mouseY - topPos);
            return true;
        }
        return super.onScaledMouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override protected boolean onScaledMouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) draggingScroll = false;
        return super.onScaledMouseReleased(mouseX, mouseY, button);
    }

    private void updateScrollFromY(double localY) {
        int thumbH = Math.max(16, SB_H * LIST_VISIBLE / Math.max(1, lensTotalRows));
        int range = Math.max(1, SB_H - thumbH);
        double rel = localY - LIST_Y - thumbH * 0.5;
        lensScroll = Math.clamp((int) Math.round(rel * lensMaxScroll / range), 0, lensMaxScroll);
    }

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;
        int shiftX = powerShiftX();

        if (button == 0) {
            // Scrollbar click on Exo Lenses tab
            if (exo() && menu.getActiveTab() == TAB_MAP_LENS && lensMaxScroll > 0
                    && GuiBigSC.isOver(SB_X - 2, LIST_Y - 1, SB_W + 4, SB_H + 2, rx, ry)) {
                draggingScroll = true;
                updateScrollFromY(ry);
                return true;
            }

            // Right column power / redstone
            if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                send(SCMenuLayout.BTN_REDSTONE, (redstone() + 1) % 3);
                return true;
            }
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos + shiftX, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }

            // Tab clicks
            String[] names = exo() ? EXO_TABS : QUARRY_TABS;
            int count = names.length;
            if (ry >= SCMenuLayout.Q_TAB_Y && ry < SCMenuLayout.Q_TAB_Y + SCMenuLayout.Q_TAB_H
                    && rx >= SCMenuLayout.Q_SCREEN_X && rx < SCMenuLayout.Q_SCREEN_X + SCMenuLayout.Q_SCREEN_W) {
                int idx = (int) ((rx - SCMenuLayout.Q_SCREEN_X) * count / SCMenuLayout.Q_SCREEN_W);
                selectTab(Math.clamp(idx, 0, count - 1));
                return true;
            }
        }

        // Ghost filter slots on TAB_OUTPUT
        if (menu.getActiveTab() == TAB_OUTPUT && (button == 0 || button == 1)) {
            for (int i = 0; i < 9; i++) {
                int gx = GHOST_X + i * 18;
                int gy = GHOST_Y;
                if (GuiBigSC.isOver(gx, gy, 16, 16, rx, ry)) {
                    if (button == 1) {
                        SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                                EXTRA_CLEAR_GHOST, i, "", ItemStack.EMPTY);
                    } else {
                        ItemStack carried = menu.getCarried();
                        SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                                carried.isEmpty() ? EXTRA_CLEAR_GHOST : EXTRA_SET_GHOST,
                                i, "", carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
                    }
                    return true;
                }
            }
        }

        // Action buttons
        if (button == 0) {
            for (Btn b : buttons) {
                if (b.hit(rx, ry)) {
                    if (!b.enabled) return true;
                    if (b.id == -100) {
                        accessOverlay = !accessOverlay;
                    } else if (b.id == -101) {
                        trustPage = Math.max(0, trustPage + b.arg);
                    } else if (b.id == -102) {
                        submitTrusted();
                    } else if (b.id == -105) {
                        funcPage = Math.max(0, funcPage + b.arg);
                    } else if (b.id == -108) {
                        lensMode = 1 - lensMode;
                        lensScroll = 0;
                    } else if (b.id <= -200) {
                        int idx = -200 - b.id;
                        List<String> trusted = parseTrusted();
                        if (idx >= 0 && idx < trusted.size()) {
                            SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                                    EXTRA_DEL_TRUST, 0, trusted.get(idx), ItemStack.EMPTY);
                        }
                    } else {
                        send(b.id, b.arg);
                    }
                    return true;
                }
            }
        }

        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (trustInput != null && trustInput.isVisible() && trustInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) {
                submitTrusted();
                return true;
            }
            if (keyCode == 256) {
                trustInput.setFocused(false);
                return true;
            }
            return trustInput.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void submitTrusted() {
        if (trustInput == null) return;
        String name = trustInput.getValue().trim();
        if (!name.isEmpty()) {
            SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                    EXTRA_ADD_TRUST, 0, name, ItemStack.EMPTY);
            trustInput.setValue("");
        }
    }

    private boolean isInstalled(QuarryModuleKind k) {
        return (v(Q_INSTALLED_MASK) & (1L << k.ordinal())) != 0L;
    }

    private boolean isDisabled(QuarryModuleKind k) {
        return (v(Q_DISABLED_MASK) & (1L << k.ordinal())) != 0L;
    }

    private List<QuarryModuleKind> applicableModules() {
        List<QuarryModuleKind> out = new ArrayList<>();
        for (QuarryModuleKind k : QuarryModuleKind.values()) {
            if (k.allowedIn(exo(), menu.getBaseTier())) {
                out.add(k);
            }
        }
        return out;
    }

    private String parseOwner() {
        for (String s : menu.syncedStrings()) {
            if (s.startsWith("o:")) return s.substring(2);
        }
        return "";
    }

    private List<String> parseTrusted() {
        List<String> out = new ArrayList<>();
        for (String s : menu.syncedStrings()) {
            if (s.startsWith("t:")) out.add(s.substring(2));
        }
        return out;
    }

    private Map<ResourceLocation, Integer> parseHauledMap() {
        Map<ResourceLocation, Integer> out = new LinkedHashMap<>();
        for (String s : menu.syncedStrings()) {
            if (!s.startsWith("h:")) continue;
            int eq = s.indexOf('=');
            if (eq <= 2) continue;
            ResourceLocation id = ResourceLocation.tryParse(s.substring(2, eq));
            if (id == null) continue;
            try {
                int cnt = Integer.parseInt(s.substring(eq + 1));
                if (cnt > 0) out.put(id, cnt);
            } catch (NumberFormatException ignored) {}
        }
        return out;
    }

    private static String moduleRussianName(QuarryModuleKind k) {
        return switch (k) {
            case SPEED -> "Скорость";
            case FORTUNE -> "Удача";
            case SILK -> "Шёлк. касание";
            case CRUSH -> "Дробление";
            case WASH -> "Промывка";
            case PUMP -> "Насос";
            case MAGNET -> "Магнит";
            case RADIUS -> "Радиус";
            case SILENT -> "Тишина";
            case AUTOSTOP -> "Автостоп";
            case TRASH -> "Утилизация";
            case CENTRIFUGE -> "Центрифуга";
            case VEIN -> "Жила руд";
            case DOUBLE -> "Двойной бур";
            case FLUID_GUARD -> "Барьер жидк.";
            case GENTLE -> "Щадящий";
            case REPAIR -> "Авторемонт";
            case ECONOMY -> "Экономия";
            case RESONATOR -> "Резонатор";
            case STABILIZER -> "Стабилизатор";
            case DEEP_SCAN -> "Глубокий скан";
            case TANK -> "Бак +32к";
            case FLUID_VEIN -> "Озеро жидк.";
            case CHUNK_LOADER -> "Прогрузка чанков";
            case PICK -> "Кирка";
        };
    }

    private static String fluidDisplayName(FluidStack fs) {
        if (fs.isEmpty()) return "Пусто";
        return fs.getHoverName().getString();
    }

    private static int fluidBarColor(FluidStack fs, int fallback) {
        if (fs.isEmpty()) return fallback;
        if (fs.getFluid() == Fluids.LAVA) return 0xFFD96428;
        if (fs.getFluid() == Fluids.WATER) return 0xFF4295D6;
        return fallback;
    }

    private static String formatEu(long n) {
        return String.format(Locale.ROOT, "%,d", n).replace(',', ' ');
    }

    private static String formatCompact(long n) {
        if (n >= 1_000_000_000L) return String.format(Locale.ROOT, "%.1fG", n / 1e9);
        if (n >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", n / 1e6);
        if (n >= 10_000L) return String.format(Locale.ROOT, "%.1fk", n / 1e3);
        return Long.toString(n);
    }
}
