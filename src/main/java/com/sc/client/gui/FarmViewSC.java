package com.sc.client.gui;

import com.sc.block.BlockFarmSC.FarmKind;
import com.sc.energy.Tier;
import com.sc.menu.Phase5MenusSC;
import com.sc.menu.Phase5MenusSC.FarmMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Approved GUIs for all three LV Farm & Ranch controllers:
 * - № 18 Autofarm (Автоферма, Вариант 4): 3x2 seeds + 2 fertilizer + 3x3 harvest,
 *   3 mode tabs (Поля/Смешанная/Сад), isometric 3D 9x9 farm plot with cyan laser boundary,
 *   compact vertical Canon water tank, X/Z offsets, В центр / Показать.
 * - № 19 TreeFarm (Лесоферма, Вариант 1): 3x2 saplings + 2 fertilizer + 3x3 harvest,
 *   3 mode tabs (Посадка/Смешанная/Рубка), live animated forest diorama with circular-saw
 *   forestry drone chopping trunks with flying wood chips, X/Z offsets, В центр / Показать.
 * - № 20 Livestock Controller (Животноводческий контроллер, Вариант 3): 3x2 feed + 1 shears
 *   slot (plus Откорм toggle), 3x3 output, 4 animal mode tabs (Овцы/Коровы/Свиньи/Куры),
 *   live shearing/feeding drone diorama with green scan beam, Лимит [-][N][+], X/Z offsets,
 *   В центр / Показать.
 */
public class FarmViewSC extends AbstractContainerScreen<FarmMenu> {

    private static final String[] AUTO_MODES = {"Поля", "Смешанная", "Сад"};
    private static final String[] TREE_MODES = {"Посадка", "Смешанная", "Рубка"};
    private static final String[] LIVE_MODES = {"Овцы", "Коровы", "Свиньи", "Куры"};

    private static final int WATER_CAP = 8_000;
    private static final int WATER_X = 187, WATER_Y = 39, WATER_W = 17, WATER_H = 44;
    private static final int DIORAMA_X = 129, DIORAMA_Y = 39, DIORAMA_W = 55, DIORAMA_H = 44;

    // Shared right-column control row coordinates (relative to GUI origin)
    private static final int OFF_Y = 86, CTRL_Y = 99, BTN_H = 11;
    private static final int XM_X = 135, XP_X = 158;
    private static final int ZM_X = 177, ZP_X = 197;
    private static final int STEP_W = 10;
    private static final int CENTRE_X = 129, CENTRE_W = 36;
    private static final int SHOW_X = 167, SHOW_W = 39;

    // Livestock limit & fatten buttons
    private static final int LIM_Y = 74, LIM_M_X = 151, LIM_P_X = 175;
    private static final int FATTEN_X = 33, FATTEN_Y = 98, FATTEN_W = 36;

    private record Btn(int x, int y, int w, int h, int id, int arg, String label, String tip, boolean active) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC powerWidget;
    private final Gui3DShowcaseSC.Rotation farm3D =
            new Gui3DShowcaseSC.Rotation(42F, 30F, 1.1F, 12F, 68F);
    private final Gui3DShowcaseSC.Rotation forest3D =
            new Gui3DShowcaseSC.Rotation(42F, 26F, 0.85F, 10F, 60F);
    private final Gui3DShowcaseSC.Rotation animal3D =
            new Gui3DShowcaseSC.Rotation(28F, 8F, 0.75F, -25F, 32F);

    private Gui3DShowcaseSC.Rotation rotation3D() {
        return switch (kind()) {
            case AUTOFARM -> farm3D;
            case TREEFARM -> forest3D;
            case LIVESTOCK -> animal3D;
        };
    }

    private boolean over3D(double mx, double my) {
        return switch (kind()) {
            case AUTOFARM -> GuiBigSC.isOver(DIORAMA_X, DIORAMA_Y, DIORAMA_W, DIORAMA_H, mx, my);
            case TREEFARM -> GuiBigSC.isOver(129, 39, 77, 44, mx, my);
            case LIVESTOCK -> GuiBigSC.isOver(129, 38, 77, 33, mx, my);
        };
    }

