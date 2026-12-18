package com.sc.client.gui;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.FieldShapeSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.FieldMode;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.Phase5MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import static com.sc.menu.Phase5MenusSC.*;
import static com.sc.menu.Phase5MenusSC.FieldGeneratorMenu.*;

/**
 * Multi-tab holographic console for the Force Field Generator (HV, Variant B)
 * following standart-silicon-age-neoforge.
 */
public class FieldGeneratorViewSC extends AbstractContainerScreen<Phase5MenusSC.FieldGeneratorMenu> {

    private static final ResourceLocation TEX_DOME_ON =
            SiliconAgeMod.id("textures/gui/scenes/field_dome_on.png");
    private static final ResourceLocation TEX_DOME_OFF =
            SiliconAgeMod.id("textures/gui/scenes/field_dome_off.png");

    private static final int TAB_FIELD = 0, TAB_FUNCS = 1, TAB_ACCESS = 2,
            TAB_MAP = 3, TAB_UPGRADES = 4, TAB_ZONE = 5;

    private static final String[] TABS = {
            "Поле", "Функц.", "Доступ", "Карта", "Улучш.", "Зона"
    };

    private static final int SLOT_BATTERY = 0;

    private static final int CYAN = 0xFF66EEFF;
    private static final int CYAN_DIM = 0xFF28586E;
    private static final int GREEN = 0xFF5AE66E;
    private static final int GREEN_GLOW = 0x445AE66E;
    private static final int AMBER = 0xFFFFC95C;
    private static final int RED = 0xFFFF6672;
    private static final int DIM = 0xFF6E8696;
    private static final int WHITE = 0xFFEAF6FF;
    private static final int DARK = 0xFF071119;
    private static final int CARD_BG = 0xFF091722;

    private record Btn(int x, int y, int w, int h, int id, int arg,
                       String label, String tip, boolean active, boolean enabled, boolean pill) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC powerWidget;
    private EditBox trustInput;
    private int activeTab = TAB_FIELD;
    private int trustPage;
    private String hoverTip;

    public FieldGeneratorViewSC(Phase5MenusSC.FieldGeneratorMenu menu, Inventory inv, Component title) {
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
        trustInput = new EditBox(font, leftPos + 12, topPos + 123, 132, 12, Component.literal("Ник"));
        trustInput.setMaxLength(32);
        trustInput.setBordered(true);
        trustInput.setVisible(false);
        addRenderableWidget(trustInput);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (trustInput != null) {
            boolean show = activeTab == TAB_ACCESS;
            trustInput.setVisible(show);
            trustInput.active = show;
            if (!show && trustInput.isFocused()) {
                trustInput.setFocused(false);
            }
        }
    }

    private long v(int idx) { return menu.value(idx); }
    private boolean on(int idx) { return v(idx) != 0L; }
    private boolean powered() { return on(FG_POWER); }
    private int redstone() { return Math.clamp(v(FG_REDSTONE), 0, 2); }
    private boolean fieldActive() { return on(FG_ACTIVE); }

    private boolean isLineTooStrong() {
        Tier line = menu.getSyncedLineTier();
        return !menu.isSyncedAcceptsAnyVoltage()
                && line != null
                && menu.getSyncedInputTier().excessTiersOf(line) > 0;
    }

    private void send(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }

    private void addBtn(int x, int y, int w, int h, int id, int arg,
                        String label, String tip, boolean active, boolean enabled, boolean pill) {
        buttons.add(new Btn(x, y, w, h, id, arg, label, tip, active, enabled, pill));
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
        GuiBigSC.titleBar(g, font, x, y, title, Tier.HV);

        drawSlimTabs(g, x, y, rx, ry);

        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.TALL_SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.TALL_SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.TALL_SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.TALL_SCREEN_H - 4);

        drawRightColumn(g, x, y, mouseX, mouseY, rx, ry);

        switch (activeTab) {
            case TAB_FIELD -> drawFieldTab(g, x, y, anim, rx, ry);
            case TAB_FUNCS -> drawFuncsTab(g, x, y);
            case TAB_ACCESS -> drawAccessTab(g, x, y);
            case TAB_MAP -> drawMapTab(g, x, y, anim);
            case TAB_UPGRADES -> drawUpgradesTab(g, x, y);
            case TAB_ZONE -> drawZoneTab(g, x, y);
            default -> drawFieldTab(g, x, y, anim, rx, ry);
        }

