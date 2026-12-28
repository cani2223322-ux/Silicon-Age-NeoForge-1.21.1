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
 * Procedural 3D armor renderer for Silicon Age (Bio-Conduit Ultra-Craft A2+ Edition).
 *
 * Features:
 * - Structured living power-distribution networks that visibly feed every armor piece from the chest core:
 *   - NANO (T1): clamped fiber-optic power buses with metallic clips & distribution sockets.
 *   - QUANTUM (T2): gold-bracketed royal plasma conduits with turquoise micro-capacitors & spine surges.
 *   - EXO (T3): multi-rail cybernetic circuit buses (main trunk + parallel accent micro-trace + gold clamps).
 *   - SINGULAR (T4): tapered jagged organic-crystalline void arteries with branching capillary fissures.
 * - Animated outward-traveling power-surge waves & gliding energy beads (accelerated when airborne).
 * - Expanded 256x256 grayscale material atlas (13 tiles including CARBON_TECH, TITANIUM_PANEL,
 *   INDIGO_CIRCUIT, OBSIDIAN_CRACK, VENT_GRILLE) + real 3D chamfered bevels + silky 24/32-seg rings.
 *
 * Strict sequential 4-pass rendering (SOLID -> GLOW -> GLINT -> TRANS): never holds two non-fixed
 * VertexConsumers simultaneously (safe on Sodium, Iris, EMI). Pure PoseStack + VertexConsumer rendering.
 */
public final class Armor3DRendererSC {

    public static final String LIVE_HUD_TAG = "sc_live_hud";

    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");
    private static final ResourceLocation ARMOR_ATLAS_TEX = SiliconAgeMod.id("textures/misc/armor_3d_atlas.png");
    private static final float PIXEL_SCALE = 1.0F / 16.0F;
    private static final double HIGH_DETAIL_DIST_SQ = 32.0D * 32.0D;
    private static final long START_MS = Util.getMillis();

    // Tier 1: Nano (multi-step carbon-gunmetal + electric cyan)
    private static final int NANO_DARK = 0x141920;
    private static final int NANO_BODY = 0x28303B;
    private static final int NANO_TRIM = 0x3E4959;
    private static final int NANO_LIGHT = 0x556478;
    private static final int NANO_EDGE = 0x6C7E96;
    private static final int NANO_GLOW = 0x00E5FF;

    // Tier 2: Quantum (pearl titanium + royal gold filigree + sky cyan)
    private static final int Q_DARK = 0x7E8FA6;
    private static final int Q_MID = 0xBFCBD9;
    private static final int Q_BODY = 0xE6EDF6;
    private static final int Q_HIGH = 0xF5F8FC;
    private static final int Q_GOLD_D = 0xA87C18;
    private static final int Q_GOLD = 0xE8BC3E;
    private static final int Q_GOLD_L = 0xFCE07E;
    private static final int Q_GLOW = 0x40C4FF;

    // Tier 3: Exo (deep indigo-slate + refined gold filigree + violet-magenta & cyan-lavender; NO green)
    private static final int EXO_DARK = 0x151123;
    private static final int EXO_BODY = 0x28213D;
    private static final int EXO_LIGHT = 0x3F345E;
    private static final int EXO_EDGE = 0x56487D;
    private static final int EXO_GOLD_D = 0xA87E1E;
    private static final int EXO_GOLD = 0xE8BF48;
    private static final int EXO_GOLD_L = 0xFBE07C;

    // Tier 4: Singular (craggy obsidian void + crystal bevels + scheme-tinted vortex plasma)
    private static final int SING_HORIZON = 0x020106;
    private static final int SING_DARK = 0x090611;
    private static final int SING_BODY = 0x151023;
    private static final int SING_EDGE = 0x2E214A;
    private static final int SING_BEVEL = 0x45306B;
    private static final int SING_HIGH = 0x624494;

    private static final int WARN_RED = 0xFF2828;
    private static final int HEAT_ORANGE = 0xFF4A14;

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final int[] SIDES = {-1, 1};
    private static final double[] SING_BOLT_ANGLES = {-2.55D, -2.00D, -1.12D, -0.58D, -0.05D, 0.62D, 2.45D, 3.05D};
    private static final ThreadLocal<float[]> ROUTE4 = ThreadLocal.withInitial(() -> new float[4]);
    private static final ThreadLocal<float[]> ROUTE6 = ThreadLocal.withInitial(() -> new float[6]);
    private static final ThreadLocal<float[]> ROUTE8 = ThreadLocal.withInitial(() -> new float[8]);
    private static final ThreadLocal<float[]> ROUTE10 = ThreadLocal.withInitial(() -> new float[10]);

    private static float[] pts(float x0, float y0, float x1, float y1) {
        float[] a = ROUTE4.get();
        a[0] = x0; a[1] = y0; a[2] = x1; a[3] = y1;
        return a;
    }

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

    private static float[] pts(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4) {
        float[] a = ROUTE10.get();
        a[0] = x0; a[1] = y0; a[2] = x1; a[3] = y1; a[4] = x2; a[5] = y2; a[6] = x3; a[7] = y3; a[8] = x4; a[9] = y4;
        return a;
    }

    private enum Pass {
        SOLID,
        GLOW,
        TRANS
    }

    /** 64x64 grayscale material tiles inside armor_3d_atlas.png (256x256, 13 active tiles) with 1px safe UV inset. */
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

        // Pass 1: SOLID opaque sculpted armor plates, conduit clamps & socket housings
        VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(ARMOR_ATLAS_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.SOLID, solidVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
        }

