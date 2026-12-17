package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.DrillType;
import com.sc.equipment.SawType;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class PoweredMiningToolsSC {
    private PoweredMiningToolsSC() {}
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);
    private record Broken(ServerLevel level, BlockPos pos, boolean placed) {}
    private static final Map<Player, Broken> BROKEN = new WeakHashMap<>();

    public static final class PlacedLogsData extends SavedData {
        private final Set<Long> logs = new HashSet<>();
        private static PlacedLogsData load(CompoundTag tag, HolderLookup.Provider provider) {
            PlacedLogsData data = new PlacedLogsData();
            for (long pos : tag.getLongArray("logs")) data.logs.add(pos);
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
            tag.putLongArray("logs", logs.stream().mapToLong(Long::longValue).toArray());
            return tag;
        }
        private static PlacedLogsData get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(PlacedLogsData::new, PlacedLogsData::load, null),
                    "siliconage_placed_logs");
        }
        public static void markPlaced(ServerLevel level, BlockPos pos) {
            PlacedLogsData data = get(level);
            if (data.logs.add(pos.asLong())) data.setDirty();
        }
        public static void clearPlaced(ServerLevel level, BlockPos pos) {
            PlacedLogsData data = get(level);
            if (data.logs.remove(pos.asLong())) data.setDirty();
        }
        public static boolean isPlayerPlaced(ServerLevel level, BlockPos pos) {
            return get(level).logs.contains(pos.asLong());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getEntity() instanceof Player
                && event.getPlacedBlock().is(BlockTags.LOGS))
            PlacedLogsData.markPlaced(level, event.getPos());
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos().immutable();
        BROKEN.put(event.getPlayer(), new Broken(level, pos, PlacedLogsData.isPlayerPlaced(level, pos)));
        PlacedLogsData.clearPlaced(level, pos);
    }

    private static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }
    private static void put(ItemStack s, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(key, value));
    }
    private static void flag(ItemStack s, String key, boolean value) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putBoolean(key, value));
    }
    public static long getEnergy(ItemStack s, long max) {
        var charge = s.get(SCDataComponents.EU_CHARGE.get());
        return charge == null ? 0L : Math.clamp(charge.energy(), 0L, Math.max(0L, max));
    }
    public static void setEnergy(ItemStack s, long value, long max) {
        s.set(SCDataComponents.EU_CHARGE.get(),
                new SCDataComponents.EuCharge(Math.clamp(value, 0L, Math.max(0L, max)), 0L));
    }
    private static boolean jammed(ItemStack s) { return data(s).getInt("scEmpJam") > 0; }
    public static boolean trySpendEu(ItemStack tool, @Nullable Player player, long cost, Tier tier) {
        return spend(tool, player, cost, tier, false);
    }
    private static boolean spend(ItemStack tool, @Nullable Player player, long cost, Tier tier, boolean simulate) {
        if (cost <= 0 || player != null && player.getAbilities().instabuild) return true;
        if (jammed(tool) || !(tool.getItem() instanceof IEnergyItemSC eu)) return false;
        long own = eu.discharge(tool, cost, tier, true);
        long needed = cost - own;
        if (needed == 0) return simulate || eu.discharge(tool, cost, tier, false) == cost;
        if (player == null) return false;
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest == tool || jammed(chest) || !(chest.getItem() instanceof IEnergyItemSC chestEu)
                || chestEu.discharge(chest, needed, chestEu.getTier(chest), true) != needed) return false;
        if (simulate) return true;
        if (chestEu.discharge(chest, needed, chestEu.getTier(chest), false) == needed
                && (own == 0 || eu.discharge(tool, own, tier, false) == own)) return true;
        return false;
    }
    public static int getHeat(ItemStack s) { return Math.max(0, data(s).getInt("scHeat")); }
    public static void addHeat(ItemStack s, int delta, int cap) {
        put(s, "scHeat", Math.clamp((long) getHeat(s) + delta, 0, Math.max(0, cap)));
    }
    public static void coolTick(ItemStack s, int dissipation) {
        if (getHeat(s) > 0 && dissipation > 0) addHeat(s, -dissipation, Integer.MAX_VALUE);
    }
    private static void tick(ItemStack s, Level level, int dissipation) {
        if (level.isClientSide) return;
        int jam = data(s).getInt("scEmpJam");
        if (jam > 0) put(s, "scEmpJam", jam - 1);
        coolTick(s, dissipation);
    }
    private static long transfer(ItemStack s, IEnergyItemSC eu, long amount, Tier tier, boolean sim, boolean in) {
        if (amount <= 0 || tier == null || (in && tier.ordinal() < eu.getTier(s).ordinal())) return 0;
        long stored = eu.getEnergy(s), max = eu.getMaxEnergy(s);
        long moved = Math.min(amount, in ? max - stored : stored);
        if (!sim && moved > 0) setEnergy(s, stored + (in ? moved : -moved), max);
        return moved;
    }
    private static int width(ItemStack s, IEnergyItemSC eu) {
        return (int) Math.round(13.0 * eu.getEnergy(s) / eu.getMaxEnergy(s));
    }
    @SubscribeEvent
    public static void harvest(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        ItemStack s = player.getMainHandItem();
        if (s.getItem() instanceof ItemDrillSC d && d.matches(event.getTargetBlock()))
            event.setCanHarvest(spend(s, player, d.type.euPerBlock(), d.type.chargeTier(), true));
    }
    private static boolean remove(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos pos,
                                  int cost, Tier tier, int cap) {
        BlockState state = l.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.BEDROCK) || state.hasBlockEntity() || getHeat(s) >= cap
                || state.getDestroySpeed(l, pos) < 0 || p != null && !l.mayInteract(p, pos)) return false;
        if (!spend(s, p, cost, tier, true)) return false;
        if (!l.destroyBlock(pos, false, p)) return false;
        trySpendEu(s, p, cost, tier);
        if (p == null || !p.getAbilities().instabuild) Block.dropResources(state, l, pos, null, p, s);
        PlacedLogsData.clearPlaced(l, pos);
        addHeat(s, 1, cap);
        return true;
    }

    public static class ItemDrillSC extends Item implements IEnergyItemSC {
        private final DrillType type;
        public ItemDrillSC(DrillType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public DrillType getDrillType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return type.maxCharge(); }
        public long getEnergy(ItemStack s) { return PoweredMiningToolsSC.getEnergy(s, type.maxCharge()); }
        public long charge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, true); }
        public long discharge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, false); }
        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < type.maxCharge(); }
        @Override public int getBarWidth(ItemStack s) { return width(s, this); }
        @Override public int getBarColor(ItemStack s) { return 0x32C8FF; }
        public int getAreaRadius(ItemStack s) { return Math.clamp(data(s).getInt("scDrillRadius"), 0, type.maxAreaRadius()); }
        public void setAreaRadius(ItemStack s, int r) { put(s, "scDrillRadius", Math.clamp(r, 0, type.maxAreaRadius())); }
        public boolean isSilkMode(ItemStack s) { return data(s).getBoolean("scDrillSilk"); }
        public void setSilkMode(ItemStack s, boolean silk) { flag(s, "scDrillSilk", silk); }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
            ItemStack s = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return InteractionResultHolder.pass(s);
            if (!l.isClientSide) {
                int r = (getAreaRadius(s) + 1) % (type.maxAreaRadius() + 1);
                setAreaRadius(s, r);
                if (r == 0 && type.fortune() > 0) setSilkMode(s, !isSilkMode(s));
                int size = 2 * r + 1;
                p.displayClientMessage(Component.literal(size + "×" + size + (isSilkMode(s) ? " | Silk" : "")), true);
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
        private boolean matches(BlockState b) { return b.is(BlockTags.MINEABLE_WITH_PICKAXE) || b.is(BlockTags.MINEABLE_WITH_SHOVEL); }
        @Override public boolean isCorrectToolForDrops(ItemStack s, BlockState b) { return matches(b) && !jammed(s) && getEnergy(s) >= type.euPerBlock(); }
        @Override public float getDestroySpeed(ItemStack s, BlockState b) { return isCorrectToolForDrops(s, b) ? type.speed() : 1F; }
        public static int breakArea(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos o, Direction face) {
            if (!(s.getItem() instanceof ItemDrillSC d)) return 0;
            int r = d.getAreaRadius(s), count = 0;
            DrillType t = d.type;
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
                BlockPos pos = switch (face.getAxis()) {
                    case X -> o.offset(0, a, b);
                    case Y -> o.offset(a, 0, b);
                    case Z -> o.offset(a, b, 0);
                };
                if (ACTIVE.get() && pos.equals(o) || !l.hasChunkAt(pos)) continue;
                if (d.matches(l.getBlockState(pos)) && remove(l, p, s, pos, t.euPerBlock(), t.chargeTier(), t.heatCapacity())) count++;
            }
            return count;
        }
        @Override public boolean mineBlock(ItemStack s, Level l, BlockState b, BlockPos o, LivingEntity e) {
            if (!(l instanceof ServerLevel sl) || !(e instanceof Player p) || ACTIVE.get() || !matches(b)) return false;
            if (!trySpendEu(s, p, type.euPerBlock(), type.chargeTier())) return false;
            addHeat(s, 1, type.heatCapacity());
            ACTIVE.set(true);
            try { breakArea(sl, p, s, o, getPlayerPOVHitResult(l, p, ClipContext.Fluid.NONE).getDirection()); }
            finally { ACTIVE.remove(); }
            return true;
        }
        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int i, boolean selected) { tick(s, l, type.heatDissipation()); }
    }

    public static class ItemSawSC extends Item implements IEnergyItemSC {
        private final SawType type;
        public ItemSawSC(SawType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public SawType getSawType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return type.maxCharge(); }
        public long getEnergy(ItemStack s) { return PoweredMiningToolsSC.getEnergy(s, type.maxCharge()); }
        public long charge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, true); }
        public long discharge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, false); }
        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < type.maxCharge(); }
        @Override public int getBarWidth(ItemStack s) { return width(s, this); }
        @Override public int getBarColor(ItemStack s) { return 0x32C8FF; }
        public boolean isTreeMode(ItemStack s) { CompoundTag t = data(s); return !t.contains("scSawTree") || t.getBoolean("scSawTree"); }
        public void setTreeMode(ItemStack s, boolean enabled) { flag(s, "scSawTree", enabled); }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
            ItemStack s = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return InteractionResultHolder.pass(s);
            if (!l.isClientSide) {
                setTreeMode(s, !isTreeMode(s));
                p.displayClientMessage(Component.literal("Tree: " + (isTreeMode(s) ? "ON" : "OFF")), true);
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
        private boolean matches(BlockState b) { return b.is(BlockTags.MINEABLE_WITH_AXE) || b.is(BlockTags.LEAVES) || b.is(BlockTags.WOOL); }
        @Override public boolean isCorrectToolForDrops(ItemStack s, BlockState b) { return matches(b) && !jammed(s) && getEnergy(s) >= type.euPerBlock(); }
        @Override public float getDestroySpeed(ItemStack s, BlockState b) { return isCorrectToolForDrops(s, b) ? type.speed() : 1F; }
        public static int fellNaturalTree(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos o) {
            if (!(s.getItem() instanceof ItemSawSC saw) || !saw.isTreeMode(s) || p != null && p.isShiftKeyDown()
                    || !ACTIVE.get() && !l.getBlockState(o).is(BlockTags.LOGS) || PlacedLogsData.isPlayerPlaced(l, o)) return 0;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(o.immutable()); seen.add(o.immutable());
            int count = 0;
            SawType t = saw.type;
            while (!queue.isEmpty()) {
                BlockPos pos = queue.removeFirst();
                if (!(ACTIVE.get() && pos.equals(o))) {
                    if (!l.getBlockState(pos).is(BlockTags.LOGS) || PlacedLogsData.isPlayerPlaced(l, pos)) continue;
                    if (!remove(l, p, s, pos, t.euPerBlock(), t.chargeTier(), t.heatCapacity())) continue;
                    count++;
                }
                for (BlockPos q : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
                    if (!l.hasChunkAt(q)) continue;
                    BlockState state = l.getBlockState(q);
                    if (state.is(BlockTags.LEAVES) && !state.hasBlockEntity() && state.getDestroySpeed(l, q) >= 0
                            && (p == null || l.mayInteract(p, q))) l.destroyBlock(q, true, p);
                    else if (seen.size() < 128 && state.is(BlockTags.LOGS) && q.getY() >= pos.getY()
                            && q.getY() <= pos.getY() + 1 && Math.abs(q.getX() - pos.getX()) <= 1
                            && Math.abs(q.getZ() - pos.getZ()) <= 1 && !PlacedLogsData.isPlayerPlaced(l, q)
                            && seen.add(q.immutable())) queue.addLast(q.immutable());
                }
            }
            return count;
        }
        @Override public boolean mineBlock(ItemStack s, Level l, BlockState b, BlockPos o, LivingEntity e) {
            if (!(l instanceof ServerLevel sl) || !(e instanceof Player p) || ACTIVE.get() || !matches(b)) return false;
            Broken broken = BROKEN.remove(p);
            if (!trySpendEu(s, p, type.euPerBlock(), type.chargeTier())) return false;
            addHeat(s, 1, type.heatCapacity());
            if (!b.is(BlockTags.LOGS) || broken != null && broken.level() == sl && broken.pos().equals(o) && broken.placed()) return true;
            ACTIVE.set(true);
            try { fellNaturalTree(sl, p, s, o); } finally { ACTIVE.remove(); }
            return true;
        }
        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int i, boolean selected) { tick(s, l, type.heatDissipation()); }
    }
}
