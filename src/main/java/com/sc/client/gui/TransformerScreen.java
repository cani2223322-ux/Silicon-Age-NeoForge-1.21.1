package com.sc.client.gui;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.energy.Tier;
import com.sc.init.SCContent2;
import com.sc.menu.SCMenuLayout;
import com.sc.menu.TransformerMenu;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Wide configuration console for all 7 Silicon Age Transformers (LV-MV .. XV-SV):
 * - Left column: real-time rotatable 3D transformer cube with direct face click raycasting
 *   (High 3-dot / Low 1-dot / Off blind plate) + live neighbor block & voltage inspector.
 * - Center column (B1 layout + B2 Electromagnetic Induction Chamber):
 *   - Animated 2.5D electromagnetic induction chamber (primary coil -> laminated iron core -> secondary coil)
 *   - Step-Down/Step-Up toggle, Circuit Breaker toggle, and 1A / 2A / 4A / Max amperage limiter
 *   - Dual-channel live Voltage & Load oscilloscope graph (48-sample history)
 * - Right pillar: canonical Silicon Age GuiPowerSC (Power + 4-mode Redstone) & GuiEnergyGaugeSC.
 * Pure GuiGraphics / PoseStack, shader-safe, zero legacy graphics calls, 100% Russian.
 */
public class TransformerScreen extends AbstractContainerScreen<TransformerMenu> {

    private static final int W = 356;
    private static final int H = 216;

    // Left 3D column inside Holo screen
    private static final int LEFT_X = 7;
    private static final int LEFT_Y = 22;
    private static final int LEFT_W = 114;
    private static final int LEFT_H = 186;

    private static final int VP_X = 11;
    private static final int VP_Y = 26;
    private static final int VP_W = 106;
    private static final int VP_H = 92;
    private static final float CUBE_SCALE = 44.0F;

    private static final int INSP_X = 11;
    private static final int INSP_Y = 121;
    private static final int INSP_W = 106;
    private static final int INSP_H = 54;

    private static final int RESET_X = 11;
    private static final int RESET_Y = 189;
    private static final int RESET_W = 106;
    private static final int RESET_H = 14;

    // Center column (B1 structure + B2 induction chamber)
    private static final int MID_X = 124;
    private static final int MID_Y = 22;
    private static final int MID_W = 194;
    private static final int MID_H = 186;

    private static final int CHAM_X = 128;
    private static final int CHAM_Y = 26;
    private static final int CHAM_W = 186;
    private static final int CHAM_H = 70;

    private static final int MODE_BTN_X = 128;
    private static final int MODE_BTN_Y = 100;
    private static final int MODE_BTN_W = 108;
    private static final int MODE_BTN_H = 16;

    private static final int BRK_BTN_X = 239;
    private static final int BRK_BTN_Y = 100;
    private static final int BRK_BTN_W = 75;
    private static final int BRK_BTN_H = 16;

    private static final int AMP_ROW_Y = 119;
    private static final int AMP_BTN_X0 = 156;
    private static final int AMP_BTN_W = 38;
    private static final int AMP_BTN_GAP = 2;
    private static final int AMP_BTN_H = 16;

    private static final int GRAPH_X = 128;
    private static final int GRAPH_Y = 139;
    private static final int GRAPH_W = 186;
    private static final int GRAPH_H = 65;

    // Right canonical power & energy pillar
    private static final int PILLAR_X = 322;
    private static final int PILLAR_DX = PILLAR_X - SCMenuLayout.GAUGE_X;
    private static final int GAUGE_Y = 34;
    private static final int GAUGE_H = 174;

    private static final int[] TIER_COLORS = {
            0xFF66B87A, // LV
            0xFF5CA4E8, // MV
            0xFFE8A448, // HV
            0xFFA678E8, // EV
            0xFF5CE0D6, // IV
            0xFFE6C85C, // QV
            0xFF9C7CE8, // XV
            0xFFFF4B6B  // SV
    };

    private static final String[] AMP_LABELS = {"1A", "2A", "4A", "Макс"};

    private static final int HISTORY_LEN = 48;
    private final long[] histIn = new long[HISTORY_LEN];
    private final long[] histOut = new long[HISTORY_LEN];
    private int histHead = 0;

    // 3D cube camera state
    private static final float DEF_YAW = -34.0F;
    private static final float DEF_PITCH = 24.0F;
    private float cubeYaw = DEF_YAW;
    private float cubePitch = DEF_PITCH;
    private boolean draggingCube;
    private double pressX;
    private double pressY;
    private boolean draggedBeyondClick;
    private @Nullable Direction hoveredFace;
    private @Nullable Direction lastInspectedFace;

    // Cube unit-space face quad definitions (counter-clockwise looking from outside)
    private static final float[][][] FACE_VERTS = {
            // DOWN (-Y)
            {{0, 0, 1}, {1, 0, 1}, {1, 0, 0}, {0, 0, 0}},
            // UP (+Y)
            {{0, 1, 0}, {1, 1, 0}, {1, 1, 1}, {0, 1, 1}},
            // NORTH (-Z)
            {{1, 0, 0}, {1, 1, 0}, {0, 1, 0}, {0, 0, 0}},
            // SOUTH (+Z)
            {{0, 0, 1}, {0, 1, 1}, {1, 1, 1}, {1, 0, 1}},
            // WEST (-X)
            {{0, 0, 0}, {0, 1, 0}, {0, 1, 1}, {0, 0, 1}},
            // EAST (+X)
            {{1, 0, 1}, {1, 1, 1}, {1, 1, 0}, {1, 0, 0}}
    };

    private final GuiPowerSC.PowerView powerView;
    private final GuiPowerSC powerWidget;

