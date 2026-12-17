package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.Tier;
import com.sc.item.ItemUpgradeSC;
import com.sc.machine.UpgradeType;
import com.sc.menu.CrusherMenu;
import com.sc.menu.SCMenuLayout;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class CrusherScreen extends AbstractContainerScreen<CrusherMenu> {

    private static final int UPGRADE_START = 3;
    private static final int UPGRADE_COUNT = 4;

    private static final int DATA_X = 68;
    private static final int RIGHT_PADDING = 6;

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
        final int x = leftPos;
        final int y = topPos;

        final int screenX = x + SCMenuLayout.SCREEN_X;
        final int screenY = y + SCMenuLayout.SCREEN_Y;
        final int screenRight = screenX + SCMenuLayout.SCREEN_W;
        final int screenBottom = screenY + SCMenuLayout.SCREEN_H;

        final float progress = progressFraction();

        final boolean running =
                menu.isSyncedPowerOn()
                && menu.getSyncedTotalTicks() > 0
                && menu.getSyncedEuPerTick() > 0L;

        final float animTime =
                (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, UPGRADE_COUNT);

        GuiBigSC.titleBar(
                g,
                font,
                x,
                y,
                title,
                menu.getSyncedInputTier()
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

        // CrusherMenu:
        // input     (22, 34)
        // primary   (22, 86)
        // secondary (44, 86)
        for (int i = 0; i < UPGRADE_START; i++) {
            Slot slot = menu.getSlot(i);

            GuiHoloSC.slot(
                    g,
                    x + slot.x,
                    y + slot.y,
                    slot.hasItem()
            );
        }

        // Processing column ends at relative X=61,
        // including the secondary output frame.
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

        // Reserve space for the progress bar, two telemetry
        // rows and the existing overvoltage warning.
        final int warningY = screenBottom - 16;
        final int metricsY = warningY - 13;
        final int statusY = metricsY - 12;
        final int barY = statusY - 9;
        final int sceneH = barY - sceneY - 3;

        if (sceneW > 0 && sceneH > 0) {
            g.enableScissor(
                    sceneX,
                    sceneY,
                    sceneX + sceneW,
                    sceneY + sceneH
            );

            try {
                GuiSceneSC.withGraphics(g, () ->
                        GuiSceneSC.crusher(
                                sceneX,
                                sceneY,
                                sceneW,
                                sceneH,
                                animTime,
                                running,
                                progress
                        )
                );
            } finally {
                g.disableScissor();
            }
        }

        GuiHoloSC.bar(
                g,
                dataX,
                barY,
                dataW,
                5,
                progress,
                20,
                running ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM
        );

        final String status;

        if (!menu.isSyncedPowerOn()) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.off",
                    "Выключено"
            );
        } else if (running) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.crushing",
                    "Дробление"
            );
        } else if (menu.getSyncedTotalTicks() > 0
                && menu.getSyncedEnergy() <= 0L) {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.no_energy",
                    "Нет энергии"
            );
        } else {
            status = MachineScreenSupportSC.tr(
                    "sc.gui.status.idle",
                    "Ожидание"
            );
        }

        TextFitSC.drawPair(
                g,
                font,
                status,
                Math.round(progress * 100.0F) + "%",
                dataX,
                statusY,
                dataW,
                running ? GuiHoloSC.OK : GuiHoloSC.IDLE,
                GuiHoloSC.CYAN
        );

        final int tierW = Math.min(51, dataW / 2);
        final int euW = dataW - tierW - 5;

        TextFitSC.drawPair(
                g,
                font,
                "EU/t",
                Long.toString(menu.getSyncedEuPerTick()),
                dataX,
                metricsY,
                euW,
                GuiHoloSC.LABEL,
                GuiHoloSC.VALUE
        );

        TextFitSC.drawPair(
                g,
                font,
                MachineScreenSupportSC.tr(
                        "sc.gui.tier",
                        "Tier"
                ),
                menu.getSyncedInputTier().name(),
                dataX + euW + 5,
                metricsY,
                tierW,
                GuiHoloSC.LABEL,
                GuiHoloSC.CYAN
        );

        powerWidget.drawOvervoltageWarning(
                g,
                font,
                dataX,
                warningY,
                dataW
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

    private float progressFraction() {
        return MachineScreenSupportSC.fraction(
                menu.getSyncedProgress(),
                menu.getSyncedTotalTicks()
        );
    }

    private float energyFraction() {
        return MachineScreenSupportSC.fraction(
                menu.getSyncedEnergy(),
                menu.getSyncedMaxEnergy()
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

        // renderLabels already uses container-relative coordinates.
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
                                    Math.round(
                                            energyFraction() * 100.0F
                                    ) + "%"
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

/**
 * Shared client-side helpers for machine screens.
 * Package-private to keep the replacement limited to two files.
 */
final class MachineScreenSupportSC {

    private MachineScreenSupportSC() {
    }

    static String tr(String key, String fallback) {
        return Component.translatableWithFallback(
                key,
                fallback
        ).getString();
    }

    static float fraction(long value, long maximum) {
        if (maximum <= 0L || value <= 0L) {
            return 0.0F;
        }

        if (value >= maximum) {
            return 1.0F;
        }

        return (float) ((double) value / maximum);
    }

    static void drawUpgradeSummary(
            GuiGraphics g,
            Font font,
            AbstractContainerMenu menu,
            int firstSlot,
            int slotCount
    ) {
        int speed = 0;
        int eu = 0;
        int ejector = 0;
        int puller = 0;
        int transformer = 0;

        int end = Math.min(
                firstSlot + slotCount,
                menu.slots.size()
        );

        for (int i = firstSlot; i < end; i++) {
            ItemStack stack = menu.slots.get(i).getItem();

            if (stack.isEmpty()) {
                continue;
            }

            UpgradeType type = ItemUpgradeSC.typeOf(stack);

            if (type == null) {
                continue;
            }

            int count = stack.getCount();

            String name = type.name()
                    .toUpperCase(Locale.ROOT);

            switch (name) {
                case "SPEED",
                     "SPEED_UPGRADE",
                     "OVERCLOCKER",
                     "OVERCLOCK",
                     "OVERCLOCKER_UPGRADE" -> speed += count;

                case "EU",
                     "ENERGY",
                     "ENERGY_STORAGE",
                     "ENERGY_STORAGE_UPGRADE",
                     "STORAGE",
                     "EU_STORAGE",
                     "ENERGY_CAPACITY",
                     "EFFICIENCY" -> eu += count;

                case "EJECTOR",
                     "EJECTOR_UPGRADE",
                     "ITEM_EJECTOR",
                     "AUTO_EJECTOR" -> ejector += count;

                case "PULLER",
                     "PULLER_UPGRADE",
                     "ITEM_PULLER",
                     "AUTO_PULLER" -> puller += count;

                case "TRANSFORMER",
                     "TRANSFORMER_UPGRADE",
                     "VOLTAGE",
                     "TIER" -> transformer += count;

                default -> {
                    // Ignore unrelated upgrade types.
                }
            }
        }

        String line1 =
                tr("sc.gui.upgrade.speed.short", "Скор.")
                        + " " + speed
                        + "  EU " + eu;

        String line2 =
                tr("sc.gui.upgrade.ejector.short", "Вых.")
                        + " " + ejector
                        + "  "
                        + tr("sc.gui.upgrade.puller.short", "Вх.")
                        + " " + puller
                        + "  TR " + transformer;

        // GuiBigSC owns UPG_TEXT_X, UPG_TEXT_W and vertical alignment.
        GuiBigSC.drawUpgradeSummary(
                g,
                font,
                line1,
                line2
        );
    }
}
