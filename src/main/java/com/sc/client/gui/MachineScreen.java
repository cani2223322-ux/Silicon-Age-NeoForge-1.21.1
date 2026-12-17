package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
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

public class MachineScreen extends AbstractContainerScreen<MachineMenu> {

    private static final int[] TANK_X = {14, 28, 138, 152};
    private static final int TANK_Y = 34;
    private static final int TANK_W = 12;
    private static final int TANK_H = 34;

    private static final int PROCESS_X = 64;
    private static final int PROCESS_W = 48;
    private static final int SCENE_Y = 24;
    private static final int SCENE_H = 30;
    private static final int PROGRESS_Y = 58;

    private static final int HEAT_Y = 74;

    // Assumes getHeat() uses the 0..100 scale.
    private static final int HEAT_MAX = 100;

    private static final int MODE_X = 64;
    private static final int MODE_Y = 82;
    private static final int MODE_W = 48;
    private static final int MODE_H = 12;

    private static final int PROGRESS_COLOR = 0xFF52E8D8;
    private static final int HEAT_COLOR = 0xFFFF9628;
    private static final int COOLING_COLOR = 0xFF78A0FF;
    private static final int MODE_BORDER = 0xFF398A98;
    private static final int MODE_BACKGROUND = 0xFF102C35;
    private static final int MODE_HOVER = 0xFF1B4955;

    private final GuiPowerSC powerWidget;
    private final GuiBigSC.ClearArmState clearArm = new GuiBigSC.ClearArmState();

