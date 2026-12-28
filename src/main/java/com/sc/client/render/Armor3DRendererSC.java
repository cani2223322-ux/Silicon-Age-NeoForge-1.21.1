package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Procedural 3D armor renderer for Silicon Age (Variant A2 - Tactical Rail Exosuit + Orbital Accents).
 *
 * Visual design strictly matches the canonical palettes of EnergyBladeRendererSC & EnergyBowRendererSC:
 * - NANO (T1): matte charcoal-gunmetal, cyan visor bar, ribbed battery pack, orbital wrist rings.
 * - QUANTUM (T2): pearl-white titanium & warm gold, sky-cyan T-visor, comm antennas, hovering gold
 *   shoulder corner-fins, octagonal chest core, segmented glowing energy spine.
 * - EXO (T3): deep indigo-slate & warm gold + animated iridescent violet-pink-blue plasma (NO green),
 *   octagonal reactor core, foldable 4-blade back flight stabilizers, orbital wrist & ankle rings.
 * - SINGULAR (T4): pitch-black obsidian void armor + all 14 SingularSchemes, 16-toothed black-hole
 *   chest ring reactor with crackling plasma arcs, detached floating shoulder shards, rotating back
 *   gravity halo, antigrav boot rings with orbiting void motes.
 *
 * Strict sequential 3-pass rendering (SOLID -> GLOW -> TRANS): never holds two non-fixed
 * VertexConsumers simultaneously (safe on Sodium, Iris, EMI). Pure PoseStack + VertexConsumer rendering.
 */
public final class Armor3DRendererSC {

    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final float PIXEL_SCALE = 1.0F / 16.0F;
    private static final double HIGH_DETAIL_DIST_SQ = 32.0D * 32.0D;

    // Tier 1: Nano (matte carbon-gunmetal + electric cyan)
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

    // Tier 3: Exo (indigo-slate + warm gold + iridescent violet-pink-blue; NO green)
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

    private static final int WARN_RED = 0xFF2828;
    private static final int HEAT_ORANGE = 0xFF4A14;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    private record PieceState(
            EquipmentSlot slot,
            ArmorSuit suit,
            int glowRgb,
            int coreRgb,
            int glowLight,
            boolean fullBright,
            boolean warningPulse,
            boolean visionBoost,
            boolean airborne,
            float hurtFlash,
            float chargeRatio,
            float heatRatio,
            int entityId
    ) {}

    private Armor3DRendererSC() {}

