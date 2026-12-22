package com.sc.client.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sc.SiliconAgeMod;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeCoreSC;
import com.sc.bridge.BridgeItemsAndMenuSC;
import com.sc.bridge.BridgeItemsAndMenuSC.BridgeControllerMenu;
import com.sc.client.render.FactoryHighlightRendererSC;
import com.sc.menu.SCMenuLayout;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.lwjgl.glfw.GLFW;

/**
 * Exact 1.7.10-scale 420x300 Bridge Controller console (GuiBridgeControllerSC canon):
 * - Same 3-column layout, colors, buttons, keyboard X / Y (auto) / Z fields, bookmarks, cost table,
 *   capacitors, 6 gas tanks with 2-click drain, stability, journal and access panel as 1.7.10.
 * - Left schematic frame (8, 30, 92x92) uses the new 2.5D emerald Stargate portal visualiser
 *   (bridge_ring_on / bridge_ring_off) with live emerald pulse and click-to-highlight in world.
 * Pure GuiGraphics, batched g.drawManaged(), auto-scales smoothly on small viewports, 100% Russian.
 */
public final class BridgeControllerScreen extends AbstractContainerScreen<BridgeControllerMenu> {

    public static final int W = 420;
    public static final int H = 300;

    private static final ResourceLocation TEX_RING_ON =
            SiliconAgeMod.id("textures/gui/scenes/bridge_ring_on.png");
    private static final ResourceLocation TEX_RING_OFF =
            SiliconAgeMod.id("textures/gui/scenes/bridge_ring_off.png");

    // Exact 1.7.10 GuiBridgeControllerSC palette
    private static final int BG = 0xFF161C1A;
    private static final int PANEL = 0xFF101513;
    private static final int EDGE = 0xFF3C5A48;
    private static final int EDGE_HI = 0xFF5A8A6A;
    private static final int TEXT = 0xFFE6EEE8;
    private static final int LABEL = 0xFFA8B4AC;
    private static final int DIM = 0xFF6E7A72;
    private static final int OK = 0xFF5AE66E;
    private static final int BAD = 0xFFFF6A5A;
    private static final int WARN = 0xFFFFE14D;
    private static final int BLUE = 0xFF8CB4FF;

    private static final int BM_ROWS = 4;
    private static final int BM_Y = 131;
    private static final int BM_ROW_H = 9;

    private static final String[] MODE_LABELS = {
            "С базы", "Удалённо", "Домой", "К другу", "Забрать", "Обмен"
    };
    private static final String[] DIM_NAMES = {
            "Верхний мир", "Незер", "Край", "Подложка"
    };
    private static final String[] GAS_SHORT = {"He", "Ar", "Kr", "D", "D2O", "SM"};
    private static final String[] GAS_RU = {
            "Жидкий гелий", "Аргон", "Криптон",
            "Дейтерий", "Тяжёлая вода", "Сингулярная материя"
    };
    private static final int[] GAS_COLORS = {
            0xFF56D8F0, 0xFF9C7CF0, 0xFF5AE66E,
            0xFFE8A642, 0xFF6AA8FF, 0xFFE068F0
    };

    private float scaleK = 1.0F;
    private int winLeft, winTop;
    private int vmx, vmy;

    private final FieldBox fx = new FieldBox(118, 59, 48, 12, 9, true);
    private final FieldBox fy = new FieldBox(178, 59, 36, 12, 6, true);
    private final FieldBox fz = new FieldBox(226, 59, 48, 12, 9, true);
    private final FieldBox fname = new FieldBox(110, BM_Y, 190, 12, 28, false);
    private final FieldBox fbridge = new FieldBox(8, 4, 150, 11, 28, false);

    private boolean initializedCoords;
    private int localDim = 0;
    private String lastSentTarget = "";
    private int sendCooldown = 0;
    private int selBm = -1;
    private int bmScroll = 0;
    private int renamingBm = -1;
    private boolean renamingBridge = false;
    private final GuiBigSC.ClearArmState clearArm = new GuiBigSC.ClearArmState();

    public BridgeControllerScreen(BridgeControllerMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = W;
        imageHeight = H;
    }

    @Override
    protected void init() {
        super.init();
        scaleK = Math.min(1.0F, Math.min((width - 8) / (float) W, (height - 8) / (float) H));
        winLeft = Math.round((width - W * scaleK) / 2.0F);
        winTop = Math.round((height - H * scaleK) / 2.0F);
        leftPos = winLeft;
        topPos = winTop;
    }

    // ------------------------------------------------------------------ Synced Accessors

