package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.DrillType;
import com.sc.equipment.SawType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import java.util.*;
import javax.annotation.Nullable;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class PoweredMiningToolsSC {
    private PoweredMiningToolsSC() {}
    private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> false);
    private record Broken(ServerLevel level, BlockPos pos, boolean placed) {}
    private static final Map<Player, Broken> BROKEN = new WeakHashMap<>();
    private static final Map<Player, BlockPos> POWERED_BREAK = new WeakHashMap<>();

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
                && event.getPlacedBlock().is(BlockTags.LOGS)) {
            PlacedLogsData.markPlaced(level, event.getPos());
        }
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
    @SuppressWarnings("deprecation")
    private static CompoundTag readOnlyData(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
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
    private static final String SCHEME = "scSingScheme";
    private static boolean jammed(ItemStack s) { return readOnlyData(s).getInt("scEmpJam") > 0; }
    public static boolean isJammed(ItemStack s) { return jammed(s); }

    public static boolean isOverheated(ItemStack s) {
        if (s.getItem() instanceof ItemDrillSC d) return getHeat(s) >= d.type.heatCapacity();
        if (s.getItem() instanceof ItemSawSC sw) return getHeat(s) >= sw.type.heatCapacity();
        return false;
    }

    public static int getHeatPercent(ItemStack s) {
        int cap = 0;
        if (s.getItem() instanceof ItemDrillSC d) cap = d.type.heatCapacity();
        else if (s.getItem() instanceof ItemSawSC sw) cap = sw.type.heatCapacity();
        if (cap <= 0) return 0;
        return Math.clamp(Math.round(getHeat(s) * 100.0F / cap), 0, 100);
    }

    public static SingularScheme getScheme(ItemStack s) {
        boolean ok = (s.getItem() instanceof ItemDrillSC d && d.type == DrillType.SINGULAR)
                || (s.getItem() instanceof ItemSawSC sw && sw.type == SawType.SINGULAR);
        if (!ok) return SingularScheme.A;
        return SingularScheme.byOrdinal(readOnlyData(s).getInt(SCHEME));
    }

    public static void setScheme(ItemStack s, SingularScheme scheme) {
        if (scheme == null) return;
        boolean ok = (s.getItem() instanceof ItemDrillSC d && d.type == DrillType.SINGULAR)
                || (s.getItem() instanceof ItemSawSC sw && sw.type == SawType.SINGULAR);
        if (ok) put(s, SCHEME, scheme.ordinal());
    }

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
        return chestEu.discharge(chest, needed, chestEu.getTier(chest), false) == needed
                && (own == 0 || eu.discharge(tool, own, tier, false) == own);
    }

    public static int getHeat(ItemStack s) { return Math.max(0, readOnlyData(s).getInt("scHeat")); }
    public static void addHeat(ItemStack s, int delta, int cap) {
        int eff = delta > 0 ? ToolModulesSC.applyHeatGain(s, delta) : delta;
        put(s, "scHeat", Math.clamp((long) getHeat(s) + eff, 0, Math.max(0, cap)));
    }
    public static void coolTick(ItemStack s, int dissipation) {
        int eff = ToolModulesSC.applyCooling(s, dissipation);
        if (getHeat(s) > 0 && eff > 0) put(s, "scHeat", Math.max(0, getHeat(s) - eff));
    }
    private static void tick(ItemStack s, Level level, int dissipation) {
        if (level.isClientSide) return;
        int jam = readOnlyData(s).getInt("scEmpJam");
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
        return (int) Math.round(13.0 * eu.getEnergy(s) / Math.max(1L, eu.getMaxEnergy(s)));
    }

    private static ItemStack virtualLootTool(ServerLevel l, ItemStack tool, boolean silk, int fortuneLevel) {
        final ItemStack copy = new ItemStack(tool.getItem() instanceof ItemSawSC
                ? (silk ? Items.SHEARS : Items.NETHERITE_AXE)
                : Items.NETHERITE_PICKAXE);
        var enchReg = l.registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        if (silk) {
            enchReg.getHolder(Enchantments.SILK_TOUCH).ifPresent(h -> copy.enchant(h, 1));
        } else if (fortuneLevel > 0) {
            enchReg.getHolder(Enchantments.FORTUNE).ifPresent(h -> copy.enchant(h, fortuneLevel));
        }
        return copy;
    }

    private static List<ItemStack> computeModifiedDrops(ServerLevel l, BlockState state, BlockPos pos,
                                                        @Nullable Player p, ItemStack tool) {
        return computeModifiedDrops(l, state, pos, null, p, tool);
    }

    private static List<ItemStack> computeModifiedDrops(ServerLevel l, BlockState state, BlockPos pos,
                                                        @Nullable net.minecraft.world.level.block.entity.BlockEntity be,
                                                        @Nullable Player p, ItemStack tool) {
        boolean silk = (tool.getItem() instanceof ItemDrillSC && ToolModulesSC.isChipActive(tool, ToolChipKind.DRILL_SILK))
                || (tool.getItem() instanceof ItemSawSC && ToolModulesSC.isChipActive(tool, ToolChipKind.SAW_SHEARS));
        int fortune = 0;
        if (!silk && ToolModulesSC.isChipActive(tool, ToolChipKind.FORTUNE)) {
            int tier = ToolModulesSC.getEquipmentTier(tool);
            fortune = tier >= 3 ? 5 : 3;
        }
        ItemStack lootTool = (silk || fortune > 0) ? virtualLootTool(l, tool, silk, fortune) : tool;
        List<ItemStack> drops = Block.getDrops(state, l, pos, be, p, lootTool);

        if (!silk && ToolModulesSC.isChipActive(tool, ToolChipKind.AUTOSMELT)) {
            List<ItemStack> smelted = new ArrayList<>(drops.size());
            var rm = l.getRecipeManager();
            for (ItemStack d : drops) {
                if (d.isEmpty()) continue;
                var rec = rm.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(d), l);
                if (rec.isPresent()) {
                    ItemStack out = rec.get().value().getResultItem(l.registryAccess()).copy();
                    if (!out.isEmpty()) {
                        out.setCount(out.getCount() * d.getCount());
                        smelted.add(out);
                        continue;
                    }
                }
                smelted.add(d);
            }
            return smelted;
        }
        return drops;
    }

    private static void deliverDrops(ServerLevel l, BlockPos pos, @Nullable Player p, ItemStack tool, List<ItemStack> drops) {
        boolean magnet = p != null && ToolModulesSC.isChipActive(tool, ToolChipKind.MAGNET);
        for (ItemStack drop : drops) {
            if (drop.isEmpty()) continue;
            if (magnet) {
                p.getInventory().add(drop);
                // Inventory.add() returns true even on partial merge — always drop any leftover!
                if (!drop.isEmpty()) {
                    Block.popResource(l, p.blockPosition(), drop);
                }
            } else {
                Block.popResource(l, pos, drop);
            }
        }
    }

    @SubscribeEvent
    public static void harvest(PlayerEvent.HarvestCheck event) {
        Player player = event.getEntity();
        ItemStack s = player.getMainHandItem();
        if (s.getItem() instanceof ItemDrillSC d && d.matches(event.getTargetBlock())) {
            event.setCanHarvest(!jammed(s) && !isOverheated(s)
                    && spend(s, player, d.effectiveEuPerBlock(s), d.type.chargeTier(), true));
        } else if (s.getItem() instanceof ItemSawSC sw && sw.matches(event.getTargetBlock())) {
            event.setCanHarvest(!jammed(s) && !isOverheated(s)
                    && spend(s, player, sw.effectiveEuPerBlock(s), sw.type.chargeTier(), true));
        }
    }

    @SubscribeEvent
    public static void breakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();
        ItemStack s = player.getMainHandItem();
        if (jammed(s) || isOverheated(s)) return;
        if (s.getItem() instanceof ItemDrillSC d && d.matches(event.getState())) {
            int cost = d.effectiveEuPerBlock(s);
            if (d.getEnergy(s) < cost && spend(s, player, cost, d.type.chargeTier(), true)) {
                event.setNewSpeed(ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? d.type.speed() * 0.5F : d.type.speed());
            }
        } else if (s.getItem() instanceof ItemSawSC sw && sw.matches(event.getState())) {
            int cost = sw.effectiveEuPerBlock(s);
            if (sw.getEnergy(s) < cost && spend(s, player, cost, sw.type.chargeTier(), true)) {
                event.setNewSpeed(ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? sw.type.speed() * 0.5F : sw.type.speed());
            }
        }
    }

    private static boolean remove(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos pos,
                                  int cost, Tier tier, int cap) {
        BlockState state = l.getBlockState(pos);
        if (state.isAir() || state.is(Blocks.BEDROCK) || state.hasBlockEntity() || getHeat(s) >= cap
                || state.getDestroySpeed(l, pos) < 0
                || (p != null && (!p.getAbilities().mayBuild || !l.mayInteract(p, pos)))) return false;
        if (!spend(s, p, cost, tier, true)) return false;
        // Fire BreakEvent so territory/claim protections can cancel AoE / laser / tree-felling breaks
        if (p != null) {
            BlockEvent.BreakEvent ev = new BlockEvent.BreakEvent(l, pos, state, p);
            NeoForge.EVENT_BUS.post(ev);
            if (ev.isCanceled()) return false;
        }
        List<ItemStack> drops = (p == null || !p.getAbilities().instabuild)
                ? computeModifiedDrops(l, state, pos, p, s) : List.of();
        if (!trySpendEu(s, p, cost, tier)) return false;
        if (!l.destroyBlock(pos, false, p)) return false;
        if (!drops.isEmpty()) deliverDrops(l, pos, p, s, drops);
        PlacedLogsData.clearPlaced(l, pos);
        addHeat(s, 1, cap);
        return true;
    }

    private static void drawLaserBeam(ServerLevel l, Vec3 a, Vec3 b) {
        int steps = Math.max(1, (int) Math.ceil(a.distanceTo(b) * 3));
        for (int i = 0; i <= steps; i++) {
            Vec3 v = a.lerp(b, (double) i / steps);
            l.sendParticles(ParticleTypes.ELECTRIC_SPARK, v.x, v.y, v.z, 1, 0, 0, 0, 0);
        }
    }

    // ------------------------------------------------------------------ Drills

    public static class ItemDrillSC extends Item implements IEnergyItemSC {
        private final DrillType type;
        public ItemDrillSC(DrillType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public DrillType getDrillType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge()); }
        public long getEnergy(ItemStack s) { return PoweredMiningToolsSC.getEnergy(s, getMaxEnergy(s)); }
        public long charge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, true); }
        public long discharge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, false); }
        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        @Override public int getBarWidth(ItemStack s) { return width(s, this); }
        @Override public int getBarColor(ItemStack s) { return 0x32C8FF; }

        public int effectiveEuPerBlock(ItemStack s) {
            int base = type.euPerBlock();
            return ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? Math.max(10, base / 2) : base;
        }

        /** Effective max radius allowed by installed & enabled area chips (0=1x1, 1=3x3, 2=5x5, 3=7x7). */
        public int maxUnlockedRadius(ItemStack s) {
            if (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_FUNNEL)) return 3;
            if (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_5X5)) return 2;
            if (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_3X3)) return 1;
            return 0;
        }

        public int getAreaRadius(ItemStack s) {
            int max = maxUnlockedRadius(s);
            if (max <= 0) return 0;
            CompoundTag d = readOnlyData(s);
            return d.contains("scDrillRadius") ? Math.clamp(d.getInt("scDrillRadius"), 0, max) : max;
        }

        public void setAreaRadius(ItemStack s, int r) {
            put(s, "scDrillRadius", Math.clamp(r, 0, Math.max(0, maxUnlockedRadius(s))));
        }

        public boolean isSilkMode(ItemStack s) {
            return ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_SILK);
        }

        public void setSilkMode(ItemStack s, boolean silk) {
            if (ToolModulesSC.hasChip(s, ToolChipKind.DRILL_SILK)) {
                ToolModulesSC.setChipDisabled(s, ToolChipKind.DRILL_SILK, !silk);
            }
        }

        public boolean fireLaser(ServerLevel l, Player p, ItemStack s) {
            if (!ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_LASER)
                    || !p.getAbilities().mayBuild
                    || getHeat(s) >= type.heatCapacity()
                    || p.getCooldowns().isOnCooldown(this)) return false;
            int cost = ToolChipKind.DRILL_LASER.euCost();
            if (!trySpendEu(s, p, cost, type.chargeTier())) return false;
            Vec3 eye = p.getEyePosition();
            Vec3 look = p.getLookAngle().normalize();
            int broken = 0;
            Vec3 last = eye.add(look.scale(8.0));
            for (double d = 1.0; d <= 8.5; d += 0.6) {
                Vec3 pt = eye.add(look.scale(d));
                BlockPos pos = BlockPos.containing(pt);
                if (!l.hasChunkAt(pos)) continue;
                BlockState bs = l.getBlockState(pos);
                if (bs.isAir()) continue;
                if (matches(bs) && remove(l, p, s, pos, effectiveEuPerBlock(s), type.chargeTier(), type.heatCapacity())) {
                    broken++;
                    last = pt;
                } else {
                    last = pt;
                    break;
                }
            }
            drawLaserBeam(l, eye, last);
            addHeat(s, 6, type.heatCapacity());
            p.getCooldowns().addCooldown(this, 12);
            return broken > 0;
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Player p = ctx.getPlayer();
            ItemStack s = ctx.getItemInHand();
            if (p != null && !p.isShiftKeyDown() && ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_TORCH)) {
                if (ctx.getLevel() instanceof ServerLevel sl) {
                    int torchSlot = -1;
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                        if (p.getInventory().getItem(i).is(Items.TORCH)) {
                            torchSlot = i;
                            break;
                        }
                    }
                    if (torchSlot >= 0) {
                        BlockPos placePos = ctx.getClickedPos().relative(ctx.getClickedFace());
                        BlockState torchState = ctx.getClickedFace().getAxis().isHorizontal()
                                ? Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, ctx.getClickedFace())
                                : Blocks.TORCH.defaultBlockState();
                        if (p.mayUseItemAt(placePos, ctx.getClickedFace(), s)
                                && sl.isEmptyBlock(placePos) && sl.mayInteract(p, placePos)
                                && torchState.canSurvive(sl, placePos)
                                && !NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(
                                        net.neoforged.neoforge.common.util.BlockSnapshot.create(sl.dimension(), sl, placePos),
                                        Blocks.AIR.defaultBlockState(), p)).isCanceled()
                                && trySpendEu(s, p, ToolChipKind.DRILL_TORCH.euCost(), type.chargeTier())) {
                            sl.setBlockAndUpdate(placePos, torchState);
                            if (!p.getAbilities().instabuild) p.getInventory().getItem(torchSlot).shrink(1);
                            return InteractionResult.CONSUME;
                        }
                    }
                }
                return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
            }
            return InteractionResult.PASS;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
            ItemStack s = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return InteractionResultHolder.pass(s);
            if (l instanceof ServerLevel sl) {
                int maxR = maxUnlockedRadius(s);
                if (maxR > 0) {
                    int r = (getAreaRadius(s) + 1) % (maxR + 1);
                    setAreaRadius(s, r);
                    int size = 2 * r + 1;
                    p.displayClientMessage(Component.literal("Бур: " + size + "x" + size
                            + (isSilkMode(s) ? " | Шёлк" : "")), true);
                } else if (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_LASER)) {
                    fireLaser(sl, p, s);
                } else {
                    p.displayClientMessage(Component.literal("Бур: 1x1 (установите чипы в Станции обслуживания)"), true);
                }
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }

        private boolean matches(BlockState b) { return b.is(BlockTags.MINEABLE_WITH_PICKAXE) || b.is(BlockTags.MINEABLE_WITH_SHOVEL); }
        @Override public boolean isCorrectToolForDrops(ItemStack s, BlockState b) {
            return matches(b) && !jammed(s) && !isOverheated(s) && getEnergy(s) >= effectiveEuPerBlock(s);
        }
        @Override public float getDestroySpeed(ItemStack s, BlockState b) {
            if (!isCorrectToolForDrops(s, b)) return 1F;
            return ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? type.speed() * 0.5F : type.speed();
        }
        @Override public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
            return slotChanged || oldStack.getItem() != newStack.getItem();
        }
        @Override public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
            return oldStack.getItem() != newStack.getItem();
        }

        public static int breakArea(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos o, Direction face) {
            if (!(s.getItem() instanceof ItemDrillSC d)) return 0;
            int r = d.getAreaRadius(s), count = 0;
            DrillType t = d.type;
            int cost = d.effectiveEuPerBlock(s);
            boolean drainFluids = ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_FUNNEL);
            for (int a = -r; a <= r; a++) for (int b = -r; b <= r; b++) {
                BlockPos pos = switch (face.getAxis()) {
                    case X -> o.offset(0, a, b);
                    case Y -> o.offset(a, 0, b);
                    case Z -> o.offset(a, b, 0);
                };
                if (ACTIVE.get() && pos.equals(o) || !l.hasChunkAt(pos)) continue;
                BlockState st = l.getBlockState(pos);
                if (drainFluids && !st.getFluidState().isEmpty() && st.getBlock() instanceof LiquidBlock) {
                    int drainCost = Math.max(10, cost / 4);
                    if ((p == null || (p.getAbilities().mayBuild && l.mayInteract(p, pos)
                            && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(l, pos, st, p)).isCanceled()))
                            && getHeat(s) < t.heatCapacity()
                            && trySpendEu(s, p, drainCost, t.chargeTier())) {
                        l.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                        addHeat(s, 1, t.heatCapacity());
                    }
                    continue;
                }
                if (d.matches(st) && remove(l, p, s, pos, cost, t.chargeTier(), t.heatCapacity())) count++;
            }
            // Tunnel 3x3x5 if DRILL_5X5 is active and crouching
            if (p != null && p.isShiftKeyDown() && ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_5X5)) {
                Direction inward = face.getOpposite();
                for (int depth = 1; depth <= 4; depth++) {
                    BlockPos center = o.relative(inward, depth);
                    for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
                        BlockPos pos = switch (inward.getAxis()) {
                            case X -> center.offset(0, a, b);
                            case Y -> center.offset(a, 0, b);
                            case Z -> center.offset(a, b, 0);
                        };
                        if (!l.hasChunkAt(pos)) continue;
                        if (d.matches(l.getBlockState(pos)) && remove(l, p, s, pos, cost, t.chargeTier(), t.heatCapacity())) count++;
                    }
                }
            }
            return count;
        }

        public static int mineVein(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos origin, Block oreBlock) {
            if (!(s.getItem() instanceof ItemDrillSC d) || !ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_VEIN)) return 0;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> q = new ArrayDeque<>();
            seen.add(origin.immutable());
            q.add(origin.immutable());
            int broken = 0;
            int cost = d.effectiveEuPerBlock(s);
            while (!q.isEmpty() && broken < 32) {
                BlockPos cur = q.removeFirst();
                for (BlockPos n : BlockPos.betweenClosed(cur.offset(-1, -1, -1), cur.offset(1, 1, 1))) {
                    BlockPos imm = n.immutable();
                    if (!seen.add(imm) || !l.hasChunkAt(imm)) continue;
                    if (l.getBlockState(imm).is(oreBlock)) {
                        if (remove(l, p, s, imm, cost, d.type.chargeTier(), d.type.heatCapacity())) {
                            broken++;
                            q.addLast(imm);
                            if (broken >= 32) break;
                        }
                    }
                }
            }
            return broken;
        }

        @Override public boolean mineBlock(ItemStack s, Level l, BlockState b, BlockPos o, LivingEntity e) {
            if (!(l instanceof ServerLevel sl) || !(e instanceof Player p) || ACTIVE.get() || !matches(b)) return false;
            if (jammed(s) || isOverheated(s)) return false;
            int cost = effectiveEuPerBlock(s);
            if (!trySpendEu(s, p, cost, type.chargeTier())) return false;
            POWERED_BREAK.put(p, o.immutable());
            addHeat(s, 1, type.heatCapacity());

            // Extra modified drops for the center block if Silk / Fortune / AutoSmelt / Magnet is active
            if (!p.getAbilities().instabuild && (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_SILK)
                    || ToolModulesSC.isChipActive(s, ToolChipKind.FORTUNE)
                    || ToolModulesSC.isChipActive(s, ToolChipKind.AUTOSMELT)
                    || ToolModulesSC.isChipActive(s, ToolChipKind.MAGNET))) {
                // Note: vanilla already drops for center block; extra area/vein blocks use computeModifiedDrops directly.
            }

            ACTIVE.set(true);
            try {
                if (ToolModulesSC.isChipActive(s, ToolChipKind.DRILL_VEIN) && b.is(Tags.Blocks.ORES)) {
                    mineVein(sl, p, s, o, b.getBlock());
                } else if (getAreaRadius(s) > 0) {
                    breakArea(sl, p, s, o, getPlayerPOVHitResult(l, p, ClipContext.Fluid.NONE).getDirection());
                }
            } finally {
                ACTIVE.remove();
            }
            return true;
        }

        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int i, boolean selected) { tick(s, l, type.heatDissipation()); }
    }

    // ------------------------------------------------------------------ Saws

    public static class ItemSawSC extends Item implements IEnergyItemSC {
        private final SawType type;
        public ItemSawSC(SawType type, Item.Properties props) { super(props.stacksTo(1)); this.type = type; }
        public SawType getSawType() { return type; }
        public Tier getTier(ItemStack s) { return type.chargeTier(); }
        public long getMaxEnergy(ItemStack s) { return ToolModulesSC.applyCapacityMultiplier(s, type.maxCharge()); }
        public long getEnergy(ItemStack s) { return PoweredMiningToolsSC.getEnergy(s, getMaxEnergy(s)); }
        public long charge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, true); }
        public long discharge(ItemStack s, long n, Tier t, boolean sim) { return transfer(s, this, n, t, sim, false); }
        @Override public boolean isBarVisible(ItemStack s) { return getEnergy(s) < getMaxEnergy(s); }
        @Override public int getBarWidth(ItemStack s) { return width(s, this); }
        @Override public int getBarColor(ItemStack s) { return 0x32C8FF; }

        public int effectiveEuPerBlock(ItemStack s) {
            int base = type.euPerBlock();
            return ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? Math.max(10, base / 2) : base;
        }

        public boolean isTreeMode(ItemStack s) {
            return ToolModulesSC.isChipActive(s, ToolChipKind.SAW_FELL);
        }

        public void setTreeMode(ItemStack s, boolean enabled) {
            if (ToolModulesSC.hasChip(s, ToolChipKind.SAW_FELL)) {
                ToolModulesSC.setChipDisabled(s, ToolChipKind.SAW_FELL, !enabled);
            }
        }

        public boolean fireLaser(ServerLevel l, Player p, ItemStack s) {
            if (!ToolModulesSC.isChipActive(s, ToolChipKind.SAW_LASER)
                    || !p.getAbilities().mayBuild
                    || getHeat(s) >= type.heatCapacity()
                    || p.getCooldowns().isOnCooldown(this)) return false;
            int cost = ToolChipKind.SAW_LASER.euCost();
            if (!trySpendEu(s, p, cost, type.chargeTier())) return false;
            Vec3 eye = p.getEyePosition();
            Vec3 look = p.getLookAngle().normalize();
            int cut = 0;
            Vec3 last = eye.add(look.scale(8.0));
            for (double d = 1.0; d <= 8.5; d += 0.6) {
                Vec3 pt = eye.add(look.scale(d));
                BlockPos pos = BlockPos.containing(pt);
                if (!l.hasChunkAt(pos)) continue;
                BlockState bs = l.getBlockState(pos);
                if (bs.isAir()) continue;
                if (matches(bs) && remove(l, p, s, pos, effectiveEuPerBlock(s), type.chargeTier(), type.heatCapacity())) {
                    cut++;
                    last = pt;
                } else {
                    last = pt;
                    break;
                }
            }
            // Also extinguish nearby fire within 5 blocks (respecting claim/adventure protections)
            BlockPos center = p.blockPosition();
            for (BlockPos q : BlockPos.betweenClosed(center.offset(-5, -2, -5), center.offset(5, 4, 5))) {
                if (!l.hasChunkAt(q)) continue;
                BlockState fst = l.getBlockState(q);
                if (fst.is(BlockTags.FIRE) && p.getAbilities().mayBuild && l.mayInteract(p, q)
                        && !NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(l, q, fst, p)).isCanceled()) {
                    l.setBlockAndUpdate(q, Blocks.AIR.defaultBlockState());
                }
            }
            drawLaserBeam(l, eye, last);
            addHeat(s, 5, type.heatCapacity());
            p.getCooldowns().addCooldown(this, 12);
            return cut > 0;
        }

        @Override public InteractionResult useOn(UseOnContext ctx) {
            Player p = ctx.getPlayer();
            ItemStack s = ctx.getItemInHand();
            if (p != null && !p.isShiftKeyDown() && ToolModulesSC.isChipActive(s, ToolChipKind.SAW_SAPLING)) {
                if (ctx.getLevel() instanceof ServerLevel sl) {
                    int sapSlot = -1;
                    for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                        if (p.getInventory().getItem(i).is(ItemTags.SAPLINGS)) {
                            sapSlot = i;
                            break;
                        }
                    }
                    if (sapSlot >= 0) {
                        ItemStack sap = p.getInventory().getItem(sapSlot);
                        if (sap.getItem() instanceof BlockItem bi) {
                            BlockPos above = ctx.getClickedPos().above();
                            BlockState st = bi.getBlock().defaultBlockState();
                            if (p.mayUseItemAt(above, Direction.UP, s)
                                    && sl.isEmptyBlock(above) && st.canSurvive(sl, above) && sl.mayInteract(p, above)
                                    && !NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent(
                                            net.neoforged.neoforge.common.util.BlockSnapshot.create(sl.dimension(), sl, above),
                                            Blocks.AIR.defaultBlockState(), p)).isCanceled()
                                    && trySpendEu(s, p, ToolChipKind.SAW_SAPLING.euCost(), type.chargeTier())) {
                                sl.setBlockAndUpdate(above, st);
                                if (!p.getAbilities().instabuild) sap.shrink(1);
                                return InteractionResult.CONSUME;
                            }
                        }
                    }
                }
                return InteractionResult.sidedSuccess(ctx.getLevel().isClientSide);
            }
            return InteractionResult.PASS;
        }

        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand hand) {
            ItemStack s = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return InteractionResultHolder.pass(s);
            if (l instanceof ServerLevel sl) {
                if (ToolModulesSC.hasChip(s, ToolChipKind.SAW_FELL)) {
                    setTreeMode(s, !isTreeMode(s));
                    p.displayClientMessage(Component.literal("Пила — Валка дерева: "
                            + (isTreeMode(s) ? "ВКЛ" : "ВЫКЛ")), true);
                } else if (ToolModulesSC.isChipActive(s, ToolChipKind.SAW_LASER)) {
                    fireLaser(sl, p, s);
                } else {
                    p.displayClientMessage(Component.literal("Пила: 1 блок (установите чипы в Станции обслуживания)"), true);
                }
            }
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }

        private boolean matches(BlockState b) { return b.is(BlockTags.MINEABLE_WITH_AXE) || b.is(BlockTags.LEAVES) || b.is(BlockTags.WOOL); }
        @Override public boolean isCorrectToolForDrops(ItemStack s, BlockState b) {
            return matches(b) && !jammed(s) && !isOverheated(s) && getEnergy(s) >= effectiveEuPerBlock(s);
        }
        @Override public float getDestroySpeed(ItemStack s, BlockState b) {
            if (!isCorrectToolForDrops(s, b)) return 1F;
            return ToolModulesSC.isChipActive(s, ToolChipKind.ECO) ? type.speed() * 0.5F : type.speed();
        }
        @Override public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
            return slotChanged || oldStack.getItem() != newStack.getItem();
        }
        @Override public boolean shouldCauseBlockBreakReset(ItemStack oldStack, ItemStack newStack) {
            return oldStack.getItem() != newStack.getItem();
        }

        public static int fellNaturalTree(ServerLevel l, @Nullable Player p, ItemStack s, BlockPos o) {
            if (!(s.getItem() instanceof ItemSawSC saw) || !saw.isTreeMode(s) || p != null && p.isShiftKeyDown()
                    || !ACTIVE.get() && !l.getBlockState(o).is(BlockTags.LOGS) || PlacedLogsData.isPlayerPlaced(l, o)) return 0;
            boolean grove = ToolModulesSC.isChipActive(s, ToolChipKind.SAW_GROVE);
            int maxLogs = grove ? 256 : 128;
            int logSpan = grove ? 4 : 1;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(o.immutable());
            seen.add(o.immutable());
            int count = 0;
            SawType t = saw.type;
            int cost = saw.effectiveEuPerBlock(s);
            while (!queue.isEmpty()) {
                BlockPos pos = queue.removeFirst();
                if (!(ACTIVE.get() && pos.equals(o))) {
                    if (!l.getBlockState(pos).is(BlockTags.LOGS) || PlacedLogsData.isPlayerPlaced(l, pos)) continue;
                    if (!remove(l, p, s, pos, cost, t.chargeTier(), t.heatCapacity())) continue;
                    count++;
                }
                for (BlockPos q : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
                    if (!l.hasChunkAt(q)) continue;
                    BlockState state = l.getBlockState(q);
                    if (state.is(BlockTags.LEAVES) && !state.hasBlockEntity() && state.getDestroySpeed(l, q) >= 0
                            && (p == null || l.mayInteract(p, q))) {
                        if (p != null) {
                            var ev = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(l, q.immutable(), state, p);
                            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(ev);
                            if (ev.isCanceled()) continue;
                        }
                        List<ItemStack> leafDrops = computeModifiedDrops(l, state, q, p, s);
                        if (l.destroyBlock(q, false, p)) deliverDrops(l, q, p, s, leafDrops);
                    } else if (seen.size() < maxLogs && state.is(BlockTags.LOGS) && q.getY() >= pos.getY()
                            && q.getY() <= pos.getY() + 1 && Math.abs(q.getX() - pos.getX()) <= logSpan
                            && Math.abs(q.getZ() - pos.getZ()) <= logSpan && !PlacedLogsData.isPlayerPlaced(l, q)
                            && seen.add(q.immutable())) {
                        queue.addLast(q.immutable());
                    }
                }
            }
            return count;
        }

        @Override public boolean mineBlock(ItemStack s, Level l, BlockState b, BlockPos o, LivingEntity e) {
            if (!(l instanceof ServerLevel sl) || !(e instanceof Player p) || ACTIVE.get() || !matches(b)) return false;
            if (jammed(s) || isOverheated(s)) return false;
            Broken broken = BROKEN.remove(p);
            int cost = effectiveEuPerBlock(s);
            if (!trySpendEu(s, p, cost, type.chargeTier())) return false;
            POWERED_BREAK.put(p, o.immutable());
            addHeat(s, 1, type.heatCapacity());
            // Mow 5x5 leaves/foliage when SAW_GROVE is active
            if (b.is(BlockTags.LEAVES) && ToolModulesSC.isChipActive(s, ToolChipKind.SAW_GROVE)) {
                ACTIVE.set(true);
                try {
                    for (BlockPos q : BlockPos.betweenClosed(o.offset(-2, -1, -2), o.offset(2, 1, 2))) {
                        if (q.equals(o) || !sl.hasChunkAt(q)) continue;
                        if (sl.getBlockState(q).is(BlockTags.LEAVES)) {
                            remove(sl, p, s, q, cost, type.chargeTier(), type.heatCapacity());
                        }
                    }
                } finally {
                    ACTIVE.remove();
                }
                return true;
            }
            if (!b.is(BlockTags.LOGS) || broken != null && broken.level() == sl && broken.pos().equals(o) && broken.placed()) return true;
            ACTIVE.set(true);
            try { fellNaturalTree(sl, p, s, o); } finally { ACTIVE.remove(); }
            return true;
        }

        @Override public void inventoryTick(ItemStack s, Level l, Entity e, int i, boolean selected) { tick(s, l, type.heatDissipation()); }
    }

    @SubscribeEvent
    public static void onBlockDrops(net.neoforged.neoforge.event.level.BlockDropsEvent ev) {
        if (ACTIVE.get() || !(ev.getLevel() instanceof ServerLevel sl)) return;
        if (!(ev.getBreaker() instanceof Player p) || p.getAbilities().instabuild) return;
        ItemStack tool = ev.getTool();
        BlockPos paidPos = POWERED_BREAK.remove(p);
        if (jammed(tool) || isOverheated(tool)) return;
        boolean isDrill = tool.getItem() instanceof ItemDrillSC d && d.matches(ev.getState());
        boolean isSaw = tool.getItem() instanceof ItemSawSC sw && sw.matches(ev.getState());
        if (!isDrill && !isSaw) return;
        boolean paidByMineBlock = paidPos != null && paidPos.equals(ev.getPos());
        int euCost = isDrill
                ? ((ItemDrillSC) tool.getItem()).effectiveEuPerBlock(tool)
                : ((ItemSawSC) tool.getItem()).effectiveEuPerBlock(tool);
        Tier toolTier = isDrill
                ? ((ItemDrillSC) tool.getItem()).type.chargeTier()
                : ((ItemSawSC) tool.getItem()).type.chargeTier();
        if (!paidByMineBlock && !spend(tool, p, euCost, toolTier, true)) return;
        boolean hasLootChip = ToolModulesSC.isChipActive(tool, ToolChipKind.DRILL_SILK)
                || ToolModulesSC.isChipActive(tool, ToolChipKind.FORTUNE)
                || ToolModulesSC.isChipActive(tool, ToolChipKind.AUTOSMELT)
                || ToolModulesSC.isChipActive(tool, ToolChipKind.SAW_SHEARS)
                || ToolModulesSC.isChipActive(tool, ToolChipKind.MAGNET);
        if (!hasLootChip) return;
        List<ItemStack> mod = computeModifiedDrops(sl, ev.getState(), ev.getPos(), ev.getBlockEntity(), p, tool);
        ev.getDrops().clear();
        if (ToolModulesSC.isChipActive(tool, ToolChipKind.MAGNET)) {
            deliverDrops(sl, ev.getPos(), p, tool, mod);
        } else {
            BlockPos bp = ev.getPos();
            for (ItemStack drop : mod) {
                if (drop.isEmpty()) continue;
                ev.getDrops().add(new net.minecraft.world.entity.item.ItemEntity(
                        sl, bp.getX() + 0.5, bp.getY() + 0.5, bp.getZ() + 0.5, drop.copy()));
            }
        }
    }
}
