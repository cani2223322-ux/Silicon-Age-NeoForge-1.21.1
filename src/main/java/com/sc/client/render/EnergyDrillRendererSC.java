package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.DrillType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.item.PoweredMiningToolsSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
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
 * Procedural 3D BEWLR for Silicon Age Mining Drills (Variant B - Heavy Armored Siege Jack-Drills):
 * - NANO (T1): dark CARBON_TECH twin-handle siege drill, 4 beveled glowing cyan shoulder pods,
 *   slatted cyan power cylinder, heavy ribbed collar, rotating dark-carbon spiral auger cone.
 * - QUANTUM (T2): white TITANIUM_PANEL + royal GOLD riveted chassis, twin sky-blue side ports,
 *   radiant central cylinder framed by 4 white-gold columns, 4 curved gold claw brackets clasping
 *   a rotating faceted sky-blue crystal boring head.
 * - EXO (T3): dark INDIGO_CIRCUIT + GOLD filigree (NO green), blazing violet-magenta power cylinder
 *   behind 4 gold rails & parallel cyan micro-traces, wide armored collar with gold claws,
 *   rotating indigo spiral cone encircled by a tilted 24-seg orbital ring & 8 crystal shards.
 * - SINGULAR (T4): craggy OBSIDIAN_CRACK + CRYSTAL void drill (all 14 SingularSchemes), open central
 *   singularity chamber with 24-seg swirling black-hole core & 6 forked lightning arcs, rotating
 *   obsidian-purple cone with bright crystal tip & 10 orbiting levitating crystal jaws.
 *
 * Strict sequential 4-pass rendering (SOLID -> GLOW -> GLINT -> TRANS): Sodium/Iris/EMI safe.
 * Pure PoseStack + VertexConsumer rendering, zero per-frame heap allocations.
 */
