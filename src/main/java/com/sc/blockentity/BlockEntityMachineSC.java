package com.sc.blockentity;

import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockHeveaCutSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.block.BlockMachineSC;
import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.energy.*;
import com.sc.fluid.*;
import com.sc.init.*;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SimpleComponentId;
import com.sc.recipe.MachineRecipe;
import com.sc.registry.*;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

public class BlockEntityMachineSC extends BlockEntityEnergyBase {
    public static final int BASE_TANK_CAPACITY = 4_000, MATTER_PER_CAPSULE = 256;

    private final MachineType machineType;
    private int progress, total = 1, heat, matterMass, heatTicks;
    private float storedXp;
    private boolean activeTick;
    private int plantOffX;
    private int plantOffZ;
    private boolean plantShowing;
    private boolean keepWarm;
    private int plantTreeCount;
    private final int[] smeltProgress = new int[2];
    private final String[] smeltIds = {"", ""};
    private String recipeId = "";
    private boolean coolingDown, overheatedThisRun, liquidMatterMode;

    private int activeInputSlots() {
        if (machineType == null) return 3;
        if (machineType.isSmelter()) return machineType.smeltStreams();
        if (machineType.isPump()) return 0;
        return 3;
    }

    private int activeOutputSlots() {
        if (machineType == null) return 3;
        if (machineType.isSmelter()) return machineType.smeltStreams();
        if (machineType.isPump()) return 0;
        return 3;
    }