    public TransformerScreen(TransformerMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
        this.imageWidth = W;
        this.imageHeight = H;
        this.powerView = new GuiPowerSC.PowerView() {
            @Override
            public boolean isPowerOn() {
                return menu.isSyncedPowerOn();
            }

            @Override
            public int getRedstoneMode() {
                return menu.getSyncedRedstoneMode();
            }

            @Override
            public Tier inputTier() {
                return menu.getSyncedInputTier();
            }

            @Override
            public @Nullable Tier lineTier() {
                return menu.getSyncedLineTier();
            }

            @Override
            public boolean acceptsAnyVoltage() {
                return false;
            }
        };
        this.powerWidget = new GuiPowerSC(this.powerView, true);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        histIn[histHead] = menu.getSyncedEuIn();
        histOut[histHead] = menu.getSyncedEuOut();
        histHead = (histHead + 1) % HISTORY_LEN;
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // Custom dark industrial header & labels are rendered in renderBg.
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        int rx = mouseX - x;
        int ry = mouseY - y;
        float anim = (System.currentTimeMillis() % 1_000_000L) / 50.0F;

        drawWindowChassis(g, x, y);

        // Left & Center dark recessed holographic screens
        GuiHoloSC.screen(g, x + LEFT_X, y + LEFT_Y, LEFT_W, LEFT_H);
        GuiHoloSC.screen(g, x + MID_X, y + MID_Y, MID_W, MID_H);

        // Hit-test the 3D transformer cube before rendering so hover highlight is instant
        hoveredFace = pickCubeFace(x + VP_X, y + VP_Y, VP_W, VP_H, mouseX, mouseY);
        if (hoveredFace != null) {
            lastInspectedFace = hoveredFace;
        }
        Direction shownFace = hoveredFace != null
                ? hoveredFace
                : (lastInspectedFace != null ? lastInspectedFace : menu.getSyncedFacing());

        // Left column: 3D cube + live neighbor inspector + legend + reset
        renderTransformerCube3D(g, x + VP_X, y + VP_Y, VP_W, VP_H, hoveredFace);
        renderFaceInspector(g, x + INSP_X, y + INSP_Y, INSP_W, INSP_H, shownFace, hoveredFace != null);
        renderLeftLegendAndReset(g, x, y, rx, ry);

        // Center column: B2 Induction Chamber + B1 controls + Dual Oscilloscope
        renderInductionChamber(g, x + CHAM_X, y + CHAM_Y, CHAM_W, CHAM_H, anim);
        renderControlsStrip(g, x, y, rx, ry);
        renderOscilloscopeGraph(g, x + GRAPH_X, y + GRAPH_Y, GRAPH_W, GRAPH_H);

        // Right pillar: Canonical Power/Redstone buttons + Tall Energy Gauge
        powerWidget.drawButtons(g, x + PILLAR_DX, y, mouseX, mouseY);
        float fill = (float) menu.getSyncedEnergy() / (float) menu.getSyncedMaxEnergy();
        GuiEnergyGaugeSC.draw(g, x + PILLAR_X, y + GAUGE_Y, SCMenuLayout.GAUGE_W, GAUGE_H, fill);
        if (!menu.isSyncedPowerOn()) {
            drawTallGaugeOffOverlay(g, x + PILLAR_X, y + GAUGE_Y, SCMenuLayout.GAUGE_W, GAUGE_H);
            if (powerView.isLineTooStrong() && !menu.isSyncedBreakerEnabled()) {
                powerWidget.drawOvervoltageWarning(g, font, x + CHAM_X, y + CHAM_Y + 18, CHAM_W);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g, mouseX, mouseY, partialTick);
        super.render(g, mouseX, mouseY, partialTick);
        renderCustomTooltips(g, mouseX, mouseY);
    }

    // -------------------------------------------------------------------------
    // Window Chassis & Header
    // -------------------------------------------------------------------------

    private void drawWindowChassis(GuiGraphics g, int x, int y) {
        Tier high = menu.getSyncedHighTier();
        Tier low = menu.getSyncedLowTier();
        int highCol = tierColor(high);
        int lowCol = tierColor(low);

        g.drawManaged(() -> {
            g.fill(x, y, x + W, y + H, 0xFF242D35);
            g.fillGradient(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFA8B5C0, 0xFF84939F);
            g.fill(x + 1, y + 1, x + W - 1, y + 3, 0xFFD8E1E8);
            g.fill(x + 1, y + 3, x + 3, y + H - 3, 0xFFD8E1E8);
            g.fill(x + W - 3, y + 3, x + W - 1, y + H - 1, 0xFF53616D);
            g.fill(x + 3, y + H - 3, x + W - 3, y + H - 1, 0xFF53616D);

            // Dark inset header bar
            g.fill(x + 4, y + 4, x + W - 4, y + 18, 0xFF1A232C);
            g.fillGradient(x + 5, y + 5, x + W - 5, y + 17, 0xFF202C36, 0xFF344654);
            g.fill(x + 5, y + 17, x + W - 5, y + 18, 0xFF556A7A);
        });

        String titleStr = "Трансформатор " + high.name() + " <-> " + low.name();
        TextFitSC.draw(g, font, titleStr, x + 9, y + 7, 210, 0xFFEAF8FF);

        // Tier badges in top-right of header
        int badgeW = 54;
        int bx2 = x + W - 8 - badgeW;
        int bx1 = bx2 - badgeW - 4;
        drawTierBadge(g, bx1, y + 6, badgeW, high.name() + " " + fmtCompact(high.getVoltage()), highCol);
        drawTierBadge(g, bx2, y + 6, badgeW, low.name() + " " + fmtCompact(low.getVoltage()), lowCol);
    }

    private void drawTierBadge(GuiGraphics g, int x, int y, int w, String text, int col) {
        int dark = darken(col, 0.32F);
        g.fill(x, y, x + w, y + 10, col);
        g.fill(x + 1, y + 1, x + w - 1, y + 9, dark);
        TextFitSC.drawCentered(g, font, text, x + w / 2, y + 1, w - 3, 0xFFF2FAFF);
    }

    // -------------------------------------------------------------------------
    // Left Column: Interactive 3D Cube + Live Neighbor Inspector
    // -------------------------------------------------------------------------

    private Matrix4f buildCubeMatrix(int vx, int vy, int vw, int vh) {
        float cx = vx + vw * 0.5F;
        float cy = vy + vh * 0.5F;
        return new Matrix4f()
                .translate(cx, cy, 150.0F)
                .scale(CUBE_SCALE, -CUBE_SCALE, CUBE_SCALE)
                .rotate(Axis.XP.rotationDegrees(cubePitch))
                .rotate(Axis.YP.rotationDegrees(cubeYaw))
                .translate(-0.5F, -0.5F, -0.5F);
    }

    private void renderTransformerCube3D(
            GuiGraphics g, int vx, int vy, int vw, int vh, @Nullable Direction hover
    ) {
        // Dark viewport card
        g.drawManaged(() -> {
            g.fill(vx, vy, vx + vw, vy + vh, 0xFF1F384A);
            g.fillGradient(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1, 0xFF07131D, 0xFF0C1E2C);
        });

        Minecraft mc = Minecraft.getInstance();
        Tier low = menu.getSyncedLowTier();
        var holder = SCContent2.TRANSFORMERS.get(low);
        if (mc != null && holder != null) {
            BlockState state = holder.get().defaultBlockState()
                    .setValue(BlockTransformerSC.FACING, menu.getSyncedFacing())
                    .setValue(BlockTransformerSC.STEP_UP, menu.isSyncedStepUp());
            ModelData modelData = ModelData.builder()
                    .with(BlockEntityTransformerSC.PROP_SIDE_MASK, menu.getSyncedSideMask())
                    .with(BlockEntityTransformerSC.PROP_STEP_UP, menu.isSyncedStepUp())
                    .build();

            g.enableScissor(vx + 1, vy + 1, vx + vw - 1, vy + vh - 1);
            try {
                g.flush();
                Lighting.setupFor3DItems();

                PoseStack pose = g.pose();
                pose.pushPose();
                pose.translate(vx + vw * 0.5F, vy + vh * 0.5F, 150.0F);
                pose.scale(CUBE_SCALE, -CUBE_SCALE, CUBE_SCALE);
                pose.mulPose(Axis.XP.rotationDegrees(cubePitch));
                pose.mulPose(Axis.YP.rotationDegrees(cubeYaw));
                pose.translate(-0.5F, -0.5F, -0.5F);

                BlockRenderDispatcher brd = mc.getBlockRenderer();
                brd.renderSingleBlock(
                        state, pose, g.bufferSource(),
                        LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        modelData, null
                );

                // Crisp glowing wireframe highlight on the currently hovered 3D face
                if (hover != null) {
                    drawHoveredFaceOutline(g, pose, hover, menu.getSyncedSideRole(hover));
                }

                g.flush();
                pose.popPose();
            } finally {
                g.disableScissor();
            }
        }

        // Corner 3D badge & subtle interaction hint
        int bc = menu.isSyncedPowerOn() ? 0xFF56EEFF : 0xFF426A7E;
        g.fill(vx + 2, vy + 2, vx + 16, vy + 10, 0xBB071622);
        TextFitSC.draw(g, font, "3D", vx + 4, vy + 2, 12, bc);
        TextFitSC.drawCentered(g, font, "Клик: грань / Тяни: 3D", vx + vw / 2, vy + vh - 9, vw - 4, 0xFF6B8DA4);
    }

    private static void drawHoveredFaceOutline(GuiGraphics g, PoseStack pose, Direction face, int role) {
        VertexConsumer lines = g.bufferSource().getBuffer(RenderType.lines());
        float eps = 0.015F;
        double x0 = -eps, y0 = -eps, z0 = -eps;
        double x1 = 1.0 + eps, y1 = 1.0 + eps, z1 = 1.0 + eps;
        switch (face) {
            case DOWN -> y1 = 0.02;
            case UP -> y0 = 0.98;
            case NORTH -> z1 = 0.02;
            case SOUTH -> z0 = 0.98;
            case WEST -> x1 = 0.02;
            case EAST -> x0 = 0.98;
        }
        float r = role == BlockEntityTransformerSC.ROLE_HIGH ? 1.0F
                : (role == BlockEntityTransformerSC.ROLE_LOW ? 0.35F : 0.95F);
        float gr = role == BlockEntityTransformerSC.ROLE_HIGH ? 0.85F
                : (role == BlockEntityTransformerSC.ROLE_LOW ? 0.96F : 0.40F);
        float b = role == BlockEntityTransformerSC.ROLE_HIGH ? 0.25F
                : (role == BlockEntityTransformerSC.ROLE_LOW ? 1.0F : 0.40F);
        LevelRenderer.renderLineBox(pose, lines, x0, y0, z0, x1, y1, z1, r, gr, b, 1.0F);
    }

    private @Nullable Direction pickCubeFace(int vx, int vy, int vw, int vh, double mx, double my) {
        if (!GuiBigSC.isOver(vx, vy, vw, vh, mx, my)) {
            return null;
        }
        Matrix4f m = buildCubeMatrix(vx, vy, vw, vh);
        Direction best = null;
        float bestZ = -Float.MAX_VALUE;
        Vector3f tmp = new Vector3f();
        float[] sx = new float[4];
        float[] sy = new float[4];

        for (Direction dir : Direction.values()) {
            float[][] verts = FACE_VERTS[dir.ordinal()];
            float zSum = 0.0F;
            for (int i = 0; i < 4; i++) {
                tmp.set(verts[i][0], verts[i][1], verts[i][2]);
                m.transformPosition(tmp);
                sx[i] = tmp.x;
                sy[i] = tmp.y;
                zSum += tmp.z;
            }
            if (pointInConvexQuad((float) mx, (float) my, sx, sy)) {
                float avgZ = zSum * 0.25F;
                if (avgZ > bestZ) {
                    bestZ = avgZ;
                    best = dir;
                }
            }
        }
        return best;
    }

    private static boolean pointInConvexQuad(float px, float py, float[] qx, float[] qy) {
        boolean pos = false;
        boolean neg = false;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) & 3;
            float cross = (qx[j] - qx[i]) * (py - qy[i]) - (qy[j] - qy[i]) * (px - qx[i]);
            if (cross > 0.0F) pos = true;
            else if (cross < 0.0F) neg = true;
            if (pos && neg) return false;
        }
        return true;
    }

    private void renderFaceInspector(
            GuiGraphics g, int x, int y, int w, int h, Direction face, boolean liveHover
    ) {
        int role = menu.getSyncedSideRole(face);
        boolean stepUp = menu.isSyncedStepUp();
        Tier high = menu.getSyncedHighTier();
        Tier low = menu.getSyncedLowTier();

        int borderCol = liveHover ? 0xFF56EEFF : 0xFF2A485E;
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, borderCol);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF0A1622);
            g.fill(x + 1, y + 1, x + w - 1, y + 12, 0xFF132536);
        });

        String faceLabel = dirRu(face) + (face == menu.getSyncedFacing() ? " (Перед)" : "");
        TextFitSC.draw(g, font, faceLabel, x + 4, y + 3, w - 8, 0xFFE6F4FF);

        // Role line + flow direction
        String roleText;
        int roleCol;
        if (role == BlockEntityTransformerSC.ROLE_HIGH) {
            roleText = stepUp ? "Высокое (Выход)" : "Высокое (Вход)";
            roleCol = stepUp ? 0xFF5CE6FF : 0xFFFFC854;
        } else if (role == BlockEntityTransformerSC.ROLE_LOW) {
            roleText = stepUp ? "Низкое (Вход)" : "Низкое (Выход)";
            roleCol = tierColor(low);
        } else {
            roleText = "Отключена (Заглушка)";
            roleCol = 0xFF9AA8B6;
        }
        TextFitSC.draw(g, font, roleText, x + 4, y + 15, w - 8, roleCol);

        // Connected neighbor block & voltage
        String raw = menu.getSyncedNeighbor(face);
        int sep = raw.lastIndexOf('|');
        String neighborName = sep >= 0 ? raw.substring(0, sep) : raw;
        int neighborV = 0;
        if (sep >= 0 && sep + 1 < raw.length()) {
            try {
                neighborV = Integer.parseInt(raw.substring(sep + 1));
            } catch (NumberFormatException ignored) {
            }
        }
        boolean connected = !"Не подключено".equals(neighborName);
        TextFitSC.draw(
                g, font,
                "Блок: " + neighborName,
                x + 4, y + 26, w - 8,
                connected ? 0xFFD0E8FA : 0xFF6B8092
        );

        String voltLine;
        int voltCol;
        if (role == BlockEntityTransformerSC.ROLE_OFF) {
            voltLine = "Кабели не подключаются";
            voltCol = 0xFF7B8C9C;
        } else {
            boolean isIn = (role == BlockEntityTransformerSC.ROLE_HIGH) != stepUp;
            int portV = role == BlockEntityTransformerSC.ROLE_HIGH ? high.getVoltage() : low.getVoltage();
            if (isIn) {
                voltLine = "Приём: " + fmtCompact(portV) + " EU"
                        + (neighborV > 0 ? " (линия " + fmtCompact(neighborV) + ")" : "");
                voltCol = (neighborV > portV) ? 0xFFFF6258 : 0xFF7CE89A;
            } else {
                voltLine = "Выдача: " + fmtCompact(portV) + " EU/t";
                voltCol = 0xFF7AD8FF;
            }
        }
        TextFitSC.draw(g, font, voltLine, x + 4, y + 37, w - 8, voltCol);
    }

    private void renderLeftLegendAndReset(GuiGraphics g, int x, int y, int rx, int ry) {
        // Compact legend above reset button
        TextFitSC.drawCentered(g, font, "3=Выс  1=Низ  X=Откл", x + LEFT_X + LEFT_W / 2, y + 178, LEFT_W - 6, 0xFF8AA8BC);

        boolean hoverReset = GuiBigSC.isOver(RESET_X, RESET_Y, RESET_W, RESET_H, rx, ry);
        drawFlatButton(g, x + RESET_X, y + RESET_Y, RESET_W, RESET_H, hoverReset, false, 0xFF426880);
        TextFitSC.drawCentered(g, font, "Сброс граней (1/5)", x + RESET_X + RESET_W / 2, y + RESET_Y + 3, RESET_W - 6, 0xFFDDF0FF);
    }

    // -------------------------------------------------------------------------
    // Center Column: Variant B2 Electromagnetic Induction Chamber
    // -------------------------------------------------------------------------

    private void renderInductionChamber(GuiGraphics g, int x, int y, int w, int h, float anim) {
        boolean on = menu.isSyncedPowerOn();
        boolean tripped = menu.isSyncedBreakerTripped();
        boolean stepUp = menu.isSyncedStepUp();
        long euIn = menu.getSyncedEuIn();
        long euOut = menu.getSyncedEuOut();
        boolean flowing = on && !tripped && (euIn > 0L || euOut > 0L || menu.getSyncedEnergy() > 0L);

        Tier inTier = menu.getSyncedInputTier();
        Tier outTier = menu.getSyncedOutputTier();
        int inCol = on && !tripped ? tierColor(inTier) : 0xFF4A5A68;
        int outCol = on && !tripped ? tierColor(outTier) : 0xFF4A5A68;
        int fluxCol = !on ? 0xFF3A4C5A : (tripped ? 0xFFFF4B4B : (stepUp ? 0xFF56EEFF : 0xFFFFC448));

        // Chamber frame & dark interior
        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, tripped ? 0xFFFF5544 : 0xFF28485E);
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF060E16, 0xFF0C1A28);
            // Subtle horizontal grid lines
            for (int gy = y + 14; gy < y + h - 2; gy += 10) {
                g.fill(x + 2, gy, x + w - 2, gy + 1, 0x18386888);
            }
        });

        // Header line inside chamber
        int amps = effectiveAmpsUi();
        TextFitSC.draw(g, font, "Вх: " + inTier.name() + " " + fmtCompact(inTier.getVoltage()), x + 5, y + 3, 62, inCol);
        String statusStr = tripped ? "ВЫБИТ!" : (!on ? "ВЫКЛ" : (flowing ? "ИНДУКЦИЯ" : "ГОТОВ"));
        int statusCol = tripped ? 0xFFFF5A50 : (!on ? 0xFF8898A8 : (flowing ? 0xFF6EF090 : 0xFF7AD4F0));
        TextFitSC.drawCentered(g, font, statusStr, x + w / 2, y + 3, 52, statusCol);
        TextFitSC.draw(g, font, "Вых: " + amps + "x" + outTier.name(), x + w - 62, y + 3, 58, outCol);

        // --- 2.5D Laminated Iron Core + Primary/Secondary Coils + Electromagnetic Flux ---
        int cx = x + w / 2;
        int cy = y + 40;
        int coreL = cx - 44;
        int coreR = cx + 44;
        int coreT = cy - 18;
        int coreB = cy + 18;
        int legW = 12;
        int yokeH = 8;

        float phase = flowing ? (anim * 0.22F) : (on && !tripped ? anim * 0.06F : 0.0F);
        float pulseIn = on && !tripped ? (0.72F + 0.28F * (float) Math.sin(phase * 1.4F)) : 0.35F;
        float pulseOut = on && !tripped ? (0.72F + 0.28F * (float) Math.sin(phase * 1.4F - 0.9F)) : 0.35F;

        g.drawManaged(() -> {
            // 1. Incoming left busbar & outgoing right busbar
            g.fill(x + 6, cy - 3, coreL - 4, cy + 3, 0xFF1A2834);
            g.fill(x + 6, cy - 1, coreL - 4, cy + 1, scaleColor(inCol, pulseIn));
            g.fill(coreR + 4, cy - 3, x + w - 6, cy + 3, 0xFF1A2834);
            g.fill(coreR + 4, cy - 1, x + w - 6, cy + 1, scaleColor(outCol, pulseOut));

            // 2. Outer magnetic field aura around the core when powered
            if (on && !tripped) {
                int auraIn = (inCol & 0x00FFFFFF) | (flowing ? 0x26000000 : 0x12000000);
                int auraOut = (outCol & 0x00FFFFFF) | (flowing ? 0x26000000 : 0x12000000);
                g.fill(coreL - 7, coreT - 3, coreL + legW + 7, coreB + 3, auraIn);
                g.fill(coreR - legW - 7, coreT - 3, coreR + 7, coreB + 3, auraOut);
            }

            // 3. Closed laminated iron core frame (top yoke, bottom yoke, left & right legs)
            g.fill(coreL, coreT, coreR, coreT + yokeH, 0xFF3E4B58);
            g.fill(coreL, coreB - yokeH, coreR, coreB, 0xFF34404C);
            g.fill(coreL, coreT, coreL + legW, coreB, 0xFF3B4854);
            g.fill(coreR - legW, coreT, coreR, coreB, 0xFF3B4854);

            // Laminated steel horizontal grooves & bright highlight edges
            g.fill(coreL + 1, coreT + 1, coreR - 1, coreT + 2, 0xFF6B7D8E);
            g.fill(coreL + 1, coreT + 4, coreR - 1, coreT + 5, 0xFF25303A);
            g.fill(coreL + 1, coreB - 5, coreR - 1, coreB - 4, 0xFF25303A);
            g.fill(coreL + 1, coreB - 2, coreR - 1, coreB - 1, 0xFF1D262E);

            // Inner core window bevel
            g.fill(coreL + legW, coreT + yokeH, coreR - legW, coreB - yokeH, 0xFF060E16);
            g.fill(coreL + legW, coreT + yokeH, coreR - legW, coreT + yokeH + 1, 0xFF1B2B38);
            g.fill(coreL + legW, coreB - yokeH - 1, coreR - legW, coreB - yokeH, 0xFF56687A);

            // Corner bolts
            g.fill(coreL + 2, coreT + 2, coreL + 4, coreT + 4, 0xFF94A8BA);
            g.fill(coreR - 4, coreT + 2, coreR - 2, coreT + 4, 0xFF94A8BA);
            g.fill(coreL + 2, coreB - 4, coreL + 4, coreB - 2, 0xFF94A8BA);
            g.fill(coreR - 4, coreB - 4, coreR - 2, coreB - 2, 0xFF94A8BA);

            // 4. Left Primary Coil (6 glowing copper/tier windings around left iron leg)
            int coilTop = coreT + yokeH + 1;
            int coilBot = coreB - yokeH - 1;
            int turns = 5;
            int turnPitch = Math.max(3, (coilBot - coilTop) / turns);
            for (int i = 0; i < turns; i++) {
                int ty = coilTop + i * turnPitch;
                float wave = on && !tripped
                        ? 0.65F + 0.35F * (float) Math.sin(phase * 2.0F - i * 0.7F)
                        : 0.35F;
                int cTurn = scaleColor(inCol, wave);
                int cRim = darken(cTurn, 0.45F);
                g.fill(coreL - 4, ty, coreL + legW + 4, ty + 3, cRim);
                g.fill(coreL - 3, ty, coreL + legW + 3, ty + 2, cTurn);
                g.fill(coreL - 1, ty, coreL + legW + 1, ty + 1, brighten(cTurn));
            }

            // 5. Right Secondary Coil (windings glowing in output-tier color, phase-shifted by induction!)
            for (int i = 0; i < turns; i++) {
                int ty = coilTop + i * turnPitch;
                float wave = on && !tripped
                        ? 0.65F + 0.35F * (float) Math.sin(phase * 2.0F - 1.4F - i * 0.7F)
                        : 0.35F;
                int cTurn = scaleColor(outCol, wave);
                int cRim = darken(cTurn, 0.45F);
                g.fill(coreR - legW - 4, ty, coreR + 4, ty + 3, cRim);
                g.fill(coreR - legW - 3, ty, coreR + 3, ty + 2, cTurn);
                g.fill(coreR - legW - 1, ty, coreR + 1, ty + 1, brighten(cTurn));
            }

            // 6. Animated Electromagnetic Flux Pulses circulating through the iron core loop
            if (on && !tripped) {
                int topSpan = (coreR - coreL) - 12;
                int dots = flowing ? 5 : 3;
                for (int d = 0; d < dots; d++) {
                    float t = ((phase * 0.38F) + (float) d / dots) % 1.0F;
                    int pxTop = coreL + 6 + Math.round(t * topSpan);
                    int pxBot = coreR - 6 - Math.round(t * topSpan);
                    int glow = (fluxCol & 0x00FFFFFF) | 0x66000000;
                    // Top yoke flux pulse (Left -> Right)
                    g.fill(pxTop - 4, coreT + 1, pxTop + 4, coreT + yokeH - 1, glow);
                    g.fill(pxTop - 2, coreT + 2, pxTop + 2, coreT + yokeH - 2, fluxCol);
                    // Bottom yoke return flux pulse (Right -> Left)
                    g.fill(pxBot - 4, coreB - yokeH + 1, pxBot + 4, coreB - 1, glow);
                    g.fill(pxBot - 2, coreB - yokeH + 2, pxBot + 2, coreB - 2, fluxCol);
                }

                // Animated energy chevrons on input & output busbars
                int step = ((int) (anim * (flowing ? 1.5F : 0.5F))) % 14;
                int inPx = x + 10 + step * 2;
                if (inPx < coreL - 8) {
                    g.fill(inPx, cy - 2, inPx + 3, cy + 2, 0xEEFFFFFF);
                }
                int outPx = coreR + 8 + step * 2;
                if (outPx < x + w - 10) {
                    g.fill(outPx, cy - 2, outPx + 3, cy + 2, 0xEEFFFFFF);
                }
            }
        });

        // Center inner window ratio readout ("4:1" or "1:4")
        String ratio = stepUp ? "1:4" : "4:1";
        TextFitSC.drawCentered(g, font, ratio, cx, cy - 4, 48, on && !tripped ? fluxCol : 0xFF607486);

        // Circuit breaker tripped alert strip across bottom of chamber
        if (tripped) {
            Tier bad = menu.getSyncedTrippedTier();
            String badStr = bad != null ? bad.name() + " (" + fmtCompact(bad.getVoltage()) + " EU)" : "перенапряжение";
            boolean blink = ((System.currentTimeMillis() / 350L) & 1L) == 0L;
            g.fill(x + 2, y + h - 14, x + w - 2, y + h - 2, blink ? 0xE85A1410 : 0xE83E0E0C);
            g.fill(x + 2, y + h - 14, x + w - 2, y + h - 13, 0xFFFF8830);
            TextFitSC.drawCentered(
                    g, font,
                    "АВТОМАТ ВЫБИТ: " + badStr + " -> ВКЛ",
                    x + w / 2, y + h - 12, w - 8, 0xFFFFE288
            );
        }
    }

    // -------------------------------------------------------------------------
    // Center Column: Mode / Circuit Breaker / Amperage Limiter Controls
    // -------------------------------------------------------------------------

    private void renderControlsStrip(GuiGraphics g, int x, int y, int rx, int ry) {
        boolean stepUp = menu.isSyncedStepUp();
        Tier high = menu.getSyncedHighTier();
        Tier low = menu.getSyncedLowTier();

        // Row 1 Left: Mode toggle button
        boolean hoverMode = GuiBigSC.isOver(MODE_BTN_X, MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H, rx, ry);
        int modeAccent = stepUp ? 0xFF4AD8FF : 0xFFFFB844;
        drawFlatButton(g, x + MODE_BTN_X, y + MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H, hoverMode, true, modeAccent);
        String modeText = stepUp
                ? "Повышение: " + low.name() + " -> " + high.name()
                : "Понижение: " + high.name() + " -> " + low.name();
        TextFitSC.drawCentered(g, font, modeText, x + MODE_BTN_X + MODE_BTN_W / 2, y + MODE_BTN_Y + 4, MODE_BTN_W - 6, 0xFFF2FAFF);

        // Row 1 Right: Circuit breaker toggle
        boolean brkOn = menu.isSyncedBreakerEnabled();
        boolean brkTripped = menu.isSyncedBreakerTripped();
        boolean hoverBrk = GuiBigSC.isOver(BRK_BTN_X, BRK_BTN_Y, BRK_BTN_W, BRK_BTN_H, rx, ry);
        int brkAccent = brkTripped ? 0xFFFF5544 : (brkOn ? 0xFF5AE66E : 0xFFC44C4C);
        drawFlatButton(g, x + BRK_BTN_X, y + BRK_BTN_Y, BRK_BTN_W, BRK_BTN_H, hoverBrk, brkOn, brkAccent);
        g.fill(x + BRK_BTN_X + 4, y + BRK_BTN_Y + 5, x + BRK_BTN_X + 8, y + BRK_BTN_Y + 11, brkAccent);
        TextFitSC.draw(
                g, font,
                brkOn ? "Защита: ВКЛ" : "Защита: ВЫКЛ",
                x + BRK_BTN_X + 11, y + BRK_BTN_Y + 4, BRK_BTN_W - 14,
                brkOn ? 0xFFDCFFE4 : 0xFFFFCCCC
        );

        // Row 2: Amperage limiter segmented buttons
        TextFitSC.draw(g, font, "Ток:", x + 130, y + AMP_ROW_Y + 4, 24, 0xFF9AC0D8);
        int curAmp = menu.getSyncedAmpLimit();
        for (int i = 0; i < 4; i++) {
            int bx = AMP_BTN_X0 + i * (AMP_BTN_W + AMP_BTN_GAP);
            boolean sel = (curAmp == i);
            boolean hov = GuiBigSC.isOver(bx, AMP_ROW_Y, AMP_BTN_W, AMP_BTN_H, rx, ry);
            int acc = sel ? (stepUp ? 0xFF56EEFF : 0xFFFFC448) : 0xFF3E5E74;
            drawFlatButton(g, x + bx, y + AMP_ROW_Y, AMP_BTN_W, AMP_BTN_H, hov, sel, acc);
            TextFitSC.drawCentered(
                    g, font, AMP_LABELS[i],
                    x + bx + AMP_BTN_W / 2, y + AMP_ROW_Y + 4, AMP_BTN_W - 4,
                    sel ? 0xFFFFFFFF : 0xFFA2BACB
            );
        }
    }

    // -------------------------------------------------------------------------
    // Center Column: Dual-Channel Voltage & Load Oscilloscope Graph
    // -------------------------------------------------------------------------

    private void renderOscilloscopeGraph(GuiGraphics g, int x, int y, int w, int h) {
        Tier inTier = menu.getSyncedInputTier();
        Tier outTier = menu.getSyncedOutputTier();
        int inCol = tierColor(inTier);
        int outCol = tierColor(outTier);

        long curIn = menu.getSyncedEuIn();
        long curOut = menu.getSyncedEuOut();

        // Compute dynamic scale peak
        long peak = Math.max(menu.getSyncedHighTier().getVoltage(), 32L);
        for (int i = 0; i < HISTORY_LEN; i++) {
            if (histIn[i] > peak) peak = histIn[i];
            if (histOut[i] > peak) peak = histOut[i];
        }
        final long maxVal = Math.max(1L, peak);

        int gx = x + 3;
        int gy = y + 14;
        int gw = w - 6;
        int gh = h - 17;

        g.drawManaged(() -> {
            g.fill(x, y, x + w, y + h, 0xFF28485E);
            g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, 0xFF050D14, 0xFF091520);

            // Graticule grid
            for (int r = 1; r <= 3; r++) {
                int ly = gy + (gh * r) / 4;
                g.fill(gx, ly, gx + gw, ly + 1, 0x264A7898);
            }
            for (int c = 1; c <= 5; c++) {
                int lx = gx + (gw * c) / 6;
                g.fill(lx, gy, lx + 1, gy + gh, 0x204A7898);
            }
            g.fill(gx, gy + gh - 1, gx + gw, gy + gh, 0xFF28485C);

            // Plot rolling dual-channel traces
            int inFill = (inCol & 0x00FFFFFF) | 0x28000000;
            int outFill = (outCol & 0x00FFFFFF) | 0x28000000;
            int prevX = -1, prevYIn = -1, prevYOut = -1;

            for (int i = 0; i < HISTORY_LEN; i++) {
                int idx = (histHead + i) % HISTORY_LEN;
                int px = gx + (i * (gw - 1)) / (HISTORY_LEN - 1);
                int pyIn = gy + gh - 2 - (int) Math.min(gh - 3, (histIn[idx] * (gh - 3)) / maxVal);
                int pyOut = gy + gh - 2 - (int) Math.min(gh - 3, (histOut[idx] * (gh - 3)) / maxVal);

                int nextX = i < HISTORY_LEN - 1
                        ? gx + ((i + 1) * (gw - 1)) / (HISTORY_LEN - 1)
                        : gx + gw;
                if (histIn[idx] > 0L) {
                    g.fill(px, pyIn, Math.max(px + 1, nextX), gy + gh - 1, inFill);
                }
                if (histOut[idx] > 0L) {
                    g.fill(px, pyOut, Math.max(px + 1, nextX), gy + gh - 1, outFill);
                }

                if (prevX >= 0) {
                    drawSteppedSegment(g, prevX, prevYIn, px, pyIn, inCol);
                    drawSteppedSegment(g, prevX, prevYOut, px, pyOut, outCol);
                }
                prevX = px;
                prevYIn = pyIn;
                prevYOut = pyOut;
            }
        });

        // Legend header inside oscilloscope
        g.fill(x + 4, y + 4, x + 8, y + 8, inCol);
        TextFitSC.draw(g, font, "Вх: " + fmtCompact(curIn) + " EU/t", x + 11, y + 2, 76, inCol);
        g.fill(x + 95, y + 4, x + 99, y + 8, outCol);
        TextFitSC.draw(g, font, "Вых: " + fmtCompact(curOut) + " EU/t", x + 102, y + 2, 80, outCol);
        TextFitSC.draw(g, font, fmtCompact(maxVal), gx + 2, gy + 1, 36, 0xFF4D728A);
    }

    private static void drawSteppedSegment(GuiGraphics g, int x0, int y0, int x1, int y1, int col) {
        int xm = (x0 + x1) / 2;
        g.fill(x0, y0, Math.max(x0 + 1, xm), y0 + 1, col);
        int yMin = Math.min(y0, y1);
        int yMax = Math.max(y0, y1);
        g.fill(xm, yMin, xm + 1, yMax + 1, col);
        g.fill(xm, y1, Math.max(xm + 1, x1 + 1), y1 + 1, col);
    }

    // -------------------------------------------------------------------------
    // Right Pillar OFF Overlay
    // -------------------------------------------------------------------------

    private void drawTallGaugeOffOverlay(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0x990B121A);
        Component txt = Component.literal("OFF");
        float scale = Math.min(0.85F, (w - 4.0F) / Math.max(1, font.width(txt)));
        g.pose().pushPose();
        try {
            g.pose().translate(x + w * 0.5F, y + h * 0.5F, 0.0F);
            g.pose().scale(scale, scale, 1.0F);
            int col = menu.isSyncedBreakerTripped() || powerView.isLineTooStrong() ? 0xFFE63C3C : 0xFFB0BDC7;
            g.drawString(font, txt, -font.width(txt) / 2, -font.lineHeight / 2, col, false);
        } finally {
            g.pose().popPose();
        }
    }

    // -------------------------------------------------------------------------
    // Input Handling (3D Rotation + Direct Face Click + Controls + Power)
    // -------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Right power & redstone buttons (canonical GuiPowerSC)
        if (powerWidget.mouseClicked(
                mouseX, mouseY, button,
                leftPos + PILLAR_DX, topPos,
                menu.containerId, menu.getMenuBlockPos()
        )) {
            return true;
        }

        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;

        // 3D Transformer Cube viewport
        if (GuiBigSC.isOver(VP_X, VP_Y, VP_W, VP_H, rx, ry)) {
            if (button == 1) {
                cubeYaw = DEF_YAW;
                cubePitch = DEF_PITCH;
                return true;
            }
            if (button == 0) {
                draggingCube = true;
                pressX = mouseX;
                pressY = mouseY;
                draggedBeyondClick = false;
                return true;
            }
        }

        if (button == 0) {
            // Reset sides button
            if (GuiBigSC.isOver(RESET_X, RESET_Y, RESET_W, RESET_H, rx, ry)) {
                sendBtn(TransformerMenu.BTN_RESET_SIDES, 0);
                return true;
            }
            // Step-down / Step-up mode toggle
            if (GuiBigSC.isOver(MODE_BTN_X, MODE_BTN_Y, MODE_BTN_W, MODE_BTN_H, rx, ry)) {
                sendBtn(TransformerMenu.BTN_TOGGLE_MODE, 0);
                return true;
            }
            // Circuit breaker toggle
            if (GuiBigSC.isOver(BRK_BTN_X, BRK_BTN_Y, BRK_BTN_W, BRK_BTN_H, rx, ry)) {
                sendBtn(TransformerMenu.BTN_TOGGLE_BREAKER, 0);
                return true;
            }
            // Amperage limiter segmented buttons
            for (int i = 0; i < 4; i++) {
                int bx = AMP_BTN_X0 + i * (AMP_BTN_W + AMP_BTN_GAP);
                if (GuiBigSC.isOver(bx, AMP_ROW_Y, AMP_BTN_W, AMP_BTN_H, rx, ry)) {
                    sendBtn(TransformerMenu.BTN_SET_AMP, i);
                    return true;
                }
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (draggingCube && button == 0) {
            if (!draggedBeyondClick) {
                double dx = mouseX - pressX;
                double dy = mouseY - pressY;
                if (dx * dx + dy * dy >= 16.0D) {
                    draggedBeyondClick = true;
                }
            }
            if (draggedBeyondClick) {
                cubeYaw = (cubeYaw + (float) dragX * 2.2F) % 360.0F;
                cubePitch = Math.clamp(cubePitch + (float) dragY * 1.8F, -80.0F, 80.0F);
            }
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (draggingCube && button == 0) {
            draggingCube = false;
            if (!draggedBeyondClick) {
                Direction clickedFace = pickCubeFace(
                        leftPos + VP_X, topPos + VP_Y, VP_W, VP_H, mouseX, mouseY
                );
                if (clickedFace != null) {
                    lastInspectedFace = clickedFace;
                    sendBtn(TransformerMenu.BTN_CYCLE_SIDE, clickedFace.ordinal());
                }
            }
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    private void sendBtn(int buttonId, int arg) {
        SCNetwork.sendButtonClick(menu.containerId, menu.getMenuBlockPos(), buttonId, arg);
    }

    // -------------------------------------------------------------------------
    // Tooltips
    // -------------------------------------------------------------------------

    private void renderCustomTooltips(GuiGraphics g, int mouseX, int mouseY) {
        double rx = mouseX - leftPos;
        double ry = mouseY - topPos;

        // Canonical Power & Redstone tooltips
        List<Component> powerTip = powerWidget.tooltip(rx - PILLAR_DX, ry);
        if (!powerTip.isEmpty()) {
            g.renderComponentTooltip(font, powerTip, mouseX, mouseY);
            return;
        }

        // Tall Energy Gauge tooltip
        if (GuiBigSC.isOver(PILLAR_X, GAUGE_Y, SCMenuLayout.GAUGE_W, GAUGE_H, rx, ry)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Буфер трансформатора").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal(
                    fmtCompact(menu.getSyncedEnergy()) + " / " + fmtCompact(menu.getSyncedMaxEnergy()) + " EU"
            ).withStyle(ChatFormatting.WHITE));
            lines.add(Component.literal("Вход: " + fmtCompact(menu.getSyncedEuIn()) + " EU/t").withStyle(ChatFormatting.GREEN));
            lines.add(Component.literal("Выход: " + fmtCompact(menu.getSyncedEuOut()) + " EU/t").withStyle(ChatFormatting.AQUA));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        // Circuit Breaker tooltip
        if (GuiBigSC.isOver(BRK_BTN_X, BRK_BTN_Y, BRK_BTN_W, BRK_BTN_H, rx, ry)) {
            List<Component> lines = new ArrayList<>();
            lines.add(Component.literal("Автомат защиты от перенапряжения").withStyle(ChatFormatting.GOLD));
            lines.add(Component.literal(
                    menu.isSyncedBreakerEnabled()
                            ? "ВКЛ: при превышении напряжения мгновенно отключает питание вместо взрыва."
                            : "ВЫКЛ: при превышении напряжения трансформатор взорвётся!"
            ).withStyle(menu.isSyncedBreakerEnabled() ? ChatFormatting.GREEN : ChatFormatting.RED));
            if (menu.isSyncedBreakerTripped()) {
                lines.add(Component.literal("Сработал автомат! Устраните перенапряжение и нажмите ВКЛ.").withStyle(ChatFormatting.YELLOW));
            }
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
            return;
        }

        // Amperage buttons tooltip
        for (int i = 0; i < 4; i++) {
            int bx = AMP_BTN_X0 + i * (AMP_BTN_W + AMP_BTN_GAP);
            if (GuiBigSC.isOver(bx, AMP_ROW_Y, AMP_BTN_W, AMP_BTN_H, rx, ry)) {
                int outV = menu.getSyncedOutputTier().getVoltage();
                int a = switch (i) {
                    case 0 -> 1;
                    case 1 -> 2;
                    case 2 -> menu.isSyncedStepUp() ? 1 : 4;
                    default -> menu.isSyncedStepUp() ? 4 : 8;
                };
                g.renderComponentTooltip(font, List.of(
                        Component.literal("Ограничитель ампеража: " + AMP_LABELS[i]).withStyle(ChatFormatting.GOLD),
                        Component.literal("Выдача до " + a + "x" + fmtCompact(outV) + " = " + fmtCompact((long) a * outV) + " EU/t")
                                .withStyle(ChatFormatting.AQUA),
                        Component.literal("Защищает тонкие кабели от перегрузки по току.").withStyle(ChatFormatting.GRAY)
                ), mouseX, mouseY);
                return;
            }
        }

        // 3D Face hover tooltip
        if (hoveredFace != null) {
            int role = menu.getSyncedSideRole(hoveredFace);
            String roleStr = role == BlockEntityTransformerSC.ROLE_HIGH ? "Высокое (3 точки)"
                    : (role == BlockEntityTransformerSC.ROLE_LOW ? "Низкое (1 точка)" : "Отключена (заглушка)");
            g.renderComponentTooltip(font, List.of(
                    Component.literal("Грань: " + dirRu(hoveredFace)).withStyle(ChatFormatting.AQUA),
                    Component.literal("Роль: " + roleStr).withStyle(ChatFormatting.WHITE),
                    Component.literal("ЛКМ — переключить роль грани").withStyle(ChatFormatting.GREEN),
                    Component.literal("ЛКМ + тянуть — вращать | ПКМ — сброс вида").withStyle(ChatFormatting.DARK_GRAY)
            ), mouseX, mouseY);
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private int effectiveAmpsUi() {
        return switch (menu.getSyncedAmpLimit()) {
            case BlockEntityTransformerSC.AMP_1 -> 1;
            case BlockEntityTransformerSC.AMP_2 -> 2;
            case BlockEntityTransformerSC.AMP_4 -> menu.isSyncedStepUp() ? 1 : 4;
            case BlockEntityTransformerSC.AMP_MAX -> menu.isSyncedStepUp() ? 4 : 8;
            default -> 4;
        };
    }

    private static void drawFlatButton(
            GuiGraphics g, int x, int y, int w, int h,
            boolean hover, boolean active, int accent
    ) {
        int border = hover ? 0xFF7AD8F5 : (active ? accent : 0xFF284054);
        int top = active ? darken(accent, 0.36F) : (hover ? 0xFF20384A : 0xFF142432);
        int bot = active ? darken(accent, 0.22F) : (hover ? 0xFF152736 : 0xFF0D1924);
        g.fill(x, y, x + w, y + h, border);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, top, bot);
    }

    private static int tierColor(Tier tier) {
        int ord = tier.ordinal();
        return ord >= 0 && ord < TIER_COLORS.length ? TIER_COLORS[ord] : 0xFF7AD8F5;
    }

    private static int darken(int argb, float factor) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.clamp(Math.round(((argb >>> 16) & 0xFF) * factor), 0, 255);
        int gr = Math.clamp(Math.round(((argb >>> 8) & 0xFF) * factor), 0, 255);
        int b = Math.clamp(Math.round((argb & 0xFF) * factor), 0, 255);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static int scaleColor(int argb, float factor) {
        return darken(argb, factor);
    }

    private static int brighten(int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.min(255, ((argb >>> 16) & 0xFF) + 55);
        int gr = Math.min(255, ((argb >>> 8) & 0xFF) + 55);
        int b = Math.min(255, (argb & 0xFF) + 55);
        return (a << 24) | (r << 16) | (gr << 8) | b;
    }

    private static String dirRu(Direction d) {
        return switch (d) {
            case DOWN -> "Низ (Y-)";
            case UP -> "Верх (Y+)";
            case NORTH -> "Север (Z-)";
            case SOUTH -> "Юг (Z+)";
            case WEST -> "Запад (X-)";
            case EAST -> "Восток (X+)";
        };
    }

    private static String fmtCompact(long v) {
        if (v >= 1_000_000L) {
            return String.format(java.util.Locale.ROOT, "%.1fM", v / 1_000_000.0);
        }
        if (v >= 10_000L) {
            return String.format(java.util.Locale.ROOT, "%.1fk", v / 1_000.0);
        }
        return Long.toString(v);
    }
}
