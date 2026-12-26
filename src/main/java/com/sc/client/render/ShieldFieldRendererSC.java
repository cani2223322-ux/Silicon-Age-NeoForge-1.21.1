package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.equipment.ShieldType;
import com.sc.item.EnergyShieldSC;
import com.sc.item.EnergyShieldSC.ItemEnergyShieldSC;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Shader-safe 3D renderer for the Energy Shield's "Energy Field" chip (T3+ Exo / Singular).
 * Renders a translucent pulsing force-field sphere with animated wave shading and meridian/parallel
 * energy lines around any player carrying an active Energy Field shield.
 * Pure PoseStack + RenderType.lightning() + RenderType.lines(), zero legacy fixed-function calls.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class ShieldFieldRendererSC {

    private ShieldFieldRendererSC() {}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = (mc.level.getGameTime() % 100000L) + partialTick;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        boolean drewAny = false;
        poseStack.pushPose();
        try {
            poseStack.translate(-cam.x, -cam.y, -cam.z);
            PoseStack.Pose pose = poseStack.last();

            java.util.List<Player> activePlayers = new java.util.ArrayList<>();
            for (Player player : mc.level.players()) {
                if (!player.isAlive() || player.isSpectator()) continue;
                if (!findLiveFieldShield(player).isEmpty()) {
                    activePlayers.add(player);
                }
            }
            if (!activePlayers.isEmpty()) {
                drewAny = true;
                // Pass 1: translucent force-field spheres
                VertexConsumer quads = buffers.getBuffer(RenderType.lightning());
                for (Player player : activePlayers) {
                    ItemStack shield = findLiveFieldShield(player);
                    if (shield.isEmpty()) continue;
                    ItemEnergyShieldSC sh = (ItemEnergyShieldSC) shield.getItem();
                    double rad = EnergyShieldSC.getFieldRadius(shield);
                    boolean priv = EnergyShieldSC.isFieldPrivate(shield);
                    boolean singular = sh.getShieldType() == ShieldType.SINGULAR;
                    Vec3 center = player.getPosition(partialTick).add(0.0, 1.0, 0.0);
                    int shellRgb = priv ? 0xFF4F64 : (singular ? 0xB86BFF : 0x48F0C4);
                    float sr = ((shellRgb >> 16) & 0xFF) / 255.0F;
                    float sg = ((shellRgb >> 8) & 0xFF) / 255.0F;
                    float sb = (shellRgb & 0xFF) / 255.0F;
                    float baseAlpha = 0.105F + 0.035F * (float) Math.sin(time * 0.11F);
                    drawSphereFaces(quads, pose, center.x, center.y, center.z, rad, sr, sg, sb, baseAlpha, time);
                }

                // Pass 2: meridian/parallel energy lines
                VertexConsumer lines = buffers.getBuffer(RenderType.lines());
                for (Player player : activePlayers) {
                    ItemStack shield = findLiveFieldShield(player);
                    if (shield.isEmpty()) continue;
                    ItemEnergyShieldSC sh = (ItemEnergyShieldSC) shield.getItem();
                    double rad = EnergyShieldSC.getFieldRadius(shield);
                    boolean priv = EnergyShieldSC.isFieldPrivate(shield);
                    boolean singular = sh.getShieldType() == ShieldType.SINGULAR;
                    Vec3 center = player.getPosition(partialTick).add(0.0, 1.0, 0.0);
                    int lineRgb = priv ? 0xFFB84D : (singular ? 0xE6A8FF : 0x7CF8FF);
                    float lr = ((lineRgb >> 16) & 0xFF) / 255.0F;
                    float lg = ((lineRgb >> 8) & 0xFF) / 255.0F;
                    float lb = (lineRgb & 0xFF) / 255.0F;
                    float lineAlpha = 0.55F + 0.18F * (float) Math.sin(time * 0.14F);
                    drawSphereGrid(lines, pose, center.x, center.y, center.z, rad, lr, lg, lb, lineAlpha, time);
                }
            }
        } finally {
            poseStack.popPose();
        }

        if (drewAny) {
            buffers.endBatch(RenderType.lightning());
            buffers.endBatch(RenderType.lines());
        }
    }

    private static ItemStack findLiveFieldShield(Player p) {
        ItemStack off = p.getOffhandItem();
        if (EnergyShieldSC.isEnergyFieldLive(off)) return off;
        ItemStack main = p.getMainHandItem();
        if (EnergyShieldSC.isEnergyFieldLive(main)) return main;
        return ItemStack.EMPTY;
    }

    private static void drawSphereFaces(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad,
            float r, float g, float b, float baseA, float time
    ) {
        int lat = 10, lon = 20;
        for (int i = 0; i < lat; i++) {
            double a0 = Math.PI * i / lat - Math.PI * 0.5D;
            double a1 = Math.PI * (i + 1) / lat - Math.PI * 0.5D;
            for (int j = 0; j < lon; j++) {
                double b0 = 2.0D * Math.PI * j / lon;
                double b1 = 2.0D * Math.PI * (j + 1) / lon;
                emitSphereVertex(vc, pose, cx, cy, cz, rad, a0, b0, r, g, b, baseA, time);
                emitSphereVertex(vc, pose, cx, cy, cz, rad, a1, b0, r, g, b, baseA, time);
                emitSphereVertex(vc, pose, cx, cy, cz, rad, a1, b1, r, g, b, baseA, time);
                emitSphereVertex(vc, pose, cx, cy, cz, rad, a0, b1, r, g, b, baseA, time);
            }
        }
    }

    private static void emitSphereVertex(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad,
            double lat, double lon,
            float r, float g, float b, float baseA, float time
    ) {
        double c = Math.cos(lat);
        double vx = cx + rad * c * Math.cos(lon);
        double vy = cy + rad * Math.sin(lat);
        double vz = cz + rad * c * Math.sin(lon);
        float wave = 0.5F + 0.5F * (float) Math.sin(vy * 0.6D - time * 0.16D);
        float a = Math.clamp(baseA * (0.55F + 0.95F * wave), 0.03F, 0.45F);
        vc.addVertex(pose, (float) vx, (float) vy, (float) vz).setColor(r, g, b, a);
    }

    private static void drawSphereGrid(
            VertexConsumer vc, PoseStack.Pose pose,
            double cx, double cy, double cz, double rad,
            float r, float g, float b, float a, float time
    ) {
        double rot = time * 0.025D;
        // 3 horizontal rings: equator + upper/lower parallels
        double[] lats = {-0.62D, 0.0D, 0.62D};
        int segs = 28;
        for (double lat : lats) {
            double ringR = rad * Math.cos(lat);
            double yy = cy + rad * Math.sin(lat);
            float ra = lat == 0.0D ? Math.min(1.0F, a + 0.15F) : a * 0.72F;
            for (int i = 0; i < segs; i++) {
                double t0 = rot + 2.0D * Math.PI * i / segs;
                double t1 = rot + 2.0D * Math.PI * (i + 1) / segs;
                drawLine(vc, pose,
                        cx + ringR * Math.cos(t0), yy, cz + ringR * Math.sin(t0),
                        cx + ringR * Math.cos(t1), yy, cz + ringR * Math.sin(t1),
                        r, g, b, ra);
            }
        }
        // 4 rotating meridians
        int meridians = 4;
        int mSegs = 20;
        for (int m = 0; m < meridians; m++) {
            double lon = rot * 0.6D + Math.PI * m / meridians;
            double cosL = Math.cos(lon);
            double sinL = Math.sin(lon);
            for (int i = 0; i < mSegs; i++) {
                double a0 = 2.0D * Math.PI * i / mSegs;
                double a1 = 2.0D * Math.PI * (i + 1) / mSegs;
                drawLine(vc, pose,
                        cx + rad * Math.cos(a0) * cosL, cy + rad * Math.sin(a0), cz + rad * Math.cos(a0) * sinL,
                        cx + rad * Math.cos(a1) * cosL, cy + rad * Math.sin(a1), cz + rad * Math.cos(a1) * sinL,
                        r, g, b, a * 0.65F);
            }
        }
    }

    private static void drawLine(
            VertexConsumer vc, PoseStack.Pose pose,
            double x0, double y0, double z0,
            double x1, double y1, double z1,
            float r, float g, float b, float a
    ) {
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) return;
        float nx = (float) (dx / len), ny = (float) (dy / len), nz = (float) (dz / len);
        vc.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
    }
}