        drawButtons(g, x, y, rx, ry);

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

        float frac = LVMachineViewHelperSC.fraction(v(FG_ENERGY), v(FG_MAX_ENERGY));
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
            hoverTip = formatEu(v(FG_ENERGY)) + " / " + formatEu(v(FG_MAX_ENERGY)) + " EU";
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

        ItemStack bat = menu.getSlot(SLOT_BATTERY).getItem();
        long charge = 0L, cap = 0L;
        if (!bat.isEmpty()) {
            IEnergyItemSC eu = bat.getCapability(SCCapabilities.EU_ITEM);
            if (eu != null) {
                charge = eu.getEnergy(bat);
                cap = eu.getMaxEnergy(bat);
            }
        }
        boolean moving = charge > 0L && v(FG_ENERGY) < v(FG_MAX_ENERGY);
        GuiBatterySlotSC.draw(g, x, y + (SCMenuLayout.TALL_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, charge, cap, false, moving);
    }

    private void drawSlimTabs(GuiGraphics g, int x, int y, int rx, int ry) {
        int count = TABS.length;
        int startX = SCMenuLayout.SCREEN_X;
        int totalW = SCMenuLayout.SCREEN_W;
        int tabY = SCMenuLayout.TAB_Y;
        int tabH = SCMenuLayout.TAB_H;

        for (int i = 0; i < count; i++) {
            int tx0 = startX + (i * totalW) / count;
            int tx1 = startX + ((i + 1) * totalW) / count - (i < count - 1 ? 1 : 0);
            int tw = tx1 - tx0;
            boolean active = i == activeTab;
            boolean hot = GuiBigSC.isOver(tx0, tabY, tw, tabH, rx, ry);

            int sx = x + tx0;
            int sy = y + tabY;
            int border = active ? CYAN : (hot ? 0xFF4F7B90 : 0xFF23323D);
            int bg = active ? 0xFF0E2B3B : (hot ? 0xFF1A2A35 : 0xFF131D26);

            g.fill(sx, sy, sx + tw, sy + tabH + (active ? 1 : 0), border);
            g.fill(sx + 1, sy + 1, sx + tw - 1, sy + tabH + (active ? 1 : -1), bg);
            if (active) {
                g.fill(sx + 1, sy + 1, sx + tw - 1, sy + 2, CYAN);
            }
            TextFitSC.drawCentered(g, font, TABS[i], sx + tw / 2, sy + 3, tw - 4,
                    active ? CYAN : (hot ? WHITE : 0xFFA4BAC7));
        }
    }

    private void drawFieldTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        boolean active = fieldActive();
        boolean slave = on(FG_IS_SLAVE);

        // 1. Status banner (x=10..112, y=36..49)
        String bannerText;
        int bannerBorder, bannerBg, bannerTxt;
        if (slave) {
            bannerText = "ВЕДОМЫЙ УЗЕЛ";
            bannerBorder = AMBER;
            bannerBg = 0xFF28200E;
            bannerTxt = AMBER;
        } else if (active) {
            bannerText = "ПОЛЕ АКТИВНО";
            bannerBorder = GREEN;
            bannerBg = 0xFF0E301B;
            bannerTxt = GREEN;
        } else if (powered()) {
            bannerText = "ОЖИДАНИЕ EU";
            bannerBorder = AMBER;
            bannerBg = 0xFF28200E;
            bannerTxt = AMBER;
        } else {
            bannerText = "ПИТАНИЕ ВЫКЛ";
            bannerBorder = RED;
            bannerBg = 0xFF2A1216;
            bannerTxt = RED;
        }
        g.fill(x + 10, y + 36, x + 112, y + 49, bannerBorder);
        g.fill(x + 11, y + 37, x + 111, y + 48, bannerBg);
        TextFitSC.drawCentered(g, font, bannerText, x + 61, y + 39, 96, bannerTxt);

        // 2. 2x2 telemetry cards (x=10..112, y=52..88)
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        int range = (int) Math.max(1, v(FG_RANGE));
        int effH = FieldShapeSC.heightOf(range, (int) v(FG_HEIGHT));
        long nodes = Math.max(1, v(FG_NODES));
        long maint = v(FG_MAINT_EU);

