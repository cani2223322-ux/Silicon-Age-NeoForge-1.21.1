package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class GuiPowerSC {

    public interface PowerView {

        boolean isPowerOn();

        int getRedstoneMode();

        Tier inputTier();

        @Nullable
        Tier lineTier();

        boolean acceptsAnyVoltage();

        default boolean hasRedstoneControl() {
            return true;
        }

        default boolean isLineTooStrong() {
            Tier l = lineTier();
            return !acceptsAnyVoltage()
                    && l != null
                    && inputTier().excessTiersOf(l) > 0;
        }
    }

    private static final long ARM_DURATION_MS = 1500L;

    private static final int POWER_X = SCMenuLayout.GAUGE_X;
    private static final int POWER_Y = SCMenuLayout.GAUGE_Y;
    private static final int POWER_W = SCMenuLayout.POWER_W;
    private static final int BUTTON_H = SCMenuLayout.POWER_BTN_H;

    private static final int REDSTONE_X = POWER_X + 16;
    private static final int REDSTONE_W = 10;

    private static final int GREEN = 0xFF5AE66E;
    private static final int RED = 0xFFE63C3C;
    private static final int OFF_RED = 0xFFC44242;
    private static final int GREY = 0xFFB0BDC7;
    private static final int AMBER = 0xFFFFC34D;

    private final PowerView view;
    private final boolean hasRedstone;

    private long armedUntil;
    private @Nullable Tier armedLine;
    private @Nullable Tier armedInput;
    private @Nullable BlockPos armedPos;
    private int armedContainerId = -1;

    public GuiPowerSC(PowerView view) {
        this(view, view.hasRedstoneControl());
    }

    public GuiPowerSC(PowerView view, boolean hasRedstone) {
        this.view = Objects.requireNonNull(view, "view");
        this.hasRedstone = hasRedstone;
    }

    private int powerButtonWidth() {
        return hasRedstone ? POWER_W : SCMenuLayout.GAUGE_W;
    }

    public void drawButtons(
            GuiGraphics g,
            int leftPos,
            int topPos,
            double mouseX,
            double mouseY
    ) {
        int px = leftPos + POWER_X;
        int py = topPos + POWER_Y;
        int pw = powerButtonWidth();

        boolean powerHover = GuiBigSC.isOver(
                px, py, pw, BUTTON_H, mouseX, mouseY
        );

        boolean on = view.isPowerOn();
        boolean danger = !on && view.isLineTooStrong();
        boolean armed = isArmed();

        drawButton(g, px, py, pw, powerHover, armed);
        int powerCol = on ? GREEN : (danger ? RED : (hasRedstone ? OFF_RED : GREY));
        drawPowerIcon(g, px, py, pw, powerCol);

        if (hasRedstone) {
            int rx = leftPos + REDSTONE_X;
            boolean redstoneHover = GuiBigSC.isOver(
                    rx, py, REDSTONE_W, BUTTON_H, mouseX, mouseY
            );
            drawButton(g, rx, py, REDSTONE_W, redstoneHover, false);
            drawRedstoneIcon(g, rx, py, view.getRedstoneMode());
        }

        if (armed) {
            long remaining = Math.max(0L, armedUntil - Util.getMillis());
            int width = (int) (remaining * (pw - 2) / ARM_DURATION_MS);

            if (width > 0) {
                g.fill(
                        px + 1, py + BUTTON_H - 1,
                        px + 1 + width, py + BUTTON_H,
                        AMBER
                );
            }
        }
    }

    public void drawGaugeOffOverlay(
            GuiGraphics g,
            Font font,
            int leftPos,
            int topPos
    ) {
        if (view.isPowerOn()) {
            return;
        }

        int x = leftPos + SCMenuLayout.GAUGE_X;
        int y = topPos + SCMenuLayout.POWER_GAUGE_Y;
        int w = SCMenuLayout.GAUGE_W;
        int h = SCMenuLayout.POWER_GAUGE_H;

        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x990B121A);

        Component text = Component.literal("OFF");
        float scale = Math.min(
                0.85F,
                (w - 4.0F) / Math.max(1, font.width(text))
        );

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + w / 2.0F,
                    y + h / 2.0F,
                    0.0F
            );
            g.pose().scale(scale, scale, 1.0F);

            g.drawString(
                    font,
                    text,
                    -font.width(text) / 2,
                    -font.lineHeight / 2,
                    view.isLineTooStrong() ? RED : GREY,
                    false
            );
        } finally {
            g.pose().popPose();
        }

        // Automatically show 1.7.10 overvoltage warning plaque when switched off beside a stronger line.
        if (view.isLineTooStrong()) {
            drawOvervoltageWarning(
                    g,
                    font,
                    leftPos + SCMenuLayout.SCREEN_X + 3,
                    topPos + SCMenuLayout.SCREEN_Y + 31,
                    SCMenuLayout.SCREEN_W - 6
            );
        }
    }

    public void drawOvervoltageWarning(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w
    ) {
        if (w < 20 || view.isPowerOn() || !view.isLineTooStrong()) {
            return;
        }

        Tier line = view.lineTier();
        if (line == null) {
            return;
        }

        Tier in = view.inputTier();
        boolean armed = isArmed();
        int borderCol = armed ? AMBER : 0xFFFF8C1E;
        int ph = 31;

        g.pose().pushPose();
        try {
            // Render cleanly above machine scenes, slots, and 3D viewports.
            g.pose().translate(0.0F, 0.0F, 260.0F);
            g.fill(x, y, x + w, y + ph, 0xF03A160A);
            g.fill(x, y, x + w, y + 1, borderCol);
            g.fill(x, y + ph - 1, x + w, y + ph, borderCol);
            g.fill(x, y, x + 2, y + ph, armed ? AMBER : RED);
            g.fill(x + w - 1, y, x + w, y + ph, borderCol);

            // Warning [!] icon badge
            g.fill(x + 4, y + 4, x + 13, y + 13, borderCol);
            g.drawString(font, "!", x + 7, y + 5, 0xFF281200, false);

            String line1 = "Сеть " + line.name() + " (" + line.getVoltage() + " EU) — взорвётся!";
            String line2 = "Допустимый вход: " + in.name() + " (" + in.getVoltage() + " EU)";
            String line3 = armed
                    ? "Нажмите ещё раз для включения!"
                    : "Включение: двойной клик за 1.5 с";

            TextFitSC.draw(g, font, line1, x + 16, y + 3, w - 19, 0xFFFFD068);
            TextFitSC.draw(g, font, line2, x + 16, y + 12, w - 19, 0xFFFFB270);
            TextFitSC.draw(g, font, line3, x + 5, y + 21, w - 9, armed ? 0xFFFFFF88 : 0xFFE8CEB4);
        } finally {
            g.pose().popPose();
        }
    }

    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button,
            int leftPos,
            int topPos,
            int containerId,
            BlockPos pos
    ) {
        if (button != 0) {
            return false;
        }

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (GuiBigSC.isOver(
                POWER_X, POWER_Y, powerButtonWidth(), BUTTON_H, mx, my
        )) {
            if (!view.isPowerOn() && view.isLineTooStrong()) {
                if (!isArmed()
                        || armedContainerId != containerId
                        || !pos.equals(armedPos)) {
                    armedUntil = Util.getMillis() + ARM_DURATION_MS;
                    armedLine = view.lineTier();
                    armedInput = view.inputTier();
                    armedPos = pos.immutable();
                    armedContainerId = containerId;
                    return true;
                }
            }

            disarm();

            SCNetwork.sendButtonClick(
                    containerId,
                    pos,
                    SCMenuLayout.BTN_POWER,
                    0
            );

            return true;
        }

        if (hasRedstone && GuiBigSC.isOver(
                REDSTONE_X, POWER_Y, REDSTONE_W, BUTTON_H, mx, my
        )) {
            disarm();

            SCNetwork.sendButtonClick(
                    containerId,
                    pos,
                    SCMenuLayout.BTN_REDSTONE,
                    0
            );

            return true;
        }

        disarm();
        return false;
    }

    public List<Component> tooltip(double relMouseX, double relMouseY) {
        if (GuiBigSC.isOver(
                POWER_X, POWER_Y, powerButtonWidth(), BUTTON_H,
                relMouseX, relMouseY
        )) {
            List<Component> lines = new ArrayList<>();
            boolean on = view.isPowerOn();

            lines.add(
                    on
                            ? Component.translatableWithFallback(
                                    "gui.siliconage.power.on",
                                    "Питание включено"
                            ).withStyle(ChatFormatting.GREEN)
                            : Component.translatableWithFallback(
                                    "gui.siliconage.power.off",
                                    "Питание выключено"
                            ).withStyle(ChatFormatting.GRAY)
            );

            if (view.acceptsAnyVoltage()) {
                lines.add(Component.translatableWithFallback(
                        "gui.siliconage.power.any_voltage",
                        "Принимает любое напряжение"
                ).withStyle(ChatFormatting.AQUA));
            } else {
                Tier input = view.inputTier();

                lines.add(Component.translatableWithFallback(
                        "gui.siliconage.power.input",
                        "Допустимое напряжение: %s (%s EU)",
                        input.name(),
                        input.getVoltage()
                ).withStyle(ChatFormatting.GRAY));
            }

            Tier line = view.lineTier();

            if (line != null) {
                lines.add(Component.translatableWithFallback(
                        "gui.siliconage.power.line",
                        "Напряжение сети: %s (%s EU)",
                        line.name(),
                        line.getVoltage()
                ).withStyle(
                        view.isLineTooStrong()
                                ? ChatFormatting.RED
                                : ChatFormatting.GRAY
                ));
            }

            if (view.isLineTooStrong()) {
                lines.add(Component.translatableWithFallback(
                        "gui.siliconage.power.danger",
                        "Опасность перенапряжения!"
                ).withStyle(ChatFormatting.RED, ChatFormatting.BOLD));

                if (!on) {
                    lines.add(
                            isArmed()
                                    ? Component.translatableWithFallback(
                                            "gui.siliconage.power.confirm",
                                            "Нажмите ещё раз для включения!"
                                    ).withStyle(ChatFormatting.GOLD)
                                    : Component.translatableWithFallback(
                                            "gui.siliconage.power.double_click",
                                            "Для включения нажмите дважды за 1,5 с"
                                    ).withStyle(ChatFormatting.YELLOW)
                    );
                }
            }

            return List.copyOf(lines);
        }

        if (hasRedstone && GuiBigSC.isOver(
                REDSTONE_X, POWER_Y, REDSTONE_W, BUTTON_H,
                relMouseX, relMouseY
        )) {
            Component mode = switch (view.getRedstoneMode()) {
                case 1 -> Component.translatableWithFallback(
                        "gui.siliconage.redstone.high",
                        "Работает при наличии сигнала"
                ).withStyle(ChatFormatting.RED);

                case 2 -> Component.translatableWithFallback(
                        "gui.siliconage.redstone.low",
                        "Работает при отсутствии сигнала"
                ).withStyle(ChatFormatting.GRAY);

                case 3 -> Component.translatableWithFallback(
                        "gui.siliconage.redstone.flip_mode",
                        "Меняет режим (Пониж. / Повыш.) по сигналу"
                ).withStyle(ChatFormatting.AQUA);

                default -> Component.translatableWithFallback(
                        "gui.siliconage.redstone.ignore",
                        "Игнорирует сигнал"
                ).withStyle(ChatFormatting.WHITE);
            };

            return List.of(
                    Component.translatableWithFallback(
                            "gui.siliconage.redstone.title",
                            "Управление красным камнем"
                    ).withStyle(ChatFormatting.GOLD),
                    mode
            );
        }

        return List.of();
    }

    private boolean isArmed() {
        if (armedUntil == 0L) {
            return false;
        }

        if (Util.getMillis() >= armedUntil
                || view.isPowerOn()
                || !view.isLineTooStrong()
                || view.lineTier() != armedLine
                || view.inputTier() != armedInput) {
            disarm();
            return false;
        }

        return true;
    }

    private void disarm() {
        armedUntil = 0L;
        armedLine = null;
        armedInput = null;
        armedPos = null;
        armedContainerId = -1;
    }

    private static void drawButton(
            GuiGraphics g,
            int x,
            int y,
            int w,
            boolean hovered,
            boolean armed
    ) {
        // Variant 1 (Classic 1.7.10) beveled dark steel button housing.
        int border = armed
                ? AMBER
                : hovered ? 0xFF7AD8F5 : 0xFF1A2028;

        g.fill(x, y, x + w, y + BUTTON_H, border);
        g.fillGradient(
                x + 1, y + 1,
                x + w - 1, y + BUTTON_H - 1,
                hovered ? 0xFF4C5F70 : 0xFF3E4956,
                hovered ? 0xFF2D3C49 : 0xFF252D36
        );
        // Subtle pixel top-left highlight & bottom-right shadow bevel.
        g.fill(x + 1, y + 1, x + w - 1, y + 2, hovered ? 0xFF6B859C : 0xFF566373);
        g.fill(x + 1, y + BUTTON_H - 2, x + w - 1, y + BUTTON_H - 1, 0xFF1B2229);
    }

    private static void drawPowerIcon(
            GuiGraphics g,
            int x,
            int y,
            int btnW,
            int color
    ) {
        int ox = x + (btnW - 15) / 2;

        // Central vertical stroke.
        g.fill(ox + 7, y + 2, ox + 8, y + 6, color);

        // Broken circular outline.
        g.fill(ox + 5, y + 3, ox + 6, y + 4, color);
        g.fill(ox + 9, y + 3, ox + 10, y + 4, color);

        g.fill(ox + 4, y + 4, ox + 5, y + 7, color);
        g.fill(ox + 10, y + 4, ox + 11, y + 7, color);

        g.fill(ox + 5, y + 7, ox + 6, y + 8, color);
        g.fill(ox + 9, y + 7, ox + 10, y + 8, color);

        g.fill(ox + 6, y + 8, ox + 9, y + 9, color);
    }

    private static void drawRedstoneIcon(
            GuiGraphics g,
            int x,
            int y,
            int mode
    ) {
        if (mode == 3) {
            // Cyan/amber bi-directional flip icon for Transformer redstone mode inversion.
            g.fill(x + 2, y + 3, x + 7, y + 4, 0xFF5CE0FF);
            g.fill(x + 6, y + 2, x + 7, y + 3, 0xFF5CE0FF);
            g.fill(x + 6, y + 4, x + 7, y + 5, 0xFF5CE0FF);
            g.fill(x + 3, y + 7, x + 8, y + 8, 0xFFFFC34D);
            g.fill(x + 3, y + 6, x + 4, y + 7, 0xFFFFC34D);
            g.fill(x + 3, y + 8, x + 4, y + 9, 0xFFFFC34D);
            return;
        }
        if (mode != 1 && mode != 2) {
            g.fill(x + 2, y + 5, x + 8, y + 6, GREY);
            return;
        }

        boolean lit = mode == 1;

        // Torch handle.
        g.fill(x + 4, y + 5, x + 6, y + 9, 0xFF926039);
        g.fill(x + 4, y + 5, x + 5, y + 8, 0xFFD4A56C);

        // Torch head.
        g.fill(
                x + 3, y + 3, x + 7, y + 6,
                lit ? 0xFFFF3434 : 0xFF702E30
        );

        g.fill(
                x + 4, y + 2, x + 6, y + 4,
                lit ? 0xFFFFA05C : 0xFF994548
        );

        if (lit) {
            g.fill(x + 4, y + 3, x + 6, y + 4, 0xFFFFE09A);
            g.fill(x + 2, y + 2, x + 3, y + 3, RED);
            g.fill(x + 7, y + 2, x + 8, y + 3, RED);
        }
    }
}
