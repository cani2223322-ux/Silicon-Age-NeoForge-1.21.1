package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * First-person renderer for Silicon Age 3D Energy Blades and 3D Energy Bows:
 * clean vanilla diamond-sword / vanilla-bow style with NO custom 3D arms.
 * Grip/lower limb anchors naturally into the bottom-right (or bottom-left) screen edge
 * with full vanilla equip, swing, and bow-draw animations.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class FirstPersonWeaponHandSC {

    private static final long START_MS = Util.getMillis();

    private FirstPersonWeaponHandSC() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) return;
        if (player.isUsingItem()
                && player.getUseItem().getItem() instanceof ItemEnergyBowSC
                && event.getHand() != player.getUsedItemHand()) {
            event.setCanceled(true);
            return;
        }

        ItemStack stack = event.getItemStack();
        boolean isGreatsword = stack.getItem() instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC;
        boolean isBlade = !isGreatsword && stack.getItem() instanceof ItemBladeSC;
        boolean isBow = stack.getItem() instanceof ItemEnergyBowSC;
        boolean isDrill = stack.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
        boolean isSaw = stack.getItem() instanceof com.sc.item.PoweredMiningToolsSC.ItemSawSC;
        if (!isGreatsword && !isBlade && !isBow && !isDrill && !isSaw) return;

        event.setCanceled(true);

        HumanoidArm mainArm = player.getMainArm();
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        float side = right ? 1.0F : -1.0F;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        boolean digging = event.getSwingProgress() > 0.0F
                || (mc.gameMode != null && mc.gameMode.isDestroying() && event.getHand() == InteractionHand.MAIN_HAND);
        float spinBoost = digging ? 4.5F : 1.0F;

        if (isGreatsword) {
            renderFirstPersonGreatsword(player, stack, event.getHand(), pose, buffer, packedLight, right, side,
                    event.getEquipProgress(), event.getSwingProgress());
        } else if (isBlade) {
            renderFirstPersonBlade(stack, pose, buffer, packedLight, right, side,
                    event.getEquipProgress(), event.getSwingProgress());
        } else if (isBow) {
            renderFirstPersonBow(player, stack, (ItemEnergyBowSC) stack.getItem(), event.getHand(),
                    pose, buffer, packedLight, right, side,
                    event.getEquipProgress(), event.getSwingProgress(), event.getPartialTick());
        } else if (isDrill) {
            renderFirstPersonDrill(stack, digging, spinBoost, pose, buffer, packedLight, right, side,
                    event.getEquipProgress(), event.getSwingProgress());
        } else {
            renderFirstPersonSaw(stack, digging, spinBoost, pose, buffer, packedLight, right, side,
                    event.getEquipProgress(), event.getSwingProgress());
        }
    }

    private static void renderFirstPersonGreatsword(
            AbstractClientPlayer player, ItemStack stack, InteractionHand hand,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            boolean right, float side, float equipProgress, float swing
    ) {
        boolean guarding = player.isUsingItem() && player.getUsedItemHand() == hand;
        pose.pushPose();
        try {
            float s;
            if (guarding) {
                // Heroic horizontal claymore guard stance across lower-center screen (flat blade facing viewer)
                pose.translate(side * 0.28F, -0.18F, -0.78F);
                pose.mulPose(Axis.ZP.rotationDegrees(side * 68.0F));
                pose.mulPose(Axis.YP.rotationDegrees(side * 12.0F));
                pose.mulPose(Axis.XP.rotationDegrees(-10.0F));
                s = 0.025F;
                pose.scale(s, s, s);
                pose.translate(0.0F, -6.0F, 0.0F);
            } else {
                // Full claymore silhouette visible: pommel/guard ring, plates, pylons & tip cleanly framed
                pose.translate(side * 0.46F, -0.32F - 0.60F * equipProgress, -0.84F);
                float f = Mth.sin(swing * swing * (float) Math.PI);
                float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
                pose.translate(
                        side * (-0.38F * f1),
                        0.16F * Mth.sin(Mth.sqrt(swing) * ((float) Math.PI * 2.0F)),
                        -0.22F * Mth.sin(swing * (float) Math.PI)
                );
                pose.mulPose(Axis.YP.rotationDegrees(side * (-26.0F * f + 48.0F * f1)));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (-28.0F * f1)));
                pose.mulPose(Axis.XP.rotationDegrees(-82.0F * f1));

                pose.mulPose(Axis.ZP.rotationDegrees(side * -18.0F));
                pose.mulPose(Axis.YP.rotationDegrees(right ? 106.0F : 74.0F));
                pose.mulPose(Axis.XP.rotationDegrees(side * -6.0F));
                s = 0.024F;
                pose.scale(s, s, s);
                pose.translate(0.0F, 2.0F, 0.0F);
            }
            EnergyGreatswordRendererSC.renderDirect(stack, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }

    private static void renderFirstPersonBlade(
            ItemStack stack, PoseStack pose, MultiBufferSource buffer, int packedLight,
            boolean right, float side, float equipProgress, float swing
    ) {
        pose.pushPose();
        try {
            // Vanilla bottom-right / bottom-left framing: grip enters screen edge, ring & blade fill view cleanly
            pose.translate(side * 0.50F, -0.44F - 0.60F * equipProgress, -0.74F);

            // Classic vanilla attack swing arc (ItemInHandRenderer.applyItemArmAttackTransform)
            float f = Mth.sin(swing * swing * (float) Math.PI);
            float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
            pose.translate(
                    side * (-0.34F * f1),
                    0.18F * Mth.sin(Mth.sqrt(swing) * ((float) Math.PI * 2.0F)),
                    -0.20F * Mth.sin(swing * (float) Math.PI)
            );
            pose.mulPose(Axis.YP.rotationDegrees(side * (-20.0F * f + 38.0F * f1)));
            pose.mulPose(Axis.ZP.rotationDegrees(side * (-20.0F * f1)));
            pose.mulPose(Axis.XP.rotationDegrees(-74.0F * f1));

            // Diagonal sword tilt + heroic 3/4 flat-face angle toward player
            pose.mulPose(Axis.ZP.rotationDegrees(side * -16.0F));
            pose.mulPose(Axis.YP.rotationDegrees(right ? 106.0F : 74.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-4.0F));

            float s = 0.040F;
            pose.scale(s, s, s);
            pose.translate(0.0F, 2.80F, 0.0F);
            EnergyBladeRendererSC.renderDirect(stack, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }

    private static void renderFirstPersonBow(
            AbstractClientPlayer player, ItemStack stack, ItemEnergyBowSC bow, InteractionHand hand,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            boolean right, float side, float equipProgress, float swing, float partialTick
    ) {
        boolean drawing = player.isUsingItem() && player.getUsedItemHand() == hand;
        float pull = drawing
                ? ItemEnergyBowSC.getDrawProgress(player.getUseItem(), player, partialTick)
                : 0.0F;
        float time = (float) ((Util.getMillis() - START_MS) * 0.001D);
        float jitterX = pull >= 0.94F ? (float) Math.sin(time * 54.0F) * 0.0022F : 0.0F;
        float jitterY = pull >= 0.94F ? (float) Math.cos(time * 47.0F) * 0.0022F : 0.0F;

        pose.pushPose();
        try {
            // Idle: large lower-right framing with bottom limb touching screen edge; draw pulls smoothly to aim
            pose.translate(
                    side * (0.52F - 0.22F * pull) + jitterX,
                    -0.22F + 0.12F * pull - 0.60F * equipProgress + jitterY,
                    -0.74F + 0.06F * pull
            );
            // Light vanilla left-click swing arc when idle
            if (!drawing && swing > 0.0F) {
                float f = Mth.sin(swing * swing * (float) Math.PI);
                float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
                pose.translate(side * (-0.20F * f1), 0.10F * f1, -0.10F * f);
                pose.mulPose(Axis.YP.rotationDegrees(side * (-12.0F * f + 24.0F * f1)));
                pose.mulPose(Axis.XP.rotationDegrees(-32.0F * f1));
            }
            pose.mulPose(Axis.ZP.rotationDegrees(side * (-8.0F + 6.0F * pull)));
            pose.mulPose(Axis.YP.rotationDegrees(right ? (104.0F - 12.0F * pull) : (76.0F + 12.0F * pull)));
            pose.mulPose(Axis.XP.rotationDegrees(-4.0F + 4.0F * pull));

            float s = 0.042F;
            pose.scale(s, s, s);
            pose.translate(-EnergyBowRendererSC.gripOffsetX(bow.getBowType()) * 0.45F, 0.0F, 0.0F);
            EnergyBowRendererSC.renderDirect(stack, pull, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }

    private static void renderFirstPersonDrill(
            ItemStack stack, boolean digging, float spinBoost,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            boolean right, float side, float equipProgress, float swing
    ) {
        float time = (float) ((Util.getMillis() - START_MS) * 0.001D);
        float vibX = digging ? (float) Math.sin(time * 58.0F) * 0.008F : 0.0F;
        float vibY = digging ? (float) Math.cos(time * 67.0F) * 0.008F : 0.0F;
        float vibZ = digging ? (float) Math.sin(time * 52.0F) * 0.012F : 0.0F;
        pose.pushPose();
        try {
            // Heavy armored siege jack-drill aimed forward toward the crosshair from lower-right/left
            pose.translate(side * 0.44F + vibX, -0.34F - 0.55F * equipProgress + vibY, -0.78F + vibZ);
            if (swing > 0.0F) {
                float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
                pose.translate(side * (-0.08F * f1), 0.05F * f1, -0.14F * f1);
            }
            pose.mulPose(Axis.XP.rotationDegrees(-62.0F));
            pose.mulPose(Axis.YP.rotationDegrees(right ? 26.0F : -26.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(side * 12.0F));
            float s = 0.0255F;
            pose.scale(s, s, s);
            pose.translate(0.0F, 3.5F, 0.0F);
            EnergyDrillRendererSC.renderDirect(stack, spinBoost, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }

    private static void renderFirstPersonSaw(
            ItemStack stack, boolean digging, float spinBoost,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            boolean right, float side, float equipProgress, float swing
    ) {
        float time = (float) ((Util.getMillis() - START_MS) * 0.001D);
        float vibX = digging ? (float) Math.sin(time * 62.0F) * 0.007F : 0.0F;
        float vibY = digging ? (float) Math.cos(time * 74.0F) * 0.009F : 0.0F;
        pose.pushPose();
        try {
            // Bio-Conduit chainsaw held naturally from lower-right/left edge with running bar angled forward
            pose.translate(side * 0.46F + vibX, -0.34F - 0.55F * equipProgress + vibY, -0.76F);
            if (swing > 0.0F) {
                float f = Mth.sin(swing * swing * (float) Math.PI);
                float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
                pose.translate(side * (-0.22F * f1), 0.12F * f1, -0.16F * f1);
                pose.mulPose(Axis.YP.rotationDegrees(side * (-14.0F * f + 24.0F * f1)));
                pose.mulPose(Axis.XP.rotationDegrees(-26.0F * f1));
            }
            pose.mulPose(Axis.XP.rotationDegrees(-54.0F));
            pose.mulPose(Axis.YP.rotationDegrees(right ? 46.0F : 134.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(side * 12.0F));
            float s = 0.026F;
            pose.scale(s, s, s);
            pose.translate(0.0F, 3.0F, 0.0F);
            EnergySawRendererSC.renderDirect(stack, spinBoost, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
        } finally {
            pose.popPose();
        }
    }
}
