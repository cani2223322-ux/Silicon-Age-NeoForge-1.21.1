package com.sc.energy;

import com.sc.config.SCConfig;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

public final class ExplosionLogic {
    public static final float EXPLOSION_BASE_POWER = 2.0F;
    public static final float HEAT_EXPLOSION_POWER = 3.0F;

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_LOGS = 32;
    private static final List<String> LAST_LOGS = new ArrayList<>(MAX_LOGS);
    private static final java.util.Map<String, Long> FIZZLE_COOLDOWN = new java.util.concurrent.ConcurrentHashMap<>();

    private ExplosionLogic() {
    }

    private static void log(String message) {
        synchronized (LAST_LOGS) {
            if (LAST_LOGS.size() >= MAX_LOGS) {
                LAST_LOGS.removeFirst();
            }
            LAST_LOGS.add(message);
        }
        LOGGER.warn("{}", message);
    }

    public static List<String> getLastLogs() {
        synchronized (LAST_LOGS) {
            return List.copyOf(LAST_LOGS);
        }
    }

    public static void clearLogs() {
        synchronized (LAST_LOGS) {
            LAST_LOGS.clear();
        }
        FIZZLE_COOLDOWN.clear();
    }

    private static boolean shouldFizzle(ServerLevel level, BlockPos pos) {
        long now = level.getGameTime();
        String key = level.dimension().location() + "@" + pos.asLong();
        Long last = FIZZLE_COOLDOWN.get(key);
        if (last != null && now >= last && now - last < 40L) {
            return false;
        }
        if (FIZZLE_COOLDOWN.size() > 512) {
            FIZZLE_COOLDOWN.clear();
        }
        FIZZLE_COOLDOWN.put(key, now);
        return true;
    }

    public static boolean checkOvervoltageAndExplode(
            ServerLevel level, BlockPos pos, @Nullable BlockEntity receiver,
            Tier receiverInputTier, boolean acceptsAny, Tier packetTier) {
        if (acceptsAny) {
            return false;
        }

        int excess = receiverInputTier.excessTiersOf(packetTier);
        if (excess <= 0) {
            return false;
        }

        String machine = receiver != null
                ? receiver.getClass().getSimpleName()
                : "Unknown";

        boolean willExplode = SCConfig.explosions();
        boolean fizzleNow = !willExplode && shouldFizzle(level, pos);
        if (willExplode || fizzleNow) {
            log("Overvoltage: %s at %s in %s, input=%s, packet=%s, excess=%d"
                    .formatted(machine, pos.toShortString(), level.dimension().location(),
                            receiverInputTier, packetTier, excess));
        }

        if (willExplode) {
            level.removeBlock(pos, false);
            level.explode(null,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    (EXPLOSION_BASE_POWER + excess) * (float) SCConfig.explosionPower(),
                    Level.ExplosionInteraction.NONE);
        } else if (fizzleNow) {
            fizzle(level, pos);
        }

        return true;
    }

    public static void explodeFromOverheat(ServerLevel level, BlockPos pos,
                                           String machineName) {
        log("Overheat: %s at %s in %s"
                .formatted(machineName, pos.toShortString(), level.dimension().location()));

        if (!SCConfig.explosions()) {
            fizzle(level, pos);
            return;
        }

        level.removeBlock(pos, false);
        level.explode(null,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                HEAT_EXPLOSION_POWER * (float) SCConfig.explosionPower(),
                SCConfig.overheatBreaksBlocks()
                        ? Level.ExplosionInteraction.BLOCK
                        : Level.ExplosionInteraction.NONE);
    }

    public static void fizzle(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 1.0F, 1.0F);
        level.sendParticles(ParticleTypes.LARGE_SMOKE,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                12, 0.3, 0.3, 0.3, 0.02);
    }
}
