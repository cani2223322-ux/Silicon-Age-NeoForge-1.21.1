package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.BladeType;
import com.sc.equipment.SingularScheme;
import com.sc.item.GreatswordCombatSC.ItemGreatswordSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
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
 * Procedural 3D BEWLR for Silicon Age Two-Handed Energy Greatswords (Variant B - Heavy Armored Claymores):
 * - NANO (T1): matte charcoal-gunmetal beveled twin plates, D-knuckle guard with cyan LEDs, cyan plasma slot.
 * - QUANTUM (T2): pearl-white armored cheek plates with gold rivet clamps, twin glowing cyan cylinder capacitors.
 * - EXO (T3): indigo-slate + warm gold + iridescent violet-pink-blue plasma (NO green), rotating reactor ring guard,
 *   crackling plasma lightning veins across the broad central slot.
 * - SINGULAR (T4): obsidian claymore, 16-toothed gear guard with octagonal black-hole core (all 14 SingularSchemes),
 *   split obsidian plates around a blinding plasma beam, 4 hovering fractured pylons with energy arcs & void motes.
 *
 * Strict sequential 4-pass rendering (SOLID -> GLOW -> GLINT -> TRANS): Sodium/Iris/EMI safe.
 * Pure PoseStack + VertexConsumer rendering.
 */
