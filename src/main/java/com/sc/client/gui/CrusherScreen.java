package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.CrusherMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

public class CrusherScreen extends AbstractContainerScreen<CrusherMenu> {

    private static final int TELEMETRY_X = 84;
    private static final int TELEMETRY_W = 120;

    private static final Component PROGRESS_LABEL =
            Component.translatableWithFallback(
                    "gui.siliconage.crusher.progress", "Прогресс"
            );

    private static final Component EU_T_LABEL =
            Component.translatableWithFallback(
                    "gui.siliconage.crusher.eu_per_tick", "EU/t"
            );

    private static final Component INPUT_TIER_LABEL =
            Component.translatableWithFallback(
                    "gui.siliconage.crusher.input_tier", "Вход"
            );

    private final GuiPowerSC powerWidget;

    public CrusherScreen(
            CrusherMenu menu,
            Inventory playerInventory,
            Component title
    ) {
        super(menu, playerInventory, title);

        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;

        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override
            public boolean isPowerOn() {
                return menu.isSyncedPowerOn();
            }

            @Override
            public int getRedstoneMode() {
                return menu.getSyncedRedstoneMode();
            }

            @Override
            public Tier inputTier() {
                return menu.getSyncedInputTier();
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return menu.getSyncedLineTier();
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return menu.isSyncedAcceptsAnyVoltage();
            }
        });
    }

    @Override
    protected void renderBg(
            GuiGraphics g,
            float partialTick,
            int mouseX,
            int mouseY
    ) {
        int x = leftPos;
        int y = topPos;

        GuiBigSC.window(g, x, y, true, 4);

        GuiBigSC.titleBar(
                g, font, x, y, title, menu.getSyncedInputTier()
        );

        int screenX = x + SCMenuLayout.SCREEN_X;
        int screenY = y + SCMenuLayout.SCREEN_Y;

        GuiHoloSC.screen(
                g,
                screenX,
                screenY,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        for (int i = 0; i < 3; i++) {
            Slot slot = menu.getSlot(i);

            GuiHoloSC.slot(
                    g,
                    x + slot.x,
                    y + slot.y,
                    slot.hasItem()
            );
        }

        float progressFrac = progressFraction();

        GuiHoloSC.bar(
                g,
                leftPos + 18,
                topPos + 63,
                56,
                6,
                progressFrac,
                12,
                GuiHoloSC.CYAN
        );

        // Separator between processing slots and telemetry.
        g.fill(
                x + 79, y + 29,
                x + 80, y + 107,
                0x803CAADC
        );

        drawTelemetryRow(
                g,
                32,
                PROGRESS_LABEL,
                Math.round(progressFrac * 100.0F) + "%",
                GuiHoloSC.CYAN
        );

        drawTelemetryRow(
                g,
                51,
                EU_T_LABEL,
                Long.toString(menu.getSyncedEuPerTick()),
                GuiHoloSC.VALUE
        );

        drawTelemetryRow(
                g,
                70,
                INPUT_TIER_LABEL,
                menu.getSyncedInputTier().name(),
                GuiHoloSC.CYAN
        );

        powerWidget.drawOvervoltageWarning(
                g, font, leftPos + 84, topPos + 92, 120
        );

        GuiHoloSC.glint(
                g,
                screenX + 2,
                screenY + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                energyFraction()
        );

        powerWidget.drawButtons(
                g, leftPos, topPos, mouseX, mouseY
        );

        powerWidget.drawGaugeOffOverlay(
                g, font, leftPos, topPos
        );
    }

    private void drawTelemetryRow(
            GuiGraphics g,
            int relativeY,
            Component label,
            String value,
            int valueColor
    ) {
        int x = leftPos + TELEMETRY_X;
        int y = topPos + relativeY;
        int right = x + TELEMETRY_W;
        int valueWidth = font.width(value);

        int labelWidth = Math.max(
                0, TELEMETRY_W - valueWidth - 5
        );

        if (labelWidth > 0) {
            g.drawString(
                    font,
                    Language.getInstance().getVisualOrder(
                            font.substrByWidth(label, labelWidth)
                    ),
                    x,
                    y,
                    GuiHoloSC.LABEL,
                    false
            );
        }

        if (valueWidth <= TELEMETRY_W) {
            g.drawString(
                    font,
                    value,
                    right - valueWidth,
                    y,
                    valueColor,
                    false
            );
        } else {
            float scale = (float) TELEMETRY_W / valueWidth;

            g.pose().pushPose();

            try {
                g.pose().translate(x, y, 0.0F);
                g.pose().scale(scale, scale, 1.0F);
                g.drawString(font, value, 0, 0, valueColor, false);
            } finally {
                g.pose().popPose();
            }
        }

        g.fill(
                x, y + 12,
                right, y + 13,
                0x40246E96
        );
    }

    private float progressFraction() {
        int total = menu.getSyncedTotalTicks();

        if (total <= 0) {
            return 0.0F;
        }

        return Math.clamp(
                (float) menu.getSyncedProgress() / total,
                0.0F,
                1.0F
        );
    }

    private float energyFraction() {
        long capacity = menu.getSyncedMaxEnergy();

        if (capacity <= 0L) {
            return 0.0F;
        }

        return (float) Math.clamp(
                (double) menu.getSyncedEnergy() / capacity,
                0.0D,
                1.0D
        );
    }

    @Override
    protected void renderLabels(
            GuiGraphics g,
            int mouseX,
            int mouseY
    ) {
        GuiBigSC.labels(
                g,
                font,
                Component.translatable("gui.siliconage.upgrades"),
                playerInventoryTitle
        );
    }

    @Override
    public void render(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.render(g, mouseX, mouseY, partialTick);

        double relMouseX = mouseX - leftPos;
        double relMouseY = mouseY - topPos;

        List<Component> powerTooltip = powerWidget.tooltip(
                relMouseX, relMouseY
        );

        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(
                    font, powerTooltip, mouseX, mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                relMouseX,
                relMouseY
        )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.translatableWithFallback(
                                    "gui.siliconage.energy",
                                    "Энергия"
                            ).withStyle(ChatFormatting.AQUA),

                            Component.literal(
                                    menu.getSyncedEnergy()
                                            + " / "
                                            + menu.getSyncedMaxEnergy()
                                            + " EU"
                            ).withStyle(ChatFormatting.WHITE),

                            Component.literal(
                                    Math.round(energyFraction() * 100.0F)
                                            + "%"
                            ).withStyle(ChatFormatting.GRAY)
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        if (powerWidget.mouseClicked(
                mouseX,
                mouseY,
                button,
                leftPos,
                topPos,
                menu.containerId,
                menu.getBlockPos()
        )) {
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }
}