        drawStatCard(g, x + 10, y + 52, 50, 17, "Форма", modeName(mode), CYAN);
        drawStatCard(g, x + 62, y + 52, 50, 17, "Размер", "R" + range + " x H" + effH, WHITE);
        drawStatCard(g, x + 10, y + 71, 50, 17, "Узлы", nodes + " шт.", GREEN);
        drawStatCard(g, x + 62, y + 71, 50, 17, "Расход", "-" + formatCompact(maint), active ? AMBER : DIM);

        // 3. Live green oscilloscope (x=10..112, y=91..120 -> 102x29)
        drawOscilloscope(g, x + 10, y + 91, 102, 29, anim, active, maint);
        if (GuiBigSC.isOver(10, 91, 102, 29, rx, ry)) {
            hoverTip = "Потребление поля: -" + maint + " EU/t";
        }

        // 4. Right 2.5D translucent cyan dome (x=116..204, y=36..120 -> 84x84)
        int dx = x + 118;
        int dy = y + 36;
        int ds = 84;
        g.fill(dx - 1, dy - 1, dx + ds + 1, dy + ds + 1, active ? CYAN_DIM : 0xFF1B2B36);
        g.blit(active ? TEX_DOME_ON : TEX_DOME_OFF, dx, dy, ds, ds, 0.0F, 0.0F, 160, 160, 160, 160);
        if (active) {
            // Subtle animated plasma scan ring + energy pulse
            float p = 0.5F + 0.5F * (float) Math.sin(anim * 0.25F);
            int ringY = dy + 12 + (int) ((anim * 1.1F) % (ds - 24));
            int alpha = (int) (35 + 45 * p);
            g.fill(dx + 10, ringY, dx + ds - 10, ringY + 1, (alpha << 24) | 0x66F2FF);
            // Emitter orb glow
            int cx = dx + ds / 2;
            int cy = dy + ds / 2 - 4;
            int glowA = (int) (50 + 60 * p);
            g.fill(cx - 2, cy - 2, cx + 3, cy + 3, (glowA << 24) | 0x80F8FF);
        }
        if (GuiBigSC.isOver(118, 36, 84, 84, rx, ry)) {
            hoverTip = active
                    ? "Силовое поле активно: " + modeName(mode) + " R=" + range + ", H=" + effH
                    : "Поле неактивно";
        }

