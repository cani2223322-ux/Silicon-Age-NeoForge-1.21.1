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

    private static final TagKey<Fluid> FUELS = FluidTags.create(
            ResourceLocation.fromNamespaceAndPath("c", "fuels"));
    private static final IFluidHandler.FluidAction EXECUTE = IFluidHandler.FluidAction.EXECUTE;
    private static final IFluidHandler.FluidAction SIMULATE = IFluidHandler.FluidAction.SIMULATE;

    private final GeneratorType generatorType;
    private final FluidTank fuelTankA, fuelTankB, outputTank;
    private long ignitionEu, lastOutputEu;
    private boolean ignited, structureValid = true;
    private int heat, ramp, burnTicks, wearTicks, owedBuckets;
    private int fuelFractionA, fuelFractionB;
    private Tier creativeTier = Tier.XV;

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
        @Override public FluidStack getFluidInTank(int i) { return tank(i).getFluid(); }
        @Override public int getTankCapacity(int i) { return tank(i).getCapacity(); }
        @Override public boolean isFluidValid(int i, FluidStack s) {
            return i != 2 && tank(i).isFluidValid(s);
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

    public int getTankCapacity() {
        return 4_000 + 8_000 * Math.min(4, upgradeCount(UpgradeType.TANK_EXTENSION));
    }

    @Override
    public boolean canAcceptUpgrade(UpgradeType type) {
        return switch (type) {
            case TRANSFORMER, ENERGY_STORAGE, TANK_EXTENSION -> true;
            case OVERDRIVE, ECONOMIZER -> generatorType != null && generatorType.burnsFuel();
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

    private void invalidateNetwork() {
        if (level instanceof ServerLevel server) {
            level.invalidateCapabilities(worldPosition);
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
        return generatorType == GeneratorType.CREATIVE ? creativeTier : super.outputTier();
    }

    @Override public boolean isEnergySink(@Nullable Direction side) {
        return generatorType.needsIgnition() && !ignited;
    }

    @Override public boolean isEnergySource(@Nullable Direction side) {
        return !isEnergySink(side);
    }

    @Override public long demandedEnergy() {
        return isEffectivePowerOn() && isEnergySink(null)
                ? Math.max(0L, generatorType.ignitionThreshold() - ignitionEu) : 0L;
    }

    public void setIgnitedForTest(boolean value) {
        setIgnition(value);
    }

    private void setIgnition(boolean value) {
        ignited = value;
        ignitionEu = value ? generatorType.ignitionThreshold() : 0L;
        if (!value) ramp = 0;
        invalidateNetwork();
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
            if (ignitionEu >= generatorType.ignitionThreshold()) setIgnition(true);
            else setChanged();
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
        if (!ignited || !structureValid) return 0;
        ItemStack fuel = inventory.getStackInSlot(0);
        if (generatorType.kind() == GeneratorType.Kind.EXO) {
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
                heat = Math.min(1000, heat + 1);
                if (heat == 1000) setIgnition(false);
                return 0;
            }
            heat = Math.max(0, heat - 2);
            return rated;
        }
        boolean singular = generatorType.kind() == GeneratorType.Kind.SINGULAR;
        if (singular) {
            var ticker = singularReactorTicker;
            if (ticker != null) return Math.max(0, ticker.applyAsLong(server, this));
            if (!matches(fuelTankA.getFluid(), "liquid_helium")
                    || fuelTankA.getFluidAmount() < 2) return 0;
        } else if (!component(inventory.getStackInSlot(1), SimpleComponentId.LI_BLANKET_MODULE))
            return 0;
        if (burnTicks <= 0) {
            if (!component(fuel, singular ? SimpleComponentId.MATTER_CAPSULE
                    : SimpleComponentId.DEUTERIUM_CELL)) return 0;
            inventory.extractItem(0, 1, false);
            burnTicks = singular ? 1200 : 6000;
            if (!singular) returnRemainder(new ItemStack(Items.BUCKET));
        }
        burnTicks--;
        if (singular) {
            fuelTankA.drain(2, EXECUTE);
            return rated;
        }
        ramp = Math.min(1000, ramp + 1);
        return rated * ramp / 1000;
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
        if (isEffectivePowerOn()) {
            chargeBattery();
            long rated = (long) generatorType.euPerTick()
                    * (100 + 25 * upgradeCount(UpgradeType.OVERDRIVE)) / 100;
            if (generatorType == GeneratorType.CREATIVE) {
                if (energyStored != getMaxEnergyStored()) setEnergyStoredDirect(getMaxEnergyStored());
                lastOutputEu = creativeTier.getVoltage();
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
                    case FUSION, EXO, SINGULAR -> reactor(server, rated);
                    default -> 0;
                };
                lastOutputEu = addEnergyInternal(generated);
            }
        }
        if (generatorType.kind() == GeneratorType.Kind.FUSION && lastOutputEu == 0 && ramp > 0) {
            ramp--;
            setChanged();
        }
        boolean lit = lastOutputEu > 0;
        if (state.hasProperty(BlockGeneratorSC.LIT) && state.getValue(BlockGeneratorSC.LIT) != lit)
            server.setBlock(pos, state.setValue(BlockGeneratorSC.LIT, lit), 3);
        if (previous != lastOutputEu || previousStructure != structureValid) markDirtyAndSync();
        else if (previousHeat != heat) setChanged();
    }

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
        tag.putInt("Heat", heat);
        tag.putInt("Ramp", ramp);
        tag.putInt("BurnTicks", burnTicks);
        tag.putInt("WearTicks", wearTicks);
        tag.putInt("FractionA", fuelFractionA);
        tag.putInt("FractionB", fuelFractionB);
        tag.putInt("CreativeTier", creativeTier.ordinal());
        if (level != null && !outputTank.isEmpty()) {
            tag.put("OutputTank", outputTank.writeToNBT(level.registryAccess(), new CompoundTag()));
        }
        tag.putInt("OutputWater", outputTank.getFluid().is(Fluids.WATER) ? outputTank.getFluidAmount() : 0);
    }

    @Override protected void readSavedExtra(CompoundTag tag) {
        ignitionEu = Math.clamp(tag.getLong("IgnitionEu"), 0L, generatorType.ignitionThreshold());
        ignited = generatorType.needsIgnition() && tag.getBoolean("Ignited");
        if (ignited) ignitionEu = generatorType.ignitionThreshold();
        heat = Math.clamp(tag.getInt("Heat"), 0, 1000);
        ramp = Math.clamp(tag.getInt("Ramp"), 0, 1000);
        burnTicks = Math.max(0, tag.getInt("BurnTicks"));
        wearTicks = Math.clamp(tag.getInt("WearTicks"), 0, 19);
        fuelFractionA = Math.clamp(tag.getInt("FractionA"), 0, 99);
        fuelFractionB = Math.clamp(tag.getInt("FractionB"), 0, 99);
        creativeTier = tag.contains("CreativeTier")
                ? Tier.byOrdinal(tag.getInt("CreativeTier")) : Tier.XV;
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
        if (tag.contains("Inventory")) inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        fuelTankA.readFromNBT(registries, tag.getCompound("FuelA"));
        fuelTankB.readFromNBT(registries, tag.getCompound("FuelB"));
        owedBuckets = Math.max(0, tag.getInt("OwedBuckets"));
        lastOutputEu = Math.max(0L, tag.getLong("LastOutput"));
        structureValid = !tag.contains("StructureValid") || tag.getBoolean("StructureValid");
        readSavedExtra(tag);
        if (tag.contains("OutTank")) {
            outputTank.readFromNBT(registries, tag.getCompound("OutTank"));
        }
    }
}
