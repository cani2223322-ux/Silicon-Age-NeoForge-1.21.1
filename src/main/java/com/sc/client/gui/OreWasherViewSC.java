package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.sc.SiliconAgeMod;
import com.sc.init.SCContent4;
import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import com.sc.recipe.MachineRecipe;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 3 GUI for Ore Washer (№ 11 Промыватель руды, LV):
 * - Left: Canon 1.7.10 water tank (x=11..31, y=26..94) + 2-click clear button (y=97)
 * - Overhead steel water pipe with glowing blue sight-glass feeding 4 spray nozzles
 * - Upper-middle: 3 input slots (46/66/86, 40) above an animated steel ore belt conveyor
 * - Lower-middle: "Промывка · N%" card with 12-segment cyan bar + EU/t & cycle time
 * - Right: 2.5D glass-and-steel spray chamber cutaway with 4 live water jets, live looping
 *   real Minecraft crushed -> purified ore items riding the conveyor into the shower,
 *   washing under the 4 jets, and exiting toward the 3 output slots (128/148/168, 91).
 */
final class OreWasherViewSC {

    private static final ResourceLocation TEX_CHAMBER_ON = ResourceLocation.fromNamespaceAndPath(
            SiliconAgeMod.MODID, "textures/gui/scenes/ore_washer_chamber_on.png"
    );
    private static final ResourceLocation TEX_CHAMBER_OFF = ResourceLocation.fromNamespaceAndPath(
            SiliconAgeMod.MODID, "textures/gui/scenes/ore_washer_chamber_off.png"
    );

    private static final int TANK_X = 11, TANK_Y = 26, TANK_W = 20, TANK_H = 68;
    private static final int CLEAR_X = 15, CLEAR_Y = 97;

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
        ItemStack inputOre = findInputOre(menu);
        ItemStack outputOre = inputOre.isEmpty() ? ItemStack.EMPTY : findOutputOre(menu, inputOre);

        double mx = mouseX - x;
        double my = mouseY - y;

        // Left Canon 1.7.10 water tank + 2-click clear button.
        LVMachineViewHelperSC.drawCompactTankWithClear(
                g, menu, clearArm, 0, x, y,
                TANK_X, TANK_Y, TANK_W, TANK_H, CLEAR_X, CLEAR_Y, mx, my
        );

        // Overhead steel pipe from tank to spray nozzles + blue flow sight-glass.
        int py = y + 25;
        g.fill(x + TANK_X + TANK_W, py, x + 195, py + 4, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + TANK_X + TANK_W, py, x + 195, py + 1, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + TANK_X + TANK_W, py + 3, x + 195, py + 4, LVMachineViewHelperSC.STEEL_DARK);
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
        drawConveyor(g, x + 35, y + 61, 80, 9, anim, working);

        // Lower-left progress & telemetry card.
        drawProgressCard(g, font, x + PROG_X, y + PROG_Y, PROG_W, PROG_H, progress, working, powerOn, hasWater, menu);

        // Right 2.5D glass-and-steel spray chamber cutaway (base shell).
        drawSprayChamberBase(g, x + CHAMBER_X, y + CHAMBER_Y, CHAMBER_W, CHAMBER_H, working, hasWater);

        // Live circular animation of real crushed -> purified ore moving on conveyor -> under shower -> out!
        drawOreWashStream(g, x, y, anim, working, hasWater, inputOre, outputOre);

