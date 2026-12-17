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
        // Outer vaulted brick silhouette
        g.fill(x + 10, y, x + w - 10, y + 4, 0xFF8C4630);
        g.fill(x + 4, y + 4, x + w - 4, y + 9, 0xFF7B3C29);
        g.fill(x, y + 9, x + w, y + h, 0xFF6B3222);

        // Brick courses texture
        for (int by = y + 10; by < y + h - 2; by += 5) {
            g.fill(x + 1, by, x + w - 1, by + 1, 0xFF442018);
            int off = ((by - y) / 5) % 2 == 0 ? 0 : 6;
            for (int bx = x + 4 + off; bx < x + w - 4; bx += 12) {
                g.fill(bx, by, bx + 1, Math.min(y + h - 1, by + 5), 0xFF442018);
            }
        }

        // Steel reinforcing bands & rivets
        g.fill(x, y + 9, x + 5, y + h, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + w - 5, y + 9, x + w, y + h, LVMachineViewHelperSC.STEEL_MID);
        g.fill(x + 6, y + 4, x + w - 6, y + 7, LVMachineViewHelperSC.STEEL_LIGHT);
        g.fill(x + 2, y + h - 3, x + w - 2, y + h, LVMachineViewHelperSC.STEEL_DARK);

        // Interior firebox arch
        int ix = x + 10;
        int iy = y + 10;
        int iw = w - 20;
        int ih = h - 14;
        g.fill(ix + 6, iy - 2, ix + iw - 6, iy + 2, working ? 0xFF6A1A10 : 0xFF1A1618);
        g.fill(ix, iy + 2, ix + iw, iy + ih, working ? 0xFF48100A : 0xFF141216);

        if (working) {
            int glow = (int) (Math.sin(anim * 0.45F) * 14);
            int r = Math.clamp(190 + glow, 160, 235);
            int warmBg = 0xFF000000 | (r << 16) | (46 << 8) | 16;
            g.fill(ix + 4, iy + 4, ix + iw - 4, iy + ih - 4, warmBg);

            // Dancing embers & flame tongues at floor
            for (int fx = ix + 4; fx < ix + iw - 4; fx += 5) {
                int fh = 4 + (int) (Math.abs(Math.sin(anim * 0.65F + fx * 0.37F)) * 7);
                g.fill(fx, iy + ih - fh, fx + 3, iy + ih, 0xFFFF6E1A);
                g.fill(fx + 1, iy + ih - Math.max(2, fh - 2), fx + 2, iy + ih, 0xFFFFDF5A);
            }
        } else {
            // Cold/dim embers
            for (int fx = ix + 6; fx < ix + iw - 6; fx += 7) {
                g.fill(fx, iy + ih - 2, fx + 3, iy + ih, powerOn ? 0xFF3E1C14 : 0xFF222024);
            }
        }

        // Two ceramic shelves with pottery/bricks inside the kiln
        int sy = iy + ih - 12;
        g.fill(ix + 6, sy, ix + 42, sy + 2, 0xFF9C7E66);
        g.fill(ix + 10, sy + 2, ix + 13, iy + ih - 2, 0xFF7B624E);
        g.fill(ix + 35, sy + 2, ix + 38, iy + ih - 2, 0xFF7B624E);
        // Crucibles on left shelf
        g.fill(ix + 13, sy - 6, ix + 21, sy, 0xFFB8683C);
        g.fill(ix + 14, sy - 5, ix + 20, sy - 4, working ? 0xFFFFBA68 : 0xFF8C4E2C);
        g.fill(ix + 25, sy - 4, ix + 35, sy, 0xFFA85C34);

        g.fill(ix + 50, sy, ix + iw - 6, sy + 2, 0xFF9C7E66);
        g.fill(ix + 54, sy + 2, ix + 57, iy + ih - 2, 0xFF7B624E);
        g.fill(ix + iw - 12, sy + 2, ix + iw - 9, iy + ih - 2, 0xFF7B624E);
        // Bricks/ingots on right shelf
        g.fill(ix + 55, sy - 4, ix + 67, sy, working ? 0xFFE88642 : 0xFF8A543A);
        g.fill(ix + 70, sy - 4, ix + 82, sy, working ? 0xFF9AAEC4 : 0xFF5A6878);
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