    /**
     * Renders all worn Silicon Age 3D armor pieces for an entity in 3 strict sequential buffer passes.
     */
    public static <T extends LivingEntity> void renderAllEquipped(
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            T entity, HumanoidModel<?> parentModel, float partialTick
    ) {
        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        boolean isMannequin = entity instanceof ArmorStand;

        Minecraft mc = Minecraft.getInstance();
        boolean highDetail = isMannequin
                || entity == mc.player
                || mc.screen != null
                || (mc.gameRenderer != null
                && entity.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < HIGH_DETAIL_DIST_SQ);

        boolean airborne = !isMannequin && (
                (!entity.onGround() && !entity.isInWater())
                        || (entity instanceof Player p && p.getAbilities().flying)
        );
        float hurtFlash = entity.hurtTime > 0
                ? Math.clamp((entity.hurtTime - partialTick) / 10.0F, 0.0F, 1.0F)
                : 0.0F;

        PieceState[] states = new PieceState[4];
        int count = 0;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemEnergyArmorSC armor)) continue;
            states[count++] = computeState(stack, armor, slot, entity, packedLight, time, isMannequin, airborne, hurtFlash);
        }
        if (count == 0) return;

        int overlay = OverlayTexture.NO_OVERLAY;

        // Pass 1: SOLID opaque armor plates
        VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.SOLID, solidVc, poseStack, parentModel, states[i], time, highDetail, packedLight, overlay);
        }

        // Pass 2: GLOW emissive visors, cores, seams, orbital rings, shards
        VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.GLOW, glowVc, poseStack, parentModel, states[i], time, highDetail, packedLight, overlay);
        }

        // Pass 3: TRANS soft energy halos, wing trails, ring auras (highDetail only)
        if (highDetail) {
            boolean anyBright = false;
            for (int i = 0; i < count; i++) {
                if (states[i].fullBright()) {
                    anyBright = true;
                    break;
                }
            }
            if (anyBright) {
                VertexConsumer transVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                for (int i = 0; i < count; i++) {
                    if (states[i].fullBright()) {
                        renderPieceForPass(Pass.TRANS, transVc, poseStack, parentModel, states[i], time, true, packedLight, overlay);
                    }
                }
            }
        }
    }

    /**
     * Renders sleek first-person forearm gauntlet & orbital wrist ring anchored at the player's arm pose.
     * Bulk shoulder armor is omitted so sightlines remain clean.
     */
    public static void renderFirstPersonArm(
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            Player player, HumanoidArm arm, ItemStack chestStack, ItemEnergyArmorSC armor
    ) {
        long ms = Util.getMillis();
        float time = (ms % 100_000L) * 0.001F;
        boolean airborne = !player.onGround() && !player.isInWater();
        float hurtFlash = player.hurtTime > 0 ? Math.clamp(player.hurtTime / 10.0F, 0.0F, 1.0F) : 0.0F;
        PieceState st = computeState(chestStack, armor, EquipmentSlot.CHEST, player, packedLight, time, false, airborne, hurtFlash);
        boolean right = arm == HumanoidArm.RIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;

        poseStack.pushPose();
        try {
            poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);

            VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
            renderForearmGauntlet(Pass.SOLID, solidVc, poseStack, st, right, true, time, packedLight, overlay);

            VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
            renderForearmGauntlet(Pass.GLOW, glowVc, poseStack, st, right, true, time, packedLight, overlay);

            if (st.fullBright()) {
                VertexConsumer transVc = bufferSource.getBuffer(RenderType.entityTranslucent(WHITE_TEX));
                renderForearmGauntlet(Pass.TRANS, transVc, poseStack, st, right, true, time, packedLight, overlay);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static PieceState computeState(
            ItemStack stack, ItemEnergyArmorSC armor, EquipmentSlot slot,
            LivingEntity entity, int packedLight, float time,
            boolean isMannequin, boolean airborne, float hurtFlash
    ) {
        ArmorSuit suit = armor.getSuit();
        long maxEu = Math.max(1L, armor.getMaxEnergy(stack));
        float charge = Math.clamp((float) armor.getEnergy(stack) / (float) maxEu, 0.0F, 1.0F);
        boolean hasHe = armor.getGasMb(stack, "liquid_helium") > 0;
        boolean jammed = ItemEnergyArmorSC.isJammed(stack);
        int heatPct = armor.getHeatPercent(stack);
        float heatRatio = Math.clamp(heatPct / 100.0F, 0.0F, 1.0F);
        int customRgb = ItemEnergyArmorSC.getGlowColorRgb(stack);

        int glowRgb = baseGlowRgb(suit, stack, time);
        int glowLight = LightTexture.FULL_BRIGHT;
        boolean fullBright = true;
        boolean warningPulse = false;

        if (jammed) {
            int n = (int) ((Math.round(time * 20.0F) * 7919L + entity.getId() * 131L + slot.ordinal() * 17L) % 23L);
            if (n == 0 || n == 7) {
                glowRgb = 0x6ED6FF;
            } else {
                glowRgb = 0x26323D;
                glowLight = packedLight;
                fullBright = false;
            }
        } else if (!isMannequin && (charge <= 0.0F || !hasHe)) {
            warningPulse = true;
            float pulse = 0.40F + 0.60F * (0.5F + 0.5F * (float) Math.sin(time * 3.8F));
            glowRgb = mix(0x3A0909, WARN_RED, pulse);
        } else if (heatPct >= 70) {
            warningPulse = true;
            float t = Math.clamp((heatPct - 70) / 30.0F, 0.0F, 1.0F);
            float pulse = 0.55F + 0.45F * (0.5F + 0.5F * (float) Math.sin(time * 8.0F));
            glowRgb = mix(glowRgb, mix(HEAT_ORANGE, WARN_RED, pulse), 0.55F + 0.45F * t);
        } else if (customRgb != 0) {
            float breath = 0.88F + 0.12F * (float) Math.sin(time * 3.0F);
            glowRgb = scaleRgb(customRgb & 0xFFFFFF, breath);
        } else if (!isMannequin && charge < 0.15F) {
            int flicker = (int) (((long) (time * 20.0F) * 7919L + entity.getId() * 31L) % 10L);
            glowRgb = scaleRgb(glowRgb, flicker < 4 ? 0.35F : 0.90F);
        }

        if (!isMannequin && !jammed && hasHe && charge > 0.0F && allToggleableChipsOff(stack)) {
            glowRgb = scaleRgb(glowRgb, 0.35F);
            glowLight = packedLight;
            fullBright = false;
        }

        if (hurtFlash > 0.0F && fullBright) {
            glowRgb = mix(glowRgb, 0xFFFFFF, 0.50F * hurtFlash);
        }

        int coreRgb = mix(glowRgb, 0xFFFFFF, suit == ArmorSuit.NANO ? 0.72F : 0.80F);
        boolean visionBoost = slot == EquipmentSlot.HEAD
                && fullBright
                && ((ItemEnergyArmorSC.hasChip(stack, ArmorChipKind.THERMAL_VISION)
                        && !ItemEnergyArmorSC.isChipDisabled(stack, ArmorChipKind.THERMAL_VISION))
                    || (ItemEnergyArmorSC.hasChip(stack, ArmorChipKind.SEARCHLIGHT)
                        && !ItemEnergyArmorSC.isChipDisabled(stack, ArmorChipKind.SEARCHLIGHT)));
        if (visionBoost) {
            glowRgb = mix(glowRgb, 0xFFFFFF, 0.25F);
            coreRgb = 0xFFFFFF;
        }

        return new PieceState(slot, suit, glowRgb, coreRgb, glowLight, fullBright,
                warningPulse, visionBoost, airborne, hurtFlash, charge, heatRatio, entity.getId());
    }

    private static int baseGlowRgb(ArmorSuit suit, ItemStack stack, float time) {
        return switch (suit) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> exoIridescentRgb(time);
            case SINGULAR -> ItemEnergyArmorSC.getScheme(stack).swatchArgb() & 0xFFFFFF;
        };
    }

    /** Smooth cyclic neon violet -> magenta-pink -> electric blue (strictly NO green). */
    private static int exoIridescentRgb(float time) {
        float phase = (time * 0.55F) % 3.0F;
        if (phase < 0.0F) phase += 3.0F;
        int violet = 0xA855F7;
        int pink = 0xEC4899;
        int blue = 0x38BDF8;
        if (phase < 1.0F) return mix(violet, pink, phase);
        if (phase < 2.0F) return mix(pink, blue, phase - 1.0F);
        return mix(blue, violet, phase - 2.0F);
    }

    private static boolean allToggleableChipsOff(ItemStack stack) {
        List<ArmorChipKind> chips = ItemEnergyArmorSC.getInstalledChips(stack);
        boolean anyToggleable = false;
        for (ArmorChipKind c : chips) {
            if (c.toggleable()) {
                anyToggleable = true;
                if (!ItemEnergyArmorSC.isChipDisabled(stack, c)) return false;
            }
        }
        return anyToggleable;
    }

    private static void renderPieceForPass(
            Pass pass, VertexConsumer vc, PoseStack poseStack, HumanoidModel<?> parent,
            PieceState st, float time, boolean highDetail, int light, int overlay
    ) {
        switch (st.slot()) {
            case HEAD -> {
                poseStack.pushPose();
                try {
                    parent.head.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderHelmet(pass, vc, poseStack, st, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            case CHEST -> {
                poseStack.pushPose();
                try {
                    parent.body.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderChestTorso(pass, vc, poseStack, st, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    parent.rightArm.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderArm(pass, vc, poseStack, st, true, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    parent.leftArm.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderArm(pass, vc, poseStack, st, false, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            case LEGS -> {
                poseStack.pushPose();
                try {
                    parent.body.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderWaistBelt(pass, vc, poseStack, st, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    parent.rightLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderThigh(pass, vc, poseStack, st, true, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    parent.leftLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderThigh(pass, vc, poseStack, st, false, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            case FEET -> {
                poseStack.pushPose();
                try {
                    parent.rightLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderBoot(pass, vc, poseStack, st, true, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    parent.leftLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderBoot(pass, vc, poseStack, st, false, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            default -> {}
        }
    }

    // ==================== HELMET ====================

    private static void renderHelmet(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            float time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();

        switch (st.suit()) {
            case NANO -> {
                // Angled matte tactical crown & brow ridge
                box(pass, vc, p, -4.65F, -8.85F, -4.75F, 4.65F, -6.10F, 4.75F, NANO_BODY, light, overlay);
                box(pass, vc, p, -3.20F, -9.25F, -4.20F, 3.20F, -8.70F, 4.20F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -4.90F, -6.15F, -5.05F, 4.90F, -5.45F, -4.00F, NANO_DARK, light, overlay);
                // Side & back armor shell
                box(pass, vc, p, -4.75F, -6.10F, -3.60F, -3.95F, -0.25F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -6.10F, -3.60F, 4.75F, -0.25F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, -4.65F, -6.10F, 3.85F, 4.65F, -0.20F, 4.85F, NANO_BODY, light, overlay);
                // Jaw / chin respirator guard
                box(pass, vc, p, -4.35F, -3.70F, -4.95F, 4.35F, -0.25F, -3.75F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.50F, -2.70F, -5.20F, 2.50F, -0.75F, -4.75F, NANO_BODY, light, overlay);
                // Horizontal glowing cyan visor slit
                boxGlow(pass, vc, p, -4.15F, -5.35F, -4.95F, 4.15F, -4.05F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.50F, -4.95F, -5.05F, 3.50F, -4.45F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.45F, -5.65F, -5.25F, 4.45F, -3.75F, -4.80F, gRgb, st.visionBoost() ? 130 : 85, overlay);
                }
                // Right-temple tactical lamp/sensor pod
                box(pass, vc, p, -5.35F, -6.30F, -1.80F, -4.65F, -4.30F, 1.80F, NANO_TRIM, light, overlay);
                boxGlow(pass, vc, p, -5.45F, -5.75F, -1.60F, -5.20F, -4.95F, -0.60F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Sculpted pearl-white titanium shell
                box(pass, vc, p, -4.75F, -8.85F, -4.80F, 4.75F, -5.95F, 4.80F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.80F, -5.95F, -3.20F, -4.00F, -0.25F, 4.80F, Q_BODY, light, overlay);
                box(pass, vc, p, 4.00F, -5.95F, -3.20F, 4.80F, -0.25F, 4.80F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.95F, 3.90F, 4.75F, -0.20F, 4.95F, Q_BODY, light, overlay);
                // Warm gold central crest & brow trim
                box(pass, vc, p, -1.10F, -9.45F, -5.05F, 1.10F, -5.75F, 3.90F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.95F, -6.15F, -5.10F, 4.95F, -5.40F, -3.70F, Q_GOLD, light, overlay);
                // Gold cheek & jaw frame
                box(pass, vc, p, -4.85F, -5.40F, -4.95F, -3.45F, -0.25F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, 3.45F, -5.40F, -4.95F, 4.85F, -0.25F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, -3.45F, -2.10F, -5.00F, 3.45F, -0.25F, -3.80F, Q_DARK, light, overlay);
                // Sky-cyan T-visor
                boxGlow(pass, vc, p, -3.55F, -5.35F, -4.95F, 3.55F, -3.75F, -4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.25F, -3.85F, -4.95F, 1.25F, -2.15F, -4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.95F, -4.95F, -5.05F, 2.95F, -4.25F, -4.80F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.80F, -5.55F, -5.25F, 3.80F, -3.55F, -4.80F, gRgb, st.visionBoost() ? 135 : 90, overlay);
                }
                // Variant A2: swept-back white & gold comm-antennas on both temples
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.75F;
                    box(pass, vc, p, bx - 0.35F, -6.50F, -1.20F, bx + 0.35F, -3.80F, 1.40F, Q_GOLD_D, light, overlay);
                    strut(pass, vc, p, bx, -5.80F, 0.20F, bx + side * 1.15F, -9.80F, 1.80F, 0.36F, 0.50F, Q_BODY, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.65F, -7.80F, 1.10F, bx + side * 1.20F, -9.95F, 1.90F, 0.22F, 0.24F, gRgb, gLight, overlay);
                }
            }
            case EXO -> {
                // Deep indigo-slate angular stealth helm
                box(pass, vc, p, -4.75F, -8.90F, -4.85F, 4.75F, -6.00F, 4.85F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.85F, -6.00F, -3.10F, -4.00F, -0.25F, 4.85F, EXO_BODY, light, overlay);
                box(pass, vc, p, 4.00F, -6.00F, -3.10F, 4.85F, -0.25F, 4.85F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -6.00F, 3.85F, 4.75F, -0.20F, 4.95F, EXO_DARK, light, overlay);
                // Gold forehead, crown line & cheek armor
                box(pass, vc, p, -1.05F, -9.30F, -4.95F, 1.05F, -6.10F, 4.30F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.95F, -6.20F, -5.15F, 4.95F, -5.50F, -3.65F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.85F, -5.50F, -5.00F, -3.10F, -0.25F, -3.50F, EXO_GOLD_D, light, overlay);
                box(pass, vc, p, 3.10F, -5.50F, -5.00F, 4.85F, -0.25F, -3.50F, EXO_GOLD_D, light, overlay);
                // Crown glowing iridescent seam
                boxGlow(pass, vc, p, -0.45F, -9.45F, -4.40F, 0.45F, -9.15F, 3.80F, gRgb, gLight, overlay);
                // Iridescent T-visor
                boxGlow(pass, vc, p, -3.15F, -5.45F, -5.00F, 3.15F, -3.65F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.15F, -3.70F, -5.00F, 1.15F, -1.00F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.60F, -5.00F, -5.10F, 2.60F, -4.25F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.45F, -5.65F, -5.30F, 3.45F, -3.45F, -4.85F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                // Swept-back golden ear-fins
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.80F;
                    box(pass, vc, p, bx - 0.35F, -6.55F, -1.50F, bx + 0.35F, -3.60F, 1.50F, EXO_GOLD, light, overlay);
                    strut(pass, vc, p, bx, -5.60F, 0.60F, bx + side * 0.90F, -9.20F, 3.10F, 0.38F, 0.55F, EXO_LIGHT, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.50F, -7.20F, 1.85F, bx + side * 0.95F, -9.35F, 3.25F, 0.22F, 0.24F, gRgb, gLight, overlay);
                }
            }
            case SINGULAR -> {
                // Obsidian faceted stealth helm
                box(pass, vc, p, -4.75F, -8.90F, -4.85F, 4.75F, -5.75F, 4.85F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.85F, -5.75F, -3.20F, -4.00F, -0.25F, 4.85F, SING_DARK, light, overlay);
                box(pass, vc, p, 4.00F, -5.75F, -3.20F, 4.85F, -0.25F, 4.85F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.75F, -5.75F, 3.85F, 4.75F, -0.20F, 4.95F, SING_DARK, light, overlay);
                // Beveled center brow & cheek plates
                box(pass, vc, p, -1.10F, -9.25F, -5.15F, 1.10F, -0.45F, -3.70F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.85F, -5.75F, -5.05F, -1.10F, -0.30F, -3.80F, SING_EDGE, light, overlay);
                box(pass, vc, p, 1.10F, -5.75F, -5.05F, 4.85F, -0.30F, -3.80F, SING_EDGE, light, overlay);
                // Twin fierce glowing eye slits
                boxGlow(pass, vc, p, -3.95F, -5.20F, -5.15F, -1.35F, -4.00F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.35F, -5.20F, -5.15F, 3.95F, -4.00F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.45F, -4.85F, -5.25F, -1.75F, -4.35F, -5.00F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.75F, -4.85F, -5.25F, 3.45F, -4.35F, -5.00F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.25F, -5.45F, -5.45F, -1.15F, -3.75F, -5.00F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                    boxTrans(pass, vc, p, 1.15F, -5.45F, -5.45F, 4.25F, -3.75F, -5.00F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                // Geometric glowing crown & cheek plasma veins
                boxGlow(pass, vc, p, -0.35F, -9.35F, -4.95F, 0.35F, -6.10F, 4.65F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.95F, -7.85F, -3.60F, -4.60F, -7.35F, 4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.60F, -7.85F, -3.60F, 4.95F, -7.35F, 4.40F, gRgb, gLight, overlay);
                // Side crown horns
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.25F;
                    box(pass, vc, p, bx - 0.55F, -10.35F, -2.50F, bx + 0.55F, -8.50F, 3.20F, SING_EDGE, light, overlay);
                    boxGlow(pass, vc, p, bx - 0.25F, -10.50F, -2.20F, bx + 0.25F, -9.90F, 2.80F, gRgb, gLight, overlay);
                }
            }
        }
    }

    // ==================== CHEST TORSO ====================

    private static void renderChestTorso(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            float time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();

        switch (st.suit()) {
            case NANO -> {
                // Tactical pectoral plates
                box(pass, vc, p, -4.65F, -0.20F, -3.25F, 4.65F, 6.40F, -2.25F, NANO_BODY, light, overlay);
                box(pass, vc, p, -3.95F, 6.40F, -2.95F, 3.95F, 10.60F, -2.25F, NANO_DARK, light, overlay);
                box(pass, vc, p, -4.40F, 0.30F, -3.55F, -0.60F, 4.20F, -3.00F, NANO_TRIM, light, overlay);
                box(pass, vc, p, 0.60F, 0.30F, -3.55F, 4.40F, 4.20F, -3.00F, NANO_TRIM, light, overlay);
                // Cyan chest chevron seams
                boxGlow(pass, vc, p, -2.40F, 4.55F, -3.38F, 2.40F, 5.15F, -3.00F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.40F, 5.05F, -3.20F, 0.40F, 9.20F, -2.80F, gRgb, gLight, overlay);
                // Ribbed battery backpack with live EU charge level
                box(pass, vc, p, -3.45F, 0.50F, 2.35F, 3.45F, 9.20F, 4.55F, NANO_BODY, light, overlay);
                box(pass, vc, p, -2.95F, 1.30F, 4.40F, 2.95F, 2.30F, 4.95F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.95F, 3.90F, 4.40F, 2.95F, 4.90F, 4.95F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.95F, 6.50F, 4.40F, 2.95F, 7.50F, 4.95F, NANO_DARK, light, overlay);
                float filledH = Math.max(0.45F, 6.80F * st.chargeRatio());
                boxGlow(pass, vc, p, -0.75F, 8.20F - filledH, 4.55F, 0.75F, 8.20F, 5.02F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Pearl-white layered chestplate & gold frame
                box(pass, vc, p, -4.75F, -0.25F, -3.30F, 4.75F, 6.80F, -2.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.05F, 6.80F, -3.00F, 4.05F, 10.60F, -2.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.85F, 0.00F, -3.50F, 4.85F, 1.05F, -2.40F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.40F, 1.15F, -3.65F, -1.55F, 4.60F, -3.00F, Q_GOLD, light, overlay);
                box(pass, vc, p, 1.55F, 1.15F, -3.65F, 4.40F, 4.60F, -3.00F, Q_GOLD, light, overlay);
                // Octagonal glowing sky-cyan chest reactor core
                box(pass, vc, p, -1.65F, 2.00F, -3.75F, 1.65F, 5.30F, -3.00F, Q_GOLD_D, light, overlay);
                boxGlow(pass, vc, p, -1.20F, 2.45F, -3.85F, 1.20F, 4.85F, -3.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.65F, 3.00F, -3.95F, 0.65F, 4.30F, -3.70F, cRgb, gLight, overlay);
                // Back armor plate + Variant A2 curved glowing segmented energy spine
                box(pass, vc, p, -4.60F, 0.20F, 2.25F, 4.60F, 9.80F, 3.25F, Q_BODY, light, overlay);
                box(pass, vc, p, -1.45F, 0.40F, 3.10F, 1.45F, 10.00F, 3.85F, Q_GOLD, light, overlay);
                for (int i = 0; i < 5; i++) {
                    float sy = 1.00F + i * 1.95F;
                    float archZ = 3.90F + (float) Math.sin((i / 4.0F) * Math.PI) * 1.35F;
                    float wave = 0.65F + 0.35F * (float) Math.sin(time * 4.5F - i * 0.9F);
                    box(pass, vc, p, -0.95F, sy - 0.55F, archZ - 0.45F, 0.95F, sy + 0.55F, archZ + 0.45F, Q_GOLD_D, light, overlay);
                    boxGlow(pass, vc, p, -0.60F, sy - 0.35F, archZ + 0.10F, 0.60F, sy + 0.35F, archZ + 0.65F,
                            scaleRgb(gRgb, wave), gLight, overlay);
                }
            }
            case EXO -> {
                // Deep indigo-slate beveled chestplate + gold trim
                box(pass, vc, p, -4.80F, -0.25F, -3.35F, 4.80F, 7.00F, -2.20F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.15F, 7.00F, -3.00F, 4.15F, 10.60F, -2.20F, EXO_DARK, light, overlay);
                box(pass, vc, p, -4.90F, 0.00F, -3.55F, 4.90F, 0.95F, -2.35F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.55F, 1.00F, -3.65F, -1.75F, 4.75F, -3.05F, EXO_LIGHT, light, overlay);
                box(pass, vc, p, 1.75F, 1.00F, -3.65F, 4.55F, 4.75F, -3.05F, EXO_LIGHT, light, overlay);
                // Glowing iridescent chest seams
                boxGlow(pass, vc, p, -3.85F, 5.20F, -3.45F, -1.60F, 5.75F, -3.10F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.60F, 5.20F, -3.45F, 3.85F, 5.75F, -3.10F, gRgb, gLight, overlay);
                // Rotating octagonal gold & iridescent reactor core
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.60F, -3.55F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.55F, 0.42F, 0.30F, 8, EXO_GOLD, light, overlay, false, 0);
                    ps.mulPose(Axis.ZP.rotationDegrees(time * (st.airborne() ? 140.0F : 45.0F)));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 1.05F, 0.28F, 0.25F, 8, gRgb, gLight, overlay, true, 0);
                    boxGlow(pass, vc, rp, -0.58F, -0.58F, -0.22F, 0.58F, 0.58F, 0.22F, cRgb, gLight, overlay);
                    if (highDetail) {
                        boxTrans(pass, vc, rp, -1.45F, -1.45F, -0.35F, 1.45F, 1.45F, 0.35F, gRgb, 75, overlay);
                    }
                } finally {
                    ps.popPose();
                }
                // Back flight core housing
                box(pass, vc, p, -3.20F, 0.50F, 2.30F, 3.20F, 8.80F, 3.65F, EXO_DARK, light, overlay);
                box(pass, vc, p, -1.80F, 1.20F, 3.45F, 1.80F, 7.60F, 4.15F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, -0.85F, 1.90F, 3.95F, 0.85F, 6.80F, 4.35F, gRgb, gLight, overlay);
                // 4 sleek foldable angular stabilizer blades (expand & glow brighter when airborne!)
                float spread = st.airborne() ? 18.0F : 0.0F;
                float bob = (float) Math.sin(time * 2.6F) * (st.airborne() ? 2.5F : 0.8F);
                for (int side : new int[]{-1, 1}) {
                    // Upper wing blade
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.40F, 1.80F, 3.85F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-26.0F - spread * 0.4F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (24.0F + spread + bob)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 5.80F, -7.80F, 0.0F, 0.72F, 0.32F, EXO_BODY, light, overlay);
                        strut(pass, vc, wp, side * 4.40F, -5.90F, 0.0F, side * 6.20F, -8.30F, 0.0F, 0.52F, 0.34F, EXO_GOLD, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.60F, -0.80F, 0.0F, side * 6.40F, -8.60F, 0.0F, 0.24F, 0.38F, gRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.80F, -1.00F, 0.0F, side * 6.70F, -8.90F, 0.0F, 0.55F, 0.46F, gRgb, st.airborne() ? 125 : 75, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                    // Lower wing blade
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.10F, 5.40F, 3.70F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-20.0F - spread * 0.3F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (-32.0F - spread * 0.7F - bob * 0.5F)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 4.20F, 5.60F, 0.0F, 0.58F, 0.28F, EXO_BODY, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.50F, 0.70F, 0.0F, side * 4.70F, 6.10F, 0.0F, 0.22F, 0.34F, gRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.60F, 0.80F, 0.0F, side * 5.00F, 6.40F, 0.0F, 0.48F, 0.42F, gRgb, st.airborne() ? 115 : 65, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
            }
            case SINGULAR -> {
                // Obsidian faceted chestplate
                box(pass, vc, p, -4.85F, -0.25F, -3.35F, 4.85F, 7.20F, -2.20F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.15F, 7.20F, -3.00F, 4.15F, 10.60F, -2.20F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.60F, 0.25F, -3.65F, -2.35F, 4.85F, -3.00F, SING_EDGE, light, overlay);
                box(pass, vc, p, 2.35F, 0.25F, -3.65F, 4.60F, 4.85F, -3.00F, SING_EDGE, light, overlay);
                // Glowing plasma veins
                boxGlow(pass, vc, p, -4.50F, 5.55F, -3.48F, -2.00F, 6.05F, -3.10F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 2.00F, 5.55F, -3.48F, 4.50F, 6.05F, -3.10F, gRgb, gLight, overlay);
                // Open 16-toothed gear ring holding swirling black-hole void core on chestplate!
                ps.pushPose();
                try {
                    ps.translate(0.0F, 4.10F, -3.65F);
                    float spinSpeed = st.airborne() ? 95.0F : 32.0F;
                    ps.mulPose(Axis.ZP.rotationDegrees(time * spinSpeed));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 1.95F, 0.34F, 0.32F, 16, SING_EDGE, light, overlay, false, 0);
                    for (int i = 0; i < 16; i += 2) {
                        double a = i * (2.0 * Math.PI / 16.0);
                        float tx = (float) Math.cos(a) * 2.35F;
                        float ty = (float) Math.sin(a) * 2.35F;
                        boxGlow(pass, vc, rp, tx - 0.22F, ty - 0.22F, -0.22F, tx + 0.22F, ty + 0.22F, 0.22F, gRgb, gLight, overlay);
                    }
                    // Inner glowing event-horizon ring + pitch-black singularity core
                    drawRing(pass, vc, rp, 1.48F, 0.22F, 0.28F, 12, cRgb, gLight, overlay, true, 0);
                    box(pass, vc, rp, -1.10F, -1.10F, -0.26F, 1.10F, 1.10F, 0.26F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
                    if (highDetail) {
                        drawRing(pass, vc, rp, 1.72F, 0.48F, 0.36F, 12, gRgb, 110, overlay, false, 110);
                    }
                } finally {
                    ps.popPose();
                }
                // Variant A2: crackling animated plasma arcs around the chest reactor (highDetail only)
                if (highDetail && st.fullBright()) {
                    ps.pushPose();
                    try {
                        ps.translate(0.0F, 4.10F, -3.72F);
                        PoseStack.Pose ap = ps.last();
                        for (int i = 0; i < 4; i++) {
                            float step = (float) Math.floor(time * 14.0F + i * 3.7F);
                            double a0 = (i * 0.5 * Math.PI) + Math.sin(step * 1.9F + st.entityId()) * 0.42F;
                            double a1 = a0 + 0.65F;
                            float rIn = 2.05F;
                            float rMid = 2.75F + (float) Math.sin(step * 3.1F) * 0.35F;
                            float rOut = 2.45F;
                            float x0 = (float) Math.cos(a0) * rIn, y0 = (float) Math.sin(a0) * rIn;
                            float xm = (float) Math.cos((a0 + a1) * 0.5) * rMid, ym = (float) Math.sin((a0 + a1) * 0.5) * rMid;
                            float x1 = (float) Math.cos(a1) * rOut, y1 = (float) Math.sin(a1) * rOut;
                            strutGlow(pass, vc, ap, x0, y0, 0.0F, xm, ym, 0.0F, 0.14F, 0.14F, cRgb, gLight, overlay);
                            strutGlow(pass, vc, ap, xm, ym, 0.0F, x1, y1, 0.0F, 0.14F, 0.14F, gRgb, gLight, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
                // Back dorsal reactor housing + rotating circular gravity halo!
                box(pass, vc, p, -3.10F, 0.80F, 2.30F, 3.10F, 8.20F, 3.55F, SING_DARK, light, overlay);
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.20F, 4.45F);
                    float haloScale = st.airborne() ? 1.18F : 1.00F;
                    ps.scale(haloScale, haloScale, 1.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(-time * (st.airborne() ? 115.0F : 40.0F)));
                    PoseStack.Pose hp = ps.last();
                    drawRing(pass, vc, hp, 5.80F, 0.46F, 0.30F, 16, SING_EDGE, light, overlay, false, 0);
                    drawRing(pass, vc, hp, 5.25F, 0.30F, 0.36F, 16, gRgb, gLight, overlay, true, 0);
                    if (highDetail) {
                        drawRing(pass, vc, hp, 5.65F, 0.85F, 0.45F, 16, gRgb, st.airborne() ? 120 : 80, overlay, false, st.airborne() ? 120 : 80);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
    }

    // ==================== ARMS & ORBITAL WRIST RINGS ====================

    private static void renderArm(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, float time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        float cx = right ? -1.0F : 1.0F;

        switch (st.suit()) {
            case NANO -> {
                // Angled shoulder cap
                box(pass, vc, p, cx - 2.75F, -3.05F, -2.75F, cx + 2.75F, 1.50F, 2.75F, NANO_BODY, light, overlay);
                box(pass, vc, p, cx + side * 1.40F, -3.35F, -2.40F, cx + side * 3.05F, -0.40F, 2.40F, NANO_TRIM, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.70F, -0.10F, -1.60F, cx + side * 2.95F, 1.20F, 1.60F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Layered pearl-white & warm gold pauldron
                box(pass, vc, p, cx - 2.95F, -3.20F, -2.95F, cx + 2.95F, 1.40F, 2.95F, Q_BODY, light, overlay);
                box(pass, vc, p, cx - 3.15F, -3.45F, -3.15F, cx + 3.15F, -2.20F, 3.15F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.80F, -1.60F, -1.80F, cx + side * 3.10F, 0.20F, 1.80F, gRgb, gLight, overlay);
                // Variant A2: hovering detached golden shoulder corner-fins
                float bob = (float) Math.sin(time * 2.8F + (right ? 0.0F : 1.2F)) * 0.45F;
                ps.pushPose();
                try {
                    ps.translate(cx + side * 3.45F, -3.30F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * -26.0F));
                    PoseStack.Pose fp = ps.last();
                    box(pass, vc, fp, -0.50F, -2.40F, -1.90F, 0.50F, 0.80F, 1.90F, Q_GOLD, light, overlay);
                    boxGlow(pass, vc, fp, -0.22F, -2.75F, -1.40F, 0.22F, -2.10F, 1.40F, gRgb, gLight, overlay);
                } finally {
                    ps.popPose();
                }
            }
            case EXO -> {
                // Multi-layered indigo & gold pauldron
                box(pass, vc, p, cx - 3.00F, -3.25F, -3.00F, cx + 3.00F, 1.60F, 3.00F, EXO_BODY, light, overlay);
                box(pass, vc, p, cx - 3.20F, -3.50F, -3.20F, cx + 3.20F, -2.25F, 3.20F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.85F, -1.55F, -1.85F, cx + side * 3.15F, 0.55F, 1.85F, gRgb, gLight, overlay);
            }
            case SINGULAR -> {
                // Obsidian base cap + Variant A2 detached levitating shoulder shard wedge!
                box(pass, vc, p, cx - 2.85F, -2.95F, -2.85F, cx + 2.85F, 1.30F, 2.85F, SING_BODY, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.75F, -1.40F, -1.50F, cx + side * 2.98F, 0.80F, 1.50F, gRgb, gLight, overlay);
                float bob = (float) Math.sin(time * 2.4F + (right ? 0.0F : 1.7F)) * 0.55F;
                float tilt = st.airborne() ? 32.0F : 22.0F;
                ps.pushPose();
                try {
                    ps.translate(cx + side * 3.55F, -3.20F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * -tilt));
                    PoseStack.Pose sp = ps.last();
                    box(pass, vc, sp, -0.70F, -2.80F, -2.10F, 0.70F, 1.30F, 2.10F, SING_EDGE, light, overlay);
                    boxGlow(pass, vc, sp, -0.30F, -3.15F, -1.60F, 0.30F, 1.55F, 1.60F, gRgb, gLight, overlay);
                    if (highDetail) {
                        boxTrans(pass, vc, sp, -0.95F, -3.35F, -2.35F, 0.95F, 1.75F, 2.35F, gRgb, 70, overlay);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
        renderForearmGauntlet(pass, vc, ps, st, right, highDetail, time, light, overlay);
    }

    private static void renderForearmGauntlet(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, boolean highDetail, float time, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        float cx = right ? -1.0F : 1.0F;

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, cx - 2.65F, 5.40F, -2.65F, cx + 2.65F, 9.60F, 2.65F, NANO_DARK, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.55F, 5.90F, -1.10F, cx + side * 2.82F, 8.70F, 1.10F, gRgb, gLight, overlay);
                // Variant A2: rotating cyan orbital wrist ring
                if (highDetail) {
                    drawHorizontalOrbitalRing(pass, vc, ps, cx, 7.45F, 0.0F, 3.05F, 0.24F, 0.32F, 8,
                            time * 75.0F * side, gRgb, gLight, overlay, true);
                }
            }
            case QUANTUM -> {
                box(pass, vc, p, cx - 2.68F, 5.20F, -2.68F, cx + 2.68F, 9.60F, 2.68F, Q_BODY, light, overlay);
                box(pass, vc, p, cx - 2.80F, 8.20F, -2.80F, cx + 2.80F, 9.35F, 2.80F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.58F, 5.70F, -1.00F, cx + side * 2.88F, 7.90F, 1.00F, gRgb, gLight, overlay);
            }
            case EXO -> {
                box(pass, vc, p, cx - 2.72F, 5.10F, -2.72F, cx + 2.72F, 9.65F, 2.72F, EXO_BODY, light, overlay);
                box(pass, vc, p, cx - 2.84F, 8.30F, -2.84F, cx + 2.84F, 9.45F, 2.84F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.62F, 5.60F, -1.10F, cx + side * 2.92F, 8.00F, 1.10F, gRgb, gLight, overlay);
                // Variant A2: rotating iridescent orbital wrist ring
                if (highDetail) {
                    drawHorizontalOrbitalRing(pass, vc, ps, cx, 7.10F, 0.0F, 3.20F, 0.26F, 0.36F, 10,
                            time * (st.airborne() ? 150.0F : 85.0F) * side, gRgb, gLight, overlay, true);
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, cx - 2.72F, 5.10F, -2.72F, cx + 2.72F, 9.65F, 2.72F, SING_BODY, light, overlay);
                boxGlow(pass, vc, p, cx + side * 2.60F, 5.45F, -0.80F, cx + side * 2.92F, 8.85F, 0.80F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, cx - 2.82F, 8.60F, -2.82F, cx + 2.82F, 9.10F, 2.82F, gRgb, gLight, overlay);
            }
        }
    }

    // ==================== LEGS & WAIST ====================

    private static void renderWaistBelt(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        int bodyCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        box(pass, vc, p, -4.65F, 10.10F, -2.70F, 4.65F, 12.10F, 2.70F, bodyCol, light, overlay);
        boxGlow(pass, vc, p, -1.25F, 10.50F, -2.95F, 1.25F, 11.70F, -2.55F, gRgb, gLight, overlay);
    }

    private static void renderThigh(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;

        int plateCol = switch (st.suit()) {
            case NANO -> NANO_BODY;
            case QUANTUM -> Q_BODY;
            case EXO -> EXO_BODY;
            case SINGULAR -> SING_BODY;
        };
        int kneeCol = switch (st.suit()) {
            case NANO -> NANO_TRIM;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        box(pass, vc, p, -2.58F, 0.20F, -2.62F, 2.58F, 6.20F, 2.62F, plateCol, light, overlay);
        // Sculpted 3D knee guard
        box(pass, vc, p, -2.20F, 4.10F, -3.15F, 2.20F, 6.85F, -2.20F, kneeCol, light, overlay);
        // Outer glowing thigh energy seam
        boxGlow(pass, vc, p, side * 2.45F - 0.16F, 1.10F, -0.55F, side * 2.45F + 0.16F, 5.40F, 0.55F, gRgb, gLight, overlay);
        if (st.suit() == ArmorSuit.SINGULAR || st.suit() == ArmorSuit.EXO) {
            boxGlow(pass, vc, p, -1.30F, 5.05F, -3.28F, 1.30F, 5.60F, -2.95F, gRgb, gLight, overlay);
        }
    }

    // ==================== BOOTS & ANTIGRAV RINGS ====================

    private static void renderBoot(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, float time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;

        int greaveCol = switch (st.suit()) {
            case NANO -> NANO_BODY;
            case QUANTUM -> Q_BODY;
            case EXO -> EXO_BODY;
            case SINGULAR -> SING_BODY;
        };
        int toeCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        box(pass, vc, p, -2.68F, 7.20F, -2.72F, 2.68F, 12.25F, 2.72F, greaveCol, light, overlay);
        box(pass, vc, p, -2.75F, 10.20F, -3.25F, 2.75F, 12.35F, 2.85F, toeCol, light, overlay);
        boxGlow(pass, vc, p, -2.30F, 11.45F, -3.38F, 2.30F, 11.95F, -3.05F, gRgb, gLight, overlay);

        // Variant A2: levitating antigrav boot rings on EXO & SINGULAR!
        if (st.suit() == ArmorSuit.EXO || st.suit() == ArmorSuit.SINGULAR) {
            float spinSpeed = (st.airborne() ? 220.0F : 75.0F) * side;
            drawHorizontalOrbitalRing(pass, vc, ps, 0.0F, 9.80F, 0.0F, 3.45F, 0.30F, 0.40F, 12,
                    time * spinSpeed, gRgb, gLight, overlay, highDetail);
            if (highDetail && st.suit() == ArmorSuit.SINGULAR) {
                ps.pushPose();
                try {
                    ps.translate(0.0F, 9.80F, 0.0F);
                    PoseStack.Pose mp = ps.last();
                    for (int i = 0; i < 6; i++) {
                        double a = time * (st.airborne() ? 3.8F : 1.7F) * side + i * (2.0 * Math.PI / 6.0);
                        float mx = (float) Math.cos(a) * 3.85F;
                        float mz = (float) Math.sin(a) * 3.85F;
                        float my = (float) Math.sin(a * 2.0 + time * 3.0F) * 0.65F;
                        float sz = 0.24F;
                        boxGlow(pass, vc, mp, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz,
                                i % 2 == 0 ? cRgb : gRgb, gLight, overlay);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
    }

    // ==================== RING & PRIMITIVE HELPERS ====================

    private static void drawHorizontalOrbitalRing(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float radius, float thickness, float halfH,
            int segments, float yawDeg, int rgb, int glowLight, int overlay, boolean withAura
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            ps.mulPose(Axis.ZP.rotationDegrees(yawDeg));
            PoseStack.Pose rp = ps.last();
            drawRing(pass, vc, rp, radius, thickness, halfH, segments, rgb, glowLight, overlay, true, 0);
            if (withAura) {
                drawRing(pass, vc, rp, radius + 0.15F, thickness * 1.9F, halfH * 1.5F, segments, rgb, 95, overlay, false, 95);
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
        double step = (2.0 * Math.PI) / segments;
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

    private static int scaleRgb(int rgb, float k) {
        int r = Math.clamp(Math.round(((rgb >> 16) & 0xFF) * k), 0, 255);
        int g = Math.clamp(Math.round(((rgb >> 8) & 0xFF) * k), 0, 255);
        int b = Math.clamp(Math.round((rgb & 0xFF) * k), 0, 255);
        return (r << 16) | (g << 8) | b;
    }

    private static void box(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            int rgb, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, light, overlay);
    }

    private static void boxGlow(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                float x0, float y0, float z0, float x1, float y1, float z1,
                                int rgb, int glowLight, int overlay) {
        if (pass != Pass.GLOW) return;
        boxAlpha(vc, pose, x0, y0, z0, x1, y1, z1, rgb, 255, glowLight, overlay);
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
                                  float halfW, float halfZ, int rgb, int glowLight, int overlay) {
        if (pass != Pass.GLOW) return;
        strutAlpha(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, glowLight, overlay);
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
        float nx = -dy / len;
        float ny = dx / len;
        float px = nx * halfW;
        float py = ny * halfW;
        float zm0 = z0 - halfZ;
        float zp0 = z0 + halfZ;
        float zm1 = z1 - halfZ;
        float zp1 = z1 + halfZ;

        float ax0 = x0 - px, ay0 = y0 - py;
        float bx0 = x0 + px, by0 = y0 + py;
        float ax1 = x1 - px, ay1 = y1 - py;
        float bx1 = x1 + px, by1 = y1 + py;

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quad(vc, pose, ax0, ay0, zp0, ax1, ay1, zp1, bx1, by1, zp1, bx0, by0, zp0, 0, 0, 1, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zm0, bx1, by1, zm1, ax1, ay1, zm1, ax0, ay0, zm0, 0, 0, -1, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp0, bx1, by1, zp1, bx1, by1, zm1, bx0, by0, zm0, nx, ny, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, ax0, ay0, zm0, ax1, ay1, zm1, ax1, ay1, zp1, ax0, ay0, zp0, -nx, -ny, 0, r, g, b, alpha, light, overlay);
        float ux = dx / len, uy = dy / len;
        quad(vc, pose, ax1, ay1, zp1, ax1, ay1, zm1, bx1, by1, zm1, bx1, by1, zp1, ux, uy, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp0, bx0, by0, zm0, ax0, ay0, zm0, ax0, ay0, zp0, -ux, -uy, 0, r, g, b, alpha, light, overlay);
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