        // Foreground water jet highlights, splashes & sump ripples rendered IN FRONT of the washing ore.
        if (working && hasWater) {
            drawSprayOverlay(g, x + CHAMBER_X, y + CHAMBER_Y, CHAMBER_W, CHAMBER_H, anim);
        }
    }

    private static ItemStack findInputOre(MachineMenu menu) {
        for (int i = 0; i < 3; i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (!st.isEmpty()) {
                return st;
            }
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack findOutputOre(MachineMenu menu, ItemStack inputOre) {
        for (int i = 3; i < 6; i++) {
            ItemStack st = menu.getSlot(i).getItem();
            if (!st.isEmpty()) {
                return st;
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.level != null) {
            for (RecipeHolder<MachineRecipe> holder
                    : mc.level.getRecipeManager().getAllRecipesFor(SCContent4.MACHINE_RECIPE_TYPE.get())) {
                MachineRecipe r = holder.value();
                if (r.machineType() != MachineType.ORE_WASHER || r.itemInputs().isEmpty() || r.itemOutputs().isEmpty()) {
                    continue;
                }
                if (r.itemInputs().get(0).ingredient().test(inputOre)) {
                    return r.itemOutputs().get(0);
                }
            }
        }
        return inputOre;
    }

    private static void drawConveyor(GuiGraphics g, int x, int y, int w, int h, float anim, boolean working) {
        g.fill(x, y, x + w, y + h, LVMachineViewHelperSC.STEEL_DARK);
        g.fill(x + 1, y + 1, x + w - 1, y + 4, 0xFF424B56);
        int shift = working ? ((int) (anim * 0.9F)) % 6 : 0;
        for (int tx = x + 2 + shift; tx < x + w - 2; tx += 6) {
            g.fill(tx, y + 1, tx + 2, y + 4, 0xFF6B7785);
        }
        g.fill(x + 1, y + 4, x + w - 1, y + h - 1, LVMachineViewHelperSC.STEEL_SHADOW);
        for (int rx = x + 6; rx < x + w - 5; rx += 12) {
            g.fill(rx, y + 5, rx + 3, y + 8, LVMachineViewHelperSC.STEEL_LIGHT);
            g.fill(rx + 1, y + 6, rx + 2, y + 7, LVMachineViewHelperSC.STEEL_DARK);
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

    private static void drawSprayChamberBase(
            GuiGraphics g, int x, int y, int w, int h, boolean working, boolean hasWater
    ) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        ResourceLocation tex = (working && hasWater) ? TEX_CHAMBER_ON : TEX_CHAMBER_OFF;
        g.blit(tex, x, y, w, h, 0.0F, 0.0F, 192, 128, 192, 128);
        RenderSystem.disableBlend();
    }

    /**
     * Renders real Minecraft crushed ore items moving continuously in a loop:
     * conveyor (x+40 -> x+114) -> enters glass chamber under 4 water jets (x+117 -> x+186),
     * transforms into purified ore mid-shower -> exits down toward the output slots!
     */
    private static void drawOreWashStream(
            GuiGraphics g,
            int x,
            int y,
            float anim,
            boolean working,
            boolean hasWater,
            ItemStack inputOre,
            ItemStack outputOre
    ) {
        if (inputOre.isEmpty()) {
            return;
        }

        if (!working || !hasWater) {
            // Idle: show real crushed ore waiting on the conveyor belt
            drawMiniItem(g, inputOre, x + 88.0F, y + 52.0F, 0.72F);
            return;
        }

        // Two staggered ore pieces on a seamless 3.6s loop so the belt & shower run continuously
        float basePhase = (Util.getMillis() % 3600L) / 3600.0F;
        for (int k = 0; k < 2; k++) {
            float p = (basePhase + k * 0.5F) % 1.0F;
            if (p < 0.34F) {
                // Stage 1: Riding conveyor from input zone into left chamber port
                float u = p / 0.34F;
                float dropY = u < 0.14F ? (1.0F - u / 0.14F) * -4.0F : 0.0F;
                float ix = x + 40.0F + u * 73.0F;
                float iy = y + 52.0F + dropY;
                g.enableScissor(x + 36, y + 46, x + CHAMBER_X + 3, y + 66);
                try {
                    drawMiniItem(g, inputOre, ix, iy, 0.72F);
                } finally {
                    g.disableScissor();
                }
            } else if (p < 0.84F) {
                // Stage 2: Inside glass spray chamber gliding along mesh grate under all 4 water jets
                float u = (p - 0.34F) / 0.50F;
                float ix = x + CHAMBER_X + 4.0F + u * 71.0F;
                float bob = (float) Math.sin(u * Math.PI * 8.0) * 0.6F;
                float iy = y + 51.5F + bob;
                ItemStack shown = p >= 0.58F ? outputOre : inputOre;

                g.enableScissor(x + CHAMBER_X + 4, y + CHAMBER_Y + 12, x + CHAMBER_X + CHAMBER_W - 14, y + CHAMBER_Y + 46);
                try {
                    drawMiniItem(g, shown, ix, iy, 0.72F);
                } finally {
                    g.disableScissor();
                }

                // Bright sparkling wash flash right when crushed ore turns purified mid-shower
                if (p >= 0.55F && p <= 0.64F) {
                    int fx = Math.round(ix + 5);
                    int fy = Math.round(iy + 4);
                    g.fill(fx - 4, fy - 4, fx + 5, fy + 5, 0x55A8F8FF);
                    g.fill(fx - 2, fy - 2, fx + 3, fy + 3, 0xAAE8FFFF);
                }
            } else {
                // Stage 3: Clean purified ore exiting chamber toward the output slots below
                float u = (p - 0.84F) / 0.16F;
                float ix = x + CHAMBER_X + 75.0F - u * 4.0F;
                float iy = y + 52.0F + u * 26.0F;
                g.enableScissor(x + CHAMBER_X + 4, y + CHAMBER_Y + 24, x + CHAMBER_X + CHAMBER_W - 4, y + 88);
                try {
                    drawMiniItem(g, outputOre, ix, iy, 0.72F * (1.0F - u * 0.28F));
                } finally {
                    g.disableScissor();
                }
            }
        }
    }

    private static void drawMiniItem(GuiGraphics g, ItemStack stack, float x, float y, float scale) {
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 0.0F);
        pose.scale(scale, scale, 1.0F);
        g.renderItem(stack, 0, 0);
        pose.popPose();
    }

    private static void drawSprayOverlay(GuiGraphics g, int x, int y, int w, int h, float anim) {
        PoseStack pose = g.pose();
        pose.pushPose();
        // Draw sparkling shower water & splashes cleanly IN FRONT of the moving ore items
        pose.translate(0.0F, 0.0F, 220.0F);

        int[] nozzles = {
                x + Math.round(w * 0.21F),
                x + Math.round(w * 0.39F),
                x + Math.round(w * 0.56F),
                x + Math.round(w * 0.72F)
        };
        int jetTop = y + Math.round(h * 0.16F);
        int grateY = y + Math.round(h * 0.59F);
        int sumpY = y + Math.round(h * 0.78F);

        for (int i = 0; i < nozzles.length; i++) {
            int nx = nozzles[i];
            // Translucent falling water curtain streak in front of the ore
            g.fill(nx - 1, jetTop, nx + 2, grateY, 0x3888E8FF);
            int dy = jetTop + (((int) (anim * 2.4F + i * 7)) % Math.max(4, grateY - jetTop - 2));
            g.fill(nx - 1, dy, nx + 1, dy + 3, 0xE6F0FDFF);
            int dy2 = jetTop + (((int) (anim * 2.4F + i * 7 + 11)) % Math.max(4, grateY - jetTop - 2));
            g.fill(nx, dy2, nx + 2, dy2 + 2, 0xBB88ECFF);

            // Animated splash sparkles on the mesh grate
            int sp = ((int) (anim * 1.5F + i * 3)) % 4;
            g.fill(nx - 4 + sp, grateY - 3, nx - 2 + sp, grateY - 1, 0xDDE8FCFF);
            g.fill(nx + 2 - sp, grateY - 4, nx + 4 - sp, grateY - 2, 0xBBD0F8FF);
        }

        // Shimmering water ripples in the bottom sump
        int rip = ((int) (anim * 1.1F)) % 12;
        for (int rx = x + 10 + rip; rx < x + w - 14; rx += 16) {
            g.fill(rx, sumpY, rx + 5, sumpY + 1, 0xBBE2FAFF);
        }

        pose.popPose();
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
