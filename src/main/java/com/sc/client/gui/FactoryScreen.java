package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockDisposalTankSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockMachineSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.capability.SCCapabilities;
import com.sc.client.render.FactoryHighlightRendererSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.menu.FactoryMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import org.jetbrains.annotations.Nullable;

/**
 * Wide 316x264 5-tab (6-tab for Improved Chemical Plant) 2.5D Factory Controller GUI (Variant 1).
 * Includes live animated 2.5D cutaway hall, clickable per-machine 2.5D zoom view, full 12+12 store,
 * canonical fluid tanks + hatch manager with 3D world highlight, modules/tools, and layer-by-layer
 * build blueprint with world highlight. Pure GuiGraphics rendering, calm low-glare industrial palette, 100% Russian.
 */
public final class FactoryScreen extends ScaledContainerScreenSC<FactoryMenu> {

    private static final ResourceLocation HALL_ON =
            SiliconAgeMod.id("textures/gui/scenes/factory_hall_on.png");
    private static final ResourceLocation HALL_OFF =
            SiliconAgeMod.id("textures/gui/scenes/factory_hall_off.png");

    // Calm low-glare industrial palette (consistent with QuarryViewSC / FieldGeneratorViewSC)
    private static final int ACCENT_CYAN = 0xFF72BED4;
    private static final int SOFT_GREEN = 0xFF72C98A;
    private static final int SOFT_AMBER = 0xFFDAB66E;
    private static final int SOFT_RED = 0xFFD96C75;
    private static final int TEXT_MAIN = 0xFFDCE8F0;
    private static final int TEXT_DIM = 0xFF7E94A4;
    private static final int PANEL_DARK = 0xFF0A141D;
    private static final int CARD_BG = 0xFF0E1B26;
    private static final int CARD_BORDER = 0xFF2B4150;
    private static final int BTN_BG = 0xFF15222C;
    private static final int BTN_HOVER = 0xFF1E3240;
    private static final int BTN_ACTIVE = 0xFF193644;
    private static final int BTN_BORDER = 0xFF3E5261;

    private static final int ACT_LOCAL_BACK = -10;
    private static final int ACT_LOCAL_ZOOM_PREV = -11;
    private static final int ACT_LOCAL_ZOOM_NEXT = -12;
    private static final int ACT_LOCAL_ADV_ALL_LINES = -15;
    private static final int ACT_LOCAL_ZOOM_STAGE = -20; // -20..-23
    private static final int ACT_LOCAL_LAYER = -30;      // -30..-34
    private static final int ACT_LOCAL_LIGHT_BUILD = -40;
    private static final int ACT_LOCAL_SHOW_HATCH = -100; // -100 - idx

    private static final String[] ORE_STAGE_SHORT = {"Дробилка", "Промывщик", "Центрифуга", "Печь"};
    private static final String[] ORE_STAGE_FULL = {"Дробилка руды", "Промывщик руды", "Центрифуга", "Электропечь"};
    private static final String[] ORE_STAGE_STOP = {"Дробл.", "Промыв.", "Центриф.", "Слитки"};
    private static final String[] ORE_SCENES = {"crusher", "ore_washer_chamber", "centrifuge", "electric_furnace"};
    private static final int[] ORE_SCENE_W = {192, 192, 160, 160};
    private static final int[] ORE_SCENE_H = {128, 128, 96, 128};

    private static final String[] CHEM_STAGE_SHORT = {"Воздух", "Электролиз", "Реактор", "Нефтепер."};
    private static final String[] CHEM_STAGE_FULL = {"Разделитель воздуха", "Хлорщелочной электролизёр", "Химический реактор", "Нефтепереработка"};
    private static final String[] CHEM_SCENES = {"air_separator", "chlor_alkali", "chem_reactor", "refinery"};

    private static final String[] ELEC_STAGE_SHORT = {"Резка", "Окисление", "Литограф", "Сборка"};
    private static final String[] ELEC_STAGE_FULL = {"Проволочная пила", "Окисление и фоторезист", "Степпер / Имплантер", "Напыление и корпусировка"};
    private static final String[] ELEC_SCENES = {"wire_saw", "photoresist_coater", "stepper", "packager"};

    private static final String[] HATCH_MODES = {"Авто", "Вход", "Выход"};

    private record Btn(int x, int y, int w, int h, int action, int arg,
                       String label, String tip, boolean active, boolean enabled) {
        boolean hit(double mx, double my) {
            return GuiBigSC.isOver(x, y, w, h, mx, my);
        }
    }

    private final List<Btn> buttons = new ArrayList<>();
    private final GuiPowerSC power;
    private final GuiBigSC.ClearArmState clearArm = new GuiBigSC.ClearArmState();
    private final AdvFactoryLinesViewSC advLinesView = new AdvFactoryLinesViewSC();
    private final ChemFactoryLinesViewSC chemLinesView = new ChemFactoryLinesViewSC();
    private final ChemAdvFactoryLinesViewSC chemAdvLinesView = new ChemAdvFactoryLinesViewSC();
    private final ElecFactoryChainViewSC elecChainView = new ElecFactoryChainViewSC();
    private final ElecAdvFactoryLinesViewSC elecAdvLinesView = new ElecAdvFactoryLinesViewSC();

    private int zoomStage = -1; // -1 = whole cutaway, 0..3 = zoomed into stage
    private int selectedLayer = -1;
    private int hatchScroll = 0;
    private List<Component> hoverLines;

    public FactoryScreen(FactoryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = SCMenuLayout.QW;
        imageHeight = SCMenuLayout.QH;

        power = new GuiPowerSC(new GuiPowerSC.PowerView() {
            @Override public boolean isPowerOn() { return menu.isPowerOn(); }
            @Override public int getRedstoneMode() { return menu.getRedstoneMode(); }
            @Override public Tier inputTier() { return menu.getSyncedInputTier(); }
            @Override public @Nullable Tier lineTier() { return menu.getSyncedLineTier(); }
            @Override public boolean acceptsAnyVoltage() { return menu.acceptsSyncedAnyVoltage(); }
        });
    }

    private int powerShiftX() {
        return SCMenuLayout.Q_GAUGE_X - SCMenuLayout.GAUGE_X;
    }

    private boolean isLineTooStrong() {
        if (menu.acceptsSyncedAnyVoltage()) return false;
        Tier line = menu.getSyncedLineTier();
        Tier in = menu.getSyncedInputTier();
        return line != null && in != null && in.excessTiersOf(line) > 0;
    }

    private boolean isOrePlant() {
        PlantKind k = menu.getPlantKind();
        return k == PlantKind.ORES || k == PlantKind.ORES_ADV;
    }

    private boolean isChemPlant() {
        PlantKind k = menu.getPlantKind();
        return k == PlantKind.CHEMISTRY || k == PlantKind.CHEMISTRY_ADV;
    }

    private boolean isElecPlant() {
        PlantKind k = menu.getPlantKind();
        return k == PlantKind.ELECTRONICS || k == PlantKind.ELECTRONICS_ADV;
    }

    private String stageShort(int s) {
        int i = Math.clamp(s, 0, 3);
        if (isChemPlant()) return CHEM_STAGE_SHORT[i];
        if (isElecPlant()) return ELEC_STAGE_SHORT[i];
        return ORE_STAGE_SHORT[i];
    }

    private String stageFull(int s) {
        int i = Math.clamp(s, 0, 3);
        if (isChemPlant()) return CHEM_STAGE_FULL[i];
        if (isElecPlant()) return ELEC_STAGE_FULL[i];
        return ORE_STAGE_FULL[i];
    }

    private String stageScene(int s) {
        int i = Math.clamp(s, 0, 3);
        if (isChemPlant()) return CHEM_SCENES[i];
        if (isElecPlant()) return ELEC_SCENES[i];
        return ORE_SCENES[i];
    }

    private String tabLabel(int tab) {
        return switch (tab) {
            case FactoryMenu.TAB_CHAIN -> menu.getPlantKind() == PlantKind.CHEMISTRY_ADV
                    ? "Вещества"
                    : (menu.getPlantKind() == PlantKind.ORES_ADV
                            || menu.getPlantKind() == PlantKind.CHEMISTRY
                            || menu.getPlantKind() == PlantKind.ELECTRONICS_ADV)
                            ? "Линии" : "Цепочка";
            case FactoryMenu.TAB_STORE -> "Склад";
            case FactoryMenu.TAB_HATCHES -> "Люки";
            case FactoryMenu.TAB_MODULES -> "Модули";
            case FactoryMenu.TAB_BUILD -> "Постройка";
            case FactoryMenu.TAB_TANKS -> "Баки";
            default -> "";
        };
    }

    private void addBtn(int x, int y, int w, int h, int action, int arg,
                        String label, String tip, boolean active, boolean enabled) {
        buttons.add(new Btn(x, y, w, h, action, arg, label, tip, active, enabled));
    }

