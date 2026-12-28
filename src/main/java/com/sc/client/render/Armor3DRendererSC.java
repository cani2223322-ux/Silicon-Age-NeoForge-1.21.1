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
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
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
 * - NANO (T1): matte charcoal-gunmetal, cyan visor bar, forward-facing lamp, ribbed battery pack, orbital wrist rings.
 * - QUANTUM (T2): pearl-white titanium & warm gold, sky-cyan T-visor, swept-back comm antennas with proud glow,
 *   outward-tilted hovering gold shoulder corner-fins, octagonal chest core, segmented glowing energy spine.
 * - EXO (T3): deep indigo-slate & warm gold + animated iridescent violet-pink-blue plasma (NO green),
 *   swept-back ear-fins, octagonal reactor core, foldable 4-blade back flight stabilizers, orbital wrist & ankle rings.
 * - SINGULAR (T4): pitch-black obsidian void armor + all 14 SingularSchemes, 16-toothed black-hole
 *   chest ring reactor with octagonal horizon core & crackling plasma arcs, outward-tilted floating shoulder shards,
 *   rotating back gravity halo behind the neck, antigrav boot rings with orbiting void motes.
 *
 * Strict sequential 4-pass rendering (SOLID -> GLOW -> GLINT -> TRANS): never holds two non-fixed
 * VertexConsumers simultaneously (safe on Sodium, Iris, EMI). Pure PoseStack + VertexConsumer rendering.
 */
public final class Armor3DRendererSC {

    public static final String LIVE_HUD_TAG = "sc_live_hud";

    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final float PIXEL_SCALE = 1.0F / 16.0F;
    private static final double HIGH_DETAIL_DIST_SQ = 32.0D * 32.0D;
    private static final long START_MS = Util.getMillis();

    // Tier 1: Nano (matte carbon-gunmetal + electric cyan)
    private static final int NANO_BODY = 0x2A313C;
    private static final int NANO_DARK = 0x171C23;
    private static final int NANO_TRIM = 0x434E5E;
    private static final int NANO_GLOW = 0x00E5FF;

