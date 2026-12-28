package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.SingularScheme;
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
 * Procedural 3D armor renderer for Silicon Age (Variant A2 - Tactical Rail Exosuit + Full Vein Networks).
 *
 * Visual design strictly matches the approved A2 concept mockup and canonical weapon palettes:
 * - NANO (T1): sculpted carbon-gunmetal plates, anatomical cyan V-seams, forward-facing temple lamp,
 *   ribbed battery backpack with live EU bar, L-shaped gauntlet conduits, floating cyan orbital wrist rings.
 * - QUANTUM (T2): pearl-white titanium & bold gold plate framing, ear-pods with cyan cores, swept comm-antennas,
 *   outward-tilted gold shoulder wing-fins, octagonal gold-bezel reactor, arched segmented glowing energy spine.
 * - EXO (T3): deep indigo-slate & bold gold + vivid violet-magenta plasma veins across helmet, chest, abdomen,
 *   shoulders, forearms, thighs, knees, and shins + cyan-lavender edge accents, tall 6-blade V-wings rising above
 *   the shoulders, dual-tone floating wrist & ankle orbital rings.
 * - SINGULAR (T4): multi-faceted obsidian void armor + all 14 SingularSchemes (Scheme A = amethyst-violet),
 *   full branching plasma fracture vein network from horns to boots, giant octagonal black-hole chest reactor
 *   with live crackling plasma lightning, high overhead back gravity halo visible from front, jagged floating
 *   shoulder crystal clusters with energy arcs, bold floating ankle C-arcs with orbiting void motes.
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
    private static final int NANO_LIGHT = 0x566478;
    private static final int NANO_GLOW = 0x00E5FF;

    // Tier 2: Quantum (pearl titanium + warm gold + sky cyan)
    private static final int Q_BODY = 0xDFE7F0;
    private static final int Q_MID = 0xC4D0DF;
    private static final int Q_DARK = 0x97A6BA;
    private static final int Q_GOLD = 0xE8BE46;
    private static final int Q_GOLD_D = 0xB38A22;
    private static final int Q_GLOW = 0x40C4FF;

    // Tier 3: Exo (indigo-slate + warm gold + vivid violet-magenta with cyan-lavender accents; NO green)
    private static final int EXO_BODY = 0x2E2744;
    private static final int EXO_DARK = 0x1B162C;
    private static final int EXO_LIGHT = 0x443A64;
    private static final int EXO_GOLD = 0xE8C14D;
    private static final int EXO_GOLD_D = 0xB88E26;

    // Tier 4: Singular (obsidian void + scheme-tinted vortex plasma)
    private static final int SING_BODY = 0x151022;
    private static final int SING_DARK = 0x0A0712;
    private static final int SING_EDGE = 0x31234C;
    private static final int SING_BEVEL = 0x47316E;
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
            int accentRgb,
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

        // Pass 2: GLOW emissive visors, cores, veins, orbital rings, shards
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
        int accentRgb = baseAccentRgb(suit, stack, glowRgb, time);
        int glowLight = LightTexture.FULL_BRIGHT;
        boolean fullBright = true;
        boolean warningPulse = false;

        if (jammed) {
            long tickBucket = (long) Math.floor(time * 20.0D);
            int n = (int) (Math.abs(tickBucket * 7919L + entity.getId() * 131L + slot.ordinal() * 17L) % 23L);
            if (n == 0 || n == 7) {
                glowRgb = 0x6ED6FF;
                accentRgb = 0x6ED6FF;
            } else {
                glowRgb = 0x26323D;
                accentRgb = 0x26323D;
                glowLight = packedLight;
                fullBright = false;
            }
        } else if (!showcaseMannequin && (charge <= 0.0F || !hasHe)) {
            warningPulse = true;
            float pulse = 0.40F + 0.60F * (0.5F + 0.5F * (float) Math.sin(time * 3.8D));
            glowRgb = mix(0x3A0909, WARN_RED, pulse);
            accentRgb = glowRgb;
        } else if (!showcaseMannequin && (heatPct >= 70 || ItemEnergyArmorSC.isOverheated(stack))) {
            warningPulse = true;
            float t = ItemEnergyArmorSC.isOverheated(stack) ? 1.0F : Math.clamp((heatPct - 70) / 30.0F, 0.0F, 1.0F);
            float pulse = 0.55F + 0.45F * (0.5F + 0.5F * (float) Math.sin(time * 8.0D));
            glowRgb = mix(glowRgb, mix(HEAT_ORANGE, WARN_RED, pulse), 0.55F + 0.45F * t);
            accentRgb = glowRgb;
        } else if (customRgb != 0) {
            float breath = 0.88F + 0.12F * (float) Math.sin(time * 3.0D);
            glowRgb = scaleRgb(customRgb & 0xFFFFFF, breath);
            accentRgb = glowRgb;
        } else if (!showcaseMannequin && charge < 0.15F) {
            long tickBucket = (long) Math.floor(time * 20.0D);
            int flicker = (int) (Math.abs(tickBucket * 7919L + entity.getId() * 31L) % 10L);
            float mult = flicker < 4 ? 0.35F : 0.90F;
            glowRgb = scaleRgb(glowRgb, mult);
            accentRgb = scaleRgb(accentRgb, mult);
        }

        if (!showcaseMannequin && !jammed && !warningPulse && hasHe && charge > 0.0F && allToggleableChipsOff(stack)) {
            glowRgb = scaleRgb(glowRgb, 0.35F);
            accentRgb = scaleRgb(accentRgb, 0.35F);
            glowLight = packedLight;
            fullBright = false;
        }

        if (hurtFlash > 0.0F && fullBright) {
            glowRgb = mix(glowRgb, 0xFFFFFF, 0.50F * hurtFlash);
            accentRgb = mix(accentRgb, 0xFFFFFF, 0.50F * hurtFlash);
        }

        int coreRgb = mix(glowRgb, 0xFFFFFF, suit == ArmorSuit.NANO ? 0.72F : 0.78F);
        boolean visionBoost = slot == EquipmentSlot.HEAD
                && fullBright
                && ((ItemEnergyArmorSC.hasChip(stack, ArmorChipKind.THERMAL_VISION)
                        && !ItemEnergyArmorSC.isChipDisabled(stack, ArmorChipKind.THERMAL_VISION))
                    || (ItemEnergyArmorSC.hasChip(stack, ArmorChipKind.SEARCHLIGHT)
                        && !ItemEnergyArmorSC.isChipDisabled(stack, ArmorChipKind.SEARCHLIGHT)));
        if (visionBoost) {
            glowRgb = mix(glowRgb, 0xFFFFFF, 0.25F);
            accentRgb = mix(accentRgb, 0xFFFFFF, 0.20F);
            coreRgb = 0xFFFFFF;
        }

        return new PieceState(slot, suit, glowRgb, accentRgb, coreRgb, glowLight, fullBright,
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

    private static int baseAccentRgb(ArmorSuit suit, ItemStack stack, int glowRgb, double time) {
        return switch (suit) {
            case NANO -> mix(glowRgb, 0xFFFFFF, 0.35F);
            case QUANTUM -> mix(glowRgb, 0xFFFFFF, 0.38F);
            case EXO -> exoAccentRgb(time);
            case SINGULAR -> ItemEnergyArmorSC.getScheme(stack) == SingularScheme.A
                    ? mix(glowRgb, 0xF570FF, 0.32F)
                    : mix(glowRgb, 0xFFFFFF, 0.35F);
        };
    }

    /** Vivid neon violet -> magenta-purple -> amethyst (stays unmistakably purple; NO pure blue or green). */
    private static int exoIridescentRgb(double time) {
        float phase = (float) ((time * 0.55D) % 3.0D);
        if (phase < 0.0F) phase += 3.0F;
        int violet = 0xB24BF3;
        int magenta = 0xEC48D8;
        int amethyst = 0x9B5CFF;
        if (phase < 1.0F) return mix(violet, magenta, phase);
        if (phase < 2.0F) return mix(magenta, amethyst, phase - 1.0F);
        return mix(amethyst, violet, phase - 2.0F);
    }

    /** Complementary electric cyan-blue <-> lavender edge accent matching the A2 Exo concept. */
    private static int exoAccentRgb(double time) {
        float t = 0.5F + 0.5F * (float) Math.sin(time * 0.90D);
        return mix(0x4CD6FF, 0x8A7BFF, t);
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
                    renderHelmet(pass, vc, poseStack, st, time, highDetail, light, overlay);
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

    // ==================== HELMET (sealed down to y = +0.52..0.57F) ====================

    private static void renderHelmet(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int aRgb = st.accentRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();

        switch (st.suit()) {
            case NANO -> {
                // Full-coverage matte tactical helmet sealed past hat (y1=0.52F, x=+-4.58F)
                box(pass, vc, p, -4.68F, -8.80F, -4.70F, 4.68F, -5.95F, 4.70F, NANO_BODY, light, overlay);
                // Sculpted crown plate & side bevel grooves
                box(pass, vc, p, -3.15F, -9.24F, -4.25F, 3.15F, -8.70F, 4.15F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -1.05F, -9.32F, -4.50F, 1.05F, -9.16F, 3.60F, NANO_DARK, light, overlay);
                box(pass, vc, p, -4.76F, -8.92F, -3.90F, -3.35F, -8.62F, 4.10F, NANO_LIGHT, light, overlay);
                box(pass, vc, p, 3.35F, -8.92F, -3.90F, 4.76F, -8.62F, 4.10F, NANO_LIGHT, light, overlay);
                // Brow ridge with light bevel
                box(pass, vc, p, -4.85F, -6.12F, -5.04F, 4.85F, -5.35F, -3.95F, NANO_DARK, light, overlay);
                box(pass, vc, p, -4.45F, -6.20F, -5.12F, 4.45F, -5.78F, -4.78F, NANO_LIGHT, light, overlay);
                // Side & back shell (staggered bottom y1)
                box(pass, vc, p, -4.70F, -5.95F, -4.58F, -3.95F, 0.52F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -4.58F, 4.70F, 0.52F, 4.65F, NANO_BODY, light, overlay);
                box(pass, vc, p, -4.65F, -5.95F, 3.85F, 4.65F, 0.54F, 4.80F, NANO_BODY, light, overlay);
                // Chin / angled jaw plates & respirator guard (sealed past hat y1=0.57F)
                box(pass, vc, p, -4.56F, -3.95F, -4.90F, 4.56F, 0.57F, -3.70F, NANO_DARK, light, overlay);
                box(pass, vc, p, -4.68F, -3.65F, -4.96F, -2.55F, -0.35F, -4.15F, NANO_TRIM, light, overlay);
                box(pass, vc, p, 2.55F, -3.65F, -4.96F, 4.68F, -0.35F, -4.15F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -2.45F, -2.65F, -5.22F, 2.45F, -0.45F, -4.70F, NANO_BODY, light, overlay);
                box(pass, vc, p, -1.75F, -2.20F, -5.30F, 1.75F, -1.65F, -5.05F, NANO_DARK, light, overlay);
                // Subtle cyan temple micro-slits + glowing back neck seam
                boxGlow(pass, vc, p, -4.82F, -7.25F, -3.80F, -4.64F, -6.92F, -1.80F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -7.25F, -3.80F, 4.82F, -6.92F, -1.80F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.20F, -3.40F, 4.72F, 2.20F, -2.95F, 4.90F, gRgb, gLight, overlay);
                // Horizontal glowing cyan visor slit
                boxGlow(pass, vc, p, -4.20F, -5.40F, -4.98F, 4.20F, -3.90F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.60F, -4.90F, -5.08F, 3.60F, -4.40F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.55F, -5.58F, -5.26F, 4.55F, -3.72F, -4.80F, gRgb, st.visionBoost() ? 135 : 90, overlay);
                }
                // Right-temple tactical lamp with forward-facing (-Z) glowing lens + side LED
                box(pass, vc, p, -5.28F, -6.25F, -1.80F, -4.60F, -4.35F, 1.80F, NANO_TRIM, light, overlay);
                boxGlow(pass, vc, p, -5.18F, -5.92F, -1.98F, -4.70F, -4.68F, -1.62F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, -5.38F, -5.70F, -1.45F, -5.20F, -4.90F, -0.40F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Sculpted pearl-white titanium shell sealed past hat (y1 >= 0.52F) & sealed temples
                box(pass, vc, p, -4.70F, -8.80F, -4.75F, 4.70F, -5.90F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.90F, -3.85F, -3.95F, 0.52F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.90F, -3.85F, 4.75F, 0.52F, 4.75F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.70F, -5.90F, 3.85F, 4.70F, 0.54F, 4.88F, Q_BODY, light, overlay);
                // Side white bevel plates & bold gold upper crown/brow trim
                box(pass, vc, p, -4.84F, -8.65F, -4.10F, -4.55F, -6.20F, 4.20F, Q_MID, light, overlay);
                box(pass, vc, p, 4.55F, -8.65F, -4.10F, 4.84F, -6.20F, 4.20F, Q_MID, light, overlay);
                box(pass, vc, p, -1.25F, -9.48F, -5.08F, 1.25F, -5.65F, 4.25F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.94F, -6.22F, -5.12F, 4.94F, -5.32F, -3.55F, Q_GOLD, light, overlay);
                // Gold visor-hood bevels
                box(pass, vc, p, -4.86F, -6.65F, -4.92F, -3.45F, -6.02F, -3.85F, Q_GOLD_D, light, overlay);
                box(pass, vc, p, 3.45F, -6.65F, -4.92F, 4.86F, -6.02F, -3.85F, Q_GOLD_D, light, overlay);
                // Gold outer cheek-frames hugging T-visor + white inner cheeks + chin guard (staggered y1)
                box(pass, vc, p, -4.82F, -5.32F, -4.96F, -3.35F, 0.55F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, 3.35F, -5.32F, -4.96F, 4.82F, 0.55F, -3.50F, Q_GOLD, light, overlay);
                box(pass, vc, p, -3.45F, -3.85F, -4.90F, -1.18F, -1.95F, -3.70F, Q_BODY, light, overlay);
                box(pass, vc, p, 1.18F, -3.85F, -4.90F, 3.45F, -1.95F, -3.70F, Q_BODY, light, overlay);
                box(pass, vc, p, -3.45F, -2.05F, -4.98F, 3.45F, 0.57F, -3.70F, Q_DARK, light, overlay);
                box(pass, vc, p, -2.45F, -1.75F, -5.12F, 2.45F, 0.15F, -4.65F, Q_BODY, light, overlay);
                // Back gold crest & cyan spine port
                box(pass, vc, p, -1.20F, -6.20F, 4.65F, 1.20F, 0.10F, 5.10F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, -0.55F, -5.20F, 4.98F, 0.55F, -0.80F, 5.20F, gRgb, gLight, overlay);
                // Sky-cyan T-visor
                boxGlow(pass, vc, p, -3.48F, -5.42F, -4.98F, 3.48F, -3.75F, -4.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.24F, -3.85F, -5.00F, 1.24F, -2.02F, -4.38F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.90F, -4.94F, -5.09F, 2.90F, -4.22F, -4.82F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.80F, -5.54F, -5.26F, 3.80F, -3.55F, -4.82F, gRgb, st.visionBoost() ? 135 : 95, overlay);
                }
                // Round gold ear-pods with glowing cyan center discs + swept-back comm-antennas
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.74F;
                    box(pass, vc, p, bx - 0.36F, -6.60F, -1.45F, bx + 0.36F, -3.65F, 1.50F, Q_GOLD, light, overlay);
                    boxGlow(pass, vc, p, bx + side * 0.28F - 0.12F, -5.75F, -0.68F, bx + side * 0.28F + 0.12F, -4.50F, 0.72F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, bx + side * 0.36F - 0.08F, -5.42F, -0.35F, bx + side * 0.36F + 0.08F, -4.82F, 0.40F, cRgb, gLight, overlay);
                    strut(pass, vc, p, bx, -5.85F, 0.30F, bx + side * 1.45F, -10.35F, 1.95F, 0.38F, 0.44F, Q_GOLD, light, overlay);
                    strut(pass, vc, p, bx + side * 0.18F, -6.40F, 0.55F, bx + side * 1.32F, -10.00F, 1.85F, 0.22F, 0.48F, Q_BODY, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.55F, -7.65F, 1.00F, bx + side * 1.55F, -10.65F, 2.08F, 0.18F, 0.55F, gRgb, gLight, overlay);
                }
            }
            case EXO -> {
                // Deep indigo-slate angular stealth helm sealed past hat (y1 >= 0.52F)
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.95F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.95F, -3.85F, -3.95F, 0.52F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -3.85F, 4.75F, 0.52F, 4.80F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.70F, -5.95F, 3.85F, 4.70F, 0.54F, 4.88F, EXO_DARK, light, overlay);
                // Bold V-angled gold brow, crown keel & outer cheek-frame
                box(pass, vc, p, -1.18F, -9.32F, -4.98F, 1.18F, -6.00F, 4.35F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.94F, -6.22F, -5.14F, 4.94F, -5.42F, -3.55F, EXO_GOLD, light, overlay);
                strut(pass, vc, p, -4.65F, -6.30F, -4.96F, -0.75F, -5.48F, -4.96F, 0.28F, 0.26F, EXO_GOLD, light, overlay);
                strut(pass, vc, p, 4.65F, -6.30F, -4.96F, 0.75F, -5.48F, -4.96F, 0.28F, 0.26F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.84F, -5.42F, -5.00F, -3.05F, 0.55F, -3.50F, EXO_GOLD_D, light, overlay);
                box(pass, vc, p, 3.05F, -5.42F, -5.00F, 4.84F, 0.55F, -3.50F, EXO_GOLD_D, light, overlay);
                // Sealed inner indigo cheek plates & chin bar (staggered bottom y1)
                box(pass, vc, p, -3.18F, -3.70F, -4.90F, -1.12F, 0.53F, -3.65F, EXO_BODY, light, overlay);
                box(pass, vc, p, 1.12F, -3.70F, -4.90F, 3.18F, 0.53F, -3.65F, EXO_BODY, light, overlay);
                box(pass, vc, p, -1.24F, -1.05F, -4.94F, 1.24F, 0.57F, -3.65F, EXO_DARK, light, overlay);
                // === VIOLET ENERGY VEIN NETWORK ON HELMET ===
                // Center crown glowing violet seam + twin lateral crown rails
                boxGlow(pass, vc, p, -0.34F, -9.46F, -4.55F, 0.34F, -9.20F, 4.25F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.08F, -9.00F, -4.30F, -3.58F, -8.70F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 3.58F, -9.00F, -4.30F, 4.08F, -8.70F, 4.35F, gRgb, gLight, overlay);
                // Front forehead V-accent glow seams
                boxGlow(pass, vc, p, -4.10F, -7.85F, -4.94F, -1.45F, -7.42F, -4.72F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.45F, -7.85F, -4.94F, 4.10F, -7.42F, -4.72F, gRgb, gLight, overlay);
                // Temple diagonal violet veins + lower cheek glow ticks + back chevron
                boxGlow(pass, vc, p, -4.88F, -7.45F, -4.00F, -4.64F, -6.98F, 1.85F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -7.45F, -4.00F, 4.88F, -6.98F, 1.85F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.88F, -3.30F, -4.72F, -4.64F, -2.85F, -0.45F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -3.30F, -4.72F, 4.88F, -2.85F, -0.45F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.20F, -7.50F, 4.74F, 3.20F, -7.05F, 4.96F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.35F, -7.15F, 4.76F, 0.35F, -2.20F, 4.98F, gRgb, gLight, overlay);
                // Vivid violet-magenta T-visor
                boxGlow(pass, vc, p, -3.18F, -5.48F, -4.95F, 3.18F, -3.65F, -4.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.16F, -3.70F, -4.97F, 1.16F, -1.00F, -4.42F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -2.65F, -4.98F, -5.10F, 2.65F, -4.20F, -4.85F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.50F, -5.62F, -5.28F, 3.50F, -3.45F, -4.84F, gRgb, st.visionBoost() ? 145 : 105, overlay);
                }
                // Larger swept-back gold ear-fins with violet-to-cyan glowing inlay
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.76F;
                    box(pass, vc, p, bx - 0.38F, -6.65F, -1.55F, bx + 0.38F, -3.45F, 1.60F, EXO_GOLD, light, overlay);
                    strut(pass, vc, p, bx, -5.65F, 0.55F, bx + side * 1.35F, -9.85F, 3.35F, 0.42F, 0.46F, EXO_LIGHT, light, overlay);
                    strut(pass, vc, p, bx + side * 0.90F, -8.55F, 2.45F, bx + side * 1.48F, -10.25F, 3.60F, 0.30F, 0.48F, EXO_GOLD, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.32F, -6.70F, 1.45F, bx + side * 0.95F, -8.65F, 2.65F, 0.22F, 0.55F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.88F, -8.45F, 2.55F, bx + side * 1.56F, -10.45F, 3.72F, 0.18F, 0.57F, aRgb, gLight, overlay);
                }
            }
            case SINGULAR -> {
                // Multi-faceted obsidian stealth helm sealed past hat (y1 >= 0.52F)
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.75F, 4.80F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.75F, -5.75F, -4.45F, -3.95F, 0.52F, 4.80F, SING_DARK, light, overlay);
                box(pass, vc, p, 3.95F, -5.75F, -4.45F, 4.75F, 0.52F, 4.80F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.70F, -5.75F, 3.85F, 4.70F, 0.54F, 4.85F, SING_DARK, light, overlay);
                // Stepped faceted crown & brow bevel plates
                box(pass, vc, p, -3.40F, -9.20F, -4.35F, 3.40F, -8.65F, 4.25F, SING_EDGE, light, overlay);
                box(pass, vc, p, -1.25F, -9.35F, -5.16F, 1.25F, 0.57F, -3.70F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.86F, -6.28F, -5.08F, -1.08F, -5.45F, -3.85F, SING_BEVEL, light, overlay);
                box(pass, vc, p, 1.08F, -6.28F, -5.08F, 4.86F, -5.45F, -3.85F, SING_BEVEL, light, overlay);
                box(pass, vc, p, -4.82F, -5.45F, -5.00F, -1.10F, 0.55F, -3.75F, SING_EDGE, light, overlay);
                box(pass, vc, p, 1.10F, -5.45F, -5.00F, 4.82F, 0.55F, -3.75F, SING_EDGE, light, overlay);
                // Twin fierce glowing eye slits + flare
                boxGlow(pass, vc, p, -3.98F, -5.22F, -5.14F, -1.35F, -3.96F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.35F, -5.22F, -5.14F, 3.98F, -3.96F, -4.70F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.45F, -4.86F, -5.24F, -1.75F, -4.32F, -5.00F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.75F, -4.86F, -5.24F, 3.45F, -4.32F, -5.00F, cRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.32F, -5.48F, -5.44F, -1.12F, -3.70F, -5.00F, gRgb, st.visionBoost() ? 150 : 110, overlay);
                    boxTrans(pass, vc, p, 1.12F, -5.48F, -5.44F, 4.32F, -3.70F, -5.00F, gRgb, st.visionBoost() ? 150 : 110, overlay);
                }
                // === FULL BRANCHING VIOLET PLASMA VEIN NETWORK ON HELMET ===
                // Forehead/crown center fissure + lateral crown fissures
                boxGlow(pass, vc, p, -0.28F, -9.46F, -5.22F, 0.28F, -5.75F, -4.98F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.32F, -9.48F, -5.00F, 0.32F, -9.16F, 4.55F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.85F, -8.98F, -4.50F, -3.40F, -8.68F, 4.30F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 3.40F, -8.98F, -4.50F, 3.85F, -8.68F, 4.30F, aRgb, gLight, overlay);
                // Forehead brow cracks branching out from center seam
                strutGlow(pass, vc, p, -0.22F, -7.85F, -4.92F, -3.35F, -6.55F, -4.92F, 0.16F, 0.14F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 0.22F, -7.85F, -4.92F, 3.35F, -6.55F, -4.92F, 0.16F, 0.14F, gRgb, gLight, overlay);
                // Cheek plasma cracks sweeping beneath eyes outward and down to jaw
                strutGlow(pass, vc, p, -1.55F, -3.55F, -5.08F, -4.45F, -2.10F, -5.08F, 0.17F, 0.12F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 1.55F, -3.55F, -5.08F, 4.45F, -2.10F, -5.08F, 0.17F, 0.12F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, -2.65F, -2.85F, -5.095F, -1.85F, -0.25F, -5.095F, 0.14F, 0.11F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, 2.65F, -2.85F, -5.095F, 1.85F, -0.25F, -5.095F, 0.14F, 0.11F, aRgb, gLight, overlay);
                // Temple / side-helmet branching veins
                boxGlow(pass, vc, p, -4.92F, -7.80F, -4.10F, -4.60F, -7.28F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.60F, -7.80F, -4.10F, 4.92F, -7.28F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.90F, -4.15F, -3.80F, -4.62F, -3.68F, 3.60F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.62F, -4.15F, -3.80F, 4.90F, -3.68F, 3.60F, aRgb, gLight, overlay);
                // Back-of-head chevron veins
                strutGlow(pass, vc, p, -3.60F, -7.10F, 4.90F, 0.0F, -4.40F, 4.90F, 0.18F, 0.14F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 3.60F, -7.10F, 4.90F, 0.0F, -4.40F, 4.90F, 0.18F, 0.14F, gRgb, gLight, overlay);
                // Stepped horned crown crests with glowing fissures
                for (int side : new int[]{-1, 1}) {
                    float bx = side * 4.15F;
                    box(pass, vc, p, bx - 0.62F, -10.55F, -2.75F, bx + 0.62F, -8.50F, 3.45F, SING_EDGE, light, overlay);
                    box(pass, vc, p, bx - 0.42F, -11.15F, -0.85F, bx + 0.42F, -10.45F, 2.95F, SING_BEVEL, light, overlay);
                    boxGlow(pass, vc, p, bx - 0.20F, -11.28F, -0.55F, bx + 0.20F, -9.85F, 2.75F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, bx - 0.26F, -10.65F, -2.86F, bx + 0.26F, -9.05F, -2.20F, aRgb, gLight, overlay);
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
        int aRgb = st.accentRgb();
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
                // Layered cuirass: collar rim, twin beveled pectorals, recessed sternum, 3 stepped ab plates
                box(pass, vc, p, -4.48F, -0.20F, -3.22F, 4.48F, 4.95F, -2.25F, NANO_BODY, light, overlay);
                box(pass, vc, p, -3.20F, -0.48F, -3.12F, 3.20F, 0.35F, -2.18F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -4.32F, 0.35F, -3.50F, -0.48F, 4.35F, -2.92F, NANO_TRIM, light, overlay);
                box(pass, vc, p, 0.48F, 0.35F, -3.50F, 4.32F, 4.35F, -2.92F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -4.10F, 0.65F, -3.58F, -0.78F, 1.55F, -3.38F, NANO_LIGHT, light, overlay);
                box(pass, vc, p, 0.78F, 0.65F, -3.58F, 4.10F, 1.55F, -3.38F, NANO_LIGHT, light, overlay);
                // Stepped abdominal plates
                box(pass, vc, p, -3.95F, 4.95F, -2.94F, 3.95F, 6.35F, -2.22F, NANO_BODY, light, overlay);
                box(pass, vc, p, -3.65F, 6.55F, -2.92F, 3.65F, 7.95F, -2.22F, NANO_TRIM, light, overlay);
                box(pass, vc, p, -3.45F, 8.15F, -2.88F, 3.45F, 9.70F, -2.22F, NANO_BODY, light, overlay);
                // Anatomical cyan V-conduits matching A2 (replaces old flat T)
                strutGlow(pass, vc, p, -3.72F, 2.55F, -3.54F, -1.78F, 3.35F, -3.54F, 0.22F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 3.72F, 2.55F, -3.54F, 1.78F, 3.35F, -3.54F, 0.22F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, -3.40F, 4.95F, -3.05F, -1.68F, 6.65F, -3.05F, 0.20F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 3.40F, 4.95F, -3.05F, 1.68F, 6.65F, -3.05F, 0.20F, 0.08F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -1.86F, 6.60F, -3.14F, -1.50F, 9.65F, -2.96F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 1.50F, 6.60F, -3.14F, 1.86F, 9.65F, -2.96F, gRgb, gLight, overlay);
                // Ribbed battery backpack with 4 ribs, side canisters & live EU bar
                box(pass, vc, p, -3.48F, 0.35F, 2.35F, 3.48F, 9.25F, 4.55F, NANO_BODY, light, overlay);
                box(pass, vc, p, -4.10F, 1.25F, 2.75F, -3.35F, 8.25F, 4.15F, NANO_TRIM, light, overlay);
                box(pass, vc, p, 3.35F, 1.25F, 2.75F, 4.10F, 8.25F, 4.15F, NANO_TRIM, light, overlay);
                for (int i = 0; i < 4; i++) {
                    float ry = 1.05F + i * 2.05F;
                    box(pass, vc, p, -3.05F, ry, 4.42F, 3.05F, ry + 0.85F, 5.02F, NANO_DARK, light, overlay);
                }
                float filledH = Math.max(0.55F, 6.95F * st.chargeRatio());
                boxGlow(pass, vc, p, -0.78F, 8.35F - filledH, 4.56F, 0.78F, 8.35F, 5.10F, gRgb, gLight, overlay);
                if (highDetail) {
                    boxTrans(pass, vc, p, -1.15F, 8.15F - filledH, 4.88F, 1.15F, 8.55F, 5.32F, gRgb, 85, overlay);
                }
            }
            case QUANTUM -> {
                // Sculpted pearl-white breastplate with rich gold armor framing
                box(pass, vc, p, -4.48F, -0.25F, -3.28F, 4.48F, 6.50F, -2.20F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.02F, 6.50F, -2.94F, 4.02F, 9.95F, -2.20F, Q_MID, light, overlay);
                // Gold collar guard + pectoral rails + lower V-chevron + ab plates
                box(pass, vc, p, -3.80F, -0.50F, -3.45F, 3.80F, 0.45F, -2.25F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.45F, 0.55F, -3.55F, -1.70F, 1.25F, -2.95F, Q_GOLD, light, overlay);
                box(pass, vc, p, 1.70F, 0.55F, -3.55F, 4.45F, 1.25F, -2.95F, Q_GOLD, light, overlay);
                box(pass, vc, p, -4.35F, 1.20F, -3.62F, -1.65F, 4.65F, -2.95F, Q_BODY, light, overlay);
                box(pass, vc, p, 1.65F, 1.20F, -3.62F, 4.35F, 4.65F, -2.95F, Q_BODY, light, overlay);
                strut(pass, vc, p, -4.20F, 4.55F, -3.62F, -1.10F, 5.95F, -3.62F, 0.40F, 0.16F, Q_GOLD, light, overlay);
                strut(pass, vc, p, 4.20F, 4.55F, -3.62F, 1.10F, 5.95F, -3.62F, 0.40F, 0.16F, Q_GOLD, light, overlay);
                box(pass, vc, p, -2.25F, 6.20F, -3.12F, 2.25F, 7.65F, -2.75F, Q_BODY, light, overlay);
                box(pass, vc, p, -4.15F, 7.75F, -3.08F, -1.85F, 9.65F, -2.72F, Q_GOLD_D, light, overlay);
                box(pass, vc, p, 1.85F, 7.75F, -3.08F, 4.15F, 9.65F, -2.72F, Q_GOLD_D, light, overlay);
                // Side gold chest seams & subtle cyan energy ribs
                boxGlow(pass, vc, p, -3.65F, 2.35F, -3.72F, -2.25F, 2.80F, -3.45F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 2.25F, 2.35F, -3.72F, 3.65F, 2.80F, -3.45F, gRgb, gLight, overlay);
                // Octagonal gold-bezel sky-cyan chest reactor core
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.30F, -3.66F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.56F, 0.36F, 0.28F, 8, Q_GOLD, light, overlay, false, 0);
                    drawRing(pass, vc, cp, 1.08F, 0.26F, 0.24F, 8, gRgb, gLight, overlay, true, 0);
                    boxGlow(pass, vc, cp, -0.62F, -0.62F, -0.22F, 0.62F, 0.62F, 0.22F, cRgb, gLight, overlay);
                    if (highDetail) {
                        boxTrans(pass, vc, cp, -1.48F, -1.48F, -0.36F, 1.48F, 1.48F, 0.36F, gRgb, 85, overlay);
                    }
                } finally {
                    ps.popPose();
                }
                // Back armor plate + ICONIC arched segmented glowing cyan energy spine (7 cells)
                box(pass, vc, p, -4.42F, 0.15F, 2.25F, 4.42F, 9.55F, 3.25F, Q_BODY, light, overlay);
                box(pass, vc, p, -1.75F, 0.25F, 3.05F, 1.75F, 9.65F, 3.95F, Q_GOLD, light, overlay);
                // Twin diagonal shoulder-to-spine glowing conduits
                for (int side : new int[]{-1, 1}) {
                    strut(pass, vc, p, side * 3.65F, 0.55F, 3.55F, side * 0.95F, 2.30F, 4.70F, 0.28F, 0.22F, Q_GOLD_D, light, overlay);
                    strutGlow(pass, vc, p, side * 3.55F, 0.55F, 3.80F, side * 0.85F, 2.30F, 4.95F, 0.18F, 0.18F, gRgb, gLight, overlay);
                }
                // Continuous glowing spine core + 7 arched vertebra collars (clears helmet back 4.88!)
                float prevY = 0.20F;
                float prevZ = 5.15F;
                for (int i = 0; i < 7; i++) {
                    float t = i / 6.0F;
                    float sy = 0.20F + t * 8.90F;
                    float archZ = 5.15F - t * 0.95F + (float) Math.sin(t * Math.PI) * 1.65F;
                    float wave = 0.68F + 0.32F * (float) Math.sin(time * 4.5D - i * 0.78D);
                    int segCol = scaleRgb(gRgb, wave);
                    if (i > 0) {
                        strutGlow(pass, vc, p, 0.0F, prevY, prevZ, 0.0F, sy, archZ, 0.34F, 0.26F, segCol, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, p, 0.0F, prevY, prevZ, 0.0F, sy, archZ, 0.62F, 0.44F, gRgb, 95, overlay);
                        }
                    }
                    box(pass, vc, p, -1.08F, sy - 0.44F, archZ - 0.46F, 1.08F, sy + 0.44F, archZ + 0.34F, i % 2 == 0 ? Q_GOLD : Q_BODY, light, overlay);
                    boxGlow(pass, vc, p, -0.66F, sy - 0.28F, archZ + 0.16F, 0.66F, sy + 0.28F, archZ + 0.64F, segCol, gLight, overlay);
                    boxGlow(pass, vc, p, -0.34F, sy - 0.16F, archZ + 0.56F, 0.34F, sy + 0.16F, archZ + 0.74F, cRgb, gLight, overlay);
                    prevY = sy;
                    prevZ = archZ;
                }
            }
            case EXO -> {
                // Multi-layered indigo-slate plates with crisp bold gold framing
                box(pass, vc, p, -4.48F, -0.25F, -3.32F, 4.48F, 6.75F, -2.20F, EXO_BODY, light, overlay);
                box(pass, vc, p, -4.08F, 6.75F, -2.95F, 4.08F, 9.95F, -2.20F, EXO_DARK, light, overlay);
                // Gold collar rim, upper pectoral rails, rib guards & lower V-trim
                box(pass, vc, p, -3.95F, -0.50F, -3.48F, 3.95F, 0.45F, -2.28F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.35F, 0.90F, -3.56F, -1.65F, 4.75F, -2.98F, EXO_LIGHT, light, overlay);
                box(pass, vc, p, 1.65F, 0.90F, -3.56F, 4.35F, 4.75F, -2.98F, EXO_LIGHT, light, overlay);
                box(pass, vc, p, -4.48F, 0.55F, -3.62F, -1.85F, 1.15F, -3.10F, EXO_GOLD, light, overlay);
                box(pass, vc, p, 1.85F, 0.55F, -3.62F, 4.48F, 1.15F, -3.10F, EXO_GOLD, light, overlay);
                box(pass, vc, p, -4.52F, 4.60F, -3.58F, -1.75F, 5.20F, -2.85F, EXO_GOLD_D, light, overlay);
                box(pass, vc, p, 1.75F, 4.60F, -3.58F, 4.52F, 5.20F, -2.85F, EXO_GOLD_D, light, overlay);
                strut(pass, vc, p, -4.25F, 8.10F, -3.02F, 0.0F, 9.85F, -3.02F, 0.36F, 0.16F, EXO_GOLD, light, overlay);
                strut(pass, vc, p, 4.25F, 8.10F, -3.02F, 0.0F, 9.85F, -3.02F, 0.36F, 0.16F, EXO_GOLD, light, overlay);
                // === FULL GLOWING VIOLET ENERGY VEIN NETWORK ON CHEST, ABDOMEN & SIDES ===
                for (int side : new int[]{-1, 1}) {
                    // Upper radial veins branching from hex reactor to shoulders
                    strutGlow(pass, vc, p, side * 1.55F, 2.75F, -3.64F, side * 4.05F, 1.42F, -3.64F, 0.22F, 0.08F, gRgb, gLight, overlay);
                    // Lower Y/V abdominal veins
                    strutGlow(pass, vc, p, side * 1.35F, 4.45F, -3.62F, side * 3.05F, 5.80F, -3.62F, 0.21F, 0.08F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 2.95F, 5.75F, -3.10F, side * 1.60F, 7.25F, -3.10F, 0.21F, 0.08F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, side * 1.60F - 0.19F, 7.20F, -3.20F, side * 1.60F + 0.19F, 9.72F, -3.00F, gRgb, gLight, overlay);
                    // Side torso horizontal glowing violet veins
                    float sx = side * 4.54F;
                    boxGlow(pass, vc, p, sx - 0.08F, 3.05F, -2.10F, sx + 0.08F, 3.55F, 2.10F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx - 0.08F, 6.05F, -2.05F, sx + 0.08F, 6.50F, 2.05F, aRgb, gLight, overlay);
                }
                // Cyan-lavender horizontal energy bridge across abdomen
                boxGlow(pass, vc, p, -1.68F, 6.72F, -3.16F, 1.68F, 7.08F, -2.98F, aRgb, gLight, overlay);
                // Hexagonal gold-bezel & rotating violet-magenta reactor core
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.45F, -3.66F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.62F, 0.44F, 0.30F, 6, EXO_GOLD, light, overlay, false, 0);
                    float rot = (float) ((time * (st.airborne() ? 140.0D : 48.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 1.12F, 0.28F, 0.26F, 6, gRgb, gLight, overlay, true, 0);
                    drawRing(pass, vc, rp, 1.94F, 0.12F, 0.18F, 6, aRgb, gLight, overlay, true, 0);
                    boxGlow(pass, vc, rp, -0.62F, -0.62F, -0.22F, 0.62F, 0.62F, 0.22F, cRgb, gLight, overlay);
                    if (highDetail) {
                        boxTrans(pass, vc, rp, -1.65F, -1.65F, -0.36F, 1.65F, 1.65F, 0.36F, gRgb, 90, overlay);
                    }
                } finally {
                    ps.popPose();
                }
                // Back flight core housing + flanking violet chevron veins
                box(pass, vc, p, -3.35F, 0.45F, 2.30F, 3.35F, 8.95F, 3.70F, EXO_DARK, light, overlay);
                box(pass, vc, p, -1.85F, 1.10F, 3.48F, 1.85F, 7.80F, 4.20F, EXO_GOLD, light, overlay);
                boxGlow(pass, vc, p, -0.88F, 1.80F, 4.02F, 0.88F, 7.05F, 4.44F, gRgb, gLight, overlay);
                for (int side : new int[]{-1, 1}) {
                    strutGlow(pass, vc, p, side * 3.10F, 1.30F, 3.82F, side * 1.95F, 3.40F, 3.82F, 0.20F, 0.08F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 3.00F, 6.90F, 3.82F, side * 1.95F, 5.05F, 3.82F, 0.18F, 0.08F, aRgb, gLight, overlay);
                }
                // TALL, HEROIC 6-BLADE (3-PAIR) FOLDABLE V-WINGS rising visibly ABOVE head & shoulders
                float spread = st.airborne() ? 10.0F : 0.0F;
                float bob = (float) Math.sin(time * 2.6D) * (st.airborne() ? 2.2F : 0.8F);
                for (int side : new int[]{-1, 1}) {
                    // Upper tall wing blade rising steeply in a sharp heroic V above shoulders & helmet
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.25F, 1.35F, 3.90F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-20.0F - spread * 0.30F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (9.0F + spread * 0.40F + bob)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 6.40F, -13.60F, 0.0F, 0.96F, 0.36F, EXO_BODY, light, overlay);
                        strut(pass, vc, wp, side * 4.55F, -9.65F, 0.0F, side * 7.05F, -14.95F, 0.0F, 0.72F, 0.38F, EXO_GOLD, light, overlay);
                        // Dual-tone violet inner edge + cyan-lavender outer tip edge
                        strutGlow(pass, vc, wp, side * 0.50F, -1.05F, 0.0F, side * 4.75F, -10.10F, 0.0F, 0.34F, 0.46F, gRgb, gLight, overlay);
                        strutGlow(pass, vc, wp, side * 4.55F, -9.65F, 0.0F, side * 7.35F, -15.55F, 0.0F, 0.30F, 0.48F, aRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.70F, -1.45F, 0.0F, side * 7.65F, -16.10F, 0.0F, 0.88F, 0.58F, gRgb, st.airborne() ? 135 : 90, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                    // Middle angular mecha-feather fanning behind upper blade
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.55F, 3.10F, 3.96F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-24.0F - spread * 0.35F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (26.0F + spread * 0.55F + bob * 0.6F)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 5.80F, -7.80F, 0.0F, 0.68F, 0.30F, EXO_LIGHT, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.55F, -0.74F, 0.0F, side * 6.35F, -8.50F, 0.0F, 0.28F, 0.40F, gRgb, gLight, overlay);
                        strutGlow(pass, vc, wp, side * 4.10F, -5.50F, 0.0F, side * 6.65F, -8.90F, 0.0F, 0.24F, 0.42F, aRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.65F, -0.85F, 0.0F, side * 6.85F, -9.15F, 0.0F, 0.66F, 0.48F, aRgb, st.airborne() ? 120 : 75, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                    // Lower swept stabilizer blade (~10.2 px, visible flanking hips from front)
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.15F, 5.25F, 3.72F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-18.0F - spread * 0.3F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (-22.0F - spread * 0.5F - bob * 0.5F)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 5.80F, 8.60F, 0.0F, 0.72F, 0.32F, EXO_BODY, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.55F, 0.80F, 0.0F, side * 6.35F, 9.40F, 0.0F, 0.28F, 0.42F, gRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.65F, 0.95F, 0.0F, side * 6.65F, 9.85F, 0.0F, 0.68F, 0.50F, gRgb, st.airborne() ? 125 : 80, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
            }
            case SINGULAR -> {
                // Jagged layered obsidian pectorals, collar spurs, recessed dark gaps & bevel ribs
                box(pass, vc, p, -4.48F, -0.25F, -3.34F, 4.48F, 6.95F, -2.20F, SING_BODY, light, overlay);
                box(pass, vc, p, -4.08F, 6.95F, -2.95F, 4.08F, 9.95F, -2.20F, SING_DARK, light, overlay);
                box(pass, vc, p, -4.42F, 0.15F, -3.62F, -2.18F, 4.95F, -2.92F, SING_EDGE, light, overlay);
                box(pass, vc, p, 2.18F, 0.15F, -3.62F, 4.42F, 4.95F, -2.92F, SING_EDGE, light, overlay);
                box(pass, vc, p, -4.55F, -0.58F, -3.55F, -2.65F, 0.65F, -2.30F, SING_BEVEL, light, overlay);
                box(pass, vc, p, 2.65F, -0.58F, -3.55F, 4.55F, 0.65F, -2.30F, SING_BEVEL, light, overlay);
                box(pass, vc, p, -3.90F, 5.20F, -3.35F, -1.70F, 6.80F, -2.75F, SING_BEVEL, light, overlay);
                box(pass, vc, p, 1.70F, 5.20F, -3.35F, 3.90F, 6.80F, -2.75F, SING_BEVEL, light, overlay);
                // === FULL NETWORK OF VIOLET PLASMA FRACTURE VEINS ON CHEST, ABDOMEN, SIDES & BACK ===
                for (int side : new int[]{-1, 1}) {
                    // Upper radial cracks from black-hole reactor up to both shoulders
                    strutGlow(pass, vc, p, side * 1.85F, 2.55F, -3.68F, side * 4.35F, 0.45F, -3.68F, 0.22F, 0.08F, gRgb, gLight, overlay);
                    // Mid-rib jagged fracture veins
                    strutGlow(pass, vc, p, side * 2.15F, 4.25F, -3.66F, side * 4.32F, 3.45F, -3.66F, 0.19F, 0.08F, aRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 1.85F, 5.45F, -3.46F, side * 4.10F, 6.30F, -3.46F, 0.19F, 0.08F, gRgb, gLight, overlay);
                    // Lower abdominal Y/V plasma cracks
                    strutGlow(pass, vc, p, side * 1.58F, 6.05F, -3.12F, side * 0.90F, 7.65F, -3.12F, 0.19F, 0.08F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 0.92F, 7.62F, -3.135F, side * 2.35F, 9.68F, -3.135F, 0.19F, 0.08F, aRgb, gLight, overlay);
                    // Side-torso plasma veins
                    float sx = side * 4.56F;
                    boxGlow(pass, vc, p, sx - 0.08F, 1.80F, -2.05F, sx + 0.08F, 2.30F, 2.15F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx - 0.08F, 5.10F, -2.10F, sx + 0.08F, 5.58F, 2.10F, aRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx - 0.08F, 7.90F, -1.85F, sx + 0.08F, 8.35F, 1.85F, gRgb, gLight, overlay);
                }
                // Center vertical abdominal crack
                boxGlow(pass, vc, p, -0.22F, 6.20F, -3.18F, 0.22F, 9.75F, -2.96F, gRgb, gLight, overlay);
                // GIANT, ICONIC BLACK-HOLE CHEST REACTOR
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.85F, -3.72F);
                    float rot = (float) ((time * (st.airborne() ? 98.0D : 34.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose rp = ps.last();
                    // 16-toothed obsidian outer gear ring
                    drawRing(pass, vc, rp, 2.28F, 0.34F, 0.32F, 16, SING_EDGE, light, overlay, false, 0);
                    for (int i = 0; i < 16; i += 2) {
                        double a = i * (2.0D * Math.PI / 16.0D);
                        float tx = (float) Math.cos(a) * 2.68F;
                        float ty = (float) Math.sin(a) * 2.68F;
                        boxGlow(pass, vc, rp, tx - 0.24F, ty - 0.24F, -0.24F, tx + 0.24F, ty + 0.24F, 0.24F, gRgb, gLight, overlay);
                    }
                    // Thick vibrant violet outer plasma ring + bright white-violet accretion ring
                    drawRing(pass, vc, rp, 1.94F, 0.30F, 0.30F, 14, gRgb, gLight, overlay, true, 0);
                    drawRing(pass, vc, rp, 1.54F, 0.24F, 0.32F, 12, cRgb, gLight, overlay, true, 0);
                    // Pitch-black octagonal event-horizon void (rMax = 1.12 * sqrt(2) = 1.58? No, 1.00 * 1.414 = 1.414!)
                    // Wait: inner edge of cRgb ring is 1.54 - 0.24 = 1.30 -> octagon half=0.90 gives rMax = 1.273 < 1.30 (zero clip!)
                    box(pass, vc, rp, -0.90F, -0.90F, -0.26F, 0.90F, 0.90F, 0.26F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
                    ps.pushPose();
                    try {
                        ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
                        box(pass, vc, ps.last(), -0.90F, -0.90F, -0.25F, 0.90F, 0.90F, 0.25F, SING_HORIZON, LightTexture.FULL_BRIGHT, overlay);
                    } finally {
                        ps.popPose();
                    }
                    if (highDetail) {
                        drawRing(pass, vc, rp, 2.35F, 0.65F, 0.42F, 14, gRgb, 130, overlay, false, 130);
                    }
                } finally {
                    ps.popPose();
                }
                // 6 multi-segment LIVE crackling plasma lightning bolts radiating to shoulders, ribs & waist
                if (highDetail && st.fullBright()) {
                    ps.pushPose();
                    try {
                        ps.translate(0.0F, 3.85F, -3.88F);
                        PoseStack.Pose ap = ps.last();
                        double[] baseAngles = {-2.45D, -0.68D, -0.15D, 0.72D, 2.42D, 3.00D};
                        for (int i = 0; i < 6; i++) {
                            double step = Math.floor(time * 13.0D + i * 2.9D);
                            double a0 = baseAngles[i] + Math.sin(step * 1.7D + st.entityId()) * 0.24D;
                            double aMid = a0 + Math.cos(step * 2.3D) * 0.28D;
                            double a1 = a0 + Math.sin(step * 3.1D) * 0.22D;
                            float r0 = 1.95F;
                            float rMid = 3.55F + (float) Math.sin(step * 2.7D) * 0.42F;
                            float r1 = 5.15F + (float) Math.cos(step * 1.9D) * 0.34F;
                            float x0 = (float) Math.cos(a0) * r0, y0 = (float) Math.sin(a0) * r0;
                            float xm = (float) Math.cos(aMid) * rMid, ym = (float) Math.sin(aMid) * rMid;
                            float x1 = (float) Math.cos(a1) * r1, y1 = (float) Math.sin(a1) * r1;
                            strutGlow(pass, vc, ap, x0, y0, 0.0F, xm, ym, 0.0F, 0.17F, 0.13F, cRgb, gLight, overlay);
                            strutGlow(pass, vc, ap, xm, ym, 0.0F, x1, y1, 0.0F, 0.15F, 0.13F, gRgb, gLight, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
                // Back obsidian dorsal reactor housing + glowing X-veins
                box(pass, vc, p, -3.25F, 0.65F, 2.30F, 3.25F, 8.45F, 3.65F, SING_DARK, light, overlay);
                box(pass, vc, p, -2.10F, 1.30F, 3.45F, 2.10F, 7.65F, 4.15F, SING_EDGE, light, overlay);
                strutGlow(pass, vc, p, -2.85F, 1.15F, 4.24F, 2.85F, 7.95F, 4.24F, 0.20F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 2.85F, 1.15F, 4.255F, -2.85F, 7.95F, 4.255F, 0.20F, 0.08F, aRgb, gLight, overlay);
                // HIGH, MAJESTIC BACK GRAVITY HALO (r=8.95, y=-1.90, z=5.65 -> front Z=5.35 > 4.85 helmet back!)
                // Wide enough to dramatically frame both shoulders & helmet from FRONT and 3/4 views like A2!
                ps.pushPose();
                try {
                    ps.translate(0.0F, -1.90F, 5.65F);
                    float haloScale = st.airborne() ? 1.06F : 1.00F;
                    ps.scale(haloScale, haloScale, 1.0F);
                    float rot = (float) ((-time * (st.airborne() ? 105.0D : 38.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose hp = ps.last();
                    drawRing(pass, vc, hp, 9.38F, 0.36F, 0.26F, 24, SING_EDGE, light, overlay, false, 0);
                    drawRing(pass, vc, hp, 8.95F, 0.38F, 0.30F, 24, gRgb, gLight, overlay, true, 0);
                    drawRing(pass, vc, hp, 8.58F, 0.20F, 0.34F, 24, cRgb, gLight, overlay, true, 0);
                    if (highDetail) {
                        drawRing(pass, vc, hp, 9.00F, 1.25F, 0.48F, 24, gRgb, st.airborne() ? 145 : 110, overlay, false, st.airborne() ? 145 : 110);
                        for (int i = 0; i < 8; i++) {
                            double a = i * (2.0D * Math.PI / 8.0D);
                            float sx = (float) Math.cos(a) * 9.05F;
                            float sy = (float) Math.sin(a) * 9.05F;
                            boxGlow(pass, vc, hp, sx - 0.30F, sy - 0.30F, -0.34F, sx + 0.30F, sy + 0.30F, 0.34F, cRgb, gLight, overlay);
                        }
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
        // Inset 0.02 px under shoulder/gauntlet innerX=1.28F (zero Z-fighting), outer/Z past sleeve 0.25F inflation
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
        int aRgb = st.accentRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers entire vanilla arm + 2nd sleeve layer (|x_arm| <= 1.25F -> 1.28F covers completely)
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.55F : 3.55F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float x0p = x0 - (right ? 0.16F : 0.05F);
        float x1p = x1 + (right ? 0.05F : 0.16F);
        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.20F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.20F);
        float midX = (x0 + x1) * 0.5F;

        // Armored upper-arm / elbow undersleeve (slim-aware, covers bare skin between shoulder pad & gauntlet)
        renderArmUndersleeve(pass, vc, p, st, right, slim, 1.15F, 5.35F, light, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, x0, -2.95F, -2.68F, x1, 1.50F, 2.68F, NANO_BODY, light, overlay);
                box(pass, vc, p, x0p, -3.30F, -2.42F, x1p, -0.45F, 2.42F, NANO_TRIM, light, overlay);
                box(pass, vc, p, x0p + 0.15F, -3.42F, -1.85F, x1p - 0.15F, -3.12F, 1.85F, NANO_LIGHT, light, overlay);
                boxGlow(pass, vc, p, go0, -0.15F, -1.55F, go1, 1.15F, 1.55F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0 + 0.35F, 0.20F, -2.78F, x1 - 0.35F, 0.65F, -2.56F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, -3.10F, -2.88F, x1, 1.40F, 2.88F, Q_BODY, light, overlay);
                // Bold gold top, front & bottom pauldron rims
                box(pass, vc, p, x0p, -3.42F, -3.08F, x1p, -2.10F, 3.08F, Q_GOLD, light, overlay);
                box(pass, vc, p, x0p, 0.65F, -3.05F, x1p, 1.45F, 3.05F, Q_GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.80F, go1, 0.25F, 1.80F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0 + 0.45F, -1.25F, -2.98F, x1 - 0.45F, -0.78F, -2.74F, gRgb, gLight, overlay);
                // Stepped outward-tilted golden shoulder wing-fins (side * +34 deg!)
                float bob = (float) Math.sin(time * 2.8D + (right ? 0.0D : 1.2D)) * 0.45F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.72F, -4.10F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * 34.0F));
                    PoseStack.Pose fp = ps.last();
                    box(pass, vc, fp, -0.52F, -2.95F, -2.05F, 0.52F, 0.95F, 2.05F, Q_GOLD, light, overlay);
                    box(pass, vc, fp, -0.34F, -2.55F, -1.55F, 0.34F, 0.55F, 1.55F, Q_BODY, light, overlay);
                    boxGlow(pass, vc, fp, -0.24F, -3.28F, -1.50F, 0.24F, -2.65F, 1.50F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, fp, side * 0.44F - 0.14F, -2.25F, -1.25F, side * 0.44F + 0.14F, 0.15F, 1.25F, gRgb, gLight, overlay);
                } finally {
                    ps.popPose();
                }
            }
            case EXO -> {
                box(pass, vc, p, x0, -3.15F, -2.92F, x1, 1.60F, 2.92F, EXO_BODY, light, overlay);
                // Bold gold top & bottom pauldron framing
                box(pass, vc, p, x0p, -3.48F, -3.12F, x1p, -2.20F, 3.12F, EXO_GOLD, light, overlay);
                box(pass, vc, p, x0p, 0.90F, -3.08F, x1p, 1.65F, 3.08F, EXO_GOLD_D, light, overlay);
                // Diagonal glowing violet-to-cyan shoulder vein slashing front & top
                strutGlow(pass, vc, p, x0 + 0.35F, -1.90F, -3.02F, x1 - 0.35F, 0.65F, -3.02F, 0.22F, 0.08F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.24F, -3.58F, -2.50F, midX + 0.24F, -3.38F, 2.50F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.90F, go1, 0.65F, 1.90F, gRgb, gLight, overlay);
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, -2.95F, -2.78F, x1, 1.38F, 2.78F, SING_BODY, light, overlay);
                box(pass, vc, p, x0p, -3.28F, -2.92F, x1p, -1.85F, 2.92F, SING_EDGE, light, overlay);
                // Glowing violet fracture veins across front, top & outer pauldron
                strutGlow(pass, vc, p, x0 + 0.28F, -2.35F, -2.94F, x1 - 0.28F, 0.95F, -2.94F, 0.20F, 0.08F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.24F, -3.40F, -2.55F, midX + 0.24F, -3.18F, 2.55F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.65F, go1, 0.95F, 1.65F, gRgb, gLight, overlay);
                // Multi-faceted floating obsidian crystal cluster + violet plasma core + micro-lightning
                float bob = (float) Math.sin(time * 2.4D + (right ? 0.0D : 1.7D)) * 0.55F;
                float tilt = st.airborne() ? 30.0F : 24.0F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.85F, -4.35F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * tilt));
                    PoseStack.Pose sp = ps.last();
                    // Main crystal shard
                    box(pass, vc, sp, -0.72F, -3.05F, -2.15F, 0.72F, 1.35F, 2.15F, SING_EDGE, light, overlay);
                    box(pass, vc, sp, -0.52F, -3.65F, -1.40F, 0.52F, -2.90F, 1.40F, SING_BEVEL, light, overlay);
                    boxGlow(pass, vc, sp, -0.32F, -3.82F, -1.55F, 0.32F, 1.60F, 1.55F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, sp, -0.16F, -3.20F, -1.70F, 0.16F, 1.15F, 1.70F, cRgb, gLight, overlay);
                    // Secondary lower angled crystal
                    ps.pushPose();
                    try {
                        ps.translate(side * 0.72F, 1.20F, 0.45F);
                        ps.mulPose(Axis.ZP.rotationDegrees(side * 22.0F));
                        PoseStack.Pose sp2 = ps.last();
                        box(pass, vc, sp2, -0.45F, -1.65F, -1.25F, 0.45F, 0.95F, 1.25F, SING_BEVEL, light, overlay);
                        boxGlow(pass, vc, sp2, -0.22F, -1.85F, -0.95F, 0.22F, 1.10F, 0.95F, aRgb, gLight, overlay);
                    } finally {
                        ps.popPose();
                    }
                    if (highDetail) {
                        boxTrans(pass, vc, sp, -1.05F, -3.95F, -2.45F, 1.05F, 1.85F, 2.45F, gRgb, 95, overlay);
                    }
                } finally {
                    ps.popPose();
                }
                // Live micro-lightning bridging floating shard to pauldron
                if (highDetail && st.fullBright()) {
                    double step = Math.floor(time * 12.0D + (right ? 1.3D : 4.7D));
                    float jx = (float) Math.sin(step * 3.1D) * 0.35F;
                    float jz = (float) Math.cos(step * 2.3D) * 0.45F;
                    strutGlow(pass, vc, p, outerX, -2.40F, jz * 0.4F, outerX + side * 0.65F + jx, -3.65F + bob, jz, 0.13F, 0.12F, cRgb, gLight, overlay);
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
        int aRgb = st.accentRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers entire vanilla arm + 2nd sleeve layer (|x_arm| <= 1.25F -> 1.28F covers completely)
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.40F : 3.40F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float x0b = x0 - (right ? 0.14F : 0.05F);
        float x1b = x1 + (right ? 0.05F : 0.14F);
        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.20F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.20F);
        // In 3rd person shift ring outward so inner edge clears torso (-4.70 < -4.48 -> zero clip!)
        float wristCx = firstPerson
                ? side * (slim ? 0.66F : 1.16F)
                : side * (slim ? 1.65F : 2.05F);
        float ringRx = firstPerson
                ? (slim ? 2.25F : 2.75F)
                : (slim ? 1.95F : 2.35F);
        float ringRz = 3.18F;
        float midX = (x0 + x1) * 0.5F;

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, x0, 5.15F, -2.48F, x1, 10.28F, 2.48F, NANO_DARK, light, overlay);
                box(pass, vc, p, x0b, 8.85F, -2.56F, x1b, 9.85F, 2.56F, NANO_TRIM, light, overlay);
                // L-shaped front + outer cyan circuit contour matching A2
                boxGlow(pass, vc, p, go0, 5.55F, -0.95F, go1, 8.75F, 0.95F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0 + 0.35F, 8.35F, -2.60F, x1 - 0.35F, 8.75F, -2.40F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.18F, 5.55F, -2.58F, midX + 0.18F, 8.40F, -2.40F, gRgb, gLight, overlay);
                if (highDetail) {
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.70F, 0.0F, ringRx, ringRz, 0.27F, 0.24F, 16,
                            (float) ((time * 78.0D * side) % 360.0D), side * 10.0F, gRgb, gLight, overlay, 140);
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 8.05F, 0.0F, ringRx + 0.14F, ringRz + 0.16F, 0.10F, 0.10F, 16,
                            (float) ((-time * 95.0D * side) % 360.0D), -side * 6.0F, st.coreRgb(), gLight, overlay, 0);
                }
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, 5.15F, -2.48F, x1, 10.28F, 2.48F, Q_BODY, light, overlay);
                // Bold gold elbow trim, wrist cuff & knuckle guard
                box(pass, vc, p, x0b, 5.10F, -2.56F, x1b, 5.95F, 2.56F, Q_GOLD, light, overlay);
                box(pass, vc, p, x0b, 8.15F, -2.58F, x1b, 9.35F, 2.58F, Q_GOLD, light, overlay);
                box(pass, vc, p, x0 + 0.18F, 9.65F, -2.62F, x1 - 0.18F, 10.24F, -2.25F, Q_GOLD_D, light, overlay);
                boxGlow(pass, vc, p, go0, 6.10F, -1.05F, go1, 8.00F, 1.05F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.22F, 6.20F, -2.60F, midX + 0.22F, 7.95F, -2.40F, gRgb, gLight, overlay);
            }
            case EXO -> {
                box(pass, vc, p, x0, 5.10F, -2.48F, x1, 10.28F, 2.48F, EXO_BODY, light, overlay);
                // Bold gold elbow & wrist cuffs + gold outer ridge
                box(pass, vc, p, x0b, 5.05F, -2.56F, x1b, 5.85F, 2.56F, EXO_GOLD_D, light, overlay);
                box(pass, vc, p, x0b, 8.25F, -2.58F, x1b, 9.45F, 2.58F, EXO_GOLD, light, overlay);
                box(pass, vc, p, go0, 5.85F, -1.55F, go1, 8.25F, 1.55F, EXO_LIGHT, light, overlay);
                // Front & outer glowing violet veins down forearm into wrist
                boxGlow(pass, vc, p, go0, 5.65F, -0.78F, go1 + side * 0.08F, 8.20F, 0.78F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.20F, 5.75F, -2.62F, midX + 0.20F, 9.75F, -2.42F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0 + 0.30F, 7.80F, -2.64F, x1 - 0.30F, 8.15F, -2.45F, aRgb, gLight, overlay);
                if (highDetail) {
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.25F, 0.0F, ringRx, ringRz + 0.05F, 0.26F, 0.24F, 14,
                            (float) ((time * (st.airborne() ? 150.0D : 88.0D) * side) % 360.0D), side * 12.0F, gRgb, gLight, overlay, 125);
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.72F, 0.0F, ringRx + 0.14F, ringRz + 0.18F, 0.12F, 0.12F, 14,
                            (float) ((-time * 110.0D * side) % 360.0D), -side * 8.0F, aRgb, gLight, overlay, 0);
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, 5.10F, -2.48F, x1, 10.28F, 2.48F, SING_BODY, light, overlay);
                // Obsidian knuckle spurs
                box(pass, vc, p, x0b, 9.25F, -2.62F, x1b, 10.18F, 2.62F, SING_EDGE, light, overlay);
                // Zig-zag/L-shaped glowing violet veins on FRONT, OUTER & BACK faces
                boxGlow(pass, vc, p, go0, 5.40F, -0.82F, go1, 9.05F, 0.82F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0b, 8.45F, -2.58F, x1b, 8.98F, 2.58F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, x0 + 0.30F, 5.35F, -2.60F, x1 - 0.30F, 6.85F, -2.60F, 0.18F, 0.08F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, x1 - 0.30F, 6.82F, -2.615F, x0 + 0.35F, 8.55F, -2.615F, 0.18F, 0.08F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, midX - 0.20F, 5.50F, 2.42F, midX + 0.20F, 8.60F, 2.62F, gRgb, gLight, overlay);
            }
        }
    }

    // ==================== LEGS & WAIST (zero inter-leg clipping) ====================

    private static void renderWaistBelt(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int aRgb = st.accentRgb();
        int gLight = st.glowLight();
        int bodyCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        // Encloses chest lower midriff wrap (9.95..12.28) cleanly with zero gap below chestplate (10.00)
        box(pass, vc, p, -4.36F, 9.92F, -2.64F, 4.36F, 12.38F, 2.64F, bodyCol, light, overlay);
        if (st.suit() == ArmorSuit.NANO) {
            box(pass, vc, p, -4.60F, 10.20F, -2.10F, -4.15F, 12.15F, 2.10F, NANO_TRIM, light, overlay);
            box(pass, vc, p, 4.15F, 10.20F, -2.10F, 4.60F, 12.15F, 2.10F, NANO_TRIM, light, overlay);
            boxGlow(pass, vc, p, -1.15F, 10.72F, -2.96F, 1.15F, 11.45F, -2.56F, gRgb, gLight, overlay);
        } else if (st.suit() == ArmorSuit.QUANTUM) {
            box(pass, vc, p, -1.85F, 9.98F, -2.95F, 1.85F, 12.65F, -2.35F, Q_BODY, light, overlay);
            boxGlow(pass, vc, p, -1.15F, 10.55F, -3.08F, 1.15F, 11.75F, -2.60F, gRgb, gLight, overlay);
        } else if (st.suit() == ArmorSuit.EXO) {
            box(pass, vc, p, -1.95F, 9.98F, -2.96F, 1.95F, 12.65F, -2.35F, EXO_BODY, light, overlay);
            box(pass, vc, p, -1.35F, 10.25F, -3.04F, 1.35F, 12.25F, -2.65F, EXO_GOLD, light, overlay);
            boxGlow(pass, vc, p, -0.95F, 10.65F, -3.14F, 0.95F, 11.75F, -2.75F, gRgb, gLight, overlay);
            boxGlow(pass, vc, p, -4.48F, 10.85F, -2.15F, -4.24F, 11.35F, 2.15F, aRgb, gLight, overlay);
            boxGlow(pass, vc, p, 4.24F, 10.85F, -2.15F, 4.48F, 11.35F, 2.15F, aRgb, gLight, overlay);
        } else {
            // SINGULAR jagged waist armor + V-cracks framing void buckle
            box(pass, vc, p, -1.85F, 10.00F, -2.98F, 1.85F, 12.68F, -2.35F, SING_BODY, light, overlay);
            boxGlow(pass, vc, p, -1.15F, 10.55F, -3.10F, 1.15F, 11.70F, -2.65F, gRgb, gLight, overlay);
            strutGlow(pass, vc, p, -4.15F, 10.35F, -2.76F, -1.50F, 11.85F, -2.76F, 0.16F, 0.08F, gRgb, gLight, overlay);
            strutGlow(pass, vc, p, 4.15F, 10.35F, -2.76F, 1.50F, 11.85F, -2.76F, 0.16F, 0.08F, gRgb, gLight, overlay);
        }
    }

    private static void renderThigh(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int aRgb = st.accentRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        // Inner face covers vanilla pants overlay (|x_leg| <= 2.25F -> 2.28F covers completely);
        // zOff/yOff stagger prevent Z-fighting on overlapping inner X, top/bottom Y, and sole planes.
        float innerX = -side * 2.28F;
        float outerX = side * 2.58F;
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float zOff = right ? 0.015F : 0.0F;
        float yOff = right ? 0.012F : 0.0F;
        float kcx = side * 0.22F;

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
        // Inset dark shin undersleeve sealing gap between thigh and boot
        float sxIn = -side * 2.26F;
        float sxOut = side * 2.48F;
        box(pass, vc, p, Math.min(sxIn, sxOut), 6.10F - yOff, -2.28F - zOff, Math.max(sxIn, sxOut), 7.35F + yOff, 2.28F + zOff, shinCol, light, overlay);
        // Sculpted 3D knee guard
        float kx0 = Math.min(-side * 1.72F, side * 2.25F);
        float kx1 = Math.max(-side * 1.72F, side * 2.25F);
        box(pass, vc, p, kx0, 4.05F, -3.14F - zOff, kx1, 6.85F, -2.20F - zOff, kneeCol, light, overlay);
        // Proud outer glowing thigh energy seam
        float os0 = Math.min(side * 2.54F, side * 2.78F);
        float os1 = Math.max(side * 2.54F, side * 2.78F);
        boxGlow(pass, vc, p, os0, 0.85F, -0.60F, os1, 5.65F, 0.60F, gRgb, gLight, overlay);

        switch (st.suit()) {
            case NANO -> {
                // Beveled thigh plate + light knee cap + subtle front shin groove
                box(pass, vc, p, kx0 + 0.35F, 4.35F, -3.26F - zOff, kx1 - 0.35F, 5.25F, -3.00F - zOff, NANO_LIGHT, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.22F, 1.00F, -2.72F - zOff, kcx + 0.22F, 3.65F, -2.50F - zOff, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                // Gold front V-frame rails outlining white thigh plates + hexagonal knee bevel
                strut(pass, vc, p, side * 2.15F, 0.35F, -2.68F - zOff, kcx, 3.90F, -2.68F - zOff, 0.28F, 0.14F, Q_GOLD, light, overlay);
                strut(pass, vc, p, -side * 1.75F, 0.35F, -2.70F - zOff, kcx, 3.90F, -2.70F - zOff, 0.28F, 0.14F, Q_GOLD, light, overlay);
                box(pass, vc, p, kcx - 1.15F, 4.55F, -3.28F - zOff, kcx + 1.15F, 6.25F, -2.98F - zOff, Q_BODY, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.72F, 5.10F, -3.38F - zOff, kcx + 0.72F, 5.68F, -3.14F - zOff, gRgb, gLight, overlay);
            }
            case EXO -> {
                // Gold outer/front plate framing
                box(pass, vc, p, Math.min(side * 1.85F, side * 2.64F), 0.10F, -2.68F - zOff, Math.max(side * 1.85F, side * 2.64F), 4.05F, -2.35F - zOff, EXO_GOLD, light, overlay);
                // PROMINENT front bent glowing violet veins + dual-tone knee seams
                strutGlow(pass, vc, p, side * 0.45F, 0.55F, -2.70F - zOff, -side * 0.40F, 2.75F, -2.70F - zOff, 0.22F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, -side * 0.40F, 2.75F, -2.715F - zOff, side * 0.30F, 4.30F, -2.715F - zOff, 0.22F, 0.08F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, kcx - 1.25F, 4.72F, -3.28F - zOff, kcx + 1.25F, 5.12F, -2.98F - zOff, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, kcx - 1.15F, 5.42F, -3.28F - zOff, kcx + 1.15F, 5.76F, -2.98F - zOff, aRgb, gLight, overlay);
            }
            case SINGULAR -> {
                // Sharp angular obsidian knee-blade + PROMINENT jagged front violet veins + knee V-chevron
                box(pass, vc, p, kcx - 1.05F, 3.65F, -3.32F - zOff, kcx + 1.05F, 7.15F, -2.92F - zOff, SING_BEVEL, light, overlay);
                strutGlow(pass, vc, p, side * 0.55F, 0.35F, -2.70F - zOff, -side * 0.55F, 2.25F, -2.70F - zOff, 0.22F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, -side * 0.55F, 2.25F, -2.715F - zOff, side * 0.45F, 4.15F, -2.715F - zOff, 0.22F, 0.08F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, kcx - 1.55F, 4.75F, -3.40F - zOff, kcx, 6.40F, -3.40F - zOff, 0.20F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, kcx + 1.55F, 4.75F, -3.415F - zOff, kcx, 6.40F, -3.415F - zOff, 0.20F, 0.08F, gRgb, gLight, overlay);
                // Side knee fracture glow
                boxGlow(pass, vc, p, os0, 4.60F, -2.25F, os1, 5.10F, 2.15F, aRgb, gLight, overlay);
            }
        }
    }

    // ==================== BOOTS (sealed bottom y=12.42F, non-coplanar greave/toe & rings) ====================

    private static void renderBoot(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st,
            boolean right, double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int aRgb = st.accentRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        float innerX = -side * 2.28F;
        float outerX = side * 2.66F;
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float tx0 = Math.min(-side * 2.30F, side * 2.74F);
        float tx1 = Math.max(-side * 2.30F, side * 2.74F);
        float zOff = right ? 0.015F : 0.0F;
        float yOff = right ? 0.012F : 0.0F;
        float kcx = side * 0.20F;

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
        box(pass, vc, p, tx0, 10.20F - yOff, -3.26F - zOff, tx1, 12.42F + yOff, 2.84F + zOff, toeCol, light, overlay);
        float gx0 = Math.min(-side * 1.55F, side * 2.15F);
        float gx1 = Math.max(-side * 1.55F, side * 2.15F);
        boxGlow(pass, vc, p, gx0, 11.45F, -3.40F - zOff, gx1, 11.98F, -3.02F - zOff, gRgb, gLight, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, kcx - 0.85F, 7.35F, -2.86F - zOff, kcx + 0.85F, 10.15F, -2.58F - zOff, NANO_TRIM, light, overlay);
            }
            case QUANTUM -> {
                // Gold front shin crest, gold ankle collar & glowing cyan instep bar
                box(pass, vc, p, kcx - 0.72F, 7.25F, -2.92F - zOff, kcx + 0.72F, 10.05F, -2.58F - zOff, Q_GOLD, light, overlay);
                box(pass, vc, p, x0 - 0.04F, 9.65F - yOff, -2.78F - zOff, x1 + 0.04F, 10.24F + yOff, 2.78F + zOff, Q_GOLD_D, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.34F, 7.55F, -3.02F - zOff, kcx + 0.34F, 9.65F, -2.82F - zOff, gRgb, gLight, overlay);
            }
            case EXO -> {
                // Gold shin framing + FRONT vertical glowing violet shin vein
                box(pass, vc, p, x0 - 0.04F, 7.22F - yOff, -2.76F - zOff, x1 + 0.04F, 7.75F + yOff, 2.76F + zOff, EXO_GOLD_D, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.24F, 7.35F, -2.86F - zOff, kcx + 0.24F, 10.18F, -2.62F - zOff, gRgb, gLight, overlay);
                // Side ankle glow seam
                float sx0 = Math.min(side * 2.62F, side * 2.84F);
                float sx1 = Math.max(side * 2.62F, side * 2.84F);
                boxGlow(pass, vc, p, sx0, 10.85F, -2.60F, sx1, 11.25F, 2.25F, aRgb, gLight, overlay);
            }
            case SINGULAR -> {
                // Faceted obsidian greave + bright front vertical shin plasma vein + twin side ankle cracks
                box(pass, vc, p, kcx - 0.90F, 7.30F, -2.82F - zOff, kcx + 0.90F, 10.20F, -2.58F - zOff, SING_BEVEL, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.24F, 7.30F, -2.92F - zOff, kcx + 0.24F, 10.22F, -2.70F - zOff, gRgb, gLight, overlay);
                float sx0 = Math.min(side * 2.62F, side * 2.86F);
                float sx1 = Math.max(side * 2.62F, side * 2.86F);
                boxGlow(pass, vc, p, sx0, 7.70F, -2.10F, sx1, 8.15F, 2.20F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, sx0, 10.75F, -2.65F, sx1, 11.22F, 2.35F, aRgb, gLight, overlay);
            }
        }

        // Outer-only floating antigrav boot C-arcs on EXO & SINGULAR (never cross medial gap between legs!)
        if (st.suit() == ArmorSuit.EXO || st.suit() == ArmorSuit.SINGULAR) {
            float ringCx = side * 0.20F;
            float ringY = 9.75F + (right ? 0.04F : -0.04F);
            float spinDeg = (float) ((time * (st.airborne() ? 220.0D : 78.0D) * side) % 360.0D);
            float rx = st.suit() == ArmorSuit.SINGULAR ? 3.28F : 3.25F;
            float rz = st.suit() == ArmorSuit.SINGULAR ? 3.48F : 3.45F;
            drawOuterBootAntigravArc(pass, vc, ps, ringCx, ringY, 0.0F, rx, rz, 0.30F, 0.26F, 18,
                    spinDeg, side, -1.52F, gRgb, gLight, overlay, highDetail ? (st.suit() == ArmorSuit.SINGULAR ? 145 : 140) : 0);
            drawOuterBootAntigravArc(pass, vc, ps, ringCx, ringY + 0.38F, 0.0F, rx + 0.16F, rz + 0.18F, 0.12F, 0.12F, 18,
                    -spinDeg * 0.8F, side, -1.52F, st.suit() == ArmorSuit.SINGULAR ? cRgb : aRgb, gLight, overlay, 0);
            if (highDetail && st.suit() == ArmorSuit.SINGULAR) {
                ps.pushPose();
                try {
                    ps.translate(ringCx, ringY, 0.0F);
                    PoseStack.Pose mp = ps.last();
                    double baseAngle = side > 0 ? 0.0D : Math.PI;
                    double speed = st.airborne() ? 2.6D : 1.3D;
                    for (int i = 0; i < 6; i++) {
                        double osc = Math.sin(time * speed + i * (2.0D * Math.PI / 6.0D)) * Math.toRadians(92.0D);
                        double a = baseAngle + osc;
                        float mx = (float) Math.cos(a) * 3.12F;
                        float mz = (float) Math.sin(a) * 3.28F;
                        float my = (float) Math.sin(a * 2.0D + time * 3.0D) * 0.55F;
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

    private static void drawOuterBootAntigravArc(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float rx, float rz, float thickness, float halfH,
            int segments, float yawDeg, float side, float minOutwardX,
            int rgb, int glowLight, int overlay, int auraAlpha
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
                if (auraAlpha > 0) {
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 1.95F, halfH * 1.65F, rgb, auraAlpha, overlay);
                }
            }
        } finally {
            ps.popPose();
        }
    }

    private static void drawTiltedOrbitalRing(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float rx, float rz, float thickness, float halfH,
            int segments, float yawDeg, float tiltDeg, int rgb, int glowLight, int overlay, int auraAlpha
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.ZP.rotationDegrees(tiltDeg));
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
                if (auraAlpha > 0) {
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 1.95F, halfH * 1.65F, rgb, auraAlpha, overlay);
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
