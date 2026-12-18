package com.sc.client.gui;

import com.sc.SiliconAgeMod;
import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.machine.QuarryModuleKind;
import com.sc.menu.Phase5MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static com.sc.menu.Phase5MenusSC.*;
import static com.sc.menu.Phase5MenusSC.QuarryMenu.*;

/**
 * Multi-tab industrial console for Silicon Quarry (LV-EV, Variant G) and
 * Exo Drilling Rig (XV, Variant B) following standart-silicon-age-neoforge.
 */
public class QuarryViewSC extends AbstractContainerScreen<Phase5MenusSC.QuarryMenu> {

    private static final ResourceLocation TEX_QUARRY_ON =
            SiliconAgeMod.id("textures/gui/scenes/quarry_pit_on.png");
    private static final ResourceLocation TEX_QUARRY_OFF =
            SiliconAgeMod.id("textures/gui/scenes/quarry_pit_off.png");
    private static final ResourceLocation TEX_EXO_ON =
            SiliconAgeMod.id("textures/gui/scenes/exo_drill_on.png");
    private static final ResourceLocation TEX_EXO_OFF =
            SiliconAgeMod.id("textures/gui/scenes/exo_drill_off.png");

    private static final int SLOT_BATTERY = 56;
    private static final int GHOST_X = 27;
    private static final int GHOST_Y = 56;

    private static final int CYAN = 0xFF66EEFF;
    private static final int VIOLET = 0xFFCE8CFF;
    private static final int AMBER = 0xFFFFC95C;
    private static final int GREEN = 0xFF6BFF95;
    private static final int RED = 0xFFFF6672;
    private static final int DIM = 0xFF6E8696;
    private static final int WHITE = 0xFFEAF6FF;
    private static final int DARK = 0xFF071119;
    private static final int LCD_BG = 0xFF091722;
    private static final int LCD_BORDER = 0xFF28485C;

    private static final String[] QUARRY_TABS = {
            "Карьер", "Зона", "Карта", "Выход", "Функц.", "Модули", "Баки"
    };
    private static final String[] EXO_TABS = {
            "Буровая", "Луч", "Линзы", "Выход", "Функц.", "Модули"
    };
    private static final String[] POWER_MODES = {"Эконом", "Стандарт", "Турбо"};
    private static final String[] FILTER_MODES = {"Выкл", "Белый", "Чёрный"};
    private static final String[] OUT_SIDES = {"Авто", "Низ", "Верх", "Север", "Юг", "Запад", "Восток"};
    private static final String[] REPLACE_MODES = {"Воздух", "Булыж.", "Земля", "Стекло"};
    private static final String[] SHOW_MODES = {"Всегда", "Ключ", "В меню", "Скрыт"};

    public static net.minecraft.core.BlockPos openPos;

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
    private String hoverTip;

    public QuarryViewSC(Phase5MenusSC.QuarryMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H_TALL;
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
        trustInput = new EditBox(font, leftPos + 14, topPos + 118, 128, 12, Component.literal("Ник"));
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
    private int accent() { return exo() ? VIOLET : CYAN; }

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
        menu.setActiveTab(tab);
        send(BTN_Q_TAB, tab);
    }

    private void addBtn(int x, int y, int w, int h, int id, int arg,
                        String label, String tip, boolean active, boolean enabled, boolean riveted) {
        buttons.add(new Btn(x, y, w, h, id, arg, label, tip, active, enabled, riveted));
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        buttons.clear();
        hoverTip = null;

        GuiBigSC.windowTall(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, menu.getBaseTier());

        drawTabStrip(g, x, y, rx, ry);

        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.TALL_SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.TALL_SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.TALL_SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.TALL_SCREEN_H - 4);

        drawRightColumn(g, x, y, mouseX, mouseY, rx, ry);

        int tab = menu.getActiveTab();
        if (tab == TAB_MAIN && accessOverlay) {
            drawAccessOverlay(g, x, y, rx, ry);
        } else {
            switch (tab) {
                case TAB_MAIN -> drawMainTab(g, x, y, anim, rx, ry);
                case TAB_ZONE -> drawZoneTab(g, x, y, rx, ry);
                case TAB_MAP_LENS -> drawMapOrLensTab(g, x, y, anim, rx, ry);
                case TAB_OUTPUT -> drawOutputTab(g, x, y, rx, ry);
                case TAB_FUNCS -> drawFuncsTab(g, x, y, rx, ry);
                case TAB_MODULES -> drawModulesTab(g, x, y, rx, ry);
                case TAB_TANKS -> drawTanksTab(g, x, y, rx, ry);
                default -> drawMainTab(g, x, y, anim, rx, ry);
            }
        }

        drawButtons(g, x, y, rx, ry);

