package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.BowType;
import com.sc.equipment.SingularScheme;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * High-fidelity shader-safe & Sodium-safe 3D BEWLR for Silicon Age Modular Energy Bows
 * (Variant A — Tactical Rail-Bows, matched to the approved showcase mockup):
 * - NANO (T1): matte charcoal-gunmetal compound rail-bow + lower stabilizer + cyan plasma string & arrow
 * - QUANTUM (T2): pearl-white titanium & gold twin-coil rail-bow + vertical holo-sight + cyan plasma arrow
 * - EXO (T3): canonical Exo Armor palette (deep indigo-slate + warm gold + animated violet-pink-blue glow)
 *   in a Singular-inspired orbital style with central plasma core ring, 2 floating wing-fins & pixel motes
 * - SINGULAR (T4): obsidian void rail-bow with 16-toothed gear ring, swirling black-hole event horizon vortex,
 *   4 compact floating obsidian-violet crystal shards, delicate segmented orbital halo & 24 pixel motes
 *   (supports all 14 SingularSchemes).
 *
 * Strict sequential 3-pass rendering (SOLID -> GLOW -> TRANS): never holds two non-fixed VertexConsumers
 * simultaneously (prevents IllegalStateException: Not building! on 1.21.1 + Sodium/EMI).
 * Pure PoseStack + VertexConsumer rendering (shader-safe and Sodium-safe).
 */
