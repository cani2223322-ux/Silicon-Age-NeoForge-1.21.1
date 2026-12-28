package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.BladeType;
import com.sc.equipment.SingularScheme;
import com.sc.item.PoweredCombatToolsSC.BladeForm;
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
 * High-fidelity shader-safe & Sodium-safe 3D BEWLR for Silicon Age Energy Blades
 * (Variant F - One-Handed Angular Sci-Fi Tech-Falchions with hollow core windows):
 * - NANO (T1): matte charcoal-gunmetal angular falchion, rectangular hollow core window
 *   housing a glowing cyan plasma rod, and sharp cyan beveled cutting edge.
 * - QUANTUM (T2): pearl-white titanium & warm gold falchion, hollow geometric gold diamond guard
 *   with cyan aperture, elongated core window, and bright sky-cyan forward-swept edge.
 * - EXO (T3): canonical Exo Armor palette (deep indigo-slate + warm gold + animated violet-pink-blue)
 *   with open reactor ring guard, glowing core slot, and 2 floating angular indigo-gold blade wedges.
 * - SINGULAR (T4): obsidian void-falchion, 16-toothed gear ring holding a swirling black-hole vortex,
 *   hollow white-violet void core window, 4 sharp floating obsidian-violet crystal wedges linked by
 *   delicate curved energy arcs, and 24 orbiting pixel motes (supports all 14 SingularSchemes).
 *
 * Strict sequential 3-pass rendering (SOLID -> GLOW -> TRANS): never holds two non-fixed
 * VertexConsumers simultaneously (prevents IllegalStateException: Not building! on 1.21.1 + Sodium/EMI).
 * Pure PoseStack + VertexConsumer rendering.
 */
