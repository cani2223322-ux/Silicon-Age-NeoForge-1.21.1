package com.sc.blockentity;

import com.sc.block.BlockTransformerSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.IEnergyHandlerSC;
import com.sc.energy.Tier;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Configurable Transformer BlockEntity (LV<->MV .. XV<->SV):
 * - Per-face role configuration (ROLE_HIGH = 3-dot, ROLE_LOW = 1-dot, ROLE_OFF = disabled/no cable connect)
 * - Step-down / Step-up conversion mode
 * - Amperage packet limiter (1A / 2A / 4A / Max)
 * - Automatic Overvoltage Circuit Breaker (trips power OFF instead of exploding when enabled)
 * - Live EU/t input/output telemetry for GUI oscilloscope & neighbor face inspection
 * - Dynamic ModelData for per-face Variant-1 exterior textures (Sodium-safe)
 */
public class BlockEntityTransformerSC extends BlockEntityEnergyBase {

    public static final int ROLE_HIGH = 0;
    public static final int ROLE_LOW = 1;
    public static final int ROLE_OFF = 2;

    public static final int AMP_1 = 0;
    public static final int AMP_2 = 1;
    public static final int AMP_4 = 2;
    public static final int AMP_MAX = 3;

    public static final int REDSTONE_IGNORE = 0;
    public static final int REDSTONE_HIGH = 1;
    public static final int REDSTONE_LOW = 2;
    public static final int REDSTONE_FLIP_MODE = 3;

    public static final ModelProperty<Integer> PROP_SIDE_MASK = new ModelProperty<>();
    public static final ModelProperty<Boolean> PROP_STEP_UP = new ModelProperty<>();

    private final Tier lowTier;
    private final int[] sideRoles = new int[6];
    private boolean customSides;
    private boolean restoredStepUp;

    private int ampLimit = AMP_4;
    private boolean breakerEnabled = true;
    private boolean breakerTripped;
    private int trippedTierOrd = -1;

    // Live per-tick telemetry accumulators (server-side)
    private long tickInAcc;
    private long tickOutAcc;
    private long lastEuIn;
    private long lastEuOut;
    private long smoothEuIn;
    private long smoothEuOut;
    private final long[] sideTickInAcc = new long[6];
    private final long[] sideLastIn = new long[6];
    private int lastRedstoneSignal = -1;
    private volatile int cachedSideRolesMask;
    private volatile boolean cachedStepUp;