    private final ItemStackHandler itemInventory = new ItemStackHandler(7) {
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return (slot >= 0 && slot < activeInputSlots())
                    || (slot == 6 && stack.getCapability(SCCapabilities.EU_ITEM) != null);
        }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    private final IItemHandler automationItems = new IItemHandler() {
        public int getSlots() { return 7; }
        public ItemStack getStackInSlot(int slot) { return itemInventory.getStackInSlot(slot); }
        public int getSlotLimit(int slot) { return itemInventory.getSlotLimit(slot); }
        public boolean isItemValid(int slot, ItemStack stack) {
            return itemInventory.isItemValid(slot, stack);
        }
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? itemInventory.insertItem(slot, stack, simulate) : stack;
        }
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return amount > 0 && slot >= 3 && slot < 3 + activeOutputSlots()
                    ? itemInventory.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }
    };

    private FluidTank tank() {
        return new FluidTank(BASE_TANK_CAPACITY) {
            @Override protected void onContentsChanged() { setChanged(); }
        };
    }

    private final FluidTank inputTankA = tank(), inputTankB = tank();
    private final FluidTank outputTankA = tank(), outputTankB = tank();
    private final FluidTank[] tanks = {inputTankA, inputTankB, outputTankA, outputTankB};

    private static boolean same(FluidTank tank, FluidStack fluid) {
        return !tank.isEmpty() && FluidStack.isSameFluidSameComponents(tank.getFluid(), fluid);
    }

    private final IFluidHandler automationFluids = new IFluidHandler() {
        public int getTanks() { return 4; }
        public FluidStack getFluidInTank(int i) {
            return (i < 0 || i >= tanks.length) ? FluidStack.EMPTY : tanks[i].getFluid().copy();
        }
        public int getTankCapacity(int i) {
            return (i < 0 || i >= tanks.length) ? 0 : tanks[i].getCapacity();
        }
        public boolean isFluidValid(int i, FluidStack fluid) {
            return i >= 0 && i < 2 && tanks[i].isFluidValid(fluid);
        }
        public int fill(FluidStack fluid, FluidAction action) {
            if (fluid.isEmpty()) return 0;
            if (same(inputTankA, fluid)) return inputTankA.fill(fluid, action);
            if (same(inputTankB, fluid)) return inputTankB.fill(fluid, action);
            if (inputTankA.isEmpty()) return inputTankA.fill(fluid, action);
            if (inputTankB.isEmpty()) return inputTankB.fill(fluid, action);
            return 0;
        }
        public FluidStack drain(FluidStack fluid, FluidAction action) {
            FluidStack result = outputTankA.drain(fluid, action);
            return result.isEmpty() ? outputTankB.drain(fluid, action) : result;
        }
        public FluidStack drain(int amount, FluidAction action) {
            FluidStack result = outputTankA.drain(amount, action);
            return result.isEmpty() ? outputTankB.drain(amount, action) : result;
        }
    };

    private static MachineType resolve(BlockState state) {
        return state.getBlock() instanceof BlockMachineSC b
                ? b.getMachineType() : MachineType.ORE_WASHER;
    }

    public BlockEntityMachineSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state, resolve(state).tier(), 4);
        machineType = resolve(state);
    }

    public MachineType getMachineType() { return machineType; }
    public ItemStackHandler getItemInventory() { return itemInventory; }
    public IItemHandler getAutomationItemHandler() { return automationItems; }
    public FluidTank getInputTankA() { return inputTankA; }
    public FluidTank getInputTankB() { return inputTankB; }
    public FluidTank getOutputTankA() { return outputTankA; }
    public FluidTank getOutputTankB() { return outputTankB; }
    public IFluidHandler getAutomationFluidHandler() { return automationFluids; }
    public int getProgressTicks() { return progress; }
    public int getTotalTicks() { return total; }
    public int getHeat() { return heat; }
    public boolean isCoolingDown() { return coolingDown; }
    public int getMatterMass() { return matterMass; }
    public boolean isLiquidMatterMode() { return liquidMatterMode; }
    public float getStoredXp() { return storedXp; }
    public boolean isWorkingNow() { return activeTick; }
    public int getPlantOffX() { return plantOffX; }
    public int getPlantOffZ() { return plantOffZ; }
    public boolean isPlantShowing() { return plantShowing; }
    public boolean isKeepWarm() { return keepWarm; }
    public void toggleKeepWarm() {
        if (machineType != MachineType.INDUCTION_FURNACE) return;
        keepWarm = !keepWarm;
        markDirtyAndSync();
    }
    public int getPlantTreeCount() { return plantTreeCount; }

    public int getPumpFacesMask() {
        if (level == null || !machineType.isPump()) return 0;
        int mask = 0;
        Direction[] dirs = {Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
        for (int i = 0; i < dirs.length; i++) {
            BlockPos neighbor = worldPosition.relative(dirs[i]);
            if (!level.hasChunkAt(neighbor)) continue;
            var fluid = level.getFluidState(neighbor);
            if (fluid.isSource() && fluid.is(Fluids.WATER)) {
                mask |= (1 << i);
            }
        }
        return mask;
    }

    public void changePlantOffset(int axis, int delta) {
        if (!machineType.isPlantation()) return;
        if (axis == 0) {
            plantOffX = Math.clamp(plantOffX + delta, -4, 4);
        } else {
            plantOffZ = Math.clamp(plantOffZ + delta, -4, 4);
        }
        markDirtyAndSync();
    }

    public void centrePlant() {
        if (!machineType.isPlantation()) return;
        plantOffX = 0;
        plantOffZ = 0;
        markDirtyAndSync();
    }

    public void togglePlantShow() {
        if (!machineType.isPlantation()) return;
        plantShowing = !plantShowing;
        markDirtyAndSync();
    }

    public void takeXp(ServerPlayer player) {
        if (!machineType.isSmelter() || player == null) return;
        int points = (int) Math.floor(storedXp);
        if (points <= 0) return;
        storedXp = Math.max(0.0F, storedXp - points);
        player.giveExperiencePoints(points);
        player.level().playSound(
                null,
                worldPosition,
                SoundEvents.EXPERIENCE_ORB_PICKUP,
                SoundSource.PLAYERS,
                0.45F,
                0.85F + player.level().random.nextFloat() * 0.3F
        );
        markDirtyAndSync();
    }
    public int getTankCapacity() {
        return BASE_TANK_CAPACITY + UpgradeType.tankBonusMb(upgradeCount(UpgradeType.TANK_EXTENSION));
    }
    public long getEffectiveEuPerTick() {
        return (long) Math.ceil(machineType.euPerTick()
                * UpgradeType.energyMultiplier(upgradeCount(UpgradeType.OVERCLOCKER))
                * Math.pow(1.25D, upgradeCount(UpgradeType.QUALITY)));
    }

    @Override public boolean isEnergySink(@Nullable Direction side) { return true; }
    @Override public boolean isEnergySource(@Nullable Direction side) { return false; }
    @Override public boolean canAcceptUpgrade(UpgradeType type) {
        if (machineType != null && machineType.isPlantation()) {
            return type == UpgradeType.FARM_RANGE
                    || type == UpgradeType.OVERCLOCKER
                    || type == UpgradeType.TRANSFORMER
                    || type == UpgradeType.UNIVERSAL_TRANSFORMER
                    || type == UpgradeType.ENERGY_STORAGE
                    || type == UpgradeType.EJECTOR
                    || type == UpgradeType.PULLER;
        }
        return super.canAcceptUpgrade(type);
    }

    public int plantHalfSize() {
        return 4 + 2 * Math.min(2, upgradeCount(UpgradeType.FARM_RANGE));
    }
    @Override protected long minimumWorkingBuffer() {
        return Math.max(baseTier.getBuffer(), getEffectiveEuPerTick() * 4L);
    }

    private void resizeTanks() {
        for (FluidTank tank : tanks) tank.setCapacity(getTankCapacity());
    }

    @Override protected void onUpgradesChanged() {
        resizeTanks();
        super.onUpgradesChanged();
    }

    public void toggleLiquidMatterMode() {
        if (!machineType.isCompressor()) return;
        liquidMatterMode = !liquidMatterMode;
        markDirtyAndSync();
    }

    public boolean clearTank(int index) {
        if (index < 0 || index >= tanks.length || tanks[index].isEmpty()) return false;
        long cost = (tanks[index].getFluidAmount() + 9L) / UpgradeType.CLEAR_MB_PER_EU;
        if (energyStored < cost) return false;
        consumeEnergyInternal(cost);
        tanks[index].setFluid(FluidStack.EMPTY);
        markDirtyAndSync();
        return true;
    }

    public void dropLooseWorkingInventory(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        for (int i = 0; i < 7; i++) {
            ItemStack stack = itemInventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                itemInventory.setStackInSlot(i, ItemStack.EMPTY);
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
    }

    public int getProgress() { return progress; }

    private boolean spend() {
        long cost = getEffectiveEuPerTick();
        if (energyStored < cost) return false;
        consumeEnergyInternal(cost);
        return true;
    }

    private void dischargeBattery() {
        ItemStack stack = itemInventory.getStackInSlot(6);
        if (stack.isEmpty()) return;
        var battery = stack.getCapability(SCCapabilities.EU_ITEM);
        long space = getMaxEnergyStored() - energyStored;
        if (battery != null && space > 0) {
            Tier targetTier = acceptsAnyVoltage() ? battery.getTier(stack) : inputTier();
            addEnergyInternal(battery.discharge(stack, Math.min(space, targetTier.getVoltage()), targetTier, false));
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state,
                                  BlockEntityMachineSC be) {
        if (level.isClientSide) return;
        if (be.machineType.isPlantation() && level.getGameTime() % 20L == 0L) {
            be.updatePlantTreeCount(level, pos);
        }
        boolean active = false;
        if (be.isEffectivePowerOn()) {
            be.dischargeBattery();
            if (level.getGameTime() % 4 == 0) be.automate(level, pos);
            MachineType type = be.machineType;
            if (type.isSmelter()) active = be.smelt(level);
            else if (type.isCompressor()) active = be.compress();
            else if (type.isPump()) active = be.pump(level, pos);
            else if (type.isPlantation()) active = be.plantation(level, pos);
            else active = be.process(level);
        }
        boolean keepingWarm = false;
        if (!active && be.machineType == MachineType.INDUCTION_FURNACE
                && be.isEffectivePowerOn() && be.keepWarm && be.energyStored >= 2L) {
            be.consumeEnergyInternal(2L);
            keepingWarm = true;
            if (be.heat < 100 && level.getGameTime() % 4L == 0L) {
                be.heat = Math.min(100, be.heat + 1);
            }
            be.setChanged();
        }
        be.activeTick = active;
        if (!active && !keepingWarm && be.heat > 0 && level.getGameTime() % 6 == 0) {
            be.heat = Math.max(0, be.heat - 1 - be.upgradeCount(UpgradeType.HEAT_SINK));
            if (be.heat <= 70) be.coolingDown = false;
            be.setChanged();
        }
        if (state.hasProperty(BlockStateProperties.LIT)
                && state.getValue(BlockStateProperties.LIT) != active) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, active), Block.UPDATE_ALL);
        }
        if (active) be.setChanged();
    }

    private boolean hasUpgrade(String name) {
        for (UpgradeType type : UpgradeType.values()) {
            if (type.name().equals(name)) return upgradeCount(type) > 0;
        }
        return false;
    }

    private void automate(Level level, BlockPos pos) {
        boolean pull = upgradeCount(UpgradeType.PULLER) > 0;
        boolean push = upgradeCount(UpgradeType.EJECTOR) > 0;
        // The supplied UpgradeType has no separate fluid upgrade constants.
        boolean fluidPull = hasUpgrade("FLUID_PULLER") || pull;
        boolean fluidPush = hasUpgrade("FLUID_EJECTOR") || push;
        if (!pull && !push && !fluidPull && !fluidPush) return;
        for (Direction side : Direction.values()) {
            BlockPos neighbor = pos.relative(side);
            if (!level.hasChunkAt(neighbor)) continue;
            if (pull || push) {
                var other = level.getCapability(Capabilities.ItemHandler.BLOCK, neighbor, side.getOpposite());
                if (other != null) {
                    if (pull) transferItems(other, automationItems, false);
                    if (push) pushOutputItems(other);
                }
            }
            if (fluidPull || fluidPush) {
                var other = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, side.getOpposite());
                if (other != null) {
                    if (fluidPull) transferFluid(other, automationFluids, 1000);
                    if (fluidPush) transferFluid(automationFluids, other, 1000);
                }
            }
        }
    }

    private static void transferItems(IItemHandler from, IItemHandler to, boolean unused) {
        for (int i = 0; i < from.getSlots(); i++) {
            ItemStack sample = from.extractItem(i, 64, true);
            if (sample.isEmpty()) continue;
            int count = sample.getCount() - ItemHandlerHelper.insertItemStacked(to, sample, true).getCount();
            if (count <= 0) continue;
            ItemStack extracted = from.extractItem(i, count, false);
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(to, extracted, false);
            if (!remainder.isEmpty()) from.insertItem(i, remainder, false);
            return;
        }
    }

    private void pushOutputItems(IItemHandler to) {
        for (int slot = 3; slot <= 5; slot++) {
            ItemStack current = itemInventory.getStackInSlot(slot);
            if (current.isEmpty()) continue;
            ItemStack sample = current.copy();
            int count = sample.getCount() - ItemHandlerHelper.insertItemStacked(to, sample, true).getCount();
            if (count <= 0) continue;
            ItemStack extracted = itemInventory.extractItem(slot, count, false);
            ItemStack remainder = ItemHandlerHelper.insertItemStacked(to, extracted, false);
            if (!remainder.isEmpty()) {
                ItemStack left = itemInventory.getStackInSlot(slot);
                if (left.isEmpty()) {
                    itemInventory.setStackInSlot(slot, remainder);
                } else if (ItemStack.isSameItemSameComponents(left, remainder)) {
                    left.grow(remainder.getCount());
                    itemInventory.setStackInSlot(slot, left);
                }
            }
            return;
        }
    }

    private static void transferFluid(IFluidHandler from, IFluidHandler to, int amount) {
        net.neoforged.neoforge.fluids.FluidUtil.tryFluidTransfer(to, from, amount, true);
    }

    private static boolean fits(ItemStack existing, ItemStack added) {
        return added.isEmpty() || (existing.isEmpty()
                || ItemStack.isSameItemSameComponents(existing, added))
                && existing.getCount() + added.getCount() <= added.getMaxStackSize();
    }

    private boolean insertOutputs(List<ItemStack> outputs, boolean simulate) {
        ItemStack[] slots = new ItemStack[3];
        for (int i = 0; i < 3; i++) slots[i] = itemInventory.getStackInSlot(i + 3).copy();
        for (ItemStack output : outputs) {
            ItemStack left = output.copy();
            for (int pass = 0; pass < 2 && !left.isEmpty(); pass++) {
                for (int i = 0; i < 3 && !left.isEmpty(); i++) {
                    if (slots[i].isEmpty() != (pass == 1)) continue;
                    if (!slots[i].isEmpty() && !ItemStack.isSameItemSameComponents(slots[i], left)) continue;
                    int n = Math.min(left.getCount(), left.getMaxStackSize() - slots[i].getCount());
                    if (n <= 0) continue;
                    if (slots[i].isEmpty()) slots[i] = left.copyWithCount(n);
                    else slots[i].grow(n);
                    left.shrink(n);
                }
            }
            if (!left.isEmpty()) return false;
        }
        if (!simulate) for (int i = 0; i < 3; i++) itemInventory.setStackInSlot(i + 3, slots[i]);
        return true;
    }

    private boolean smelt(Level level) {
        boolean induction = machineType == MachineType.INDUCTION_FURNACE;
        int duration = induction ? 100 - heat * 67 / 100 : 100;
        total = UpgradeType.processingTicks(duration, upgradeCount(UpgradeType.OVERCLOCKER));
        boolean active = false;
        for (int i = 0; i < machineType.smeltStreams(); i++) {
            ItemStack stack = itemInventory.getStackInSlot(i);
            SingleRecipeInput input = new SingleRecipeInput(stack);
            var match = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level);
            if (match.isEmpty()) {
                smeltProgress[i] = 0;
                smeltIds[i] = "";
                continue;
            }
            var holder = match.get();
            if (!smeltIds[i].equals(holder.id().toString())) {
                smeltIds[i] = holder.id().toString();
                smeltProgress[i] = 0;
            }
            ItemStack result = holder.value().assemble(input, level.registryAccess());
            ItemStack out = itemInventory.getStackInSlot(i + 3);
            if (result.isEmpty() || !fits(out, result)) continue;
            if (!active && !spend()) break;
            active = true;
            if (++smeltProgress[i] >= total) {
                itemInventory.extractItem(i, 1, false);
                itemInventory.setStackInSlot(i + 3, result.copyWithCount(out.getCount() + result.getCount()));
                float xp = Math.max(0.0F, holder.value().getExperience());
                if (xp > 0.0F) {
                    storedXp = Math.min(100_000.0F, storedXp + xp);
                }
                smeltProgress[i] = 0;
            }
        }
        if (active && induction) heat = Math.min(100, heat + 1);
        progress = Math.max(smeltProgress[0], smeltProgress[1]);
        return active;
    }

    private boolean canOutputCompressedMatter() {
        if (liquidMatterMode) {
            FluidStack fluid = new FluidStack(SCFluids.source(SCFluidId.SINGULAR_MATTER).get(), 50);
            return canFill(outputTankA, fluid);
        }
        return insertOutputs(List.of(new ItemStack(
                SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get())), true);
    }

    private boolean compress() {
        total = MATTER_PER_CAPSULE;
        boolean active = false;
        int rate = Math.max(1, (int) Math.round(UpgradeType.speedMultiplier(upgradeCount(UpgradeType.OVERCLOCKER))));
        int toConsume = Math.min(rate, total - matterMass);
        if (toConsume > 0 && (matterMass + toConsume < total || canOutputCompressedMatter())) {
            int available = 0;
            for (int i = 0; i < 3; i++) available += itemInventory.getStackInSlot(i).getCount();
            int take = Math.min(toConsume, available);
            if (take > 0) {
                if (!spend()) return false;
                int left = take;
                for (int i = 0; i < 3 && left > 0; i++) {
                    ItemStack st = itemInventory.getStackInSlot(i);
                    if (st.isEmpty()) continue;
                    int n = Math.min(left, st.getCount());
                    itemInventory.extractItem(i, n, false);
                    matterMass += n;
                    left -= n;
                }
                active = true;
            }
        }
        if (matterMass >= total) {
            if (liquidMatterMode) {
                FluidStack fluid = new FluidStack(SCFluids.source(SCFluidId.SINGULAR_MATTER).get(), 50);
                if (canFill(outputTankA, fluid)) {
                    outputTankA.fill(fluid, FluidAction.EXECUTE);
                    matterMass -= total;
                    active = true;
                }
            } else if (insertOutputs(List.of(new ItemStack(
                    SCContent1.component(SimpleComponentId.MATTER_CAPSULE).get())), false)) {
                matterMass -= total;
                active = true;
            }
        }
        progress = matterMass;
        return active;
    }

    private boolean pump(Level level, BlockPos pos) {
        int sources = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var fluid = level.getFluidState(pos.relative(side));
            if (fluid.isSource() && fluid.is(Fluids.WATER)) sources++;
        }
        int rate = Math.max(200, (int) Math.round(200.0D * UpgradeType.speedMultiplier(upgradeCount(UpgradeType.OVERCLOCKER))));
        int amount = Math.min(rate, outputTankA.getSpace());
        FluidStack water = amount > 0 ? new FluidStack(Fluids.WATER, amount) : FluidStack.EMPTY;
        boolean active = sources >= 2 && !water.isEmpty() && canFill(outputTankA, water) && spend();
        if (active) outputTankA.fill(water, FluidAction.EXECUTE);
        for (Direction side : Direction.values()) {
            if (outputTankA.isEmpty()) break;
            BlockPos neighbor = pos.relative(side);
            if (!level.hasChunkAt(neighbor)) continue;
            var target = level.getCapability(Capabilities.FluidHandler.BLOCK, neighbor, side.getOpposite());
            if (target != null) transferFluid(outputTankA, target, 1000);
        }
        return active;
    }

    private static int plantationColumnTopY(Level level, int x, int z, int minY) {
        int top = Math.min(level.getMaxBuildHeight() - 1,
                level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z));
        return Math.max(minY, top);
    }

    private void updatePlantTreeCount(Level level, BlockPos pos) {
        BlockPos center = pos.offset(plantOffX, 0, plantOffZ);
        int r = plantHalfSize();
        int minY = center.getY() - 1;
        java.util.Set<Long> trunks = new java.util.HashSet<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = center.getX() + dx;
                int cz = center.getZ() + dz;
                cursor.set(cx, minY, cz);
                if (!level.hasChunkAt(cursor)) continue;
                int maxY = plantationColumnTopY(level, cx, cz, minY);
                for (int y = minY; y <= maxY; y++) {
                    cursor.setY(y);
                    BlockState state = level.getBlockState(cursor);
                    if (state.is(SCContent1.HEVEA_LOG.get()) || state.getBlock() instanceof BlockHeveaCutSC) {
                        trunks.add(BlockPos.asLong(cx, 0, cz));
                        break;
                    }
                }
            }
        }
        int count = Math.min(99, trunks.size());
        if (plantTreeCount != count) {
            plantTreeCount = count;
            markDirtyAndSync();
        }
    }

    private int findHeveaSapling() {
        for (int i = 0; i < 3; i++) {
            if (itemInventory.getStackInSlot(i).is(SCContent1.HEVEA_SAPLING.get().asItem())) {
                return i;
            }
        }
        return -1;
    }

    private boolean canPlantHevea(Level level, BlockPos p, BlockPos center, BlockState state) {
        if (!state.isAir()) return false;
        if ((p.getX() - center.getX()) % 3 != 0 || (p.getZ() - center.getZ()) % 3 != 0) return false;
        BlockState soil = level.getBlockState(p.below());
        if (!soil.is(Blocks.DIRT) && !soil.is(Blocks.GRASS_BLOCK)) return false;
        return SCContent1.HEVEA_SAPLING.get().defaultBlockState().canSurvive(level, p);
    }

    private boolean canOutputLatex(int amount) {
        return amount > 0 && insertOutputs(
                List.of(new ItemStack(SCContent1.component(SimpleComponentId.LATEX).get(), amount)), true);
    }

    private AABB plantationPickupArea(Level level, BlockPos center) {
        int r = plantHalfSize();
        int minY = center.getY() - 1;
        int maxY = center.getY() + 7;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = center.getX() + dx;
                int cz = center.getZ() + dz;
                probe.set(cx, minY, cz);
                if (!level.hasChunkAt(probe)) continue;
                int colTop = plantationColumnTopY(level, cx, cz, minY);
                if (colTop + 2 > maxY) maxY = colTop + 2;
            }
        }
        return new AABB(
                center.getX() - r, minY, center.getZ() - r,
                center.getX() + r + 1, Math.min(level.getMaxBuildHeight(), maxY), center.getZ() + r + 1);
    }

    private boolean hasPlantationWork(Level level, BlockPos center, AABB area) {
        boolean hasSapling = findHeveaSapling() >= 0;
        int r = plantHalfSize();
        int minY = center.getY() - 1;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = center.getX() + dx;
                int cz = center.getZ() + dz;
                cursor.set(cx, minY, cz);
                if (!level.hasChunkAt(cursor)) continue;
                int maxY = plantationColumnTopY(level, cx, cz, minY);
                for (int y = minY; y <= maxY; y++) {
                    cursor.setY(y);
                    if (level instanceof ServerLevel sl
                            && BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                                    .isBlockChangeBlockedByOtherField(sl, worldPosition, cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.getBlock() instanceof BlockHeveaCutSC && state.getValue(BlockHeveaCutSC.FRESH)) {
                        int maxYield = state.getValue(BlockHeveaCutSC.BIG) ? 4 : 3;
                        if (canOutputLatex(maxYield)) return true;
                    }
                    if (state.getBlock() instanceof BlockLatexCupSC) {
                        int amount = state.getValue(BlockLatexCupSC.LEVEL);
                        if (amount > 0 && canOutputLatex(amount)) return true;
                    }
                    if (hasSapling && canPlantHevea(level, cursor, center, state)) {
                        return true;
                    }
                }
            }
        }
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (level instanceof ServerLevel sl
                    && BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                            .isBlockChangeBlockedByOtherField(sl, worldPosition, entity.blockPosition())) {
                continue;
            }
            if (entity.isAlive() && !entity.getItem().isEmpty()
                    && insertOutputs(List.of(entity.getItem()), true)) {
                return true;
            }
        }
        return false;
    }

    private AABB cachedPlantArea;
    private long cachedPlantAreaTick = Long.MIN_VALUE;
    private int cachedPlantKey = Integer.MIN_VALUE;
    private boolean cachedPlantHasWork;
    private long cachedPlantWorkTick = Long.MIN_VALUE;

    private boolean plantation(Level level, BlockPos pos) {
        total = UpgradeType.processingTicks(20, upgradeCount(UpgradeType.OVERCLOCKER));
        BlockPos center = pos.offset(plantOffX, 0, plantOffZ);
        long now = level.getGameTime();
        int areaKey = (plantOffX * 31 + plantOffZ) * 31 + plantHalfSize();
        if (cachedPlantArea == null || cachedPlantKey != areaKey || (now - cachedPlantAreaTick) >= 20L) {
            cachedPlantArea = plantationPickupArea(level, center);
            cachedPlantAreaTick = now;
            cachedPlantKey = areaKey;
        }
        AABB area = cachedPlantArea;

        if (progress == 0) {
            if (cachedPlantWorkTick == Long.MIN_VALUE || (now - cachedPlantWorkTick) >= 20L) {
                cachedPlantHasWork = hasPlantationWork(level, center, area);
                cachedPlantWorkTick = now;
            }
            if (!cachedPlantHasWork) {
                return false;
            }
        }
        if (!spend()) return false;
        if (++progress < total) return true;
        progress = 0;
        cachedPlantWorkTick = Long.MIN_VALUE;

        int r = plantHalfSize();
        int minY = center.getY() - 1;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int cx = center.getX() + dx;
                int cz = center.getZ() + dz;
                cursor.set(cx, minY, cz);
                if (!level.hasChunkAt(cursor)) continue;
                int maxY = plantationColumnTopY(level, cx, cz, minY);
                for (int y = minY; y <= maxY; y++) {
                    cursor.setY(y);
                    if (level instanceof ServerLevel sl
                            && BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                                    .isBlockChangeBlockedByOtherField(sl, worldPosition, cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.getBlock() instanceof BlockHeveaCutSC) {
                        if (!state.getValue(BlockHeveaCutSC.FRESH)) continue;
                        int maxYield = state.getValue(BlockHeveaCutSC.BIG) ? 4 : 3;
                        if (!canOutputLatex(maxYield)) continue;
                        BlockPos p = cursor.immutable();
                        int amount = BlockHeveaCutSC.harvest(level, p, level.random);
                        if (amount > 0) {
                            ItemStack latex = new ItemStack(SCContent1.component(SimpleComponentId.LATEX).get(), amount);
                            if (!insertOutputs(List.of(latex), false)) Block.popResource(level, p, latex);
                        }
                        continue;
                    }
                    if (state.getBlock() instanceof BlockLatexCupSC) {
                        int amount = state.getValue(BlockLatexCupSC.LEVEL);
                        if (amount <= 0 || !canOutputLatex(amount)) continue;
                        BlockPos p = cursor.immutable();
                        if (level.setBlock(p, state.setValue(BlockLatexCupSC.LEVEL, 0), Block.UPDATE_ALL)) {
                            ItemStack latex = new ItemStack(SCContent1.component(SimpleComponentId.LATEX).get(), amount);
                            if (!insertOutputs(List.of(latex), false)) Block.popResource(level, p, latex);
                        }
                        continue;
                    }
                    if (!state.isAir()) continue;
                    int slot = findHeveaSapling();
                    if (slot < 0 || !canPlantHevea(level, cursor, center, state)) continue;
                    BlockPos p = cursor.immutable();
                    BlockState sapling = SCContent1.HEVEA_SAPLING.get().defaultBlockState();
                    if (level.setBlockAndUpdate(p, sapling)) {
                        itemInventory.extractItem(slot, 1, false);
                    }
                }
            }
        }
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, area)) {
            if (level instanceof ServerLevel sl
                    && BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                            .isBlockChangeBlockedByOtherField(sl, worldPosition, entity.blockPosition())) {
                continue;
            }
            if (entity.isAlive() && !entity.getItem().isEmpty()
                    && insertOutputs(List.of(entity.getItem()), false)) {
                entity.discard();
            }
        }
        return true;
    }

    private static boolean canFill(FluidTank tank, FluidStack fluid) {
        return fluid.isEmpty() || tank.fill(fluid, FluidAction.SIMULATE) == fluid.getAmount();
    }

    private ItemStack scrap() {
        return new ItemStack(SCContent1.materialItem(Material.SCRAP, MaterialItemKind.DUST).get());
    }

    private boolean process(Level level) {
        if (coolingDown) return false;
        var input = new MachineRecipe.MachineInput(machineType, List.of(
                itemInventory.getStackInSlot(0), itemInventory.getStackInSlot(1),
                itemInventory.getStackInSlot(2)), inputTankA.getFluid(), inputTankB.getFluid());
        RecipeHolder<MachineRecipe> best = com.sc.recipe.DynamicCrusherCompatSC.findMachineRecipe(
                level, machineType, input);
        String id = best == null ? "" : best.id().toString();
        if (!recipeId.equals(id)) {
            recipeId = id;
            progress = 0;
            overheatedThisRun = false;
            setChanged();
        }
        if (best == null) return false;
        MachineRecipe r = best.value();
        total = UpgradeType.processingTicks(r.ticks(), upgradeCount(UpgradeType.OVERCLOCKER));
        List<ItemStack> possible = new ArrayList<>(r.itemOutputs());
        for (var byproduct : r.byproducts()) {
            if (byproduct.chance() > 0) possible.add(byproduct.stack());
        }
        if (!insertOutputs(possible, true) || !canFill(outputTankA, r.fluidOutputA())
                || !canFill(outputTankB, r.fluidOutputB())) return false;
        if (r.defectChance() > 0 && !r.itemOutputs().isEmpty()
                && !insertOutputs(List.of(scrap()), true)) return false;
        if (!spend()) return false;
        if (machineType.isHeatCapable()) {
            int sinks = upgradeCount(UpgradeType.HEAT_SINK);
            if (++heatTicks >= 1 + sinks) {
                heatTicks = 0;
                heat = Math.min(100, heat + 1);
            }
            if (heat >= 100) {
                coolingDown = true;
                overheatedThisRun = true;
            }
            if (level.getGameTime() % 6 == 0) heat = Math.max(0, heat - sinks);
        }
        if (++progress < total) return true;
        consumeInputs(r);
        double chance = r.defectChance() * (overheatedThisRun ? 2D : 1D)
                * Math.pow(0.5D, upgradeCount(UpgradeType.QUALITY));
        if (!r.itemOutputs().isEmpty() && level.random.nextDouble() < chance) {
            insertOutputs(List.of(scrap()), false);
        } else {
            List<ItemStack> results = new ArrayList<>(r.itemOutputs());
            for (var byproduct : r.byproducts()) {
                if (level.random.nextFloat() < byproduct.chance()) results.add(byproduct.stack());
            }
            insertOutputs(results, false);
            outputTankA.fill(r.fluidOutputA(), FluidAction.EXECUTE);
            outputTankB.fill(r.fluidOutputB(), FluidAction.EXECUTE);
        }
        progress = 0;
        overheatedThisRun = false;
        return true;
    }

    private void consumeInputs(MachineRecipe r) {
        boolean[] used = new boolean[3];
        for (var required : r.itemInputs()) {
            for (int i = 0; i < 3; i++) {
                ItemStack stack = itemInventory.getStackInSlot(i);
                if (used[i] || !required.test(stack, r.consumesToolsWhole())) continue;
                used[i] = true;
                if (stack.getItem() instanceof ItemToolSC && !r.consumesToolsWhole()) {
                    int damage = stack.getDamageValue() + 1;
                    if (damage >= stack.getMaxDamage()) stack.shrink(1);
                    else stack.setDamageValue(damage);
                } else stack.shrink(required.count());
                itemInventory.setStackInSlot(i, stack.isEmpty() ? ItemStack.EMPTY : stack);
                break;
            }
        }
        FluidStack a = r.fluidInputA(), b = r.fluidInputB();
        boolean straight = MachineRecipe.fluidSatisfied(a, inputTankA.getFluid())
                && MachineRecipe.fluidSatisfied(b, inputTankB.getFluid());
        if (!a.isEmpty()) (straight ? inputTankA : inputTankB).drain(a, FluidAction.EXECUTE);
        if (!b.isEmpty()) (straight ? inputTankB : inputTankA).drain(b, FluidAction.EXECUTE);
    }

    @Override protected FluidStack exportSavedTank1() { return inputTankA.getFluid().copy(); }
    @Override protected FluidStack exportSavedTank2() { return inputTankB.getFluid().copy(); }

    @Override protected void importSavedTanks(FluidStack a, FluidStack b) {
        resizeTanks();
        inputTankA.setFluid(a.copy());
        inputTankB.setFluid(b.copy());
    }

    @Override protected void writeSavedExtra(CompoundTag tag) {
        tag.putBoolean("LiquidMatter", liquidMatterMode);
        tag.putInt("MatterMass", matterMass);
        if (level != null) {
            tag.put("OutputA", outputTankA.writeToNBT(level.registryAccess(), new CompoundTag()));
            tag.put("OutputB", outputTankB.writeToNBT(level.registryAccess(), new CompoundTag()));
        }
    }

    @Override protected void readSavedExtra(CompoundTag tag) {
        liquidMatterMode = tag.getBoolean("LiquidMatter");
        matterMass = Math.max(0, tag.getInt("MatterMass"));
        if (level != null) {
            outputTankA.readFromNBT(level.registryAccess(), tag.getCompound("OutputA"));
            outputTankB.readFromNBT(level.registryAccess(), tag.getCompound("OutputB"));
        }
    }

    @Override public void saveToItemStack(ItemStack stack) {
        super.saveToItemStack(stack);
        List<ItemStack> upgrades = new ArrayList<>();
        for (int i = 0; i < 4; i++) upgrades.add(upgradeInventory.getStackInSlot(i).copy());
        CompoundTag extra = new CompoundTag();
        writeSavedExtra(extra);
        stack.set(SCDataComponents.SAVED_MACHINE.get(), SCDataComponents.SavedMachineData.of(
                powerOn, redstoneMode, energyStored, upgrades, exportSavedTank1(), exportSavedTank2(), extra));
    }

    @Override public void applyPlacedFromItem(ItemStack stack) {
        super.applyPlacedFromItem(stack);
        setPowerOn(false);
        markDirtyAndSync();
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Inventory", itemInventory.serializeNBT(registries));
        for (int i = 0; i < 4; i++)
            tag.put("Tank" + i, tanks[i].writeToNBT(registries, new CompoundTag()));
        tag.putInt("Progress", progress);
        tag.putInt("Total", total);
        tag.putInt("Heat", heat);
        tag.putInt("HeatTicks", heatTicks);
        tag.putInt("MatterMass", matterMass);
        tag.putBoolean("LiquidMatter", liquidMatterMode);
        tag.putBoolean("Cooling", coolingDown);
        tag.putBoolean("Overheated", overheatedThisRun);
        tag.putFloat("StoredXp", storedXp);
        tag.putInt("PlantOffX", plantOffX);
        tag.putInt("PlantOffZ", plantOffZ);
        tag.putBoolean("PlantShowing", plantShowing);
        tag.putBoolean("KeepWarm", keepWarm);
        tag.putInt("PlantTrees", plantTreeCount);
        tag.putString("Recipe", recipeId);
        for (int i = 0; i < 2; i++) {
            tag.putInt("Smelt" + i, smeltProgress[i]);
            tag.putString("SmeltId" + i, smeltIds[i]);
        }
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        resizeTanks();
        if (tag.contains("Inventory")) BlockEntityEnergyBase.deserializeFixedInventory(itemInventory, registries, tag.getCompound("Inventory"));
        for (int i = 0; i < 4; i++)
            tanks[i].readFromNBT(registries, tag.getCompound("Tank" + i));
        progress = Math.max(0, tag.getInt("Progress"));
        total = Math.max(1, tag.getInt("Total"));
        heat = Math.clamp(tag.getInt("Heat"), 0, 100);
        heatTicks = Math.max(0, tag.getInt("HeatTicks"));
        matterMass = Math.max(0, tag.getInt("MatterMass"));
        liquidMatterMode = tag.getBoolean("LiquidMatter");
        coolingDown = tag.getBoolean("Cooling") && heat > 70;
        overheatedThisRun = tag.getBoolean("Overheated");
        storedXp = Math.max(0.0F, tag.getFloat("StoredXp"));
        plantOffX = Math.clamp(tag.getInt("PlantOffX"), -4, 4);
        plantOffZ = Math.clamp(tag.getInt("PlantOffZ"), -4, 4);
        plantShowing = tag.getBoolean("PlantShowing");
        keepWarm = tag.getBoolean("KeepWarm");
        plantTreeCount = Math.clamp(tag.getInt("PlantTrees"), 0, 99);
        recipeId = tag.getString("Recipe");
        for (int i = 0; i < 2; i++) {
            smeltProgress[i] = Math.max(0, tag.getInt("Smelt" + i));
            smeltIds[i] = tag.getString("SmeltId" + i);
        }
    }

    // Integration assumptions requiring the omitted project sources:
    // SCCapabilities.EU_ITEM exposes extractEnergy(long, boolean).
    // SCFluids.source returns a holder and SavedMachineData exposes powerOn().
    // harvest changes the cut state and does not independently spawn latex.
    // Compilation and GameTests were not run in this read-only session.
}