    // Tier 2: Quantum (pearl titanium + warm gold + sky cyan)
    private static final int Q_BODY = 0xDFE7F0;
    private static final int Q_DARK = 0x97A6BA;
    private static final int Q_GOLD = 0xE8BE46;
    private static final int Q_GOLD_D = 0xB38A22;
    private static final int Q_GLOW = 0x40C4FF;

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
            boolean hasFoil,
            float hurtFlash,
            float chargeRatio,
            float heatRatio,
            int entityId
    ) {}

    private Armor3DRendererSC() {}

    /** Continuous monotonic animation time in seconds (no 100s modulo jump). */
    private static double animTimeSec() {
        return (Util.getMillis() - START_MS) * 0.001D;
    }

    /**
     * Renders all worn Silicon Age 3D armor pieces for an entity in 4 strict sequential buffer passes.
     */
    public static <T extends LivingEntity> void renderAllEquipped(
            PoseStack poseStack, MultiBufferSource bufferSource, int packedLight,
            T entity, HumanoidModel<?> parentModel, float partialTick
    ) {
        double time = animTimeSec();
        boolean isStand = entity instanceof ArmorStand;
        boolean liveHudDoll = isStand && entity.getTags().contains(LIVE_HUD_TAG);
        boolean showcaseMannequin = isStand && !liveHudDoll;

        Minecraft mc = Minecraft.getInstance();
        boolean highDetail = isStand
                || entity == mc.player
                || mc.screen != null
                || (mc.gameRenderer != null
                && entity.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < HIGH_DETAIL_DIST_SQ);

        LivingEntity stateEntity = (liveHudDoll && mc.player != null) ? mc.player : entity;
        ItemStack flyChest = stateEntity.getItemBySlot(EquipmentSlot.CHEST);
        boolean syncedFly = flyChest.getItem() instanceof ItemEnergyArmorSC
                && ItemEnergyArmorSC.isFlightVisualActive(flyChest);
        boolean airborne = (!isStand || liveHudDoll)
                && !stateEntity.isPassenger()
                && !stateEntity.onClimbable()
                && ((!stateEntity.onGround() && !stateEntity.isInWater())
                || syncedFly
                || (stateEntity instanceof Player p && p.getAbilities().flying));

        boolean slim = stateEntity instanceof AbstractClientPlayer acp
                && acp.getSkin().model() == PlayerSkin.Model.SLIM;

        float hurtFlash = stateEntity.hurtTime > 0
                ? Math.clamp((stateEntity.hurtTime - partialTick) / 10.0F, 0.0F, 1.0F)
                : 0.0F;

        PieceState[] states = new PieceState[4];
        int count = 0;
        boolean anyFoil = false;
        for (EquipmentSlot slot : ARMOR_SLOTS) {
            ItemStack stack = entity.getItemBySlot(slot);
            if (stack.isEmpty() || !(stack.getItem() instanceof ItemEnergyArmorSC armor)) continue;
            PieceState ps = computeState(stack, armor, slot, entity, packedLight, time, showcaseMannequin, airborne, hurtFlash);
            states[count++] = ps;
            if (ps.hasFoil()) anyFoil = true;
        }
        if (count == 0) return;

        int overlay = OverlayTexture.NO_OVERLAY;

        // Pass 1: SOLID opaque armor plates
        VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.SOLID, solidVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
        }

        // Pass 2: GLOW emissive visors, cores, seams, orbital rings, shards
        VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.GLOW, glowVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
        }

        // Pass 3: GLINT enchantment sheen BEFORE translucent auras (entityTranslucent writes depth,
        // which would cull EQUAL_DEPTH_TEST glint faces if rendered earlier)
        if (anyFoil) {
            VertexConsumer glintVc = bufferSource.getBuffer(RenderType.armorEntityGlint());
            for (int i = 0; i < count; i++) {
                if (states[i].hasFoil()) {
                    renderPieceForPass(Pass.SOLID, glintVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
                }
            }
        }

        // Pass 4: TRANS soft energy halos, wing trails, ring auras (highDetail only)
        if (highDetail) {
            boolean anyBright = false;
            for (int i = 0; i < count; i++) {
                if (states[i].fullBright()) {
                    anyBright = true;
                    break;
                }
            }
            if (anyBright) {
                VertexConsumer transVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false));
                for (int i = 0; i < count; i++) {
                    if (states[i].fullBright()) {
                        renderPieceForPass(Pass.TRANS, transVc, poseStack, parentModel, states[i], slim, time, true, packedLight, overlay);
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
            Player player, HumanoidArm arm, boolean slim, ItemStack chestStack, ItemEnergyArmorSC armor
    ) {
        double time = animTimeSec();
        boolean airborne = !player.isPassenger() && !player.onClimbable()
                && ((!player.onGround() && !player.isInWater()) || player.getAbilities().flying);
        float hurtFlash = player.hurtTime > 0 ? Math.clamp(player.hurtTime / 10.0F, 0.0F, 1.0F) : 0.0F;
        PieceState st = computeState(chestStack, armor, EquipmentSlot.CHEST, player, packedLight, time, false, airborne, hurtFlash);
        boolean right = arm == HumanoidArm.RIGHT;
        int overlay = OverlayTexture.NO_OVERLAY;

        poseStack.pushPose();
        try {
            poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);

            VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(WHITE_TEX));
            renderArmUndersleeve(Pass.SOLID, solidVc, poseStack.last(), st, right, slim, -2.28F, 5.35F, packedLight, overlay);
            renderForearmGauntlet(Pass.SOLID, solidVc, poseStack, st, right, slim, true, true, time, packedLight, overlay);

            VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
            renderForearmGauntlet(Pass.GLOW, glowVc, poseStack, st, right, slim, true, true, time, packedLight, overlay);

            if (st.hasFoil()) {
                VertexConsumer glintVc = bufferSource.getBuffer(RenderType.armorEntityGlint());
                renderArmUndersleeve(Pass.SOLID, glintVc, poseStack.last(), st, right, slim, -2.28F, 5.35F, packedLight, overlay);
                renderForearmGauntlet(Pass.SOLID, glintVc, poseStack, st, right, slim, true, true, time, packedLight, overlay);
            }

            if (st.fullBright()) {
                VertexConsumer transVc = bufferSource.getBuffer(RenderType.entityTranslucentEmissive(WHITE_TEX, false));
                renderForearmGauntlet(Pass.TRANS, transVc, poseStack, st, right, slim, true, true, time, packedLight, overlay);
            }
        } finally {
            poseStack.popPose();
        }
    }

    private static PieceState computeState(
            ItemStack stack, ItemEnergyArmorSC armor, EquipmentSlot slot,
            LivingEntity entity, int packedLight, double time,
            boolean showcaseMannequin, boolean airborne, float hurtFlash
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
            long tickBucket = (long) Math.floor(time * 20.0D);
            int n = (int) (Math.abs(tickBucket * 7919L + entity.getId() * 131L + slot.ordinal() * 17L) % 23L);
            if (n == 0 || n == 7) {
                glowRgb = 0x6ED6FF;
            } else {
                glowRgb = 0x26323D;
                glowLight = packedLight;
                fullBright = false;
            }
        } else if (!showcaseMannequin && (charge <= 0.0F || !hasHe)) {
            warningPulse = true;
            float pulse = 0.40F + 0.60F * (0.5F + 0.5F * (float) Math.sin(time * 3.8D));
            glowRgb = mix(0x3A0909, WARN_RED, pulse);
        } else if (!showcaseMannequin && (heatPct >= 70 || ItemEnergyArmorSC.isOverheated(stack))) {
            warningPulse = true;
            float t = ItemEnergyArmorSC.isOverheated(stack) ? 1.0F : Math.clamp((heatPct - 70) / 30.0F, 0.0F, 1.0F);
            float pulse = 0.55F + 0.45F * (0.5F + 0.5F * (float) Math.sin(time * 8.0D));
            glowRgb = mix(glowRgb, mix(HEAT_ORANGE, WARN_RED, pulse), 0.55F + 0.45F * t);
        } else if (customRgb != 0) {
            float breath = 0.88F + 0.12F * (float) Math.sin(time * 3.0D);
            glowRgb = scaleRgb(customRgb & 0xFFFFFF, breath);
        } else if (!showcaseMannequin && charge < 0.15F) {
            long tickBucket = (long) Math.floor(time * 20.0D);
            int flicker = (int) (Math.abs(tickBucket * 7919L + entity.getId() * 31L) % 10L);
            glowRgb = scaleRgb(glowRgb, flicker < 4 ? 0.35F : 0.90F);
        }

        if (!showcaseMannequin && !jammed && !warningPulse && hasHe && charge > 0.0F && allToggleableChipsOff(stack)) {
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
                warningPulse, visionBoost, airborne, stack.hasFoil(), hurtFlash, charge, heatRatio, entity.getId());
    }

    private static int baseGlowRgb(ArmorSuit suit, ItemStack stack, double time) {
        return switch (suit) {
            case NANO -> NANO_GLOW;
            case QUANTUM -> Q_GLOW;
            case EXO -> exoIridescentRgb(time);
            case SINGULAR -> ItemEnergyArmorSC.getScheme(stack).swatchArgb() & 0xFFFFFF;
        };
    }

    /** Smooth cyclic neon violet -> magenta-pink -> electric blue (strictly NO green). */
    private static int exoIridescentRgb(double time) {
        float phase = (float) ((time * 0.55D) % 3.0D);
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
            PieceState st, boolean slim, double time, boolean highDetail, int light, int overlay
    ) {
        boolean young = parent.young;
        switch (st.slot()) {
            case HEAD -> {
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.75F, 0.75F, 0.75F);
                        poseStack.translate(0.0F, 1.0F, 0.0F);
                    }
                    parent.head.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderHelmet(pass, vc, poseStack, st, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            case CHEST -> {
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.body.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderChestTorso(pass, vc, poseStack, st, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.rightArm.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderArm(pass, vc, poseStack, st, true, slim, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.leftArm.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderArm(pass, vc, poseStack, st, false, slim, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
            }
            case LEGS -> {
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.body.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderWaistBelt(pass, vc, poseStack, st, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.rightLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderThigh(pass, vc, poseStack, st, true, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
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
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
                    parent.rightLeg.translateAndRotate(poseStack);
                    poseStack.scale(PIXEL_SCALE, PIXEL_SCALE, PIXEL_SCALE);
                    renderBoot(pass, vc, poseStack, st, true, time, highDetail, light, overlay);
                } finally {
                    poseStack.popPose();
                }
                poseStack.pushPose();
                try {
                    if (young) {
                        poseStack.scale(0.5F, 0.5F, 0.5F);
                        poseStack.translate(0.0F, 1.5F, 0.0F);
                    }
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

    // ==================== HELMET (sealed down to y = +0.42F) ====================

    private static void renderHelmet(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();

        switch (st.suit()) {
            case NANO -> {
                // Full-coverage matte tactical helmet sealed past hat (y1=0.50F, x=+-4.50F)
                box(pass, vc, p, -4.68F, -8.80F, -4.70F, 4.68F, -5.95F, 4.70F, NANO_BODY, light, overlay);
                box(pass, vc, p, -3.20F, -9.20F, -4.15F, 3.20F, -8.68F, 4.15F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -4.85F, -6.10F, -5.00F, 4.85F, -5.35F, -3.95F, NANO_DARK, light, overlay);
                // Side & back shell with staggered bottom planes (zero Z-fighting) and sealed visor sides past hat (-4.58F)
                box(pass, vc, p, -4.70F, -5.95F, -4.58F, -3.95F, 0.52F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -4.58F, 4.70F, 0.52F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, -4.65F, -5.95F, 3.85F, 4.65F, 0.54F, 4.80F, NANO_BODY, light, overlay);
                // Chin / respirator guard sealed past hat (+-4.56F, y1=0.57F)
                box(pass, vc, p, -4.56F, -3.95F, -4.90F, 4.56F, 0.57F, -3.70F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.50F, -2.65F, -5.18F, 2.50F, -0.45F, -4.70F, NANO_BODY, light, overlay);
                // Horizontal glowing cyan visor slit (overlaps brow -5.35F and chin -3.95F)
                boxGlow(pass, vc, p, -4.15F, -5.40F, -4.95F, 4.15F, -3.90F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.50F, -4.90F, -5.05F, 3.50F, -4.40F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.45F, -5.55F, -5.22F, 4.45F, -3.75F, -4.80F, gRgb, st.visionBoost() ? 130 : 85, overlay);
                }
                // Right-temple tactical lamp with forward-facing (-Z) glowing lens + side LED
                box(pass, vc, p, -5.25F, -6.25F, -1.80F, -4.60F, -4.35F, 1.80F, NANO_TRIM, light, overlay);
                boxGlow(pass, vc, p, -5.16F, -5.92F, -1.96F, -4.70F, -4.68F, -1.62F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, -5.36F, -5.70F, -1.45F, -5.18F, -4.90F, -0.40F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Sculpted pearl-white titanium shell sealed past hat (y1 >= 0.52F) & sealed temples
                box(pass, vc, p, -4.70F, -8.80F, -4.75F, 4.70F, -5.90F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.90F, -3.85F, -3.95F, 0.52F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.90F, -3.85F, 4.75F, 0.52F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.70F, -5.90F, 3.85F, 4.70F, 0.54F, 4.88F, Q_BODY, light, overlay);
                // Warm gold central crest & brow trim
                box(pass, vc, p, -1.10F, -9.40F, -5.00F, 1.10F, -5.70F, 3.90F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.90F, -6.10F, -5.05F, 4.90F, -5.35F, -3.65F, Q_GOLD, light, overlay);
                // Gold outer cheek trim + sealed inner white cheeks + chin guard (staggered bottom y1)
                box(pass, vc, p, -4.80F, -5.35F, -4.92F, -3.45F, 0.55F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, 3.45F, -5.35F, -4.92F, 4.80F, 0.55F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, -3.55F, -3.85F, -4.88F, -1.20F, -2.00F, -3.70F, Q_BODY, light, overlay);
                box(pass, vc, p, 1.20F, -3.85F, -4.88F, 3.55F, -2.00F, -3.70F, Q_BODY, light, overlay);
                box(pass, vc, p, -3.55F, -2.10F, -4.95F, 3.55F, 0.57F, -3.70F, Q_DARK, light, overlay);
                // Sky-cyan T-visor (y0 overlaps brow -5.35F -> zero slit; visorV z-offset from visorH)
                boxGlow(pass, vc, p, -3.55F, -5.40F, -4.96F, 3.55F, -3.75F, -4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.25F, -3.85F, -4.97F, 1.25F, -2.08F, -4.38F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.95F, -4.92F, -5.05F, 2.95F, -4.22F, -4.80F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.80F, -5.50F, -5.22F, 3.80F, -3.55F, -4.80F, gRgb, st.visionBoost() ? 135 : 90, overlay);
                }
                // Swept-back white & gold comm-antennas with proud glowing inlay (halfZ 0.52 > 0.44!)
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.70F;
                    box(pass, vc, p, bx - 0.35F, -6.45F, -1.20F, bx + 0.35F, -3.75F, 1.40F, Q_GOLD_D, light, overlay);
                    strut(pass, vc, p, bx, -5.80F, 0.20F, bx + side * 1.15F, -9.80F, 1.80F, 0.34F, 0.44F, Q_BODY, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.52F, -7.50F, 0.90F, bx + side * 1.22F, -10.05F, 1.92F, 0.20F, 0.52F, gRgb, gLight, overlay);
                }
            }
            case EXO -> {
                // Deep indigo-slate angular stealth helm sealed past hat (y1 >= 0.52F) & inset from gold cheeks (+-4.75F)
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.95F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.95F, -3.85F, -3.95F, 0.52F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -3.85F, 4.75F, 0.52F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.70F, -5.95F, 3.85F, 4.70F, 0.54F, 4.88F, EXO_DARK, light, overlay);
                // Gold forehead, crown line & outer cheek trim
                box(pass, vc, p, -1.05F, -9.25F, -4.92F, 1.05F, -6.05F, 4.30F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.90F, -6.15F, -5.10F, 4.90F, -5.45F, -3.65F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.80F, -5.45F, -4.98F, -3.10F, 0.55F, -3.50F, EXO_GOLD_D, light, overlay);
                box(pass, vc, p, 3.10F, -5.45F, -4.98F, 4.80F, 0.55F, -3.50F, EXO_GOLD_D, light, overlay);
                // Sealed inner indigo cheek plates & chin bar (staggered bottom y1)
                box(pass, vc, p, -3.20F, -3.70F, -4.90F, -1.10F, 0.53F, -3.65F, EXO_BODY, light, overlay);
                box(pass, vc, p, 1.10F, -3.70F, -4.90F, 3.20F, 0.53F, -3.65F, EXO_BODY, light, overlay);
                box(pass, vc, p, -1.20F, -1.05F, -4.94F, 1.20F, 0.57F, -3.65F, EXO_DARK, light, overlay);
                // Crown glowing iridescent seam
                boxGlow(pass, vc, p, -0.45F, -9.40F, -4.40F, 0.45F, -9.12F, 3.80F, gRgb, gLight, overlay);
                // Iridescent T-visor (recessed from cheekOut z0=-4.98F to prevent Z-fighting)
                boxGlow(pass, vc, p, -3.15F, -5.50F, -4.94F, 3.15F, -3.65F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.15F, -3.70F, -4.95F, 1.15F, -1.02F, -4.42F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.60F, -4.98F, -5.08F, 2.60F, -4.22F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.45F, -5.60F, -5.26F, 3.45F, -3.45F, -4.85F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                // Swept-back golden ear-fins with proud glowing inlay (halfZ 0.54 > 0.46!)
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.75F;
                    box(pass, vc, p, bx - 0.35F, -6.50F, -1.50F, bx + 0.35F, -3.55F, 1.50F, EXO_GOLD, light, overlay);
                    strut(pass, vc, p, bx, -5.60F, 0.60F, bx + side * 0.90F, -9.20F, 3.10F, 0.36F, 0.46F, EXO_LIGHT, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.44F, -7.05F, 1.65F, bx + side * 0.98F, -9.45F, 3.30F, 0.20F, 0.54F, gRgb, gLight, overlay);
                }
            }
            case SINGULAR -> {
                // Obsidian faceted stealth helm sealed past hat (y1 >= 0.52F) & inset from edge cheeks (+-4.75F)
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.75F, 4.80F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.75F, -4.45F, -3.95F, 0.52F, 4.80F, SING_DARK, light, overlay);
                box(pass, vc, p, 3.95F, -5.75F, -4.45F, 4.75F, 0.52F, 4.80F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.70F, -5.75F, 3.85F, 4.70F, 0.54F, 4.85F, SING_DARK, light, overlay);
                // Beveled center brow & cheek plates (staggered bottom y1)
                box(pass, vc, p, -1.15F, -9.20F, -5.12F, 1.15F, 0.57F, -3.70F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.80F, -5.75F, -5.00F, -1.10F, 0.55F, -3.75F, SING_EDGE, light, overlay);
                box(pass, vc, p, 1.10F, -5.75F, -5.00F, 4.80F, 0.55F, -3.75F, SING_EDGE, light, overlay);
                // Twin fierce glowing eye slits
                boxGlow(pass, vc, p, -3.95F, -5.20F, -5.12F, -1.35F, -4.00F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.35F, -5.20F, -5.12F, 3.95F, -4.00F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.45F, -4.85F, -5.22F, -1.75F, -4.35F, -5.00F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.75F, -4.85F, -5.22F, 3.45F, -4.35F, -5.00F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.25F, -5.42F, -5.40F, -1.15F, -3.75F, -5.00F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                    boxTrans(pass, vc, p, 1.15F, -5.42F, -5.40F, 4.25F, -3.75F, -5.00F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                // Geometric glowing crown & cheek plasma veins
                boxGlow(pass, vc, p, -0.35F, -9.32F, -4.92F, 0.35F, -6.10F, 4.60F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.92F, -7.80F, -3.60F, -4.55F, -7.30F, 4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.55F, -7.80F, -3.60F, 4.92F, -7.30F, 4.40F, gRgb, gLight, overlay);
                // Side crown horns
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.20F;
                    box(pass, vc, p, bx - 0.55F, -10.30F, -2.50F, bx + 0.55F, -8.50F, 3.20F, SING_EDGE, light, overlay);
                    boxGlow(pass, vc, p, bx - 0.25F, -10.45F, -2.20F, bx + 0.25F, -9.85F, 2.80F, gRgb, gLight, overlay);
                }
            }
        }
    }

    // ==================== CHEST TORSO (full wrap, stops at y = 10.00F above belt) ====================

    private static void renderChestTorso(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();

        int wrapCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_DARK;
            case EXO -> EXO_DARK;
            case SINGULAR -> SING_DARK;
        };
        // Full opaque core wrap covering sides, top shoulders & back + inset lower midriff wrap (seals jacket 0.25F)
        box(pass, vc, p, -4.45F, -0.40F, -2.48F, 4.45F, 10.00F, 2.48F, wrapCol, light, overlay);
        box(pass, vc, p, -4.28F, 9.95F, -2.28F, 4.28F, 12.28F, 2.28F, wrapCol, light, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, -4.48F, -0.20F, -3.20F, 4.48F, 6.30F, -2.25F, NANO_BODY, light, overlay);
                box(pass, vc, p, -4.05F, 6.30F, -2.88F, 4.05F, 9.95F, -2.25F, NANO_DARK, light, overlay);
                box(pass, vc, p, -4.25F, 0.30F, -3.50F, -0.60F, 4.15F, -2.95F, NANO_TRIM, light, overlay);
                box(pass, vc, p, 0.60F, 0.30F, -3.50F, 4.25F, 4.15F, -2.95F, NANO_TRIM, light, overlay);
                // Cyan chest chevron seams
                boxGlow(pass, vc, p, -2.40F, 4.55F, -3.35F, 2.40F, 5.15F, -2.95F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.40F, 5.05F, -3.15F, 0.40F, 9.00F, -2.75F, gRgb, gLight, overlay);
                // Ribbed battery backpack with live EU charge level
                box(pass, vc, p, -3.40F, 0.50F, 2.35F, 3.40F, 9.10F, 4.50F, NANO_BODY, light, overlay);
                box(pass, vc, p, -2.90F, 1.30F, 4.35F, 2.90F, 2.30F, 4.90F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.90F, 3.90F, 4.35F, 2.90F, 4.90F, 4.90F, NANO_DARK, light, overlay);
                box(pass, vc, p, -2.90F, 6.50F, 4.35F, 2.90F, 7.50F, 4.90F, NANO_DARK, light, overlay);
                float filledH = Math.max(0.45F, 6.70F * st.chargeRatio());
                boxGlow(pass, vc, p, -0.75F, 8.15F - filledH, 4.50F, 0.75F, 8.15F, 4.98F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                box(pass, vc, p, -4.48F, -0.25F, -3.25F, 4.48F, 6.60F, -2.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.05F, 6.60F, -2.92F, 4.05F, 9.95F, -2.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.50F, 0.00F, -3.45F, 4.50F, 1.00F, -2.35F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.25F, 1.10F, -3.60F, -1.55F, 4.55F, -2.95F, Q_GOLD, light, overlay);
                box(pass, vc, p, 1.55F, 1.10F, -3.60F, 4.25F, 4.55F, -2.95F, Q_GOLD, light, overlay);
                // Octagonal glowing sky-cyan chest reactor core
                box(pass, vc, p, -1.65F, 2.00F, -3.70F, 1.65F, 5.25F, -2.95F, Q_GOLD_D, light, overlay);
                boxGlow(pass, vc, p, -1.20F, 2.45F, -3.82F, 1.20F, 4.80F, -3.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.65F, 3.00F, -3.92F, 0.65F, 4.25F, -3.65F, cRgb, gLight, overlay);
                // Back armor plate + curved glowing segmented energy spine
                box(pass, vc, p, -4.42F, 0.20F, 2.25F, 4.42F, 9.50F, 3.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -1.45F, 0.40F, 3.05F, 1.45F, 9.70F, 3.80F, Q_GOLD, light, overlay);
                for (int i = 0; i < 5; i++) {
                    float sy = 1.00F + i * 1.90F;
                    float archZ = 3.85F + (float) Math.sin((i / 4.0F) * Math.PI) * 1.30F;
                    float wave = 0.65F + 0.35F * (float) Math.sin(time * 4.5D - i * 0.9D);
                    box(pass, vc, p, -0.95F, sy - 0.55F, archZ - 0.45F, 0.95F, sy + 0.55F, archZ + 0.45F, Q_GOLD_D, light, overlay);
                    boxGlow(pass, vc, p, -0.60F, sy - 0.35F, archZ + 0.10F, 0.60F, sy + 0.35F, archZ + 0.65F,
                            scaleRgb(gRgb, wave), gLight, overlay);
                }
            }
            case EXO -> {
                box(pass, vc, p, -4.48F, -0.25F, -3.30F, 4.48F, 6.80F, -2.20F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.08F, 6.80F, -2.95F, 4.08F, 9.95F, -2.20F, EXO_DARK, light, overlay);
                box(pass, vc, p, -4.50F, 0.00F, -3.48F, 4.50F, 0.95F, -2.35F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.30F, 1.00F, -3.60F, -1.75F, 4.70F, -3.00F, EXO_LIGHT, light, overlay);
                box(pass, vc, p, 1.75F, 1.00F, -3.60F, 4.30F, 4.70F, -3.00F, EXO_LIGHT, light, overlay);
                // Glowing iridescent chest seams
                boxGlow(pass, vc, p, -3.80F, 5.15F, -3.42F, -1.60F, 5.70F, -3.05F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.60F, 5.15F, -3.42F, 3.80F, 5.70F, -3.05F, gRgb, gLight, overlay);
                // Rotating octagonal gold & iridescent reactor core
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.55F, -3.52F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.55F, 0.42F, 0.30F, 8, EXO_GOLD, light, overlay, false, 0);
                    float rot = (float) ((time * (st.airborne() ? 140.0D : 45.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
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
                // 4 sleek foldable angular stabilizer blades (sweep strictly backward in +Z)
                float spread = st.airborne() ? 18.0F : 0.0F;
                float bob = (float) Math.sin(time * 2.6D) * (st.airborne() ? 2.5F : 0.8F);
                for (int side : new int[]{-1, 1}) {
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
                box(pass, vc, p, -4.48F, -0.25F, -3.30F, 4.48F, 6.90F, -2.20F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.08F, 6.90F, -2.95F, 4.08F, 9.95F, -2.20F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.35F, 0.25F, -3.60F, -2.25F, 4.80F, -2.95F, SING_EDGE, light, overlay);
                box(pass, vc, p, 2.25F, 0.25F, -3.60F, 4.35F, 4.80F, -2.95F, SING_EDGE, light, overlay);
                // Glowing plasma veins
                boxGlow(pass, vc, p, -4.25F, 5.50F, -3.45F, -1.95F, 6.00F, -3.05F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.95F, 5.50F, -3.45F, 4.25F, 6.00F, -3.05F, gRgb, gLight, overlay);
                // Open 16-toothed gear ring holding an OCTAGONAL black-hole void core (max radius 1.216 < 1.26 inner ring!)
                ps.pushPose();
                try {
                    ps.translate(0.0F, 4.00F, -3.60F);
                    float rot = (float) ((time * (st.airborne() ? 95.0D : 32.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 1.95F, 0.34F, 0.32F, 16, SING_EDGE, light, overlay, false, 0);
                    for (int i = 0; i < 16; i += 2) {
                        double a = i * (2.0 * Math.PI / 16.0);
                        float tx = (float) Math.cos(a) * 2.35F;
                        float ty = (float) Math.sin(a) * 2.35F;
                        boxGlow(pass, vc, rp, tx - 0.22F, ty - 0.22F, -0.22F, tx + 0.22F, ty + 0.22F, 0.22F, gRgb, gLight, overlay);
                    }
                    // Inner glowing event-horizon ring (radius 1.26..1.70)
                    drawRing(pass, vc, rp, 1.48F, 0.22F, 0.28F, 12, cRgb, gLight, overlay, true, 0);
                    // Octagonal black-hole core (two 0.84 half-size boxes at 0 deg and 45 deg -> rMax = 1.188 < 1.2096 chord!)
                    box(pass, vc, rp, -0.84F, -0.84F, -0.26F, 0.84F, 0.84F, 0.26F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
                    ps.pushPose();
                    try {
                        ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
                        box(pass, vc, ps.last(), -0.84F, -0.84F, -0.25F, 0.84F, 0.84F, 0.25F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
                    } finally {
                        ps.popPose();
                    }
                    if (highDetail) {
                        drawRing(pass, vc, rp, 1.72F, 0.48F, 0.36F, 12, gRgb, 110, overlay, false, 110);
                    }
                } finally {
                    ps.popPose();
                }
                // Crackling animated plasma arcs around the chest reactor (highDetail only)
                if (highDetail && st.fullBright()) {
                    ps.pushPose();
                    try {
                        ps.translate(0.0F, 4.00F, -3.72F);
                        PoseStack.Pose ap = ps.last();
                        for (int i = 0; i < 4; i++) {
                            double step = Math.floor(time * 14.0D + i * 3.7D);
                            double a0 = (i * 0.5D * Math.PI) + Math.sin(step * 1.9D + st.entityId()) * 0.42D;
                            double a1 = a0 + 0.65D;
                            float rIn = 2.05F;
                            float rMid = 2.70F + (float) Math.sin(step * 3.1D) * 0.32F;
                            float rOut = 2.40F;
                            float x0 = (float) Math.cos(a0) * rIn, y0 = (float) Math.sin(a0) * rIn;
                            float xm = (float) Math.cos((a0 + a1) * 0.5D) * rMid, ym = (float) Math.sin((a0 + a1) * 0.5D) * rMid;
                            float x1 = (float) Math.cos(a1) * rOut, y1 = (float) Math.sin(a1) * rOut;
                            strutGlow(pass, vc, ap, x0, y0, 0.0F, xm, ym, 0.0F, 0.14F, 0.14F, cRgb, gLight, overlay);
                            strutGlow(pass, vc, ap, xm, ym, 0.0F, x1, y1, 0.0F, 0.14F, 0.14F, gRgb, gLight, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
                // Back dorsal reactor housing + gravity halo cleared cleanly behind helmet (y=5.40, z=5.40)
                box(pass, vc, p, -3.10F, 0.80F, 2.30F, 3.10F, 8.20F, 3.55F, SING_DARK, light, overlay);
                ps.pushPose();
                try {
                    ps.translate(0.0F, 5.40F, 5.40F);
                    float haloScale = st.airborne() ? 1.14F : 1.00F;
                    ps.scale(haloScale, haloScale, 1.0F);
                    float rot = (float) ((-time * (st.airborne() ? 115.0D : 40.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose hp = ps.last();
                    drawRing(pass, vc, hp, 4.90F, 0.44F, 0.30F, 16, SING_EDGE, light, overlay, false, 0);
                    drawRing(pass, vc, hp, 4.42F, 0.28F, 0.34F, 16, gRgb, gLight, overlay, true, 0);
                    if (highDetail) {
                        drawRing(pass, vc, hp, 4.75F, 0.78F, 0.42F, 16, gRgb, st.airborne() ? 120 : 80, overlay, false, st.airborne() ? 120 : 80);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
    }

    // ==================== ARMS (Steve/Alex slim-aware, full skin coverage, zero Z-fighting) ====================

    private static void renderArmUndersleeve(
            Pass pass, VertexConsumer vc, PoseStack.Pose p, PieceState st,
            boolean right, boolean slim, float y0, float y1, int light, int overlay
    ) {
        int sleeveCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_DARK;
            case EXO -> EXO_DARK;
            case SINGULAR -> SING_DARK;
        };
        float side = right ? -1.0F : 1.0F;
        // Inset 0.04 px under shoulder/gauntlet innerX=1.08F (zero Z-fighting), outer/Z past sleeve 0.25F inflation
        float innerX = right ? 1.26F : -1.26F;
        float outerX = side * (slim ? 2.28F : 3.28F);
        box(pass, vc, p, Math.min(innerX, outerX), y0, -2.28F, Math.max(innerX, outerX), y1, 2.28F,
                sleeveCol, light, overlay);
    }

    private static void renderArm(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, boolean slim, double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers entire vanilla arm + 2nd sleeve layer (|x_arm| <= 1.25F -> 1.28F covers completely)
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.55F : 3.55F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        // Trim expands on BOTH inner and outer faces so inner plane is never coplanar with base shoulder box
        float x0p = x0 - (right ? 0.16F : 0.05F);
        float x1p = x1 + (right ? 0.05F : 0.16F);

        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.18F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.18F);

        // Armored upper-arm / elbow undersleeve (slim-aware, covers bare skin between shoulder pad & gauntlet)
        renderArmUndersleeve(pass, vc, p, st, right, slim, 1.15F, 5.35F, light, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, x0, -2.95F, -2.65F, x1, 1.45F, 2.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, x0p, -3.25F, -2.35F, x1p, -0.45F, 2.35F, NANO_TRIM, light, overlay);
                boxGlow(pass, vc, p, go0, -0.10F, -1.55F, go1, 1.15F, 1.55F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, -3.10F, -2.85F, x1, 1.35F, 2.85F, Q_BODY, light, overlay);
                box(pass, vc, p, x0p, -3.38F, -3.05F, x1p, -2.10F, 3.05F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.75F, go1, 0.25F, 1.75F, gRgb, gLight, overlay);
                // Hovering golden shoulder corner-fins tilted OUTWARD away from helmet (side * +26 deg!)
                float bob = (float) Math.sin(time * 2.8D + (right ? 0.0D : 1.2D)) * 0.45F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.65F, -3.95F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * 26.0F));
                    PoseStack.Pose fp = ps.last();
                    box(pass, vc, fp, -0.48F, -2.40F, -1.85F, 0.48F, 0.80F, 1.85F, Q_GOLD, light, overlay);
                    boxGlow(pass, vc, fp, -0.22F, -2.72F, -1.35F, 0.22F, -2.10F, 1.35F, gRgb, gLight, overlay);
                } finally {
                    ps.popPose();
                }
            }
            case EXO -> {
                box(pass, vc, p, x0, -3.15F, -2.90F, x1, 1.55F, 2.90F, EXO_BODY, light, overlay);
                box(pass, vc, p, x0p, -3.42F, -3.10F, x1p, -2.15F, 3.10F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, -1.50F, -1.80F, go1, 0.55F, 1.80F, gRgb, gLight, overlay);
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, -2.90F, -2.75F, x1, 1.30F, 2.75F, SING_BODY, light, overlay);
                boxGlow(pass, vc, p, go0, -1.40F, -1.45F, go1, 0.80F, 1.45F, gRgb, gLight, overlay);
                // Detached levitating shoulder shard tilted OUTWARD away from helmet (side * +tilt!)
                float bob = (float) Math.sin(time * 2.4D + (right ? 0.0D : 1.7D)) * 0.55F;
                float tilt = st.airborne() ? 32.0F : 22.0F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.72F, -4.25F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * tilt));
                    PoseStack.Pose sp = ps.last();
                    box(pass, vc, sp, -0.66F, -2.75F, -2.05F, 0.66F, 1.25F, 2.05F, SING_EDGE, light, overlay);
                    boxGlow(pass, vc, sp, -0.28F, -3.10F, -1.55F, 0.28F, 1.50F, 1.55F, gRgb, gLight, overlay);
                    if (highDetail) {
                        boxTrans(pass, vc, sp, -0.90F, -3.30F, -2.30F, 0.90F, 1.70F, 2.30F, gRgb, 70, overlay);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
        renderForearmGauntlet(pass, vc, ps, st, right, slim, highDetail, false, time, light, overlay);
    }

    private static void renderForearmGauntlet(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, boolean slim, boolean highDetail, boolean firstPerson,
            double time, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers entire vanilla arm + 2nd sleeve layer (|x_arm| <= 1.25F -> 1.28F covers completely)
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.40F : 3.40F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        // Cuff/trim expands on BOTH inner and outer faces to prevent Z-fighting
        float x0b = x0 - (right ? 0.12F : 0.05F);
        float x1b = x1 + (right ? 0.05F : 0.12F);
        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.18F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.18F);
        // In 3rd person shift ring outward so inner edge clears torso (4.48); in 1st person center symmetrically on gauntlet
        float wristCx = firstPerson
                ? side * (slim ? 0.66F : 1.16F)
                : side * (slim ? 1.25F : 1.70F);
        float ringRx = firstPerson
                ? (slim ? 2.02F : 2.52F)
                : (slim ? 1.35F : 1.80F);
        float ringRz = 2.45F;

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, x0, 5.20F, -2.46F, x1, 10.28F, 2.46F, NANO_DARK, light, overlay);
                boxGlow(pass, vc, p, go0, 5.90F, -1.05F, go1, 8.65F, 1.05F, gRgb, gLight, overlay);
                if (highDetail) {
                    drawEllipticalOrbitalRing(pass, vc, ps, wristCx, 7.45F, 0.0F, ringRx, ringRz, 0.22F, 0.30F, 10,
                            (float) ((time * 75.0D * side) % 360.0D), gRgb, gLight, overlay, true);
                }
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, 5.20F, -2.46F, x1, 10.28F, 2.46F, Q_BODY, light, overlay);
                box(pass, vc, p, x0b, 8.20F, -2.54F, x1b, 9.35F, 2.54F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, 5.70F, -1.00F, go1, 7.90F, 1.00F, gRgb, gLight, overlay);
            }
            case EXO -> {
                box(pass, vc, p, x0, 5.10F, -2.46F, x1, 10.28F, 2.46F, EXO_BODY, light, overlay);
                box(pass, vc, p, x0b, 8.30F, -2.54F, x1b, 9.45F, 2.54F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, 5.60F, -1.05F, go1, 8.00F, 1.05F, gRgb, gLight, overlay);
                if (highDetail) {
                    drawEllipticalOrbitalRing(pass, vc, ps, wristCx, 7.10F, 0.0F, ringRx + 0.10F, ringRz + 0.10F, 0.24F, 0.34F, 10,
                            (float) ((time * (st.airborne() ? 150.0D : 85.0D) * side) % 360.0D), gRgb, gLight, overlay, true);
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, 5.10F, -2.46F, x1, 10.28F, 2.46F, SING_BODY, light, overlay);
                boxGlow(pass, vc, p, go0, 5.45F, -0.80F, go1, 8.85F, 0.80F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0b, 8.60F, -2.54F, x1b, 9.10F, 2.54F, gRgb, gLight, overlay);
            }
        }
    }

    // ==================== LEGS & WAIST (zero inter-leg clipping) ====================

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
        // Encloses chest lower midriff wrap (9.95..12.16) cleanly with zero gap below chestplate (10.00)
        box(pass, vc, p, -4.36F, 9.92F, -2.62F, 4.36F, 12.38F, 2.62F, bodyCol, light, overlay);
        boxGlow(pass, vc, p, -1.25F, 10.50F, -2.98F, 1.25F, 11.75F, -2.55F, gRgb, gLight, overlay);
    }

    private static void renderThigh(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers vanilla pants overlay (|x_leg| <= 2.25F -> 2.28F covers completely);
        // zOff/yOff stagger prevent Z-fighting on overlapping inner X, top/bottom Y, and sole planes.
        float innerX = -side * 2.28F;
        float outerX = side * 2.55F;
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float zOff = right ? 0.015F : 0.0F;
        float yOff = right ? 0.012F : 0.0F;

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
        int shinCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_DARK;
            case EXO -> EXO_DARK;
            case SINGULAR -> SING_DARK;
        };
        box(pass, vc, p, x0, -0.28F - yOff, -2.58F - zOff, x1, 6.25F + yOff, 2.58F + zOff, plateCol, light, overlay);
        // Inset dark shin undersleeve sealing gap between thigh and boot (inner 2.26F clears pants 2.25F & insets under 2.28F)
        float sxIn = -side * 2.26F;
        float sxOut = side * 2.48F;
        box(pass, vc, p, Math.min(sxIn, sxOut), 6.10F - yOff, -2.28F - zOff, Math.max(sxIn, sxOut), 7.35F + yOff, 2.28F + zOff, shinCol, light, overlay);
        // Sculpted 3D knee guard
        float kx0 = Math.min(-side * 1.72F, side * 2.22F);
        float kx1 = Math.max(-side * 1.72F, side * 2.22F);
        box(pass, vc, p, kx0, 4.10F, -3.12F - zOff, kx1, 6.85F, -2.20F - zOff, kneeCol, light, overlay);
        // Proud outer glowing thigh energy seam (0.19 px proud -> zero Z-fighting!)
        float sx0 = Math.min(side * 2.52F, side * 2.74F);
        float sx1 = Math.max(side * 2.52F, side * 2.74F);
        boxGlow(pass, vc, p, sx0, 1.10F, -0.58F, sx1, 5.45F, 0.58F, gRgb, gLight, overlay);
        if (st.suit() == ArmorSuit.SINGULAR || st.suit() == ArmorSuit.EXO) {
            float kcx = side * 0.25F;
            boxGlow(pass, vc, p, kcx - 1.20F, 5.05F, -3.26F - zOff, kcx + 1.20F, 5.60F, -2.95F - zOff, gRgb, gLight, overlay);
        }
    }

    // ==================== BOOTS (sealed bottom y=12.42F, non-coplanar greave/toe & rings) ====================

    private static void renderBoot(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        float innerX = -side * 2.28F;
        float outerX = side * 2.65F;
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float tx0 = Math.min(-side * 2.30F, side * 2.72F);
        float tx1 = Math.max(-side * 2.30F, side * 2.72F);
        float zOff = right ? 0.015F : 0.0F;
        float yOff = right ? 0.012F : 0.0F;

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
        // Greave stops at 10.24F while toe spans 10.20F..12.42F (zero coplanar inner/bottom faces!)
        box(pass, vc, p, x0, 7.20F - yOff, -2.68F - zOff, x1, 10.24F + yOff, 2.68F + zOff, greaveCol, light, overlay);
        box(pass, vc, p, tx0, 10.20F - yOff, -3.22F - zOff, tx1, 12.42F + yOff, 2.82F + zOff, toeCol, light, overlay);
        float gx0 = Math.min(-side * 1.55F, side * 2.15F);
        float gx1 = Math.max(-side * 1.55F, side * 2.15F);
        boxGlow(pass, vc, p, gx0, 11.45F, -3.36F - zOff, gx1, 11.95F, -3.02F - zOff, gRgb, gLight, overlay);

        // Outer-only antigrav boot C-arcs on EXO & SINGULAR (never cross medial gap between legs!)
        if (st.suit() == ArmorSuit.EXO || st.suit() == ArmorSuit.SINGULAR) {
            float ringCx = side * 0.20F;
            float ringY = 9.80F + (right ? 0.04F : -0.04F);
            float spinDeg = (float) ((time * (st.airborne() ? 220.0D : 75.0D) * side) % 360.0D);
            drawOuterBootAntigravArc(pass, vc, ps, ringCx, ringY, 0.0F, 2.84F, 2.95F, 0.26F, 0.36F, 16,
                    spinDeg, side, -1.50F, gRgb, gLight, overlay, highDetail);
            if (highDetail && st.suit() == ArmorSuit.SINGULAR) {
                ps.pushPose();
                try {
                    ps.translate(ringCx, ringY, 0.0F);
                    PoseStack.Pose mp = ps.last();
                    double baseAngle = side > 0 ? 0.0D : Math.PI;
                    double speed = st.airborne() ? 2.6D : 1.3D;
                    for (int i = 0; i < 6; i++) {
                        double osc = Math.sin(time * speed + i * (2.0D * Math.PI / 6.0D)) * Math.toRadians(95.0D);
                        double a = baseAngle + osc;
                        float mx = (float) Math.cos(a) * 2.86F;
                        float mz = (float) Math.sin(a) * 2.98F;
                        float my = (float) Math.sin(a * 2.0D + time * 3.0D) * 0.55F;
                        float sz = 0.22F;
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

    private static void drawOuterBootAntigravArc(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float rx, float rz, float thickness, float halfH,
            int segments, float yawDeg, float side, float minOutwardX,
            int rgb, int glowLight, int overlay, boolean withAura
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            PoseStack.Pose rp = ps.last();
            double phaseRad = Math.toRadians(yawDeg);
            double step = (2.0D * Math.PI) / segments;
            for (int i = 0; i < segments; i++) {
                double a0 = phaseRad + i * step;
                double a1 = phaseRad + (i + 1) * step;
                float x0 = (float) Math.cos(a0) * rx;
                float y0 = (float) Math.sin(a0) * rz;
                float x1 = (float) Math.cos(a1) * rx;
                float y1 = (float) Math.sin(a1) * rz;
                // Clip medial segments so opposite boot is never pierced
                if (side * (cx + x0) < minOutwardX || side * (cx + x1) < minOutwardX) continue;
                strutGlow(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness, halfH, rgb, glowLight, overlay);
                if (withAura) {
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 1.85F, halfH * 1.45F, rgb, 95, overlay);
                }
            }
        } finally {
            ps.popPose();
        }
    }

    private static void drawEllipticalOrbitalRing(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float rx, float rz, float thickness, float halfH,
            int segments, float yawDeg, int rgb, int glowLight, int overlay, boolean withAura
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            PoseStack.Pose rp = ps.last();
            double phaseRad = Math.toRadians(yawDeg);
            double step = (2.0D * Math.PI) / segments;
            for (int i = 0; i < segments; i++) {
                double a0 = phaseRad + i * step;
                double a1 = phaseRad + (i + 1) * step;
                float x0 = (float) Math.cos(a0) * rx;
                float y0 = (float) Math.sin(a0) * rz;
                float x1 = (float) Math.cos(a1) * rx;
                float y1 = (float) Math.sin(a1) * rz;
                strutGlow(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness, halfH, rgb, glowLight, overlay);
                if (withAura) {
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 1.85F, halfH * 1.45F, rgb, 95, overlay);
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

        // True tilted normals for front (+Z) and back (-Z) faces when dz != 0
        float len3 = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float fnx = (-dz * ux) / len3;
        float fny = (-dz * uy) / len3;
        float fnz = len / len3;

        float ax0 = x0 - px, ay0 = y0 - py;
        float bx0 = x0 + px, by0 = y0 + py;
        float ax1 = x1 - px, ay1 = y1 - py;
        float bx1 = x1 + px, by1 = y1 + py;

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        quad(vc, pose, ax0, ay0, zp0, ax1, ay1, zp1, bx1, by1, zp1, bx0, by0, zp0, fnx, fny, fnz, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zm0, bx1, by1, zm1, ax1, ay1, zm1, ax0, ay0, zm0, -fnx, -fny, -fnz, r, g, b, alpha, light, overlay);
        quad(vc, pose, bx0, by0, zp0, bx1, by1, zp1, bx1, by1, zm1, bx0, by0, zm0, nx, ny, 0, r, g, b, alpha, light, overlay);
        quad(vc, pose, ax0, ay0, zm0, ax1, ay1, zm1, ax1, ay1, zp1, ax0, ay0, zp0, -nx, -ny, 0, r, g, b, alpha, light, overlay);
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