    public BlockEntityTransformerSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state
    ) {
        super(
                type,
                pos,
                state,
                Tier.byOrdinal(resolveLowTier(state).ordinal() + 1),
                0
        );
        this.lowTier = resolveLowTier(state);
        this.powerOn = false;
        Arrays.fill(sideRoles, ROLE_LOW);
        sideRoles[getFacing().ordinal()] = ROLE_HIGH;
        refreshCachedModelData(isBaseStepUp());
    }

    private void refreshCachedModelData(boolean effectiveStepUp) {
        cachedSideRolesMask = packSideRolesMask();
        cachedStepUp = effectiveStepUp;
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        cachedSideRolesMask = packSideRolesMask();
        if (level != null && !level.isClientSide) {
            cachedStepUp = isStepUp();
        } else if (getRedstoneMode() != REDSTONE_FLIP_MODE) {
            cachedStepUp = isBaseStepUp();
        }
    }

    private static Tier resolveLowTier(BlockState state) {
        return state.getBlock() instanceof BlockTransformerSC b
                ? b.getLowTier()
                : Tier.LV;
    }

    public Tier getLowTier() {
        return lowTier;
    }

    public Tier getHighTier() {
        return Tier.byOrdinal(lowTier.ordinal() + 1);
    }

    public Direction getFacing() {
        BlockState state = getBlockState();
        return state.hasProperty(BlockTransformerSC.FACING)
                ? state.getValue(BlockTransformerSC.FACING)
                : Direction.NORTH;
    }

    public boolean isBaseStepUp() {
        BlockState state = getBlockState();
        return state.hasProperty(BlockTransformerSC.STEP_UP)
                && state.getValue(BlockTransformerSC.STEP_UP);
    }

    public boolean isStepUp() {
        boolean base = isBaseStepUp();
        if (getRedstoneMode() == REDSTONE_FLIP_MODE
                && level != null
                && level.isAreaLoaded(worldPosition, 1)
                && level.hasNeighborSignal(worldPosition)) {
            return !base;
        }
        return base;
    }

    public void setStepUp(boolean stepUp) {
        if (level == null || level.isClientSide) {
            return;
        }
        BlockState state = getBlockState();
        if (state.hasProperty(BlockTransformerSC.STEP_UP) && state.getValue(BlockTransformerSC.STEP_UP) != stepUp) {
            level.setBlock(worldPosition, state.setValue(BlockTransformerSC.STEP_UP, stepUp), Block.UPDATE_ALL);
            invalidateGridAndVisuals();
        }
    }

    // -------------------------------------------------------------------------
    // Per-face role configuration
    // -------------------------------------------------------------------------

    public int getSideRole(Direction side) {
        if (!customSides) {
            return side == getFacing() ? ROLE_HIGH : ROLE_LOW;
        }
        return sideRoles[side.ordinal()];
    }

    public void setSideRole(Direction side, int role) {
        int clamped = Math.clamp(role, ROLE_HIGH, ROLE_OFF);
        if (!customSides) {
            syncDefaultSides();
            customSides = true;
        }
        if (sideRoles[side.ordinal()] == clamped) {
            return;
        }
        sideRoles[side.ordinal()] = clamped;
        invalidateGridAndVisuals();
    }

    public void cycleSideRole(Direction side) {
        int next = (getSideRole(side) + 1) % 3;
        setSideRole(side, next);
    }

    public void resetSidesToDefault() {
        customSides = false;
        syncDefaultSides();
        invalidateGridAndVisuals();
    }

    private void syncDefaultSides() {
        Arrays.fill(sideRoles, ROLE_LOW);
        sideRoles[getFacing().ordinal()] = ROLE_HIGH;
    }

    public int packSideRolesMask() {
        int mask = 0;
        for (Direction d : Direction.values()) {
            mask |= (getSideRole(d) & 0x3) << (d.ordinal() * 2);
        }
        return mask;
    }

    public static int unpackSideRole(int mask, Direction d) {
        return (mask >>> (d.ordinal() * 2)) & 0x3;
    }

    // -------------------------------------------------------------------------
    // Amperage limiter, Circuit Breaker, Redstone
    // -------------------------------------------------------------------------

    public int getAmpLimit() {
        return ampLimit;
    }

    public void setAmpLimit(int limit) {
        int clamped = Math.clamp(limit, AMP_1, AMP_MAX);
        if (this.ampLimit == clamped) {
            return;
        }
        this.ampLimit = clamped;
        markDirtyAndSync();
    }

    public int effectiveAmps() {
        return switch (ampLimit) {
            case AMP_1 -> 1;
            case AMP_2 -> 2;
            case AMP_4 -> 4;
            case AMP_MAX -> isStepUp() ? 4 : 8;
            default -> 4;
        };
    }

    public boolean isBreakerEnabled() {
        return breakerEnabled;
    }

    public void setBreakerEnabled(boolean enabled) {
        if (this.breakerEnabled == enabled) {
            return;
        }
        this.breakerEnabled = enabled;
        if (!enabled) {
            breakerTripped = false;
            trippedTierOrd = -1;
        }
        markDirtyAndSync();
    }

    public boolean isBreakerTripped() {
        return breakerTripped;
    }

    public int getTrippedTierOrd() {
        return trippedTierOrd;
    }

    @Override
    public void setPowerOn(boolean on) {
        if (on) {
            breakerTripped = false;
            trippedTierOrd = -1;
        }
        super.setPowerOn(on);
    }

    @Override
    public void setRedstoneMode(int mode) {
        int clamped = Math.clamp(mode, REDSTONE_IGNORE, REDSTONE_FLIP_MODE);
        if (this.redstoneMode == clamped) {
            return;
        }
        this.redstoneMode = clamped;
        refreshCachedModelData(isStepUp());
        if (level != null && !level.isClientSide) {
            EnergyNetSC.instance().invalidate(level);
        }
        markDirtyAndSync();
    }

    public void cycleRedstoneMode() {
        setRedstoneMode((getRedstoneMode() + 1) % 4);
    }

    @Override
    public boolean isEffectivePowerOn() {
        if (!powerOn || isEmpJammed()) {
            return false;
        }
        int mode = getRedstoneMode();
        if (mode == REDSTONE_IGNORE || mode == REDSTONE_FLIP_MODE || level == null) {
            return true;
        }
        boolean powered = level.isAreaLoaded(worldPosition, 1) && level.hasNeighborSignal(worldPosition);
        return mode == REDSTONE_HIGH ? powered : !powered;
    }

    // -------------------------------------------------------------------------
    // Telemetry
    // -------------------------------------------------------------------------

    public long getLiveEuIn() {
        return Math.max(lastEuIn, smoothEuIn);
    }

    public long getLiveEuOut() {
        return Math.max(lastEuOut, smoothEuOut);
    }

    public long getSideEuIn(Direction d) {
        return sideLastIn[d.ordinal()];
    }

    public void onRedstoneChanged() {
        if (level == null || level.isClientSide) return;
        int powered = level.hasNeighborSignal(worldPosition) ? 1 : 0;
        if (lastRedstoneSignal == powered) return;
        lastRedstoneSignal = powered;
        if (getRedstoneMode() == REDSTONE_FLIP_MODE
                || getRedstoneMode() == REDSTONE_HIGH
                || getRedstoneMode() == REDSTONE_LOW) {
            invalidateGridAndVisuals();
        }
    }

    public static void serverTick(
            Level level, BlockPos pos, BlockState state, BlockEntityTransformerSC be
    ) {
        if (level.isClientSide) {
            return;
        }
        if (!level.isAreaLoaded(pos, 1)) {
            return;
        }
        int sig = level.hasNeighborSignal(pos) ? 1 : 0;
        if (be.lastRedstoneSignal < 0) {
            boolean prevStepUp = be.cachedStepUp;
            be.lastRedstoneSignal = sig;
            be.refreshCachedModelData(be.isStepUp());
            if (be.cachedStepUp != prevStepUp) {
                EnergyNetSC.instance().invalidate(level);
                be.markDirtyAndSync();
            }
        } else if (be.lastRedstoneSignal != sig) {
            be.onRedstoneChanged();
        }
        be.lastEuIn = be.tickInAcc;
        be.lastEuOut = be.tickOutAcc;
        be.smoothEuIn = (be.smoothEuIn * 3L + be.tickInAcc) / 4L;
        be.smoothEuOut = (be.smoothEuOut * 3L + be.tickOutAcc) / 4L;
        if (be.tickInAcc == 0L && be.smoothEuIn < 2L) be.smoothEuIn = 0L;
        if (be.tickOutAcc == 0L && be.smoothEuOut < 2L) be.smoothEuOut = 0L;
        be.tickInAcc = 0L;
        be.tickOutAcc = 0L;
        for (int i = 0; i < 6; i++) {
            be.sideLastIn[i] = be.sideTickInAcc[i];
            be.sideTickInAcc[i] = 0L;
        }
    }

    /** Formats a neighbor descriptor for the GUI 3D face hover tooltip: "BlockName|VoltageHint". */
    public String describeNeighbor(Direction dir) {
        if (level == null) {
            return "Не подключено|0";
        }
        BlockPos np = worldPosition.relative(dir);
        BlockState ns = level.getBlockState(np);
        if (ns.isAir()) {
            return "Не подключено|0";
        }
        BlockEntity nbe = level.getBlockEntity(np);
        IEnergyHandlerSC eu = nbe instanceof IEnergyHandlerSC h
                ? h
                : level.getCapability(SCCapabilities.EU_BLOCK, np, dir.getOpposite());
        String name = ns.getBlock().getName().getString();
        if (eu == null) {
            return name + "|0";
        }
        int v = eu.outputTier() != null ? eu.outputTier().getVoltage()
                : (eu.inputTier() != null ? eu.inputTier().getVoltage() : 0);
        if (nbe instanceof BlockEntityCableSC cable) {
            v = cable.getCableType().tier.getVoltage();
        }
        return name + "|" + v;
    }

    // -------------------------------------------------------------------------
    // EnergyNet overrides
    // -------------------------------------------------------------------------

    @Override
    public void applyPlacedFromItem(ItemStack stack) {
        restoredStepUp = false;
        super.applyPlacedFromItem(stack);
        this.powerOn = false;
        markDirtyAndSync();
    }

    @Override
    protected long baseEnergyBuffer() {
        return (long) getHighTier().getVoltage() * 8L;
    }

    @Override
    public Tier inputTier() {
        return isStepUp() ? getLowTier() : getHighTier();
    }

    @Override
    public Tier outputTier() {
        return isStepUp() ? getHighTier() : getLowTier();
    }

    @Override
    protected int packetsPerTick() {
        return effectiveAmps();
    }

    @Override
    public boolean canConnectEnergy(@Nullable Direction side) {
        if (side == null) {
            return true;
        }
        return getSideRole(side) != ROLE_OFF;
    }

    @Override
    public boolean isEnergySink(@Nullable Direction side) {
        if (side == null) {
            return true;
        }
        int role = getSideRole(side);
        if (role == ROLE_OFF) {
            return false;
        }
        return isStepUp() ? role == ROLE_LOW : role == ROLE_HIGH;
    }

    @Override
    public boolean isEnergySource(@Nullable Direction side) {
        if (side == null) {
            return true;
        }
        int role = getSideRole(side);
        if (role == ROLE_OFF) {
            return false;
        }
        return isStepUp() ? role == ROLE_HIGH : role == ROLE_LOW;
    }

    public boolean tripBreakerOnOvervoltage(Tier packetTier) {
        if (!breakerEnabled || packetTier == null) {
            return false;
        }
        this.powerOn = false;
        this.breakerTripped = true;
        this.trippedTierOrd = packetTier.ordinal();
        if (level instanceof ServerLevel sl) {
            EnergyNetSC.instance().invalidate(sl);
        }
        markDirtyAndSync();
        return true;
    }

    @Override
    public long receiveEnergy(
            @Nullable Direction from, int voltage, long amount, boolean simulate
    ) {
        if (!isEffectivePowerOn()) {
            return 0L;
        }
        if (amount <= 0L || voltage <= 0 || !canConnectEnergy(from) || !isEnergySink(from)) {
            return 0L;
        }
        Tier packetTier = Tier.ofCapacity(voltage);
        if (packetTier == null) {
            return 0L;
        }
        // Circuit breaker protection: trip power OFF instead of exploding on overvoltage!
        if (!acceptsAnyVoltage() && inputTier().excessTiersOf(packetTier) > 0 && breakerEnabled) {
            if (!simulate) {
                tripBreakerOnOvervoltage(packetTier);
            }
            return 0L;
        }

        long accepted = super.receiveEnergy(from, voltage, amount, simulate);
        if (!simulate && accepted > 0L) {
            tickInAcc += accepted;
            if (from != null) {
                sideTickInAcc[from.ordinal()] += accepted;
            }
        }
        return accepted;
    }

    @Override
    public long extractEnergy(long maxAmount, boolean simulate) {
        long extracted = super.extractEnergy(maxAmount, simulate);
        if (!simulate && extracted > 0L) {
            tickOutAcc += extracted;
        }
        return extracted;
    }

    private void invalidateGridAndVisuals() {
        if (level != null && !level.isClientSide) {
            refreshCachedModelData(isStepUp());
        } else {
            cachedSideRolesMask = packSideRolesMask();
            if (getRedstoneMode() != REDSTONE_FLIP_MODE) {
                cachedStepUp = isBaseStepUp();
            }
        }
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
            if (!level.isClientSide) {
                EnergyNetSC.instance().invalidate(level);
            }
        }
        markDirtyAndSync();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    // -------------------------------------------------------------------------
    // ModelData & Persistence
    // -------------------------------------------------------------------------

    @Override
    public ModelData getModelData() {
        return ModelData.builder()
                .with(PROP_SIDE_MASK, cachedSideRolesMask)
                .with(PROP_STEP_UP, cachedStepUp)
                .build();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        cachedSideRolesMask = packSideRolesMask();
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeTransformerTag(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        readTransformerTag(tag);
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        writeTransformerTag(tag);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        readTransformerTag(tag);
        if (level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    private void writeTransformerTag(CompoundTag tag) {
        tag.putBoolean("CustomSides", customSides);
        tag.putInt("SideRolesMask", packSideRolesMask());
        tag.putInt("AmpLimit", ampLimit);
        tag.putBoolean("BreakerOn", breakerEnabled);
        tag.putBoolean("BreakerTripped", breakerTripped);
        tag.putInt("TrippedTier", trippedTierOrd);
        tag.putInt("TrRedstoneMode", this.redstoneMode);
        tag.putBoolean("EffectiveStepUp", cachedStepUp);
    }

    private void readTransformerTag(CompoundTag tag) {
        if (tag.contains("TrRedstoneMode")) {
            this.redstoneMode = Math.clamp(tag.getInt("TrRedstoneMode"), REDSTONE_IGNORE, REDSTONE_FLIP_MODE);
        }
        customSides = tag.getBoolean("CustomSides");
        if (customSides && tag.contains("SideRolesMask")) {
            int mask = tag.getInt("SideRolesMask");
            for (Direction d : Direction.values()) {
                sideRoles[d.ordinal()] = Math.clamp(unpackSideRole(mask, d), ROLE_HIGH, ROLE_OFF);
            }
        } else {
            syncDefaultSides();
        }
        ampLimit = tag.contains("AmpLimit") ? Math.clamp(tag.getInt("AmpLimit"), AMP_1, AMP_MAX) : AMP_4;
        breakerEnabled = !tag.contains("BreakerOn") || tag.getBoolean("BreakerOn");
        breakerTripped = tag.getBoolean("BreakerTripped");
        trippedTierOrd = tag.contains("TrippedTier") ? tag.getInt("TrippedTier") : -1;
        cachedSideRolesMask = packSideRolesMask();
        cachedStepUp = tag.contains("EffectiveStepUp") ? tag.getBoolean("EffectiveStepUp") : isBaseStepUp();
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        super.writeSavedExtra(tag);
        tag.putBoolean("StepUp", isBaseStepUp());
        writeTransformerTag(tag);
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        super.readSavedExtra(tag);
        restoredStepUp = tag.getBoolean("StepUp");
        readTransformerTag(tag);
    }

    public boolean consumeRestoredStepUp() {
        boolean result = restoredStepUp;
        restoredStepUp = false;
        return result;
    }
}
