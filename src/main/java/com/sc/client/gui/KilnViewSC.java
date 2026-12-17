package com.sc.client.gui;

import com.sc.machine.MachineType;
import com.sc.menu.MachineMenu;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Approved Variant 1 GUI for Kiln (№ 12 Печь обжига, LV):
 * - Left: 3 input slots (14/34/54, 29), animated warm-orange segmented downward arrow
 *   with "Обжиг N%", and 3 output slots (14/34/54, 89).
 * - Right top: 5 product badges (Кремний / Уголь / Кирпич / Керам. / Кварц) auto-highlighting
 *   the active input/output product.
 * - Right center: riveted brick vaulted kiln cutaway with open arch, ceramic kiln shelves,
 *   crucibles/bricks, glowing ember bed & live flickering fire when active.
 * - Right bottom: live trapezoid firing curve graph (Нагрев · Выдержка · 1100C / Охлаждение)
 *   with glowing traveling temperature marker dot.
 */
final class KilnViewSC {

    private static final String[] BADGES = {"Кремний", "Уголь", "Кирпич", "Керам.", "Кварц"};
    private static final int[] BADGE_ACCENT = {0xFF56E4FF, 0xFF9098A4, 0xFFD9643A, 0xFFE2A854, 0xFFE8ECF2};

    private KilnViewSC() {
    }

    static boolean handles(MachineType type) {
        return type == MachineType.KILN;
    }

    static void renderBg(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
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

        // Left middle: segmented warm-orange downward arrow + "Обжиг N%"
        LVMachineViewHelperSC.drawDownArrow(
                g, x + 32, y + 53, 27, progress, working, 0xFFFF9A2E, 0xFF3A281E
        );
        String pct = working ? Math.round(progress * 100.0F) + "%" : (powerOn ? "0%" : "Выкл");
        TextFitSC.draw(g, font, "Обжиг", x + 42, y + 57, 30, working ? 0xFFFFBA5A : GuiHoloSC.LABEL);
        TextFitSC.draw(g, font, pct, x + 42, y + 67, 30, working ? 0xFFFFE090 : GuiHoloSC.IDLE);

        // Vertical cyan divider
        g.fill(x + 76, y + 25, x + 77, y + 112, 0xFF1F4D60);

        // Right top: 5 product badges
        int activeBadge = detectProductBadge(menu);
        int bx = x + 80;
        int bw = 24;
        for (int i = 0; i < BADGES.length; i++) {
            int px = bx + i * 25;
            boolean sel = (i == activeBadge);
            g.fill(px, y + 24, px + bw, y + 35, sel ? BADGE_ACCENT[i] : 0xFF1F3848);
            g.fill(px + 1, y + 25, px + bw - 1, y + 34, sel ? 0xFF102A3A : 0xFF0A1722);
            TextFitSC.drawCentered(
                    g, font, BADGES[i], px + bw / 2, y + 27, bw - 2,
                    sel ? 0xFFFFFFFF : GuiHoloSC.LABEL
            );
        }

        // Right center: riveted brick vaulted kiln cutaway
        drawVaultedKiln(g, x + 86, y + 38, 114, 41, anim, working, powerOn);

        // Right bottom: firing curve graph
        drawFiringCurve(g, font, x + 80, y + 82, 124, 30, progress, working, powerOn);
    }

    private static int detectProductBadge(MachineMenu menu) {
        for (int s = 0; s < 6; s++) {
            ItemStack st = menu.getSlot(s).getItem();
            if (st.isEmpty()) continue;
            String id = BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            if (id.contains("silicon") || id.contains("ingot_si")) return 0;
            if (id.contains("coal") || id.contains("coke") || id.contains("charcoal")) return 1;
            if (id.contains("brick") || id.contains("clay")) return 2;
            if (id.contains("ceramic") || id.contains("terracotta") || id.contains("crucible")) return 3;
            if (id.contains("quartz") || id.contains("sand") || id.contains("glass")) return 4;
        }
        return menu.isSyncedWorking() ? 0 : -1;
    }

