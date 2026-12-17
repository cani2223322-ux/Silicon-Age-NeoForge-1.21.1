package com.sc.client.gui;

import com.sc.client.scene.GuiSceneSC;
import com.sc.energy.Tier;
import com.sc.menu.FactoryMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.fluids.FluidStack;

public final class FactoryScreen extends AbstractContainerScreen<FactoryMenu> {

    private static final int SX = SCMenuLayout.SCREEN_X;
    private static final int SY = SCMenuLayout.SCREEN_Y;
    private static final int SW = SCMenuLayout.SCREEN_W;
    private static final int SH = SCMenuLayout.SCREEN_H;

    private static final int STAGE_X = 68;
    private static final int STAGE_Y = 74;
    private static final int STAGE_W = 64;
    private static final int STAGE_H = 14;

    private static final int FLUID_X = 68;
    private static final int FLUID_Y = 55;
    private static final int FLUID_W = 64;
    private static final int FLUID_H = 7;

    private static final int SCENE_X = 10;
    private static final int SCENE_Y = 24;
    private static final int SCENE_W = 48;
    private static final int SCENE_H = 27;

    private static final int INFO_X = 61;
    private static final int INFO_Y = 24;
    private static final int INFO_W = 144;

    private static final int MACHINE_SLOT_COUNT = 20;
    private static final int UPGRADE_START = 20;
    private static final int UPGRADE_COUNT = 4;

    private static final int COLOR_TITLE = 0xFFEAF8FF;
    private static final int COLOR_MUTED = 0xFF779BAE;
    private static final int COLOR_TRACK = 0xFF102634;
    private static final int COLOR_DIVIDER = 0xFF245064;

    private static final int[] FLUID_COLORS = {
            0xFF42C9FF, 0xFF65E6A0,
            0xFFFFB450, 0xFFCB85FF,
            0xFFFF7474, 0xFF68E5DD,
            0xFFDBE66A, 0xFF96AAFF
    };

    private final GuiPowerSC power;