    public MachineScreen(
            MachineMenu menu,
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
                return menu.acceptsSyncedAnyVoltage();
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

        MachineType type = menu.getSyncedMachineType();
        if (ElectricFurnaceViewSC.handles(type)) {
            ElectricFurnaceViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (RollingMachineViewSC.handles(type)) {
            RollingMachineViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (OreWasherViewSC.handles(type)) {
            OreWasherViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (KilnViewSC.handles(type)) {
            KilnViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (FluidCellFillerViewSC.handles(type)) {
            FluidCellFillerViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (BoilerViewSC.handles(type)) {
            BoilerViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (WaterPumpViewSC.handles(type)) {
            WaterPumpViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (DicingSawViewSC.handles(type)) {
            DicingSawViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (PlantationViewSC.handles(type)) {
            PlantationViewSC.renderBg(
                    g, font, menu, powerWidget, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (MvProcessingViewSC.handles(type)) {
            MvProcessingViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (MvChemWaferViewSC.handles(type)) {
            MvChemWaferViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (MvLithoViewSC.handles(type)) {
            MvLithoViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (MvAssemblyViewSC.handles(type)) {
            MvAssemblyViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (HvThermalLithoViewSC.handles(type)) {
            HvThermalLithoViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (HvChemicalViewSC.handles(type)) {
            HvChemicalViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }
        if (HighTierMachineViewSC.handles(type)) {
            HighTierMachineViewSC.renderBg(
                    g, font, menu, powerWidget, clearArm, title, x, y, mouseX, mouseY
            );
            return;
        }

        long energy = menu.getSyncedEnergy();
        long capacity = menu.getSyncedMaxEnergy();

        GuiBigSC.window(g, x, y, true, 4);

        GuiBigSC.titleBar(
                g, font, x, y, title, menu.getSyncedInputTier()
        );

        GuiHoloSC.screen(
                g,
                x + SCMenuLayout.SCREEN_X,
                y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W,
                SCMenuLayout.SCREEN_H
        );

        for (int i = 0; i < 3; i++) {
            int slotY = y + 34 + i * 18;

            GuiHoloSC.slot(
                    g, x + 44, slotY, menu.getSlot(i).hasItem()
            );

            GuiHoloSC.slot(
                    g, x + 116, slotY, menu.getSlot(i + 3).hasItem()
            );
        }

        GuiHoloSC.slot(
                g, x + 152, y + 70, menu.getSlot(6).hasItem()
        );

        drawTanks(g, x, y, mouseX - x, mouseY - y);
        drawProcess(g, x, y, type);

        if (type.isCompressor()) {
            drawMatter(
                    g,
                    x,
                    y,
                    mouseX - x,
                    mouseY - y
            );
        }

        drawCenteredFit(
                g,
                "EU/t",
                x + 172,
                y + 36,
                28,
                GuiHoloSC.LABEL
        );

        drawCenteredFit(
                g,
                formatNumber(menu.getSyncedEffectiveEuPerTick()),
                x + 171,
                y + 48,
                30,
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
                fraction(energy, capacity)
        );

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawTanks(GuiGraphics g, int x, int y, double mx, double my) {
        int capacity = menu.getSyncedTankCapacity();

        for (int i = 0; i < TANK_X.length; i++) {
            FluidStack fluid = menu.getSyncedFluid(i);
            GuiTankGaugeSC.drawCompact(
                    g,
                    x + TANK_X[i],
                    y + TANK_Y,
                    TANK_W,
                    TANK_H,
                    fluid,
                    capacity,
                    capacity <= 0
            );
            if (!fluid.isEmpty()) {
                int bx = TANK_X[i];
                int by = TANK_Y + TANK_H + 2;
                GuiBigSC.drawClearButton(
                        g,
                        x + bx,
                        y + by,
                        clearArm.isArmed(i),
                        GuiBigSC.isOverClear(bx, by, mx, my)
                );
            }
        }
    }

    private void drawProcess(
            GuiGraphics g,
            int x,
            int y,
            MachineType type
    ) {
        int progress = menu.getSyncedProgressTicks();
        int total = menu.getSyncedTotalTicks();
        float fraction = fraction(progress, total);
        boolean running = menu.isSyncedPowerOn() && progress > 0;
        float animTime = (System.currentTimeMillis() % 1_000_000L) / 50.0F;
        int cap = menu.getSyncedTankCapacity();
        float fluidLevel = cap > 0 ? fraction(menu.getSyncedFluid(0).getAmount(), cap) : 0.0F;
        float heatFrac = fraction(menu.getSyncedHeat(), HEAT_MAX);
        float matterFill = fraction(menu.getSyncedMatterMass(), 10000L);

        MachineSceneRendererSC.render(
                g,
                type,
                x + PROCESS_X,
                y + SCENE_Y,
                PROCESS_W,
                SCENE_H,
                animTime,
                running,
                fraction,
                heatFrac,
                fluidLevel,
                matterFill,
                menu.isSyncedLiquidMatterMode()
        );

        GuiHoloSC.bar(
                g,
                x + PROCESS_X,
                y + PROGRESS_Y,
                PROCESS_W,
                6,
                fraction,
                8,
                PROGRESS_COLOR
        );

        TextFitSC.drawCentered(
                g,
                font,
                Math.round(fraction * 100.0F) + "%",
                x + PROCESS_X + PROCESS_W / 2,
                y + PROGRESS_Y + 8,
                PROCESS_W,
                progress > 0 ? GuiHoloSC.OK : GuiHoloSC.IDLE
        );

        if (!hasHeat(type)) {
            return;
        }

        int heat = menu.getSyncedHeat();
        boolean cooling = menu.isSyncedCoolingDown();
        int color = cooling ? COOLING_COLOR : HEAT_COLOR;

        GuiHoloSC.bar(
                g,
                x + PROCESS_X,
                y + HEAT_Y,
                PROCESS_W,
                5,
                heatFrac,
                8,
                color
        );

        TextFitSC.drawCentered(
                g,
                font,
                cooling
                        ? Component.translatableWithFallback("gui.siliconage.cooling", "Охлаждение").getString()
                        : (heat + "%"),
                x + PROCESS_X + PROCESS_W / 2,
                y + HEAT_Y + 7,
                PROCESS_W,
                color
        );
    }

    private void drawMatter(
            GuiGraphics g,
            int x,
            int y,
            double mouseX,
            double mouseY
    ) {
        drawCenteredFit(
                g,
                formatNumber(menu.getSyncedMatterMass()),
                x + PROCESS_X,
                y + 73,
                PROCESS_W,
                GuiHoloSC.VALUE
        );

        boolean hovered = isOverMode(mouseX, mouseY);
        boolean liquid = menu.isSyncedLiquidMatterMode();

        int bx = x + MODE_X;
        int by = y + MODE_Y;

        g.fill(
                bx, by, bx + MODE_W, by + MODE_H,
                hovered ? PROGRESS_COLOR : MODE_BORDER
        );

        g.fill(
                bx + 1,
                by + 1,
                bx + MODE_W - 1,
                by + MODE_H - 1,
                hovered ? MODE_HOVER : MODE_BACKGROUND
        );

        Component label = liquid
                ? Component.translatableWithFallback(
                        "gui.siliconage.matter_liquid", "Liquid"
                )
                : Component.translatableWithFallback(
                        "gui.siliconage.matter_solid", "Solid"
                );

        drawCenteredFit(
                g,
                label.getString(),
                bx + 2,
                by + 2,
                MODE_W - 4,
                liquid ? COOLING_COLOR : GuiHoloSC.VALUE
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
                Component.translatableWithFallback("sc.gui.upgrades", "Улучшения"),
                playerInventoryTitle
        );
        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, 7, 4);
        if (!upg[0].isEmpty()) {
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
        }
    }

    @Override
    public void render(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            float partialTick
    ) {
        super.render(g, mouseX, mouseY, partialTick);

        MachineType viewType = menu.getSyncedMachineType();
        if (ElectricFurnaceViewSC.handles(viewType)) {
            if (!ElectricFurnaceViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (RollingMachineViewSC.handles(viewType)) {
            if (!RollingMachineViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (OreWasherViewSC.handles(viewType)) {
            if (!OreWasherViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (KilnViewSC.handles(viewType)) {
            if (!KilnViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (FluidCellFillerViewSC.handles(viewType)) {
            if (!FluidCellFillerViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (BoilerViewSC.handles(viewType)) {
            if (!BoilerViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (WaterPumpViewSC.handles(viewType)) {
            if (!WaterPumpViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (DicingSawViewSC.handles(viewType)) {
            if (!DicingSawViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (PlantationViewSC.handles(viewType)) {
            if (!PlantationViewSC.renderTooltip(
                    g, font, menu, powerWidget, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (MvProcessingViewSC.handles(viewType)) {
            if (!MvProcessingViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (MvChemWaferViewSC.handles(viewType)) {
            if (!MvChemWaferViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (MvLithoViewSC.handles(viewType)) {
            if (!MvLithoViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (MvAssemblyViewSC.handles(viewType)) {
            if (!MvAssemblyViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (HvThermalLithoViewSC.handles(viewType)) {
            if (!HvThermalLithoViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (HvChemicalViewSC.handles(viewType)) {
            if (!HvChemicalViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }
        if (HighTierMachineViewSC.handles(viewType)) {
            if (!HighTierMachineViewSC.renderTooltip(
                    g, font, menu, powerWidget, clearArm, hoveredSlot,
                    leftPos, topPos, mouseX, mouseY
            )) {
                renderTooltip(g, mouseX, mouseY);
            }
            return;
        }

        renderTooltip(g, mouseX, mouseY);

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        int tank = tankAt(mx, my);

        if (tank >= 0) {
            drawTankTooltip(g, tank, mouseX, mouseY);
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
                    Component.literal(String.format(
                            Locale.ROOT,
                            "%,d / %,d EU",
                            menu.getSyncedEnergy(),
                            menu.getSyncedMaxEnergy()
                    )),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(
                PROCESS_X, 34, PROCESS_W, 18, mx, my
        )) {
            g.renderTooltip(
                    font,
                    Component.literal(String.format(
                            Locale.ROOT,
                            "%,d / %,d t",
                            menu.getSyncedProgressTicks(),
                            menu.getSyncedTotalTicks()
                    )),
                    mouseX,
                    mouseY
            );
            return;
        }

        MachineType type = menu.getSyncedMachineType();

        if (hasHeat(type)
                && GuiBigSC.isOver(
                        PROCESS_X, 55, PROCESS_W, 16, mx, my
                )) {
            Component heat = Component.translatableWithFallback(
                    "gui.siliconage.heat",
                    "Нагрев"
            ).append(" " + menu.getSyncedHeat() + "%");

            g.renderTooltip(font, heat, mouseX, mouseY);
            return;
        }

        if (type.isCompressor() && isOverMode(mx, my)) {
            g.renderTooltip(
                    font,
                    Component.translatableWithFallback(
                            "gui.siliconage.toggle_matter_mode",
                            "Переключить режим материи"
                    ),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (type.isCompressor()
                && GuiBigSC.isOver(
                        PROCESS_X, 54, PROCESS_W, 19, mx, my
                )) {
            g.renderTooltip(
                    font,
                    Component.translatableWithFallback(
                            "gui.siliconage.matter_mass",
                            "Масса"
                    ).append(" " + formatNumber(menu.getSyncedMatterMass())),
                    mouseX,
                    mouseY
            );
            return;
        }

        if (GuiBigSC.isOver(171, 34, 30, 25, mx, my)) {
            g.renderTooltip(
                    font,
                    Component.literal(
                            formatNumber(menu.getSyncedEffectiveEuPerTick())
                                    + " EU/t"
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

    private void drawTankTooltip(
            GuiGraphics g,
            int index,
            int mouseX,
            int mouseY
    ) {
        FluidStack fluid = menu.getSyncedFluid(index);
        int capacity = menu.getSyncedTankCapacity();

        List<Component> lines = new ArrayList<>(4);

        Component direction = index < 2
                ? Component.translatableWithFallback(
                        "gui.siliconage.tank_input", "Вход"
                )
                : Component.translatableWithFallback(
                        "gui.siliconage.tank_output", "Выход"
                );

        lines.add(direction.copy()
                .append(index % 2 == 0 ? " A" : " B")
                .withStyle(ChatFormatting.AQUA));

        lines.add(fluid.isEmpty()
                ? Component.translatableWithFallback(
                        "gui.siliconage.tank_empty", "Пусто"
                ).withStyle(ChatFormatting.GRAY)
                : fluid.getHoverName());

        lines.add(Component.literal(String.format(
                Locale.ROOT,
                "%,d / %,d mB",
                fluid.getAmount(),
                capacity
        )));

        if (!fluid.isEmpty()) {
            lines.add(Component.translatableWithFallback(
                    "gui.siliconage.tank_clear_hint",
                    "Shift + ЛКМ — очистить бак"
            ).withStyle(ChatFormatting.RED));
        }

        g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(
            double mouseX,
            double mouseY,
            int button
    ) {
        MachineType clickType = menu.getSyncedMachineType();
        if (ElectricFurnaceViewSC.handles(clickType)) {
            if (ElectricFurnaceViewSC.mouseClicked(
                    menu, mouseX, mouseY, button, leftPos, topPos
            )) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (RollingMachineViewSC.handles(clickType) || KilnViewSC.handles(clickType)) {
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }
        if (OreWasherViewSC.handles(clickType)
                || FluidCellFillerViewSC.handles(clickType)
                || BoilerViewSC.handles(clickType)
                || WaterPumpViewSC.handles(clickType)
                || DicingSawViewSC.handles(clickType)
                || PlantationViewSC.handles(clickType)
                || MvProcessingViewSC.handles(clickType)
                || MvChemWaferViewSC.handles(clickType)
                || MvLithoViewSC.handles(clickType)
                || MvAssemblyViewSC.handles(clickType)
                || HvThermalLithoViewSC.handles(clickType)
                || HvChemicalViewSC.handles(clickType)
                || HighTierMachineViewSC.handles(clickType)) {
            boolean handled = false;
            if (OreWasherViewSC.handles(clickType)) {
                handled = OreWasherViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (FluidCellFillerViewSC.handles(clickType)) {
                handled = FluidCellFillerViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (BoilerViewSC.handles(clickType)) {
                handled = BoilerViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (WaterPumpViewSC.handles(clickType)) {
                handled = WaterPumpViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (DicingSawViewSC.handles(clickType)) {
                handled = DicingSawViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (PlantationViewSC.handles(clickType)) {
                handled = PlantationViewSC.mouseClicked(menu, mouseX, mouseY, button, leftPos, topPos);
            } else if (MvProcessingViewSC.handles(clickType)) {
                handled = MvProcessingViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (MvChemWaferViewSC.handles(clickType)) {
                handled = MvChemWaferViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (MvLithoViewSC.handles(clickType)) {
                handled = MvLithoViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (MvAssemblyViewSC.handles(clickType)) {
                handled = MvAssemblyViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (HvThermalLithoViewSC.handles(clickType)) {
                handled = HvThermalLithoViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (HvChemicalViewSC.handles(clickType)) {
                handled = HvChemicalViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            } else if (HighTierMachineViewSC.handles(clickType)) {
                handled = HighTierMachineViewSC.mouseClicked(menu, clearArm, mouseX, mouseY, button, leftPos, topPos, hasShiftDown());
            }
            if (handled) {
                return true;
            }
            if (powerWidget.mouseClicked(
                    mouseX, mouseY, button, leftPos, topPos, menu.containerId, menu.getBlockPos()
            )) {
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;

        if (button == 0) {
            for (int i = 0; i < TANK_X.length; i++) {
                if (!menu.getSyncedFluid(i).isEmpty()
                        && GuiBigSC.isOverClear(TANK_X[i], TANK_Y + TANK_H + 2, mx, my)) {
                    if (clearArm.click(i)) {
                        sendButton(MachineMenu.BTN_CLEAR_TANK_BASE + i);
                    }
                    return true;
                }
            }

            int tank = tankAt(mx, my);

            if (tank >= 0 && hasShiftDown()) {
                if (!menu.getSyncedFluid(tank).isEmpty()) {
                    sendButton(MachineMenu.BTN_CLEAR_TANK_BASE + tank);
                }

                return true;
            }

            if (menu.getSyncedMachineType().isCompressor()
                    && isOverMode(mx, my)) {
                sendButton(MachineMenu.BTN_TOGGLE_MATTER_MODE);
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

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void sendButton(int buttonId) {
        SCNetwork.sendButtonClick(
                menu.containerId,
                menu.getBlockPos(),
                buttonId,
                0
        );
    }

    private static int tankAt(double mouseX, double mouseY) {
        for (int i = 0; i < TANK_X.length; i++) {
            if (GuiBigSC.isOver(
                    TANK_X[i],
                    TANK_Y,
                    TANK_W,
                    TANK_H,
                    mouseX,
                    mouseY
            )) {
                return i;
            }
        }

        return -1;
    }

    private static boolean isOverMode(double mouseX, double mouseY) {
        return GuiBigSC.isOver(
                MODE_X, MODE_Y, MODE_W, MODE_H, mouseX, mouseY
        );
    }

    private static boolean hasHeat(MachineType type) {
        return type.isHeatCapable()
                || type == MachineType.INDUCTION_FURNACE;
    }

    private void drawCenteredFit(
            GuiGraphics g,
            String text,
            int x,
            int y,
            int width,
            int color
    ) {
        int textWidth = font.width(text);

        if (textWidth <= 0 || width <= 0) {
            return;
        }

        if (textWidth <= width) {
            g.drawString(
                    font,
                    text,
                    x + (width - textWidth) / 2,
                    y,
                    color,
                    false
            );
            return;
        }

        float scale = (float) width / textWidth;

        g.pose().pushPose();

        try {
            g.pose().translate(
                    x,
                    y + font.lineHeight * (1.0F - scale) / 2.0F,
                    0.0F
            );

            g.pose().scale(scale, scale, 1.0F);
            g.drawString(font, text, 0, 0, color, false);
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