    private void setHover(String... lines) {
        List<Component> list = new ArrayList<>(lines.length);
        for (int i = 0; i < lines.length; i++) {
            list.add(Component.literal(lines[i]).withStyle(i == 0 ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        hoverLines = list;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (menu.tabShowsInventory(menu.getActiveTab())) {
            g.drawString(font, playerInventoryTitle,
                    SCMenuLayout.Q_INV_X, SCMenuLayout.Q_INV_Y - 10, 0xFF24313B, false);
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        buttons.clear();
        hoverLines = null;

        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        int tab = menu.getActiveTab();
        boolean showInv = menu.tabShowsInventory(tab);
        float anim = (Util.getMillis() % 3_600_000L) / 50.0F;

        GuiBigSC.windowSized(
                g, x, y, SCMenuLayout.QW, SCMenuLayout.QH,
                SCMenuLayout.Q_SEPARATOR_Y, showInv,
                SCMenuLayout.Q_INV_X, SCMenuLayout.Q_INV_Y, SCMenuLayout.Q_HOTBAR_Y
        );
        GuiBigSC.titleBarSized(g, font, x, y, SCMenuLayout.QW, title, menu.getSyncedInputTier());

        drawTabStrip(g, x, y, rx, ry);
        drawRightColumn(g, x, y, mouseX, mouseY, rx, ry);

        int sx = x + SCMenuLayout.Q_SCREEN_X;
        int sy = y + SCMenuLayout.Q_SCREEN_Y;
        int sw = SCMenuLayout.Q_SCREEN_W;
        int sh = showInv ? SCMenuLayout.Q_SCREEN_H_SHORT : SCMenuLayout.Q_SCREEN_H_FULL;

        GuiHoloSC.screen(g, sx, sy, sw, sh);
        GuiHoloSC.glint(g, sx + 2, sy + 2, sw - 4, sh - 4);

        switch (tab) {
            case FactoryMenu.TAB_CHAIN -> drawChainTab(g, x, y, sx, sy, sw, sh, rx, ry, anim);
            case FactoryMenu.TAB_STORE -> drawStoreTab(g, x, y, sx, sy, sw, sh, rx, ry);
            case FactoryMenu.TAB_HATCHES -> drawHatchesTab(g, x, y, sx, sy, sw, sh, rx, ry);
            case FactoryMenu.TAB_MODULES -> drawModulesTab(g, x, y, sx, sy, sw, sh);
            case FactoryMenu.TAB_BUILD -> drawBuildTab(g, x, y, sx, sy, sw, sh, rx, ry);
            case FactoryMenu.TAB_TANKS -> drawTanksTab(g, x, y, sx, sy, sw, sh, rx, ry);
            default -> drawChainTab(g, x, y, sx, sy, sw, sh, rx, ry, anim);
        }

        drawButtons(g, x, y, rx, ry);

        if (!menu.isPowerOn() && isLineTooStrong()) {
            power.drawOvervoltageWarning(
                    g, font,
                    sx + 10, sy + 46, sw - 20
            );
        }
    }

    private void drawTabStrip(GuiGraphics g, int x, int y, int rx, int ry) {
        int count = menu.getTabCount();
        int startX = SCMenuLayout.Q_SCREEN_X;
        int totalW = SCMenuLayout.Q_SCREEN_W;
        int tabY = SCMenuLayout.Q_TAB_Y;
        int tabH = SCMenuLayout.Q_TAB_H;
        int cur = menu.getActiveTab();

        for (int i = 0; i < count; i++) {
            int tx0 = startX + (i * totalW) / count;
            int tx1 = startX + ((i + 1) * totalW) / count - (i < count - 1 ? 1 : 0);
            int tw = tx1 - tx0;
            boolean active = i == cur;
            boolean hot = GuiBigSC.isOver(tx0, tabY, tw, tabH, rx, ry);

            int gx = x + tx0;
            int gy = y + tabY;
            int border = active ? ACCENT_CYAN : hot ? 0xFF556E7E : BTN_BORDER;
            int fill = active ? 0xFF142834 : hot ? BTN_HOVER : BTN_BG;
            g.fill(gx, gy, gx + tw, gy + tabH, border);
            g.fill(gx + 1, gy + 1, gx + tw - 1, gy + tabH - (active ? 0 : 1), fill);
            if (active) {
                g.fill(gx + 2, gy + 1, gx + tw - 2, gy + 2, ACCENT_CYAN);
            }
            TextFitSC.drawCentered(g, font, tabLabel(i), gx + tw / 2, gy + 3, tw - 4,
                    active ? TEXT_MAIN : hot ? 0xFFC5D8E4 : TEXT_DIM);
        }
    }

    private void drawRightColumn(GuiGraphics g, int x, int y, int mouseX, int mouseY, int rx, int ry) {
        int shiftX = powerShiftX();
        int gx = x + SCMenuLayout.Q_GAUGE_X;
        int gy = y + SCMenuLayout.Q_SCREEN_Y;
        int gw = SCMenuLayout.GAUGE_W;
        int gh = SCMenuLayout.Q_GAUGE_H;

        float frac = LVMachineViewHelperSC.fraction(menu.getEnergyStored(), menu.getMaxEnergyStored());
        GuiEnergyGaugeSC.draw(g, gx, gy, gw, gh, frac);
        power.drawButtons(g, x + shiftX, y, mouseX, mouseY);

        if (!menu.isPowerOn()) {
            g.fill(gx + 1, gy + 1, gx + gw - 1, gy + gh - 1, 0x990B121A);
            String off = "OFF";
            int tw = font.width(off);
            g.drawString(font, off, gx + (gw - tw) / 2, gy + (gh - font.lineHeight) / 2,
                    isLineTooStrong() ? SOFT_RED : 0xFFB0BDC7, false);
        }

        if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X, SCMenuLayout.Q_SCREEN_Y, gw, gh, rx, ry)) {
            setHover(
                    formatEu(menu.getEnergyStored()) + " / " + formatEu(menu.getMaxEnergyStored()) + " EU",
                    "Уровень сети: " + menu.getSyncedInputTier().name()
            );
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X, SCMenuLayout.GAUGE_Y,
                SCMenuLayout.POWER_W, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            setHover(menu.isPowerOn() ? "Отключить завод" : "Включить завод");
        } else if (GuiBigSC.isOver(SCMenuLayout.Q_GAUGE_X + 16, SCMenuLayout.GAUGE_Y,
                10, SCMenuLayout.POWER_BTN_H, rx, ry)) {
            setHover("Красный камень: " + switch (menu.getRedstoneMode()) {
                case 1 -> "Есть сигнал";
                case 2 -> "Нет сигнала";
                default -> "Игнорировать";
            });
        }

        ItemStack bat = menu.getSlot(FactoryMenu.BATTERY_SLOT).getItem();
        long charge = 0L, cap = 0L;
        if (!bat.isEmpty()) {
            IEnergyItemSC eu = bat.getCapability(SCCapabilities.EU_ITEM);
            if (eu != null) {
                charge = eu.getEnergy(bat);
                cap = eu.getMaxEnergy(bat);
            }
        }
        boolean moving = menu.isPowerOn() && charge > 0L && menu.getEnergyStored() < menu.getMaxEnergyStored();
        GuiBatterySlotSC.draw(g, x + shiftX, y + (SCMenuLayout.Q_BATTERY_Y - SCMenuLayout.BATTERY_Y),
                bat, charge, cap, false, moving);
    }

    // ------------------------------------------------------------------ Tab 0: Chain (Variant 1)

    private void drawChainTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh,
                              int rx, int ry, float anim) {
        if (menu.getPlantKind() == PlantKind.ORES_ADV && zoomStage < 0 && !advLinesView.isInStandardOreScheme()) {
            advLinesView.render(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim,
                    hasShiftDown(), lines -> hoverLines = lines);
            return;
        }
        if (menu.getPlantKind() == PlantKind.CHEMISTRY) {
            chemLinesView.render(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim,
                    hasShiftDown(), lines -> hoverLines = lines);
            return;
        }
        if (menu.getPlantKind() == PlantKind.CHEMISTRY_ADV) {
            chemAdvLinesView.render(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim,
                    hasShiftDown(), lines -> hoverLines = lines);
            return;
        }
        if (menu.getPlantKind() == PlantKind.ELECTRONICS) {
            elecChainView.render(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim,
                    hasShiftDown(), lines -> hoverLines = lines);
            return;
        }
        if (menu.getPlantKind() == PlantKind.ELECTRONICS_ADV) {
            elecAdvLinesView.render(g, font, menu, x, y, sx, sy, sw, sh, rx, ry, anim,
                    hasShiftDown(), lines -> hoverLines = lines);
            return;
        }
        if (zoomStage >= 0 && zoomStage < 4) {
            drawMachineZoomView(g, x, y, sx, sy, sw, sh, rx, ry, anim);
            return;
        }

        boolean formed = menu.isFormed();
        boolean powered = formed && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean working = menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING;

        // 1. 2.5D Factory Cutaway Hall (260x114)
        int hx = sx + 4;
        int hy = sy + 4;
        int hw = sw - 8;
        int hh = 114;
        g.fill(hx - 1, hy - 1, hx + hw + 1, hy + hh + 1, CARD_BORDER);
        g.blit(powered ? HALL_ON : HALL_OFF, hx, hy, hw, hh, 0.0F, 0.0F, 384, 168, 384, 168);

        // 2. 3D-shaded overhead water pipe to Stage 1 (for Ore plants with washer)
        int waterMb = getFluidAmount(Fluids.WATER);
        int step = 56;
        int mStart = hx + 26;
        int mW = 40;
        int mH = 36;
        int beltY = hy + 99;
        int mY = beltY - mH - 1;

        if (isOrePlant() && menu.getStageCount(1) > 0) {
            int pipeY = hy + 34;
            int washerCenterX = mStart + step + mW / 2;
            // Shaded horizontal pipe starting right from the glowing left fluid port
            g.fill(hx + 22, pipeY - 1, washerCenterX + 3, pipeY + 5, 0xFF1A232C);
            g.fill(hx + 22, pipeY, washerCenterX + 2, pipeY + 4, 0xFF5A6D7E);
            g.fill(hx + 22, pipeY, washerCenterX + 2, pipeY + 1, 0xFF8CA4B8);
            // Vertical drop into washer top
            g.fill(washerCenterX - 2, pipeY, washerCenterX + 4, mY + 2, 0xFF1A232C);
            g.fill(washerCenterX - 1, pipeY + 1, washerCenterX + 3, mY + 2, 0xFF5A6D7E);
            // Water glass sight channel inside pipe
            int waterCol = waterMb >= 1000 ? 0xFF3494DA : 0xFF23323E;
            g.fill(hx + 24, pipeY + 1, washerCenterX + 1, pipeY + 3, waterCol);
            g.fill(washerCenterX, pipeY + 2, washerCenterX + 2, mY + 1, waterCol);
            if (waterMb >= 1000 && powered) {
                int shift = ((int) (anim * 2.0F)) % 10;
                for (int px = hx + 25 + shift; px < washerCenterX - 2; px += 10) {
                    g.fill(px, pipeY + 1, px + 3, pipeY + 3, 0xFFA6E0FF);
                }
            }
            // Pipe flange above washer
            g.fill(washerCenterX - 4, mY - 1, washerCenterX + 6, mY + 2, 0xFF28343E);
            g.fill(washerCenterX - 3, mY, washerCenterX + 5, mY + 1, 0xFF7B8E9E);
            if (GuiBigSC.isOver(hx - x + 22, pipeY - y - 2, washerCenterX - hx - 18, 8, rx, ry)) {
                setHover("Вода для промывки: " + formatNum(waterMb) + " / " + formatNum(menu.getTankCapacityMb()) + " мБ");
            }
        }

        // 3. Animated conveyor belt highlights
        if (working) {
            int offset = ((int) (anim * 1.6F)) % 12;
            for (int bx = hx + 20 + offset; bx < hx + hw - 22; bx += 12) {
                g.fill(bx, hy + 105, bx + 4, hy + 107, 0x887BA2BA);
            }
        }

        // 4. Four 2.5D animated machines drawn in ONE contiguous blended pass (zero pipeline stalls!)
        boolean[] stageHovered = new boolean[4];
        boolean[] plateHovered = new boolean[4];
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            for (int s = 0; s < 4; s++) {
                int mx = mStart + s * step;
                int cnt = menu.getStageCount(s);
                boolean pastLast = isOrePlant() && s > menu.getLastStage();
                boolean installed = cnt > 0;
                boolean stageRun = powered && installed && !pastLast && (menu.isStageRunning(s) || working);

                int cardX = hx + 6 + s * 62;
                int cardW = 60;
                boolean overPlate = GuiBigSC.isOver(cardX - x, hy + hh + 3 - y, cardW, 22, rx, ry);
                boolean overMachine = GuiBigSC.isOver(mx - x - 4, mY - y - 2, mW + 8, mH + 4, rx, ry);
                plateHovered[s] = overPlate;
                stageHovered[s] = overPlate || overMachine;

                if (installed) {
                    int jiggle = (s == 0 && stageRun && ((int) anim / 2) % 2 == 0) ? 1 : 0;
                    int srcW = isOrePlant() ? ORE_SCENE_W[s] : 160;
                    int srcH = isOrePlant() ? ORE_SCENE_H[s] : 112;
                    float scale = Math.min((float) mW / srcW, (float) mH / srcH);
                    int dw = Math.max(1, Math.round(srcW * scale));
                    int dh = Math.max(1, Math.round(srcH * scale));
                    int dx = mx + (mW - dw) / 2;
                    int dy = mY + jiggle + (mH - dh) / 2;
                    boolean lit = powered && !pastLast;
                    if (!lit) RenderSystem.setShaderColor(0.68F, 0.72F, 0.80F, 1.0F);
                    g.blit(Gui25DSceneSC.tex(stageScene(s), stageRun), dx, dy, dw, dh, 0.0F, 0.0F, srcW, srcH, srcW, srcH);
                    if (!lit) RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
                }
            }
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }

        // Particles, brackets & clickable nameplates
        for (int s = 0; s < 4; s++) {
            int mx = mStart + s * step;
            int cnt = menu.getStageCount(s);
            boolean pastLast = isOrePlant() && s > menu.getLastStage();
            boolean installed = cnt > 0;
            boolean stageRun = powered && installed && !pastLast && (menu.isStageRunning(s) || working);
            boolean slow = menu.getSlowStage() == s;
            boolean dry = isOrePlant() && s == 1 && installed && waterMb < 1000;
            int cardX = hx + 6 + s * 62;
            int cardW = 60;
            boolean hovered = stageHovered[s];

            if (!installed) {
                g.fill(mx + 2, mY + 4, mx + mW - 2, mY + mH - 2, 0x660A131B);
                drawDashedBox(g, mx + 2, mY + 4, mW - 4, mH - 6, hovered ? ACCENT_CYAN : 0xFF334857);
                TextFitSC.drawCentered(g, font, "Нет", mx + mW / 2, mY + mH / 2 - 4, mW - 8, TEXT_DIM);
            } else {
                int jiggle = (s == 0 && stageRun && ((int) anim / 2) % 2 == 0) ? 1 : 0;
                drawStageParticles(g, s, mx, mY, mW, mH, anim, stageRun, waterMb >= 1000);
                if (pastLast) {
                    g.fill(mx, mY, mx + mW, mY + mH, 0x77081018);
                }
                if (hovered || slow || dry) {
                    int ring = hovered ? ACCENT_CYAN : SOFT_AMBER;
                    drawCornerBrackets(g, mx - 2, mY + jiggle - 2, mW + 4, mH + 4, 5, ring);
                }
            }

            // Clickable nameplate below the machine (Variant 1 style)
            int plateX = cardX;
            int plateY = hy + hh + 3;
            int plateW = cardW;
            int plateH = 22;
            int pBorder = hovered ? ACCENT_CYAN : (slow || dry) ? SOFT_AMBER : installed && !pastLast ? CARD_BORDER : 0xFF22303A;
            g.fill(plateX, plateY, plateX + plateW, plateY + plateH, pBorder);
            g.fill(plateX + 1, plateY + 1, plateX + plateW - 1, plateY + plateH - 1, hovered ? BTN_HOVER : CARD_BG);

            String titleLine = stageShort(s);
            TextFitSC.drawCentered(g, font, titleLine, plateX + plateW / 2, plateY + 2, plateW - 4,
                    !installed || pastLast ? TEXT_DIM : (slow || dry) ? SOFT_AMBER : TEXT_MAIN);

            int prog = menu.getStageProgress(s);
            int q = menu.getStageQueue(s);
            String sub = installed ? ("x" + cnt + (q > 0 ? " Оч:" + q : "")) : "нет";
            TextFitSC.draw(g, font, sub, plateX + 3, plateY + 11, plateW - 6, installed ? 0xFFA4BCCB : TEXT_DIM);

            // Clean progress bar (2 fills instead of 10 individual segments)
            int barX = plateX + 3;
            int barY = plateY + plateH - 3;
            int barW = plateW - 6;
            g.fill(barX, barY, barX + barW, barY + 2, 0xFF16242E);
            int fillW = Math.clamp(prog * barW / 100, 0, barW);
            if (fillW > 0) {
                g.fill(barX, barY, barX + fillW, barY + 2, slow || dry ? SOFT_AMBER : SOFT_GREEN);
            }

            // Register invisible hit button covering machine + nameplate for zoom!
            addBtn(cardX - x, mY - y, cardW, (plateY + plateH) - mY,
                    ACT_LOCAL_ZOOM_STAGE - s, s, "", "", false, true);

            // Show floating tooltip ONLY on nameplate hover (keeps mouse over the hall 100% lag-free!)
            if (plateHovered[s]) {
                setHover(
                        stageFull(s) + " (x" + cnt + ")",
                        pastLast ? "Пропущено: выше финальной стадии"
                                : !installed ? "Не установлена внутри цеха"
                                : dry ? "Нет воды для промывки!"
                                : slow ? "Узкое место (очередь: " + q + ")"
                                : "Очередь: " + q + " | Прогресс: " + prog + "%",
                        "ЛКМ: открыть подробный вид машины"
                );
            }
        }

        // 5. Draw transformed items AFTER all 2D sprites (batched at the end, zero interleaved 2D/3D flushes!)
        int[][] gaps = {
                {hx + 16, mStart - 1},
                {mStart + mW + 1, mStart + step - 1},
                {mStart + step + mW + 1, mStart + 2 * step - 1},
                {mStart + 2 * step + mW + 1, mStart + 3 * step - 1},
                {mStart + 3 * step + mW + 1, hx + hw - 16}
        };
        if (working) {
            float phase = (anim * 0.030F) % 1.0F;
            for (int seg = 0; seg < 5; seg++) {
                ItemStack sample = menu.getConveyorSample(seg);
                if (sample.isEmpty()) continue;
                int g0 = gaps[seg][0];
                int g1 = gaps[seg][1];
                int gapW = g1 - g0;
                if (gapW < 8) continue;
                float p = (phase + seg * 0.19F) % 1.0F;
                float edge = Math.min(p, 1.0F - p) * 5.0F;
                float sc = 0.62F * Math.clamp(edge, 0.15F, 1.0F);
                float itemPx = 16.0F * sc;
                float travel = Math.max(0.0F, gapW - itemPx);
                float ix = g0 + travel * p;
                float iy = beltY - itemPx - 1.0F;
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0.0F);
                g.pose().scale(sc, sc, 1.0F);
                g.renderItem(sample, 0, 0);
                g.pose().popPose();
            }
        }

