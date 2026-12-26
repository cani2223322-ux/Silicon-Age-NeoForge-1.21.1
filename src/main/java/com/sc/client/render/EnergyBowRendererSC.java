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
 * Shader-safe & Sodium-safe 3D BEWLR for Silicon Age Modular Energy Bows (Variant A — Tactical Rail-Bows):
 * - NANO (T1): matte carbon-charcoal compound rail-bow + glowing cyan plasma string & rails
 * - QUANTUM (T2): pearl-white titanium & gold twin-coil rail-bow + holographic reflex sight
 * - EXO (T3): canonical Exo Armor palette (deep indigo-slate + warm gold + animated violet-pink-blue plasma)
 *   in a Singular-inspired orbital style with central plasma core ring and 2 floating stabilizer wings
 * - SINGULAR (T4): obsidian void rail-bow with central black-hole singularity core, 4 detached floating pylons,
 *   and shimmering expanding translucent energy arcs (supports all 14 SingularSchemes).
 * Pure PoseStack + VertexConsumer rendering (shader-safe and Sodium-safe).
 */
public final class EnergyBowRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EnergyBowRendererSC instance;
    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");

    // Nano palette (matte carbon + cyan)
    private static final int NANO_BODY = 0x2B313B;
    private static final int NANO_DARK = 0x1A1F26;
    private static final int NANO_TRIM = 0x4A5566;
    private static final int NANO_GLOW = 0x38E4FF;
    private static final int NANO_CORE = 0xD8FBFF;

    // Quantum palette (pearl titanium + gold + sky cyan)
    private static final int Q_BODY = 0xDCE4EE;
    private static final int Q_DARK = 0x9AA9BC;
    private static final int Q_GOLD = 0xE6BC44;
    private static final int Q_GOLD_D = 0xB48B24;
    private static final int Q_GLOW = 0x46EEFF;
    private static final int Q_CORE = 0xECFEFF;

    // Exo palette (100% matched to armor_exo_chestplate / shield_exo / exo_layer_1)
    private static final int EXO_BODY = 0x2E2742;
    private static final int EXO_DARK = 0x1B162B;
    private static final int EXO_LIGHT = 0x453B62;
    private static final int EXO_GOLD = 0xE8C14D;
    private static final int EXO_GOLD_D = 0xBA9028;

    // Singular palette (obsidian void + scheme-tinted plasma)
    private static final int SING_BODY = 0x171224;
    private static final int SING_DARK = 0x0C0914;
    private static final int SING_EDGE = 0x2F2248;
    private static final int SING_HORIZON = 0x05020A;

    private EnergyBowRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EnergyBowRendererSC getInstance() {
        if (instance == null) {
            instance = new EnergyBowRendererSC();
        }
        return instance;
    }

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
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
        boolean showcase = ctx == ItemDisplayContext.GUI || ctx == ItemDisplayContext.FIXED;
        boolean groundShowcase = showcase || ctx == ItemDisplayContext.GROUND;
        boolean poweredVisual = charged || groundShowcase;
        boolean showArrow = (pull > 0.01F && charged) || groundShowcase;
        float visualPull = groundShowcase ? 0.14F : pull;

        int glowRgb = resolveGlowRgb(type, scheme, time);
        int coreRgb = mix(glowRgb, 0xFFFFFF, 0.72F);

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx, pull, time);
            PoseStack.Pose pose = poseStack.last();

            // Strict sequential passes: never hold two non-fixed VertexConsumers simultaneously
            // (shared BufferBuilder in 1.21.1 + Sodium/EMI throws IllegalStateException: Not building!).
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
                // Smoothly iridescent Exo armor glow cycle: violet -> neon pink -> electric blue
                float phase = (time * 1.4F) % 3.0F;
                if (phase < 1.0F) yield mix(0xB858FF, 0xFF6AE8, phase);
                if (phase < 2.0F) yield mix(0xFF6AE8, 0x6A86FF, phase - 1.0F);
                yield mix(0x6A86FF, 0xB858FF, phase - 2.0F);
            }
            case SINGULAR -> {
                int base = EnergyBowSC.singularSchemeRgb(scheme);
                int alt = mix(base, 0xFF70F0, 0.35F);
                float wave = 0.5F + 0.5F * (float) Math.sin(time * 2.8F);
                yield mix(base, alt, wave);
            }
        };
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx, float pull, float time) {
        float jitter = pull >= 0.94F ? (float) Math.sin(time * 52.0F) * 0.004F : 0.0F;
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                ps.translate(0.56F - 0.14F * pull + jitter, 0.48F + 0.05F * pull, 0.48F - 0.05F * pull);
                ps.mulPose(Axis.YP.rotationDegrees(92.0F + 6.0F * pull));
                ps.mulPose(Axis.ZP.rotationDegrees(-6.0F));
                ps.scale(0.068F, 0.068F, 0.068F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.44F + 0.14F * pull - jitter, 0.48F + 0.05F * pull, 0.48F - 0.05F * pull);
                ps.mulPose(Axis.YP.rotationDegrees(88.0F - 6.0F * pull));
                ps.mulPose(Axis.ZP.rotationDegrees(-6.0F));
                ps.scale(0.068F, 0.068F, 0.068F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.48F, 0.52F);
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(-8.0F));
                ps.scale(0.056F, 0.056F, 0.056F);
            }
            case GUI -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-32.0F));
                ps.mulPose(Axis.YP.rotationDegrees(162.0F));
                ps.mulPose(Axis.XP.rotationDegrees(10.0F));
                ps.scale(0.052F, 0.052F, 0.052F);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.36F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-25.0F));
                ps.scale(0.044F, 0.044F, 0.044F);
            }
            case FIXED -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.mulPose(Axis.ZP.rotationDegrees(-28.0F));
                ps.mulPose(Axis.YP.rotationDegrees(180.0F));
                ps.scale(0.054F, 0.054F, 0.054F);
            }
            default -> {
                ps.translate(0.50F, 0.50F, 0.50F);
                ps.scale(0.050F, 0.050F, 0.050F);
            }
        }
    }

    // ---- TIER 1: NANO TACTICAL RAIL-BOW ----

    private static void renderNano(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, float time, int light, int overlay
    ) {
        // Riser & pistol grip
        box(pass, vc, pose, 0.1F, -2.0F, -0.52F, 1.35F, 2.0F, 0.52F, NANO_BODY, light, overlay);
        box(pass, vc, pose, -0.15F, -1.6F, -0.44F, 0.35F, 1.2F, 0.44F, NANO_DARK, light, overlay);
        box(pass, vc, pose, 1.1F, -0.35F, -0.62F, 1.85F, 0.45F, 0.62F, NANO_TRIM, light, overlay); // arrow rest

        // Lower front stabilizer rod
        box(pass, vc, pose, 1.25F, -3.1F, -0.34F, 5.1F, -2.45F, 0.34F, NANO_DARK, light, overlay);
        box(pass, vc, pose, 4.9F, -3.22F, -0.42F, 5.45F, -2.33F, 0.42F, NANO_TRIM, light, overlay);
        if (charged) {
            boxFull(pass, vc, pose, 1.8F, -2.9F, -0.38F, 4.85F, -2.65F, 0.38F, NANO_GLOW, overlay);
        }

        // Upper & lower swept compound rail limbs
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.7F, s * 1.9F, 0.0F, 1.5F, s * 3.8F, 0.0F, 0.55F, 0.46F, NANO_BODY, light, overlay);
            strut(pass, vc, pose, 1.45F, s * 3.7F, 0.0F, 0.35F, s * 6.5F, 0.0F, 0.48F, 0.42F, NANO_BODY, light, overlay);
            strut(pass, vc, pose, 0.35F, s * 6.45F, 0.0F, -2.35F, s * 8.45F, 0.0F, 0.42F, 0.38F, NANO_TRIM, light, overlay);
            // Inner magnetic tension cable
            strut(pass, vc, pose, 0.4F, s * 2.2F, 0.0F, -2.2F, s * 8.0F, 0.0F, 0.14F, 0.14F, NANO_DARK, light, overlay);
            // Roller cam at tip
            box(pass, vc, pose, -2.8F, s * 8.15F - 0.42F, -0.46F, -1.95F, s * 8.15F + 0.42F, 0.46F, NANO_DARK, light, overlay);
            // Glowing cyan rail inlay
            if (charged) {
                strutFull(pass, vc, pose, 1.15F, s * 3.8F, 0.0F, 0.15F, s * 6.35F, 0.0F, 0.16F, 0.48F, NANO_GLOW, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.35F, 8.2F, pull, showArrow, charged,
                NANO_GLOW, NANO_CORE, false, time, overlay);
    }

    // ---- TIER 2: QUANTUM TWIN-COIL RAIL-BOW ----

    private static void renderQuantum(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, float time, int light, int overlay
    ) {
        // White titanium riser with gold collar plates
        box(pass, vc, pose, 0.05F, -2.15F, -0.58F, 1.45F, 2.15F, 0.58F, Q_BODY, light, overlay);
        box(pass, vc, pose, -0.2F, -1.35F, -0.48F, 0.35F, 1.15F, 0.48F, Q_DARK, light, overlay);
        box(pass, vc, pose, 0.25F, -2.25F, -0.66F, 1.55F, -1.65F, 0.66F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 0.25F, 1.65F, -0.66F, 1.55F, 2.25F, 0.66F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 1.25F, -0.35F, -0.66F, 2.0F, 0.45F, 0.66F, Q_GOLD, light, overlay);

        // Tactical holographic reflex sight mounted above grip
        box(pass, vc, pose, 1.35F, 1.55F, -0.45F, 3.1F, 2.05F, 0.45F, Q_DARK, light, overlay);
        box(pass, vc, pose, 1.7F, 2.05F, -0.52F, 2.95F, 3.35F, -0.34F, Q_BODY, light, overlay);
        box(pass, vc, pose, 1.7F, 2.05F, 0.34F, 2.95F, 3.35F, 0.52F, Q_BODY, light, overlay);
        box(pass, vc, pose, 1.7F, 3.15F, -0.52F, 2.95F, 3.45F, 0.52F, Q_GOLD, light, overlay);
        if (charged) {
            boxTrans(pass, vc, pose, 2.15F, 2.1F, -0.34F, 2.45F, 3.15F, 0.34F, Q_GLOW, 130, overlay);
            boxFull(pass, vc, pose, 2.22F, 2.52F, -0.08F, 2.38F, 2.68F, 0.08F, Q_CORE, overlay);
        }

        // Front white & gold stabilizer rod
        box(pass, vc, pose, 1.3F, -3.2F, -0.42F, 5.55F, -2.42F, 0.42F, Q_BODY, light, overlay);
        box(pass, vc, pose, 5.15F, -3.32F, -0.48F, 5.85F, -2.30F, 0.48F, Q_GOLD, light, overlay);
        box(pass, vc, pose, 1.35F, -3.30F, -0.48F, 2.05F, -2.32F, 0.48F, Q_GOLD_D, light, overlay);

        // Upper & lower pearl-titanium limbs + twin inner glowing plasma coils + gold cams
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.85F, s * 2.1F, 0.0F, 1.85F, s * 4.05F, 0.0F, 0.62F, 0.52F, Q_BODY, light, overlay);
            strut(pass, vc, pose, 1.8F, s * 3.95F, 0.0F, 0.5F, s * 6.95F, 0.0F, 0.54F, 0.48F, Q_BODY, light, overlay);
            strut(pass, vc, pose, 0.5F, s * 6.9F, 0.0F, -2.45F, s * 8.85F, 0.0F, 0.48F, 0.44F, Q_BODY, light, overlay);
            // Gold knee bracket & gold cam wheel
            box(pass, vc, pose, 1.35F, s * 3.95F - 0.45F, -0.6F, 2.2F, s * 3.95F + 0.45F, 0.6F, Q_GOLD, light, overlay);
            box(pass, vc, pose, -2.95F, s * 8.65F - 0.52F, -0.54F, -1.95F, s * 8.65F + 0.52F, 0.54F, Q_GOLD, light, overlay);
            box(pass, vc, pose, -2.65F, s * 8.65F - 0.25F, -0.6F, -2.25F, s * 8.65F + 0.25F, 0.6F, Q_GOLD_D, light, overlay);
            // Twin cyan energy coil rails
            if (charged) {
                strutFull(pass, vc, pose, 0.55F, s * 2.35F, 0.0F, -1.85F, s * 7.85F, 0.0F, 0.22F, 0.26F, Q_GLOW, overlay);
                strutFull(pass, vc, pose, 1.4F, s * 4.1F, 0.0F, 0.35F, s * 6.7F, 0.0F, 0.16F, 0.56F, Q_GLOW, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.45F, 8.65F, pull, showArrow, charged,
                Q_GLOW, Q_CORE, false, time, overlay);
    }

    // ---- TIER 3: EXO ORBITAL RAIL-BOW (EXO ARMOR PALETTE + SINGULAR-INSPIRED STYLE!) ----

    private static void renderExo(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 3.2F) * 0.22F;
        float spread = 0.45F * pull;

        // 1. Singular-inspired Central Exo Plasma Core Ring (octagonal deep-indigo + gold bezel)
        float cx = 0.85F;
        int segs = 8;
        float rOuter = 2.05F;
        float rInner = 1.48F;
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs + Math.PI / 8.0;
            double a1 = 2.0 * Math.PI * (i + 1) / segs + Math.PI / 8.0;
            float x0 = cx + (float) Math.cos(a0) * rOuter;
            float y0 = (float) Math.sin(a0) * rOuter;
            float x1 = cx + (float) Math.cos(a1) * rOuter;
            float y1 = (float) Math.sin(a1) * rOuter;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.42F, 0.58F, EXO_BODY, light, overlay);

            // Gold bezel trim on alternating & cardinal joints
            float gx = cx + (float) Math.cos(a0) * (rOuter + 0.12F);
            float gy = (float) Math.sin(a0) * (rOuter + 0.12F);
            box(pass, vc, pose, gx - 0.22F, gy - 0.22F, -0.66F, gx + 0.22F, gy + 0.22F, 0.66F, EXO_GOLD, light, overlay);

            if (charged) {
                float ix0 = cx + (float) Math.cos(a0) * rInner;
                float iy0 = (float) Math.sin(a0) * rInner;
                float ix1 = cx + (float) Math.cos(a1) * rInner;
                float iy1 = (float) Math.sin(a1) * rInner;
                strutFull(pass, vc, pose, ix0, iy0, 0.0F, ix1, iy1, 0.0F, 0.18F, 0.42F, glowRgb, overlay);
            }
        }
        // Central Exo core energy halo (translucent swirling violet-pink-blue disc with luminous center)
        if (charged) {
            float rot = time * 2.2F;
            for (int k = 0; k < 4; k++) {
                double a = rot + k * (Math.PI * 0.5);
                float px = cx + (float) Math.cos(a) * 0.85F;
                float py = (float) Math.sin(a) * 0.85F;
                boxFull(pass, vc, pose, px - 0.18F, py - 0.18F, -0.22F, px + 0.18F, py + 0.18F, 0.22F, coreRgb, overlay);
            }
            boxTrans(pass, vc, pose, cx - 1.25F, -1.25F, -0.16F, cx + 1.25F, 1.25F, 0.16F, glowRgb, 115, overlay);
            boxTrans(pass, vc, pose, cx - 0.72F, -0.72F, -0.26F, cx + 0.72F, 0.72F, 0.26F, coreRgb, 170, overlay);
        }

        // Ergonomic rear grip behind ring + gold rail optic above ring
        box(pass, vc, pose, -1.35F, -1.15F, -0.46F, -0.7F, 1.15F, 0.46F, EXO_DARK, light, overlay);
        box(pass, vc, pose, 1.25F, 2.05F, -0.46F, 3.05F, 3.15F, 0.46F, EXO_BODY, light, overlay);
        box(pass, vc, pose, 1.4F, 3.05F, -0.52F, 2.9F, 3.35F, 0.52F, EXO_GOLD, light, overlay);
        if (charged) {
            boxFull(pass, vc, pose, 2.9F, 2.28F, -0.32F, 3.18F, 2.92F, 0.32F, glowRgb, overlay);
        }

        // 2. Sculpted indigo-and-gold double limbs curving out from the core ring
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 1.0F, s * 2.15F, 0.0F, 2.1F, s * 4.55F, 0.0F, 0.62F, 0.52F, EXO_BODY, light, overlay);
            strut(pass, vc, pose, 2.05F, s * 4.5F, 0.0F, 0.55F, s * 7.35F, 0.0F, 0.56F, 0.48F, EXO_LIGHT, light, overlay);
            strut(pass, vc, pose, 0.55F, s * 7.3F, 0.0F, -2.55F, s * 9.05F, 0.0F, 0.48F, 0.44F, EXO_BODY, light, overlay);

            // Gold accent braces & gold emitter cams
            box(pass, vc, pose, 1.65F, s * 4.5F - 0.45F, -0.62F, 2.55F, s * 4.5F + 0.45F, 0.62F, EXO_GOLD, light, overlay);
            box(pass, vc, pose, -3.05F, s * 8.9F - 0.48F, -0.54F, -2.05F, s * 8.9F + 0.48F, 0.54F, EXO_GOLD, light, overlay);
            box(pass, vc, pose, -2.75F, s * 8.9F - 0.24F, -0.6F, -2.35F, s * 8.9F + 0.24F, 0.6F, EXO_GOLD_D, light, overlay);

            // Inner glowing Exo plasma conduit along the limb
            if (charged) {
                strutFull(pass, vc, pose, 1.65F, s * 4.55F, 0.0F, 0.35F, s * 7.1F, 0.0F, 0.18F, 0.56F, glowRgb, overlay);
                strutFull(pass, vc, pose, 0.6F, s * 2.35F, 0.0F, -2.05F, s * 8.2F, 0.0F, 0.16F, 0.18F, mix(glowRgb, 0x6A86FF, 0.4F), overlay);
            }

            // 3. Singular-inspired Floating Orbital Exo Stabilizer Wing-Fins (2 detached glowing pylons!)
            float fx = 3.75F + spread;
            float fy = s * (4.65F + bob + spread * 0.45F);
            strut(pass, vc, pose, fx + 0.45F, fy - s * 1.15F, 0.0F, fx - 0.45F, fy + s * 1.45F, 0.0F, 0.44F, 0.36F, EXO_DARK, light, overlay);
            box(pass, vc, pose, fx - 0.12F, fy - 0.35F, -0.44F, fx + 0.45F, fy + 0.35F, 0.44F, EXO_GOLD, light, overlay);
            if (charged) {
                strutFull(pass, vc, pose, fx + 0.15F, fy - s * 0.9F, 0.0F, fx - 0.35F, fy + s * 1.25F, 0.0F, 0.14F, 0.44F, glowRgb, overlay);
                // Shimmering energy tether linking floating wing-fin to the bow limb & core
                strutTrans(pass, vc, pose, 2.05F, s * 4.5F, 0.0F, fx, fy, 0.0F, 0.24F, 0.24F, glowRgb, 145, overlay);
                strutTrans(pass, vc, pose, fx - 0.35F, fy + s * 1.25F, 0.0F, 0.55F, s * 7.3F, 0.0F, 0.18F, 0.18F, coreRgb, 125, overlay);
            }
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.55F, 8.9F, pull, showArrow, charged,
                glowRgb, coreRgb, true, time, overlay);
    }

    // ---- TIER 4: SINGULAR VOID-CORE RAIL-BOW (VARIANT A HERO) ----

    private static void renderSingular(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float pull, boolean showArrow, boolean charged, int glowRgb, int coreRgb, float time, int light, int overlay
    ) {
        float bob = (float) Math.sin(time * 2.8F) * 0.28F;
        float expand = 0.75F * pull;
        float cx = 0.75F;

        // 1. Central Obsidian Gear Containment Ring + Black-Hole Event Horizon + Rotating Accretion Ring
        int teeth = 12;
        float ringR = 2.35F;
        for (int i = 0; i < teeth; i++) {
            double a0 = 2.0 * Math.PI * i / teeth;
            double a1 = 2.0 * Math.PI * (i + 1) / teeth;
            float x0 = cx + (float) Math.cos(a0) * ringR;
            float y0 = (float) Math.sin(a0) * ringR;
            float x1 = cx + (float) Math.cos(a1) * ringR;
            float y1 = (float) Math.sin(a1) * ringR;
            strut(pass, vc, pose, x0, y0, 0.0F, x1, y1, 0.0F, 0.46F, 0.62F, SING_BODY, light, overlay);

            // Outer obsidian gear stud
            float tx = cx + (float) Math.cos(a0) * (ringR + 0.32F);
            float ty = (float) Math.sin(a0) * (ringR + 0.32F);
            box(pass, vc, pose, tx - 0.18F, ty - 0.18F, -0.52F, tx + 0.18F, ty + 0.18F, 0.52F, SING_EDGE, light, overlay);
        }

        // Pitch-black Event Horizon Sphere/Core at center
        box(pass, vc, pose, cx - 0.92F, -0.92F, -0.42F, cx + 0.92F, 0.92F, 0.42F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, cx - 0.62F, -1.12F, -0.32F, cx + 0.62F, 1.12F, 0.32F, SING_HORIZON, light, overlay);
        box(pass, vc, pose, cx - 1.12F, -0.62F, -0.32F, cx + 1.12F, 0.62F, 0.32F, SING_HORIZON, light, overlay);

        // Rotating bright swirling accretion ring + translucent dark-violet vortex halo
        if (charged) {
            int arcSegs = 10;
            float rot = time * 2.6F;
            for (int i = 0; i < arcSegs; i++) {
                double a0 = rot + 2.0 * Math.PI * i / arcSegs;
                double a1 = rot + 2.0 * Math.PI * (i + 1) / arcSegs;
                float rad = 1.48F + 0.12F * (float) Math.sin(time * 5.0F + i);
                float ax0 = cx + (float) Math.cos(a0) * rad;
                float ay0 = (float) Math.sin(a0) * rad;
                float ax1 = cx + (float) Math.cos(a1) * rad;
                float ay1 = (float) Math.sin(a1) * rad;
                int segCol = (i % 2 == 0) ? coreRgb : glowRgb;
                strutFull(pass, vc, pose, ax0, ay0, 0.0F, ax1, ay1, 0.0F, 0.24F, 0.34F, segCol, overlay);
            }
            int deepViolet = mix(glowRgb, 0x26064A, 0.45F);
            boxTrans(pass, vc, pose, cx - 2.05F, -2.05F, -0.22F, cx + 2.05F, 2.05F, 0.22F, deepViolet, 125, overlay);
            boxTrans(pass, vc, pose, cx - 1.55F, -1.55F, -0.30F, cx + 1.55F, 1.55F, 0.30F, glowRgb, 110, overlay);
        }

        // 2. Sculpted Obsidian Split Limbs
        for (int s : new int[]{1, -1}) {
            strut(pass, vc, pose, 0.85F, s * 2.5F, 0.0F, 2.2F, s * 4.85F, 0.0F, 0.68F, 0.56F, SING_BODY, light, overlay);
            strut(pass, vc, pose, 2.15F, s * 4.8F, 0.0F, 0.45F, s * 7.8F, 0.0F, 0.62F, 0.50F, SING_BODY, light, overlay);
            strut(pass, vc, pose, 0.45F, s * 7.75F, 0.0F, -2.75F, s * 9.55F, 0.0F, 0.52F, 0.44F, SING_EDGE, light, overlay);
            // Dark emitter claw tip
            box(pass, vc, pose, -3.25F, s * 9.4F - 0.46F, -0.52F, -2.2F, s * 9.4F + 0.46F, 0.52F, SING_DARK, light, overlay);

            if (charged) {
                strutFull(pass, vc, pose, 1.75F, s * 4.85F, 0.0F, 0.25F, s * 7.5F, 0.0F, 0.20F, 0.58F, glowRgb, overlay);
                strutFull(pass, vc, pose, 0.55F, s * 2.6F, 0.0F, -2.25F, s * 8.85F, 0.0F, 0.16F, 0.20F, glowRgb, overlay);
            }

            // 3. 4 Detached Floating Obsidian-Violet Crystalline Pylons (2 front + 2 back)
            float fX = 4.35F + expand;
            float fY = s * (5.15F + bob + expand * 0.45F);
            float bX = -4.25F - expand * 0.6F;
            float bY = s * (4.75F - bob + expand * 0.45F);

            // Front floating pylon
            strut(pass, vc, pose, fX + 0.55F, fY - s * 1.35F, 0.0F, fX - 0.55F, fY + s * 1.55F, 0.0F, 0.48F, 0.40F, SING_BODY, light, overlay);
            // Back floating pylon
            strut(pass, vc, pose, bX - 0.45F, bY - s * 1.25F, 0.0F, bX + 0.45F, bY + s * 1.45F, 0.0F, 0.44F, 0.36F, SING_BODY, light, overlay);

            if (charged) {
                strutFull(pass, vc, pose, fX + 0.22F, fY - s * 1.0F, 0.0F, fX - 0.32F, fY + s * 1.2F, 0.0F, 0.16F, 0.48F, coreRgb, overlay);
                strutFull(pass, vc, pose, bX - 0.18F, bY - s * 0.9F, 0.0F, bX + 0.24F, bY + s * 1.15F, 0.0F, 0.14F, 0.44F, glowRgb, overlay);

                // Shimmering translucent orbital energy arcs expanding the bow silhouette!
                int arcAlpha = (int) (130 + 50 * pull + 25 * Math.sin(time * 4.5F + s));
                strutTrans(pass, vc, pose, fX - 0.4F, fY + s * 1.35F, 0.0F, -2.45F, s * 9.3F, 0.0F, 0.30F, 0.28F, glowRgb, arcAlpha, overlay);
                strutTrans(pass, vc, pose, fX + 0.35F, fY - s * 1.2F, 0.0F, cx + 2.35F, s * 0.65F, 0.0F, 0.26F, 0.24F, glowRgb, arcAlpha, overlay);
                strutTrans(pass, vc, pose, bX + 0.35F, bY + s * 1.25F, 0.0F, -2.55F, s * 9.2F, 0.0F, 0.24F, 0.24F, glowRgb, arcAlpha - 20, overlay);
                strutTrans(pass, vc, pose, bX - 0.3F, bY - s * 1.15F, 0.0F, -3.55F, s * 0.5F, 0.0F, 0.20F, 0.22F, coreRgb, arcAlpha - 30, overlay);
            }
        }

        // Front & back outer energy bridge linking upper & lower pylons
        if (charged) {
            float fX = 4.55F + expand;
            int sideAlpha = (int) (110 + 60 * pull);
            strutTrans(pass, vc, pose, fX, 3.8F + bob, 0.0F, fX, -3.8F - bob, 0.0F, 0.22F, 0.20F, glowRgb, sideAlpha, overlay);
        }

        drawPlasmaStringAndArrow(pass, vc, pose, -2.75F, 9.35F, pull, showArrow, charged,
                glowRgb, coreRgb, true, time, overlay);
    }

    // ---- Shared Plasma Bowstring & Nocked Energy Arrow ----

    private static void drawPlasmaStringAndArrow(
            Pass pass, VertexConsumer vc, PoseStack.Pose pose,
            float tipX, float tipY, float pull, boolean showArrow, boolean charged,
            int glowRgb, int coreRgb, boolean crackling, float time, int overlay
    ) {
        if (!charged) return;

        float nockX = tipX - 4.35F * pull;

        // Upper & lower plasma bowstring (optionally crackling in 3 jittered segments for Exo/Singular)
        if (crackling) {
            for (int s : new int[]{1, -1}) {
                float sx0 = tipX, sy0 = s * tipY;
                float sx3 = nockX, sy3 = 0.0F;
                float j1 = (float) Math.sin(time * 28.0F + s * 1.7F) * 0.22F;
                float j2 = (float) Math.cos(time * 34.0F - s * 2.3F) * 0.22F;
                float sx1 = sx0 + (sx3 - sx0) * 0.33F + j1;
                float sy1 = sy0 + (sy3 - sy0) * 0.33F;
                float sx2 = sx0 + (sx3 - sx0) * 0.67F + j2;
                float sy2 = sy0 + (sy3 - sy0) * 0.67F;
                strutFull(pass, vc, pose, sx0, sy0, 0.0F, sx1, sy1, 0.0F, 0.13F, 0.13F, coreRgb, overlay);
                strutFull(pass, vc, pose, sx1, sy1, 0.0F, sx2, sy2, 0.0F, 0.13F, 0.13F, coreRgb, overlay);
                strutFull(pass, vc, pose, sx2, sy2, 0.0F, sx3, sy3, 0.0F, 0.13F, 0.13F, coreRgb, overlay);
                strutTrans(pass, vc, pose, sx0, sy0, 0.0F, sx3, sy3, 0.0F, 0.34F, 0.34F, glowRgb, 125, overlay);
            }
        } else {
            for (int s : new int[]{1, -1}) {
                strutFull(pass, vc, pose, tipX, s * tipY, 0.0F, nockX, 0.0F, 0.0F, 0.13F, 0.13F, coreRgb, overlay);
                strutTrans(pass, vc, pose, tipX, s * tipY, 0.0F, nockX, 0.0F, 0.0F, 0.32F, 0.32F, glowRgb, 130, overlay);
            }
        }

        // Nocked glowing 3D energy arrow
        if (showArrow) {
            float arrowLen = 9.4F;
            float tailX = nockX;
            float tipAx = nockX + arrowLen;

            // Bright core shaft + translucent plasma sheath
            boxFull(pass, vc, pose, tailX, -0.14F, -0.14F, tipAx - 1.2F, 0.14F, 0.14F, coreRgb, overlay);
            boxTrans(pass, vc, pose, tailX - 0.15F, -0.32F, -0.32F, tipAx - 1.0F, 0.32F, 0.32F, glowRgb, 135, overlay);

            // Broadhead diamond energy spear tip
            boxFull(pass, vc, pose, tipAx - 1.4F, -0.38F, -0.18F, tipAx - 0.45F, 0.38F, 0.18F, glowRgb, overlay);
            boxFull(pass, vc, pose, tipAx - 1.4F, -0.18F, -0.38F, tipAx - 0.45F, 0.18F, 0.38F, glowRgb, overlay);
            boxFull(pass, vc, pose, tipAx - 0.55F, -0.22F, -0.22F, tipAx + 0.25F, 0.22F, 0.22F, coreRgb, overlay);
            boxTrans(pass, vc, pose, tipAx - 1.65F, -0.58F, -0.58F, tipAx + 0.45F, 0.58F, 0.58F, glowRgb, 105, overlay);

            // Plasma fletching cross-vanes at tail
            boxFull(pass, vc, pose, tailX, -0.45F, -0.07F, tailX + 1.35F, 0.45F, 0.07F, glowRgb, overlay);
            boxFull(pass, vc, pose, tailX, -0.07F, -0.45F, tailX + 1.35F, 0.07F, 0.45F, glowRgb, overlay);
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
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, r, g, b, alpha, light, overlay);
        quad(vc, pose, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, r, g, b, alpha, light, overlay);
        quad(vc, pose, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0, 1, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0, -1, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1, 0, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1, 0, 0, r, g, b, alpha, light, overlay);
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
        // Front (+Z) & Back (-Z)
        quad(vc, pose, ax0, ay0, zp, bx0, by0, zp, bx1, by1, zp, ax1, ay1, zp, 0, 0, 1, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zm, ax0, ay0, zm, ax1, ay1, zm, bx1, by1, zm, 0, 0, -1, r, g, b, alpha, light, overlay);
        // Outer & Inner sides
        quad(vc, pose, bx0, by0, zp, bx0, by0, zm, bx1, by1, zm, bx1, by1, zp, nx, ny, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, ax0, ay0, zm, ax0, ay0, zp, ax1, ay1, zp, ax1, ay1, zm, -nx, -ny, 0, r, g, b, alpha, light, overlay);
        // End caps
        float ux = dx / len, uy = dy / len;
        quad(vc, pose, ax1, ay1, zp, bx1, by1, zp, bx1, by1, zm, ax1, ay1, zm, ux, uy, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp, ax0, ay0, zp, ax0, ay0, zm, bx0, by0, zm, -ux, -uy, 0, r, g, b, alpha, light, overlay);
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
