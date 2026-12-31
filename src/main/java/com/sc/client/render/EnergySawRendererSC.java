package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.SawType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.item.PoweredMiningToolsSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.item.ToolModulesSC;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Procedural 3D BEWLR for Silicon Age Energy Saws (Variant D - Bio-Conduit Hybrid Chainsaws):
 * Designed 1-to-1 with Bio-Conduit Ultra-Craft A2+ armor:
 * - NANO (T1): chamfered dark CARBON_TECH body, VENT_GRILLE, clamped cyan fiber-optic buses,
 *   side holo gauge, front crossbar guard, guide bar with 22 animated glowing cyan chain teeth.
 * - QUANTUM (T2): pearl TITANIUM_PANEL + royal GOLD wrap-around guard & brackets, stacked sky-blue
 *   reactor cells + cooling fins, gold-bracketed conduits, 22 animated sky-blue plasma teeth.
 * - EXO (T3): dark INDIGO_CIRCUIT + GOLD filigree (NO green), dual-rail violet-magenta + parallel
 *   cyan micro-traces, twin angled gold-violet micro-winglets, 22 animated violet-magenta teeth.
 * - SINGULAR (T4): cracked OBSIDIAN_CRACK + CRYSTAL body (all 14 SingularSchemes) with branching
 *   purple void-plasma arteries, mini 24-seg halo ring & black-hole core, 18 levitating jagged
 *   crystal teeth orbiting detached around the bar + crackling void lightning arcs.
 *
 * Strict sequential 4-pass rendering (SOLID -> GLOW -> GLINT -> TRANS): Sodium/Iris/EMI safe.
 * Pure PoseStack + VertexConsumer rendering, zero per-frame heap allocations.
 */