        if (!formed) {
            g.fill(hx, hy, hx + hw, hy + hh, 0x77091018);
            TextFitSC.drawCentered(g, font, "Завод не собран — откройте вкладку Постройка",
                    hx + hw / 2, hy + hh / 2 - 4, hw - 16, SOFT_RED);
        }
        if (menu.getPlantKind() == PlantKind.ORES_ADV) {
            addBtn(hx - x + 3, hy - y + 3, 72, 14, ACT_LOCAL_ADV_ALL_LINES, 0,
                    "< Все линии", "Вернуться к списку 5 линий улучшенного завода", false, true);
        }

        // 5. Bottom Control & Telemetry Panel (sy + 144 .. sy + 218)
        int py = sy + 144;
        int px = sx + 4;
        int pw = sw - 8;

        // Row 1: Final stage selector (for Ore plants) or Line toggles (for ElecAdv)
        if (isOrePlant()) {
            g.fill(px, py, px + pw, py + 20, CARD_BORDER);
            g.fill(px + 1, py + 1, px + pw - 1, py + 19, CARD_BG);
            TextFitSC.draw(g, font, "Финал:", px + 5, py + 6, 38, TEXT_DIM);
            int bx = px + 44;
            int bw = (pw - 48) / 4;
            for (int s = 0; s < 4; s++) {
                boolean active = menu.getLastStage() == s;
                addBtn(bx - x + s * bw, py - y + 3, bw - 2, 14,
                        FactoryMenu.BTN_LAST_STAGE, s + 1, ORE_STAGE_STOP[s],
                        "Останавливать переработку на стадии: " + ORE_STAGE_FULL[s], active, true);
            }
        } else {
            g.fill(px, py, px + pw, py + 20, CARD_BORDER);
            g.fill(px + 1, py + 1, px + pw - 1, py + 19, CARD_BG);
            String info = "Цех " + menu.getPlantKind().footprintSide() + "x" + menu.getFormedHeight() + "x" + menu.getPlantKind().footprintSide()
                    + " | Машин: " + menu.getStationCount()
                    + (isElecPlant() ? " | Радиаторов: " + menu.getRadiatorCount() : "");
            TextFitSC.draw(g, font, info, px + 6, py + 6, pw - 12, TEXT_MAIN);
        }

        // Row 2: Live telemetry cards
        int ty = py + 24;
        int cardH = 48;
        g.fill(px, ty, px + pw, ty + cardH, CARD_BORDER);
        g.fill(px + 1, ty + 1, px + pw - 1, ty + cardH - 1, CARD_BG);

        int stColor = statusColor(menu.getStatusCode());
        g.fill(px + 6, ty + 7, px + 11, ty + 12, stColor);
        TextFitSC.draw(g, font, statusText(menu.getStatusCode()), px + 15, ty + 6, 120, stColor);
        TextFitSC.drawRight(g, font, "Скорость: " + menu.getPerMinute() + " оп/мин", px + pw - 6, ty + 6, 120, TEXT_MAIN);

        String euLine = menu.getLastEuPerTick() > 0
                ? "Расход: -" + formatNum(menu.getLastEuPerTick()) + " EU/t"
                : "Расход: 0 EU/t";
        String bonusLine = isOrePlant()
                ? ("Бонус выхода: +" + (menu.getPlantKind() == PlantKind.ORES_ADV ? 20 : 10) + "%")
                : ("Люков: " + menu.getBoundHatchCount() + " | Розеток: " + menu.getBoundSocketCount());
        TextFitSC.draw(g, font, euLine, px + 6, ty + 20, 128, TEXT_DIM);
        TextFitSC.drawRight(g, font, bonusLine, px + pw - 6, ty + 20, 126, SOFT_GREEN);

        String bottomLeft = isOrePlant()
                ? ("Вода: " + formatNum(waterMb) + " / " + formatNum(menu.getTankCapacityMb()) + " мБ")
                : ("Жидкостей: " + menu.getFluidSnapshot().size() + " | Бак: " + formatNum(menu.getTankCapacityMb()) + " мБ");
        TextFitSC.draw(g, font, bottomLeft, px + 6, ty + 34, 145, waterMb < 1000 && isOrePlant() && menu.getStageCount(1) > 0 ? SOFT_AMBER : ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Всего: " + formatNum(menu.getProcessedCount()), px + pw - 6, ty + 34, 108, TEXT_DIM);
    }

    private void drawMachineZoomView(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh,
                                     int rx, int ry, float anim) {
        int s = zoomStage;
        int cnt = menu.getStageCount(s);
        boolean formed = menu.isFormed();
        boolean powered = formed && menu.isPowerOn() && menu.getEnergyStored() > 0L;
        boolean pastLast = isOrePlant() && s > menu.getLastStage();
        boolean running = powered && cnt > 0 && !pastLast
                && (menu.isStageRunning(s) || menu.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_WORKING);
        int waterMb = getFluidAmount(Fluids.WATER);
        boolean dry = isOrePlant() && s == 1 && cnt > 0 && waterMb < 1000;
        boolean slow = menu.getSlowStage() == s;

        // Top bar: Back button + Prev/Next + Machine title
        addBtn(sx - x + 4, sy - y + 4, 72, 16, ACT_LOCAL_BACK, 0,
                "<- Весь завод", "Вернуться к общему разрезу цеха", false, true);
        addBtn(sx - x + sw - 46, sy - y + 4, 20, 16, ACT_LOCAL_ZOOM_PREV, 0,
                "<", "Предыдущая стадия", false, true);
        addBtn(sx - x + sw - 24, sy - y + 4, 20, 16, ACT_LOCAL_ZOOM_NEXT, 0,
                ">", "Следующая стадия", false, true);
        TextFitSC.drawCentered(g, font, stageFull(s), sx + sw / 2 + 12, sy + 8, 128, TEXT_MAIN);

        // Left: Large 2.5D animated machine viewport (126x112)
        int vx = sx + 6;
        int vy = sy + 26;
        int vw = 126;
        int vh = 112;
        g.fill(vx - 1, vy - 1, vx + vw + 1, vy + vh + 1, CARD_BORDER);
        g.fill(vx, vy, vx + vw, vy + vh, PANEL_DARK);

        if (cnt > 0) {
            Gui25DSceneSC.draw(g, stageScene(s), 160, 112,
                    vx + 4, vy + 8, vw - 8, vh - 24, running, powered && !pastLast);
            drawStageParticles(g, s, vx + 4, vy + 8, vw - 8, vh - 24, anim, running, waterMb >= 1000);

            // Moving item animation across the zoomed machine
            ItemStack sample = pickBeltSample(s);
            if (!sample.isEmpty()) {
                float cycle = running ? ((anim * 0.025F) % 1.0F) : 0.5F;
                int ix = vx + 10 + (int) ((vw - 36) * cycle);
                int iy = vy + vh - 22;
                g.renderItem(sample, ix, iy);
            }
        } else {
            TextFitSC.drawCentered(g, font, "Не установлена", vx + vw / 2, vy + vh / 2 - 4, vw - 12, TEXT_DIM);
        }

        // Right: Telemetry card
        int tx = vx + vw + 6;
        int ty = vy;
        int tw = sx + sw - 6 - tx;
        int th = vh;
        g.fill(tx - 1, ty - 1, tx + tw + 1, ty + th + 1, CARD_BORDER);
        g.fill(tx, ty, tx + tw, ty + th, CARD_BG);

        TextFitSC.draw(g, font, "Машин в цехе: x" + cnt, tx + 6, ty + 7, tw - 12, cnt > 0 ? TEXT_MAIN : SOFT_AMBER);
        String stStr = cnt == 0 ? "Нет в цехе"
                : pastLast ? "Отключена стадией"
                : dry ? "Нет воды"
                : running ? "В работе" : "Ожидание";
        int stCol = cnt == 0 || pastLast ? TEXT_DIM : dry ? SOFT_AMBER : running ? SOFT_GREEN : ACCENT_CYAN;
        TextFitSC.draw(g, font, "Состояние: " + stStr, tx + 6, ty + 21, tw - 12, stCol);

        int prog = menu.getStageProgress(s);
        TextFitSC.draw(g, font, "Прогресс: " + prog + "%", tx + 6, ty + 37, tw - 12, TEXT_DIM);
        int bx = tx + 6;
        int by = ty + 48;
        int bw = tw - 12;
        g.fill(bx, by, bx + bw, by + 8, 0xFF15222C);
        int fw = Math.clamp(prog * (bw - 2) / 100, 0, bw - 2);
        if (fw > 0) g.fill(bx + 1, by + 1, bx + 1 + fw, by + 7, slow || dry ? SOFT_AMBER : SOFT_GREEN);

        int queue = menu.getStageQueue(s);
        TextFitSC.draw(g, font, "Очередь: " + queue + " шт.", tx + 6, ty + 64, tw - 12, slow ? SOFT_AMBER : TEXT_MAIN);
        if (isOrePlant() && s == 1) {
            TextFitSC.draw(g, font, "Вода: " + formatNum(waterMb) + " мБ", tx + 6, ty + 78, tw - 12,
                    waterMb >= 1000 ? ACCENT_CYAN : SOFT_AMBER);
        } else {
            TextFitSC.draw(g, font, "Поток: " + menu.getPerMinute() + " оп/мин", tx + 6, ty + 78, tw - 12, TEXT_DIM);
        }

        // Bottom advice card
        int ay = vy + vh + 8;
        int ah = sy + sh - 6 - ay;
        g.fill(vx - 1, ay - 1, sx + sw - 5, ay + ah + 1, CARD_BORDER);
        g.fill(vx, ay, sx + sw - 6, ay + ah, CARD_BG);

        String advice = cnt == 0
                ? "Поставьте " + stageFull(s).toLowerCase(Locale.ROOT) + " внутрь корпуса завода, чтобы включить эту стадию."
                : pastLast
                ? "Стадия пропущена настройкой Финал на экране Цепочка."
                : dry
                ? "Промывка остановлена: подайте воду через жидкостный люк. Дроблёная руда ждёт в буфере."
                : slow
                ? "Узкое место! Добавьте ещё одну машину или ускорители внутрь машины, чтобы разгрузить очередь."
                : "Стадия работает штатно. Промежуточное сырьё передаётся по очереди без потерь.";
        TextFitSC.draw(g, font, "Рекомендация:", vx + 6, ay + 7, sw - 24, ACCENT_CYAN);
        drawWrappedLine(g, advice, vx + 6, ay + 20, sw - 24, (dry || slow) ? SOFT_AMBER : TEXT_MAIN);
    }

    private void drawStageParticles(GuiGraphics g, int s, int x, int y, int w, int h,
                                    float anim, boolean running, boolean hasWater) {
        if (!running) return;
        if (s == 0) {
            Gui25DSceneSC.drawSparks(g, x + w / 2, y + h / 2 + 4, w / 3, h / 4, anim, 0xFFE6C88A, 5);
        } else if (s == 1 && hasWater) {
            for (int i = 0; i < 6; i++) {
                int dx = x + 8 + ((i * 7) % Math.max(8, w - 16));
                int dy = y + 6 + ((int) (anim * 2.2F + i * 5) % Math.max(8, h - 14));
                g.fill(dx, dy, dx + 1, dy + 4, 0xCC70C8FF);
            }
        } else if (s == 2) {
            Gui25DSceneSC.drawPulseAura(g, x + w / 2, y + h / 2, Math.min(w, h) / 4, anim, 0xFF64D2F0);
            Gui25DSceneSC.drawSparks(g, x + w / 2, y + h / 2, w / 3, h / 4, anim * 1.4F, 0xFF8CE4FF, 5);
        } else if (s == 3) {
            Gui25DSceneSC.drawPulseAura(g, x + w / 2, y + h / 2, Math.min(w, h) / 4, anim, 0xFFF09640);
            Gui25DSceneSC.drawSparks(g, x + w / 2, y + h / 2, w / 3, h / 4, anim, 0xFFFFB85C, 6);
        }
    }

    private ItemStack pickBeltSample(int seg) {
        ItemStack direct = menu.getConveyorSample(seg);
        if (!direct.isEmpty()) return direct;
        for (int i = seg; i >= 0; i--) {
            ItemStack st = menu.getConveyorSample(i);
            if (!st.isEmpty()) return st;
        }
        for (int i = 0; i < 5; i++) {
            ItemStack st = menu.getConveyorSample(i);
            if (!st.isEmpty()) return st;
        }
        return ItemStack.EMPTY;
    }

    // ------------------------------------------------------------------ Tab 1: Store

    private static final String[] ELEC_ADV_MAT_IDS = {
            "siliconage:silicon_material_si_ingot",
            "siliconage:ingot_copper",
            "siliconage:polymer_plate",
            "siliconage:dust_aluminium_oxide",
            "siliconage:dust_hafnium",
            "siliconage:silicon_material_die",
            "siliconage:silicon_material_processor_wafer"
    };

    private static ItemStack itemById(String fullId) {
        ResourceLocation rl = ResourceLocation.tryParse(fullId);
        if (rl == null) return ItemStack.EMPTY;
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(rl);
        return item == net.minecraft.world.item.Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    private static ItemStack elecToolGhost(int idx) {
        if (idx < 0 || idx >= BlockEntityFactoryControllerSC.ELEC_TOOL_TYPES.length) return ItemStack.EMPTY;
        return new ItemStack(com.sc.init.SCContent4.tool(
                BlockEntityFactoryControllerSC.ELEC_TOOL_TYPES[idx]).get());
    }

    /** Renders a soft cyan-tinted holographic ghost icon inside an empty slot (shader-safe). */
    private static void drawHoloGhostItem(GuiGraphics g, ItemStack ghost, int gx, int gy) {
        if (ghost.isEmpty()) return;
        g.renderItem(ghost, gx, gy);
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, 200.0F);
        g.fill(gx, gy, gx + 16, gy + 16, 0xAA0C1A26);
        g.pose().popPose();
    }