public final class EnergyBowRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergyBowRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");

    // Tier 1: Nano (matte carbon-gunmetal + cyan)
    private static final int NANO_BODY = 0x2B323D;
    private static final int NANO_DARK = 0x181D24;
    private static final int NANO_TRIM = 0x4A5566;
    private static final int NANO_GLOW = 0x38E4FF;
    private static final int NANO_CORE = 0xE2FCFF;

    // Tier 2: Quantum (pearl titanium + warm gold + sky cyan)
    private static final int Q_BODY = 0xDDE6F0;
    private static final int Q_DARK = 0x94A4B8;
    private static final int Q_GOLD = 0xE8BE46;
    private static final int Q_GOLD_D = 0xB38A22;
    private static final int Q_GLOW = 0x46EEFF;
    private static final int Q_CORE = 0xEEFEFF;

    // Tier 3: Exo (matched to armor_exo_chestplate / shield_exo / exo_layer_1)
    private static final int EXO_BODY = 0x2E2744;
    private static final int EXO_DARK = 0x1B162C;
    private static final int EXO_LIGHT = 0x443A64;
    private static final int EXO_GOLD = 0xE8C14D;
    private static final int EXO_GOLD_D = 0xB88E26;

    // Tier 4: Singular (obsidian void + scheme-tinted vortex plasma)
    private static final int SING_BODY = 0x151022;
    private static final int SING_DARK = 0x0A0712;
    private static final int SING_EDGE = 0x30224A;
    private static final int SING_HORIZON = 0x030108;

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    private EnergyBowRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergyBowRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergyBowRendererSC();
        }
        return instance;
    }

    public static float gripOffsetX(BowType type) {
        return switch (type) {
            case NANO -> 0.55F;
            case QUANTUM -> 0.60F;
            case EXO -> -0.96F;
            case SINGULAR -> -1.68F;
        };
    }

    public static float tipX(BowType type) {
        return switch (type) {
            case NANO -> -2.20F;
            case QUANTUM -> -2.30F;
            case EXO -> -2.40F;
            case SINGULAR -> -2.50F;
        };
    }

    /**
     * Renders the 3D Energy Bow directly in the caller's PoseStack (no applyPose transform).
     * Used by FirstPersonWeaponHandSC so the player's armored hand and bow share one rigid fist pivot.
     * Strict sequential 3-pass rendering (SOLID -> GLOW -> TRANS).
     */
    public static void renderDirect(
            ItemStack stack, float pull, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemEnergyBowSC bow)) return;
        BowType type = bow.getBowType();
        SingularScheme scheme = EnergyBowSC.getScheme(stack);
        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        boolean charged = bow.getEnergy(stack) > 0L && !EnergyBowSC.isJammed(stack);
        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.78F);

        PoseStack.Pose pose = poseStack.last();
        renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entitySolid(WHITE_TEX)),
                pose, pull, charged, charged, glowRgb, coreRgb, time, packedLight, packedOverlay);
        if (charged) {
            renderTier(type, Pass.GLOW, buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX)),
                    pose, pull, true, true, glowRgb, coreRgb, time, packedLight, packedOverlay);
            renderTier(type, Pass.TRANS, buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX)),
                    pose, pull, true, true, glowRgb, coreRgb, time, packedLight, packedOverlay);
        }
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
        if (!(stack.getItem() instanceof ItemEnergyBowSC bow)) return;

        BowType type = bow.getBowType();
        SingularScheme scheme = EnergyBowSC.getScheme(stack);
        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        boolean charged = bow.getEnergy(stack) > 0L && !EnergyBowSC.isJammed(stack);

        float pull = findLivePull(stack, ctx);
        boolean showcase = ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIXED
                || ctx == ItemDisplayContext.GROUND;
        boolean poweredVisual = charged || showcase;
        // Always display the nocked energy arrow whenever powered (idle, drawing, or showcase)
        boolean showArrow = poweredVisual;
        float visualPull = showcase ? 0.08F : pull;

        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.78F);

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, visualPull, time);
            PoseStack.Pose pose = poseStack.last();

            renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entitySolid(WHITE_TEX)),
                    pose, visualPull, showArrow, poweredVisual, glowRgb, coreRgb, time, packedLight, packedOverlay);
            if (poweredVisual) {
                renderTier(type, Pass.GLOW, buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX)),
                        pose, visualPull, showArrow, true, glowRgb, coreRgb, time, packedLight, packedOverlay);
                renderTier(type, Pass.TRANS, buffer.getBuffer(RenderType.entityTranslucent(WHITE_TEX)),
                        pose, visualPull, showArrow, true, glowRgb, coreRgb, time, packedLight, packedOverlay);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderTier(
            BowType type, Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, int glowRgb, int coreRgb,
            float time, int light, int overlay
    ) {
        switch (type) {
            case NANO -> renderNano(pass, vc, pose, pull, showArrow, charged, time, light, overlay);
            case QUANTUM -> renderQuantum(pass, vc, pose, pull, showArrow, charged, time, light, overlay);
            case EXO -> renderExo(pass, vc, pose, pull, showArrow, charged, glowRgb, coreRgb, time, light, overlay);
            case SINGULAR -> renderSingular(pass, vc, pose, pull, showArrow, charged, glowRgb, coreRgb, time, light, overlay);
        }
    }

    private static float findLivePull(ItemStack stack, ItemDisplayContext ctx) {
        if (ctx != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                && ctx != ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                && ctx != ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                && ctx != ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
            return 0.0F;
        }
        Minecraft mc = Minecraft.getInstance();
        float pt = mc.getTimer().getGameTimeDeltaPartialTick(true);
        if (mc.player != null && mc.player.isUsingItem() && mc.player.getUseItem() == stack) {
            return ItemEnergyBowSC.getDrawProgress(stack, mc.player, pt);
        }
        if (mc.level != null) {
            for (Player pl : mc.level.players()) {
                if (pl.isUsingItem() && pl.getUseItem() == stack) {
                    return ItemEnergyBowSC.getDrawProgress(stack, pl, pt);
                }
            }
        }
        return 0.0F;
    }

    private static int resolveGlowRgb(BowType type, SingularScheme scheme, float time) {
        return switch (type) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> {
                // Smooth iridescent Exo armor glow cycle: violet -> neon pink -> electric blue
                float phase = (time * 1.35F) % 3.0F;
                if (phase < 1.0F) yield mix(0xB858FF, 0xFF6AE8, phase);
                if (phase < 2.0F) yield mix(0xFF6AE8, 0x6A86FF, phase - 1.0F);
                yield mix(0x6A86FF, 0xB858FF, phase - 2.0F);
            }
            case SINGULAR -> {
                int base = EnergyBowSC.singularSchemeRgb(scheme);
                int alt = mix(base, 0xFF6CF2, 0.35F);
                float wave = 0.5F + 0.5F * (float) Math.sin(time * 2.6F);
                yield mix(base, alt, wave);
            }
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, float pull, float time) {
        float jitter = pull >= 0.94F ? (float) Math.sin(time * 52.0F) * 0.0025F : 0.0F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                // Full bow visible in 3/4 view when idle (both limbs, core ring, shards & arrow), rotating smoothly to aim when drawn
                ps.translate(0.42F - 0.12F * pull + jitter, 0.88F + 0.06F * pull, 0.18F - 0.08F * pull);
                ps.mulPose(Axis.YP.rotationDegrees(112.0F - 14.0F * pull));
                ps.mulPose(Axis.ZP.rotationDegrees(-6.0F + 4.0F * pull));
                ps.mulPose(Axis.XP.rotationDegrees(-4.0F + 4.0F * pull));
                ps.scale(0.036F, 0.036F, 0.036F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.58F + 0.12F * pull - jitter, 0.88F + 0.06F * pull, 0.18F - 0.08F * pull);
                ps.mulPose(Axis.YP.rotationDegrees(68.0F + 14.0F * pull));
                ps.mulPose(Axis.ZP.rotationDegrees(-6.0F + 4.0F * pull));
                ps.mulPose(Axis.XP.rotationDegrees(-4.0F + 4.0F * pull));
                ps.scale(0.036F, 0.036F, 0.036F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.50F, 0.46F);
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-8.0F));
                ps.scale(0.048F, 0.048F, 0.048F);
            }
            case GUI -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-30.0F));
                ps.mulPose(Axis.YP.rotationDegrees(164.0F));
                ps.mulPose(Axis.XP.rotationDegrees(8.0F));
                ps.scale(0.048F, 0.048F, 0.048F);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.38F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-25.0F));
                ps.scale(0.040F, 0.040F, 0.040F);
            }
            case FIXED -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-28.0F));
                ps.mulPose(Axis.YP.rotationDegrees(180.0F));
                ps.scale(0.050F, 0.050F, 0.050F);
            }
            default -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.scale(0.046F, 0.046F, 0.046F);
            }
        }
    }

    // ---- TIER 1: NANO TACTICAL RAIL-BOW ----

    private static void renderNano(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, float time, int light, int overlay
    ) {
        // Stepped matte charcoal riser & sculpted grip
        box(pass, vc, pose, 0.15F, -2.2F, -0.52F, 1.25F, 2.2F, 0.52F, NANO_BODY, light, overlay);
        box(pass, vc, pose, -0.18F, -1.65F, -0.44F, 0.32F, 1.15F, 0.44F, NANO_DARK, light, overlay);
        box(pass, vc, pose, 0.35F, -2.65F, -0.58F, 1.65F, -1.75F, 0.58F, NANO_TRIM, light, overlay);
        box(pass, vc, pose, 0.35F, 1.75F, -0.58F, 1.65F, 2.65F, 0.58F, NANO_TRIM, light, overlay);
        // Arrow rest collar
        box(pass, vc, pose, 1.05F, -0.35F, -0.62F, 1.85F, 0.45F, 0.62F, NANO_TRIM, light, overlay);

        // Lower forward stabilizer rod (x: +1.1..+5.2, y: -2.8)
        box(pass, vc, pose, 1.10F, -3.12F, -0.34F, 5.15F, -2.48F, 0.34F, NANO_BODY, light, overlay);
        box(pass, vc, pose, 4.85F, -3.26F, -0.42F, 5.38F, -2.34F, 0.42F, NANO_DARK, light, overlay);
        if (charged) {
            boxFull(pass, vc, pose, 1.55F, -2.92F, -0.38F, 4.78F, -2.68F, 0.38F, NANO_GLOW, overlay);
        }

        // Bold voxel-stepped compound limbs + dark roller cams
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.90F, s * 2.25F, 0.0F, 1.75F, s * 3.85F, 0.0F, 0.52F, 0.46F, NANO_BODY, light, overlay);
            strut(pass, vc, pose, 1.70F, s * 3.80F, 0.0F, 0.45F, s * 6.45F, 0.0F, 0.48F, 0.42F, NANO_BODY, light, overlay);
            strut(pass, vc, pose, 0.45F, s * 6.40F, 0.0F, -2.20F, s * 8.05F, 0.0F, 0.42F, 0.38F, NANO_TRIM, light, overlay);
            // Stepped voxel outer armor rib
            box(pass, vc, pose, 1.15F, s * 3.85F - 0.35F, -0.52F, 2.05F, s * 3.85F + 0.35F, 0.52F, NANO_DARK, light, overlay);
            // Inner dark tension cable
            strut(pass, vc, pose, 0.40F, s * 2.35F, 0.0F, -2.05F, s * 7.80F, 0.0F, 0.12F, 0.12F, NANO_DARK, light, overlay);
            // Compact roller cam at tip
            box(pass, vc, pose, -2.65F, s * 8.0F - 0.42F, -0.46F, -1.78F, s * 8.0F + 0.42F, 0.46F, NANO_DARK, light, overlay);
            // Bright recessed cyan LED rail strip
            if (charged) {
                strutFull(pass, vc, pose, 1.38F, s * 3.92F, 0.0F, 0.25F, s * 6.28F, 0.0F, 0.14F, 0.47F, NANO_GLOW, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.20F, 8.00F, pull, showArrow, charged,
                NANO_GLOW, NANO_CORE, false, time, overlay);
    }

    // ---- TIER 2: QUANTUM TWIN-COIL RAIL-BOW ----

    private static void renderQuantum(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, float time, int light, int overlay
    ) {
        // Stepped pearl-white titanium riser with gold collars
        box(pass, vc, pose, 0.10F, -2.35F, -0.56F, 1.40F, 2.35F, 0.56F, Q_BODY, light, overlay);
        box(pass, vc, pose, -0.22F, -1.45F, -0.46F, 0.32F, 1.25F, 0.46F, Q_DARK, light, overlay);
        box(pass, vc, pose, 0.28F, -2.45F, -0.64F, 1.62F, -1.78F, 0.64F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 0.28F, 1.78F, -0.64F, 1.62F, 2.45F, 0.64F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 1.20F, -0.36F, -0.64F, 1.98F, 0.46F, 0.64F, Q_GOLD, light, overlay);

        // Compact vertical holographic display sight mounted above the grip
        box(pass, vc, pose, 1.32F, 1.62F, -0.38F, 2.75F, 2.02F, 0.38F, Q_DARK, light, overlay);
        box(pass, vc, pose, 1.85F, 2.02F, -0.46F, 2.42F, 3.25F, -0.30F, Q_BODY, light, overlay);
        box(pass, vc, pose, 1.85F, 2.02F, 0.30F, 2.42F, 3.25F, 0.46F, Q_BODY, light, overlay);
        box(pass, vc, pose, 1.85F, 3.08F, -0.46F, 2.42F, 3.36F, 0.46F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 1.85F, 1.98F, -0.46F, 2.42F, 2.18F, 0.46F, Q_GOLD_D, light, overlay);
        if (charged) {
            boxTrans(pass, vc, pose, 2.05F, 2.18F, -0.29F, 2.25F, 3.06F, 0.29F, Q_GLOW, 115, overlay);
            boxFull(pass, vc, pose, 2.11F, 2.54F, -0.07F, 2.21F, 2.70F, 0.07F, Q_CORE, overlay);
        }

        // White-and-gold forward lower stabilizer cylinder (x: +1.2..+5.6, y: -2.8)
        box(pass, vc, pose, 1.20F, -3.16F, -0.40F, 5.55F, -2.44F, 0.40F, Q_BODY, light, overlay);
        box(pass, vc, pose, 1.25F, -3.26F, -0.46F, 1.92F, -2.34F, 0.46F, Q_GOLD_D, light, overlay);
        box(pass, vc, pose, 5.10F, -3.28F, -0.46F, 5.75F, -2.32F, 0.46F, Q_GOLD, light, overlay);
        if (charged) {
            boxFull(pass, vc, pose, 2.05F, -2.92F, -0.43F, 4.95F, -2.68F, 0.43F, Q_GLOW, overlay);
        }

        // Stepped pearl-titanium limbs + ornate gold knee blocks + diagonal cyan coil bars + gold cams
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.90F, s * 2.25F, 0.0F, 1.92F, s * 4.05F, 0.0F, 0.56F, 0.48F, Q_BODY, light, overlay);
            strut(pass, vc, pose, 1.86F, s * 3.98F, 0.0F, 0.52F, s * 6.80F, 0.0F, 0.50F, 0.44F, Q_BODY, light, overlay);
            strut(pass, vc, pose, 0.52F, s * 6.75F, 0.0F, -2.30F, s * 8.45F, 0.0F, 0.46F, 0.40F, Q_BODY, light, overlay);
            // Gold knee block & ornate gold cam
            box(pass, vc, pose, 1.38F, s * 4.02F - 0.44F, -0.58F, 2.28F, s * 4.02F + 0.44F, 0.58F, Q_GOLD, light, overlay);
            box(pass, vc, pose, -2.82F, s * 8.40F - 0.52F, -0.52F, -1.80F, s * 8.40F + 0.52F, 0.52F, Q_GOLD, light, overlay);
            box(pass, vc, pose, -2.54F, s * 8.40F - 0.24F, -0.58F, -2.08F, s * 8.40F + 0.24F, 0.58F, Q_GOLD_D, light, overlay);
            // Bold diagonal cyan accelerator coil bars inside limbs
            if (charged) {
                strutFull(pass, vc, pose, 0.55F, s * 2.45F, 0.0F, -1.80F, s * 7.75F, 0.0F, 0.18F, 0.22F, Q_GLOW, overlay);
                strutFull(pass, vc, pose, 1.48F, s * 4.15F, 0.0F, 0.36F, s * 6.58F, 0.0F, 0.14F, 0.50F, Q_GLOW, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.30F, 8.40F, pull, showArrow, charged,
                Q_GLOW, Q_CORE, false, time, overlay);
    }

    // ---- TIER 3: EXO ORBITAL RAIL-BOW (EXO ARMOR PALETTE + SINGULAR-INSPIRED STYLE) ----

    private static void renderExo(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 3.0F) * 0.18F;
        float spread = 0.35F * pull;
        float cx = 0.75F;

        // 1. Central octagonal indigo + gold-bezel Exo Plasma Core Ring (r = 1.85)
        int segs = 8;
        float rOuter = 1.85F;
        float rInner = 1.32F;
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs + Math.PI / 8.0;
            double a1 = 2.0 * Math.PI * (i + 1) / segs + Math.PI / 8.0;
            float x0 = cx + (float) Math.cos(a0) * rOuter;
            float y0 = (float) Math.sin(a0) * rOuter;
            float x1 = cx + (float) Math.cos(a1) * rOuter;
            float y1 = (float) Math.sin(a1) * rOuter;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.38F, 0.52F, EXO_BODY, light, overlay);

            // Warm gold corner rivets
            float gx = cx + (float) Math.cos(a0) * (rOuter + 0.14F);
            float gy = (float) Math.sin(a0) * (rOuter + 0.14F);
            box(pass, vc, pose, gx - 0.18F, gy - 0.18F, -0.58F, gx + 0.18F, gy + 0.18F, 0.58F, EXO_GOLD, light, overlay);

            if (charged) {
                float ix0 = cx + (float) Math.cos(a0) * rInner;
                float iy0 = (float) Math.sin(a0) * rInner;
                float ix1 = cx + (float) Math.cos(a1) * rInner;
                float iy1 = (float) Math.sin(a1) * rInner;
                strutFull(pass, vc, pose, ix0, iy0, 0.0F, ix1, iy1, 0.0F, 0.13F, 0.32F, glowRgb, overlay);
            }
        }
        // Inner layered glowing voxel diamond vortex + bright central aperture
        if (charged) {
            float rot = time * 2.4F;
            for (int k = 0; k < 4; k++) {
                double a = rot + k * (Math.PI * 0.5);
                float px = cx + (float) Math.cos(a) * 0.78F;
                float py = (float) Math.sin(a) * 0.78F;
                boxFull(pass, vc, pose, px - 0.15F, py - 0.15F, -0.20F, px + 0.15F, py + 0.15F, 0.20F,
                        k % 2 == 0 ? coreRgb : glowRgb, overlay);
            }
            boxTrans(pass, vc, pose, cx - 1.05F, -1.05F, -0.14F, cx + 1.05F, 1.05F, 0.14F, glowRgb, 95, overlay);
            boxTrans(pass, vc, pose, cx - 0.58F, -0.58F, -0.22F, cx + 0.58F, 0.58F, 0.22F, coreRgb, 160, overlay);
        }

        // Ergonomic rear grip & compact gold-rimmed holo-optic sight (y: +2.0..+3.1)
        box(pass, vc, pose, -1.25F, -1.10F, -0.44F, -0.68F, 1.10F, 0.44F, EXO_DARK, light, overlay);
        box(pass, vc, pose, 1.15F, 2.00F, -0.42F, 2.72F, 2.95F, 0.42F, EXO_BODY, light, overlay);
        box(pass, vc, pose, 1.25F, 2.90F, -0.48F, 2.65F, 3.16F, 0.48F, EXO_GOLD, light, overlay);
        box(pass, vc, pose, 1.25F, 1.92F, -0.46F, 2.65F, 2.12F, 0.46F, EXO_GOLD_D, light, overlay);
        if (charged) {
            boxFull(pass, vc, pose, 2.62F, 2.24F, -0.28F, 2.86F, 2.78F, 0.28F, glowRgb, overlay);
        }

        // 2. Stepped indigo-and-gold double limbs (tipX = -2.4, tipY = 8.6)
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.92F, s * 1.98F, 0.0F, 2.00F, s * 4.35F, 0.0F, 0.56F, 0.46F, EXO_BODY, light, overlay);
            strut(pass, vc, pose, 1.95F, s * 4.30F, 0.0F, 0.50F, s * 7.05F, 0.0F, 0.50F, 0.44F, EXO_LIGHT, light, overlay);
            strut(pass, vc, pose, 0.50F, s * 7.00F, 0.0F, -2.40F, s * 8.65F, 0.0F, 0.44F, 0.38F, EXO_BODY, light, overlay);

            // Gold accent braces & gold emitter cams
            box(pass, vc, pose, 1.56F, s * 4.32F - 0.40F, -0.56F, 2.42F, s * 4.32F + 0.40F, 0.56F, EXO_GOLD, light, overlay);
            box(pass, vc, pose, -2.86F, s * 8.60F - 0.46F, -0.48F, -1.92F, s * 8.60F + 0.46F, 0.48F, EXO_GOLD, light, overlay);
            box(pass, vc, pose, -2.58F, s * 8.60F - 0.22F, -0.54F, -2.20F, s * 8.60F + 0.22F, 0.54F, EXO_GOLD_D, light, overlay);

            if (charged) {
                // Recessed glowing Exo plasma conduit along limbs
                strutFull(pass, vc, pose, 1.58F, s * 4.38F, 0.0F, 0.34F, s * 6.82F, 0.0F, 0.14F, 0.48F, glowRgb, overlay);
                strutFull(pass, vc, pose, 0.56F, s * 2.18F, 0.0F, -1.92F, s * 8.00F, 0.0F, 0.11F, 0.13F,
                        mix(glowRgb, 0x6A86FF, 0.4F), overlay);
            }

            // 3. 2 compact faceted floating Exo stabilizer wings hovering neatly in front (x=+3.3, y=+-4.5)
            float fx = 3.30F + spread;
            float fy = s * (4.50F + bob + spread * 0.35F);
            strut(pass, vc, pose, fx + 0.38F, fy - s * 1.05F, 0.0F, fx - 0.38F, fy + s * 1.25F, 0.0F, 0.34F, 0.30F, EXO_DARK, light, overlay);
            box(pass, vc, pose, fx - 0.18F, fy - 0.30F, -0.36F, fx + 0.36F, fy + 0.30F, 0.36F, EXO_GOLD, light, overlay);
            if (charged) {
                strutFull(pass, vc, pose, fx + 0.12F, fy - s * 0.80F, 0.0F, fx - 0.28F, fy + s * 1.05F, 0.0F, 0.10F, 0.36F, glowRgb, overlay);
                // Delicate thin glowing energy arcs (NO bulky slabs!)
                drawCurvedArc(pass, vc, pose, fx - 0.28F, fy + s * 1.08F, cx + 1.85F, s * 0.72F,
                        fx + 0.55F, fy - s * 1.65F, 5, 0.06F, 0.10F, glowRgb, 110, overlay);
                strutTrans(pass, vc, pose, fx - 0.30F, fy + s * 1.15F, 0.0F, 0.52F, s * 7.05F, 0.0F,
                        0.08F, 0.08F, coreRgb, 105, overlay);
            }
        }

        // 10 animated orbiting glowing voxel energy motes around the Exo bow
        if (charged) {
            for (int i = 0; i < 10; i++) {
                double a = time * 1.15F + i * (2.0 * Math.PI / 10.0);
                float mx = cx + (float) Math.cos(a) * (3.15F + 0.35F * (float) Math.sin(time * 2.4F + i));
                float my = (float) Math.sin(a) * (5.65F + 0.25F * (float) Math.cos(time * 1.9F + i));
                float mz = (float) Math.sin(a * 2.0 + time) * 0.32F;
                float r = 0.075F + 0.02F * (float) Math.sin(time * 5.0F + i * 1.7F);
                int c = (i % 3 == 0) ? coreRgb : glowRgb;
                boxFull(pass, vc, pose, mx - r, my - r, mz - r, mx + r, my + r, mz + r, c, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.40F, 8.60F, pull, showArrow, charged,
                glowRgb, coreRgb, true, time, overlay);
    }

    // ---- TIER 4: SINGULAR VOID-CORE RAIL-BOW (1-TO-1 MATCH TO VARIANT A MOCKUP) ----

    private static void renderSingular(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 2.6F) * 0.20F;
        float expand = 0.45F * pull;
        float cx = 0.65F;

        // 1. 16-toothed obsidian central gear ring (r = 2.15)
        int teeth = 16;
        float ringR = 2.15F;
        for (int i = 0; i < teeth; i++) {
            double a0 = 2.0 * Math.PI * i / teeth;
            double a1 = 2.0 * Math.PI * (i + 1) / teeth;
            float x0 = cx + (float) Math.cos(a0) * ringR;
            float y0 = (float) Math.sin(a0) * ringR;
            float x1 = cx + (float) Math.cos(a1) * ringR;
            float y1 = (float) Math.sin(a1) * ringR;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.36F, 0.50F, SING_BODY, light, overlay);

            // Crisp voxel gear teeth
            float tx = cx + (float) Math.cos(a0) * (ringR + 0.28F);
            float ty = (float) Math.sin(a0) * (ringR + 0.28F);
            box(pass, vc, pose, tx - 0.14F, ty - 0.14F, -0.44F, tx + 0.14F, ty + 0.14F, 0.44F, SING_EDGE, light, overlay);
        }

        // Pitch-black circular Event Horizon core (r = 0.78)
        box(pass, vc, pose, cx - 0.68F, -0.68F, -0.34F, cx + 0.68F, 0.68F, 0.34F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, cx - 0.46F, -0.80F, -0.26F, cx + 0.46F, 0.80F, 0.26F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, cx - 0.80F, -0.46F, -0.26F, cx + 0.80F, 0.46F, 0.26F, SING_HORIZON, light, overlay);

        // Swirling multi-layered Black-Hole Vortex inside the gear ring
        if (charged) {
            float rot = time * 2.5F;
            // Blazing white-lavender photon ring (r = 0.95..1.18)
            int pSegs = 12;
            for (int i = 0; i < pSegs; i++) {
                double a0 = rot + 2.0 * Math.PI * i / pSegs;
                double a1 = rot + 2.0 * Math.PI * (i + 1) / pSegs;
                float r0 = 1.04F + 0.08F * (float) Math.sin(time * 4.5F + i);
                float r1 = 1.04F + 0.08F * (float) Math.sin(time * 4.5F + i + 1);
                strutFull(pass, vc, pose,
                        cx + (float) Math.cos(a0) * r0, (float) Math.sin(a0) * r0, 0.0F,
                        cx + (float) Math.cos(a1) * r1, (float) Math.sin(a1) * r1, 0.0F,
                        0.12F, 0.24F, (i % 3 == 0) ? coreRgb : mix(glowRgb, coreRgb, 0.45F), overlay);
            }
            // Rotating bright violet-magenta voxel spiral arms (r = 1.25..1.85)
            for (int arm = 0; arm < 3; arm++) {
                double baseA = rot * 1.15F + arm * (2.0 * Math.PI / 3.0);
                for (int step = 0; step < 5; step++) {
                    double a = baseA + step * 0.38;
                    float rad = 1.24F + step * 0.14F;
                    float sx = cx + (float) Math.cos(a) * rad;
                    float sy = (float) Math.sin(a) * rad;
                    float sz = 0.13F - step * 0.015F;
                    int c = step < 2 ? coreRgb : glowRgb;
                    boxFull(pass, vc, pose, sx - sz, sy - sz, -0.22F, sx + sz, sy + sz, 0.22F, c, overlay);
                }
            }
            // Tight translucent deep-violet inner glow disc
            int deepViolet = mix(glowRgb, 0x260448, 0.50F);
            boxTrans(pass, vc, pose, cx - 1.65F, -1.65F, -0.14F, cx + 1.65F, 1.65F, 0.14F, deepViolet, 105, overlay);
            boxTrans(pass, vc, pose, cx - 1.20F, -1.20F, -0.20F, cx + 1.20F, 1.20F, 0.20F, glowRgb, 85, overlay);
        }

        // Ergonomic obsidian rear grip directly behind the 16-toothed gear ring
        box(pass, vc, pose, -1.96F, -1.25F, -0.44F, -1.42F, 1.25F, 0.44F, SING_DARK, light, overlay);
        box(pass, vc, pose, -1.90F, -1.10F, -0.48F, -1.52F, 1.10F, 0.48F, SING_EDGE, light, overlay);

        // 2. Chunky stepped obsidian split limbs (tipX = -2.5, tipY = 9.0) + inlaid rune nodes
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.85F, s * 2.28F, 0.0F, 2.08F, s * 4.55F, 0.0F, 0.60F, 0.48F, SING_BODY, light, overlay);
            strut(pass, vc, pose, 2.02F, s * 4.50F, 0.0F, 0.48F, s * 7.35F, 0.0F, 0.54F, 0.44F, SING_BODY, light, overlay);
            strut(pass, vc, pose, 0.48F, s * 7.30F, 0.0F, -2.50F, s * 9.05F, 0.0F, 0.46F, 0.38F, SING_EDGE, light, overlay);
            // Dark voxel armor shoulder step
            box(pass, vc, pose, 1.55F, s * 4.52F - 0.42F, -0.54F, 2.38F, s * 4.52F + 0.42F, 0.54F, SING_DARK, light, overlay);
            // Emitter claw tip
            box(pass, vc, pose, -2.98F, s * 8.95F - 0.44F, -0.46F, -2.02F, s * 8.95F + 0.44F, 0.46F, SING_DARK, light, overlay);

            if (charged) {
                // Bright purple inlaid rune nodes along the limbs
                strutFull(pass, vc, pose, 1.66F, s * 4.58F, 0.0F, 0.34F, s * 7.05F, 0.0F, 0.12F, 0.48F, glowRgb, overlay);
                for (int n = 0; n < 3; n++) {
                    float t = 0.22F + n * 0.28F;
                    float nx = 1.92F + (0.50F - 1.92F) * t;
                    float ny = s * (4.55F + (7.25F - 4.55F) * t);
                    boxFull(pass, vc, pose, nx - 0.11F, ny - 0.11F, -0.52F, nx + 0.11F, ny + 0.11F, 0.52F, coreRgb, overlay);
                }
            }

            // 3. 4 Compact Floating Obsidian-Violet Crystal Shards (tight enough to never clip camera)
            float fX = 3.55F + expand;
            float fY = s * (4.55F + bob + expand * 0.30F);
            float bX = -3.35F - expand * 0.35F;
            float bY = s * (4.35F - bob + expand * 0.30F);

            // Front faceted shard
            strut(pass, vc, pose, fX + 0.38F, fY - s * 1.05F, 0.0F, fX - 0.38F, fY + s * 1.25F, 0.0F, 0.36F, 0.30F, SING_BODY, light, overlay);
            box(pass, vc, pose, fX - 0.22F, fY - 0.32F, -0.36F, fX + 0.26F, fY + 0.32F, 0.36F, SING_EDGE, light, overlay);
            // Back faceted shard
            strut(pass, vc, pose, bX - 0.34F, bY - s * 0.95F, 0.0F, bX + 0.34F, bY + s * 1.15F, 0.0F, 0.32F, 0.26F, SING_BODY, light, overlay);
            box(pass, vc, pose, bX - 0.20F, bY - 0.28F, -0.32F, bX + 0.24F, bY + 0.28F, 0.32F, SING_EDGE, light, overlay);

            if (charged) {
                strutFull(pass, vc, pose, fX + 0.14F, fY - s * 0.78F, 0.0F, fX - 0.24F, fY + s * 0.98F, 0.0F, 0.11F, 0.35F, coreRgb, overlay);
                strutFull(pass, vc, pose, bX - 0.12F, bY - s * 0.70F, 0.0F, bX + 0.18F, bY + s * 0.90F, 0.0F, 0.10F, 0.32F, glowRgb, overlay);
            }
        }

        // 4. Delicate curved segmented orbital halo ring (16 thin segments — NO giant slabs!) + 24 pixel motes
        if (charged) {
            int oSegs = 16;
            float rx = 4.05F + expand * 0.65F;
            float ry = 7.45F + expand * 0.35F;
            int haloAlpha = (int) (95 + 35 * pull + 18 * Math.sin(time * 3.8F));
            for (int i = 0; i < oSegs; i++) {
                double a0 = 2.0 * Math.PI * i / oSegs;
                double a1 = 2.0 * Math.PI * (i + 1) / oSegs;
                float ox0 = cx + (float) Math.cos(a0) * rx;
                float oy0 = (float) Math.sin(a0) * ry;
                float ox1 = cx + (float) Math.cos(a1) * rx;
                float oy1 = (float) Math.sin(a1) * ry;
                // Thin core arc + tight translucent shimmer
                strutFull(pass, vc, pose, ox0, oy0, 0.0F, ox1, oy1, 0.0F, 0.055F, 0.055F,
                        i % 2 == 0 ? glowRgb : mix(glowRgb, coreRgb, 0.5F), overlay);
                strutTrans(pass, vc, pose, ox0, oy0, 0.0F, ox1, oy1, 0.0F, 0.12F, 0.12F,
                        glowRgb, haloAlpha, overlay);
            }

            // 24 animated orbiting glowing voxel pixel motes around the shards & black hole
            for (int i = 0; i < 24; i++) {
                double a = time * (i % 2 == 0 ? 0.95F : -0.75F) + i * (2.0 * Math.PI / 24.0);
                float rMul = (i % 3 == 0) ? 0.88F : (i % 3 == 1 ? 1.03F : 1.12F);
                float mx = cx + (float) Math.cos(a) * rx * rMul;
                float my = (float) Math.sin(a) * ry * rMul;
                float mz = (float) Math.sin(a * 3.0 + time * 1.8F) * 0.42F;
                float sz = 0.065F + 0.02F * (float) Math.sin(time * 6.0F + i * 1.3F);
                int c = (i % 4 == 0) ? coreRgb : glowRgb;
                boxFull(pass, vc, pose, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz, c, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.50F, 8.95F, pull, showArrow, charged,
                glowRgb, coreRgb, true, time, overlay);
    }

    // ---- Shared Crisp Plasma Bowstring & Prominent Voxel Energy Arrow ----

    private static void drawPlasmaStringAndArrow(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float tipX, float tipY, float pull, boolean showArrow, boolean charged,
            int glowRgb, int coreRgb, boolean crackling, float time, int overlay
    ) {
        if (!charged) return;

        float nockX = tipX - 3.80F * pull;

        // Sleek plasma bowstring (thin core 0.08 + tight translucent halo 0.17)
        if (crackling) {
            for (int s : new int[]{1, -1}) {
                float sx0 = tipX, sy0 = s * tipY;
                float sx3 = nockX, sy3 = 0.0F;
                float j1 = (float) Math.sin(time * 28.0F + s * 1.7F) * 0.15F;
                float j2 = (float) Math.cos(time * 34.0F - s * 2.3F) * 0.15F;
                float sx1 = sx0 + (sx3 - sx0) * 0.33F + j1;
                float sy1 = sy0 + (sy3 - sy0) * 0.33F;
                float sx2 = sx0 + (sx3 - sx0) * 0.67F + j2;
                float sy2 = sy0 + (sy3 - sy0) * 0.67F;
                strutFull(pass, vc, pose, sx0, sy0, 0.0F, sx1, sy1, 0.0F, 0.08F, 0.08F, coreRgb, overlay);
                strutFull(pass, vc, pose, sx1, sy1, 0.0F, sx2, sy2, 0.0F, 0.08F, 0.08F, coreRgb, overlay);
                strutFull(pass, vc, pose, sx2, sy2, 0.0F, sx3, sy3, 0.0F, 0.08F, 0.08F, coreRgb, overlay);
                strutTrans(pass, vc, pose, sx0, sy0, 0.0F, sx3, sy3, 0.0F, 0.17F, 0.17F, glowRgb, 115, overlay);
            }
        } else {
            for (int s : new int[]{1, -1}) {
                strutFull(pass, vc, pose, tipX, s * tipY, 0.0F, nockX, 0.0F, 0.0F, 0.08F, 0.08F, coreRgb, overlay);
                strutTrans(pass, vc, pose, tipX, s * tipY, 0.0F, nockX, 0.0F, 0.0F, 0.17F, 0.17F, glowRgb, 115, overlay);
            }
        }

        // Prominent stepped voxel energy arrow (always visible when powered, protrudes well past the riser)
        if (showArrow) {
            float arrowLen = 10.6F;
            float tailX = nockX;
            float tipAx = nockX + arrowLen;
            float tipBoost = 1.0F + 0.18F * pull;

            // Bright white-hot inner shaft + tight colored plasma jacket
            boxFull(pass, vc, pose, tailX, -0.14F, -0.14F, tipAx - 1.9F, 0.14F, 0.14F, coreRgb, overlay);
            boxTrans(pass, vc, pose, tailX - 0.10F, -0.26F, -0.26F, tipAx - 1.6F, 0.26F, 0.26F, glowRgb, 120, overlay);

            // Multi-stepped voxel broadhead spearhead (4 crisp stepped tiers on XY & XZ planes)
            float[] stepX0 = {tipAx - 2.30F, tipAx - 1.65F, tipAx - 1.05F, tipAx - 0.45F};
            float[] stepX1 = {tipAx - 1.65F, tipAx - 1.05F, tipAx - 0.45F, tipAx + 0.25F};
            float[] stepW  = {0.68F, 0.50F, 0.34F, 0.18F};
            for (int i = 0; i < 4; i++) {
                float w = stepW[i] * tipBoost;
                int col = i >= 2 ? coreRgb : glowRgb;
                boxFull(pass, vc, pose, stepX0[i], -w, -0.14F, stepX1[i], w, 0.14F, col, overlay);
                boxFull(pass, vc, pose, stepX0[i], -0.14F, -w, stepX1[i], 0.14F, w, col, overlay);
            }
            // Tight outer glow halo around the broadhead
            boxTrans(pass, vc, pose, tipAx - 2.45F, -0.78F * tipBoost, -0.78F * tipBoost,
                    tipAx + 0.35F, 0.78F * tipBoost, 0.78F * tipBoost, glowRgb, (int) (80 + 40 * pull), overlay);

            // Distinct stepped voxel fletching vanes at the nock tail (3 stepped fin bars)
            float[] fX0 = {tailX - 0.05F, tailX + 0.55F, tailX + 1.15F};
            float[] fX1 = {tailX + 0.55F, tailX + 1.15F, tailX + 1.70F};
            float[] fH  = {0.62F, 0.46F, 0.30F};
            for (int i = 0; i < 3; i++) {
                int fc = i == 0 ? coreRgb : glowRgb;
                boxFull(pass, vc, pose, fX0[i], -fH[i], -0.07F, fX1[i], fH[i], 0.07F, fc, overlay);
                boxFull(pass, vc, pose, fX0[i], -0.07F, -fH[i], fX1[i], 0.07F, fH[i], fc, overlay);
            }

            // Orbiting energy ring / spark sliding along the shaft while drawing
            if (pull > 0.25F) {
                float sx = tailX + 2.4F + ((time * 8.0F) % 5.8F);
                float sr = 0.40F + 0.12F * pull;
                boxTrans(pass, vc, pose, sx - 0.14F, -sr, -sr, sx + 0.14F, sr, sr, glowRgb, 125, overlay);
                double oa = time * 10.0F;
                float oy = (float) Math.cos(oa) * sr;
                float oz = (float) Math.sin(oa) * sr;
                boxFull(pass, vc, pose, sx - 0.10F, oy - 0.10F, oz - 0.10F, sx + 0.10F, oy + 0.10F, oz + 0.10F, coreRgb, overlay);
            }
        }
    }

    /** Draws a delicate segmented curved orbital arc between two points using a quadratic Bezier curve. */
    private static void drawCurvedArc(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float x0, float y0, float x2, float y2, float cx, float cy,
            int segments, float coreHalfW, float haloHalfW, int rgb, int alpha, int overlay
    ) {
        float px = x0, py = y0;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            float u = 1.0F - t;
            float qx = u * u * x0 + 2.0F * u * t * cx + t * t * x2;
            float qy = u * u * y0 + 2.0F * u * t * cy + t * t * y2;
            strutFull(pass, vc, pose, px, py, 0.0F, qx, qy, 0.0F, coreHalfW, coreHalfW, rgb, overlay);
            strutTrans(pass, vc, pose, px, py, 0.0F, qx, qy, 0.0F, haloHalfW, haloHalfW, rgb, alpha, overlay);
            px = qx;
            py = qy;
        }
    }

    // ---- Low-level Pure VertexConsumer Primitives ----

    private static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0.0F, 1.0F);
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = Math.round(ar + (br - ar) * t);
        int g = Math.round(ag + (bg - ag) * t);
        int bl = Math.round(ab + (bb - ab) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static void boxFull(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int rgb, int overlay) {
        if (pass != Pass.GLOW) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, LightTexture.FULL_BRIGHT, overlay);
    }

    private static void boxTrans(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 int rgb, int alpha, int overlay) {
        if (pass != Pass.TRANS) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, alpha, LightTexture.FULL_BRIGHT, overlay);
    }

    private static void box(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int rgb, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, light, overlay);
    }

    private static void boxAlpha(VertexConsumer vc, PoseStack.Pose pose,
                                 float x0, float y0, float z0, float x1, float y1, float z1,
                                 int rgb, int alpha, int light, int overlay) {
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        float za = Math.min(z0, z1), zb = Math.max(z0, z1);
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quad(vc, pose, xa, ya, zb, xb, ya, zb, xb, yb, zb, xa, yb, zb, 0, 0, 1, r, g, b, alpha, light, overlay);
        quad(vc, pose, xb, ya, za, xa, ya, za, xa, yb, za, xb, yb, za, 0, 0, -1, r, g, b, alpha, light, overlay);
        quad(vc, pose, xa, yb, zb, xb, yb, zb, xb, yb, za, xa, yb, za, 0, 1, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, xa, ya, za, xb, ya, za, xb, ya, zb, xa, ya, zb, 0, -1, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, xb, ya, zb, xb, ya, za, xb, yb, za, xb, yb, zb, 1, 0, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, xa, ya, za, xa, ya, zb, xa, yb, zb, xa, yb, za, -1, 0, 0, r, g, b, alpha, light, overlay);
    }

    private static void strut(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                              float x0, float y0, float z0, float x1, float y1, float z1,
                              float halfW, float halfZ, int rgb, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        strutAlpha(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, light, overlay);
    }

    private static void strutFull(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                  float x0, float y0, float z0, float x1, float y1, float z1,
                                  float halfW, float halfZ, int rgb, int overlay) {
        if (pass != Pass.GLOW) return;
        strutAlpha(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, LightTexture.FULL_BRIGHT, overlay);
    }

    private static void strutTrans(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, float halfZ, int rgb, int alpha, int overlay) {
        if (pass != Pass.TRANS) return;
        strutAlpha(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, alpha, LightTexture.FULL_BRIGHT, overlay);
    }

    /** Draws an oriented rectangular 3D beam in the XY plane from (x0,y0,z0) to (x1,y1,z1). */
    private static void strutAlpha(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, float halfZ, int rgb, int alpha, int light, int overlay) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4F) return;
        float nx = -dy / len;
        float ny = dx / len;
        float px = nx * halfW;
        float py = ny * halfW;
        float zm = z0 - halfZ;
        float zp = z0 + halfZ;

        float ax0 = x0 - px, ay0 = y0 - py;
        float bx0 = x0 + px, by0 = y0 + py;
        float ax1 = x1 - px, ay1 = y1 - py;
        float bx1 = x1 + px, by1 = y1 + py;

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quad(vc, pose, ax0, ay0, zp, ax1, ay1, zp, bx1, by1, zp, bx0, by0, zp, 0, 0, 1, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zm, bx1, by1, zm, ax1, ay1, zm, ax0, ay0, zm, 0, 0, -1, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp, bx1, by1, zp, bx1, by1, zm, bx0, by0, zm, nx, ny, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, ax0, ay0, zm, ax1, ay1, zm, ax1, ay1, zp, ax0, ay0, zp, -nx, -ny, 0, r, g, b, alpha, light, overlay);
        float ux = dx / len, uy = dy / len;
        quad(vc, pose, ax1, ay1, zp, ax1, ay1, zm, bx1, by1, zm, bx1, by1, zp, ux, uy, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp, bx0, by0, zm, ax0, ay0, zm, ax0, ay0, zp, -ux, -uy, 0, r, g, b, alpha, light, overlay);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz,
                             int r, int g, int b, int a, int light, int overlay) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a).setUv(0, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a).setUv(1, 0).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a).setUv(1, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a).setUv(0, 1).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
