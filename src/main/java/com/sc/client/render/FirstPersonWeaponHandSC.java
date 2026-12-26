package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHandEvent;

/**
 * First-person renderer for Silicon Age 3D Energy Blades and 3D Energy Bows (Variant 1):
 * renders the player's real 3D arm (skin + sleeve + live worn Silicon Age armor forearm & glow)
 * rigidly anchored to the weapon's grip in one shared PoseStack, plus the second hand gripping
 * the bowstring while drawing. Pure PoseStack + strict sequential MultiBufferSource passes.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class FirstPersonWeaponHandSC {

    private FirstPersonWeaponHandSC() {}

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        ItemStack stack = event.getItemStack();
        boolean isBlade = stack.getItem() instanceof ItemBladeSC;
        boolean isBow = stack.getItem() instanceof ItemEnergyBowSC;
        if (!isBlade && !isBow) return;

        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) return;

        event.setCanceled(true);

        HumanoidArm mainArm = player.getMainArm();
        HumanoidArm arm = event.getHand() == InteractionHand.MAIN_HAND ? mainArm : mainArm.getOpposite();
        boolean right = arm == HumanoidArm.RIGHT;
        float side = right ? 1.0F : -1.0F;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        if (isBlade) {
            renderFirstPersonBlade(player, stack, (ItemBladeSC) stack.getItem(),
                    pose, buffer, packedLight, arm, right, side,
                    event.getEquipProgress(), event.getSwingProgress());
        } else {
            renderFirstPersonBow(player, stack, (ItemEnergyBowSC) stack.getItem(),
                    pose, buffer, packedLight, arm, right, side,
                    event.getEquipProgress(), event.getPartialTick());
        }
    }

    private static void renderFirstPersonBlade(
            AbstractClientPlayer player, ItemStack stack, ItemBladeSC blade,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            HumanoidArm arm, boolean right, float side,
            float equipProgress, float swing
    ) {
        pose.pushPose();
        try {
            // Natural close FPS fist anchor at lower-right (or lower-left)
            pose.translate(side * 0.44F, -0.34F - 0.55F * equipProgress, -0.68F);

            // Smooth attack swing arc shared rigidly by both arm and blade
            float f = Mth.sin(swing * swing * (float) Math.PI);
            float f1 = Mth.sin(Mth.sqrt(swing) * (float) Math.PI);
            pose.translate(
                    side * (-0.26F * f1),
                    0.14F * Mth.sin(Mth.sqrt(swing) * ((float) Math.PI * 2.0F)),
                    -0.18F * Mth.sin(swing * (float) Math.PI)
            );
            pose.mulPose(Axis.YP.rotationDegrees(side * (-18.0F * f + 32.0F * f1)));
            pose.mulPose(Axis.ZP.rotationDegrees(side * (-22.0F * f1)));
            pose.mulPose(Axis.XP.rotationDegrees(-58.0F * f1));

            // Player 3D arm + worn armor forearm anchored with fist at (0, 0, 0)
            if (!player.isInvisible()) {
                renderAnchoredArm(pose, buffer, packedLight, player, arm, -62.0F, side * 16.0F, side * 18.0F);
            }

            // 3D Energy Blade anchored with its grip center at the exact same (0, 0, 0)
            pose.pushPose();
            try {
                pose.mulPose(Axis.YP.rotationDegrees(right ? 112.0F : 68.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(-14.0F));
                pose.mulPose(Axis.XP.rotationDegrees(-4.0F));
                float s = 0.036F;
                pose.scale(s, s, s);
                pose.translate(0.0F, -EnergyBladeRendererSC.gripOffsetY(blade.getBladeType()), 0.0F);
                EnergyBladeRendererSC.renderDirect(stack, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);
            } finally {
                pose.popPose();
            }
        } finally {
            pose.popPose();
        }
    }

    private static void renderFirstPersonBow(
            AbstractClientPlayer player, ItemStack stack, ItemEnergyBowSC bow,
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            HumanoidArm arm, boolean right, float side,
            float equipProgress, float partialTick
    ) {
        float pull = (player.isUsingItem() && player.getUseItem() == stack)
                ? ItemEnergyBowSC.getDrawProgress(stack, player, partialTick)
                : 0.0F;
        float time = (Util.getMillis() % 100_000L) * 0.001F;
        float jitter = pull >= 0.94F ? (float) Math.sin(time * 52.0F) * 0.0022F : 0.0F;

        float yawDeg = right ? (108.0F - 14.0F * pull) : (72.0F + 14.0F * pull);
        float rollDeg = -6.0F + 4.0F * pull;
        float pitchDeg = -4.0F + 4.0F * pull;

        pose.pushPose();
        try {
            // Natural close FPS fist anchor holding the bow riser
            pose.translate(
                    side * (0.44F - 0.14F * pull) + jitter,
                    -0.16F + 0.06F * pull - 0.55F * equipProgress,
                    -0.74F - 0.06F * pull
            );

            // Holding 3D arm + worn armor forearm anchored with fist at (0, 0, 0)
            if (!player.isInvisible()) {
                renderAnchoredArm(pose, buffer, packedLight, player, arm, -68.0F, side * 14.0F, side * 22.0F);
            }

            // 3D Energy Bow anchored with its grip center at (0, 0, 0)
            pose.pushPose();
            try {
                pose.mulPose(Axis.YP.rotationDegrees(yawDeg));
                pose.mulPose(Axis.ZP.rotationDegrees(rollDeg));
                pose.mulPose(Axis.XP.rotationDegrees(pitchDeg));
                float s = 0.038F;
                pose.scale(s, s, s);
                pose.translate(-EnergyBowRendererSC.gripOffsetX(bow.getBowType()), 0.0F, 0.0F);
                EnergyBowRendererSC.renderDirect(stack, pull, pose, buffer, packedLight, OverlayTexture.NO_OVERLAY);

                // Drawing (opposite) 3D hand gripping the plasma bowstring at nockX while pulling
                if (pull > 0.05F && !player.isInvisible()) {
                    float nockX = EnergyBowRendererSC.tipX(bow.getBowType()) - 3.80F * pull;
                    pose.pushPose();
                    try {
                        pose.translate(nockX - 0.35F, 0.0F, 0.0F);
                        float inv = 1.0F / s;
                        pose.scale(inv, inv, inv);
                        pose.mulPose(Axis.XP.rotationDegrees(-pitchDeg));
                        pose.mulPose(Axis.ZP.rotationDegrees(-rollDeg));
                        pose.mulPose(Axis.YP.rotationDegrees(-yawDeg));
                        HumanoidArm drawArm = arm.getOpposite();
                        float drawSide = -side;
                        renderAnchoredArm(pose, buffer, packedLight, player, drawArm,
                                -66.0F, drawSide * 26.0F, drawSide * 18.0F);
                    } finally {
                        pose.popPose();
                    }
                }
            } finally {
                pose.popPose();
            }
        } finally {
            pose.popPose();
        }
    }

    /**
     * Renders the player's skin arm, outer skin sleeve, and worn Silicon Age armor forearm
     * with the fist centered cleanly at the current PoseStack origin (0, 0, 0).
     * Strict sequential MultiBufferSource passes.
     */
    private static void renderAnchoredArm(
            PoseStack pose, MultiBufferSource buffer, int packedLight,
            AbstractClientPlayer player, HumanoidArm arm,
            float xDeg, float yDeg, float zDeg
    ) {
        EntityRenderer<? super AbstractClientPlayer> er =
                Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (!(er instanceof PlayerRenderer pr)) return;

        PlayerModel<AbstractClientPlayer> pm = pr.getModel();
        ModelPart armPart = (arm == HumanoidArm.RIGHT) ? pm.rightArm : pm.leftArm;
        ModelPart sleevePart = (arm == HumanoidArm.RIGHT) ? pm.rightSleeve : pm.leftSleeve;

        boolean slim = player.getSkin().model() == PlayerSkin.Model.SLIM;
        float centerX = (arm == HumanoidArm.RIGHT) ? (slim ? -0.5F : -1.0F) : (slim ? 0.5F : 1.0F);
        ResourceLocation skin = player.getSkin().texture();

        PartPose savedArm = armPart.storePose();
        PartPose savedSleeve = sleevePart.storePose();
        boolean visArm = armPart.visible;
        boolean visSleeve = sleevePart.visible;

        pose.pushPose();
        try {
            pose.mulPose(Axis.ZP.rotationDegrees(zDeg));
            pose.mulPose(Axis.XP.rotationDegrees(xDeg));
            pose.mulPose(Axis.YP.rotationDegrees(yDeg));
            // Shift model arm so fist bottom center sits precisely at origin (0, 0, 0)
            pose.translate(-centerX / 16.0F, -8.5F / 16.0F, 0.0F);

            armPart.loadPose(PartPose.ZERO);
            sleevePart.loadPose(PartPose.ZERO);
            armPart.visible = true;
            sleevePart.visible = true;

            // Pass 1: base player skin arm
            armPart.render(pose, buffer.getBuffer(RenderType.entitySolid(skin)),
                    packedLight, OverlayTexture.NO_OVERLAY);
            // Pass 2: player outer skin sleeve
            sleevePart.render(pose, buffer.getBuffer(RenderType.entityTranslucent(skin)),
                    packedLight, OverlayTexture.NO_OVERLAY);
            // Pass 3+4: worn Silicon Age armor forearm + animated glow (if wearing chestplate)
            ArmorModelAndRendererSC.renderFirstPersonArmorArm(pose, buffer, packedLight, player, arm, slim);
        } finally {
            armPart.loadPose(savedArm);
            sleevePart.loadPose(savedSleeve);
            armPart.visible = visArm;
            sleevePart.visible = visSleeve;
            pose.popPose();
        }
    }
}