    private static final String[] CHEM_MAT_IDS = {
            "siliconage:halite_ore",
            "minecraft:coal",
            "siliconage:dust_lithium",
            "siliconage:dust_platinum",
            "siliconage:dust_palladium"
    };
    private static final String[] CHEM_MAT_TIPS = {
            "Для рассола (Щёлочь, Хлор, HCl) и BCl3",
            "Для синтеза Нефти -> Фоторезиста",
            "Для электролиза Фтора -> Плавиковой кислоты (HF)",
            "Катализатор НПЗ (1 пыль = 4 цикла Фоторезиста)",
            "Альтернативный катализатор НПЗ (1 пыль = 4 цикла)"
    };
    private static final String[] ORES_ADV_REAGENT_IDS = {
            "minecraft:coal",
            "siliconage:coke",
            "siliconage:halite_ore",
            "siliconage:halite_ore",
            "siliconage:ingot_magnesium",
            "siliconage:ingot_magnesium"
    };
    private static final String[] ORES_ADV_REAGENT_TIPS = {
            "Уголь или кокс — для стали (домна) и титана",
            "Кокс или уголь — для стали и восстановления Ti",
            "Галитовая руда — для рассола и хлора (линия титана)",
            "Галитовая руда — для рассола и хлора (линия титана)",
            "Слиток магния — восстановитель для линии титана",
            "Слиток магния — восстановитель для линии титана"
    };

    private void drawStoreTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        PlantKind pk = menu.getPlantKind();
        if (pk == PlantKind.ELECTRONICS) {
            drawElecStoreTab(g, x, y, sx, sy, sw, sh, rx, ry);
            return;
        }
        if (pk == PlantKind.ELECTRONICS_ADV) {
            drawElecAdvStoreTab(g, x, y, sx, sy, sw, sh, rx, ry);
            return;
        }
        if (pk == PlantKind.CHEMISTRY_ADV) {
            drawChemAdvStoreTab(g, x, y, sx, sy, sw, sh, rx, ry);
            return;
        }

        boolean adv = pk == PlantKind.ORES_ADV;
        boolean chem = pk == PlantKind.CHEMISTRY;
        TextFitSC.draw(g, font, adv ? "Вход (руды)" : chem ? "Сырьё (реагенты)" : "Вход (руда / полуфабрикаты)",
                x + FactoryMenu.STORE_IN_X, sy + 8, adv ? 76 : 120, ACCENT_CYAN);
        if (adv) {
            TextFitSC.drawCentered(g, font, "Реагенты", x + FactoryMenu.STORE_REAGENT_X + 18, sy + 8, 68, SOFT_AMBER);
        } else if (chem) {
            TextFitSC.drawCentered(g, font, "Сброс лишн.", sx + 134, sy + 8, 76, SOFT_AMBER);
        }
        TextFitSC.drawRight(g, font, "Выход", x + FactoryMenu.STORE_OUT_X + 70, sy + 8, 80, SOFT_GREEN);

        for (int i = 0; i < FactoryMenu.INPUT_COUNT; i++) {
            var sl = menu.getSlot(FactoryMenu.INPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
            if (chem && !sl.hasItem() && i < CHEM_MAT_IDS.length) {
                ItemStack ghost = itemById(CHEM_MAT_IDS[i]);
                drawHoloGhostItem(g, ghost, x + sl.x, y + sl.y);
                if (GuiBigSC.isOver(sl.x, sl.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), CHEM_MAT_TIPS[i]);
                }
            }
        }
        for (int i = 0; i < FactoryMenu.OUTPUT_COUNT; i++) {
            var sl = menu.getSlot(FactoryMenu.OUTPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }

        if (adv) {
            String[] rLabels = {"Уголь", "Галит", "Магний"};
            for (int i = 0; i < FactoryMenu.REAGENT_COUNT; i++) {
                var sl = menu.getSlot(FactoryMenu.REAGENT_START + i);
                GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
                if (!sl.hasItem() && i < ORES_ADV_REAGENT_IDS.length) {
                    ItemStack ghost = itemById(ORES_ADV_REAGENT_IDS[i]);
                    drawHoloGhostItem(g, ghost, x + sl.x, y + sl.y);
                    if (GuiBigSC.isOver(sl.x, sl.y, 16, 16, rx, ry)) {
                        setHover(ghost.getHoverName().getString(), ORES_ADV_REAGENT_TIPS[i]);
                    }
                }
            }
            for (int row = 0; row < 3; row++) {
                int ly = y + FactoryMenu.STORE_REAGENT_Y + row * 18 + 4;
                TextFitSC.draw(g, font, rLabels[row], x + FactoryMenu.STORE_REAGENT_X + 38, ly, 42, TEXT_DIM);
            }
            // Place Unload / Sort buttons neatly under the slot grids above footer
            int btnY = sy - y + 80;
            addBtn(sx - x + 8, btnY, 120, 14, FactoryMenu.BTN_UNLOAD, 0,
                    "Выгрузить выход", "Выгрузить выход в соседние сундуки у люков", false, menu.isFormed());
            addBtn(sx - x + 136, btnY, 120, 14, FactoryMenu.BTN_SORT, 0,
                    "Сортировать склад", "Объединить и упорядочить вход и выход", false, true);
        } else if (chem) {
            // 5 byproduct spill switches (O2, Ar, NaOH, Cl2, Plates) neatly centered between Input and Output
            var chemExtra = menu.getChemExtra();
            String[] spillLbl = {"O2", "Ar", "Щёл.", "Хлор", "Пластины"};
            String[] spillTip = {
                    "Сброс лишнего Кислорода (чтобы не тормозил Аргон)",
                    "Сброс лишнего Аргона (чтобы не тормозил Кислород)",
                    "Сброс лишней Щёлочи (чтобы не тормозил Хлор)",
                    "Сброс лишнего Хлора (чтобы не тормозила Щёлочь)",
                    "Сброс лишних пластин при переполнении выхода"
            };
            int midX = sx + 93;
            for (int s = 0; s < 4; s++) {
                int bx = midX + (s % 2) * 41;
                int by = sy + 20 + (s / 2) * 16;
                addBtn(bx - x, by - y, 39, 14, FactoryMenu.BTN_CHEM_SPILL, s,
                        spillLbl[s], spillTip[s], chemExtra.isSpillOn(s), true);
            }
            addBtn(midX - x, sy - y + 52, 80, 14, FactoryMenu.BTN_CHEM_SPILL, 4,
                    spillLbl[4], spillTip[4], chemExtra.isSpillOn(4), true);

            int btnY = sy - y + 80;
            addBtn(sx - x + 8, btnY, 120, 14, FactoryMenu.BTN_UNLOAD, 0,
                    "Выгрузить выход", "Выгрузить выход в соседние сундуки у люков", false, menu.isFormed());
            addBtn(sx - x + 136, btnY, 120, 14, FactoryMenu.BTN_SORT, 0,
                    "Сортировать склад", "Объединить и упорядочить вход и выход", false, true);
        } else {
            // Center flow arrow + Unload / Sort buttons
            int midX = sx + 92;
            int midW = 84;
            g.fill(midX + 10, sy + 36, midX + midW - 14, sy + 38, ACCENT_CYAN);
            g.fill(midX + midW - 14, sy + 33, midX + midW - 10, sy + 41, ACCENT_CYAN);

            addBtn(midX - x + 4, sy - y + 46, midW - 8, 16, FactoryMenu.BTN_UNLOAD, 0,
                    "Выгрузить", "Выгрузить выход в соседние сундуки у люков", false, menu.isFormed());
            addBtn(midX - x + 4, sy - y + 66, midW - 8, 16, FactoryMenu.BTN_SORT, 0,
                    "Сортировать", "Объединить и упорядочить вход и выход", false, true);
        }

        // Bottom counters inside short screen
        int footerY = sy + sh - 17;
        g.fill(sx + 4, footerY - 3, sx + sw - 4, footerY - 2, CARD_BORDER);
        TextFitSC.draw(g, font, "Обработано: " + formatNum(menu.getProcessedCount()), sx + 8, footerY, 130, TEXT_MAIN);
        TextFitSC.drawRight(g, font, "Скорость: " + menu.getPerMinute() + " оп/мин", sx + sw - 8, footerY, 115, TEXT_DIM);
    }

    /** 1.7.10 canonical Store tab for Electronics Plant (5x3x5): 3x2 Si ingots + 4x2 tools (working+spare) with holo ghosts + 4x2 output + 7 tanks. */
    private void drawElecStoreTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        TextFitSC.draw(g, font, "Слитки Si", x + FactoryMenu.ELEC_IN_X, sy + 5, 58, ACCENT_CYAN);
        TextFitSC.drawCentered(g, font, "Инструменты", x + FactoryMenu.ELEC_TOOL_X + 36, sy + 5, 76, SOFT_AMBER);
        TextFitSC.drawRight(g, font, "Выход", x + FactoryMenu.ELEC_OUT_X + 70, sy + 5, 68, SOFT_GREEN);

        if (GuiBigSC.isOver(FactoryMenu.ELEC_TOOL_X, sy - y + 3, 72, 11, rx, ry)) {
            setHover("Инструменты цеха (4 пары)",
                    "Верхний ряд: рабочие инструменты",
                    "Нижний ряд: запасные (автозамена при поломке)");
        }