        // 5. Bottom 5 protection pills (y=124..137)
        int py = 124;
        addBtn(10, py, 35, 13, BTN_MOB, 0, "Мобы", "Отталкивание враждебных мобов", on(FG_MOB), true, true);
        addBtn(47, py, 42, 13, BTN_PROJECTILE, 0, "Снаряды", "Отражение чужих снарядов", on(FG_PROJ), true, true);
        addBtn(91, py, 37, 13, BTN_EXPLOSION, 0, "Взрывы", "Защита блоков от взрывов", on(FG_EXPLOSION), true, true);
        addBtn(130, py, 40, 13, BTN_RADIATION, 0, "Радиац.", "Экранирование радиации", on(FG_RAD), true, true);
        addBtn(172, py, 34, 13, BTN_F_PRIVATE, 0, "Приват", "Приватная зона для доверенных", on(FG_PRIVATE), true, true);
    }

    private void drawFuncsTab(GuiGraphics g, int x, int y) {
        TextFitSC.draw(g, font, "Модули защиты и сервиса поля", x + 12, y + 36, 192, CYAN);
        Object[][] items = {
                {"Отталкив. мобов", BTN_MOB, FG_MOB, "Отталкивает враждебных мобов от купола"},
                {"Отраж. снарядов", BTN_PROJECTILE, FG_PROJ, "Отражает враждебные снаряды и стрелы"},
                {"Щит от взрывов", BTN_EXPLOSION, FG_EXPLOSION, "Блокирует разрушение блоков взрывами"},
                {"Защита радиации", BTN_RADIATION, FG_RAD, "Экранирует радиацию внутри зоны (300 EU/ур)"},
                {"Запрет спавна", BTN_F_NO_SPAWN, FG_NO_SPAWN, "Подавляет появление мобов в зоне"},
                {"Блок Эндера", BTN_F_NO_ENDER, FG_NO_ENDER, "Блокирует телепортацию эндерменов"},
                {"Лечение игроков", BTN_F_HEAL, FG_HEAL, "Лечит доверенных игроков (+12 EU/t)"},
                {"Зарядка вещей", BTN_F_CHARGE, FG_CHARGE, "Беспроводная зарядка брони/вещей (+16 EU/t)"},
                {"Приватная зона", BTN_F_PRIVATE, FG_PRIVATE, "Ограничивает доступ посторонним"},
                {"Выталк. чужаков", BTN_F_PUSH, FG_PUSH, "Выталкивает чужаков при активном привате"},
                {"ЭМИ-экран", BTN_F_EMP, FG_EMP, "Защита от ЭМИ и молний (+10 EU/t)"}
        };
        for (int i = 0; i < items.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = 10 + col * 99;
            int by = 48 + row * 15;
            String label = (String) items[i][0];
            int btnId = (Integer) items[i][1];
            int idx = (Integer) items[i][2];
            String tip = (String) items[i][3];
            boolean st = on(idx);
            addBtn(bx, by, 96, 13, btnId, 0, (st ? "+ " : "- ") + label, tip, st, true, false);
        }
    }

    private void drawAccessTab(GuiGraphics g, int x, int y) {
        String owner = parseOwner();
        g.fill(x + 10, y + 36, x + 205, y + 48, CARD_BG);
        TextFitSC.draw(g, font, "Владелец: " + (owner.isEmpty() ? "-" : owner), x + 14, y + 38, 186, CYAN);

        addBtn(10, 51, 95, 13, BTN_F_PRIVATE, 0,
                on(FG_PRIVATE) ? "Приват: ВКЛ" : "Приват: ВЫКЛ",
                "Включить приватный режим поля", on(FG_PRIVATE), true, false);
        addBtn(109, 51, 96, 13, BTN_F_PUSH, 0,
                on(FG_PUSH) ? "Выталк.: ВКЛ" : "Выталк.: ВЫКЛ",
                "Выталкивать посторонних игроков", on(FG_PUSH), true, false);

        List<String> trusted = parseTrusted();
        int perPage = 3;
        int pages = Math.max(1, (trusted.size() + perPage - 1) / perPage);
        trustPage = Math.clamp(trustPage, 0, pages - 1);

        TextFitSC.draw(g, font, "Доверенные игроки (" + trusted.size() + "):", x + 12, y + 67, 140, DIM);
        if (pages > 1) {
            addBtn(168, 66, 16, 10, -101, -1, "<", "Пред. стр.", false, trustPage > 0, false);
            addBtn(187, 66, 16, 10, -101, 1, ">", "След. стр.", false, trustPage < pages - 1, false);
        }

        if (trusted.isEmpty()) {
            TextFitSC.draw(g, font, "Список пуст - введите ник ниже", x + 14, y + 84, 185, DIM);
        } else {
            int start = trustPage * perPage;
            for (int i = 0; i < perPage && start + i < trusted.size(); i++) {
                String name = trusted.get(start + i);
                int rowY = 78 + i * 14;
                g.fill(x + 10, y + rowY, x + 188, y + rowY + 12, CARD_BG);
                TextFitSC.draw(g, font, name, x + 14, y + rowY + 2, 168, WHITE);
                addBtn(190, rowY, 15, 12, -200 - (start + i), 0, "x",
                        "Удалить " + name + " из списка", false, true, false);
            }
        }

        addBtn(148, 123, 57, 12, -102, 0, "+ Добавить", "Добавить игрока в доверенные", true, true, false);
    }

    private void drawMapTab(GuiGraphics g, int x, int y, float anim) {
        int rx0 = x + 14;
        int ry0 = y + 40;
        int size = 94;
        int cx = rx0 + size / 2;
        int cy = ry0 + size / 2;

        g.fill(rx0 - 1, ry0 - 1, rx0 + size + 1, ry0 + size + 1, CYAN_DIM);
        g.fill(rx0, ry0, rx0 + size, ry0 + size, 0xFF040D14);

        // Grid & crosshairs
        g.fill(cx, ry0, cx + 1, ry0 + size, 0xFF123040);
        g.fill(rx0, cy, rx0 + size, cy + 1, 0xFF123040);
        drawCircleOutline(g, cx, cy, 16, 0xFF102A38);
        drawCircleOutline(g, cx, cy, 32, 0xFF14384A);
        drawCircleOutline(g, cx, cy, 44, fieldActive() ? 0xFF287892 : 0xFF173646);

        // Rotating radar sweep when active
        if (fieldActive()) {
            double ang = (anim * 0.08) % (Math.PI * 2.0);
            for (int r = 4; r <= 44; r += 2) {
                int px = cx + (int) Math.round(Math.cos(ang) * r);
                int py = cy + (int) Math.round(Math.sin(ang) * r);
                g.fill(px, py, px + 1, py + 1, 0xAA66EEFF);
            }
        }

        // Plot linked nodes relative to master
        List<int[]> nodes = parseNodes();
        double scale = 40.0 / 64.0;
        for (int[] nd : nodes) {
            int nx = cx + (int) Math.round(nd[0] * scale);
            int nz = cy + (int) Math.round(nd[1] * scale);
            nx = Math.clamp(nx, rx0 + 3, rx0 + size - 4);
            nz = Math.clamp(nz, ry0 + 3, ry0 + size - 4);
            if (nd[0] != 0 || nd[1] != 0) {
                drawLine(g, cx, cy, nx, nz, 0x6640C8E0);
                g.fill(nx - 2, nz - 2, nx + 3, nz + 3, GREEN);
            }
        }
        // Master center node
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, CYAN);

        int ix = x + 114;
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        drawStatCard(g, ix, y + 40, 90, 17, "Кластер", v(FG_NODES) + " / 16 узлов", CYAN);
        drawStatCard(g, ix, y + 60, 90, 17, "Форма", modeName(mode), WHITE);
        drawStatCard(g, ix, y + 80, 90, 17, "Смещение",
                v(FG_OFF_X) + ", " + v(FG_OFF_Y) + ", " + v(FG_OFF_Z), AMBER);
        TextFitSC.draw(g, font, "Связка узлов:", ix, y + 104, 90, DIM);
        TextFitSC.draw(g, font, "Модуль связи поля", ix, y + 114, 90, GREEN);
        TextFitSC.draw(g, font, "до 64 блоков", ix, y + 124, 90, DIM);
    }

    private void drawUpgradesTab(GuiGraphics g, int x, int y) {
        TextFitSC.draw(g, font, "Улучшения и энергобаланс поля", x + 12, y + 36, 192, CYAN);

        drawStatCard(g, x + 12, y + 48, 92, 18, "Хранилище EU", v(FG_UPG_ENERGY) + " шт.", GREEN);
        drawStatCard(g, x + 108, y + 48, 94, 18, "Трансформатор",
                on(FG_UPG_UNIV) ? "Универсальный" : (v(FG_UPG_TRANS) + " шт."), AMBER);

        drawStatCard(g, x + 12, y + 69, 92, 18, "Буфер поля", formatCompact(v(FG_MAX_ENERGY)) + " EU", WHITE);
        drawStatCard(g, x + 108, y + 69, 94, 18, "Входной тир",
                menu.isSyncedAcceptsAnyVoltage() ? "Любой" : menu.getSyncedInputTier().name(), CYAN);

        long total = v(FG_MAINT_EU);
        long extras = (on(FG_HEAL) ? 12 : 0) + (on(FG_CHARGE) ? 16 : 0) + (on(FG_EMP) ? 10 : 0);
        long base = Math.max(0, total - extras);

        g.fill(x + 12, y + 92, x + 202, y + 136, CARD_BG);
        GuiBigSC.frame(g, x + 12, y + 92, 190, 44);
        TextFitSC.draw(g, font, "База геометрии поля: -" + base + " EU/t", x + 17, y + 97, 180, WHITE);
        TextFitSC.draw(g, font, "Активные сервисы: -" + extras + " EU/t", x + 17, y + 109, 180,
                extras > 0 ? AMBER : DIM);
        TextFitSC.draw(g, font, "Итого поддержание: -" + total + " EU/t", x + 17, y + 121, 180,
                fieldActive() ? GREEN : CYAN);
    }

    private void drawZoneTab(GuiGraphics g, int x, int y) {
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        int range = (int) Math.max(1, v(FG_RANGE));
        int height = (int) Math.max(0, v(FG_HEIGHT));

        addBtn(12, 36, 94, 13, BTN_MODE, 0, "Форма: " + modeName(mode),
                "Переключить форму поля (Сфера/Куб/Призма/Купол/Цилиндр)", true, true, false);
        boolean show = on(FG_SHOW);
        addBtn(110, 36, 94, 13, BTN_F_SHOW, 0, show ? "3D Зона: ВКЛ" : "3D Зона: ВЫКЛ",
                "Показать 3D-голограмму периметра поля в мире", show, true, false);

        // Radius
        drawAbsStepper(g, x, y, 53, "Радиус", range, range + " бл", BTN_RANGE, 1, 64, 8, 1);
        // Height
        drawAbsStepper(g, x, y, 68, "Высота", height, height == 0 ? "Авто" : (height + " бл"),
                BTN_F_HEIGHT, 0, 64, 8, 1);
        // Offsets X, Y, Z (delta buttons)
        drawDeltaStepper(g, x, y, 83, "Смещ. X", v(FG_OFF_X), BTN_F_OFF_X, 4, 1);
        drawDeltaStepper(g, x, y, 98, "Смещ. Y", v(FG_OFF_Y), BTN_F_OFF_Y, 4, 1);
        drawDeltaStepper(g, x, y, 113, "Смещ. Z", v(FG_OFF_Z), BTN_F_OFF_Z, 4, 1);

        addBtn(12, 127, 192, 11, BTN_F_RESET_OFF, 0, "Сбросить смещение в центр (0, 0, 0)",
                "Вернуть центр поля на генератор", false,
                v(FG_OFF_X) != 0 || v(FG_OFF_Y) != 0 || v(FG_OFF_Z) != 0, false);
    }

    private void drawAbsStepper(GuiGraphics g, int x, int y, int rowY, String label,
                                int val, String display, int btnId, int min, int max, int big, int small) {
        TextFitSC.draw(g, font, label, x + 12, y + rowY + 2, 52, WHITE);
        addBtn(68, rowY, 22, 12, btnId, Math.max(min, val - big), "-" + big,
                "Уменьшить на " + big, false, val > min, false);
        addBtn(92, rowY, 16, 12, btnId, Math.max(min, val - small), "-" + small,
                "Уменьшить на " + small, false, val > min, false);
        g.fill(x + 110, y + rowY, x + 162, y + rowY + 12, CARD_BG);
        TextFitSC.drawCentered(g, font, display, x + 136, y + rowY + 2, 48, CYAN);
        addBtn(164, rowY, 16, 12, btnId, Math.min(max, val + small), "+" + small,
                "Увеличить на " + small, false, val < max, false);
        addBtn(182, rowY, 22, 12, btnId, Math.min(max, val + big), "+" + big,
                "Увеличить на " + big, false, val < max, false);
    }

    private void drawDeltaStepper(GuiGraphics g, int x, int y, int rowY, String label,
                                  long val, int btnId, int big, int small) {
        TextFitSC.draw(g, font, label, x + 12, y + rowY + 2, 52, WHITE);
        addBtn(68, rowY, 22, 12, btnId, -big, "-" + big, "Сместить на -" + big, false, true, false);
        addBtn(92, rowY, 16, 12, btnId, -small, "-" + small, "Сместить на -" + small, false, true, false);
        g.fill(x + 110, y + rowY, x + 162, y + rowY + 12, CARD_BG);
        TextFitSC.drawCentered(g, font, Long.toString(val), x + 136, y + rowY + 2, 48, AMBER);
        addBtn(164, rowY, 16, 12, btnId, small, "+" + small, "Сместить на +" + small, false, true, false);
        addBtn(182, rowY, 22, 12, btnId, big, "+" + big, "Сместить на +" + big, false, true, false);
    }

    private void drawStatCard(GuiGraphics g, int x, int y, int w, int h,
                              String label, String val, int valCol) {
        g.fill(x, y, x + w, y + h, CYAN_DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CARD_BG);
        TextFitSC.draw(g, font, label, x + 3, y + 1, w - 6, DIM);
        TextFitSC.draw(g, font, val, x + 3, y + 8, w - 6, valCol);
    }

    private void drawOscilloscope(GuiGraphics g, int x, int y, int w, int h,
                                  float anim, boolean active, long maintEu) {
        g.fill(x, y, x + w, y + h, CYAN_DIM);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF051118);

        for (int gx = 10; gx < w - 1; gx += 12) {
            g.fill(x + gx, y + 1, x + gx + 1, y + h - 1, 0xFF0C2330);
        }
        int midY = y + h / 2;
        g.fill(x + 1, midY, x + w - 1, midY + 1, 0xFF163848);

        int innerW = w - 2;
        if (active) {
            int amp = Math.max(4, h / 2 - 5);
            for (int px = 0; px < innerW; px++) {
                double phase = (px * 0.22) - (anim * 0.35);
                int wy = midY - (int) Math.round(Math.sin(phase) * amp);
                wy = Math.clamp(wy, y + 2, y + h - 3);
                if (wy < midY) {
                    g.fill(x + 1 + px, wy, x + 2 + px, midY, GREEN_GLOW);
                } else if (wy > midY) {
                    g.fill(x + 1 + px, midY, x + 2 + px, wy + 1, GREEN_GLOW);
                }
                g.fill(x + 1 + px, wy, x + 2 + px, wy + 1, GREEN);
            }
        } else {
            g.fill(x + 1, midY, x + w - 1, midY + 1, 0xFF284858);
        }

        String tag = active ? ("-" + maintEu + " EU/t") : "0 EU/t";
        int tw = font.width(tag);
        g.fill(x + w - tw - 4, y + 1, x + w - 1, y + 10, 0xAA040C12);
        g.drawString(font, tag, x + w - tw - 2, y + 2, active ? GREEN : DIM, false);
    }

    private void drawCircleOutline(GuiGraphics g, int cx, int cy, int r, int col) {
        int steps = Math.max(24, r * 4);
        for (int i = 0; i < steps; i++) {
            double a = (Math.PI * 2.0 * i) / steps;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            g.fill(px, py, px + 1, py + 1, col);
        }
    }

    private void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(1, Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)));
        for (int i = 0; i <= steps; i++) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            g.fill(px, py, px + 1, py + 1, col);
        }
    }

    private void drawButtons(GuiGraphics g, int x, int y, int rx, int ry) {
        for (Btn b : buttons) {
            boolean hot = b.hit(rx, ry);
            int sx = x + b.x;
            int sy = y + b.y;
            if (b.pill) {
                int border = hot ? AMBER : b.active ? CYAN : 0xFF2B3E4C;
                int bg = b.active ? (hot ? 0xFF1A4B60 : 0xFF0F3546) : (hot ? 0xFF192834 : 0xFF0A141C);
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, bg);
                int dotCol = b.active ? GREEN : DIM;
                g.fill(sx + 2, sy + b.h / 2 - 1, sx + 4, sy + b.h / 2 + 1, dotCol);
                TextFitSC.draw(g, font, b.label, sx + 6, sy + 3, b.w - 8, b.active ? WHITE : DIM);
            } else {
                int c = !b.enabled ? DIM : hot ? AMBER : b.active ? GREEN : CYAN;
                g.fill(sx, sy, sx + b.w, sy + b.h, c);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1,
                        hot && b.enabled ? 0xFF1C3F52 : DARK);
                TextFitSC.drawCentered(g, font, b.label, sx + b.w / 2,
                        sy + Math.max(1, (b.h - font.lineHeight) / 2), b.w - 4,
                        !b.enabled ? DIM : hot ? AMBER : b.active ? GREEN : WHITE);
            }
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

            if (ry >= SCMenuLayout.TAB_Y && ry < SCMenuLayout.TAB_Y + SCMenuLayout.TAB_H
                    && rx >= SCMenuLayout.SCREEN_X && rx < SCMenuLayout.SCREEN_X + SCMenuLayout.SCREEN_W) {
                int idx = (int) ((rx - SCMenuLayout.SCREEN_X) * TABS.length / SCMenuLayout.SCREEN_W);
                activeTab = Math.clamp(idx, 0, TABS.length - 1);
                return true;
            }

            for (Btn b : buttons) {
                if (b.hit(rx, ry)) {
                    if (!b.enabled) return true;
                    if (b.id == -101) {
                        trustPage = Math.max(0, trustPage + b.arg);
                    } else if (b.id == -102) {
                        submitTrusted();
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

    private List<int[]> parseNodes() {
        List<int[]> out = new ArrayList<>();
        for (String s : menu.syncedStrings()) {
            if (s.startsWith("n:")) {
                String[] parts = s.substring(2).split(",");
                if (parts.length == 2) {
                    try {
                        out.add(new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1])});
                    } catch (NumberFormatException ignored) {}
                }
            }
        }
        return out;
    }

    private static String modeName(FieldMode mode) {
        return switch (mode) {
            case UNION -> "Сфера";
            case BOX -> "Куб";
            case PRISM -> "Призма";
            case DOME -> "Купол";
            case CYLINDER -> "Цилиндр";
        };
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