    public FactoryScreen(
            FactoryMenu menu,
            Inventory inventory,
            Component title
    ) {
        super(menu, inventory, title);

        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;

        power = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override
            public boolean isPowerOn() {
                return menu.isPowerOn();
            }

            @Override
            public int getRedstoneMode() {
                return menu.getRedstoneMode();
            }

            @Override
            public Tier inputTier() {
                return Tier.LV;
            }

            @Override
            public Tier lineTier() {
                return null;
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return false;
            }
        });
    }

    private boolean hasStageButton() {
        return switch (menu.getPlantKind().name()) {
            case "ORES", "ORES_ADV" -> true;
            default -> false;
        };
    }

    private boolean isPlantPowered() {
        return menu.isFormed()
                && menu.isPowerOn()
                && menu.getEnergyStored() > 0L;
    }

    @Override
    protected void renderBg(
            GuiGraphics g,
            float partialTick,
            int mx,
            int my
    ) {
        int x = leftPos;
        int y = topPos;

        float animTime =
                (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, UPGRADE_COUNT);
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        drawPlantScene(g, x, y, animTime);
        drawReadouts(g, x, y);
        drawMachineSlots(g, x, y);
        drawFluids(g, x + FLUID_X, y + FLUID_Y);
        drawFlow(g, x, y, animTime);
        drawEnergy(g, x, y);

        if (hasStageButton()) {
            drawStage(g, x, y, mx - x, my - y);
        } else {
            drawPlantStatus(g, x, y);
        }

        drawToolStatus(g, x, y);

        power.drawButtons(g, x, y, mx, my);
        power.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawMachineSlots(GuiGraphics g, int x, int y) {
        for (int i = 0; i < MACHINE_SLOT_COUNT; i++) {
            var slot = menu.slots.get(i);

            GuiBigSC.pocket(
                    g,
                    x + slot.x,
                    y + slot.y
            );
        }
    }

    private void drawPlantScene(
            GuiGraphics g,
            int x,
            int y,
            float animTime
    ) {
        int left = x + SCENE_X;
        int top = y + SCENE_Y;

        boolean formed = menu.isFormed();
        boolean active = isPlantPowered();

        float time = active ? animTime : 0.0F;

        int cx = left + SCENE_W / 2;
        int cy = top + SCENE_H / 2;

        g.fillGradient(
                left,
                top,
                left + SCENE_W,
                top + SCENE_H,
                0xFF071923,
                0xFF0C2634
        );

        g.enableScissor(
                left,
                top,
                left + SCENE_W,
                top + SCENE_H
        );

        try {
            int sx = left + 2;
            int sy = top + 2;
            int sw = Math.max(8, SCENE_W - 4);
            int sh = Math.max(8, SCENE_H - 4);
            float prog = active ? ((time * 0.03F) % 1.0F) : 0.0F;

            GuiSceneSC.withGraphics(g, () -> {
                switch (menu.getPlantKind().name()) {
                    case "ORES" ->
                            GuiSceneSC.crusher(sx, sy, sw, sh, time, active, prog);

                    case "ORES_ADV" ->
                            GuiSceneSC.centrifuge(sx, sy, sw, sh, time, active, prog, 0xFFFFCF57);

                    case "CHEMISTRY" ->
                            GuiSceneSC.electrolysisCell(sx, sy, sw, sh, time, active, 0xFF83D65A, 0xFF56CADA);

                    case "CHEMISTRY_ADV" ->
                            GuiSceneSC.refineryTower(sx, sy, sw, sh, time, active, active ? 3 : 0);

                    case "ELECTRONICS" ->
                            GuiSceneSC.stepperColumn(sx, sy, sw, sh, time, active, prog);

                    case "ELECTRONICS_ADV" ->
                            GuiSceneSC.euvColumn(sx, sy, sw, sh, time, active, prog);

                    default ->
                            GuiSceneSC.furnace(sx, sy, sw, sh, time, active, active ? 0.75F : 0.1F);
                }
            });
        } finally {
            g.disableScissor();
        }

        if (!formed) {
            g.fill(
                    left,
                    top,
                    left + SCENE_W,
                    top + SCENE_H,
                    0x660D1018
            );
        }

        int stateColor = !formed
                ? GuiHoloSC.BAD
                : active ? GuiHoloSC.OK : COLOR_MUTED;

        g.fill(
                left,
                top + SCENE_H - 1,
                left + SCENE_W,
                top + SCENE_H,
                stateColor
        );

        g.fill(
                left + SCENE_W + 1,
                top,
                left + SCENE_W + 2,
                top + SCENE_H,
                COLOR_DIVIDER
        );
    }

    private void drawReadouts(GuiGraphics g, int x, int y) {
        int tx = x + INFO_X;
        int ty = y + INFO_Y;

        boolean formed = menu.isFormed();

        String formation = formed
                ? "Formed  ?x" + menu.getFormedHeight() + "x?"
                : "Unformed";

        String stations = "ST " + menu.getStationCount();

        TextFitSC.drawPair(
                g,
                font,
                formation,
                stations,
                tx,
                ty,
                INFO_W,
                formed ? GuiHoloSC.OK : GuiHoloSC.BAD,
                GuiHoloSC.CYAN
        );

        String structure =
                "H " + menu.getBoundHatchCount()
                + "   S " + menu.getBoundSocketCount()
                + "   R " + menu.getRadiatorCount();

        TextFitSC.draw(
                g,
                font,
                structure,
                tx,
                ty + 9,
                INFO_W,
                GuiHoloSC.VALUE
        );

        // FactoryMenu does not synchronize actual EU/t.
        TextFitSC.drawPair(
                g,
                font,
                "EU/t --",
                "P " + menu.getProcessedCount(),
                tx,
                ty + 18,
                INFO_W,
                COLOR_MUTED,
                GuiHoloSC.VALUE
        );
    }

    private void drawFlow(
            GuiGraphics g,
            int x,
            int y,
            float animTime
    ) {
        int left = x + FLUID_X + 2;
        int right = x + FLUID_X + FLUID_W - 2;
        int centerY = y + 67;

        boolean active = isPlantPowered();

        int color = active
                ? GuiHoloSC.CYAN
                : COLOR_DIVIDER;

        g.fill(
                left,
                centerY,
                right - 3,
                centerY + 1,
                COLOR_DIVIDER
        );

        if (active) {
            int offset = (int) (animTime * 1.5F) % 12;

            for (int i = offset; i < right - left - 4; i += 12) {
                int px = left + i;

                g.fill(
                        px,
                        centerY,
                        Math.min(px + 4, right - 3),
                        centerY + 1,
                        color
                );
            }
        }

        for (int i = 0; i < 4; i++) {
            g.fill(
                    right - 4 + i,
                    centerY - 3 + i,
                    right - 3 + i,
                    centerY + 4 - i,
                    color
            );
        }
    }

    private void drawPlantStatus(GuiGraphics g, int x, int y) {
        int bx = x + STAGE_X;
        int by = y + STAGE_Y;

        boolean formed = menu.isFormed();
        boolean powered = isPlantPowered();

        String text = !formed
                ? "UNFORMED"
                : powered ? "POWERED" : "STANDBY";

        int color = !formed
                ? GuiHoloSC.BAD
                : powered ? GuiHoloSC.OK : COLOR_MUTED;

        g.fill(
                bx,
                by,
                bx + STAGE_W,
                by + STAGE_H,
                COLOR_TRACK
        );

        g.fill(
                bx,
                by,
                bx + 2,
                by + STAGE_H,
                color
        );

        TextFitSC.draw(
                g,
                font,
                text,
                bx + 5,
                by + 3,
                STAGE_W - 8,
                color
        );
    }

    private void drawToolStatus(GuiGraphics g, int x, int y) {
        int occupied = 0;

        for (int i = 12; i < MACHINE_SLOT_COUNT; i++) {
            if (menu.slots.get(i).hasItem()) {
                occupied++;
            }
        }

        TextFitSC.draw(
                g,
                font,
                "T " + occupied + "/8",
                x + 159,
                y + 98,
                45,
                GuiHoloSC.VALUE
        );
    }

    private void drawEnergy(GuiGraphics g, int x, int y) {
        int gx = x + SCMenuLayout.GAUGE_X;
        int gy = y + SCMenuLayout.POWER_GAUGE_Y;
        int w = SCMenuLayout.GAUGE_W;
        int h = SCMenuLayout.POWER_GAUGE_H;

        long stored = menu.getEnergyStored();
        long max = menu.getMaxEnergyStored();

        double ratio = max > 0L
                ? Math.clamp((double) stored / max, 0D, 1D)
                : 0D;

        GuiBigSC.frame(g, gx, gy, w, h);

        int innerHeight = h - 4;
        int fill = (int) Math.round(innerHeight * ratio);

        if (fill > 0) {
            int fillTop = gy + h - 2 - fill;

            g.fillGradient(
                    gx + 2,
                    fillTop,
                    gx + w - 2,
                    gy + h - 2,
                    GuiHoloSC.CYAN,
                    GuiHoloSC.CYAN_DIM
            );

            g.fill(
                    gx + 2,
                    fillTop,
                    gx + w - 2,
                    fillTop + 1,
                    0x99FFFFFF
            );
        }

        for (int i = 1; i < 10; i++) {
            int tickY = gy + 2 + innerHeight * i / 10;

            g.fill(
                    gx + 2,
                    tickY,
                    gx + w - 2,
                    tickY + 1,
                    0x44020C14
            );
        }
    }

    private void drawFluids(GuiGraphics g, int x, int y) {
        GuiBigSC.frame(g, x, y, FLUID_W, FLUID_H);

        var fluids = menu.getFluidSnapshot();

        int width = FLUID_W - 2;
        int capacity = Math.max(1, menu.getTankCapacityMb());

        g.fill(
                x + 1,
                y + 1,
                x + FLUID_W - 1,
                y + FLUID_H - 1,
                COLOR_TRACK
        );

        if (fluids.isEmpty()) {
            return;
        }

        int count = fluids.size();

        for (int i = 0; i < count; i++) {
            FluidStack fluid = fluids.get(i).copy();

            int left = x + 1 + width * i / count;
            int right = x + 1 + width * (i + 1) / count;

            if (i < count - 1) {
                g.fill(
                        right - 1,
                        y + 1,
                        right,
                        y + FLUID_H - 1,
                        0xFF06131D
                );
            }

            if (fluid.isEmpty()) {
                continue;
            }

            int segmentWidth = right - left
                    - (i < count - 1 ? 1 : 0);

            if (segmentWidth <= 0) {
                continue;
            }

            float ratio = Math.clamp(
                    (float) fluid.getAmount() / capacity,
                    0F,
                    1F
            );

            int fill = Math.clamp(
                    Math.round(segmentWidth * ratio),
                    1,
                    segmentWidth
            );

            int color = FLUID_COLORS[i % FLUID_COLORS.length];

            g.fill(
                    left,
                    y + 1,
                    left + fill,
                    y + FLUID_H - 1,
                    color
            );

            g.fill(
                    left,
                    y + 1,
                    left + fill,
                    y + 2,
                    0x66FFFFFF
            );
        }
    }

    private void drawStage(
            GuiGraphics g,
            int x,
            int y,
            int mx,
            int my
    ) {
        boolean hover = GuiBigSC.isOver(
                STAGE_X,
                STAGE_Y,
                STAGE_W,
                STAGE_H,
                mx,
                my
        );

        int bx = x + STAGE_X;
        int by = y + STAGE_Y;

        g.fill(
                bx,
                by,
                bx + STAGE_W,
                by + STAGE_H,
                hover ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM
        );

        g.fillGradient(
                bx + 1,
                by + 1,
                bx + STAGE_W - 1,
                by + STAGE_H - 1,
                hover ? 0xFF26516A : 0xFF183548,
                0xFF091823
        );

        String text = "Stage " + (menu.getLastStage() + 1) + " >";

        int textWidth = Math.min(
                font.width(text),
                STAGE_W - 6
        );

        TextFitSC.draw(
                g,
                font,
                text,
                bx + (STAGE_W - textWidth) / 2,
                by + 3,
                STAGE_W - 6,
                hover ? COLOR_TITLE : GuiHoloSC.CYAN
        );
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        TextFitSC.draw(
                g,
                font,
                title.getString(),
                7,
                6,
                imageWidth - 14,
                COLOR_TITLE
        );

        GuiBigSC.labels(
                g,
                font,
                Component.translatable("sc.gui.upgrades"),
                playerInventoryTitle
        );

        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, UPGRADE_START, UPGRADE_COUNT);
        if (!upg[0].isEmpty()) {
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
        }
    }

    @Override
    public void render(
            GuiGraphics g,
            int mx,
            int my,
            float partialTick
    ) {
        super.render(g, mx, my, partialTick);

        renderTooltip(g, mx, my);

        int rx = mx - leftPos;
        int ry = my - topPos;

        List<Component> tips =
                new ArrayList<>(power.tooltip(rx, ry));

        // Actual voltage tiers are absent from FactoryMenu.
        if (tips.size() > 1
                && rx < SCMenuLayout.GAUGE_X
                + SCMenuLayout.POWER_W) {
            tips.subList(1, tips.size()).clear();
        }

        if (GuiBigSC.isOver(
                FLUID_X,
                FLUID_Y,
                FLUID_W,
                FLUID_H,
                rx,
                ry
        )) {
            appendFluidTooltip(tips);

        } else if (hasStageButton()
                && GuiBigSC.isOver(
                        STAGE_X,
                        STAGE_Y,
                        STAGE_W,
                        STAGE_H,
                        rx,
                        ry
                )) {
            tips.add(
                    Component.literal("Change final processing stage")
                            .withStyle(ChatFormatting.AQUA)
            );

            tips.add(
                    Component.literal(
                            "Stage " + (menu.getLastStage() + 1) + " / 4"
                    )
            );

        } else if (GuiBigSC.isOver(
                SCMenuLayout.GAUGE_X,
                SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                rx,
                ry
        )) {
            appendEnergyTooltip(tips);

        } else if (GuiBigSC.isOver(
                SX,
                SY,
                SW,
                31,
                rx,
                ry
        )) {
            appendPlantTooltip(tips);
        }

        if (!tips.isEmpty()) {
            g.renderComponentTooltip(font, tips, mx, my);
        }
    }

    private void appendFluidTooltip(List<Component> tips) {
        tips.add(
                Component.literal("Fluids")
                        .withStyle(ChatFormatting.AQUA)
        );

        boolean empty = true;

        for (var content : menu.getFluidSnapshot()) {
            FluidStack fluid = content.copy();

            if (fluid.isEmpty()) {
                continue;
            }

            empty = false;

            tips.add(
                    fluid.getHoverName().copy()
                            .append(" · " + fluid.getAmount() + " mB")
            );
        }

        if (empty) {
            tips.add(
                    Component.literal("Empty")
                            .withStyle(ChatFormatting.GRAY)
            );
        }

        tips.add(
                Component.literal(
                        "Capacity: " + menu.getTankCapacityMb() + " mB"
                ).withStyle(ChatFormatting.GRAY)
        );
    }

    private void appendEnergyTooltip(List<Component> tips) {
        long stored = menu.getEnergyStored();
        long max = menu.getMaxEnergyStored();

        tips.add(
                Component.literal(stored + " / " + max + " EU")
                        .withStyle(ChatFormatting.AQUA)
        );

        if (max > 0L) {
            int percent = (int) Math.round(
                    Math.clamp(
                            (double) stored / max,
                            0D,
                            1D
                    ) * 100D
            );

            tips.add(
                    Component.literal(percent + "%")
                            .withStyle(ChatFormatting.GRAY)
            );
        }
    }

    private void appendPlantTooltip(List<Component> tips) {
        tips.add(
                Component.literal(menu.getPlantKind().name())
                        .withStyle(ChatFormatting.AQUA)
        );

        tips.add(
                Component.literal(
                        menu.isFormed() ? "Formed" : "Unformed"
                ).withStyle(
                        menu.isFormed()
                                ? ChatFormatting.GREEN
                                : ChatFormatting.RED
                )
        );

        if (menu.isFormed()) {
            tips.add(
                    Component.literal(
                            "Height: " + menu.getFormedHeight()
                    )
            );
        }

        tips.add(
                Component.literal(
                        "Stations: " + menu.getStationCount()
                )
        );

        tips.add(
                Component.literal(
                        "Hatches: " + menu.getBoundHatchCount()
                )
        );

        tips.add(
                Component.literal(
                        "Sockets: " + menu.getBoundSocketCount()
                )
        );

        tips.add(
                Component.literal(
                        "Radiators: " + menu.getRadiatorCount()
                )
        );

        tips.add(
                Component.literal(
                        "Processed: " + menu.getProcessedCount()
                )
        );
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (power.mouseClicked(
                mx,
                my,
                button,
                leftPos,
                topPos,
                menu.containerId,
                menu.getMenuBlockPos()
        )) {
            return true;
        }

        if (button == 0
                && hasStageButton()
                && GuiBigSC.isOver(
                        STAGE_X,
                        STAGE_Y,
                        STAGE_W,
                        STAGE_H,
                        mx - leftPos,
                        my - topPos
                )) {

            SCNetwork.sendButtonClick(
                    menu.containerId,
                    menu.getMenuBlockPos(),
                    FactoryMenu.BTN_LAST_STAGE,
                    0
            );

            return true;
        }

        return super.mouseClicked(mx, my, button);
    }
}
