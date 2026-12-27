package com.sc.client.gui;

import com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC;
import com.sc.fluid.SCFluidId;
import com.sc.menu.CreativeFluidGeneratorMenu;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Industrial console GUI for the Creative Fluid & Gas Generator (316x252).
 * Batched via g.drawManaged(), shader-safe, 100% Russian labels, Canon 1.7.10 vertical tank gauge.
 */
public class CreativeFluidGeneratorScreen extends ScaledContainerScreenSC<CreativeFluidGeneratorMenu> {
    private static final int W = CreativeFluidGeneratorMenu.GUI_W;
    private static final int H = CreativeFluidGeneratorMenu.GUI_H;

    // Left control panel bounds
    private static final int TANK_X = 14;
    private static final int TANK_Y = 26;
    private static final int BTN_X = 52;
    private static final int BTN_W = 68;
    private static final int PWR_Y = 26;
    private static final int PWR_H = 18;
    private static final int MODE_Y = 48;
    private static final int MODE_H = 20;
    private static final int RATE_Y = 72;
    private static final int RATE_H = 20;

    // Right 3x9 preset grid (27 fluids & gases: Water, Lava + 25 SCFluids)
    private static final int GRID_X = 128;
    private static final int GRID_Y = 24;
    private static final int COLS = 3;
    private static final int CELL_W = 58;
    private static final int CELL_H = 14;
    private static final int CELL_GAP_X = 2;
    private static final int CELL_GAP_Y = 1;

    private static final String[] SHORT_NAMES = {
            "Вода", "Лава",
            "HCl", "SiHCl3", "Водород", "Кислород", "Азот",
            "Аргон", "Криптон", "Фтор", "Фоторезист", "Проявитель",
            "HF", "Фосфин", "BCl3", "Арсин", "Щёлочь",
            "Хлор", "Пар", "Нефть", "Дизель", "Жид. гелий",
            "Дейтерий", "TiCl4", "Тяж. вода", "Синг. мат.", "ZrCl4"
    };

