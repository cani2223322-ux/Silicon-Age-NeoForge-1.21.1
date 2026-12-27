package com.sc.radiation;

import com.sc.SiliconAgeMod;
import com.sc.init.SCContent1;
import com.sc.init.SCContent4;
import com.sc.item.RadiationItemsSC;
import com.sc.machine.SCToolType;
import com.sc.worldgen.OreEntry;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class RadiationSC {
    public static final float THROUGH_LEAD = 0.02F;
    public static final float THROUGH_LEAD_GLASS = 0.05F;
    public static final float THROUGH_WATER = 0.6F;
    public static final float THROUGH_SOLID = 0.7F;
    public static final float MAX_LEVEL = 20.0F;
    public static final int LEAD_SUIT_PART_PCT = 22;
    public static final double SPEED_PER_PART = 0.15D;
    public static final int STALE_TICKS = 40;

    private static final ResourceLocation WEIGHT =
            SiliconAgeMod.id("lead_suit_weight");
    private static final TagKey<Block> LEAD = TagKey.create(
            Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("c", "storage_blocks/lead"));

    @FunctionalInterface
    public interface FieldShieldHook {
        float shield(Player player, float incomingLevel);
    }

    public static volatile FieldShieldHook fieldShield = (p, lvl) -> 0.0F;

    private record Source(float level, int radius, long tick, boolean piercing) {}

    private static final Map<ResourceKey<Level>, Map<BlockPos, Source>> SOURCES =
            new HashMap<>();

    private RadiationSC() {}

    public static void report(Level world, BlockPos pos, float level, int radius) {
        report(world, pos, level, radius, false);
    }

    public static void reportPiercing(Level world, BlockPos pos, float level, int radius) {
        report(world, pos, level, radius, true);
    }

    private static void report(Level world, BlockPos pos, float level,
                               int radius, boolean piercing) {
        if (world.isClientSide) return;
        var sources = SOURCES.computeIfAbsent(world.dimension(), k -> new HashMap<>());
        if (!(level > 0) || radius <= 0) {
            sources.remove(pos);
            return;
        }
        sources.put(pos.immutable(), new Source(level, radius, world.getGameTime(), piercing));
    }

    public static void clearAllForTest() {
        SOURCES.clear();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        SOURCES.clear();
    }

    public static float blockPasses(Level level, BlockPos pos, BlockState state) {
        if (state.isAir()) return 1.0F;
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (state.is(SCContent1.LEAD_BLOCK.get()) || state.is(LEAD)
                || path.equals("capsule_port") || path.equals("data_port"))
            return THROUGH_LEAD;
        if (state.is(SCContent1.LEAD_GLASS.get())) return THROUGH_LEAD_GLASS;
        if (state.getFluidState().is(FluidTags.WATER)) return THROUGH_WATER;
        return state.isSolidRender(level, pos) ? THROUGH_SOLID : 1.0F;
    }

    public static float through(Level level, double x0, double y0, double z0,
                                double x1, double y1, double z1) {
        int x = Mth.floor(x0), y = Mth.floor(y0), z = Mth.floor(z0);
        int ex = Mth.floor(x1), ey = Mth.floor(y1), ez = Mth.floor(z1);
        double dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        int sx = Mth.sign(dx), sy = Mth.sign(dy), sz = Mth.sign(dz);
        double inf = Double.POSITIVE_INFINITY;
        double ax = sx == 0 ? inf : Math.abs(1.0 / dx);
        double ay = sy == 0 ? inf : Math.abs(1.0 / dy);
        double az = sz == 0 ? inf : Math.abs(1.0 / dz);
        double tx = sx == 0 ? inf : (sx > 0 ? x + 1.0 - x0 : x0 - x) * ax;
        double ty = sy == 0 ? inf : (sy > 0 ? y + 1.0 - y0 : y0 - y) * ay;
        double tz = sz == 0 ? inf : (sz > 0 ? z + 1.0 - z0 : z0 - z) * az;
        float pass = 1.0F;
        var pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 256; i++) {
            if (x == ex && y == ey && z == ez) break;
            double t = Math.min(tx, Math.min(ty, tz));
            if (t > 1.0) break;
            if (tx == t) { x += sx; tx += ax; }
            if (ty == t) { y += sy; ty += ay; }
            if (tz == t) { z += sz; tz += az; }
            if (x == ex && z == ez && (y == ey || y == ey - 1)) continue;
            pos.set(x, y, z);
            if (!level.hasChunkAt(pos)) return 0.0F;
            pass *= blockPasses(level, pos, level.getBlockState(pos));
            if (pass == 0.0F) break;
        }
        return pass;
    }

    public static float fromSources(Level level, double px, double py, double pz) {
        if (level.isClientSide) return 0.0F;
        var sources = SOURCES.get(level.dimension());
        if (sources == null) return 0.0F;
        long now = level.getGameTime();
        sources.values().removeIf(s -> now < s.tick || now - s.tick > STALE_TICKS);
        float total = 0.0F;
        for (var entry : sources.entrySet()) {
            var p = entry.getKey();
            var s = entry.getValue();
            double x = p.getX() + 0.5, y = p.getY() + 0.5, z = p.getZ() + 0.5;
            double dx = px - x, dy = py - y, dz = pz - z;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (distance >= s.radius) continue;
            float pass = s.piercing ? 1.0F : through(level, x, y, z, px, py, pz);
            total += s.level * (float) (1.0 - distance / s.radius) * pass;
            if (total >= MAX_LEVEL) return MAX_LEVEL;
        }
        return total;
    }

    public static float carriedLevel(Player player) {
        var inv = player.getInventory();
        var capsule = SCContent4.tool(SCToolType.ISOTOPE_CAPSULE).get();
        var stone = SCContent1.stoneOre(OreEntry.MONAZITE).get().asItem();
        var deep = SCContent1.deepslateOre(OreEntry.MONAZITE).get().asItem();
        float total = 0.0F;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            var stack = inv.getItem(i);
            if (stack.is(capsule)) total += 0.3F * stack.getCount();
            else if (stack.is(stone) || stack.is(deep))
                total += 0.25F * stack.getCount() / 64.0F;
        }
        return total;
    }

    public static int leadSuitParts(Player player) {
        int parts = 0;
        for (var stack : player.getArmorSlots())
            if (stack.getItem() instanceof RadiationItemsSC.LeadArmorItem) parts++;
        return parts;
    }

    public static float doseOf(Player player) {
        return Mth.clamp(player.getPersistentData().getFloat("scRadDose"), 0F, 100F);
    }

    public static void setDose(Player player, float dose) {
        player.getPersistentData().putFloat("scRadDose",
                Float.isNaN(dose) ? 0F : Mth.clamp(dose, 0F, 100F));
    }

    public static float lastLevelOf(Player player) {
        return player.getPersistentData().getFloat("scRadLevel");
    }

    public static int lastProtectionPct(Player player) {
        return player.getPersistentData().getInt("scRadProtection");
    }

    public static float computeEffectiveLevelReadOnly(Player player) {
        if (!player.isCreative() && !player.isSpectator()) {
            return lastLevelOf(player);
        }
        float raw = Math.min(MAX_LEVEL, carriedLevel(player)
                + fromSources(player.level(), player.getX(), player.getEyeY(), player.getZ()));
        return raw * (1.0F - leadSuitParts(player) * LEAD_SUIT_PART_PCT / 100.0F);
    }

    public static float computeEffectiveLevel(Player player) {
        float raw = Math.min(MAX_LEVEL, carriedLevel(player)
                + fromSources(player.level(), player.getX(), player.getEyeY(), player.getZ()));
        float rawShield = fieldShield.shield(player, raw);
        float shield = Float.isFinite(rawShield) ? Mth.clamp(rawShield, 0F, raw) : 0F;
        return (raw - shield) * (1.0F - leadSuitParts(player) * LEAD_SUIT_PART_PCT / 100.0F);
    }

    public static void evaluateAndTickPlayer(Player player) {
        if (player.level().isClientSide) return;
        boolean survival = !player.isCreative() && !player.isSpectator();
        int parts = survival ? leadSuitParts(player) : 0;
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            var old = speed.getModifier(WEIGHT);
            double amount = -SPEED_PER_PART * parts;
            if (old != null && old.amount() != amount) speed.removeModifier(WEIGHT);
            if (parts > 0 && speed.getModifier(WEIGHT) == null)
                speed.addTransientModifier(new AttributeModifier(WEIGHT, amount,
                        AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (!survival) {
            var data = player.getPersistentData();
            data.putFloat("scRadLevel", 0F);
            data.putInt("scRadProtection", 0);
            player.removeEffect(MobEffects.CONFUSION);
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            player.removeEffect(MobEffects.WEAKNESS);
            player.removeEffect(MobEffects.HUNGER);
            player.removeEffect(MobEffects.WITHER);
            return;
        }
        if (parts >= 4) {
            player.setSprinting(false);
            if (player.isInWater()) {
                var v = player.getDeltaMovement();
                player.setDeltaMovement(v.x, Math.min(v.y, -0.08D), v.z);
                player.hurtMarked = true;
            }
        }
        if (player.tickCount % 20 != 0) return;
        float effective = computeEffectiveLevel(player);
        var data = player.getPersistentData();
        data.putFloat("scRadLevel", effective);
        data.putInt("scRadProtection", parts * LEAD_SUIT_PART_PCT);
        setDose(player, doseOf(player) + (effective > 0F ? effective : -0.1F));
        float dose = doseOf(player);
        if (dose >= 10F) player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100));
        if (dose >= 25F) player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60));
        if (dose >= 40F) player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60));
        if (dose >= 60F) player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 60));
        if (dose >= 80F) player.addEffect(new MobEffectInstance(MobEffects.WITHER, 60));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post e) {
        evaluateAndTickPlayer(e.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone e) {
        if (e.isWasDeath()) return;
        var src = e.getOriginal().getPersistentData();
        var dst = e.getEntity().getPersistentData();
        dst.putFloat("scRadDose", src.getFloat("scRadDose"));
        dst.putFloat("scRadLevel", src.getFloat("scRadLevel"));
        dst.putInt("scRadProtection", src.getInt("scRadProtection"));
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed e) {
        Player p = e.getEntity();
        if (!p.isCreative() && !p.isSpectator() && leadSuitParts(p) >= 3)
            e.setNewSpeed(e.getNewSpeed() * 0.75F);
    }

    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent e) {
        if (e.getEntity() instanceof Player p && !p.isCreative() && !p.isSpectator() && leadSuitParts(p) >= 4)
            p.setDeltaMovement(p.getDeltaMovement().multiply(1.0, 0.6, 1.0));
    }
}