    private long energy() { return menu.value(0); }
    private long maxEnergy() { return Math.max(1L, menu.value(1)); }
    private boolean isPowerOn() { return menu.value(2) != 0; }
    private boolean isCalibrated() { return menu.value(4) != 0; }
    private boolean isOpen() { return menu.value(5) != 0; }
    private int lifeTicks() { return (int) menu.value(6); }
    private int coolTicks() { return (int) menu.value(7); }
    private boolean isValid() { return menu.value(8) != 0; }
    private boolean isSpace() { return menu.value(9) == BridgeCoreSC.SPACE; }
    private int ringSize() { return menu.value(10) == BridgeCoreSC.SPACE_RING ? 7 : 5; }
    private Direction.Axis ringAxis() { return menu.value(11) == 1 ? Direction.Axis.Z : Direction.Axis.X; }
    private int capsCount() { return (int) menu.value(12); }
    private int gasPorts() { return Math.max(1, (int) menu.value(13)); }
    private int stabilisers() { return (int) menu.value(14); }
    private int flags() { return (int) menu.value(15); }
    private boolean hasNav() { return (flags() & 1) != 0; }
    private boolean hasMass() { return (flags() & 2) != 0; }
    private boolean hasCooler() { return (flags() & 4) != 0; }
    private boolean hasShield() { return (flags() & 8) != 0; }
    private boolean hasTarget() { return (flags() & 16) != 0; }
    private int syncedDimIdx() { return Math.clamp((flags() >> 5) & 7, 0, DIM_NAMES.length - 1); }
    private int probIdx() { return (flags() >> 8) & 15; }
    private boolean syncedAutoY() { return (flags() & (1 << 12)) != 0; }
    private boolean accessPublic() { return (flags() & (1 << 13)) != 0; }
    private boolean hasProbeNear() { return (flags() & (1 << 14)) != 0; }
    private int syncedX() { return (int) menu.value(16); }
    private int syncedY() { return (int) menu.value(17); }
    private int syncedZ() { return (int) menu.value(18); }
    private long estEuCost() { return menu.value(19); }
    private int energyPorts() { return (int) menu.value(20); }
    private int heatPct() { return (int) menu.value(21); }
    private int wearPct() { return (int) menu.value(22); }
    private int stabPct() { return menu.value(23) > 0 ? (int) menu.value(23) : 100; }
    private int playerCoords() { return (int) menu.value(24); }
    private int maxBookmarks() { return menu.value(25) > 0 ? (int) menu.value(25) : 8; }
    private int endBX() { return (int) menu.value(26); }
    private int endBY() { return (int) menu.value(27); }
    private int endBZ() { return (int) menu.value(28); }

    private int tankCap(int i) {
        return BridgeCoreSC.tankCapacity(i, gasPorts());
    }

    private String extraAt(int idx) {
        List<String> list = menu.syncedExtraStrings();
        return idx >= 0 && idx < list.size() ? list.get(idx) : "";
    }

