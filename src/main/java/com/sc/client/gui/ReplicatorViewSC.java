package com.sc.client.gui;

import com.sc.capability.SCCapabilities;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.menu.Phase5MenusSC;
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
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

public class ReplicatorViewSC extends AbstractContainerScreen<Phase5MenusSC.ReplicatorMenu> {

    private static final int SLOT_SCAN = 0, SLOT_OUTPUT = 1;
    private static final int SLOT_CELL_IN = 2, SLOT_CELL_OUT = 3;
    private static final int SLOT_CHIP = 4, SLOT_BATTERY = 5;
    private static final int TANK_X = 184, TANK_Y = 28;
    private static final int TANK_W = 16, TANK_H = 76, TANK_CAP = 64_000;

    private static final int CYAN = 0xFF66F4FF;
    private static final int VIOLET = 0xFFD19AFF;
    private static final int GREEN = 0xFF8CFF9E;
    private static final int RED = 0xFFFF788A;
    private static final int DIM = 0xFF648393;
    private static final int WHITE = 0xFFE1F4FF;
    private static final int DARK = 0xFF07131C;

    private record Btn(int x, int y, int w, int h, int id, int arg,
                       String label, String tip, boolean active, boolean enabled) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC powerWidget;
    private final Gui3DShowcaseSC.Rotation scanner3D =
            new Gui3DShowcaseSC.Rotation(30F, 18F, 1.8F, -70F, 70F);
    private final Gui3DShowcaseSC.Rotation synth3D =
            new Gui3DShowcaseSC.Rotation(35F, 18F, 1.5F, -70F, 70F);

    private Gui3DShowcaseSC.Rotation projectionAt(double mx, double my) {
        if (GuiBigSC.isOver(84, 37, 29, 24, mx, my)) return scanner3D;
        if (GuiBigSC.isOver(84, 79, 29, 17, mx, my)) return synth3D;
        return null;
    }

