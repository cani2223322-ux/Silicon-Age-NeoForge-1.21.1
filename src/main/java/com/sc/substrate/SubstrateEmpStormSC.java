package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorSuit;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.EnergyShieldSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import com.sc.substrate.SubstrateBlocksAndItemsSC.RelayBlockEntity;
import com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity;
import com.sc.substrate.SubstrateEntitiesSC.RenegadeArmoredMobSC;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.joml.Vector3f;

/**
 * Full 1.7.10-canonical EMP Storm system for the Substrate (Si-14) dimension:
 * - Deterministic per-day storm schedule (25% per 24 000-tick day, 3..5 min duration, 30 s warning)
 * - Manual override / testing via /scstorm start|now|pulse|stop|status persisted in SavedData
 * - Warning siren (SCSounds.STORM_SIREN) + chat alert 30 s before onset
 * - Periodic EMP pulses (every 20..36 s) during active storm:
 *   * Client flash + SCSounds.STORM_CRACKLE + running scanlines + top HUD timer
 *   * Suppresses 1 random worn armor piece for 3..4 s + heat + helium boil under open sky
 *   * Cover: >= 3 solid blocks overhead (within 48 blocks), Settlement Core dome, Field Generator EMP screen,
 *     active Substrate Relay (32 b), or raised Energy Shield with EMP Screen chip
 *   * Staggers exposed armored Renegades (Slowness II + Weakness II)
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SubstrateEmpStormSC {

    public static final int PHASE_CALM = 0;
    public static final int PHASE_WARNING = 1;
    public static final int PHASE_STORM = 2;

    public static final long DAY_TICKS = 24_000L;
    public static final int CHANCE_PCT = 25;
    public static final int MIN_TICKS = 3_600;
    public static final int MAX_TICKS = 6_000;
    public static final int WARN_TICKS = 600;
    public static final int DAY_MARGIN = 1_000;
    public static final int PULSE_MIN = 400;
    public static final int PULSE_MAX = 720;
    public static final int SUPPRESS_MIN = 60;
    public static final int SUPPRESS_MAX = 80;
    public static final int COVER_BLOCKS = 3;
    public static final int COVER_SCAN = 48;

    private static final long SALT = 0x5702AL;
    private static final String DATA_ID = "siliconage_emp_storm";
    private static final DustParticleOptions DUST_EMP =
            new DustParticleOptions(new Vector3f(0.76F, 0.45F, 1.0F), 1.3F);
    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private SubstrateEmpStormSC() {}

    // ---- Pure deterministic 1.7.10 schedule math (unit-testable without world) ----

    private static long mix(long seed, long a, long b) {
        long h = seed ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return h;
    }

    private static int pick(long h, int bound) {
        return (int) Math.floorMod(h, bound);
    }

    public static boolean rollsForDay(long seed, long day) {
        return pick(mix(seed ^ SALT, day, 1), 100) < CHANCE_PCT;
    }

    public static int durationOf(long seed, long day) {
        return MIN_TICKS + pick(mix(seed ^ SALT, day, 2), MAX_TICKS - MIN_TICKS + 1);
    }

    public static long startOf(long seed, long day) {
        int dur = durationOf(seed, day);
        int room = (int) Math.max(1L, DAY_TICKS - DAY_MARGIN - WARN_TICKS - dur);
        return day * DAY_TICKS + DAY_MARGIN + WARN_TICKS + pick(mix(seed ^ SALT, day, 3), room);
    }

    public static int scheduledPhaseAt(long seed, long now) {
        long day = Math.floorDiv(now, DAY_TICKS);
        if (!rollsForDay(seed, day)) return PHASE_CALM;
        long start = startOf(seed, day);
        long end = start + durationOf(seed, day);
        if (now >= start && now < end) return PHASE_STORM;
        if (now >= start - WARN_TICKS && now < start) return PHASE_WARNING;
        return PHASE_CALM;
    }

    public static int scheduledRemainingAt(long seed, long now) {
        long day = Math.floorDiv(now, DAY_TICKS);
        if (!rollsForDay(seed, day)) return 0;
        long start = startOf(seed, day);
        long end = start + durationOf(seed, day);
        if (now >= start && now < end) return (int) Math.max(0L, end - now);
        if (now >= start - WARN_TICKS && now < start) return (int) Math.max(0L, start - now);
        return 0;
    }

    // ---- SavedData for manual start/stop & pulse scheduling ----

    public static final class StormData extends SavedData {
        int lastPhase = PHASE_CALM;
        long overrideStart = -1L;
        long overrideEnd = -1L;
        long suppressedDay = Long.MIN_VALUE;
        long nextPulseTick = -1L;

        public static StormData load(CompoundTag t, HolderLookup.Provider r) {
            StormData d = new StormData();
            d.lastPhase = t.getInt("LastPhase");
            d.overrideStart = t.contains("OvStart") ? t.getLong("OvStart") : -1L;
            d.overrideEnd = t.contains("OvEnd") ? t.getLong("OvEnd") : -1L;
            d.suppressedDay = t.contains("SuppDay") ? t.getLong("SuppDay") : Long.MIN_VALUE;
            d.nextPulseTick = t.contains("NextPulse") ? t.getLong("NextPulse") : -1L;
            return d;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
            t.putInt("LastPhase", lastPhase);
            t.putLong("OvStart", overrideStart);
            t.putLong("OvEnd", overrideEnd);
            t.putLong("SuppDay", suppressedDay);
            t.putLong("NextPulse", nextPulseTick);
            return t;
        }
    }

    private static StormData data(ServerLevel sl) {
        return sl.getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(StormData::new, StormData::load), DATA_ID);
    }

    public record StormStatus(int phase, int remainingTicks) {}

    public static StormStatus getStatus(ServerLevel sl) {
        if (!SubstrateDimensionSC.isSubstrate(sl)) return new StormStatus(PHASE_CALM, 0);
        long now = sl.getGameTime();
        StormData d = data(sl);

        if (d.overrideEnd > now && d.overrideStart >= 0L) {
            if (now >= d.overrideStart) {
                return new StormStatus(PHASE_STORM, (int) (d.overrideEnd - now));
            }
            return new StormStatus(PHASE_WARNING, (int) (d.overrideStart - now));
        }

        long day = Math.floorDiv(now, DAY_TICKS);
        if (d.suppressedDay == day) return new StormStatus(PHASE_CALM, 0);

        int phase = scheduledPhaseAt(sl.getSeed(), now);
        int rem = scheduledRemainingAt(sl.getSeed(), now);
        return new StormStatus(phase, rem);
    }

    public static boolean isStormActive(ServerLevel sl) {
        return getStatus(sl).phase() == PHASE_STORM;
    }

    public static boolean isWarningOrStorm(ServerLevel sl) {
        return getStatus(sl).phase() != PHASE_CALM;
    }

    public static void startManualStorm(ServerLevel sl, int warnTicks, int durationTicks) {
        long now = sl.getGameTime();
        StormData d = data(sl);
        d.overrideStart = now + Math.max(0, warnTicks);
        d.overrideEnd = d.overrideStart + Math.max(200, durationTicks);
        d.suppressedDay = Long.MIN_VALUE;
        d.nextPulseTick = d.overrideStart + 80L;
        d.setDirty();
    }

    public static void stopStorm(ServerLevel sl) {
        long now = sl.getGameTime();
        StormData d = data(sl);
        d.overrideStart = -1L;
        d.overrideEnd = -1L;
        d.suppressedDay = Math.floorDiv(now, DAY_TICKS);
        d.nextPulseTick = -1L;
        d.lastPhase = PHASE_CALM;
        d.setDirty();
        broadcast(sl, PHASE_CALM, 0, false);
    }

    // ---- Cover detection (3+ solid overhead blocks, Settlement Dome, EMP Screen, Relay, Shield) ----

    public static int countSolidCoverAbove(Level level, BlockPos feetPos) {
        int solid = 0;
        int maxY = Math.min(level.getMaxBuildHeight() - 1, feetPos.getY() + 2 + COVER_SCAN);
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos(feetPos.getX(), feetPos.getY() + 2, feetPos.getZ());
        for (int y = feetPos.getY() + 2; y <= maxY; y++) {
            mp.setY(y);
            BlockState st = level.getBlockState(mp);
            if (!st.isAir() && st.isSolidRender(level, mp)) {
                if (++solid >= COVER_BLOCKS) return solid;
            }
        }
        return solid;
    }

    public static boolean isCoveredFromStorm(ServerLevel sl, BlockPos feetPos, double x, double y, double z) {
        if (countSolidCoverAbove(sl, feetPos) >= COVER_BLOCKS) return true;
        if (SettlementCoreBlockEntity.isInsideAnyDome(sl, x, y, z)) return true;
        if (FieldGeneratorBlockEntity.isProtectedByEmpScreen(sl, x, y, z)) return true;
        return RelayBlockEntity.hasActiveRelayNear(sl, feetPos, 32);
    }

    public static boolean isPlayerCovered(ServerLevel sl, Player player) {
        if (isCoveredFromStorm(sl, player.blockPosition(), player.getX(), player.getY(), player.getZ())) {
            return true;
        }
        return EnergyShieldSC.isProtectedByShieldEmpScreen(player);
    }

    // ---- EMP Pulse application ----

    public static boolean applyPulseToPlayer(ServerLevel sl, Player player) {
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) return false;
        if (isPlayerCovered(sl, player)) return false;

        // Ambient EMP sparks around exposed player
        sl.sendParticles(DUST_EMP, player.getX(), player.getY() + 1.1, player.getZ(),
                18, 0.55, 0.75, 0.55, 0.04);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.1, player.getZ(),
                12, 0.5, 0.7, 0.5, 0.08);

        List<EquipmentSlot> worn = new ArrayList<>(4);
        for (EquipmentSlot eq : ARMOR_SLOTS) {
            ItemStack st = player.getItemBySlot(eq);
            if (st.getItem() instanceof ItemEnergyArmorSC) worn.add(eq);
        }

        if (!worn.isEmpty()) {
            EquipmentSlot chosen = worn.get(sl.random.nextInt(worn.size()));
            ItemStack piece = player.getItemBySlot(chosen);
            ItemEnergyArmorSC armor = (ItemEnergyArmorSC) piece.getItem();
            if (armor.getSuit() == ArmorSuit.SINGULAR && armor.getEnergy(piece) > 0L) {
                armor.discharge(piece, 2_000L, armor.getSuit().chargeTier(), false);
                armor.addHeat(piece, 6);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal(
                            "ЭМИ-импульс поглощён Сингулярной бронёй (-2000 EU)")
                            .withStyle(ChatFormatting.LIGHT_PURPLE), true);
                }
                return true;
            }
            int jam = SUPPRESS_MIN + sl.random.nextInt(SUPPRESS_MAX - SUPPRESS_MIN + 1);
            ItemEnergyArmorSC.setJamTicks(piece, Math.max(ItemEnergyArmorSC.getJamTicks(piece), jam));
            armor.discharge(piece, 5_000L, armor.getSuit().chargeTier(), false);
            armor.addHeat(piece, 12);
            armor.drainGas(piece, "liquid_helium", 25, false);
            if (player instanceof ServerPlayer sp) {
                String slotName = switch (chosen) {
                    case HEAD -> "Шлем";
                    case CHEST -> "Нагрудник";
                    case LEGS -> "Поножи";
                    case FEET -> "Ботинки";
                    default -> "Броня";
                };
                sp.displayClientMessage(Component.literal(
                        "ЭМИ-импульс! Подавлен: " + slotName + " (" + String.format("%.1f", jam / 20.0)
                                + " с) - укройтесь под куполом или крышей!")
                        .withStyle(ChatFormatting.RED), true);
            }
            return true;
        }

        // No energy armor worn: drain held energy item or apply light static shock
        ItemStack held = player.getMainHandItem();
        if (held.getItem() instanceof IEnergyItemSC eu && eu.getTier(held) != Tier.SV) {
            eu.discharge(held, 2_500L, eu.getTier(held), false);
        } else {
            player.hurt(sl.damageSources().magic(), 1.0F);
        }
        if (player instanceof ServerPlayer sp) {
            sp.displayClientMessage(Component.literal(
                    "ЭМИ-импульс под открытым небом! Укройтесь под куполом или крышей (3+ бл.)")
                    .withStyle(ChatFormatting.RED), true);
        }
        return true;
    }

    public static void triggerPulseNow(ServerLevel sl) {
        if (!SubstrateDimensionSC.isSubstrate(sl)) return;
        StormStatus st = getStatus(sl);
        int phase = st.phase() == PHASE_CALM ? PHASE_STORM : st.phase();
        broadcast(sl, phase, st.remainingTicks(), true);

        List<ServerPlayer> players = List.copyOf(sl.players());
        for (ServerPlayer sp : players) {
            applyPulseToPlayer(sl, sp);
            // Also stagger nearby exposed armored Renegades within 96 blocks
            for (RenegadeArmoredMobSC mob : sl.getEntitiesOfClass(RenegadeArmoredMobSC.class,
                    new AABB(sp.blockPosition()).inflate(96.0D), e -> e.isAlive())) {
                if (isCoveredFromStorm(sl, mob.blockPosition(), mob.getX(), mob.getY(), mob.getZ())) continue;
                mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1, false, true));
                mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true));
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        mob.getX(), mob.getY() + 1.1, mob.getZ(), 8, 0.4, 0.6, 0.4, 0.06);
            }
        }
    }

    private static void broadcast(ServerLevel sl, int phase, int remainingTicks, boolean pulse) {
        for (ServerPlayer sp : sl.players()) {
            SCNetwork.sendStormState(sp, phase, remainingTicks, pulse, isPlayerCovered(sl, sp));
        }
    }

    // ---- Server tick & dimension join hooks ----

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || !SubstrateDimensionSC.isSubstrate(sl)) return;
        if (sl.players().isEmpty()) return;

        long now = sl.getGameTime();
        StormData d = data(sl);
        StormStatus st = getStatus(sl);

        // Phase transition notifications & siren
        if (st.phase() != d.lastPhase) {
            int prev = d.lastPhase;
            d.lastPhase = st.phase();
            if (st.phase() == PHASE_WARNING) {
                int sec = Math.max(1, st.remainingTicks() / 20);
                for (ServerPlayer sp : sl.players()) {
                    sp.playNotifySound(SCSounds.STORM_SIREN.get(), SoundSource.WEATHER, 0.95F, 1.0F);
                    sp.sendSystemMessage(Component.literal(
                            "[ЭМИ-буря] Приближается электромагнитная буря (через " + sec
                                    + " с)! Укройтесь под куполом Поселения или крышей (3+ блока).")
                            .withStyle(ChatFormatting.GOLD));
                }
            } else if (st.phase() == PHASE_STORM) {
                d.nextPulseTick = now + 100L;
                for (ServerPlayer sp : sl.players()) {
                    sp.playNotifySound(SCSounds.STORM_CRACKLE.get(), SoundSource.WEATHER, 0.9F, 0.95F);
                    sp.sendSystemMessage(Component.literal(
                            "[ЭМИ-буря] Буря началась! Под открытым небом возможны ЭМИ-импульсы по броне.")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
                }
            } else if (prev == PHASE_STORM) {
                d.nextPulseTick = -1L;
                for (ServerPlayer sp : sl.players()) {
                    sp.sendSystemMessage(Component.literal(
                            "[ЭМИ-буря] Электромагнитная буря стихла.")
                            .withStyle(ChatFormatting.AQUA));
                }
            }
            d.setDirty();
            broadcast(sl, st.phase(), st.remainingTicks(), false);
        } else if (now % 20L == 0L) {
            // 1 Hz timer sync while warning/storm is active
            if (st.phase() != PHASE_CALM) {
                broadcast(sl, st.phase(), st.remainingTicks(), false);
            }
        }

        // Active storm atmospheric sparks & periodic pulses
        if (st.phase() == PHASE_STORM) {
            if (now % 10L == 0L) {
                for (ServerPlayer sp : sl.players()) {
                    if (isPlayerCovered(sl, sp)) continue;
                    double ox = (sl.random.nextDouble() - 0.5D) * 18.0D;
                    double oy = 1.0D + sl.random.nextDouble() * 6.0D;
                    double oz = (sl.random.nextDouble() - 0.5D) * 18.0D;
                    sl.sendParticles(DUST_EMP, sp.getX() + ox, sp.getY() + oy, sp.getZ() + oz,
                            4, 0.4, 0.4, 0.4, 0.02);
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, sp.getX() + ox, sp.getY() + oy, sp.getZ() + oz,
                            3, 0.3, 0.3, 0.3, 0.05);
                }
            }
            if (d.nextPulseTick <= 0L) {
                d.nextPulseTick = now + PULSE_MIN + sl.random.nextInt(PULSE_MAX - PULSE_MIN + 1);
                d.setDirty();
            } else if (now >= d.nextPulseTick) {
                d.nextPulseTick = now + PULSE_MIN + sl.random.nextInt(PULSE_MAX - PULSE_MIN + 1);
                d.setDirty();
                triggerPulseNow(sl);
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerEnterSubstrate(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (SubstrateDimensionSC.SUBSTRATE_LEVEL.equals(event.getTo())) {
            StormStatus st = getStatus(sp.serverLevel());
            SCNetwork.sendStormState(sp, st.phase(), st.remainingTicks(), false, isPlayerCovered(sp.serverLevel(), sp));
        } else {
            SCNetwork.sendStormState(sp, PHASE_CALM, 0, false, true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer sp)) return;
        if (SubstrateDimensionSC.isSubstrate(sp.serverLevel())) {
            StormStatus st = getStatus(sp.serverLevel());
            SCNetwork.sendStormState(sp, st.phase(), st.remainingTicks(), false, isPlayerCovered(sp.serverLevel(), sp));
        }
    }

    // ---- Command /scstorm start|now|pulse|stop|status ----

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var root = Commands.literal("scstorm");

        root.then(Commands.literal("status").executes(ctx -> {
            var src = ctx.getSource();
            ServerLevel sub = src.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
            if (sub == null) {
                src.sendFailure(Component.literal("Измерение Подложка Si-14 не загружено."));
                return 0;
            }
            StormStatus st = getStatus(sub);
            String phaseName = switch (st.phase()) {
                case PHASE_WARNING -> "ПРЕДУПРЕЖДЕНИЕ (" + (st.remainingTicks() / 20) + " с до бури)";
                case PHASE_STORM -> "АКТИВНАЯ БУРЯ (осталось " + formatTime(st.remainingTicks()) + ")";
                default -> "ШТИЛЬ (нет бури)";
            };
            String extra = "";
            if (src.getEntity() instanceof ServerPlayer sp && SubstrateDimensionSC.isSubstrate(sp.serverLevel())) {
                extra = isPlayerCovered(sp.serverLevel(), sp) ? " | Вы в УКРЫТИИ" : " | ОТКРЫТОЕ НЕБО!";
            }
            String msg = "[ЭМИ-буря Si-14] " + phaseName + extra;
            src.sendSuccess(() -> Component.literal(msg), false);
            return 1;
        }));

        root.then(Commands.literal("start").requires(s -> s.hasPermission(2)).executes(ctx -> {
            var src = ctx.getSource();
            ServerLevel sub = src.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
            if (sub == null) return 0;
            startManualStorm(sub, 200, 4_800); // 10 s warning + 4 min storm
            src.sendSuccess(() -> Component.literal("[ЭМИ-буря] Запущена: предупреждение 10 с, затем буря 4 мин."), true);
            return 1;
        }));

        root.then(Commands.literal("now").requires(s -> s.hasPermission(2)).executes(ctx -> {
            var src = ctx.getSource();
            ServerLevel sub = src.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
            if (sub == null) return 0;
            startManualStorm(sub, 0, 4_800); // Immediate 4 min storm
            src.sendSuccess(() -> Component.literal("[ЭМИ-буря] Немедленно запущена на 4 мин."), true);
            return 1;
        }));

        root.then(Commands.literal("pulse").requires(s -> s.hasPermission(2)).executes(ctx -> {
            var src = ctx.getSource();
            ServerLevel sub = src.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
            if (sub == null) return 0;
            triggerPulseNow(sub);
            src.sendSuccess(() -> Component.literal("[ЭМИ-буря] ЭМИ-импульс выполнен."), true);
            return 1;
        }));

        root.then(Commands.literal("stop").requires(s -> s.hasPermission(2)).executes(ctx -> {
            var src = ctx.getSource();
            ServerLevel sub = src.getServer().getLevel(SubstrateDimensionSC.SUBSTRATE_LEVEL);
            if (sub == null) return 0;
            stopStorm(sub);
            src.sendSuccess(() -> Component.literal("[ЭМИ-буря] Остановлена."), true);
            return 1;
        }));

        event.getDispatcher().register(root);
    }

    public static String formatTime(int ticks) {
        int sec = Math.max(0, ticks / 20);
        return String.format("%d:%02d", sec / 60, sec % 60);
    }
}