public final class EnergyDrillRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergyDrillRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final ResourceLocation ARMOR_ATLAS_TEX = SiliconAgeMod.id("textures/misc/armor_3d_atlas.png");
    private static final long START_MS = Util.getMillis();

    private static final int[] SIDES = {-1, 1};
    private static final double[] SING_ARC_ANGLES = {-2.60D, -1.65D, -0.60D, 0.50D, 1.55D, 2.55D};

    // Tier 1: Nano
    private static final int NANO_DARK = 0x141920;
    private static final int NANO_BODY = 0x28303B;
    private static final int NANO_TRIM = 0x3E4959;
    private static final int NANO_LIGHT = 0x556478;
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

    // Tier 4: Singular (craggy obsidian void + scheme-tinted plasma)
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

    private EnergyDrillRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergyDrillRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergyDrillRendererSC();
        }
        return instance;
    }

    private static double fpLastTime = -1.0D;
    private static double fpSpinDeg = 0.0D;

    private static double animTimeSec() {
        return (Util.getMillis() - START_MS) * 0.001D;
    }

    /** Direct render entry for FirstPersonWeaponHandSC (no applyPose transform). */
    public static void renderDirect(
            ItemStack stack, float spinBoost, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemDrillSC drill)) return;
        double time = animTimeSec();
        renderInternal(stack, drill, false, true, spinBoost, true, poseStack, buffer, time, packedLight, packedOverlay);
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
        if (!(stack.getItem() instanceof ItemDrillSC drill)) return;
        boolean showcase = ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIXED
                || ctx == ItemDisplayContext.GROUND;
        boolean directGlint = ctx == ItemDisplayContext.GUI || ctx.firstPerson();
        double time = animTimeSec();

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, drill.getDrillType());
            renderInternal(stack, drill, showcase, false, 1.0F, directGlint, poseStack, buffer, time, packedLight, packedOverlay);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderInternal(
            ItemStack stack, ItemDrillSC drill, boolean showcase, boolean fpDirect, float spinBoost, boolean directGlint,
            PoseStack ps, MultiBufferSource buffer, double time, int light, int overlay
    ) {
        DrillType type = drill.getDrillType();
        SingularScheme scheme = PoweredMiningToolsSC.getScheme(stack);
        boolean hasEu = drill.getEnergy(stack) > 0L;
        boolean jammed = PoweredMiningToolsSC.isJammed(stack);
        int heatPct = PoweredMiningToolsSC.getHeatPercent(stack);
        boolean overheated = PoweredMiningToolsSC.isOverheated(stack);
        boolean laserActive = ToolModulesSC.isChipActive(stack, ToolChipKind.DRILL_LASER);

        int glowRgb = baseGlowRgb(type, scheme, time);
        int accentRgb = baseAccentRgb(type, scheme, glowRgb, time);
        int glowLight = LightTexture.FULL_BRIGHT;
        boolean fullBright = true;

        if (!showcase) {
            if (jammed) {
                long tickBucket = (long) Math.floor(time * 20.0D);
                int n = (int) (Math.abs(tickBucket * 7919L + System.identityHashCode(stack) * 13L) % 19L);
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
        float spinDeg;
        if (fpDirect && !showcase) {
            double dt = fpLastTime < 0.0D ? 0.0D : Math.clamp(time - fpLastTime, 0.0D, 0.1D);
            fpLastTime = time;
            fpSpinDeg = (fpSpinDeg + dt * (fullBright ? 115.0D : 12.0D) * spinBoost) % 360.0D;
            spinDeg = (float) fpSpinDeg;
        } else {
            spinDeg = (float) ((time * (fullBright ? 115.0D : 12.0D)) % 360.0D);
        }
        boolean showLaser = laserActive && (showcase || (fullBright && !overheated && !jammed && hasEu));

        // Strict sequential 4-pass order
        VertexConsumer solidVc = buffer.getBuffer(RenderType.entitySolid(ARMOR_ATLAS_TEX));
        renderTier(type, Pass.SOLID, solidVc, ps, spinDeg, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);

        VertexConsumer glowVc = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        renderTier(type, Pass.GLOW, glowVc, ps, spinDeg, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);

        if (stack.hasFoil()) {
            RenderType glintRt = directGlint ? RenderType.entityGlintDirect() : RenderType.entityGlint();
            VertexConsumer glintVc = buffer.getBuffer(glintRt);
            renderTier(type, Pass.SOLID, glintVc, ps, spinDeg, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, fullBright);
        }

        if (fullBright) {
            VertexConsumer transVc = buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false));
            renderTier(type, Pass.TRANS, transVc, ps, spinDeg, showLaser, glowRgb, accentRgb, coreRgb, time, light, glowLight, overlay, true);
        }
    }

    private static void renderTier(
            DrillType type, Pass pass, VertexConsumer vc, PoseStack ps,
            float spinDeg, boolean laser, int gRgb, int aRgb, int cRgb,
            double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        switch (type) {
            case NANO -> renderNano(pass, vc, ps, spinDeg, laser, gRgb, cRgb, time, light, gLight, overlay);
            case QUANTUM -> renderQuantum(pass, vc, ps, spinDeg, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay);
            case EXO -> renderExo(pass, vc, ps, spinDeg, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay);
            case SINGULAR -> renderSingular(pass, vc, ps, spinDeg, laser, gRgb, aRgb, cRgb, time, light, gLight, overlay, fullBright);
        }
    }

    private static int baseGlowRgb(DrillType type, SingularScheme scheme, double time) {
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

    private static int baseAccentRgb(DrillType type, SingularScheme scheme, int glowRgb, double time) {
        return switch (type) {
            case NANO, QUANTUM -> mix(glowRgb, 0xFFFFFF, 0.35F);
            case EXO -> mix(0x4CD6FF, 0x8A7BFF, 0.5F + 0.5F * (float) Math.sin(time * 0.90D));
            case SINGULAR -> scheme == SingularScheme.A
                    ? mix(glowRgb, 0xF570FF, 0.32F)
                    : mix(glowRgb, 0xFFFFFF, 0.35F);
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, DrillType type) {
        float tierScale = 1.0F + type.ordinal() * 0.025F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                ps.translate(0.55F, 0.38F, 0.25F);
                ps.mulPose(Axis.XP.rotationDegrees(-62.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(10.0F));
                ps.scale(0.032F, 0.032F, 0.032F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.45F, 0.38F, 0.25F);
                ps.mulPose(Axis.XP.rotationDegrees(-62.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-10.0F));
                ps.scale(0.032F, 0.032F, 0.032F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                // Gripped by rear twin loop handles pointing forward along aim direction
                ps.translate(0.50F, 0.52F, 0.44F);
                ps.mulPose(Axis.XP.rotationDegrees(-92.0F));
                ps.mulPose(Axis.YP.rotationDegrees(18.0F));
                float s = 0.034F * tierScale;
                ps.scale(s, s, s);
                ps.translate(0.0F, 8.5F, 0.0F);
            }
            case GUI -> {
                ps.translate(0.42F, 0.42F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-135.0F));
                ps.mulPose(Axis.YP.rotationDegrees(24.0F));
                ps.mulPose(Axis.XP.rotationDegrees(14.0F));
                float s = 0.0275F * (1.0F - type.ordinal() * 0.02F);
                ps.scale(s, s, s);
                ps.translate(0.0F, -4.2F, 0.0F);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.34F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-125.0F));
                ps.scale(0.028F, 0.028F, 0.028F);
                ps.translate(0.0F, -4.0F, 0.0F);
            }
            case FIXED -> {
                ps.translate(0.43F, 0.43F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-135.0F));
                ps.scale(0.026F, 0.026F, 0.026F);
                ps.translate(0.0F, -4.0F, 0.0F);
            }
            default -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.scale(0.030F, 0.030F, 0.030F);
            }
        }
    }

    // ==================== TIER 1: NANO (Heavy Carbon Siege Jack-Drill) ====================

    private static void renderNano(
            Pass pass, VertexConsumer vc, PoseStack ps, float spinDeg, boolean laser,
            int gRgb, int cRgb, double time, int light, int gLight, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        drawTwinHandles(pass, vc, p, NANO_DARK, NANO_TRIM, Tile.RIBBED, Tile.CARBON_TECH, light, overlay);

        // Armored upper manifold + 4 beveled glowing cyan shoulder pods
        bevelBoxTop(pass, vc, p, -4.15F, -8.35F, -4.15F, 4.15F, -2.15F, 4.15F, 0.45F, 0.45F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
        box(pass, vc, p, -4.45F, -7.85F, -3.55F, 4.45F, -6.55F, 3.55F, NANO_DARK, Tile.CARBON_TECH, light, overlay);
        box(pass, vc, p, -4.35F, -3.15F, -3.65F, 4.35F, -2.05F, 3.65F, NANO_TRIM, Tile.RIBBED, light, overlay);
        for (int sx : SIDES) {
            // Side glowing capacitor pods
            box(pass, vc, p, sx * 3.70F, -7.45F, -2.40F, sx * 4.78F, -3.55F, 2.40F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
            boxGlow(pass, vc, p, sx * 4.65F, -6.95F, -1.75F, sx * 4.98F, -4.05F, 1.75F, gRgb, gLight, overlay);
            // Front/back vertical armored battery cells
            for (int sz : SIDES) {
                bevelBoxFront(pass, vc, p, sx * 1.15F, -7.40F, sz * 3.85F, sx * 2.95F, -3.50F, sz * 4.82F, 0.22F, NANO_DARK, Tile.CARBON_TECH, light, overlay);
                boxGlow(pass, vc, p, sx * 1.48F, -6.85F, sz * 4.60F, sx * 2.62F, -4.05F, sz * 4.96F, gRgb, gLight, overlay);
            }
        }

        // Slatted glowing cyan central power cylinder + 4 matte carbon cage bars
        drawEnergyCylinder(pass, vc, ps, -2.2F, 6.4F, 2.95F, 3.72F, 4, gRgb, cRgb, NANO_DARK, NANO_TRIM, Tile.CARBON_TECH, time, light, gLight, overlay, 125);

        // Heavy lower collar + ribbed transition ring
        bevelBoxTop(pass, vc, p, -4.55F, 6.25F, -4.55F, 4.55F, 9.55F, 4.55F, 0.40F, 0.40F, NANO_BODY, Tile.RIBBED, light, overlay);
        box(pass, vc, p, -4.85F, 8.95F, -4.85F, 4.85F, 10.45F, 4.85F, NANO_DARK, Tile.CARBON_TECH, light, overlay);
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                boxGlow(pass, vc, p, sx * 3.90F, 7.15F, sz * 3.90F, sx * 4.72F, 8.55F, sz * 4.72F, gRgb, gLight, overlay);
            }
        }

        // Rotating 6-step heavy ribbed carbon-and-cyan boring cone
        drawBoringCone(pass, vc, ps, 10.35F, 21.8F, 4.65F, spinDeg, laser,
                NANO_BODY, NANO_TRIM, Tile.CARBON_TECH, gRgb, cRgb, light, gLight, overlay, true);
    }

    // ==================== TIER 2: QUANTUM (Pearl Titanium & Gold Siege Jack-Drill) ====================

    private static void renderQuantum(
            Pass pass, VertexConsumer vc, PoseStack ps, float spinDeg, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        drawTwinHandles(pass, vc, p, Q_BODY, Q_GOLD, Tile.TITANIUM_PANEL, Tile.GOLD, light, overlay);

        // Pearl white titanium upper housing with gold rivet bands
        bevelBoxTop(pass, vc, p, -4.25F, -8.35F, -4.25F, 4.25F, -2.05F, 4.25F, 0.45F, 0.45F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
        box(pass, vc, p, -4.55F, -7.85F, -4.55F, 4.55F, -6.95F, 4.55F, Q_GOLD, Tile.GOLD, light, overlay);
        box(pass, vc, p, -4.60F, -3.15F, -4.60F, 4.60F, -2.05F, 4.60F, Q_GOLD, Tile.GOLD, light, overlay);
        for (int sx : SIDES) {
            box(pass, vc, p, sx * 3.85F, -6.85F, -2.25F, sx * 4.88F, -3.45F, 2.25F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
            boxGlow(pass, vc, p, sx * 4.68F, -6.30F, -1.65F, sx * 5.04F, -4.00F, 1.65F, gRgb, gLight, overlay);
            for (int sz : SIDES) {
                box(pass, vc, p, sx * 3.95F, -5.85F, sz * 3.95F, sx * 4.72F, -4.45F, sz * 4.72F, Q_GOLD_L, Tile.GOLD, light, overlay);
            }
        }

        // Radiant sky-blue central power cylinder framed by 4 white-and-gold columns
        drawEnergyCylinder(pass, vc, ps, -2.1F, 6.4F, 3.05F, 3.85F, 4, gRgb, cRgb, Q_HIGH, Q_GOLD, Tile.TITANIUM_PANEL, time, light, gLight, overlay, 140);

        // Wide white-and-gold lower collar
        bevelBoxTop(pass, vc, p, -4.75F, 6.25F, -4.75F, 4.75F, 9.75F, 4.75F, 0.45F, 0.45F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
        box(pass, vc, p, -5.05F, 6.55F, -5.05F, 5.05F, 7.35F, 5.05F, Q_GOLD, Tile.GOLD, light, overlay);
        box(pass, vc, p, -5.05F, 9.15F, -5.05F, 5.05F, 10.35F, 5.05F, Q_GOLD_D, Tile.GOLD, light, overlay);

        // 4 prominent curved gold claw brackets clasping the boring cone
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                strut(pass, vc, p, sx * 4.55F, 8.85F, sz * 4.55F, sx * 5.35F, 12.65F, sz * 5.35F, 0.62F, 0.62F, Q_GOLD, Tile.GOLD, light, overlay);
                strut(pass, vc, p, sx * 5.35F, 12.65F, sz * 5.35F, sx * 3.85F, 16.05F, sz * 3.85F, 0.50F, 0.50F, Q_GOLD_L, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, sx * 4.15F, 7.60F, sz * 4.15F, sx * 4.92F, 8.85F, sz * 4.92F, aRgb, gLight, overlay);
            }
        }

        // Rotating faceted sky-blue & gold crystal boring head
        drawBoringCone(pass, vc, ps, 10.30F, 22.1F, 4.75F, spinDeg, laser,
                Q_GOLD_D, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, true);
    }

    // ==================== TIER 3: EXO (Indigo-Gold + Violet-Magenta + Orbital Ring, NO green!) ====================

    private static void renderExo(
            Pass pass, VertexConsumer vc, PoseStack ps, float spinDeg, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        drawTwinHandles(pass, vc, p, EXO_BODY, EXO_GOLD, Tile.INDIGO_CIRCUIT, Tile.GOLD, light, overlay);

        // Indigo-slate & gold filigree upper manifold
        bevelBoxTop(pass, vc, p, -4.35F, -8.45F, -4.35F, 4.35F, -2.10F, 4.35F, 0.50F, 0.50F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
        box(pass, vc, p, -4.65F, -7.95F, -4.65F, 4.65F, -7.05F, 4.65F, EXO_GOLD, Tile.GOLD, light, overlay);
        box(pass, vc, p, -4.65F, -3.15F, -4.65F, 4.65F, -2.05F, 4.65F, EXO_GOLD_D, Tile.GOLD, light, overlay);
        for (int sx : SIDES) {
            boxGlow(pass, vc, p, sx * 4.18F, -6.55F, -1.65F, sx * 4.70F, -3.75F, 1.65F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, sx * 4.30F, -6.10F, -0.55F, sx * 4.82F, -4.20F, 0.55F, aRgb, gLight, overlay);
            // Gold crown fins along upper sides
            strut(pass, vc, p, sx * 3.85F, -8.25F, 0.0F, sx * 5.05F, -10.35F, 0.0F, 0.42F, 0.90F, EXO_GOLD_L, Tile.GOLD, light, overlay);
        }

        // Blazing violet-magenta central energy cylinder + 4 gold rails & parallel cyan micro-traces
        drawEnergyCylinder(pass, vc, ps, -2.1F, 6.4F, 3.15F, 3.92F, 4, gRgb, cRgb, EXO_DARK, EXO_GOLD, Tile.INDIGO_CIRCUIT, time, light, gLight, overlay, 155);
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                strutGlow(pass, vc, p, sx * 3.65F, -1.8F, sz * 3.65F, sx * 3.65F, 6.1F, sz * 3.65F, 0.12F, 0.12F, aRgb, gLight, overlay);
            }
        }

        // Heavy indigo-gold armored lower collar with glowing purple cells & 4 gold claw hooks
        bevelBoxTop(pass, vc, p, -4.85F, 6.20F, -4.85F, 4.85F, 9.85F, 4.85F, 0.48F, 0.48F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
        box(pass, vc, p, -5.15F, 6.55F, -5.15F, 5.15F, 7.45F, 5.15F, EXO_GOLD, Tile.GOLD, light, overlay);
        box(pass, vc, p, -5.10F, 9.20F, -5.10F, 5.10F, 10.45F, 5.10F, EXO_GOLD_D, Tile.GOLD, light, overlay);
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                strut(pass, vc, p, sx * 4.65F, 8.95F, sz * 4.65F, sx * 5.65F, 12.60F, sz * 5.65F, 0.60F, 0.60F, EXO_GOLD, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, sx * 4.35F, 7.65F, sz * 4.35F, sx * 5.10F, 8.95F, sz * 5.10F, gRgb, gLight, overlay);
            }
        }

        // Rotating dark indigo stepped spiral boring cone
        drawBoringCone(pass, vc, ps, 10.30F, 22.3F, 4.80F, spinDeg, laser,
                EXO_BODY, EXO_LIGHT, Tile.INDIGO_CIRCUIT, gRgb, cRgb, light, gLight, overlay, true);

        // Floating tilted 24-segment orbital magenta ring + 8 orbiting purple crystal fragments
        float ringYaw = (float) ((time * 95.0D) % 360.0D);
        drawOrbitalRing(pass, vc, ps, 0.0F, 13.8F, 0.0F, 6.25F, 0.34F, 0.24F, 24, ringYaw, 18.0F, gRgb, gLight, overlay, 125);
        drawOrbitalRing(pass, vc, ps, 0.0F, 14.3F, 0.0F, 6.55F, 0.14F, 0.12F, 24, -ringYaw * 1.2F, -12.0F, aRgb, gLight, overlay, 0);
        drawOrbitingShards(pass, vc, ps, 0.0F, 13.8F, 0.0F, 6.45F, 8, -time * 1.9D, 18.0F, 0.52F, 1.05F,
                EXO_LIGHT, gRgb, cRgb, light, gLight, overlay);
    }

    // ==================== TIER 4: SINGULAR (Obsidian Black-Hole Siege Drill + Crystal Jaws) ====================

    private static void renderSingular(
            Pass pass, VertexConsumer vc, PoseStack ps, float spinDeg, boolean laser,
            int gRgb, int aRgb, int cRgb, double time, int light, int gLight, int overlay, boolean fullBright
    ) {
        PoseStack.Pose p = ps.last();
        drawTwinHandles(pass, vc, p, SING_DARK, SING_EDGE, Tile.OBSIDIAN_CRACK, Tile.CRYSTAL, light, overlay);

        // Craggy obsidian upper mantle with glowing purple fracture slits
        bevelBoxTop(pass, vc, p, -4.45F, -8.55F, -4.45F, 4.45F, -2.05F, 4.45F, 0.52F, 0.52F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
        box(pass, vc, p, -4.80F, -7.85F, -4.80F, 4.80F, -6.75F, 4.80F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
        for (int sx : SIDES) {
            boxGlow(pass, vc, p, sx * 4.35F, -6.15F, -1.85F, sx * 4.88F, -3.55F, 1.85F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, sx * 4.45F, -5.85F, -0.55F, sx * 4.96F, -3.85F, 0.55F, cRgb, gLight, overlay);
            // Jagged obsidian crest spikes
            strut(pass, vc, p, sx * 3.85F, -8.10F, 0.0F, sx * 5.25F, -10.85F, 0.0F, 0.45F, 0.95F, SING_HIGH, Tile.CRYSTAL, light, overlay);
        }

        // Open central singularity chamber with 4 jagged obsidian ribs
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                strut(pass, vc, p, sx * 3.95F, -2.25F, sz * 3.95F, sx * 4.15F, 6.45F, sz * 4.15F, 0.72F, 0.72F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                boxGlow(pass, vc, p, sx * 3.60F, -1.45F, sz * 3.60F, sx * 4.95F, 5.65F, sz * 4.95F, aRgb, gLight, overlay);
            }
        }

        // 24-segment swirling mini black-hole core inside the chamber
        ps.pushPose();
        try {
            ps.translate(0.0F, 2.15F, 0.0F);
            ps.mulPose(Axis.YP.rotationDegrees((float) ((time * 55.0D) % 360.0D)));
            PoseStack.Pose bp = ps.last();
            box(pass, vc, bp, -1.95F, -1.95F, -1.95F, 1.95F, 1.95F, 1.95F, SING_HORIZON, Tile.CLEAN, light, overlay);
            drawRing(pass, vc, bp, 2.55F, 0.40F, 0.25F, 24, gRgb, gLight, overlay, true, 0);
            drawRing(pass, vc, bp, 3.05F, 0.55F, 0.35F, 24, gRgb, 0, overlay, false, 130);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            drawRing(pass, vc, ps.last(), 2.65F, 0.36F, 0.22F, 24, cRgb, gLight, overlay, true, 0);
            drawRing(pass, vc, ps.last(), 3.25F, 0.58F, 0.36F, 24, aRgb, 0, overlay, false, 115);
        } finally {
            ps.popPose();
        }

        // 6 crackling live forked purple lightning arcs inside/around the singularity chamber
        if (pass == Pass.GLOW && fullBright) {
            ps.pushPose();
            try {
                ps.translate(0.0F, 2.15F, 0.0F);
                PoseStack.Pose ap = ps.last();
                for (int i = 0; i < SING_ARC_ANGLES.length; i++) {
                    double step = Math.floor(time * 13.0D + i * 2.3D);
                    double a0 = SING_ARC_ANGLES[i] + Math.sin(step * 1.9D) * 0.28D;
                    float mx = (float) Math.cos(a0) * 3.85F;
                    float mz = (float) Math.sin(a0) * 3.85F;
                    float my = (float) Math.sin(step * 3.1D) * 2.1F;
                    float ex = (float) Math.cos(a0 + 0.35D) * 5.35F;
                    float ez = (float) Math.sin(a0 + 0.35D) * 5.35F;
                    float ey = my + (float) Math.cos(step * 2.7D) * 1.8F;
                    strutGlow(pass, vc, ap, 0.0F, 0.0F, 0.0F, mx, my, mz, 0.14F, 0.14F, cRgb, gLight, overlay);
                    strutGlow(pass, vc, ap, mx, my, mz, ex, ey, ez, 0.11F, 0.11F, gRgb, gLight, overlay);
                }
            } finally {
                ps.popPose();
            }
        }

        // Craggy obsidian lower collar
        bevelBoxTop(pass, vc, p, -4.95F, 6.25F, -4.95F, 4.95F, 9.95F, 4.95F, 0.50F, 0.50F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
        for (int sx : SIDES) {
            for (int sz : SIDES) {
                boxGlow(pass, vc, p, sx * 4.20F, 7.25F, sz * 4.20F, sx * 5.05F, 8.95F, sz * 5.05F, gRgb, gLight, overlay);
            }
        }

        // Rotating craggy obsidian-and-purple boring cone with bright glowing crystal tip
        drawBoringCone(pass, vc, ps, 10.25F, 22.8F, 4.90F, spinDeg, laser,
                SING_DARK, SING_HIGH, Tile.OBSIDIAN_CRACK, gRgb, cRgb, light, gLight, overlay, true);

        // 10 floating levitating obsidian-purple crystal jaws orbiting counter to the drill head
        drawOrbitingShards(pass, vc, ps, 0.0F, 13.6F, 0.0F, 6.85F, 10, -time * 2.15D, -14.0F, 0.62F, 1.45F,
                SING_HIGH, gRgb, cRgb, light, gLight, overlay);
        drawOrbitalRing(pass, vc, ps, 0.0F, 13.2F, 0.0F, 6.75F, 0.18F, 0.15F, 24, (float) ((-time * 120.0D) % 360.0D), 12.0F, aRgb, gLight, overlay, 120);
    }

    // ==================== SHARED DRILL SUB-ASSEMBLIES ====================

    private static void drawTwinHandles(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            int gripCol, int braceCol, Tile gripTile, Tile braceTile, int light, int overlay
    ) {
        // Two armored twin rear loop handles (left & right side of the siege jack-drill)
        for (int sx : SIDES) {
            float xIn = sx * 1.45F;
            float xOut = sx * 3.45F;
            // Inner & outer vertical grip pillars
            box(pass, vc, p, xIn - 0.55F, -13.0F, -1.05F, xIn + 0.55F, -8.10F, 1.05F, braceCol, braceTile, light, overlay);
            box(pass, vc, p, xOut - 0.55F, -12.6F, -1.05F, xOut + 0.55F, -8.10F, 1.05F, braceCol, braceTile, light, overlay);
            // Crossbar grip at top (slightly wider than pillars to prevent coplanar Z-fighting)
            box(pass, vc, p, Math.min(xIn, xOut) - 0.62F, -13.25F, -1.12F, Math.max(xIn, xOut) + 0.62F, -11.75F, 1.12F, gripCol, gripTile, light, overlay);
        }
        // Center trigger bridge connecting the two loops
        box(pass, vc, p, -1.90F, -9.45F, -1.65F, 1.90F, -8.05F, 1.65F, gripCol, gripTile, light, overlay);
    }

    private static void drawEnergyCylinder(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float y0, float y1, float coreR, float ribR, int pillars,
            int gRgb, int cRgb, int frameCol, int ribCol, Tile ribTile,
            double time, int light, int gLight, int overlay, int auraAlpha
    ) {
        PoseStack.Pose p = ps.last();
        // Thick glowing central energy cylinder (octagonal-like dual crossed boxes for silky 3D silhouette)
        float cr = coreR * 0.88F;
        boxGlow(pass, vc, p, -cr, y0, -cr, cr, y1, cr, gRgb, gLight, overlay);
        ps.pushPose();
        try {
            ps.mulPose(Axis.YP.rotationDegrees(45.0F));
            boxGlow(pass, vc, ps.last(), -cr, y0, -cr, cr, y1, cr, gRgb, gLight, overlay);
            // Pulsing bright inner core filament
            float pulse = 0.55F + 0.45F * (float) Math.sin(time * 5.0D);
            float ic = cr * (0.48F + 0.14F * pulse);
            boxGlow(pass, vc, ps.last(), -ic, y0 + 0.2F, -ic, ic, y1 - 0.2F, ic, cRgb, gLight, overlay);
            // Soft translucent plasma bloom around cylinder
            float br = coreR * 1.18F;
            boxTrans(pass, vc, ps.last(), -br, y0 + 0.15F, -br, br, y1 - 0.15F, br, gRgb, auraAlpha, overlay);
        } finally {
            ps.popPose();
        }
        // Horizontal glowing ring ribs along the cylinder
        for (int i = 0; i < 3; i++) {
            float ry = y0 + (y1 - y0) * (0.25F + i * 0.25F);
            box(pass, vc, p, -ribR * 0.92F, ry - 0.22F, -ribR * 0.92F, ribR * 0.92F, ry + 0.22F, ribR * 0.92F, frameCol, Tile.CLEAN, light, overlay);
        }
        // 4 armored outer structural frame pillars protecting the cylinder
        for (int i = 0; i < pillars; i++) {
            double ang = Math.PI * 0.25D + i * (2.0D * Math.PI / pillars);
            float px = (float) Math.cos(ang) * ribR;
            float pz = (float) Math.sin(ang) * ribR;
            box(pass, vc, p, px - 0.58F, y0 - 0.35F, pz - 0.58F, px + 0.58F, y1 + 0.35F, pz + 0.58F, ribCol, ribTile, light, overlay);
        }
    }

    private static void drawBoringCone(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float yStart, float yTip, float baseR, float spinDeg, boolean laser,
            int bodyCol, int ribCol, Tile tile, int gRgb, int cRgb,
            int light, int gLight, int overlay, boolean spiralGlow
    ) {
        int steps = 6;
        float stepH = (yTip - yStart) / steps;
        ps.pushPose();
        try {
            ps.mulPose(Axis.YP.rotationDegrees(spinDeg));
            for (int i = 0; i < steps; i++) {
                float t = i / (float) steps;
                float r = baseR * (1.0F - t * 0.80F);
                float ya = yStart + i * stepH;
                float yb = ya + stepH + 0.12F;
                float twist = i * 28.0F;
                ps.pushPose();
                try {
                    ps.mulPose(Axis.YP.rotationDegrees(twist));
                    PoseStack.Pose sp = ps.last();
                    int col = (i % 2 == 0) ? bodyCol : ribCol;
                    bevelBoxTop(pass, vc, sp, -r, ya, -r, r, yb, r, r * 0.18F, r * 0.18F, col, tile, light, overlay);
                    if (spiralGlow) {
                        // Glowing spiral cutting teeth wrapping each step of the boring cone
                        float gr = r + 0.18F;
                        boxGlow(pass, vc, sp, -gr, ya + stepH * 0.25F, -r * 0.34F, gr, ya + stepH * 0.72F, r * 0.34F, gRgb, gLight, overlay);
                        boxGlow(pass, vc, sp, -r * 0.34F, ya + stepH * 0.25F, -gr, r * 0.34F, ya + stepH * 0.72F, gr, gRgb, gLight, overlay);
                    }
                } finally {
                    ps.popPose();
                }
            }
            // Bright focused boring point tip
            PoseStack.Pose tp = ps.last();
            boxGlow(pass, vc, tp, -0.78F, yTip - 0.65F, -0.78F, 0.78F, yTip + 1.05F, 0.78F, cRgb, gLight, overlay);
            if (laser) {
                boxGlow(pass, vc, tp, -0.45F, yTip + 0.85F, -0.45F, 0.45F, yTip + 3.45F, 0.45F, cRgb, gLight, overlay);
                boxTrans(pass, vc, tp, -1.25F, yTip - 0.25F, -1.25F, 1.25F, yTip + 3.95F, 1.25F, gRgb, 130, overlay);
            }
        } finally {
            ps.popPose();
        }
    }

    private static void drawOrbitalRing(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float r, float halfW, float halfZ, int segments,
            float yawDeg, float tiltDeg, int rgb, int gLight, int overlay, int auraAlpha
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.ZP.rotationDegrees(tiltDeg));
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(yawDeg));
            PoseStack.Pose rp = ps.last();
            drawRing(pass, vc, rp, r, halfW, halfZ, segments, rgb, gLight, overlay, true, 0);
            if (auraAlpha > 0) {
                drawRing(pass, vc, rp, r, halfW * 2.2F, halfZ * 1.9F, segments, rgb, 0, overlay, false, auraAlpha);
            }
        } finally {
            ps.popPose();
        }
    }

    private static void drawOrbitingShards(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float r, int count,
            double phaseRad, float tiltDeg, float w, float h,
            int solidCol, int gRgb, int cRgb, int light, int gLight, int overlay
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.ZP.rotationDegrees(tiltDeg));
            double step = (2.0D * Math.PI) / count;
            for (int i = 0; i < count; i++) {
                double a = phaseRad + i * step;
                float sx = (float) Math.cos(a) * r;
                float sz = (float) Math.sin(a) * r;
                float sy = (float) Math.sin(a * 2.0D + phaseRad) * 0.65F;
                ps.pushPose();
                try {
                    ps.translate(sx, sy, sz);
                    ps.mulPose(Axis.YP.rotationDegrees((float) (-Math.toDegrees(a))));
                    ps.mulPose(Axis.ZP.rotationDegrees(22.0F));
                    PoseStack.Pose sp = ps.last();
                    bevelBoxFront(pass, vc, sp, -w, -h, -w, w, h, w, w * 0.30F, solidCol, Tile.CRYSTAL, light, overlay);
                    boxGlow(pass, vc, sp, -w * 0.52F, -h * 0.72F, -w * 1.08F, w * 0.52F, h * 0.72F, w * 1.08F, (i % 2 == 0) ? gRgb : cRgb, gLight, overlay);
                } finally {
                    ps.popPose();
                }
            }
        } finally {
            ps.popPose();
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

    private static void bevelBoxTop(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    float chX, float chZ, int rgb, Tile tile, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        float za = Math.min(z0, z1), zb = Math.max(z0, z1);
        float cx = Math.clamp(chX, 0.0F, (xb - xa) * 0.38F);
        float cz = Math.clamp(chZ, 0.0F, (zb - za) * 0.38F);
        float dy = Math.max(1e-4F, yb - ya);
        float txa = xa + cx, txb = xb - cx, tza = za + cz, tzb = zb - cz;
        float lx = (float) Math.hypot(dy, cx);
        float lz = (float) Math.hypot(dy, cz);
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float u0 = tile.u0, v0 = tile.v0, u1 = tile.u1, v1 = tile.v1;
        quadUv(vc, pose, txa, ya, tza, txb, ya, tza, txb, ya, tzb, txa, ya, tzb, 0, -1, 0, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, yb, zb, xb, yb, zb, xb, yb, za, xa, yb, za, 0, 1, 0, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, txb, ya, tza, txa, ya, tza, xa, yb, za, xb, yb, za, 0, -cz / lz, -dy / lz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, txa, ya, tzb, txb, ya, tzb, xb, yb, zb, xa, yb, zb, 0, -cz / lz, dy / lz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, txb, ya, tzb, txb, ya, tza, xb, yb, za, xb, yb, zb, dy / lx, -cx / lx, 0, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, txa, ya, tza, txa, ya, tzb, xa, yb, zb, xa, yb, za, -dy / lx, -cx / lx, 0, r, g, b, 255, light, overlay, u0, v0, u1, v1);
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
