package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class GuiBigSC {

    private static final int BORDER = 0xFF242D35;
    private static final int LIGHT = 0xFFD8E1E8;
    private static final int SHADOW = 0xFF53616D;
    private static final int STEEL_TOP = 0xFFA8B5C0;
    private static final int STEEL_BOTTOM = 0xFF84939F;
    private static final int INSET = 0xFF35434E;
    private static final int TITLE_TEXT = 0xFFEAF8FF;
    private static final int LABEL_TEXT = 0xFF24313B;

    private GuiBigSC() {}

    public static void window(
            GuiGraphics g,
            int x,
            int y,
            boolean hasUpgrades,
            int upgradeSlots
    ) {
        int w = SCMenuLayout.W;
        int h = SCMenuLayout.H;

        g.fill(x, y, x + w, y + h, BORDER);
        g.fillGradient(
                x + 1, y + 1, x + w - 1, y + h - 1,
                STEEL_TOP, STEEL_BOTTOM
        );

        g.fill(x + 1, y + 1, x + w - 1, y + 3, LIGHT);
        g.fill(x + 1, y + 3, x + 3, y + h - 3, LIGHT);
        g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADOW);
        g.fill(x + 3, y + h - 3, x + w - 3, y + h - 1, SHADOW);

        // Dark inset title bar.
        frame(g, x + 4, y + 4, w - 8, 14);
        g.fillGradient(
                x + 5, y + 5, x + w - 5, y + 17,
                0xFF202C36, 0xFF394C59
        );

        // Divider above player inventory.
        int dividerY = y + SCMenuLayout.INV_Y - 14;
        g.fill(x + 7, dividerY, x + w - 7, dividerY + 1, SHADOW);
        g.fill(x + 7, dividerY + 1, x + w - 7, dividerY + 2, LIGHT);

        if (hasUpgrades) {
            int maxSlots = (w - 4 - SCMenuLayout.UPG_X + 1) / 18;
            int count = Math.clamp(upgradeSlots, 0, maxSlots);

            for (int col = 0; col < count; col++) {
                pocket(
                        g,
                        x + SCMenuLayout.UPG_X + col * 18,
                        y + SCMenuLayout.UPG_Y
                );
            }
        }

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                pocket(
                        g,
                        x + SCMenuLayout.INV_X + col * 18,
                        y + SCMenuLayout.INV_Y + row * 18
                );
            }
        }

        for (int col = 0; col < 9; col++) {
            pocket(
                    g,
                    x + SCMenuLayout.INV_X + col * 18,
                    y + SCMenuLayout.HOTBAR_Y
            );
        }
    }

    /**
     * Draws a recessed frame using outer rectangle coordinates.
     */
    public static void frame(GuiGraphics g, int x, int y, int w, int h) {
        if (w < 2 || h < 2) {
            return;
        }

        g.fill(x, y, x + w, y + h, INSET);
        g.fill(x, y, x + w, y + 1, BORDER);
        g.fill(x, y + 1, x + 1, y + h, BORDER);
        g.fill(x + 1, y + h - 1, x + w, y + h, LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, LIGHT);
    }

    /**
     * Coordinates match the 16x16 Slot item origin.
     */
    public static void pocket(GuiGraphics g, int x, int y) {
        frame(g, x - 1, y - 1, 18, 18);
        g.fillGradient(
                x, y, x + 16, y + 16,
                0xFF53616D, 0xFF687884
        );
    }

    public static void titleBar(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            Component title,
            Tier tier
    ) {
        String badge = tier.name();
        int badgeWidth = font.width(badge) + 10;
        int badgeX = x + SCMenuLayout.W - 7 - badgeWidth;
        int badgeY = y + 5;

        g.fill(
                badgeX, badgeY,
                badgeX + badgeWidth, badgeY + 11,
                0xFF14232D
        );

        int color = tierColor(tier);

        g.fill(
                badgeX, badgeY,
                badgeX + 2, badgeY + 11,
                color
        );

        g.drawString(font, badge, badgeX + 6, y + 6, color, false);

        int availableWidth = badgeX - (x + 7) - 4;

        g.drawString(
                font,
                net.minecraft.locale.Language.getInstance().getVisualOrder(
                        font.substrByWidth(title, Math.max(0, availableWidth))
                ),
                x + 7, y + 6,
                TITLE_TEXT, false
        );
    }

    /**
     * Called from renderLabels with menu-local coordinates.
     */
    public static void labels(
            GuiGraphics g,
            Font font,
            @Nullable Component upgradesLabel,
            Component inventoryLabel
    ) {
        if (upgradesLabel != null) {
            g.drawString(
                    font,
                    upgradesLabel,
                    SCMenuLayout.UPG_LABEL_X,
                    SCMenuLayout.UPG_Y + 4,
                    LABEL_TEXT, false
            );
        }

        g.drawString(
                font,
                inventoryLabel,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y - 10,
                LABEL_TEXT, false
        );
    }

    public static boolean isOver(
            int rx,
            int ry,
            int rw,
            int rh,
            double mx,
            double my
    ) {
        return mx >= rx && mx < rx + rw
                && my >= ry && my < ry + rh;
    }

    private static int tierColor(Tier tier) {
        return switch (tier) {
            case LV -> 0xFF91E6A1;
            case MV -> 0xFF78D9FF;
            case HV -> 0xFFFFDD72;
            case EV -> 0xFFFFA45C;
            case IV -> 0xFFFF7979;
            case QV -> 0xFFE199FF;
            case XV -> 0xFFB3A0FF;
            case SV -> 0xFFFFF2FF;
        };
    }
}
