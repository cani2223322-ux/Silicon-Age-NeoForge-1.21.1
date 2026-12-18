package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.SCMenuLayout;
import net.minecraft.Util;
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
    private static final int SUMMARY_TEXT = 0xFF172E3C;
    private static final int SUMMARY_SECONDARY = 0xFF304B5B;

    public static final int CLEAR_W = 11;
    public static final int CLEAR_H = 11;

    private static final long CLEAR_TIMEOUT_MS = 3000L;

    private GuiBigSC() {}

    public static void window(
            GuiGraphics g,
            int x,
            int y,
            boolean hasUpgrades,
            int upgradeSlots
    ) {
        g.drawManaged(() -> {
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
            int dividerY = y + SCMenuLayout.SEPARATOR_Y;

            g.fill(
                    x + 7, dividerY,
                    x + w - 7, dividerY + 1,
                    SHADOW
            );

            g.fill(
                    x + 7, dividerY + 1,
                    x + w - 7, dividerY + 2,
                    LIGHT
            );

            if (hasUpgrades) {
                int count = upgradeSlotCount(upgradeSlots);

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
        });
    }

    /**
     * Draws the extended 248x256 tabbed console window (Quarry, Exo Drill, Force Field).
     */
    public static void windowTall(
            GuiGraphics g,
            int x,
            int y,
            boolean hasUpgrades,
            int upgradeSlots
    ) {
        g.drawManaged(() -> {
            int w = SCMenuLayout.W;
            int h = SCMenuLayout.H_TALL;

            g.fill(x, y, x + w, y + h, BORDER);
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, STEEL_TOP, STEEL_BOTTOM);

            g.fill(x + 1, y + 1, x + w - 1, y + 3, LIGHT);
            g.fill(x + 1, y + 3, x + 3, y + h - 3, LIGHT);
            g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADOW);
            g.fill(x + 3, y + h - 3, x + w - 3, y + h - 1, SHADOW);

            frame(g, x + 4, y + 4, w - 8, 14);
            g.fillGradient(x + 5, y + 5, x + w - 5, y + 17, 0xFF202C36, 0xFF394C59);

            int dividerY = y + SCMenuLayout.TALL_SEPARATOR_Y;
            g.fill(x + 7, dividerY, x + w - 7, dividerY + 1, SHADOW);
            g.fill(x + 7, dividerY + 1, x + w - 7, dividerY + 2, LIGHT);

            if (hasUpgrades) {
                int count = upgradeSlotCount(upgradeSlots);
                for (int col = 0; col < count; col++) {
                    pocket(g, x + SCMenuLayout.UPG_X + col * 18, y + SCMenuLayout.TALL_UPG_Y);
                }
            }

            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    pocket(g, x + SCMenuLayout.INV_X + col * 18, y + SCMenuLayout.TALL_INV_Y + row * 18);
                }
            }
            for (int col = 0; col < 9; col++) {
                pocket(g, x + SCMenuLayout.INV_X + col * 18, y + SCMenuLayout.TALL_HOTBAR_Y);
            }
        });
    }

    /**
     * Draws a variable-size Silicon Age chassis window with optional player inventory section.
     */
    public static void windowSized(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            int separatorY,
            boolean showInventory,
            int invX,
            int invY,
            int hotbarY
    ) {
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, BORDER);
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, STEEL_TOP, STEEL_BOTTOM);

            g.fill(x + 1, y + 1, x + w - 1, y + 3, LIGHT);
            g.fill(x + 1, y + 3, x + 3, y + h - 3, LIGHT);
            g.fill(x + w - 3, y + 3, x + w - 1, y + h - 1, SHADOW);
            g.fill(x + 3, y + h - 3, x + w - 3, y + h - 1, SHADOW);

            frame(g, x + 4, y + 4, w - 8, 14);
            g.fillGradient(x + 5, y + 5, x + w - 5, y + 17, 0xFF202C36, 0xFF394C59);

            if (showInventory) {
                int dividerY = y + separatorY;
                g.fill(x + 7, dividerY, x + w - 7, dividerY + 1, SHADOW);
                g.fill(x + 7, dividerY + 1, x + w - 7, dividerY + 2, LIGHT);

                for (int row = 0; row < 3; row++) {
                    for (int col = 0; col < 9; col++) {
                        pocket(g, x + invX + col * 18, y + invY + row * 18);
                    }
                }
                for (int col = 0; col < 9; col++) {
                    pocket(g, x + invX + col * 18, y + hotbarY);
                }
            }
        });
    }

    public static void titleBarSized(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            int w,
            Component title,
            Tier tier
    ) {
        String badge = tier.name();
        int badgeWidth = font.width(badge) + 10;
        int badgeX = x + w - 7 - badgeWidth;
        int badgeY = y + 5;

        g.fill(badgeX, badgeY, badgeX + badgeWidth, badgeY + 11, 0xFF14232D);
        int color = tierColor(tier);
        g.fill(badgeX, badgeY, badgeX + 2, badgeY + 11, color);
        g.drawString(font, badge, badgeX + 6, y + 6, color, false);

        int room = Math.max(0, w - 7 - badgeWidth - 7 - 4);
        TextFitSC.draw(g, font, title.getString(), x + 7, y + 6, room, TITLE_TEXT);
    }

    /**
     * Draws a recessed frame using outer rectangle coordinates.
     */
    public static void frame(
            GuiGraphics g, int x, int y, int w, int h
    ) {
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

    /**
     * Available title width excluding tier badge and margins.
     */
    public static int titleRoom(Font font, Tier tier) {
        int badgeWidth = font.width(tier.name()) + 10;

        return Math.max(
                0,
                SCMenuLayout.W - 7 - badgeWidth - 7 - 4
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

        g.drawString(
                font, badge,
                badgeX + 6, y + 6,
                color, false
        );

        TextFitSC.draw(
                g, font, title.getString(),
                x + 7, y + 6,
                titleRoom(font, tier),
                TITLE_TEXT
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
            TextFitSC.draw(
                    g,
                    font,
                    upgradesLabel.getString(),
                    SCMenuLayout.UPG_LABEL_X,
                    SCMenuLayout.UPG_Y + 4,
                    SCMenuLayout.UPG_X - SCMenuLayout.UPG_LABEL_X - 3,
                    LABEL_TEXT
            );
        }

        g.drawString(
                font,
                inventoryLabel,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y - 10,
                LABEL_TEXT,
                false
        );
    }

    public static void labelsTall(
            GuiGraphics g,
            Font font,
            @Nullable Component upgradesLabel,
            Component inventoryLabel
    ) {
        if (upgradesLabel != null) {
            TextFitSC.draw(
                    g,
                    font,
                    upgradesLabel.getString(),
                    SCMenuLayout.UPG_LABEL_X,
                    SCMenuLayout.TALL_UPG_Y + 4,
                    SCMenuLayout.UPG_X - SCMenuLayout.UPG_LABEL_X - 3,
                    LABEL_TEXT
            );
        }
        g.drawString(
                font,
                inventoryLabel,
                SCMenuLayout.INV_X,
                SCMenuLayout.TALL_INV_Y - 10,
                LABEL_TEXT,
                false
        );
    }

    /**
     * Checks upgrade pockets using menu-local mouse coordinates.
     */
    public static boolean overUpgradeSlot(
            int mx, int my, int slots
    ) {
        int count = upgradeSlotCount(slots);

        return count > 0 && isOver(
                SCMenuLayout.UPG_X - 1,
                SCMenuLayout.UPG_Y - 1,
                count * 18,
                18,
                mx,
                my
        );
    }

    private static int upgradeSlotCount(int slots) {
        int maxSlots = (
                SCMenuLayout.W - 4 - SCMenuLayout.UPG_X + 1
        ) / 18;

        return Math.clamp(slots, 0, maxSlots);
    }

    /**
     * Upgrade summary in menu-local coordinates.
     * The reserved summary region starts after four upgrade slots.
     */
    public static void drawUpgradeSummary(
            GuiGraphics g,
            Font font,
            String line1,
            @Nullable String line2
    ) {
        int x = SCMenuLayout.UPG_TEXT_X;
        int y = SCMenuLayout.UPG_Y;
        int w = SCMenuLayout.UPG_TEXT_W;

        TextFitSC.draw(
                g, font, line1,
                x, y, w,
                SUMMARY_TEXT
        );

        if (line2 != null && !line2.isEmpty()) {
            TextFitSC.draw(
                    g, font, line2,
                    x, y + 9, w,
                    SUMMARY_SECONDARY
            );
        }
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

    /**
     * Draws an 11x11 tank-clear button.
     * Coordinates refer to its outer top-left corner.
     */
    public static void drawClearButton(
            GuiGraphics g,
            int x,
            int y,
            boolean armed,
            boolean hovered
    ) {
        int border;
        int topCol;
        int botCol;
        int hiBevel;
        int shBevel;
        int glyph;

        if (armed) {
            // Approved Variant 1 armed state: glowing orange-red beveled X.
            border = hovered ? 0xFFFFC49A : 0xFFFF6E38;
            topCol = hovered ? 0xFFFF7D3B : 0xFFE85224;
            botCol = hovered ? 0xFFD03B1A : 0xFFB82914;
            hiBevel = 0xFFFFA86C;
            shBevel = 0xFF7D180C;
            glyph = 0xFF280B06;
        } else {
            // Approved Variant 1 idle state: riveted steel beveled X.
            border = hovered ? 0xFF8BD4F0 : 0xFF1E242C;
            topCol = hovered ? 0xFF7E8A98 : 0xFF6B737E;
            botCol = hovered ? 0xFF545E6A : 0xFF474E58;
            hiBevel = hovered ? 0xFFB4C2D0 : 0xFF9AA3AE;
            shBevel = 0xFF31373F;
            glyph = hovered ? 0xFF10161C : 0xFF1E242C;
        }

        g.fill(x, y, x + CLEAR_W, y + CLEAR_H, border);
        g.fillGradient(x + 1, y + 1, x + CLEAR_W - 1, y + CLEAR_H - 1, topCol, botCol);
        g.fill(x + 1, y + 1, x + CLEAR_W - 1, y + 2, hiBevel);
        g.fill(x + 1, y + 1, x + 2, y + CLEAR_H - 1, hiBevel);
        g.fill(x + 1, y + CLEAR_H - 2, x + CLEAR_W - 1, y + CLEAR_H - 1, shBevel);
        g.fill(x + CLEAR_W - 2, y + 1, x + CLEAR_W - 1, y + CLEAR_H - 1, shBevel);

        // Pixel-perfect cross (X).
        for (int i = 0; i < 5; i++) {
            g.fill(x + 3 + i, y + 3 + i, x + 4 + i, y + 4 + i, glyph);
            g.fill(x + 7 - i, y + 3 + i, x + 8 - i, y + 4 + i, glyph);
        }
    }

    public static boolean isOverClear(
            int bx, int by, double mx, double my
    ) {
        return isOver(bx, by, CLEAR_W, CLEAR_H, mx, my);
    }

    /**
     * Per-screen confirmation state.
     * First click arms a tank for three seconds.
     * Second click on the same tank confirms clearing.
     */
    public static final class ClearArmState {

        private int armedIndex = -1;
        private long armedAt;

        public ClearArmState() {}

        public boolean isArmed(int idx) {
            if (armedIndex < 0) {
                return false;
            }

            long elapsed = Util.getMillis() - armedAt;

            if (elapsed < 0L || elapsed >= CLEAR_TIMEOUT_MS) {
                reset();
                return false;
            }

            return armedIndex == idx;
        }

        /**
         * Returns true only on confirmed second click.
         */
        public boolean click(int idx) {
            if (idx < 0) {
                reset();
                return false;
            }

            if (isArmed(idx)) {
                reset();
                return true;
            }

            armedIndex = idx;
            armedAt = Util.getMillis();

            return false;
        }

        public void reset() {
            armedIndex = -1;
            armedAt = 0L;
        }

        public static void drawClearButton(
                GuiGraphics g,
                int x,
                int y,
                boolean armed,
                boolean hovered
        ) {
            GuiBigSC.drawClearButton(g, x, y, armed, hovered);
        }

        public static boolean isOverClear(
                int bx, int by, double mx, double my
        ) {
            return GuiBigSC.isOverClear(bx, by, mx, my);
        }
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
