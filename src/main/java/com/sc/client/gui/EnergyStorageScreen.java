package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.Tier;
import com.sc.menu.EnergyStorageMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

public class EnergyStorageScreen
        extends AbstractContainerScreen<EnergyStorageMenu> {

    private static final int UPGRADE_SLOTS = 4;

    private static final int SLOT_X = 26;
    private static final int CHARGE_Y = 38;
    private static final int DISCHARGE_Y = 62;

    private static final int SCENE_X = 50;
    private static final int SCENE_Y = 29;
    private static final int SCENE_W = 54;
    private static final int SCENE_H = 49;

    private static final int DATA_X = 109;
    private static final int DATA_RIGHT = 199;

    private final GuiPowerSC powerWidget;

    public EnergyStorageScreen(
            EnergyStorageMenu menu,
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
                return null;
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

        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long flow = menu.getSyncedFlowPerTick();

        Tier inputTier = menu.getSyncedInputTier();
        Tier outputTier = menu.getSyncedOutputTier();

        boolean powered = menu.isSyncedPowerOn();

        float fillFrac = fraction(energy, capacity);
        float animTime = (Util.getMillis() % 3_600_000L) / 50.0F;

        int tierTint = tierColor(outputTier);
        int flowSign = Long.compare(flow, 0L);
        int flowColor = flowColor(flow);

        GuiBigSC.window(g, x, y, true, UPGRADE_SLOTS);

        GuiBigSC.titleBar(
                g,
                font,
                x,
                y,
                title,
                outputTier
        );

        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        // Isolate the animated cell from both item slots and telemetry.
        int sx = x + SCENE_X;
        int sy = y + SCENE_Y;
        int sw = SCENE_W;
        int sh = SCENE_H;

        g.enableScissor(sx, sy, sx + sw, sy + sh);

        try {
            GuiSceneSC.withGraphics(
                    g,
                    () -> GuiSceneSC.storageCell(
                            sx,
                            sy,
                            sw,
                            sh,
                            animTime,
                            fillFrac,
                            tierTint,
                            flowSign
                    )
            );
        } finally {
            g.disableScissor();
        }

        // Preserve the original menu slot origins.
        GuiHoloSC.slot(
                g,
                x + SLOT_X,
                y + CHARGE_Y,
                powered && menu.getSlot(0).hasItem()
        );

        GuiHoloSC.slot(
                g,
                x + SLOT_X,
                y + DISCHARGE_Y,
                powered && menu.getSlot(1).hasItem()
        );

        // Thin etched divider between the cell and its readouts.
        g.fill(
                x + 106, y + 30,
                x + 107, y + 77,
                0xFF254654
        );

        TextFitSC.drawPair(
                g,
                font,
                "In / Out",
                inputTier.name() + " / " + outputTier.name(),
                x + DATA_X,
                x + DATA_RIGHT,
                y + 30,
                GuiHoloSC.LABEL,
                tierTint
        );

        TextFitSC.drawPair(
                g,
                font,
                "Flow",
                formatFlow(flow),
                x + DATA_X,
                x + DATA_RIGHT,
                y + 43,
                GuiHoloSC.LABEL,
                flowColor
        );

        TextFitSC.drawPair(
                g,
                font,
                "Charge",
                formatPercent(fillFrac),
                x + DATA_X,
                x + DATA_RIGHT,
                y + 56,
                GuiHoloSC.LABEL,
                GuiHoloSC.VALUE
        );

        GuiHoloSC.bar(
                g,
                x + DATA_X,
                y + 69,
                DATA_RIGHT - DATA_X,
                6,
                fillFrac,
                16,
                GuiHoloSC.CYAN_MID
        );

        TextFitSC.drawPair(
                g,
                font,
                "EU",
                formatNumber(energy) + " / " + formatNumber(capacity),
                x + 15,
                x + DATA_RIGHT,
                y + 83,
                GuiHoloSC.LABEL,
                GuiHoloSC.VALUE
        );

        GuiHoloSC.glint(
                g,
                x + SCMenuLayout.SCREEN_X + 2,
                y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4,
                SCMenuLayout.SCREEN_H - 4
        );

        GuiEnergyGaugeSC.draw(
                g,
                x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                fillFrac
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

        int installed = 0;

        for (var slot : menu.slots) {
            if (slot.y == SCMenuLayout.UPG_Y
                    && slot.x >= SCMenuLayout.UPG_X
                    && slot.x < SCMenuLayout.UPG_X + UPGRADE_SLOTS * 18
                    && (slot.x - SCMenuLayout.UPG_X) % 18 == 0
                    && slot.hasItem()) {
                installed++;
            }
        }

        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                installed + " / " + UPGRADE_SLOTS,
                formatCompact(menu.getSyncedMaxEnergy()) + " EU"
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

        renderTooltip(g, mouseX, mouseY);

        double relMouseX = mouseX - leftPos;
        double relMouseY = mouseY - topPos;

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                relMouseX,
                relMouseY
        ) || GuiBigSC.isOver(
                SCENE_X,
                SCENE_Y,
                SCENE_W,
                SCENE_H,
                relMouseX,
                relMouseY
        )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.literal(
                                    formatNumber(menu.getSyncedEnergy())
                                            + " / "
                                            + formatNumber(menu.getSyncedMaxEnergy())
                                            + " EU"
                            ),
                            Component.literal(
                                    "Flow: "
                                            + formatFlow(menu.getSyncedFlowPerTick())
                            )
                    ),
                    mouseX,
                    mouseY
            );

            return;
        }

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
        }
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

    private static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }

        if (value >= maximum) {
            return 1.0F;
        }

        return (float) ((double) value / maximum);
    }

    private static int flowColor(long flow) {
        if (flow > 0L) {
            return GuiHoloSC.OK;
        }

        if (flow < 0L) {
            return GuiHoloSC.WARN;
        }

        return GuiHoloSC.IDLE;
    }

    private static int tierColor(Tier tier) {
        return switch (tier) {
            case LV -> 0xFF91E6A1;
            case MV -> 0xFF78D9FF;
            case HV -> 0xFFFFDD72;
            case EV -> 0xFFFFA45C;
            case IV -> 0xFFFF7979;
            case QV -> 0xFFE199FF;
            case XV -> 0xFFB3A0FF;
            case SV -> 0xFFFFF2FF;
        };
    }

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    private static String formatFlow(long value) {
        return (value > 0L ? "+" : "")
                + formatNumber(value)
                + " EU/t";
    }

    private static String formatPercent(float fraction) {
        return String.format(
                Locale.ROOT,
                "%.1f%%",
                fraction * 100.0F
        );
    }

    private static String formatCompact(long value) {
        if (value < 1_000L) {
            return Long.toString(value);
        }

        double scaled = value;
        String suffix = "";

        for (String unit : new String[]{"k", "M", "G", "T", "P", "E"}) {
            scaled /= 1_000.0D;
            suffix = unit;

            if (scaled < 999.95D) {
                break;
            }
        }

        return String.format(
                Locale.ROOT,
                "%.1f%s",
                scaled,
                suffix
        );
    }
}