        // Overvoltage plaque on top of screen content when switched off next to stronger line
        if (!powered() && isLineTooStrong()) {
            powerWidget.drawOvervoltageWarning(
                    g, font,
                    x + SCMenuLayout.SCREEN_X + 3,
                    y + SCMenuLayout.TALL_SCREEN_Y + 36,
                    SCMenuLayout.SCREEN_W - 6
            );
        }
    }

    private void drawRightColumn(GuiGraphics g, int x, int y, int mouseX, int mouseY, int rx, int ry) {
        int gx = x + SCMenuLayout.GAUGE_X;
        int gy = y + SCMenuLayout.TALL_SCREEN_Y;
        int gw = SCMenuLayout.GAUGE_W;
        int gh = SCMenuLayout.TALL_POWER_GAUGE_H;

        float frac = LVMachineViewHelperSC.fraction(v(Q_ENERGY), v(Q_MAX_ENERGY));
        GuiEnergyGaugeSC.draw(g, gx, gy, gw, gh, frac);
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);

        if (!powered()) {
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, 0x990B121A);
            String off = "OFF";
            int tw = font.width(off);
            g.drawString(font, off, gx + (gw - tw) / 2, gy + (gh - font.lineHeight) / 2,
                    isLineTooStrong() ? RED : 0xFFB0BDC7, false);
        }

        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.TALL_SCREEN_Y, gw, gh, rx, ry)) {
            hoverTip = formatEu(v(Q_ENERGY)) + " / " + formatEu(v(Q_MAX_ENERGY)) + " EU";
        } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.GAUGE_Y,
                SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            hoverTip = powered() ? "Отключить питание" : "Включить питание";
        } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            hoverTip = "Красный камень: " + switch (redstone()) {
                case 1 -> "Есть сигнал";
                case 2 -> "Нет сигнала";
                default -> "Игнорировать";
            };
        }

        // Battery pocket aligned to TALL_BATTERY_Y (146)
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
        GuiBatterySlotSC.draw(g, x, y + (SCMenuLayout.TALL_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, charge, cap, false, moving);
    }

    private void drawTabStrip(GuiGraphics g, int x, int y, int rx, int ry) {
        String[] names = exo() ? EXO_TABS : QUARRY_TABS;
        int count = names.length;
        int startX = SCMenuLayout.SCREEN_X;
        int totalW = SCMenuLayout.SCREEN_W;
        int tabY = SCMenuLayout.TAB_Y;
        int tabH = SCMenuLayout.TAB_H;
        int cur = menu.getActiveTab();

        for (int i = 0; i < count; i++) {
            int tx0 = startX + (i * totalW) / count;
            int tx1 = startX + ((i + 1) * totalW) / count - (i < count - 1 ? 1 : 0);
            int tw = tx1 - tx0;
            boolean active = i == cur;
            boolean hot = GuiBigSC.isOver(tx0, tabY, tw, tabH, rx, ry);

            int sx = x + tx0;
            int sy = y + tabY;
            int border = active ? accent() : (hot ? 0xFF708394 : 0xFF28343E);
            int topFill = active ? (exo() ? 0xFF3E2656 : 0xFF2B4657) : (hot ? 0xFF475563 : 0xFF36414C);
            int botFill = active ? (exo() ? 0xFF211330 : 0xFF142733) : 0xFF252E37;

            g.fill(sx, sy, sx + tw, sy + tabH + (active ? 1 : 0), border);
            g.fillGradient(sx + 1, sy + 1, sx + tw - 1, sy + tabH + (active ? 1 : -1), topFill, botFill);
            // Rivets in upper corners
            int rivet = active ? accent() : 0xFF6B7B8A;
            g.fill(sx + 2, sy + 2, sx + 3, sy + 3, rivet);
            g.fill(sx + tw - 3, sy + 2, sx + tw - 2, sy + 3, rivet);
            if (active) {
                g.fill(sx + 1, sy + 1, sx + tw - 1, sy + 2, accent());
            }

            int textCol = active ? (exo() ? 0xFFF3DCFF : AMBER) : (hot ? WHITE : 0xFFC0CFD9);
            TextFitSC.drawCentered(g, font, names[i], sx + tw / 2, sy + 3, tw - 4, textCol);
        }
    }

    private void drawMainTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        boolean mining = isActivelyMining();

        // 1. Dynamic vertical depth ruler (x=10..21, y=36..96)
        int rulerX = x + 10;
        int rulerY = y + 36;
        int rulerH = 60;
        g.fill(rulerX, rulerY, rulerX + 11, rulerY + rulerH, 0xFF061018);
        g.fill(rulerX + 10, rulerY, rulerX + 11, rulerY + rulerH, LCD_BORDER);
        for (int ty = 2; ty < rulerH - 2; ty += 6) {
            int len = (ty % 12 == 2) ? 4 : 2;
            g.fill(rulerX + 10 - len, rulerY + ty, rulerX + 10, rulerY + ty + 1, 0xFF4C6E80);
        }
        long topY = v(Q_BLOCK_Y) - 1;
        long botY = v(Q_BOTTOM_Y);
        long curY = v(Q_LAYER_Y);
        float depthFrac = exo()
                ? (mining ? 0.5F + 0.4F * (float) Math.sin(anim * 0.15F) : 0.9F)
                : (topY > botY ? (float) Math.clamp((double) (topY - curY) / (topY - botY), 0.0, 1.0) : 0.0F);
        int markerY = rulerY + 2 + Math.round(depthFrac * (rulerH - 6));
        g.fill(rulerX + 1, markerY, rulerX + 10, markerY + 2, mining ? accent() : AMBER);
        if (GuiBigSC.isOver(10, 36, 11, 60, rx, ry)) {
            hoverTip = exo() ? "Глубина луча: слой Бедрока"
                    : "Слой Y: " + curY + " (дно Y: " + botY + ")";
        }

        // 2. 2.5D scene viewport (x=22..111, y=36..96 -> 89x60)
        int vx = x + 22;
        int vy = y + 36;
        int vw = 89;
        int vh = 60;
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, LCD_BORDER);
        ResourceLocation tex = exo()
                ? (mining ? TEX_EXO_ON : TEX_EXO_OFF)
                : (mining ? TEX_QUARRY_ON : TEX_QUARRY_OFF);
        g.blit(tex, vx, vy, vw, vh, 0.0F, 0.0F, 160, 108, 160, 108);

        // Procedural live animation overlay when actively mining
        if (mining) {
            int cx = vx + vw / 2;
            float pulse = 0.5F + 0.5F * (float) Math.sin(anim * 0.45F);
            int beamAlpha = (int) (75 + 90 * pulse);
            int beamColor = exo()
                    ? ((beamAlpha << 24) | 0xE678FF)
                    : ((beamAlpha << 24) | 0xFFD25A);
            g.fill(cx - 1, vy + 24, cx + 2, vy + vh - 6, beamColor);

            // Animated spark / plasma ring travel
            int travel = (int) ((anim * 1.8F) % 28);
            if (exo()) {
                int ry1 = vy + 23 + (travel % 22);
                g.fill(cx - 8, ry1, cx + 9, ry1 + 1, 0xAA66F0FF);
                int ry2 = vy + 23 + ((travel + 11) % 22);
                g.fill(cx - 6, ry2, cx + 7, ry2 + 1, 0x99DF80FF);
            } else {
                int sp1 = vy + vh - 8 - (travel % 12);
                int sp2 = vy + vh - 8 - ((travel + 5) % 10);
                g.fill(cx - 4 - (travel % 4), sp1, cx - 3 - (travel % 4), sp1 + 1, 0xFFFFE070);
                g.fill(cx + 3 + ((travel + 2) % 4), sp2, cx + 4 + ((travel + 2) % 4), sp2 + 1, 0xFFFFB030);
            }
        }

        // 3. Right telemetry stack: 4 LCD rows + drill head / stability card (x=114..205, y=36..96)
        int tx = x + 114;
        int tw = 91;
        String statusStr;
        int statusCol;
        if (!powered()) {
            statusStr = "Питание выкл";
            statusCol = RED;
        } else if (done()) {
            statusStr = "Завершено";
            statusCol = AMBER;
        } else if (!running()) {
            statusStr = "Пауза";
            statusCol = AMBER;
        } else if (!exo() && !on(Q_HAS_HEAD)) {
            statusStr = "Нет головки";
            statusCol = RED;
        } else {
            statusStr = exo() ? "Извлечение" : "Бурение";
            statusCol = GREEN;
        }

        drawLcdRow(g, tx, y + 36, tw, "Статус", statusStr, statusCol);
        drawLcdRow(g, tx, y + 48, tw, exo() ? "Слой" : "Слой Y",
                exo() ? "Бедрок" : Long.toString(v(Q_LAYER_Y)), accent());
        drawLcdRow(g, tx, y + 60, tw, "Добыто", formatCompact(v(Q_MINED)), WHITE);
        drawLcdRow(g, tx, y + 72, tw, "Расход", "-" + formatCompact(v(Q_LAST_EU)) + " EU/t",
                mining ? AMBER : DIM);

        // Drill head durability (Quarry) or Plasma stability (Exo)
        int cy = y + 84;
        g.fill(tx, cy, tx + tw, cy + 13, LCD_BORDER);
        g.fill(tx + 1, cy + 1, tx + tw - 1, cy + 12, LCD_BG);
        if (exo()) {
            int pct = powered() ? 100 : 0;
            int barW = Math.round((tw - 4) * (pct / 100.0F));
            g.fill(tx + 2, cy + 9, tx + tw - 2, cy + 11, 0xFF1B1429);
            if (barW > 0) g.fill(tx + 2, cy + 9, tx + 2 + barW, cy + 11, VIOLET);
            TextFitSC.draw(g, font, "Стабильн. " + pct + "%", tx + 3, cy + 1, tw - 6, VIOLET);
        } else {
            long headMax = v(Q_HEAD_MAX);
            long headDmg = v(Q_HEAD_DMG);
            if (!on(Q_HAS_HEAD)) {
                TextFitSC.draw(g, font, "Головка: нет", tx + 3, cy + 2, tw - 6, RED);
            } else if (headMax < 0) {
                g.fill(tx + 2, cy + 9, tx + tw - 2, cy + 11, CYAN);
                TextFitSC.draw(g, font, "Головка: вечн.", tx + 3, cy + 1, tw - 6, CYAN);
            } else {
                float rem = headMax > 0 ? (float) Math.clamp(1.0 - (double) headDmg / headMax, 0.0, 1.0) : 0.0F;
                int pct = Math.round(rem * 100.0F);
                int barCol = pct > 50 ? GREEN : (pct > 20 ? AMBER : RED);
                g.fill(tx + 2, cy + 9, tx + tw - 2, cy + 11, 0xFF14222D);
                int bw = Math.round((tw - 4) * rem);
                if (bw > 0) g.fill(tx + 2, cy + 9, tx + 2 + bw, cy + 11, barCol);
                TextFitSC.draw(g, font, "Головка: " + pct + "%", tx + 3, cy + 1, tw - 6, barCol);
            }
        }

        // 4. Riveted action button row (y=100..113)
        int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
        String runLabel = done() ? "Готово" : (running() ? "Пауза" : "Старт");
        addBtn(10, 100, 38, 13, BTN_RUN, 0, runLabel,
                running() ? "Приостановить работу" : "Запустить работу", running() && !done(), !done(), true);
        addBtn(50, 100, 34, 13, BTN_Q_RESET, 0, "Сброс",
                "Сбросить прогресс бурения к верхнему слою", false, true, true);
        int xp = (int) v(Q_STORED_XP);
        addBtn(86, 100, 44, 13, BTN_Q_TAKE_XP, 0, "XP:" + xp,
                "Забрать накопленный опыт (" + xp + " XP)", xp > 0, xp > 0, true);
        addBtn(132, 100, 38, 13, BTN_Q_POWER_MODE, 0, POWER_MODES[pm],
                "Режим мощности: " + POWER_MODES[pm], pm == 2, true, true);
        addBtn(172, 100, 33, 13, -100, 0, "Доступ",
                "Управление списком доверенных игроков", accessOverlay, true, true);

        // 5. Bottom fluid strip (y=116..138)
        int capPump = Math.max(1000, (int) v(Q_PUMP_CAP));
        int capWash = Math.max(1000, (int) v(Q_WASH_CAP));
        if (exo()) {
            FluidStack wash = menu.fluidAt(4).copy();
            drawHorizontalFluidBar(g, x + 10, y + 118, 152, 17, wash, capWash, "Вода промывки", 0xFF3DA6FF, false);
            if (GuiBigSC.isOver(10, 118, 152, 17, rx, ry)) {
                hoverTip = "Вода промывки: " + wash.getAmount() + " / " + capWash + " mB";
            }
            addBtn(165, 118, 40, 17, BTN_Q_CLEAR_WASH, 0, "Слив",
                    "Слить воду из бака промывки", false, !wash.isEmpty(), true);
        } else {
            int unlocked = (int) v(Q_UNLOCKED_TANKS);
            for (int i = 0; i < 4; i++) {
                int bx = 10 + (i % 2) * 68;
                int by = 116 + (i / 2) * 11;
                FluidStack fs = menu.fluidAt(i).copy();
                boolean locked = i >= unlocked;
                int col = fluidBarColor(fs, 0xFF4CD3FF);
                drawHorizontalFluidBar(g, x + bx, y + by, 66, 10, fs, capPump,
                        locked ? ("Бак " + (i + 1) + " [X]") : ("Н" + (i + 1)), col, locked);
                if (GuiBigSC.isOver(bx, by, 66, 10, rx, ry)) {
                    hoverTip = locked
                            ? "Отсек насоса " + (i + 1) + ": закрыт на текущем тире"
                            : "Насос " + (i + 1) + ": " + fluidDisplayName(fs) + " (" + fs.getAmount() + "/" + capPump + " mB)";
                }
            }
            FluidStack wash = menu.fluidAt(4).copy();
            drawHorizontalFluidBar(g, x + 146, y + 116, 59, 21, wash, capWash, "Вода", 0xFF3DA6FF, false);
            if (GuiBigSC.isOver(146, 116, 59, 21, rx, ry)) {
                hoverTip = "Вода промывки: " + wash.getAmount() + " / " + capWash + " mB";
            }
        }
    }

    private void drawAccessOverlay(GuiGraphics g, int x, int y, int rx, int ry) {
        g.fill(x + 10, y + 36, x + 205, y + 138, 0xFF0A1620);
        GuiBigSC.frame(g, x + 10, y + 36, 195, 102);
        String owner = parseOwner();
        TextFitSC.draw(g, font, "Доступ · Владелец: " + (owner.isEmpty() ? "-" : owner),
                x + 14, y + 40, 150, accent());
        addBtn(170, 38, 32, 11, -100, 0, "Назад", "Закрыть панель доступа", false, true, true);

        List<String> trusted = parseTrusted();
        int maxPerPage = 4;
        int totalPages = Math.max(1, (trusted.size() + maxPerPage - 1) / maxPerPage);
        trustPage = Math.clamp(trustPage, 0, totalPages - 1);

        if (trusted.isEmpty()) {
            TextFitSC.draw(g, font, "Нет доверенных игроков", x + 16, y + 60, 180, DIM);
        } else {
            int start = trustPage * maxPerPage;
            for (int i = 0; i < maxPerPage && start + i < trusted.size(); i++) {
                String name = trusted.get(start + i);
                int rowY = 53 + i * 14;
                g.fill(x + 14, y + rowY, x + 184, y + rowY + 12, LCD_BG);
                TextFitSC.draw(g, font, name, x + 18, y + rowY + 2, 160, WHITE);
                addBtn(186, rowY, 14, 12, -200 - (start + i), 0, "x",
                        "Удалить " + name, false, true, false);
            }
        }
        if (totalPages > 1) {
            addBtn(14, 108, 16, 9, -101, -1, "<", "Пред. стр.", false, trustPage > 0, false);
            addBtn(32, 108, 16, 9, -101, 1, ">", "След. стр.", false, trustPage < totalPages - 1, false);
        }
        addBtn(146, 118, 56, 12, -102, 0, "Добавить", "Добавить игрока по нику", true, true, true);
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
            TextFitSC.draw(g, font, "Параметры квантового луча XV", x + 12, y + 37, 190, VIOLET);
            int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
            drawLcdRow(g, x + 12, y + 48, 192, "Режим мощности", POWER_MODES[pm], AMBER);
            drawLcdRow(g, x + 12, y + 60, 192, "Активные линзы", v(Q_UNLOCKED_LENSES) + " слотов", VIOLET);
            boolean stab = isInstalled(QuarryModuleKind.STABILIZER) && !isDisabled(QuarryModuleKind.STABILIZER);
            boolean deep = isInstalled(QuarryModuleKind.DEEP_SCAN) && !isDisabled(QuarryModuleKind.DEEP_SCAN);
            drawLcdRow(g, x + 12, y + 72, 192, "Стабилизатор", stab ? "x7 шанс (+50% EU)" : "Нет (x5)", stab ? GREEN : DIM);
            drawLcdRow(g, x + 12, y + 84, 192, "Глубокий скан", deep ? "Руды всех модов" : "Только база", deep ? CYAN : DIM);

            addBtn(12, 99, 62, 12, BTN_Q_POWER_MODE, 0, POWER_MODES[pm],
                    "Режим мощности луча", pm == 2, true, true);
            addBtn(76, 99, 62, 12, BTN_Q_RESET, 0, "Сброс цикла",
                    "Сбросить прогресс цикла", false, true, true);
            addBtn(140, 99, 64, 12, BTN_Q_SHOW_ZONE, 0, "Луч: " + SHOW_MODES[showMode],
                    "Когда показывать луч: " + SHOW_MODES[showMode], showMode != 3, true, true);

            addBtn(12, 114, 42, 12, BTN_Q_VFLAG, 1, "Кольца", "Бегущие кольца по лучу", dashOn, true, false);
            addBtn(56, 114, 40, 12, BTN_Q_VFLAG, 2, "Ореол", "Широкое свечение луча", planeOn, true, false);
            addBtn(98, 114, 42, 12, BTN_Q_BRIGHT, 0, "Ярк " + brightPct + "%",
                    "Яркость луча: " + brightPct + "%", true, true, false);
            addBtn(142, 114, 30, 12, BTN_Q_COLOR_FRAME, 0, "Клц", "Цвет колец луча", false, true, false);
            addBtn(174, 114, 30, 12, BTN_Q_COLOR_PLANE, 0, "Ядр", "Цвет ядра луча", false, true, false);
            g.fill(x + 143, y + 127, x + 171, y + 131, 0xFF000000 | colFrame);
            g.fill(x + 175, y + 127, x + 203, y + 131, 0xFF000000 | colPlane);
            return;
        }

        if (on(Q_HAS_CARD)) {
            TextFitSC.draw(g, font, "Карта зоны (переопределяет размеры)", x + 12, y + 36, 192, AMBER);
        } else {
            TextFitSC.draw(g, font, "Область: " + v(Q_SIZE_X) + "x" + v(Q_SIZE_Z)
                    + " (макс " + v(Q_MAX_SIZE) + ")", x + 12, y + 36, 192, CYAN);
        }

        drawStepperRow(g, x, y, 46, "Ширина X", v(Q_SIZE_X), BTN_Q_SIZE_X, 8, 1);
        drawStepperRow(g, x, y, 59, "Длина Z", v(Q_SIZE_Z), BTN_Q_SIZE_Z, 8, 1);
        drawStepperRow(g, x, y, 72, "Смещ. X", v(Q_OFF_X), BTN_Q_OFF_X, 8, 1);
        drawStepperRow(g, x, y, 85, "Смещ. Z", v(Q_OFF_Z), BTN_Q_OFF_Z, 8, 1);
        drawStepperRow(g, x, y, 98, "Дно Y", v(Q_BOTTOM_Y), BTN_Q_BOTTOM_Y, 16, 1);

        addBtn(12, 112, 36, 12, BTN_Q_RESET_OFF, 0, "Центр", "Сбросить смещение X/Z", false, true, true);
        String shapeLbl = v(Q_SHAPE) == 0 ? "Квадрат" : "Круг";
        addBtn(50, 112, 46, 12, BTN_Q_SHAPE, 0, shapeLbl, "Форма выработки: " + shapeLbl, true, true, true);
        int rep = Math.clamp(v(Q_REPLACE), 0, 3);
        addBtn(98, 112, 48, 12, BTN_Q_REPLACE, 0, REPLACE_MODES[rep],
                "Замена блоков: " + REPLACE_MODES[rep], rep != 0, true, true);
        addBtn(148, 112, 56, 12, BTN_Q_SHOW_ZONE, 0, "3D:" + SHOW_MODES[showMode],
                "Показ зоны 1.7.10: " + SHOW_MODES[showMode], showMode != 3, true, true);

        addBtn(12, 126, 44, 12, BTN_Q_VFLAG, 1, "Пунктир", "Бегущий пунктир по рёбрам", dashOn, true, false);
        addBtn(58, 126, 38, 12, BTN_Q_VFLAG, 2, "Сетка", "Плоскость-сканер на текущем слое", planeOn, true, false);
        addBtn(98, 126, 42, 12, BTN_Q_BRIGHT, 0, "Ярк " + brightPct + "%",
                "Яркость голограммы: " + brightPct + "%", true, true, false);
        addBtn(142, 126, 30, 12, BTN_Q_COLOR_FRAME, 0, "Рам", "Цвет лазерной рамки и ромбов", false, true, false);
        addBtn(174, 126, 30, 12, BTN_Q_COLOR_PLANE, 0, "Слй", "Цвет плоскости-сканера", false, true, false);
        g.fill(x + 143, y + 138, x + 171, y + 140, 0xFF000000 | colFrame);
        g.fill(x + 175, y + 138, x + 203, y + 140, 0xFF000000 | colPlane);
    }

    private void drawStepperRow(GuiGraphics g, int x, int y, int rowY,
                                String label, long val, int btnId, int bigStep, int smallStep) {
        TextFitSC.draw(g, font, label, x + 12, y + rowY + 2, 54, WHITE);
        addBtn(68, rowY, 22, 12, btnId, -bigStep, "-" + bigStep, "Уменьшить на " + bigStep, false, true, false);
        addBtn(92, rowY, 16, 12, btnId, -smallStep, "-" + smallStep, "Уменьшить на " + smallStep, false, true, false);
        g.fill(x + 110, y + rowY, x + 162, y + rowY + 12, LCD_BG);
        TextFitSC.drawCentered(g, font, Long.toString(val), x + 136, y + rowY + 2, 48, accent());
        addBtn(164, rowY, 16, 12, btnId, smallStep, "+" + smallStep, "Увеличить на " + smallStep, false, true, false);
        addBtn(182, rowY, 22, 12, btnId, bigStep, "+" + bigStep, "Увеличить на " + bigStep, false, true, false);
    }

    private void drawMapOrLensTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        if (exo()) {
            int unlocked = (int) v(Q_UNLOCKED_LENSES);
            TextFitSC.draw(g, font, "Фокусирующие линзы руд (" + unlocked + "/8)", x + 14, y + 38, 188, VIOLET);
            for (int i = 0; i < 8; i++) {
                int sx = LENS_X + (i % 4) * 18;
                int sy = LENS_Y + (i / 4) * 18;
                if (i < unlocked) {
                    Slot slot = menu.getSlot(48 + i);
                    GuiHoloSC.slot(g, x + sx, y + sy, slot.hasItem());
                } else {
                    drawLockedPocket(g, x + sx, y + sy);
                    if (GuiBigSC.isOver(sx, sy, 16, 16, rx, ry)) {
                        hoverTip = "Слот закрыт: установите модуль Резонатор";
                    }
                }
            }
            boolean stab = isInstalled(QuarryModuleKind.STABILIZER) && !isDisabled(QuarryModuleKind.STABILIZER);
            int infoX = x + 98;
            drawLcdRow(g, infoX, y + 54, 104, "Усиление", stab ? "x7 (Стаб.)" : "x5 (База)", VIOLET);
            drawLcdRow(g, infoX, y + 68, 104, "Слотов", unlocked + " из 8", WHITE);
            drawLcdRow(g, infoX, y + 82, 104, "Добыто", formatCompact(v(Q_MINED)), GREEN);
            TextFitSC.draw(g, font, "Вставьте линзы руд для", infoX, y + 100, 104, DIM);
            TextFitSC.draw(g, font, "приоритетного извлечения.", infoX, y + 110, 104, DIM);
            return;
        }

        // LV-EV: 8x8 layer scan map
        int mx = x + 14;
        int my = y + 40;
        int cell = 11;
        int mapSize = cell * 8;
        g.fill(mx - 1, my - 1, mx + mapSize + 1, my + mapSize + 1, LCD_BORDER);
        g.fill(mx, my, mx + mapSize, my + mapSize, 0xFF040B11);

        long lo = v(Q_MAP_LO);
        long hi = v(Q_MAP_HI);
        for (int idx = 0; idx < 64; idx++) {
            int code = (int) (idx < 32 ? ((lo >>> (idx * 2)) & 3L) : ((hi >>> ((idx - 32) * 2)) & 3L));
            int cx = mx + (idx % 8) * cell;
            int cy = my + (idx / 8) * cell;
            int col = switch (code) {
                case 1 -> 0xFF283A47; // stone
                case 2 -> 0xFFFFC94D; // ore
                case 3 -> 0xFF2D8CEB; // fluid
                default -> 0xFF08141E; // air
            };
            g.fill(cx + 1, cy + 1, cx + cell, cy + cell, col);
        }

        // Animated radar scan line across map
        if (isActivelyMining()) {
            int scanY = my + (int) ((anim * 1.4F) % mapSize);
            g.fill(mx, scanY, mx + mapSize, scanY + 1, 0x6666EEFF);
        }

        int rx0 = x + 108;
        drawLcdRow(g, rx0, y + 40, 96, "Слой Y", Long.toString(v(Q_LAYER_Y)), CYAN);
        drawLcdRow(g, rx0, y + 53, 96, "Руд", Long.toString(v(Q_SCAN_ORES)), AMBER);
        drawLcdRow(g, rx0, y + 66, 96, "Зона", v(Q_SIZE_X) + "x" + v(Q_SIZE_Z), WHITE);
        drawLcdRow(g, rx0, y + 79, 96, "Сканер", on(Q_HAS_SCANNER) ? "Авто" : "Ручной",
                on(Q_HAS_SCANNER) ? GREEN : DIM);

        // Legend
        g.fill(rx0 + 2, y + 96, rx0 + 7, y + 101, 0xFFFFC94D);
        TextFitSC.draw(g, font, "Руда", rx0 + 10, y + 95, 36, AMBER);
        g.fill(rx0 + 50, y + 96, rx0 + 55, y + 101, 0xFF2D8CEB);
        TextFitSC.draw(g, font, "Жидк.", rx0 + 58, y + 95, 38, CYAN);

        addBtn(108, 114, 96, 15, BTN_Q_SCAN, 0, "Сканировать слой",
                "Просканировать текущий слой Y", true, true, true);
    }

    private void drawOutputTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int fm = Math.clamp(v(Q_FILTER_MODE), 0, 2);
        int os = Math.clamp(v(Q_OUT_SIDE), 0, 6);
        addBtn(12, 36, 94, 13, BTN_Q_FILTER_MODE, 0, "Фильтр: " + FILTER_MODES[fm],
                "Режим фильтра предметов (Выкл/Белый/Чёрный)", fm != 0, true, true);
        addBtn(110, 36, 94, 13, BTN_Q_OUT_SIDE, 0, "Выход: " + OUT_SIDES[os],
                "Сторона автовыгрузки предметов", os != 0, true, true);

        TextFitSC.draw(g, font, "Фильтр (ЛКМ задать / ПКМ очистить):", x + 12, y + 50, 192, DIM);
        for (int i = 0; i < 9; i++) {
            int gx = GHOST_X + i * 18;
            int gy = GHOST_Y;
            ItemStack ghost = menu.syncedGhostAt(i);
            GuiHoloSC.slot(g, x + gx, y + gy, !ghost.isEmpty());
            if (!ghost.isEmpty()) {
                g.renderItem(ghost, x + gx, y + gy);
            }
            if (GuiBigSC.isOver(gx, gy, 16, 16, rx, ry)) {
                hoverTip = ghost.isEmpty()
                        ? "Слот фильтра " + (i + 1) + ": ЛКМ предметом"
                        : ghost.getHoverName().getString() + " (ПКМ очистить)";
            }
        }

        // 27 output slots (9x3 at OUT_X=27, OUT_Y=82)
        for (int i = 0; i < 27; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }
    }

    private void drawFuncsTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int pm = Math.clamp(v(Q_POWER_MODE), 0, 2);
        addBtn(10, 36, 62, 12, BTN_Q_POWER_MODE, 0, POWER_MODES[pm],
                "Режим мощности", pm == 2, true, true);

        long fMods = v(Q_FORTUNE_MODS);
        long fCap = Math.min(v(Q_FORTUNE_CAP), Math.max(fMods, 0));
        addBtn(76, 36, 13, 12, BTN_Q_FORTUNE, -1, "-", "Уменьшить предел удачи", false, fMods > 0, false);
        g.fill(x + 90, y + 36, x + 142, y + 48, LCD_BG);
        TextFitSC.drawCentered(g, font, "Удача " + fCap + "/" + fMods, x + 116, y + 38, 50, AMBER);
        addBtn(143, 36, 13, 12, BTN_Q_FORTUNE, 1, "+", "Увеличить предел удачи", false, fMods > 0, false);

        List<QuarryModuleKind> list = applicableModules();
        int perPage = 10;
        int pages = Math.max(1, (list.size() + perPage - 1) / perPage);
        funcPage = Math.clamp(funcPage, 0, pages - 1);

        addBtn(160, 36, 14, 12, -105, -1, "<", "Предыдущая страница", false, funcPage > 0, false);
        TextFitSC.drawCentered(g, font, (funcPage + 1) + "/" + pages, x + 183, y + 38, 16, WHITE);
        addBtn(192, 36, 14, 12, -105, 1, ">", "Следующая страница", false, funcPage < pages - 1, false);

        int start = funcPage * perPage;
        for (int i = 0; i < perPage && start + i < list.size(); i++) {
            QuarryModuleKind k = list.get(start + i);
            int col = i % 2;
            int row = i / 2;
            int bx = 10 + col * 99;
            int by = 52 + row * 17;
            boolean inst = isInstalled(k);
            boolean enabled = inst && !isDisabled(k);
            String name = moduleRussianName(k);
            addBtn(bx, by, 96, 14, BTN_Q_TOGGLE_MOD, k.ordinal(),
                    (enabled ? "+ " : (inst ? "- " : "")) + name,
                    inst ? (enabled ? name + ": включён (клик выкл)" : name + ": отключён (клик вкл)")
                            : name + ": модуль не установлен",
                    enabled, inst, false);
        }
    }

    private void drawModulesTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int unlocked = (int) v(Q_UNLOCKED_MODS);
        TextFitSC.draw(g, font, "Слоты модулей (" + unlocked + "/18)", x + 14, y + 37, 188, accent());

        for (int i = 0; i < 18; i++) {
            int sx = MOD_X + (i % 9) * 18;
            int sy = MOD_Y + (i / 9) * 18;
            if (i < unlocked) {
                Slot s = menu.getSlot(27 + i);
                GuiHoloSC.slot(g, x + sx, y + sy, s.hasItem());
            } else {
                drawLockedPocket(g, x + sx, y + sy);
                if (GuiBigSC.isOver(sx, sy, 16, 16, rx, ry)) {
                    hoverTip = "Слот откроется на более высоком тире карьера";
                }
            }
        }

        g.fill(x + 14, y + 91, x + 201, y + 92, LCD_BORDER);
        if (!exo()) {
            TextFitSC.drawCentered(g, font, "Головка", x + HEAD_X + 8, y + 96, 48, AMBER);
            GuiHoloSC.slot(g, x + HEAD_X, y + TOOLS_Y, menu.getSlot(45).hasItem());

            TextFitSC.drawCentered(g, font, "Сканер", x + SCANNER_X + 8, y + 96, 48, CYAN);
            GuiHoloSC.slot(g, x + SCANNER_X, y + TOOLS_Y, menu.getSlot(46).hasItem());

            TextFitSC.drawCentered(g, font, "Карта зоны", x + CARD_X + 8, y + 96, 56, GREEN);
            GuiHoloSC.slot(g, x + CARD_X, y + TOOLS_Y, menu.getSlot(47).hasItem());
        } else {
            TextFitSC.drawCentered(g, font, "Сканер руд", x + SCANNER_X + 8, y + 96, 80, VIOLET);
            GuiHoloSC.slot(g, x + SCANNER_X, y + TOOLS_Y, menu.getSlot(46).hasItem());
        }
    }

    private void drawTanksTab(GuiGraphics g, int x, int y, int rx, int ry) {
        int unlocked = (int) v(Q_UNLOCKED_TANKS);
        int capPump = Math.max(1000, (int) v(Q_PUMP_CAP));
        int capWash = Math.max(1000, (int) v(Q_WASH_CAP));

        int startX = 14;
        int stepX = 38;
        int tankY = 48;

        for (int i = 0; i < 4; i++) {
            int tx = startX + i * stepX;
            boolean locked = i >= unlocked;
            FluidStack fs = menu.fluidAt(i).copy();
            TextFitSC.drawCentered(g, font, "Н" + (i + 1), x + tx + 15, y + 37, 32, locked ? DIM : CYAN);
            GuiTankGaugeSC.draw(g, x + tx, y + tankY, fs, capPump, null, locked);
            if (!locked) {
                addBtn(tx + 7, tankY + 73, 17, 11, BTN_Q_CLEAR_PUMP, i, "x",
                        "Слить отсек насоса " + (i + 1), false, !fs.isEmpty(), false);
            }
            if (GuiBigSC.isOver(tx, tankY, GuiTankGaugeSC.WIDTH, GuiTankGaugeSC.HEIGHT, rx, ry)) {
                hoverTip = locked
                        ? "Отсек насоса " + (i + 1) + ": закрыт на тире " + menu.getBaseTier().name()
                        : "Насос " + (i + 1) + ": " + fluidDisplayName(fs) + " (" + fs.getAmount() + " / " + capPump + " mB)";
            }
        }

        int wx = startX + 4 * stepX;
        FluidStack wash = menu.fluidAt(4).copy();
        TextFitSC.drawCentered(g, font, "Вода", x + wx + 15, y + 37, 34, 0xFF66B8FF);
        GuiTankGaugeSC.draw(g, x + wx, y + tankY, wash, capWash, Fluids.WATER, false);
        addBtn(wx + 7, tankY + 73, 17, 11, BTN_Q_CLEAR_WASH, 0, "x",
                "Слить бак воды промывки", false, !wash.isEmpty(), false);
        if (GuiBigSC.isOver(wx, tankY, GuiTankGaugeSC.WIDTH, GuiTankGaugeSC.HEIGHT, rx, ry)) {
            hoverTip = "Вода промывки: " + wash.getAmount() + " / " + capWash + " mB";
        }
    }

    private void drawLcdRow(GuiGraphics g, int x, int y, int w, String label, String val, int valCol) {
        g.fill(x, y, x + w, y + 11, LCD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + 10, LCD_BG);
        int lw = Math.min(w / 2, font.width(label) + 2);
        TextFitSC.draw(g, font, label, x + 3, y + 2, lw, DIM);
        int vw = Math.max(8, w - lw - 6);
        String fit = font.plainSubstrByWidth(val, vw);
        g.drawString(font, fit, x + w - 3 - font.width(fit), y + 2, valCol, false);
    }

    private void drawHorizontalFluidBar(GuiGraphics g, int x, int y, int w, int h,
                                        FluidStack fs, int cap, String label, int barCol, boolean locked) {
        g.fill(x, y, x + w, y + h, locked ? 0xFF23303B : LCD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, locked ? 0xFF0B1218 : DARK);
        if (!locked && !fs.isEmpty() && cap > 0) {
            float frac = (float) Math.clamp((double) fs.getAmount() / cap, 0.0, 1.0);
            int fillW = Math.round((w - 2) * frac);
            if (fillW > 0) {
                g.fill(x + 1, y + 1, x + 1 + fillW, y + h - 1, (barCol & 0x00FFFFFF) | 0xAA000000);
                g.fill(x + 1, y + 1, x + 1 + fillW, y + 2, barCol);
            }
        }
        String text = locked ? label : (fs.isEmpty() ? label + ": 0%"
                : label + " " + Math.round(100.0F * fs.getAmount() / Math.max(1, cap)) + "%");
        TextFitSC.drawCentered(g, font, text, x + w / 2, y + Math.max(1, (h - font.lineHeight) / 2),
                w - 4, locked ? DIM : WHITE);
    }

    private void drawLockedPocket(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF1D2832);
        g.fill(x, y, x + 16, y + 16, 0xFF0C141C);
        // Tiny pixel padlock
        g.fill(x + 6, y + 4, x + 10, y + 5, DIM);
        g.fill(x + 5, y + 5, x + 6, y + 8, DIM);
        g.fill(x + 10, y + 5, x + 11, y + 8, DIM);
        g.fill(x + 4, y + 8, x + 12, y + 13, 0xFF475866);
        g.fill(x + 7, y + 9, x + 9, y + 11, DARK);
    }

    private void drawButtons(GuiGraphics g, int x, int y, int rx, int ry) {
        for (Btn b : buttons) {
            boolean hot = b.hit(rx, ry);
            int sx = x + b.x;
            int sy = y + b.y;
            if (b.riveted) {
                int border = !b.enabled ? 0xFF2B3640 : hot ? AMBER : b.active ? accent() : 0xFF566878;
                int top = !b.enabled ? 0xFF1E262E : hot ? 0xFF3E5263 : b.active ? (exo() ? 0xFF3D2558 : 0xFF1E4A5E) : 0xFF34414D;
                int bot = !b.enabled ? 0xFF141A20 : b.active ? (exo() ? 0xFF211232 : 0xFF102A38) : 0xFF1E2730;
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fillGradient(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, top, bot);
                g.fill(sx + 2, sy + 2, sx + 3, sy + 3, border);
                g.fill(sx + b.w - 3, sy + 2, sx + b.w - 2, sy + 3, border);
            } else {
                int c = !b.enabled ? DIM : hot ? AMBER : b.active ? GREEN : accent();
                g.fill(sx, sy, sx + b.w, sy + b.h, c);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, hot && b.enabled ? 0xFF1C3F52 : DARK);
            }
            int tc = !b.enabled ? DIM : hot ? AMBER : b.active ? (b.riveted ? WHITE : GREEN) : WHITE;
            TextFitSC.drawCentered(g, font, b.label, sx + b.w / 2,
                    sy + Math.max(1, (b.h - font.lineHeight) / 2), b.w - 4, tc);
            if (hot) hoverTip = b.tip;
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labelsTall(g, font, Component.literal("Улучшения"), playerInventoryTitle);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (hoverTip != null && hoveredSlot == null) {
            g.renderTooltip(font, Component.literal(hoverTip), mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;

        // Right column power / redstone
        if (button == 0) {
            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                send(SCMenuLayout.BTN_REDSTONE, (redstone() + 1) % 3);
                return true;
            }
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }

            // Tab clicks
            String[] names = exo() ? EXO_TABS : QUARRY_TABS;
            int count = names.length;
            if (ry >= SCMenuLayout.TAB_Y && ry < SCMenuLayout.TAB_Y + SCMenuLayout.TAB_H
                    && rx >= SCMenuLayout.SCREEN_X && rx < SCMenuLayout.SCREEN_X + SCMenuLayout.SCREEN_W) {
                int idx = (int) ((rx - SCMenuLayout.SCREEN_X) * count / SCMenuLayout.SCREEN_W);
                idx = Math.clamp(idx, 0, count - 1);
                selectTab(idx);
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

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (trustInput != null && trustInput.isVisible() && trustInput.isFocused()) {
            if (keyCode == 257 || keyCode == 335) { // Enter
                submitTrusted();
                return true;
            }
            if (keyCode == 256) { // Escape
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
            case DEEP_SCAN -> "Глуб. скан";
            case TANK -> "Бак +32к";
            case FLUID_VEIN -> "Озеро жидк.";
            case CHUNK_LOADER -> "Прогрузка";
            case PICK -> "Кирка";
        };
    }

    private static String fluidDisplayName(FluidStack fs) {
        if (fs.isEmpty()) return "Пусто";
        return fs.getHoverName().getString();
    }

    private static int fluidBarColor(FluidStack fs, int fallback) {
        if (fs.isEmpty()) return fallback;
        if (fs.getFluid() == Fluids.LAVA) return 0xFFFF6E24;
        if (fs.getFluid() == Fluids.WATER) return 0xFF3DA6FF;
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
