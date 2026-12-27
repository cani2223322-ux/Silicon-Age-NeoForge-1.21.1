package com.sc.blockentity;

import com.sc.block.BlockGeneratorSC;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.EnergyNetSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent1;
import com.sc.item.ItemToolSC;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;
import com.sc.material.SimpleComponentId;
import java.util.function.Predicate;
import java.util.function.ToLongBiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockEntityGeneratorSC extends BlockEntityEnergyBase {
    public static volatile Predicate<BlockEntityGeneratorSC> multiblockValidator = g -> true;
    public static volatile ToLongBiFunction<ServerLevel, BlockEntityGeneratorSC>
            singularReactorTicker = null;
    public static volatile ToLongBiFunction<ServerLevel, BlockEntityGeneratorSC>
            tokamakXvTicker = null;
    public static volatile java.util.function.Consumer<BlockEntityGeneratorSC>
            tokamakXvManualStopper = null;
    public static volatile java.util.function.BiConsumer<BlockEntityGeneratorSC, Integer>
            singularActionHandler = null;
    public static volatile java.util.function.BiConsumer<BlockEntityGeneratorSC, Boolean>
            clientMultiblockHook = (g, r) -> {};

    public static void setClientMultiblockHook(
            java.util.function.BiConsumer<BlockEntityGeneratorSC, Boolean> hook
    ) {
        clientMultiblockHook = hook != null ? hook : (g, r) -> {};
    }

    // 1.7.10 Tokamak XV canonical physics constants
    public static final double BIG_D_PER_TICK = 0.5D;
    public static final double BIG_HE_PER_TICK = 3.0D;
    public static final double BIG_H2_PER_TICK = 1.0D;
    public static final int BIG_CELL_MUL = 12;
    public static final int BIG_H2_START = 50;
    public static final int BIG_HE_START = 1000;
    public static final int BIG_BLANKET_WEAR = 2;
    public static final int BIG_ARGON_STOP = 1000;
    public static final float BIG_NO_H2_OUTPUT = 0.7F;
    public static final float BIG_RADIATION = 12.0F;
    public static final float BURST_RADIATION = 25.0F;
    public static final int BIG_RADIUS = 20;
    public static final int BURST_RADIUS = 24;
    public static final int BURST_TICKS = 1200;
    public static final int PORT_CHARGE_PER_TICK = 131_072;
    public static final float STAB_NO_HE = 5.0F;
    public static final float STAB_BROKEN = 10.0F;
    public static final float STAB_OVERDRIVE = 0.5F;
    public static final float STAB_HOT = 2.0F;
    public static final float STAB_RECOVER = 1.0F;
    public static final float STAB_ARGON = 10.0F;
    public static final int EVENT_NONE = 0, EVENT_SOFT = 1, EVENT_BROKE = 2, EVENT_PORT = 3;
    public static final int LABEL_NONE = 0, LABEL_HE = 1, LABEL_H2 = 2, LABEL_AR = 3,
            LABEL_D = 4, LABEL_STORE = 5, LABEL_FREE = 6, LABEL_OTHER = 7;

    private static final TagKey<Fluid> FUELS = FluidTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "fuels"));
    private static final IFluidHandler.FluidAction EXECUTE = IFluidHandler.FluidAction.EXECUTE;
    private static final IFluidHandler.FluidAction SIMULATE = IFluidHandler.FluidAction.SIMULATE;

    public static final int CELL_BURN_TICKS = 6000;
    public static final int MODULE_LIFE_TICKS = 1_000_000;
    public static final int HEAT_LIMIT = 1000;
    public static final int RAMP_FULL = 1000;
    public static final int RUNNING_HEAT_MARGIN = 50;
    public static final int SHIELDED_HEAT = 100;

    private final GeneratorType generatorType;
    private final FluidTank fuelTankA, fuelTankB, outputTank;
    private long ignitionEu, lastOutputEu;
    private boolean ignited, structureValid = true, coolingDown;
    private int heat, ramp, burnTicks, wearTicks, owedBuckets;
    private int moduleLifeRemaining, tokamakMask;
    private int fuelFractionA, fuelFractionB;
    private Tier creativeTier = Tier.XV;

    // Tokamak XV (7x3x7) canonical state & telemetry
    private float xvStability = 100.0F;
    private int xvEvent, xvBurstTicks;
    private boolean xvHeShort, xvH2Short, xvSvOut, xvPermitted = true;
    private double xvHeDebt, xvH2Debt, xvDDebt, xvBlanketDebt;
    private int xvCoilMask, xvWallMask, xvPortMask, xvCapMissing;
    private int xvPortTanks, xvPortStores, xvWeakStores, xvDataPorts;
    private long xvCapTop, xvCapBottom;
    private final int[] xvPortFluid = new int[4];
    private final int[] xvPortCap = new int[4];
    private final int[] xvPortLabels = new int[3];
    private final String[] xvPortMem = new String[24];
    private long xvStoresHave, xvStoresMax;
    private final byte[] xvStabHist = new byte[60];
    private int xvStabHead;

    // Singular Reactor SV (7x5x7) canonical state & telemetry
    private final SingularReactorStateSC singularState = new SingularReactorStateSC();

    {
        java.util.Arrays.fill(xvStabHist, (byte) -1);
    }

    private final ItemStackHandler inventory = new ItemStackHandler(3) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (slot == 2) return stack.getCapability(SCCapabilities.EU_ITEM) != null;
            return switch (generatorType.kind()) {
                case SOLID -> slot == 0 && burnTime(stack) > 0;
                case WIND -> slot == 0 && ItemToolSC.typeOf(stack) == SCToolType.WIND_ROTOR;
                case RTG -> ItemToolSC.typeOf(stack) == SCToolType.ISOTOPE_CAPSULE;
                case FUSION -> component(stack, slot == 0
                        ? SimpleComponentId.DEUTERIUM_CELL : SimpleComponentId.LI_BLANKET_MODULE);
                case EXO -> slot == 0 && component(stack, SimpleComponentId.LIQUID_HE_CELL);
                case SINGULAR -> slot == 0 && component(stack, SimpleComponentId.MATTER_CAPSULE);
                default -> false;
            };
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final IFluidHandler automation = new IFluidHandler() {
        private FluidTank tank(int index) {
            return switch (index) {
                case 0 -> fuelTankA;
                case 1 -> fuelTankB;
                case 2 -> outputTank;
                default -> throw new IndexOutOfBoundsException(index);
            };
        }

        @Override public int getTanks() { return 3; }
        @Override public FluidStack getFluidInTank(int i) {
            return (i < 0 || i >= 3) ? FluidStack.EMPTY : tank(i).getFluid().copy();
        }
        @Override public int getTankCapacity(int i) {
            return (i < 0 || i >= 3) ? 0 : tank(i).getCapacity();
        }
        @Override public boolean isFluidValid(int i, FluidStack s) {
            return i >= 0 && i < 2 && tank(i).isFluidValid(s);
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (resource.isEmpty()) return 0;
            if (same(fuelTankA, resource)) return fuelTankA.fill(resource, action);
            if (same(fuelTankB, resource)) return fuelTankB.fill(resource, action);
            int accepted = fuelTankA.fill(resource, action);
            return accepted > 0 ? accepted : fuelTankB.fill(resource, action);
        }

        @Override public FluidStack drain(FluidStack s, FluidAction a) {
            return outputTank.drain(s, a);
        }

        @Override public FluidStack drain(int amount, FluidAction a) {
            return outputTank.drain(amount, a);
        }
    };

    public BlockEntityGeneratorSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, resolve(state).tier(), 4);
        generatorType = resolve(state);
        fuelTankA = tank(s -> validFuel(s, false));
        fuelTankB = tank(s -> validFuel(s, true));
        outputTank = tank(s -> s.getFluid() == Fluids.WATER || matches(s, "singular_matter"));
    }

    private static GeneratorType resolve(BlockState state) {
        return state.getBlock() instanceof BlockGeneratorSC b
                ? b.getGeneratorType() : GeneratorType.COMBUSTION;
    }

    private FluidTank tank(Predicate<FluidStack> validator) {
        return new FluidTank(getTankCapacity(), validator) {
            @Override protected void onContentsChanged() { setChanged(); }
        };
    }

    public GeneratorType getGeneratorType() { return generatorType; }
    public ItemStackHandler getItemInventory() { return inventory; }
    public FluidTank getFuelTankA() { return fuelTankA; }
    public FluidTank getFuelTankB() { return fuelTankB; }
    public FluidTank getOutputTank() { return outputTank; }
    public IFluidHandler getAutomationFluidHandler() { return automation; }
    public long getIgnitionEu() { return ignitionEu; }
    public boolean isIgnited() { return ignited; }
    public int getHeat() { return heat; }
    public int getRamp() { return ramp; }
    public long getLastOutputEu() { return lastOutputEu; }
    public boolean isStructureValid() { return structureValid; }
    public Tier getCreativeTier() { return creativeTier; }
    public int getCellBurnRemaining() { return burnTicks; }
    public int getModuleLifeRemaining() { return moduleLifeRemaining; }
    public boolean isCoolingDown() { return coolingDown; }
    public int getTokamakMask() { return tokamakMask; }
    public void setTokamakMask(int mask) {
        int clamped = mask & 0xFF;
        if (tokamakMask != clamped) {
            tokamakMask = clamped;
            markDirtyAndSync();
        }
    }

    // ---- Tokamak XV canonical accessors & mutators ----
    public float getXvStability() { return xvStability; }
    public void setXvStability(float v) { xvStability = Math.clamp(v, 0.0F, 100.0F); }
    public int getXvEvent() { return xvEvent; }
    public void setXvEvent(int ev) { xvEvent = Math.clamp(ev, EVENT_NONE, EVENT_PORT); }
    public int getXvBurstTicks() { return xvBurstTicks; }
    public void setXvBurstTicks(int ticks) { xvBurstTicks = Math.max(0, ticks); }
    public boolean isXvHeShort() { return xvHeShort; }
    public void setXvHeShort(boolean v) { xvHeShort = v; }
    public boolean isXvH2Short() { return xvH2Short; }
    public void setXvH2Short(boolean v) { xvH2Short = v; }
    public boolean isXvSvOut() { return xvSvOut; }
    public void setXvSvOut(boolean v) { xvSvOut = v; }
    public boolean isXvPermitted() { return xvPermitted; }
    public void setXvPermitted(boolean v) { xvPermitted = v; }
    public int getXvCoilMask() { return xvCoilMask; }
    public int getXvWallMask() { return xvWallMask; }
    public int getXvPortMask() { return xvPortMask; }
    public long getXvCapTop() { return xvCapTop; }
    public long getXvCapBottom() { return xvCapBottom; }
    public int getXvCapMissing() { return xvCapMissing; }
    public int getXvPortTanks() { return xvPortTanks; }
    public int getXvPortStores() { return xvPortStores; }
    public int getXvWeakStores() { return xvWeakStores; }
    public int getXvDataPorts() { return xvDataPorts; }
    public int getXvPortFluid(int idx) { return idx >= 0 && idx < 4 ? xvPortFluid[idx] : 0; }
    public int getXvPortCap(int idx) { return idx >= 0 && idx < 4 ? xvPortCap[idx] : 0; }
    public int getXvPortLabelWord(int idx) { return idx >= 0 && idx < 3 ? xvPortLabels[idx] : 0; }
    public long getXvStoresHave() { return xvStoresHave; }
    public long getXvStoresMax() { return xvStoresMax; }
    public String[] getXvPortMem() { return xvPortMem; }
    public double getXvHeDebt() { return xvHeDebt; }
    public void setXvHeDebt(double v) { xvHeDebt = v; }
    public double getXvH2Debt() { return xvH2Debt; }
    public void setXvH2Debt(double v) { xvH2Debt = v; }
    public double getXvDDebt() { return xvDDebt; }
    public void setXvDDebt(double v) { xvDDebt = v; }
    public double getXvBlanketDebt() { return xvBlanketDebt; }
    public void setXvBlanketDebt(double v) { xvBlanketDebt = v; }
    public void setHeatInternal(int v) { heat = Math.clamp(v, 0, HEAT_LIMIT); }
    public void setRampInternal(int v) { ramp = Math.clamp(v, 0, RAMP_FULL); }
    public void setBurnTicksInternal(int v) { burnTicks = Math.max(0, v); }
    public void setModuleLifeInternal(int v) { moduleLifeRemaining = Math.clamp(v, 0, MODULE_LIFE_TICKS); }
    public void setIgnitionEuInternal(long v) { ignitionEu = Math.clamp(v, 0L, generatorType.ignitionThreshold()); }
    public void addOwedBucketInternal() { returnRemainder(new ItemStack(Items.BUCKET)); }

    public void updateXvScan(
            int coilMask, int wallMask, int portMask, long capTop, long capBottom, int capMissing,
            int portTanks, int portStores, int weakStores, int dataPorts, boolean permitted, boolean svOut,
            int[] portFluid, int[] portCap, int[] portLabels, long storesHave, long storesMax
    ) {
        this.xvCoilMask = coilMask & 0xFFFFFF;
        this.xvWallMask = wallMask & 0xFFFFFF;
        this.xvPortMask = portMask & 0xFFFFFF;
        this.xvCapTop = capTop;
        this.xvCapBottom = capBottom;
        this.xvCapMissing = capMissing;
        this.xvPortTanks = portTanks;
        this.xvPortStores = portStores;
        this.xvWeakStores = weakStores;
        this.xvDataPorts = dataPorts;
        this.xvPermitted = permitted;
        this.xvSvOut = svOut;
        System.arraycopy(portFluid, 0, this.xvPortFluid, 0, 4);
        System.arraycopy(portCap, 0, this.xvPortCap, 0, 4);
        System.arraycopy(portLabels, 0, this.xvPortLabels, 0, 3);
        this.xvStoresHave = storesHave;
        this.xvStoresMax = storesMax;
    }

    public void recordXvStabilitySample() {
        xvStabHead = (xvStabHead + 1) % 60;
        xvStabHist[xvStabHead] = ignited ? (byte) Math.clamp(Math.round(xvStability), 0, 100) : (byte) -1;
    }

    /** Packs 60-second ring buffer (index 0 = newest, 59 = oldest) into 8 longs (8 bytes each). */
    public long getXvStabHistoryWord(int wordIndex) {
        long w = 0L;
        int base = wordIndex * 8;
        for (int i = 0; i < 8; i++) {
            int ago = base + i;
            int val = 0xFF;
            if (ago < 60) {
                int pos = (xvStabHead - ago + 60) % 60;
                val = xvStabHist[pos] & 0xFF;
            }
            w |= ((long) val) << (i * 8);
        }
        return w;
    }

    public long getEffectiveIgnitionThreshold() {
        if (generatorType == GeneratorType.TOKAMAK_XV && xvPortFluid[1] >= BIG_H2_START) {
            return generatorType.ignitionThreshold() / 2L;
        }
        return generatorType.ignitionThreshold();
    }

    public void triggerXvSoftStopOrAllow() {
        if (generatorType != GeneratorType.TOKAMAK_XV) return;
        if (ignited) {
            if (tokamakXvManualStopper != null) {
                tokamakXvManualStopper.accept(this);
            } else {
                xvEvent = EVENT_SOFT;
                setIgnition(false);
            }
        } else if (xvEvent != EVENT_NONE) {
            xvEvent = EVENT_NONE;
            xvStability = 100.0F;
            markDirtyAndSync();
        }
    }

    public SingularReactorStateSC getSingularState() { return singularState; }

    public void handleSingularAction(int action) {
        if (generatorType != GeneratorType.SINGULAR_REACTOR) return;
        if (singularActionHandler != null) {
            singularActionHandler.accept(this, action);
        }
    }

    public void setIgnitedDirectFromHook(boolean value) {
        this.ignited = value;
        invalidateNetwork();
    }

    public void triggerDataPortStop() {
        if (generatorType == GeneratorType.TOKAMAK_XV) {
            xvEvent = EVENT_PORT;
            setIgnition(false);
            return;
        }
        if (generatorType == GeneratorType.SINGULAR_REACTOR) {
            handleSingularAction(1);
            return;
        }
        setIgnitedForTest(false);
    }

    public void shutDownXv(int eventCode) {
        xvEvent = eventCode;
        ignited = false;
        ignitionEu = 0L;
        ramp = 0;
        xvHeShort = false;
        xvH2Short = false;
        invalidateNetwork();
    }

    public void igniteXvFromHook() {
        ignitionEu = 0L;
        ignited = true;
        xvEvent = EVENT_NONE;
        xvStability = 100.0F;
        xvHeShort = false;
        xvH2Short = false;
        ramp = RAMP_FULL / 10;
        invalidateNetwork();
    }
    public boolean hasRadShielding() { return upgradeCount(UpgradeType.RAD_SHIELDING) > 0; }
    public int runningHeat(int base) {
        return Math.min(HEAT_LIMIT - RUNNING_HEAT_MARGIN,
                base + 100 * upgradeCount(UpgradeType.OVERDRIVE) + (hasRadShielding() ? SHIELDED_HEAT : 0));
    }

    public int getTankCapacity() {
        return 4_000 + 8_000 * Math.min(4, upgradeCount(UpgradeType.TANK_EXTENSION));
    }

    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        if (generatorType == null || generatorType == GeneratorType.CREATIVE) {
            return false;
        }
        return switch (type) {
            case ENERGY_STORAGE -> true;
            case TRANSFORMER -> generatorType != null && generatorType.tier().ordinal() < Tier.SV.ordinal();
            case TANK_EXTENSION -> generatorType != null && (generatorType.kind() == GeneratorType.Kind.FLUID_FUEL
                    || generatorType.kind() == GeneratorType.Kind.DUAL_FLUID
                    || generatorType.kind() == GeneratorType.Kind.EXO
                    || generatorType.kind() == GeneratorType.Kind.SINGULAR);
            case OVERDRIVE, ECONOMIZER -> generatorType != null
                    && (generatorType.burnsFuel() || generatorType.kind() == GeneratorType.Kind.FUSION);
            case RAD_SHIELDING -> generatorType != null && (generatorType.kind() == GeneratorType.Kind.RTG
                    || generatorType.kind() == GeneratorType.Kind.FUSION
                    || generatorType.kind() == GeneratorType.Kind.EXO
                    || generatorType.kind() == GeneratorType.Kind.SINGULAR);
            default -> false;
        };
    }

    private void resizeTanks() {
        int capacity = getTankCapacity();
        fuelTankA.setCapacity(capacity);
        fuelTankB.setCapacity(capacity);
        outputTank.setCapacity(capacity);
    }

    @Override protected void onUpgradesChanged() {
        resizeTanks();
        super.onUpgradesChanged();
    }

    private void invalidateTokamakRingCapabilities() {
        if (level == null || generatorType != GeneratorType.TOKAMAK) return;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos cp = worldPosition.offset(dx, 0, dz);
                if (!level.hasChunkAt(cp)) continue;
                BlockState cs = level.getBlockState(cp);
                if (cs.getBlock() instanceof com.sc.block.BlockReactorPartSC p
                        && p.getPartKind() == com.sc.block.BlockReactorPartSC.PartKind.TOKAMAK_COIL) {
                    level.invalidateCapabilities(cp);
                    if (!level.isClientSide) {
                        level.updateNeighborsAt(cp, cs.getBlock());
                    }
                }
            }
        }
    }

    @Override
    @Nullable
    public Tier strongestAdjacentLineTier() {
        Tier best = super.strongestAdjacentLineTier();
        if (level == null || generatorType != GeneratorType.TOKAMAK || !structureValid) {
            return best;
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                BlockPos cp = worldPosition.offset(dx, 0, dz);
                if (!level.hasChunkAt(cp)) continue;
                Tier t = EnergyNetSC.instance().strongestAdjacentLineTier(level, cp);
                if (t != null && (best == null || t.ordinal() > best.ordinal())) {
                    best = t;
                }
            }
        }
        return best;
    }

    private void invalidateNetwork() {
        if (level instanceof ServerLevel server) {
            level.invalidateCapabilities(worldPosition);
            invalidateTokamakRingCapabilities();
            EnergyNetSC.instance().invalidate(server);
        }
        markDirtyAndSync();
    }

    public void cycleCreativeTier() {
        if (generatorType != GeneratorType.CREATIVE) return;
        creativeTier = Tier.byOrdinal((creativeTier.ordinal() + 1) % Tier.values().length);
        invalidateNetwork();
    }

    public void setCreativeTier(Tier tier) {
        if (generatorType != GeneratorType.CREATIVE || tier == null) return;
        creativeTier = tier;
        invalidateNetwork();
    }

    public boolean clearTank(int idx) {
        FluidTank tank = switch (idx) {
            case 0 -> fuelTankA;
            case 1 -> fuelTankB;
            case 2 -> outputTank;
            default -> null;
        };
        if (tank == null || tank.isEmpty()) return false;
        tank.setFluid(FluidStack.EMPTY);
        markDirtyAndSync();
        return true;
    }

    @Override public Tier outputTier() {
        if (generatorType == GeneratorType.CREATIVE) return creativeTier;
        if (generatorType == GeneratorType.TOKAMAK_XV && xvSvOut) return Tier.SV;
        return super.outputTier();
    }

    @Override public boolean isEnergySink(@Nullable Direction side) {
        if (generatorType == GeneratorType.TOKAMAK_XV
                || generatorType == GeneratorType.SINGULAR_REACTOR) {
            return false;
        }
        return generatorType.needsIgnition() && !ignited;
    }

    @Override public boolean isEnergySource(@Nullable Direction side) {
        if (generatorType == GeneratorType.TOKAMAK_XV
                || generatorType == GeneratorType.SINGULAR_REACTOR) {
            return ignited;
        }
        return !isEnergySink(side);
    }

    @Override public long demandedEnergy() {
        return isEffectivePowerOn() && isEnergySink(null)
                ? Math.max(0L, getEffectiveIgnitionThreshold() - ignitionEu) : 0L;
    }

    public void setIgnitedForTest(boolean value) {
        if (value && generatorType.kind() == GeneratorType.Kind.FUSION && moduleLifeRemaining <= 0) {
            moduleLifeRemaining = MODULE_LIFE_TICKS;
        }
        if (generatorType == GeneratorType.SINGULAR_REACTOR) {
            if (value) {
                singularState.phase = SingularReactorStateSC.PHASE_RUN;
                singularState.mass = SingularReactorStateSC.START_MASS;
                singularState.containment = 100.0F;
                singularState.event = SingularReactorStateSC.EVENT_NONE;
                singularState.heShort = false;
                singularState.dShort = false;
            } else {
                singularState.phase = SingularReactorStateSC.PHASE_IDLE;
                singularState.mass = 0.0D;
                singularState.phaseTicks = 0;
            }
        }
        setIgnition(value);
    }

    private void setIgnition(boolean value) {
        ignited = value;
        ignitionEu = value ? generatorType.ignitionThreshold() : 0L;
        ramp = value && generatorType.kind() == GeneratorType.Kind.FUSION ? RAMP_FULL / 10 : 0;
        invalidateNetwork();
    }

    private boolean tryIgniteFusion() {
        if (ignited || generatorType.kind() != GeneratorType.Kind.FUSION) return ignited;
        if (coolingDown && heat > 0) return false;
        coolingDown = false;
        if (generatorType.isMultiblockReactor() && !structureValid) return false;
        if (ignitionEu < generatorType.ignitionThreshold()) return false;
        boolean hasOldBlanket = moduleLifeRemaining > 0;
        if (!hasOldBlanket && !component(inventory.getStackInSlot(1), SimpleComponentId.LI_BLANKET_MODULE)) {
            return false;
        }
        if (burnTicks <= 0 && !component(inventory.getStackInSlot(0), SimpleComponentId.DEUTERIUM_CELL)) {
            return false;
        }
        if (!hasOldBlanket) {
            inventory.extractItem(1, 1, false);
            moduleLifeRemaining = MODULE_LIFE_TICKS;
        }
        ignitionEu = 0L;
        ignited = true;
        ramp = RAMP_FULL / 10;
        invalidateNetwork();
        return true;
    }

    @Override
    public long receiveEnergy(@Nullable Direction from, int voltage, long amount, boolean simulate) {
        if (amount <= 0 || voltage <= 0 || !isEnergySink(from)
                || !isEffectivePowerOn() || !canConnectEnergy(from)) return 0L;
        Tier incoming = Tier.ofCapacity(voltage);
        if (incoming == null) return 0L;
        if (!acceptsAnyVoltage() && inputTier().excessTiersOf(incoming) > 0)
            return super.receiveEnergy(from, voltage, amount, simulate);
        long accepted = Math.min(amount, demandedEnergy());
        if (!simulate && accepted > 0) {
            ignitionEu += accepted;
            if (ignitionEu >= generatorType.ignitionThreshold()) {
                if (generatorType.kind() == GeneratorType.Kind.FUSION) {
                    tryIgniteFusion();
                } else {
                    setIgnition(true);
                }
            } else {
                setChanged();
            }
        }
        return accepted;
    }

    private static boolean component(ItemStack stack, SimpleComponentId id) {
        return stack.is(SCContent1.component(id).get());
    }

    private static boolean same(FluidTank tank, FluidStack stack) {
        return !tank.isEmpty() && FluidStack.isSameFluidSameComponents(tank.getFluid(), stack);
    }

    private static boolean matches(FluidStack stack, @Nullable String id) {
        return !stack.isEmpty() && id != null
                && BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath().equals(id);
    }

    private boolean validFuel(FluidStack stack, boolean second) {
        if (stack.isEmpty()) return false;
        if (generatorType.kind() == GeneratorType.Kind.DUAL_FLUID)
            return matches(stack, generatorType.fuelFluidId())
                    || matches(stack, generatorType.fuel2FluidId());
        if (second) return false;
        if (generatorType == GeneratorType.GEOTHERMAL) return stack.getFluid() == Fluids.LAVA;
        if (generatorType.kind() == GeneratorType.Kind.SINGULAR)
            return matches(stack, "liquid_helium");
        if (generatorType != GeneratorType.COMBUSTION)
            return matches(stack, generatorType.fuelFluidId());
        String path = BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath();
        return stack.is(FUELS) || path.equals("crude_oil") || path.contains("diesel")
                || path.contains("fuel") || path.contains("ethanol");
    }

    private int fuelPercent() {
        return Math.max(1, 100 + 25 * upgradeCount(UpgradeType.OVERDRIVE)
                - 15 * upgradeCount(UpgradeType.ECONOMIZER));
    }

    public int getFuelPercent() {
        return fuelPercent();
    }

    public long getRatedOutputEu() {
        if (generatorType == GeneratorType.CREATIVE) {
            return creativeTier.getVoltage();
        }
        return (long) generatorType.euPerTick()
                * (100 + 25 * upgradeCount(UpgradeType.OVERDRIVE)) / 100;
    }

    @Override
    protected int packetsPerTick() {
        if (generatorType == null) return 1;
        long rated = getRatedOutputEu();
        long v = Math.max(1L, outputTier().getVoltage());
        return (int) Math.max(1L, (rated + v - 1L) / v);
    }

    public static int combustionEuPerMb(FluidStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        String path = BuiltInRegistries.FLUID.getKey(stack.getFluid()).getPath();
        if (path.contains("diesel")) {
            return 16;
        }
        if (path.contains("ethanol")) {
            return 12;
        }
        if (path.equals("crude_oil")) {
            return 8;
        }
        if (stack.is(FUELS) || path.contains("fuel")) {
            return 16;
        }
        return 0;
    }

    private boolean consumeCombustionFuel() {
        FluidStack stack = fuelTankA.getFluid();
        int euPerMb = combustionEuPerMb(stack);
        if (euPerMb <= 0 || fuelTankA.isEmpty()) {
            return false;
        }
        // Base hundredths of mB/tick at 100% fuel rate: e.g. diesel 32/16 = 2.00 mB/t -> 200.
        int baseHundredths = Math.max(1, (int) Math.round(generatorType.euPerTick() * 100.0D / euPerMb));
        int raw = (baseHundredths * fuelPercent()) / 100 + fuelFractionA;
        int needMb = raw / 100;
        if (fuelTankA.getFluidAmount() < Math.max(1, needMb)) {
            return false;
        }
        if (needMb > 0) {
            fuelTankA.drain(needMb, EXECUTE);
        }
        fuelFractionA = raw % 100;
        return true;
    }

    private boolean consumeFluids(FluidTank a, int rateA, FluidTank b, int rateB) {
        int p = fuelPercent();
        int rawA = rateA * p + fuelFractionA;
        int rawB = rateB * p + fuelFractionB;
        if (a.isEmpty() || a.getFluidAmount() < rawA / 100
                || (rateB > 0 && (b.isEmpty() || b.getFluidAmount() < rawB / 100))) return false;
        if (rawA >= 100) a.drain(rawA / 100, EXECUTE);
        if (rawB >= 100) b.drain(rawB / 100, EXECUTE);
        fuelFractionA = rawA % 100;
        fuelFractionB = rawB % 100;
        return true;
    }

    private long dualFluid(long rated) {
        FluidTank a = fuelTankA, b = fuelTankB;
        if (!matches(a.getFluid(), generatorType.fuelFluidId())) {
            a = fuelTankB;
            b = fuelTankA;
        }
        if (!matches(a.getFluid(), generatorType.fuelFluidId())
                || !matches(b.getFluid(), generatorType.fuel2FluidId())) return 0;
        FluidStack water = new FluidStack(Fluids.WATER, 2);
        boolean cell = generatorType == GeneratorType.FUEL_CELL;
        if (cell && outputTank.fill(water, SIMULATE) != 2) return 0;
        if (!consumeFluids(a, generatorType.fuelRateMb(), b, generatorType.fuel2RateMb())) return 0;
        if (cell) outputTank.fill(water, EXECUTE);
        return rated;
    }

    private static int burnTime(ItemStack stack) {
        return stack.getBurnTime(net.minecraft.world.item.crafting.RecipeType.SMELTING);
    }

    private long solid(long rated) {
        if (burnTicks <= 0) {
            ItemStack stack = inventory.getStackInSlot(0);
            int time = burnTime(stack);
            if (time <= 0) return 0;
            ItemStack remainder = stack.getCraftingRemainingItem();
            inventory.extractItem(0, 1, false);
            if (!remainder.isEmpty()) returnRemainder(remainder);
            burnTicks = time;
        }
        int raw = fuelFractionA + fuelPercent();
        burnTicks = Math.max(0, burnTicks - raw / 100);
        fuelFractionA = raw % 100;
        return rated;
    }

    private void returnRemainder(ItemStack stack) {
        if (inventory.getStackInSlot(0).isEmpty()) inventory.setStackInSlot(0, stack);
        else if (stack.is(Items.BUCKET)) owedBuckets += stack.getCount();
        else if (level instanceof ServerLevel server)
            Containers.dropItemStack(server, worldPosition.getX() + .5,
                    worldPosition.getY() + 1, worldPosition.getZ() + .5, stack);
    }

    private void wear(int slot) {
        ItemStack stack = inventory.getStackInSlot(slot);
        if (stack.getDamageValue() + 1 >= stack.getMaxDamage())
            inventory.setStackInSlot(slot, ItemStack.EMPTY);
        else stack.setDamageValue(stack.getDamageValue() + 1);
    }

    private long environmental(ServerLevel server, BlockPos pos, long rated) {
        boolean wet = server.isRaining() || server.isThundering();
        if (generatorType.kind() == GeneratorType.Kind.PASSIVE)
            return server.canSeeSky(pos.above())
                    ? rated / (server.isDay() ? 1 : 2) / (wet ? 2 : 1) : 0;
        if (generatorType.kind() == GeneratorType.Kind.WIND) {
            if (ItemToolSC.typeOf(inventory.getStackInSlot(0)) != SCToolType.WIND_ROTOR
                    || !server.canSeeSky(pos.above())) return 0;
            int open = 0;
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (server.isEmptyBlock(pos.relative(d))) open++;
            long eu = rated * Math.clamp(pos.getY() - 64, 0, 136) * open
                    * (wet ? 120 : 100) / (136 * 4 * 100);
            if (eu > 0 && ++wearTicks >= 20) {
                wearTicks = 0;
                wear(0);
            }
            return Math.min(rated, eu);
        }
        int hot = 0, cold = 0, water = 0;
        for (Direction d : Direction.values()) {
            BlockPos p = pos.relative(d);
            BlockState s = server.getBlockState(p);
            var f = s.getFluidState();
            if (d.getAxis().isHorizontal() && f.is(FluidTags.WATER)
                    && (f.getType() == Fluids.FLOWING_WATER
                    || f.getFlow(server, p).lengthSqr() > 0
                    || server.getFluidState(p.below()).is(FluidTags.WATER))) water++;
            if (s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)
                    || s.is(Blocks.FIRE) || s.is(Blocks.SOUL_FIRE)) hot++;
            if (s.is(Blocks.WATER) || s.is(Blocks.ICE) || s.is(Blocks.PACKED_ICE)
                    || s.is(Blocks.BLUE_ICE) || s.is(Blocks.SNOW_BLOCK)) cold++;
        }
        return generatorType.kind() == GeneratorType.Kind.WATER
                ? Math.min(16, water * 4) : Math.min(384, Math.min(hot, cold) * 128);
    }

    private long rtg() {
        int count = 0;
        for (int i = 0; i < 2; i++)
            if (ItemToolSC.typeOf(inventory.getStackInSlot(i)) == SCToolType.ISOTOPE_CAPSULE)
                count++;
        if (count > 0 && ++wearTicks >= 20) {
            wearTicks = 0;
            for (int i = 0; i < 2; i++)
                if (ItemToolSC.typeOf(inventory.getStackInSlot(i)) == SCToolType.ISOTOPE_CAPSULE)
                    wear(i);
        }
        return count * 32L;
    }

    private long reactor(ServerLevel server, long rated) {
        ItemStack fuel = inventory.getStackInSlot(0);
        if (generatorType.kind() == GeneratorType.Kind.EXO) {
            if (!ignited || !structureValid) {
                heat = Math.max(0, heat - 5);
                return 0;
            }
            if (fuelTankA.getFluidAmount() < 2
                    && component(fuel, SimpleComponentId.LIQUID_HE_CELL)) {
                FluidStack helium = new FluidStack(SCFluids.source(SCFluidId.LIQUID_HELIUM).get(), 1000);
                if (fuelTankA.fill(helium, SIMULATE) == 1000) {
                    inventory.extractItem(0, 1, false);
                    fuelTankA.fill(helium, EXECUTE);
                }
            }
            if (!matches(fuelTankA.getFluid(), "liquid_helium")
                    || !consumeFluids(fuelTankA, 1, fuelTankB, 0)) {
                heat = Math.min(HEAT_LIMIT, heat + 1);
                if (heat == HEAT_LIMIT) setIgnition(false);
                return 0;
            }
            heat = Math.max(0, heat - 2);
            return energyStored < getMaxEnergyStored() ? rated : 0;
        }
        boolean singular = generatorType.kind() == GeneratorType.Kind.SINGULAR;
        if (singular) {
            if (!ignited || !structureValid) return 0;
            var ticker = singularReactorTicker;
            if (ticker != null) return Math.max(0, ticker.applyAsLong(server, this));
            if (!matches(fuelTankA.getFluid(), "liquid_helium")
                    || fuelTankA.getFluidAmount() < 2) return 0;
            if (burnTicks <= 0) {
                if (!component(fuel, SimpleComponentId.MATTER_CAPSULE)) return 0;
                inventory.extractItem(0, 1, false);
                burnTicks = 1200;
            }
            burnTicks--;
            fuelTankA.drain(2, EXECUTE);
            return rated;
        }

        // FUSION (Fusion Reactor EV, Tokamak QV, Tokamak XV) — 1.7.10 canon
        if (generatorType == GeneratorType.TOKAMAK_XV && tokamakXvTicker != null) {
            return Math.max(0L, tokamakXvTicker.applyAsLong(server, this));
        }
        if (!ignited) {
            heat = Math.max(0, heat - 5);
            if (coolingDown && heat > 0) return 0;
            coolingDown = false;
            if (!tryIgniteFusion()) return 0;
        }
        if (generatorType.isMultiblockReactor() && !structureValid) {
            heat = Math.max(0, heat - 2);
            return 0;
        }
        if (moduleLifeRemaining <= 0) {
            if (component(inventory.getStackInSlot(1), SimpleComponentId.LI_BLANKET_MODULE)) {
                inventory.extractItem(1, 1, false);
                moduleLifeRemaining = MODULE_LIFE_TICKS;
            } else {
                setIgnition(false);
                return 0;
            }
        }
        // Full buffer overheating mechanic (1.7.10 canon: throttles down, heats up, soft shutdown at 1000)
        if (energyStored >= getMaxEnergyStored()) {
            ramp = Math.max(RAMP_FULL / 10, ramp - 3);
            heat = Math.clamp(heat + (ramp > RAMP_FULL * 3 / 10 ? 1 : -1), 0, HEAT_LIMIT);
            if (heat >= HEAT_LIMIT) {
                coolingDown = true;
                setIgnition(false);
            }
            return 0;
        }
        if (burnTicks <= 0) {
            if (!component(fuel, SimpleComponentId.DEUTERIUM_CELL)) {
                heat = Math.max(0, heat - 2);
                ramp = Math.max(0, ramp - 2);
                return 0;
            }
            inventory.extractItem(0, 1, false);
            burnTicks = CELL_BURN_TICKS;
            returnRemainder(new ItemStack(Items.BUCKET));
        }
        int rawFuel = fuelFractionA + fuelPercent();
        burnTicks = Math.max(0, burnTicks - rawFuel / 100);
        fuelFractionA = rawFuel % 100;
        moduleLifeRemaining = Math.max(0, moduleLifeRemaining - 1);
        ramp = Math.min(RAMP_FULL, ramp + 1);
        int targetHeat = runningHeat(600) * ramp / RAMP_FULL;
        if (heat < targetHeat) heat = Math.min(targetHeat, heat + 2);
        else if (heat > targetHeat) heat = Math.max(targetHeat, heat - 1);
        return Math.max(1L, rated * ramp / RAMP_FULL);
    }

    private void chargeBattery() {
        if (energyStored <= 0 || !isEnergySource(null)) return;
        ItemStack battery = inventory.getStackInSlot(2);
        if (battery.isEmpty()) return;
        var cap = battery.getCapability(SCCapabilities.EU_ITEM);
        if (cap == null) return;
        long amount = Math.min(energyStored, outputTier().getVoltage());
        long accepted = cap.charge(battery, amount, outputTier(), false);
        consumeEnergyInternal(Math.clamp(accepted, 0L, amount));
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  BlockEntityGeneratorSC be) {
        if (level instanceof ServerLevel server) be.tick(server, pos, state);
    }

    public void serverTick() {
        if (level instanceof ServerLevel server) tick(server, worldPosition, getBlockState());
    }

    private void tick(ServerLevel server, BlockPos pos, BlockState state) {
        long previous = lastOutputEu;
        int previousHeat = heat;
        boolean previousStructure = structureValid;
        lastOutputEu = 0;
        structureValid = !generatorType.isMultiblockReactor() || multiblockValidator.test(this);
        if (owedBuckets > 0 && inventory.getStackInSlot(0).isEmpty()) {
            int count = Math.min(owedBuckets, Items.BUCKET.getDefaultMaxStackSize());
            inventory.setStackInSlot(0, new ItemStack(Items.BUCKET, count));
            owedBuckets -= count;
        }
        if (generatorType == GeneratorType.SINGULAR_REACTOR && singularReactorTicker != null) {
            lastOutputEu = Math.max(0L, singularReactorTicker.applyAsLong(server, this));
            if (isEffectivePowerOn()) {
                chargeBattery();
            }
        } else if (generatorType == GeneratorType.TOKAMAK_XV && tokamakXvTicker != null) {
            lastOutputEu = Math.max(0L, tokamakXvTicker.applyAsLong(server, this));
            if (isEffectivePowerOn()) {
                chargeBattery();
            }
        } else if (isEffectivePowerOn()) {
            chargeBattery();
            long rated = (long) generatorType.euPerTick()
                    * (100 + 25 * upgradeCount(UpgradeType.OVERDRIVE)) / 100;
            if (generatorType == GeneratorType.CREATIVE) {
                if (energyStored != getMaxEnergyStored()) setEnergyStoredDirect(getMaxEnergyStored());
                lastOutputEu = creativeTier.getVoltage();
            } else if (generatorType.kind() == GeneratorType.Kind.FUSION
                    || generatorType.kind() == GeneratorType.Kind.EXO) {
                long generated = reactor(server, rated);
                lastOutputEu = generated > 0 ? addEnergyInternal(generated) : 0;
            } else if (getMaxEnergyStored() - energyStored >= rated) {
                long generated = switch (generatorType.kind()) {
                    case PASSIVE, WIND, WATER, THERMO -> environmental(server, pos, rated);
                    case SOLID -> solid(rated);
                    case RTG -> rtg();
                    case DUAL_FLUID -> dualFluid(rated);
                    case FLUID_FUEL -> {
                        if (generatorType == GeneratorType.COMBUSTION) {
                            yield validFuel(fuelTankA.getFluid(), false) && consumeCombustionFuel() ? rated : 0;
                        }
                        yield validFuel(fuelTankA.getFluid(), false)
                                && consumeFluids(fuelTankA, generatorType.fuelRateMb(), fuelTankB, 0)
                                ? rated : 0;
                    }
                    case SINGULAR -> reactor(server, rated);
                    default -> 0;
                };
                lastOutputEu = addEnergyInternal(generated);
            }
        } else if (generatorType.kind() == GeneratorType.Kind.FUSION && heat > 0) {
            heat = Math.max(0, heat - 2);
        }
        if (generatorType.kind() == GeneratorType.Kind.FUSION && lastOutputEu == 0 && !ignited && ramp > 0) {
            ramp--;
            setChanged();
        }
        boolean lit = lastOutputEu > 0
                || (generatorType == GeneratorType.SINGULAR_REACTOR && singularState.isChamberLit())
                || (generatorType == GeneratorType.TOKAMAK_XV && ignited);
        if (state.hasProperty(BlockGeneratorSC.LIT) && state.getValue(BlockGeneratorSC.LIT) != lit)
            server.setBlock(pos, state.setValue(BlockGeneratorSC.LIT, lit), 3);
        if (generatorType == GeneratorType.TOKAMAK_XV) {
            if (xvBurstTicks > 0) {
                xvBurstTicks--;
                if (server.getGameTime() % 20L == 0L) {
                    MultiblockReactorsSC.radiationReporter.report(server, pos, BURST_RADIATION, BURST_RADIUS);
                }
            }
            if (server.getGameTime() % 20L == 0L) {
                recordXvStabilitySample();
            }
            boolean coilLit = lit && structureValid;
            int coilFlag = coilLit ? 1 : 0;
            if (lastCoilLitState != coilFlag || previousStructure != structureValid) {
                lastCoilLitState = coilFlag;
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        BlockPos cp = pos.offset(dx, 0, dz);
                        if (!server.hasChunkAt(cp)) continue;
                        BlockState cs = server.getBlockState(cp);
                        if (cs.getBlock() instanceof com.sc.block.BlockReactorPartSC p
                                && p.getPartKind() == com.sc.block.BlockReactorPartSC.PartKind.TOKAMAK_COIL
                                && cs.hasProperty(com.sc.block.BlockReactorPartSC.LIT)
                                && cs.getValue(com.sc.block.BlockReactorPartSC.LIT) != coilLit) {
                            server.setBlock(cp, cs.setValue(com.sc.block.BlockReactorPartSC.LIT, coilLit), 3);
                        }
                    }
                }
            }
        }
        if (generatorType == GeneratorType.TOKAMAK) {
            boolean coilLit = lit && structureValid;
            int coilFlag = coilLit ? 1 : 0;
            if (lastCoilLitState != coilFlag || previousStructure != structureValid) {
                lastCoilLitState = coilFlag;
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dz == 0) continue;
                        BlockPos cp = pos.offset(dx, 0, dz);
                        if (!server.hasChunkAt(cp)) continue;
                        BlockState cs = server.getBlockState(cp);
                        if (cs.getBlock() instanceof com.sc.block.BlockReactorPartSC p
                                && p.getPartKind() == com.sc.block.BlockReactorPartSC.PartKind.TOKAMAK_COIL
                                && cs.hasProperty(com.sc.block.BlockReactorPartSC.LIT)
                                && cs.getValue(com.sc.block.BlockReactorPartSC.LIT) != coilLit) {
                            server.setBlock(cp, cs.setValue(com.sc.block.BlockReactorPartSC.LIT, coilLit), 3);
                        }
                    }
                }
            }
        }
        if (previousStructure != structureValid) {
            invalidateTokamakRingCapabilities();
            EnergyNetSC.instance().invalidate(server);
            com.sc.block.BlockLeadShellSC.updateReactorRoof(server, pos, generatorType, structureValid);
        }
        boolean activeChanged = (previous > 0L) != (lastOutputEu > 0L);
        if (activeChanged || previousStructure != structureValid) markDirtyAndSync();
        else if (previous != lastOutputEu || previousHeat != heat) setChanged();
    }

    private int lastCoilLitState = -1;

    public void dropLooseWorkingInventory() {
        if (!(level instanceof ServerLevel server)) return;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.extractItem(i, Integer.MAX_VALUE, false);
            if (!stack.isEmpty()) Containers.dropItemStack(server, worldPosition.getX() + .5,
                    worldPosition.getY() + .5, worldPosition.getZ() + .5, stack);
        }
        while (owedBuckets > 0) {
            int n = Math.min(16, owedBuckets);
            Containers.dropItemStack(server, worldPosition.getX() + .5,
                    worldPosition.getY() + .5, worldPosition.getZ() + .5,
                    new ItemStack(Items.BUCKET, n));
            owedBuckets -= n;
        }
        setChanged();
    }

    @Override protected FluidStack exportSavedTank1() { return fuelTankA.getFluid().copy(); }
    @Override protected FluidStack exportSavedTank2() { return fuelTankB.getFluid().copy(); }

    @Override protected void importSavedTanks(FluidStack a, FluidStack b) {
        resizeTanks();
        fuelTankA.setFluid(a);
        fuelTankB.setFluid(b);
    }

    @Override protected void writeSavedExtra(CompoundTag tag) {
        tag.putLong("IgnitionEu", ignitionEu);
        tag.putBoolean("Ignited", ignited);
        tag.putBoolean("CoolingDown", coolingDown);
        tag.putInt("Heat", heat);
        tag.putInt("Ramp", ramp);
        tag.putInt("BurnTicks", burnTicks);
        tag.putInt("ModuleLife", moduleLifeRemaining);
        tag.putInt("TokamakMask", tokamakMask);
        tag.putInt("WearTicks", wearTicks);
        tag.putInt("FractionA", fuelFractionA);
        tag.putInt("FractionB", fuelFractionB);
        tag.putInt("CreativeTier", creativeTier.ordinal());
        if (generatorType == GeneratorType.TOKAMAK_XV) {
            tag.putFloat("XvStab", xvStability);
            tag.putInt("XvEvent", xvEvent);
            tag.putInt("XvBurst", xvBurstTicks);
            tag.putBoolean("XvHeShort", xvHeShort);
            tag.putBoolean("XvH2Short", xvH2Short);
            tag.putBoolean("XvSvOut", xvSvOut);
            tag.putDouble("XvHeDebt", xvHeDebt);
            tag.putDouble("XvH2Debt", xvH2Debt);
            tag.putDouble("XvDDebt", xvDDebt);
            tag.putDouble("XvBlanketDebt", xvBlanketDebt);
        } else if (generatorType == GeneratorType.SINGULAR_REACTOR) {
            singularState.save(tag);
        }
        if (level != null && !outputTank.isEmpty()) {
            tag.put("OutputTank", outputTank.writeToNBT(level.registryAccess(), new CompoundTag()));
        }
        tag.putInt("OutputWater", outputTank.getFluid().is(Fluids.WATER) ? outputTank.getFluidAmount() : 0);
    }

    @Override protected void readSavedExtra(CompoundTag tag) {
        ignitionEu = Math.clamp(tag.getLong("IgnitionEu"), 0L, generatorType.ignitionThreshold());
        ignited = generatorType.needsIgnition() && tag.getBoolean("Ignited");
        coolingDown = tag.getBoolean("CoolingDown");
        if (ignited) ignitionEu = generatorType.ignitionThreshold();
        heat = Math.clamp(tag.getInt("Heat"), 0, HEAT_LIMIT);
        ramp = Math.clamp(tag.getInt("Ramp"), 0, RAMP_FULL);
        burnTicks = Math.max(0, tag.getInt("BurnTicks"));
        moduleLifeRemaining = Math.clamp(tag.getInt("ModuleLife"), 0, MODULE_LIFE_TICKS);
        tokamakMask = tag.getInt("TokamakMask") & 0xFF;
        wearTicks = Math.clamp(tag.getInt("WearTicks"), 0, 19);
        fuelFractionA = Math.clamp(tag.getInt("FractionA"), 0, 99);
        fuelFractionB = Math.clamp(tag.getInt("FractionB"), 0, 99);
        creativeTier = tag.contains("CreativeTier")
                ? Tier.byOrdinal(tag.getInt("CreativeTier")) : Tier.XV;
        if (generatorType == GeneratorType.TOKAMAK_XV) {
            xvStability = tag.contains("XvStab") ? Math.clamp(tag.getFloat("XvStab"), 0.0F, 100.0F) : 100.0F;
            xvEvent = Math.clamp(tag.getInt("XvEvent"), EVENT_NONE, EVENT_PORT);
            xvBurstTicks = Math.max(0, tag.getInt("XvBurst"));
            xvHeShort = tag.getBoolean("XvHeShort");
            xvH2Short = tag.getBoolean("XvH2Short");
            xvSvOut = tag.getBoolean("XvSvOut");
            xvHeDebt = tag.getDouble("XvHeDebt");
            xvH2Debt = tag.getDouble("XvH2Debt");
            xvDDebt = tag.getDouble("XvDDebt");
            xvBlanketDebt = tag.getDouble("XvBlanketDebt");
        } else if (generatorType == GeneratorType.SINGULAR_REACTOR) {
            singularState.load(tag);
        }
        if (level != null && tag.contains("OutputTank")) {
            outputTank.readFromNBT(level.registryAccess(), tag.getCompound("OutputTank"));
        } else {
            int water = Math.max(0, tag.getInt("OutputWater"));
            outputTank.setFluid(water == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, water));
        }
    }

    @Override public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);
        powerOn = false;
        invalidateNetwork();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", inventory.serializeNBT(registries));
        tag.put("FuelA", fuelTankA.writeToNBT(registries, new CompoundTag()));
        tag.put("FuelB", fuelTankB.writeToNBT(registries, new CompoundTag()));
        tag.put("OutTank", outputTank.writeToNBT(registries, new CompoundTag()));
        tag.putInt("OwedBuckets", owedBuckets);
        tag.putLong("LastOutput", lastOutputEu);
        tag.putBoolean("StructureValid", structureValid);
        writeSavedExtra(tag);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        resizeTanks();
        if (tag.contains("Inventory")) BlockEntityEnergyBase.deserializeFixedInventory(inventory, registries, tag.getCompound("Inventory"));
        fuelTankA.readFromNBT(registries, tag.getCompound("FuelA"));
        fuelTankB.readFromNBT(registries, tag.getCompound("FuelB"));
        owedBuckets = Math.max(0, tag.getInt("OwedBuckets"));
        lastOutputEu = Math.max(0L, tag.getLong("LastOutput"));
        boolean prevValid = structureValid;
        structureValid = !tag.contains("StructureValid") || tag.getBoolean("StructureValid");
        readSavedExtra(tag);
        if (tag.contains("OutTank")) {
            outputTank.readFromNBT(registries, tag.getCompound("OutTank"));
        }
        if (level != null && level.isClientSide && generatorType == GeneratorType.TOKAMAK
                && prevValid != structureValid) {
            invalidateTokamakRingCapabilities();
        }
        if (level != null
                && (generatorType == GeneratorType.TOKAMAK_XV || generatorType == GeneratorType.SINGULAR_REACTOR)) {
            com.sc.block.BlockLeadShellSC.updateReactorRoof(level, worldPosition, generatorType, structureValid);
            if (level.isClientSide) {
                clientMultiblockHook.accept(this, false);
            }
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null
                && (generatorType == GeneratorType.TOKAMAK_XV || generatorType == GeneratorType.SINGULAR_REACTOR)) {
            com.sc.block.BlockLeadShellSC.updateReactorRoof(level, worldPosition, generatorType, structureValid);
            if (level.isClientSide) {
                clientMultiblockHook.accept(this, false);
            }
        }
    }

    @Override
    public void setRemoved() {
        if (level != null
                && (generatorType == GeneratorType.TOKAMAK_XV || generatorType == GeneratorType.SINGULAR_REACTOR)) {
            com.sc.block.BlockLeadShellSC.removeReactorRoof(level, worldPosition, generatorType);
            if (level.isClientSide) {
                clientMultiblockHook.accept(this, true);
            }
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null
                && (generatorType == GeneratorType.TOKAMAK_XV || generatorType == GeneratorType.SINGULAR_REACTOR)) {
            com.sc.block.BlockLeadShellSC.removeReactorRoof(level, worldPosition, generatorType);
            if (level.isClientSide) {
                clientMultiblockHook.accept(this, true);
            }
        }
        super.onChunkUnloaded();
    }
}
