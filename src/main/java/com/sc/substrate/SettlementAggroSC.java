package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * 1.7.10-faithful Settlement & Embassy aggro / temporary hostility (GuardAlertSC + ViolationRulesSC):
 * - Hitting a Tuner (villager/merchant): -25 Trust (throttled 1s), 5 min active guard aggro,
 *   damage blocked inside protected Settlement or Embassy domes.
 * - Hitting a Warden: -40 Trust (once per provocation window), 5 min active guard aggro,
 *   nearby Wardens within 64 blocks immediately assist.
 * - Killing a Warden: -80 Trust (clamped to <= -50), 3 in-game days persistent Enemy status.
 * - Trust dropping below -50 also marks the player as persistent Enemy for 3 in-game days.
 * - Creative players, spectators, and FakePlayers are ignored.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SettlementAggroSC {

    public static final long AGGRO_TICKS = 6000L;      // 5 minutes active aggro
    public static final long ENEMY_TICKS = 72000L;     // 3 in-game days persistent enemy
    public static final double ALERT_RADIUS = 64.0D;
    public static final double LEASH_RADIUS = 72.0D;
    public static final long REPEAT_TICKS = 20L;
    public static final long SAY_TICKS = 20L;

    public static final int PENALTY_HIT_TUNER = -25;
    public static final int PENALTY_HIT_WARDEN = -40;
    public static final int PENALTY_KILL_WARDEN = -80;
    public static final int ENEMY_TRUST_THRESHOLD = -50;

    private static final class Grudge {
        long attackUntil;
        long lastHitTunerTick = -REPEAT_TICKS;
        long lastChargedWardenTick = -AGGRO_TICKS;
        long lastChatTick = -SAY_TICKS;
    }

    private static final Map<UUID, Grudge> GRUDGES = new ConcurrentHashMap<>();

    private SettlementAggroSC() {}

    private static void tell(ServerPlayer player, Component msg) {
        if (player != null && player.connection != null) {
            player.displayClientMessage(msg, false);
        }
    }

    private static boolean isValidTargetPlayer(ServerPlayer player) {
        return player != null
                && player.isAlive()
                && !player.isCreative()
                && !player.isSpectator()
                && !(player instanceof FakePlayer);
    }

    private static Grudge grudge(UUID playerId) {
        return GRUDGES.computeIfAbsent(playerId, k -> new Grudge());
    }

    public static boolean isHostileTo(ServerPlayer player, LivingEntity npc) {
        if (!isValidTargetPlayer(player)) return false;
        ServerLevel sl = player.serverLevel();
        long now = sl.getGameTime();
        Grudge g = GRUDGES.get(player.getUUID());
        if (g != null && g.attackUntil > now) {
            return true;
        }
        long persistentUntil = SettlementEconomySavedData.get(sl).getEnemyUntil(player.getUUID());
        return persistentUntil > now;
    }

    public static void clearGrudge(UUID playerId) {
        if (playerId != null) {
            GRUDGES.remove(playerId);
        }
    }

    public static void onHitTuner(ServerLevel sl, ServerPlayer player, SettlementTunerEntitySC tuner) {
        if (!isValidTargetPlayer(player)) return;
        long now = sl.getGameTime();
        UUID id = player.getUUID();
        Grudge g = grudge(id);

        boolean charge = (now < g.lastHitTunerTick) || (now - g.lastHitTunerTick >= REPEAT_TICKS);
        if (charge) {
            g.lastHitTunerTick = now;
            var eco = SettlementEconomySavedData.get(sl);
            eco.addTrust(id, PENALTY_HIT_TUNER);
            if (eco.getTrust(id) < ENEMY_TRUST_THRESHOLD) {
                eco.setEnemyUntil(id, Math.max(eco.getEnemyUntil(id), now + ENEMY_TICKS));
            }
        }
        g.attackUntil = Math.max(g.attackUntil, now + AGGRO_TICKS);
        alertNearbyWardens(sl, tuner, player);

        if (now < g.lastChatTick || now - g.lastChatTick >= SAY_TICKS) {
            g.lastChatTick = now;
            String penText = charge ? " (Доверие " + PENALTY_HIT_TUNER + ")" : "";
            tell(player, Component.literal(
                    "Страж купола: Не трогай жителей! Вы объявлены врагом поселения на 5 мин." + penText
            ).withStyle(ChatFormatting.RED));
        }
    }

    public static void onHitWarden(ServerLevel sl, ServerPlayer player, SettlementWardenEntitySC warden) {
        if (!isValidTargetPlayer(player)) return;
        long now = sl.getGameTime();
        UUID id = player.getUUID();
        Grudge g = grudge(id);

        boolean charge = (now < g.lastChargedWardenTick) || (now - g.lastChargedWardenTick >= AGGRO_TICKS);
        if (charge) {
            g.lastChargedWardenTick = now;
            var eco = SettlementEconomySavedData.get(sl);
            eco.addTrust(id, PENALTY_HIT_WARDEN);
            if (eco.getTrust(id) < ENEMY_TRUST_THRESHOLD) {
                eco.setEnemyUntil(id, Math.max(eco.getEnemyUntil(id), now + ENEMY_TICKS));
            }
            tell(player, Component.literal(
                    "Страж купола: Нападение на стражу! Вы объявлены врагом на 5 мин. (Доверие "
                            + PENALTY_HIT_WARDEN + ")"
            ).withStyle(ChatFormatting.RED));
            g.lastChatTick = now;
        }
        g.attackUntil = Math.max(g.attackUntil, now + AGGRO_TICKS);
        warden.setTarget(player);
        alertNearbyWardens(sl, warden, player);
    }

    public static void onKillWarden(ServerLevel sl, ServerPlayer player, SettlementWardenEntitySC warden) {
        if (!isValidTargetPlayer(player)) return;
        long now = sl.getGameTime();
        UUID id = player.getUUID();
        Grudge g = grudge(id);
        var eco = SettlementEconomySavedData.get(sl);
        eco.addTrust(id, PENALTY_KILL_WARDEN);
        if (eco.getTrust(id) > ENEMY_TRUST_THRESHOLD) {
            eco.setTrust(id, ENEMY_TRUST_THRESHOLD);
        }
        eco.setEnemyUntil(id, Math.max(eco.getEnemyUntil(id), now + ENEMY_TICKS));
        g.attackUntil = Math.max(g.attackUntil, now + AGGRO_TICKS);
        alertNearbyWardens(sl, warden, player);
        tell(player, Component.literal(
                "Вы убили Стража купола! Наладчики считают вас врагом (Доверие " + PENALTY_KILL_WARDEN + ")."
        ).withStyle(ChatFormatting.DARK_RED));
    }

    private static void alertNearbyWardens(ServerLevel sl, LivingEntity centerEntity, ServerPlayer offender) {
        AABB box = centerEntity.getBoundingBox().inflate(ALERT_RADIUS);
        for (SettlementWardenEntitySC w : sl.getEntitiesOfClass(SettlementWardenEntitySC.class, box)) {
            if (w.isAlive()) {
                w.setTarget(offender);
            }
        }
    }

    private static boolean isProtectedNpcZone(ServerLevel sl, LivingEntity npc) {
        return SubstrateBlocksAndItemsSC.isProtected(sl, npc.blockPosition())
                || EmbassyWorldGenSC.isInsideEmbassyCampus(sl, npc.blockPosition());
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttackEntity(AttackEntityEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer sp)) return;
        if (!isValidTargetPlayer(sp)) return;
        ServerLevel sl = sp.serverLevel();
        if (e.getTarget() instanceof SettlementTunerEntitySC tuner) {
            onHitTuner(sl, sp, tuner);
            if (isProtectedNpcZone(sl, tuner)) {
                e.setCanceled(true);
            }
        } else if (e.getTarget() instanceof SettlementWardenEntitySC warden) {
            onHitWarden(sl, sp, warden);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent e) {
        if (!(e.getEntity().level() instanceof ServerLevel sl)) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer sp)) return;
        if (!isValidTargetPlayer(sp)) return;

        LivingEntity victim = e.getEntity();
        if (victim instanceof SettlementTunerEntitySC tuner) {
            onHitTuner(sl, sp, tuner);
            if (isProtectedNpcZone(sl, tuner)) {
                e.setCanceled(true);
            }
        } else if (victim instanceof SettlementWardenEntitySC warden) {
            onHitWarden(sl, sp, warden);
        }
    }

    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent e) {
        LivingEntity victim = e.getEntity();
        if (victim instanceof SettlementWardenEntitySC warden
                && warden.level() instanceof ServerLevel sl
                && e.getSource().getEntity() instanceof ServerPlayer sp) {
            onKillWarden(sl, sp, warden);
            return;
        }
        if (victim instanceof ServerPlayer sp) {
            Grudge g = GRUDGES.get(sp.getUUID());
            if (g != null) {
                g.attackUntil = 0L;
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        Grudge g = GRUDGES.get(id);
        if (g != null && e.getEntity().level().getGameTime() >= g.attackUntil) {
            GRUDGES.remove(id);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        GRUDGES.clear();
    }
}