    private int bmCount() {
        try {
            return Math.max(0, Integer.parseInt(extraAt(3)));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private record BmRow(String name, int x, int y, int z, int dimIdx) {}

    private List<BmRow> parseBookmarks() {
        int n = bmCount();
        List<BmRow> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String raw = extraAt(4 + i);
            String[] p = raw.split("\t");
            if (p.length >= 5) {
                try {
                    out.add(new BmRow(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]),
                            Integer.parseInt(p[3]), Integer.parseInt(p[4])));
                } catch (NumberFormatException ignored) {}
            }
        }
        return out;
    }

    private List<String> parseJournal() {
        List<String> list = menu.syncedExtraStrings();
        int start = 4 + bmCount();
        if (start >= list.size()) return List.of();
        return list.subList(start, list.size());
    }

    private void syncFieldsFromServer(boolean force) {
        if (!force && (fx.focused || fy.focused || fz.focused)) return;
        if (hasTarget()) {
            fx.text = Integer.toString(syncedX());
            fy.text = (syncedAutoY() || syncedY() == BridgeControllerBlockEntity.AUTO_Y)
                    ? "" : Integer.toString(syncedY());
            fz.text = Integer.toString(syncedZ());
            localDim = syncedDimIdx();
            lastSentTarget = currentTargetKey();
        } else if (!initializedCoords) {
            BlockPos bp = menu.getMenuBlockPos();
            fx.text = Integer.toString(bp.getX());
            fy.text = "";
            fz.text = Integer.toString(bp.getZ() + 32);
            localDim = 0;
        }
        initializedCoords = true;
    }

    private String currentTargetKey() {
        try {
            int x = Integer.parseInt(fx.text.trim());
            int z = Integer.parseInt(fz.text.trim());
            String ys = fy.text.trim();
            String yPart = ys.isEmpty() || ys.equalsIgnoreCase("auto") || ys.equalsIgnoreCase("авто")
                    ? "auto" : Integer.toString(Integer.parseInt(ys));
            return x + "," + yPart + "," + z + "," + localDim;
        } catch (NumberFormatException e) {
            return "";
        }
    }

    private boolean pushTargetNow() {
        String key = currentTargetKey();
        if (key.isEmpty()) return false;
        lastSentTarget = key;
        SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                BridgeItemsAndMenuSC.ACT_SET_TARGET, 0, key, ItemStack.EMPTY);
        return true;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (!initializedCoords && menu.value(1) > 0) {
            syncFieldsFromServer(true);
        }
        if (++sendCooldown >= 6) {
            sendCooldown = 0;
            String key = currentTargetKey();
            if (!key.isEmpty() && !key.equals(lastSentTarget)) {
                pushTargetNow();
            }
        }
    }

    // ------------------------------------------------------------------ Coordinate Transform

    private int vx(double mouseX) { return (int) Math.floor((mouseX - winLeft) / scaleK); }
    private int vy(double mouseY) { return (int) Math.floor((mouseY - winTop) / scaleK); }

    // ------------------------------------------------------------------ Rendering

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        vmx = vx(mouseX);
        vmy = vy(mouseY);
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        g.pose().pushPose();
        g.pose().translate(winLeft, winTop, 0.0F);
        g.pose().scale(scaleK, scaleK, 1.0F);

        drawBackdropAndChrome(g);
        drawLeftColumn(g, anim);
        drawCentreColumn(g);
        drawRightColumn(g);
        drawBottomBar(g);

        g.pose().popPose();
    }

    private void drawBackdropAndChrome(GuiGraphics g) {
        boolean sp = isSpace();
        g.drawManaged(() -> {
            g.fill(0, 0, W, H, 0xFF060807);
            g.fill(1, 1, W - 1, H - 1, EDGE);
            g.fill(2, 2, W - 2, H - 2, BG);
            g.fill(4, 16, W - 4, 17, EDGE);
            frame(g, 106, 19, 200, 222, PANEL, EDGE_HI);
            g.fill(4, 243, W - 4, 244, EDGE);
            g.fill(203, 245, 204, 298, EDGE);
        });

        String baseTitle = !isValid()
                ? "Контроллер моста"
                : sp ? "Космический мост (7x7)" : "Наземный мост (5x5)";
        String custom = extraAt(0);
        String fullTitle = custom.isEmpty() ? baseTitle : (baseTitle + " - " + custom);
        if (renamingBridge) {
            g.fill(6, 3, 260, 15, BG);
            fbridge.draw(g, font, "");
        } else {
            TextFitSC.draw(g, font, fullTitle, 8, 5, 258, sp ? BLUE : OK);
        }
        drawBtn(g, 270, 4, 12, 10, "И", true, false, TEXT);

        String owner = extraAt(1);
        if (!owner.isEmpty()) {
            drawSmallRight(g, "Владелец: " + owner, W - 8, 6, LABEL);
        }
    }

    private void drawLeftColumn(GuiGraphics g, float anim) {
        boolean valid = isValid();
        boolean open = isOpen();
        boolean cal = isCalibrated();
        boolean sp = isSpace();
        int n = ringSize();
        int cool = coolTicks();

        TextFitSC.draw(g, font, "Конструкция", 8, 21, 92, LABEL);

        // 1.7.10 left frame (8, 30, 92x92) with our NEW 2.5D emerald portal display!
        frame(g, 8, 30, 92, 92, 0xFF0A0D0C, open ? OK : EDGE);
        RenderSystem.enableBlend();
        g.blit(open ? TEX_RING_ON : TEX_RING_OFF, 11, 33, 86, 86, 0, 0, 96, 96, 96, 96);
        if (open) {
            int pulseAlpha = 45 + (int) (45 * (0.5F + 0.5F * Math.sin(anim * 0.25F)));
            int glow = (pulseAlpha << 24) | 0x002EE87A;
            g.fill(9, 31, 99, 33, glow);
            g.fill(9, 119, 99, 121, glow);
        }
        RenderSystem.disableBlend();
        String ringTag = valid ? (n + "x" + n + (open ? " ВИХРЬ" : " ГОТОВ")) : "НЕТ КОЛЬЦА";
        drawSmall(g, ringTag, 11, 113, 86, open ? OK : valid ? LABEL : BAD);

        int reqCoils = 4 * (n - 1);
        String countLine = "Катушки: " + (valid ? reqCoils : 0) + "/" + reqCoils
                + (sp ? "  Фок: " + (valid ? 4 : 0) + "/4" : "");
        drawSmall(g, countLine, 8, 126, 92, valid ? OK : LABEL);

        if (valid) {
            drawSmall(g, "Схема собрана (A <-> B)", 8, 135, 92, OK);
        } else {
            drawSmall(g, problemText(probIdx()), 8, 135, 92, BAD);
        }
        drawSmall(g, cal ? "Калиброван" : "Нужна калибровка", 8, 152, 92, cal ? OK : WARN);

        drawBtn(g, 8, 162, 44, 12, "Проверить", true, false, TEXT);
        drawBtn(g, 56, 162, 44, 12, "Калибр.", valid && !cal, false, cal ? TEXT : WARN);

        TextFitSC.draw(g, font, "Кольцо", 8, 179, 92, LABEL);
        int heat = heatPct();
        drawSmall(g, "Нагрев", 8, 190, 28, LABEL);
        bar(g, 36, 189, 44, 6, heat / 100.0F, heat >= 75 ? 0xFFE04830 : heat >= 40 ? 0xFFF0A040 : 0xFF6AA8FF);
        drawSmallRight(g, heat + "%", 100, 189, heat >= 75 ? BAD : TEXT);

        int wear = wearPct();
        drawSmall(g, "Износ", 8, 199, 28, LABEL);
        bar(g, 36, 198, 44, 6, 1.0F - wear / 100.0F, wear > 30 ? 0xFFF0A040 : OK);
        drawSmallRight(g, wear + "%", 100, 198, wear > 30 ? WARN : TEXT);

        String coolStr = open ? ("Вихрь: " + ((lifeTicks() + 19) / 20) + " с")
                : cool > 0 ? ("Охлажд.: " + ((cool + 19) / 20) + " с")
                : "Охлаждение: готов";
        drawSmall(g, coolStr, 8, 207, 92, open ? BLUE : cool > 0 ? WARN : OK);

        drawBtn(g, 8, 216, 92, 12, isPowerOn() ? "Питание: ВКЛ" : "Питание: ВЫКЛ", true, false,
                isPowerOn() ? OK : BAD);
        drawBtn(g, 8, 230, 92, 11, "Подсветить в мире", true, false, TEXT);
    }

    private void drawCentreColumn(GuiGraphics g) {
        boolean sp = isSpace();
        boolean open = isOpen();
        boolean valid = isValid();
        boolean cal = isCalibrated();

        TextFitSC.drawCentered(g, font, "Цель телепортации", 206, 22, 196, TEXT);

        // 6 mode buttons (3x2 grid at y=33, 46 — exact 1.7.10 coordinates!)
        for (int i = 0; i < 6; i++) {
            int bx = 110 + (i % 3) * 64;
            int by = 33 + (i / 3) * 13;
            boolean sel = (i == 0);
            drawBtn(g, bx, by, 62, 11, MODE_LABELS[i], false, sel, sel ? OK : TEXT);
        }

        // X / Y / Z text input fields
        g.drawString(font, "X", 110, 61, LABEL, false);
        g.drawString(font, "Y", 170, 61, LABEL, false);
        g.drawString(font, "Z", 218, 61, LABEL, false);
        fx.draw(g, font, "");
        fy.draw(g, font, "авто");
        fz.draw(g, font, "");

        // Dimension selector (Space 7x7) or auto-Y hint + coordinator buttons
        if (sp) {
            drawSmall(g, "Мир:", 110, 75, 38, LABEL);
            int di = Math.clamp(localDim, 0, DIM_NAMES.length - 1);
            drawBtn(g, 150, 73, 80, 11, DIM_NAMES[di] + " v", true, false, TEXT);
        } else {
            drawSmall(g, "Y пусто = поверхность", 110, 75, 118, DIM);
        }
        drawBtn(g, 232, 73, 34, 11, "С коор.", playerCoords() > 0, false, TEXT);
        drawBtn(g, 268, 73, 34, 11, "В коор.", playerCoords() > 0 && !currentTargetKey().isEmpty(), false, TEXT);

        // Probe & Take buttons
        drawBtn(g, 110, 86, 124, 12, "Проверить место", !currentTargetKey().isEmpty(), false, WARN);
        drawBtn(g, 238, 86, 64, 12, hasProbeNear() ? "Взять его" : "Сюда", true, false, TEXT);

        // Probe result area (y = 101..118)
        drawProbeStatus(g);

        // Bookmarks header + buttons (+, И, X)
        List<BmRow> bms = parseBookmarks();
        int total = bms.size();
        bmScroll = Math.clamp(bmScroll, 0, Math.max(0, total - BM_ROWS));
        TextFitSC.draw(g, font, "Закладки (" + total + "/" + maxBookmarks() + ")", 110, 121, 138, LABEL);
        drawBtn(g, 254, 120, 14, 10, "+", total < maxBookmarks() && !currentTargetKey().isEmpty(), false, OK);
        drawBtn(g, 270, 120, 14, 10, "И", selBm >= 0 && selBm < total, false, TEXT);
        drawBtn(g, 286, 120, 14, 10, "X", selBm >= 0 && selBm < total, false, BAD);

        for (int r = 0; r < BM_ROWS; r++) {
            int i = bmScroll + r;
            int ry = BM_Y + r * BM_ROW_H;
            int rowBg = (i == selBm) ? 0xFF22402C : (r % 2 == 0 ? 0xFF141A17 : 0xFF111613);
            g.fill(110, ry, 302, ry + BM_ROW_H - 1, rowBg);
            if (i >= total) {
                if (total == 0 && r == 0) {
                    drawSmall(g, "Закладок пока нет - нажмите '+'", 113, ry + 1, 186, DIM);
                }
                continue;
            }
            if (i == renamingBm) {
                fname.y = ry - 2;
                fname.draw(g, font, "");
                continue;
            }
            BmRow bm = bms.get(i);
            drawSmall(g, bm.name(), 113, ry + 1, 90, TEXT);
            String yStr = bm.y() == BridgeControllerBlockEntity.AUTO_Y ? "авто" : Integer.toString(bm.y());
            String pos = bm.x() + " " + yStr + " " + bm.z();
            if (sp && bm.dimIdx() > 0 && bm.dimIdx() < DIM_NAMES.length) {
                pos += " - " + DIM_NAMES[bm.dimIdx()];
            }
            drawSmallRight(g, pos, 299, ry + 1, LABEL);
        }

        // Target summary & Cost table (y = 170..226)
        String sumLine = sp
                ? ("Косм. канал: " + DIM_NAMES[Math.clamp(localDim, 0, DIM_NAMES.length - 1)] + " (двусторонний)")
                : "Наземный канал: этот мир (двусторонний A <-> B)";
        drawSmall(g, sumLine, 110, 170, 192, OK);
        TextFitSC.draw(g, font, "Стоимость открытия", 110, 178, 192, LABEL);

        long needEu = estEuCost();
        int needSm = sp ? 100 : 0;
        int needD = sp ? 250 : 0;
        int needKr = sp ? 100 : 50;
        int needAr = sp ? 400 : 200;

        costRow(g, 0, "Энергия", formatEu(needEu) + " / " + formatEu(energy()) + " EU", energy() >= needEu);
        costRow(g, 1, "Синг. материя", needSm + " / " + gasAmt(5) + " мБ", gasAmt(5) >= needSm);
        costRow(g, 2, "Дейтерий", needD + " / " + gasAmt(3) + " мБ", gasAmt(3) >= needD);
        costRow(g, 3, "Криптон", needKr + " / " + gasAmt(2) + " мБ", gasAmt(2) >= needKr);
        costRow(g, 4, "Аргон", needAr + " / " + gasAmt(1) + " мБ", gasAmt(1) >= needAr);

        int lifeSec = (sp ? 20 : 30) * (100 + 25 * stabilisers()) / 100;
        String holdStr = "Удержание: " + (sp ? "20 000" : "5 000") + " EU/t  |  Время: " + lifeSec + " с";
        drawSmall(g, holdStr, 110, 221, 192, DIM);

        boolean canOpen = valid && cal && !open && coolTicks() == 0 && !currentTargetKey().isEmpty();
        drawBtn(g, 110, 228, 94, 10, "Открыть", canOpen, false, OK);
        drawBtn(g, 208, 228, 94, 10, "Закрыть", open, false, open ? BAD : TEXT);
    }

    private void drawProbeStatus(GuiGraphics g) {
        String p = extraAt(2);
        if (p.isEmpty()) {
            drawSmall(g, "Нажмите 'Проверить место' перед открытием", 110, 104, 192, DIM);
            return;
        }
        String[] parts = p.split("\\|");
        if (parts[0].equals("OK") && parts.length >= 6) {
            String beacon = parts[5].equals("1") ? "  Маяк -40%" : "";
            drawSmall(g, "Свободно: " + parts[1] + " " + parts[2] + " " + parts[3], 110, 101, 192, OK);
            drawSmall(g, "Дистанция: " + parts[4] + " бл." + beacon, 110, 110, 192, LABEL);
        } else if (parts[0].equals("NEAR") && parts.length >= 5) {
            drawSmall(g, "Точка занята! Рядом свободно:", 110, 101, 192, BAD);
            drawSmall(g, parts[1] + " " + parts[2] + " " + parts[3] + " ('Взять его')", 110, 110, 192, WARN);
        } else {
            drawSmall(g, parts.length > 1 ? parts[1] : "Место недоступно", 110, 104, 192, BAD);
        }
    }

    private void costRow(GuiGraphics g, int row, String label, String value, boolean ok) {
        int y = 187 + row * 7;
        g.fill(111, y + 1, 115, y + 5, ok ? OK : 0xFFE05040);
        drawSmall(g, label, 118, y, 80, TEXT);
        drawSmallRight(g, value, 301, y, ok ? TEXT : BAD);
    }

    private int gasAmt(int idx) {
        return menu.fluidAt(idx).copy().getAmount();
    }

    private void drawRightColumn(GuiGraphics g) {
        // Capacitors & Energy Gauge (exact 1.7.10 layout!)
        TextFitSC.draw(g, font, "Конденсаторы (" + capsCount() + ")", 312, 21, 100, LABEL);
        float eFrac = (float) Math.clamp((double) energy() / maxEnergy(), 0.0D, 1.0D);
        GuiEnergyGaugeSC.draw(g, 312, 30, 22, 60, eFrac);

        TextFitSC.draw(g, font, formatEu(energy()), 338, 33, 74, TEXT);
        drawSmall(g, "/ " + formatEu(maxEnergy()) + " EU", 338, 44, 74, LABEL);
        drawSmall(g, "Энергопорты: " + energyPorts(), 338, 56, 74, LABEL);
        drawSmall(g, "Газопорты: " + gasPorts(), 338, 66, 74, LABEL);
        drawSmall(g, "+500M EU / конд.", 338, 76, 74, DIM);

        // 6 Gas tanks + 7x7 drain buttons above each tank
        TextFitSC.draw(g, font, "Газовые баки", 312, 94, 100, LABEL);
        for (int i = 0; i < 6; i++) {
            int tx = 312 + i * 17;
            FluidStack fs = menu.fluidAt(i).copy();
            int cap = Math.max(tankCap(i), fs.getAmount());
            boolean hasGas = !fs.isEmpty();
            boolean armed = clearArm.isArmed(i);
            boolean overX = vmx >= tx + 2 && vmx < tx + 9 && vmy >= 104 && vmy < 111;

            g.fill(tx + 2, 104, tx + 9, 111, 0xFF1E0A0A);
            g.fill(tx + 3, 105, tx + 8, 110, !hasGas ? 0xFF2A2E36 : armed ? 0xFFE04040 : overX ? 0xFF9A2E2E : 0xFF5A1E1E);
            int xc = hasGas ? 0xFFFF9A9A : 0xFF5A606A;
            for (int k = 0; k < 3; k++) {
                g.fill(tx + 4 + k, 106 + k, tx + 5 + k, 107 + k, xc);
                g.fill(tx + 6 - k, 106 + k, tx + 7 - k, 107 + k, xc);
            }

            GuiTankGaugeSC.drawCompact(g, tx, 112, 12, 50, fs, cap, false);
            drawSmallCentered(g, GAS_SHORT[i], tx + 6, 165, 18, GAS_COLORS[i]);
        }

        // Stability & Modules & Live End B coordinates
        TextFitSC.draw(g, font, "Стабильность", 312, 175, 100, LABEL);
        int stab = stabPct();
        bar(g, 312, 185, 78, 6, stab / 100.0F, stab >= 70 ? OK : stab >= 30 ? 0xFFF0A040 : 0xFFE04830);
        drawSmallRight(g, stab + "%", 412, 185, stab < 30 ? BAD : TEXT);

        drawSmall(g, "Стабилизаторы: " + stabilisers() + "/4", 312, 195, 100, LABEL);
        StringBuilder mods = new StringBuilder();
        if (hasNav()) mods.append("Нав");
        if (hasMass()) mods.append(mods.length() > 0 ? ", " : "").append("Масса");
        if (hasCooler()) mods.append(mods.length() > 0 ? ", " : "").append("Охл");
        if (hasShield()) mods.append(mods.length() > 0 ? ", " : "").append("Щит");
        drawSmall(g, "Модули: " + (mods.isEmpty() ? "нет" : mods), 312, 203, 100, LABEL);

        if (isOpen()) {
            drawSmall(g, "Осталось: " + ((lifeTicks() + 19) / 20) + " с", 312, 215, 100, BLUE);
            drawSmall(g, "Выход B: " + endBX() + " " + endBY() + " " + endBZ(), 312, 224, 100, OK);
            drawSmall(g, "Возврат через B активен", 312, 232, 100, LABEL);
        } else {
            drawSmall(g, "Калибр.: 50M EU + 500 Kr", 312, 218, 100, DIM);
            drawSmall(g, "Канал: двусторонний", 312, 227, 100, DIM);
        }
    }

    private void drawBottomBar(GuiGraphics g) {
        TextFitSC.draw(g, font, "Журнал событий", 8, 247, 192, LABEL);
        List<String> journal = parseJournal();
        if (journal.isEmpty()) {
            drawSmall(g, "Событий пока нет", 8, 258, 192, DIM);
        } else {
            int maxShow = Math.min(6, journal.size());
            for (int i = 0; i < maxShow; i++) {
                String line = journal.get(journal.size() - 1 - i);
                drawSmall(g, line, 8, 257 + i * 7, 192, TEXT);
            }
        }

        TextFitSC.draw(g, font, "Доступ и управление", 206, 247, 110, LABEL);
        drawSmallRight(g, "Коорд. в инв.: " + playerCoords(), 412, 248, playerCoords() > 0 ? OK : DIM);

        boolean pub = accessPublic();
        drawBtn(g, 206, 258, 102, 11, pub ? "Доступ: Все игроки" : "Доступ: Владелец", true, false, pub ? WARN : OK);
        drawBtn(g, 312, 258, 100, 11, "Калибровка", isValid() && !isCalibrated(), false,
                isCalibrated() ? TEXT : WARN);

        drawSmall(g, "Двусторонний портал: на точке B открывается обратный вихрь.", 206, 274, 206, LABEL);
        drawSmall(g, "Tab - переход X/Y/Z | Enter - применить | Колесо - закладки", 206, 284, 206, DIM);
    }

    // ------------------------------------------------------------------ Drawing Primitives

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int fill, int edge) {
        g.fill(x, y, x + w, y + h, edge);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private static void bar(GuiGraphics g, int x, int y, int w, int h, float frac, int col) {
        g.fill(x, y, x + w, y + h, 0xFF4A504C);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A0C0B);
        int fw = Math.round((w - 2) * Math.clamp(frac, 0.0F, 1.0F));
        if (fw > 0) g.fill(x + 1, y + 1, x + 1 + fw, y + h - 1, col);
    }

    private void drawBtn(GuiGraphics g, int x, int y, int w, int h, String label,
                         boolean enabled, boolean selected, int textColor) {
        boolean hover = enabled && over(x, y, w, h);
        g.fill(x, y, x + w, y + h, selected ? EDGE_HI : hover ? 0xFFB8C4BC : 0xFF0A0C0B);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1,
                selected ? 0xFF2E3A33 : !enabled ? 0xFF2E3230 : hover ? 0xFF7E8682 : 0xFF5E6462);
        if (enabled && !selected) {
            g.fill(x + 1, y + 1, x + w - 1, y + 2, 0xFF8A928E);
        }
        int col = (!enabled && !selected) ? 0xFF7A807C : textColor;
        int sw = font.width(label);
        if (h < 11 || sw > w - 4) {
            float sc = Math.clamp(Math.min(0.75F, (w - 4) / (float) Math.max(1, sw)), 0.55F, 0.75F);
            g.pose().pushPose();
            g.pose().translate(x + (w - sw * sc) / 2.0F, y + (h - 8 * sc) / 2.0F + 0.5F, 0.0F);
            g.pose().scale(sc, sc, 1.0F);
            g.drawString(font, label, 0, 0, col, false);
            g.pose().popPose();
        } else {
            g.drawString(font, label, x + (w - sw) / 2, y + (h - 8) / 2 + 1, col, false);
        }
    }

    private void drawSmall(GuiGraphics g, String s, int x, int y, int maxW, int color) {
        float sc = 0.75F;
        String shown = s;
        if (font.width(s) * sc > maxW) {
            shown = font.plainSubstrByWidth(s, Math.max(4, (int) (maxW / sc) - font.width("..."))) + "...";
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(sc, sc, 1.0F);
        g.drawString(font, shown, 0, 0, color, false);
        g.pose().popPose();
    }

    private void drawSmallRight(GuiGraphics g, String s, int right, int y, int color) {
        int w = (int) Math.ceil(font.width(s) * 0.75F);
        drawSmall(g, s, right - w, y, 400, color);
    }

    private void drawSmallCentered(GuiGraphics g, String s, int cx, int y, int maxW, int color) {
        int w = (int) Math.ceil(Math.min(maxW, font.width(s) * 0.75F));
        drawSmall(g, s, cx - w / 2, y, maxW, color);
    }

    private static String problemText(int idx) {
        return switch (idx) {
            case 1 -> "Неполное кольцо катушек";
            case 2 -> "Внутри кольца есть блоки";
            case 3 -> "Занята зона перед кольцом";
            case 4 -> "Нужны 4 фокусировщика 7x7";
            case 5 -> "Нужен энергопорт у подиума";
            case 6 -> "Нужен газопорт у подиума";
            default -> "Структура не собрана";
        };
    }

    private static String formatEu(long eu) {
        if (eu >= 1_000_000_000L) return String.format(Locale.ROOT, "%.2fG", eu / 1_000_000_000.0D);
        if (eu >= 1_000_000L) return String.format(Locale.ROOT, "%.1fM", eu / 1_000_000.0D);
        if (eu >= 1_000L) return String.format(Locale.ROOT, "%.1fk", eu / 1_000.0D);
        return Long.toString(eu);
    }

    private boolean over(int x, int y, int w, int h) {
        return vmx >= x && vmx < x + w && vmy >= y && vmy < y + h;
    }

    // ------------------------------------------------------------------ Tooltips & Render

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        renderBridgeTooltips(g, mouseX, mouseY);
    }

    private void renderBridgeTooltips(GuiGraphics g, int mouseX, int mouseY) {
        vmx = vx(mouseX);
        vmy = vy(mouseY);
        List<Component> tip = new ArrayList<>();

        // 6 gas tanks tooltips (full Russian names!)
        for (int i = 0; i < 6; i++) {
            int tx = 312 + i * 17;
            if (over(tx, 112, 12, 58)) {
                FluidStack fs = menu.fluidAt(i).copy();
                int cap = Math.max(tankCap(i), fs.getAmount());
                tip.add(Component.literal(GAS_RU[i]).withStyle(ChatFormatting.GREEN));
                tip.add(Component.literal(fs.getAmount() + " / " + cap + " мБ").withStyle(ChatFormatting.WHITE));
                tip.add(Component.literal("Кнопка X сверху (2 клика): слить бак").withStyle(ChatFormatting.GRAY));
                g.renderComponentTooltip(font, tip, mouseX, mouseY);
                return;
            }
        }
        // Energy bar tooltip
        if (over(312, 30, 22, 60)) {
            tip.add(Component.literal("Конденсаторы (" + capsCount() + ")").withStyle(ChatFormatting.GREEN));
            tip.add(Component.literal(formatEu(energy()) + " / " + formatEu(maxEnergy()) + " EU").withStyle(ChatFormatting.WHITE));
            tip.add(Component.literal("Каждый конденсатор даёт +500M EU").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
            return;
        }
        // 2.5D Portal display tooltip
        if (over(8, 30, 92, 92)) {
            tip.add(Component.literal(isSpace() ? "Космический мост (7x7)" : "Наземный мост (5x5)").withStyle(ChatFormatting.GREEN));
            tip.add(Component.literal("Клик - подсветить схему кольца в мире").withStyle(ChatFormatting.GRAY));
            g.renderComponentTooltip(font, tip, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ Input Handling

    private void clearFieldFocus() {
        fx.focused = false;
        fy.focused = false;
        fz.focused = false;
        fname.focused = false;
        fbridge.focused = false;
    }

    private FieldBox activeField() {
        if (renamingBridge && fbridge.focused) return fbridge;
        if (renamingBm >= 0 && fname.focused) return fname;
        if (fx.focused) return fx;
        if (fy.focused) return fy;
        if (fz.focused) return fz;
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 && button != 1) return super.mouseClicked(mouseX, mouseY, button);
        vmx = vx(mouseX);
        vmy = vy(mouseY);

        // Text field clicks
        if (renamingBridge) {
            if (fbridge.hit(vmx, vmy)) { clearFieldFocus(); fbridge.focused = true; return true; }
            renamingBridge = false;
        }
        if (renamingBm >= 0) {
            if (fname.hit(vmx, vmy)) { clearFieldFocus(); fname.focused = true; return true; }
            renamingBm = -1;
        }
        if (fx.hit(vmx, vmy)) { clearFieldFocus(); fx.focused = true; return true; }
        if (fy.hit(vmx, vmy)) { clearFieldFocus(); fy.focused = true; return true; }
        if (fz.hit(vmx, vmy)) { clearFieldFocus(); fz.focused = true; return true; }
        clearFieldFocus();

        if (button != 0) return true;

        // Header rename
        if (over(270, 4, 12, 10)) {
            renamingBridge = true;
            fbridge.text = extraAt(0);
            fbridge.focused = true;
            return true;
        }
        // Left column
        if (over(8, 30, 92, 92) || over(8, 230, 92, 11)) {
            highlightBridgeInWorld();
            return true;
        }
        if (over(8, 162, 44, 12)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_CHECK, 0);
            highlightBridgeInWorld();
            return true;
        }
        if (over(56, 162, 44, 12) || over(312, 258, 100, 11)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_CALIBRATE, 0);
            return true;
        }
        if (over(8, 216, 92, 12)) {
            sendBtn(SCMenuLayout.BTN_POWER, 0);
            return true;
        }

        // Centre column
        if (isSpace() && over(150, 73, 80, 11)) {
            localDim = (localDim + 1) % DIM_NAMES.length;
            pushTargetNow();
            sendBtn(BridgeItemsAndMenuSC.BTN_CYCLE_DIM, 0);
            return true;
        }
        if (over(232, 73, 34, 11)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_FROM_COORD, 0);
            initializedCoords = false;
            return true;
        }
        if (over(268, 73, 34, 11)) {
            pushTargetNow();
            sendBtn(BridgeItemsAndMenuSC.BTN_TO_COORD, 0);
            return true;
        }
        if (over(110, 86, 124, 12)) {
            pushTargetNow();
            sendBtn(BridgeItemsAndMenuSC.BTN_PROBE, 0);
            return true;
        }
        if (over(238, 86, 64, 12)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_TAKE_NEAR, 0);
            initializedCoords = false;
            return true;
        }
        if (over(110, 228, 94, 10)) {
            pushTargetNow();
            sendBtn(BridgeItemsAndMenuSC.BTN_OPEN, 0);
            return true;
        }
        if (over(208, 228, 94, 10)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_CLOSE, 0);
            return true;
        }

        // Bookmarks buttons (+, И, X)
        List<BmRow> bms = parseBookmarks();
        if (over(254, 120, 14, 10)) {
            if (pushTargetNow()) {
                SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                        BridgeItemsAndMenuSC.ACT_BM_ADD, 0, "Точка #" + (bms.size() + 1), ItemStack.EMPTY);
            }
            return true;
        }
        if (over(270, 120, 14, 10) && selBm >= 0 && selBm < bms.size()) {
            renamingBm = selBm;
            fname.text = bms.get(selBm).name();
            fname.focused = true;
            return true;
        }
        if (over(286, 120, 14, 10) && selBm >= 0 && selBm < bms.size()) {
            sendBtn(BridgeItemsAndMenuSC.BTN_BM_DELETE, selBm);
            selBm = -1;
            return true;
        }
        // Bookmark row click
        for (int r = 0; r < BM_ROWS; r++) {
            int i = bmScroll + r;
            int ry = BM_Y + r * BM_ROW_H;
            if (i < bms.size() && over(110, ry, 192, BM_ROW_H)) {
                selBm = i;
                BmRow bm = bms.get(i);
                fx.text = Integer.toString(bm.x());
                fy.text = bm.y() == BridgeControllerBlockEntity.AUTO_Y ? "" : Integer.toString(bm.y());
                fz.text = Integer.toString(bm.z());
                if (isSpace()) localDim = Math.clamp(bm.dimIdx(), 0, DIM_NAMES.length - 1);
                sendBtn(BridgeItemsAndMenuSC.BTN_BM_SELECT, i);
                lastSentTarget = currentTargetKey();
                return true;
            }
        }

        // 6 gas drain buttons (2-click safety)
        for (int i = 0; i < 6; i++) {
            int tx = 312 + i * 17;
            if (over(tx + 2, 104, 7, 7)) {
                if (clearArm.click(i)) {
                    sendBtn(BridgeItemsAndMenuSC.BTN_CLEAR_GAS_BASE + i, 0);
                }
                return true;
            }
        }

        // Bottom access toggle
        if (over(206, 258, 102, 11)) {
            sendBtn(BridgeItemsAndMenuSC.BTN_ACCESS, 0);
            return true;
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, bmCount() - BM_ROWS);
        if (max > 0) {
            bmScroll = Math.clamp(bmScroll + (scrollY > 0 ? -1 : 1), 0, max);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        FieldBox f = activeField();
        if (f != null) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                renamingBridge = false;
                renamingBm = -1;
                clearFieldFocus();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
                if (renamingBridge) {
                    SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                            BridgeItemsAndMenuSC.ACT_RENAME_BRIDGE, 0, fbridge.text, ItemStack.EMPTY);
                    renamingBridge = false;
                } else if (renamingBm >= 0) {
                    SCNetwork.sendMenuExtraAction(menu.containerId, menu.getMenuBlockPos(),
                            BridgeItemsAndMenuSC.ACT_BM_RENAME, renamingBm, fname.text, ItemStack.EMPTY);
                    renamingBm = -1;
                } else {
                    pushTargetNow();
                }
                clearFieldFocus();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_TAB && (f == fx || f == fy || f == fz)) {
                clearFieldFocus();
                if (f == fx) fy.focused = true;
                else if (f == fy) fz.focused = true;
                else fx.focused = true;
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
                if (!f.text.isEmpty()) f.text = f.text.substring(0, f.text.length() - 1);
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_DELETE) {
                f.text = "";
                return true;
            }
            // Swallow inventory key (E) while typing in any field!
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        FieldBox f = activeField();
        if (f != null) {
            if (f.numericOnly) {
                if ((ch >= '0' && ch <= '9') || (ch == '-' && f.text.isEmpty())) {
                    if (f.text.length() < f.maxLen) f.text += ch;
                }
            } else if (ch >= 32 && ch != '\t' && f.text.length() < f.maxLen) {
                f.text += ch;
            }
            return true;
        }
        return super.charTyped(ch, modifiers);
    }

    private void sendBtn(int id, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), id, arg);
    }

    private void highlightBridgeInWorld() {
        BlockPos c = menu.getMenuBlockPos();
        int n = ringSize();
        int r = n / 2;
        Direction.Axis ax = ringAxis();
        List<BlockPos> list = new ArrayList<>();
        for (int v = 1; v <= n; v++) {
            for (int u = -r; u <= r; u++) {
                if (v == 1 || v == n || Math.abs(u) == r) {
                    list.add(ax == Direction.Axis.X ? c.offset(u, v, 0) : c.offset(0, v, u));
                }
            }
        }
        if (isSpace()) {
            for (int u : new int[]{-r - 1, r + 1}) {
                for (int v : new int[]{0, n + 1}) {
                    list.add(ax == Direction.Axis.X ? c.offset(u, v, 0) : c.offset(0, v, u));
                }
            }
        }
        FactoryHighlightRendererSC.highlight(list, 0xFF5AE66E, 15_000L);
    }

    // ------------------------------------------------------------------ Lightweight Virtual FieldBox

    private static final class FieldBox {
        int x, y, w, h;
        final int maxLen;
        final boolean numericOnly;
        String text = "";
        boolean focused;

        FieldBox(int x, int y, int w, int h, int maxLen, boolean numericOnly) {
            this.x = x; this.y = y; this.w = w; this.h = h;
            this.maxLen = maxLen; this.numericOnly = numericOnly;
        }

        boolean hit(int mx, int my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }

        void draw(GuiGraphics g, net.minecraft.client.gui.Font font, String placeholder) {
            g.fill(x, y, x + w, y + h, focused ? OK : 0xFF607068);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF060807);
            if (text.isEmpty() && !focused && !placeholder.isEmpty()) {
                g.drawString(font, placeholder, x + 4, y + 2, OK, false);
                return;
            }
            boolean blink = focused && ((System.currentTimeMillis() / 450L) % 2L == 0L);
            String shown = text + (blink ? "_" : "");
            if (font.width(shown) > w - 6) {
                shown = font.plainSubstrByWidth(shown, Math.max(4, w - 6), true);
            }
            g.drawString(font, shown, x + 3, y + 2, TEXT, false);
        }
    }
}
