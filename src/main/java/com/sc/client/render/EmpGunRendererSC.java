package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.sc.SiliconAgeMod;
import com.sc.item.EmpEquipmentSC.EmpMode;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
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
 * 1.7.10-canonical 3D item renderer for PE-1 / PE-1M ("Siphon-Capsule" model from RenderEmpGunSC):
 * steel body, rear sight rail, energy capsule inside a 6-bar cage between two brass rings
 * (PE-1M adds a second pair of copper rings and a brass band on the needle), front cooling vents,
 * needle emitter between two claws, side copper cable, 3+3 blinking LEDs, wrapped grip with
 * guard and brass trigger. Pure PoseStack + VertexConsumer (shader-safe and Sodium-safe).
 */
public final class EmpGunRendererSC extends BlockEntityWithoutLevelRenderer {

    private static EmpGunRendererSC instance;

    private static final ResourceLocation WHITE_TEX = SiliconAgeMod.id("textures/misc/white_pixel.png");

    // Canonical 1.7.10 palette
    private static final int STEEL = 0xB2BAC6;
    private static final int STEEL_D = 0x787F8C;
    private static final int GUN = 0x4E535E;
    private static final int GUN_D = 0x383C44;
    private static final int COPPER = 0xD68040;
    private static final int BRASS = 0xE0BA5C;
    private static final int WRAP = 0x423C38;
    private static final int WRAP_D = 0x322E2B;
    private static final int GLASS = 0x2A3038;
    private static final int LED = 0xF0FFF0;
    private static final int LED_OFF = 0x506050;

    private static final float CAP_X0 = 2.85F;
    private static final float CAP_X1 = 5.55F;
    private static final float CAP_Y = 1.0F;
    private static final float CAP_R = 1.1F;
    private static final float BAND = 0.27F;
    private static final float NEEDLE_Y = 0.9F;
    private static final float MID_X = 5.8F;
    private static final float FOOT_Y = -3.4F;

    private EmpGunRendererSC() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static EmpGunRendererSC getInstance() {
        if (instance == null) {
            instance = new EmpGunRendererSC();
        }
        return instance;
    }

    private static int modeRgb(EmpMode mode) {
        return switch (mode) {
            case POINT -> 0x55CCFF;
            case PULSE -> 0xB855FF;
            case SIPHON -> 0x55FF99;
        };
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
        if (!(stack.getItem() instanceof ItemEmpGunSC gun)) return;

        EmpMode mode = gun.getMode(stack);
        int rgb = modeRgb(mode);
        long maxEu = Math.max(1L, gun.getMaxEnergy(stack));
        float fill = Math.clamp((float) gun.getEnergy(stack) / (float) maxEu, 0.0F, 1.0F);
        boolean upgraded = gun.isModernised();
        long ms = Util.getMillis();

        Minecraft mc = Minecraft.getInstance();
        boolean firstPerson = ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        boolean streaming = firstPerson && mc.player != null && EmpFxRendererSC.isStreamingFor(mc.player.getId());
        boolean overheating = gun.getHeatPercent(stack) >= 65;

        poseStack.pushPose();
        try {
            applyPose(poseStack, ctx);
            PoseStack.Pose pose = poseStack.last();

            // 1. World-lit metallic body, rings, cage, claws, cable, wrapped grip
            VertexConsumer solid = buffer.getBuffer(RenderType.entitySolid(WHITE_TEX));
            drawSolid(solid, pose, rgb, fill, upgraded, packedLight, packedOverlay);

            // 2. Full-bright glowing capsule, needle tip, and side LEDs
            VertexConsumer glow = buffer.getBuffer(RenderType.entityCutoutNoCull(WHITE_TEX));
            drawGlow(glow, pose, rgb, fill, streaming, overheating, ms, packedOverlay);
        } finally {
            poseStack.popPose();
        }
    }

