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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import static com.sc.menu.Phase5MenusSC.*;
import static com.sc.menu.Phase5MenusSC.FieldGeneratorMenu.*;

/**
 * Wide 316x264 multi-tab console for the Force Field Generator (HV, Variant B),
 * matching 1.7.10 full-height/short-height tab behavior (inventory only on Upgrades tab),
 * full 3D field look controls, and a calm, low-glare industrial palette.
 */
public class FieldGeneratorViewSC extends ScaledContainerScreenSC<Phase5MenusSC.FieldGeneratorMenu> {

    private static final ResourceLocation TEX_DOME_ON =
            SiliconAgeMod.id("textures/gui/scenes/field_dome_on.png");
    private static final ResourceLocation TEX_DOME_OFF =
            SiliconAgeMod.id("textures/gui/scenes/field_dome_off.png");

    private static final String[] TABS = {
            "Поле", "Функц.", "Доступ", "Карта", "Улучш.", "Зона"
    };
    private static final String[] OUTLINE_MODES = {"С полем", "Всегда", "С ключом", "Скрыт"};
    private static final String[] ANIM_MODES = {"Пульс", "Волны", "Статика"};

    // Calm, eye-friendly industrial palette (shared with wide QuarryViewSC)
    private static final int ACCENT = 0xFF72BED4;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SCOPE_GLOW = 0x3372C98A;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int CARD_BG = 0xFF0D1A25;
    private static final int CARD_BORDER = 0xFF2D4353;
    private static final int BTN_BORDER = 0xFF3E5261;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER_BG = 0xFF1E3240;
    private static final int BTN_ACTIVE_BG = 0xFF183440;

    private record Btn(int x, int y, int w, int h, int id, int arg,
                       String label, String tip, boolean active, boolean enabled, boolean pill) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC powerWidget;
    private EditBox trustInput;
    private int trustPage;
    private String hoverTip;