    private static void drawVaultedKiln(
            GuiGraphics g, int x, int y, int w, int h, float anim, boolean working, boolean powerOn
    ) {
        Gui25DSceneSC.draw(g, "kiln", 176, 112,
                x, y, w, h, working, powerOn);

        if (!working) return;

        int cx = x + w / 2;
        int fireY = y + h * 3 / 4;

        for (int i = -1; i <= 1; i++) {
            float phase = anim + i * 5.3F;
            int radius = 5 + (int) Math.round(Math.sin(phase * 0.63D));
            Gui25DSceneSC.drawPulseAura(
                    g, cx + i * 10, fireY, radius, phase, 0xFFFF6014
            );
        }

        for (int i = 0; i < 8; i++) {
            int rise = (int) (anim * 0.8F + i * 4.7F) % 13;
            int ex = cx - 14 + i * 4
                    + (int) Math.round(Math.sin(anim * 0.42D + i) * 1.5D);
            int ey = fireY - rise;
            int alpha = 240 - rise * 15;
            int rgb = rise < 5 ? 0xFFE478 : 0xFF8628;
            g.fill(ex, ey, ex + 1, ey + 2, (alpha << 24) | rgb);
        }
    }

    private static void drawFiringCurve(
            GuiGraphics g, Font font, int x, int y, int w, int h,
            float progress, boolean working, boolean powerOn
    ) {
        LVMachineViewHelperSC.drawCard(g, x, y, w, h);
        int gx = x + 4;
        int gy = y + 3;
        int gw = w - 8;
        int gh = 16;

        // Subtle grid
        g.fill(gx, gy + gh - 1, gx + gw, gy + gh, 0xFF1A3A4A);
        g.fill(gx, gy, gx + 1, gy + gh, 0xFF1A3A4A);
        for (int cx = gx + 16; cx < gx + gw; cx += 16) {
            g.fill(cx, gy, cx + 1, gy + gh, 0xFF0E2330);
        }

        // Trapezoid firing curve: 0..25% ramp up, 25..78% plateau, 78..100% ramp down
        int p1 = gw / 4;
        int p2 = gw * 78 / 100;
        int curX = working ? Math.round(progress * (gw - 1)) : -1;

        for (int i = 0; i < gw; i++) {
            float cyNorm;
            if (i < p1) {
                cyNorm = (float) i / Math.max(1, p1);
            } else if (i <= p2) {
                cyNorm = 1.0F;
            } else {
                cyNorm = 1.0F - (float) (i - p2) / Math.max(1, gw - p2);
            }
            int py = gy + gh - 2 - Math.round(cyNorm * (gh - 4));
            boolean passed = working && i <= curX;
            int col = passed ? 0xFFFF8828 : (powerOn ? 0xFF6A3A24 : 0xFF283844);
            g.fill(gx + i, py, gx + i + 1, py + 2, col);
        }

        if (working && curX >= 0) {
            float cyNorm = curX < p1 ? (float) curX / Math.max(1, p1)
                    : (curX <= p2 ? 1.0F : 1.0F - (float) (curX - p2) / Math.max(1, gw - p2));
            int dotY = gy + gh - 2 - Math.round(cyNorm * (gh - 4));
            g.fill(gx + curX - 2, dotY - 2, gx + curX + 3, dotY + 3, 0x66FFD85A);
            g.fill(gx + curX - 1, dotY - 1, gx + curX + 2, dotY + 2, 0xFFFFF08A);
        }

        String phase;
        int tempC;
        if (!powerOn) {
            phase = "Печь выключена · 20°C";
        } else if (!working) {
            phase = "Готова к обжигу · 20°C";
        } else if (progress < 0.25F) {
            tempC = 20 + Math.round((progress / 0.25F) * 1080.0F);
            phase = "Нагрев · " + tempC + "°C";
        } else if (progress <= 0.78F) {
            phase = "Нагрев · Выдержка · 1100°C";
        } else {
            tempC = 1100 - Math.round(((progress - 0.78F) / 0.22F) * 750.0F);
            phase = "Охлаждение · " + tempC + "°C";
        }
        TextFitSC.drawCentered(
                g, font, phase, x + w / 2, y + h - 9, w - 6,
                working ? 0xFFE6F4FF : GuiHoloSC.LABEL
        );
    }

    static boolean renderTooltip(
            GuiGraphics g,
            Font font,
            MachineMenu menu,
            GuiPowerSC powerWidget,
            @Nullable Slot hoveredSlot,
            int x,
            int y,
            int mouseX,
            int mouseY
    ) {
        return LVMachineViewHelperSC.renderCommonTooltips(
                g, font, menu, powerWidget, hoveredSlot, x, y, mouseX, mouseY
        );
    }
}
