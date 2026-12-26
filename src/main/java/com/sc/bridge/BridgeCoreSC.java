package com.sc.bridge;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.sc.SiliconAgeMod;
import com.sc.init.SCContent5;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import java.util.*;
import java.util.function.BiPredicate;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerFlyableFallEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class BridgeCoreSC {
    private BridgeCoreSC() {}

    public static final int GROUND = 0, SPACE = 1, GROUND_RING = 5, SPACE_RING = 7;
    public static final long CAPACITOR_EU = 500_000_000L, CALIB_EU = 50_000_000L;
    public static final int CALIB_KR = 500, TELEPORT_COOLDOWN = 60, COOL_TICKS = 1200;
    public static final double FALL_CAP = -0.15D;
    public static final int SOFT_MAX_TICKS = 600, SOFT_GRACE = 10;
    public static final List<String> BRIDGE_GASES = List.of(
            "liquid_helium", "argon", "krypton", "deuterium", "heavy_water", "singular_matter");
    public static final int[] BASE_TANK_MB = {32000, 16000, 8000, 16000, 16000, 16000};
    public static volatile BiPredicate<Entity, ResourceKey<Level>> mayCrossDimension = (e, dim) -> true;
    private static final String CD = "scBridgeCd", CD_DIM = "scBridgeCdDim", SOFT = "scBridgeSoftLand";
    private static final int CONSENT_TICKS = 1200;

    public static int tankCapacity(int gasIdx, int gasPorts) {
        return BASE_TANK_MB[gasIdx] * (100 + 50 * Math.max(0, gasPorts - 1)) / 100;
    }

    public record ScanResult(boolean valid, int kind, int ringSize, Direction.Axis ringAxis,
            List<BlockPos> interiorCells, List<BlockPos> energyPorts, List<BlockPos> gasPorts,
            int capacitorCount, int stabiliserCount, boolean hasNav, boolean hasMass,
            boolean hasCooler, boolean hasShield, long signature, String problemKey) {}

    private static BlockPos at(BlockPos p, Direction.Axis axis, int u, int v, int d) {
        return axis == Direction.Axis.X ? p.offset(u, v, d) : p.offset(d, v, u);
    }

    private static boolean clear(BlockState s) {
        return s.isAir() || s.is(SCContent8.BRIDGE_VORTEX.get())
                || (!s.blocksMotion() && s.getFluidState().isEmpty());
    }

    private static boolean part(BlockState s) {
        return s.is(SCContent8.BRIDGE_ENERGY_PORT.get()) || s.is(SCContent8.BRIDGE_GAS_PORT.get())
                || s.is(SCContent8.BRIDGE_CAPACITOR.get()) || s.is(SCContent8.BRIDGE_NAV_COMPUTER.get())
                || s.is(SCContent8.BRIDGE_MASS_COMPENSATOR.get()) || s.is(SCContent8.BRIDGE_RING_COOLER.get())
                || s.is(SCContent8.BRIDGE_PORTAL_SHIELD.get());
    }

    public static ScanResult scan(Level level, BlockPos controllerPos) {
        if (!level.isAreaLoaded(controllerPos, 10))
            return new ScanResult(false, GROUND, GROUND_RING, Direction.Axis.X, List.of(),
                    List.of(), List.of(), 0, 0, false, false, false, false, 1L, "bridge.error.unloaded");
        int size = GROUND_RING, best = -1;
        Direction.Axis axis = Direction.Axis.X;
        for (int n : new int[]{GROUND_RING, SPACE_RING}) {
            int r = n / 2;
            for (Direction.Axis a : new Direction.Axis[]{Direction.Axis.X, Direction.Axis.Z}) {
                int coils = 0;
                for (int v = 1; v <= n; v++)
                    for (int u = -r; u <= r; u++)
                        if ((v == 1 || v == n || Math.abs(u) == r)
                                && level.getBlockState(at(controllerPos, a, u, v, 0))
                                .is(SCContent5.GRAVITY_COIL.get())) coils++;
                int cmp = coils * (size - 1) - best * (n - 1);
                if (cmp > 0 || (cmp == 0 && n > size)) {
                    best = coils;
                    size = n;
                    axis = a;
                }
            }
        }
        int h = size / 2, kind = size == SPACE_RING ? SPACE : GROUND;
        String problem = best == 4 * (size - 1) ? "" : "bridge.error.ring";
        List<BlockPos> cells = new ArrayList<>(), energy = new ArrayList<>(), gas = new ArrayList<>();
        for (int v = 2; v < size; v++) {
            for (int u = 1 - h; u < h; u++) {
                BlockPos p = at(controllerPos, axis, u, v, 0);
                cells.add(p);
                BlockState s = level.getBlockState(p);
                if (problem.isEmpty() && !s.isAir() && !s.is(SCContent8.BRIDGE_VORTEX.get()))
                    problem = "bridge.error.interior";
                for (int d = -2; d <= 2; d++)
                    if (d != 0 && problem.isEmpty()
                            && !clear(level.getBlockState(at(controllerPos, axis, u, v, d))))
                        problem = "bridge.error.clearance";
            }
        }
        if (kind == SPACE)
            for (int u : new int[]{-h - 1, h + 1})
                for (int v : new int[]{0, size + 1})
                    if (problem.isEmpty() && !level.getBlockState(at(controllerPos, axis, u, v, 0))
                            .is(SCContent8.BRIDGE_FOCUSER.get())) problem = "bridge.error.focuser";

        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(controllerPos.immutable());
        for (int u = -h; u <= h; u++) queue.add(at(controllerPos, axis, u, 1, 0));
        Set<BlockPos> seen = new HashSet<>(queue);
        int count = 0, caps = 0, stabilisers = 0;
        boolean nav = false, mass = false, cooler = false, shield = false;
        while (!queue.isEmpty() && count < 96) {
            BlockPos p = queue.removeFirst();
            for (Direction dir : Direction.values()) {
                BlockPos q = p.relative(dir);
                if (!seen.add(q) || !level.hasChunkAt(q)) continue;
                BlockState s = level.getBlockState(q);
                if (!part(s)) continue;
                queue.addLast(q);
                if (s.is(SCContent8.BRIDGE_ENERGY_PORT.get())) energy.add(q);
                else if (s.is(SCContent8.BRIDGE_GAS_PORT.get())) gas.add(q);
                else if (s.is(SCContent8.BRIDGE_CAPACITOR.get())) caps++;
                else if (s.is(SCContent8.BRIDGE_NAV_COMPUTER.get())) nav = true;
                else if (s.is(SCContent8.BRIDGE_MASS_COMPENSATOR.get())) mass = true;
                else if (s.is(SCContent8.BRIDGE_RING_COOLER.get())) cooler = true;
                else if (s.is(SCContent8.BRIDGE_PORTAL_SHIELD.get())) shield = true;
                if (++count == 96) break;
            }
        }
        if (problem.isEmpty() && energy.isEmpty()) problem = "bridge.error.energy_port";
        if (problem.isEmpty() && gas.isEmpty()) problem = "bridge.error.gas_port";
        outer:
        for (int u = -h - 3; u <= h + 3; u++)
            for (int v = -2; v <= size + 3; v++)
                for (int d = -3; d <= 3; d++)
                    if (level.getBlockState(at(controllerPos, axis, u, v, d))
                            .is(SCContent7.GRAV_STABILISER.get()) && ++stabilisers == 4) break outer;
        long sig = controllerPos.asLong();
        sig = ((sig * 31 + kind) * 31 + size) * 31 + axis.ordinal();
        return new ScanResult(problem.isEmpty(), kind, size, axis, List.copyOf(cells),
                List.copyOf(energy), List.copyOf(gas), caps, stabilisers, nav, mass, cooler,
                shield, sig == 0 ? 1L : sig, problem);
    }

    public record OpeningCost(long eu, int sm, int d, int kr, int ar, int holdEuPerTick,
            int lifeTicks, boolean hasBeacon, boolean hasAnchor) {}

    public static OpeningCost computeCost(ServerLevel fromLevel, BlockPos fromPos, int kind,
            int stabilisers, ServerLevel targetLevel, BlockPos targetPos) {
        boolean beacon = false, anchor = false;
        for (BlockPos p : BlockPos.betweenClosed(targetPos.offset(-8, -4, -8), targetPos.offset(8, 4, 8))) {
            if (!targetLevel.hasChunkAt(p)) continue;
            BlockState s = targetLevel.getBlockState(p);
            beacon |= s.is(SCContent8.BRIDGE_RECEIVER_BEACON.get());
            anchor |= s.is(SCContent8.BRIDGE_DIM_ANCHOR.get());
            if (beacon && anchor) break;
        }
        boolean same = fromLevel == targetLevel, space = kind == SPACE;
        double dist = same ? Math.sqrt(fromPos.distSqr(targetPos)) : 10000.0;
        long eu = space ? 100_000_000L * (!anchor && !same ? 2L : 1L)
                : 20_000_000L + (long) (dist / 1000.0) * 2_000_000L;
        int sm = space ? 100 : 0, d = space ? 250 : 0, kr = space ? 100 : 50, ar = space ? 400 : 200;
        int factor = beacon ? 60 : 100;
        int life = (space ? 400 : 600) * (100 + 25 * Math.clamp(stabilisers, 0, 4)) / 100;
        return new OpeningCost(eu * factor / 100, sm * factor / 100, d * factor / 100,
                kr * factor / 100, ar * factor / 100, space ? 20_000 : 5_000, life, beacon, anchor);
    }

    public static boolean isSpaceSafe(ServerLevel level, BlockPos dest, int vortexSize) {
        if (!level.getWorldBorder().isWithinBounds(dest) || level.isOutsideBuildHeight(dest)
                || level.isOutsideBuildHeight(dest.above())
                || dest.getY() <= level.getMinBuildHeight()) return false;
        int r = vortexSize >= 5 ? 1 : 0;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                BlockPos p = dest.offset(dx, 0, dz);
                if (!level.hasChunkAt(p)
                        || level.getFluidState(p.below()).is(net.minecraft.tags.FluidTags.LAVA)
                        || !clear(level.getBlockState(p))
                        || !clear(level.getBlockState(p.above())))
                    return false;
            }
        return true;
    }

    public static boolean isOnTeleportCooldown(Entity e) {
        var tag = e.getPersistentData();
        return e.level().dimension().location().toString().equals(tag.getString(CD_DIM))
                && e.level().getGameTime() < tag.getLong(CD);
    }

    public static void markTeleportCooldown(Entity e, long now) {
        var tag = e.getPersistentData();
        tag.putLong(CD, now + TELEPORT_COOLDOWN);
        tag.putString(CD_DIM, e.level().dimension().location().toString());
    }

    public static void notifyBridgeActionbar(Entity entity, String msg, ChatFormatting color) {
        if (!(entity instanceof ServerPlayer sp)) return;
        long now = sp.level().getGameTime();
        var tag = sp.getPersistentData();
        if (tag.getLong("scBridgeMsgCd") > now) return;
        tag.putLong("scBridgeMsgCd", now + 20L);
        sp.displayClientMessage(Component.literal(msg).withStyle(color), true);
    }

    public static @Nullable Entity teleport(Entity entity, ServerLevel targetLevel, Vec3 targetPos, float yaw) {
        if (entity == null || targetLevel == null || targetPos == null || entity.level().isClientSide
                || entity.isRemoved() || isOnTeleportCooldown(entity)
                || !mayCrossDimension.test(entity, targetLevel.dimension())) return null;
        BlockPos destBlock = BlockPos.containing(targetPos);
        if (!targetLevel.getWorldBorder().isWithinBounds(destBlock) || targetLevel.isOutsideBuildHeight(destBlock)) {
            notifyBridgeActionbar(entity, "Точка выхода портала вне границ мира!", ChatFormatting.RED);
            return null;
        }
        // Ensure destination chunk is loaded before inspecting exit blocks or force fields
        targetLevel.getChunk(destBlock.getX() >> 4, destBlock.getZ() >> 4);
        if (!clear(targetLevel.getBlockState(destBlock)) || !clear(targetLevel.getBlockState(destBlock.above()))) {
            notifyBridgeActionbar(entity, "Выход портала перекрыт блоками!", ChatFormatting.RED);
            return null;
        }
        if (com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                .isBridgeTeleportBlocked(targetLevel, entity, targetPos.x, targetPos.y, targetPos.z)) {
            notifyBridgeActionbar(entity, "Вход заблокирован приватным силовым полем!", ChatFormatting.RED);
            return null;
        }
        entity.fallDistance = 0;
        Entity moved = entity;
        if (entity.level() == targetLevel) {
            if (entity instanceof ServerPlayer sp)
                sp.teleportTo(targetLevel, targetPos.x, targetPos.y, targetPos.z, yaw, sp.getXRot());
            else entity.teleportTo(targetPos.x, targetPos.y, targetPos.z);
        } else {
            moved = entity.changeDimension(new DimensionTransition(targetLevel, targetPos,
                    Vec3.ZERO, yaw, entity.getXRot(), DimensionTransition.DO_NOTHING));
        }
        if (moved == null) return null;
        moved.fallDistance = 0;
        markTeleportCooldown(moved, targetLevel.getGameTime());
        startSoftLandingIfAirborne(moved);
        return moved;
    }

    public static void startSoftLanding(LivingEntity e) {
        e.getPersistentData().putInt(SOFT, SOFT_MAX_TICKS);
        e.fallDistance = 0;
    }

    public static void startSoftLandingIfAirborne(Entity e) {
        if (!(e instanceof LivingEntity living)) return;
        BlockPos below = BlockPos.containing(e.position()).below();
        if (e.level().getBlockState(below).getCollisionShape(e.level(), below).isEmpty())
            startSoftLanding(living);
    }

    public static boolean isSoftLandingActive(Entity e) {
        return e.getPersistentData().getInt(SOFT) > 0;
    }

    @SubscribeEvent
    public static void tick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity e) || e.level().isClientSide) return;
        var tag = e.getPersistentData();
        int ticks = tag.getInt(SOFT);
        if (ticks <= 0) return;
        e.fallDistance = 0;
        Vec3 v = e.getDeltaMovement();
        if (v.y < FALL_CAP) {
            e.setDeltaMovement(v.x, Math.max(FALL_CAP, v.y), v.z);
            e.hurtMarked = true;
        }
        if (--ticks <= 0 || (ticks <= SOFT_MAX_TICKS - SOFT_GRACE
                && (e.onGround() || e.isInWater() || e.onClimbable()))) tag.remove(SOFT);
        else tag.putInt(SOFT, ticks);
    }

    @SubscribeEvent
    public static void fall(LivingFallEvent event) {
        if (isSoftLandingActive(event.getEntity())) event.setDistance(0F);
    }

    @SubscribeEvent
    public static void flyableFall(PlayerFlyableFallEvent event) {
        if (isSoftLandingActive(event.getEntity())) event.setDistance(0F);
    }

    private record Consent(int id, UUID targetPlayer, GlobalPos destination, long expiresGameTime) {}
    private static final Map<Integer, Consent> PENDING = new HashMap<>();
    private static int nextId;

    private static Component button(String text, String command, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
    }

    public static int requestConsent(ServerPlayer requester, ServerPlayer target, GlobalPos dest) {
        long now = target.serverLevel().getGameTime();
        PENDING.values().removeIf(c -> c.expiresGameTime() <= now);
        do { nextId = nextId == Integer.MAX_VALUE ? 1 : nextId + 1; } while (PENDING.containsKey(nextId));
        int id = nextId;
        PENDING.put(id, new Consent(id, target.getUUID(), GlobalPos.of(dest.dimension(),
                dest.pos().immutable()), now + CONSENT_TICKS));
        target.sendSystemMessage(Component.empty().append(requester.getDisplayName())
                .append(" → " + dest.dimension().location() + " " + dest.pos().toShortString() + " ")
                .append(button("[Accept]", "/scbridge accept " + id, ChatFormatting.GREEN))
                .append(" ").append(button("[Decline]", "/scbridge decline " + id, ChatFormatting.RED)));
        return id;
    }

    public static boolean answerConsent(ServerPlayer responder, int id, boolean accept) {
        Consent c = PENDING.get(id);
        if (c == null || !c.targetPlayer().equals(responder.getUUID())) return false;
        PENDING.remove(id);
        if (responder.serverLevel().getGameTime() >= c.expiresGameTime()) return false;
        if (!accept) return true;
        ServerLevel level = responder.serverLevel().getServer().getLevel(c.destination().dimension());
        BlockPos p = c.destination().pos();
        return level != null && level.getWorldBorder().isWithinBounds(p) && isSpaceSafe(level, p, 1)
                && teleport(responder, level, Vec3.atBottomCenterOf(p), responder.getYRot()) != null;
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        var root = Commands.literal("scbridge").requires(s -> s.hasPermission(0));
        for (String action : List.of("accept", "decline"))
            root.then(Commands.literal(action).then(Commands.argument("id", IntegerArgumentType.integer(1))
                    .executes(ctx -> answerConsent(ctx.getSource().getPlayerOrException(),
                            IntegerArgumentType.getInteger(ctx, "id"), action.equals("accept")) ? 1 : 0)));
        event.getDispatcher().register(root);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { PENDING.clear(); nextId = 0; }
}
