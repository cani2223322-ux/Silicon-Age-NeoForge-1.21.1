package com.sc.client.gui;

import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.energy.CableType;
import com.sc.energy.Tier;
import com.sc.init.SCContent2;
import com.sc.init.SCContent3;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.ConduitMode;
import com.sc.logistics.PipeType;
import com.sc.menu.ConduitBundleMenu;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

public class ConduitBundleScreen extends AbstractContainerScreen<ConduitBundleMenu> {

    private static final ConduitKind[] KINDS = ConduitKind.values();
    private static final String[] SIDE_SHORT = {"Низ", "Врх", "С", "Ю", "З", "В"};
    private static final String[] SIDE_FULL = {"Низ", "Верх", "Север", "Юг", "Запад", "Восток"};

    private static final int HOLO_X = 7;
    private static final int HOLO_Y = 20;
    private static final int HOLO_W = 234;
    private static final int HOLO_H = 117;

    private static final int SIDE_X = 11;
    private static final int SIDE_Y = 23;
    private static final int SIDE_W = 18;
    private static final int SIDE_H = 12;
    private static final int SIDE_STEP = 19;

    private static final int TAB_X = 132;
    private static final int TAB_Y = 23;
    private static final int TAB_W = 34;
    private static final int TAB_H = 12;
    private static final int TAB_STEP = 35;

    private static final int TARGET_X = 11;
    private static final int TARGET_Y = 37;
    private static final int TARGET_W = 226;
    private static final int TARGET_H = 14;

    private static final int MODE_X = 11;
    private static final int MODE_Y = 53;
    private static final int MODE_W = 98;
    private static final int MODE_H = 13;

    private static final int RS_X = 113;
    private static final int RS_Y = 53;
    private static final int RS_W = 68;
    private static final int RS_H = 13;

    private static final int FLT_BTN_Y = 68;
    private static final int FLT_BTN_H = 12;
    private static final int BL_X = 11;
    private static final int BL_W = 84;
    private static final int NBT_X = 98;
    private static final int NBT_W = 48;
    private static final int CLR_X_TUBE = 149;
    private static final int CLR_X_PIPE = 98;
    private static final int CLR_W = 44;

    private static final int GRID_X = 12;
    private static final int GRID_Y = 83;
    private static final int GRID_STEP = 20;
    private static final int GRID_COLS = 8;
    private static final int GRID_ROWS = 2;

    private static final int CABLE_COLOR = 0xFFFFCF54;
    private static final int PIPE_COLOR = 0xFF50D7FF;
    private static final int TUBE_COLOR = 0xFF7BE69A;

    private static final int BTN_BG = 0xFF102630;
    private static final int BTN_HOVER = 0xFF1E495C;
    private static final int BTN_DISABLED = 0xFF0C171E;

    private static final int MODE_OFF = 0xFF657984;
    private static final int MODE_IN = 0xFF54C8FF;
    private static final int MODE_OUT = 0xFFFFAB54;
    private static final int MODE_BOTH = 0xFF73E6A1;

    private ConduitKind selectedKind = ConduitKind.CABLE;
    private boolean channelInitialized;

    public ConduitBundleScreen(ConduitBundleMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        imageWidth = SCMenuLayout.W;
        imageHeight = SCMenuLayout.H;
    }

    @Override
    protected void init() {
        super.init();
        pickBestChannel();
    }

    private void pickBestChannel() {
        Direction side = menu.getSelectedSide();
        ConduitKind firstPresent = null;
        for (ConduitKind k : new ConduitKind[]{ConduitKind.TUBE, ConduitKind.PIPE, ConduitKind.CABLE}) {
            if (!menu.hasChannel(k)) continue;
            if (firstPresent == null) firstPresent = k;
            if (menu.isSideConnected(k, side)) {
                selectedKind = k;
                channelInitialized = true;
                return;
            }
        }
        if (firstPresent != null) {
            selectedKind = firstPresent;
            channelInitialized = true;
        }
    }

    private void ensureValidChannel() {
        if (!channelInitialized || !menu.hasChannel(selectedKind)) {
            pickBestChannel();
        }
    }