    public CreativeFluidGeneratorScreen(
            CreativeFluidGeneratorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = W;
        this.imageHeight = H;
        this.inventoryLabelX = -1000;
        this.inventoryLabelY = -1000;
        this.titleLabelX = -1000;
        this.titleLabelY = -1000;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        boolean on = menu.isPowerOn();
        int mode = menu.getMode();
        int sel = menu.getSelectedPreset();

        // Pass 1: batched metallic frame, title bar, holo panels, buttons & inventory pockets
        g.drawManaged(() -> {
            // Outer industrial steel window
            g.fill(x, y, x + W, y + H, 0xFF242D35);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFA8B5C0, 0xFF84939F);
            g.fill(x + 1, y + 1, x + W - 1, y + 3, 0xFFD8E1E8);
            g.fill(x + 1, y + 3, x + 3, y + H - 3, 0xFFD8E1E8);
            g.fill(x + W - 3, y + 3, x + W - 1, y + H - 1, 0xFF53616D);
            g.fill(x + 3, y + H - 3, x + W - 3, y + H - 1, 0xFF53616D);

            // Title bar (creative purple-slate accent)
            g.fill(x + 4, y + 4, x + W - 4, y + 18, 0xFF1D1828);
            g.fillGradient(x + 5, y + 5, x + W - 5, y + 17, 0xFF2F2344, 0xFF473366);

            // Left control holo panel
            g.fill(x + 8, y + 21, x + 124, y + 160, 0xFF18222B);
            g.fill(x + 9, y + 22, x + 123, y + 159, 0xFF1E2A35);

            // Right fluid catalog holo panel
            g.fill(x + 125, y + 21, x + W - 8, y + 160, 0xFF18222B);
            g.fill(x + 126, y + 22, x + W - 9, y + 159, 0xFF1C2630);

            // Divider above inventory
            g.fill(x + 7, y + 163, x + W - 7, y + 164, 0xFF53616D);
            g.fill(x + 7, y + 164, x + W - 7, y + 165, 0xFFD8E1E8);

            // Power button
            drawButtonBg(g, x + BTN_X, y + PWR_Y, BTN_W, PWR_H,
                    on ? 0xFF2A6E3B : 0xFF6B2A2A,
                    on ? 0xFF5CE07B : 0xFFE05C5C,
                    inRect(mouseX, mouseY, x + BTN_X, y + PWR_Y, BTN_W, PWR_H));

            // Mode button
            boolean allMode = mode == BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS;
            drawButtonBg(g, x + BTN_X, y + MODE_Y, BTN_W, MODE_H,
                    allMode ? 0xFF4E2D73 : 0xFF284359,
                    allMode ? 0xFFC58CFF : 0xFF69B9E8,
                    inRect(mouseX, mouseY, x + BTN_X, y + MODE_Y, BTN_W, MODE_H));

            // Rate button
            drawButtonBg(g, x + BTN_X, y + RATE_Y, BTN_W, RATE_H,
                    0xFF2B3D4D, 0xFF7BBCE0,
                    inRect(mouseX, mouseY, x + BTN_X, y + RATE_Y, BTN_W, RATE_H));

            // Bucket sample slot pocket
            drawPocket(g, x + CreativeFluidGeneratorMenu.BUCKET_SLOT_X, y + CreativeFluidGeneratorMenu.BUCKET_SLOT_Y);

            // 27 fluid & gas selector cells
            for (int i = 0; i < BlockEntityCreativeFluidGeneratorSC.PRESET_COUNT; i++) {
                int col = i % COLS;
                int row = i / COLS;
                int cx = x + GRID_X + col * (CELL_W + CELL_GAP_X);
                int cy = y + GRID_Y + row * (CELL_H + CELL_GAP_Y);
                boolean active = mode == BlockEntityCreativeFluidGeneratorSC.MODE_SINGLE && sel == i;
                boolean hover = inRect(mouseX, mouseY, cx, cy, CELL_W, CELL_H);
                int bg = active ? 0xFF334E68 : (hover ? 0xFF2A3B4A : 0xFF202B36);
                int border = active ? 0xFF7FD9FF : (hover ? 0xFF557794 : 0xFF2E3C49);
                g.fill(cx, cy, cx + CELL_W, cy + CELL_H, border);
                g.fill(cx + 1, cy + 1, cx + CELL_W - 1, cy + CELL_H - 1, bg);

                int swatch = presetColor(i);
                g.fill(cx + 2, cy + 2, cx + 9, cy + CELL_H - 2, 0xFF0E141A);
                g.fill(cx + 3, cy + 3, cx + 8, cy + CELL_H - 3, swatch);
            }

            // Player inventory pockets (3x9 + hotbar)
            int ix = x + CreativeFluidGeneratorMenu.INV_X;
            int iy = y + CreativeFluidGeneratorMenu.INV_Y;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 9; col++) {
                    drawPocket(g, ix + col * 18, iy + row * 18);
                }
            }
            for (int col = 0; col < 9; col++) {
                drawPocket(g, ix + col * 18, iy + 58);
            }
        });

        // Pass 2 (outside drawManaged!): Canon 1.7.10 vertical tank gauge with real fluid sprite
        FluidStack shown = menu.getSyncedFluid();
        GuiTankGaugeSC.draw(g, x + TANK_X, y + TANK_Y, shown, 10_000, null, false);

        // Text labels
        g.drawString(font, "Творческий генератор жидкостей и газов", x + 10, y + 8, 0xFFF3E8FF, false);

        String pwrText = on ? "ВКЛ" : "ВЫКЛ";
        g.drawCenteredString(font, pwrText, x + BTN_X + BTN_W / 2, y + PWR_Y + 5,
                on ? 0xFFD9FFE2 : 0xFFFFD6D6);

        boolean allMode = mode == BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS;
        g.drawCenteredString(font, allMode ? "Все в завод" : "1 жидкость",
                x + BTN_X + BTN_W / 2, y + MODE_Y + 6, allMode ? 0xFFF2D9FF : 0xFFD9F2FF);

        g.drawCenteredString(font, formatRate(menu.getRateMbPerTick()),
                x + BTN_X + BTN_W / 2, y + RATE_Y + 6, 0xFFE6F4FF);

        // Telemetry & bucket hint under left controls
        g.drawString(font, "Поток: " + formatRate(menu.getLastPushedMb()), x + 14, y + 100, 0xFF9AC8E0, false);
        g.drawString(font, "Ведро /", x + 14, y + 129, 0xFFB8C9D6, false);
        g.drawString(font, "образец:", x + 14, y + 139, 0xFFB8C9D6, false);

        String curName = allMode ? "Режим: все реагенты"
                : (shown.isEmpty() ? "Не выбрано" : shown.getHoverName().getString());
        g.drawString(font, trimWidth(curName, 108), x + 14, y + 112,
                allMode ? 0xFFD9A6FF : 0xFF8BE2FF, false);

        // 27 fluid & gas button captions
        for (int i = 0; i < BlockEntityCreativeFluidGeneratorSC.PRESET_COUNT; i++) {
            int col = i % COLS;
            int row = i / COLS;
            int cx = x + GRID_X + col * (CELL_W + CELL_GAP_X);
            int cy = y + GRID_Y + row * (CELL_H + CELL_GAP_Y);
            boolean active = mode == BlockEntityCreativeFluidGeneratorSC.MODE_SINGLE && sel == i;
            String label = i < SHORT_NAMES.length ? SHORT_NAMES[i] : ("#" + i);
            g.drawString(font, trimWidth(label, CELL_W - 12), cx + 11, cy + 3,
                    active ? 0xFFFFFFFF : 0xFFC5D5E2, false);
        }
    }

    @Override protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderScaled(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        renderCustomTooltips(g, mouseX, mouseY);
    }

    private void renderCustomTooltips(GuiGraphics g, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        if (inRect(mouseX, mouseY, x + BTN_X, y + MODE_Y, BTN_W, MODE_H)) {
            List<Component> tip = List.of(
                    Component.literal("Режим выдачи").withStyle(ChatFormatting.LIGHT_PURPLE),
                    Component.literal("1 жидкость: бесконечно льёт выбранную жидкость/газ.").withStyle(ChatFormatting.GRAY),
                    Component.literal("Все в завод: сам заливает все рабочие реагенты").withStyle(ChatFormatting.AQUA),
                    Component.literal("в подключённый жидкостный люк любого завода.").withStyle(ChatFormatting.AQUA)
            );
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }

        if (inRect(mouseX, mouseY, x + BTN_X, y + RATE_Y, BTN_W, RATE_H)) {
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Скорость автоподачи во все соседние стороны").withStyle(ChatFormatting.AQUA),
                    Component.literal("Клик: 100 / 1 000 / 10 000 / 100 000 mB/t").withStyle(ChatFormatting.GRAY)
            ), mouseX, mouseY);
            return;
        }

        if (inRect(mouseX, mouseY, x + TANK_X, y + TANK_Y, GuiTankGaugeSC.WIDTH, GuiTankGaugeSC.HEIGHT)) {
            FluidStack fs = menu.getSyncedFluid();
            List<Component> tip = new ArrayList<>();
            if (menu.getMode() == BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS) {
                tip.add(Component.literal("Все жидкости и газы Silicon Age").withStyle(ChatFormatting.LIGHT_PURPLE));
                tip.add(Component.literal("Бесконечный источник (26 реагентов)").withStyle(ChatFormatting.GRAY));
            } else if (!fs.isEmpty()) {
                tip.add(fs.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                tip.add(Component.literal("Запас: бесконечно").withStyle(ChatFormatting.GRAY));
            }
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }

        for (int i = 0; i < BlockEntityCreativeFluidGeneratorSC.PRESET_COUNT; i++) {
            int col = i % COLS;
            int row = i / COLS;
            int cx = x + GRID_X + col * (CELL_W + CELL_GAP_X);
            int cy = y + GRID_Y + row * (CELL_H + CELL_GAP_Y);
            if (inRect(mouseX, mouseY, cx, cy, CELL_W, CELL_H)) {
                Fluid f = BlockEntityCreativeFluidGeneratorSC.presetFluid(i);
                FluidStack fs = new FluidStack(f, 1000);
                boolean gas = i >= 2 && SCFluidId.values()[i - 2].isGaseous();
                boolean acid = i >= 2 && SCFluidId.values()[i - 2].isCorrosive();
                List<Component> tip = new ArrayList<>();
                tip.add(fs.getHoverName().copy().withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal(gas ? "Тип: газ" : "Тип: жидкость")
                        .withStyle(gas ? ChatFormatting.AQUA : ChatFormatting.GREEN));
                if (acid) {
                    tip.add(Component.literal("Агрессивная среда (нужна PTFE-труба)")
                            .withStyle(ChatFormatting.YELLOW));
                }
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
                return;
            }
        }
    }

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            int mx = (int) mouseX;
            int my = (int) mouseY;
            int x = leftPos;
            int y = topPos;

            if (inRect(mx, my, x + BTN_X, y + PWR_Y, BTN_W, PWR_H)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), CreativeFluidGeneratorMenu.BTN_POWER, 0);
                return true;
            }
            if (inRect(mx, my, x + BTN_X, y + MODE_Y, BTN_W, MODE_H)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), CreativeFluidGeneratorMenu.BTN_MODE, 0);
                return true;
            }
            if (inRect(mx, my, x + BTN_X, y + RATE_Y, BTN_W, RATE_H)) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), CreativeFluidGeneratorMenu.BTN_RATE, 0);
                return true;
            }

            for (int i = 0; i < BlockEntityCreativeFluidGeneratorSC.PRESET_COUNT; i++) {
                int col = i % COLS;
                int row = i / COLS;
                int cx = x + GRID_X + col * (CELL_W + CELL_GAP_X);
                int cy = y + GRID_Y + row * (CELL_H + CELL_GAP_Y);
                if (inRect(mx, my, cx, cy, CELL_W, CELL_H)) {
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            CreativeFluidGeneratorMenu.BTN_SELECT_PRESET, i);
                    return true;
                }
            }
        }
        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    private static void drawButtonBg(GuiGraphics g, int x, int y, int w, int h, int fill, int accent, boolean hover) {
        g.fill(x, y, x + w, y + h, hover ? 0xFFFFFFFF : accent);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, 0x33FFFFFF);
    }

    private static void drawPocket(GuiGraphics g, int slotX, int slotY) {
        g.fill(slotX - 1, slotY - 1, slotX + 17, slotY + 17, 0xFF35434E);
        g.fill(slotX, slotY, slotX + 16, slotY + 16, 0xFF8B99A4);
        g.fill(slotX, slotY, slotX + 16, slotY + 1, 0xFF53616D);
        g.fill(slotX, slotY, slotX + 1, slotY + 16, 0xFF53616D);
    }

    private static int presetColor(int preset) {
        if (preset == 0) return 0xFF3E7EF5;
        if (preset == 1) return 0xFFFF6818;
        int sc = preset - 2;
        SCFluidId[] all = SCFluidId.values();
        if (sc >= 0 && sc < all.length) {
            return all[sc].colorArgb();
        }
        return 0xFF80C8FF;
    }

    private static String formatRate(long mb) {
        if (mb >= 1000L && mb % 1000L == 0L) {
            return (mb / 1000L) + "k mB/t";
        }
        return mb + " mB/t";
    }

    private String trimWidth(String text, int maxW) {
        if (font.width(text) <= maxW) return text;
        String t = text;
        while (t.length() > 1 && font.width(t + ".") > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + ".";
    }

    private static boolean inRect(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
