package com.sc.client.gui;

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

    private static final int[] FLUID_COLORS = {
            0xFF42C9FF, 0xFF65E6A0, 0xFFFFB450, 0xFFCB85FF,
            0xFFFF7474, 0xFF68E5DD, 0xFFDBE66A, 0xFF96AAFF
    };

    private final GuiPowerSC power;

    public FactoryScreen(FactoryMenu menu, Inventory inventory, Component title) {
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

            // FactoryMenu does not synchronize voltage tiers.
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

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mx, int my) {
        int x = leftPos;
        int y = topPos;

        GuiBigSC.window(g, x, y, true, 4);
        GuiHoloSC.screen(g, x + SX, y + SY, SW, SH);

        for (int i = 0; i < menu.slots.size() - 40; i++) {
            var slot = menu.slots.get(i);
            GuiBigSC.pocket(g, x + slot.x, y + slot.y);
        }

        drawReadouts(g, x, y);
        drawFluids(g, x + FLUID_X, y + FLUID_Y);
        drawEnergy(g, x, y);

        if (hasStageButton()) {
            drawStage(g, x, y, mx - x, my - y);
        }

        power.drawButtons(g, x, y, mx, my);
        power.drawGaugeOffOverlay(g, font, x, y);
    }

    private void drawReadouts(GuiGraphics g, int x, int y) {
        int tx = x + SX + 5;
        int ty = y + SY + 4;
        int width = SW - 10;

        // FactoryMenu exposes height only. Horizontal dimensions are unknown.
        String formation = menu.isFormed()
                ? "Formed ?x" + menu.getFormedHeight() + "x?"
                : "Unformed";

        drawFit(g, formation + "  ST " + menu.getStationCount(),
                tx, ty, width, menu.isFormed() ? GuiHoloSC.OK : GuiHoloSC.BAD);

        drawFit(g, "H " + menu.getBoundHatchCount()
                        + "  S " + menu.getBoundSocketCount()
                        + "  R " + menu.getRadiatorCount()
                        + "  P " + menu.getProcessedCount(),
                tx, ty + 10, width, GuiHoloSC.VALUE);
    }

    private void drawFit(GuiGraphics g, String text, int x, int y, int w, int color) {
        if (w <= 0) return;
        float scale = Math.min(1F, (float) w / Math.max(1, font.width(text)));
        g.pose().pushPose();
        try {
            g.pose().translate(x, y, 0);
            g.pose().scale(scale, scale, 1F);
            g.drawString(font, text, 0, 0, color, false);
        } finally {
            g.pose().popPose();
        }
    }

    private void drawEnergy(GuiGraphics g, int x, int y) {
        int gx = x + SCMenuLayout.GAUGE_X;
        int gy = y + SCMenuLayout.POWER_GAUGE_Y;
        int w = SCMenuLayout.GAUGE_W;
        int h = SCMenuLayout.POWER_GAUGE_H;
        long max = menu.getMaxEnergyStored();
        double ratio = max > 0
                ? Math.clamp((double) menu.getEnergyStored() / max, 0D, 1D)
                : 0D;

        GuiBigSC.frame(g, gx, gy, w, h);
        int fill = (int) Math.round((h - 4) * ratio);
        if (fill > 0) {
            g.fillGradient(gx + 2, gy + h - 2 - fill,
                    gx + w - 2, gy + h - 2,
                    GuiHoloSC.CYAN, GuiHoloSC.CYAN_DIM);
        }
    }

    private void drawFluids(GuiGraphics g, int x, int y) {
        GuiBigSC.frame(g, x, y, FLUID_W, FLUID_H);
        var fluids = menu.getFluidSnapshot();
        if (fluids.isEmpty()) return;

        int width = FLUID_W - 2;
        int capacity = Math.max(1, menu.getTankCapacityMb());

        for (int i = 0; i < fluids.size(); i++) {
            FluidStack fluid = fluids.get(i).copy();
            if (fluid.isEmpty()) continue;

            int left = x + 1 + width * i / fluids.size();
            int right = x + 1 + width * (i + 1) / fluids.size();
            float ratio = Math.clamp((float) fluid.getAmount() / capacity, 0F, 1F);
            int fill = Math.max(1, Math.round((right - left - 1) * ratio));

            g.fill(left, y + 1, right - 1, y + FLUID_H - 1, 0xFF102634);
            g.fill(left, y + 1, left + fill, y + FLUID_H - 1,
                    FLUID_COLORS[i % FLUID_COLORS.length]);
            g.fill(left, y + 1, left + fill, y + 2, 0x66FFFFFF);
        }
    }

    private void drawStage(GuiGraphics g, int x, int y, int mx, int my) {
        boolean hover = GuiBigSC.isOver(
                STAGE_X, STAGE_Y, STAGE_W, STAGE_H, mx, my);
        int bx = x + STAGE_X;
        int by = y + STAGE_Y;

        g.fill(bx, by, bx + STAGE_W, by + STAGE_H,
                hover ? GuiHoloSC.CYAN : GuiHoloSC.CYAN_DIM);
        g.fillGradient(bx + 1, by + 1, bx + STAGE_W - 1, by + STAGE_H - 1,
                hover ? 0xFF26516A : 0xFF183548, 0xFF091823);

        String text = "Stage " + (menu.getLastStage() + 1) + " >";
        g.drawString(font, text, bx + (STAGE_W - font.width(text)) / 2,
                by + 3, GuiHoloSC.CYAN, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        drawFit(g, title.getString(), 7, 6, imageWidth - 14, 0xFFEAF8FF);
        GuiBigSC.labels(g, font,
                Component.translatableWithFallback("gui.siliconage.upgrades", "Upgrades"),
                playerInventoryTitle);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partialTick) {
        super.render(g, mx, my, partialTick);
        renderTooltip(g, mx, my);

        int rx = mx - leftPos;
        int ry = my - topPos;
        List<Component> tips = new ArrayList<>(power.tooltip(rx, ry));

        // Suppress voltage details until actual tiers are synchronized.
        if (tips.size() > 1 && rx < SCMenuLayout.GAUGE_X + SCMenuLayout.POWER_W) {
            tips.subList(1, tips.size()).clear();
        }

        if (GuiBigSC.isOver(FLUID_X, FLUID_Y, FLUID_W, FLUID_H, rx, ry)) {
            tips.add(Component.literal("Fluids").withStyle(ChatFormatting.AQUA));
            for (var content : menu.getFluidSnapshot()) {
                FluidStack fluid = content.copy();
                if (!fluid.isEmpty()) {
                    tips.add(fluid.getHoverName().copy()
                            .append(" · " + fluid.getAmount() + " mB"));
                }
            }
            if (tips.size() == 1) tips.add(Component.literal("Empty"));
        } else if (hasStageButton()
                && GuiBigSC.isOver(STAGE_X, STAGE_Y, STAGE_W, STAGE_H, rx, ry)) {
            tips.add(Component.literal("Change final processing stage"));
        } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, rx, ry)) {
            tips.add(Component.literal(menu.getEnergyStored()
                    + " / " + menu.getMaxEnergyStored() + " EU"));
        } else if (GuiBigSC.isOver(SX, SY, SW, Math.min(SH, 26), rx, ry)) {
            tips.add(Component.literal("Stations: " + menu.getStationCount()));
            tips.add(Component.literal("Hatches: " + menu.getBoundHatchCount()));
            tips.add(Component.literal("Sockets: " + menu.getBoundSocketCount()));
            tips.add(Component.literal("Radiators: " + menu.getRadiatorCount()));
            tips.add(Component.literal("Processed: " + menu.getProcessedCount()));
        }

        if (!tips.isEmpty()) g.renderComponentTooltip(font, tips, mx, my);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (power.mouseClicked(mx, my, button, leftPos, topPos,
                menu.containerId, menu.getMenuBlockPos())) return true;

        if (button == 0 && hasStageButton() && GuiBigSC.isOver(
                STAGE_X, STAGE_Y, STAGE_W, STAGE_H, mx - leftPos, my - topPos)) {
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                    FactoryMenu.BTN_LAST_STAGE, 0);
            return true;
        }

        return super.mouseClicked(mx, my, button);
    }
}
