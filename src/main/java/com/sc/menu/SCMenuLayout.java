package com.sc.menu;

import java.util.function.Function;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Shared server-safe layout coordinates for Silicon Age 248x232 holographic menus.
 * Must NEVER import any client-only class.
 */
public final class SCMenuLayout {

    public static final int W = 248;
    public static final int H = 232;

    public static final int SCREEN_X = 7;
    public static final int SCREEN_Y = 21;
    public static final int SCREEN_W = 202;
    public static final int SCREEN_H = 94;
    public static final int SCREEN_RIGHT = SCREEN_X + SCREEN_W - 3;

    public static final int GAUGE_X = 214;
    public static final int GAUGE_Y = 21;
    public static final int GAUGE_W = 26;
    public static final int GAUGE_H = 94;

    public static final int POWER_W = 15;
    public static final int POWER_BTN_H = 11;
    public static final int POWER_GAUGE_Y = GAUGE_Y + 12;
    public static final int POWER_GAUGE_H = GAUGE_H - 12;

    public static final int UPG_X = 49;
    public static final int UPG_Y = 121;
    public static final int UPG_LABEL_X = 8;
    public static final int UPG_TEXT_X = 124;
    public static final int UPG_TEXT_W = GAUGE_X - 4 - UPG_TEXT_X;
    public static final int SEPARATOR_Y = 141;
    public static final int BATTERY_X = GAUGE_X + 4;
    public static final int BATTERY_Y = UPG_Y;

    public static final int INV_X = 44;
    public static final int INV_Y = 155;
    public static final int HOTBAR_Y = 213;

    // Extended 248x256 tabbed console layout (Quarry, Exo Drill, Force Field).
    public static final int H_TALL = 256;
    public static final int TAB_Y = 20;
    public static final int TAB_H = 13;
    public static final int TALL_SCREEN_Y = 33;
    public static final int TALL_SCREEN_H = 108;
    public static final int TALL_POWER_GAUGE_H = 108;
    public static final int TALL_UPG_Y = 146;
    public static final int TALL_BATTERY_Y = 146;
    public static final int TALL_SEPARATOR_Y = 166;
    public static final int TALL_INV_Y = 180;
    public static final int TALL_HOTBAR_Y = 236;

    // Wide 316x264 Quarry / Exo Drill console (1.7.10 full-height / short-height tabs).
    public static final int QW = 316;
    public static final int QH = 264;
    public static final int Q_SCREEN_X = 8;
    public static final int Q_TAB_Y = 20;
    public static final int Q_TAB_H = 14;
    public static final int Q_SCREEN_Y = 34;
    public static final int Q_SCREEN_W = 268;
    public static final int Q_SCREEN_H_FULL = 222;
    public static final int Q_SCREEN_H_SHORT = 136;
    public static final int Q_GAUGE_X = 282;
    public static final int Q_GAUGE_H = 136;
    public static final int Q_BATTERY_X = Q_GAUGE_X + 4;
    public static final int Q_BATTERY_Y = 178;
    public static final int Q_SEPARATOR_Y = 174;
    public static final int Q_INV_X = 77;
    public static final int Q_INV_Y = 186;
    public static final int Q_HOTBAR_Y = 242;

    public static final int BTN_POWER = 1;
    public static final int BTN_REDSTONE = 2;

    private SCMenuLayout() {
    }

    /**
     * Adds player main inventory (indices 9..35) and hotbar (strictly indices 0..8).
     */
    public static void addPlayerInventory(
            Inventory playerInv,
            int invX,
            int invY,
            int hotbarY,
            Function<Slot, Slot> slotAdder
    ) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                slotAdder.apply(new Slot(playerInv, 9 + row * 9 + col, invX + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            slotAdder.apply(new Slot(playerInv, col, invX + col * 18, hotbarY));
        }
    }
}
