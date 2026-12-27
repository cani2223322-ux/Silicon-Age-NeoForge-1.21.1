package com.sc.item;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.ToolChipKind;
import com.sc.registry.SCSounds;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

public final class EmpEquipmentSC {
    private EmpEquipmentSC() {}

    public enum EmpMode {
        POINT(50_000L, 32, 100, 20, 0x6ED7FF, "ТОЧЕЧНЫЙ"),
        PULSE(150_000L, 32, 160, 400, 0xBA84FF, "ИМПУЛЬС"),
        SIPHON(5_000L, 16, 40, 10, 0x82EC64, "СИФОН");

        public final long cost;
        public final int range, jamTicks, cooldown, color;
        public final String ruName;

        EmpMode(long cost, int range, int jamTicks, int cooldown, int color, String ruName) {
            this.cost = cost;
            this.range = range;
            this.jamTicks = jamTicks;
            this.cooldown = cooldown;
            this.color = color;
            this.ruName = ruName;
        }
    }

    private static int read(ItemStack stack, String key) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getInt(key);
    }

    private static void write(ItemStack stack, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (value == 0) tag.remove(key);
            else tag.putInt(key, value);
        });
    }

    private static @Nullable IEnergyItemSC energy(ItemStack stack) {
        if (stack.isEmpty()) return null;
        IEnergyItemSC cap = stack.getCapability(SCCapabilities.EU_ITEM);
        return cap != null ? cap : stack.getItem() instanceof IEnergyItemSC e ? e : null;
    }

    private static DustParticleOptions modeDust(EmpMode mode, float size) {
        int rgb = mode.color;
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        return new DustParticleOptions(new Vector3f(r, g, b), size);
    }

    private static SoundEvent modeShotSound(EmpMode mode) {
        return switch (mode) {
            case POINT -> SCSounds.EMP_SHOT.get();
            case PULSE -> SCSounds.EMP_PULSE.get();
            case SIPHON -> SCSounds.EMP_SIPHON.get();
        };
    }

    /** Sends canonical 3D crackling lightning beam via S2C packet + spawns short impact sparks burst. */
    private static void spawnEmpBeam(ServerLevel level, @Nullable Player shooter, Vec3 end, EmpMode mode,
                                     boolean suppressed, boolean absorbed, boolean wideWave) {
        int fxKind = absorbed ? 3 : switch (mode) {
            case POINT -> 0;
            case PULSE -> 1;
            case SIPHON -> 2;
        };
        if (shooter != null) {
            com.sc.network.SCNetwork.sendEmpFxNear(level, shooter.getId(), fxKind, end);
        }

        DustParticleOptions dust = modeDust(mode, 1.05F);
        int sparks = suppressed ? 14 : 8;
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, sparks, 0.22, 0.22, 0.22, 0.14);
        level.sendParticles(dust, end.x, end.y, end.z, suppressed ? 8 : 4, 0.20, 0.20, 0.20, 0.04);

        if (wideWave && !absorbed) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y + 0.1, end.z, 10, 0.45, 0.25, 0.45, 0.18);
        }
    }

    private static Vec3 muzzleStart(Player shooter) {
        Vec3 eye = shooter.getEyePosition();
        Vec3 look = shooter.getLookAngle();
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 right = look.cross(up);
        if (right.lengthSqr() < 1e-4) right = new Vec3(1, 0, 0);
        else right = right.normalize();
        return eye.add(look.scale(0.65)).add(right.scale(0.24)).add(0.0, -0.14, 0.0);
    }

    private static String fmtEu(long eu) {
        if (eu >= 1_000_000L) return String.format("%.2fM", eu / 1_000_000.0);
        if (eu >= 1_000L) return String.format("%.1fk", eu / 1_000.0);
        return Long.toString(eu);
    }

    public static class ItemEmpModuleSC extends Item {
        private final EmpModuleKind kind;

        public ItemEmpModuleSC(EmpModuleKind kind, Item.Properties props) {
            super(props.stacksTo(16));
            this.kind = kind;
        }

        public EmpModuleKind getKind() { return kind; }
    }

    public static class ItemEmpGunSC extends Item implements IEnergyItemSC {
        private static final String MODS = "scEmpMods", MODE = "scEmpMode";
        private static final String HEAT = "scHeat", JAM = "scEmpJam";
        private static final EquipmentSlot[] SLOTS = {
                EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS,
                EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
        };
        private final boolean modernised;
        private final int heatCap, dissipation;

        public ItemEmpGunSC(boolean modernised, Item.Properties props) {
            super(props.stacksTo(1));
            this.modernised = modernised;
            heatCap = modernised ? 350 : 200;
            dissipation = modernised ? 4 : 2;
        }

        public boolean isModernised() { return modernised; }

        public int getHeatPercent(ItemStack s) {
            return read(s, HEAT) * 100 / Math.max(1, heatCap);
        }

        public int getModuleMask(ItemStack s) {
            return read(s, MODS) & ((1 << EmpModuleKind.values().length) - 1);
        }

        public boolean hasModule(ItemStack s, EmpModuleKind kind) {
            return kind != null && (getModuleMask(s) & kind.bit()) != 0;
        }

        public int installedModuleCount(ItemStack s) {
            return Integer.bitCount(getModuleMask(s));
        }

        public List<EmpModuleKind> getInstalledModules(ItemStack s) {
            List<EmpModuleKind> list = new ArrayList<>();
            int mask = getModuleMask(s);
            for (EmpModuleKind k : EmpModuleKind.values()) {
                if ((mask & k.bit()) != 0) list.add(k);
            }
            return list;
        }

        public boolean installModule(ItemStack s, EmpModuleKind kind) {
            if (!s.is(this) || kind == null || hasModule(s, kind)
                    || ToolModulesSC.getUsedSlots(s) >= ToolModulesSC.getMaxSlots(s)) {
                return false;
            }
            write(s, MODS, getModuleMask(s) | kind.bit());
            return true;
        }

        public boolean removeModule(ItemStack s, EmpModuleKind kind) {
            if (!s.is(this) || kind == null || !hasModule(s, kind)) return false;
            write(s, MODS, getModuleMask(s) & ~kind.bit());
            return true;
        }

        public List<EmpModuleKind> removeAllModules(ItemStack s) {
            List<EmpModuleKind> existing = getInstalledModules(s);
            if (!existing.isEmpty()) write(s, MODS, 0);
            return existing;
        }

        /** Base POINT always works; PULSE and SIPHON require their respective modular chips! */
        public boolean isModeUnlocked(ItemStack s, EmpMode mode) {
            if (mode == null || mode == EmpMode.POINT) return true;
            if (mode == EmpMode.PULSE) return ToolModulesSC.isChipActive(s, ToolChipKind.EMP_PULSE);
            if (mode == EmpMode.SIPHON) return ToolModulesSC.isChipActive(s, ToolChipKind.EMP_SIPHON);
            return false;
        }

        public List<EmpMode> unlockedModes(ItemStack s) {
            List<EmpMode> list = new ArrayList<>();
            for (EmpMode m : EmpMode.values()) {
                if (isModeUnlocked(s, m)) list.add(m);
            }
            return list;
        }

        public EmpMode getMode(ItemStack s) {
            EmpMode[] modes = EmpMode.values();
            EmpMode selected = modes[Math.clamp(read(s, MODE), 0, modes.length - 1)];
            return isModeUnlocked(s, selected) ? selected : EmpMode.POINT;
        }

        public boolean setMode(ItemStack s, EmpMode mode) {
            if (!isModeUnlocked(s, mode)) return false;
            write(s, MODE, mode.ordinal());
            return true;
        }

        public EmpMode cycleMode(ItemStack s) {
            List<EmpMode> allowed = unlockedModes(s);
            if (allowed.isEmpty()) return EmpMode.POINT;
            EmpMode cur = getMode(s);
            int idx = allowed.indexOf(cur);
            EmpMode next = allowed.get((idx + 1) % allowed.size());
            write(s, MODE, next.ordinal());
            return next;
        }

        @Override public Tier getTier(ItemStack s) { return modernised ? Tier.EV : Tier.HV; }

        @Override public long getMaxEnergy(ItemStack s) {
            long base = (modernised ? 2_000_000L : 500_000L)
                    * (hasModule(s, EmpModuleKind.CAPACITY) ? 2 : 1);
            return ToolModulesSC.applyCapacityMultiplier(s, base);
        }

        @Override public long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }

        @Override public long charge(ItemStack s, long amount, Tier tier, boolean simulate) {
            if (amount <= 0 || tier == null || tier.ordinal() < getTier(s).ordinal()) return 0;
            long stored = getEnergy(s), n = Math.min(amount, getMaxEnergy(s) - stored);
            if (!simulate && n > 0)
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored + n, 0L));
            return n;
        }

        @Override public long discharge(ItemStack s, long amount, Tier tier, boolean simulate) {
            if (amount <= 0 || tier == null) return 0;
            long stored = getEnergy(s), n = Math.min(amount, stored);
            if (!simulate && n > 0)
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored - n, 0L));
            return n;
        }

        @Override public boolean isBarVisible(ItemStack s) { return true; }
        @Override public int getBarWidth(ItemStack s) {
            return Math.round(13F * getEnergy(s) / Math.max(1L, getMaxEnergy(s)));
        }
        @Override public int getBarColor(ItemStack s) { return getMode(s).color; }

        @Override public void inventoryTick(ItemStack s, Level level, Entity entity,
                                            int slot, boolean selected) {
            if (level.isClientSide) return;
            int heat = read(s, HEAT), jam = read(s, JAM);
            int cooling = ToolModulesSC.applyCooling(s,
                    dissipation * (hasModule(s, EmpModuleKind.COOLING) ? 2 : 1));
            if (heat > 0) write(s, HEAT, Math.max(0, heat - cooling));
            if (jam > 0) write(s, JAM, jam - 1);
        }

        @Override public InteractionResultHolder<ItemStack> use(Level level, Player p,
                                                                InteractionHand hand) {
            ItemStack gun = p.getItemInHand(hand);
            if (level instanceof ServerLevel sl) {
                if (p.isShiftKeyDown()) {
                    ItemStack off = p.getOffhandItem();
                    String message;
                    if (off.getItem() instanceof ItemEmpModuleSC mod
                            && installModule(gun, mod.getKind())) {
                        off.shrink(1);
                        message = "ПЭ-1 + " + ToolModulesSC.empModuleRuName(mod.getKind());
                    } else {
                        EmpMode next = cycleMode(gun);
                        message = "ПЭ-1: " + next.ruName
                                + (unlockedModes(gun).size() == 1
                                        ? " (для Импульса/Сифона вставьте чипы на Станции брони)" : "");
                    }
                    p.displayClientMessage(Component.literal(message).withStyle(ChatFormatting.AQUA), true);
                    return InteractionResultHolder.sidedSuccess(gun, false);
                }

                if (p.getCooldowns().isOnCooldown(this)) {
                    return InteractionResultHolder.consume(gun);
                }
                if (read(gun, JAM) > 0) {
                    sl.playSound(null, p.blockPosition(), SCSounds.POWER_OFF.get(), SoundSource.PLAYERS, 0.7F, 0.8F);
                    p.displayClientMessage(Component.literal("ПЭ-1: заглушен вражеским ЭМИ!")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.consume(gun);
                }
                if (read(gun, HEAT) >= heatCap) {
                    sl.playSound(null, p.blockPosition(), SCSounds.EMP_OVERHEAT.get(), SoundSource.PLAYERS, 0.85F, 1.0F);
                    p.displayClientMessage(Component.literal("ПЭ-1: перегрев! Остывание...")
                            .withStyle(ChatFormatting.RED), true);
                    return InteractionResultHolder.consume(gun);
                }

                int cd = fireInteractiveAtLook(sl, p, gun);
                if (cd > 0) {
                    p.getCooldowns().addCooldown(this, cd);
                }
                return InteractionResultHolder.sidedSuccess(gun, false);
            }
            // Return success on client too so offhand shield does not hijack right-click when firing PE-1!
            return InteractionResultHolder.sidedSuccess(gun, true);
        }

        private boolean spendAmount(ItemStack gun, @Nullable Player shooter, long cost, int heatGain) {
            if (!gun.is(this) || read(gun, JAM) > 0 || read(gun, HEAT) >= heatCap) {
                return false;
            }
            long own = Math.min(cost, getEnergy(gun)), missing = cost - own;
            if (missing > 0) {
                if (shooter == null) return false;
                ItemStack chest = shooter.getItemBySlot(EquipmentSlot.CHEST);
                IEnergyItemSC e = energy(chest);
                if (e == null || chest == gun || read(chest, JAM) > 0
                        || e.discharge(chest, missing, getTier(gun), true) != missing)
                    return false;
                if (e.discharge(chest, missing, getTier(gun), false) != missing) return false;
            }
            if (own > 0) discharge(gun, own, getTier(gun), false);
            if (heatGain > 0) {
                int heat = ToolModulesSC.applyHeatGain(gun, heatGain);
                write(gun, HEAT, Math.min(heatCap, Math.max(0, read(gun, HEAT)) + heat));
            }
            return true;
        }

        private boolean spend(ItemStack gun, @Nullable Player shooter, EmpMode mode) {
            long cost = hasModule(gun, EmpModuleKind.EFFICIENT) ? mode.cost * 3 / 4 : mode.cost;
            int heat = switch (mode) { case POINT -> 40; case PULSE -> 120; case SIPHON -> 20; };
            return spendAmount(gun, shooter, cost, heat);
        }

        private long limit(EmpMode mode) {
            if (mode == EmpMode.SIPHON) return modernised ? 160_000L : 80_000L;
            long base = mode == EmpMode.POINT ? 100_000L : 250_000L;
            return modernised ? base * 5 / 4 : base;
        }

        private long recover(ItemStack gun, @Nullable Player shooter, long drained) {
            long amount = drained * (hasModule(gun, EmpModuleKind.EFFICIENT) ? 3 : 2) / 4;
            long totalRecovered = 0L;
            long toGun = charge(gun, amount, getTier(gun), false);
            totalRecovered += toGun;
            amount -= toGun;
            if (amount <= 0 || shooter == null) return totalRecovered;
            ItemStack chest = shooter.getItemBySlot(EquipmentSlot.CHEST);
            IEnergyItemSC e = energy(chest);
            if (e != null && chest != gun) {
                totalRecovered += e.charge(chest, amount, getTier(gun), false);
            }
            return totalRecovered;
        }

        public boolean fireAtEntity(ServerLevel level, @Nullable Player shooter,
                                    ItemStack gun, LivingEntity target) {
            return fire(level, shooter, gun, target, null, target.getBoundingBox().getCenter());
        }

        public boolean fireAtBlock(ServerLevel level, @Nullable Player shooter,
                                   ItemStack gun, BlockPos targetPos) {
            return fire(level, shooter, gun, null, targetPos, Vec3.atCenterOf(targetPos));
        }

        private static boolean isValidEmpTarget(@Nullable Player shooter, LivingEntity e) {
            if (e == null || e == shooter || !e.isAlive() || e.isSpectator() || e.isInvulnerable()) {
                return false;
            }
            if (e instanceof Player ep) {
                if (ep.isCreative()) return false;
                if (shooter != null && !shooter.canHarmPlayer(ep)) return false;
            }
            return shooter == null || !shooter.isAlliedTo(e);
        }

        private static boolean hasClearEmpLos(ServerLevel level, Vec3 origin,
                                              @Nullable BlockPos ignoredBlock, LivingEntity e) {
            Vec3 dest = e.getBoundingBox().getCenter();
            Vec3 start = origin;
            if (ignoredBlock != null && BlockPos.containing(start).equals(ignoredBlock)) {
                Vec3 dir = dest.subtract(start);
                if (dir.lengthSqr() > 1e-4) start = start.add(dir.normalize().scale(0.6));
            }
            BlockHitResult hit = level.clip(new ClipContext(
                    start, dest, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (hit.getType() == HitResult.Type.MISS) return true;
            return ignoredBlock != null && hit.getBlockPos().equals(ignoredBlock);
        }

        public boolean fireAtLook(ServerLevel level, Player shooter, ItemStack gun) {
            Vec3 start = shooter.getEyePosition();
            double range = getMode(gun).range * (hasModule(gun, EmpModuleKind.FOCUS) ? 1.5 : 1.0);
            Vec3 end = start.add(shooter.getLookAngle().scale(range));
            BlockHitResult block = level.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            end = block.getLocation();
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(shooter, start, end,
                    new AABB(start, end).inflate(1.0), e -> e instanceof LivingEntity le
                            && isValidEmpTarget(shooter, le) && e.isPickable(),
                    start.distanceToSqr(end));
            if (hit != null) {
                return fire(level, shooter, gun, (LivingEntity) hit.getEntity(), null, hit.getLocation());
            }
            return block.getType() == HitResult.Type.BLOCK
                    && fire(level, shooter, gun, null, block.getBlockPos(), end);
        }

        /** Interactive player firing: ALWAYS produces visible lightning beam, sound, and clear actionbar feedback. */
        private int fireInteractiveAtLook(ServerLevel level, Player shooter, ItemStack gun) {
            EmpMode mode = getMode(gun);
            Vec3 eye = shooter.getEyePosition();
            Vec3 muzzle = muzzleStart(shooter);
            double range = mode.range * (hasModule(gun, EmpModuleKind.FOCUS) ? 1.5 : 1.0);
            Vec3 end = eye.add(shooter.getLookAngle().scale(range));
            BlockHitResult block = level.clip(new ClipContext(eye, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            end = block.getLocation();
            EntityHitResult entHit = ProjectileUtil.getEntityHitResult(shooter, eye, end,
                    new AABB(eye, end).inflate(1.0), e -> e instanceof LivingEntity le
                            && isValidEmpTarget(shooter, le) && e.isPickable(),
                    eye.distanceToSqr(end));

            LivingEntity target = entHit != null ? (LivingEntity) entHit.getEntity() : null;
            BlockPos pos = (target == null && block.getType() == HitResult.Type.BLOCK) ? block.getBlockPos() : null;
            Vec3 hitPos = entHit != null ? entHit.getLocation() : end;
            if (target != null && !isValidEmpTarget(shooter, target)) {
                target = null;
                pos = null;
            }

            // Check if blocked by Force Field EMP Screen or Shield EMP Screen (do NOT drain target shield before shooter pays!)
            boolean blockedByField = false;
            boolean blockedByShield = false;
            if (target != null) {
                blockedByField = com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                        .isProtectedByEmpScreen(level, target.getX(), target.getY(), target.getZ());
                blockedByShield = !blockedByField && EnergyShieldSC.canShieldBlockEmp(target);
            } else if (pos != null) {
                blockedByField = com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                        .isProtectedByEmpScreen(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            }

            if (blockedByField || blockedByShield) {
                long qCost = Math.max(1_000L, mode.cost / 4);
                if (!spendAmount(gun, shooter, qCost, 10)) {
                    level.playSound(null, shooter.blockPosition(), SCSounds.POWER_OFF.get(), SoundSource.PLAYERS, 0.7F, 0.9F);
                    shooter.displayClientMessage(Component.literal("ПЭ-1: недостаточно энергии EU!")
                            .withStyle(ChatFormatting.RED), true);
                    return 10;
                }
                if (blockedByShield && target != null) {
                    EnergyShieldSC.isProtectedByShieldEmpScreen(target);
                }
                spawnEmpBeam(level, shooter, hitPos, mode, false, true, false);
                level.playSound(null, shooter.blockPosition(), modeShotSound(mode), SoundSource.PLAYERS, 0.75F, 1.0F);
                level.playSound(null, BlockPos.containing(hitPos), SCSounds.FIELD_ZAP.get(), SoundSource.PLAYERS, 0.9F, 1.2F);
                shooter.displayClientMessage(Component.literal("ПЭ-1: заблокировано ЭМИ-экраном!")
                        .withStyle(ChatFormatting.AQUA), true);
                return 15;
            }

            // Try full suppression on electronic block or entity
            if (target != null || pos != null) {
                FireOutcome res = executeFire(level, shooter, gun, target, pos, hitPos, muzzle);
                if (res.succeeded) {
                    return Math.round(mode.cooldown * (modernised ? 0.75F : 1.0F));
                }
                if (res.outOfEnergy) {
                    level.playSound(null, shooter.blockPosition(), SCSounds.POWER_OFF.get(), SoundSource.PLAYERS, 0.7F, 0.9F);
                    shooter.displayClientMessage(Component.literal("ПЭ-1: недостаточно энергии EU (нужно "
                                    + fmtEu(mode.cost) + " EU)!")
                            .withStyle(ChatFormatting.RED), true);
                    return 10;
                }
            }

            // Dry/test discharge into air, non-electronic block, or non-armored mob: still fires visible lightning!
            if (!spendAmount(gun, shooter, 1_000L, 5)) {
                level.playSound(null, shooter.blockPosition(), SCSounds.POWER_OFF.get(), SoundSource.PLAYERS, 0.7F, 0.9F);
                shooter.displayClientMessage(Component.literal("ПЭ-1: разряжен (0 EU)!")
                        .withStyle(ChatFormatting.RED), true);
                return 10;
            }
            spawnEmpBeam(level, shooter, hitPos, mode, false, false, mode == EmpMode.PULSE || hasModule(gun, EmpModuleKind.WIDE));
            level.playSound(null, shooter.blockPosition(), modeShotSound(mode), SoundSource.PLAYERS, 0.75F, 1.05F);
            String msg = target != null
                    ? ("ПЭ-1 [" + mode.ruName + "]: у цели нет электроники")
                    : ("ПЭ-1 [" + mode.ruName + "]: нет электронной цели в прицеле");
            shooter.displayClientMessage(Component.literal(msg).withStyle(ChatFormatting.GRAY), true);
            return 10;
        }

        private record FireOutcome(boolean succeeded, boolean outOfEnergy) {}

        private boolean fire(ServerLevel level, @Nullable Player shooter, ItemStack gun,
                             @Nullable LivingEntity target, @Nullable BlockPos pos, Vec3 hit) {
            Vec3 muzzle = shooter != null ? muzzleStart(shooter) : hit.add(0, 1.2, 0);
            return executeFire(level, shooter, gun, target, pos, hit, muzzle).succeeded;
        }

        private FireOutcome executeFire(ServerLevel level, @Nullable Player shooter, ItemStack gun,
                                        @Nullable LivingEntity target, @Nullable BlockPos pos,
                                        Vec3 hit, Vec3 muzzle) {
            if (target != null && (target.level() != level || !isValidEmpTarget(shooter, target))) {
                return new FireOutcome(false, false);
            }
            if (pos != null && !level.hasChunkAt(pos)) {
                return new FireOutcome(false, false);
            }
            EmpMode mode = getMode(gun);
            final BlockPos losIgnorePos = pos;
            if (pos != null && com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isProtectedByEmpScreen(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
                pos = null;
            }
            var machine = pos != null && level.getBlockEntity(pos) instanceof BlockEntityEnergyBase m
                    ? m : null;
            IEnergyHandlerSC handler = machine != null ? machine : pos == null ? null
                    : level.getCapability(SCCapabilities.EU_BLOCK, pos, null);
            var targets = new ArrayList<LivingEntity>();
            var shieldBlockers = new ArrayList<LivingEntity>();
            if (target != null && !com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isProtectedByEmpScreen(level, target.getX(), target.getY(), target.getZ())) {
                if (EnergyShieldSC.canShieldBlockEmp(target)) {
                    shieldBlockers.add(target);
                } else {
                    targets.add(target);
                }
            }
            boolean wide = hasModule(gun, EmpModuleKind.WIDE);
            if (wide) {
                for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(hit, hit).inflate(3.5), e -> e != target
                                && e.distanceToSqr(hit) <= 12.25
                                && isValidEmpTarget(shooter, e)
                                && hasClearEmpLos(level, hit, losIgnorePos, e)
                                && !com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                                        .isProtectedByEmpScreen(level, e.getX(), e.getY(), e.getZ()))) {
                    if (EnergyShieldSC.canShieldBlockEmp(e)) {
                        shieldBlockers.add(e);
                    } else {
                        targets.add(e);
                    }
                }
            }
            if (handler == null && targets.isEmpty()) {
                return new FireOutcome(false, false);
            }
            if (!spend(gun, shooter, mode)) {
                return new FireOutcome(false, true);
            }
            for (LivingEntity sb : shieldBlockers) {
                EnergyShieldSC.isProtectedByShieldEmpScreen(sb);
            }

            long drained = 0, max = limit(mode);
            boolean hitMachine = false;
            if (machine != null) {
                hitMachine = true;
                drained = Math.min(max, machine.getEnergyStored());
                machine.setEnergyStoredDirect(machine.getEnergyStored() - drained);
                if (mode == EmpMode.PULSE) machine.setPowerOn(false);
                CompoundTag data = machine.getPersistentData();
                data.putInt(JAM, Math.max(data.getInt(JAM), mode.jamTicks));
                machine.applyEmpJam(mode.jamTicks);
                machine.setChanged();
            } else if (handler != null) {
                hitMachine = true;
                drained = handler.extractEnergy(max, false);
            }

            long pool = Math.max(0L, max - drained);
            int jammedItems = 0;
            for (LivingEntity entity : targets) {
                if (shooter != null && entity instanceof Player ep && !shooter.canHarmPlayer(ep)) continue;
                long remaining = mode == EmpMode.SIPHON ? pool : max;
                double y = (hit.y - entity.getY()) / Math.max(.01, entity.getBbHeight());
                EquipmentSlot preferred = y > .78 ? EquipmentSlot.HEAD : y > .45
                        ? EquipmentSlot.CHEST : y > .15 ? EquipmentSlot.LEGS : EquipmentSlot.FEET;
                boolean entityHitElec = false;
                for (int i = -1; i < SLOTS.length; i++) {
                    if (i < 0 && mode != EmpMode.POINT) continue;
                    ItemStack s = entity.getItemBySlot(i < 0 ? preferred : SLOTS[i]);
                    IEnergyItemSC e = energy(s);
                    if (e == null || s == gun) continue;
                    long n = remaining > 0 ? e.discharge(s, remaining, e.getTier(s), false) : 0;
                    remaining -= n;
                    if (mode == EmpMode.SIPHON) pool = Math.max(0L, pool - n);
                    drained += n;
                    write(s, JAM, Math.max(read(s, JAM), mode.jamTicks));
                    jammedItems++;
                    entityHitElec = true;
                    if (mode == EmpMode.POINT) break;
                }
                if (entityHitElec && !(entity instanceof Player)) {
                    // Brief EMP stagger on armored hostile mobs (e.g. Substrate Renegades / Wardens)
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, mode.jamTicks, 1, false, true));
                    entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, mode.jamTicks, 1, false, true));
                } else if (!entityHitElec && !(entity instanceof Player)) {
                    entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 0, false, false));
                }
            }

            long recovered = 0L;
            if (mode == EmpMode.SIPHON && drained > 0L) {
                recovered = recover(gun, shooter, drained);
            }

            boolean suppressed = hitMachine || jammedItems > 0;
            spawnEmpBeam(level, shooter, hit, mode, suppressed, false, mode == EmpMode.PULSE || wide);
            BlockPos soundOrigin = shooter != null ? shooter.blockPosition() : BlockPos.containing(hit);
            level.playSound(null, soundOrigin, modeShotSound(mode), SoundSource.PLAYERS, 0.85F, 1.0F);
            if (suppressed) {
                level.playSound(null, BlockPos.containing(hit), SCSounds.EMP_SUPPRESS.get(), SoundSource.PLAYERS, 0.9F, 1.0F);
            }

            if (shooter != null) {
                String sec = String.format("%.1f", mode.jamTicks / 20.0);
                String status;
                ChatFormatting col;
                if (mode == EmpMode.SIPHON && suppressed) {
                    status = "ПЭ-1 [СИФОН]: откачано " + fmtEu(drained) + " EU (+" + fmtEu(recovered) + " EU)";
                    col = ChatFormatting.GREEN;
                } else if (hitMachine) {
                    status = "ПЭ-1 [" + mode.ruName + "]: механизм заглушен (" + sec + " с, -" + fmtEu(drained) + " EU)";
                    col = ChatFormatting.AQUA;
                } else if (jammedItems > 0) {
                    status = "ПЭ-1 [" + mode.ruName + "]: снаряжение цели заглушено (" + sec + " с, -" + fmtEu(drained) + " EU)";
                    col = ChatFormatting.AQUA;
                } else {
                    status = "ПЭ-1 [" + mode.ruName + "]: цель без электроники";
                    col = ChatFormatting.GRAY;
                }
                shooter.displayClientMessage(Component.literal(status).withStyle(col), true);
            }
            return new FireOutcome(true, false);
        }
    }
}
