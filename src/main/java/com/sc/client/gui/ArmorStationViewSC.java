package com.sc.client.gui;

import com.sc.energy.Tier;
import com.sc.menu.Phase7MenusSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * № 42. Станция обслуживания брони, MV.
 * Вариант 2. Голограмма бойца с газовыми магистралями.
 */
public class ArmorStationViewSC
        extends AbstractContainerScreen<Phase7MenusSC.ArmorStationMenu> {

    private static final String[] GAS = {
            "He", "O2", "H2", "Ar", "Kr", "D2O", "D2", "СМ"
    };

    private static final String[] GAS_NAMES = {
            "Гелий", "Кислород", "Водород", "Аргон",
            "Криптон", "Тяжёлая вода", "Дейтерий", "СМ"
    };

    private static final String[] ARMOR_NAMES = {
            "Шлем", "Нагрудник", "Поножи", "Ботинки"
    };

    private static final int CAPACITY = 16_000;
    private static final int TANK_X = 120, TANK_Y = 25;
    private static final int TANK_W = 19, TANK_H = 35;
    private static final int TANK_STEP_X = 22, TANK_STEP_Y = 44;

    private static final int INSTALL_X = 12, INSTALL_Y = 97;
    private static final int INSTALL_W = 38, INSTALL_H = 13;
    private static final int HOLO_X = 54, HOLO_Y = 24, HOLO_W = 63, HOLO_H = 88;

    private static final int CYAN = 0xFF72EFFF;
    private static final int GREEN = 0xFF66FFBC;
    private static final int DIM = 0xFF397E96;

    private final GuiPowerSC powerWidget;
    private float yaw3D = -24.0F;
    private float pitch3D = 6.0F;
    private boolean drag3D = false;
    private boolean userRotated3D = false;

    public ArmorStationViewSC(
            Phase7MenusSC.ArmorStationMenu menu,
            Inventory inv,
            Component title
    ) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;

        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.value(2) != 0L; }
            @Override public int getRedstoneMode() {
                return (int) Math.clamp(menu.value(3), 0L, 2L);
            }
            @Override public Tier inputTier() { return Tier.MV; }
            @Override public Tier lineTier() { return null; }
            @Override public boolean acceptsAnyVoltage() { return false; }
        });
    }

    private boolean powerOn() {
        return menu.value(2) != 0L;
    }

    private static int tankX(int index) {
        return TANK_X + index % 4 * TANK_STEP_X;
    }

    private static int tankY(int index) {
        return TANK_Y + index / 4 * TANK_STEP_Y;
    }

    private static boolean overInstall(double mx, double my) {
        return GuiBigSC.isOver(INSTALL_X, INSTALL_Y, INSTALL_W, INSTALL_H, mx, my);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        double mx = mouseX - x;
        double my = mouseY - y;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.MV);

        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X,
                y + SCMenuLayout.POWER_GAUGE_Y, SCMenuLayout.GAUGE_W,
                SCMenuLayout.POWER_GAUGE_H,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));

        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);

        TextFitSC.drawCentered(g, font, "Броня", x + 30, y + 22, 36, GuiHoloSC.LABEL);
        TextFitSC.drawCentered(g, font, "Чип", x + 30, y + 66, 36, GuiHoloSC.LABEL);

        for (int i = 0; i < 6; i++) {
            Slot s = menu.getSlot(i);
            GuiHoloSC.slot(g, x + s.x, y + s.y, s.hasItem());
        }

        g.fill(x + 51, y + 24, x + 52, y + 111, 0xFF194254);
        drawInstallButton(g, x + INSTALL_X, y + INSTALL_Y, overInstall(mx, my));

        LVMachineViewHelperSC.drawCard(g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H);
        float effectiveYaw = userRotated3D ? yaw3D : (yaw3D + anim * 1.0F) % 360.0F;
        Gui3DShowcaseSC.renderArmorMannequin3D(
                g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H,
                effectiveYaw, pitch3D, anim, powerOn(),
                menu.getSlot(0).getItem(),
                menu.getSlot(1).getItem(),
                menu.getSlot(2).getItem(),
                menu.getSlot(3).getItem()
        );

        for (int i = 0; i < 8; i++) {
            int tx = x + tankX(i);
            int ty = y + tankY(i);
            FluidStack fluid = menu.fluidAt(i).copy();

            GuiTankGaugeSC.drawCompact(g, tx, ty, TANK_W, TANK_H, fluid, CAPACITY, false);
            TextFitSC.drawCentered(g, font, GAS[i], tx + TANK_W / 2, ty + TANK_H + 1, 21,
                    fluid.isEmpty() ? GuiHoloSC.LABEL : CYAN);
        }

        drawManifold(g, x, y, anim);
    }

    private void drawInstallButton(GuiGraphics g, int x, int y, boolean hot) {
        boolean ready = menu.getSlot(4).hasItem();
        int border = hot ? CYAN : ready ? 0xFF47BE94 : 0xFF28586E;
        int bg = hot ? 0xFF164659 : ready ? 0xFF103A32 : 0xFF0A1B27;

        g.fill(x, y, x + INSTALL_W, y + INSTALL_H, border);
        g.fill(x + 1, y + 1, x + INSTALL_W - 1, y + INSTALL_H - 1, bg);
        TextFitSC.drawCentered(g, font, "Установить", x + INSTALL_W / 2,
                y + 3, INSTALL_W - 2, hot ? 0xFFFFFFFF : ready ? GREEN : CYAN);
    }

    private void drawManifold(GuiGraphics g, int x, int y, float anim) {
        int bus = x + 112;
        boolean supplied = false;

        for (int i = 0; i < 8; i++) {
            int tx = x + tankX(i) + TANK_W / 2;
            int ty = y + tankY(i) - 1;
            boolean live = powerOn() && !menu.fluidAt(i).isEmpty();
            supplied |= live;

            g.fill(bus, ty, tx + 1, ty + 1, live ? 0xFF258FA5 : 0xFF1D495A);
            g.fill(tx, ty, tx + 1, ty + 2, live ? CYAN : DIM);

            if (live) {
                int p = (int) (anim * 1.6F + i * 7) % (tx - bus);
                g.fill(tx - p - 1, ty, tx - p + 1, ty + 1, 0xFFB8FAFF);
            }
        }

        g.fill(bus, y + 24, bus + 1, y + 99, supplied ? 0xFF32ACBD : 0xFF205064);
        int[] ports = {36, 54, 80, 98};
        int[] ends = {105, 106, 105, 106};

        for (int i = 0; i < 4; i++) {
            int py = y + ports[i];
            int end = x + ends[i];
            boolean live = supplied && menu.getSlot(i).hasItem();
            g.fill(end, py, bus + 1, py + 1, live ? CYAN : DIM);
            g.fill(bus - 1, py - 1, bus + 2, py + 2, live ? GREEN : DIM);

            if (live) {
                int span = Math.max(1, bus - end);
                int p = (int) (anim * 1.1F + i * 3) % span;
                g.fill(bus - p - 1, py - 1, bus - p + 1, py + 2, 0xFFA8FFFF);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labels(g, font,
                Component.translatableWithFallback("sc.gui.upgrades", "Улучшения"),
                playerInventoryTitle);
        String[] upg = MachineSceneRendererSC.upgradeSummaryLines(menu, 6, 4);
        if (!upg[0].isEmpty())
            GuiBigSC.drawUpgradeSummary(g, font, upg[0], upg[1]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);

        if (hoveredSlot != null) {
            renderTooltip(g, mouseX, mouseY);
            return;
        }

        double mx = mouseX - leftPos;
        double my = mouseY - topPos;
        List<Component> powerTip = powerWidget.tooltip(mx, my);

        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }

        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            g.renderTooltip(font, Component.literal(
                    "Энергия: " + menu.value(0) + " / " + menu.value(1) + " EU"), mouseX, mouseY);
            return;
        }

        for (int i = 0; i < 8; i++) {
            if (!GuiBigSC.isOver(tankX(i), tankY(i), TANK_W, TANK_H + 10, mx, my)) continue;
            FluidStack fluid = menu.fluidAt(i).copy();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal(GAS_NAMES[i] + " (" + GAS[i] + ")")
                    .withStyle(ChatFormatting.AQUA));
            String amount = String.format(Locale.ROOT, "%,d", fluid.getAmount()).replace(',', ' ');
            lines.add(Component.literal(amount + " mB / 16 000 mB"));
            if (fluid.isEmpty()) lines.add(Component.literal("Пусто").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        if (overInstall(mx, my)) {
            g.renderTooltip(font, Component.literal("Установить чип в броню"), mouseX, mouseY);
        } else if (!drag3D && GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("3D-манекен брони").withStyle(ChatFormatting.AQUA));
            for (int i = 0; i < 4; i++) {
                boolean fitted = menu.getSlot(i).hasItem();
                String detail = fitted ? ": " + menu.getSlot(i).getItem().getHoverName().getString() : ": пусто";
                lines.add(Component.literal(ARMOR_NAMES[i] + detail)
                        .withStyle(fitted ? ChatFormatting.GREEN : ChatFormatting.GRAY));
            }
            lines.add(Component.literal("Зажми ЛКМ и тяни — вращать 3D").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal("ПКМ — сбросить ракурс").withStyle(ChatFormatting.DARK_GRAY));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        double mx = mouseX - leftPos;
        double my = mouseY - topPos;
        if (GuiBigSC.isOver(HOLO_X, HOLO_Y, HOLO_W, HOLO_H, mx, my)) {
            if (button == 0) {
                if (!userRotated3D) {
                    float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
                    yaw3D = (yaw3D + anim * 1.0F) % 360.0F;
                }
                drag3D = true;
                userRotated3D = true;
                return true;
            }
            if (button == 1) {
                yaw3D = -24.0F;
                pitch3D = 6.0F;
                drag3D = false;
                userRotated3D = false;
                return true;
            }
        }
        if (button == 0) {
            int id = -1;

            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, mx, my)) {
                id = SCMenuLayout.BTN_REDSTONE;
            } else if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.GAUGE_Y,
                    SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, mx, my)) {
                id = SCMenuLayout.BTN_POWER;
            } else if (overInstall(mx, my)) {
                id = Phase7MenusSC.BTN_INSTALL_CHIP;
            }

            if (id >= 0) {
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, 0);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (drag3D && button == 0) {
            yaw3D = (yaw3D + (float) dragX * 2.4F) % 360.0F;
            pitch3D = Math.clamp(pitch3D + (float) dragY * 1.4F, -28.0F, 28.0F);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && drag3D) {
            drag3D = false;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }
}