    public ReplicatorViewSC(Phase5MenusSC.ReplicatorMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
        powerWidget = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return powered(); }
            @Override public int getRedstoneMode() { return redstone(); }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.isSyncedAcceptsAnyVoltage(); }
        });
    }

    private boolean powered() { return menu.value(2) != 0L; }
    private int redstone() { return Math.clamp(menu.value(3), 0, 2); }
    private int mode() { return Math.clamp(menu.value(4), 0, 2); }
    private boolean scanning() { return menu.value(9) != 0L; }
    private boolean replicating() { return menu.value(10) != 0L; }
    private boolean idle() { return !scanning() && !replicating(); }

    private float progress() {
        return LVMachineViewHelperSC.fraction(menu.value(7), menu.value(8));
    }

    private void send(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos, y = topPos;
        float anim = (Util.getMillis() % 1_000_000L) / 50.0F;
        buttons.clear();

        GuiBigSC.window(g, x, y, true, 4);
        GuiBigSC.titleBar(g, font, x, y, title, Tier.XV);
        GuiHoloSC.screen(g, x + SCMenuLayout.SCREEN_X, y + SCMenuLayout.SCREEN_Y,
                SCMenuLayout.SCREEN_W, SCMenuLayout.SCREEN_H);
        GuiHoloSC.glint(g, x + SCMenuLayout.SCREEN_X + 2, y + SCMenuLayout.SCREEN_Y + 2,
                SCMenuLayout.SCREEN_W - 4, SCMenuLayout.SCREEN_H - 4);

        GuiEnergyGaugeSC.draw(g, x + SCMenuLayout.GAUGE_X, y + SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H,
                LVMachineViewHelperSC.fraction(menu.value(0), menu.value(1)));
        powerWidget.drawButtons(g, x, y, mouseX, mouseY);
        powerWidget.drawGaugeOffOverlay(g, font, x, y);
        drawBattery(g, x, y);

        drawMemory(g, x, y);
        drawScanner(g, x, y, anim);
        drawSynthesizer(g, x, y, anim);
        drawMatter(g, x, y);
        drawButtons(g, x, y, mouseX - x, mouseY - y);
    }

    private void drawBattery(GuiGraphics g, int x, int y) {
        ItemStack stack = menu.getSlot(SLOT_BATTERY).getItem();
        long charge = 0L, capacity = 0L;
        if (!stack.isEmpty()) {
            IEnergyItemSC item = stack.getCapability(SCCapabilities.EU_ITEM);
            if (item != null) {
                charge = item.getEnergy(stack);
                capacity = item.getMaxEnergy(stack);
            }
        }
        boolean moving = powered() && charge > 0L && menu.value(0) < menu.value(1);
        GuiBatterySlotSC.draw(g, x, y, stack, charge, capacity, false, moving);
    }

    private void pocket(GuiGraphics g, int x, int y, int index) {
        Slot slot = menu.getSlot(index);
        GuiHoloSC.slot(g, x + slot.x, y + slot.y, slot.hasItem());
    }

    private void drawMemory(GuiGraphics g, int x, int y) {
        LVMachineViewHelperSC.drawCard(g, x + 11, y + 24, 42, 89);
        TextFitSC.drawCentered(g, font, "Память", x + 32, y + 27, 38, CYAN);
        g.fill(x + 14, y + 38, x + 50, y + 39, 0xFF205267);
        pocket(g, x, y, SLOT_CHIP);

        for (int i = 0; i < 4; i++) {
            int py = y + 45 + i * 4;
            int color = menu.getSlot(SLOT_CHIP).hasItem() ? CYAN : 0xFF28586E;
            g.fill(x + 15, py, x + 18, py + 1, color);
            g.fill(x + 38, py, x + 47, py + 1, color);
        }

        long count = Math.max(0L, menu.value(5));
        long selected = menu.value(6);
        boolean valid = selected >= 0L && selected < count;
        String counter = (valid ? Long.toString(selected + 1L) : "-") + " / " + count;
        TextFitSC.drawCentered(g, font, "Образцы", x + 32, y + 65, 38, GuiHoloSC.LABEL);
        TextFitSC.drawCentered(g, font, counter, x + 32, y + 77, 38, valid ? WHITE : DIM);

        boolean enabled = idle() && count > 0L;
        buttons.add(new Btn(14, 94, 16, 14, Phase5MenusSC.BTN_PREV, 0,
                "<", "Предыдущий образец", false, enabled));
        buttons.add(new Btn(34, 94, 16, 14, Phase5MenusSC.BTN_NEXT, 0,
                ">", "Следующий образец", false, enabled));
    }

    private void drawScanner(GuiGraphics g, int x, int y, float anim) {
        LVMachineViewHelperSC.drawCard(g, x + 56, y + 24, 99, 41);
        int color = scanning() ? CYAN : 0xFF72B8CB;
        g.fill(x + 57, y + 25, x + 58, y + 64, color);
        TextFitSC.drawCentered(g, font, "Сканер", x + 117, y + 27, 68, color);
        pocket(g, x, y, SLOT_SCAN);

        drawProjection(g, x + 84, y + 37, 29, 24, anim, scanning(), false);
        buttons.add(new Btn(116, 41, 35, 14, Phase5MenusSC.BTN_SCAN, 0,
                "Скан", scanning() ? "Сканирование образца" : "Сканировать образец",
                scanning(), idle() && powered() && menu.getSlot(SLOT_SCAN).hasItem()));

        if (scanning()) {
            int n = Math.round(progress() * 33);
            g.fill(x + 117, y + 58, x + 150, y + 60, 0xFF183B48);
            if (n > 0) g.fill(x + 117, y + 58, x + 117 + n, y + 60, CYAN);
        }
    }

    private void drawSynthesizer(GuiGraphics g, int x, int y, float anim) {
        LVMachineViewHelperSC.drawCard(g, x + 56, y + 67, 99, 46);
        int color = replicating() ? VIOLET : 0xFFAB91CC;
        g.fill(x + 57, y + 68, x + 58, y + 112, color);
        TextFitSC.drawCentered(g, font, "Синтезатор", x + 117, y + 69, 69, color);
        pocket(g, x, y, SLOT_OUTPUT);

        drawProjection(g, x + 84, y + 79, 29, 17, anim, replicating(), true);
        float fraction = replicating() ? progress() : 0.0F;
        TextFitSC.drawCentered(g, font, Math.round(fraction * 100) + "%",
                x + 134, y + 80, 34, replicating() ? WHITE : DIM);
        g.fill(x + 116, y + 90, x + 151, y + 95, 0xFF49345F);
        g.fill(x + 117, y + 91, x + 150, y + 94, DARK);
        int n = Math.round(fraction * 33);
        if (n > 0) g.fill(x + 117, y + 91, x + 117 + n, y + 94, VIOLET);

        buttons.add(new Btn(59, 98, 30, 12, Phase5MenusSC.BTN_MODE, 1,
                "Один", "Создать один предмет", mode() == 1, true));
        buttons.add(new Btn(91, 98, 29, 12, Phase5MenusSC.BTN_MODE, 2,
                "Цикл", "Непрерывный синтез", mode() == 2, true));
        buttons.add(new Btn(122, 98, 30, 12, Phase5MenusSC.BTN_MODE, 0,
                "Стоп", "Остановить синтез", mode() == 0, true));
    }

    private void drawProjection(GuiGraphics g, int x, int y, int w, int h,
                                float anim, boolean active, boolean synthesis) {
        Gui3DShowcaseSC.Rotation rotation = synthesis ? synth3D : scanner3D;
        ItemStack stack = menu.getSlot(synthesis ? SLOT_OUTPUT : SLOT_SCAN).getItem();
        if (stack.isEmpty() && synthesis) {
            stack = menu.getSlot(SLOT_SCAN).getItem();
        }
        int accent = synthesis ? VIOLET : CYAN;
        g.fill(x, y, x + w, y + h, 0xFF061019);
        Gui3DShowcaseSC.renderSpinningItem3D(
                g, x, y, w, h, rotation.yaw(), rotation.pitch(),
                anim, active, accent, stack
        );
    }

    private void drawMatter(GuiGraphics g, int x, int y) {
        LVMachineViewHelperSC.drawCard(g, x + 158, y + 24, 47, 89);
        TextFitSC.drawCentered(g, font, "Вход", x + 169, y + 27, 19, GuiHoloSC.LABEL);
        pocket(g, x, y, SLOT_CELL_IN);
        pocket(g, x, y, SLOT_CELL_OUT);
        LVMachineViewHelperSC.drawDownArrow(g, x + 168, y + 57, 14,
                1.0F, powered(), VIOLET, DIM);
        TextFitSC.drawCentered(g, font, "Выход", x + 169, y + 94, 20, GuiHoloSC.LABEL);
        FluidStack matter = menu.fluidAt(0).copy();
        GuiTankGaugeSC.drawCompact(g, x + TANK_X, y + TANK_Y, TANK_W, TANK_H,
                matter, TANK_CAP, false);
    }

    private void drawButtons(GuiGraphics g, int x, int y, double mx, double my) {
        for (Btn b : buttons) {
            boolean hot = b.enabled && b.hit(mx, my);
            boolean stop = b.id == Phase5MenusSC.BTN_MODE && b.arg == 0;
            int accent = stop ? RED : b.id == Phase5MenusSC.BTN_SCAN ? CYAN : GREEN;
            int border = b.active ? accent : hot ? CYAN : b.enabled ? 0xFF35687E : 0xFF203543;
            int bg = b.active ? (stop ? 0xFF401D2A : 0xFF123931) : hot ? 0xFF164052 : DARK;
            int color = b.active ? accent : !b.enabled ? DIM : hot ? WHITE : 0xFFC0E8F8;
            g.fill(x + b.x, y + b.y, x + b.x + b.w, y + b.y + b.h, border);
            g.fill(x + b.x + 1, y + b.y + 1, x + b.x + b.w - 1, y + b.y + b.h - 1, bg);
            TextFitSC.drawCentered(g, font, b.label, x + b.x + b.w / 2,
                    y + b.y + (b.h - 8) / 2, b.w - 3, color);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        GuiBigSC.labels(g, font, Component.translatableWithFallback(
                "sc.gui.upgrades", "Улучшения"), playerInventoryTitle);
        String[] summary = MachineSceneRendererSC.upgradeSummaryLines(menu, 6, 4);
        if (!summary[0].isEmpty())
            GuiBigSC.drawUpgradeSummary(g, font, summary[0], summary[1]);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        double mx = mouseX - leftPos, my = mouseY - topPos;
        if (hoveredSlot != null) {
            if (hoveredSlot.hasItem()) {
                renderTooltip(g, mouseX, mouseY);
            } else {
                String tip = switch (hoveredSlot.index) {
                    case SLOT_SCAN -> "Предмет для сканирования";
                    case SLOT_OUTPUT -> "Результат синтеза";
                    case SLOT_CELL_IN -> "Капсула сингулярной материи";
                    case SLOT_CELL_OUT -> "Пустая капсула";
                    case SLOT_CHIP -> "Чип памяти образцов";
                    case SLOT_BATTERY -> "Батарея для питания репликатора";
                    default -> null;
                };
                if (tip != null) g.renderTooltip(font, Component.literal(tip), mouseX, mouseY);
            }
            return;
        }

        Gui3DShowcaseSC.Rotation projection = projectionAt(mx, my);
        if (projection != null && !scanner3D.dragging() && !synth3D.dragging()) {
            boolean synthesis = projection == synth3D;
            ItemStack stack = menu.getSlot(synthesis ? SLOT_OUTPUT : SLOT_SCAN).getItem();
            String label = stack.isEmpty()
                    ? (synthesis ? "3D — Камера синтезатора" : "3D — Камера сканера")
                    : "3D — " + stack.getHoverName().getString();
            Gui3DShowcaseSC.tooltip3D(g, font, mouseX, mouseY, label);
            return;
        }
        List<Component> powerTip = powerWidget.tooltip(mx, my);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }
        if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X, SCMenuLayout.POWER_GAUGE_Y,
                SCMenuLayout.GAUGE_W, SCMenuLayout.POWER_GAUGE_H, mx, my)) {
            g.renderTooltip(font, Component.literal(String.format(Locale.ROOT,
                    "%,d / %,d EU", menu.value(0), menu.value(1))), mouseX, mouseY);
            return;
        }
        if (GuiBigSC.isOver(TANK_X, TANK_Y, TANK_W, TANK_H, mx, my)) {
            FluidStack matter = menu.fluidAt(0).copy();
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Сингулярная материя").withStyle(ChatFormatting.LIGHT_PURPLE));
            if (matter.isEmpty()) lines.add(Component.literal("Пусто").withStyle(ChatFormatting.GRAY));
            lines.add(Component.literal(String.format(Locale.ROOT,
                    "%,d / %,d мВ", matter.getAmount(), TANK_CAP)));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }
        for (Btn b : buttons) {
            if (b.hit(mx, my)) {
                g.renderTooltip(font, Component.literal(b.tip), mouseX, mouseY);
                return;
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Gui3DShowcaseSC.Rotation projection = projectionAt(mouseX - leftPos, mouseY - topPos);
        if (projection != null && projection.click(button)) {
            return true;
        }
        if (button == 0) {
            double mx = mouseX - leftPos, my = mouseY - topPos;
            if (GuiBigSC.isOver(SCMenuLayout.GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                    10, SCMenuLayout.POWER_BTN_H, mx, my)) {
                send(SCMenuLayout.BTN_REDSTONE, (redstone() + 1) % 3);
                return true;
            }
            if (powerWidget.mouseClicked(mouseX, mouseY, button, leftPos, topPos,
                    menu.containerId, menu.getMenuBlockPos())) {
                return true;
            }
            for (Btn b : buttons) {
                if (b.hit(mx, my)) {
                    if (b.enabled) send(b.id, b.arg);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return scanner3D.drag(button, dx, dy)
                || synth3D.drag(button, dx, dy)
                || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        return scanner3D.release(button)
                || synth3D.release(button)
                || super.mouseReleased(mx, my, button);
    }
}