        ItemStack siGhost = itemById("siliconage:silicon_material_si_ingot");
        for (int i = 0; i < 6; i++) {
            var sl = menu.getSlot(FactoryMenu.INPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
            if (!sl.hasItem()) {
                drawHoloGhostItem(g, siGhost, x + sl.x, y + sl.y);
                if (GuiBigSC.isOver(sl.x, sl.y, 16, 16, rx, ry)) {
                    setHover("Слиток кремния", "Сырьё для резки пластин");
                }
            }
        }

        for (int i = 0; i < 4; i++) {
            ItemStack ghost = elecToolGhost(i);
            var work = menu.getSlot(FactoryMenu.TOOL_START + i);
            GuiHoloSC.slot(g, x + work.x, y + work.y, work.hasItem());
            if (!work.hasItem()) {
                drawHoloGhostItem(g, ghost, x + work.x, y + work.y);
                if (GuiBigSC.isOver(work.x, work.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Рабочий слот инструмента");
                }
            }

            var spare = menu.getSlot(FactoryMenu.SPARE_TOOL_START + i);
            GuiHoloSC.slot(g, x + spare.x, y + spare.y, spare.hasItem());
            if (!spare.hasItem()) {
                drawHoloGhostItem(g, ghost, x + spare.x, y + spare.y);
                if (GuiBigSC.isOver(spare.x, spare.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Запасной слот (подменит сломанный)");
                }
            }
        }

        for (int i = 0; i < 8; i++) {
            var sl = menu.getSlot(FactoryMenu.OUTPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }

        // Bottom half: 7 canonical vertical workshop fluid & gas tanks (1.7.10 GuiFactoryElecSC.storeBack)
        int divY = sy + 56;
        g.fill(sx + 4, divY, sx + sw - 4, divY + 1, CARD_BORDER);
        TankSpec[] specs = elecTankSpecsWithActiveDopant();
        List<SimpleFluidContent> fluids = menu.getFluidSnapshot();
        int cap = Math.max(1, menu.getTankCapacityMb());
        int tankW = 24;
        int tankH = 44;
        int step = 36;
        int totalW = (specs.length - 1) * step + tankW;
        int startX = sx + (sw - totalW) / 2;
        int tankY = divY + 13;

        for (int i = 0; i < specs.length; i++) {
            TankSpec sp = specs[i];
            int tx = startX + i * step;
            int snapIdx = findSnapshotIndex(sp.fluidId());
            FluidStack fs = snapIdx >= 0 ? fluids.get(snapIdx).copy() : FluidStack.EMPTY;
            TextFitSC.drawCentered(g, font, sp.label(), tx + tankW / 2, divY + 3, step - 2,
                    fs.isEmpty() ? TEXT_DIM : TEXT_MAIN);
            GuiTankGaugeSC.drawCompact(g, tx, tankY, tankW, tankH, fs, cap, false);
            int mb = fs.isEmpty() ? 0 : fs.getAmount();
            String mbTxt = mb >= 10_000 ? (mb / 1000) + "k" : String.valueOf(mb);
            TextFitSC.drawCentered(g, font, mbTxt, tx + tankW / 2, tankY + tankH + 2, step - 2,
                    mb == 0 ? TEXT_DIM : ACCENT_CYAN);
            if (GuiBigSC.isOver(tx - x, tankY - y, tankW, tankH, rx, ry)) {
                String fullName = fluidFullName(sp);
                if (fs.isEmpty()) {
                    setHover(fullName + ": пусто", "Объём: " + formatNum(cap) + " мБ");
                } else {
                    setHover(fullName, formatNum(mb) + " / " + formatNum(cap) + " мБ");
                }
            }
        }
    }

    /** 1.7.10 canonical Store tab for Improved Electronics Plant (7x3..5x7): 4x2 materials (with holo ghosts) + 4x2 output + 8x2 tools (working+spare) with holo ghosts. */
    private void drawElecAdvStoreTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        TextFitSC.draw(g, font, "Материалы", x + FactoryMenu.ELEC_ADV_IN_X, sy + 4, 76, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Выход", x + FactoryMenu.ELEC_ADV_OUT_X + 70, sy + 4, 70, SOFT_GREEN);

        for (int i = 0; i < 8; i++) {
            var sl = menu.getSlot(FactoryMenu.INPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
            if (!sl.hasItem() && i < ELEC_ADV_MAT_IDS.length) {
                ItemStack ghost = itemById(ELEC_ADV_MAT_IDS[i]);
                drawHoloGhostItem(g, ghost, x + sl.x, y + sl.y);
                if (GuiBigSC.isOver(sl.x, sl.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Слот сырья цеха");
                }
            }
        }
        for (int i = 0; i < 8; i++) {
            var sl = menu.getSlot(FactoryMenu.OUTPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }

        // Center Unload & Sort buttons between Materials and Output
        int midX = sx + 94;
        addBtn(midX - x, sy - y + 16, 80, 14, FactoryMenu.BTN_UNLOAD, 0,
                "Выгрузить", "Выгрузить выход в соседние сундуки у люков", false, menu.isFormed());
        addBtn(midX - x, sy - y + 34, 80, 14, FactoryMenu.BTN_SORT, 0,
                "Сортировать", "Упорядочить сырьё и выход", false, true);

        // Lower section: 8 pairs of tools (working row + spare row) with holo ghost icons
        int divY = sy + 54;
        g.fill(sx + 4, divY, sx + sw - 4, divY + 1, CARD_BORDER);
        TextFitSC.drawCentered(g, font, "Инструменты (8 пар: рабочий / запасной)",
                sx + sw / 2, divY + 3, sw - 12, SOFT_AMBER);
        TextFitSC.drawRight(g, font, "Раб.", x + FactoryMenu.ELEC_ADV_TOOL_X - 4,
                y + FactoryMenu.ELEC_ADV_TOOL_Y + 4, 48, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Зап.", x + FactoryMenu.ELEC_ADV_TOOL_X - 4,
                y + FactoryMenu.ELEC_ADV_TOOL_Y + 22, 48, TEXT_DIM);

        for (int i = 0; i < 8; i++) {
            ItemStack ghost = elecToolGhost(i);
            var work = menu.getSlot(FactoryMenu.TOOL_START + i);
            GuiHoloSC.slot(g, x + work.x, y + work.y, work.hasItem());
            if (!work.hasItem()) {
                drawHoloGhostItem(g, ghost, x + work.x, y + work.y);
                if (GuiBigSC.isOver(work.x, work.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Рабочий инструмент");
                }
            }

            var spare = menu.getSlot(FactoryMenu.SPARE_TOOL_START + i);
            GuiHoloSC.slot(g, x + spare.x, y + spare.y, spare.hasItem());
            if (!spare.hasItem()) {
                drawHoloGhostItem(g, ghost, x + spare.x, y + spare.y);
                if (GuiBigSC.isOver(spare.x, spare.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Запасной инструмент (автозамена)");
                }
            }
        }

        var eaInfo = menu.getElecAdvInfo();
        int footerY = sy + sh - 13;
        TextFitSC.draw(g, font, "Внутри: Кр." + eaInfo.stockDies()
                + " Комп." + eaInfo.stockCompound()
                + " Рам." + eaInfo.stockFrames(), sx + 8, footerY, 152, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Баки (8) — вкладка Люки", sx + sw - 8, footerY, 108, TEXT_DIM);
        if (GuiBigSC.isOver(sx - x + 6, footerY - y - 2, 156, 12, rx, ry)) {
            setHover("Запасы внутри цеха (буфер):",
                    "Кристаллы: " + eaInfo.stockDies(),
                    "Компаунд: " + eaInfo.stockCompound(),
                    "Выводные рамки: " + eaInfo.stockFrames());
        }
    }

    private static final String[] CHEM_ADV_MAT_IDS = {
            "siliconage:halite_ore", "minecraft:coal", "siliconage:dust_lithium",
            "siliconage:dust_neodymium", "siliconage:dust_platinum", "siliconage:dust_arsenic",
            "siliconage:dust_titanium", "siliconage:dust_carbon", "siliconage:dust_zirconium",
            "siliconage:silicon_material_metallurgical_si", "siliconage:dust_cerium"
    };

    /** 1.7.10 canonical Store tab for Improved Chemical Plant (EV): 6x3 materials (11 holo ghosts) + 4x2 output (rubber/plates). */
    private void drawChemAdvStoreTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        TextFitSC.draw(g, font, "Сырьё цеха (18 слотов)", x + FactoryMenu.CHEM_ADV_IN_X, sy + 6, 114, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Выход (резина/пласт.)", x + FactoryMenu.CHEM_ADV_OUT_X + 70, sy + 6, 108, SOFT_GREEN);

        for (int i = 0; i < FactoryMenu.INPUT_COUNT; i++) {
            var sl = menu.getSlot(FactoryMenu.INPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
            if (!sl.hasItem() && i < CHEM_ADV_MAT_IDS.length) {
                ItemStack ghost = itemById(CHEM_ADV_MAT_IDS[i]);
                drawHoloGhostItem(g, ghost, x + sl.x, y + sl.y);
                if (GuiBigSC.isOver(sl.x, sl.y, 16, 16, rx, ry)) {
                    setHover(ghost.getHoverName().getString(), "Сырьё для синтеза химикатов");
                }
            }
        }
        for (int i = 0; i < FactoryMenu.REAGENT_COUNT; i++) {
            var sl = menu.getSlot(FactoryMenu.REAGENT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }
        for (int i = 0; i < 8; i++) {
            var sl = menu.getSlot(FactoryMenu.OUTPUT_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }

        int btnY = sy - y + 76;
        addBtn(sx - x + 8, btnY, 120, 14, FactoryMenu.BTN_UNLOAD, 0,
                "Выгрузить выход", "Выгрузить резину и пластины в соседние сундуки у люков", false, menu.isFormed());
        addBtn(sx - x + 136, btnY, 120, 14, FactoryMenu.BTN_SORT, 0,
                "Сортировать склад", "Объединить и упорядочить сырьё и выход", false, true);

        var ca = menu.getChemAdvInfo();
        int footerY = sy + sh - 13;
        TextFitSC.draw(g, font, "Катализатор Pt: " + ca.catalyst() + "/4 | Утиль: " + (ca.hasDisposal() ? "Есть" : "Нет"),
                sx + 8, footerY, 162, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "23 бака — вкладка Баки", sx + sw - 8, footerY, 102, TEXT_DIM);
    }

    // ------------------------------------------------------------------ Tab 2: Hatches & Exact Per-Plant Tanks

    private record TankSpec(String fluidId, String label, int color) {}

    private static final TankSpec[] TANKS_ORES = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA)
    };
    private static final TankSpec[] TANKS_ORES_ADV = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA),
            new TankSpec("siliconage:naoh", "Щёлочь", 0xFF9AC8E0)
    };
    private static final TankSpec[] TANKS_CHEM = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA),
            new TankSpec("siliconage:oxygen", "O2", 0xFF56BFE6),
            new TankSpec("siliconage:argon", "Ar", 0xFFA97CE6),
            new TankSpec("siliconage:photoresist", "Фот.", 0xFFE49D4C),
            new TankSpec("siliconage:developer", "Пров.", 0xFF56C9A6),
            new TankSpec("siliconage:hf", "HF", 0xFF9ED456),
            new TankSpec("siliconage:bcl3", "BCl3", 0xFFC9C458),
            new TankSpec("siliconage:hcl", "HCl", 0xFF66C978),
            new TankSpec("siliconage:naoh", "Щёл.", 0xFF9AC8E0),
            new TankSpec("siliconage:chlorine", "Хлор", 0xFFB5D64F)
    };
    private static final TankSpec[] TANKS_ELEC = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA),
            new TankSpec("siliconage:oxygen", "O2", 0xFF56BFE6),
            new TankSpec("siliconage:argon", "Ar", 0xFFA97CE6),
            new TankSpec("siliconage:photoresist", "Фот.", 0xFFE49D4C),
            new TankSpec("siliconage:developer", "Пров.", 0xFF56C9A6),
            new TankSpec("siliconage:hf", "HF", 0xFF9ED456),
            new TankSpec("siliconage:bcl3", "BCl3", 0xFFC9C458)
    };
    private static final TankSpec[] TANKS_ELEC_ADV = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA),
            new TankSpec("siliconage:oxygen", "O2", 0xFF56BFE6),
            new TankSpec("siliconage:argon", "Ar", 0xFFA97CE6),
            new TankSpec("siliconage:photoresist", "Фот.", 0xFFE49D4C),
            new TankSpec("siliconage:developer", "Пров.", 0xFF56C9A6),
            new TankSpec("siliconage:hf", "HF", 0xFF9ED456),
            new TankSpec("siliconage:bcl3", "BCl3", 0xFFC9C458),
            new TankSpec("siliconage:krypton", "Kr", 0xFFC086EE)
    };

    private TankSpec[] plantTankSpecs() {
        return switch (menu.getPlantKind()) {
            case ORES -> TANKS_ORES;
            case ORES_ADV -> TANKS_ORES_ADV;
            case CHEMISTRY -> TANKS_CHEM;
            case ELECTRONICS -> elecTankSpecsWithActiveDopant();
            case ELECTRONICS_ADV -> elecAdvTankSpecsWithActiveDopant();
            case CHEMISTRY_ADV -> new TankSpec[0];
        };
    }

    private TankSpec[] elecTankSpecsWithActiveDopant() {
        TankSpec[] arr = TANKS_ELEC.clone();
        if (findSnapshotIndex("siliconage:ph3") >= 0) {
            arr[6] = new TankSpec("siliconage:ph3", "PH3", 0xFFD8A8D8);
        } else if (findSnapshotIndex("siliconage:ash3") >= 0) {
            arr[6] = new TankSpec("siliconage:ash3", "AsH3", 0xFFD8D0A0);
        }
        return arr;
    }

    private TankSpec[] elecAdvTankSpecsWithActiveDopant() {
        TankSpec[] arr = TANKS_ELEC_ADV.clone();
        if (findSnapshotIndex("siliconage:ph3") >= 0) {
            arr[6] = new TankSpec("siliconage:ph3", "PH3", 0xFFD8A8D8);
        } else if (findSnapshotIndex("siliconage:ash3") >= 0) {
            arr[6] = new TankSpec("siliconage:ash3", "AsH3", 0xFFD8D0A0);
        }
        return arr;
    }

    private int findSnapshotIndex(String fluidId) {
        List<SimpleFluidContent> fluids = menu.getFluidSnapshot();
        ResourceLocation target = ResourceLocation.tryParse(fluidId);
        if (target == null) return -1;
        var f = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(target);
        for (int i = 0; i < fluids.size(); i++) {
            if (!fluids.get(i).isEmpty() && fluids.get(i).getFluid() == f) return i;
        }
        return -1;
    }

    private static final TankSpec[] TANKS_CHEM_ADV = {
            new TankSpec("minecraft:water", "Вода", 0xFF3494DA),
            new TankSpec("siliconage:oxygen", "O2", 0xFF5CC4EA),
            new TankSpec("siliconage:argon", "Ar", 0xFFAA7EE8),
            new TankSpec("siliconage:liquid_helium", "He", 0xFFE8A47C),
            new TankSpec("siliconage:krypton", "Kr", 0xFF8CE2EC),
            new TankSpec("siliconage:hydrogen", "H2", 0xFF66BAEE),
            new TankSpec("siliconage:naoh", "NaOH", 0xFFD4E6F0),
            new TankSpec("siliconage:chlorine", "Cl2", 0xFFB8DC4E),
            new TankSpec("siliconage:heavy_water", "D2O", 0xFF3A72D8),
            new TankSpec("siliconage:deuterium", "D2", 0xFF7ADAD8),
            new TankSpec("siliconage:fluorine", "F2", 0xFFCCE86A),
            new TankSpec("siliconage:hcl", "HCl", 0xFFDEDB54),
            new TankSpec("siliconage:hf", "HF", 0xFF9ED85A),
            new TankSpec("siliconage:developer", "Пров.", 0xFFC87CE0),
            new TankSpec("siliconage:crude_oil", "Нефть", 0xFF2C3238),
            new TankSpec("siliconage:diesel", "Диз.", 0xFFB67836),
            new TankSpec("siliconage:photoresist", "Фот.", 0xFFA23E8E),
            new TankSpec("siliconage:ph3", "PH3", 0xFF66BE8A),
            new TankSpec("siliconage:bcl3", "BCl3", 0xFFC9BA52),
            new TankSpec("siliconage:ash3", "AsH3", 0xFF8898A6),
            new TankSpec("siliconage:ticl4", "TiCl4", 0xFFE2CA5A),
            new TankSpec("siliconage:zrcl4", "ZrCl4", 0xFFCED8DE),
            new TankSpec("siliconage:sihcl3", "SiHCl3", 0xFFC2DC82)
    };

    private static String fluidFullNameById(String fluidId, String fallback) {
        if (fluidId == null || fluidId.isEmpty()) return fallback;
        ResourceLocation rl = ResourceLocation.tryParse(fluidId);
        if (rl != null && net.minecraft.core.registries.BuiltInRegistries.FLUID.containsKey(rl)) {
            var f = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(rl);
            if (f != net.minecraft.world.level.material.Fluids.EMPTY) {
                String desc = f.getFluidType().getDescription().getString();
                if (!desc.isEmpty()) return desc;
            }
        }
        return fallback;
    }

    private static String fluidFullName(TankSpec sp) {
        return fluidFullNameById(sp.fluidId(), sp.label());
    }

    private static String shortPinLabel(String pinnedFluid) {
        if (pinnedFluid == null || pinnedFluid.isEmpty()) return "Всё";
        for (TankSpec spec : TANKS_CHEM_ADV) {
            if (spec.fluidId().equals(pinnedFluid)) return spec.label();
        }
        for (TankSpec spec : TANKS_CHEM) {
            if (spec.fluidId().equals(pinnedFluid)) return spec.label();
        }
        int colon = pinnedFluid.indexOf(':');
        String p = colon >= 0 ? pinnedFluid.substring(colon + 1) : pinnedFluid;
        return p.length() > 6 ? p.substring(0, 6) : p;
    }

    private void drawHatchesTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        List<SimpleFluidContent> fluids = menu.getFluidSnapshot();
        int cap = Math.max(1, menu.getTankCapacityMb());
        TankSpec[] specs = plantTankSpecs();
        PlantKind pk = menu.getPlantKind();

        if (specs.length == 0) {
            // CHEMISTRY_ADV: all 23 named tanks live on dedicated "Баки" tab
            TextFitSC.draw(g, font, "Резервуары цеха (23 вещества)", sx + 6, sy + 6, 180, ACCENT_CYAN);
            g.fill(sx + 6, sy + 18, sx + sw - 6, sy + 92, CARD_BORDER);
            g.fill(sx + 7, sy + 19, sx + sw - 7, sy + 91, CARD_BG);
            TextFitSC.draw(g, font, "Все 23 газа и жидкости — на вкладке Баки", sx + 12, sy + 26, sw - 24, TEXT_MAIN);
            TextFitSC.draw(g, font, "Люков: " + menu.getBoundHatchCount() + " | Розеток EU: " + menu.getBoundSocketCount(),
                    sx + 12, sy + 42, sw - 24, ACCENT_CYAN);
            TextFitSC.draw(g, font, "Бак: " + formatNum(cap) + " мБ | Утиль: " + (menu.hasDisposalTank() ? "Есть" : "Нет"),
                    sx + 12, sy + 56, sw - 24, TEXT_DIM);
            TextFitSC.draw(g, font, "Люк Все отдаёт только туда, где вещество уже принимают",
                    sx + 12, sy + 72, sw - 24, SOFT_GREEN);
        } else if (specs.length <= 2) {
            // ORES (1 tank: Вода) or ORES_ADV (2 tanks: Вода, Щёлочь) — large canonical vertical tanks + wide summary
            TextFitSC.draw(g, font, specs.length == 1 ? "Бак цеха (Вода)" : "Баки цеха (2)", sx + 6, sy + 6, 120, ACCENT_CYAN);
            int tankStep = specs.length == 1 ? 38 : 34;
            for (int i = 0; i < specs.length; i++) {
                TankSpec sp = specs[i];
                int tx = sx + 10 + i * tankStep;
                int ty = sy + 18;
                int snapIdx = findSnapshotIndex(sp.fluidId());
                FluidStack fs = snapIdx >= 0 ? fluids.get(snapIdx).copy() : FluidStack.EMPTY;
                GuiTankGaugeSC.drawCompact(g, tx, ty, 22, 68, fs, cap, false);
                TextFitSC.drawCentered(g, font, sp.label(), tx + 11, ty + 70, 32, TEXT_DIM);
                if (!fs.isEmpty()) {
                    int cx = tx - x + 5;
                    int cy = ty - y + 79;
                    GuiBigSC.drawClearButton(g, x + cx, y + cy, clearArm.isArmed(snapIdx),
                            GuiBigSC.isOverClear(cx, cy, rx, ry));
                }
                if (GuiBigSC.isOver(tx - x, ty - y, 22, 68, rx, ry)) {
                    String fullName = fluidFullName(sp);
                    if (fs.isEmpty()) {
                        setHover(fullName + ": пусто", "Объём: " + formatNum(cap) + " мБ");
                    } else {
                        setHover(fullName,
                                formatNum(fs.getAmount()) + " / " + formatNum(cap) + " мБ",
                                "Shift+ЛКМ или кнопка X (2 клика): слить");
                    }
                }
            }
            int infoX = sx + (specs.length == 1 ? 52 : 84);
            int infoW = sx + sw - 6 - infoX;
            g.fill(infoX, sy + 18, infoX + infoW, sy + 92, CARD_BORDER);
            g.fill(infoX + 1, sy + 19, infoX + infoW - 1, sy + 91, CARD_BG);
            TextFitSC.draw(g, font, "Сводка портов", infoX + 6, sy + 24, infoW - 12, TEXT_MAIN);
            TextFitSC.draw(g, font, "Люков: " + menu.getBoundHatchCount(), infoX + 6, sy + 38, infoW - 12, ACCENT_CYAN);
            TextFitSC.draw(g, font, "Розеток EU: " + menu.getBoundSocketCount(), infoX + 6, sy + 51, infoW - 12, SOFT_AMBER);
            TextFitSC.draw(g, font, "Бак: " + formatNum(cap) + " мБ", infoX + 6, sy + 64, infoW - 12, TEXT_DIM);
            TextFitSC.draw(g, font, "Утиль: " + (menu.hasDisposalTank() ? "Есть" : "Нет"), infoX + 6, sy + 77, infoW - 12,
                    menu.hasDisposalTank() ? SOFT_GREEN : TEXT_DIM);
        } else {
            // CHEMISTRY (10 tanks) or ELECTRONICS (7/8 tanks) — 100% canonical vertical GuiTankGaugeSC.drawCompact!
            int n = specs.length;
            int tankW = n >= 10 ? 22 : 24;
            int tankH = 56;
            int gap = n >= 10 ? 3 : 6;
            int step = tankW + gap;
            int totalW = (n - 1) * step + tankW;
            int startX = sx + (sw - totalW) / 2;
            int tankY = sy + 15;

            TextFitSC.draw(g, font, "Баки цеха (" + n + ")", sx + 6, sy + 4, 110, ACCENT_CYAN);
            TextFitSC.drawRight(g, font, "Люк:" + menu.getBoundHatchCount() + " Роз:" + menu.getBoundSocketCount()
                    + " | " + formatNum(cap) + " мБ", sx + sw - 6, sy + 4, 152, TEXT_DIM);

            for (int i = 0; i < n; i++) {
                TankSpec sp = specs[i];
                int tx = startX + i * step;
                int snapIdx = findSnapshotIndex(sp.fluidId());
                FluidStack fs = snapIdx >= 0 ? fluids.get(snapIdx).copy() : FluidStack.EMPTY;
                GuiTankGaugeSC.drawCompact(g, tx, tankY, tankW, tankH, fs, cap, false);
                TextFitSC.drawCentered(g, font, sp.label(), tx + tankW / 2, tankY + tankH + 2, step,
                        fs.isEmpty() ? TEXT_DIM : TEXT_MAIN);
                if (!fs.isEmpty()) {
                    int cx = tx - x + (tankW - 10) / 2;
                    int cy = tankY - y + tankH + 11;
                    GuiBigSC.drawClearButton(g, x + cx, y + cy, clearArm.isArmed(snapIdx),
                            GuiBigSC.isOverClear(cx, cy, rx, ry));
                }
                if (GuiBigSC.isOver(tx - x, tankY - y, tankW, tankH + 10, rx, ry)) {
                    String fullName = fluidFullName(sp);
                    if (fs.isEmpty()) {
                        setHover(fullName + ": пусто", "Объём: " + formatNum(cap) + " мБ");
                    } else {
                        setHover(fullName,
                                formatNum(fs.getAmount()) + " / " + formatNum(cap) + " мБ",
                                "Shift+ЛКМ или X (2 клика): слить");
                    }
                }
            }
        }

        // Bottom: List of bound hatches with Auto/In/Out + Fluid Pin (for Chem) + Show button
        int listY = specs.length > 2 ? sy + 96 : sy + 108;
        g.fill(sx + 4, listY - 2, sx + sw - 4, listY - 1, CARD_BORDER);
        List<FactoryMenu.HatchEntry> hatches = menu.getHatchEntries();
        TextFitSC.draw(g, font, "Люки завода (" + hatches.size() + ")", sx + 6, listY + 2, 160, TEXT_MAIN);

        int maxVisible = 6;
        int maxScroll = Math.max(0, hatches.size() - maxVisible);
        hatchScroll = Math.clamp(hatchScroll, 0, maxScroll);

        if (hatches.isEmpty()) {
            TextFitSC.drawCentered(g, font, "Люки не подключены или завод не собран",
                    sx + sw / 2, listY + 40, sw - 16, TEXT_DIM);
            return;
        }

        boolean showPin = pk == PlantKind.CHEMISTRY || pk == PlantKind.CHEMISTRY_ADV;
        for (int row = 0; row < maxVisible && row + hatchScroll < hatches.size(); row++) {
            var h = hatches.get(row + hatchScroll);
            int ryPos = listY + 15 + row * 16;
            g.fill(sx + 6, ryPos, sx + sw - 6, ryPos + 14, row % 2 == 0 ? 0xFF0E1B26 : 0xFF0B1620);

            if (showPin && h.fluid()) {
                String label = "Жидк.[" + h.wall() + "]";
                TextFitSC.draw(g, font, label, sx + 8, ryPos + 3, 56, ACCENT_CYAN);
                String[] shortModes = {"Авт", "Вх", "Вых"};
                for (int m = 0; m < 3; m++) {
                    int bx = sx + 66 + m * 27;
                    addBtn(bx - x, ryPos - y + 1, 25, 12, FactoryMenu.BTN_HATCH_MODE, h.index() * 4 + m,
                            shortModes[m], "Режим люка: " + HATCH_MODES[m], h.mode() == m, true);
                }
                String pinLbl = shortPinLabel(h.pinnedFluid());
                boolean pinned = h.pinnedFluid() != null && !h.pinnedFluid().isEmpty();
                String pinFull = pinned ? fluidFullNameById(h.pinnedFluid(), pinLbl) : "Все вещества";
                addBtn(sx - x + 150, ryPos - y + 1, 56, 12, FactoryMenu.BTN_HATCH_PIN,
                        h.index() + (hasShiftDown() ? 100 : 0),
                        pinLbl, "Фильтр люка: " + pinFull + " (ЛКМ: вперёд, Shift+ЛКМ: назад)", pinned, true);
                addBtn(sx - x + 210, ryPos - y + 1, 50, 12, ACT_LOCAL_SHOW_HATCH - h.index(), h.index(),
                        "Показать", "Подсветить этот люк в мире на 10 сек", false, true);
            } else {
                String label = (h.fluid() ? "Жидк." : "Предм.") + " [" + h.wall() + "]";
                TextFitSC.draw(g, font, label, sx + 9, ryPos + 3, 76, h.fluid() ? ACCENT_CYAN : SOFT_AMBER);
                for (int m = 0; m < 3; m++) {
                    int bx = sx + 88 + m * 36;
                    boolean active = h.mode() == m;
                    addBtn(bx - x, ryPos - y + 1, 34, 12, FactoryMenu.BTN_HATCH_MODE, h.index() * 4 + m,
                            HATCH_MODES[m], "Режим люка: " + HATCH_MODES[m], active, true);
                }
                addBtn(sx - x + 198, ryPos - y + 1, 62, 12, ACT_LOCAL_SHOW_HATCH - h.index(), h.index(),
                        "Показать", "Подсветить этот люк в мире на 10 сек", false, true);
            }
        }
    }

    // ------------------------------------------------------------------ Tab 3: Modules & Tools

    private void drawModulesTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh) {
        TextFitSC.draw(g, font, "Улучшения завода (4 слота)", sx + 8, sy + 10, 160, ACCENT_CYAN);
        for (int i = 0; i < FactoryMenu.UPGRADE_COUNT; i++) {
            var sl = menu.getSlot(FactoryMenu.UPGRADE_START + i);
            GuiHoloSC.slot(g, x + sl.x, y + sl.y, sl.hasItem());
        }

        // Bonus summary right of upgrade slots
        int ctlOcRaw = 0;
        for (int i = 0; i < FactoryMenu.UPGRADE_COUNT; i++) {
            ItemStack st = menu.getSlot(FactoryMenu.UPGRADE_START + i).getItem();
            if (com.sc.item.ItemUpgradeSC.typeOf(st) == com.sc.machine.UpgradeType.OVERCLOCKER) {
                ctlOcRaw += st.getCount();
            }
        }
        int ctlOc = com.sc.machine.UpgradeType.OVERCLOCKER.effectiveCount(ctlOcRaw);
        double speedMult = com.sc.machine.UpgradeType.speedMultiplier(ctlOc);
        int bx = sx + 98;
        int bw = sw - 104;
        g.fill(bx, sy + 18, bx + bw, sy + 72, CARD_BORDER);
        g.fill(bx + 1, sy + 19, bx + bw - 1, sy + 71, CARD_BG);
        TextFitSC.draw(g, font, "Буфер: " + formatEu(menu.getMaxEnergyStored()) + " EU", bx + 5, sy + 22, bw - 10, TEXT_MAIN);
        TextFitSC.draw(g, font, "Баки: " + formatNum(menu.getTankCapacityMb()) + " мБ", bx + 5, sy + 34, bw - 10, ACCENT_CYAN);
        TextFitSC.draw(g, font, "Тир входа: " + menu.getSyncedInputTier().name(), bx + 5, sy + 46, bw - 10, SOFT_AMBER);
        String speedStr = ctlOc == 0
                ? "Скорость: x1.0 (0 уск.)"
                : String.format(java.util.Locale.ROOT, "Скорость: x%.2f (%d уск.)", speedMult, ctlOc);
        TextFitSC.draw(g, font, speedStr, bx + 5, sy + 58, bw - 10, ctlOc > 0 ? SOFT_GREEN : TEXT_DIM);

        // Info card below upgrades
        g.fill(sx + 6, sy + 76, sx + sw - 6, sy + sh - 8, CARD_BORDER);
        g.fill(sx + 7, sy + 77, sx + sw - 7, sy + sh - 9, CARD_BG);
        TextFitSC.draw(g, font, "Совместимые модули:", sx + 12, sy + 83, sw - 24, TEXT_MAIN);
        TextFitSC.draw(g, font, "Ускоритель, Трансформатор, Хранилище EU, Расширение баков",
                sx + 12, sy + 96, sw - 24, TEXT_DIM);
        if (isElecPlant()) {
            TextFitSC.draw(g, font, "Инструменты цеха (рабочие и запасные) — на вкладке Склад",
                    sx + 12, sy + 110, sw - 24, ACCENT_CYAN);
        }
    }

