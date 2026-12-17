package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 3 GUI for Ore Washer (№ 11 Промыватель руды, LV):
 * - Left: Canon 1.7.10 water tank (x=13..29, y=28..92) + 2-click clear button (y=96)
 * - Overhead steel water pipe with glowing blue sight-glass feeding 4 spray nozzles
 * - Upper-middle: 3 input slots (46/66/86, 40) above an animated steel ore belt conveyor
 * - Lower-middle: "Промывка · N%" card with 12-segment cyan bar + EU/t & cycle time
 * - Right: glass-and-steel spray chamber cutaway with 4 live water jets, splashing droplets,
 *   perforated mesh grate with ore chunks, and shimmering water sump above 3 output slots (128/148/168, 91).
 */
final class OreWasherViewSC {

    private static final ResourceLocation TEX_CHAMBER_ON = ResourceLocation.fromNamespaceAndPath(
            SiliconAgeMod.MODID, "textures/gui/scenes/ore_washer_chamber_on.png"
    );
    private static final ResourceLocation TEX_CHAMBER_OFF = ResourceLocation.fromNamespaceAndPath(
            SiliconAgeMod.MODID, "textures/gui/scenes/ore_washer_chamber_off.png"
    );

    private static final int TANK_X = 13, TANK_Y = 28, TANK_W = 16, TANK_H = 65;
    private static final int CLEAR_X = 15, CLEAR_Y = 96;

    private static final int CHAMBER_X = 113, CHAMBER_Y = 25, CHAMBER_W = 91, CHAMBER_H = 61;
    private static final int PROG_X = 36, PROG_Y = 76, PROG_W = 73, PROG_H = 33;

    private OreWasherViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.ORE_WASHER;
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

        boolean powerOn = menu.isSyncedPowerOn();
        boolean working = powerOn && menu.isSyncedWorking();
        float progress = LVMachineViewHelperSC.progress(menu);
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        boolean hasWater = !menu.getSyncedFluid(0).isEmpty();
        boolean hasInput = menu.getSlot(0).hasItem() || menu.getSlot(1).hasItem() || menu.getSlot(2).hasItem();

        double mx = mouseX - x;
        double my = mouseY - y;

