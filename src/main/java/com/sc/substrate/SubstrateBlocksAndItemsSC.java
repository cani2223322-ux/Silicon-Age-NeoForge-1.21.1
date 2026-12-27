package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.energy.Tier;
import com.sc.init.SCContent1;
import com.sc.init.SCContent9;
import com.sc.material.SiliconMaterial;
import com.sc.radiation.RadiationSC;
import com.sc.substrate.SubstrateEnumsSC.*;
import com.sc.worldgen.OreEntry;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SubstrateBlocksAndItemsSC {
    private SubstrateBlocksAndItemsSC() {}

    private static <T> Set<T> weakSet() {
        return Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    }
    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity, E extends BlockEntity> BlockEntityTicker<T> ticker(
            Level level, BlockEntityType<T> actual, BlockEntityType<E> expected, BlockEntityTicker<E> tick) {
        return !level.isClientSide && actual == expected ? (BlockEntityTicker<T>) tick : null;
    }
    private static void consume(@Nullable Player player, ItemStack stack) {
        if (player == null || !player.isCreative()) stack.shrink(1);
    }
    public static class BlockSubstrateOreSC extends Block {
        private final OreEntry ore;
        public BlockSubstrateOreSC(OreEntry ore, Properties p) { super(p); this.ore = ore; }
        public OreEntry getOre() { return ore; }
        @Override public MutableComponent getName() {
            return Component.translatable("block.siliconage.substrate_ore").append(": ")
                    .append(SCContent1.stoneOre(ore).get().getName());
        }
    }
    public static class BlockSubstrateFloraSC extends Block {
        public static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 12, 14);
        public BlockSubstrateFloraSC(Properties p) { super(p); }
        @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
            return SHAPE;
        }
    }
    public static class BlockArcCrackSC extends Block implements EntityBlock {
        public BlockArcCrackSC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new ArcCrackBlockEntity(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent9.ARC_CRACK_BE.get(), ArcCrackBlockEntity::serverTick);
        }
    }
    public static class ArcCrackBlockEntity extends BlockEntityEnergyBase {
        public ArcCrackBlockEntity(BlockPos pos, BlockState state) {
            super(SCContent9.ARC_CRACK_BE.get(), pos, state, Tier.LV, 0);
            this.powerOn = true;
        }
        @Override public boolean isEnergySource(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySink(@Nullable Direction side) { return false; }
        @Override public Tier outputTier() { return Tier.LV; }
        @Override public long getMaxEnergyStored() { return 1024L; }
        public static void serverTick(Level l, BlockPos p, BlockState s, ArcCrackBlockEntity be) {
            be.addEnergyInternal(32L);
        }
    }
    public static class BlockCrackedRtgSC extends Block {
        public BlockCrackedRtgSC(Properties p) { super(p); }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            super.onPlace(s, l, p, old, moving);
            if (l instanceof ServerLevel sl) RadiationSC.report(sl, p, 1.5F, 6);
        }
        @Override protected void randomTick(BlockState s, ServerLevel l, BlockPos p, RandomSource r) {
            RadiationSC.report(l, p, 1.5F, 6);
        }
    }
    public static class BlockStolenSolarSC extends Block implements EntityBlock {
        public BlockStolenSolarSC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new StolenSolarBlockEntity(p, s); }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent9.STOLEN_SOLAR_BE.get(), StolenSolarBlockEntity::serverTick);
        }
    }
    public static class StolenSolarBlockEntity extends BlockEntityEnergyBase {
        public StolenSolarBlockEntity(BlockPos pos, BlockState state) {
            super(SCContent9.STOLEN_SOLAR_BE.get(), pos, state, Tier.LV, 0);
            this.powerOn = true;
        }
        @Override public boolean isEnergySource(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySink(@Nullable Direction side) { return false; }
        @Override public Tier outputTier() { return Tier.LV; }
        @Override public long getMaxEnergyStored() { return 2048L; }
        public static void serverTick(Level level, BlockPos pos, BlockState state, StolenSolarBlockEntity be) {
            if (level.canSeeSky(pos.above()) && (SubstrateDimensionSC.isSubstrate(level)
                    || (level.dimension().equals(Level.OVERWORLD) && level.isDay()))) be.addEnergyInternal(16L);
        }
    }
    public static class BlockCampSafeSC extends Block {
        public BlockCampSafeSC(Properties p) { super(p); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l,
                BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!stack.is(SCContent9.relic(RelicKind.CAMP_KEY).get()))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (l instanceof ServerLevel sl) unlockSafe(sl, p, player, stack);
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
        public static boolean unlockSafe(ServerLevel l, BlockPos p, @Nullable Player player, ItemStack key) {
            if (!key.is(SCContent9.relic(RelicKind.CAMP_KEY).get())
                    || !l.getBlockState(p).is(SCContent9.camp(CampBlockKind.CAMP_SAFE).get())) return false;
            if (!l.setBlockAndUpdate(p, SCContent9.camp(CampBlockKind.CAMP_SAFE_OPEN).get().defaultBlockState())) return false;
            consume(player, key);
            popResource(l, p, new ItemStack(SCContent9.relic(RelicKind.KEY_FRAGMENT).get()));
            popResource(l, p, new ItemStack(SCContent9.CREDIT_CHIP.get(), 8));
            popResource(l, p, new ItemStack(SCContent1.siliconItem(SiliconMaterial.PROCESSOR).get()));
            return true;
        }
    }
    public static class BlockSettlementCoreSC extends Block implements EntityBlock {
        public BlockSettlementCoreSC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new SettlementCoreBlockEntity(p, s); }
        @Override @Nullable
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent9.SETTLEMENT_CORE_BE.get(), SettlementCoreBlockEntity::serverTick);
        }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            super.onPlace(s, l, p, old, moving);
            if (l instanceof ServerLevel && l.getBlockEntity(p) instanceof SettlementCoreBlockEntity be)
                SettlementCoreBlockEntity.LOADED.add(be);
        }
    }
    public static class SettlementCoreBlockEntity extends BlockEntity {
        public static final int DOME_RADIUS = 19;
        public static final int DOME_HEIGHT = 16;
        public static final int SHELL_RGB = 0x3CD2C8;
        private static final Set<SettlementCoreBlockEntity> LOADED = weakSet();
        public SettlementCoreBlockEntity(BlockPos p, BlockState s) { super(SCContent9.SETTLEMENT_CORE_BE.get(), p, s); }
        @Override public void onLoad() { super.onLoad(); if (level instanceof ServerLevel) LOADED.add(this); }
        @Override public void setRemoved() { if (level instanceof ServerLevel) LOADED.remove(this); super.setRemoved(); }
        @Override public void onChunkUnloaded() { if (level instanceof ServerLevel) LOADED.remove(this); super.onChunkUnloaded(); }

        /**
         * Eternal turquoise force-field dome (1.7.10 canonical TileEntitySettlementCoreSC).
         * Skips duplicating a smaller dome inside an Overworld Embassy campus that already has its own R=54 FieldGenerator.
         */
        public boolean hasEternalDome() {
            if (level == null) return false;
            if (SubstrateDimensionSC.isSubstrate(level)) return true;
            if (level instanceof ServerLevel sl && EmbassyWorldGenSC.isInsideEmbassyCampus(sl, worldPosition)) return false;
            // Client-side check: skip if an Embassy FieldGenerator sits within 8 blocks
            for (BlockPos q : BlockPos.betweenClosed(worldPosition.offset(-8, -2, -8), worldPosition.offset(8, 2, 8))) {
                if (level.hasChunkAt(q) && level.getBlockState(q).is(com.sc.init.SCContent5.FIELD_GENERATOR.get())) {
                    return false;
                }
            }
            return true;
        }

        public boolean containsInDome(double x, double y, double z) {
            if (!hasEternalDome()) return false;
            double cx = worldPosition.getX() + 0.5D;
            double floorY = worldPosition.getY() - 1.0D;
            double cz = worldPosition.getZ() + 0.5D;
            if (y < floorY - 2.0D || y > floorY + DOME_HEIGHT) return false;
            double dx = x - cx, dz = z - cz;
            double dy = Math.max(0.0D, y - floorY);
            double hNorm = (dx * dx + dz * dz) / ((double) DOME_RADIUS * DOME_RADIUS);
            double vNorm = (dy * dy) / ((double) DOME_HEIGHT * DOME_HEIGHT);
            return hNorm + vNorm <= 1.0D;
        }

        public static boolean isInsideAnyDome(Level level, double x, double y, double z) {
            if (!(level instanceof ServerLevel)) return false;
            synchronized (LOADED) {
                for (var core : LOADED) {
                    if (core.level != level || core.isRemoved() || !core.hasEternalDome()) continue;
                    if (core.containsInDome(x, y, z)) return true;
                }
            }
            return false;
        }

        public static @Nullable BlockPos nearestCorePos(ServerLevel level, net.minecraft.world.phys.Vec3 pos, double maxRange) {
            double bestSq = maxRange * maxRange;
            BlockPos best = null;
            synchronized (LOADED) {
                for (var core : LOADED) {
                    if (core.level != level || core.isRemoved() || !core.hasEternalDome()) continue;
                    double d2 = core.getBlockPos().distToCenterSqr(pos);
                    if (d2 < bestSq) {
                        bestSq = d2;
                        best = core.getBlockPos();
                    }
                }
            }
            return best;
        }

        public static void serverTick(Level level, BlockPos pos, BlockState state, SettlementCoreBlockEntity core) {
            if (!(level instanceof ServerLevel sl) || !core.hasEternalDome()) return;
            LOADED.add(core);
            long tick = sl.getGameTime();
            if (((tick + pos.getX() * 7L + pos.getZ() * 13L) & 1L) != 0L) return;
            core.repelHostilesNow(sl, pos, tick);
        }

        public void repelHostilesNow(ServerLevel sl, BlockPos pos, long tick) {
            if (!hasEternalDome()) return;
            LOADED.add(this);
            double cx = pos.getX() + 0.5D;
            double floorY = pos.getY() - 1.0D;
            double cz = pos.getZ() + 0.5D;
            var box = new net.minecraft.world.phys.AABB(
                    cx - DOME_RADIUS - 1.5D, floorY - 2.0D, cz - DOME_RADIUS - 1.5D,
                    cx + DOME_RADIUS + 1.5D, floorY + DOME_HEIGHT + 1.0D, cz + DOME_RADIUS + 1.5D);

            for (var ent : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box, e -> e.isAlive())) {
                if (ent instanceof Player || ent instanceof SubstrateEntitiesSC.SettlementTunerEntitySC
                        || ent instanceof SubstrateEntitiesSC.SettlementWardenEntitySC) continue;
                if (!containsInDome(ent.getX(), ent.getY() + ent.getBbHeight() * 0.5D, ent.getZ())
                        && !containsInDome(ent.getX(), ent.getY(), ent.getZ())) continue;

                if (ent instanceof net.minecraft.world.entity.projectile.Projectile proj) {
                    var owner = proj.getOwner();
                    if (owner instanceof Player || owner instanceof SubstrateEntitiesSC.SettlementWardenEntitySC) continue;
                    double dx = proj.getX() - cx, dz = proj.getZ() - cz;
                    double h = Math.hypot(dx, dz);
                    double nx = h > 1e-4 ? dx / h : 1.0D, nz = h > 1e-4 ? dz / h : 0.0D;
                    double spd = Math.max(1.2D, proj.getDeltaMovement().length());
                    proj.setDeltaMovement(nx * spd, Math.max(0.2D, proj.getDeltaMovement().y), nz * spd);
                    proj.hurtMarked = true;
                    continue;
                }

                if (!com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isFieldBlockedMob(ent)) continue;
                double dx = ent.getX() - cx, dz = ent.getZ() - cz;
                double dist = Math.hypot(dx, dz);
                double nx = dist > 1e-4 ? dx / dist : 1.0D;
                double nz = dist > 1e-4 ? dz / dist : 0.0D;
                double targetR = DOME_RADIUS + 1.6D;
                if (dist < DOME_RADIUS - 1.5D) {
                    double tx = cx + nx * targetR;
                    double tz = cz + nz * targetR;
                    int ty = Math.max((int) floorY, sl.getHeight(
                            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                            (int) Math.floor(tx), (int) Math.floor(tz)));
                    ent.teleportTo(tx, ty + 0.1D, tz);
                }
                ent.setDeltaMovement(nx * 1.15D, Math.max(0.32D, ent.getDeltaMovement().y), nz * 1.15D);
                ent.hurtMarked = true;
                long lastZap = ent.getPersistentData().getLong("scDomeZap");
                if (tick - lastZap >= 15L) {
                    ent.getPersistentData().putLong("scDomeZap", tick);
                    ent.hurt(sl.damageSources().magic(), 1.5F);
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                            ent.getX(), ent.getY() + ent.getBbHeight() * 0.5D, ent.getZ(),
                            4, 0.25, 0.25, 0.25, 0.05);
                }
            }
        }

        public static boolean isProtected(ServerLevel level, BlockPos pos) {
            synchronized (LOADED) {
                for (var core : LOADED) {
                    if (core.level != level || core.isRemoved() || !core.hasEternalDome()) continue;
                    BlockPos p = core.getBlockPos();
                    if (Math.abs(p.getX() - pos.getX()) <= 24 && Math.abs(p.getZ() - pos.getZ()) <= 24
                            && Math.abs(p.getY() - pos.getY()) <= 16) return true;
                }
            }
            return false;
        }
    }
    public static boolean isProtected(ServerLevel level, BlockPos pos) {
        return SettlementCoreBlockEntity.isProtected(level, pos);
    }
    @SubscribeEvent public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel sl && isProtected(sl, e.getPos())) {
            Player p = e.getPlayer();
            if (p == null || !p.isCreative() || p instanceof net.neoforged.neoforge.common.util.FakePlayer) {
                e.setCanceled(true);
            }
        }
    }
    @SubscribeEvent public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel sl
                && !e.getPlacedBlock().is(SCContent9.SETTLEMENT_CORE.get())
                && isProtected(sl, e.getPos())) {
            if (e.getEntity() instanceof Player p && p.isCreative()
                    && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
                return;
            }
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void onExplosionDetonate(net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel sl) {
            e.getAffectedBlocks().removeIf(pos -> isProtected(sl, pos));
        }
    }
    @SubscribeEvent public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent e) {
        if (e.getLevel() instanceof ServerLevel sl && isProtected(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }
    @SubscribeEvent public static void onToolModify(BlockEvent.BlockToolModificationEvent e) {
        if (e.getLevel() instanceof ServerLevel sl
                && (e.getPlayer() == null || !e.getPlayer().isCreative())
                && isProtected(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }
    @FunctionalInterface public interface BossEncounterHook {
        boolean start(ServerLevel level, BlockPos consolePos, @Nullable Player player, @Nullable BreachProtocolKind protocol);
    }
    public static volatile BossEncounterHook encounterHook = null;
    public static class BlockBreakdownConsoleSC extends Block implements EntityBlock {
        public BlockBreakdownConsoleSC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new BreakdownConsoleBlockEntity(p, s); }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState s, Level l,
                BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
            if (!(l.getBlockEntity(p) instanceof BreakdownConsoleBlockEntity be))
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (stack.getItem() instanceof ItemBreachProtocolSC proto) {
                if (l instanceof ServerLevel) {
                    if (be.activeProtocol == proto.getKind()) {
                        player.displayClientMessage(Component.literal("✓ ").append(stack.getHoverName()), true);
                    } else {
                        if (be.activeProtocol != null) {
                            ItemStack prev = new ItemStack(SCContent9.breachProtocol(be.activeProtocol).get());
                            if (!player.getInventory().add(prev)) {
                                player.drop(prev, false);
                            }
                        }
                        be.activeProtocol = proto.getKind();
                        be.setChanged();
                        player.displayClientMessage(Component.literal("✓ ").append(stack.getHoverName()), true);
                        consume(player, stack);
                    }
                }
            } else if (stack.is(SCContent9.relic(RelicKind.BREAKDOWN_KEY).get())) {
                if (l instanceof ServerLevel sl) be.activateEncounter(sl, player, stack);
            } else return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            return ItemInteractionResult.sidedSuccess(l.isClientSide);
        }
    }
    public static class BreakdownConsoleBlockEntity extends BlockEntity {
        @Nullable private BreachProtocolKind activeProtocol;
        public BreakdownConsoleBlockEntity(BlockPos p, BlockState s) { super(SCContent9.BREAKDOWN_CONSOLE_BE.get(), p, s); }
        @Nullable public BreachProtocolKind getActiveProtocol() { return activeProtocol; }
        public boolean activateEncounter(ServerLevel sl, @Nullable Player player, ItemStack key) {
            if (level != sl || isRemoved() || !key.is(SCContent9.relic(RelicKind.BREAKDOWN_KEY).get())) return false;
            BossEncounterHook hook = encounterHook;
            if (hook != null && !hook.start(sl, worldPosition, player, activeProtocol)) return false;
            consume(player, key);
            if (hook == null) {
                Block.popResource(sl, worldPosition, new ItemStack(SCContent9.relic(RelicKind.BREAKDOWN_MATRIX).get()));
                Block.popResource(sl, worldPosition, ItemJournalSC.createJournal(12));
            }
            activeProtocol = null;
            setChanged();
            return true;
        }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            if (activeProtocol != null) t.putString("Protocol", activeProtocol.name());
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            activeProtocol = null;
            for (var k : BreachProtocolKind.values()) if (k.name().equals(t.getString("Protocol"))) activeProtocol = k;
        }
    }
    public static class BlockEmbassyRingSC extends Block implements EntityBlock {
        public BlockEmbassyRingSC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new EmbassyRingBlockEntity(p, s); }
    }
    public static class EmbassyRingBlockEntity extends BlockEntity {
        private String embassyName = "";
        public EmbassyRingBlockEntity(BlockPos p, BlockState s) { super(SCContent9.EMBASSY_RING_BE.get(), p, s); }
        public String getEmbassyName() { return embassyName; }
        public void setEmbassyName(String name) { embassyName = name; setChanged(); }
        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r); t.putString("EmbassyName", embassyName);
        }
        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r); embassyName = t.getString("EmbassyName");
        }
    }
    public static class BlockRelaySC extends Block implements EntityBlock {
        public BlockRelaySC(Properties p) { super(p); }
        @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return new RelayBlockEntity(p, s); }
        @Override protected void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
            super.onPlace(s, l, p, old, moving);
            if (l instanceof ServerLevel && l.getBlockEntity(p) instanceof RelayBlockEntity be)
                RelayBlockEntity.LOADED.add(be);
        }
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> t) {
            return ticker(l, t, SCContent9.RELAY_BE.get(), RelayBlockEntity::serverTick);
        }
    }
    public static class RelayBlockEntity extends BlockEntityEnergyBase {
        private static final Set<RelayBlockEntity> LOADED = weakSet();
        public RelayBlockEntity(BlockPos pos, BlockState state) {
            super(SCContent9.RELAY_BE.get(), pos, state, Tier.MV, 0);
            this.powerOn = true;
        }
        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }
        @Override public long getMaxEnergyStored() { return 64_000L; }
        @Override public void onLoad() { super.onLoad(); if (level instanceof ServerLevel) LOADED.add(this); }
        @Override public void setRemoved() { if (level instanceof ServerLevel) LOADED.remove(this); super.setRemoved(); }
        @Override public void onChunkUnloaded() { if (level instanceof ServerLevel) LOADED.remove(this); super.onChunkUnloaded(); }
        public boolean isSignalActive() { return isEffectivePowerOn() && energyStored >= 8L; }
        public static void serverTick(Level l, BlockPos p, BlockState s, RelayBlockEntity be) {
            if (be.isSignalActive()) be.consumeEnergyInternal(8L);
        }
        public static boolean hasActiveRelayNear(ServerLevel l, BlockPos p, int radius) {
            synchronized (LOADED) {
                for (var be : LOADED) if (be.level == l && !be.isRemoved() && be.isSignalActive()
                        && be.getBlockPos().distSqr(p) <= (double) radius * radius) return true;
            }
            return false;
        }
    }
    public static class ItemJournalSC extends Item {
        public ItemJournalSC(Properties p) { super(p.stacksTo(1)); }
        public static ItemStack createJournal(int number) {
            ItemStack stack = new ItemStack(SCContent9.JOURNAL_SC.get());
            CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt("JournalNo", Math.clamp(number, 1, 12)));
            return stack;
        }
        public static int getJournalNo(ItemStack s) {
            return Math.clamp(s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getInt("JournalNo"), 1, 12);
        }
        @Override public Component getName(ItemStack s) { return Component.translatable("item.siliconage.journal_sc", getJournalNo(s)); }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            ItemStack s = p.getItemInHand(h);
            if (!l.isClientSide) for (String part : new String[]{"title", "date", "p0"})
                p.sendSystemMessage(Component.translatable("sc.journal." + getJournalNo(s) + "." + part));
            return InteractionResultHolder.sidedSuccess(s, l.isClientSide);
        }
    }
    public static class ItemStructureFinderSC extends Item {
        public enum TargetKind { RUIN, SETTLEMENT, ARENA, EMBASSY }
        private final TargetKind kind;
        public ItemStructureFinderSC(TargetKind kind, Properties p) { super(p.stacksTo(1)); this.kind = kind; }
        // Сигнатура nearestStructure предполагается по заданию, исходник не предоставлен.
        @Nullable public BlockPos locate(ServerLevel level, BlockPos from) {
            if (kind == TargetKind.EMBASSY) {
                var embassy = EmbassyWorldGenSC.nearestEmbassy(level.getSeed(), from);
                return embassy == null ? null : embassy.center();
            }
            return SubstrateDimensionSC.nearestStructure(level.getSeed(), from, switch (kind) {
                case RUIN -> SubstrateDimensionSC.StructureKind.RUIN;
                case ARENA -> SubstrateDimensionSC.StructureKind.ARENA;
                default -> SubstrateDimensionSC.StructureKind.SETTLEMENT;
            });
        }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            if (l instanceof ServerLevel sl) {
                BlockPos from = p.blockPosition(), target = locate(sl, from);
                p.displayClientMessage(Component.literal(target == null ? "—" : target.toShortString()
                        + " • " + Math.round(Math.sqrt(from.distSqr(target))) + " m"), true);
            }
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(h), l.isClientSide);
        }
    }
    public static class ItemLithoModuleSC extends Item { public ItemLithoModuleSC(Properties p) { super(p.stacksTo(16)); } }
    public static class ItemNavRecordSC extends Item {
        public ItemNavRecordSC(Properties p) { super(p.stacksTo(1)); }
        public static boolean hasNavClearance(Player p) { return p.getPersistentData().getBoolean("scSi14Nav"); }
        @Override public InteractionResultHolder<ItemStack> use(Level l, Player p, InteractionHand h) {
            if (!l.isClientSide) p.getPersistentData().putBoolean("scSi14Nav", true);
            return InteractionResultHolder.sidedSuccess(p.getItemInHand(h), l.isClientSide);
        }
    }
    public static class ItemWantedTokenSC extends Item { public ItemWantedTokenSC(Properties p) { super(p.stacksTo(16)); } }
    public static class ItemBreachProtocolSC extends Item {
        private final BreachProtocolKind kind;
        public ItemBreachProtocolSC(BreachProtocolKind kind, Properties p) { super(p.stacksTo(16)); this.kind = kind; }
        public BreachProtocolKind getKind() { return kind; }
    }
}
