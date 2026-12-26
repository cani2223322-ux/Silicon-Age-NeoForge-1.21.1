package com.sc.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.sc.SiliconAgeMod;
import com.sc.equipment.BowType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.ToolModulesSC;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Shader-safe 3D ballistic trajectory preview for Energy Bows with the BOW_TRAJECTORY chip.
 * Pure PoseStack + RenderType.lines() (single sequential buffer, ends batch cleanly).
 * Simulates exact EnergyBowSC / AbstractArrow velocity, drag, gravity, Railgun raycast,
 * Multishot fan, living-target lock highlight, and Explosive/Vortex AoE rings.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class BowTrajectoryRendererSC {

    private static final int MAX_SIM_TICKS = 90;
    private static final double RAILGUN_RANGE = 72.0;

    private BowTrajectoryRendererSC() {}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        Level level = mc.level;
        if (player == null || level == null || player.isSpectator() || mc.options.hideGui) {
            return;
        }

        boolean drawing = false;
        ItemStack bowStack = ItemStack.EMPTY;
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof ItemEnergyBowSC) {
            bowStack = player.getUseItem();
            drawing = true;
        } else if (player.getMainHandItem().getItem() instanceof ItemEnergyBowSC) {
            bowStack = player.getMainHandItem();
        } else if (player.getOffhandItem().getItem() instanceof ItemEnergyBowSC) {
            bowStack = player.getOffhandItem();
        }
        if (bowStack.isEmpty()) return;

        ItemEnergyBowSC bow = (ItemEnergyBowSC) bowStack.getItem();
        if (!ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_TRAJECTORY)) return;
        if (EnergyBowSC.isJammed(bowStack)) return;
        if (EnergyBowSC.isOverheated(bowStack)) return;
        if (!bow.pay(bowStack, player, bow.getBowType().euPerShot(), true)) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float pull = drawing ? ItemEnergyBowSC.getDrawProgress(bowStack, player, partialTick) : 1.0F;
        boolean railgun = ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_RAILGUN) && (!drawing || pull >= 0.95F);
        boolean pierce = ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_PIERCE);
        boolean multishot = !railgun && ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_MULTISHOT);
        boolean explosive = ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_EXPLOSIVE);
        boolean vortex = ToolModulesSC.isChipActive(bowStack, ToolChipKind.BOW_GRAV_VORTEX);

        BowType type = bow.getBowType();
        SingularScheme scheme = EnergyBowSC.getScheme(bowStack);
        int baseRgb = EnergyBowSC.bowAccentRgb(type, scheme);
        float baseAlpha = drawing ? 0.92F : 0.45F;

        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        poseStack.pushPose();
        try {
            poseStack.translate(-cam.x, -cam.y, -cam.z);
            PoseStack.Pose pose = poseStack.last();
            VertexConsumer lines = buffers.getBuffer(RenderType.lines());

            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 look = player.getViewVector(partialTick).normalize();
            Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
            if (right.lengthSqr() > 1e-4) {
                right = right.normalize();
            } else {
                right = new Vec3(1.0, 0.0, 0.0);
            }
            boolean leftHand = (drawing && player.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND)
                    || (!drawing && player.getOffhandItem() == bowStack && !(player.getMainHandItem().getItem() instanceof ItemEnergyBowSC));
            Vec3 muzzle = eye.add(right.scale(leftHand ? -0.22 : 0.22)).add(0.0, -0.14, 0.0).add(look.scale(0.35));

            if (railgun) {
                SimResult res = simulateRailgun(level, player, eye, look, pierce);
                int rgb = !res.hitEntities.isEmpty() ? 0xFF4C5C : baseRgb;
                drawPolyline(lines, pose, res.points, muzzle, rgb, baseAlpha, false);
                drawImpactVisuals(lines, pose, res, rgb, baseAlpha, explosive, vortex);
            } else {
                float[] yawOffsets = multishot ? new float[]{-7.5F, 0.0F, 7.5F} : new float[]{0.0F};
                float speed = type.arrowVelocity() * (0.55F + 0.45F * Math.max(0.15F, pull));
                float xRot = player.getViewXRot(partialTick);
                float yRot = player.getViewYRot(partialTick);

                for (int i = 0; i < yawOffsets.length; i++) {
                    boolean center = yawOffsets[i] == 0.0F;
                    SimResult res = simulateArrow(level, player, eye, xRot, yRot + yawOffsets[i], speed);
                    int rgb = !res.hitEntities.isEmpty() ? 0xFF4C5C : baseRgb;
                    float alpha = center ? baseAlpha : baseAlpha * 0.62F;
                    drawPolyline(lines, pose, res.points, muzzle, rgb, alpha, center);
                    if (center) {
                        drawImpactVisuals(lines, pose, res, rgb, baseAlpha, explosive, vortex);
                    } else if (res.hasHit) {
                        drawDiamondReticle(lines, pose, res.hitPos, 0.16, rgb, alpha);
                    }
                }
            }
        } finally {
            poseStack.popPose();
        }
        buffers.endBatch(RenderType.lines());
    }

    private record SimResult(List<Vec3> points, Vec3 hitPos, boolean hasHit, List<LivingEntity> hitEntities) {}

    private static SimResult simulateRailgun(Level level, Player player, Vec3 eye, Vec3 look, boolean pierce) {
        Vec3 maxEnd = eye.add(look.scale(RAILGUN_RANGE));
        BlockHitResult blockHit = level.clip(new ClipContext(
                eye, maxEnd, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        Vec3 end = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : maxEnd;
        boolean hasHit = blockHit.getType() != HitResult.Type.MISS;

        List<LivingEntity> candidates = new ArrayList<>();
        AABB sweep = new AABB(eye, end).inflate(1.2);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, sweep,
                ent -> ent != player && ent.isAlive() && !ent.isSpectator() && EnergyBowSC.canHurtTarget(player, ent))) {
            if (e.getBoundingBox().inflate(0.35).clip(eye, end).isPresent()) {
                candidates.add(e);
            }
        }
        candidates.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));

        int maxHits = pierce ? 4 : 1;
        List<LivingEntity> hitEntities = candidates.size() > maxHits
                ? new ArrayList<>(candidates.subList(0, maxHits))
                : candidates;
        Vec3 bestPos = end;
        if (!hitEntities.isEmpty()) {
            LivingEntity lastTarget = hitEntities.get(hitEntities.size() - 1);
            bestPos = lastTarget.position().add(0.0, lastTarget.getBbHeight() * 0.5, 0.0);
            hasHit = true;
        }
        List<Vec3> pts = List.of(eye, bestPos);
        return new SimResult(pts, bestPos, hasHit, hitEntities);
    }

    private static SimResult simulateArrow(Level level, Player player, Vec3 eye, float xRot, float yRot, float speed) {
        Vec3 pos = eye.subtract(0.0, 0.1, 0.0);
        float f = -Mth.sin(yRot * (float) (Math.PI / 180.0)) * Mth.cos(xRot * (float) (Math.PI / 180.0));
        float g = -Mth.sin(xRot * (float) (Math.PI / 180.0));
        float h = Mth.cos(yRot * (float) (Math.PI / 180.0)) * Mth.cos(xRot * (float) (Math.PI / 180.0));
        Vec3 vel = new Vec3(f, g, h).normalize().scale(speed);
        Vec3 pVel = player.getDeltaMovement();
        vel = vel.add(pVel.x, player.onGround() ? 0.0 : pVel.y, pVel.z);

        List<Vec3> points = new ArrayList<>(MAX_SIM_TICKS + 1);
        points.add(pos);

        Vec3 hitPos = pos;
        boolean hasHit = false;
        List<LivingEntity> hitEntities = List.of();

        for (int t = 0; t < MAX_SIM_TICKS; t++) {
            Vec3 next = pos.add(vel);
            BlockHitResult blockHit = level.clip(new ClipContext(
                    pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            double bestDistSq = Double.MAX_VALUE;
            Vec3 segEnd = next;

            if (blockHit.getType() != HitResult.Type.MISS) {
                segEnd = blockHit.getLocation();
                bestDistSq = segEnd.distanceToSqr(pos);
                hasHit = true;
            }

            LivingEntity bestMob = null;
            Vec3 mobHitPos = null;
            AABB box = new AABB(pos, segEnd).inflate(0.35);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box,
                    ent -> ent != player && ent.isAlive() && !ent.isSpectator() && EnergyBowSC.canHurtTarget(player, ent))) {
                Optional<Vec3> clip = e.getBoundingBox().inflate(0.30).clip(pos, segEnd);
                if (clip.isPresent()) {
                    double d2 = clip.get().distanceToSqr(pos);
                    if (d2 < bestDistSq) {
                        bestDistSq = d2;
                        bestMob = e;
                        mobHitPos = clip.get();
                    }
                }
            }

            if (bestMob != null) {
                points.add(mobHitPos);
                hitPos = mobHitPos;
                hitEntities = List.of(bestMob);
                hasHit = true;
                break;
            }
            if (hasHit) {
                points.add(segEnd);
                hitPos = segEnd;
                break;
            }

            points.add(next);
            hitPos = next;
            double drag = level.getFluidState(BlockPos.containing(next)).isEmpty() ? 0.99 : 0.60;
            vel = vel.scale(drag).add(0.0, -0.05, 0.0);
            pos = next;
        }

        return new SimResult(points, hitPos, hasHit, hitEntities);
    }

    private static void drawPolyline(VertexConsumer vc, PoseStack.Pose pose, List<Vec3> pts,
                                     Vec3 visualStart, int rgb, float alpha, boolean ticks) {
        if (pts.size() < 2) return;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;

        for (int i = 0; i < pts.size() - 1; i++) {
            Vec3 a = i == 0 ? visualStart : pts.get(i);
            Vec3 c = pts.get(i + 1);
            float segAlpha = alpha * (1.0F - 0.35F * ((float) i / pts.size()));
            line(vc, pose, a, c, r, g, b, segAlpha);

            if (ticks && i > 0 && i % 8 == 0) {
                double s = 0.09;
                line(vc, pose, a.x - s, a.y, a.z, a.x + s, a.y, a.z, r, g, b, segAlpha * 0.85F);
                line(vc, pose, a.x, a.y - s, a.z, a.x, a.y + s, a.z, r, g, b, segAlpha * 0.85F);
                line(vc, pose, a.x, a.y, a.z - s, a.x, a.y, a.z + s, r, g, b, segAlpha * 0.85F);
            }
        }
    }

    private static void drawImpactVisuals(VertexConsumer vc, PoseStack.Pose pose, SimResult res,
                                          int rgb, float alpha, boolean explosive, boolean vortex) {
        if (!res.hasHit) return;
        drawDiamondReticle(vc, pose, res.hitPos, 0.28, rgb, alpha);

        if (!res.hitEntities.isEmpty()) {
            for (LivingEntity target : res.hitEntities) {
                drawWireBox(vc, pose, target.getBoundingBox().inflate(0.06), 0xFF4C5C, Math.min(1.0F, alpha + 0.08F));
            }
        }
        if (explosive) {
            drawHorizontalCircle(vc, pose, res.hitPos, 3.5, 24, 0xFF9A3C, alpha * 0.72F);
        }
        if (vortex) {
            drawHorizontalCircle(vc, pose, res.hitPos, 5.2, 28, 0xC25EFF, alpha * 0.72F);
        }
    }

    private static void drawDiamondReticle(VertexConsumer vc, PoseStack.Pose pose, Vec3 p, double r, int rgb, float a) {
        float cr = ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = (rgb & 0xFF) / 255.0F;

        double x = p.x, y = p.y, z = p.z;
        // 3D crosshair
        line(vc, pose, x - r, y, z, x + r, y, z, cr, cg, cb, a);
        line(vc, pose, x, y - r, z, x, y + r, z, cr, cg, cb, a);
        line(vc, pose, x, y, z - r, x, y, z + r, cr, cg, cb, a);
        // Diamond octahedron edges
        line(vc, pose, x + r, y, z, x, y + r, z, cr, cg, cb, a);
        line(vc, pose, x, y + r, z, x - r, y, z, cr, cg, cb, a);
        line(vc, pose, x - r, y, z, x, y - r, z, cr, cg, cb, a);
        line(vc, pose, x, y - r, z, x + r, y, z, cr, cg, cb, a);
        line(vc, pose, x, y, z + r, x + r, y, z, cr, cg, cb, a);
        line(vc, pose, x + r, y, z, x, y, z - r, cr, cg, cb, a);
        line(vc, pose, x, y, z - r, x - r, y, z, cr, cg, cb, a);
        line(vc, pose, x - r, y, z, x, y, z + r, cr, cg, cb, a);
    }

    private static void drawWireBox(VertexConsumer vc, PoseStack.Pose pose, AABB bb, int rgb, float a) {
        float cr = ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = (rgb & 0xFF) / 255.0F;

        double x0 = bb.minX, y0 = bb.minY, z0 = bb.minZ;
        double x1 = bb.maxX, y1 = bb.maxY, z1 = bb.maxZ;
        // Bottom
        line(vc, pose, x0, y0, z0, x1, y0, z0, cr, cg, cb, a);
        line(vc, pose, x1, y0, z0, x1, y0, z1, cr, cg, cb, a);
        line(vc, pose, x1, y0, z1, x0, y0, z1, cr, cg, cb, a);
        line(vc, pose, x0, y0, z1, x0, y0, z0, cr, cg, cb, a);
        // Top
        line(vc, pose, x0, y1, z0, x1, y1, z0, cr, cg, cb, a);
        line(vc, pose, x1, y1, z0, x1, y1, z1, cr, cg, cb, a);
        line(vc, pose, x1, y1, z1, x0, y1, z1, cr, cg, cb, a);
        line(vc, pose, x0, y1, z1, x0, y1, z0, cr, cg, cb, a);
        // Pillars
        line(vc, pose, x0, y0, z0, x0, y1, z0, cr, cg, cb, a);
        line(vc, pose, x1, y0, z0, x1, y1, z0, cr, cg, cb, a);
        line(vc, pose, x1, y0, z1, x1, y1, z1, cr, cg, cb, a);
        line(vc, pose, x0, y0, z1, x0, y1, z1, cr, cg, cb, a);
    }

    private static void drawHorizontalCircle(VertexConsumer vc, PoseStack.Pose pose, Vec3 center,
                                             double radius, int segs, int rgb, float a) {
        float cr = ((rgb >> 16) & 0xFF) / 255.0F;
        float cg = ((rgb >> 8) & 0xFF) / 255.0F;
        float cb = (rgb & 0xFF) / 255.0F;
        double y = center.y + 0.08;
        for (int i = 0; i < segs; i++) {
            double a0 = 2.0 * Math.PI * i / segs;
            double a1 = 2.0 * Math.PI * (i + 1) / segs;
            line(vc, pose,
                    center.x + Math.cos(a0) * radius, y, center.z + Math.sin(a0) * radius,
                    center.x + Math.cos(a1) * radius, y, center.z + Math.sin(a1) * radius,
                    cr, cg, cb, a);
        }
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose, Vec3 a, Vec3 b,
                             float r, float g, float bl, float al) {
        line(vc, pose, a.x, a.y, a.z, b.x, b.y, b.z, r, g, bl, al);
    }

    private static void line(VertexConsumer vc, PoseStack.Pose pose,
                             double x0, double y0, double z0, double x1, double y1, double z1,
                             float r, float g, float b, float a) {
        float dx = (float) (x1 - x0);
        float dy = (float) (y1 - y0);
        float dz = (float) (z1 - z0);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5F) return;
        float nx = dx / len, ny = dy / len, nz = dz / len;
        vc.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
        vc.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(r, g, b, a).setNormal(pose, nx, ny, nz);
    }
}