public final class EnergyBladeRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergyBladeRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");

    // Tier 1: Nano (matte carbon-gunmetal + cyan)
    private static final int NANO_BODY = 0x2A313C;
    private static final int NANO_DARK = 0x171C23;
    private static final int NANO_TRIM = 0x434E5E;
    private static final int NANO_GLOW = 0x00E5FF;
    private static final int NANO_CORE = 0xE2FCFF;

    // Tier 2: Quantum (pearl titanium + warm gold + sky cyan)
    private static final int Q_BODY = 0xDFE7F0;
    private static final int Q_DARK = 0x97A6BA;
    private static final int Q_GOLD = 0xE8BE46;
    private static final int Q_GOLD_D = 0xB38A22;
    private static final int Q_GLOW = 0x40C4FF;
    private static final int Q_CORE = 0xEEFEFF;

    // Tier 3: Exo (strictly canonical Exo Armor palette - indigo-slate + warm gold + iridescent violet-pink-blue)
    private static final int EXO_BODY = 0x2E2744;
    private static final int EXO_DARK = 0x1B162C;
    private static final int EXO_LIGHT = 0x443A64;
    private static final int EXO_GOLD = 0xE8C14D;
    private static final int EXO_GOLD_D = 0xB88E26;

    // Tier 4: Singular (obsidian void + scheme-tinted vortex plasma)
    private static final int SING_BODY = 0x151022;
    private static final int SING_DARK = 0x0A0712;
    private static final int SING_EDGE = 0x31234C;
    private static final int SING_HORIZON = 0x030108;

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    private EnergyBladeRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergyBladeRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergyBladeRendererSC();
        }
        return instance;
    }

    public static float gripOffsetY(BladeType type) {
        return switch (type) {
            case NANO -> -3.30F;
            case QUANTUM -> -3.50F;
            case EXO -> -3.60F;
            case SINGULAR -> -3.70F;
        };
    }

    /**
     * Renders the 3D Energy Blade directly in the caller's PoseStack (no applyPose transform).
     * Used by FirstPersonWeaponHandSC so the player's armored hand and blade share one rigid fist pivot.
     * Strict sequential 3-pass rendering (SOLID -> GLOW -> TRANS).
     */
    public static void renderDirect(
            ItemStack stack, PoseStack poseStack, MultiBufferSource buffer,
            int packedLight, int packedOverlay
    ) {
        if (!(stack.getItem() instanceof ItemBladeSC blade)) return;
        BladeType type = blade.getBladeType();
        SingularScheme scheme = ItemBladeSC.getScheme(stack);
        BladeForm form = ItemBladeSC.getForm(stack);
        boolean powered = ItemBladeSC.isActive(stack);

        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.80F);

        PoseStack.Pose pose = poseStack.last();
        renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entitySolid(WHITE_TEX)),
                pose, powered, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
        if (powered) {
            renderTier(type, Pass.GLOW, buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX)),
                    pose, true, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
        }
        if (stack.hasFoil()) {
            renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entityGlintDirect()),
                    pose, powered, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
        }
        if (powered) {
            renderTier(type, Pass.TRANS, buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false)),
                    pose, true, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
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
        if (!(stack.getItem() instanceof ItemBladeSC blade)) return;

        BladeType type = blade.getBladeType();
        SingularScheme scheme = ItemBladeSC.getScheme(stack);
        BladeForm form = ItemBladeSC.getForm(stack);
        boolean activeInWorld = ItemBladeSC.isActive(stack);
        boolean showcase = ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIXED
                || ctx == ItemDisplayContext.GROUND;
        boolean poweredVisual = activeInWorld || showcase;

        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.80F);

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, type);
            PoseStack.Pose pose = poseStack.last();

            renderTier(type, Pass.SOLID, buffer.getBuffer(RenderType.entitySolid(WHITE_TEX)),
                    pose, poweredVisual, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
            if (poweredVisual) {
                renderTier(type, Pass.GLOW, buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX)),
                        pose, true, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
            }
            if (stack.hasFoil()) {
                boolean directGlint = ctx == ItemDisplayContext.GUI || ctx.firstPerson();
                RenderType glintRt = directGlint ? RenderType.entityGlintDirect() : RenderType.entityGlint();
                renderTier(type, Pass.SOLID, buffer.getBuffer(glintRt),
                        pose, poweredVisual, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
            }
            if (poweredVisual) {
                renderTier(type, Pass.TRANS, buffer.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false)),
                        pose, true, form, glowRgb, coreRgb, time, packedLight, packedOverlay);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static void renderTier(
            BladeType type, Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            boolean powered, BladeForm form, int glowRgb, int coreRgb,
            float time, int light, int overlay
    ) {
        switch (type) {
            case NANO -> renderNano(pass, vc, pose, powered, time, light, overlay);
            case QUANTUM -> renderQuantum(pass, vc, pose, powered, time, light, overlay);
            case EXO -> renderExo(pass, vc, pose, powered, glowRgb, coreRgb, time, light, overlay);
            case SINGULAR -> renderSingular(pass, vc, pose, powered, form, glowRgb, coreRgb, time, light, overlay);
        }
    }

    private static int resolveGlowRgb(BladeType type, SingularScheme scheme, float time) {
        return switch (type) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> {
                // Smooth iridescent Exo armor glow cycle: violet -> neon pink -> electric blue
                float phase = (time * 1.4F) % 3.0F;
                if (phase < 1.0F) yield mix(0xB858FF, 0xFF6AE8, phase);
                if (phase < 2.0F) yield mix(0xFF6AE8, 0x6A86FF, phase - 1.0F);
                yield mix(0x6A86FF, 0xB858FF, phase - 2.0F);
            }
            case SINGULAR -> {
                int base = scheme.swatchArgb() & 0xFFFFFF;
                int alt = mix(base, 0xFF6CF2, 0.36F);
                float wave = 0.5F + 0.5F * (float) Math.sin(time * 2.5F);
                yield mix(base, alt, wave);
            }
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, BladeType type) {
        float tierLenBoost = 1.0F + type.ordinal() * 0.02F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                // Full blade visible in 3/4 view (pommel, grip, core ring, hollow window, wedges & tip)
                ps.translate(0.42F, 0.68F, 0.18F);
                ps.mulPose(Axis.YP.rotationDegrees(118.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-8.0F));
                ps.mulPose(Axis.XP.rotationDegrees(-6.0F));
                float s = 0.031F;
                ps.scale(s, s, s);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.58F, 0.68F, 0.18F);
                ps.mulPose(Axis.YP.rotationDegrees(62.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-8.0F));
                ps.mulPose(Axis.XP.rotationDegrees(-6.0F));
                float s = 0.031F;
                ps.scale(s, s, s);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(40.0F));
                float s = 0.042F * tierLenBoost;
                ps.scale(s, s, s);
                ps.translate(0.0F, -gripOffsetY(type), 0.0F);
            }
            case GUI -> {
                // Crisp angled showcase with subtle 3D tilt so bevels & core window pop cleanly
                ps.translate(0.36F, 0.34F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-40.0F));
                ps.mulPose(Axis.YP.rotationDegrees(18.0F));
                ps.mulPose(Axis.XP.rotationDegrees(6.0F));
                float s = 0.041F * (1.0F - type.ordinal() * 0.02F);
                ps.scale(s, s, s);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.30F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-28.0F));
                ps.scale(0.036F, 0.036F, 0.036F);
            }
            case FIXED -> {
                ps.translate(0.42F, 0.32F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-40.0F));
                ps.mulPose(Axis.YP.rotationDegrees(12.0F));
                ps.scale(0.042F, 0.042F, 0.042F);
            }
            default -> {
                ps.translate(0.50F, 0.34F, 0.50F);
                ps.scale(0.042F, 0.042F, 0.042F);
            }
        }
    }

    // ---- TIER 1: NANO ANGULAR TECH-FALCHION ----

    private static void renderNano(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            boolean powered, float time, int light, int overlay
    ) {
        // Pommel with cyan chevron tip
        box(pass, vc, pose, -0.78F, -6.20F, -0.44F, 0.78F, -5.35F, 0.44F, NANO_TRIM, light, overlay);
        box(pass, vc, pose, -0.52F, -6.58F, -0.32F, 0.52F, -6.20F, 0.32F, NANO_DARK, light, overlay);
        if (powered) {
            boxFull(pass, vc, pose, -0.46F, -6.70F, -0.18F, 0.46F, -6.48F, 0.18F, NANO_GLOW, overlay);
        }

        // Ergonomic matte dark charcoal handle
        box(pass, vc, pose, -0.48F, -5.35F, -0.34F, 0.48F, -1.25F, 0.34F, NANO_DARK, light, overlay);
        for (float ry = -4.65F; ry <= -1.85F; ry += 0.90F) {
            box(pass, vc, pose, -0.54F, ry, -0.38F, 0.54F, ry + 0.28F, 0.38F, NANO_BODY, light, overlay);
        }

        // Angular beveled crossguard
        box(pass, vc, pose, -1.82F, -1.25F, -0.46F, 1.82F, -0.25F, 0.46F, NANO_BODY, light, overlay);
        box(pass, vc, pose, -1.55F, -0.25F, -0.42F, 1.55F, 0.30F, 0.42F, NANO_TRIM, light, overlay);

        // Falchion blade heel (below hollow window)
        box(pass, vc, pose, -1.48F, 0.30F, -0.32F, 1.18F, 2.35F, 0.32F, NANO_BODY, light, overlay);
        // Side frames flanking the rectangular hollow cutout core window (y: 2.35..8.45, x: -0.58..+0.44)
        box(pass, vc, pose, -1.48F, 2.35F, -0.32F, -0.58F, 8.45F, 0.32F, NANO_BODY, light, overlay);
        box(pass, vc, pose, 0.44F, 2.35F, -0.32F, 1.18F, 8.45F, 0.32F, NANO_BODY, light, overlay);
        // Recessed bevel frame accents
        box(pass, vc, pose, -1.62F, 1.95F, -0.36F, -1.32F, 8.95F, 0.36F, NANO_DARK, light, overlay);
        // Upper blade body above hollow window up to angular forward-swept point
        box(pass, vc, pose, -1.48F, 8.45F, -0.30F, 1.18F, 11.40F, 0.30F, NANO_BODY, light, overlay);
        // Stepped angular falchion tip clipping upward toward +X
        box(pass, vc, pose, -1.02F, 11.40F, -0.28F, 1.24F, 12.65F, 0.28F, NANO_BODY, light, overlay);
        box(pass, vc, pose, -0.42F, 12.65F, -0.24F, 1.32F, 13.75F, 0.24F, NANO_BODY, light, overlay);
        box(pass, vc, pose, 0.22F, 13.75F, -0.20F, 1.38F, 14.70F, 0.20F, NANO_TRIM, light, overlay);
        box(pass, vc, pose, 0.78F, 14.70F, -0.15F, 1.44F, 15.55F, 0.15F, NANO_TRIM, light, overlay);

        // Glowing cyan plasma rod suspended inside the hollow core window + razor bevel edge
        if (powered) {
            float pulse = 0.03F * (float) Math.sin(time * 5.0F);
            boxFull(pass, vc, pose, -0.28F, 2.55F, -0.14F, 0.14F, 8.25F, 0.14F, NANO_GLOW, overlay);
            boxFull(pass, vc, pose, -0.14F, 2.75F, -0.18F, 0.00F, 8.05F, 0.18F, NANO_CORE, overlay);
            boxTrans(pass, vc, pose, -0.48F - pulse, 2.40F, -0.26F, 0.34F + pulse, 8.40F, 0.26F, NANO_GLOW, 110, overlay);

            // Sharp glowing cyan cutting edge along +X and forward-swept point
            boxFull(pass, vc, pose, 1.12F, 0.45F, -0.14F, 1.48F, 11.45F, 0.14F, NANO_GLOW, overlay);
            boxFull(pass, vc, pose, 1.36F, 0.65F, -0.07F, 1.60F, 11.50F, 0.07F, NANO_CORE, overlay);
            strutFull(pass, vc, pose, 1.30F, 11.35F, 0.0F, 1.44F, 15.65F, 0.0F, 0.24F, 0.13F, NANO_GLOW, overlay);
            strutFull(pass, vc, pose, -1.02F, 11.55F, 0.0F, 1.42F, 15.65F, 0.0F, 0.14F, 0.24F, NANO_GLOW, overlay);
            strutFull(pass, vc, pose, 1.44F, 11.45F, 0.0F, 1.54F, 15.70F, 0.0F, 0.09F, 0.09F, NANO_CORE, overlay);
            boxTrans(pass, vc, pose, 1.02F, 0.35F, -0.26F, 1.72F, 11.55F, 0.26F, NANO_GLOW, 85, overlay);
            strutTrans(pass, vc, pose, 1.24F, 11.35F, 0.0F, 1.52F, 16.25F, 0.0F, 0.36F, 0.22F, NANO_GLOW, 85, overlay);
        } else {
            // Unpowered muted cyan bevel line
            box(pass, vc, pose, 1.16F, 0.55F, -0.12F, 1.42F, 11.40F, 0.12F, 0x1E4E58, light, overlay);
            box(pass, vc, pose, -0.20F, 2.75F, -0.12F, 0.08F, 8.05F, 0.12F, 0x183E46, light, overlay);
        }
    }

    // ---- TIER 2: QUANTUM ANGULAR TECH-FALCHION ----

    private static void renderQuantum(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            boolean powered, float time, int light, int overlay
    ) {
        // Pommel: gold collar + faceted glowing cyan crystal tip
        box(pass, vc, pose, -0.82F, -6.10F, -0.44F, 0.82F, -5.30F, 0.44F, Q_GOLD, light, overlay);
        box(pass, vc, pose, -0.58F, -6.58F, -0.32F, 0.58F, -6.10F, 0.32F, Q_GOLD_D, light, overlay);
        if (powered) {
            boxFull(pass, vc, pose, -0.44F, -7.12F, -0.22F, 0.44F, -6.48F, 0.22F, Q_GLOW, overlay);
            boxFull(pass, vc, pose, -0.22F, -7.52F, -0.14F, 0.22F, -7.08F, 0.14F, Q_CORE, overlay);
        } else {
            box(pass, vc, pose, -0.38F, -7.18F, -0.20F, 0.38F, -6.48F, 0.20F, Q_DARK, light, overlay);
        }

        // Pearl-white titanium grip
        box(pass, vc, pose, -0.48F, -5.30F, -0.35F, 0.48F, -1.75F, 0.35F, Q_BODY, light, overlay);
        box(pass, vc, pose, -0.54F, -1.85F, -0.40F, 0.54F, -1.35F, 0.40F, Q_GOLD_D, light, overlay);

        // Signature hollow geometric gold diamond guard (center 0, -0.2)
        strut(pass, vc, pose, 0.0F, -1.85F, 0.0F, 1.92F, -0.20F, 0.0F, 0.32F, 0.46F, Q_GOLD, light, overlay);
        strut(pass, vc, pose, 1.92F, -0.20F, 0.0F, 0.0F, 1.48F, 0.0F, 0.32F, 0.46F, Q_GOLD, light, overlay);
        strut(pass, vc, pose, 0.0F, 1.48F, 0.0F, -1.92F, -0.20F, 0.0F, 0.32F, 0.46F, Q_GOLD, light, overlay);
        strut(pass, vc, pose, -1.92F, -0.20F, 0.0F, 0.0F, -1.85F, 0.0F, 0.32F, 0.46F, Q_GOLD, light, overlay);
        if (powered) {
            boxFull(pass, vc, pose, -0.48F, -0.68F, -0.20F, 0.48F, 0.30F, 0.20F, Q_GLOW, overlay);
            boxFull(pass, vc, pose, -0.24F, -0.44F, -0.26F, 0.24F, 0.06F, 0.26F, Q_CORE, overlay);
            boxTrans(pass, vc, pose, -0.92F, -1.08F, -0.28F, 0.92F, 0.68F, 0.28F, Q_GLOW, 105, overlay);
        }

        // Crisp pearl-white angular falchion blade around gold-trimmed hollow core window (y: 1.55..10.2)
        box(pass, vc, pose, -1.62F, 1.05F, -0.34F, 1.30F, 1.85F, 0.34F, Q_BODY, light, overlay);
        // Back & front armor flanks around the core cutout (x: -0.62..+0.44)
        box(pass, vc, pose, -1.62F, 1.85F, -0.34F, -0.62F, 10.20F, 0.34F, Q_BODY, light, overlay);
        box(pass, vc, pose, 0.44F, 1.85F, -0.34F, 1.30F, 10.20F, 0.34F, Q_BODY, light, overlay);
        // Ornate warm gold frame outlining the core cutout
        box(pass, vc, pose, -0.78F, 1.75F, -0.38F, -0.58F, 10.32F, 0.38F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 0.40F, 1.75F, -0.38F, 0.60F, 10.32F, 0.38F, Q_GOLD, light, overlay);
        box(pass, vc, pose, -0.78F, 10.12F, -0.38F, 0.60F, 10.50F, 0.38F, Q_GOLD, light, overlay);

        // Stepped white titanium angular tip
        box(pass, vc, pose, -1.62F, 10.20F, -0.32F, 1.32F, 12.10F, 0.32F, Q_BODY, light, overlay);
        box(pass, vc, pose, -1.08F, 12.10F, -0.28F, 1.38F, 13.45F, 0.28F, Q_BODY, light, overlay);
        box(pass, vc, pose, -0.38F, 13.45F, -0.24F, 1.44F, 14.65F, 0.24F, Q_BODY, light, overlay);
        box(pass, vc, pose, 0.32F, 14.65F, -0.18F, 1.50F, 15.70F, 0.18F, Q_BODY, light, overlay);
        box(pass, vc, pose, 0.88F, 15.70F, -0.14F, 1.56F, 16.55F, 0.14F, Q_DARK, light, overlay);

        if (powered) {
            float pulse = 0.03F * (float) Math.sin(time * 4.5F);
            // Radiant sky-cyan plasma beam inside hollow core slot
            boxFull(pass, vc, pose, -0.34F, 1.85F, -0.16F, 0.16F, 10.10F, 0.16F, Q_GLOW, overlay);
            boxFull(pass, vc, pose, -0.18F, 2.15F, -0.20F, 0.00F, 9.85F, 0.20F, Q_CORE, overlay);
            boxTrans(pass, vc, pose, -0.54F - pulse, 1.80F, -0.28F, 0.36F + pulse, 10.15F, 0.28F, Q_GLOW, 115, overlay);

            // Blazing forward-swept sky-cyan razor edge
            boxFull(pass, vc, pose, 1.24F, 0.90F, -0.15F, 1.66F, 12.15F, 0.15F, Q_GLOW, overlay);
            boxFull(pass, vc, pose, 1.50F, 1.05F, -0.07F, 1.78F, 12.20F, 0.07F, Q_CORE, overlay);
            strutFull(pass, vc, pose, 1.44F, 12.05F, 0.0F, 1.58F, 16.65F, 0.0F, 0.26F, 0.14F, Q_GLOW, overlay);
            strutFull(pass, vc, pose, -1.08F, 12.25F, 0.0F, 1.56F, 16.65F, 0.0F, 0.14F, 0.25F, Q_GLOW, overlay);
            strutFull(pass, vc, pose, 1.58F, 12.15F, 0.0F, 1.68F, 16.70F, 0.0F, 0.09F, 0.09F, Q_CORE, overlay);
            boxTrans(pass, vc, pose, 1.12F, 0.80F, -0.28F, 1.90F, 12.25F, 0.28F, Q_GLOW, 90, overlay);
            strutTrans(pass, vc, pose, 1.38F, 12.05F, 0.0F, 1.68F, 17.25F, 0.0F, 0.38F, 0.22F, Q_GLOW, 90, overlay);
        } else {
            box(pass, vc, pose, 1.28F, 1.00F, -0.12F, 1.54F, 12.10F, 0.12F, 0x3D6D82, light, overlay);
        }
    }

    // ---- TIER 3: EXO ANGULAR TECH-FALCHION (CANONICAL EXO ARMOR PALETTE, ZERO GREEN) ----

    private static void renderExo(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            boolean powered, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 3.1F) * 0.20F;

        // Stepped indigo-and-gold pommel
        box(pass, vc, pose, -0.88F, -6.20F, -0.44F, 0.88F, -5.40F, 0.44F, EXO_GOLD, light, overlay);
        box(pass, vc, pose, -0.56F, -6.78F, -0.34F, 0.56F, -6.20F, 0.34F, EXO_BODY, light, overlay);
        box(pass, vc, pose, -0.34F, -7.12F, -0.22F, 0.34F, -6.78F, 0.22F, EXO_GOLD_D, light, overlay);

        // Indigo grip with warm gold vertical front/back inlay bar
        box(pass, vc, pose, -0.48F, -5.40F, -0.35F, 0.48F, -1.85F, 0.35F, EXO_DARK, light, overlay);
        box(pass, vc, pose, -0.18F, -5.30F, -0.40F, 0.18F, -1.95F, 0.40F, EXO_GOLD, light, overlay);

        // 1. Open Reactor Ring Guard embedded at blade heel (cx = 0, cy = -0.15, r = 1.65)
        float cx = 0.0F, cy = -0.15F;
        int segs = 10;
        float rOuter = 1.68F;
        float rInner = 1.18F;
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs;
            double a1 = 2.0 * Math.PI * (i + 1) / segs;
            float x0 = cx + (float) Math.cos(a0) * rOuter;
            float y0 = cy + (float) Math.sin(a0) * rOuter;
            float x1 = cx + (float) Math.cos(a1) * rOuter;
            float y1 = cy + (float) Math.sin(a1) * rOuter;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.34F, 0.48F, EXO_BODY, light, overlay);
            // Gold bezel outer studs
            if (i % 2 == 0) {
                float gx = cx + (float) Math.cos(a0) * (rOuter + 0.16F);
                float gy = cy + (float) Math.sin(a0) * (rOuter + 0.16F);
                box(pass, vc, pose, gx - 0.18F, gy - 0.18F, -0.54F, gx + 0.18F, gy + 0.18F, 0.54F, EXO_GOLD, light, overlay);
            }
            if (powered) {
                float ix0 = cx + (float) Math.cos(a0) * rInner;
                float iy0 = cy + (float) Math.sin(a0) * rInner;
                float ix1 = cx + (float) Math.cos(a1) * rInner;
                float iy1 = cy + (float) Math.sin(a1) * rInner;
                int segCol = (i % 2 == 0) ? glowRgb : mix(glowRgb, coreRgb, 0.45F);
                strutFull(pass, vc, pose, ix0, iy0, 0.0F, ix1, iy1, 0.0F, 0.14F, 0.32F, segCol, overlay);
            }
        }
        if (powered) {
            // Spinning iridescent vortex sparks inside reactor ring
            float rot = time * 2.8F;
            for (int k = 0; k < 4; k++) {
                double a = rot + k * (Math.PI * 0.5);
                float px = cx + (float) Math.cos(a) * 0.72F;
                float py = cy + (float) Math.sin(a) * 0.72F;
                boxFull(pass, vc, pose, px - 0.14F, py - 0.14F, -0.20F, px + 0.14F, py + 0.14F, 0.20F,
                        k % 2 == 0 ? coreRgb : glowRgb, overlay);
            }
            boxTrans(pass, vc, pose, cx - 1.05F, cy - 1.05F, -0.14F, cx + 1.05F, cy + 1.05F, 0.14F, glowRgb, 95, overlay);
            boxTrans(pass, vc, pose, cx - 0.52F, cy - 0.52F, -0.22F, cx + 0.52F, cy + 0.52F, 0.22F, coreRgb, 155, overlay);
        }

        // 2. Angular deep indigo-slate falchion blade body with warm gold spine & core window
        box(pass, vc, pose, -1.68F, 1.45F, -0.35F, 1.38F, 2.35F, 0.35F, EXO_BODY, light, overlay);
        // Armor cheeks flanking hollow core slot (y: 2.35..10.90, x: -0.60..+0.44)
        box(pass, vc, pose, -1.68F, 2.35F, -0.35F, -0.60F, 10.90F, 0.35F, EXO_BODY, light, overlay);
        box(pass, vc, pose, 0.44F, 2.35F, -0.35F, 1.38F, 10.90F, 0.35F, EXO_LIGHT, light, overlay);
        // Gold vertical spine strip along core slot
        box(pass, vc, pose, -0.78F, 2.15F, -0.40F, -0.56F, 11.10F, 0.40F, EXO_GOLD, light, overlay);
        box(pass, vc, pose, 0.40F, 2.15F, -0.40F, 0.62F, 11.10F, 0.40F, EXO_GOLD_D, light, overlay);
        // Upper stepped angular falchion blade & hooked tip
        box(pass, vc, pose, -1.68F, 10.90F, -0.32F, 1.42F, 12.80F, 0.32F, EXO_BODY, light, overlay);
        box(pass, vc, pose, -1.10F, 12.80F, -0.28F, 1.48F, 14.35F, 0.28F, EXO_LIGHT, light, overlay);
        box(pass, vc, pose, -0.35F, 14.35F, -0.24F, 1.54F, 15.80F, 0.24F, EXO_BODY, light, overlay);
        box(pass, vc, pose, 0.45F, 15.80F, -0.18F, 1.60F, 17.20F, 0.18F, EXO_GOLD, light, overlay);

        // 3. Two detached floating angular indigo-gold blade wedges extending the tip silhouette
        float wBob = bob;
        // Back-left floating wedge (swept down-left from tip)
        strut(pass, vc, pose, -2.15F, 11.75F + wBob, 0.0F, -1.05F, 15.65F + wBob, 0.0F, 0.34F, 0.28F, EXO_BODY, light, overlay);
        strut(pass, vc, pose, -2.42F, 11.65F + wBob, 0.0F, -1.28F, 15.75F + wBob, 0.0F, 0.14F, 0.32F, EXO_GOLD, light, overlay);
        // Front-right floating wedge (swept upward beside the cutting tip)
        strut(pass, vc, pose, 2.72F, 11.55F - wBob, 0.0F, 2.05F, 15.95F - wBob, 0.0F, 0.34F, 0.28F, EXO_BODY, light, overlay);
        strut(pass, vc, pose, 3.00F, 11.45F - wBob, 0.0F, 2.30F, 16.05F - wBob, 0.0F, 0.14F, 0.32F, EXO_GOLD, light, overlay);

        if (powered) {
            int altGlow = mix(glowRgb, 0x6A86FF, 0.42F);
            // Iridescent plasma core rod inside hollow slot
            boxFull(pass, vc, pose, -0.34F, 2.45F, -0.16F, 0.18F, 10.80F, 0.16F, glowRgb, overlay);
            boxFull(pass, vc, pose, -0.16F, 2.70F, -0.21F, 0.02F, 10.55F, 0.21F, coreRgb, overlay);
            boxTrans(pass, vc, pose, -0.54F, 2.30F, -0.28F, 0.38F, 10.95F, 0.28F, glowRgb, 115, overlay);

            // Iridescent plasma cutting edge + hooked point
            boxFull(pass, vc, pose, 1.32F, 1.30F, -0.16F, 1.76F, 12.85F, 0.16F, glowRgb, overlay);
            boxFull(pass, vc, pose, 1.56F, 1.45F, -0.07F, 1.88F, 12.90F, 0.07F, coreRgb, overlay);
            strutFull(pass, vc, pose, 1.52F, 12.75F, 0.0F, 1.64F, 17.30F, 0.0F, 0.28F, 0.14F, glowRgb, overlay);
            strutFull(pass, vc, pose, -1.10F, 12.95F, 0.0F, 1.62F, 17.30F, 0.0F, 0.15F, 0.25F, glowRgb, overlay);
            strutFull(pass, vc, pose, 1.66F, 12.85F, 0.0F, 1.76F, 17.35F, 0.0F, 0.09F, 0.09F, coreRgb, overlay);
            boxTrans(pass, vc, pose, 1.20F, 1.20F, -0.28F, 1.98F, 12.95F, 0.28F, altGlow, 90, overlay);
            strutTrans(pass, vc, pose, 1.46F, 12.75F, 0.0F, 1.78F, 17.80F, 0.0F, 0.40F, 0.22F, altGlow, 88, overlay);

            // Inner glowing energy edges on floating wedges + delicate arcs to blade
            strutFull(pass, vc, pose, -1.82F, 11.95F + wBob, 0.0F, -0.82F, 15.45F + wBob, 0.0F, 0.11F, 0.30F, glowRgb, overlay);
            strutFull(pass, vc, pose, 2.40F, 11.75F - wBob, 0.0F, 1.82F, 15.65F - wBob, 0.0F, 0.11F, 0.30F, glowRgb, overlay);
            drawCurvedArc(pass, vc, pose, -1.85F, 12.0F + wBob, -1.65F, 9.6F, -2.35F, 10.6F,
                    4, 0.05F, 0.10F, glowRgb, 105, overlay);
            drawCurvedArc(pass, vc, pose, 2.40F, 11.8F - wBob, 1.70F, 9.4F, 2.65F, 10.3F,
                    4, 0.05F, 0.10F, coreRgb, 105, overlay);

            // 12 animated pixel motes around Exo blade tip & ring
            for (int i = 0; i < 12; i++) {
                double a = time * 1.3F + i * (2.0 * Math.PI / 12.0);
                float mx = (float) Math.cos(a) * (2.35F + 0.35F * (float) Math.sin(time * 2.2F + i));
                float my = 10.8F + (float) Math.sin(a) * 5.8F;
                float mz = (float) Math.sin(a * 2.0 + time) * 0.36F;
                float sz = 0.09F + 0.02F * (float) Math.sin(time * 5.0F + i);
                boxFull(pass, vc, pose, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz,
                        i % 3 == 0 ? coreRgb : glowRgb, overlay);
            }
        } else {
            box(pass, vc, pose, 1.34F, 1.40F, -0.12F, 1.62F, 12.70F, 0.12F, 0x3D2D5E, light, overlay);
        }
    }

    // ---- TIER 4: SINGULAR VOID-FALCHION (1-TO-1 MATCH TO VARIANT F MOCKUP) ----

    private static void renderSingular(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            boolean powered, BladeForm form, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 2.6F) * 0.22F;
        float formSpread = (form == BladeForm.SINGULAR || form == BladeForm.SCYTHE) ? 0.45F : 0.0F;

        // Faceted purple crystal pommel spike
        box(pass, vc, pose, -0.92F, -6.15F, -0.46F, 0.92F, -5.35F, 0.46F, SING_EDGE, light, overlay);
        box(pass, vc, pose, -0.62F, -6.65F, -0.34F, 0.62F, -6.15F, 0.34F, SING_BODY, light, overlay);
        if (powered) {
            boxFull(pass, vc, pose, -0.52F, -7.25F, -0.26F, 0.52F, -6.58F, 0.26F, glowRgb, overlay);
            boxFull(pass, vc, pose, -0.30F, -7.85F, -0.16F, 0.30F, -7.20F, 0.16F, coreRgb, overlay);
            boxTrans(pass, vc, pose, -0.68F, -7.95F, -0.34F, 0.68F, -6.50F, 0.34F, glowRgb, 95, overlay);
        } else {
            box(pass, vc, pose, -0.42F, -7.50F, -0.22F, 0.42F, -6.58F, 0.22F, SING_EDGE, light, overlay);
        }

        // Obsidian void grip with dark-violet rings
        box(pass, vc, pose, -0.50F, -5.35F, -0.36F, 0.50F, -2.05F, 0.36F, SING_DARK, light, overlay);
        for (float ry = -4.60F; ry <= -2.60F; ry += 0.95F) {
            box(pass, vc, pose, -0.56F, ry, -0.40F, 0.56F, ry + 0.24F, 0.40F, SING_EDGE, light, overlay);
        }

        // 1. 16-toothed obsidian central gear ring (cx = 0, cy = 0.0, r = 2.08)
        float cx = 0.0F, cy = 0.0F;
        int teeth = 16;
        float ringR = 2.08F;
        for (int i = 0; i < teeth; i++) {
            double a0 = 2.0 * Math.PI * i / teeth;
            double a1 = 2.0 * Math.PI * (i + 1) / teeth;
            float x0 = cx + (float) Math.cos(a0) * ringR;
            float y0 = cy + (float) Math.sin(a0) * ringR;
            float x1 = cx + (float) Math.cos(a1) * ringR;
            float y1 = cy + (float) Math.sin(a1) * ringR;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.36F, 0.50F, SING_BODY, light, overlay);
            float tx = cx + (float) Math.cos(a0) * (ringR + 0.28F);
            float ty = cy + (float) Math.sin(a0) * (ringR + 0.28F);
            box(pass, vc, pose, tx - 0.14F, ty - 0.14F, -0.44F, tx + 0.14F, ty + 0.14F, 0.44F, SING_EDGE, light, overlay);
        }

        // Pitch-black circular Event Horizon core
        box(pass, vc, pose, -0.66F, -0.66F, -0.34F, 0.66F, 0.66F, 0.34F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, -0.44F, -0.78F, -0.26F, 0.44F, 0.78F, 0.26F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, -0.78F, -0.44F, -0.26F, 0.78F, 0.44F, 0.26F, SING_HORIZON, light, overlay);

        // Swirling Black-Hole Vortex accretion ring & spiral arms
        if (powered) {
            float rot = time * 2.5F;
            int pSegs = 12;
            for (int i = 0; i < pSegs; i++) {
                double a0 = rot + 2.0 * Math.PI * i / pSegs;
                double a1 = rot + 2.0 * Math.PI * (i + 1) / pSegs;
                float r0 = 1.00F + 0.08F * (float) Math.sin(time * 4.5F + i);
                float r1 = 1.00F + 0.08F * (float) Math.sin(time * 4.5F + i + 1);
                strutFull(pass, vc, pose,
                        cx + (float) Math.cos(a0) * r0, cy + (float) Math.sin(a0) * r0, 0.0F,
                        cx + (float) Math.cos(a1) * r1, cy + (float) Math.sin(a1) * r1, 0.0F,
                        0.12F, 0.24F, (i % 3 == 0) ? coreRgb : mix(glowRgb, coreRgb, 0.45F), overlay);
            }
            for (int arm = 0; arm < 3; arm++) {
                double baseA = rot * 1.15F + arm * (2.0 * Math.PI / 3.0);
                for (int step = 0; step < 5; step++) {
                    double a = baseA + step * 0.38;
                    float rad = 1.20F + step * 0.14F;
                    float sx = cx + (float) Math.cos(a) * rad;
                    float sy = cy + (float) Math.sin(a) * rad;
                    float sz = 0.13F - step * 0.015F;
                    boxFull(pass, vc, pose, sx - sz, sy - sz, -0.22F, sx + sz, sy + sz, 0.22F,
                            step < 2 ? coreRgb : glowRgb, overlay);
                }
            }
            int deepViolet = mix(glowRgb, 0x240446, 0.50F);
            boxTrans(pass, vc, pose, -1.62F, -1.62F, -0.14F, 1.62F, 1.62F, 0.14F, deepViolet, 108, overlay);
            boxTrans(pass, vc, pose, -1.16F, -1.16F, -0.20F, 1.16F, 1.16F, 0.20F, glowRgb, 85, overlay);
        }

        // 2. Imposing angular obsidian void-falchion blade with hollow void-energy core window
        box(pass, vc, pose, -1.78F, 1.85F, -0.36F, 1.48F, 2.95F, 0.36F, SING_BODY, light, overlay);
        box(pass, vc, pose, -1.78F, 2.95F, -0.36F, -0.68F, 12.10F, 0.36F, SING_BODY, light, overlay);
        box(pass, vc, pose, 0.52F, 2.95F, -0.36F, 1.48F, 12.10F, 0.36F, SING_BODY, light, overlay);
        // Subtle dark-violet edge bevel trim framing the blade & core cutout
        box(pass, vc, pose, -1.94F, 2.40F, -0.40F, -1.62F, 12.40F, 0.40F, SING_EDGE, light, overlay);
        box(pass, vc, pose, -0.78F, 2.85F, -0.40F, -0.60F, 12.20F, 0.40F, SING_EDGE, light, overlay);
        box(pass, vc, pose, 0.44F, 2.85F, -0.40F, 0.62F, 12.20F, 0.40F, SING_EDGE, light, overlay);
        // Stepped angular obsidian tip
        box(pass, vc, pose, -1.78F, 12.10F, -0.33F, 1.50F, 13.95F, 0.33F, SING_BODY, light, overlay);
        box(pass, vc, pose, -1.16F, 13.95F, -0.29F, 1.56F, 15.40F, 0.29F, SING_BODY, light, overlay);
        box(pass, vc, pose, -0.42F, 15.40F, -0.24F, 1.62F, 16.75F, 0.24F, SING_EDGE, light, overlay);
        box(pass, vc, pose, 0.36F, 16.75F, -0.18F, 1.66F, 17.95F, 0.18F, SING_EDGE, light, overlay);

        // 3. Four sharp floating obsidian-violet crystal wedges expanding the silhouette
        float[] wx = {-3.15F - formSpread, -2.85F - formSpread, 3.05F + formSpread, 2.95F + formSpread};
        float[] wy = {3.65F + bob, 9.25F - bob, 4.45F - bob, 9.95F + bob};
        float[] wyTip = {5.85F + bob, 11.75F - bob, 6.75F - bob, 12.45F + bob};
        float[] wxTip = {-3.65F - formSpread, -2.35F - formSpread, 3.55F + formSpread, 2.45F + formSpread};

        for (int i = 0; i < 4; i++) {
            strut(pass, vc, pose, wx[i], wy[i], 0.0F, wxTip[i], wyTip[i], 0.0F, 0.34F, 0.28F, SING_BODY, light, overlay);
            box(pass, vc, pose, wx[i] - 0.24F, wy[i] - 0.36F, -0.34F, wx[i] + 0.24F, wy[i] + 0.36F, 0.34F, SING_EDGE, light, overlay);
            if (powered) {
                float mx = (wx[i] + wxTip[i]) * 0.5F;
                float my = (wy[i] + wyTip[i]) * 0.5F;
                strutFull(pass, vc, pose, wx[i], wy[i] + 0.25F, 0.0F, wxTip[i], wyTip[i] - 0.15F, 0.0F,
                        0.13F, 0.32F, i % 2 == 0 ? coreRgb : glowRgb, overlay);
                boxTrans(pass, vc, pose, mx - 0.45F, my - 1.25F, -0.34F, mx + 0.45F, my + 1.25F, 0.34F, glowRgb, 72, overlay);
            }
        }

        if (powered) {
            // Blazing white-violet void energy core suspended inside the hollow cutout window
            boxFull(pass, vc, pose, -0.38F, 3.05F, -0.18F, 0.22F, 11.95F, 0.18F, glowRgb, overlay);
            boxFull(pass, vc, pose, -0.20F, 3.35F, -0.22F, 0.04F, 11.65F, 0.22F, coreRgb, overlay);
            boxTrans(pass, vc, pose, -0.60F, 2.90F, -0.30F, 0.44F, 12.10F, 0.30F, glowRgb, 120, overlay);

            // Razor plasma cutting edge along +X and forward-swept void point
            boxFull(pass, vc, pose, 1.40F, 1.75F, -0.15F, 1.82F, 13.95F, 0.15F, glowRgb, overlay);
            boxFull(pass, vc, pose, 1.62F, 1.95F, -0.07F, 1.92F, 14.00F, 0.07F, coreRgb, overlay);
            strutFull(pass, vc, pose, 1.58F, 13.85F, 0.0F, 1.70F, 18.05F, 0.0F, 0.26F, 0.14F, glowRgb, overlay);
            strutFull(pass, vc, pose, -1.16F, 14.10F, 0.0F, 1.68F, 18.05F, 0.0F, 0.15F, 0.26F, glowRgb, overlay);
            strutFull(pass, vc, pose, 1.72F, 14.00F, 0.0F, 1.82F, 18.10F, 0.0F, 0.09F, 0.09F, coreRgb, overlay);
            boxTrans(pass, vc, pose, 1.26F, 1.65F, -0.28F, 2.04F, 14.05F, 0.28F, glowRgb, 88, overlay);
            strutTrans(pass, vc, pose, 1.52F, 13.85F, 0.0F, 1.84F, 18.50F, 0.0F, 0.38F, 0.22F, glowRgb, 88, overlay);

            // Delicate curved purple energy arcs linking the 4 floating crystal wedges to the blade
            drawCurvedArc(pass, vc, pose, wx[0], wy[0], -1.78F, 2.40F, -2.55F, 2.15F, 4, 0.05F, 0.10F, glowRgb, 110, overlay);
            drawCurvedArc(pass, vc, pose, wxTip[1], wyTip[1], -1.55F, 13.10F, -2.50F, 13.40F, 4, 0.05F, 0.10F, coreRgb, 110, overlay);
            drawCurvedArc(pass, vc, pose, wx[2], wy[2], 1.52F, 2.65F, 2.45F, 2.35F, 4, 0.05F, 0.10F, glowRgb, 110, overlay);
            drawCurvedArc(pass, vc, pose, wxTip[3], wyTip[3], 1.56F, 13.65F, 2.55F, 13.90F, 4, 0.05F, 0.10F, coreRgb, 110, overlay);
            // Cross-arc bridging lower to upper wedges on each side
            drawCurvedArc(pass, vc, pose, wxTip[0], wyTip[0], wx[1], wy[1], -3.95F - formSpread, 7.45F, 4, 0.045F, 0.09F, glowRgb, 95, overlay);
            drawCurvedArc(pass, vc, pose, wxTip[2], wyTip[2], wx[3], wy[3], 3.85F + formSpread, 8.20F, 4, 0.045F, 0.09F, glowRgb, 95, overlay);

            // 24 animated orbiting glowing voxel pixel motes around the wedges & void ring
            for (int i = 0; i < 24; i++) {
                double a = time * (i % 2 == 0 ? 1.05F : -0.82F) + i * (2.0 * Math.PI / 24.0);
                float rx = (2.85F + formSpread) * ((i % 3 == 0) ? 0.85F : 1.12F);
                float mx = (float) Math.cos(a) * rx;
                float my = 7.40F + (float) Math.sin(a) * 8.60F;
                float mz = (float) Math.sin(a * 3.0 + time * 1.8F) * 0.44F;
                float sz = 0.075F + 0.025F * (float) Math.sin(time * 6.0F + i * 1.3F);
                boxFull(pass, vc, pose, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz,
                        i % 4 == 0 ? coreRgb : glowRgb, overlay);
            }
        } else {
            box(pass, vc, pose, 1.44F, 1.90F, -0.12F, 1.72F, 13.85F, 0.12F, 0x331D50, light, overlay);
        }
    }

    // ---- Shared Delicate Bezier Arc & Pure VertexConsumer Primitives ----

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
