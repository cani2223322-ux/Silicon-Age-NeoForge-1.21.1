package com.sc.client.gui;

import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public class GeneratorScreen extends ScaledContainerScreenSC<GeneratorMenu> {

    private static final int[] TANK_X = {16, 29, 181};
    private static final int TANK_Y = 40;
    private static final int TANK_W = 11;
    private static final int TANK_H = 38;

    private static final int TIER_X = 70;
    private static final int TIER_Y = 62;
    private static final int TIER_W = 73;
    private static final int TIER_H = 16;

    private static final int IGNITION_X = 69;
    private static final int IGNITION_Y = 52;
    private static final int IGNITION_W = 77;
    private static final int IGNITION_H = 5;

    private static final int IGNITION_COLOR = 0xFFFFAB45;
    private static final int ERROR_COLOR = 0xFFFF6262;
    private static final int BUTTON_BG = 0xFF102932;
    private static final int BUTTON_HOVER = 0xFF194451;
    private static final int BUTTON_EDGE = 0xFF52CBDD;

    private final GuiPowerSC powerWidget;
    private final GuiBigSC.ClearArmState clearArm = new GuiBigSC.ClearArmState();

    public GeneratorScreen(
            GeneratorMenu menu,
            Inventory playerInventory,
            Component title
    ) {
        super(menu, playerInventory, title);

        boolean wideReactor = menu.getSyncedGeneratorType() == GeneratorType.TOKAMAK_XV
                || menu.getSyncedGeneratorType() == GeneratorType.SINGULAR_REACTOR;
        imageWidth = wideReactor ? SCMenuLayout.QW : SCMenuLayout.W;
        imageHeight = wideReactor ? SCMenuLayout.QH : SCMenuLayout.H;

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
                return menu.getSyncedOutputTier();
            }

            @Override
            @Nullable
            public Tier lineTier() {
                // Overvoltage check applies while an ignition reactor is acting as an energy sink
                return menu.getSyncedGeneratorType().needsIgnition() && !menu.isSyncedIgnited()
                        ? menu.getSyncedLineTier()
                        : null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return !(menu.getSyncedGeneratorType().needsIgnition() && !menu.isSyncedIgnited());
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

        GeneratorType type = menu.getSyncedGeneratorType();
        if (type == GeneratorType.COMBUSTION) {
            CombustionGeneratorViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (SolarPanelViewSC.handles(type)) {
            SolarPanelViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (WaterWheelViewSC.handles(type)) {
            WaterWheelViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (TurbineGeneratorViewSC.handles(type)) {
            TurbineGeneratorViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (WindRtgGeneratorViewSC.handles(type)) {
            WindRtgGeneratorViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (HvGeneratorViewSC.handles(type)) {
            HvGeneratorViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (HighTierReactorViewSC.handles(type)) {
            HighTierReactorViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (TokamakViewSC.handles(type)) {
            TokamakViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (TokamakXvViewSC.handles(type)) {
            TokamakXvViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (SingularReactorViewSC.handles(type)) {
            SingularReactorViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();
        long output = menu.getSyncedLastOutputEu();

        GuiBigSC.window(g, x, y, true, 4);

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
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        drawReadout(
                g,
                x + 15,
                y + 28,
                "EU",
                formatNumber(energy) + " / " + formatNumber(capacity),
                184,
                GuiHoloSC.VALUE
        );

        GuiHoloSC.slot(g, x + 46, y + 40, menu.getSlot(0).hasItem());
        GuiHoloSC.slot(g, x + 46, y + 62, menu.getSlot(1).hasItem());
        GuiHoloSC.slot(g, x + 152, y + 62, menu.getSlot(2).hasItem());

        for (int i = 0; i < TANK_X.length; i++) {
            FluidStack fluid = menu.getSyncedTank(i);

            GuiTankGaugeSC.drawCompact(
                    g,
                    x + TANK_X[i],
                    y + TANK_Y,
                    TANK_W,
                    TANK_H,
                    fluid,
                    menu.getSyncedTankCapacity(),
                    fluid.isEmpty() && isUnusedTank(type, i)
            );
            if (!fluid.isEmpty()) {
                int bx = TANK_X[i];
                int by = TANK_Y + TANK_H + 2;
                GuiBigSC.drawClearButton(
                        g,
                        x + bx,
                        y + by,
                        clearArm.isArmed(i),
                        GuiBigSC.isOverClear(bx, by, mouseX - x, mouseY - y)
                );
            }
        }

        float animTime = (System.currentTimeMillis() % 1_000_000L) / 50.0F;
        boolean active = menu.isSyncedPowerOn() && (output > 0L || menu.isSyncedIgnited());
        net.minecraft.client.multiplayer.ClientLevel cl = net.minecraft.client.Minecraft.getInstance().level;
        boolean day = cl == null || cl.isDay();
        boolean rain = cl != null && cl.isRaining();
        float sunArc = cl != null ? (float) ((cl.getDayTime() % 24000L) / 12000.0) : 0.5F;
        int cap = menu.getSyncedTankCapacity();
        float fuelFrac = cap > 0 ? fraction(menu.getSyncedFuelTankA().getAmount(), cap) : (active ? 1.0F : 0.0F);
        float heatFrac = fraction(menu.getSyncedHeat(), 100L);
        float rampFrac = fraction(menu.getSyncedRamp(), 100L);

        if (type.needsIgnition()) {
            GeneratorSceneRendererSC.render(
                    g, type, x + 69, y + 38, 77, 28,
                    animTime, active, menu.isSyncedIgnited(), menu.isSyncedStructureValid(),
                    heatFrac, rampFrac, fuelFrac,
                    menu.getSlot(0).hasItem(), menu.getSlot(1).hasItem(),
                    day, rain, sunArc, 0xFF52E8D8
            );
            drawReactor(g, x, y, type);
        } else if (type == GeneratorType.CREATIVE) {
            GeneratorSceneRendererSC.render(
                    g, type, x + 69, y + 38, 77, 22,
                    animTime, active, false, true,
                    0.0F, 1.0F, 1.0F,
                    false, false, day, rain, sunArc, 0xFFE199FF
            );
            drawTierButton(
                    g,
                    x,
                    y,
                    mouseX - x,
                    mouseY - y
            );
        } else {
            GeneratorSceneRendererSC.render(
                    g, type, x + 69, y + 38, 77, 40,
                    animTime, active, false, true,
                    heatFrac, rampFrac, fuelFrac,
                    menu.getSlot(0).hasItem(), menu.getSlot(1).hasItem(),
                    day, rain, sunArc, 0xFF52E8D8
            );
        }

        drawReadout(
                g,
                x + 15,
                y + 83,
                "Output EU/t",
                formatNumber(output),
                type.isMultiblockReactor() ? 123 : 184,
                output > 0L ? GuiHoloSC.OK : GuiHoloSC.VALUE
        );

        if (type.isMultiblockReactor()) {
            drawStructureBadge(g, x + 143, y + 81);
        }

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
                fraction(energy, capacity)
        );

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawReactor(
            GuiGraphics g,
            int x,
            int y,
            GeneratorType type
    ) {
        boolean ignited = menu.isSyncedIgnited();

        float progress = ignited
                ? 1.0F
                : fraction(
                        menu.getSyncedIgnitionEu(),
                        type.ignitionThreshold()
                );

        int color = ignited ? GuiHoloSC.OK : IGNITION_COLOR;

        GuiHoloSC.bar(
                g,
                x + IGNITION_X,
                y + 68,
                IGNITION_W,
                IGNITION_H,
                progress,
                12,
                color
        );

        TextFitSC.drawPair(
                g,
                font,
                ignited ? "IGN ON" : ("IGN " + Math.round(progress * 100.0F) + "%"),
                "H:" + menu.getSyncedHeat() + " R:" + menu.getSyncedRamp(),
                x + 69,
                x + 146,
                y + 74,
                color,
                GuiHoloSC.VALUE
        );
    }

    private void drawStructureBadge(GuiGraphics g, int x, int y) {
        boolean valid = menu.isSyncedStructureValid();
        int color = valid ? GuiHoloSC.OK : ERROR_COLOR;
        String text = valid ? "OK" : "INVALID";

        g.fill(x, y, x + 56, y + 13, 0xB0102028);
        g.fill(x, y, x + 2, y + 13, color);

        g.drawString(
                font,
                text,
                x + 29 - font.width(text) / 2,
                y + 2,
                color,
                false
        );
    }

    private void drawTierButton(
            GuiGraphics g,
            int x,
            int y,
            double mouseX,
            double mouseY
    ) {
        boolean hovered = isOverTier(mouseX, mouseY);

        int bx = x + TIER_X;
        int by = y + TIER_Y;

        g.fill(bx, by, bx + TIER_W, by + TIER_H, BUTTON_EDGE);

        g.fill(
                bx + 1,
                by + 1,
                bx + TIER_W - 1,
                by + TIER_H - 1,
                hovered ? BUTTON_HOVER : BUTTON_BG
        );

        String text = "Tier " + menu.getSyncedCreativeTier().name() + " >";

        g.drawString(
                font,
                text,
                bx + (TIER_W - font.width(text)) / 2,
                by + (TIER_H - font.lineHeight) / 2,
                hovered ? 0xFFFFFFFF : GuiHoloSC.VALUE,
                false
        );
    }

    @Override
    protected void renderLabels(
            GuiGraphics g,
            int mouseX,
            int mouseY
    ) {
        if (menu.getSyncedGeneratorType() == GeneratorType.COMBUSTION) {
            CombustionGeneratorViewSC.renderLabels(g, font, menu, playerInventoryTitle);
            return;
        }
        if (SolarPanelViewSC.handles(menu.getSyncedGeneratorType())) {
            SolarPanelViewSC.renderLabels(g, font, menu, playerInventoryTitle);
            return;
        }
        if (WaterWheelViewSC.handles(menu.getSyncedGeneratorType())) {
            WaterWheelViewSC.renderLabels(g, font, menu, playerInventoryTitle);
            return;
        }
        if (TokamakXvViewSC.handles(menu.getSyncedGeneratorType())
                || SingularReactorViewSC.handles(menu.getSyncedGeneratorType())) {
            return;
        }
        if (menu.getSyncedGeneratorType() == GeneratorType.CREATIVE) {
            GuiBigSC.labels(g, font, null, playerInventoryTitle);
            return;
        }
        GuiBigSC.labels(
                g,
                font,
                Component.translatable("sc.gui.upgrades"),
                playerInventoryTitle
        );
        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, 3, 4);
        if (!upg[0].isEmpty()) {
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
        }
    }

    @Override
    protected void renderScaled(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.renderScaled(g, mouseX, mouseY, partialTick);

        renderTooltip(g, mouseX, mouseY);

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        GeneratorType type = menu.getSyncedGeneratorType();
        if (type == GeneratorType.COMBUSTION) {
            CombustionGeneratorViewSC.renderCustomTooltips(
                    g, font, menu, powerWidget, mouseX, mouseY, mx, my
            );
            return;
        }
        if (SolarPanelViewSC.handles(type)) {
            SolarPanelViewSC.renderCustomTooltips(
                    g, font, menu, powerWidget, mouseX, mouseY, mx, my
            );
            return;
        }
        if (WaterWheelViewSC.handles(type)) {
            WaterWheelViewSC.renderCustomTooltips(
                    g, font, menu, powerWidget, mouseX, mouseY, mx, my
            );
            return;
        }
        if (TurbineGeneratorViewSC.handles(type)) {
            TurbineGeneratorViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (WindRtgGeneratorViewSC.handles(type)) {
            WindRtgGeneratorViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (HvGeneratorViewSC.handles(type)) {
            HvGeneratorViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (HighTierReactorViewSC.handles(type)) {
            HighTierReactorViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (TokamakViewSC.handles(type)) {
            TokamakViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (TokamakXvViewSC.handles(type)) {
            TokamakXvViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        if (SingularReactorViewSC.handles(type)) {
            SingularReactorViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            );
            return;
        }
        int tank = hoveredTank(mx, my);

        if (tank >= 0) {
            renderTankTooltip(g, tank, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                mx,
                my
        )) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            formatNumber(menu.getSyncedEnergy())
                                    + " / "
                                    + formatNumber(menu.getSyncedMaxEnergy())
                                    + " EU"
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (type == GeneratorType.CREATIVE && isOverTier(mx, my)) {
            g.renderTooltip(
                    font,
                    Component.translatableWithFallback(
                            "gui.siliconage.generator.cycle_tier",
                            "ЛКМ — переключить уровень напряжения"
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (type.needsIgnition()
                && GuiBigSC.isOver(
                        IGNITION_X, 39, IGNITION_W, 19, mx, my
                )) {
            g.renderComponentTooltip(
                    font,
                    List.of(
                            Component.translatableWithFallback(
                                    "gui.siliconage.generator.ignition",
                                    "Энергия зажигания"
                            ),
                            Component.literal(
                                    formatNumber(menu.getSyncedIgnitionEu())
                                            + " / "
                                            + formatNumber(type.ignitionThreshold())
                                            + " EU"
                            ).withStyle(ChatFormatting.GOLD)
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (type.isMultiblockReactor()
                && GuiBigSC.isOver(143, 81, 56, 13, mx, my)) {
            boolean valid = menu.isSyncedStructureValid();

            g.renderTooltip(
                    font,
                    Component.translatableWithFallback(
                            valid
                                    ? "gui.siliconage.structure.valid"
                                    : "gui.siliconage.structure.invalid",
                            valid
                                    ? "Структура собрана правильно"
                                    : "Структура не завершена"
                    ).withStyle(
                            valid ? ChatFormatting.GREEN : ChatFormatting.RED
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        List<Component> tooltip = powerWidget.tooltip(mx, my);

        if (!tooltip.isEmpty()) {
            g.renderComponentTooltip(font, tooltip, mouseX, mouseY);
        }
    }

    private void renderTankTooltip(
            GuiGraphics g,
            int index,
            int mouseX,
            int mouseY
    ) {
        FluidStack fluid = menu.getSyncedTank(index);
        List<Component> lines = new ArrayList<>(4);

        lines.add(switch (index) {
            case 0 -> Component.translatableWithFallback(
                    "gui.siliconage.generator.tank_a",
                    "Топливный бак A"
            );
            case 1 -> Component.translatableWithFallback(
                    "gui.siliconage.generator.tank_b",
                    "Топливный бак B"
            );
            default -> Component.translatableWithFallback(
                    "gui.siliconage.generator.tank_output",
                    "Выходной бак"
            );
        });

        if (fluid.isEmpty()) {
            boolean unused = isUnusedTank(
                    menu.getSyncedGeneratorType(),
                    index
            );

            lines.add(Component.translatableWithFallback(
                    unused
                            ? "gui.siliconage.tank.unused"
                            : "gui.siliconage.tank.empty",
                    unused ? "Не используется" : "Пусто"
            ).withStyle(ChatFormatting.GRAY));
        } else {
            lines.add(fluid.getHoverName());
        }

        lines.add(Component.literal(
                formatNumber(fluid.getAmount())
                        + " / "
                        + formatNumber(menu.getSyncedTankCapacity())
                        + " mB"
        ).withStyle(ChatFormatting.AQUA));

        if (!fluid.isEmpty()) {
            lines.add(Component.translatableWithFallback(
                    "gui.siliconage.tank.clear",
                    "Shift + ЛКМ — очистить бак"
            ).withStyle(ChatFormatting.RED));
        }

        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    protected boolean onScaledMouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (menu.getSyncedGeneratorType() == GeneratorType.COMBUSTION) {
            if (CombustionGeneratorViewSC.mouseClicked(
                    menu, clearArm, mx, my, button, hasShiftDown(), this::sendButton
            )) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.onScaledMouseClicked(mouseX, mouseY, button);
        }

        GeneratorType clickType = menu.getSyncedGeneratorType();
        if (TokamakXvViewSC.handles(clickType)) {
            if (TokamakXvViewSC.mouseClicked(menu, mouseX, mouseY, button, leftPos, topPos)) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos + TokamakXvViewSC.powerShiftX(), topPos,
                    menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.onScaledMouseClicked(mouseX, mouseY, button);
        }
        if (SingularReactorViewSC.handles(clickType)) {
            if (SingularReactorViewSC.mouseClicked(menu, mouseX, mouseY, button, leftPos, topPos)) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos + SingularReactorViewSC.powerShiftX(), topPos,
                    menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.onScaledMouseClicked(mouseX, mouseY, button);
        }
        if (SolarPanelViewSC.handles(clickType)
                || WaterWheelViewSC.handles(clickType)
                || WindRtgGeneratorViewSC.handles(clickType)
                || TokamakViewSC.handles(clickType)) {
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.onScaledMouseClicked(mouseX, mouseY, button);
        }
        if (TurbineGeneratorViewSC.handles(clickType)
                || HvGeneratorViewSC.handles(clickType)
                || HighTierReactorViewSC.handles(clickType)) {
            boolean handled = false;
            if (TurbineGeneratorViewSC.handles(clickType)) {
                handled = TurbineGeneratorViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (HvGeneratorViewSC.handles(clickType)) {
                handled = HvGeneratorViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (HighTierReactorViewSC.handles(clickType)) {
                handled = HighTierReactorViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            }
            if (handled) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.onScaledMouseClicked(mouseX, mouseY, button);
        }

        if (button == 0) {
            for (int i = 0; i < TANK_X.length; i++) {
                if (!menu.getSyncedTank(i).isEmpty()
                        && GuiBigSC.isOverClear(TANK_X[i], TANK_Y + TANK_H + 2, mx, my)) {
                    if (clearArm.click(i)) {
                        sendButton(GeneratorMenu.BTN_CLEAR_TANK_BASE + i);
                    }
                    return true;
                }
            }

            int tank = hoveredTank(mx, my);

            if (tank >= 0) {
                if (hasShiftDown() && !menu.getSyncedTank(tank).isEmpty()) {
                    sendButton(GeneratorMenu.BTN_CLEAR_TANK_BASE + tank);
                }

                return true;
            }

            if (menu.getSyncedGeneratorType() == GeneratorType.CREATIVE
                    && isOverTier(mx, my)) {
                sendButton(GeneratorMenu.BTN_CREATIVE_TIER);
                return true;
            }
        }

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

        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    private void sendButton(int buttonId) {
        SCNetwork.sendButtonClick(
                menu.containerId,
                menu.getBlockPos(),
                buttonId,
                0
        );
    }

    private static int hoveredTank(double mx, double my) {
        for (int i = 0; i < TANK_X.length; i++) {
            if (GuiBigSC.isOver(
                    TANK_X[i], TANK_Y, TANK_W, TANK_H, mx, my
            )) {
                return i;
            }
        }

        return -1;
    }

    private static boolean isOverTier(double mx, double my) {
        return GuiBigSC.isOver(
                TIER_X, TIER_Y, TIER_W, TIER_H, mx, my
        );
    }

    private static boolean isUnusedTank(GeneratorType type, int index) {
        return switch (type.kind()) {
            case FLUID_FUEL -> index != 0;
            case DUAL_FLUID -> false;
            case FUSION, EXO, SINGULAR -> false;
            default -> true;
        };
    }

    private void drawReadout(
            GuiGraphics g,
            int x,
            int y,
            String label,
            String value,
            int width,
            int valueColor
    ) {
        g.drawString(font, label, x, y, GuiHoloSC.LABEL, false);

        int labelWidth = font.width(label) + 5;
        int available = width - labelWidth;

        if (available <= 0) {
            return;
        }

        int valueWidth = font.width(value);

        if (valueWidth <= available) {
            g.drawString(
                    font,
                    value,
                    x + width - valueWidth,
                    y,
                    valueColor,
                    false
            );
            return;
        }

        float scale = (float) available / Math.max(1, valueWidth);

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x + labelWidth,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, value, 0, 0, valueColor, false);
        } finally {
            g.pose().popPose();
        }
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

    private static String formatNumber(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }
}
