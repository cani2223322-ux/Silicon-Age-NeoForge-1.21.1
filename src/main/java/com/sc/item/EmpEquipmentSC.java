package com.sc.item;

import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.ToolChipKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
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
                                + (unlockedModes(gun).size() == 1 ? " (чипы режимов — в Станции)" : "");
                    }
                    p.displayClientMessage(Component.literal(message), true);
                } else if (p.getCooldowns().isOnCooldown(this) || !fireAtLook(sl, p, gun))
                    return InteractionResultHolder.fail(gun);
                else p.getCooldowns().addCooldown(this,
                            Math.round(getMode(gun).cooldown * (modernised ? .75F : 1F)));
            }
            return InteractionResultHolder.sidedSuccess(gun, level.isClientSide);
        }

        private boolean spend(ItemStack gun, @Nullable Player shooter, EmpMode mode) {
            if (!gun.is(this) || read(gun, JAM) > 0 || read(gun, HEAT) >= heatCap)
                return false;
            long cost = hasModule(gun, EmpModuleKind.EFFICIENT) ? mode.cost * 3 / 4 : mode.cost;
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
            discharge(gun, own, getTier(gun), false);
            int heat = ToolModulesSC.applyHeatGain(gun,
                    switch (mode) { case POINT -> 40; case PULSE -> 120; case SIPHON -> 20; });
            write(gun, HEAT, Math.max(0, read(gun, HEAT)) + heat);
            return true;
        }

        private long limit(EmpMode mode) {
            if (mode == EmpMode.SIPHON) return modernised ? 160_000L : 80_000L;
            long base = mode == EmpMode.POINT ? 100_000L : 250_000L;
            return modernised ? base * 5 / 4 : base;
        }

        private void recover(ItemStack gun, @Nullable Player shooter, long drained) {
            long amount = drained * (hasModule(gun, EmpModuleKind.EFFICIENT) ? 3 : 2) / 4;
            amount -= charge(gun, amount, getTier(gun), false);
            if (amount <= 0 || shooter == null) return;
            ItemStack chest = shooter.getItemBySlot(EquipmentSlot.CHEST);
            IEnergyItemSC e = energy(chest);
            if (e != null && chest != gun) e.charge(chest, amount, getTier(gun), false);
        }

        public boolean fireAtEntity(ServerLevel level, @Nullable Player shooter,
                                    ItemStack gun, LivingEntity target) {
            return fire(level, shooter, gun, target, null, target.getBoundingBox().getCenter());
        }

        public boolean fireAtBlock(ServerLevel level, @Nullable Player shooter,
                                   ItemStack gun, BlockPos targetPos) {
            return fire(level, shooter, gun, null, targetPos, Vec3.atCenterOf(targetPos));
        }

        public boolean fireAtLook(ServerLevel level, Player shooter, ItemStack gun) {
            Vec3 start = shooter.getEyePosition();
            double range = getMode(gun).range * (hasModule(gun, EmpModuleKind.FOCUS) ? 1.5 : 1);
            Vec3 end = start.add(shooter.getLookAngle().scale(range));
            BlockHitResult block = level.clip(new ClipContext(start, end,
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
            end = block.getLocation();
            EntityHitResult hit = ProjectileUtil.getEntityHitResult(shooter, start, end,
                    new AABB(start, end).inflate(1), e -> e instanceof LivingEntity
                            && e.isAlive() && !e.isSpectator() && e.isPickable(),
                    start.distanceToSqr(end));
            if (hit != null) return fire(level, shooter, gun, (LivingEntity) hit.getEntity(),
                    null, hit.getLocation());
            return block.getType() == HitResult.Type.BLOCK && fire(level, shooter, gun,
                    null, block.getBlockPos(), end);
        }

        private boolean fire(ServerLevel level, @Nullable Player shooter, ItemStack gun,
                             @Nullable LivingEntity target, @Nullable BlockPos pos, Vec3 hit) {
            if (target != null && (target == shooter || target.level() != level
                    || !target.isAlive() || target.isSpectator())) return false;
            if (pos != null && !level.hasChunkAt(pos)) return false;
            EmpMode mode = getMode(gun);
            if (pos != null && com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isProtectedByEmpScreen(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)) {
                pos = null;
            }
            var machine = pos != null && level.getBlockEntity(pos) instanceof BlockEntityEnergyBase m
                    ? m : null;
            IEnergyHandlerSC handler = machine != null ? machine : pos == null ? null
                    : level.getCapability(SCCapabilities.EU_BLOCK, pos, null);
            var targets = new ArrayList<LivingEntity>();
            if (target != null && !com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                    .isProtectedByEmpScreen(level, target.getX(), target.getY(), target.getZ())
                    && !EnergyShieldSC.isProtectedByShieldEmpScreen(target)) {
                targets.add(target);
            }
            if (hasModule(gun, EmpModuleKind.WIDE))
                targets.addAll(level.getEntitiesOfClass(LivingEntity.class,
                        new AABB(hit, hit).inflate(3.5), e -> e != shooter && e != target
                                && e.isAlive() && !e.isSpectator() && e.distanceToSqr(hit) <= 12.25
                                && !com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                                        .isProtectedByEmpScreen(level, e.getX(), e.getY(), e.getZ())
                                && !EnergyShieldSC.isProtectedByShieldEmpScreen(e)
                                && (!(shooter != null && e instanceof Player ep) || shooter.canHarmPlayer(ep))));
            if ((handler == null && targets.isEmpty()) || !spend(gun, shooter, mode)) return false;
            long drained = 0, max = limit(mode);
            if (machine != null) {
                drained = Math.min(max, machine.getEnergyStored());
                machine.setEnergyStoredDirect(machine.getEnergyStored() - drained);
                if (mode == EmpMode.PULSE) machine.setPowerOn(false);
                CompoundTag data = machine.getPersistentData();
                data.putInt(JAM, Math.max(data.getInt(JAM), mode.jamTicks));
                machine.setChanged();
            } else if (handler != null) drained = handler.extractEnergy(max, false);
            long pool = Math.max(0L, max - drained);
            for (LivingEntity entity : targets) {
                if (shooter != null && entity instanceof Player ep && !shooter.canHarmPlayer(ep)) continue;
                long remaining = mode == EmpMode.SIPHON ? pool : max;
                double y = (hit.y - entity.getY()) / Math.max(.01, entity.getBbHeight());
                EquipmentSlot preferred = y > .78 ? EquipmentSlot.HEAD : y > .45
                        ? EquipmentSlot.CHEST : y > .15 ? EquipmentSlot.LEGS : EquipmentSlot.FEET;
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
                    if (mode == EmpMode.POINT) break;
                }
            }
            if (mode == EmpMode.SIPHON) recover(gun, shooter, drained);
            return true;
        }
    }
}
