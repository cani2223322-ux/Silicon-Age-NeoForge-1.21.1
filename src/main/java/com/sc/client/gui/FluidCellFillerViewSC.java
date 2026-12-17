package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 3 GUI for Fluid Cell Filler (№ 13 Заправщик ячеек, LV):
 * - Left: 3 input slots (14/34/54, 29), "Налив N%" + segmented cyan progress bar,
 *   and 3 output slots (14/34/54, 89).
 * - Center: brass top valve + circular analog manometer connected by steel feed pipe to the tank,
 *   cylindrical steel-and-glass pressure chamber with mechanical grippers holding a capsule filling
 *   live with the fluid's own tint + rising bubbles; bottom-left 4 mini capsule icons ("N капс.");
 *   bottom-right live green load oscilloscope ("-10 EU/t").
 * - Far right inside holo screen: Canon 1.7.10 vertical fluid tank + 2-click clear button.
 */
final class FluidCellFillerViewSC {

    private static final int TANK_X = 184, TANK_Y = 27, TANK_W = 16, TANK_H = 66;
    private static final int CLEAR_X = 186, CLEAR_Y = 96;

    private FluidCellFillerViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.FLUID_CELL_FILLER;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            GuiBigSC.ClearArmState clearArm,
            Component title,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        LVMachineViewHelperSC.drawWindowAndEnergy(g, font, menu, powerWidget, title, x, y, mouseX, mouseY);
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        FluidStack fluid = menu.getSyncedFluid(0);
        int fluidCol = fluidColor(fluid);

        double mx = mouseX - x;
        double my = mouseY - y;

        // Left middle: "Налив N%" + cyan bar
        String label = working
                ? "Налив " + Math.round(progress * 100.0F) + "%"
                : (powerOn ? "Налив 0%" : "Выкл");
        TextFitSC.drawCentered(g, font, label, x + 42, y + 56, 62, working ? 0xFF66EEFF : GuiHoloSC.LABEL);
        GuiHoloSC.bar(g, x + 13, y + 68, 58, 7, working ? progress : 0.0F, 12, 0xFF42DCFF);

        // Vertical cyan divider
        g.fill(x + 76, y + 25, x + 77, y + 112, 0xFF1F4D60);