        // Left Canon water tank + 2-click clear button.
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my
        );

        // Overhead steel pipe from tank to spray nozzles + blue flow sight-glass.
        int py = y + 25;
        g.fill(x + 29, py, x + 195, py + 4, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 29, py, x + 195, py + 1, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 29, py + 3, x + 195, py + 4, LVMachineViewHelperSC.STEEL_DARK);
        // Sight glass at x+66
        g.fill(x + 64, py - 2, x + 74, py + 6, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 65, py - 1, x + 73, py + 5, LVMachineViewHelperSC.STEEL_LIGHT);
        int glassCol = hasWater
                ? (working ? 0xFF42C8FF : 0xFF2878A8)
                : 0xFF142430;
        g.fill(x + 66, py, x + 72, py + 4, glassCol);
        if (working && hasWater) {
            int pulse = ((int) (anim * 0.6F)) % 4;
            g.fill(x + 66 + pulse, py + 1, x + 68 + pulse, py + 3, 0xFFB8F0FF);
        }

        // 3 input slots + 3 output slots.
        LVMachineViewHelperSC.draw3x3Slots(g, menu, x, y);

        // Animated steel feeder conveyor under the 3 input slots (y=61..70).
        drawConveyor(g, x + 35, y + 61, 79, 9, anim, working, hasInput);

        // Lower-left progress & telemetry card.
        drawProgressCard(g, font, x + PROG_X, y + PROG_Y, PROG_W, PROG_H, progress, working, powerOn, hasWater, menu);

        // Right glass-and-steel spray chamber cutaway.
        drawSprayChamber(g, x + CHAMBER_X, y + CHAMBER_Y, CHAMBER_W, CHAMBER_H, anim, working, hasWater, hasInput, progress);
    }

    private static void drawConveyor(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean working, boolean hasInput
    ) {
        g.fill(x, y, x + w, y + h, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + 4, 0xFF424B56);
        int shift = working ? ((int) (anim * 0.8F)) % 6 : 0;
        for (int tx = x + 2 + shift; tx < x + w - 2; tx += 6) {
            g.fill(tx, y + 1, tx + 2, y + 4, 0xFF6B7785);
        }
        g.fill(x + 1, y + 4, x + w - 1, y + h - 1, LVMachineViewHelperSC.STEEL_SHADOW);
        for (int rx = x + 6; rx < x + w - 5; rx += 12) {
            g.fill(rx, y + 5, rx + 3, y + 8, LVMachineViewHelperSC.STEEL_LIGHT);
            g.fill(rx + 1, y + 6, rx + 2, y + 7, LVMachineViewHelperSC.STEEL_DARK);
        }
        if (hasInput) {
            int ox = working ? x + 8 + ((int) (anim * 1.1F)) % Math.max(1, w - 18) : x + w - 14;
            g.fill(ox, y - 4, ox + 7, y + 1, 0xFF7D5840);
            g.fill(ox + 1, y - 3, ox + 5, y, 0xFFD97B48);
            g.fill(ox + 2, y - 2, ox + 4, y - 1, 0xFF54C8B4);
        }
    }

    private static void drawProgressCard(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            float progress, boolean working, boolean powerOn, boolean hasWater, MachineMenu menu
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        String head = !powerOn ? "Выкл"
                : !hasWater ? "Нет воды"
                : working ? "Промывка " + Math.round(progress * 100.0F) + "%"
                : "Ожидание";
        int hCol = working ? 0xFF56E8FF : (!powerOn ? GuiHoloSC.IDLE : (!hasWater ? GuiHoloSC.WARN : GuiHoloSC.LABEL));
        TextFitSC.draw(g, font, head, x + 4, y + 4, w - 8, hCol);

        GuiHoloSC.bar(g, x + 4, y + 14, w - 8, 6, working ? progress : 0.0F, 12, 0xFF3FD8FF);

        float sec = Math.max(0.1F, menu.getSyncedTotalTicks() / 20.0F);
        String foot = menu.getSyncedEffectiveEuPerTick() + " EU/t · " + String.format("%.1fс", sec);
        TextFitSC.draw(g, font, foot, x + 4, y + 23, w - 8, GuiHoloSC.LABEL);
    }

    private static void drawSprayChamber(
            GuiGraphics g, int x, int y, int w, int h, float anim,
            boolean working, boolean hasWater, boolean hasInput, float progress
    ) {
        // Detailed 2.5D mockup glass-and-steel spray wash chamber
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ResourceLocation tex = (working && hasWater) ? TEX_CHAMBER_ON : TEX_CHAMBER_OFF;
        g.blit(tex, x, y, w, h, 0.0F, 0.0F, 192, 128, 192, 128);
        RenderSystem.disableBlend();

        // Live animated water droplet highlights, splash sparks & rippling sump over the 2.5D chamber
        if (working && hasWater) {
            int[] nozzles = {
                    x + Math.round(w * 0.21F),
                    x + Math.round(w * 0.39F),
                    x + Math.round(w * 0.56F),
                    x + Math.round(w * 0.72F)
            };
            int jetTop = y + Math.round(h * 0.16F);
            int grateY = y + Math.round(h * 0.57F);
            int sumpY = y + Math.round(h * 0.78F);

            for (int i = 0; i < nozzles.length; i++) {
                int nx = nozzles[i];
                int dy = jetTop + (((int) (anim * 2.4F + i * 7)) % Math.max(4, grateY - jetTop - 2));
                g.fill(nx - 1, dy, nx + 1, dy + 3, 0xDDF0FDFF);
                int dy2 = jetTop + (((int) (anim * 2.4F + i * 7 + 11)) % Math.max(4, grateY - jetTop - 2));
                g.fill(nx, dy2, nx + 2, dy2 + 2, 0xAA88ECFF);

                // Animated splash sparkles on the mesh grate
                int sp = ((int) (anim * 1.5F + i * 3)) % 4;
                g.fill(nx - 4 + sp, grateY - 3, nx - 2 + sp, grateY - 1, 0xCCE8FCFF);
                g.fill(nx + 2 - sp, grateY - 4, nx + 4 - sp, grateY - 2, 0xAAD0F8FF);
            }

            // Shimmering water ripples in the bottom sump
            int rip = ((int) (anim * 1.1F)) % 12;
            for (int rx = x + 10 + rip; rx < x + w - 14; rx += 16) {
                g.fill(rx, sumpY, rx + 5, sumpY + 1, 0xAAE2FAFF);
            }
        }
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
                g, font, menu, clearArm, 0, "Бак промывочной воды",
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
