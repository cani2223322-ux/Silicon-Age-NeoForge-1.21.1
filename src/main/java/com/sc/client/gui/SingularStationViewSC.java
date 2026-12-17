package com.sc.client.gui;

import com.sc.energy.Tier;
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
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * № 94. Сингулярная станция обслуживания.
 * Вариант 5. Компактный арсенал SV.
 * Подготовлено по предоставленным исходникам без запуска компиляции.
 */
public class SingularStationViewSC
        extends AbstractContainerScreen<Phase7MenusSC.SingularStationMenu> {

    private static final int CYAN = 0xFF78EAFF;
    private static final int VIOLET = 0xFFC5A1FF;
    private static final int WHITE = 0xFFF1EDFF;
    private static final int GREEN = 0xFF83FFAF;
    private static final int GOLD = 0xFFFFCF72;
    private static final int RED = 0xFFFF8199;
    private static final int DIM = 0xFF62798B;
    private static final int FRAME = 0xFF425278;
    private static final int DARK = 0xFF090F20;

    private static final int CARD_X = 54, CARD_W = 80;
    private static final int BAR_Y = 59, BAR_H = 13;
    private static final int BUTTON_H = 12;
    private static final int TANK_Y = 26, TANK_W = 16, TANK_H = 70;
    private static final int TANK_CAPACITY = 32_000;
    private static final int VIEW_X = 55, VIEW_Y = 25, VIEW_W = 34, VIEW_H = 32;

    private static final int[] TANK_X = {138, 155, 172, 189};
    private static final String[] GAS_LABELS = {"СМ", "He", "D2", "Kr"};
    private static final String[] GAS_NAMES = {
            "Сингулярная материя", "Гелий", "Дейтерий", "Криптон"
    };

    private record Action(int y, int id, String label, String tip, int color, boolean busy) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(CARD_X, y, CARD_W, BUTTON_H, mx, my);
        }
    }

    private static final Action[] ACTIONS = {
            new Action(74, Phase7MenusSC.BTN_CONVERT, "[Экзо -> Синг.]",
                    "Преобразовать экзоброню в сингулярную броню", CYAN, false),
            new Action(87, Phase7MenusSC.BTN_MODERNISE, "[Модернизация]",
                    "Модернизировать снаряжение", VIOLET, false),
            new Action(100, Phase7MenusSC.BTN_CANCEL, "[Отмена 50%]",
                    "Отменить процесс с возвратом 50% ресурсов", RED, true)
    };

    private final GuiPowerSC powerWidget;
    private final Gui3DShowcaseSC.Rotation arsenal3D =
            new Gui3DShowcaseSC.Rotation(30F, 12F, 1.05F, -32F, 32F);

    private boolean overArsenal(double mx, double my) {
        return GuiBigSC.isOver(VIEW_X, VIEW_Y, VIEW_W, VIEW_H, mx, my);
    }

    public SingularStationViewSC(Phase7MenusSC.SingularStationMenu menu,
                                 Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0L; }
            @Override public int getRedstoneMode() {
                return (int) Math.clamp(menu.value(3), 0L, 2L);
            }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.isSyncedAcceptsAnyVoltage(); }
        });
    }

    private boolean busy() { return menu.value(6) > 0L; }
    private boolean resonance() { return menu.value(8) != 0L; }
    private int stabilisers() { return (int) Math.clamp(menu.value(7), 0L, 4L); }

    private float progress() {
        return LVMachineViewHelperSC.fraction(menu.value(4), menu.value(5));
    }

    private static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value).replace(',', ' ');
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        double mx = mouseX - x, my = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.SV);
        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);

        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            drawEquipment(g);
            drawArsenal(g, anim);
            drawProgress(g, anim);
            drawTanks(g);
            for (Action action : ACTIONS) {
                drawAction(g, action, mx, my);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private void drawEquipment(GuiGraphics g) {
        TextFitSC.drawCentered(g, font, "Броня", 30, 21, 38, CYAN);
        TextFitSC.drawCentered(g, font, "Компон.", 30, 65, 38, VIOLET);
        for (int i = 0; i < 8; i++) {
            Slot slot = menu.getSlot(i);
            GuiHoloSC.slot(g, slot.x, slot.y, slot.hasItem());
        }
        g.fill(51, 25, 52, 110, 0xFF243E55);
        g.fill(136, 25, 137, 110, 0xFF243E55);
    }

    private void drawArsenal(GuiGraphics g, float anim) {
        g.fill(CARD_X, 24, CARD_X + CARD_W, 58, FRAME);
        g.fillGradient(55, 25, 133, 57, 0xFF1E1838, DARK);

        var stack = menu.getSlot(0).getItem();
        g.pose().pushPose();
        try {
            g.pose().translate(-leftPos, -topPos, 0);
            int vx = leftPos + VIEW_X, vy = topPos + VIEW_Y;
            Gui3DShowcaseSC.renderSingularShowcase3D(
                    g, vx, vy, VIEW_W, VIEW_H,
                    arsenal3D.yaw(), arsenal3D.pitch(), anim,
                    busy() || resonance(), stack
            );
        } finally {
            g.pose().popPose();
        }

        TextFitSC.drawCentered(g, font, "Арсенал SV", 111, 27, 41, WHITE);
        int n = stabilisers();
        drawPill(g, 37, "Стаб " + n + "/4", n >= 4 ? GREEN : GOLD,
                n >= 4 ? 0xFF10372E : 0xFF382D1C);
        drawPill(g, 47, resonance() ? "Рез. ВКЛ" : "Рез. НЕТ",
                resonance() ? GREEN : RED, resonance() ? 0xFF10372E : 0xFF391C30);
    }

    private void drawPill(GuiGraphics g, int y, String label, int color, int bg) {
        g.fill(90, y, 132, y + 9, bg);
        g.fill(90, y + 1, 92, y + 8, color);
        TextFitSC.drawCentered(g, font, label, 112, y + 1, 38, color);
    }

    private static void drawSingularity(GuiGraphics g, int cx, int cy,
                                        float anim, boolean active) {
        float phase = anim * (active ? 0.18F : 0.055F);
        int glow = active ? 0x558E50FF : 0x334F397C;
        int rim = active ? 0xFFC5A0FF : 0xFF8271A9;

        g.fill(cx - 4, cy - 3, cx + 5, cy + 4, glow);
        g.fill(cx - 3, cy - 4, cx + 4, cy + 5, glow);
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10.0 + phase;
            int dx = (int) Math.round(Math.cos(a) * 5.0);
            int dy = (int) Math.round(Math.sin(a) * 2.4 - dx * 0.32);
            int color = i % 10 == 0 ? WHITE : rim;
            g.fill(cx + dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFF6D3AB5);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF110A25);
        g.fill(cx - 1, cy - 2, cx + 2, cy - 1, active ? WHITE : VIOLET);
        g.fill(cx - 2, cy - 1, cx - 1, cy + 1, VIOLET);
    }

    private void drawProgress(GuiGraphics g, float anim) {
        float f = progress();
        int width = Math.round((CARD_W - 2) * f);
        g.fill(CARD_X, BAR_Y, CARD_X + CARD_W, BAR_Y + BAR_H, busy() ? VIOLET : FRAME);
        g.fill(55, 60, 133, 71, DARK);
        if (busy() && width > 0) {
            g.fillGradient(55, 60, 55 + width, 71, 0xFF6939AB, 0xFF166B88);
            g.fill(55, 60, 55 + width, 61, VIOLET);
            g.fill(55, 70, 55 + width, 71, CYAN);
            int shine = (int) (anim * 1.4F) % (width + 4);
            if (shine < width) {
                g.fill(55 + shine, 61, 55 + Math.min(width, shine + 2), 70, 0x33FFFFFF);
            }
        }
        TextFitSC.drawCentered(g, font, "Прогресс " + (int) (f * 100) + "%",
                94, 62, 76, busy() ? WHITE : GuiHoloSC.LABEL);
    }

    private void drawAction(GuiGraphics g, Action a, double mx, double my) {
        boolean enabled = busy() == a.busy();
        boolean hot = enabled && a.hit(mx, my);
        int border = !enabled ? 0xFF29394B : hot ? WHITE : a.color();
        int bg = !enabled ? 0xFF0D1721 : hot ? 0xFF303055 : 0xFF121D32;
        g.fill(CARD_X, a.y(), CARD_X + CARD_W, a.y() + BUTTON_H, border);
        g.fill(CARD_X + 1, a.y() + 1, CARD_X + CARD_W - 1, a.y() + BUTTON_H - 1, bg);
        TextFitSC.drawCentered(g, font, a.label(), 94, a.y() + 2, CARD_W - 4,
                !enabled ? DIM : hot ? WHITE : a.color());
    }

    private void drawTanks(GuiGraphics g) {
        for (int i = 0; i < TANK_X.length; i++) {
            int x = TANK_X[i];
            FluidStack fluid = menu.fluidAt(i).copy();
            GuiTankGaugeSC.drawCompact(g, x, TANK_Y, TANK_W, TANK_H,
                    fluid, TANK_CAPACITY, false);
            TextFitSC.drawCentered(g, font, GAS_LABELS[i], x + TANK_W / 2, 100, TANK_W,
                    i == 0 ? VIOLET : CYAN);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labels(g, font, Component.translatableWithFallback(
                "sc.gui.upgrades", "Улучшения"), playerInventoryTitle);
        String[] lines = MachineSceneRendererSC.upgradeSummaryLines(menu, 8, 4);
        if (!lines[0].isEmpty()) {
            GuiBigSC.drawUpgradeSummary(g, font, lines[0], lines[1]);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        if (hoveredSlot != null) {
            renderTooltip(g, mouseX, mouseY);
            return;
        }
        double mx = mouseX - leftPos, my = mouseY - topPos;
        if (!arsenal3D.dragging() && overArsenal(mx, my)) {
            var stack = menu.getSlot(0).getItem();
            Gui3DShowcaseSC.tooltip3D(g, font, mouseX, mouseY,
                    stack.isEmpty() ? "3D — Арсенал SV" : "3D — " + stack.getHoverName().getString());
            return;
        }
        List<Component> lines = new ArrayList<>(powerWidget.tooltip(mx, my));
        if (lines.isEmpty() && GuiBigSC.isOver(SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            lines.add(Component.literal("Энергия").withStyle(ChatFormatting.AQUA));
            lines.add(Component.literal(number(menu.value(0)) + " / " + number(menu.value(1)) + " EU"));
            lines.add(Component.literal("Вход: SV").withStyle(ChatFormatting.GRAY));
        }
        for (int i = 0; i < TANK_X.length && lines.isEmpty(); i++) {
            if (!GuiBigSC.isOver(TANK_X[i], TANK_Y, TANK_W, 84, mx, my)) continue;
            FluidStack fluid = menu.fluidAt(i).copy();
            lines.add(Component.literal(GAS_NAMES[i]).withStyle(ChatFormatting.AQUA));
            lines.add(fluid.isEmpty() ? Component.literal("Пусто").withStyle(ChatFormatting.GRAY)
                    : fluid.getHoverName());
            lines.add(Component.literal(number(fluid.getAmount()) + " mB / 32 000 mB"));
        }
        if (lines.isEmpty() && GuiBigSC.isOver(90, 37, 42, 9, mx, my)) {
            lines.add(Component.literal("Стабилизаторы рядом: " + stabilisers() + " из 4"));
        } else if (lines.isEmpty() && GuiBigSC.isOver(90, 47, 42, 9, mx, my)) {
            lines.add(Component.literal(resonance() ? "Резонанс реактора активен" : "Нет резонанса реактора"));
        } else if (lines.isEmpty() && GuiBigSC.isOver(CARD_X, BAR_Y, CARD_W, BAR_H, mx, my)) {
            lines.add(Component.literal("Прогресс: " + number(menu.value(4)) + " / "
                    + number(menu.value(5)) + " тактов"));
        }
        for (Action a : ACTIONS) {
            if (!lines.isEmpty() || !a.hit(mx, my)) continue;
            lines.add(Component.literal(a.tip()));
            if (busy() != a.busy()) {
                lines.add(Component.literal(busy() ? "Дождитесь завершения процесса"
                        : "Нет активного процесса").withStyle(ChatFormatting.GRAY));
            }
        }
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    private void send(int id) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, 0);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overArsenal(mouseX - leftPos, mouseY - topPos) && arsenal3D.click(button)) {
            return true;
        }
        if (button == 0) {
            double mx = mouseX - leftPos, my = mouseY - topPos;
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }
            for (Action a : ACTIONS) {
                if (!a.hit(mx, my)) continue;
                if (busy() == a.busy()) send(a.id());
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return arsenal3D.drag(button, dx, dy)
                || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return arsenal3D.release(button)
                || super.mouseReleased(mx, my, button);
    }
}