    // ------------------------------------------------------------------ Tab 4: Build Blueprint (1.7.10 Canon)

    private static final String[] BUILD_ADV_KINDS = {
            "Дробилка", "Промывщик", "Центриф.", "Печь",
            "Обжиг", "Электрол.", "Реактор", "Доменная"
    };
    private static final String[] BUILD_ELEC_KINDS = {
            "Пила", "Окисление", "Фоторез.", "Степпер",
            "Травление", "Имплант.", "Напылит.", "Диск"
    };
    private static final String[] BUILD_EADV_KINDS = {
            "Пила", "Окисл.", "Фотор.", "Степ.",
            "Травл.", "Импл.", "Напыл.", "Диск",
            "Прок.", "Реакт.", "Упак.", "Обжиг", "EUV"
    };

    private void drawBuildTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        int side = menu.getPlantKind().footprintSide();
        int height = Math.max(3, menu.getFormedHeight());
        BlockPos origin = menu.getBoxOrigin();
        List<BlockPos> badList = menu.getBadPositions();
        Set<BlockPos> badSet = new HashSet<>(badList);

        if (selectedLayer < 0 || selectedLayer >= height) {
            if (!badList.isEmpty()) {
                selectedLayer = Math.clamp(badList.get(0).getY() - origin.getY(), 0, height - 1);
            } else {
                selectedLayer = Math.min(1, height - 1);
            }
        }

        // Top layer selector buttons (1 = Низ, 2 = Машины, 3..5 = Верх)
        TextFitSC.draw(g, font, "Слой:", sx + 6, sy + 8, 34, TEXT_DIM);
        for (int l = 0; l < height; l++) {
            boolean active = l == selectedLayer;
            String lbl = String.valueOf(l + 1);
            String tip = l == 0 ? "Слой 1 (пол / фундамент)"
                    : l == height - 1 ? "Слой " + (l + 1) + " (крыша)"
                    : "Слой " + (l + 1) + " (внутри: машины и люки)";
            addBtn(sx - x + 40 + l * 22, sy - y + 5, 20, 14, ACT_LOCAL_LAYER - l, l,
                    lbl, tip, active, true);
        }
        String layerHint = selectedLayer == 0 ? "Фундамент"
                : selectedLayer == height - 1 ? "Крыша" : "Машины и стены";
        TextFitSC.draw(g, font, layerHint, sx + 44 + height * 22, sy + 8, 96, ACCENT_CYAN);