    public FarmViewSC(FarmMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0L; }
            @Override public int getRedstoneMode() { return (int) Math.clamp(menu.value(3), 0L, 2L); }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.isSyncedAcceptsAnyVoltage(); }
        });
    }

    private FarmKind kind() {
        long ord = menu.value(4);
        FarmKind[] vals = FarmKind.values();
        if (ord >= 0 && ord < vals.length) {
            return vals[(int) ord];
        }
        return menu.getFarmKind();
    }

    private int mode() { return (int) menu.value(5); }
    private int herdLimit() { return Math.max(2, (int) menu.value(6)); }
    private boolean fatten() { return menu.value(7) != 0L; }
    private int offX() { return (int) menu.value(9); }
    private int offZ() { return (int) menu.value(10); }
    private boolean showing() { return menu.value(11) != 0L; }
    private int inZone() { return (int) menu.value(12); }
    private int halfSize() { int h = (int) (menu.value(13) >> 1); return h > 0 ? h : 4; }
    private boolean active() { return (menu.value(13) & 1L) != 0L; }
    private boolean powerOn() { return menu.value(2) != 0L; }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        double mx = mouseX - x;
        double my = mouseY - y;
        buttons.clear();

        FarmKind k = kind();
        int m = mode();
        boolean on = powerOn();
        boolean run = on && active();
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        int zoneSide = halfSize() * 2 + 1;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.LV);

        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y, SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2, SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        // Energy gauge + Variant 1 power/redstone buttons
        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1))
        );
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);

        // Top mode tabs + status pill
        if (k == FarmKind.LIVESTOCK) {
            int tx = 11;
            int[] widths = {28, 34, 34, 26};
            for (int i = 0; i < LIVE_MODES.length; i++) {
                buttons.add(new Btn(tx, 23, widths[i], 11, Phase5MenusSC.BTN_MODE, i, LIVE_MODES[i],
                        "Режим: " + LIVE_MODES[i], m == i));
                tx += widths[i] + 2;
            }
            String st = !on ? "Выкл" : m == 0
                    ? (fatten() ? "Стрижка+Откорм" : "Стрижка · 16 EU/t")
                    : "Загон · 16 EU/t";
            TextFitSC.drawRight(g, font, st, x + 204, y + 25, 68, run ? 0xFF8CFF9E : GuiHoloSC.LABEL);
        } else {
            String[] labels = (k == FarmKind.AUTOFARM) ? AUTO_MODES : TREE_MODES;
            int tx = 11;
            int[] widths = {36, 48, 34};
            for (int i = 0; i < labels.length; i++) {
                buttons.add(new Btn(tx, 23, widths[i], 11, Phase5MenusSC.BTN_MODE, i, labels[i],
                        "Режим: " + labels[i], m == i));
                tx += widths[i] + 2;
            }
            String info = "16 EU/t · " + zoneSide + "x" + zoneSide;
            TextFitSC.drawRight(g, font, info, x + 204, y + 25, 72, 0xFF7BE8FF);
        }

        // Left & center slot labels and holo pockets
        String inLabel = switch (k) {
            case AUTOFARM -> "Семена";
            case TREEFARM -> "Саженцы";
            case LIVESTOCK -> "Корм";
        };
        String outLabel = k == FarmKind.LIVESTOCK ? "Выход" : "Урожай";
        TextFitSC.draw(g, font, inLabel, x + 13, y + 39, 54, GuiHoloSC.LABEL);
        TextFitSC.draw(g, font, outLabel, x + 74, y + 39, 54, GuiHoloSC.LABEL);

        for (int i = 0; i < 6; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }
        for (int i = 6; i < 15; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }

        // Extra row under 3x2: 2 fertilizer slots (Autofarm/TreeFarm) or 1 shears slot + Откорм (Livestock)
        if (k == FarmKind.LIVESTOCK) {
            TextFitSC.draw(g, font, "Ножницы", x + 13, y + 87, 56, GuiHoloSC.LABEL);
            Slot shears = menu.getSlot(15);
            GuiHoloSC.slot(g, x + shears.x, y + shears.y, shears.hasItem());
            buttons.add(new Btn(FATTEN_X, FATTEN_Y, FATTEN_W, 13, Phase5MenusSC.BTN_FATTEN, 0,
                    "Откорм", m == 0
                            ? "Откорм овец на мясо (+8 к лимиту и забой лишних)"
                            : "Режим откорма молодняка (+8 к лимиту)",
                    fatten()));
        } else {
            TextFitSC.draw(g, font, "Удобр.", x + 13, y + 87, 54, GuiHoloSC.LABEL);
            for (int i = 15; i <= 16; i++) {
                Slot s = menu.getSlot(i);
                GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
            }
        }

        // Subtle divider between input/output groups and right visual showcase
        g.fill(x + 70, y + 38, x + 71, y + 111, 0xFF173848);

        // Right diorama / visualization per approved variant (ALL 3 farms in real interactive 3D!)
        if (k == FarmKind.AUTOFARM) {
            Gui3DShowcaseSC.renderFarmDiorama3D(
                    g, x + DIORAMA_X, y + DIORAMA_Y, DIORAMA_W, DIORAMA_H,
                    farm3D.yaw(), farm3D.pitch(), anim, m, run
            );
            FluidStack water = menu.fluidAt(0).copy();
            GuiTankGaugeSC.drawCompact(g, x + WATER_X, y + WATER_Y, WATER_W, WATER_H, water, WATER_CAP, false);
        } else if (k == FarmKind.TREEFARM) {
            Gui3DShowcaseSC.renderForestDiorama3D(
                    g, x + 129, y + 39, 77, 44,
                    forest3D.yaw(), forest3D.pitch(), anim, m, run
            );
        } else {
            Gui3DShowcaseSC.renderLivestock3D(
                    g, x + 129, y + 38, 77, 33,
                    animal3D.yaw(), animal3D.pitch(), anim, m, run
            );
            // Limit row for Livestock
            int lim = herdLimit();
            TextFitSC.draw(g, font, "Лимит", x + 129, y + LIM_Y + 2, 22, GuiHoloSC.LABEL);
            buttons.add(new Btn(LIM_M_X, LIM_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_LIMIT, Math.max(2, lim - 1),
                    "-", "Уменьшить лимит стада", false));
            TextFitSC.drawCentered(g, font, Integer.toString(lim), x + 168, y + LIM_Y + 2, 14, 0xFFFFFFFF);
            buttons.add(new Btn(LIM_P_X, LIM_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_LIMIT, Math.min(256, lim + 1),
                    "+", "Увеличить лимит стада", false));
            String cnt = inZone() + "/" + lim;
            TextFitSC.drawRight(g, font, cnt, x + 206, y + LIM_Y + 2, 20,
                    inZone() > lim ? GuiHoloSC.WARN : 0xFF8CFF9E);
        }

        // Right bottom: X [-][v][+] Z [-][v][+] and [В центр] [Показать]
        TextFitSC.draw(g, font, "X", x + 129, y + OFF_Y + 2, 6, GuiHoloSC.VALUE);
        buttons.add(new Btn(XM_X, OFF_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_OFF_X_MINUS, 0, "-", "Сдвиг зоны X -1", false));
        TextFitSC.drawCentered(g, font, formatOff(offX()), x + 151, y + OFF_Y + 2, 13,
                offX() == 0 ? GuiHoloSC.LABEL : 0xFF78F0FF);
        buttons.add(new Btn(XP_X, OFF_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_OFF_X_PLUS, 0, "+", "Сдвиг зоны X +1", false));

        TextFitSC.draw(g, font, "Z", x + 170, y + OFF_Y + 2, 6, GuiHoloSC.VALUE);
        buttons.add(new Btn(ZM_X, OFF_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_OFF_Z_MINUS, 0, "-", "Сдвиг зоны Z -1", false));
        TextFitSC.drawCentered(g, font, formatOff(offZ()), x + 192, y + OFF_Y + 2, 11,
                offZ() == 0 ? GuiHoloSC.LABEL : 0xFF78F0FF);
        buttons.add(new Btn(ZP_X, OFF_Y, STEP_W, BTN_H, Phase5MenusSC.BTN_OFF_Z_PLUS, 0, "+", "Сдвиг зоны Z +1", false));

        buttons.add(new Btn(CENTRE_X, CTRL_Y, CENTRE_W, BTN_H, Phase5MenusSC.BTN_CENTRE, 0,
                "В центр", "Вернуть зону в центр", false));
        buttons.add(new Btn(SHOW_X, CTRL_Y, SHOW_W, BTN_H, Phase5MenusSC.BTN_SHOW, 0,
                "Показать", "Показать границы рабочей зоны", showing()));

        // Render all interactive holo buttons
        for (Btn b : buttons) {
            boolean hot = b.hit(mx, my);
            int border = b.active ? 0xFF5AE66E : (hot ? 0xFF70EEFF : 0xFF28586E);
            int bg = b.active ? 0xFF143A24 : (hot ? 0xFF163A4C : 0xFF0A1B27);
            g.fill(x + b.x, y + b.y, x + b.x + b.w, y + b.y + b.h, border);
            g.fill(x + b.x + 1, y + b.y + 1, x + b.x + b.w - 1, y + b.y + b.h - 1, bg);
            TextFitSC.drawCentered(g, font, b.label, x + b.x + b.w / 2, y + b.y + 2, b.w - 2,
                    b.active ? 0xFFA4FFB0 : (hot ? 0xFFFFFFFF : 0xFFC0E8F8));
        }
    }

    /** № 19 TreeFarm Variant 1: Classic animated forest diorama with oak, birch, spruce & saw drone. */
    private static void drawForestDiorama(GuiGraphics g, int x, int y, int w, int h, float anim, boolean running) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        // Night-sky dark blue backdrop
        g.fill(x + 1, y + 1, x + w - 1, y + h - 8, 0xFF0A2030);
        // Grass & soil floor
        g.fill(x + 1, y + h - 8, x + w - 1, y + h - 5, 0xFF4AA43C);
        g.fill(x + 1, y + h - 5, x + w - 1, y + h - 1, 0xFF6A482C);

        // Left oak tree
        g.fill(x + 12, y + 22, x + 17, y + h - 8, 0xFF68482B);
        g.fill(x + 5, y + 12, x + 24, y + 24, 0xFF2D6E28);
        g.fill(x + 8, y + 8, x + 21, y + 16, 0xFF3E8E34);

        // Center birch tree (being harvested)
        g.fill(x + 33, y + 18, x + 38, y + h - 8, 0xFFE2E4E0);
        g.fill(x + 34, y + 21, x + 36, y + 23, 0xFF363A3E);
        g.fill(x + 35, y + 28, x + 38, y + 30, 0xFF363A3E);
        g.fill(x + 26, y + 7, x + 45, y + 19, 0xFF428436);
        g.fill(x + 29, y + 4, x + 42, y + 12, 0xFF5AA448);

        // Right spruce tree
        g.fill(x + 61, y + 24, x + 65, y + h - 8, 0xFF4A311E);
        g.fill(x + 53, y + 20, x + 73, y + 27, 0xFF205232);
        g.fill(x + 56, y + 13, x + 70, y + 21, 0xFF28643E);
        g.fill(x + 59, y + 7, x + 67, y + 14, 0xFF327A4C);

        // Hovering circular-saw forestry drone beside the birch trunk
        int dy = running ? (int) Math.round(Math.sin(anim * 0.45F) * 2.0) : 0;
        int dx = x + 42;
        int drY = y + 23 + dy;
        g.fill(dx + 4, drY, dx + 13, drY + 5, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(dx + 6, drY + 1, dx + 11, drY + 3, 0xFFE8A438);
        // Spinning saw disc
        int sawCol = running && (((int) anim) % 2 == 0) ? 0xFFE8F4FF : 0xFF9AA8B8;
        g.fill(dx - 2, drY - 1, dx + 5, drY + 6, sawCol);
        g.fill(dx, drY + 1, dx + 3, drY + 4, LVMachineViewHelperSC.STEEL_DARK);

        if (running) {
            // Flying wood sawdust chips
            int chip = ((int) (anim * 1.4F)) % 5;
            g.fill(dx - 4 - chip, drY + 3 + (chip % 3), dx - 2 - chip, drY + 5 + (chip % 3), 0xFFE6C888);
            g.fill(dx - 3, drY - 2 - (chip % 3), dx - 1, drY - (chip % 3), 0xFFFFFFFF);
        }
    }

    /** № 20 Livestock Variant 3: Cozy blocky animal on pasture + hovering cyan shearing/feeding drone. */
    private static void drawLivestockDiorama(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean running, int animalMode
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 7, 0xFF0A2030);
        g.fill(x + 1, y + h - 7, x + w - 1, y + h - 4, 0xFF4CA83E);
        g.fill(x + 1, y + h - 4, x + w - 1, y + h - 1, 0xFF6B482C);

        // Tuft of grass
        g.fill(x + 5, y + h - 10, x + 7, y + h - 7, 0xFF3E8E34);
        g.fill(x + 9, y + h - 11, x + 11, y + h - 7, 0xFF56BA46);

        // Animal body per mode (0=Sheep, 1=Cow, 2=Pig, 3=Chicken)
        int ax = x + 18;
        int ay = y + h - 19;
        if (animalMode == 0) {
            // Fluffy white sheep
            g.fill(ax, ay, ax + 18, ay + 9, 0xFFEAECE8);
            g.fill(ax + 1, ay + 1, ax + 16, ay + 7, 0xFFFFFFFF);
            g.fill(ax + 16, ay - 2, ax + 24, ay + 6, 0xFFE0CFC2); // head
            g.fill(ax + 21, ay, ax + 23, ay + 2, 0xFF242428); // eye
            g.fill(ax + 2, ay + 9, ax + 5, ay + 12, 0xFFB89E8A);
            g.fill(ax + 13, ay + 9, ax + 16, ay + 12, 0xFFB89E8A);
        } else if (animalMode == 1) {
            // Spotted cow
            g.fill(ax, ay, ax + 18, ay + 9, 0xFF5A3E2B);
            g.fill(ax + 3, ay + 1, ax + 9, ay + 6, 0xFFE6E6E2);
            g.fill(ax + 16, ay - 2, ax + 24, ay + 6, 0xFF4A3222);
            g.fill(ax + 20, ay + 2, ax + 24, ay + 5, 0xFFD4B6A4);
            g.fill(ax + 2, ay + 9, ax + 5, ay + 12, 0xFF3A2618);
            g.fill(ax + 13, ay + 9, ax + 16, ay + 12, 0xFF3A2618);
        } else if (animalMode == 2) {
            // Pink pig
            g.fill(ax, ay + 2, ax + 18, ay + 10, 0xFFF2A4AE);
            g.fill(ax + 16, ay, ax + 24, ay + 7, 0xFFF6B2BC);
            g.fill(ax + 22, ay + 3, ax + 25, ay + 6, 0xFFE07E8C);
            g.fill(ax + 2, ay + 10, ax + 5, ay + 12, 0xFFD88490);
            g.fill(ax + 13, ay + 10, ax + 16, ay + 12, 0xFFD88490);
        } else {
            // White chicken
            g.fill(ax + 5, ay + 4, ax + 16, ay + 10, 0xFFFFFFFF);
            g.fill(ax + 14, ay, ax + 19, ay + 6, 0xFFFFFFFF);
            g.fill(ax + 19, ay + 2, ax + 22, ay + 4, 0xFFE8B428); // beak
            g.fill(ax + 18, ay + 4, ax + 20, ay + 6, 0xFFD83838); // wattle
            g.fill(ax + 9, ay + 10, ax + 11, ay + 12, 0xFFE8B428);
        }

        // Hovering cyan robotic drone on right side
        int bob = (int) Math.round(Math.sin(anim * 0.35F) * 2.0);
        int dx = x + 54;
        int dy = y + 8 + bob;
        g.fill(dx - 2, dy - 2, dx + 12, dy - 1, LVMachineViewHelperSC.STEEL_HI); // rotor bar
        g.fill(dx, dy, dx + 10, dy + 7, LVMachineViewHelperSC.STEEL_MID);
        g.fill(dx + 2, dy + 2, dx + 8, dy + 5, 0xFF0A202E);
        g.fill(dx + 3, dy + 3, dx + 7, dy + 4, running ? 0xFF66FFE0 : 0xFF3A6A78);

        // Live green scan / shearing beam from drone toward animal
        if (running) {
            drawLine(g, dx, dy + 4, ax + 20, ay + 4, 0xAA5AE66E);
            drawLine(g, dx, dy + 5, ax + 18, ay + 8, 0x665AE66E);
            int p = ((int) (anim * 1.1F)) % 4;
            g.fill(ax + 24 + p, ay + 8 - p, ax + 26 + p, ay + 10 - p, 0xFFFFFFFF);
        }
    }

    private static void drawLine(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        if (steps <= 0) {
            g.fill(x0, y0, x0 + 1, y0 + 1, col);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int px = x0 + (x1 - x0) * i / steps;
            int py = y0 + (y1 - y0) * i / steps;
            g.fill(px, py, px + 1, py + 1, col);
        }
    }

    private static String formatOff(int v) {
        return v > 0 ? "+" + v : Integer.toString(v);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labels(
                g,
                font,
                Component.translatableWithFallback("sc.gui.upgrades", "Улучшения"),
                playerInventoryTitle
        );
        int upgStart = menu.slots.size() - 40;
        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, upgStart, 4);
        if (!upg[0].isEmpty()) {
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (hoveredSlot != null) {
            renderTooltip(g, mouseX, mouseY);
            return;
        }
        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }
        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal(String.format(Locale.ROOT, "%,d / %,d EU", menu.value(0), menu.value(1))),
                    mouseX,
                    mouseY
            );
            return;
        }
        if (kind() == FarmKind.AUTOFARM && GuiBigSC.isOver(WATER_X, WATER_Y, WATER_W, WATER_H, mx, my)) {
            FluidStack water = menu.fluidAt(0).copy();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Бак воды полива").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(String.format(Locale.ROOT, "%,d / %,d mB", water.getAmount(), WATER_CAP)));
            if (!water.isEmpty()) {
                lines.add(Component.literal("Shift + ЛКМ — очистить бак").withStyle(ChatFormatting.DARK_GRAY));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        if (!rotation3D().dragging() && over3D(mx, my)) {
            int zoneSide = halfSize() * 2 + 1;
            String label = switch (kind()) {
                case AUTOFARM -> "3D-макет поля (" + zoneSide + "x" + zoneSide + ")";
                case TREEFARM -> "3D-макет лесофермы (" + zoneSide + "x" + zoneSide + ")";
                case LIVESTOCK -> "3D — " + LIVE_MODES[Math.clamp(mode(), 0, 3)];
            };
            Gui3DShowcaseSC.tooltip3D(g, font, mouseX, mouseY, label);
            return;
        }
        for (Btn b : buttons) {
            if (b.hit(mx, my)) {
                g.renderTooltip(font, Component.literal(b.tip), mouseX, mouseY);
                return;
            }
        }
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;
        if (over3D(rx, ry) && rotation3D().click(button)) {
            return true;
        }
        if (button == 0) {
            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y, 10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        SCMenuLayout.BTN_REDSTONE, (int) ((menu.value(3) + 1) % 3));
                return true;
            }
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }
            if (kind() == FarmKind.AUTOFARM && hasShiftDown()
                    && GuiBigSC.isOver(WATER_X, WATER_Y, WATER_W, WATER_H, rx, ry)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                        Phase5MenusSC.BTN_CLEAR_WATER, 0);
                return true;
            }
            for (Btn b : buttons) {
                if (b.hit(rx, ry)) {
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), b.id, b.arg);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return rotation3D().drag(button, dragX, dragY)
                || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return rotation3D().release(button)
                || super.mouseReleased(mouseX, mouseY, button);
    }
}