        // Pass 2: GLOW emissive visors, cores, pulsing conduits/arteries, silky orbital rings, shards
        VertexConsumer glowVc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
        for (int i = 0; i < count; i++) {
            renderPieceForPass(Pass.GLOW, glowVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
        }

        // Pass 3: GLINT enchantment sheen BEFORE translucent auras
        if (anyFoil) {
            VertexConsumer glintVc = bufferSource.getBuffer(RenderType.armorEntityGlint());
            for (int i = 0; i < count; i++) {
                if (states[i].hasFoil()) {
                    renderPieceForPass(Pass.SOLID, glintVc, poseStack, parentModel, states[i], slim, time, highDetail, packedLight, overlay);
                }
            }
        }

        // Pass 4: TRANS soft energy halos, wing trails, ring blooms (highDetail only)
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

            VertexConsumer solidVc = bufferSource.getBuffer(RenderType.entitySolid(ARMOR_ATLAS_TEX));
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

        int coreRgb = mix(glowRgb, 0xFFFFFF, suit == ArmorSuit.NANO ? 0.72F : 0.80F);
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
                    renderWaistBelt(pass, vc, poseStack, st, time, highDetail, light, overlay);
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
                    renderThigh(pass, vc, poseStack, st, true, time, highDetail, light, overlay);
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
                    renderThigh(pass, vc, poseStack, st, false, time, highDetail, light, overlay);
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
                box(pass, vc, p, -4.68F, -8.80F, -4.70F, 4.68F, -5.95F, 4.70F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                bevelBoxTop(pass, vc, p, -3.22F, -9.28F, -4.28F, 3.22F, -8.70F, 4.22F, 0.45F, 0.42F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -1.60F, -9.40F, -4.55F, 1.60F, -8.82F, 3.95F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -0.75F, -9.46F, -4.35F, 0.75F, -9.32F, 3.45F, NANO_EDGE, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -2.02F, -8.65F, -4.82F, -1.52F, -6.12F, -4.55F, NANO_DARK, Tile.RIBBED, light, overlay);
                box(pass, vc, p, 1.52F, -8.65F, -4.82F, 2.02F, -6.12F, -4.55F, NANO_DARK, Tile.RIBBED, light, overlay);
                bevelBoxFront(pass, vc, p, -1.45F, -8.45F, -4.90F, 1.45F, -6.18F, -4.56F, 0.24F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -4.78F, -8.92F, -3.95F, -3.30F, -8.60F, 4.15F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, 3.30F, -8.92F, -3.95F, 4.78F, -8.60F, 4.15F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -4.86F, -6.14F, -5.06F, 4.86F, -5.34F, -3.95F, NANO_DARK, Tile.RIBBED, light, overlay);
                box(pass, vc, p, -4.52F, -6.22F, -5.18F, 4.52F, -5.76F, -4.78F, NANO_EDGE, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -4.70F, -5.95F, -4.58F, -3.95F, 0.52F, 4.65F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -4.58F, 4.70F, 0.52F, 4.65F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -4.65F, -5.95F, 3.85F, 4.65F, 0.54F, 4.80F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                bevelBoxBack(pass, vc, p, -3.58F, -7.88F, 4.68F, 3.58F, -4.02F, 5.02F, 0.30F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -2.95F, -7.35F, 4.94F, -1.35F, -5.15F, 5.14F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, 1.35F, -7.35F, 4.94F, 2.95F, -5.15F, 5.14F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
                boxGlow(pass, vc, p, -2.25F, -3.45F, 4.72F, 2.25F, -2.92F, 4.96F, gRgb, gLight, overlay);
                box(pass, vc, p, -4.56F, -3.95F, -4.90F, 4.56F, 0.57F, -3.70F, NANO_DARK, Tile.RIBBED, light, overlay);
                bevelBoxFront(pass, vc, p, -4.70F, -3.68F, -5.00F, -2.45F, -0.30F, -4.15F, 0.24F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                bevelBoxFront(pass, vc, p, 2.45F, -3.68F, -5.00F, 4.70F, -0.30F, -4.15F, 0.24F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -4.52F, -3.45F, -5.08F, -2.75F, -2.35F, -4.84F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, 2.75F, -3.45F, -5.08F, 4.52F, -2.35F, -4.84F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                bevelBoxFront(pass, vc, p, -2.50F, -2.85F, -5.26F, 2.50F, -0.32F, -4.70F, 0.22F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                // Respirator intake grille
                box(pass, vc, p, -1.78F, -2.40F, -5.36F, 1.78F, -1.06F, -5.12F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, -2.15F, -0.92F, -5.38F, 2.15F, -0.38F, -4.95F, NANO_EDGE, Tile.CLEAN, light, overlay);
                // Forehead fiber-optic feed conduits linking brow socket to temples
                powerSocket(pass, vc, p, 0.0F, -7.25F, -4.94F, 0.24F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(-0.30F, -7.25F, -2.45F, -7.25F, -3.35F, -6.55F, -4.35F, -6.55F),
                        -4.96F, 0.12F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.35F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                clampedConduitFront(pass, vc, p, pts(0.30F, -7.25F, 2.45F, -7.25F, 3.35F, -6.55F, 4.35F, -6.55F),
                        -4.96F, 0.12F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.35F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                boxGlow(pass, vc, p, -4.84F, -7.28F, -3.85F, -4.64F, -6.92F, -1.75F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -7.28F, -3.85F, 4.84F, -6.92F, -1.75F, gRgb, gLight, overlay);
                veinFrontBox(pass, vc, p, -4.22F, -5.38F, 4.22F, -3.90F, -5.04F, 0.56F, gRgb, cRgb, gLight, overlay, highDetail);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.58F, -5.58F, -5.30F, 4.58F, -3.70F, -4.82F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                box(pass, vc, p, -5.28F, -6.28F, -1.85F, -4.60F, -4.32F, 1.85F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -5.38F, -6.02F, -1.45F, -5.20F, -4.58F, 1.45F, NANO_EDGE, Tile.CLEAN, light, overlay);
                boxGlow(pass, vc, p, -5.18F, -5.92F, -2.02F, -4.70F, -4.68F, -1.62F, cRgb, gLight, overlay);
                boxGlow(pass, vc, p, -5.44F, -5.70F, -1.35F, -5.24F, -4.90F, -0.35F, gRgb, gLight, overlay);
                box(pass, vc, p, 4.60F, -6.18F, -1.65F, 5.18F, -4.42F, 1.65F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, 5.12F, -5.92F, -1.25F, 5.28F, -4.68F, 1.25F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                boxGlow(pass, vc, p, 5.20F, -5.52F, -0.45F, 5.36F, -5.08F, 0.25F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                box(pass, vc, p, -4.70F, -8.80F, -4.75F, 4.70F, -5.90F, 4.75F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.75F, -5.90F, -3.85F, -3.95F, 0.52F, 4.75F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, 3.95F, -5.90F, -3.85F, 4.75F, 0.52F, 4.75F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.70F, -5.90F, 3.85F, 4.70F, 0.54F, 4.88F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxTop(pass, vc, p, -4.05F, -9.04F, -4.32F, 4.05F, -8.68F, 4.22F, 0.48F, 0.42F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.86F, -8.65F, -4.15F, -4.55F, -6.15F, 4.25F, Q_MID, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, 4.55F, -8.65F, -4.15F, 4.86F, -6.15F, 4.25F, Q_MID, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.88F, -6.68F, -3.80F, -4.55F, -6.32F, 4.10F, Q_DARK, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, 4.55F, -6.68F, -3.80F, 4.88F, -6.32F, 4.10F, Q_DARK, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, -1.35F, -9.28F, -5.02F, 1.35F, -5.65F, 4.35F, Q_GOLD_D, Tile.GOLD, light, overlay);
                bevelBoxTop(pass, vc, p, -1.08F, -9.56F, -5.14F, 1.08F, -5.95F, 4.12F, 0.28F, 0.35F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -0.56F, -9.68F, -4.92F, 0.56F, -9.36F, 3.75F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                bevelBoxFront(pass, vc, p, -4.94F, -6.20F, -5.16F, 4.94F, -5.32F, -3.55F, 0.16F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -4.60F, -6.32F, -5.22F, 4.60F, -5.92F, -4.80F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -4.86F, -6.72F, -4.92F, -3.45F, -6.02F, -3.85F, Q_GOLD_D, Tile.GOLD, light, overlay);
                box(pass, vc, p, 3.45F, -6.72F, -4.92F, 4.86F, -6.02F, -3.85F, Q_GOLD_D, Tile.GOLD, light, overlay);
                box(pass, vc, p, -4.82F, -5.32F, -4.96F, -3.42F, 0.55F, -3.50F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, 3.42F, -5.32F, -4.96F, 4.82F, 0.55F, -3.50F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, -3.50F, -3.88F, -4.94F, -1.16F, -1.92F, -3.70F, 0.22F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxFront(pass, vc, p, 1.16F, -3.88F, -4.94F, 3.50F, -1.92F, -3.70F, 0.22F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -3.45F, -2.05F, -4.98F, 3.45F, 0.57F, -3.70F, Q_DARK, Tile.VENT_GRILLE, light, overlay);
                bevelBoxFront(pass, vc, p, -2.55F, -1.80F, -5.16F, 2.55F, 0.18F, -4.65F, 0.20F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -1.55F, -0.58F, -5.24F, 1.55F, 0.25F, -4.88F, Q_GOLD, Tile.GOLD, light, overlay);
                // Gold-clamped forehead feed conduits to ear-pod turbines
                clampedConduitFront(pass, vc, p, pts(-1.38F, -7.45F, -3.10F, -7.45F, -3.85F, -6.95F, -4.55F, -6.95F),
                        -4.88F, 0.13F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.35F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                clampedConduitFront(pass, vc, p, pts(1.38F, -7.45F, 3.10F, -7.45F, 3.85F, -6.95F, 4.55F, -6.95F),
                        -4.88F, 0.13F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.35F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                box(pass, vc, p, -1.25F, -6.80F, 4.65F, 1.25F, 0.15F, 5.14F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxBack(pass, vc, p, -3.48F, -6.38F, 4.78F, -1.62F, -1.18F, 5.08F, 0.24F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxBack(pass, vc, p, 1.62F, -6.38F, 4.78F, 3.48F, -1.18F, 5.08F, 0.24F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                boxGlow(pass, vc, p, -0.58F, -5.40F, 5.02F, 0.58F, -0.75F, 5.26F, gRgb, gLight, overlay);
                veinFrontBox(pass, vc, p, -3.48F, -5.42F, 3.48F, -3.76F, -5.04F, 0.60F, gRgb, cRgb, gLight, overlay, highDetail);
                veinFrontBox(pass, vc, p, -1.22F, -3.86F, 1.22F, -2.00F, -5.055F, 0.62F, gRgb, cRgb, gLight, overlay, highDetail);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.82F, -5.56F, -5.30F, 3.82F, -3.52F, -4.82F, gRgb, st.visionBoost() ? 140 : 95, overlay);
                }
                for (int side : SIDES) {
                    float bx = side * 4.74F;
                    box(pass, vc, p, bx - 0.36F, -6.70F, -1.55F, bx + 0.36F, -3.60F, 1.60F, Q_GOLD_D, Tile.GOLD, light, overlay);
                    box(pass, vc, p, bx + side * 0.14F - 0.24F, -6.28F, -1.18F, bx + side * 0.14F + 0.24F, -4.02F, 1.22F, Q_GOLD, Tile.GOLD, light, overlay);
                    boxGlow(pass, vc, p, bx + side * 0.30F - 0.12F, -5.80F, -0.70F, bx + side * 0.30F + 0.12F, -4.50F, 0.74F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, bx + side * 0.38F - 0.08F, -5.46F, -0.36F, bx + side * 0.38F + 0.08F, -4.84F, 0.40F, cRgb, gLight, overlay);
                    strut(pass, vc, p, bx, -5.85F, 0.30F, bx + side * 1.55F, -10.65F, 2.05F, 0.42F, 0.44F, Q_GOLD, Tile.GOLD, light, overlay);
                    strut(pass, vc, p, bx + side * 0.18F, -6.35F, 0.55F, bx + side * 1.38F, -10.20F, 1.92F, 0.24F, 0.49F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.55F, -7.65F, 1.00F, bx + side * 1.65F, -10.95F, 2.18F, 0.19F, 0.56F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.90F, -8.75F, 1.40F, bx + side * 1.68F, -11.05F, 2.22F, 0.09F, 0.59F, cRgb, gLight, overlay);
                }
            }
            case EXO -> {
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.95F, 4.80F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -4.75F, -5.95F, -3.85F, -3.95F, 0.52F, 4.80F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, 3.95F, -5.95F, -3.85F, 4.75F, 0.52F, 4.80F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -4.70F, -5.95F, 3.85F, 4.70F, 0.54F, 4.88F, EXO_DARK, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxTop(pass, vc, p, -4.02F, -9.06F, -4.38F, 4.02F, -8.68F, 4.28F, 0.48F, 0.42F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxFront(pass, vc, p, -4.58F, -8.52F, -4.92F, -1.22F, -6.28F, -4.55F, 0.24F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxFront(pass, vc, p, 1.22F, -8.52F, -4.92F, 4.58F, -6.28F, -4.55F, 0.24F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxTop(pass, vc, p, -0.92F, -9.36F, -5.02F, 0.92F, -6.02F, 4.42F, 0.24F, 0.30F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -0.40F, -9.44F, -4.85F, 0.40F, -9.16F, 4.10F, EXO_GOLD_L, Tile.CLEAN, light, overlay);
                strut(pass, vc, p, -4.72F, -6.28F, -5.08F, -0.68F, -5.42F, -5.08F, 0.24F, 0.24F, EXO_GOLD, Tile.GOLD, light, overlay);
                strut(pass, vc, p, 4.72F, -6.28F, -5.08F, 0.68F, -5.42F, -5.08F, 0.24F, 0.24F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -4.88F, -6.20F, -5.14F, 4.88F, -5.72F, -3.70F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                box(pass, vc, p, -4.84F, -5.42F, -5.02F, -4.02F, 0.55F, -3.50F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, 4.02F, -5.42F, -5.02F, 4.84F, 0.55F, -3.50F, EXO_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, -4.08F, -5.42F, -4.98F, -3.05F, 0.53F, -3.55F, 0.16F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxFront(pass, vc, p, 3.05F, -5.42F, -4.98F, 4.08F, 0.53F, -3.55F, 0.16F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -3.15F, -3.70F, -4.90F, -1.12F, 0.53F, -3.65F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, 1.12F, -3.70F, -4.90F, 3.15F, 0.53F, -3.65F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -1.24F, -1.05F, -4.94F, 1.24F, 0.57F, -3.65F, EXO_DARK, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, -2.55F, -0.35F, -5.04F, 2.55F, 0.25F, -4.65F, EXO_GOLD, Tile.GOLD, light, overlay);
                // Stepped dual-rail cybernetic micro-buses on forehead feeding ear-fins
                boxGlow(pass, vc, p, -0.26F, -9.54F, -4.60F, 0.26F, -9.36F, 4.25F, gRgb, gLight, overlay);
                if (highDetail) {
                    boxGlow(pass, vc, p, -0.10F, -9.58F, -4.40F, 0.10F, -9.46F, 4.05F, cRgb, gLight, overlay);
                }
                boxGlow(pass, vc, p, -4.18F, -9.14F, -4.35F, -3.62F, -8.84F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 3.62F, -9.14F, -4.35F, 4.18F, -8.84F, 4.35F, gRgb, gLight, overlay);
                clampedConduitFront(pass, vc, p, pts(-1.25F, -7.12F, -2.35F, -7.12F, -2.95F, -7.82F, -4.38F, -7.82F),
                        -5.02F, 0.15F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.40F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                clampedConduitFront(pass, vc, p, pts(1.25F, -7.12F, 2.35F, -7.12F, 2.95F, -7.82F, 4.38F, -7.82F),
                        -5.02F, 0.15F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.40F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                boxGlow(pass, vc, p, -4.90F, -7.48F, -4.05F, -4.64F, -6.96F, 1.95F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -7.48F, -4.05F, 4.90F, -6.96F, 1.95F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.92F, -3.28F, -4.75F, -4.64F, -2.84F, -0.40F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.64F, -3.28F, -4.75F, 4.92F, -2.84F, -0.40F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, -3.55F, -7.35F, 4.92F, 0.0F, -4.65F, 4.92F, 0.20F, 0.12F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 3.55F, -7.35F, 4.935F, 0.0F, -4.65F, 4.935F, 0.20F, 0.12F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -0.26F, -4.60F, 4.82F, 0.26F, -1.60F, 5.04F, aRgb, gLight, overlay);
                veinFrontBox(pass, vc, p, -3.16F, -5.48F, 3.16F, -3.66F, -5.02F, 0.56F, gRgb, cRgb, gLight, overlay, highDetail);
                veinFrontBox(pass, vc, p, -1.14F, -3.70F, 1.14F, -1.02F, -5.04F, 0.58F, gRgb, cRgb, gLight, overlay, highDetail);
                if (highDetail) {
                    boxTrans(pass, vc, p, -3.52F, -5.64F, -5.32F, 3.52F, -3.44F, -4.84F, gRgb, st.visionBoost() ? 145 : 112, overlay);
                }
                for (int side : SIDES) {
                    float bx = side * 4.76F;
                    box(pass, vc, p, bx - 0.38F, -6.70F, -1.60F, bx + 0.38F, -3.40F, 1.65F, EXO_GOLD, Tile.GOLD, light, overlay);
                    box(pass, vc, p, bx + side * 0.22F - 0.18F, -6.10F, -1.15F, bx + side * 0.22F + 0.18F, -4.10F, 1.20F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                    strut(pass, vc, p, bx, -5.65F, 0.55F, bx + side * 1.48F, -10.25F, 3.45F, 0.44F, 0.46F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                    strut(pass, vc, p, bx + side * 0.92F, -8.65F, 2.48F, bx + side * 1.62F, -10.65F, 3.72F, 0.32F, 0.48F, EXO_GOLD, Tile.GOLD, light, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.30F, -6.70F, 1.45F, bx + side * 1.02F, -8.85F, 2.75F, 0.22F, 0.56F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, bx + side * 0.94F, -8.60F, 2.60F, bx + side * 1.70F, -10.85F, 3.82F, 0.18F, 0.58F, aRgb, gLight, overlay);
                    strut(pass, vc, p, bx, -4.35F, 1.10F, bx + side * 0.85F, -6.85F, 3.65F, 0.24F, 0.34F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, -4.70F, -8.85F, -4.80F, 4.70F, -5.75F, 4.80F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, -4.75F, -5.75F, -4.45F, -3.95F, 0.52F, 4.80F, SING_DARK, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, 3.95F, -5.75F, -4.45F, 4.75F, 0.52F, 4.80F, SING_DARK, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, -4.70F, -5.75F, 3.85F, 4.70F, 0.54F, 4.85F, SING_DARK, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxTop(pass, vc, p, -3.58F, -9.26F, -4.42F, 3.58F, -8.65F, 4.32F, 0.45F, 0.40F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxTop(pass, vc, p, -2.18F, -9.52F, -3.98F, 2.18F, -9.14F, 3.88F, 0.32F, 0.30F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                box(pass, vc, p, -1.28F, -9.58F, -5.18F, 1.28F, 0.57F, -3.70F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, -0.78F, -9.68F, -5.26F, 0.78F, -6.10F, -4.85F, 0.16F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, -4.90F, -6.34F, -5.14F, -1.08F, -5.42F, -3.85F, 0.20F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, 1.08F, -6.34F, -5.14F, 4.90F, -5.42F, -3.85F, 0.20F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                box(pass, vc, p, -4.82F, -5.42F, -5.02F, -1.10F, 0.55F, -3.75F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, 1.10F, -5.42F, -5.02F, 4.82F, 0.55F, -3.75F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, -4.92F, -3.55F, -5.10F, -2.90F, -1.85F, -4.20F, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, 2.90F, -3.55F, -5.10F, 4.92F, -1.85F, -4.20F, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, -1.05F, -0.85F, -5.32F, 1.05F, 0.35F, -4.75F, 0.20F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                veinFrontBox(pass, vc, p, -4.02F, -5.24F, -1.32F, -3.92F, -5.20F, 0.52F, gRgb, cRgb, gLight, overlay, highDetail);
                veinFrontBox(pass, vc, p, 1.32F, -5.24F, 4.02F, -3.92F, -5.20F, 0.52F, gRgb, cRgb, gLight, overlay, highDetail);
                if (highDetail) {
                    boxTrans(pass, vc, p, -4.35F, -5.50F, -5.48F, -1.10F, -3.68F, -5.00F, gRgb, st.visionBoost() ? 150 : 120, overlay);
                    boxTrans(pass, vc, p, 1.10F, -5.50F, -5.48F, 4.35F, -3.68F, -5.00F, gRgb, st.visionBoost() ? 150 : 120, overlay);
                }
                // Tapered branching organic plasma arteries erupting from crown & eye-sockets
                veinFrontBox(pass, vc, p, -0.26F, -9.70F, 0.26F, -5.75F, -5.30F, 0.30F, gRgb, cRgb, gLight, overlay, highDetail);
                boxGlow(pass, vc, p, -0.30F, -9.64F, -5.02F, 0.30F, -9.28F, 4.55F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -3.92F, -9.10F, -4.55F, -3.44F, -8.78F, 4.35F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 3.44F, -9.10F, -4.55F, 3.92F, -8.78F, 4.35F, aRgb, gLight, overlay);
                for (int side : SIDES) {
                    plasmaArteryFront(pass, vc, p, pts(side * 0.24F, -7.85F, side * 1.45F, -7.35F, side * 2.55F, -7.65F, side * 3.85F, -6.58F),
                            -4.98F, 0.19F, 0.08F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.45F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side > 0 ? 1 : -1);
                    plasmaArteryFront(pass, vc, p, pts(side * 1.55F, -3.55F, side * 2.55F, -2.95F, side * 3.45F, -3.22F, side * 4.62F, -2.02F),
                            -5.14F, 0.20F, 0.08F, SING_EDGE, gRgb, aRgb, cRgb, time, 0.55F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, -side);
                    plasmaArteryFront(pass, vc, p, pts(side * 2.52F, -2.95F, side * 2.15F, -1.65F, side * 1.68F, -0.30F),
                            -5.16F, 0.15F, 0.07F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.65F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                }
                boxGlow(pass, vc, p, -4.94F, -7.82F, -4.15F, -4.60F, -7.28F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.60F, -7.82F, -4.15F, 4.94F, -7.28F, 4.35F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, -4.92F, -4.18F, -3.85F, -4.62F, -3.68F, 3.65F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, 4.62F, -4.18F, -3.85F, 4.92F, -3.68F, 3.65F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, -3.75F, -7.30F, 4.92F, 0.0F, -4.45F, 4.92F, 0.20F, 0.14F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 3.75F, -7.30F, 4.935F, 0.0F, -4.45F, 4.935F, 0.20F, 0.14F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, -2.65F, -5.40F, 4.95F, 0.0F, -2.60F, 4.95F, 0.16F, 0.12F, aRgb, gLight, overlay);
                strutGlow(pass, vc, p, 2.65F, -5.40F, 4.965F, 0.0F, -2.60F, 4.965F, 0.16F, 0.12F, aRgb, gLight, overlay);
                for (int side : SIDES) {
                    float bx = side * 4.15F;
                    bevelBoxTop(pass, vc, p, bx - 0.68F, -10.45F, -2.85F, bx + 0.68F, -8.50F, 3.55F, 0.18F, 0.26F, SING_EDGE, Tile.CRYSTAL, light, overlay);
                    bevelBoxTop(pass, vc, p, bx - 0.48F, -11.20F, -1.05F, bx + 0.48F, -10.35F, 3.15F, 0.14F, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                    bevelBoxTop(pass, vc, p, bx - 0.28F, -11.86F, 0.45F, bx + 0.28F, -11.08F, 2.85F, 0.10F, 0.22F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                    boxGlow(pass, vc, p, bx - 0.20F, -11.92F, 0.72F, bx + 0.20F, -9.85F, 2.95F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, bx - 0.26F, -10.62F, -2.96F, bx + 0.26F, -9.00F, -2.20F, aRgb, gLight, overlay);
                    strut(pass, vc, p, side * 4.75F, -5.85F, 0.55F, side * 5.65F, -8.55F, 2.95F, 0.30F, 0.36F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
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
        box(pass, vc, p, -4.45F, -0.40F, -2.48F, 4.45F, 10.00F, 2.48F, wrapCol, Tile.RIBBED, light, overlay);
        box(pass, vc, p, -4.28F, 9.95F, -2.28F, 4.28F, 12.28F, 2.28F, wrapCol, Tile.RIBBED, light, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, -4.48F, -0.20F, -3.22F, 4.48F, 4.95F, -2.25F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                bevelBoxTop(pass, vc, p, -3.48F, -0.58F, -3.18F, 3.48F, 0.38F, -2.18F, 0.35F, 0.24F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -1.15F, -0.48F, -3.32F, 1.15F, 0.42F, -2.90F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
                bevelBoxFront(pass, vc, p, -4.34F, 0.35F, -3.52F, -0.46F, 4.35F, -2.92F, 0.30F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                bevelBoxFront(pass, vc, p, 0.46F, 0.35F, -3.52F, 4.34F, 4.35F, -2.92F, 0.30F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -4.02F, 0.68F, -3.60F, -0.82F, 1.58F, -3.38F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, 0.82F, 0.68F, -3.60F, 4.02F, 1.58F, -3.38F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                for (int i = 0; i < 4; i++) {
                    float yTop = 4.98F + i * 1.22F;
                    float hw = 3.92F - i * 0.18F;
                    int col = (i % 2 == 0) ? NANO_TRIM : NANO_BODY;
                    bevelBoxFront(pass, vc, p, -hw, yTop, -2.98F, hw, yTop + 1.00F, -2.22F, 0.16F, col, Tile.CARBON_TECH, light, overlay);
                    box(pass, vc, p, -hw + 0.45F, yTop + 0.16F, -3.05F, hw - 0.45F, yTop + 0.44F, -2.86F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                }
                for (int side : SIDES) {
                    float sx = side * 4.50F;
                    box(pass, vc, p, sx - 0.08F, 2.20F, -1.85F, sx + 0.08F, 6.95F, 1.85F, NANO_TRIM, Tile.VENT_GRILLE, light, overlay);
                    boxGlow(pass, vc, p, sx + side * 0.06F - 0.05F, 3.30F, -1.45F, sx + side * 0.06F + 0.05F, 3.68F, 1.45F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx + side * 0.06F - 0.05F, 5.15F, -1.45F, sx + side * 0.06F + 0.05F, 5.52F, 1.45F, gRgb, gLight, overlay);
                }
                // === CLAMPED FIBER-OPTIC POWER BUS radiating from sternum distributor socket ===
                powerSocket(pass, vc, p, 0.0F, 2.35F, -3.52F, 0.42F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                for (int side : SIDES) {
                    // Upper bus: sternum -> pectoral clamp -> shoulder socket
                    clampedConduitFront(pass, vc, p, pts(side * 0.55F, 2.35F, side * 1.65F, 2.35F, side * 2.55F, 1.75F, side * 4.05F, 1.75F),
                            -3.60F, 0.17F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.10F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                    powerSocket(pass, vc, p, side * 4.05F, 1.75F, -3.60F, 0.24F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                    // Lower bus: sternum -> stepped rib conduit -> abdomen -> waist/hip socket
                    clampedConduitFront(pass, vc, p, pts(side * 0.45F, 2.75F, side * 1.35F, 3.85F, side * 3.15F, 4.95F, side * 1.85F, 6.45F, side * 1.85F, 9.65F),
                            -3.16F, 0.16F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.25F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                    powerSocket(pass, vc, p, side * 1.85F, 6.45F, -3.18F, 0.22F, NANO_LIGHT, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                }
                // Collar feed line
                clampedConduitFront(pass, vc, p, pts(0.0F, 1.85F, 0.0F, 0.25F),
                        -3.56F, 0.13F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.05F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                // Chamfered 5-louver battery backpack
                bevelBoxBack(pass, vc, p, -3.52F, 0.30F, 2.35F, 3.52F, 9.35F, 4.62F, 0.32F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, -2.95F, -0.35F, 2.85F, -1.45F, 0.45F, 4.20F, NANO_EDGE, Tile.VENT_GRILLE, light, overlay);
                box(pass, vc, p, 1.45F, -0.35F, 2.85F, 2.95F, 0.45F, 4.20F, NANO_EDGE, Tile.VENT_GRILLE, light, overlay);
                for (int side : SIDES) {
                    float cx = side * 3.85F;
                    box(pass, vc, p, cx - 0.52F, 1.15F, 2.75F, cx + 0.52F, 8.45F, 4.25F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                    box(pass, vc, p, cx - 0.58F, 1.10F, 2.68F, cx + 0.58F, 1.75F, 4.32F, NANO_EDGE, Tile.CLEAN, light, overlay);
                    box(pass, vc, p, cx - 0.58F, 7.85F, 2.68F, cx + 0.58F, 8.50F, 4.32F, NANO_EDGE, Tile.CLEAN, light, overlay);
                    boxGlow(pass, vc, p, cx - 0.22F, 4.20F, 4.18F, cx + 0.22F, 5.25F, 4.42F, gRgb, gLight, overlay);
                }
                for (int i = 0; i < 5; i++) {
                    float ry = 0.85F + i * 1.68F;
                    box(pass, vc, p, -3.08F, ry, 4.50F, 3.08F, ry + 0.72F, 5.08F, NANO_DARK, Tile.VENT_GRILLE, light, overlay);
                    box(pass, vc, p, -2.75F, ry + 0.14F, 5.00F, 2.75F, ry + 0.34F, 5.16F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                }
                float filledH = Math.max(0.55F, 7.15F * st.chargeRatio());
                boxGlow(pass, vc, p, -0.82F, 8.45F - filledH, 4.62F, 0.82F, 8.45F, 5.18F, gRgb, gLight, overlay);
                if (highDetail) {
                    boxGlow(pass, vc, p, -0.34F, 8.35F - filledH, 5.12F, 0.34F, 8.35F, 5.26F, cRgb, gLight, overlay);
                    boxTrans(pass, vc, p, -1.25F, 8.20F - filledH, 4.94F, 1.25F, 8.65F, 5.42F, gRgb, 95, overlay);
                }
            }
            case QUANTUM -> {
                box(pass, vc, p, -4.48F, -0.25F, -3.28F, 4.48F, 6.50F, -2.20F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.02F, 6.50F, -2.94F, 4.02F, 9.95F, -2.20F, Q_MID, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxTop(pass, vc, p, -3.95F, -0.58F, -3.48F, 3.95F, 0.42F, -2.25F, 0.30F, 0.22F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -3.65F, -0.66F, -3.52F, 3.65F, -0.28F, -3.05F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                box(pass, vc, p, -4.46F, 0.55F, -3.56F, -1.72F, 1.15F, -2.95F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, 1.72F, 0.55F, -3.56F, 4.46F, 1.15F, -2.95F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, -4.35F, 1.12F, -3.64F, -1.65F, 4.65F, -2.95F, 0.30F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxFront(pass, vc, p, 1.65F, 1.12F, -3.64F, 4.35F, 4.65F, -2.95F, 0.30F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.05F, 1.45F, -3.70F, -1.98F, 3.15F, -3.50F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, 1.98F, 1.45F, -3.70F, 4.05F, 3.15F, -3.50F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                strut(pass, vc, p, -4.25F, 4.55F, -3.66F, -1.05F, 5.95F, -3.66F, 0.28F, 0.16F, Q_GOLD, Tile.GOLD, light, overlay);
                strut(pass, vc, p, 4.25F, 4.55F, -3.66F, 1.05F, 5.95F, -3.66F, 0.28F, 0.16F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, -2.35F, 6.18F, -3.16F, 2.35F, 7.62F, -2.75F, 0.18F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxFront(pass, vc, p, -2.05F, 7.82F, -3.14F, 2.05F, 9.65F, -2.75F, 0.18F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -4.18F, 7.75F, -3.10F, -2.18F, 9.65F, -2.72F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, 2.18F, 7.75F, -3.10F, 4.18F, 9.65F, -2.72F, Q_GOLD, Tile.GOLD, light, overlay);
                // === GOLD-BRACKETED BRANCHED PLASMA CONDUITS & TURQUOISE MICRO-CAPACITORS ===
                for (int side : SIDES) {
                    // Upper rail feeding shoulder wing-fins
                    clampedConduitFront(pass, vc, p, pts(side * 1.48F, 2.55F, side * 2.55F, 1.80F, side * 3.98F, 1.80F),
                            -3.74F, 0.16F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.12F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                    powerSocket(pass, vc, p, side * 3.92F, 1.80F, -3.76F, 0.25F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                    // Lower rail feeding rib capacitor & waist core
                    clampedConduitFront(pass, vc, p, pts(side * 1.38F, 4.15F, side * 2.75F, 4.55F, side * 2.10F, 6.25F, side * 1.35F, 9.40F),
                            -3.22F, 0.15F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.28F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                    powerSocket(pass, vc, p, side * 2.72F, 4.55F, -3.74F, 0.22F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                }
                // Multi-ringed octagonal turbine chest reactor
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.30F, -3.70F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.72F, 0.24F, 0.22F, 12, Q_GOLD_D, light, overlay, false, 0);
                    drawRing(pass, vc, cp, 1.52F, 0.34F, 0.28F, 12, Q_GOLD, light, overlay, false, 0);
                    for (int i = 0; i < 4; i++) {
                        double a = i * (Math.PI * 0.5D) + Math.PI * 0.25D;
                        float rx = (float) Math.cos(a) * 1.68F;
                        float ry = (float) Math.sin(a) * 1.68F;
                        box(pass, vc, cp, rx - 0.18F, ry - 0.18F, -0.32F, rx + 0.18F, ry + 0.18F, 0.02F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                    }
                    drawRing(pass, vc, cp, 1.08F, 0.24F, 0.24F, 16, gRgb, gLight, overlay, true, 0);
                    if (highDetail) {
                        ps.pushPose();
                        try {
                            ps.mulPose(Axis.ZP.rotationDegrees((float) ((time * 42.0D) % 360.0D)));
                            PoseStack.Pose tp = ps.last();
                            for (int i = 0; i < 4; i++) {
                                double a = i * (Math.PI * 0.5D);
                                strutGlow(pass, vc, tp, 0.0F, 0.0F, -0.18F, (float) Math.cos(a) * 1.05F, (float) Math.sin(a) * 1.05F, -0.18F, 0.12F, 0.12F, cRgb, gLight, overlay);
                            }
                        } finally {
                            ps.popPose();
                        }
                    }
                    boxGlow(pass, vc, cp, -0.58F, -0.58F, -0.22F, 0.58F, 0.58F, 0.22F, cRgb, gLight, overlay);
                    if (highDetail) {
                        drawRing(pass, vc, cp, 1.32F, 0.58F, 0.36F, 16, gRgb, 100, overlay, false, 100);
                    }
                } finally {
                    ps.popPose();
                }
                bevelBoxBack(pass, vc, p, -4.42F, 0.15F, 2.25F, 4.42F, 9.55F, 3.28F, 0.28F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, -1.85F, 0.25F, 3.05F, 1.85F, 9.65F, 3.98F, Q_GOLD, Tile.GOLD, light, overlay);
                for (int side : SIDES) {
                    box(pass, vc, p, side * 2.55F - 0.42F, 1.05F, 3.18F, side * 2.55F + 0.42F, 8.95F, 3.72F, Q_DARK, Tile.VENT_GRILLE, light, overlay);
                    box(pass, vc, p, side * 2.55F - 0.50F, 1.05F, 3.14F, side * 2.55F + 0.50F, 1.75F, 3.80F, Q_GOLD_L, Tile.GOLD, light, overlay);
                    box(pass, vc, p, side * 2.55F - 0.50F, 8.25F, 3.14F, side * 2.55F + 0.50F, 8.95F, 3.80F, Q_GOLD_L, Tile.GOLD, light, overlay);
                    strut(pass, vc, p, side * 3.70F, 0.52F, 3.55F, side * 0.95F, 2.30F, 4.72F, 0.28F, 0.22F, Q_GOLD_D, Tile.GOLD, light, overlay);
                    strutGlow(pass, vc, p, side * 3.58F, 0.52F, 3.82F, side * 0.85F, 2.30F, 4.98F, 0.19F, 0.18F, gRgb, gLight, overlay);
                }
                // Arched 7-cell energy spine with traveling energy surge bead
                float prevY = 0.20F, prevZ = 5.15F;
                for (int i = 0; i < 7; i++) {
                    float t = i / 6.0F;
                    float sy = 0.20F + t * 8.90F;
                    float archZ = 5.15F - t * 0.95F + (float) Math.sin(t * Math.PI) * 1.72F;
                    int segCol = pulseColor(gRgb, cRgb, time, t * 0.9F, st.airborne(), st.fullBright());
                    if (i > 0) {
                        strutGlow(pass, vc, p, 0.0F, prevY, prevZ, 0.0F, sy, archZ, 0.36F, 0.28F, segCol, gLight, overlay);
                        strutGlow(pass, vc, p, 0.0F, prevY, prevZ + 0.18F, 0.0F, sy, archZ + 0.18F, 0.12F, 0.14F, cRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, p, 0.0F, prevY, prevZ, 0.0F, sy, archZ, 0.68F, 0.48F, gRgb, 105, overlay);
                        }
                    }
                    box(pass, vc, p, -1.16F, sy - 0.46F, archZ - 0.48F, 1.16F, sy + 0.46F, archZ + 0.34F, i % 2 == 0 ? Q_GOLD : Q_HIGH, i % 2 == 0 ? Tile.GOLD : Tile.TITANIUM_PANEL, light, overlay);
                    if (i % 2 == 0) {
                        box(pass, vc, p, -1.95F, sy - 0.18F, archZ - 0.26F, 1.95F, sy + 0.18F, archZ + 0.08F, Q_GOLD_L, Tile.GOLD, light, overlay);
                    }
                    boxGlow(pass, vc, p, -0.68F, sy - 0.28F, archZ + 0.16F, 0.68F, sy + 0.28F, archZ + 0.68F, segCol, gLight, overlay);
                    boxGlow(pass, vc, p, -0.34F, sy - 0.16F, archZ + 0.58F, 0.34F, sy + 0.16F, archZ + 0.78F, cRgb, gLight, overlay);
                    prevY = sy;
                    prevZ = archZ;
                }
                if (highDetail && st.fullBright()) {
                    float bt = (float) ((time * (st.airborne() ? 1.15D : 0.65D)) % 1.0D);
                    float by = 0.20F + bt * 8.90F;
                    float bz = 5.15F - bt * 0.95F + (float) Math.sin(bt * Math.PI) * 1.72F + 0.66F;
                    boxGlow(pass, vc, p, -0.44F, by - 0.34F, bz - 0.18F, 0.44F, by + 0.34F, bz + 0.18F, cRgb, gLight, overlay);
                }
            }
            case EXO -> {
                box(pass, vc, p, -4.48F, -0.25F, -3.32F, 4.48F, 6.75F, -2.20F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -4.08F, 6.75F, -2.95F, 4.08F, 9.95F, -2.20F, EXO_DARK, Tile.RIBBED, light, overlay);
                bevelBoxTop(pass, vc, p, -3.95F, -0.56F, -3.50F, 3.95F, 0.38F, -2.28F, 0.30F, 0.22F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -3.65F, -0.64F, -3.54F, 3.65F, -0.28F, -3.12F, EXO_GOLD_L, Tile.CLEAN, light, overlay);
                bevelBoxFront(pass, vc, p, -4.36F, 0.88F, -3.58F, -1.65F, 4.75F, -2.98F, 0.28F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxFront(pass, vc, p, 1.65F, 0.88F, -3.58F, 4.36F, 4.75F, -2.98F, 0.28F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -4.10F, 1.25F, -3.64F, -1.95F, 2.35F, -3.44F, EXO_EDGE, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, 1.95F, 1.25F, -3.64F, 4.10F, 2.35F, -3.44F, EXO_EDGE, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -4.48F, 0.55F, -3.62F, -1.85F, 0.96F, -3.10F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, 1.85F, 0.55F, -3.62F, 4.48F, 0.96F, -3.10F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, -4.52F, 4.66F, -3.58F, -1.78F, 5.04F, -2.85F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                box(pass, vc, p, 1.78F, 4.66F, -3.58F, 4.52F, 5.04F, -2.85F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                strut(pass, vc, p, -4.28F, 8.05F, -3.04F, 0.0F, 9.85F, -3.04F, 0.24F, 0.16F, EXO_GOLD, Tile.GOLD, light, overlay);
                strut(pass, vc, p, 4.28F, 8.05F, -3.04F, 0.0F, 9.85F, -3.04F, 0.24F, 0.16F, EXO_GOLD, Tile.GOLD, light, overlay);
                // === EXO MULTI-RAIL CYBERNETIC CIRCUIT BUSES (trunk + parallel cyan trace + gold clamps + beads) ===
                for (int side : SIDES) {
                    // Upper radial dual-rail bus: hex reactor -> gold splitter -> shoulder socket
                    clampedConduitFront(pass, vc, p, pts(side * 1.55F, 2.75F, side * 2.55F, 2.15F, side * 3.15F, 1.55F, side * 4.10F, 1.55F),
                            -3.68F, 0.18F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.10F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                    powerSocket(pass, vc, p, side * 4.02F, 1.55F, -3.70F, 0.28F, EXO_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                    // Lower stepped dual-rail bus: hex reactor -> gold splitter -> side rib -> ab bridge -> waist core
                    clampedConduitFront(pass, vc, p, pts(side * 1.40F, 4.45F, side * 2.85F, 5.25F, side * 3.05F, 6.10F, side * 1.62F, 7.18F, side * 1.62F, 9.68F),
                            -3.22F, 0.17F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.24F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                    powerSocket(pass, vc, p, side * 1.62F, 7.18F, -3.26F, 0.25F, EXO_GOLD, Tile.GOLD, aRgb, cRgb, light, gLight, overlay, highDetail);
                    float sx = side * 4.54F;
                    box(pass, vc, p, sx - 0.08F, 2.15F, -2.05F, sx + 0.08F, 7.25F, 2.05F, EXO_LIGHT, Tile.VENT_GRILLE, light, overlay);
                    boxGlow(pass, vc, p, sx + side * 0.06F - 0.06F, 3.05F, -2.10F, sx + side * 0.06F + 0.06F, 3.55F, 2.10F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx + side * 0.06F - 0.06F, 6.05F, -2.05F, sx + side * 0.06F + 0.06F, 6.50F, 2.05F, aRgb, gLight, overlay);
                }
                clampedConduitFront(pass, vc, p, pts(-1.62F, 6.90F, 1.62F, 6.90F),
                        -3.22F, 0.15F, EXO_GOLD, Tile.GOLD, aRgb, gRgb, cRgb, time, 0.35F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                // Silky 18-segment hexagonal gold-bezel & counter-rotating violet reactor core
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.45F, -3.70F);
                    PoseStack.Pose cp = ps.last();
                    drawRing(pass, vc, cp, 1.82F, 0.22F, 0.22F, 6, EXO_GOLD_D, light, overlay, false, 0);
                    drawRing(pass, vc, cp, 1.60F, 0.40F, 0.30F, 6, EXO_GOLD, light, overlay, false, 0);
                    for (int i = 0; i < 6; i++) {
                        double a = i * (2.0D * Math.PI / 6.0D);
                        float rx = (float) Math.cos(a) * 1.78F;
                        float ry = (float) Math.sin(a) * 1.78F;
                        box(pass, vc, cp, rx - 0.14F, ry - 0.14F, -0.34F, rx + 0.14F, ry + 0.14F, 0.02F, EXO_GOLD_L, Tile.CLEAN, light, overlay);
                    }
                    float rot = (float) ((time * (st.airborne() ? 140.0D : 48.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 1.12F, 0.26F, 0.26F, 18, gRgb, gLight, overlay, true, 0);
                    drawRing(pass, vc, rp, 1.96F, 0.11F, 0.18F, 18, aRgb, gLight, overlay, true, 0);
                    boxGlow(pass, vc, rp, -0.60F, -0.60F, -0.22F, 0.60F, 0.60F, 0.22F, cRgb, gLight, overlay);
                    if (highDetail) {
                        drawRing(pass, vc, rp, 1.50F, 0.62F, 0.38F, 18, gRgb, 108, overlay, false, 108);
                    }
                } finally {
                    ps.popPose();
                }
                bevelBoxBack(pass, vc, p, -3.42F, 0.40F, 2.30F, 3.42F, 9.05F, 3.74F, 0.28F, EXO_DARK, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxBack(pass, vc, p, -2.95F, 0.85F, 3.50F, 2.95F, 8.35F, 4.06F, 0.24F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, -1.85F, 1.08F, 3.55F, 1.85F, 7.85F, 4.28F, EXO_GOLD, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, -0.88F, 1.78F, 4.10F, 0.88F, 7.10F, 4.52F, gRgb, gLight, overlay);
                if (highDetail) {
                    boxGlow(pass, vc, p, -0.36F, 2.15F, 4.46F, 0.36F, 6.72F, 4.60F, cRgb, gLight, overlay);
                }
                for (int side : SIDES) {
                    box(pass, vc, p, side * 2.10F - 0.55F, 7.80F, 3.25F, side * 2.10F + 0.55F, 9.40F, 4.18F, EXO_EDGE, Tile.VENT_GRILLE, light, overlay);
                    boxGlow(pass, vc, p, side * 2.10F - 0.35F, 9.32F, 3.45F, side * 2.10F + 0.35F, 9.60F, 4.02F, aRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 3.15F, 1.25F, 3.96F, side * 1.95F, 3.45F, 3.96F, 0.21F, 0.08F, gRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 3.05F, 6.95F, 3.96F, side * 1.95F, 5.05F, 3.96F, 0.19F, 0.08F, aRgb, gLight, overlay);
                    strutGlow(pass, vc, p, side * 2.75F, 0.20F, 4.25F, side * 3.95F, 2.55F, 4.35F, 0.11F, 0.12F, aRgb, gLight, overlay);
                }
                float spread = st.airborne() ? 10.0F : 0.0F;
                float bob = (float) Math.sin(time * 2.6D) * (st.airborne() ? 2.2F : 0.8F);
                for (int side : SIDES) {
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.25F, 1.35F, 3.90F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-20.0F - spread * 0.30F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (9.0F + spread * 0.40F + bob)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 6.40F, -13.60F, 0.0F, 0.96F, 0.36F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                        strut(pass, vc, wp, side * 0.80F, -1.70F, 0.0F, side * 4.40F, -9.35F, 0.0F, 0.72F, 0.41F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                        strut(pass, vc, wp, side * 4.55F, -9.65F, 0.0F, side * 7.05F, -14.95F, 0.0F, 0.74F, 0.38F, EXO_GOLD, Tile.GOLD, light, overlay);
                        strut(pass, vc, wp, side * 6.10F, -12.95F, 0.0F, side * 7.25F, -15.35F, 0.0F, 0.48F, 0.41F, EXO_GOLD_L, Tile.CLEAN, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.50F, -1.05F, 0.0F, side * 4.75F, -10.10F, 0.0F, 0.34F, 0.47F, gRgb, gLight, overlay);
                        strutGlow(pass, vc, wp, side * 4.55F, -9.65F, 0.0F, side * 7.38F, -15.60F, 0.0F, 0.30F, 0.49F, aRgb, gLight, overlay);
                        if (highDetail) {
                            strutGlow(pass, vc, wp, side * 0.95F, -2.02F, 0.0F, side * 7.10F, -15.05F, 0.0F, 0.13F, 0.52F, cRgb, gLight, overlay);
                            strutTrans(pass, vc, wp, side * 0.70F, -1.45F, 0.0F, side * 7.65F, -16.10F, 0.0F, 0.94F, 0.60F, gRgb, st.airborne() ? 140 : 95, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.55F, 3.10F, 3.96F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-24.0F - spread * 0.35F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (26.0F + spread * 0.55F + bob * 0.6F)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 5.80F, -7.80F, 0.0F, 0.68F, 0.30F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                        strut(pass, vc, wp, side * 4.25F, -5.70F, 0.0F, side * 6.05F, -8.12F, 0.0F, 0.52F, 0.33F, EXO_GOLD, Tile.GOLD, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.55F, -0.74F, 0.0F, side * 6.35F, -8.50F, 0.0F, 0.28F, 0.41F, gRgb, gLight, overlay);
                        strutGlow(pass, vc, wp, side * 4.10F, -5.50F, 0.0F, side * 6.68F, -8.92F, 0.0F, 0.24F, 0.43F, aRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.65F, -0.85F, 0.0F, side * 6.85F, -9.15F, 0.0F, 0.70F, 0.50F, aRgb, st.airborne() ? 125 : 80, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                    ps.pushPose();
                    try {
                        ps.translate(side * 2.15F, 5.25F, 3.72F);
                        ps.mulPose(Axis.YP.rotationDegrees(side * (-18.0F - spread * 0.3F)));
                        ps.mulPose(Axis.ZP.rotationDegrees(side * (-22.0F - spread * 0.5F - bob * 0.5F)));
                        PoseStack.Pose wp = ps.last();
                        strut(pass, vc, wp, 0.0F, 0.0F, 0.0F, side * 5.80F, 8.60F, 0.0F, 0.72F, 0.32F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                        strut(pass, vc, wp, side * 4.00F, 5.95F, 0.0F, side * 6.00F, 8.90F, 0.0F, 0.52F, 0.35F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                        strutGlow(pass, vc, wp, side * 0.55F, 0.80F, 0.0F, side * 6.38F, 9.45F, 0.0F, 0.28F, 0.42F, gRgb, gLight, overlay);
                        if (highDetail) {
                            strutTrans(pass, vc, wp, side * 0.65F, 0.95F, 0.0F, side * 6.65F, 9.85F, 0.0F, 0.72F, 0.52F, gRgb, st.airborne() ? 130 : 85, overlay);
                        }
                    } finally {
                        ps.popPose();
                    }
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, -4.48F, -0.25F, -3.34F, 4.48F, 6.95F, -2.20F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, -4.08F, 6.95F, -2.95F, 4.08F, 9.95F, -2.20F, SING_DARK, Tile.RIBBED, light, overlay);
                bevelBoxFront(pass, vc, p, -4.42F, 0.15F, -3.64F, -2.18F, 4.95F, -2.92F, 0.28F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, 2.18F, 0.15F, -3.64F, 4.42F, 4.95F, -2.92F, 0.28F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxTop(pass, vc, p, -4.58F, -0.68F, -3.58F, -2.62F, 0.65F, -2.30F, 0.24F, 0.24F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxTop(pass, vc, p, 2.62F, -0.68F, -3.58F, 4.58F, 0.65F, -2.30F, 0.24F, 0.24F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxTop(pass, vc, p, -4.35F, -1.08F, -3.35F, -3.25F, -0.58F, -2.60F, 0.18F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxTop(pass, vc, p, 3.25F, -1.08F, -3.35F, 4.35F, -0.58F, -2.60F, 0.18F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, -4.18F, 1.35F, -3.74F, -2.55F, 2.35F, -3.48F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, 2.55F, 1.35F, -3.74F, 4.18F, 2.35F, -3.48F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxFront(pass, vc, p, -3.92F, 5.18F, -3.38F, -1.72F, 6.72F, -2.75F, 0.22F, SING_BEVEL, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, 1.72F, 5.18F, -3.38F, 3.92F, 6.72F, -2.75F, 0.22F, SING_BEVEL, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, -3.35F, 7.05F, -3.14F, 3.35F, 8.20F, -2.65F, 0.18F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxFront(pass, vc, p, -2.95F, 8.38F, -3.10F, 2.95F, 9.65F, -2.65F, 0.18F, SING_BEVEL, Tile.OBSIDIAN_CRACK, light, overlay);
                // === TAPERED BRANCHING ORGANIC VOID-PLASMA ARTERIES erupting from black-hole core ===
                for (int side : SIDES) {
                    // Main upper artery -> floating 3-shard shoulder crystals & collar spikes
                    plasmaArteryFront(pass, vc, p, pts(side * 1.85F, 2.58F, side * 2.75F, 1.95F, side * 3.45F, 1.25F, side * 4.42F, 0.35F),
                            -3.74F, 0.25F, 0.09F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.12F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                    // Side rib crack artery
                    plasmaArteryFront(pass, vc, p, pts(side * 2.15F, 4.18F, side * 3.05F, 4.00F, side * 3.72F, 3.55F, side * 4.40F, 3.62F),
                            -3.72F, 0.21F, 0.08F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.22F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, -side);
                    // Lower abdominal branching artery feeding waist void-core & tassets
                    plasmaArteryFront(pass, vc, p, pts(side * 1.65F, 5.85F, side * 2.18F, 6.65F, side * 1.20F, 7.72F, side * 2.38F, 9.72F),
                            -3.22F, 0.23F, 0.08F, SING_EDGE, gRgb, aRgb, cRgb, time, 0.34F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                    float sx = side * 4.56F;
                    boxGlow(pass, vc, p, sx - 0.08F, 1.80F, -2.05F, sx + 0.08F, 2.30F, 2.15F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx - 0.08F, 5.10F, -2.10F, sx + 0.08F, 5.58F, 2.10F, aRgb, gLight, overlay);
                    boxGlow(pass, vc, p, sx - 0.08F, 7.90F, -1.85F, sx + 0.08F, 8.35F, 1.85F, gRgb, gLight, overlay);
                }
                plasmaArteryFront(pass, vc, p, pts(0.0F, 6.08F, -0.22F, 7.35F, 0.18F, 8.55F, 0.0F, 9.80F),
                        -3.24F, 0.22F, 0.09F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.28F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, 1);
                // SILKY 24-SEGMENT BLACK-HOLE CHEST REACTOR
                ps.pushPose();
                try {
                    ps.translate(0.0F, 3.85F, -3.76F);
                    float rot = (float) ((time * (st.airborne() ? 98.0D : 34.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose rp = ps.last();
                    drawRing(pass, vc, rp, 2.30F, 0.34F, 0.32F, 24, SING_EDGE, light, overlay, false, 0);
                    for (int i = 0; i < 16; i += 2) {
                        double a = i * (2.0D * Math.PI / 16.0D);
                        float tx = (float) Math.cos(a) * 2.72F;
                        float ty = (float) Math.sin(a) * 2.72F;
                        box(pass, vc, rp, tx - 0.28F, ty - 0.28F, -0.22F, tx + 0.28F, ty + 0.28F, 0.20F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                        boxGlow(pass, vc, rp, tx - 0.20F, ty - 0.20F, -0.28F, tx + 0.20F, ty + 0.20F, 0.24F, gRgb, gLight, overlay);
                    }
                    drawRing(pass, vc, rp, 1.94F, 0.28F, 0.30F, 24, gRgb, gLight, overlay, true, 0);
                    ps.pushPose();
                    try {
                        ps.mulPose(Axis.ZP.rotationDegrees(-rot * 2.2F));
                        PoseStack.Pose ip = ps.last();
                        drawRing(pass, vc, ip, 1.54F, 0.22F, 0.34F, 24, cRgb, gLight, overlay, true, 0);
                        if (highDetail) {
                            for (int i = 0; i < 8; i++) {
                                double a = i * (2.0D * Math.PI / 8.0D);
                                float sx = (float) Math.cos(a) * 2.08F;
                                float sy = (float) Math.sin(a) * 2.08F;
                                boxGlow(pass, vc, ip, sx - 0.14F, sy - 0.14F, -0.34F, sx + 0.14F, sy + 0.14F, 0.20F, cRgb, gLight, overlay);
                            }
                        }
                    } finally {
                        ps.popPose();
                    }
                    box(pass, vc, rp, -0.90F, -0.90F, -0.26F, 0.90F, 0.90F, 0.26F, SING_HORIZON, Tile.CLEAN, LightTexture.FULL_BRIGHT, overlay);
                    ps.pushPose();
                    try {
                        ps.mulPose(Axis.ZP.rotationDegrees(45.0F));
                        box(pass, vc, ps.last(), -0.90F, -0.90F, -0.25F, 0.90F, 0.90F, 0.25F, SING_HORIZON, Tile.CLEAN, LightTexture.FULL_BRIGHT, overlay);
                    } finally {
                        ps.popPose();
                    }
                    if (highDetail) {
                        drawRing(pass, vc, rp, 2.40F, 0.72F, 0.44F, 24, gRgb, 140, overlay, false, 140);
                    }
                } finally {
                    ps.popPose();
                }
                // 8 LIVE FORKED PLASMA LIGHTNING BOLTS
                if (pass == Pass.GLOW && highDetail && st.fullBright()) {
                    ps.pushPose();
                    try {
                        ps.translate(0.0F, 3.85F, -3.92F);
                        PoseStack.Pose ap = ps.last();
                        for (int i = 0; i < SING_BOLT_ANGLES.length; i++) {
                            double step = Math.floor(time * 13.0D + i * 2.9D);
                            double a0 = SING_BOLT_ANGLES[i] + Math.sin(step * 1.7D + st.entityId()) * 0.22D;
                            double aMid = a0 + Math.cos(step * 2.3D) * 0.26D;
                            double a1 = a0 + Math.sin(step * 3.1D) * 0.20D;
                            float r0 = 1.95F;
                            float rMid = 3.55F + (float) Math.sin(step * 2.7D) * 0.40F;
                            float r1 = 5.15F + (float) Math.cos(step * 1.9D) * 0.34F;
                            float x0 = (float) Math.cos(a0) * r0, y0 = (float) Math.sin(a0) * r0;
                            float xm = (float) Math.cos(aMid) * rMid, ym = (float) Math.sin(aMid) * rMid;
                            float x1 = (float) Math.cos(a1) * r1, y1 = (float) Math.sin(a1) * r1;
                            strutGlow(pass, vc, ap, x0, y0, 0.0F, xm, ym, 0.0F, 0.16F, 0.13F, cRgb, gLight, overlay);
                            strutGlow(pass, vc, ap, xm, ym, 0.0F, x1, y1, 0.0F, 0.14F, 0.13F, gRgb, gLight, overlay);
                            if (i % 2 == 0) {
                                double aFork = aMid + ((i % 4 == 0) ? 0.55D : -0.55D);
                                float xf = xm + (float) Math.cos(aFork) * 1.55F;
                                float yf = ym + (float) Math.sin(aFork) * 1.55F;
                                strutGlow(pass, vc, ap, xm, ym, 0.0F, xf, yf, 0.0F, 0.10F, 0.10F, aRgb, gLight, overlay);
                            }
                        }
                    } finally {
                        ps.popPose();
                    }
                }
                bevelBoxBack(pass, vc, p, -3.32F, 0.55F, 2.30F, 3.32F, 8.55F, 3.70F, 0.28F, SING_DARK, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxBack(pass, vc, p, -2.20F, 1.25F, 3.45F, 2.20F, 7.75F, 4.20F, 0.22F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, -1.35F, 1.80F, 4.05F, 1.35F, 7.15F, 4.44F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                strutGlow(pass, vc, p, -2.90F, 1.15F, 4.50F, 2.90F, 7.95F, 4.50F, 0.21F, 0.08F, gRgb, gLight, overlay);
                strutGlow(pass, vc, p, 2.90F, 1.15F, 4.515F, -2.90F, 7.95F, 4.515F, 0.21F, 0.08F, aRgb, gLight, overlay);
                for (int side : SIDES) {
                    strutGlow(pass, vc, p, side * 1.95F, 2.40F, 4.30F, side * 5.20F, -0.50F, 5.55F, 0.16F, 0.14F, gRgb, gLight, overlay);
                }
                // ULTRA-SMOOTH 32-SEGMENT HIGH BACK GRAVITY HALO + 6 chamfered CRYSTAL rune-shards
                ps.pushPose();
                try {
                    ps.translate(0.0F, -1.90F, 5.65F);
                    float haloScale = st.airborne() ? 1.06F : 1.00F;
                    ps.scale(haloScale, haloScale, 1.0F);
                    float rot = (float) ((-time * (st.airborne() ? 105.0D : 38.0D)) % 360.0D);
                    ps.mulPose(Axis.ZP.rotationDegrees(rot));
                    PoseStack.Pose hp = ps.last();
                    drawRing(pass, vc, hp, 9.38F, 0.34F, 0.26F, 32, SING_EDGE, light, overlay, false, 0);
                    drawRing(pass, vc, hp, 8.95F, 0.34F, 0.30F, 32, gRgb, gLight, overlay, true, 0);
                    drawRing(pass, vc, hp, 8.58F, 0.16F, 0.34F, 32, cRgb, gLight, overlay, true, 0);
                    if (highDetail) {
                        drawRing(pass, vc, hp, 9.00F, 1.32F, 0.48F, 32, gRgb, st.airborne() ? 150 : 115, overlay, false, st.airborne() ? 150 : 115);
                        for (int i = 0; i < 8; i++) {
                            double a = i * (2.0D * Math.PI / 8.0D);
                            float sx = (float) Math.cos(a) * 9.05F;
                            float sy = (float) Math.sin(a) * 9.05F;
                            boxGlow(pass, vc, hp, sx - 0.30F, sy - 0.30F, -0.34F, sx + 0.30F, sy + 0.30F, 0.34F, cRgb, gLight, overlay);
                        }
                    }
                    ps.pushPose();
                    try {
                        ps.mulPose(Axis.ZP.rotationDegrees(-rot * 1.65F));
                        for (int i = 0; i < 6; i++) {
                            double a = i * (2.0D * Math.PI / 6.0D);
                            ps.pushPose();
                            try {
                                ps.translate((float) Math.cos(a) * 9.52F, (float) Math.sin(a) * 9.52F, 0.0F);
                                ps.mulPose(Axis.ZP.rotation((float) a));
                                PoseStack.Pose sp = ps.last();
                                bevelBoxFront(pass, vc, sp, -0.64F, -0.40F, -0.34F, 0.64F, 0.40F, 0.34F, 0.16F, SING_EDGE, Tile.CRYSTAL, light, overlay);
                                box(pass, vc, sp, -0.44F, -0.22F, -0.40F, 0.44F, 0.22F, 0.40F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                                boxGlow(pass, vc, sp, -0.78F, -0.14F, -0.24F, 0.78F, 0.14F, 0.24F, gRgb, gLight, overlay);
                            } finally {
                                ps.popPose();
                            }
                        }
                    } finally {
                        ps.popPose();
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
    }

    // ==================== ARMS (Steve/Alex slim-aware, clamped conduits & organic arteries) ====================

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
        float innerX = right ? 1.26F : -1.26F;
        float outerX = side * (slim ? 2.28F : 3.28F);
        box(pass, vc, p, Math.min(innerX, outerX), y0, -2.28F, Math.max(innerX, outerX), y1, 2.28F,
                sleeveCol, Tile.RIBBED, light, overlay);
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
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.55F : 3.55F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float x0p = x0 - (right ? 0.16F : 0.05F);
        float x1p = x1 + (right ? 0.05F : 0.16F);
        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.22F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.22F);
        float midX = (x0 + x1) * 0.5F;
        float bx0 = Math.min(innerX, side * (slim ? 2.38F : 3.38F));
        float bx1 = Math.max(innerX, side * (slim ? 2.38F : 3.38F));

        renderArmUndersleeve(pass, vc, p, st, right, slim, 1.15F, 5.35F, light, overlay);

        switch (st.suit()) {
            case NANO -> {
                box(pass, vc, p, x0, -2.95F, -2.68F, x1, 1.50F, 2.68F, NANO_BODY, Tile.CARBON_TECH, light, overlay);
                bevelBoxTop(pass, vc, p, x0p, -3.36F, -2.44F, x1p, -0.42F, 2.44F, 0.34F, 0.34F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, x0p + 0.20F, -3.48F, -1.85F, x1p - 0.20F, -3.22F, 1.85F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                box(pass, vc, p, x0p + 0.34F, -3.56F, -1.25F, x1p - 0.34F, -3.40F, 1.25F, NANO_EDGE, Tile.CLEAN, light, overlay);
                boxGlow(pass, vc, p, go0, -0.15F, -1.55F, go1, 1.15F, 1.55F, gRgb, gLight, overlay);
                // Shoulder power socket + clamped bicep conduit feeding forearm
                powerSocket(pass, vc, p, innerX + side * 0.45F, 0.38F, -2.74F, 0.22F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(innerX + side * 0.65F, 0.38F, midX, 0.38F, midX, 1.65F),
                        -2.76F, 0.14F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.32F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                box(pass, vc, p, bx0, 1.65F, -2.42F, bx1, 3.85F, 2.42F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, Math.min(side * 2.25F, side * 3.46F), 2.10F, -1.35F, Math.max(side * 2.25F, side * 3.46F), 3.45F, 1.35F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                bevelBoxBack(pass, vc, p, bx0 + 0.25F, 3.92F, 1.95F, bx1 - 0.25F, 5.05F, 2.68F, 0.18F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                clampedConduitFront(pass, vc, p, pts(midX, 1.75F, midX + side * 0.45F, 2.65F, midX, 3.78F),
                        -2.50F, 0.13F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.45F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                boxGlow(pass, vc, p, Math.min(outerX, outerX + side * 0.14F), 2.45F, -0.75F, Math.max(outerX, outerX + side * 0.14F), 3.05F, 0.75F, gRgb, gLight, overlay);
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, -3.10F, -2.88F, x1, 1.40F, 2.88F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                bevelBoxTop(pass, vc, p, x0p, -3.48F, -3.08F, x1p, -2.45F, 3.08F, 0.30F, 0.30F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0p + 0.22F, -3.56F, -2.55F, x1p - 0.22F, -3.34F, 2.55F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                box(pass, vc, p, x0p, 0.85F, -3.04F, x1p, 1.45F, 3.04F, Q_GOLD, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.80F, go1, 0.25F, 1.80F, gRgb, gLight, overlay);
                powerSocket(pass, vc, p, midX, -1.02F, -2.96F, 0.24F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(innerX + side * 0.30F, -1.02F, outerX - side * 0.35F, -1.02F),
                        -2.96F, 0.14F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.32F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, false);
                float bob = (float) Math.sin(time * 2.8D + (right ? 0.0D : 1.2D)) * 0.45F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.72F, -4.10F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * 34.0F));
                    PoseStack.Pose fp = ps.last();
                    bevelBoxTop(pass, vc, fp, -0.52F, -3.05F, -2.08F, 0.52F, 0.98F, 2.08F, 0.14F, 0.28F, Q_GOLD, Tile.GOLD, light, overlay);
                    box(pass, vc, fp, -0.34F, -2.65F, -1.58F, 0.34F, 0.58F, 1.58F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                    box(pass, vc, fp, -0.44F, -1.95F, -1.85F, 0.44F, -1.65F, -1.55F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                    box(pass, vc, fp, -0.44F, -0.25F, -1.85F, 0.44F, 0.05F, -1.55F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                    boxGlow(pass, vc, fp, -0.24F, -3.40F, -1.52F, 0.24F, -2.75F, 1.52F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, fp, side * 0.44F - 0.14F, -2.28F, -1.25F, side * 0.44F + 0.14F, 0.18F, 1.25F, gRgb, gLight, overlay);
                    ps.pushPose();
                    try {
                        ps.translate(side * 0.55F, 0.75F, 0.85F);
                        ps.mulPose(Axis.ZP.rotationDegrees(side * 16.0F));
                        PoseStack.Pose fp2 = ps.last();
                        bevelBoxTop(pass, vc, fp2, -0.34F, -2.15F, -1.15F, 0.34F, 0.65F, 1.15F, 0.10F, 0.18F, Q_GOLD_D, Tile.GOLD, light, overlay);
                        boxGlow(pass, vc, fp2, -0.14F, -2.35F, -0.82F, 0.14F, -1.95F, 0.82F, gRgb, gLight, overlay);
                    } finally {
                        ps.popPose();
                    }
                } finally {
                    ps.popPose();
                }
                box(pass, vc, p, bx0, 1.65F, -2.42F, bx1, 3.85F, 2.42F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, bx0 - 0.04F, 2.15F, -2.50F, bx1 + 0.04F, 2.68F, 2.50F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxBack(pass, vc, p, bx0 + 0.25F, 3.92F, 1.95F, bx1 - 0.25F, 5.08F, 2.72F, 0.18F, Q_GOLD, Tile.GOLD, light, overlay);
                clampedConduitFront(pass, vc, p, pts(midX, 2.75F, midX, 3.78F),
                        -2.52F, 0.14F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.48F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
            }
            case EXO -> {
                box(pass, vc, p, x0, -3.15F, -2.92F, x1, 1.60F, 2.92F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxTop(pass, vc, p, x0p, -3.50F, -3.12F, x1p, -2.65F, 3.12F, 0.30F, 0.30F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0p + 0.22F, -3.62F, -2.45F, x1p - 0.22F, -3.38F, 2.45F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, x0p, 1.05F, -3.08F, x1p, 1.65F, 3.08F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                // Gold shoulder socket + stepped dual-rail pauldron circuit
                powerSocket(pass, vc, p, innerX + side * 0.48F, -1.72F, -3.02F, 0.25F, EXO_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(innerX + side * 0.55F, -1.72F, midX, -0.45F, outerX - side * 0.40F, 0.68F),
                        -3.04F, 0.16F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.28F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                boxGlow(pass, vc, p, midX - 0.24F, -3.68F, -2.52F, midX + 0.24F, -3.46F, 2.52F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.90F, go1, 0.65F, 1.90F, gRgb, gLight, overlay);
                box(pass, vc, p, bx0, 1.75F, -2.44F, bx1, 3.92F, 2.44F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, bx0 - 0.04F, 3.45F, -2.52F, bx1 + 0.04F, 3.88F, 2.52F, EXO_GOLD, Tile.GOLD, light, overlay);
                clampedConduitFront(pass, vc, p, pts(bx0 + 0.36F, 1.95F, midX, 2.65F, bx1 - 0.36F, 3.35F),
                        -2.54F, 0.13F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.44F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                bevelBoxBack(pass, vc, p, bx0 + 0.22F, 3.98F, 1.95F, bx1 - 0.22F, 5.10F, 2.72F, 0.18F, EXO_GOLD_D, Tile.GOLD, light, overlay);
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, -2.95F, -2.78F, x1, 1.38F, 2.78F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                bevelBoxTop(pass, vc, p, x0p, -3.34F, -2.94F, x1p, -1.85F, 2.94F, 0.28F, 0.28F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, x0p + 0.26F, -3.50F, -2.25F, x1p - 0.26F, -3.20F, 2.25F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                plasmaArteryFront(pass, vc, p, pts(innerX + side * 0.35F, -2.18F, midX, -0.78F, midX + side * 0.45F, 0.18F, outerX - side * 0.25F, 1.15F),
                        -2.96F, 0.21F, 0.08F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.28F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                boxGlow(pass, vc, p, midX - 0.24F, -3.58F, -2.55F, midX + 0.24F, -3.32F, 2.55F, aRgb, gLight, overlay);
                boxGlow(pass, vc, p, go0, -1.55F, -1.65F, go1, 0.95F, 1.65F, gRgb, gLight, overlay);
                float bob = (float) Math.sin(time * 2.4D + (right ? 0.0D : 1.7D)) * 0.55F;
                float tilt = st.airborne() ? 30.0F : 24.0F;
                ps.pushPose();
                try {
                    ps.translate(outerX + side * 0.85F, -4.35F + bob, 0.0F);
                    ps.mulPose(Axis.ZP.rotationDegrees(side * tilt));
                    PoseStack.Pose sp = ps.last();
                    bevelBoxTop(pass, vc, sp, -0.74F, -3.08F, -2.18F, 0.74F, 1.38F, 2.18F, 0.18F, 0.30F, SING_EDGE, Tile.CRYSTAL, light, overlay);
                    bevelBoxTop(pass, vc, sp, -0.54F, -3.72F, -1.42F, 0.54F, -2.90F, 1.42F, 0.16F, 0.24F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                    bevelBoxTop(pass, vc, sp, -0.34F, -4.24F, -0.82F, 0.34F, -3.55F, 0.82F, 0.12F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                    boxGlow(pass, vc, sp, -0.32F, -4.30F, -1.55F, 0.32F, 1.62F, 1.55F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, sp, -0.15F, -3.65F, -1.72F, 0.15F, 1.18F, 1.72F, cRgb, gLight, overlay);
                    ps.pushPose();
                    try {
                        ps.translate(side * 0.55F, -2.15F, -0.65F);
                        ps.mulPose(Axis.ZP.rotationDegrees(side * -18.0F));
                        PoseStack.Pose sp1 = ps.last();
                        bevelBoxTop(pass, vc, sp1, -0.34F, -1.62F, -0.88F, 0.34F, 0.65F, 0.88F, 0.12F, 0.18F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                        boxGlow(pass, vc, sp1, -0.16F, -1.80F, -0.62F, 0.16F, 0.80F, 0.62F, cRgb, gLight, overlay);
                    } finally {
                        ps.popPose();
                    }
                    ps.pushPose();
                    try {
                        ps.translate(side * 0.74F, 1.25F, 0.45F);
                        ps.mulPose(Axis.ZP.rotationDegrees(side * 22.0F));
                        PoseStack.Pose sp2 = ps.last();
                        bevelBoxTop(pass, vc, sp2, -0.46F, -1.72F, -1.25F, 0.46F, 0.98F, 1.25F, 0.14F, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                        boxGlow(pass, vc, sp2, -0.22F, -1.92F, -0.95F, 0.22F, 1.12F, 0.95F, aRgb, gLight, overlay);
                    } finally {
                        ps.popPose();
                    }
                    if (highDetail) {
                        boxTrans(pass, vc, sp, -1.08F, -4.38F, -2.48F, 1.08F, 1.88F, 2.48F, gRgb, 102, overlay);
                    }
                } finally {
                    ps.popPose();
                }
                if (highDetail && st.fullBright()) {
                    double step = Math.floor(time * 12.0D + (right ? 1.3D : 4.7D));
                    float jx = (float) Math.sin(step * 3.1D) * 0.36F;
                    float jz = (float) Math.cos(step * 2.3D) * 0.45F;
                    strutGlow(pass, vc, p, outerX, -2.40F, jz * 0.4F, outerX + side * 0.70F + jx, -3.75F + bob, jz, 0.14F, 0.12F, cRgb, gLight, overlay);
                    strutGlow(pass, vc, p, innerX, -1.40F, -1.65F, outerX + side * 0.42F, -2.90F + bob, -1.25F, 0.11F, 0.10F, gRgb, gLight, overlay);
                }
                box(pass, vc, p, bx0, 1.65F, -2.42F, bx1, 3.88F, 2.42F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, Math.min(side * 2.20F, side * 3.48F), 2.05F, -1.45F, Math.max(side * 2.20F, side * 3.48F), 3.45F, 1.45F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                plasmaArteryFront(pass, vc, p, pts(bx0 + 0.32F, 1.75F, midX, 2.55F, midX - side * 0.35F, 3.05F, bx1 - 0.32F, 3.72F),
                        -2.54F, 0.17F, 0.07F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.44F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, -side);
                bevelBoxBack(pass, vc, p, bx0 + 0.18F, 3.92F, 1.95F, bx1 - 0.18F, 5.15F, 2.80F, 0.20F, SING_HIGH, Tile.CRYSTAL, light, overlay);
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
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        float side = right ? -1.0F : 1.0F;
        float innerX = right ? 1.28F : -1.28F;
        float outerX = side * (slim ? 2.40F : 3.40F);
        float x0 = Math.min(innerX, outerX);
        float x1 = Math.max(innerX, outerX);
        float x0b = x0 - (right ? 0.14F : 0.05F);
        float x1b = x1 + (right ? 0.05F : 0.14F);
        float go0 = Math.min(outerX - side * 0.08F, outerX + side * 0.22F);
        float go1 = Math.max(outerX - side * 0.08F, outerX + side * 0.22F);
        float outerFace = outerX + side * 0.22F;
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
                box(pass, vc, p, x0, 5.15F, -2.48F, x1, 10.28F, 2.48F, NANO_DARK, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, go0, 5.55F, -1.70F, go1, 8.95F, 1.70F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, x0b, 8.85F, -2.56F, x1b, 9.85F, 2.56F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, x0 + 0.18F, 9.65F, -2.64F, x1 - 0.18F, 10.24F, -2.35F, NANO_LIGHT, Tile.CLEAN, light, overlay);
                // Outer forearm micro-capacitor cell
                box(pass, vc, p, outerX - side * 0.06F, 5.65F, -1.10F, outerFace + side * 0.06F, 8.70F, 1.10F, NANO_EDGE, Tile.CLEAN, light, overlay);
                boxGlow(pass, vc, p, outerFace + side * 0.04F, 5.95F, -0.85F, outerFace + side * 0.12F, 8.40F, 0.85F, gRgb, gLight, overlay);
                // Clamped L-shaped front circuit feeding holo-display & wrist ring
                clampedConduitFront(pass, vc, p, pts(midX, 5.45F, midX, 8.55F, innerX + side * 0.35F, 8.55F),
                        -2.60F, 0.14F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.56F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                if (!right && highDetail) {
                    box(pass, vc, p, x0 + 0.32F, 6.20F, -2.68F, x1 - 0.32F, 7.65F, -2.44F, NANO_DARK, Tile.CLEAN, light, overlay);
                    boxGlow(pass, vc, p, x0 + 0.50F, 6.38F, -2.74F, x1 - 0.50F, 7.45F, -2.62F, gRgb, gLight, overlay);
                    boxGlow(pass, vc, p, x0 + 0.72F, 6.58F, -2.77F, x1 - 0.72F, 6.76F, -2.68F, cRgb, gLight, overlay);
                }
                if (highDetail) {
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.70F, 0.0F, ringRx, ringRz, 0.18F, 0.16F, 24,
                            (float) ((time * 78.0D * side) % 360.0D), side * 10.0F, gRgb, gLight, overlay, 145);
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 8.02F, 0.0F, ringRx + 0.14F, ringRz + 0.16F, 0.08F, 0.08F, 24,
                            (float) ((-time * 95.0D * side) % 360.0D), -side * 6.0F, cRgb, gLight, overlay, 0);
                    drawOrbitingNodes(pass, vc, ps, wristCx, 7.70F, 0.0F, ringRx + 0.18F, ringRz + 0.20F, 4,
                            time * 1.8D * side, side * 10.0F, cRgb, gLight, overlay, 0.17F);
                }
            }
            case QUANTUM -> {
                box(pass, vc, p, x0, 5.15F, -2.48F, x1, 10.28F, 2.48F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, x0b, 5.10F, -2.56F, x1b, 5.82F, 2.56F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0b, 8.20F, -2.58F, x1b, 9.25F, 2.58F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0b, 8.48F, -2.64F, x1b, 8.95F, 2.64F, Q_GOLD_L, Tile.CLEAN, light, overlay);
                box(pass, vc, p, x0 + 0.18F, 9.62F, -2.64F, x1 - 0.18F, 10.24F, -2.25F, Q_GOLD_D, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, go0, 6.05F, -1.05F, go1, 8.05F, 1.05F, gRgb, gLight, overlay);
                powerSocket(pass, vc, p, midX, 6.35F, -2.60F, 0.20F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(midX, 6.50F, midX, 8.05F),
                        -2.62F, 0.15F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.62F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
            }
            case EXO -> {
                box(pass, vc, p, x0, 5.10F, -2.48F, x1, 10.28F, 2.48F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, x0b, 5.05F, -2.56F, x1b, 5.72F, 2.56F, EXO_GOLD_D, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0b, 8.32F, -2.58F, x1b, 9.35F, 2.58F, EXO_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0b, 8.58F, -2.64F, x1b, 8.96F, 2.64F, EXO_GOLD_L, Tile.CLEAN, light, overlay);
                box(pass, vc, p, go0, 5.85F, -1.55F, go1, 8.25F, 1.55F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                boxGlow(pass, vc, p, outerX - side * 0.08F, 5.65F, -0.78F, outerFace + side * 0.08F, 8.20F, 0.78F, gRgb, gLight, overlay);
                // Dual-rail forearm bus with gold clamps feeding the 24-seg orbital wrist ring
                clampedConduitFront(pass, vc, p, pts(midX, 5.75F, midX, 7.95F, midX, 9.82F),
                        -2.64F, 0.15F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.58F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                powerSocket(pass, vc, p, midX, 7.95F, -2.66F, 0.22F, EXO_GOLD, Tile.GOLD, aRgb, cRgb, light, gLight, overlay, highDetail);
                if (highDetail) {
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.25F, 0.0F, ringRx, ringRz + 0.05F, 0.17F, 0.16F, 24,
                            (float) ((time * (st.airborne() ? 150.0D : 88.0D) * side) % 360.0D), side * 12.0F, gRgb, gLight, overlay, 150);
                    drawTiltedOrbitalRing(pass, vc, ps, wristCx, 7.72F, 0.0F, ringRx + 0.14F, ringRz + 0.18F, 0.09F, 0.09F, 24,
                            (float) ((-time * 110.0D * side) % 360.0D), -side * 8.0F, aRgb, gLight, overlay, 0);
                    drawOrbitingNodes(pass, vc, ps, wristCx, 7.45F, 0.0F, ringRx + 0.22F, ringRz + 0.24F, 4,
                            time * 2.2D * side, side * 12.0F, cRgb, gLight, overlay, 0.18F);
                }
            }
            case SINGULAR -> {
                box(pass, vc, p, x0, 5.10F, -2.48F, x1, 10.28F, 2.48F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, x0b, 9.25F, -2.64F, x1b, 10.20F, 2.64F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                box(pass, vc, p, x0 + 0.18F, 9.65F, -2.74F, x1 - 0.18F, 10.22F, -2.45F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                box(pass, vc, p, go0, 5.15F, -1.65F, go1, 6.25F, 1.65F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                boxGlow(pass, vc, p, outerFace - side * 0.02F, 5.40F, -0.82F, outerFace + side * 0.10F, 9.05F, 0.82F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, x0b, 8.45F, -2.60F, x1b, 8.98F, 2.60F, gRgb, gLight, overlay);
                // Multi-forked void arteries splitting from wrist trunk toward elbow & claws (stunning in 1st person!)
                plasmaArteryFront(pass, vc, p, pts(midX, 8.70F, x1 - 0.32F, 7.25F, x0 + 0.38F, 6.08F, midX, 5.25F),
                        -2.62F, 0.21F, 0.08F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.58F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                plasmaArteryFront(pass, vc, p, pts(midX, 8.85F, midX - side * 0.55F, 9.45F, midX - side * 0.85F, 10.15F),
                        -2.66F, 0.15F, 0.07F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.66F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, -side);
                boxGlow(pass, vc, p, midX - 0.20F, 5.50F, 2.42F, midX + 0.20F, 8.60F, 2.64F, gRgb, gLight, overlay);
            }
        }
    }

    // ==================== LEGS, WAIST & TASSETS (zero inter-leg clipping) ====================

    private static void renderWaistBelt(
            Pass pass, VertexConsumer vc, PoseStack ps, PieceState st, double time, boolean highDetail, int light, int overlay
    ) {
        PoseStack.Pose p = ps.last();
        int gRgb = st.glowRgb();
        int aRgb = st.accentRgb();
        int cRgb = st.coreRgb();
        int gLight = st.glowLight();
        int bodyCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        Tile beltTile = switch (st.suit()) {
            case NANO -> Tile.RIBBED;
            case QUANTUM, EXO -> Tile.GOLD;
            case SINGULAR -> Tile.OBSIDIAN_CRACK;
        };
        box(pass, vc, p, -4.36F, 9.92F, -2.64F, 4.36F, 12.38F, 2.64F, bodyCol, beltTile, light, overlay);
        if (st.suit() == ArmorSuit.NANO) {
            box(pass, vc, p, -4.64F, 10.18F, -2.25F, -4.15F, 12.20F, 2.25F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
            box(pass, vc, p, 4.15F, 10.18F, -2.25F, 4.64F, 12.20F, 2.25F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
            bevelBoxFront(pass, vc, p, -3.55F, 10.22F, -2.94F, -1.75F, 12.15F, -2.50F, 0.16F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
            bevelBoxFront(pass, vc, p, 1.75F, 10.22F, -2.94F, 3.55F, 12.15F, -2.50F, 0.16F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
            box(pass, vc, p, -3.25F, 10.45F, -3.04F, -2.05F, 10.95F, -2.80F, NANO_LIGHT, Tile.CLEAN, light, overlay);
            box(pass, vc, p, 2.05F, 10.45F, -3.04F, 3.25F, 10.95F, -2.80F, NANO_LIGHT, Tile.CLEAN, light, overlay);
            powerSocket(pass, vc, p, 0.0F, 11.10F, -2.98F, 0.34F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
        } else if (st.suit() == ArmorSuit.QUANTUM) {
            bevelBoxFront(pass, vc, p, -1.92F, 9.98F, -3.00F, 1.92F, 12.70F, -2.35F, 0.22F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
            box(pass, vc, p, -4.55F, 10.18F, -2.35F, -4.22F, 12.35F, 2.35F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
            box(pass, vc, p, 4.22F, 10.18F, -2.35F, 4.55F, 12.35F, 2.35F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
            bevelBoxBack(pass, vc, p, -2.80F, 10.28F, 2.55F, 2.80F, 12.10F, 3.08F, 0.20F, Q_BODY, Tile.TITANIUM_PANEL, light, overlay);
            powerSocket(pass, vc, p, 0.0F, 11.15F, -3.08F, 0.38F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
        } else if (st.suit() == ArmorSuit.EXO) {
            bevelBoxFront(pass, vc, p, -2.02F, 9.98F, -3.00F, 2.02F, 12.70F, -2.35F, 0.22F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
            box(pass, vc, p, -1.35F, 10.25F, -3.08F, 1.35F, 12.25F, -2.65F, EXO_GOLD, Tile.GOLD, light, overlay);
            powerSocket(pass, vc, p, 0.0F, 11.20F, -3.14F, 0.38F, EXO_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
            boxGlow(pass, vc, p, -4.52F, 10.85F, -2.18F, -4.24F, 11.35F, 2.18F, aRgb, gLight, overlay);
            boxGlow(pass, vc, p, 4.24F, 10.85F, -2.18F, 4.52F, 11.35F, 2.18F, aRgb, gLight, overlay);
            bevelBoxBack(pass, vc, p, -2.90F, 10.20F, 2.55F, 2.90F, 12.15F, 3.10F, 0.20F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
        } else {
            bevelBoxFront(pass, vc, p, -1.90F, 10.00F, -3.02F, 1.90F, 12.78F, -2.35F, 0.22F, SING_BODY, Tile.OBSIDIAN_CRACK, light, overlay);
            box(pass, vc, p, -4.60F, 10.35F, -2.38F, -4.18F, 13.45F, 2.38F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
            box(pass, vc, p, 4.18F, 10.35F, -2.38F, 4.60F, 13.45F, 2.38F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
            bevelBoxBack(pass, vc, p, -3.20F, 10.50F, 2.52F, 3.20F, 13.20F, 3.06F, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
            powerSocket(pass, vc, p, 0.0F, 11.15F, -3.12F, 0.38F, SING_HIGH, Tile.CRYSTAL, gRgb, cRgb, light, gLight, overlay, highDetail);
            for (int side : SIDES) {
                plasmaArteryFront(pass, vc, p, pts(side * 1.45F, 11.55F, side * 2.65F, 11.15F, side * 4.25F, 10.38F),
                        -2.78F, 0.18F, 0.08F, SING_EDGE, gRgb, aRgb, cRgb, time, 0.45F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
            }
        }
    }

    private static void renderThigh(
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
        Tile plateTile = switch (st.suit()) {
            case NANO -> Tile.CARBON_TECH;
            case QUANTUM -> Tile.TITANIUM_PANEL;
            case EXO -> Tile.INDIGO_CIRCUIT;
            case SINGULAR -> Tile.OBSIDIAN_CRACK;
        };
        int kneeCol = switch (st.suit()) {
            case NANO -> NANO_TRIM;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        Tile kneeTile = switch (st.suit()) {
            case NANO -> Tile.CARBON_TECH;
            case QUANTUM, EXO -> Tile.GOLD;
            case SINGULAR -> Tile.OBSIDIAN_CRACK;
        };
        int shinCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_DARK;
            case EXO -> EXO_DARK;
            case SINGULAR -> SING_DARK;
        };
        box(pass, vc, p, x0, -0.28F - yOff, -2.58F - zOff, x1, 6.25F + yOff, 2.58F + zOff, plateCol, plateTile, light, overlay);
        float sxIn = -side * 2.26F;
        float sxOut = side * 2.48F;
        box(pass, vc, p, Math.min(sxIn, sxOut), 6.10F - yOff, -2.28F - zOff, Math.max(sxIn, sxOut), 7.35F + yOff, 2.28F + zOff, shinCol, Tile.RIBBED, light, overlay);
        float kx0 = Math.min(-side * 1.72F, side * 2.25F);
        float kx1 = Math.max(-side * 1.72F, side * 2.25F);
        bevelBoxFront(pass, vc, p, kx0, 4.05F, -3.16F - zOff, kx1, 6.85F, -2.20F - zOff, 0.24F, kneeCol, kneeTile, light, overlay);
        float os0 = Math.min(side * 2.54F, side * 2.80F);
        float os1 = Math.max(side * 2.54F, side * 2.80F);
        boxGlow(pass, vc, p, os0, 0.85F, -0.60F, os1, 5.65F, 0.60F, gRgb, gLight, overlay);
        float hx0 = Math.min(side * 2.46F, side * 2.86F);
        float hx1 = Math.max(side * 2.46F, side * 2.86F);
        // Side knee-hinge disc with glowing capacitor core on outer face
        float hGlow0 = Math.min(side * 2.80F, side * 2.94F);
        float hGlow1 = Math.max(side * 2.80F, side * 2.94F);

        switch (st.suit()) {
            case NANO -> {
                bevelBoxFront(pass, vc, p, kcx - 1.55F, 0.45F, -2.70F - zOff, kcx + 1.55F, 3.85F, -2.50F - zOff, 0.20F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, kcx - 1.15F, 0.72F, -2.76F - zOff, kcx + 1.15F, 1.55F, -2.56F - zOff, NANO_LIGHT, Tile.CLEAN, light, overlay);
                bevelBoxFront(pass, vc, p, kx0 + 0.35F, 4.35F, -3.30F - zOff, kx1 - 0.35F, 5.35F, -3.00F - zOff, 0.16F, NANO_LIGHT, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, hx0, 4.65F, -0.95F, hx1, 6.20F, 0.95F, NANO_EDGE, Tile.CLEAN, light, overlay);
                boxGlow(pass, vc, p, hGlow0, 5.10F, -0.45F, hGlow1, 5.75F, 0.45F, gRgb, gLight, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.45F, 0.65F, 2.50F + zOff, kcx + 1.45F, 5.25F, 2.76F + zOff, 0.20F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                // Hip socket -> clamped stepped front thigh conduit -> knee socket
                powerSocket(pass, vc, p, kcx, 0.85F, -2.78F - zOff, 0.22F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(kcx, 1.00F, kcx + side * 0.45F, 2.25F, kcx, 3.85F),
                        -2.80F - zOff, 0.15F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.54F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                powerSocket(pass, vc, p, kcx, 4.80F, -3.34F - zOff, 0.24F, NANO_EDGE, Tile.CLEAN, gRgb, cRgb, light, gLight, overlay, highDetail);
            }
            case QUANTUM -> {
                strut(pass, vc, p, side * 2.18F, 0.32F, -2.68F - zOff, kcx, 3.92F, -2.68F - zOff, 0.19F, 0.14F, Q_GOLD, Tile.GOLD, light, overlay);
                strut(pass, vc, p, -side * 1.78F, 0.32F, -2.70F - zOff, kcx, 3.92F, -2.70F - zOff, 0.19F, 0.14F, Q_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, kcx - 1.22F, 4.50F, -3.32F - zOff, kcx + 1.22F, 6.30F, -2.98F - zOff, 0.20F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, hx0, 4.60F, -1.02F, hx1, 6.28F, 1.02F, Q_GOLD, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, hGlow0, 5.10F, -0.48F, hGlow1, 5.78F, 0.48F, gRgb, gLight, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.55F, 0.55F, 2.50F + zOff, kcx + 1.55F, 5.45F, 2.76F + zOff, 0.20F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, kcx - 1.15F, 4.85F, 2.68F + zOff, kcx + 1.15F, 5.45F, 2.84F + zOff, Q_GOLD, Tile.GOLD, light, overlay);
                // Gold-bracketed thigh rail -> glowing knee capacitor socket
                clampedConduitFront(pass, vc, p, pts(kcx + side * 0.45F, 0.55F, kcx + side * 0.45F, 2.55F, kcx, 4.15F),
                        -2.74F - zOff, 0.14F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.55F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                powerSocket(pass, vc, p, kcx, 5.38F, -3.38F - zOff, 0.28F, Q_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
            }
            case EXO -> {
                box(pass, vc, p, Math.min(side * 2.08F, side * 2.64F), 0.10F, -2.68F - zOff, Math.max(side * 2.08F, side * 2.64F), 4.05F, -2.35F - zOff, EXO_GOLD, Tile.GOLD, light, overlay);
                bevelBoxFront(pass, vc, p, kcx - 1.25F, 4.42F, -3.28F - zOff, kcx + 1.25F, 6.38F, -2.96F - zOff, 0.20F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                box(pass, vc, p, hx0, 4.60F, -1.00F, hx1, 6.25F, 1.00F, EXO_GOLD, Tile.GOLD, light, overlay);
                boxGlow(pass, vc, p, hGlow0, 5.10F, -0.48F, hGlow1, 5.76F, 0.48F, aRgb, gLight, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.55F, 0.65F, 2.50F + zOff, kcx + 1.55F, 5.35F, 2.76F + zOff, 0.20F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.18F, 0.85F, 2.70F + zOff, kcx + 0.18F, 4.85F, 2.86F + zOff, gRgb, gLight, overlay);
                // Gold hip socket -> dual-rail stepped front thigh bus -> glowing dual-slit knee capacitor
                powerSocket(pass, vc, p, side * 0.45F, 0.55F, -2.74F - zOff, 0.25F, EXO_GOLD, Tile.GOLD, gRgb, cRgb, light, gLight, overlay, highDetail);
                clampedConduitFront(pass, vc, p, pts(side * 0.45F, 0.68F, side * 0.45F, 1.65F, -side * 0.42F, 2.75F, side * 0.25F, 4.30F),
                        -2.74F - zOff, 0.17F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.52F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                veinFrontBox(pass, vc, p, kcx - 1.18F, 4.72F, kcx + 1.18F, 5.12F, -3.36F - zOff, 0.24F, gRgb, cRgb, gLight, overlay, highDetail);
                veinFrontBox(pass, vc, p, kcx - 1.08F, 5.44F, kcx + 1.08F, 5.76F, -3.36F - zOff, 0.24F, aRgb, cRgb, gLight, overlay, highDetail);
            }
            case SINGULAR -> {
                bevelBoxFront(pass, vc, p, kcx - 1.08F, 3.58F, -3.36F - zOff, kcx + 1.08F, 7.22F, -2.92F - zOff, 0.22F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                bevelBoxTop(pass, vc, p, kcx - 0.65F, 3.10F, -3.46F - zOff, kcx + 0.65F, 4.15F, -3.10F - zOff, 0.16F, 0.16F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                box(pass, vc, p, hx0, 4.65F, -0.95F, hx1, 6.20F, 0.95F, SING_HIGH, Tile.CRYSTAL, light, overlay);
                boxGlow(pass, vc, p, hGlow0, 5.08F, -0.45F, hGlow1, 5.75F, 0.45F, gRgb, gLight, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.55F, 0.55F, 2.50F + zOff, kcx + 1.55F, 5.45F, 2.76F + zOff, 0.20F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.20F, 0.70F, 2.70F + zOff, kcx + 0.20F, 5.10F, 2.88F + zOff, gRgb, gLight, overlay);
                // Tapered branching void artery down thigh -> glowing knee-blade void capacitor
                plasmaArteryFront(pass, vc, p, pts(side * 0.55F, 0.28F, -side * 0.52F, 1.85F, side * 0.22F, 2.85F, -side * 0.18F, 4.10F),
                        -2.74F - zOff, 0.23F, 0.09F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.54F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                powerSocket(pass, vc, p, kcx, 5.45F, -3.44F - zOff, 0.30F, SING_HIGH, Tile.CRYSTAL, gRgb, cRgb, light, gLight, overlay, highDetail);
                plasmaArteryFront(pass, vc, p, pts(kcx - 0.25F, 5.55F, kcx - 1.48F, 4.80F),
                        -3.48F - zOff, 0.16F, 0.07F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.64F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, -1);
                plasmaArteryFront(pass, vc, p, pts(kcx + 0.25F, 5.55F, kcx + 1.48F, 4.80F),
                        -3.50F - zOff, 0.16F, 0.07F, SING_EDGE, aRgb, gRgb, cRgb, time, 0.64F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, 1);
                boxGlow(pass, vc, p, os0, 4.60F, -2.25F, os1, 5.10F, 2.15F, aRgb, gLight, overlay);
            }
        }
    }

    // ==================== BOOTS (sloped toes, clamped/branching shin feeds, 24-seg C-arcs) ====================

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
        Tile greaveTile = switch (st.suit()) {
            case NANO -> Tile.CARBON_TECH;
            case QUANTUM -> Tile.TITANIUM_PANEL;
            case EXO -> Tile.INDIGO_CIRCUIT;
            case SINGULAR -> Tile.OBSIDIAN_CRACK;
        };
        int toeCol = switch (st.suit()) {
            case NANO -> NANO_DARK;
            case QUANTUM -> Q_GOLD;
            case EXO -> EXO_GOLD;
            case SINGULAR -> SING_EDGE;
        };
        Tile toeTile = switch (st.suit()) {
            case NANO -> Tile.CARBON_TECH;
            case QUANTUM, EXO -> Tile.GOLD;
            case SINGULAR -> Tile.OBSIDIAN_CRACK;
        };
        box(pass, vc, p, x0, 7.20F - yOff, -2.68F - zOff, x1, 10.24F + yOff, 2.68F + zOff, greaveCol, greaveTile, light, overlay);
        bevelBoxTop(pass, vc, p, tx0, 10.20F - yOff, -3.28F - zOff, tx1, 12.42F + yOff, 2.84F + zOff, 0.22F, 0.42F, toeCol, toeTile, light, overlay);
        bevelBoxBack(pass, vc, p, kcx - 1.35F, 10.35F, 2.66F + zOff, kcx + 1.35F, 12.22F, 3.14F + zOff, 0.18F,
                st.suit() == ArmorSuit.QUANTUM ? Q_GOLD_D : (st.suit() == ArmorSuit.EXO ? EXO_GOLD_D : (st.suit() == ArmorSuit.SINGULAR ? SING_BEVEL : NANO_TRIM)),
                Tile.VENT_GRILLE,
                light, overlay);
        float gx0 = Math.min(-side * 1.55F, side * 2.15F);
        float gx1 = Math.max(-side * 1.55F, side * 2.15F);
        veinFrontBox(pass, vc, p, gx0, 11.45F, gx1, 11.98F, -3.42F - zOff, 0.36F, gRgb, cRgb, gLight, overlay, highDetail);

        switch (st.suit()) {
            case NANO -> {
                bevelBoxFront(pass, vc, p, kcx - 0.92F, 7.35F, -2.90F - zOff, kcx + 0.92F, 10.15F, -2.58F - zOff, 0.18F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.25F, 7.55F, 2.58F + zOff, kcx + 1.25F, 10.05F, 2.88F + zOff, 0.18F, NANO_TRIM, Tile.CARBON_TECH, light, overlay);
                box(pass, vc, p, tx0 + 0.15F, 10.35F, -3.32F - zOff, tx1 - 0.15F, 11.15F, -2.85F - zOff, NANO_EDGE, Tile.CLEAN, light, overlay);
                clampedConduitFront(pass, vc, p, pts(kcx, 7.35F, kcx, 10.15F),
                        -2.98F - zOff, 0.14F, NANO_EDGE, Tile.CLEAN, gRgb, aRgb, cRgb, time, 0.78F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
                float sl0 = Math.min(side * 2.66F, side * 2.88F);
                float sl1 = Math.max(side * 2.66F, side * 2.88F);
                for (int i = 0; i < 3; i++) {
                    float lz = -2.10F + i * 1.65F;
                    box(pass, vc, p, sl0, 12.12F, lz - 0.42F, sl1, 12.42F + yOff, lz + 0.42F, NANO_EDGE, Tile.CLEAN, light, overlay);
                }
            }
            case QUANTUM -> {
                bevelBoxFront(pass, vc, p, kcx - 0.72F, 7.25F, -2.94F - zOff, kcx + 0.72F, 10.05F, -2.58F - zOff, 0.16F, Q_GOLD, Tile.GOLD, light, overlay);
                box(pass, vc, p, x0 - 0.04F, 9.65F - yOff, -2.78F - zOff, x1 + 0.04F, 10.24F + yOff, 2.78F + zOff, Q_GOLD_D, Tile.GOLD, light, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.28F, 7.55F, 2.58F + zOff, kcx + 1.28F, 10.00F, 2.90F + zOff, 0.18F, Q_HIGH, Tile.TITANIUM_PANEL, light, overlay);
                box(pass, vc, p, kcx - 0.35F, 7.45F, 2.82F + zOff, kcx + 0.35F, 9.85F, 3.06F + zOff, Q_GOLD_L, Tile.GOLD, light, overlay);
                clampedConduitFront(pass, vc, p, pts(kcx, 7.40F, kcx, 9.85F),
                        -3.04F - zOff, 0.17F, Q_GOLD_L, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.78F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, false, true);
            }
            case EXO -> {
                box(pass, vc, p, x0 - 0.04F, 7.22F - yOff, -2.76F - zOff, x1 + 0.04F, 7.68F + yOff, 2.76F + zOff, EXO_GOLD_D, Tile.GOLD, light, overlay);
                bevelBoxTop(pass, vc, p, tx0 + 0.06F, 10.22F - yOff, -3.32F - zOff, tx1 - 0.06F, 11.42F, 2.82F + zOff, 0.18F, 0.38F, EXO_BODY, Tile.INDIGO_CIRCUIT, light, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.25F, 7.55F, 2.58F + zOff, kcx + 1.25F, 10.05F, 2.90F + zOff, 0.18F, EXO_LIGHT, Tile.INDIGO_CIRCUIT, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.35F, 10.45F, 3.06F + zOff, kcx + 0.35F, 11.20F, 3.24F + zOff, aRgb, gLight, overlay);
                clampedConduitFront(pass, vc, p, pts(kcx, 7.35F, kcx, 10.18F),
                        -2.88F - zOff, 0.17F, EXO_GOLD, Tile.GOLD, gRgb, aRgb, cRgb, time, 0.76F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, true, true);
                float sx0 = Math.min(side * 2.62F, side * 2.86F);
                float sx1 = Math.max(side * 2.62F, side * 2.86F);
                boxGlow(pass, vc, p, sx0, 10.85F, -2.60F, sx1, 11.25F, 2.25F, aRgb, gLight, overlay);
            }
            case SINGULAR -> {
                bevelBoxFront(pass, vc, p, kcx - 0.92F, 7.30F, -2.86F - zOff, kcx + 0.92F, 10.20F, -2.58F - zOff, 0.18F, SING_BEVEL, Tile.CRYSTAL, light, overlay);
                box(pass, vc, p, kcx - 0.56F, 7.55F, -2.94F - zOff, kcx + 0.56F, 9.85F, -2.74F - zOff, SING_HIGH, Tile.CRYSTAL, light, overlay);
                bevelBoxBack(pass, vc, p, kcx - 1.28F, 7.45F, 2.58F + zOff, kcx + 1.28F, 10.10F, 2.92F + zOff, 0.18F, SING_EDGE, Tile.OBSIDIAN_CRACK, light, overlay);
                boxGlow(pass, vc, p, kcx - 0.35F, 10.40F, 3.06F + zOff, kcx + 0.35F, 11.25F, 3.26F + zOff, gRgb, gLight, overlay);
                plasmaArteryFront(pass, vc, p, pts(kcx, 7.28F, kcx + side * 0.25F, 8.35F, kcx - side * 0.18F, 9.35F, kcx, 10.22F),
                        -3.02F - zOff, 0.21F, 0.10F, SING_HIGH, gRgb, aRgb, cRgb, time, 0.78F, st.airborne(), st.fullBright(), light, gLight, overlay, highDetail, side);
                float sx0 = Math.min(side * 2.62F, side * 2.88F);
                float sx1 = Math.max(side * 2.62F, side * 2.88F);
                boxGlow(pass, vc, p, sx0, 7.70F, -2.10F, sx1, 8.15F, 2.20F, gRgb, gLight, overlay);
                boxGlow(pass, vc, p, sx0, 10.75F, -2.65F, sx1, 11.22F, 2.35F, aRgb, gLight, overlay);
            }
        }

        if (st.suit() == ArmorSuit.EXO || st.suit() == ArmorSuit.SINGULAR) {
            float ringCx = side * 0.20F;
            float ringY = 9.75F + (right ? 0.04F : -0.04F);
            float spinDeg = (float) ((time * (st.airborne() ? 220.0D : 78.0D) * side) % 360.0D);
            float rx = st.suit() == ArmorSuit.SINGULAR ? 3.28F : 3.25F;
            float rz = st.suit() == ArmorSuit.SINGULAR ? 3.48F : 3.45F;
            drawOuterBootAntigravArc(pass, vc, ps, ringCx, ringY, 0.0F, rx, rz, 0.18F, 0.16F, 24,
                    spinDeg, side, -1.52F, gRgb, gLight, overlay, highDetail ? 150 : 0);
            drawOuterBootAntigravArc(pass, vc, ps, ringCx, ringY + 0.36F, 0.0F, rx + 0.16F, rz + 0.18F, 0.09F, 0.09F, 24,
                    -spinDeg * 0.8F, side, -1.52F, st.suit() == ArmorSuit.SINGULAR ? cRgb : aRgb, gLight, overlay, 0);
            if (highDetail) {
                int motes = st.suit() == ArmorSuit.SINGULAR ? 8 : 6;
                ps.pushPose();
                try {
                    ps.translate(ringCx, ringY, 0.0F);
                    PoseStack.Pose mp = ps.last();
                    double baseAngle = side > 0 ? 0.0D : Math.PI;
                    double speed = st.airborne() ? 2.6D : 1.3D;
                    for (int i = 0; i < motes; i++) {
                        double osc = Math.sin(time * speed + i * (2.0D * Math.PI / motes)) * Math.toRadians(92.0D);
                        double a = baseAngle + osc;
                        float mx = (float) Math.cos(a) * (rx + 0.12F);
                        float mz = (float) Math.sin(a) * (rz + 0.12F);
                        float my = (float) Math.sin(a * 2.0D + time * 3.0D) * 0.55F;
                        float sz = st.suit() == ArmorSuit.SINGULAR ? 0.22F : 0.17F;
                        boxGlow(pass, vc, mp, mx - sz, my - sz, mz - sz, mx + sz, my + sz, mz + sz,
                                i % 2 == 0 ? cRgb : (st.suit() == ArmorSuit.EXO ? aRgb : gRgb), gLight, overlay);
                    }
                } finally {
                    ps.popPose();
                }
            }
        }
    }

    // ==================== STRUCTURED POWER-CONDUIT & ARTERY HELPERS ====================

    /** Outward-traveling power-surge pulse brightening coreRgb waves from chest core to limbs. */
    private static int pulseColor(int glowRgb, int coreRgb, double time, float flowDist, boolean airborne, boolean fullBright) {
        if (!fullBright) return glowRgb;
        double speed = airborne ? 7.5D : 4.2D;
        double s = 0.5D + 0.5D * Math.sin(time * speed - flowDist * 4.5D);
        float surge = (float) (s * s * s);
        return mix(glowRgb, coreRgb, 0.20F + 0.80F * surge);
    }

    /** Armored metallic junction socket housing a glowing plasma core & hot center. */
    private static void powerSocket(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float cx, float cy, float cz, float r,
            int housingCol, Tile housingTile, int gRgb, int cRgb,
            int light, int gLight, int overlay, boolean highDetail
    ) {
        float hr = r * 1.42F;
        bevelBoxFront(pass, vc, p, cx - hr, cy - hr, cz - 0.04F, cx + hr, cy + hr, cz + 0.14F, hr * 0.24F, housingCol, housingTile, light, overlay);
        boxGlow(pass, vc, p, cx - r, cy - r, cz - 0.075F, cx + r, cy + r, cz + 0.05F, gRgb, gLight, overlay);
        if (highDetail) {
            float rc = r * 0.52F;
            boxGlow(pass, vc, p, cx - rc, cy - rc, cz - 0.105F, cx + rc, cy + rc, cz + 0.02F, cRgb, gLight, overlay);
        }
    }

    /** Perpendicular metallic bracket clamp straddling a front-facing glowing conduit. */
    private static void conduitClamp(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float x0, float y0, float x1, float y1, float t, float z,
            float veinHalfW, int clampCol, Tile clampTile, int light, int overlay
    ) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 1e-4F) return;
        float nx = -dy / len;
        float ny = dx / len;
        float cx = x0 + dx * t;
        float cy = y0 + dy * t;
        float ext = veinHalfW + 0.13F;
        strut(pass, vc, p, cx - nx * ext, cy - ny * ext, z - 0.035F, cx + nx * ext, cy + ny * ext, z - 0.035F,
                0.095F, 0.075F, clampCol, clampTile, light, overlay);
    }

    /**
     * Multi-segment clamped cybernetic power conduit on the front (-Z) face.
     * Supports metallic clamp collars, parallel micro-traces (Exo), traveling surge pulses & gliding energy beads.
     */
    private static void clampedConduitFront(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float[] pts, float z, float halfW,
            int clampCol, Tile clampTile, int gRgb, int aRgb, int cRgb,
            double time, float baseFlow, boolean airborne, boolean fullBright,
            int light, int gLight, int overlay, boolean highDetail,
            boolean parallelTrace, boolean withBead
    ) {
        if (pass == Pass.TRANS || (pass == Pass.SOLID && !highDetail)) return;
        int segs = pts.length / 2 - 1;
        if (segs <= 0) return;
        for (int i = 0; i < segs; i++) {
            float x0 = pts[i * 2], y0 = pts[i * 2 + 1];
            float x1 = pts[i * 2 + 2], y1 = pts[i * 2 + 3];
            float zSeg = z - (i & 1) * 0.010F;
            float flow = baseFlow + i * 0.14F;
            int bodyCol = pulseColor(gRgb, cRgb, time, flow, airborne, fullBright);
            strutGlow(pass, vc, p, x0, y0, zSeg, x1, y1, zSeg, halfW, 0.065F, gRgb, gLight, overlay);
            if (highDetail) {
                strutGlow(pass, vc, p, x0, y0, zSeg - 0.025F, x1, y1, zSeg - 0.025F, halfW * 0.44F, 0.05F, bodyCol, gLight, overlay);
                float segLen = (float) Math.hypot(x1 - x0, y1 - y0);
                if (segLen >= 0.85F) {
                    conduitClamp(pass, vc, p, x0, y0, x1, y1, 0.50F, zSeg, halfW, clampCol, clampTile, light, overlay);
                }
                if (parallelTrace && segLen > 0.25F) {
                    float dx = x1 - x0, dy = y1 - y0;
                    float nx = -dy / segLen, ny = dx / segLen;
                    float off = halfW * 2.05F;
                    strutGlow(pass, vc, p, x0 + nx * off, y0 + ny * off, zSeg + 0.005F,
                            x1 + nx * off, y1 + ny * off, zSeg + 0.005F, 0.055F, 0.045F, aRgb, gLight, overlay);
                }
            }
            if (i > 0 && highDetail) {
                glowNode(pass, vc, p, x0, y0, zSeg - 0.01F, halfW * 1.15F, gRgb, cRgb, gLight, overlay, true);
            }
        }
        // Gliding luminous energy bead pumping outward along the conduit
        if (withBead && highDetail && fullBright) {
            double speed = airborne ? 1.45D : 0.82D;
            float u = (float) ((time * speed + baseFlow) % 1.0D) * segs;
            int si = Math.clamp((int) Math.floor(u), 0, segs - 1);
            float lt = u - si;
            float bx = pts[si * 2] + (pts[si * 2 + 2] - pts[si * 2]) * lt;
            float by = pts[si * 2 + 1] + (pts[si * 2 + 3] - pts[si * 2 + 1]) * lt;
            float br = halfW * 1.18F;
            boxGlow(pass, vc, p, bx - br, by - br, z - 0.095F, bx + br, by + br, z + 0.02F, cRgb, gLight, overlay);
        }
    }

    /**
     * Tapered jagged organic-crystalline void-plasma artery (Singular).
     * Tapers from wStart root to wEnd capillary tip with obsidian fracture lips & automatic side capillary twigs.
     */
    private static void plasmaArteryFront(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float[] pts, float z, float wStart, float wEnd,
            int lipCol, int gRgb, int aRgb, int cRgb,
            double time, float baseFlow, boolean airborne, boolean fullBright,
            int light, int gLight, int overlay, boolean highDetail, float twigDir
    ) {
        if (pass == Pass.TRANS || (pass == Pass.SOLID && !highDetail)) return;
        int segs = pts.length / 2 - 1;
        if (segs <= 0) return;
        for (int i = 0; i < segs; i++) {
            float x0 = pts[i * 2], y0 = pts[i * 2 + 1];
            float x1 = pts[i * 2 + 2], y1 = pts[i * 2 + 3];
            float tMid = (i + 0.5F) / segs;
            float hw = wStart + (wEnd - wStart) * tMid;
            float zSeg = z - (i & 1) * 0.010F;
            int coreCol = pulseColor(gRgb, cRgb, time, baseFlow + i * 0.16F, airborne, fullBright);
            // Dark obsidian fracture lip anchoring the glowing artery inside the plate
            if (highDetail) {
                strut(pass, vc, p, x0, y0, zSeg + 0.03F, x1, y1, zSeg + 0.03F, hw + 0.075F, 0.055F, lipCol, Tile.OBSIDIAN_CRACK, light, overlay);
            }
            strutGlow(pass, vc, p, x0, y0, zSeg, x1, y1, zSeg, hw, 0.065F, gRgb, gLight, overlay);
            if (highDetail) {
                strutGlow(pass, vc, p, x0, y0, zSeg - 0.025F, x1, y1, zSeg - 0.025F, Math.max(0.04F, hw * 0.44F), 0.05F, coreCol, gLight, overlay);
            }
            // Forked capillary side-twig branching organically at intermediate kinks
            if (i > 0 && highDetail) {
                glowNode(pass, vc, p, x0, y0, zSeg - 0.01F, hw * 1.12F, gRgb, cRgb, gLight, overlay, true);
                float dx = x1 - x0, dy = y1 - y0;
                float segLen = (float) Math.hypot(dx, dy);
                if (segLen > 0.25F) {
                    double baseAng = Math.atan2(dy, dx);
                    double branchSign = ((i & 1) == 0 ? 1.0D : -1.0D) * (twigDir >= 0 ? 1.0D : -1.0D);
                    double forkAng = baseAng + branchSign * Math.toRadians(38.0D);
                    float twigLen = Math.min(0.95F, segLen * 0.62F);
                    float fx = x0 + (float) Math.cos(forkAng) * twigLen;
                    float fy = y0 + (float) Math.sin(forkAng) * twigLen;
                    strutGlow(pass, vc, p, x0, y0, zSeg - 0.015F, fx, fy, zSeg - 0.015F, Math.max(0.045F, hw * 0.46F), 0.05F, aRgb, gLight, overlay);
                }
            }
        }
    }

    private static void veinFrontDiag(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float x0, float y0, float x1, float y1, float z,
            float halfW, int glowRgb, int coreRgb, int glowLight, int overlay, boolean highDetail
    ) {
        strutGlow(pass, vc, p, x0, y0, z, x1, y1, z, halfW, 0.07F, glowRgb, glowLight, overlay);
        if (highDetail) {
            strutGlow(pass, vc, p, x0, y0, z - 0.025F, x1, y1, z - 0.025F, halfW * 0.44F, 0.06F, coreRgb, glowLight, overlay);
        }
    }

    private static void veinFrontBox(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float x0, float y0, float x1, float y1, float zFront, float depth,
            int glowRgb, int coreRgb, int glowLight, int overlay, boolean highDetail
    ) {
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        boxGlow(pass, vc, p, xa, ya, zFront, xb, yb, zFront + depth, glowRgb, glowLight, overlay);
        if (highDetail) {
            float dx = (xb - xa) * 0.26F;
            float dy = (yb - ya) * 0.26F;
            if (xb - xa > yb - ya) {
                dy = (yb - ya) * 0.28F;
                dx = Math.min(dx, 0.14F);
            } else {
                dx = (xb - xa) * 0.28F;
                dy = Math.min(dy, 0.14F);
            }
            boxGlow(pass, vc, p, xa + dx, ya + dy, zFront - 0.025F, xb - dx, yb - dy, zFront + 0.04F, coreRgb, glowLight, overlay);
        }
    }

    private static void glowNode(
            Pass pass, VertexConsumer vc, PoseStack.Pose p,
            float cx, float cy, float cz, float r,
            int glowRgb, int coreRgb, int glowLight, int overlay, boolean highDetail
    ) {
        boxGlow(pass, vc, p, cx - r, cy - r, cz - 0.06F, cx + r, cy + r, cz + 0.08F, glowRgb, glowLight, overlay);
        if (highDetail) {
            float rc = r * 0.52F;
            boxGlow(pass, vc, p, cx - rc, cy - rc, cz - 0.09F, cx + rc, cy + rc, cz + 0.04F, coreRgb, glowLight, overlay);
        }
    }

    private static void drawOrbitingNodes(
            Pass pass, VertexConsumer vc, PoseStack ps,
            float cx, float cy, float cz, float rx, float rz, int count,
            double phaseRad, float tiltDeg, int rgb, int glowLight, int overlay, float size
    ) {
        ps.pushPose();
        try {
            ps.translate(cx, cy, cz);
            ps.mulPose(Axis.ZP.rotationDegrees(tiltDeg));
            ps.mulPose(Axis.XP.rotationDegrees(90.0F));
            PoseStack.Pose mp = ps.last();
            double step = (2.0D * Math.PI) / count;
            for (int i = 0; i < count; i++) {
                double a = phaseRad + i * step;
                float mx = (float) Math.cos(a) * rx;
                float my = (float) Math.sin(a) * rz;
                boxGlow(pass, vc, mp, mx - size, my - size, -size, mx + size, my + size, size, rgb, glowLight, overlay);
            }
        } finally {
            ps.popPose();
        }
    }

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
                if (side * (cx + x0) < minOutwardX || side * (cx + x1) < minOutwardX) continue;
                strutGlow(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness, halfH, rgb, glowLight, overlay);
                if (auraAlpha > 0) {
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 2.45F, halfH * 1.95F, rgb, auraAlpha, overlay);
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
                    strutTrans(pass, vc, rp, x0, y0, 0.0F, x1, y1, 0.0F, thickness * 2.45F, halfH * 1.95F, rgb, auraAlpha, overlay);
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

    // ==================== CHAMFERED 3D & ATLAS PRIMITIVES ====================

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

    private static void bevelBoxBack(Pass pass, VertexConsumer vc, PoseStack.Pose pose,
                                     float x0, float y0, float z0, float x1, float y1, float z1,
                                     float ch, int rgb, Tile tile, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        float xa = Math.min(x0, x1), xb = Math.max(x0, x1);
        float ya = Math.min(y0, y1), yb = Math.max(y0, y1);
        float za = Math.min(z0, z1), zb = Math.max(z0, z1);
        float maxCh = Math.min((xb - xa) * 0.38F, (yb - ya) * 0.38F);
        float c = Math.clamp(ch, 0.0F, maxCh);
        float dz = Math.max(1e-4F, zb - za);
        float bxa = xa + c, bxb = xb - c, bya = ya + c, byb = yb - c;
        float l = (float) Math.hypot(dz, c);
        float ny = dz / l, nz = c / l;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        float u0 = tile.u0, v0 = tile.v0, u1 = tile.u1, v1 = tile.v1;
        quadUv(vc, pose, xb, ya, za, xa, ya, za, xa, yb, za, xb, yb, za, 0, 0, -1, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bxa, bya, zb, bxb, bya, zb, bxb, byb, zb, bxa, byb, zb, 0, 0, 1, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, ya, za, xb, ya, za, bxb, bya, zb, bxa, bya, zb, 0, -ny, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bxa, byb, zb, bxb, byb, zb, xb, yb, za, xa, yb, za, 0, ny, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, bxb, bya, zb, xb, ya, za, xb, yb, za, bxb, byb, zb, ny, 0, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
        quadUv(vc, pose, xa, ya, za, bxa, bya, zb, bxa, byb, zb, xa, yb, za, -ny, 0, nz, r, g, b, 255, light, overlay, u0, v0, u1, v1);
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
                              float halfW, float halfZ, int rgb, int light, int overlay) {
        if (pass != Pass.SOLID) return;
        strutAlphaUv(vc, pose, x0, y0, z0, x1, y1, z1, halfW, halfZ, rgb, 255, light, overlay,
                Tile.CLEAN.u0, Tile.CLEAN.v0, Tile.CLEAN.u1, Tile.CLEAN.v1);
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