public final class EnergyGreatswordRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergyGreatswordRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final long START_MS = Util.getMillis();

    // Tier 1: Nano
    private static final int NANO_BODY = 0x2A313C;
    private static final int NANO_DARK = 0x171C23;
    private static final int NANO_TRIM = 0x434E5E;
    private static final int NANO_GLOW = 0x00E5FF;
    private static final int NANO_CORE = 0xE2FCFF;

    // Tier 2: Quantum
    private static final int Q_BODY = 0xDFE7F0;
    private static final int Q_DARK = 0x97A6BA;
    private static final int Q_GOLD = 0xE8BE46;
    private static final int Q_GOLD_D = 0xB38A22;
    private static final int Q_GLOW = 0x40C4FF;
    private static final int Q_CORE = 0xEEFEFF;

    // Tier 3: Exo (canonical indigo-slate + gold + violet-pink-blue; NO green)
    private static final int EXO_BODY = 0x2E2744;
    private static final int EXO_DARK = 0x1B162C;
    private static final int EXO_LIGHT = 0x443A64;
    private static final int EXO_GOLD = 0xE8C14D;
    private static final int EXO_GOLD_D = 0xB88E26;

    // Tier 4: Singular (obsidian void + scheme-tinted plasma)
    private static final int SING_BODY = 0x151022;
    private static final int SING_DARK = 0x0A0712;
    private static final int SING_EDGE = 0x31234C;
    private static final int SING_HORIZON = 0x030108;

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    private EnergyGreatswordRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergyGreatswordRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergyGreatswordRendererSC();
        }
        return instance;
    }

    private static double animTimeSec() {
        return (Util.getMillis() - START_MS) * 0.001D;
    }

    /** Direct render entry for FirstPersonWeaponHandSC (no applyPose transform). */
    public static void renderDirect(
            ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemGreatswordSC gs)) return;
        BladeType type = gs.getBladeType();
        SingularScheme scheme = ItemBladeSC.getScheme(stack);
        boolean powered = ItemBladeSC.isActive(stack);
        double time = animTimeSec();
        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.80F);

        renderSequential(poseStack, buffer, type, powered, stack.hasFoil(), true, glowRgb, coreRgb, time, packedLight, packedOverlay);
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
        if (!(stack.getItem() instanceof ItemGreatswordSC gs)) return;
        BladeType type = gs.getBladeType();
        SingularScheme scheme = ItemBladeSC.getScheme(stack);
        boolean showcase = ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIXED
                || ctx == ItemDisplayContext.GROUND;
        boolean powered = ItemBladeSC.isActive(stack) || showcase;
        boolean directGlint = ctx == ItemDisplayContext.GUI || ctx.firstPerson();
        double time = animTimeSec();
        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.80F);

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, type);
            renderSequential(poseStack, buffer, type, powered, stack.hasFoil(), directGlint, glowRgb, coreRgb, time, packedLight, packedOverlay);
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderSequential(
            PoseStack ps, MultiBufferSource buffer, BladeType type,
            boolean powered, boolean hasFoil, boolean directGlint, int glowRgb, int coreRgb,
            double time, int light, int overlay
    ) {
        renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entitySolid(WHITE_TEX)),
                ps, powered, glowRgb, coreRgb, time, light, overlay);
        if (powered) {
            renderTier(type, Pass.GLOW, buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX)),
                    ps, true, glowRgb, coreRgb, time, light, overlay);
        }
        if (hasFoil) {
            RenderType glintRt = directGlint ? RenderType.entityGlintDirect() : RenderType.entityGlint();
            renderTier(type, Pass.SOLID, buffer.getBuffer(glintRt),
                    ps, powered, glowRgb, coreRgb, time, light, overlay);
        }
        if (powered) {
            renderTier(type, Pass.TRANS, buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false)),
                    ps, true, glowRgb, coreRgb, time, light, overlay);
        }
    }

    private static void renderTier(
            BladeType type, Pass pass, VertexConsumer vc, PoseStack ps,
            boolean powered, int glowRgb, int coreRgb, double time, int light, int overlay
    ) {
        switch (type) {
            case NANO -> renderNano(pass, vc, ps, powered, light, overlay);
            case QUANTUM -> renderQuantum(pass, vc, ps, powered, light, overlay);
            case EXO -> renderExo(pass, vc, ps, powered, glowRgb, coreRgb, time, light, overlay);
            case SINGULAR -> renderSingular(pass, vc, ps, powered, glowRgb, coreRgb, time, light, overlay);
        }
    }

    private static int resolveGlowRgb(BladeType type, SingularScheme scheme, double time) {
        return switch (type) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> {
                float phase = (float) ((time * 0.7D) % 3.0D);
                if (phase < 1.0F) yield mix(0xA855F7, 0xEC4899, phase);
                if (phase < 2.0F) yield mix(0xEC4899, 0x38BDF8, phase - 1.0F);
                yield mix(0x38BDF8, 0xA855F7, phase - 2.0F);
            }
            case SINGULAR -> {
                int base = scheme.swatchArgb() & 0xFFFFFF;
                int alt = mix(base, 0xFF6CF2, 0.34F);
                float wave = 0.5F + 0.5F * (float) Math.sin(time * 2.4D);
                yield mix(base, alt, wave);
            }
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, BladeType type) {
        float tierScale = 1.0F + type.ordinal() * 0.03F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                ps.translate(0.45F, 0.55F, 0.22F);
                ps.mulPose(Axis.YP.rotationDegrees(112.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-12.0F));
                ps.scale(0.030F, 0.030F, 0.030F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.55F, 0.55F, 0.22F);
                ps.mulPose(Axis.YP.rotationDegrees(68.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-12.0F));
                ps.scale(0.030F, 0.030F, 0.030F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(40.0F));
                float s = 0.036F * tierScale;
                ps.scale(s, s, s);
                ps.translate(0.0F, 5.5F, 0.0F);
            }
            case GUI -> {
                ps.translate(0.32F, 0.31F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-42.0F));
                ps.mulPose(Axis.YP.rotationDegrees(18.0F));
                ps.mulPose(Axis.XP.rotationDegrees(8.0F));
                float s = 0.0255F * (1.0F - type.ordinal() * 0.025F);
                ps.scale(s, s, s);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.26F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-32.0F));
                ps.scale(0.028F, 0.028F, 0.028F);
            }
            case FIXED -> {
                ps.translate(0.34F, 0.32F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-42.0F));
                ps.scale(0.025F, 0.025F, 0.025F);
            }
            default -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.scale(0.032F, 0.032F, 0.032F);
            }
        }
    }

    // ==================== TIER 1: NANO (Heavy Matte Beveled Claymore + D-Guard) ====================

    private static void renderNano(Pass pass, VertexConsumer vc, PoseStack ps,
                                   boolean powered, int light, int overlay) {
        PoseStack.Pose p = ps.last();
        // Pommel + wrapped grip
        box(pass, vc, p, -1.6F, -9.2F, -1.4F, 1.6F, -6.8F, 1.4F, NANO_BODY, light, overlay);
        box(pass, vc, p, -1.0F, -7.0F, -1.0F, 1.0F, -1.2F, 1.0F, NANO_DARK, light, overlay);
        for (float ry = -6.0F; ry <= -2.0F; ry += 1.6F) {
            box(pass, vc, p, -1.25F, ry, -1.15F, 1.25F, ry + 0.65F, 1.15F, NANO_TRIM, light, overlay);
        }
        // D-knuckle guard bar
        box(pass, vc, p, 1.1F, -7.6F, -0.8F, 3.3F, -6.4F, 0.8F, NANO_TRIM, light, overlay);
        box(pass, vc, p, 2.5F, -7.0F, -0.75F, 3.7F, 0.2F, 0.75F, NANO_TRIM, light, overlay);
        // Heavy stepped crossguard
        box(pass, vc, p, -4.4F, -1.4F, -1.65F, 4.4F, 1.8F, 1.65F, NANO_BODY, light, overlay);
        box(pass, vc, p, -5.0F, -0.6F, -1.3F, 5.0F, 1.2F, 1.3F, NANO_TRIM, light, overlay);
        // Wide twin beveled claymore plates
        box(pass, vc, p, -3.7F, 1.8F, -1.05F, -1.05F, 24.5F, 1.05F, NANO_BODY, light, overlay);
        box(pass, vc, p, 1.05F, 1.8F, -1.05F, 3.7F, 24.5F, 1.05F, NANO_BODY, light, overlay);
        box(pass, vc, p, -4.15F, 2.6F, -0.58F, -3.45F, 23.8F, 0.58F, NANO_TRIM, light, overlay);
        box(pass, vc, p, 3.45F, 2.6F, -0.58F, 4.15F, 23.8F, 0.58F, NANO_TRIM, light, overlay);
        // Heavy stepped angular tip
        box(pass, vc, p, -3.0F, 24.5F, -0.92F, 3.0F, 26.8F, 0.92F, NANO_BODY, light, overlay);
        box(pass, vc, p, -2.0F, 26.8F, -0.68F, 2.0F, 28.6F, 0.68F, NANO_TRIM, light, overlay);
        box(pass, vc, p, -1.0F, 28.6F, -0.42F, 1.0F, 30.0F, 0.42F, NANO_TRIM, light, overlay);
        // Central backing bridge
        box(pass, vc, p, -1.1F, 1.8F, -0.52F, 1.1F, 24.8F, 0.52F, NANO_DARK, light, overlay);

        if (powered) {
            boxGlow(pass, vc, p, -0.75F, -8.5F, -1.52F, 0.75F, -7.4F, 1.52F, NANO_GLOW, overlay);
            boxGlow(pass, vc, p, -0.75F, -0.45F, -1.78F, 0.75F, 0.95F, 1.78F, NANO_GLOW, overlay);
            // Glowing cyan central spine channel
            boxGlow(pass, vc, p, -0.95F, 2.2F, -0.78F, 0.95F, 24.4F, 0.78F, NANO_GLOW, overlay);
            boxGlow(pass, vc, p, -0.48F, 2.6F, -0.88F, 0.48F, 24.0F, 0.88F, NANO_CORE, overlay);
            boxTrans(pass, vc, p, -1.45F, 1.9F, -1.18F, 1.45F, 24.9F, 1.18F, NANO_GLOW, 80, overlay);
        }
    }

    // ==================== TIER 2: QUANTUM (White Cheek Plates, Gold Rivets, Twin Capacitors) ====================

    private static void renderQuantum(Pass pass, VertexConsumer vc, PoseStack ps,
                                      boolean powered, int light, int overlay) {
        PoseStack.Pose p = ps.last();
        // Gold pommel + pearl-silver ribbed grip
        box(pass, vc, p, -1.75F, -9.8F, -1.45F, 1.75F, -7.6F, 1.45F, Q_GOLD, light, overlay);
        box(pass, vc, p, -1.05F, -7.6F, -1.05F, 1.05F, -1.5F, 1.05F, Q_BODY, light, overlay);
        for (float ry = -6.6F; ry <= -2.2F; ry += 1.5F) {
            box(pass, vc, p, -1.25F, ry, -1.20F, 1.25F, ry + 0.55F, 1.20F, Q_DARK, light, overlay);
        }
        // Gold crossguard frame (narrowed so outer capacitor cylinders remain fully exposed front & back)
        box(pass, vc, p, -3.85F, -1.5F, -1.85F, 3.85F, 2.3F, 1.85F, Q_GOLD, light, overlay);
        box(pass, vc, p, -3.65F, -0.8F, -2.05F, 3.65F, 1.6F, 2.05F, Q_BODY, light, overlay);
        // Thin rear mounting arms linking central guard to outer capacitor clamps
        box(pass, vc, p, -4.95F, 0.1F, -0.55F, -3.85F, 1.5F, 0.55F, Q_GOLD_D, light, overlay);
        box(pass, vc, p, 3.85F, 0.1F, -0.55F, 4.95F, 1.5F, 0.55F, Q_GOLD_D, light, overlay);
        // Twin glowing capacitor housings on outer guard flanks
        for (int s : new int[]{-1, 1}) {
            float cx = s * 4.95F;
            box(pass, vc, p, cx - 1.15F, 2.0F, -1.35F, cx + 1.15F, 3.0F, 1.35F, Q_GOLD_D, light, overlay);
            box(pass, vc, p, cx - 1.15F, -1.4F, -1.35F, cx + 1.15F, -0.4F, 1.35F, Q_GOLD_D, light, overlay);
            if (powered) {
                boxGlow(pass, vc, p, cx - 0.85F, -0.4F, -1.05F, cx + 0.85F, 2.0F, 1.05F, Q_GLOW, overlay);
                boxGlow(pass, vc, p, cx - 0.45F, -0.2F, -1.18F, cx + 0.45F, 1.8F, 1.18F, Q_CORE, overlay);
                boxTrans(pass, vc, p, cx - 1.25F, -0.6F, -1.45F, cx + 1.25F, 2.2F, 1.45F, Q_GLOW, 85, overlay);
            } else {
                box(pass, vc, p, cx - 0.85F, -0.4F, -1.05F, cx + 0.85F, 2.0F, 1.05F, Q_DARK, light, overlay);
            }
        }
        // Broad white armored cheek plates
        box(pass, vc, p, -4.15F, 2.3F, -1.25F, -1.30F, 26.2F, 1.25F, Q_BODY, light, overlay);
        box(pass, vc, p, 1.30F, 2.3F, -1.25F, 4.15F, 26.2F, 1.25F, Q_BODY, light, overlay);
        box(pass, vc, p, -4.65F, 3.6F, -0.68F, -4.05F, 25.4F, 0.68F, Q_DARK, light, overlay);
        box(pass, vc, p, 4.05F, 3.6F, -0.68F, 4.65F, 25.4F, 0.68F, Q_DARK, light, overlay);
        // Gold rivet clamp bands across blade
        for (float cy : new float[]{8.5F, 16.5F, 24.5F}) {
            box(pass, vc, p, -4.45F, cy, -1.48F, -1.55F, cy + 1.35F, 1.48F, Q_GOLD, light, overlay);
            box(pass, vc, p, 1.55F, cy, -1.48F, 4.45F, cy + 1.35F, 1.48F, Q_GOLD, light, overlay);
        }
        // Split white-gold claymore tip
        box(pass, vc, p, -3.35F, 26.2F, -1.05F, -0.95F, 28.8F, 1.05F, Q_BODY, light, overlay);
        box(pass, vc, p, 0.95F, 26.2F, -1.05F, 3.35F, 28.8F, 1.05F, Q_BODY, light, overlay);
        box(pass, vc, p, -2.15F, 28.8F, -0.78F, 2.15F, 30.8F, 0.78F, Q_GOLD, light, overlay);
        box(pass, vc, p, -1.05F, 30.8F, -0.45F, 1.05F, 32.0F, 0.45F, Q_BODY, light, overlay);
        // Backing spine
        box(pass, vc, p, -1.35F, 2.3F, -0.58F, 1.35F, 28.5F, 0.58F, Q_DARK, light, overlay);

        if (powered) {
            boxGlow(pass, vc, p, -1.18F, 2.6F, -0.96F, 1.18F, 28.2F, 0.96F, Q_GLOW, overlay);
            boxGlow(pass, vc, p, -0.58F, 3.0F, -1.08F, 0.58F, 27.8F, 1.08F, Q_CORE, overlay);
            boxTrans(pass, vc, p, -1.70F, 2.2F, -1.40F, 1.70F, 28.9F, 1.40F, Q_GLOW, 85, overlay);
        }
    }

    // ==================== TIER 3: EXO (Reactor Ring Guard + Iridescent Plasma Veins) ====================

    private static void renderExo(Pass pass, VertexConsumer vc, PoseStack ps,
                                  boolean powered, int glowRgb, int coreRgb,
                                  double time, int light, int overlay) {
        PoseStack.Pose p = ps.last();
        // Gold-capped pommel + dark indigo ribbed grip
        box(pass, vc, p, -1.85F, -10.2F, -1.55F, 1.85F, -7.8F, 1.55F, EXO_GOLD, light, overlay);
        box(pass, vc, p, -1.08F, -7.8F, -1.08F, 1.08F, -2.0F, 1.08F, EXO_DARK, light, overlay);
        for (float ry = -6.8F; ry <= -2.6F; ry += 1.4F) {
            box(pass, vc, p, -1.32F, ry, -1.24F, 1.32F, ry + 0.58F, 1.24F, EXO_LIGHT, light, overlay);
        }
        // Massive gold-framed crossguard (side caps staggered past +-5.40F rims to eliminate coplanar Z-fighting)
        box(pass, vc, p, -6.5F, -2.0F, -1.85F, 6.5F, 3.2F, 1.85F, EXO_BODY, light, overlay);
        box(pass, vc, p, -6.85F, -2.24F, -1.45F, -5.41F, 3.44F, 1.45F, EXO_GOLD, light, overlay);
        box(pass, vc, p, 5.41F, -2.24F, -1.45F, 6.85F, 3.44F, 1.45F, EXO_GOLD, light, overlay);
        box(pass, vc, p, -5.4F, 2.75F, -1.98F, 5.4F, 3.45F, 1.98F, EXO_GOLD, light, overlay);
        box(pass, vc, p, -5.4F, -2.25F, -1.98F, 5.4F, -1.55F, 1.98F, EXO_GOLD, light, overlay);
        // Thick reactor ring in guard center
        ps.pushPose();
        try {
            ps.translate(0.0F, 0.60F, 0.0F);
            drawRing(pass, vc, ps.last(), 2.25F, 0.52F, 2.08F, 12, EXO_GOLD, light, overlay, false, 0);
            // Octagonal black-hole core fits cleanly inside inner glow ring chord (0.88 * sqrt(2) = 1.245 < 1.294)
            box(pass, vc, ps.last(), -0.88F, -0.88F, -1.92F, 0.88F, 0.88F, 1.92F, SING_HORIZON, light, overlay);
            ps.pushPose();
            try {
                ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
                box(pass, vc, ps.last(), -0.88F, -0.88F, -1.91F, 0.88F, 0.88F, 1.91F, SING_HORIZON, light, overlay);
            } finally {
                ps.popPose();
            }
            if (powered) {
                ps.mulPose(Axis.ZP.rotationDegrees((float) ((time * 95.0D) % 360.0D)));
                drawRing(pass, vc, ps.last(), 1.65F, 0.30F, 2.18F, 12, glowRgb, LightTexture.FULL_BRIGHT, overlay, true, 0);
                drawRing(pass, vc, ps.last(), 1.95F, 0.58F, 2.30F, 12, glowRgb, 95, overlay, false, 95);
            }
        } finally {
            ps.popPose();
        }
        // Heavy twin-bevel indigo blade plates + gold notched edges
        box(pass, vc, p, -4.55F, 3.45F, -1.30F, -1.55F, 27.6F, 1.30F, EXO_BODY, light, overlay);
        box(pass, vc, p, 1.55F, 3.45F, -1.30F, 4.55F, 27.6F, 1.30F, EXO_BODY, light, overlay);
        box(pass, vc, p, -4.95F, 4.2F, -0.78F, -4.35F, 26.8F, 0.78F, EXO_GOLD_D, light, overlay);
        box(pass, vc, p, 4.35F, 4.2F, -0.78F, 4.95F, 26.8F, 0.78F, EXO_GOLD_D, light, overlay);
        for (float ny = 6.5F; ny <= 25.0F; ny += 5.5F) {
            box(pass, vc, p, -5.20F, ny, -0.92F, -4.35F, ny + 1.4F, 0.92F, EXO_GOLD, light, overlay);
            box(pass, vc, p, 4.35F, ny, -0.92F, 5.20F, ny + 1.4F, 0.92F, EXO_GOLD, light, overlay);
        }
        // Heavy beveled tip
        box(pass, vc, p, -3.55F, 27.6F, -1.08F, 3.55F, 30.2F, 1.08F, EXO_BODY, light, overlay);
        box(pass, vc, p, -2.35F, 30.2F, -0.82F, 2.35F, 32.0F, 0.82F, EXO_GOLD, light, overlay);
        box(pass, vc, p, -1.15F, 32.0F, -0.50F, 1.15F, 33.4F, 0.50F, EXO_GOLD, light, overlay);
        box(pass, vc, p, -1.60F, 3.45F, -0.60F, 1.60F, 27.8F, 0.60F, EXO_DARK, light, overlay);

        if (powered) {
            boxGlow(pass, vc, p, -1.35F, 3.6F, -1.00F, 1.35F, 27.4F, 1.00F, glowRgb, overlay);
            boxGlow(pass, vc, p, -0.65F, 4.0F, -1.12F, 0.65F, 27.0F, 1.12F, coreRgb, overlay);
            // Crackling plasma veins across central energy slot
            for (int i = 0; i < 6; i++) {
                double step = Math.floor(time * 12.0D + i * 2.3D);
                float y0 = 4.6F + i * 3.8F;
                float y1 = y0 + 2.8F;
                float x0 = (float) Math.sin(step * 2.1D) * 1.15F;
                float xm = (float) Math.cos(step * 3.3D + i) * 2.85F;
                float x1 = (float) Math.sin(step * 1.7D + 1.4D) * 1.25F;
                strutGlow(pass, vc, p, x0, y0, 0.0F, xm, (y0 + y1) * 0.5F, 0.0F, 0.22F, 1.42F, glowRgb, overlay);
                strutGlow(pass, vc, p, xm, (y0 + y1) * 0.5F, 0.0F, x1, y1, 0.0F, 0.22F, 1.45F, coreRgb, overlay);
            }
            boxTrans(pass, vc, p, -2.0F, 3.4F, -1.48F, 2.0F, 28.0F, 1.48F, glowRgb, 85, overlay);
        }
    }

    // ==================== TIER 4: SINGULAR (Gear Black-Hole Guard + 4 Floating Pylons) ====================

    private static void renderSingular(Pass pass, VertexConsumer vc, PoseStack ps,
                                       boolean powered, int glowRgb, int coreRgb,
                                       double time, int light, int overlay) {
        PoseStack.Pose p = ps.last();
        // Faceted obsidian pommel + wrapped grip
        box(pass, vc, p, -1.9F, -10.8F, -1.6F, 1.9F, -8.2F, 1.6F, SING_EDGE, light, overlay);
        box(pass, vc, p, -1.10F, -8.2F, -1.10F, 1.10F, -2.8F, 1.10F, SING_DARK, light, overlay);
        for (float ry = -7.2F; ry <= -3.4F; ry += 1.4F) {
            box(pass, vc, p, -1.35F, ry, -1.28F, 1.35F, ry + 0.55F, 1.28F, SING_EDGE, light, overlay);
        }
        // Massive 16-toothed obsidian gear crossguard + black-hole core
        ps.pushPose();
        try {
            ps.translate(0.0F, 0.65F, 0.0F);
            float gearRot = powered ? (float) ((time * 38.0D) % 360.0D) : 0.0F;
            ps.mulPose(Axis.ZP.rotationDegrees(gearRot));
            PoseStack.Pose gp = ps.last();
            drawRing(pass, vc, gp, 3.65F, 0.85F, 2.10F, 16, SING_EDGE, light, overlay, false, 0);
            for (int i = 0; i < 16; i += 2) {
                double a = i * (2.0D * Math.PI / 16.0D);
                float tx = (float) Math.cos(a) * 4.55F;
                float ty = (float) Math.sin(a) * 4.55F;
                box(pass, vc, gp, tx - 0.55F, ty - 0.55F, -1.85F, tx + 0.55F, ty + 0.55F, 1.85F, SING_BODY, light, overlay);
            }
            // Octagonal black-hole horizon core fits inside inner coreRgb ring chord (1.60 * sqrt(2) = 2.263 < 2.337)
            box(pass, vc, gp, -1.60F, -1.60F, -1.95F, 1.60F, 1.60F, 1.95F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
            ps.pushPose();
            try {
                ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
                box(pass, vc, ps.last(), -1.60F, -1.60F, -1.94F, 1.60F, 1.60F, 1.94F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
            } finally {
                ps.popPose();
            }
            if (powered) {
                drawRing(pass, vc, gp, 2.75F, 0.36F, 2.24F, 16, coreRgb, LightTexture.FULL_BRIGHT, overlay, true, 0);
                drawRing(pass, vc, gp, 3.15F, 0.72F, 2.38F, 16, glowRgb, 105, overlay, false, 105);
            }
        } finally {
            ps.popPose();
        }
        // Massive split obsidian claymore plates
        box(pass, vc, p, -4.85F, 4.4F, -1.35F, -1.75F, 29.5F, 1.35F, SING_BODY, light, overlay);
        box(pass, vc, p, 1.75F, 4.4F, -1.35F, 4.85F, 29.5F, 1.35F, SING_BODY, light, overlay);
        box(pass, vc, p, -5.25F, 5.4F, -0.82F, -4.65F, 28.6F, 0.82F, SING_EDGE, light, overlay);
        box(pass, vc, p, 4.65F, 5.4F, -0.82F, 5.25F, 28.6F, 0.82F, SING_EDGE, light, overlay);
        // Split jagged obsidian tip
        box(pass, vc, p, -3.75F, 29.5F, -1.12F, -1.25F, 32.6F, 1.12F, SING_BODY, light, overlay);
        box(pass, vc, p, 1.25F, 29.5F, -1.12F, 3.75F, 32.6F, 1.12F, SING_BODY, light, overlay);
        box(pass, vc, p, -2.55F, 32.6F, -0.78F, -0.85F, 34.8F, 0.78F, SING_EDGE, light, overlay);
        box(pass, vc, p, 0.85F, 32.6F, -0.78F, 2.55F, 34.8F, 0.78F, SING_EDGE, light, overlay);

        // 4 Hovering fractured obsidian-plasma pylons flanking the blade
        float[] pyHeights = {12.5F, 22.8F};
        for (int row = 0; row < 2; row++) {
            for (int side : new int[]{-1, 1}) {
                float bob = (float) Math.sin(time * 2.8D + row * 1.9D + side * 0.9D) * 0.75F;
                float px = side * (6.85F + row * 0.35F);
                float py = pyHeights[row] + bob;
                box(pass, vc, p, px - 0.85F, py - 2.35F, -0.95F, px + 0.85F, py + 2.35F, 0.95F, SING_EDGE, light, overlay);
                if (powered) {
                    boxGlow(pass, vc, p, px - 0.42F, py - 2.65F, -0.62F, px + 0.42F, py + 2.65F, 0.62F, glowRgb, overlay);
                    boxTrans(pass, vc, p, px - 1.15F, py - 2.95F, -1.25F, px + 1.15F, py + 2.95F, 1.25F, glowRgb, 75, overlay);
                    // Arc linking pylon to central void beam
                    float ax = side * 1.65F;
                    float my = py + (float) Math.sin(time * 11.0D + row * 3.1D) * 0.85F;
                    strutGlow(pass, vc, p, px, py, 0.0F, (px + ax) * 0.5F, my, 0.0F, 0.22F, 1.42F, glowRgb, overlay);
                    strutGlow(pass, vc, p, (px + ax) * 0.5F, my, 0.0F, ax, py + 0.4F, 0.0F, 0.22F, 1.45F, coreRgb, overlay);
                }
            }
        }

        if (powered) {
            // Faceted glowing pommel crystal
            boxGlow(pass, vc, p, -1.15F, -12.0F, -1.05F, 1.15F, -10.5F, 1.05F, glowRgb, overlay);
            // Blinding white-core void plasma beam running the full length
            boxGlow(pass, vc, p, -1.55F, 4.4F, -1.08F, 1.55F, 33.4F, 1.08F, glowRgb, overlay);
            boxGlow(pass, vc, p, -0.78F, 4.8F, -1.22F, 0.78F, 33.0F, 1.22F, coreRgb, overlay);
            boxTrans(pass, vc, p, -2.25F, 4.2F, -1.60F, 2.25F, 34.0F, 1.60F, glowRgb, 90, overlay);
            // Orbiting void pixel motes around the blade
            for (int i = 0; i < 16; i++) {
                double a = time * 1.9D + i * (2.0D * Math.PI / 16.0D);
                float mx = (float) Math.cos(a) * 5.85F;
                float mz = (float) Math.sin(a) * 2.65F;
                float my = 7.5F + (i % 8) * 3.1F + (float) Math.sin(time * 2.5D + i) * 0.9F;
                float sz = 0.28F;
                boxGlow(pass, vc, p, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz,
                        i % 2 == 0 ? coreRgb : glowRgb, overlay);
            }
        }
    }

    // ==================== PRIMITIVES ====================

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
                strutGlow(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, halfW, halfZ, rgb, overlay);
            } else {
                strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, halfW, halfZ, rgb, lightOrAlpha, overlay);
            }
        }
    }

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
                            int rgb, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, light, overlay);
    }

    private static void boxGlow(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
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

    private static void strutGlow(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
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

    private static void strutAlpha(VertexConsumer vc, PoseStack.Pose pose,
                                   float x0, float y0, float z0, float x1, float y1, float z1,
                                   float halfW, float halfZ, int rgb, int alpha, int light, int overlay) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4F) return;
        float ux = dx / len;
        float uy = dy / len;
        float nx = -uy;
        float ny = ux;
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
