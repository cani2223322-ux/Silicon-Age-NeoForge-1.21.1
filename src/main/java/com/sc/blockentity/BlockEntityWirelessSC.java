package com.sc.blockentity;

import com.sc.SiliconAgeMod;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.Tier;
import com.sc.init.SCContent2;
import com.sc.item.ItemEntangledCrystalSC;
import com.sc.machine.UpgradeType;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockEntityWirelessSC extends BlockEntityEnergyBase {

    public enum WirelessKind { TRANSMITTER, RECEIVER, QUANTUM }

    public static final int ST_OK = 0, ST_NO_LINK = 1, ST_UNLOADED = 2,
            ST_TOO_FAR = 3, ST_OFF = 4, ST_FULL = 5, ST_IDLE = 6,
            ST_NO_CRYSTAL = 7, ST_SPENT = 8, ST_PAIR_MISSING = 9,
            ST_ROLE = 10, ST_PAUSED = 11, ST_NO_ENERGY = 12,
            ST_OTHER_DIM = 13;

    public static final long QUANTUM_UPKEEP = 2048L, QUANTUM_RATE = 32768L;
    public static final long CHUNK_GRACE = 6000L;
    public static final int WEAR_EVERY = 72;

    public static final TicketController QUANTUM_TICKETS = new TicketController(
            SiliconAgeMod.id("quantum_wireless"),
            (level, ticketHelper) -> ticketHelper.getBlockTickets().forEach((pos, chunks) -> {
                if (!level.getBlockState(pos).is(SCContent2.QUANTUM_TRANSLATOR.get())) {
                    ticketHelper.removeAllTickets(pos);
                }
            })
    );

    private static final WeakHashMap<MinecraftServer, Map<Long, BlockEntityWirelessSC>>
            LOADED = new WeakHashMap<>();

    private final WirelessKind kind;
    private long nodeId, partnerId, flowPerTick;
    private long lastFlowTick = Long.MIN_VALUE;
    private long linkedAt = -1L;
    private GlobalPos partnerPos;
    private int partnerTierOrdinal = -1;
    private int status = ST_IDLE, loss, distance, wearTicks;
    private boolean beam = true, paused, giving = true, chunkForced, chunkTicketVerified;

    private final ItemStackHandler slots = new ItemStackHandler(2) {
        @Override
        public boolean isItemValid(int slot, ItemStack s) {
            if (s.isEmpty()) return false;
            return switch (slot) {
                case 0 -> s.getItem() instanceof ItemEntangledCrystalSC c
                        && c.isHalf() && ItemEntangledCrystalSC.pairOf(s) != 0
                        && ItemEntangledCrystalSC.halfOf(s) != 0;
                case 1 -> s.getCapability(SCCapabilities.EU_ITEM) != null;
                default -> false;
            };
        }

        @Override
        public int getSlotLimit(int slot) { return 1; }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public BlockEntityWirelessSC(BlockEntityType<?> type, BlockPos pos,
            BlockState state, WirelessKind kind, Tier tier) {
        super(type, pos, state, kind == WirelessKind.QUANTUM ? Tier.XV : tier, 2);
        this.kind = kind;
    }

    public WirelessKind getKind() { return kind; }
    public long getNodeId() { return nodeId; }
    public long getPartnerId() { return partnerId; }
    @Nullable public GlobalPos getPartnerPos() { return partnerPos; }
    public int getPartnerTierOrdinal() { return partnerTierOrdinal; }
    public int getStatus() { return status; }
    public long getFlowPerTick() { return flowPerTick; }
    public int getLossPct() { return loss; }
    public int getDistance() { return distance; }
    public boolean isBeam() { return beam; }
    public boolean isPaused() { return paused; }
    public boolean isGiving() { return giving; }
    public boolean isChunkForced() { return chunkForced; }
    public ItemStackHandler getSlotInventory() { return slots; }

    public void setBeam(boolean value) {
        if (beam != value) { beam = value; markDirtyAndSync(); }
    }

    public void setPaused(boolean value) {
        if (paused == value) return;
        paused = value;
        if (paused) forceChunk(false);
        markDirtyAndSync();
    }

    public void setGiving(boolean value) {
        if (giving == value || kind != WirelessKind.QUANTUM) return;
        giving = value;
        if (level instanceof ServerLevel sl) {
            sl.invalidateCapabilities(worldPosition);
            EnergyNetSC.instance().invalidate(sl);
        }
        markDirtyAndSync();
    }

    public void toggleBeam() { setBeam(!beam); }
    public void togglePaused() { setPaused(!paused); }
    public void toggleGiving() { setGiving(!giving); }

    @Override
    public void setPowerOn(boolean on) {
        super.setPowerOn(on);
        if (!on) forceChunk(false);
    }

    public Direction getFacing() {
        return getBlockState().getOptionalValue(BlockStateProperties.HORIZONTAL_FACING)
                .orElse(Direction.NORTH);
    }

    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        return kind == WirelessKind.TRANSMITTER
                && (type == UpgradeType.TRANSFORMER
                || type == UpgradeType.UNIVERSAL_TRANSFORMER);
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        return kind == WirelessKind.TRANSMITTER
                || (kind == WirelessKind.QUANTUM && giving);
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        return (kind == WirelessKind.RECEIVER
                || (kind == WirelessKind.QUANTUM && !giving))
                && (side == null || side == getFacing());
    }

    public static int range(Tier t) {
        return switch (t) {
            case LV -> 32;
            case MV -> 64;
            case HV -> 128;
            case EV -> 256;
            case IV -> 512;
            case QV -> 1024;
            case XV, SV -> Integer.MAX_VALUE;
            default -> 0;
        };
    }

    public static int lossPct(double dist, Tier linkTier) {
        return linkTier.ordinal() >= Tier.IV.ordinal() ? 0
                : (int) Math.min(50, dist / (linkTier == Tier.EV ? 24.0 : 16.0));
    }

    @Nullable
    public static BlockEntityWirelessSC findLoaded(MinecraftServer server, long id) {
        var nodes = LOADED.get(server);
        var be = nodes == null ? null : nodes.get(id);
        return be != null && !be.isRemoved() ? be : null;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!(level instanceof ServerLevel sl)) return;
        var nodes = LOADED.computeIfAbsent(sl.getServer(), k -> new HashMap<>());
        var old = nodes.get(nodeId);
        if (nodeId <= 0 || (old != null && old != this && !old.isRemoved()
                && (old.level != level || !old.worldPosition.equals(worldPosition)))) {
            do {
                nodeId = (sl.random.nextLong() & Long.MAX_VALUE) | 1L;
            } while (nodes.containsKey(nodeId));
            clearLink();
            setChanged();
        }
        nodes.put(nodeId, this);
    }

    private void unregisterFromLoaded() {
        if (!(level instanceof ServerLevel sl)) return;
        var nodes = LOADED.get(sl.getServer());
        if (nodes != null) {
            nodes.remove(nodeId, this);
            if (nodes.isEmpty()) LOADED.remove(sl.getServer());
        }
    }

    public static void clearForLevel(Level level) {
        if (!(level instanceof ServerLevel sl)) return;
        var server = sl.getServer();
        var nodes = LOADED.get(server);
        if (nodes != null) {
            nodes.values().removeIf(be -> be == null || be.level == sl || be.isRemoved());
            if (nodes.isEmpty()) LOADED.remove(server);
        }
    }

    public static void clearForServer(MinecraftServer server) {
        LOADED.remove(server);
    }

    public static void clearAllLoaded() {
        LOADED.clear();
    }

    @Override public void setRemoved() { forceChunk(false); unregisterFromLoaded(); super.setRemoved(); }
    @Override public void onChunkUnloaded() { unregisterFromLoaded(); super.onChunkUnloaded(); }

    private void forceChunk(boolean want) {
        if ((chunkTicketVerified && chunkForced == want) || !(level instanceof ServerLevel sl)) return;
        ChunkPos cp = new ChunkPos(worldPosition);
        QUANTUM_TICKETS.forceChunk(sl, worldPosition, cp.x, cp.z, want, true);
        boolean changed = chunkForced != want;
        chunkForced = want;
        chunkTicketVerified = true;
        if (changed) setChanged();
    }

    private void remember(BlockEntityWirelessSC other) {
        partnerId = other.nodeId;
        partnerPos = GlobalPos.of(other.level.dimension(), other.worldPosition);
        partnerTierOrdinal = other.getTier().ordinal();
        markDirtyAndSync();
    }

    private void clearLink() {
        partnerId = 0;
        partnerPos = null;
        partnerTierOrdinal = -1;
        distance = loss = 0;
    }

    public static void link(BlockEntityWirelessSC tx, BlockEntityWirelessSC rx) {
        if (tx == rx || tx.kind != WirelessKind.TRANSMITTER
                || rx.kind != WirelessKind.RECEIVER
                || !(tx.level instanceof ServerLevel sl)
                || !(rx.level instanceof ServerLevel rl)
                || sl.getServer() != rl.getServer()
                || tx.nodeId == 0 || rx.nodeId == 0) return;
        tx.unlink();
        rx.unlink();
        tx.remember(rx);
        rx.remember(tx);
    }

    public void unlink() {
        if (level instanceof ServerLevel sl) {
            var other = findLoaded(sl.getServer(), partnerId);
            if (other != null && other.partnerId == nodeId) {
                other.clearLink();
                other.markDirtyAndSync();
            }
        }
        clearLink();
        markDirtyAndSync();
    }

    public boolean isLinkedTo(BlockEntityWirelessSC other) {
        return other != null && partnerId != 0 && partnerId == other.nodeId
                && other.partnerId == nodeId;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
            BlockEntityWirelessSC be) {
        if (!(level instanceof ServerLevel sl) || be.isRemoved()) return;
        if (be.lastFlowTick != sl.getGameTime()) be.flowPerTick = 0;
        if (!be.isEffectivePowerOn() || be.paused) {
            be.forceChunk(false);
            be.status = be.paused ? ST_PAUSED : ST_OFF;
            return;
        }
        if (be.kind == WirelessKind.TRANSMITTER) {
            be.dischargeBattery();
            be.status = be.transmit(sl);
        } else if (be.kind == WirelessKind.QUANTUM) {
            be.status = be.quantum(sl);
        } else if (be.lastFlowTick != sl.getGameTime()) {
            if (be.partnerId == 0) {
                be.status = ST_NO_LINK;
            } else {
                var tx = findLoaded(sl.getServer(), be.partnerId);
                if (tx == null) {
                    if (be.partnerPos == null) {
                        be.clearLink();
                        be.markDirtyAndSync();
                        be.status = ST_NO_LINK;
                    } else {
                        ServerLevel pDim = sl.getServer().getLevel(be.partnerPos.dimension());
                        if (pDim != null && pDim.isLoaded(be.partnerPos.pos())) {
                            be.clearLink();
                            be.markDirtyAndSync();
                            be.status = ST_NO_LINK;
                        } else {
                            be.status = ST_UNLOADED;
                        }
                    }
                } else if (tx.kind != WirelessKind.TRANSMITTER || !tx.isLinkedTo(be)) {
                    be.clearLink();
                    be.markDirtyAndSync();
                    be.status = ST_NO_LINK;
                } else {
                    be.status = ST_IDLE;
                }
            }
        }
    }

    private void dischargeBattery() {
        ItemStack battery = slots.getStackInSlot(1);
        var eu = battery.getCapability(SCCapabilities.EU_ITEM);
        long room = demandedEnergy();
        if (eu != null && room > 0) {
            long extracted = eu.discharge(battery, room, inputTier(), false);
            if (extracted > 0) addEnergyInternal(extracted);
        }
    }

    private int transmit(ServerLevel sl) {
        if (partnerId == 0 || partnerPos == null) return ST_NO_LINK;
        if (!partnerPos.dimension().equals(sl.dimension())) return ST_OTHER_DIM;
        var rx = findLoaded(sl.getServer(), partnerId);
        if (rx == null) {
            ServerLevel pDim = sl.getServer().getLevel(partnerPos.dimension());
            if (pDim != null && pDim.isLoaded(partnerPos.pos())) {
                clearLink();
                markDirtyAndSync();
                return ST_NO_LINK;
            }
            return ST_UNLOADED;
        }
        if (rx.level != sl) return ST_OTHER_DIM;
        if (rx.kind != WirelessKind.RECEIVER || !isLinkedTo(rx)) {
            clearLink();
            markDirtyAndSync();
            return ST_NO_LINK;
        }
        Tier t = getTier().ordinal() <= rx.getTier().ordinal() ? getTier() : rx.getTier();
        double d = Math.sqrt(worldPosition.distSqr(rx.worldPosition));
        distance = rx.distance = (int) Math.ceil(d);
        loss = rx.loss = lossPct(d, t);
        if (d > range(t)) return ST_TOO_FAR;
        if (!rx.isEffectivePowerOn()) return ST_OFF;
        if (rx.paused) return ST_PAUSED;
        long room = rx.getMaxEnergyStored() - rx.energyStored;
        if (room <= 0) return ST_FULL;
        long available = Math.min(energyStored, t.getVoltage());
        long delivered = Math.min(room, available * (100 - loss) / 100);
        if (delivered <= 0) return ST_NO_ENERGY;
        transfer(rx, Math.ceilDiv(delivered * 100, 100 - loss), delivered);
        return ST_OK;
    }

    private void transfer(BlockEntityWirelessSC rx, long cost, long amount) {
        consumeEnergyInternal(cost);
        long accepted = rx.addEnergyInternal(amount);
        if (accepted < amount) addEnergyInternal(amount - accepted);
        flowPerTick = rx.flowPerTick = accepted;
        lastFlowTick = rx.lastFlowTick = level.getGameTime();
        rx.status = ST_OK;
    }

    private int quantum(ServerLevel sl) {
        long now = sl.getGameTime();
        ItemStack a = slots.getStackInSlot(0);
        boolean valid = slots.isItemValid(0, a);
        boolean alive = valid && ItemEntangledCrystalSC.lifeOf(a) > 0;
        if (!alive) {
            forceChunk(false);
            linkedAt = -1L;
            clearLink();
            return valid ? ST_SPENT : ST_NO_CRYSTAL;
        }
        if (linkedAt < 0L || linkedAt > now) {
            linkedAt = now;
        }
        forceChunk(now - linkedAt < CHUNK_GRACE);
        if (giving) {
            dischargeBattery();
        }
        long pair = ItemEntangledCrystalSC.pairOf(a);
        BlockEntityWirelessSC rx = null;
        for (var candidate : LOADED.getOrDefault(sl.getServer(), Map.of()).values()) {
            if (candidate == this || candidate.isRemoved()
                    || candidate.kind != WirelessKind.QUANTUM
                    || candidate.level == null
                    || candidate.level.getBlockEntity(candidate.worldPosition) != candidate) continue;
            ItemStack b = candidate.slots.getStackInSlot(0);
            if (candidate.slots.isItemValid(0, b)
                    && ItemEntangledCrystalSC.pairOf(b) == pair
                    && ItemEntangledCrystalSC.halfOf(b) != ItemEntangledCrystalSC.halfOf(a)) {
                if (rx != null) return ST_ROLE;
                rx = candidate;
            }
        }
        if (rx == null) { clearLink(); return ST_PAIR_MISSING; }
        if (partnerId != rx.nodeId) remember(rx);
        ItemStack b = rx.slots.getStackInSlot(0);
        if (ItemEntangledCrystalSC.lifeOf(b) <= 0) return ST_SPENT;
        if (rx.giving == giving) return ST_ROLE;
        if (!rx.isEffectivePowerOn()) return ST_OFF;
        if (rx.paused) return ST_PAUSED;
        linkedAt = now;
        forceChunk(true);
        if (!giving) return lastFlowTick == now ? ST_OK : ST_IDLE;
        if (energyStored < QUANTUM_UPKEEP) return ST_NO_ENERGY;
        consumeEnergyInternal(QUANTUM_UPKEEP);
        if (++wearTicks >= WEAR_EVERY) {
            wearTicks = 0;
            ItemEntangledCrystalSC.wear(a, 1);
            ItemEntangledCrystalSC.wear(b, 1);
            rx.setChanged();
        }
        long room = rx.getMaxEnergyStored() - rx.energyStored;
        if (room <= 0) return ST_FULL;
        long amount = Math.min(room, Math.min(energyStored, QUANTUM_RATE));
        if (amount <= 0) return ST_NO_ENERGY;
        transfer(rx, amount, amount);
        return ST_OK;
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        tag.putBoolean("PowerOn", powerOn);
        tag.putBoolean("Beam", beam);
        tag.putBoolean("Paused", paused);
        tag.putBoolean("Giving", giving);
        tag.putInt("WearTicks", wearTicks);
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        beam = !tag.contains("Beam") || tag.getBoolean("Beam");
        paused = tag.getBoolean("Paused");
        giving = !tag.contains("Giving") || tag.getBoolean("Giving");
        wearTicks = Math.clamp(tag.getInt("WearTicks"), 0, WEAR_EVERY - 1);
    }

    @Override
    public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);
        var data = stack.get(SCDataComponents.SAVED_MACHINE.get());
        if (data != null) {
            stack.set(SCDataComponents.SAVED_MACHINE.get(),
                    SCDataComponents.SavedMachineData.of(powerOn, redstoneMode,
                            energyStored, data.copyUpgrades(2), data.copyTank1(),
                            data.copyTank2(), data.copyExtraTag()));
        }
    }

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);
        powerOn = false;
        markDirtyAndSync();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeSavedExtra(tag);
        tag.putLong("NodeId", nodeId);
        tag.putBoolean("ChunkForced", chunkForced);
        if (linkedAt >= 0L) tag.putLong("LinkedAt", linkedAt);
        tag.put("WirelessSlots", slots.serializeNBT(registries));
        if (kind != WirelessKind.QUANTUM && partnerPos != null) {
            tag.putLong("PartnerId", partnerId);
            tag.putLong("PartnerPos", partnerPos.pos().asLong());
            tag.putString("PartnerDim", partnerPos.dimension().location().toString());
            tag.putInt("PartnerTier", partnerTierOrdinal);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readSavedExtra(tag);
        nodeId = tag.getLong("NodeId");
        chunkForced = tag.getBoolean("ChunkForced");
        chunkTicketVerified = false;
        linkedAt = tag.contains("LinkedAt") ? tag.getLong("LinkedAt") : -1L;
        if (tag.contains("WirelessSlots"))
            BlockEntityEnergyBase.deserializeFixedInventory(slots, registries, tag.getCompound("WirelessSlots"));
        clearLink();
        ResourceLocation dim = ResourceLocation.tryParse(tag.getString("PartnerDim"));
        if (kind != WirelessKind.QUANTUM && dim != null && tag.getLong("PartnerId") > 0) {
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, dim);
            partnerId = tag.getLong("PartnerId");
            partnerPos = GlobalPos.of(key, BlockPos.of(tag.getLong("PartnerPos")));
            partnerTierOrdinal = tag.getInt("PartnerTier");
        }
    }

    @Override
    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        dropLooseWorkingInventory();
    }

    public void dropLooseWorkingInventory() {
        if (!(level instanceof ServerLevel sl)) return;
        for (int i = 0; i < slots.getSlots(); i++) {
            ItemStack stack = slots.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) Containers.dropItemStack(sl,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, stack);
        }
    }
}
