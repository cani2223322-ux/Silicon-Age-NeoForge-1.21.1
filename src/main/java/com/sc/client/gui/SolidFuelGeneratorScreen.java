package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.SolidFuelGeneratorMenu;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

public class SolidFuelGeneratorScreen
        extends AbstractContainerScreen<SolidFuelGeneratorMenu> {

    private static final int BURN_COLOR = 0xFFFF8C1E;

    private static final int FUEL_SLOT = 0;
    private static final int UPGRADE_START = 1;
    private static final int UPGRADE_COUNT = 4;

    private static final int DATA_X = 51;
    private static final int RIGHT_PADDING = 6;

    private final GuiPowerSC powerWidget;

    public SolidFuelGeneratorScreen(
            SolidFuelGeneratorMenu menu,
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
                return Tier.LV;
            }

            @Override
            @Nullable
            public Tier lineTier() {
                return null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return true;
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
        final int x = leftPos;
        final int y = topPos;

        final int screenX = x + SCMenuLayout.SCREEN_X;
        final int screenY = y + SCMenuLayout.SCREEN_Y;
        final int screenRight = screenX + SCMenuLayout.SCREEN_W;
        final int screenBottom = screenY + SCMenuLayout.SCREEN_H;

        final long energy = menu.getSyncedEnergy();
        final long capacity = menu.getSyncedMaxEnergy();
        final long output = menu.getSyncedLastOutputEu();

        final int remaining = menu.getSyncedBurnRemaining();
        final int total = menu.getSyncedBurnTotal();

        final float energyFrac =
                MachineScreenSupportSC.fraction(energy, capacity);

        final float fuelFrac =
                MachineScreenSupportSC.fraction(remaining, total);

        final boolean burning =
                menu.isSyncedPowerOn()
                && remaining > 0
                && total > 0;

        final float animTime =
                (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, UPGRADE_COUNT);

        GuiBigSC.titleBar(
                g,
                font,
                x,
                y,
                title,
                menu.getSyncedOutputTier()
        );

        GuiHoloSC.screen(
                g,
                screenX,
                screenY,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        GuiHoloSC.glint(
                g,
                screenX + 2,
                screenY + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        // SolidFuelGeneratorMenu fuel slot: (26, 56).
        final Slot fuelSlot = menu.getSlot(FUEL_SLOT);

        GuiHoloSC.slot(
                g,
                x + fuelSlot.x,
                y + fuelSlot.y,
                fuelSlot.hasItem() || burning
        );

        final int dataX = x + DATA_X;
        final int dataW = screenRight - RIGHT_PADDING - dataX;

        g.fill(
                dataX - 4,
                screenY + 5,
                dataX - 3,
                screenBottom - 5,
                0x803CAADC
        );

        final int sceneX = dataX;
        final int sceneY = screenY + 5;
        final int sceneW = dataW;

        final int energyY = screenBottom - 15;
        final int metricsY = energyY - 12;
        final int statusY = metricsY - 12;
        final int barY = statusY - 9;
        final int sceneH = barY - sceneY - 3;

        // Vanilla-style flame above the fuel slot.
        // Its bottom edge stays clear of the slot frame.
        final int flameX = x + fuelSlot.x + 1;
        final int flameY = y + fuelSlot.y - 19;

        if (sceneW > 0 && sceneH > 0) {
            GuiSceneSC.withGraphics(g, () -> {
                g.enableScissor(
                        sceneX,
                        sceneY,
                        sceneX + sceneW,
                        sceneY + sceneH
                );

                try {
                    GuiSceneSC.firebox(
                            sceneX,
                            sceneY,
                            sceneW,
                            sceneH,
                            animTime,
                            burning,
                            fuelFrac
                    );
                } finally {
                    g.disableScissor();
                }

                // Separate clipping region protects the fuel slot.
                g.enableScissor(
                        screenX + 3,
                        screenY + 3,
                        dataX - 5,
                        y + fuelSlot.y - 2
                );

                try {
                    GuiSceneSC.furnaceFlame(
                            flameX,
                            flameY,
                            fuelFrac
                    );
                } finally {
                    g.disableScissor();
                }
            });
        }

        GuiHoloSC.bar(
                g,
                dataX,
                barY,
                dataW,
                5,
                fuelFrac,
                20,
                BURN_COLOR
        );

        final String status;
        final int statusColor;

        if (!menu.isSyncedPowerOn()) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.off",
                    "Выключено"
            );
            statusColor = GuiHoloSC.IDLE;
        } else if (burning) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.burning",
                    "Горение"
            );
            statusColor = BURN_COLOR;
        } else if (capacity > 0L && energy >= capacity) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.full",
                    "Накопитель полон"
            );
            statusColor = GuiHoloSC.OK;
        } else if (!fuelSlot.hasItem()) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.no_fuel",
                    "Нет топлива"
            );
            statusColor = GuiHoloSC.WARN;
        } else {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.idle",
                    "Ожидание"
            );
            statusColor = GuiHoloSC.IDLE;
        }

        TextFitSC.drawPair(
                g,
                font,
                status,
                Math.round(fuelFrac * 100.0F) + "%",
                dataX,
                statusY,
                dataW,
                statusColor,
                burning ? BURN_COLOR : GuiHoloSC.IDLE
        );

        final int tierW = Math.min(52, dataW / 2);
        final int euW = dataW - tierW - 5;

        TextFitSC.drawPair(
                g,
                font,
                "EU/t",
                formatNumber(output),
                dataX,
                metricsY,
                euW,
                GuiHoloSC.LABEL,
                output > 0L ? GuiHoloSC.OK : GuiHoloSC.VALUE
        );

        TextFitSC.drawPair(
                g,
                font,
                MachineScreenSupportSC.tr(
                        "sc.gui.tier",
                        "Tier"
                ),
                menu.getSyncedOutputTier().name(),
                dataX + euW + 5,
                metricsY,
                tierW,
                GuiHoloSC.LABEL,
                GuiHoloSC.CYAN
        );

        TextFitSC.drawPair(
                g,
                font,
                "EU",
                formatNumber(energy)
                        + " / "
                        + formatNumber(capacity),
                dataX,
                energyY,
                dataW,
                GuiHoloSC.LABEL,
                GuiHoloSC.VALUE
        );

        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                energyFrac
        );

        powerWidget.drawButtons(
                g,
                x,
                y,
                mouseX,
                mouseY
        );

        powerWidget.drawGaugeOffOverlay(
                g,
                font,
                x,
                y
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
                Component.translatable("sc.gui.upgrades"),
                playerInventoryTitle
        );

        MachineScreenSupportSC.drawUpgradeSummary(
                g,
                font,
                menu,
                UPGRADE_START,
                UPGRADE_COUNT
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
                relMouseX,
                relMouseY
        );

        if (!powerTooltip.isEmpty()) {
            g.renderComponentTooltip(
                    font,
                    powerTooltip,
                    mouseX,
                    mouseY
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
            Component energyTooltip = Component.literal(
                    String.format(
                            Locale.ROOT,
                            "%,d / %,d EU",
                            menu.getSyncedEnergy(),
                            menu.getSyncedMaxEnergy()
                    )
            );

            g.renderTooltip(
                    font,
                    energyTooltip,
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

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