    public FieldGeneratorViewSC(Phase5MenusSC.FieldGeneratorMenu menu, Inventory inv, Component title) {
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
        trustInput = new EditBox(font, leftPos + 16, topPos + 226, 178, 16, Component.literal("Ник"));
        trustInput.setMaxLength(32);
        trustInput.setBordered(true);
        trustInput.setVisible(false);
        addRenderableWidget(trustInput);
        menu.setActiveTab(menu.getActiveTab());
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (trustInput != null) {
            boolean show = menu.getActiveTab() == TAB_ACCESS;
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
    private int powerShiftX() { return SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X; }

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
        menu.setActiveTab(tab);
        send(BTN_F_TAB, tab);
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

        int tab = menu.getActiveTab();
        boolean showInv = menu.showsInventoryOnTab(tab);
        int screenH = showInv ? SCMenuLayout.Q_SCREEN_H_SHORT : SCMenuLayout.Q_SCREEN_H_FULL;

        GuiBigSC.windowSized(g, x, y, SCMenuLayout.QW, SCMenuLayout.QH,
                SCMenuLayout.Q_SEPARATOR_Y, showInv,
                SCMenuLayout.Q_INV_X, SCMenuLayout.Q_INV_Y, SCMenuLayout.Q_HOTBAR_Y);
        GuiBigSC.titleBarSized(g, font, x, y, SCMenuLayout.QW, title, Tier.HV);

        drawSlimTabs(g, x, y, rx, ry);

        GuiHoloSC.screen(g, x + SCMenuLayout.Q_SCREEN_X, y + SCMenuLayout.Q_SCREEN_Y,
                SCMenuLayout.Q_SCREEN_W, screenH);
        GuiHoloSC.glint(g, x + SCMenuLayout.Q_SCREEN_X + 2, y + SCMenuLayout.Q_SCREEN_Y + 2,
                SCMenuLayout.Q_SCREEN_W - 4, screenH - 4);

        drawRightColumn(g, x, y, mouseX, mouseY, rx, ry);

        switch (tab) {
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

        float frac = LVMachineViewHelperSC.fraction(v(FG_ENERGY), v(FG_MAX_ENERGY));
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
            hoverTip = formatEu(v(FG_ENERGY)) + " / " + formatEu(v(FG_MAX_ENERGY)) + " EU";
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X, SCMenuLayout.GAUGE_Y,
                SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            hoverTip = powered() ? "Отключить питание" : "Включить питание";
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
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
        GuiBatterySlotSC.draw(g, x + shiftX, y + (SCMenuLayout.Q_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, charge, cap, false, moving);
    }

    private void drawSlimTabs(GuiGraphics g, int x, int y, int rx, int ry) {
        int count = TABS.length;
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
            int border = active ? 0xFF4F8296 : (hot ? 0xFF566B7B : 0xFF283640);
            int bg = active ? 0xFF152E3B : (hot ? 0xFF1D2C37 : 0xFF131E27);

            g.fill(sx, sy, sx + tw, sy + tabH + (active ? 1 : 0), border);
            g.fill(sx + 1, sy + 1, sx + tw - 1, sy + tabH + (active ? 1 : -1), bg);
            if (active) {
                g.fill(sx + 1, sy + 1, sx + tw - 1, sy + 3, ACCENT);
            }
            TextFitSC.drawCentered(g, font, TABS[i], sx + tw / 2, sy + 4, tw - 4,
                    active ? TEXT_MAIN : (hot ? 0xFFD0DCE6 : 0xFF9EB0BE));
        }
    }

    private void drawFieldTab(GuiGraphics g, int x, int y, float anim, int rx, int ry) {
        boolean active = fieldActive();
        boolean slave = on(FG_IS_SLAVE);

        // 1. Calm status banner (x=14..148, y=42..60)
        String bannerText;
        int bannerBorder, bannerBg, bannerTxt;
        if (slave) {
            bannerText = "ВЕДОМЫЙ УЗЕЛ";
            bannerBorder = 0xFF7D6A40;
            bannerBg = 0xFF241E12;
            bannerTxt = SOFT_AMBER;
        } else if (active) {
            bannerText = "ПОЛЕ АКТИВНО";
            bannerBorder = 0xFF3E7A55;
            bannerBg = 0xFF10281A;
            bannerTxt = SOFT_GREEN;
        } else if (powered()) {
            bannerText = "ОЖИДАНИЕ ЭНЕРГИИ";
            bannerBorder = 0xFF7D6A40;
            bannerBg = 0xFF241E12;
            bannerTxt = SOFT_AMBER;
        } else {
            bannerText = "ПИТАНИЕ ВЫКЛЮЧЕНО";
            bannerBorder = 0xFF7A3E44;
            bannerBg = 0xFF261417;
            bannerTxt = SOFT_RED;
        }
        g.fill(x + 14, y + 42, x + 148, y + 60, bannerBorder);
        g.fill(x + 15, y + 43, x + 147, y + 59, bannerBg);
        TextFitSC.drawCentered(g, font, bannerText, x + 81, y + 47, 126, bannerTxt);

        // 2. Spacious 2x2 telemetry cards (x=14..148, y=65..117)
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        int range = (int) Math.max(1, v(FG_RANGE));
        int effH = FieldShapeSC.heightOf(range, (int) v(FG_HEIGHT));
        long nodes = Math.max(1, v(FG_NODES));
        long maint = v(FG_MAINT_EU);

        drawStatCard(g, x + 14, y + 65, 65, 24, "Форма", modeName(mode), ACCENT);
        drawStatCard(g, x + 83, y + 65, 65, 24, "Размер", "R" + range + " x H" + effH, TEXT_MAIN);
        drawStatCard(g, x + 14, y + 93, 65, 24, "Узлы", nodes + " / 16", SOFT_GREEN);
        drawStatCard(g, x + 83, y + 93, 65, 24, "Расход", "-" + formatCompact(maint) + " EU/t",
                active ? SOFT_AMBER : TEXT_DIM);

        // 3. Large smooth oscilloscope (x=14..148, y=122..176 -> 134x54)
        drawOscilloscope(g, x + 14, y + 122, 134, 54, anim, active, maint);
        if (GuiBigSC.isOver(14, 122, 134, 54, rx, ry)) {
            hoverTip = "Поддержание силового поля: -" + maint + " EU/t";
        }

        // 4. Right large 2.5D translucent dome (x=156..270, y=42..156 -> 114x114)
        int dx = x + 156;
        int dy = y + 42;
        int ds = 114;
        g.fill(dx - 1, dy - 1, dx + ds + 1, dy + ds + 1, CARD_BORDER);
        g.blit(active ? TEX_DOME_ON : TEX_DOME_OFF, dx, dy, ds, ds, 0.0F, 0.0F, 160, 160, 160, 160);
        if (active) {
            float p = 0.5F + 0.5F * (float) Math.sin(anim * 0.22F);
            int ringY = dy + 16 + (int) ((anim * 1.1F) % (ds - 32));
            int alpha = (int) (30 + 38 * p);
            g.fill(dx + 14, ringY, dx + ds - 14, ringY + 1, (alpha << 24) | 0x72DCE8);
            int cx = dx + ds / 2;
            int cy = dy + ds / 2 - 5;
            int glowA = (int) (40 + 45 * p);
            g.fill(cx - 2, cy - 2, cx + 3, cy + 3, (glowA << 24) | 0x80E8F2);
        }
        if (GuiBigSC.isOver(156, 42, ds, ds, rx, ry)) {
            hoverTip = active
                    ? "Силовое поле активно: " + modeName(mode) + " (R=" + range + ", H=" + effH + ")"
                    : "Поле неактивно";
        }

        // Quick action row right under the dome (y=160..176)
        addBtn(156, 160, 56, 16, BTN_MODE, 0, modeName(mode), "Переключить форму поля", false, true, false);
        addBtn(215, 160, 55, 16, BTN_F_SHOW, 0, on(FG_SHOW) ? "Купол" : "Скрыт",
                "Показать / скрыть 3D-оболочку поля", on(FG_SHOW), true, false);

        // 5. Lower protection pills & summary (y=186..246)
        g.fill(x + 14, y + 184, x + 270, y + 185, CARD_BORDER);
        TextFitSC.draw(g, font, "Быстрое управление защитой:", x + 14, y + 190, 250, TEXT_DIM);

        int py = 204;
        int magicMode = (int) Math.clamp(v(FG_MAGIC_MODE), 0, 2);
        String magicShort = magicMode == 2 ? "Магия:В" : (magicMode == 1 ? "Магия:Ч" : "Магия");
        String magicTip = switch (magicMode) {
            case 1 -> "Антимагия (От чужих): отражает чужие заклинания в мага (+96 EU/t)";
            case 2 -> "Антимагия (Абсолютная): подавляет всю магию в куполе (+224 EU/t)";
            default -> "Антимагия: ВЫКЛ (клик - включить защиту от магии)";
        };
        addBtn(14, py, 39, 17, BTN_MOB, 0, "Мобы", "Отталкивание враждебных мобов", on(FG_MOB), true, true);
        addBtn(55, py, 44, 17, BTN_PROJECTILE, 0, "Снаряд", "Отражение чужих снарядов", on(FG_PROJ), true, true);
        addBtn(101, py, 41, 17, BTN_EXPLOSION, 0, "Взрыв", "Защита блоков и сущностей от взрывов", on(FG_EXPLOSION), true, true);
        addBtn(144, py, 40, 17, BTN_RADIATION, 0, "Рад.", "Экранирование радиации", on(FG_RAD), true, true);
        addBtn(186, py, 40, 17, BTN_F_PRIVATE, 0, "Прив.", "Приватная зона для доверенных", on(FG_PRIVATE), true, true);
        addBtn(228, py, 42, 17, BTN_F_MAGIC, 0, magicShort, magicTip, magicMode > 0, true, true);

        TextFitSC.draw(g, font, "Смещение центра: (" + v(FG_OFF_X) + ", " + v(FG_OFF_Y) + ", " + v(FG_OFF_Z)
                + ")   |   Владелец: " + (parseOwner().isEmpty() ? "-" : parseOwner()),
                x + 14, y + 230, 256, TEXT_DIM);
    }

    private void drawFuncsTab(GuiGraphics g, int x, int y) {
        TextFitSC.draw(g, font, "Модули защиты и сервиса силового поля", x + 14, y + 42, 254, ACCENT);
        Object[][] items = {
                {"Отталкивание мобов", BTN_MOB, FG_MOB, "Отталкивает враждебных мобов от купола"},
                {"Отражение снарядов", BTN_PROJECTILE, FG_PROJ, "Отражает враждебные снаряды и стрелы"},
                {"Щит от взрывов", BTN_EXPLOSION, FG_EXPLOSION, "Блокирует разрушение блоков и урон от взрывов"},
                {"Защита от радиации", BTN_RADIATION, FG_RAD, "Экранирует радиацию внутри зоны (300 EU/ур)"},
                {"Запрет спавна мобов", BTN_F_NO_SPAWN, FG_NO_SPAWN, "Подавляет появление мобов в зоне"},
                {"Блокировка Эндера", BTN_F_NO_ENDER, FG_NO_ENDER, "Блокирует эндерменов, жемчуг и хорус чужаков"},
                {"Лечение игроков", BTN_F_HEAL, FG_HEAL, "Лечит доверенных игроков (+12 EU/t)"},
                {"Зарядка предметов", BTN_F_CHARGE, FG_CHARGE, "Беспроводная зарядка брони и вещей (+16 EU/t)"},
                {"Приватная зона", BTN_F_PRIVATE, FG_PRIVATE, "Ограничивает доступ посторонним"},
                {"Выталкивать чужаков", BTN_F_PUSH, FG_PUSH, "Выталкивает посторонних игроков из зоны поля"},
                {"ЭМИ-экран", BTN_F_EMP, FG_EMP, "Защита от ЭМИ и молний (+10 EU/t)"}
        };
        for (int i = 0; i < items.length; i++) {
            int col = i % 2;
            int row = i / 2;
            int bx = 14 + col * 130;
            int by = 60 + row * 26;
            String label = (String) items[i][0];
            int btnId = (Integer) items[i][1];
            int idx = (Integer) items[i][2];
            String tip = (String) items[i][3];
            boolean st = on(idx);
            addBtn(bx, by, 126, 20, btnId, 0, label, tip, st, true, false);
        }
        // Slot 12 (col=1, row=5): 3-state Anti-Magic Shield toggle (OFF / STRANGERS / ALL)
        int magicMode = (int) Math.clamp(v(FG_MAGIC_MODE), 0, 2);
        String magicLabel = switch (magicMode) {
            case 1 -> "Антимагия: ЧУЖИЕ";
            case 2 -> "Антимагия: ВСЁ";
            default -> "Антимагия: ВЫКЛ";
        };
        String magicTip = switch (magicMode) {
            case 1 -> "Отражает чужие заклинания обратно в мага, блокирует урон и гриф (+96 EU/t)";
            case 2 -> "Абсолютная антимагия: подавляет ВСЕ заклинания в куполе (+224 EU/t)";
            default -> "Включить защиту от магических модов и отражение заклинаний";
        };
        addBtn(144, 190, 126, 20, BTN_F_MAGIC, 0, magicLabel, magicTip, magicMode > 0, true, false);
        TextFitSC.draw(g, font, "Зелёный индикатор - функция активна. Расход EU обновляется автоматически.",
                x + 14, y + 228, 256, TEXT_DIM);
    }

    private void drawAccessTab(GuiGraphics g, int x, int y) {
        String owner = parseOwner();
        g.fill(x + 14, y + 42, x + 270, y + 58, CARD_BORDER);
        g.fill(x + 15, y + 43, x + 269, y + 57, CARD_BG);
        TextFitSC.draw(g, font, "Владелец генератора: " + (owner.isEmpty() ? "-" : owner),
                x + 20, y + 46, 244, ACCENT);

        addBtn(14, 64, 124, 18, BTN_F_PRIVATE, 0,
                on(FG_PRIVATE) ? "Приватная зона: ВКЛ" : "Приватная зона: ВЫКЛ",
                "Включить приватный режим поля", on(FG_PRIVATE), true, false);
        addBtn(144, 64, 126, 18, BTN_F_PUSH, 0,
                on(FG_PUSH) ? "Выталк. чужаков: ВКЛ" : "Выталк. чужаков: ВЫКЛ",
                "Выталкивать посторонних игроков", on(FG_PUSH), true, false);

        List<String> trusted = parseTrusted();
        int perPage = 6;
        int pages = Math.max(1, (trusted.size() + perPage - 1) / perPage);
        trustPage = Math.clamp(trustPage, 0, pages - 1);

        TextFitSC.draw(g, font, "Доверенные игроки (" + trusted.size() + "):", x + 16, y + 89, 170, TEXT_DIM);
        if (pages > 1) {
            addBtn(214, 86, 22, 14, -101, -1, "<", "Пред. стр.", false, trustPage > 0, false);
            TextFitSC.drawCentered(g, font, (trustPage + 1) + "/" + pages, x + 242, y + 89, 18, TEXT_MAIN);
            addBtn(248, 86, 22, 14, -101, 1, ">", "След. стр.", false, trustPage < pages - 1, false);
        }

        if (trusted.isEmpty()) {
            TextFitSC.draw(g, font, "Список пуст - введите ник игрока ниже", x + 18, y + 114, 244, TEXT_DIM);
        } else {
            int start = trustPage * perPage;
            for (int i = 0; i < perPage && start + i < trusted.size(); i++) {
                String name = trusted.get(start + i);
                int rowY = 104 + i * 19;
                g.fill(x + 16, y + rowY, x + 246, y + rowY + 16, CARD_BG);
                TextFitSC.draw(g, font, name, x + 22, y + rowY + 4, 218, TEXT_MAIN);
                addBtn(249, rowY, 21, 16, -200 - (start + i), 0, "x",
                        "Удалить " + name + " из списка", false, true, false);
            }
        }

        addBtn(198, 226, 72, 16, -102, 0, "+ Добавить", "Добавить игрока в доверенные", true, true, false);
    }

    private void drawMapTab(GuiGraphics g, int x, int y, float anim) {
        int rx0 = x + 16;
        int ry0 = y + 46;
        int size = 154;
        int cx = rx0 + size / 2;
        int cy = ry0 + size / 2;

        g.fill(rx0 - 1, ry0 - 1, rx0 + size + 1, ry0 + size + 1, CARD_BORDER);
        g.fill(rx0, ry0, rx0 + size, ry0 + size, 0xFF061018);

        g.fill(cx, ry0, cx + 1, ry0 + size, 0xFF142E3D);
        g.fill(rx0, cy, rx0 + size, cy + 1, 0xFF142E3D);
        drawCircleOutline(g, cx, cy, 24, 0xFF132C3A);
        drawCircleOutline(g, cx, cy, 48, 0xFF193C4F);
        drawCircleOutline(g, cx, cy, 70, fieldActive() ? 0xFF39768A : 0xFF1C3847);

        if (fieldActive()) {
            double ang = (anim * 0.06) % (Math.PI * 2.0);
            for (int r = 6; r <= 70; r += 2) {
                int px = cx + (int) Math.round(Math.cos(ang) * r);
                int py = cy + (int) Math.round(Math.sin(ang) * r);
                g.fill(px, py, px + 1, py + 1, 0x8872BED4);
            }
        }

        List<int[]> nodes = parseNodes();
        double scale = 64.0 / 64.0;
        for (int[] nd : nodes) {
            int nx = cx + (int) Math.round(nd[0] * scale);
            int nz = cy + (int) Math.round(nd[1] * scale);
            nx = Math.clamp(nx, rx0 + 4, rx0 + size - 5);
            nz = Math.clamp(nz, ry0 + 4, ry0 + size - 5);
            if (nd[0] != 0 || nd[1] != 0) {
                drawLine(g, cx, cy, nx, nz, 0x554E9CB5);
                g.fill(nx - 2, nz - 2, nx + 3, nz + 3, SOFT_GREEN);
            }
        }
        g.fill(cx - 3, cy - 3, cx + 4, cy + 4, ACCENT);

        int ix = x + 178;
        int iw = 92;
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        drawStatCard(g, ix, y + 46, iw, 24, "Кластер", v(FG_NODES) + " / 16 узлов", ACCENT);
        drawStatCard(g, ix, y + 74, iw, 24, "Форма", modeName(mode), TEXT_MAIN);
        drawStatCard(g, ix, y + 102, iw, 24, "Смещение",
                v(FG_OFF_X) + ", " + v(FG_OFF_Y) + ", " + v(FG_OFF_Z), SOFT_AMBER);
        drawStatCard(g, ix, y + 130, iw, 24, "Радиус", v(FG_RANGE) + " блоков", SOFT_GREEN);

        TextFitSC.draw(g, font, "Связка узлов:", ix, y + 164, iw, TEXT_DIM);
        TextFitSC.draw(g, font, "Модуль связи поля", ix, y + 175, iw, SOFT_GREEN);
        TextFitSC.draw(g, font, "Дальность: 64 бл.", ix, y + 186, iw, TEXT_DIM);

        TextFitSC.draw(g, font, "Голубая точка - мастер, зелёные точки - связанные узлы кластера.",
                x + 16, y + 214, 254, TEXT_DIM);
    }

    private void drawUpgradesTab(GuiGraphics g, int x, int y) {
        TextFitSC.draw(g, font, "Улучшения генератора поля (Хранилище EU / Трансформатор)",
                x + 14, y + 41, 254, ACCENT);

        for (int i = 0; i < 4; i++) {
            Slot s = menu.getSlot(FIRST_UPGRADE_SLOT + i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }

        drawStatCard(g, x + 14, y + 84, 124, 24, "Буфер поля", formatEu(v(FG_MAX_ENERGY)) + " EU", TEXT_MAIN);
        drawStatCard(g, x + 144, y + 84, 126, 24, "Входной тир",
                menu.isSyncedAcceptsAnyVoltage() ? "Любое напряжение" : menu.getSyncedInputTier().name(), ACCENT);

        long total = v(FG_MAINT_EU);
        int magicMode = (int) Math.clamp(v(FG_MAGIC_MODE), 0, 2);
        long magicEu = magicMode == 1 ? 96L : (magicMode == 2 ? 224L : 0L);
        long extras = (on(FG_HEAL) ? 12 : 0) + (on(FG_CHARGE) ? 16 : 0) + (on(FG_EMP) ? 10 : 0) + magicEu;
        long base = Math.max(0, total - extras);

        g.fill(x + 14, y + 114, x + 270, y + 162, CARD_BORDER);
        g.fill(x + 15, y + 115, x + 269, y + 161, CARD_BG);
        TextFitSC.draw(g, font, "База геометрии поля: -" + base + " EU/t", x + 22, y + 121, 242, TEXT_MAIN);
        TextFitSC.draw(g, font, "Сервисы (леч/зар/ЭМИ/антимагия): -" + extras + " EU/t",
                x + 22, y + 134, 242, extras > 0 ? SOFT_AMBER : TEXT_DIM);
        TextFitSC.draw(g, font, "Итого поддержание: -" + total + " EU/t", x + 22, y + 147, 242,
                fieldActive() ? SOFT_GREEN : ACCENT);
    }

    private void drawZoneTab(GuiGraphics g, int x, int y) {
        FieldMode mode = FieldMode.byOrdinal((int) v(FG_MODE));
        int range = (int) Math.max(1, v(FG_RANGE));
        int height = (int) Math.max(0, v(FG_HEIGHT));

        addBtn(14, 41, 134, 17, BTN_MODE, 0, "Форма: " + modeName(mode),
                "Переключить форму поля (Сфера / Куб / Призма / Купол / Цилиндр)", false, true, false);
        addBtn(152, 41, 118, 17, BTN_F_RESET_OFF, 0, "Сбросить смещение",
                "Вернуть центр поля на генератор (0, 0, 0)", false,
                v(FG_OFF_X) != 0 || v(FG_OFF_Y) != 0 || v(FG_OFF_Z) != 0, false);

        drawAbsStepper(g, x, y, 63, "Радиус", range, range + " бл", BTN_RANGE, 1, 64, 8, 1);
        drawAbsStepper(g, x, y, 83, "Высота", height, height == 0 ? "Авто" : (height + " бл"),
                BTN_F_HEIGHT, 0, 64, 8, 1);
        drawDeltaStepper(g, x, y, 103, "Смещение X", v(FG_OFF_X), BTN_F_OFF_X, 4, 1);
        drawDeltaStepper(g, x, y, 123, "Смещение Y", v(FG_OFF_Y), BTN_F_OFF_Y, 4, 1);
        drawDeltaStepper(g, x, y, 143, "Смещение Z", v(FG_OFF_Z), BTN_F_OFF_Z, 4, 1);

        // 1.7.10 3D field appearance controls (calm low-glare styling)
        g.fill(x + 14, y + 165, x + 270, y + 166, CARD_BORDER);
        TextFitSC.draw(g, font, "Отображение поля в мире (1.7.10)", x + 14, y + 170, 254, TEXT_DIM);

        int outMode = Math.clamp(v(FG_OUTLINE_MODE), 0, 3);
        int animMode = Math.clamp(v(FG_ANIM), 0, 2);
        int bright = (int) Math.clamp(v(FG_BRIGHT), 25, 100);
        int colShell = (int) (v(FG_COLOR_SHELL) & 0xFFFFFF);
        int colOut = (int) (v(FG_COLOR_OUTLINE) & 0xFFFFFF);

        addBtn(14, 184, 72, 17, BTN_F_SHOW, 0, "Оболочка",
                "Показывать полупрозрачную 3D-оболочку поля", on(FG_SHOW), true, false);
        addBtn(90, 184, 96, 17, BTN_F_OUTLINE, 0, "Контур: " + OUTLINE_MODES[outMode],
                "Когда показывать контур поля: " + OUTLINE_MODES[outMode], outMode != 3, true, false);
        addBtn(190, 184, 80, 17, BTN_F_DASH, 0, "Пунктир",
                "Бегущий пунктир по контуру поля", on(FG_DASH), true, false);

        addBtn(14, 205, 92, 17, BTN_F_ANIM, 0, "Вид: " + ANIM_MODES[animMode],
                "Анимация оболочки: Пульс / Волны / Статика", false, true, false);
        addBtn(110, 205, 76, 17, BTN_F_BRIGHT, 0, "Ярк " + bright + "%",
                "Яркость поля в мире: " + bright + "%", false, true, false);
        addBtn(190, 205, 80, 17, BTN_F_BEAMS, 0, "Лучи узлов",
                "Энергетические лучи между узлами кластера", on(FG_BEAMS), true, false);

        addBtn(14, 226, 124, 17, BTN_F_COLOR_SHELL, 0, "Цвет оболочки",
                "Переключить цвет 3D-оболочки поля", false, true, false);
        addBtn(144, 226, 126, 17, BTN_F_COLOR_OUTLINE, 0, "Цвет контура",
                "Переключить цвет контура и лучей", false, true, false);
        g.fill(x + 15, y + 245, x + 137, y + 250, 0xFF000000 | colShell);
        g.fill(x + 145, y + 245, x + 269, y + 250, 0xFF000000 | colOut);
    }

    private void drawAbsStepper(GuiGraphics g, int x, int y, int rowY, String label,
                                int val, String display, int btnId, int min, int max, int big, int small) {
        TextFitSC.draw(g, font, label, x + 14, y + rowY + 4, 78, TEXT_MAIN);
        addBtn(96, rowY, 28, 16, btnId, Math.max(min, val - big), "-" + big,
                "Уменьшить на " + big, false, val > min, false);
        addBtn(127, rowY, 22, 16, btnId, Math.max(min, val - small), "-" + small,
                "Уменьшить на " + small, false, val > min, false);
        g.fill(x + 152, y + rowY, x + 214, y + rowY + 16, CARD_BORDER);
        g.fill(x + 153, y + rowY + 1, x + 213, y + rowY + 15, CARD_BG);
        TextFitSC.drawCentered(g, font, display, x + 183, y + rowY + 4, 56, ACCENT);
        addBtn(217, rowY, 22, 16, btnId, Math.min(max, val + small), "+" + small,
                "Увеличить на " + small, false, val < max, false);
        addBtn(242, rowY, 28, 16, btnId, Math.min(max, val + big), "+" + big,
                "Увеличить на " + big, false, val < max, false);
    }

    private void drawDeltaStepper(GuiGraphics g, int x, int y, int rowY, String label,
                                  long val, int btnId, int big, int small) {
        TextFitSC.draw(g, font, label, x + 14, y + rowY + 4, 78, TEXT_MAIN);
        addBtn(96, rowY, 28, 16, btnId, -big, "-" + big, "Сместить на -" + big, false, true, false);
        addBtn(127, rowY, 22, 16, btnId, -small, "-" + small, "Сместить на -" + small, false, true, false);
        g.fill(x + 152, y + rowY, x + 214, y + rowY + 16, CARD_BORDER);
        g.fill(x + 153, y + rowY + 1, x + 213, y + rowY + 15, CARD_BG);
        TextFitSC.drawCentered(g, font, Long.toString(val), x + 183, y + rowY + 4, 56, SOFT_AMBER);
        addBtn(217, rowY, 22, 16, btnId, small, "+" + small, "Сместить на +" + small, false, true, false);
        addBtn(242, rowY, 28, 16, btnId, big, "+" + big, "Сместить на +" + big, false, true, false);
    }

    private void drawStatCard(GuiGraphics g, int x, int y, int w, int h,
                              String label, String val, int valCol) {
        g.fill(x, y, x + w, y + h, CARD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, CARD_BG);
        TextFitSC.draw(g, font, label, x + 4, y + 2, w - 8, TEXT_DIM);
        TextFitSC.draw(g, font, val, x + 4, y + 12, w - 8, valCol);
    }

    private void drawOscilloscope(GuiGraphics g, int x, int y, int w, int h,
                                  float anim, boolean active, long maintEu) {
        g.fill(x, y, x + w, y + h, CARD_BORDER);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF07121A);

        for (int gx = 12; gx < w - 1; gx += 14) {
            g.fill(x + gx, y + 1, x + gx + 1, y + h - 1, 0xFF0F2430);
        }
        int midY = y + h / 2;
        g.fill(x + 1, midY, x + w - 1, midY + 1, 0xFF1A3A4A);

        int innerW = w - 2;
        if (active) {
            int amp = Math.max(6, h / 2 - 9);
            for (int px = 0; px < innerW; px++) {
                double phase = (px * 0.18) - (anim * 0.30);
                int wy = midY - (int) Math.round(Math.sin(phase) * amp);
                wy = Math.clamp(wy, y + 3, y + h - 4);
                if (wy < midY) {
                    g.fill(x + 1 + px, wy, x + 2 + px, midY, SCOPE_GLOW);
                } else if (wy > midY) {
                    g.fill(x + 1 + px, midY, x + 2 + px, wy + 1, SCOPE_GLOW);
                }
                g.fill(x + 1 + px, wy, x + 2 + px, wy + 1, SOFT_GREEN);
            }
        } else {
            g.fill(x + 1, midY, x + w - 1, midY + 1, 0xFF2C4858);
        }

        String tag = active ? ("-" + maintEu + " EU/t") : "0 EU/t";
        int tw = font.width(tag);
        g.fill(x + w - tw - 6, y + 2, x + w - 2, y + 12, 0xBB060E15);
        g.drawString(font, tag, x + w - tw - 4, y + 3, active ? SOFT_GREEN : TEXT_DIM, false);
    }

    private void drawCircleOutline(GuiGraphics g, int cx, int cy, int r, int col) {
        int steps = Math.max(28, r * 4);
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
                int border = hot ? 0xFF6B8A9E : b.active ? 0xFF427A8A : 0xFF2D3F4C;
                int bg = b.active ? (hot ? 0xFF1D4150 : BTN_ACTIVE_BG) : (hot ? BTN_HOVER_BG : 0xFF0E1820);
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, bg);
                int dot = b.active ? SOFT_GREEN : 0xFF465A69;
                g.fill(sx + 3, sy + b.h / 2 - 2, sx + 6, sy + b.h / 2 + 1, dot);
                TextFitSC.draw(g, font, b.label, sx + 9, sy + Math.max(2, (b.h - font.lineHeight) / 2),
                        b.w - 11, b.active ? TEXT_MAIN : TEXT_DIM);
            } else {
                int border = !b.enabled ? 0xFF27323C
                        : hot ? 0xFF6B8A9E
                        : b.active ? 0xFF427A8A
                        : BTN_BORDER;
                int bg = !b.enabled ? 0xFF101820
                        : hot ? BTN_HOVER_BG
                        : b.active ? BTN_ACTIVE_BG
                        : BTN_BG;
                g.fill(sx, sy, sx + b.w, sy + b.h, border);
                g.fill(sx + 1, sy + 1, sx + b.w - 1, sy + b.h - 1, bg);
                boolean drawDot = b.w >= 54 && b.enabled && (b.active || b.id == BTN_MOB || b.id == BTN_PROJECTILE
                        || b.id == BTN_EXPLOSION || b.id == BTN_RADIATION || b.id == BTN_F_NO_SPAWN
                        || b.id == BTN_F_NO_ENDER || b.id == BTN_F_HEAL || b.id == BTN_F_CHARGE
                        || b.id == BTN_F_PRIVATE || b.id == BTN_F_PUSH || b.id == BTN_F_EMP
                        || b.id == BTN_F_SHOW || b.id == BTN_F_DASH || b.id == BTN_F_BEAMS);
                if (drawDot) {
                    int dot = b.active ? SOFT_GREEN : 0xFF465A69;
                    g.fill(sx + 4, sy + b.h / 2 - 2, sx + 7, sy + b.h / 2 + 1, dot);
                }
                int pad = drawDot ? 7 : 0;
                int tc = !b.enabled ? TEXT_DIM : hot ? 0xFFF2F8FC : b.active ? TEXT_MAIN : 0xFFC2D4E0;
                TextFitSC.drawCentered(g, font, b.label, sx + pad + (b.w - pad) / 2,
                        sy + Math.max(2, (b.h - font.lineHeight) / 2), b.w - pad - 4, tc);
            }
            if (hot) hoverTip = b.tip;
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
        if (hoverTip != null && hoveredSlot == null) {
            g.renderTooltip(font, Component.literal(hoverTip), mouseX, mouseY);
        }
    }

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;
        int shiftX = powerShiftX();

        if (button == 0) {
            if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                send(SCMenuLayout.BTN_REDSTONE, (redstone() + 1) % 3);
                return true;
            }
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos + shiftX, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }

            if (ry >= SCMenuLayout.Q_TAB_Y && ry < SCMenuLayout.Q_TAB_Y + SCMenuLayout.Q_TAB_H
                    && rx >= SCMenuLayout.Q_SCREEN_X && rx < SCMenuLayout.Q_SCREEN_X + SCMenuLayout.Q_SCREEN_W) {
                int idx = (int) ((rx - SCMenuLayout.Q_SCREEN_X) * TABS.length / SCMenuLayout.Q_SCREEN_W);
                selectTab(Math.clamp(idx, 0, TABS.length - 1));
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