        // Far-right Canon 1.7.10 tank + 2-click clear button
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my
        );

        // Steel feed pipe from right tank to brass top valve + analog manometer
        int pipeY = y + 32;
        g.fill(x + 126, pipeY, x + TANK_X, pipeY + 4, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 126, pipeY, x + TANK_X, pipeY + 1, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 126, pipeY + 3, x + TANK_X, pipeY + 4, LVMachineViewHelperSC.STEEL_DARK);

        // Brass valve & neck at x+122..130, y+27..41
        g.fill(x + 120, y + 27, x + 132, y + 29, LVMachineViewHelperSC.BRASS_BRIGHT);
        g.fill(x + 124, y + 29, x + 128, y + 41, LVMachineViewHelperSC.BRASS_MID);
        g.fill(x + 122, y + 37, x + 130, y + 41, LVMachineViewHelperSC.BRASS_DARK);

        // Analog circular manometer gauge at x+134..148, y+23..37
        drawManometer(g, x + 141, y + 29, anim, working, !fluid.isEmpty());

        // Cylindrical steel-and-glass pressure filling chamber at x+104..148, y+41..83
        drawPressureChamber(g, x + 104, y + 41, 44, 42, anim, working, progress, fluid, fluidCol);

        // Bottom-center-left: 4 miniature capsules + count ("N капс.")
        int readyCaps = countOutputCapsules(menu);
        int tankCaps = fluid.getAmount() / 1000;
        drawMiniCapsules(g, font, x + 81, y + 89, readyCaps, tankCaps, fluidCol);

        // Bottom-center-right: live green load oscilloscope
        LVMachineViewHelperSC.drawOscilloscope(
                g, font, x + 127, y + 85, 53, 27,
                anim, working, powerOn, menu.getSyncedEffectiveEuPerTick(), null
        );
    }

    private static void drawManometer(GuiGraphics g, int cx, int cy, float anim, boolean working, boolean hasFluid) {
        g.fill(cx - 6, cy - 6, cx + 7, cy + 7, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(cx - 5, cy - 5, cx + 6, cy + 6, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(cx - 4, cy - 4, cx + 5, cy + 5, 0xFFEAF2FA);
        // Needle angle
        double angle = working
                ? -0.4 + Math.sin(anim * 0.45F) * 0.35
                : (hasFluid ? -1.4 : -2.3);
        int nx = cx + (int) Math.round(Math.cos(angle) * 3.5);
        int ny = cy + (int) Math.round(Math.sin(angle) * 3.5);
        g.fill(cx, cy, cx + 1, cy + 1, 0xFF1A2028);
        g.fill(nx, ny, nx + 1, ny + 1, 0xFFE03838);
        g.fill((cx + nx) / 2, (cy + ny) / 2, (cx + nx) / 2 + 1, (cy + ny) / 2 + 1, 0xFFE03838);
    }

    private static void drawPressureChamber(
            GuiGraphics g, int x, int y, int w, int h, float anim,
            boolean working, float progress, FluidStack fluid, int fluidCol
    ) {
        // Side inlet/outlet manifold pipes
        g.fill(x - 10, y + 17, x, y + 23, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + w, y + 17, x + w + 10, y + 23, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x - 10, y + 17, x, y + 18, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + w, y + 17, x + w + 10, y + 18, LVMachineViewHelperSC.STEEL_LIGHT);

        // Top & bottom steel end-caps
        g.fill(x + 2, y, x + w - 2, y + 6, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x, y + 2, x + w, y + 6, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x, y + h - 5, x + w, y + h, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 2, y + h - 2, x + w - 2, y + h, LVMachineViewHelperSC.STEEL_DARK);

        // Side steel pillars + inner glass chamber
        g.fill(x + 2, y + 6, x + 5, y + h - 5, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(x + w - 5, y + 6, x + w - 2, y + h - 5, LVMachineViewHelperSC.STEEL_SHADOW);
        g.fill(x + 5, y + 6, x + w - 5, y + h - 5, 0xFF0A1D2A);

        // Mechanical gripper arms holding the central capsule
        g.fill(x + 6, y + 19, x + 13, y + 23, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + w - 13, y + 19, x + w - 6, y + 23, LVMachineViewHelperSC.STEEL_LIGHT);

        // Central glass fluid capsule (x+13..31, y+10..34)
        int cx = x + 13;
        int cy = y + 10;
        int cw = 18;
        int ch = 24;
        g.fill(cx + 2, cy, cx + cw - 2, cy + 3, LVMachineViewHelperSC.STEEL_HI);
        g.fill(cx + 2, cy + ch - 3, cx + cw - 2, cy + ch, LVMachineViewHelperSC.STEEL_MID);
        g.fill(cx, cy + 3, cx + cw, cy + ch - 3, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(cx + 2, cy + 4, cx + cw - 2, cy + ch - 4, 0xFF0C2230);

        // Fluid stream from top nozzle when working
        if (working && !fluid.isEmpty()) {
            g.fill(cx + cw / 2 - 1, y + 6, cx + cw / 2 + 1, cy + ch - 5, fluidCol);
        }

        // Liquid level inside capsule
        int innerH = ch - 8;
        float fillFrac = working ? Math.max(0.15F, progress) : (!fluid.isEmpty() ? 0.35F : 0.0F);
        int fillH = Math.round(innerH * fillFrac);
        if (fillH > 0) {
            int fy = cy + ch - 4 - fillH;
            g.fill(cx + 2, fy, cx + cw - 2, cy + ch - 4, fluidCol);
            g.fill(cx + 2, fy, cx + cw - 2, fy + 1, 0xAAFFFFFF);
            if (working) {
                int b1 = ((int) (anim * 1.1F)) % Math.max(2, fillH);
                int b2 = ((int) (anim * 0.8F + 5)) % Math.max(2, fillH);
                g.fill(cx + 5, cy + ch - 5 - b1, cx + 7, cy + ch - 4 - b1, 0xDDF0FFFF);
                g.fill(cx + 11, cy + ch - 5 - b2, cx + 12, cy + ch - 4 - b2, 0xDDF0FFFF);
            }
        }

        // Glass specular highlight
        g.fill(cx + 3, cy + 5, cx + 4, cy + ch - 5, 0x55FFFFFF);
    }

    private static void drawMiniCapsules(
            GuiGraphics g, Font font, int x, int y, int readyCaps, int tankCaps, int fluidCol
    ) {
        int lit = Math.min(4, Math.max(readyCaps, Math.min(4, tankCaps)));
        for (int i = 0; i < 4; i++) {
            int px = x + i * 10;
            g.fill(px, y, px + 7, y + 11, LVMachineViewHelperSC.STEEL_MID);
            g.fill(px + 1, y + 2, px + 6, y + 9, i < lit ? fluidCol : 0xFF0A1620);
            if (i < lit) {
                g.fill(px + 2, y + 3, px + 3, y + 8, 0x77FFFFFF);
            }
        }
        String caption = (readyCaps > 0 ? readyCaps : tankCaps) + " капс.";
        TextFitSC.drawCentered(g, font, caption, x + 20, y + 14, 42, GuiHoloSC.LABEL);
    }

    private static int countOutputCapsules(MachineMenu menu) {
        int sum = 0;
        for (int i = 3; i < 6; i++) {
            sum += menu.getSlot(i).getItem().getCount();
        }
        return sum;
    }

    private static int fluidColor(FluidStack fluid) {
        if (fluid.isEmpty()) {
            return 0xFF38A8E8;
        }
        if (fluid.getFluid().isSame(Fluids.WATER)) {
            return 0xFF38A8F0;
        }
        if (fluid.getFluid().isSame(Fluids.LAVA)) {
            return 0xFFFF6818;
        }
        int tint = IClientFluidTypeExtensions.of(fluid.getFluid()).getTintColor(fluid);
        if (tint == -1 || (tint & 0xFFFFFF) == 0xFFFFFF) {
            return 0xFF42C4FF;
        }
        return 0xFF000000 | (tint & 0xFFFFFF);
    }

    static boolean mouseClicked(
            MachineMenu menu,
            GuiBigSC.ClearArmState clearArm,
            double mouseX,
            double mouseY,
            int button,
            int x,
            int y,
            boolean shiftDown
    ) {
        if (button != 0) {
            return false;
        }
        return LVMachineViewHelperSC.handleTankClearClick(
                menu, clearArm, 0,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mouseX - x, mouseY - y, shiftDown
        );
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            GuiBigSC.ClearArmState clearArm,
            @Nullable Slot hoveredSlot,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        if (hoveredSlot != null) {
            return false;
        }
        double mx = mouseX - x;
        double my = mouseY - y;
        if (LVMachineViewHelperSC.renderTankTooltip(
                g, font, menu, clearArm, 0, "Бак жидкости для розлива",
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y,
                mx, my, mouseX, mouseY
        )) {
            return true;
        }
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