    private Tier headerTier() {
        int ord = menu.getSyncedCableOrdinal();
        CableType[] vals = CableType.values();
        if (ord >= 0 && ord < vals.length) {
            return vals[ord].tier;
        }
        return Tier.LV;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        ensureValidChannel();
        int x = leftPos;
        int y = topPos;
        int mx = mouseX - x;
        int my = mouseY - y;

        GuiBigSC.window(g, x, y, false, 0);
        GuiBigSC.titleBar(g, font, x, y, Component.literal("Узел коммуникаций"), headerTier());

        GuiHoloSC.screen(g, x + HOLO_X, y + HOLO_Y, HOLO_W, HOLO_H);
        GuiHoloSC.glint(g, x + HOLO_X + 2, y + HOLO_Y + 2, HOLO_W - 4, HOLO_H - 4);

        Direction side = menu.getSelectedSide();
        boolean hasChannel = menu.hasChannel(selectedKind);

        drawSideButtons(g, x, y, mx, my, side);
        drawChannelTabs(g, x, y, mx, my);
        drawTargetBanner(g, x, y, side, hasChannel);
        drawModeAndRedstone(g, x, y, mx, my, side, hasChannel);

        if (selectedKind == ConduitKind.TUBE && menu.hasChannel(ConduitKind.TUBE)) {
            TextFitSC.drawCentered(g, font, "Уск.", x + ConduitBundleMenu.SPEED_SLOT_X - 14,
                    y + ConduitBundleMenu.SPEED_SLOT_Y + 4, 24, GuiHoloSC.LABEL);
            boolean hasSpeed = !menu.getSlot(side.get3DDataValue()).getItem().isEmpty();
            GuiHoloSC.slot(g, x + ConduitBundleMenu.SPEED_SLOT_X, y + ConduitBundleMenu.SPEED_SLOT_Y, hasSpeed);
        }

        if (!hasChannel) {
            TextFitSC.drawCentered(g, font, "В этом блоке нет выбранного канала",
                    x + HOLO_X + HOLO_W / 2, y + 84, HOLO_W - 20, GuiHoloSC.IDLE);
            return;
        }

        if (selectedKind == ConduitKind.CABLE) {
            drawCableCard(g, x, y, side);
        } else {
            drawBuiltInFilter(g, x, y, mx, my, side);
        }
    }

