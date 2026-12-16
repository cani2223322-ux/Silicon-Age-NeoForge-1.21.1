package com.sc.block;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBase;
import com.sc.blockentity.FieldShapeSC;
import com.sc.component.SCDataComponents;
import com.sc.energy.FieldMode;
import com.sc.energy.Tier;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;

public class BlockFieldGeneratorSC extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private final Supplier<BlockEntityType<FieldGeneratorBlockEntity>> type;
    private final @Nullable BiConsumer<ServerPlayer, FieldGeneratorBlockEntity> menuOpener;

    public BlockFieldGeneratorSC(BlockBehaviour.Properties props,
            Supplier<BlockEntityType<FieldGeneratorBlockEntity>> beTypeSupplier,
            @Nullable BiConsumer<ServerPlayer, FieldGeneratorBlockEntity> menuOpener) {
        super(props);
        this.type = beTypeSupplier;
        this.menuOpener = menuOpener;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH)
                .setValue(LIT, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING, LIT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return type.get().create(pos, state);
    }

    @Override public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> t) {
        if (level.isClientSide || t != type.get()) return null;
        return (l, p, s, be) -> ((FieldGeneratorBlockEntity) be).serverTick();
    }

    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s,
                                      @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(l, p, s, placer, stack);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g) {
            if (placer instanceof Player player) {
                g.ownerId = player.getUUID();
                g.ownerName = player.getGameProfile().getName();
            }
            g.applyPlacedFromItem(stack);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState s, Level l, BlockPos p,
                                                         Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g) {
            if (sp.isShiftKeyDown() && sp.getMainHandItem().isEmpty()) {
                if (!g.access(sp)) return InteractionResult.FAIL;
                g.setFieldMode(g.fieldMode.next());
            } else if (menuOpener != null) {
                menuOpener.accept(sp, g);
                return InteractionResult.CONSUME;
            }
            sp.displayClientMessage(Component.literal(g.fieldMode + " | R=" + g.range
                    + " | " + (g.isFieldActive() ? "ON" : "OFF")), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }

    @EventBusSubscriber(modid = SiliconAgeMod.MODID)
    public static class Events {
        @SubscribeEvent public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
            if (!event.getLevel().isClientSide)
                event.getAffectedBlocks().removeIf(p ->
                        FieldGeneratorBlockEntity.isBlockProtectedFromExplosion(event.getLevel(), p, 200L));
        }
    }

    public static class FieldGeneratorBlockEntity extends BlockEntityEnergyBase {
        public static final int MAX_NODES = 16, MAX_LINK_DISTANCE = 64, RAD_EU_PER_LEVEL = 300;
        private static final Map<ResourceKey<Level>, Set<BlockPos>> ACTIVE = new HashMap<>();
        private FieldMode fieldMode = FieldMode.UNION;
        private int range = 8, customHeight;
        private boolean mobRepel = true, projectileDeflect = true;
        private boolean explosionShield = true, radiationShield = true;
        private String ownerName = "";
        private @Nullable UUID ownerId;
        private final List<BlockPos> linkedNodes = new ArrayList<>();
        private @Nullable BlockPos masterPos;
        private boolean active;

        public FieldGeneratorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
            super(type, pos, state, Tier.HV, 4);
        }

        @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
        @Override public boolean isEnergySource(@Nullable Direction side) { return false; }

        private static @Nullable FieldGeneratorBlockEntity at(Level l, BlockPos p) {
            return l.hasChunkAt(p) && l.getBlockEntity(p) instanceof FieldGeneratorBlockEntity g
                    && !g.isRemoved() ? g : null;
        }

        private boolean access(@Nullable Player p) {
            return p == null || ownerId == null || ownerId.equals(p.getUUID()) || p.hasPermissions(2);
        }

        public List<BlockPos> getActiveClusterNodes() {
            List<BlockPos> nodes = new ArrayList<>();
            nodes.add(worldPosition);
            if (level != null) for (BlockPos p : linkedNodes) {
                var g = at(level, p);
                if (g != null && worldPosition.equals(g.masterPos) && g.isEffectivePowerOn())
                    nodes.add(p);
            }
            return nodes;
        }

        private long maintenance(int count) {
            return (long) Math.ceil((double) range * FieldShapeSC.heightOf(range, customHeight)
                    * count * fieldMode.costMultiplier());
        }

        public long getMaintenanceEuPerTick() { return maintenance(getActiveClusterNodes().size()); }
        public boolean isFieldActive() {
            return level != null && (level.isClientSide ? getBlockState().getValue(LIT)
                    : active && masterPos == null && isEffectivePowerOn());
        }

        private boolean contains(List<BlockPos> nodes, double x, double y, double z) {
            return FieldShapeSC.contains(fieldMode, nodes, range, customHeight,
                    level.getMinBuildHeight(), level.getMaxBuildHeight(), x, y, z);
        }

        public boolean containsPoint(double x, double y, double z) {
            return isFieldActive() && contains(getActiveClusterNodes(), x, y, z);
        }

        private boolean pay(List<BlockPos> nodes, long cost) {
            if (cost < 0) return false;
            long left = cost;
            for (BlockPos p : nodes) {
                var g = at(level, p);
                if (g != null) left -= Math.min(left, g.energyStored);
            }
            if (left > 0) return false;
            for (BlockPos p : nodes) {
                var g = at(level, p);
                if (g != null) cost -= g.consumeEnergyInternal(cost);
                if (cost == 0) return true;
            }
            return cost == 0;
        }

        private void activate(boolean on) {
            active = on;
            if (!(level instanceof ServerLevel sl)) return;
            if (on) ACTIVE.computeIfAbsent(sl.dimension(), k -> new HashSet<>()).add(worldPosition);
            else {
                var set = ACTIVE.get(sl.dimension());
                if (set != null && set.remove(worldPosition) && set.isEmpty()) ACTIVE.remove(sl.dimension());
            }
        }

        @Override public void setRemoved() { activate(false); super.setRemoved(); }
        @Override public void onChunkUnloaded() { activate(false); super.onChunkUnloaded(); }

        public static boolean isBlockProtectedFromExplosion(Level l, BlockPos p, long euCost) {
            if (!(l instanceof ServerLevel) || euCost < 0) return false;
            for (BlockPos pos : ACTIVE.getOrDefault(l.dimension(), Set.of())) {
                var g = at(l, pos);
                if (g != null && g.explosionShield && g.containsPoint(
                        p.getX() + .5, p.getY() + .5, p.getZ() + .5)
                        && g.pay(g.getActiveClusterNodes(), euCost)) return true;
            }
            return false;
        }

        public static float shieldPlayerRadiation(Player player, float incomingLevel) {
            Level l = player.level();
            if (!(l instanceof ServerLevel) || !Float.isFinite(incomingLevel) || incomingLevel <= 0)
                return 0;
            double remaining = incomingLevel, shielded = 0;
            for (BlockPos pos : ACTIVE.getOrDefault(l.dimension(), Set.of())) {
                var g = at(l, pos);
                if (g == null || !g.radiationShield || !g.containsPoint(
                        player.getX(), player.getY(), player.getZ())) continue;
                long needed = (long) Math.ceil(remaining * RAD_EU_PER_LEVEL);
                for (BlockPos node : g.getActiveClusterNodes()) {
                    var n = at(l, node);
                    if (n == null) continue;
                    long paid = n.consumeEnergyInternal(needed);
                    needed -= paid;
                    shielded += (double) paid / RAD_EU_PER_LEVEL;
                    if (needed == 0) return incomingLevel;
                }
                remaining = incomingLevel - shielded;
                if (remaining <= 0) return incomingLevel;
            }
            return (float) Math.min(incomingLevel, shielded);
        }

        public enum LinkResult { LINKED, SAME_NODE, SAME_CLUSTER, TOO_FAR, NODE_CAP, NO_ACCESS, INVALID }

        public static LinkResult linkNodes(Level l, BlockPos first, BlockPos second,
                                           @Nullable Player actor) {
            if (!(l instanceof ServerLevel)) return LinkResult.INVALID;
            if (first.equals(second)) return LinkResult.SAME_NODE;
            var a = at(l, first);
            var b = at(l, second);
            if (a == null || b == null) return LinkResult.INVALID;
            if (!a.access(actor) || !b.access(actor)) return LinkResult.NO_ACCESS;
            BlockPos rootA = a.masterPos == null ? first : a.masterPos;
            BlockPos rootB = b.masterPos == null ? second : b.masterPos;
            if (rootA.equals(rootB)) return LinkResult.SAME_CLUSTER;
            a = at(l, rootA);
            b = at(l, rootB);
            if (a == null || b == null || a.masterPos != null || b.masterPos != null)
                return LinkResult.INVALID;
            if (!a.access(actor) || !b.access(actor)) return LinkResult.NO_ACCESS;
            if (a.linkedNodes.size() + b.linkedNodes.size() + 2 > MAX_NODES)
                return LinkResult.NODE_CAP;
            List<BlockPos> moved = new ArrayList<>(b.linkedNodes);
            moved.add(rootB);
            for (BlockPos p : moved) {
                if (rootA.distSqr(p) > MAX_LINK_DISTANCE * MAX_LINK_DISTANCE)
                    return LinkResult.TOO_FAR;
                var n = at(l, p);
                if (n == null || (!p.equals(rootB) && !rootB.equals(n.masterPos)))
                    return LinkResult.INVALID;
                if (!n.access(actor)) return LinkResult.NO_ACCESS;
            }
            b.linkedNodes.clear();
            for (BlockPos p : moved) {
                var n = at(l, p);
                n.activate(false);
                n.masterPos = rootA.immutable();
                a.linkedNodes.add(p.immutable());
                n.markDirtyAndSync();
            }
            a.markDirtyAndSync();
            return LinkResult.LINKED;
        }

        public void serverTick() {
            if (!(level instanceof ServerLevel sl)) return;
            if (masterPos != null && sl.hasChunkAt(masterPos)) {
                var master = at(sl, masterPos);
                if (master == null || !master.linkedNodes.contains(worldPosition)) {
                    masterPos = null;
                    markDirtyAndSync();
                }
            }
            if (linkedNodes.removeIf(p -> {
                if (!sl.hasChunkAt(p)) return false;
                var n = at(sl, p);
                return n == null || !worldPosition.equals(n.masterPos);
            })) setChanged();

            List<BlockPos> nodes = getActiveClusterNodes();
            boolean on = masterPos == null && isEffectivePowerOn() && pay(nodes, maintenance(nodes.size()));
            activate(on);
            BlockState state = getBlockState();
            if (state.getValue(LIT) != on) sl.setBlock(worldPosition, state.setValue(LIT, on), 3);
            if (!on || (!mobRepel && !projectileDeflect)) return;

            AABB box = FieldShapeSC.bounds(fieldMode, nodes, range, customHeight,
                    sl.getMinBuildHeight(), sl.getMaxBuildHeight());
            for (Entity e : sl.getEntities((Entity) null, box, e ->
                    (mobRepel && e instanceof Monster) || (projectileDeflect && e instanceof Projectile))) {
                if (e instanceof Projectile p && p.getOwner() != null
                        && p.getOwner().getUUID().equals(ownerId)) continue;
                Vec3 point = e.position();
                if (!contains(nodes, point.x, point.y, point.z)) continue;
                Vec3 center = fieldMode.perNode()
                        ? Vec3.atCenterOf(Collections.min(nodes,
                        Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceToSqr(point))))
                        : box.getCenter();
                Vec3 out = point.subtract(center);
                if (e instanceof Monster) out = new Vec3(out.x, 0, out.z);
                if (out.lengthSqr() < 1E-8) out = new Vec3(1, 0, 0);
                out = out.normalize();
                if (e instanceof Projectile)
                    e.setDeltaMovement(out.scale(Math.max(1.5, e.getDeltaMovement().length())));
                else e.setDeltaMovement(out.scale(.65).add(0, .15, 0));
                e.hurtMarked = true;
            }
        }

        public FieldMode getFieldMode() { return fieldMode; }
        public void setFieldMode(FieldMode v) { fieldMode = Objects.requireNonNull(v); markDirtyAndSync(); }
        public int getRange() { return range; }
        public void setRange(int v) { range = FieldShapeSC.clampRange(v); markDirtyAndSync(); }
        public int getCustomHeight() { return customHeight; }
        public void setCustomHeight(int v) { customHeight = Math.clamp(v, 0, 64); markDirtyAndSync(); }
        public boolean isMobRepel() { return mobRepel; }
        public void setMobRepel(boolean v) { mobRepel = v; markDirtyAndSync(); }
        public boolean isProjectileDeflect() { return projectileDeflect; }
        public void setProjectileDeflect(boolean v) { projectileDeflect = v; markDirtyAndSync(); }
        public boolean isExplosionShield() { return explosionShield; }
        public void setExplosionShield(boolean v) { explosionShield = v; markDirtyAndSync(); }
        public boolean isRadiationShield() { return radiationShield; }
        public void setRadiationShield(boolean v) { radiationShield = v; markDirtyAndSync(); }
        public String getOwnerName() { return ownerName; }
        public @Nullable UUID getOwnerId() { return ownerId; }
        public @Nullable BlockPos getMasterPos() { return masterPos; }
        public List<BlockPos> getLinkedNodes() { return List.copyOf(linkedNodes); }

        @Override protected void writeSavedExtra(CompoundTag t) {
            t.putInt("FieldMode", fieldMode.ordinal());
            t.putInt("Range", range);
            t.putInt("Height", customHeight);
            t.putBoolean("MobRepel", mobRepel);
            t.putBoolean("ProjectileDeflect", projectileDeflect);
            t.putBoolean("ExplosionShield", explosionShield);
            t.putBoolean("RadiationShield", radiationShield);
        }

        @Override protected void readSavedExtra(CompoundTag t) {
            fieldMode = FieldMode.byOrdinal(t.getInt("FieldMode"));
            range = t.contains("Range") ? FieldShapeSC.clampRange(t.getInt("Range")) : 8;
            customHeight = Math.clamp(t.getInt("Height"), 0, 64);
            mobRepel = !t.contains("MobRepel") || t.getBoolean("MobRepel");
            projectileDeflect = !t.contains("ProjectileDeflect") || t.getBoolean("ProjectileDeflect");
            explosionShield = !t.contains("ExplosionShield") || t.getBoolean("ExplosionShield");
            radiationShield = !t.contains("RadiationShield") || t.getBoolean("RadiationShield");
        }

        @Override protected void saveAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.saveAdditional(t, r);
            writeSavedExtra(t);
            if (ownerId != null) t.putUUID("OwnerId", ownerId);
            t.putString("OwnerName", ownerName);
            if (masterPos != null) t.putLong("MasterPos", masterPos.asLong());
            t.putLongArray("LinkedNodes", linkedNodes.stream().mapToLong(BlockPos::asLong).toArray());
        }

        @Override protected void loadAdditional(CompoundTag t, HolderLookup.Provider r) {
            super.loadAdditional(t, r);
            readSavedExtra(t);
            ownerId = t.hasUUID("OwnerId") ? t.getUUID("OwnerId") : null;
            ownerName = t.getString("OwnerName");
            masterPos = t.contains("MasterPos") ? BlockPos.of(t.getLong("MasterPos")) : null;
            if (worldPosition.equals(masterPos)) masterPos = null;
            linkedNodes.clear();
            if (masterPos == null) Arrays.stream(t.getLongArray("LinkedNodes"))
                    .mapToObj(BlockPos::of).filter(p -> !p.equals(worldPosition)
                            && p.distSqr(worldPosition) <= MAX_LINK_DISTANCE * MAX_LINK_DISTANCE)
                    .distinct().limit(MAX_NODES - 1).forEach(linkedNodes::add);
        }
    }

    public static class ItemFieldLinkModule extends Item {
        public ItemFieldLinkModule(Properties props) { super(props.stacksTo(1)); }

        @Override public boolean isFoil(ItemStack stack) {
            return stack.has(SCDataComponents.LINK_TARGET.get()) || super.isFoil(stack);
        }

        @Override public net.minecraft.world.InteractionResultHolder<ItemStack> use(
                Level l, Player p, net.minecraft.world.InteractionHand hand) {
            ItemStack stack = p.getItemInHand(hand);
            if (!p.isShiftKeyDown()) return super.use(l, p, hand);
            if (!l.isClientSide) stack.remove(SCDataComponents.LINK_TARGET.get());
            return net.minecraft.world.InteractionResultHolder.sidedSuccess(stack, l.isClientSide);
        }

        @Override public InteractionResult useOn(UseOnContext c) {
            Level l = c.getLevel();
            Player player = c.getPlayer();
            ItemStack stack = c.getItemInHand();
            BlockPos pos = c.getClickedPos();
            var key = SCDataComponents.LINK_TARGET.get();
            if (player == null) return InteractionResult.PASS;
            if (player.isShiftKeyDown()) {
                if (!l.isClientSide) stack.remove(key);
                return InteractionResult.sidedSuccess(l.isClientSide);
            }
            if (!(l.getBlockEntity(pos) instanceof FieldGeneratorBlockEntity g))
                return InteractionResult.PASS;
            if (l.isClientSide) return InteractionResult.SUCCESS;
            if (!g.access(player)) return InteractionResult.FAIL;
            var target = stack.get(key);
            if (target == null) {
                stack.set(key, new SCDataComponents.LinkTarget(GlobalPos.of(l.dimension(), pos),
                        pos.toShortString()));
                player.displayClientMessage(Component.literal("✓ " + pos.toShortString()), true);
            } else {
                var result = target.target().dimension().equals(l.dimension())
                        ? FieldGeneratorBlockEntity.linkNodes(l, target.target().pos(), pos, player)
                        : FieldGeneratorBlockEntity.LinkResult.INVALID;
                if (result == FieldGeneratorBlockEntity.LinkResult.LINKED) stack.remove(key);
                player.displayClientMessage(Component.literal(result.name()), true);
            }
            return InteractionResult.CONSUME;
        }
    }
}
