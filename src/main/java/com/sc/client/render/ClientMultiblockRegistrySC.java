package com.sc.client.render;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeCoreSC;
import com.sc.energy.GeneratorType;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

/**
 * Thread-safe client-side registry of formed large multiblocks (Tokamak XV, Singular Reactor, Energy Bank).
 * Why this exists:
 * - Sodium's LevelSlice during off-thread chunk meshing has a 2-block border and does NOT reliably return
 *   BlockEntities across chunk borders (radius 3..6). Reading from this ConcurrentHashMap is O(N) over the
 *   few formed multiblocks in range, 100% thread-safe for Sodium worker threads, and zero-allocation.
 * - Whenever a multiblock forms, changes size/origin, or unforms on the client (including initial chunk load
 *   in onLoad() where level != null), we schedule a clean LevelRenderer.setBlocksDirty() rebuild.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID, value = Dist.CLIENT)
public final class ClientMultiblockRegistrySC {

    public static final int KIND_XV = 1;
    public static final int KIND_SINGULAR = 2;

    public record ReactorEntry(BlockPos center, int kind, boolean active) {
        public int halfY() {
            return kind == KIND_SINGULAR ? 2 : 1;
        }

        public boolean contains(BlockPos pos) {
            return Math.abs(pos.getX() - center.getX()) <= 3
                    && Math.abs(pos.getZ() - center.getZ()) <= 3
                    && Math.abs(pos.getY() - center.getY()) <= halfY();
        }
    }

    public record BankEntry(BlockPos controllerPos, BlockPos origin, int size) {
        public boolean contains(BlockPos pos) {
            int dx = pos.getX() - origin.getX();
            int dy = pos.getY() - origin.getY();
            int dz = pos.getZ() - origin.getZ();
            return dx >= 0 && dx < size && dy >= 0 && dy < size && dz >= 0 && dz < size;
        }
    }

    public record BridgeEntry(BlockPos controllerPos, int ringSize, Direction.Axis axis, int kind, boolean vortexOpen) {
        public boolean contains(BlockPos pos) {
            int r = ringSize / 2;
            int dx = pos.getX() - controllerPos.getX();
            int dy = pos.getY() - controllerPos.getY();
            int dz = pos.getZ() - controllerPos.getZ();
            int u = axis == Direction.Axis.X ? dx : dz;
            int d = axis == Direction.Axis.X ? dz : dx;
            if (dy == 0 && Math.abs(u) <= r + 1 && Math.abs(d) <= 1) return true;
            if (dy >= 1 && dy <= ringSize && Math.abs(u) <= r && d == 0) {
                return dy == 1 || dy == ringSize || Math.abs(u) == r;
            }
            return kind == BridgeCoreSC.SPACE && d == 0 && Math.abs(u) == r + 1 && (dy == 0 || dy == ringSize + 1);
        }

        public boolean containsInterior(BlockPos pos) {
            if (!vortexOpen) return false;
            int r = ringSize / 2;
            int dx = pos.getX() - controllerPos.getX();
            int dy = pos.getY() - controllerPos.getY();
            int dz = pos.getZ() - controllerPos.getZ();
            int u = axis == Direction.Axis.X ? dx : dz;
            int d = axis == Direction.Axis.X ? dz : dx;
            return d == 0 && dy >= 2 && dy < ringSize && Math.abs(u) < r;
        }
    }

    private static volatile @Nullable ResourceKey<Level> activeDim;
    private static final Map<BlockPos, ReactorEntry> REACTORS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, BankEntry> BANKS = new ConcurrentHashMap<>();
    private static final Map<BlockPos, BridgeEntry> BRIDGES = new ConcurrentHashMap<>();

    private ClientMultiblockRegistrySC() {}

    public static void installHooks() {
        BlockEntityGeneratorSC.setClientMultiblockHook(ClientMultiblockRegistrySC::onGeneratorUpdate);
        BlockEntityEnergyBankControllerSC.setClientMultiblockHook(ClientMultiblockRegistrySC::onBankUpdate);
        BridgeControllerBlockEntity.setClientMultiblockHook(ClientMultiblockRegistrySC::onBridgeUpdate);
    }

    private static void ensureDimension(@Nullable Level level) {
        if (level == null) return;
        ResourceKey<Level> dim = level.dimension();
        if (dim != activeDim) {
            activeDim = dim;
            REACTORS.clear();
            BANKS.clear();
            BRIDGES.clear();
        }
    }

    private static void onGeneratorUpdate(BlockEntityGeneratorSC be, boolean removed) {
        Level level = be.getLevel();
        if (level == null || !level.isClientSide) return;
        GeneratorType type = be.getGeneratorType();
        if (type != GeneratorType.TOKAMAK_XV && type != GeneratorType.SINGULAR_REACTOR) return;
        ensureDimension(level);

        BlockPos pos = be.getBlockPos().immutable();
        int kind = type == GeneratorType.SINGULAR_REACTOR ? KIND_SINGULAR : KIND_XV;
        int halfY = kind == KIND_SINGULAR ? 2 : 1;

        if (removed || !be.isStructureValid()) {
            ReactorEntry prev = REACTORS.remove(pos);
            if (prev != null) {
                markDirtyRegion(pos.getX() - 3, pos.getY() - halfY, pos.getZ() - 3,
                        pos.getX() + 3, pos.getY() + halfY, pos.getZ() + 3);
            }
            return;
        }

        boolean active = type == GeneratorType.SINGULAR_REACTOR
                && be.getSingularState().phase != com.sc.blockentity.SingularReactorStateSC.PHASE_IDLE;
        ReactorEntry next = new ReactorEntry(pos, kind, active);
        ReactorEntry prev = REACTORS.put(pos, next);
        if (!next.equals(prev)) {
            markDirtyRegion(pos.getX() - 3, pos.getY() - halfY, pos.getZ() - 3,
                    pos.getX() + 3, pos.getY() + halfY, pos.getZ() + 3);
        }
    }

    private static void onBankUpdate(BlockEntityEnergyBankControllerSC be, boolean removed) {
        Level level = be.getLevel();
        if (level == null || !level.isClientSide) return;
        ensureDimension(level);

        BlockPos pos = be.getBlockPos().immutable();
        if (removed || !be.isFormed()) {
            BankEntry prev = BANKS.remove(pos);
            if (prev != null) {
                BlockPos o = prev.origin();
                int e = prev.size() - 1;
                markDirtyRegion(o.getX(), o.getY(), o.getZ(), o.getX() + e, o.getY() + e, o.getZ() + e);
            }
            return;
        }

        BankEntry next = new BankEntry(pos, be.getOrigin().immutable(), be.getSize());
        BankEntry prev = BANKS.put(pos, next);
        if (!next.equals(prev)) {
            if (prev != null) {
                BlockPos po = prev.origin();
                int pe = prev.size() - 1;
                markDirtyRegion(po.getX(), po.getY(), po.getZ(), po.getX() + pe, po.getY() + pe, po.getZ() + pe);
            }
            BlockPos o = next.origin();
            int e = next.size() - 1;
            markDirtyRegion(o.getX(), o.getY(), o.getZ(), o.getX() + e, o.getY() + e, o.getZ() + e);
        }
    }

    private static void markDirtyRegion(int x0, int y0, int z0, int x1, int y1, int z1) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.levelRenderer != null) {
                mc.levelRenderer.setBlocksDirty(x0, y0, z0, x1, y1, z1);
            }
        });
    }

    public static @Nullable ReactorEntry findReactorContaining(BlockPos pos) {
        for (ReactorEntry entry : REACTORS.values()) {
            if (entry.contains(pos)) {
                return entry;
            }
        }
        return null;
    }

    public static @Nullable BankEntry findEnergyBankContaining(BlockPos pos) {
        for (BankEntry entry : BANKS.values()) {
            if (entry.contains(pos)) {
                return entry;
            }
        }
        return null;
    }

    private static void onBridgeUpdate(BridgeControllerBlockEntity be, boolean removed) {
        Level level = be.getLevel();
        if (level == null || !level.isClientSide) return;
        ensureDimension(level);

        BlockPos pos = be.getBlockPos().immutable();
        if (removed || !be.isClientValid()) {
            BridgeEntry prev = BRIDGES.remove(pos);
            if (prev != null) {
                markBridgeDirty(prev);
            }
            return;
        }

        BridgeEntry next = new BridgeEntry(pos, be.getSyncedRingSize(), be.getSyncedAxis(),
                be.getSyncedKind(), be.isVortexOpen());
        BridgeEntry prev = BRIDGES.put(pos, next);
        if (!next.equals(prev)) {
            if (prev != null) markBridgeDirty(prev);
            markBridgeDirty(next);
        }
    }

    private static void markBridgeDirty(BridgeEntry e) {
        int r = e.ringSize() / 2 + 1;
        BlockPos p = e.controllerPos();
        if (e.axis() == Direction.Axis.X) {
            markDirtyRegion(p.getX() - r, p.getY(), p.getZ() - 1, p.getX() + r, p.getY() + e.ringSize() + 1, p.getZ() + 1);
        } else {
            markDirtyRegion(p.getX() - 1, p.getY(), p.getZ() - r, p.getX() + 1, p.getY() + e.ringSize() + 1, p.getZ() + r);
        }
    }

    public static @Nullable BridgeEntry findBridgeContaining(BlockPos pos) {
        for (BridgeEntry entry : BRIDGES.values()) {
            if (entry.contains(pos)) {
                return entry;
            }
        }
        return null;
    }

    public static boolean isInsideOpenBridgeVortex(BlockPos pos) {
        for (BridgeEntry entry : BRIDGES.values()) {
            if (entry.containsInterior(pos)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        activeDim = null;
        REACTORS.clear();
        BANKS.clear();
        BRIDGES.clear();
    }

    @SubscribeEvent
    public static void onLevelUnload(net.neoforged.neoforge.event.level.LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level lvl && lvl.isClientSide
                && (activeDim == null || lvl.dimension() == activeDim)) {
            activeDim = null;
            REACTORS.clear();
            BANKS.clear();
            BRIDGES.clear();
        }
    }
}