        // Determine controller facing so the controller's wall is ALWAYS at the bottom of the 2D grid (1.7.10 canon!)
        Level level = Minecraft.getInstance().level;
        net.minecraft.core.Direction facing = net.minecraft.core.Direction.NORTH;
        if (level != null && level.hasChunkAt(menu.getMenuBlockPos())) {
            BlockState cbs = level.getBlockState(menu.getMenuBlockPos());
            if (cbs.hasProperty(BlockFactoryPartSC.FACING)) {
                facing = cbs.getValue(BlockFactoryPartSC.FACING);
            }
        }

        // Left: 2D layer blueprint grid (side x side) with real block/machine item icons!
        int cell = side == 7 ? 17 : 22;
        int gridPx = cell * side;
        int gx0 = sx + 8;
        int gy0 = sy + 24;

        BlockPos[] cellPositions = new BlockPos[side * side];
        BlockState[] cellStates = new BlockState[side * side];
        boolean[] cellBad = new boolean[side * side];
        boolean[] cellShell = new boolean[side * side];

        for (int row = 0; row < side; row++) {
            for (int col = 0; col < side; col++) {
                int dx, dz;
                switch (facing) {
                    case SOUTH -> { dx = col; dz = row; }
                    case EAST -> { dx = row; dz = side - 1 - col; }
                    case WEST -> { dx = side - 1 - row; dz = col; }
                    default -> { dx = side - 1 - col; dz = side - 1 - row; } // NORTH
                }
                int idx = row * side + col;
                BlockPos wp = origin.offset(dx, selectedLayer, dz);
                cellPositions[idx] = wp;
                cellBad[idx] = badSet.contains(wp);
                cellShell[idx] = dx == 0 || dx == side - 1 || dz == 0 || dz == side - 1
                        || selectedLayer == 0 || selectedLayer == height - 1;
                cellStates[idx] = level != null && level.hasChunkAt(wp) ? level.getBlockState(wp) : null;
            }
        }

        // Pass 1: batched cell frames & highlights (zero FPS drop!)
        g.drawManaged(() -> {
            g.fill(gx0 - 2, gy0 - 2, gx0 + gridPx + 2, gy0 + gridPx + 2, CARD_BORDER);
            g.fill(gx0 - 1, gy0 - 1, gx0 + gridPx + 1, gy0 + gridPx + 1, PANEL_DARK);
            for (int row = 0; row < side; row++) {
                for (int col = 0; col < side; col++) {
                    int idx = row * side + col;
                    int cx = gx0 + col * cell;
                    int cy = gy0 + row * cell;
                    boolean bad = cellBad[idx];
                    boolean isCtrl = cellPositions[idx].equals(menu.getMenuBlockPos());
                    int frameCol = bad ? 0xFFE03C3C : isCtrl ? ACCENT_CYAN : 0xFF244052;
                    int fillCol = bad ? 0xFF3A0E0E : isCtrl ? 0xFF143040 : 0xFF0E1A26;
                    g.fill(cx, cy, cx + cell - 1, cy + cell - 1, frameCol);
                    g.fill(cx + 1, cy + 1, cx + cell - 2, cy + cell - 2, fillCol);
                }
            }
        });

        // Pass 2: real block & machine textures/icons scaled neatly inside each cell!
        float iconScale = (cell - 3) / 16.0F;
        for (int row = 0; row < side; row++) {
            for (int col = 0; col < side; col++) {
                int idx = row * side + col;
                int cx = gx0 + col * cell;
                int cy = gy0 + row * cell;
                BlockPos wp = cellPositions[idx];
                BlockState st = cellStates[idx];
                boolean bad = cellBad[idx];
                boolean shell = cellShell[idx];

                ItemStack icon = ItemStack.EMPTY;
                String cellTip;
                if (st != null && !st.isAir()) {
                    icon = new ItemStack(st.getBlock().asItem());
                    cellTip = st.getBlock().getName().getString();
                    if (bad) cellTip = "Ошибка: " + cellTip + " не подходит здесь";
                } else {
                    cellTip = bad
                            ? "Ошибка: нужен блок корпуса завода"
                            : (shell ? "Пусто (нужен корпус)" : "Внутри цеха (свободно)");
                }

                if (!icon.isEmpty()) {
                    g.pose().pushPose();
                    g.pose().translate(cx + 1.0F, cy + 1.0F, 0.0F);
                    g.pose().scale(iconScale, iconScale, 1.0F);
                    g.renderItem(icon, 0, 0);
                    g.pose().popPose();
                }

                if (bad) {
                    TextFitSC.drawCentered(g, font, "!", cx + cell / 2, cy + (cell - 8) / 2, cell, 0xFFFF5A5A);
                }

                if (GuiBigSC.isOver(cx - x, cy - y, cell - 1, cell - 1, rx, ry)) {
                    setHover(cellTip, "X:" + wp.getX() + " Y:" + wp.getY() + " Z:" + wp.getZ());
                }
            }
        }
        TextFitSC.drawCentered(g, font, "Контроллер (лицо)", gx0 + gridPx / 2, gy0 + gridPx + 4, gridPx + 4, TEXT_DIM);

        // Right: 1.7.10-style checklist with colored status lamps!
        int rx0 = gx0 + gridPx + 8;
        int rw = sx + sw - 6 - rx0;
        int cardH = Math.max(gridPx + 14, 134);
        g.fill(rx0, gy0 - 2, rx0 + rw, gy0 + cardH, CARD_BORDER);
        g.fill(rx0 + 1, gy0 - 1, rx0 + rw - 1, gy0 + cardH - 1, CARD_BG);