public final class EnergySawRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergySawRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final ResourceLocation ARMOR_ATLAS_TEX = SiliconAgeMod.id("textures/misc/armor_3d_atlas.png");
    private static final long START_MS = Util.getMillis();

    private static final int[] SIDES = {-1, 1};
    private static final ThreadLocal<float[]> ROUTE6 = ThreadLocal.withInitial(() -> new float[6]);
    private static final ThreadLocal<float[]> ROUTE8 = ThreadLocal.withInitial(() -> new float[8]);

    private static float[] pts(float x0, float y0, float x1, float y1, float x2, float y2) {
        float[] a = ROUTE6.get();
        a[0] = x0; a[1] = y0; a[2] = x1; a[3] = y1; a[4] = x2; a[5] = y2;
        return a;
    }

    private static float[] pts(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        float[] a = ROUTE8.get();
        a[0] = x0; a[1] = y0; a[2] = x1; a[3] = y1; a[4] = x2; a[5] = y2; a[6] = x3; a[7] = y3;
        return a;
    }

    // Tier 1: Nano
    private static final int NANO_DARK = 0x141920;
    private static final int NANO_BODY = 0x28303B;
    private static final int NANO_TRIM = 0x3E4959;
    private static final int NANO_EDGE = 0x6C7E96;
    private static final int NANO_GLOW = 0x00E5FF;

    // Tier 2: Quantum
    private static final int Q_DARK = 0x7E8FA6;
    private static final int Q_BODY = 0xE6EDF6;
    private static final int Q_HIGH = 0xF5F8FC;
    private static final int Q_GOLD_D = 0xA87C18;
    private static final int Q_GOLD = 0xE8BC3E;
    private static final int Q_GOLD_L = 0xFCE07E;
    private static final int Q_GLOW = 0x40C4FF;

    // Tier 3: Exo (deep indigo + gold + violet-magenta & cyan-lavender; NO green)
    private static final int EXO_DARK = 0x151123;
    private static final int EXO_BODY = 0x28213D;
    private static final int EXO_LIGHT = 0x3F345E;
    private static final int EXO_GOLD_D = 0xA87E1E;
    private static final int EXO_GOLD = 0xE8BF48;
    private static final int EXO_GOLD_L = 0xFBE07C;

    // Tier 4: Singular (obsidian void + scheme-tinted plasma)
    private static final int SING_HORIZON = 0x020106;
    private static final int SING_DARK = 0x090611;
    private static final int SING_BODY = 0x151023;
    private static final int SING_EDGE = 0x2E214A;
    private static final int SING_HIGH = 0x624494;

    private static final int WARN_RED = 0xFF2828;
    private static final int HEAT_ORANGE = 0xFF4A14;

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    private enum Tile {
        CARBON(0, 0),
        TITANIUM(1, 0),
        INDIGO(2, 0),
        OBSIDIAN(3, 0),
        GOLD(0, 1),
        RIBBED(1, 1),
        CRYSTAL(2, 1),
        CLEAN(3, 1),
        CARBON_TECH(0, 2),
        TITANIUM_PANEL(1, 2),
        INDIGO_CIRCUIT(2, 2),
        OBSIDIAN_CRACK(3, 2),
        VENT_GRILLE(0, 3);

        final float u0, v0, u1, v1;

        Tile(int col, int row) {
            this.u0 = (col * 64.0F + 1.0F) / 256.0F;
            this.v0 = (row * 64.0F + 1.0F) / 256.0F;
            this.u1 = ((col + 1) * 64.0F - 1.0F) / 256.0F;
            this.v1 = ((row + 1) * 64.0F - 1.0F) / 256.0F;
        }
    }

    private EnergySawRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergySawRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergySawRendererSC();
        }
        return instance;
    }

    private static double fpLastTime = -1.0D;
    private static double fpChainPhase = 0.0D;

    private static double animTimeSec() {
        return (Util.getMillis() - START_MS) * 0.001D;
    }

    /** Direct render entry for FirstPersonWeaponHandSC (no applyPose transform). */
    public static void renderDirect(
            ItemStack stack, float spinBoost, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemSawSC saw)) return;
        double time = animTimeSec();
        renderInternal(stack, saw, false, true, spinBoost, true, poseStack, buffer, time, packedLight, packedOverlay);
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext ctx,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemSawSC saw)) return;
        boolean showcase = ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIXED
                || ctx == ItemDisplayContext.GROUND;
        boolean directGlint = ctx == ItemDisplayContext.GUI || ctx.firstPerson();
        double time = animTimeSec();

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, saw.getSawType());
            renderInternal(stack, saw, showcase, false, 1.0F, directGlint, poseStack, buffer, time, packedLight, packedOverlay);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderInternal(
            ItemStack stack, ItemSawSC saw, boolean showcase, boolean fpDirect, float spinBoost, boolean directGlint,
            PoseStack ps, MultiBufferSource buffer, double time, int light, int overlay
    ) {
        SawType type = saw.getSawType();
        SingularScheme scheme = PoweredMiningToolsSC.getScheme(stack);
        boolean hasEu = saw.getEnergy(stack) > 0L;
        boolean jammed = PoweredMiningToolsSC.isJammed(stack);
        int heatPct = PoweredMiningToolsSC.getHeatPercent(stack);
        boolean overheated = PoweredMiningToolsSC.isOverheated(stack);
        boolean laserActive = ToolModulesSC.isChipActive(stack, ToolChipKind.SAW_LASER);

        int glowRgb = baseGlowRgb(type, scheme, time);
        int accentRgb = baseAccentRgb(type, scheme, glowRgb, time);
        int glowLight = LightTexture.FULL_BRIGHT;
        boolean fullBright = true;

        if (!showcase) {
            if (jammed) {
                long tickBucket = (long) Math.floor(time * 20.0D);
                int n = (int) (Math.abs(tickBucket * 7919L + System.identityHashCode(stack) * 17L) % 19L);
                if (n == 0 || n == 6) {
                    glowRgb = 0x6ED6FF;
                    accentRgb = 0x6ED6FF;
                } else {
                    glowRgb = 0x26323D;
                    accentRgb = 0x26323D;
                    glowLight = light;
                    fullBright = false;
                }
            } else if (!hasEu) {
                float pulse = 0.35F + 0.65F * (0.5F + 0.5F * (float) Math.sin(time * 3.8D));
                glowRgb = mix(0x3A0909, WARN_RED, pulse);
                accentRgb = glowRgb;
                fullBright = false;
            } else if (overheated || heatPct >= 70) {
                float t = overheated ? 1.0F : Math.clamp((heatPct - 70) / 30.0F, 0.0F, 1.0F);
                float pulse = 0.55F + 0.45F * (0.5F + 0.5F * (float) Math.sin(time * 8.5D));
                glowRgb = mix(glowRgb, mix(HEAT_ORANGE, WARN_RED, pulse), 0.55F + 0.45F * t);
                accentRgb = glowRgb;
            }
        }
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.78F);
        float chainPhase;
        if (fpDirect && !showcase) {
            double dt = fpLastTime < 0.0D ? 0.0D : Math.clamp(time - fpLastTime, 0.0D, 0.1D);
            fpLastTime = time;
            fpChainPhase = (fpChainPhase + dt * (fullBright ? 1.15D : 0.12D) * spinBoost) % 1.0D;
            chainPhase = (float) fpChainPhase;
        } else {
            chainPhase = (float) ((time * (fullBright ? 1.15D : 0.12D)) % 1.0D);
        }
        boolean showLaser = laserActive && (showcase || (fullBright && !overheated && !jammed && hasEu));

        VertexConsumer solidVc = buffer.getBuffer(RenderType.entitySolid(ARMOR_ATLAS_TEX));
        renderTier(type, Pass.SOLID, solidVc, ps, chainPhase, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);

        VertexConsumer glowVc = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        renderTier(type, Pass.GLOW, glowVc, ps, chainPhase, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);

        if (stack.hasFoil()) {
            RenderType glintRt = directGlint ? RenderType.entityGlintDirect() : RenderType.entityGlint();
            VertexConsumer glintVc = buffer.getBuffer(glintRt);
            renderTier(type, Pass.SOLID, glintVc, ps, chainPhase, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);
        }

        if (fullBright) {
            VertexConsumer transVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false));
            renderTier(type, Pass.TRANS, transVc, ps, chainPhase, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, true);
        }
    }

    private static void renderTier(
            SawType type, Pass pass, VertexConsumer vc, PoseStack ps,
            float chainPhase, boolean laser, int gRgb, int aRgb, int cRgb,
            double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        switch (type) {
            case NANO -> renderNano(pass, vc, ps, chainPhase, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay, fullBright);
            case QUANTUM -> renderQuantum(pass, vc, ps, chainPhase, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay, fullBright);
            case EXO -> renderExo(pass, vc, ps, chainPhase, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay, fullBright);
            case SINGULAR -> renderSingular(pass, vc, ps, chainPhase, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay, fullBright);
        }
    }

    private static int baseGlowRgb(SawType type, SingularScheme scheme, double time) {
        return switch (type) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> {
                float phase = (float) ((time * 0.55D) % 3.0D);
                int violet = 0xB24BF3, magenta = 0xEC48D8, amethyst = 0x9B5CFF;
                if (phase < 1.0F) yield mix(violet, magenta, phase);
                if (phase < 2.0F) yield mix(magenta, amethyst, phase - 1.0F);
                yield mix(amethyst, violet, phase - 2.0F);
            }
            case SINGULAR -> {
                int base = scheme.swatchArgb() & 0xFFFFFF;
                float wave = 0.5F + 0.5F * (float) Math.sin(time * 2.4D);
                yield mix(base, mix(base, 0xF570FF, 0.34F), wave);
            }
        };
    }

    private static int baseAccentRgb(SawType type, SingularScheme scheme, int glowRgb, double time) {
        return switch (type) {
            case NANO, QUANTUM -> mix(glowRgb, 0xFFFFFF, 0.35F);
            case EXO -> mix(0x4CD6FF, 0x8A7BFF, 0.5F + 0.5F * (float) Math.sin(time * 0.90D));
            case SINGULAR -> scheme == SingularScheme.A
                    ? mix(glowRgb, 0xF570FF, 0.32F)
                    : mix(glowRgb, 0xFFFFFF, 0.35F);
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, SawType type) {
        float tierScale = 1.0F + type.ordinal() * 0.025F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                ps.translate(0.54F, 0.38F, 0.24F);
                ps.mulPose(Axis.XP.rotationDegrees(-62.0F));
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.scale(0.030F, 0.030F, 0.030F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.46F, 0.38F, 0.24F);
                ps.mulPose(Axis.XP.rotationDegrees(-62.0F));
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.scale(0.030F, 0.030F, 0.030F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.48F, 0.46F);
                ps.mulPose(Axis.XP.rotationDegrees(-82.0F));
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                float s = 0.034F * tierScale;
                ps.scale(s, s, s);
                ps.translate(0.0F, 8.2F, 0.0F);
            }
            case GUI -> {
                ps.translate(0.39F, 0.40F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-42.0F));
                ps.mulPose(Axis.YP.rotationDegrees(22.0F));
                ps.mulPose(Axis.XP.rotationDegrees(10.0F));
                float s = 0.0272F * (1.0F - type.ordinal() * 0.02F);
                ps.scale(s, s, s);
                ps.translate(0.0F, -4.6F, 0.0F);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.32F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-35.0F));
                ps.scale(0.028F, 0.028F, 0.028F);
                ps.translate(0.0F, -4.0F, 0.0F);
            }
            case FIXED -> {
                ps.translate(0.40F, 0.40F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-42.0F));
                ps.scale(0.026F, 0.026F, 0.026F);
                ps.translate(0.0F, -4.5F, 0.0F);
            }
            default -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.scale(0.030F, 0.030F, 0.030F);
            }
        }
    }

    // ==================== TIER 1: NANO (Bio-Conduit Carbon Fiber Chainsaw) ====================

    private static void renderNano(
            Pass pass, VertexConsumer vc, PoseStack ps, float chainPhase, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        PoseStack.Pose p = ps.last();
        drawRearHandle(pass, vc, p, NANO_DARK, NANO_TRIM, Tile.RIBBED, Tile.CARBON_TECH, light, overlay);
        drawCrossbarGuard(pass, vc, p, NANO_TRIM, Tile.CARBON_TECH, light, overlay);

        // Chamfered dark carbon motor chassis + side vents
        bevelBoxFront(pass, vc, p, -3.25F, -7.25F, -2.55F, 3.25F, 2.25F, 2.55F, 0.42F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
        for (int sz : SIDES) {
            // Vent grille + glowing holo status gauge
            box(pass, vc, p, -2.45F, -5.85F, sz * 2.50F, 2.45F, -3.65F, sz * 2.86F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
            boxGlow(pass, vc, p, -1.85F, -2.55F, sz * 2.66F, 0.95F, -0.55F, sz * 2.90F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, -1.55F, -2.20F, sz * 2.74F, 0.65F, -1.55F, sz * 2.96F, cRgb, gLight, overlay);
            // Clamped fiber-optic power bus routing core -> saw bar
            clampedConduitZ(pass, vc, p, pts(1.45F, -2.25F, 2.05F, -0.45F, 1.35F, 2.35F),
                    sz * 2.72F, sz, 0.22F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.12F, fullBright, light, gLight, overlay, false);
            clampedConduitZ(pass, vc, p, pts(-2.15F, -2.95F, -1.55F, 0.15F, -1.15F, 2.35F),
                    sz * 2.72F, sz, 0.19F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.48F, fullBright, light, gLight, overlay, false);
        }

        // Matte carbon guide bar + central glowing cyan rail + 22 animated chain teeth
        drawGuideBar(pass, vc, ps, 2.15F, 21.8F, 2.10F, 0.90F, NANO_BODY, NANO_TRIM, Tile.CARBON_TECH, gRgb, cRgb, light, gLight, overlay, false);
        drawRunningChainTeeth(pass, vc, p, 2.40F, 21.4F, 2.30F, 22, chainPhase, 0.62F, 0.56F, 0.62F, gRgb, cRgb, gLight, overlay, false);
        drawLaserTip(pass, vc, p, 22.8F, laser, gRgb, cRgb, gLight, overlay);
    }

    // ==================== TIER 2: QUANTUM (Titanium & Gold Bio-Conduit Chainsaw) ====================

    private static void renderQuantum(
            Pass pass, VertexConsumer vc, PoseStack ps, float chainPhase, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        PoseStack.Pose p = ps.last();
        drawRearHandle(pass, vc, p, Q_BODY, Q_GOLD, Tile.TITANIUM_PANEL, Tile.GOLD, light, overlay);
        drawCrossbarGuard(pass, vc, p, Q_GOLD, Tile.GOLD, light, overlay);

        // Chamfered pearl titanium chassis + gold edge brackets
        bevelBoxFront(pass, vc, p, -3.35F, -7.25F, -2.65F, 3.35F, 2.25F, 2.65F, 0.46F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
        box(pass, vc, p, -3.60F, 1.35F, -2.85F, 3.60F, 2.45F, 2.85F, Q_GOLD, Tile.GOLD, light, overlay);
        // Stacked dorsal sky-blue reactor cells
        for (int i = 0; i < 4; i++) {
            float cy = -5.85F + i * 1.45F;
            boxGlow(pass, vc, p, -3.72F, cy, -1.05F, -3.28F, cy + 0.92F, 1.05F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, -3.82F, cy + 0.22F, -0.52F, -3.36F, cy + 0.70F, 0.52F, cRgb, gLight, overlay);
        }
        for (int sz : SIDES) {
            // Side cooling fins + vertical glowing reactor bar
            box(pass, vc, p, -2.65F, -6.15F, sz * 2.62F, 2.65F, -3.35F, sz * 2.95F, Q_DARK, Tile.VENT_GRILLE, light, overlay);
            boxGlow(pass, vc, p, -0.65F, -2.85F, sz * 2.75F, 0.65F, 0.85F, sz * 3.02F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, -0.28F, -2.45F, sz * 2.84F, 0.28F, 0.45F, sz * 3.08F, cRgb, gLight, overlay);
            // Gold-bracketed conduits feeding the bar
            clampedConduitZ(pass, vc, p, pts(0.85F, -2.25F, 1.95F, -0.65F, 1.35F, 2.35F),
                    sz * 2.82F, sz, 0.24F, Q_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.22F, fullBright, light, gLight, overlay, false);
            clampedConduitZ(pass, vc, p, pts(-0.85F, -2.25F, -1.95F, -0.65F, -1.35F, 2.35F),
                    sz * 2.82F, sz, 0.24F, Q_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.58F, fullBright, light, gLight, overlay, false);
        }

        // White-and-gold guide bar + radiant sky-blue plasma spine + 22 plasma teeth
        drawGuideBar(pass, vc, ps, 2.15F, 22.0F, 2.18F, 0.94F, Q_HIGH, Q_GOLD, Tile.TITANIUM_PANEL, gRgb, cRgb, light, gLight, overlay, false);
        box(pass, vc, p, -0.92F, 20.65F, -1.04F, 0.92F, 21.85F, 1.04F, Q_GOLD_L, Tile.GOLD, light, overlay);
        drawRunningChainTeeth(pass, vc, p, 2.40F, 21.6F, 2.36F, 22, chainPhase, 0.65F, 0.58F, 0.64F, gRgb, cRgb, gLight, overlay, false);
        drawLaserTip(pass, vc, p, 23.0F, laser, gRgb, cRgb, gLight, overlay);
    }

    // ==================== TIER 3: EXO (Indigo-Gold Bio-Conduit Chainsaw + Winglets, NO green!) ====================

    private static void renderExo(
            Pass pass, VertexConsumer vc, PoseStack ps, float chainPhase, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        PoseStack.Pose p = ps.last();
        drawRearHandle(pass, vc, p, EXO_BODY, EXO_GOLD, Tile.INDIGO_CIRCUIT, Tile.GOLD, light, overlay);
        drawCrossbarGuard(pass, vc, p, EXO_GOLD, Tile.GOLD, light, overlay);

        // Chamfered indigo-slate & gold filigree motor body
        bevelBoxFront(pass, vc, p, -3.40F, -7.30F, -2.70F, 3.40F, 2.30F, 2.70F, 0.48F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
        box(pass, vc, p, -3.65F, 1.35F, -2.90F, 3.65F, 2.45F, 2.90F, EXO_GOLD, Tile.GOLD, light, overlay);
        box(pass, vc, p, -3.60F, -7.50F, -2.85F, 3.60F, -6.55F, 2.85F, EXO_GOLD_D, Tile.GOLD, light, overlay);

        // Twin angled gold-and-violet micro-winglets (iconic Variant D Exo detail!)
        for (int sz : SIDES) {
            strut(pass, vc, p, -2.95F, -3.25F, sz * 2.55F, -6.15F, -0.65F, sz * 3.15F, 0.48F, 0.30F, EXO_GOLD, Tile.GOLD, light, overlay);
            strutGlow(pass, vc, p, -3.25F, -2.95F, sz * 2.66F, -5.85F, -0.95F, sz * 3.22F, 0.22F, 0.34F, gRgb, gLight, overlay);
            strut(pass, vc, p, -3.05F, -5.05F, sz * 2.55F, -5.55F, -3.25F, sz * 3.05F, 0.40F, 0.26F, EXO_GOLD_D, Tile.GOLD, light, overlay);
            strutGlow(pass, vc, p, -3.35F, -4.85F, sz * 2.66F, -5.35F, -3.55F, sz * 3.12F, 0.18F, 0.30F, aRgb, gLight, overlay);

            // Dual-rail violet-magenta + parallel cyan circuit conduits with gold clamps
            clampedConduitZ(pass, vc, p, pts(1.35F, -6.20F, 2.25F, -2.15F, 1.45F, 2.40F),
                    sz * 2.86F, sz, 0.24F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.15F, fullBright, light, gLight, overlay, true);
            clampedConduitZ(pass, vc, p, pts(-1.25F, -6.20F, -2.15F, -2.15F, -1.45F, 2.40F),
                    sz * 2.86F, sz, 0.24F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.55F, fullBright, light, gLight, overlay, true);
        }

        // Dark indigo-gold guide bar with blazing violet-magenta spine + parallel cyan micro-rails
        drawGuideBar(pass, vc, ps, 2.15F, 22.2F, 2.22F, 0.96F, EXO_BODY, EXO_GOLD, Tile.INDIGO_CIRCUIT, gRgb, cRgb, light, gLight, overlay, true);
        for (int sz : SIDES) {
            boxGlow(pass, vc, p, -1.45F, 3.05F, sz * 0.98F, -1.18F, 20.6F, sz * 1.08F, aRgb, gLight, overlay);
            boxGlow(pass, vc, p, 1.18F, 3.05F, sz * 0.98F, 1.45F, 20.6F, sz * 1.08F, aRgb, gLight, overlay);
        }
        drawRunningChainTeeth(pass, vc, p, 2.40F, 21.8F, 2.42F, 22, chainPhase, 0.68F, 0.60F, 0.68F, gRgb, cRgb, gLight, overlay, false);
        drawLaserTip(pass, vc, p, 23.2F, laser, gRgb, cRgb, gLight, overlay);
    }

    // ==================== TIER 4: SINGULAR (Obsidian Bio-Conduit Void Chainsaw) ====================

    private static void renderSingular(
            Pass pass, VertexConsumer vc, PoseStack ps, float chainPhase, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        PoseStack.Pose p = ps.last();
        drawRearHandle(pass, vc, p, SING_DARK, SING_EDGE, Tile.OBSIDIAN_CRACK, Tile.CRYSTAL, light, overlay);
        drawCrossbarGuard(pass, vc, p, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);

        // Cracked obsidian motor body covered in branching glowing purple void-plasma arteries
        bevelBoxFront(pass, vc, p, -3.45F, -7.35F, -2.75F, 3.45F, 2.35F, 2.75F, 0.50F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
        for (int sz : SIDES) {
            plasmaArteryZ(pass, vc, p, pts(0.0F, -3.15F, -1.55F, -1.85F, -2.45F, 0.15F, -1.45F, 2.35F),
                    sz * 2.86F, sz, 0.25F, 0.11F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.12F, fullBright, light, gLight, overlay);
            plasmaArteryZ(pass, vc, p, pts(0.25F, -3.25F, 1.75F, -1.35F, 2.55F, 0.65F, 1.45F, 2.35F),
                    sz * 2.86F, sz, 0.25F, 0.11F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.44F, fullBright, light, gLight, overlay);
            plasmaArteryZ(pass, vc, p, pts(-0.15F, -3.65F, 0.75F, -5.25F, -0.35F, -6.75F),
                    sz * 2.86F, sz, 0.22F, 0.09F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.72F, fullBright, light, gLight, overlay);
        }

        // Swirling mini black-hole core + 24-segment glowing halo ring proud of the -3.45F chassis
        ps.pushPose();
        try {
            ps.translate(-3.74F, -2.85F, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees(90.0F));
            ps.mulPose(Axis.ZP.rotationDegrees((float) ((time * 68.0D) % 360.0D)));
            PoseStack.Pose bp = ps.last();
            box(pass, vc, bp, -1.45F, -1.45F, -0.45F, 1.45F, 1.45F, 0.45F, SING_HORIZON, Tile.CLEAN, light, overlay);
            drawRing(pass, vc, bp, 2.15F, 0.34F, 0.20F, 24, gRgb, gLight, overlay, true, 0);
            drawRing(pass, vc, bp, 2.65F, 0.48F, 0.26F, 24, gRgb, 0, overlay, false, 130);
        } finally {
            ps.popPose();
        }
        // Secondary glowing mini gravity halo ring behind the rear housing
        ps.pushPose();
        try {
            ps.translate(0.0F, -2.65F, 3.15F);
            ps.mulPose(Axis.ZP.rotationDegrees((float) ((-time * 52.0D) % 360.0D)));
            drawRing(pass, vc, ps.last(), 3.25F, 0.28F, 0.16F, 24, aRgb, gLight, overlay, true, 0);
            drawRing(pass, vc, ps.last(), 3.55F, 0.44F, 0.24F, 24, gRgb, 0, overlay, false, 115);
        } finally {
            ps.popPose();
        }

        // Cracked obsidian guide bar pulsing with void fissures
        drawGuideBar(pass, vc, ps, 2.15F, 22.4F, 2.24F, 0.96F, SING_DARK, SING_HIGH, Tile.OBSIDIAN_CRACK, gRgb, cRgb, light, gLight, overlay, false);
        for (int sz : SIDES) {
            plasmaArteryZ(pass, vc, p, pts(0.0F, 3.10F, -0.95F, 8.20F, 0.85F, 14.30F, -0.25F, 20.60F),
                    sz * 1.06F, sz, 0.22F, 0.10F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.25F, fullBright, light, gLight, overlay);
        }

        // 18 floating levitating jagged obsidian-purple crystal teeth orbiting detached around the bar!
        drawRunningChainTeeth(pass, vc, p, 2.60F, 21.8F, 3.05F, 18, chainPhase, 0.86F, 0.72F, 0.88F, gRgb, cRgb, gLight, overlay, true);

        // Floating side stabilizer crystal shards + crackling void arcs jumping to the bar
        for (int sx : SIDES) {
            float bob = (float) Math.sin(time * 3.1D + sx) * 0.45F;
            bevelBoxFront(pass, vc, p, sx * 4.25F, 8.5F + bob, -0.65F, sx * 5.25F, 11.4F + bob, 0.65F, 0.22F, SING_HIGH, Tile.CRYSTAL, light, overlay);
            boxGlow(pass, vc, p, sx * 4.55F, 9.1F + bob, -0.72F, sx * 4.95F, 10.8F + bob, 0.72F, gRgb, gLight, overlay);
            if (pass == Pass.GLOW && fullBright) {
                strutGlow(pass, vc, p, sx * 2.15F, 9.95F, 0.0F, sx * 4.35F, 9.95F + bob, 0.0F, 0.12F, 0.12F, cRgb, gLight, overlay);
            }
        }
        drawLaserTip(pass, vc, p, 23.8F, laser, gRgb, cRgb, gLight, overlay);
    }

    // ==================== SHARED CHAINSAW SUB-ASSEMBLIES ====================

    private static void drawRearHandle(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            int gripCol, int braceCol, Tile gripTile, Tile braceTile, int light, int overlay
    ) {
        // Rear D-loop trigger handle
        box(pass, vc, p, -1.35F, -13.2F, -1.55F, 1.35F, -11.55F, 1.55F, braceCol, braceTile, light, overlay);
        box(pass, vc, p, -1.15F, -11.65F, -1.45F, 1.15F, -7.25F, 1.45F, gripCol, gripTile, light, overlay);
        // Bottom loop guard rail
        box(pass, vc, p, -1.05F, -12.1F, -2.85F, 1.05F, -7.25F, -2.15F, braceCol, braceTile, light, overlay);
        box(pass, vc, p, -1.05F, -12.6F, -2.85F, 1.05F, -11.5F, -1.35F, braceCol, braceTile, light, overlay);
    }

    private static void drawCrossbarGuard(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            int guardCol, Tile guardTile, int light, int overlay
    ) {
        // Sleek wrap-around top/front knuckle crossbar handle (inset between side rails to prevent Z-fighting)
        box(pass, vc, p, -3.18F, 2.04F, -3.22F, 3.18F, 2.64F, -2.56F, guardCol, guardTile, light, overlay);
        for (int sx : SIDES) {
            box(pass, vc, p, sx * 3.18F, -0.85F, -3.25F, sx * 3.78F, 2.68F, 2.45F, guardCol, guardTile, light, overlay);
        }
        box(pass, vc, p, -3.18F, 2.04F, 1.96F, 3.18F, 2.64F, 2.42F, guardCol, guardTile, light, overlay);
    }

    private static void drawGuideBar(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float y0, float y1, float halfW, float halfZ,
            int bodyCol, int trimCol, Tile tile, int gRgb, int cRgb, int light, int gLight, int overlay, boolean dualRail
    ) {
        PoseStack.Pose p = ps.last();
        bevelBoxFront(pass, vc, p, -halfW, y0, -halfZ, halfW, y1, halfZ, 0.24F, bodyCol, tile, light, overlay);
        // Rounded armored nose sprocket cap
        box(pass, vc, p, -halfW * 0.78F, y1 - 0.15F, -halfZ * 0.92F, halfW * 0.78F, y1 + 1.15F, halfZ * 0.92F, trimCol, tile, light, overlay);
        boxGlow(pass, vc, p, -halfW * 0.42F, y1 + 0.15F, -halfZ * 1.05F, halfW * 0.42F, y1 + 0.85F, halfZ * 1.05F, cRgb, gLight, overlay);
        // Blazing central energy channel running along the guide bar
        float cw = dualRail ? 0.52F : 0.42F;
        boxGlow(pass, vc, p, -cw, y0 + 0.85F, -halfZ - 0.08F, cw, y1 - 0.45F, halfZ + 0.08F, gRgb, gLight, overlay);
        boxGlow(pass, vc, p, -cw * 0.46F, y0 + 1.10F, -halfZ - 0.13F, cw * 0.46F, y1 - 0.70F, halfZ + 0.13F, cRgb, gLight, overlay);
    }

    /**
     * Animates glowing voxel chain teeth running smoothly around the guide-bar perimeter:
     * +Y along left edge -> nose semicircle -> -Y along right edge.
     */
    private static void drawRunningChainTeeth(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float yStart, float yEnd, float halfSpanX, int toothCount, float phase01,
            float tw, float th, float tz, int gRgb, int cRgb, int gLight, int overlay, boolean floatingSingular
    ) {
        if (pass != Pass.GLOW && pass != Pass.TRANS) return;
        float straightLen = yEnd - yStart;
        float noseArc = (float) Math.PI * halfSpanX;
        float perim = straightLen * 2.0F + noseArc;
        for (int i = 0; i < toothCount; i++) {
            float u = ((i / (float) toothCount) + phase01) % 1.0F;
            float d = u * perim;
            float tx, ty;
            if (d < straightLen) {
                tx = -halfSpanX;
                ty = yStart + d;
            } else if (d < straightLen + noseArc) {
                float a = (float) (Math.PI - ((d - straightLen) / noseArc) * Math.PI);
                tx = (float) Math.cos(a) * halfSpanX;
                ty = yEnd + (float) Math.sin(a) * halfSpanX * 0.82F;
            } else {
                tx = halfSpanX;
                ty = yEnd - (d - straightLen - noseArc);
            }
            float wob = floatingSingular ? (float) Math.sin(phase01 * Math.PI * 6.0D + i * 1.4D) * 0.16F : 0.0F;
            int col = (i % 3 == 0) ? cRgb : gRgb;
            boxGlow(pass, vc, p, tx - tw + wob, ty - th, -tz, tx + tw + wob, ty + th, tz, col, gLight, overlay);
            if (floatingSingular) {
                boxTrans(pass, vc, p, tx - tw * 1.5F + wob, ty - th * 1.4F, -tz * 1.4F,
                        tx + tw * 1.5F + wob, ty + th * 1.4F, tz * 1.4F, gRgb, 95, overlay);
            }
        }
    }

    private static void drawLaserTip(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float yTip, boolean laser, int gRgb, int cRgb, int gLight, int overlay
    ) {
        if (!laser) return;
        boxGlow(pass, vc, p, -0.45F, yTip - 0.15F, -0.45F, 0.45F, yTip + 2.85F, 0.45F, cRgb, gLight, overlay);
        boxTrans(pass, vc, p, -1.25F, yTip - 0.55F, -1.25F, 1.25F, yTip + 3.45F, 1.25F, gRgb, 130, overlay);
    }

    // ==================== BIO-CONDUIT & VOID-ARTERY HELPERS (on +/-Z faces) ====================

    private static void clampedConduitZ(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float[] pts, float z, int zSign, float halfW,
            int clampCol, Tile clampTile, int gRgb, int aRgb, int cRgb,
            double time, float baseFlow, boolean fullBright, int light, int gLight, int overlay, boolean parallelTrace
    ) {
        if (pass == Pass.TRANS) return;
        int segs = pts.length / 2 - 1;
        if (segs <= 0) return;
        float zOff = zSign * 0.04F;
        for (int i = 0; i < segs; i++) {
            float x0 = pts[i * 2], y0 = pts[i * 2 + 1];
            float x1 = pts[i * 2 + 2], y1 = pts[i * 2 + 3];
            float s = 0.5F + 0.5F * (float) Math.sin(time * 4.5D - (baseFlow + i * 0.18F) * 5.0D);
            int coreCol = fullBright ? mix(gRgb, cRgb, 0.25F + 0.75F * s * s * s) : gRgb;
            strutGlow(pass, vc, p, x0, y0, z, x1, y1, z, halfW, 0.08F, gRgb, gLight, overlay);
            strutGlow(pass, vc, p, x0, y0, z + zOff, x1, y1, z + zOff, halfW * 0.46F, 0.06F, coreCol, gLight, overlay);
            float dx = x1 - x0, dy = y1 - y0;
            float len = (float) Math.hypot(dx, dy);
            if (len >= 0.85F) {
                float nx = -dy / len, ny = dx / len;
                float cx = (x0 + x1) * 0.5F, cy = (y0 + y1) * 0.5F;
                float ext = halfW + 0.16F;
                strut(pass, vc, p, cx - nx * ext, cy - ny * ext, z + zOff, cx + nx * ext, cy + ny * ext, z + zOff,
                        0.12F, 0.10F, clampCol, clampTile, light, overlay);
            }
            if (parallelTrace && len > 0.25F) {
                float nx = -dy / len, ny = dx / len;
                float off = halfW * 2.15F;
                strutGlow(pass, vc, p, x0 + nx * off, y0 + ny * off, z, x1 + nx * off, y1 + ny * off, z,
                        0.08F, 0.06F, aRgb, gLight, overlay);
            }
        }
    }

    private static void plasmaArteryZ(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float[] pts, float z, int zSign, float wStart, float wEnd,
            int lipCol, int gRgb, int aRgb, int cRgb,
            double time, float baseFlow, boolean fullBright, int light, int gLight, int overlay
    ) {
        if (pass == Pass.TRANS) return;
        int segs = pts.length / 2 - 1;
        if (segs <= 0) return;
        float zOff = zSign * 0.04F;
        for (int i = 0; i < segs; i++) {
            float x0 = pts[i * 2], y0 = pts[i * 2 + 1];
            float x1 = pts[i * 2 + 2], y1 = pts[i * 2 + 3];
            float hw = wStart + (wEnd - wStart) * ((i + 0.5F) / segs);
            float s = 0.5F + 0.5F * (float) Math.sin(time * 4.5D - (baseFlow + i * 0.16F) * 5.0D);
            int coreCol = fullBright ? mix(gRgb, cRgb, 0.25F + 0.75F * s * s * s) : gRgb;
            strut(pass, vc, p, x0, y0, z - zOff, x1, y1, z - zOff, hw + 0.09F, 0.07F, lipCol, Tile.OBSIDIAN_CRACK, light, overlay);
            strutGlow(pass, vc, p, x0, y0, z, x1, y1, z, hw, 0.08F, gRgb, gLight, overlay);
            strutGlow(pass, vc, p, x0, y0, z + zOff, x1, y1, z + zOff, Math.max(0.05F, hw * 0.45F), 0.06F, coreCol, gLight, overlay);
            if (i > 0) {
                float dx = x1 - x0, dy = y1 - y0;
                float len = (float) Math.hypot(dx, dy);
                if (len > 0.30F) {
                    double baseAng = Math.atan2(dy, dx);
                    double forkAng = baseAng + ((i & 1) == 0 ? 1.0D : -1.0D) * Math.toRadians(38.0D);
                    float fx = x0 + (float) Math.cos(forkAng) * Math.min(1.10F, len * 0.58F);
                    float fy = y0 + (float) Math.sin(forkAng) * Math.min(1.10F, len * 0.58F);
                    strutGlow(pass, vc, p, x0, y0, z + zOff * 0.5F, fx, fy, z + zOff * 0.5F, Math.max(0.05F, hw * 0.46F), 0.06F, aRgb, gLight, overlay);
                }
            }
        }
    }

    private static void drawRing(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float radius, float halfW, float halfZ, int segments,
            int rgb, int lightOrAlpha, int overlay, boolean glowPass, int transAlpha
    ) {
        double step = (2.0D * Math.PI) / segments;
        for (int i = 0; i < segments; i++) {
            double a0 = i * step;
            double a1 = (i + 1) * step;
            float x0 = (float) Math.cos(a0) * radius;
            float y0 = (float) Math.sin(a0) * radius;
            float x1 = (float) Math.cos(a1) * radius;
            float y1 = (float) Math.sin(a1) * radius;
            if (transAlpha > 0) {
                strutTrans(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, halfW, halfZ, rgb, transAlpha, overlay);
            } else if (glowPass) {
                strutGlow(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, halfW, halfZ, rgb, lightOrAlpha, overlay);
            }
        }
    }

    // ==================== CHAMFERED 3D & ATLAS PRIMITIVES (CCW outward normals) ====================

    private static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(ar + (br - ar) * t) << 16)
                | (Math.round(ag + (bg - ag) * t) << 8)
                | Math.round(ab + (bb - ab) * t);
    }

    private static void box(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int rgb, Tile tile, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        boxAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, light, overlay, tile.u0, tile.v0, tile.u1, tile.v1);
    }

    private static void boxGlow(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int rgb, int glowLight, int overlay) {
        if (pass != Pass.GLOW) return;
        boxAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, glowLight, overlay, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    private static void boxTrans(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 int rgb, int alpha, int overlay) {
        if (pass != Pass.TRANS) return;
        boxAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, rgb, alpha, LightTexture.FULL_BRIGHT, overlay, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    private static void bevelBoxFront(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                      float x0, float y0, float z0, float x1, float y1, float z1,
                                      float ch, int rgb, Tile tile, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        float za = Math.min(z0, z1), zb = Math.max(z0, z1);
        float maxCh = Math.min((xb - xa) * 0.38F, (yb - ya) * 0.38F);
        float c = Math.clamp(ch, 0.0F, maxCh);
        float dz = Math.max(1e-4F, zb - za);
        float fxa = xa + c, fxb = xb - c, fya = ya + c, fyb = yb - c;
        float l = (float) Math.hypot(dz, c);
        float ny = dz / l, nz = -c / l;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float u0 = tile.u0, v0 = tile.v0, u1 = tile.u1, v1 = tile.v1;
        quadUv(vc, pose, xa, ya, zb, xb, ya, zb, xb, yb, zb, xa, yb, zb, 0, 0, 1, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, fxb, fya, za, fxa, fya, za, fxa, fyb, za, fxb, fyb, za, 0, 0, -1, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, yb, zb, xb, yb, zb, fxb, fyb, za, fxa, fyb, za, 0, ny, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, fxa, fya, za, fxb, fya, za, xb, ya, zb, xa, ya, zb, 0, -ny, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xb, ya, zb, fxb, fya, za, fxb, fyb, za, xb, yb, zb, ny, 0, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, fxa, fya, za, xa, ya, zb, xa, yb, zb, fxa, fyb, za, -ny, 0, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
    }

    private static void boxAlphaUv(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   int rgb, int alpha, int light, int overlay,
                                   float u0, float v0, float u1, float v1) {
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        float za = Math.min(z0, z1), zb = Math.max(z0, z1);
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quadUv(vc, pose, xa, ya, zb, xb, ya, zb, xb, yb, zb, xa, yb, zb, 0, 0, 1, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xb, ya, za, xa, ya, za, xa, yb, za, xb, yb, za, 0, 0, -1, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, yb, zb, xb, yb, zb, xb, yb, za, xa, yb, za, 0, 1, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, ya, za, xb, ya, za, xb, ya, zb, xa, ya, zb, 0, -1, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xb, ya, zb, xb, ya, za, xb, yb, za, xb, yb, zb, 1, 0, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, ya, za, xa, ya, zb, xa, yb, zb, xa, yb, za, -1, 0, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
    }

    private static void strut(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                              float x0, float y0, float z0, float x1, float y1, float z1,
                              float halfW, float halfZ, int rgb, Tile tile, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        strutAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, light, overlay,
                tile.u0, tile.v0, tile.u1, tile.v1);
    }

    private static void strutGlow(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                  float x0, float y0, float z0, float x1, float y1, float z1,
                                  float halfW, float halfZ, int rgb, int glowLight, int overlay) {
        if (pass != Pass.GLOW) return;
        strutAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, glowLight, overlay, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    private static void strutTrans(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, float halfZ, int rgb, int alpha, int overlay) {
        if (pass != Pass.TRANS) return;
        strutAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, alpha, LightTexture.FULL_BRIGHT, overlay, 0.0F, 0.0F, 1.0F, 1.0F);
    }

    private static void strutAlphaUv(VertexConsumer vc, PoseStack.Pose pose,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float halfW, float halfZ, int rgb, int alpha, int light, int overlay,
                                     float u0, float v0, float u1, float v1) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4F) return;
        float ux = dx / len;
        float uy = dy / len;
        float nx = -uy;
        float ny = ux;
        float px = nx * halfW;
        float py = ny * halfW;
        float zm0 = z0 - halfZ;
        float zp0 = z0 + halfZ;
        float zm1 = z1 - halfZ;
        float zp1 = z1 + halfZ;

        float len3 = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float fnx = (-dz * ux) / len3;
        float fny = (-dz * uy) / len3;
        float fnz = len / len3;

        float ax0 = x0 - px, ay0 = y0 - py;
        float bx0 = x0 + px, by0 = y0 + py;
        float ax1 = x1 - px, ay1 = y1 - py;
        float bx1 = x1 + px, by1 = y1 + py;

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quadUv(vc, pose, ax0, ay0, zp0, ax1, ay1, zp1, bx1, by1, zp1, bx0, by0, zp0, fnx, fny, fnz, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bx0, by0, zm0, bx1, by1, zm1, ax1, ay1, zm1, ax0, ay0, zm0, -fnx, -fny, -fnz, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bx0, by0, zp0, bx1, by1, zp1, bx1, by1, zm1, bx0, by0, zm0, nx, ny, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, ax0, ay0, zm0, ax1, ay1, zm1, ax1, ay1, zp1, ax0, ay0, zp0, -nx, -ny, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, ax1, ay1, zp1, ax1, ay1, zm1, bx1, by1, zm1, bx1, by1, zp1, ux, uy, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bx0, by0, zp0, bx0, by0, zm0, ax0, ay0, zm0, ax0, ay0, zp0, -ux, -uy, 0, r, g, b, alpha, light, overlay, u0, v0, u1, v1);
    }

    private static void quadUv(VertexConsumer vc, PoseStack.Pose pose,
                               float x0, float y0, float z0,
                               float x1, float y1, float z1,
                               float x2, float y2, float z2,
                               float x3, float y3, float z3,
                               float nx, float ny, float nz,
                               int r, int g, int b, int a, int light, int overlay,
                               float u0, float v0, float u1, float v1) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