    private static void applyPose(PoseStack ps, ItemDisplayContext ctx) {
        switch (ctx) {
            case FIRST_PERSON_RIGHT_HAND -> {
                ps.translate(0.58F, 0.42F, 0.56F);
                ps.mulPose(Axis.YP.rotationDegrees(96.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(4.0F));
                ps.scale(0.088F, 0.088F, 0.088F);
                ps.translate(-2.4F, 0.4F, 0.0F);
            }
            case FIRST_PERSON_LEFT_HAND -> {
                ps.translate(0.42F, 0.42F, 0.56F);
                ps.mulPose(Axis.YP.rotationDegrees(84.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(4.0F));
                ps.scale(0.088F, 0.088F, 0.088F);
                ps.translate(-2.4F, 0.4F, 0.0F);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                ps.translate(0.50F, 0.46F, 0.56F);
                ps.mulPose(Axis.YP.rotationDegrees(90.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(10.0F));
                ps.scale(0.068F, 0.068F, 0.068F);
                ps.translate(-1.8F, 1.0F, 0.0F);
            }
            case GUI -> {
                ps.translate(0.50F, 0.47F, 0.50F);
                ps.mulPose(Axis.XP.rotationDegrees(22.0F));
                ps.mulPose(Axis.YP.rotationDegrees(-20.0F));
                ps.mulPose(Axis.ZP.rotationDegrees(14.0F));
                ps.scale(0.080F, 0.080F, 0.080F);
                ps.translate(-MID_X, 0.5F, 0.0F);
            }
            case GROUND -> {
                ps.translate(0.50F, 0.30F, 0.50F);
                ps.scale(0.062F, 0.062F, 0.062F);
                ps.translate(-MID_X, -FOOT_Y, 0.0F);
            }
            case FIXED -> {
                ps.translate(0.50F, 0.48F, 0.50F);
                ps.mulPose(Axis.YP.rotationDegrees(180.0F));
                ps.scale(0.078F, 0.078F, 0.078F);
                ps.translate(-MID_X, 0.5F, 0.0F);
            }
            default -> {
                ps.translate(0.50F, 0.45F, 0.50F);
                ps.scale(0.072F, 0.072F, 0.072F);
                ps.translate(-MID_X, 0.5F, 0.0F);
            }
        }
    }

    private static float fillEnd(float fill) {
        if (fill <= 0.0F) return CAP_X0;
        return CAP_X0 + Math.max(0.12F, (CAP_X1 - CAP_X0) * fill);
    }

    private static void drawSolid(
            VertexConsumer vc, PoseStack.Pose pose, int modeRgb, float fill, boolean upgraded, int light, int overlay
    ) {
        // Steel main body & rear sight rail
        box(vc, pose, 0.0F, 0.0F, -0.9F, 8.5F, 1.8F, 0.9F, STEEL, light, overlay);
        box(vc, pose, 0.4F, 1.8F, -0.35F, 2.3F, 2.05F, 0.35F, STEEL_D, light, overlay);

        // Empty portion of the energy capsule (dark tinted glass)
        float fillEnd = fillEnd(fill);
        if (fillEnd < CAP_X1) {
            cylX(vc, pose, fillEnd, CAP_X1, CAP_Y, 0.0F, CAP_R, CAP_R, 18, false, mix(GLASS, modeRgb, 0.18F), light, overlay);
        }

        // 6-bar protective cage around capsule
        for (int k = 0; k < 6; k++) {
            double a = 2.0 * Math.PI * (k + 0.5) / 6.0;
            cylX(vc, pose, 2.8F, 5.6F, CAP_Y + 1.22F * (float) Math.cos(a), 1.22F * (float) Math.sin(a),
                    0.1F, 0.1F, 6, true, STEEL_D, light, overlay);
        }

        // Brass compression rings
        cylX(vc, pose, 2.5F, CAP_X0, CAP_Y, 0.0F, 1.4F, 1.4F, 18, true, BRASS, light, overlay);
        cylX(vc, pose, CAP_X1, 5.9F, CAP_Y, 0.0F, 1.4F, 1.4F, 18, true, BRASS, light, overlay);

        // PE-1M upgraded copper rings
        if (upgraded) {
            cylX(vc, pose, 2.1F, 2.4F, CAP_Y, 0.0F, 1.28F, 1.28F, 18, true, COPPER, light, overlay);
            cylX(vc, pose, 6.0F, 6.3F, CAP_Y, 0.0F, 1.28F, 1.28F, 18, true, COPPER, light, overlay);
        }

        // 4 front cooling vents
        for (int i = 0; i < 4; i++) {
            box(vc, pose, 6.4F + i * 0.5F, 1.8F, -0.6F, 6.65F + i * 0.5F, 2.05F, 0.6F, GUN, light, overlay);
        }

        // Needle emitter base & collar
        cylX(vc, pose, 8.5F, 10.2F, NEEDLE_Y, 0.0F, 0.45F, 0.45F, 12, true, GUN_D, light, overlay);
        cylX(vc, pose, 9.0F, 9.3F, NEEDLE_Y, 0.0F, 0.52F, 0.52F, 12, true, upgraded ? BRASS : GUN, light, overlay);
        if (fill <= 0.0F) {
            cylX(vc, pose, 10.2F, 11.6F, NEEDLE_Y, 0.0F, 0.18F, 0.05F, 8, true, GUN, light, overlay);
        }

        // Upper and lower emitter claws
        for (int s = -1; s <= 1; s += 2) {
            box(vc, pose, 9.6F, NEEDLE_Y + s * 0.6F, -0.2F, 10.4F, NEEDLE_Y + s * 1.3F, 0.2F, STEEL, light, overlay);
            box(vc, pose, 10.4F, NEEDLE_Y + s * 1.3F, -0.2F, 11.4F, NEEDLE_Y + s * 1.6F, 0.2F, STEEL, light, overlay);
            box(vc, pose, 11.2F, NEEDLE_Y + s * 0.9F, -0.2F, 11.6F, NEEDLE_Y + s * 1.6F, 0.2F, STEEL, light, overlay);
        }

        // Side copper power conduit from capsule to grip
        float[][] cable = {{3.5F, -0.05F}, {3.15F, -0.3F}, {2.8F, -0.5F}, {2.5F, -0.68F}, {2.25F, -0.85F}};
        for (float[] c : cable) {
            box(vc, pose, c[0] - 0.14F, c[1] - 0.14F, -0.78F, c[0] + 0.14F, c[1] + 0.14F, -0.52F, COPPER, light, overlay);
        }

        // Wrapped ergonomic grip, 3 wrap bands, trigger guard & brass trigger
        box(vc, pose, 1.0F, FOOT_Y, -0.55F, 2.3F, 0.0F, 0.55F, WRAP, light, overlay);
        for (int i = 1; i <= 3; i++) {
            float y = -0.8F * i;
            box(vc, pose, 0.95F, y - 0.15F, -0.6F, 2.35F, y + 0.15F, 0.6F, WRAP_D, light, overlay);
        }
        box(vc, pose, 2.3F, -1.6F, -0.25F, 3.6F, -1.4F, 0.25F, GUN_D, light, overlay);
        box(vc, pose, 3.4F, -1.6F, -0.25F, 3.6F, -0.2F, 0.25F, GUN_D, light, overlay);
        box(vc, pose, 2.6F, -1.0F, -0.12F, 2.8F, -0.1F, 0.12F, BRASS, light, overlay);
    }

    private static void drawGlow(
            VertexConsumer vc, PoseStack.Pose pose, int modeRgb, float fill,
            boolean streaming, boolean overheating, long ms, int overlay
    ) {
        int full = LightTexture.FULL_BRIGHT;
        float end = fillEnd(fill);
        int n = (int) Math.ceil((end - CAP_X0) / BAND - 1e-3);
        for (int i = 0; i < n; i++) {
            float x0 = CAP_X0 + i * BAND;
            float x1 = Math.min(end, x0 + BAND);
            float k = streaming
                    ? (0.82F + 0.35F * (float) Math.sin(x0 * 2.4 + ms * 0.012))
                    : (0.88F + 0.10F * (float) Math.sin(ms * 0.004 + x0));
            cylX(vc, pose, x0, x1, CAP_Y, 0.0F, CAP_R - 0.01F, CAP_R - 0.01F, 18,
                    i == 0 || x1 >= end, bright(modeRgb, k), full, overlay);
        }
        if (fill > 0.0F) {
            float k = streaming ? 1.15F : 0.92F + 0.08F * (float) Math.sin(ms * 0.008);
            cylX(vc, pose, 10.2F, 11.6F, NEEDLE_Y, 0.0F, 0.18F, 0.05F, 8, true, bright(modeRgb, k), full, overlay);
        }
        float[][] leds = {{3.4F, -0.1F, 0.95F}, {4.6F, -0.3F, 0.9F}, {4.0F, 0.1F, 0.98F}};
        for (int i = 0; i < leds.length; i++) {
            boolean on = fill > 0.0F && (!streaming || (ms / 120L + i) % 3 != 0);
            int ledCol = !on ? LED_OFF : (overheating && ((ms / 180L + i) & 1L) == 0L ? 0xFF5533 : LED);
            float[] l = leds[i];
            for (int side = -1; side <= 1; side += 2) {
                float z = l[2] * side;
                box(vc, pose, l[0] - 0.12F, l[1] - 0.12F, z - 0.12F, l[0] + 0.12F, l[1] + 0.12F, z + 0.12F,
                        ledCol, full, overlay);
            }
        }
    }

    // ---- Mesh helpers ----

    private static int bright(int rgb, float k) {
        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float b = (rgb & 255) / 255.0F;
        float over = Math.max(0.0F, k - 1.0F);
        float m = Math.min(k, 1.0F);
        int ri = Math.clamp((int) ((r * m + over) * 255.0F), 0, 255);
        int gi = Math.clamp((int) ((g * m + over) * 255.0F), 0, 255);
        int bi = Math.clamp((int) ((b * m + over) * 255.0F), 0, 255);
        return (ri << 16) | (gi << 8) | bi;
    }

    private static int mix(int a, int b, float f) {
        int r = (int) (((a >> 16) & 255) * (1.0F - f) + ((b >> 16) & 255) * f);
        int g = (int) (((a >> 8) & 255) * (1.0F - f) + ((b >> 8) & 255) * f);
        int bl = (int) ((a & 255) * (1.0F - f) + (b & 255) * f);
        return (r << 16) | (g << 8) | bl;
    }

    private static void vtx(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z,
                            int r, int g, int b, float nx, float ny, float nz, int light, int overlay) {
        vc.addVertex(pose, x, y, z)
                .setColor(r, g, b, 255)
                .setUv(0.5F, 0.5F)
                .setOverlay(overlay)
                .setLight(light)
                .setNormal(pose, nx, ny, nz);
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float y0, float z0,
                             float x1, float y1, float z1,
                             float x2, float y2, float z2,
                             float x3, float y3, float z3,
                             float nx, float ny, float nz, int rgb, int light, int overlay) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        vtx(vc, pose, x0, y0, z0, r, g, b, nx, ny, nz, light, overlay);
        vtx(vc, pose, x1, y1, z1, r, g, b, nx, ny, nz, light, overlay);
        vtx(vc, pose, x2, y2, z2, r, g, b, nx, ny, nz, light, overlay);
        vtx(vc, pose, x3, y3, z3, r, g, b, nx, ny, nz, light, overlay);
    }

    private static void box(VertexConsumer vc, PoseStack.Pose pose,
                            float xa, float ya, float za, float xb, float yb, float zb,
                            int rgb, int light, int overlay) {
        float x0 = Math.min(xa, xb), x1 = Math.max(xa, xb);
        float y0 = Math.min(ya, yb), y1 = Math.max(ya, yb);
        float z0 = Math.min(za, zb), z1 = Math.max(za, zb);
        quad(vc, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0F, 1F, 0F, rgb, light, overlay);
        quad(vc, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0F, -1F, 0F, rgb, light, overlay);
        quad(vc, pose, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, 0F, 0F, -1F, rgb, light, overlay);
        quad(vc, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0F, 0F, 1F, rgb, light, overlay);
        quad(vc, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1F, 0F, 0F, rgb, light, overlay);
        quad(vc, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1F, 0F, 0F, rgb, light, overlay);
    }

    private static void cylX(VertexConsumer vc, PoseStack.Pose pose,
                             float x0, float x1, float cy, float cz, float r0, float r1,
                             int n, boolean caps, int rgb, int light, int overlay) {
        int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
        for (int i = 0; i < n; i++) {
            double a0 = 2.0 * Math.PI * i / n;
            double a1 = 2.0 * Math.PI * (i + 1) / n;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            vtx(vc, pose, x0, cy + r0 * c0, cz + r0 * s0, r, g, b, 0F, c0, s0, light, overlay);
            vtx(vc, pose, x0, cy + r0 * c1, cz + r0 * s1, r, g, b, 0F, c1, s1, light, overlay);
            vtx(vc, pose, x1, cy + r1 * c1, cz + r1 * s1, r, g, b, 0F, c1, s1, light, overlay);
            vtx(vc, pose, x1, cy + r1 * c0, cz + r1 * s0, r, g, b, 0F, c0, s0, light, overlay);
            if (caps) {
                vtx(vc, pose, x0, cy, cz, r, g, b, -1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x0, cy + r0 * c1, cz + r0 * s1, r, g, b, -1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x0, cy + r0 * c0, cz + r0 * s0, r, g, b, -1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x0, cy, cz, r, g, b, -1F, 0F, 0F, light, overlay);

                vtx(vc, pose, x1, cy, cz, r, g, b, 1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x1, cy + r1 * c0, cz + r1 * s0, r, g, b, 1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x1, cy + r1 * c1, cz + r1 * s1, r, g, b, 1F, 0F, 0F, light, overlay);
                vtx(vc, pose, x1, cy, cz, r, g, b, 1F, 0F, 0F, light, overlay);
            }
        }
    }
}