        boolean formed = menu.isFormed();
        int ly = gy0 + 4;
        ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10,
                formed || menu.getBadReasonCode() != BlockEntityFactoryControllerSC.BAD_WALL, true,
                "Каркас " + side + "x" + height + "x" + side);
        ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10,
                formed || menu.getBadReasonCode() != BlockEntityFactoryControllerSC.BAD_INTERIOR, true,
                "Внутри без лишнего");

        if (menu.getPlantKind() == PlantKind.ORES_ADV) {
            int half = (rw - 10) / 2;
            for (int k = 0; k < BlockEntityFactoryControllerSC.ADV_KINDS; k++) {
                int cnt = menu.getAdvKind(k).count();
                int colX = rx0 + 5 + (k % 2) * half;
                int rowY = ly + (k / 2) * 11;
                drawBuildCheck(g, colX, rowY, half - 2, cnt > 0, k == 0,
                        BUILD_ADV_KINDS[k] + ": " + cnt);
            }
            ly += 46;
        } else if (menu.getPlantKind() == PlantKind.ELECTRONICS) {
            int half = (rw - 10) / 2;
            for (int k = 0; k < BlockEntityFactoryControllerSC.ELEC_KINDS; k++) {
                int cnt = menu.getElecKindCount(k);
                int colX = rx0 + 5 + (k % 2) * half;
                int rowY = ly + (k / 2) * 11;
                drawBuildCheck(g, colX, rowY, half - 2, cnt > 0, true,
                        BUILD_ELEC_KINDS[k] + ": " + cnt);
            }
            ly += 46;
        } else if (menu.getPlantKind() == PlantKind.ELECTRONICS_ADV) {
            int half = (rw - 10) / 2;
            for (int k = 0; k < BlockEntityFactoryControllerSC.EADV_KINDS; k++) {
                int cnt = menu.getElecAdvKindCount(k);
                int colX = rx0 + 5 + (k % 2) * half;
                int rowY = ly + (k / 2) * 9;
                boolean req = k != BlockEntityFactoryControllerSC.E_KILN
                        && k != BlockEntityFactoryControllerSC.E_EUV;
                drawBuildCheck(g, colX, rowY, half - 2, cnt > 0, req,
                        BUILD_EADV_KINDS[k] + ":" + cnt);
            }
            ly += 66;
        } else {
            for (int s = 0; s < 4; s++) {
                int cnt = menu.getStageCount(s);
                drawBuildCheck(g, rx0 + 5, ly, rw - 10, cnt > 0, s == 0,
                        stageShort(s) + ": " + cnt + (cnt == 0 && s > 0 ? " (проп.)" : ""));
                ly += 11;
            }
        }

        int itemsH = 0, fluidsH = 0;
        for (var h : menu.getHatchEntries()) {
            if (h.fluid()) fluidsH++; else itemsH++;
        }
        ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10, itemsH > 0, false, "Люков предм.: " + itemsH);
        ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10, fluidsH > 0, false, "Люков жидк.: " + fluidsH);
        ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10, menu.getBoundSocketCount() > 0, false,
                "Розеток EU: " + menu.getBoundSocketCount());
        if (isElecPlant()) {
            int needRad = menu.getPlantKind() == PlantKind.ELECTRONICS_ADV
                    ? menu.getElecAdvInfo().needRadiators()
                    : menu.getElecInfo().needRadiators();
            ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10, menu.getRadiatorCount() >= needRad, false,
                    "Радиаторы: " + menu.getRadiatorCount() + "/" + needRad);
        } else if (menu.getPlantKind() == PlantKind.CHEMISTRY_ADV) {
            ly = drawBuildCheck(g, rx0 + 5, ly, rw - 10, menu.hasDisposalTank(), false,
                    "Утилизатор: " + (menu.hasDisposalTank() ? "Есть" : "Нет (опц.)"));
        }

        String statusLine = formed ? "Структура собрана"
                : (!menu.getBadSummary().isEmpty() ? menu.getBadSummary() : "Проверьте каркас и машины");
        TextFitSC.draw(g, font, statusLine, rx0 + 5, gy0 + cardH - 13, rw - 10,
                formed ? SOFT_GREEN : SOFT_RED);

        addBtn(sx - x + 8, sy - y + sh - 24, sw - 16, 18, ACT_LOCAL_LIGHT_BUILD, 0,
                formed ? "Подсветить контур и люки в мире" : "Подсветить проблемные блоки в мире",
                "Включить 3D-подсветку блоков на 10 секунд", false, true);
    }

    private int drawBuildCheck(GuiGraphics g, int x, int y, int maxW, boolean ok, boolean required, String text) {
        int lamp = ok ? SOFT_GREEN : required ? SOFT_RED : TEXT_DIM;
        int col = ok ? TEXT_MAIN : required ? SOFT_RED : TEXT_DIM;
        g.fill(x, y + 2, x + 4, y + 6, lamp);
        TextFitSC.draw(g, font, text, x + 7, y, Math.max(8, maxW - 7), col);
        return y + 11;
    }

    // ------------------------------------------------------------------ Tab 5: Tanks (ChemAdv — 23 canonical tanks)

    private void drawTanksTab(GuiGraphics g, int x, int y, int sx, int sy, int sw, int sh, int rx, int ry) {
        List<SimpleFluidContent> fluids = menu.getFluidSnapshot();
        int cap = Math.max(1, menu.getTankCapacityMb());
        int cols = 12;
        int cellW = 21;
        int tankW = 19;
        int tankH = 58;
        int startX = sx + (sw - cols * cellW) / 2;
        int row0Y = sy + 24;
        int rowStep = 94;

        TextFitSC.draw(g, font, "Монитор баков цеха (23 вещества)", sx + 6, sy + 5, 168, ACCENT_CYAN);
        TextFitSC.drawRight(g, font, "Объём: " + formatNum(cap) + " мБ", sx + sw - 6, sy + 5, 96, TEXT_DIM);

        for (int i = 0; i < TANKS_CHEM_ADV.length; i++) {
            TankSpec sp = TANKS_CHEM_ADV[i];
            int col = i % cols;
            int row = i / cols;
            int tx = startX + col * cellW + 1;
            int ty = row0Y + row * rowStep;
            int snapIdx = findSnapshotIndex(sp.fluidId());
            FluidStack fs = snapIdx >= 0 ? fluids.get(snapIdx).copy() : FluidStack.EMPTY;

            TextFitSC.drawCentered(g, font, sp.label(), tx + tankW / 2, ty - 9, cellW,
                    fs.isEmpty() ? TEXT_DIM : TEXT_MAIN);
            GuiTankGaugeSC.drawCompact(g, tx, ty, tankW, tankH, fs, cap, false);

            int mb = fs.isEmpty() ? 0 : fs.getAmount();
            String bTxt = mb == 0 ? "0" : (mb >= 1000 ? (mb / 1000) + "в" : "<1");
            TextFitSC.drawCentered(g, font, bTxt, tx + tankW / 2, ty + tankH + 2, cellW,
                    mb == 0 ? TEXT_DIM : ACCENT_CYAN);

            if (!fs.isEmpty()) {
                int cx = tx - x + (tankW - 10) / 2;
                int cy = ty - y + tankH + 11;
                GuiBigSC.drawClearButton(g, x + cx, y + cy, clearArm.isArmed(100 + i),
                        GuiBigSC.isOverClear(cx, cy, rx, ry));
            }
            if (GuiBigSC.isOver(tx - x, ty - y, tankW, tankH + 10, rx, ry)) {
                String fullName = fluidFullName(sp);
                if (fs.isEmpty()) {
                    setHover(fullName + ": пусто", "Объём: " + formatNum(cap) + " мБ");
                } else {
                    setHover(fullName,
                            formatNum(mb) + " / " + formatNum(cap) + " мБ",
                            "Shift+ЛКМ или кнопка X (2 клика): слить");
                }
            }
        }
    }

    // ------------------------------------------------------------------ Buttons & Input

    private void drawButtons(GuiGraphics g, int x, int y, int rx, int ry) {
        for (Btn b : buttons) {
            if (b.label().isEmpty()) continue; // Invisible click region (e.g. machine cutaway)
            boolean hot = b.enabled() && b.hit(rx, ry);
            int bx = x + b.x();
            int by = y + b.y();
            int border = !b.enabled() ? 0xFF28343E : b.active() ? ACCENT_CYAN : hot ? 0xFF648094 : BTN_BORDER;
            int fill = !b.enabled() ? 0xFF101820 : b.active() ? BTN_ACTIVE : hot ? BTN_HOVER : BTN_BG;
            g.fill(bx, by, bx + b.w(), by + b.h(), border);
            g.fill(bx + 1, by + 1, bx + b.w() - 1, by + b.h() - 1, fill);
            TextFitSC.drawCentered(g, font, b.label(), bx + b.w() / 2, by + (b.h() - font.lineHeight) / 2,
                    b.w() - 4, !b.enabled() ? TEXT_DIM : b.active() ? TEXT_MAIN : hot ? 0xFFF0F8FF : 0xFFC5D6E2);
            if (hot && !b.tip().isEmpty()) {
                setHover(b.tip());
            }
        }
    }

    @Override protected boolean onScaledMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.onScaledMouseClicked(mouseX, mouseY, button);
        int rx = (int) mouseX - leftPos;
        int ry = (int) mouseY - topPos;

        // 1. Power & Redstone buttons via standard GuiPowerSC (handles 2-click overvoltage)
        if (power.mouseClicked(mouseX, mouseY, button, leftPos + powerShiftX(), topPos,
                menu.containerId, menu.getMenuBlockPos())) {
            return true;
        }

        // 2. Top tab strip
        int count = menu.getTabCount();
        int startX = SCMenuLayout.Q_SCREEN_X;
        int totalW = SCMenuLayout.Q_SCREEN_W;
        if (ry >= SCMenuLayout.Q_TAB_Y && ry < SCMenuLayout.Q_TAB_Y + SCMenuLayout.Q_TAB_H
                && rx >= startX && rx < startX + totalW) {
            int clickedTab = Math.clamp((rx - startX) * count / totalW, 0, count - 1);
            if (clickedTab != menu.getActiveTab()) {
                zoomStage = -1;
                menu.setClientTab(clickedTab);
                SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_TAB, clickedTab);
                return true;
            } else if (clickedTab == FactoryMenu.TAB_CHAIN && menu.getPlantKind() == PlantKind.ORES_ADV) {
                zoomStage = -1;
                advLinesView.resetToLines();
                return true;
            } else if (clickedTab == FactoryMenu.TAB_CHAIN && menu.getPlantKind() == PlantKind.CHEMISTRY) {
                chemLinesView.resetToGrid();
                return true;
            } else if (clickedTab == FactoryMenu.TAB_CHAIN && menu.getPlantKind() == PlantKind.CHEMISTRY_ADV) {
                chemAdvLinesView.resetToList();
                return true;
            } else if (clickedTab == FactoryMenu.TAB_CHAIN && menu.getPlantKind() == PlantKind.ELECTRONICS) {
                elecChainView.resetToChain();
                return true;
            } else if (clickedTab == FactoryMenu.TAB_CHAIN && menu.getPlantKind() == PlantKind.ELECTRONICS_ADV) {
                elecAdvLinesView.resetToLines();
                return true;
            }
        }

        // 2b. ORES_ADV V3, CHEMISTRY V5, ELECTRONICS V1 & ELECTRONICS_ADV V1 clicks
        if (menu.getPlantKind() == PlantKind.ORES_ADV
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN
                && zoomStage < 0 && !advLinesView.isInStandardOreScheme()) {
            if (advLinesView.mouseClicked(rx, ry)) {
                return true;
            }
        }
        if (menu.getPlantKind() == PlantKind.CHEMISTRY
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN) {
            if (chemLinesView.mouseClicked(rx, ry)) {
                return true;
            }
        }
        if (menu.getPlantKind() == PlantKind.CHEMISTRY_ADV
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN) {
            if (chemAdvLinesView.mouseClicked(rx, ry)) {
                return true;
            }
        }
        if (menu.getPlantKind() == PlantKind.ELECTRONICS
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN) {
            if (elecChainView.mouseClicked(rx, ry)) {
                return true;
            }
        }
        if (menu.getPlantKind() == PlantKind.ELECTRONICS_ADV
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN) {
            if (elecAdvLinesView.mouseClicked(rx, ry)) {
                return true;
            }
        }

        // 3. Tank clear buttons & Shift+click on tanks (Hatches & Tanks tabs)
        if (handleTankClearClicks(rx, ry)) {
            return true;
        }

        // 4. Interactive buttons
        for (Btn b : buttons) {
            if (!b.enabled() || !b.hit(rx, ry)) continue;
            if (b.action() == ACT_LOCAL_BACK) {
                zoomStage = -1;
                return true;
            }
            if (b.action() == ACT_LOCAL_ADV_ALL_LINES) {
                zoomStage = -1;
                advLinesView.resetToLines();
                return true;
            }
            if (b.action() == ACT_LOCAL_ZOOM_PREV) {
                zoomStage = (zoomStage + 3) % 4;
                return true;
            }
            if (b.action() == ACT_LOCAL_ZOOM_NEXT) {
                zoomStage = (zoomStage + 1) % 4;
                return true;
            }
            if (b.action() <= ACT_LOCAL_ZOOM_STAGE && b.action() > ACT_LOCAL_LAYER) {
                zoomStage = Math.clamp(b.arg(), 0, 3);
                return true;
            }
            if (b.action() <= ACT_LOCAL_LAYER && b.action() > ACT_LOCAL_LIGHT_BUILD) {
                selectedLayer = b.arg();
                return true;
            }
            if (b.action() == ACT_LOCAL_LIGHT_BUILD) {
                List<BlockPos> bad = menu.getBadPositions();
                if (!bad.isEmpty()) {
                    FactoryHighlightRendererSC.highlight(bad, 0xFFFF5A5A, 10_000L);
                } else {
                    List<BlockPos> pts = new ArrayList<>();
                    pts.add(menu.getMenuBlockPos());
                    for (var h : menu.getHatchEntries()) pts.add(h.pos());
                    FactoryHighlightRendererSC.highlight(pts, 0xFF56CCE8, 10_000L);
                }
                onClose();
                return true;
            }
            if (b.action() <= ACT_LOCAL_SHOW_HATCH) {
                int hIdx = b.arg();
                for (var h : menu.getHatchEntries()) {
                    if (h.index() == hIdx) {
                        FactoryHighlightRendererSC.highlight(List.of(h.pos()), 0xFF56CCE8, 10_000L);
                        onClose();
                        return true;
                    }
                }
                return true;
            }
            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), b.action(), b.arg());
            return true;
        }

        return super.onScaledMouseClicked(mouseX, mouseY, button);
    }

    private boolean handleTankClearClicks(int rx, int ry) {
        int tab = menu.getActiveTab();
        List<SimpleFluidContent> fluids = menu.getFluidSnapshot();
        if (tab == FactoryMenu.TAB_HATCHES) {
            TankSpec[] specs = plantTankSpecs();
            if (specs.length <= 2 && specs.length > 0) {
                int tankStep = specs.length == 1 ? 38 : 34;
                for (int i = 0; i < specs.length; i++) {
                    int snapIdx = findSnapshotIndex(specs[i].fluidId());
                    if (snapIdx < 0) continue;
                    int tx = SCMenuLayout.Q_SCREEN_X + 10 + i * tankStep;
                    int ty = SCMenuLayout.Q_SCREEN_Y + 18;
                    int cx = tx + 5;
                    int cy = ty + 79;
                    if (GuiBigSC.isOverClear(cx, cy, rx, ry)) {
                        if (clearArm.click(snapIdx)) {
                            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_CLEAR_FLUID, snapIdx);
                        }
                        return true;
                    }
                    if (hasShiftDown() && GuiBigSC.isOver(tx, ty, 22, 68, rx, ry)) {
                        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_CLEAR_FLUID, snapIdx);
                        return true;
                    }
                }
            } else if (specs.length > 2) {
                int n = specs.length;
                int tankW = n >= 10 ? 22 : 24;
                int tankH = 56;
                int gap = n >= 10 ? 3 : 6;
                int step = tankW + gap;
                int totalW = (n - 1) * step + tankW;
                int startX = SCMenuLayout.Q_SCREEN_X + (SCMenuLayout.Q_SCREEN_W - totalW) / 2;
                int tankY = SCMenuLayout.Q_SCREEN_Y + 15;
                for (int i = 0; i < n; i++) {
                    int snapIdx = findSnapshotIndex(specs[i].fluidId());
                    if (snapIdx < 0) continue;
                    int tx = startX + i * step;
                    int cx = tx + (tankW - 10) / 2;
                    int cy = tankY + tankH + 11;
                    if (GuiBigSC.isOverClear(cx, cy, rx, ry)) {
                        if (clearArm.click(snapIdx)) {
                            SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_CLEAR_FLUID, snapIdx);
                        }
                        return true;
                    }
                    if (hasShiftDown() && GuiBigSC.isOver(tx, tankY, tankW, tankH + 10, rx, ry)) {
                        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), FactoryMenu.BTN_CLEAR_FLUID, snapIdx);
                        return true;
                    }
                }
            }
        } else if (tab == FactoryMenu.TAB_TANKS) {
            int cols = 12;
            int cellW = 21;
            int tankW = 19;
            int tankH = 58;
            int startX = SCMenuLayout.Q_SCREEN_X + (SCMenuLayout.Q_SCREEN_W - cols * cellW) / 2;
            int row0Y = SCMenuLayout.Q_SCREEN_Y + 24;
            int rowStep = 94;
            for (int i = 0; i < TANKS_CHEM_ADV.length; i++) {
                if (findSnapshotIndex(TANKS_CHEM_ADV[i].fluidId()) < 0) continue;
                int col = i % cols;
                int row = i / cols;
                int tx = startX + col * cellW + 1;
                int ty = row0Y + row * rowStep;
                int cx = tx + (tankW - 10) / 2;
                int cy = ty + tankH + 11;
                if (GuiBigSC.isOverClear(cx, cy, rx, ry)) {
                    if (clearArm.click(100 + i)) {
                        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                                FactoryMenu.BTN_CLEAR_FLUID, 100 + i);
                    }
                    return true;
                }
                if (hasShiftDown() && GuiBigSC.isOver(tx, ty, tankW, tankH + 10, rx, ry)) {
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            FactoryMenu.BTN_CLEAR_FLUID, 100 + i);
                    return true;
                }
            }
        }
        return false;
    }

    @Override protected boolean onScaledMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (menu.getPlantKind() == PlantKind.CHEMISTRY_ADV
                && menu.getActiveTab() == FactoryMenu.TAB_CHAIN
                && chemAdvLinesView.mouseScrolled(scrollY)) {
            return true;
        }
        if (menu.getActiveTab() == FactoryMenu.TAB_HATCHES && scrollY != 0) {
            int maxScroll = Math.max(0, menu.getHatchEntries().size() - 6);
            hatchScroll = Math.clamp(hatchScroll + (scrollY < 0 ? 1 : -1), 0, maxScroll);
            return true;
        }
        return super.onScaledMouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override protected void renderScaled(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderScaled(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (hoverLines != null && !hoverLines.isEmpty()) {
            g.renderComponentTooltip(font, hoverLines, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ Helpers

    private int getFluidAmount(net.minecraft.world.level.material.Fluid fluid) {
        for (SimpleFluidContent c : menu.getFluidSnapshot()) {
            if (!c.isEmpty() && c.getFluid() == fluid) return c.getAmount();
        }
        return 0;
    }

    private static String statusText(int code) {
        return switch (code) {
            case BlockEntityFactoryControllerSC.STATUS_UNFORMED -> "Не собран";
            case BlockEntityFactoryControllerSC.STATUS_OFF -> "Выключен";
            case BlockEntityFactoryControllerSC.STATUS_WORKING -> "Работает";
            case BlockEntityFactoryControllerSC.STATUS_IDLE -> "Ожидание сырья";
            case BlockEntityFactoryControllerSC.STATUS_NO_ENERGY -> "Нет энергии";
            case BlockEntityFactoryControllerSC.STATUS_OUT_FULL -> "Выход переполнен";
            case BlockEntityFactoryControllerSC.STATUS_NO_WATER -> "Нет воды";
            default -> "Ожидание";
        };
    }

    private static int statusColor(int code) {
        return switch (code) {
            case BlockEntityFactoryControllerSC.STATUS_WORKING -> SOFT_GREEN;
            case BlockEntityFactoryControllerSC.STATUS_UNFORMED,
                 BlockEntityFactoryControllerSC.STATUS_NO_ENERGY -> SOFT_RED;
            case BlockEntityFactoryControllerSC.STATUS_OUT_FULL,
                 BlockEntityFactoryControllerSC.STATUS_NO_WATER -> SOFT_AMBER;
            default -> TEXT_DIM;
        };
    }

    private void drawWrappedLine(GuiGraphics g, String text, int x, int y, int maxW, int color) {
        var lines = font.split(Component.literal(text), Math.max(24, maxW));
        for (int i = 0; i < Math.min(3, lines.size()); i++) {
            g.drawString(font, lines.get(i), x, y + i * 10, color, false);
        }
    }

    private static void drawCornerBrackets(GuiGraphics g, int x, int y, int w, int h, int len, int color) {
        g.fill(x, y, x + len, y + 1, color);
        g.fill(x, y, x + 1, y + len, color);
        g.fill(x + w - len, y, x + w, y + 1, color);
        g.fill(x + w - 1, y, x + w, y + len, color);
        g.fill(x, y + h - 1, x + len, y + h, color);
        g.fill(x, y + h - len, x + 1, y + h, color);
        g.fill(x + w - len, y + h - 1, x + w, y + h, color);
        g.fill(x + w - 1, y + h - len, x + w, y + h, color);
    }

    private static void drawDashedBox(GuiGraphics g, int x, int y, int w, int h, int color) {
        for (int i = 0; i < w; i += 6) {
            g.fill(x + i, y, Math.min(x + i + 3, x + w), y + 1, color);
            g.fill(x + i, y + h - 1, Math.min(x + i + 3, x + w), y + h, color);
        }
        for (int j = 0; j < h; j += 6) {
            g.fill(x, y + j, x + 1, Math.min(y + j + 3, y + h), color);
            g.fill(x + w - 1, y + j, x + w, Math.min(y + j + 3, y + h), color);
        }
    }

    private static String formatNum(long n) {
        String s = Long.toString(Math.max(0L, n));
        StringBuilder sb = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) sb.append(' ');
            sb.append(s.charAt(i));
        }
        return sb.toString();
    }

    private static String formatEu(long n) {
        if (n >= 1_000_000_000L) return String.format(Locale.ROOT, "%.2fG", n / 1e9);
        if (n >= 1_000_000L) return String.format(Locale.ROOT, "%.2fM", n / 1e6);
        if (n >= 10_000L) return String.format(Locale.ROOT, "%.1fk", n / 1e3);
        return formatNum(n);
    }
}