    private void drawSideButtons(GuiGraphics g, int x, int y, int mx, int my, Direction selected) {
        for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
            Direction dir = Direction.from3DDataValue(d);
            int bx = SIDE_X + d * SIDE_STEP;
            boolean active = dir == selected;
            boolean hovered = over(bx, SIDE_Y, SIDE_W, SIDE_H, mx, my);
            int bg = active ? 0xFF1A4B60 : (hovered ? BTN_HOVER : BTN_BG);
            g.fill(x + bx, y + SIDE_Y, x + bx + SIDE_W, y + SIDE_Y + SIDE_H, bg);
            int border = active ? 0xFF66E0FF : (hovered ? 0xFF9ACBD8 : 0xFF1F4658);
            g.renderOutline(x + bx, y + SIDE_Y, SIDE_W, SIDE_H, border);
            TextFitSC.drawCentered(g, font, SIDE_SHORT[d], x + bx + SIDE_W / 2, y + SIDE_Y + 2,
                    SIDE_W - 2, active ? 0xFFFFFFFF : GuiHoloSC.VALUE);
            boolean connected = menu.hasChannel(selectedKind) && menu.isSideConnected(selectedKind, dir);
            NeighborInfo nb = neighborInfo(dir);
            if (connected) {
                g.fill(x + bx + SIDE_W - 3, y + SIDE_Y + 1, x + bx + SIDE_W - 1, y + SIDE_Y + 3, 0xFF5AE66E);
            } else if (!nb.empty()) {
                g.fill(x + bx + SIDE_W - 3, y + SIDE_Y + 1, x + bx + SIDE_W - 1, y + SIDE_Y + 3, 0xFFFFB84D);
            }
        }
    }

    private record NeighborInfo(String name, ItemStack icon, boolean empty) {}

    private NeighborInfo neighborInfo(Direction dir) {
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return new NeighborInfo("Неизвестно", ItemStack.EMPTY, true);
        }
        BlockPos np = menu.getMenuBlockPos().relative(dir);
        BlockState state = level.getBlockState(np);
        if (state.isAir()) {
            return new NeighborInfo("Пусто", ItemStack.EMPTY, true);
        }
        if (level.getBlockEntity(np) instanceof BlockEntityConduitBundleSC nb) {
            List<String> parts = new ArrayList<>(3);
            ItemStack icon = ItemStack.EMPTY;
            if (nb.hasChannel(ConduitKind.CABLE) && nb.getCable() != null) {
                parts.add("Кабель");
                if (icon.isEmpty()) icon = new ItemStack(SCContent2.cable(nb.getCable()).asItem());
            }
            if (nb.hasChannel(ConduitKind.PIPE) && nb.getPipeType() != null) {
                parts.add("Труба");
                if (icon.isEmpty()) icon = new ItemStack(SCContent3.PIPES.get(nb.getPipeType()).asItem());
            }
            if (nb.hasChannel(ConduitKind.TUBE)) {
                parts.add("Пневмо");
                if (icon.isEmpty()) icon = new ItemStack(SCContent3.TUBE_ITEM_PNEUMATIC.asItem());
            }
            String label = parts.isEmpty() ? "Узел коммуникаций" : "Узел (" + String.join(", ", parts) + ")";
            return new NeighborInfo(label, icon, false);
        }
        String blockName = state.getBlock().getName().getString();
        var item = state.getBlock().asItem();
        ItemStack icon = item != Items.AIR ? new ItemStack(item) : ItemStack.EMPTY;
        return new NeighborInfo(blockName, icon, false);
    }

    private void drawTargetBanner(GuiGraphics g, int x, int y, Direction side, boolean hasChannel) {
        NeighborInfo nb = neighborInfo(side);
        boolean connected = hasChannel && menu.isSideConnected(selectedKind, side);
        int accent = connected ? 0xFF5AE66E : (nb.empty() ? 0xFF425A68 : 0xFFFFB84D);

        int bx = x + TARGET_X;
        int by = y + TARGET_Y;
        g.fill(bx, by, bx + TARGET_W, by + TARGET_H, 0xFF0A1C27);
        g.fill(bx, by, bx + 2, by + TARGET_H, accent);
        g.renderOutline(bx, by, TARGET_W, TARGET_H, connected ? 0xFF285F6E : 0xFF1A3A4A);

        int textX = bx + 6;
        if (!nb.icon().isEmpty()) {
            var pose = g.pose();
            pose.pushPose();
            pose.translate(bx + 5, by + 1, 0.0F);
            pose.scale(0.75F, 0.75F, 1.0F);
            g.renderItem(nb.icon(), 0, 0);
            pose.popPose();
            textX = bx + 20;
        }

        String status = connected ? "Подкл." : (nb.empty() ? "Нет блока" : "Откл.");
        int statusW = 46;
        String targetText = SIDE_FULL[side.get3DDataValue()] + " -> " + nb.name();
        TextFitSC.draw(g, font, targetText, textX, by + 3, TARGET_W - (textX - bx) - statusW - 4,
                nb.empty() ? GuiHoloSC.IDLE : (connected ? 0xFFE6FAFF : 0xFFFFE29A));
        TextFitSC.drawCentered(g, font, status, bx + TARGET_W - statusW / 2 - 2, by + 3, statusW, accent);
    }

    private void drawChannelTabs(GuiGraphics g, int x, int y, int mx, int my) {
        for (int i = 0; i < KINDS.length; i++) {
            ConduitKind kind = KINDS[i];
            int bx = TAB_X + i * TAB_STEP;
            boolean present = menu.hasChannel(kind);
            boolean active = present && kind == selectedKind;
            boolean hovered = present && over(bx, TAB_Y, TAB_W, TAB_H, mx, my);
            int accent = channelColor(kind);
            int bg = !present ? BTN_DISABLED : (active ? 0xFF193C4C : (hovered ? BTN_HOVER : BTN_BG));
            g.fill(x + bx, y + TAB_Y, x + bx + TAB_W, y + TAB_Y + TAB_H, bg);
            if (active) {
                g.fill(x + bx, y + TAB_Y + TAB_H - 2, x + bx + TAB_W, y + TAB_Y + TAB_H, accent);
            }
            g.renderOutline(x + bx, y + TAB_Y, TAB_W, TAB_H,
                    active ? accent : (hovered ? 0xFF8CCAE0 : 0xFF1B3A49));
            TextFitSC.drawCentered(g, font, channelShortName(kind), x + bx + TAB_W / 2, y + TAB_Y + 3,
                    TAB_W - 2, !present ? GuiHoloSC.IDLE : (active ? accent : GuiHoloSC.VALUE));
        }
    }

    private void drawModeAndRedstone(GuiGraphics g, int x, int y, int mx, int my, Direction side, boolean present) {
        ConduitMode mode = present ? menu.getSyncedMode(selectedKind, side) : ConduitMode.OFF;
        int rs = present ? menu.getSyncedRedstoneMode(selectedKind, side) : 0;

        boolean mHover = present && over(MODE_X, MODE_Y, MODE_W, MODE_H, mx, my);
        int mCol = present ? modeColor(selectedKind, mode) : MODE_OFF;
        g.fill(x + MODE_X, y + MODE_Y, x + MODE_X + MODE_W, y + MODE_Y + MODE_H,
                !present ? BTN_DISABLED : (mHover ? BTN_HOVER : BTN_BG));
        g.fill(x + MODE_X, y + MODE_Y + MODE_H - 2, x + MODE_X + MODE_W, y + MODE_Y + MODE_H, mCol);
        g.renderOutline(x + MODE_X, y + MODE_Y, MODE_W, MODE_H, mHover ? 0xFFFFFFFF : 0xFF234D60);
        TextFitSC.drawCentered(g, font, "Режим: " + modeLabelRu(selectedKind, mode),
                x + MODE_X + MODE_W / 2, y + MODE_Y + 3, MODE_W - 4,
                present ? 0xFFFFFFFF : GuiHoloSC.IDLE);

        boolean rHover = present && over(RS_X, RS_Y, RS_W, RS_H, mx, my);
        int rCol = rs == 1 ? 0xFFFF6666 : (rs == 2 ? 0xFFB888FF : 0xFF5AE66E);
        g.fill(x + RS_X, y + RS_Y, x + RS_X + RS_W, y + RS_Y + RS_H,
                !present ? BTN_DISABLED : (rHover ? BTN_HOVER : BTN_BG));
        g.fill(x + RS_X, y + RS_Y + RS_H - 2, x + RS_X + RS_W, y + RS_Y + RS_H,
                present ? rCol : MODE_OFF);
        g.renderOutline(x + RS_X, y + RS_Y, RS_W, RS_H, rHover ? 0xFFFFFFFF : 0xFF234D60);
        TextFitSC.drawCentered(g, font, "РС: " + redstoneShortRu(rs),
                x + RS_X + RS_W / 2, y + RS_Y + 3, RS_W - 4,
                present ? 0xFFFFFFFF : GuiHoloSC.IDLE);
    }

    private void drawCableCard(GuiGraphics g, int x, int y, Direction side) {
        int ord = menu.getSyncedCableOrdinal();
        CableType[] vals = CableType.values();
        CableType ct = (ord >= 0 && ord < vals.length) ? vals[ord] : CableType.COPPER_INSULATED;

        int cx = x + 11;
        int cy = y + 69;
        int cw = HOLO_W - 8;
        int ch = 64;
        g.fill(cx, cy, cx + cw, cy + ch, 0xFF081722);
        g.renderOutline(cx, cy, cw, ch, 0xFF1D4356);

        TextFitSC.draw(g, font, "Энергокабель: " + cableNameRu(ct) + " [" + ct.tier.name() + "]",
                cx + 6, cy + 5, cw - 12, CABLE_COLOR);
        TextFitSC.draw(g, font, "Напряжение: " + formatSpaces(ct.tier.getVoltage()) + " EU/t",
                cx + 6, cy + 17, cw - 12, 0xFF7BE8FF);
        TextFitSC.draw(g, font, "Макс. поток: " + formatSpaces(ct.maxThroughput())
                        + " EU/t (" + ct.maxAmps + "A)",
                cx + 6, cy + 29, cw - 12, GuiHoloSC.VALUE);
        TextFitSC.draw(g, font, "Потери: " + ct.lossPerBlock + " EU/блок | "
                        + (ct.insulated ? "Изолированный" : "Оголённый (бьёт током!)"),
                cx + 6, cy + 41, cw - 12, ct.insulated ? 0xFF8CFF9E : 0xFFFF8866);
        NeighborInfo nb = neighborInfo(side);
        TextFitSC.draw(g, font, SIDE_FULL[side.get3DDataValue()] + " -> " + nb.name() + " ("
                        + (menu.isSideConnected(ConduitKind.CABLE, side) ? "подключена" : "нет контакта") + ")",
                cx + 6, cy + 53, cw - 12, GuiHoloSC.LABEL);
    }

    private void drawBuiltInFilter(GuiGraphics g, int x, int y, int mx, int my, Direction side) {
        boolean isTube = selectedKind == ConduitKind.TUBE;
        boolean bl = menu.isBlacklist(selectedKind, side);

        // Whitelist / Blacklist button
        boolean blHover = over(BL_X, FLT_BTN_Y, BL_W, FLT_BTN_H, mx, my);
        int blAccent = bl ? 0xFFFF7A4A : 0xFF5AE66E;
        g.fill(x + BL_X, y + FLT_BTN_Y, x + BL_X + BL_W, y + FLT_BTN_Y + FLT_BTN_H,
                blHover ? BTN_HOVER : BTN_BG);
        g.fill(x + BL_X, y + FLT_BTN_Y + FLT_BTN_H - 2, x + BL_X + BL_W, y + FLT_BTN_Y + FLT_BTN_H, blAccent);
        g.renderOutline(x + BL_X, y + FLT_BTN_Y, BL_W, FLT_BTN_H, blHover ? 0xFFFFFFFF : 0xFF234D60);
        TextFitSC.drawCentered(g, font, bl ? "Чёрный список" : "Белый список",
                x + BL_X + BL_W / 2, y + FLT_BTN_Y + 3, BL_W - 4, blAccent);

        // NBT button (items only)
        if (isTube) {
            boolean nbt = menu.isTubeMatchNbt(side);
            boolean nbtHover = over(NBT_X, FLT_BTN_Y, NBT_W, FLT_BTN_H, mx, my);
            int nbtCol = nbt ? 0xFF66E0FF : GuiHoloSC.IDLE;
            g.fill(x + NBT_X, y + FLT_BTN_Y, x + NBT_X + NBT_W, y + FLT_BTN_Y + FLT_BTN_H,
                    nbtHover ? BTN_HOVER : BTN_BG);
            g.renderOutline(x + NBT_X, y + FLT_BTN_Y, NBT_W, FLT_BTN_H, nbtHover ? 0xFFFFFFFF : 0xFF234D60);
            TextFitSC.drawCentered(g, font, nbt ? "NBT: Вкл" : "NBT: Выкл",
                    x + NBT_X + NBT_W / 2, y + FLT_BTN_Y + 3, NBT_W - 4, nbtCol);
        }

        // Clear all button
        int clrX = isTube ? CLR_X_TUBE : CLR_X_PIPE;
        boolean clrHover = over(clrX, FLT_BTN_Y, CLR_W, FLT_BTN_H, mx, my);
        g.fill(x + clrX, y + FLT_BTN_Y, x + clrX + CLR_W, y + FLT_BTN_Y + FLT_BTN_H,
                clrHover ? 0xFF4A2024 : BTN_BG);
        g.renderOutline(x + clrX, y + FLT_BTN_Y, CLR_W, FLT_BTN_H, clrHover ? 0xFFFF7777 : 0xFF3E2D36);
        TextFitSC.drawCentered(g, font, "Очист.", x + clrX + CLR_W / 2, y + FLT_BTN_Y + 3,
                CLR_W - 4, 0xFFFFB0B0);

        // 8x2 = 16 ghost filter slots
        for (int slot = 0; slot < BlockEntityConduitBundleSC.MAX_FILTER_SLOTS; slot++) {
            int col = slot % GRID_COLS;
            int row = slot / GRID_COLS;
            int sx = GRID_X + col * GRID_STEP;
            int sy = GRID_Y + row * GRID_STEP;
            boolean hovered = over(sx - 1, sy - 1, 18, 18, mx, my);

            if (isTube) {
                ItemStack sample = menu.getTubeFilter(side, slot);
                GuiHoloSC.slot(g, x + sx, y + sy, !sample.isEmpty());
                if (!sample.isEmpty()) {
                    g.renderItem(sample, x + sx, y + sy);
                }
            } else {
                FluidStack sample = menu.getPipeFilter(side, slot);
                GuiHoloSC.slot(g, x + sx, y + sy, !sample.isEmpty());
                if (!sample.isEmpty()) {
                    drawFluidIcon(g, x + sx, y + sy, sample);
                }
            }

            if (hovered) {
                g.fill(x + sx, y + sy, x + sx + 16, y + sy + 16, 0x44FFFFFF);
            }
        }

        // Right-side filter summary counter
        int count = countFilledSlots(side, isTube);
        TextFitSC.draw(g, font, "Слотов: " + count + "/16", x + 174, y + 85, 62,
                count > 0 ? 0xFF7BE8FF : GuiHoloSC.IDLE);
        TextFitSC.draw(g, font, isTube ? "Предметы" : "Жидк./Газ", x + 174, y + 97, 62,
                GuiHoloSC.LABEL);
        TextFitSC.draw(g, font, count == 0 ? "Всё разреш." : (bl ? "Запрет" : "Только они"),
                x + 174, y + 109, 62, count == 0 ? GuiHoloSC.IDLE : blAccent);

        // Bottom hint line
        TextFitSC.draw(g, font,
                isTube ? "ЛКМ с предметом: задать | ПКМ: очистить слот"
                        : "ЛКМ с ведром/ячейкой: задать жидкость | ПКМ: очистить",
                x + 11, y + 125, HOLO_W - 12, GuiHoloSC.IDLE);
    }

    private void drawFluidIcon(GuiGraphics g, int x, int y, FluidStack fluid) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
        ResourceLocation still = ext.getStillTexture(fluid);
        if (still == null) {
            g.fill(x + 1, y + 1, x + 15, y + 15, 0xFF3DA6E0);
            return;
        }
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(still);
        int tint = ext.getTintColor(fluid);
        float r = ((tint >> 16) & 0xFF) / 255.0F;
        float gr = ((tint >> 8) & 0xFF) / 255.0F;
        float b = (tint & 0xFF) / 255.0F;
        g.setColor(r, gr, b, 1.0F);
        g.blit(x, y, 0, 16, 16, sprite);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private int countFilledSlots(Direction side, boolean isTube) {
        int n = 0;
        for (int i = 0; i < BlockEntityConduitBundleSC.MAX_FILTER_SLOTS; i++) {
            if (isTube ? !menu.getTubeFilter(side, i).isEmpty() : !menu.getPipeFilter(side, i).isEmpty()) {
                n++;
            }
        }
        return n;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, playerInventoryTitle, SCMenuLayout.INV_X, SCMenuLayout.INV_Y - 11,
                GuiHoloSC.LABEL, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        ensureValidChannel();

        int mx = mouseX - leftPos;
        int my = mouseY - topPos;
        Direction side = menu.getSelectedSide();

        // Side tooltips
        for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
            int bx = SIDE_X + d * SIDE_STEP;
            if (over(bx, SIDE_Y, SIDE_W, SIDE_H, mx, my)) {
                Direction dir = Direction.from3DDataValue(d);
                NeighborInfo nb = neighborInfo(dir);
                List<Component> tip = new ArrayList<>(4);
                tip.add(Component.literal("Сторона: " + SIDE_FULL[d]).withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal("Подключено к: " + nb.name())
                        .withStyle(nb.empty() ? ChatFormatting.GRAY : ChatFormatting.GOLD));
                if (menu.hasChannel(selectedKind)) {
                    tip.add(Component.literal("Режим: " + modeLabelRu(selectedKind, menu.getSyncedMode(selectedKind, dir)))
                            .withStyle(ChatFormatting.AQUA));
                    if (menu.isSideConnected(selectedKind, dir)) {
                        tip.add(Component.literal("Есть подключение").withStyle(ChatFormatting.GREEN));
                    }
                }
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
                return;
            }
        }

        // Channel tab tooltips
        for (int i = 0; i < KINDS.length; i++) {
            ConduitKind k = KINDS[i];
            int bx = TAB_X + i * TAB_STEP;
            if (over(bx, TAB_Y, TAB_W, TAB_H, mx, my)) {
                List<Component> tip = new ArrayList<>(2);
                tip.add(Component.literal(channelFullName(k)).withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal(menu.hasChannel(k) ? "Установлен в этом узле" : "Отсутствует в этом блоке")
                        .withStyle(menu.hasChannel(k) ? ChatFormatting.GREEN : ChatFormatting.GRAY));
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
                return;
            }
        }

        // Ghost filter slot tooltips
        if (menu.hasChannel(selectedKind) && selectedKind != ConduitKind.CABLE) {
            boolean isTube = selectedKind == ConduitKind.TUBE;
            for (int slot = 0; slot < BlockEntityConduitBundleSC.MAX_FILTER_SLOTS; slot++) {
                int sx = GRID_X + (slot % GRID_COLS) * GRID_STEP;
                int sy = GRID_Y + (slot / GRID_COLS) * GRID_STEP;
                if (over(sx - 1, sy - 1, 18, 18, mx, my)) {
                    List<Component> tip = new ArrayList<>(3);
                    if (isTube) {
                        ItemStack s = menu.getTubeFilter(side, slot);
                        if (s.isEmpty()) {
                            tip.add(Component.literal("Слот фильтра #" + (slot + 1) + " (пуст)")
                                    .withStyle(ChatFormatting.GRAY));
                        } else {
                            tip.add(s.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                        }
                        tip.add(Component.literal("ЛКМ с предметом: задать | ПКМ: очистить")
                                .withStyle(ChatFormatting.DARK_GRAY));
                    } else {
                        FluidStack f = menu.getPipeFilter(side, slot);
                        if (f.isEmpty()) {
                            tip.add(Component.literal("Фильтр жидкости #" + (slot + 1) + " (пуст)")
                                    .withStyle(ChatFormatting.GRAY));
                        } else {
                            tip.add(f.getHoverName().copy().withStyle(ChatFormatting.AQUA));
                        }
                        tip.add(Component.literal("ЛКМ с ведром или ячейкой: задать | ПКМ: очистить")
                                .withStyle(ChatFormatting.DARK_GRAY));
                    }
                    g.renderComponentTooltip(font, tip, mouseX, mouseY);
                    return;
                }
            }
        }

        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        ensureValidChannel();
        int mx = (int) Math.floor(mouseX - leftPos);
        int my = (int) Math.floor(mouseY - topPos);
        Direction side = menu.getSelectedSide();

        if (button == 0) {
            for (int d = 0; d < ConduitBundleMenu.SIDE_COUNT; d++) {
                int bx = SIDE_X + d * SIDE_STEP;
                if (over(bx, SIDE_Y, SIDE_W, SIDE_H, mx, my)) {
                    menu.selectSide(Direction.from3DDataValue(d));
                    return true;
                }
            }
            for (int i = 0; i < KINDS.length; i++) {
                ConduitKind k = KINDS[i];
                int bx = TAB_X + i * TAB_STEP;
                if (menu.hasChannel(k) && over(bx, TAB_Y, TAB_W, TAB_H, mx, my)) {
                    selectedKind = k;
                    return true;
                }
            }
            if (menu.hasChannel(selectedKind)) {
                if (over(MODE_X, MODE_Y, MODE_W, MODE_H, mx, my)) {
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            ConduitBundleMenu.BTN_MODE + ConduitBundleMenu.pairIndex(selectedKind, side), 0);
                    return true;
                }
                if (over(RS_X, RS_Y, RS_W, RS_H, mx, my)) {
                    SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(),
                            ConduitBundleMenu.BTN_REDSTONE + ConduitBundleMenu.pairIndex(selectedKind, side), 0);
                    return true;
                }
                if (selectedKind != ConduitKind.CABLE) {
                    boolean isTube = selectedKind == ConduitKind.TUBE;
                    if (over(BL_X, FLT_BTN_Y, BL_W, FLT_BTN_H, mx, my)) {
                        sendFilter(side, ConduitBundleMenu.FILTER_TOGGLE_BLACKLIST, 0, ItemStack.EMPTY);
                        return true;
                    }
                    if (isTube && over(NBT_X, FLT_BTN_Y, NBT_W, FLT_BTN_H, mx, my)) {
                        sendFilter(side, ConduitBundleMenu.FILTER_TOGGLE_NBT, 0, ItemStack.EMPTY);
                        return true;
                    }
                    int clrX = isTube ? CLR_X_TUBE : CLR_X_PIPE;
                    if (over(clrX, FLT_BTN_Y, CLR_W, FLT_BTN_H, mx, my)) {
                        sendFilter(side, ConduitBundleMenu.FILTER_CLEAR_ALL, 0, ItemStack.EMPTY);
                        return true;
                    }
                }
            }
        }

        // Click on any of the 16 built-in ghost filter slots (LMB set / RMB clear)
        if ((button == 0 || button == 1) && menu.hasChannel(selectedKind) && selectedKind != ConduitKind.CABLE) {
            for (int slot = 0; slot < BlockEntityConduitBundleSC.MAX_FILTER_SLOTS; slot++) {
                int sx = GRID_X + (slot % GRID_COLS) * GRID_STEP;
                int sy = GRID_Y + (slot / GRID_COLS) * GRID_STEP;
                if (over(sx - 1, sy - 1, 18, 18, mx, my)) {
                    ItemStack carried = menu.getCarried();
                    if (button == 1 || carried.isEmpty()) {
                        sendFilter(side, ConduitBundleMenu.FILTER_CLEAR_SLOT, slot, ItemStack.EMPTY);
                    } else {
                        sendFilter(side, ConduitBundleMenu.FILTER_SET, slot, carried.copyWithCount(1));
                    }
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void sendFilter(Direction side, int action, int slot, ItemStack sample) {
        SCNetwork.sendConduitFilterAction(
                menu.containerId,
                menu.getMenuBlockPos(),
                selectedKind.ordinal(),
                side.get3DDataValue(),
                action,
                slot,
                sample
        );
    }

    private static boolean over(int x, int y, int w, int h, int mx, int my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private static int channelColor(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> CABLE_COLOR;
            case PIPE -> PIPE_COLOR;
            case TUBE -> TUBE_COLOR;
        };
    }

    private static String channelShortName(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> "Кабель";
            case PIPE -> "Труба";
            case TUBE -> "Пневмо";
        };
    }

    private static String channelFullName(ConduitKind kind) {
        return switch (kind) {
            case CABLE -> "Энергокабель";
            case PIPE -> "Жидкостная / газовая труба";
            case TUBE -> "Пневматическая труба предметов";
        };
    }

    private static int modeColor(ConduitKind kind, ConduitMode mode) {
        return switch (mode) {
            case OFF -> MODE_OFF;
            case EXTRACT -> MODE_OUT;
            case INSERT -> MODE_IN;
            case BOTH -> MODE_BOTH;
            case NORMAL -> kind == ConduitKind.CABLE ? MODE_BOTH : MODE_IN;
        };
    }

    private static String modeLabelRu(ConduitKind kind, ConduitMode mode) {
        return switch (mode) {
            case OFF -> "Выкл";
            case EXTRACT -> "Извлечение";
            case INSERT -> "Ввод";
            case BOTH -> "Вход+Выход";
            case NORMAL -> kind == ConduitKind.CABLE ? "Вход+Выход" : "Ввод";
        };
    }

    private static String redstoneShortRu(int mode) {
        return switch (mode) {
            case 1 -> "Сигнал";
            case 2 -> "Без сигн.";
            default -> "Всегда";
        };
    }

    private static String cableNameRu(CableType type) {
        return switch (type) {
            case COPPER_BARE -> "Медный (голый)";
            case COPPER_INSULATED -> "Медный (изол.)";
            case SILVER -> "Серебряный";
            case TUNGSTEN -> "Вольфрамовый";
            case SUPERCONDUCTOR -> "Сверхпроводник";
            case NIOBIUM_TITANIUM -> "Ниобий-титановый";
            case QUANTUM -> "Квантовый";
            case EXO -> "Экзо-кабель";
            case SINGULAR -> "Сингулярный";
        };
    }

    private static String formatSpaces(long n) {
        String s = Long.toString(n);
        StringBuilder out = new StringBuilder(s.length() + 4);
        int len = s.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) out.append(' ');
            out.append(s.charAt(i));
        }
        return out.toString();
    }
}
