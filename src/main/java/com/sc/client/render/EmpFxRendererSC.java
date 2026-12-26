package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.network.SCNetwork;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 1.7.10-canonical 3D additive lightning and hexagonal shockwave ring renderer for PE-1 / PE-1M
 * (EmpFxSC parity). Uses pure PoseStack + RenderType.lightning() (shader-safe and Sodium-safe):
 * - POINT: thin electric-blue 3-layer crackling ribbon (outer halo + core color + white hot core)
 * - PULSE: thick violet 3-layer crackling ribbon + expanding hexagonal impact ring
 * - SIPHON: wavy green sine-thread + thin green arc flowing between target and muzzle
 * - ABSORBED: pale-cyan beam stopping at EMP screen + expanding hexagonal shield deflect ring
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class EmpFxRendererSC {

    public static final int FX_POINT = 0;
    public static final int FX_PULSE = 1;
    public static final int FX_SIPHON = 2;
    public static final int FX_ABSORBED = 3;

    private static final int RGB_POINT = 0x55CCFF;
    private static final int RGB_PULSE = 0xB855FF;
    private static final int RGB_SIPHON = 0x55FF99;
    private static final int RGB_ABSORBED = 0xC8F0FF;

    private static final int BEAM_POINT = 6;
    private static final int BEAM_PULSE = 9;
    private static final int BEAM_SIPHON = 10;
    private static final int BEAM_ABSORBED = 6;
    private static final int RING_TICKS = 8;

    private record Beam(int shooterId, int kind, double x, double y, double z, int rgb, float width, int life, long born) {}
    private record Ring(double x, double y, double z, int rgb, int life, long born) {}

    private static final List<Beam> BEAMS = new ArrayList<>();
    private static final List<Ring> RINGS = new ArrayList<>();
    private static long clientTick;

    private EmpFxRendererSC() {}

    public static void installHandler() {
        SCNetwork.setClientEmpFxHandler(payload -> {
            int k = payload.kind();
            switch (k) {
                case FX_PULSE -> {
                    BEAMS.add(new Beam(payload.shooterId(), k, payload.x(), payload.y(), payload.z(),
                            RGB_PULSE, 0.16F, BEAM_PULSE, clientTick));
                    RINGS.add(new Ring(payload.x(), payload.y(), payload.z(), RGB_PULSE, RING_TICKS + 2, clientTick));
                }
                case FX_SIPHON -> BEAMS.add(new Beam(payload.shooterId(), k, payload.x(), payload.y(), payload.z(),
                        RGB_SIPHON, 0.06F, BEAM_SIPHON, clientTick));
                case FX_ABSORBED -> {
                    BEAMS.add(new Beam(payload.shooterId(), k, payload.x(), payload.y(), payload.z(),
                            RGB_ABSORBED, 0.075F, BEAM_ABSORBED, clientTick));
                    RINGS.add(new Ring(payload.x(), payload.y(), payload.z(), RGB_ABSORBED, RING_TICKS, clientTick));
                }
                default -> BEAMS.add(new Beam(payload.shooterId(), FX_POINT, payload.x(), payload.y(), payload.z(),
                        RGB_POINT, 0.07F, BEAM_POINT, clientTick));
            }
        });
    }

    public static boolean isStreamingFor(int entityId) {
        for (Beam b : BEAMS) {
            if (b.shooterId == entityId && b.kind == FX_SIPHON && clientTick - b.born <= b.life) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onDisconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        BEAMS.clear();
        RINGS.clear();
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            BEAMS.clear();
            RINGS.clear();
            return;
        }
        if (mc.isPaused()) return;
        clientTick++;
        for (Iterator<Beam> it = BEAMS.iterator(); it.hasNext(); ) {
            Beam b = it.next();
            if (clientTick - b.born > b.life + 2) it.remove();
        }
        for (Iterator<Ring> it = RINGS.iterator(); it.hasNext(); ) {
            Ring r = it.next();
            if (clientTick - r.born > r.life + 2) it.remove();
        }
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        if (BEAMS.isEmpty() && RINGS.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Camera cam = event.getCamera();
        Vec3 camPos = cam.getPosition();

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());

        poseStack.pushPose();
        try {
            poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
            PoseStack.Pose pose = poseStack.last();
            float now = clientTick + pt;

            for (Beam b : BEAMS) {
                float age = now - b.born;
                if (age < 0.0F || age > b.life) continue;
                Entity shooter = mc.level.getEntity(b.shooterId);
                Vec3 start = shooter != null ? muzzlePos(mc, shooter, pt) : new Vec3(b.x, b.y + 1.0, b.z);
                Vec3 end = new Vec3(b.x, b.y, b.z);
                float fade = Math.clamp(1.0F - age / (float) b.life, 0.0F, 1.0F);
                long seed = b.born * 7919L + (long) age * 31L + b.shooterId * 131L;

                if (b.kind == FX_SIPHON) {
                    drawWave(vc, pose, camPos, end, start, now, b.rgb, 0.55F * fade);
                    drawCrackle(vc, pose, camPos, start, end, b.width * 1.4F, b.rgb, 0.35F * fade, seed, 0.14);
                    drawCrackle(vc, pose, camPos, start, end, b.width * 0.4F, 0xFFFFFF, 0.70F * fade, seed, 0.14);
                } else {
                    drawCrackle(vc, pose, camPos, start, end, b.width * 2.6F, b.rgb, 0.35F * fade, seed, 0.25);
                    drawCrackle(vc, pose, camPos, start, end, b.width, b.rgb, 0.90F * fade, seed, 0.25);
                    drawCrackle(vc, pose, camPos, start, end, b.width * 0.35F, 0xFFFFFF, 0.85F * fade, seed, 0.25);
                }
            }

            for (Ring r : RINGS) {
                float age = now - r.born;
                if (age < 0.0F || age > r.life) continue;
                float fade = Math.clamp(1.0F - age / (float) r.life, 0.0F, 1.0F);
                double rad = 0.25D + age * 0.16D;
                Vec3 center = new Vec3(r.x, r.y, r.z);
                drawHexRing(vc, pose, camPos, center, rad, 0.075F, r.rgb, 0.85F * fade);
                drawHexRing(vc, pose, camPos, center, rad * 0.85D, 0.035F, 0xFFFFFF, 0.70F * fade);
            }
        } finally {
            poseStack.popPose();
        }
        buffer.endBatch(RenderType.lightning());
    }

    private static Vec3 muzzlePos(Minecraft mc, Entity e, float pt) {
        double ex = Mth.lerp(pt, e.xo, e.getX());
        double ey = Mth.lerp(pt, e.yo, e.getY()) + e.getEyeHeight();
        double ez = Mth.lerp(pt, e.zo, e.getZ());
        float yaw = e instanceof LivingEntity le
                ? Mth.lerp(pt, le.yHeadRotO, le.yHeadRot)
                : Mth.lerp(pt, e.yRotO, e.getYRot());
        float pitch = Mth.lerp(pt, e.xRotO, e.getXRot());
        double ry = Math.toRadians(yaw);
        double rp = Math.toRadians(pitch);
        double lx = -Math.sin(ry) * Math.cos(rp);
        double ly = -Math.sin(rp);
        double lz = Math.cos(ry) * Math.cos(rp);
        double rx = -Math.cos(ry);
        double rz = -Math.sin(ry);
        boolean ownFirstPerson = (e == mc.player) && mc.options.getCameraType().isFirstPerson();
        double ahead = ownFirstPerson ? 0.72D : 0.78D;
        double side = ownFirstPerson ? 0.24D : 0.34D;
        double down = ownFirstPerson ? 0.16D : 0.30D;
        if (e instanceof Player pl && pl.getMainArm() == HumanoidArm.LEFT) {
            side = -side;
        }
        return new Vec3(ex + lx * ahead + rx * side, ey + ly * ahead - down, ez + lz * ahead + rz * side);
    }

    private static void drawCrackle(
            VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, Vec3 a, Vec3 b,
            float width, int rgb, float alpha, long seed, double jag
    ) {
        Random rnd = new Random(seed);
        double len = a.distanceTo(b);
        int n = Math.clamp((int) (len / 1.15D), 2, 24);
        Vec3 prev = a;
        for (int i = 1; i <= n; i++) {
            double f = i / (double) n;
            double px = a.x + (b.x - a.x) * f;
            double py = a.y + (b.y - a.y) * f;
            double pz = a.z + (b.z - a.z) * f;
            if (i < n) {
                px += (rnd.nextDouble() - 0.5D) * 2.0D * jag;
                py += (rnd.nextDouble() - 0.5D) * 2.0D * jag;
                pz += (rnd.nextDouble() - 0.5D) * 2.0D * jag;
            }
            Vec3 next = new Vec3(px, py, pz);
            drawRibbon(vc, pose, eye, prev, next, width, rgb, alpha);
            prev = next;
        }
    }

    private static void drawWave(
            VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, Vec3 a, Vec3 b,
            float now, int rgb, float alpha
    ) {
        double len = a.distanceTo(b);
        int n = Math.clamp((int) (len * 2.5D), 4, 36);
        Vec3 prev = a;
        for (int i = 1; i <= n; i++) {
            double f = i / (double) n;
            double amp = 0.12D * Math.sin(Math.PI * f);
            double ph = f * len * 3.0D - now * 0.6D;
            Vec3 next = new Vec3(
                    a.x + (b.x - a.x) * f + amp * Math.cos(ph),
                    a.y + (b.y - a.y) * f + amp * Math.sin(ph),
                    a.z + (b.z - a.z) * f + amp * Math.sin(ph + 1.3D));
            drawRibbon(vc, pose, eye, prev, next, 0.055F, rgb, alpha);
            prev = next;
        }
    }

    private static void drawHexRing(
            VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, Vec3 center,
            double radius, float width, int rgb, float alpha
    ) {
        Vec3 v = center.subtract(eye);
        if (v.lengthSqr() < 1e-6) v = new Vec3(0, 0, 1);
        else v = v.normalize();
        Vec3 ref = Math.abs(v.y) > 0.9D ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = v.cross(ref).normalize();
        Vec3 w = v.cross(u);
        Vec3 prev = null;
        for (int i = 0; i <= 6; i++) {
            double ang = Math.PI * 2.0D * i / 6.0D;
            double ca = Math.cos(ang) * radius;
            double sa = Math.sin(ang) * radius;
            Vec3 p = new Vec3(
                    center.x + u.x * ca + w.x * sa,
                    center.y + u.y * ca + w.y * sa,
                    center.z + u.z * ca + w.z * sa);
            if (prev != null) drawRibbon(vc, pose, eye, prev, p, width, rgb, alpha);
            prev = p;
        }
    }

    /** Camera-facing glowing quad ribbon between two 3D points (two-sided). */
    private static void drawRibbon(
            VertexConsumer vc, PoseStack.Pose pose, Vec3 eye, Vec3 a, Vec3 b,
            float width, int rgb, float alpha
    ) {
        Vec3 seg = b.subtract(a);
        if (seg.lengthSqr() < 1e-8) return;
        Vec3 mid = a.add(b).scale(0.5D);
        Vec3 view = eye.subtract(mid);
        Vec3 side = seg.cross(view);
        if (side.lengthSqr() < 1e-8) side = seg.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(width * 0.5D);

        float r = ((rgb >> 16) & 255) / 255.0F;
        float g = ((rgb >> 8) & 255) / 255.0F;
        float bl = (rgb & 255) / 255.0F;
        float al = Math.clamp(alpha, 0.01F, 1.0F);

        float ax0 = (float) (a.x - side.x), ay0 = (float) (a.y - side.y), az0 = (float) (a.z - side.z);
        float ax1 = (float) (a.x + side.x), ay1 = (float) (a.y + side.y), az1 = (float) (a.z + side.z);
        float bx0 = (float) (b.x - side.x), by0 = (float) (b.y - side.y), bz0 = (float) (b.z - side.z);
        float bx1 = (float) (b.x + side.x), by1 = (float) (b.y + side.y), bz1 = (float) (b.z + side.z);

        vc.addVertex(pose, ax0, ay0, az0).setColor(r, g, bl, al);
        vc.addVertex(pose, ax1, ay1, az1).setColor(r, g, bl, al);
        vc.addVertex(pose, bx1, by1, bz1).setColor(r, g, bl, al);
        vc.addVertex(pose, bx0, by0, bz0).setColor(r, g, bl, al);

        vc.addVertex(pose, bx0, by0, bz0).setColor(r, g, bl, al);
        vc.addVertex(pose, bx1, by1, bz1).setColor(r, g, bl, al);
        vc.addVertex(pose, ax1, ay1, az1).setColor(r, g, bl, al);
        vc.addVertex(pose, ax0, ay0, az0).setColor(r, g, bl, al);
    }
}
