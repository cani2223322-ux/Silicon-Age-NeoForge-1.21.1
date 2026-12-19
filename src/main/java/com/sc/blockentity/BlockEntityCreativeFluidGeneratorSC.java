package com.sc.blockentity;

import com.sc.block.BlockCreativeFluidGeneratorSC;
import com.sc.block.BlockFactoryPartSC.HatchBlockEntity;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.machine.PlantKind;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Creative infinite source of any Silicon Age fluid/gas (or vanilla/modded fluid).
 * Starts powerOn = false per Silicon Age standard. Supports single-fluid mode and
 * smart all-reagents mode that automatically fills every canonical tank of an adjacent factory hatch.
 */
public class BlockEntityCreativeFluidGeneratorSC extends BlockEntityBaseSC {
    public static final int MODE_SINGLE = 0;
    public static final int MODE_ALL_REAGENTS = 1;
    public static final int[] RATES_MB = {100, 1_000, 10_000, 100_000};
    public static final int PRESET_COUNT = 2 + SCFluidId.values().length; // Water, Lava + 25 SCFluids
    private static final int VIRTUAL_AMOUNT = 1_000_000_000;

    private boolean powerOn = false;
    private int mode = MODE_SINGLE;
    private int selectedPreset = 0; // 0 = Water, 1 = Lava, 2..26 = SCFluidId
    private int rateIndex = 1;      // default 1000 mB/t
    private Fluid customFluid = Fluids.WATER;
    private long lastPushedMb;

    private final ItemStackHandler bucketSlot = new ItemStackHandler(1) {
        @Override public int getSlotLimit(int slot) { return 16; }
        @Override protected void onContentsChanged(int slot) { setChanged(); }
    };

    private final IFluidHandler fluidHandler = new IFluidHandler() {
        @Override
        public int getTanks() {
            return mode == MODE_ALL_REAGENTS ? 1 + SCFluidId.values().length : 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            Fluid f = fluidForSlot(tank);
            return f == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(f, VIRTUAL_AMOUNT);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!powerOn || resource.isEmpty()) return FluidStack.EMPTY;
            if (mode == MODE_ALL_REAGENTS) {
                for (int i = 0; i < getTanks(); i++) {
                    if (fluidForSlot(i) == resource.getFluid()) {
                        return resource.copy();
                    }
                }
                return FluidStack.EMPTY;
            }
            Fluid current = getSelectedFluid();
            if (current == Fluids.EMPTY || resource.getFluid() != current) return FluidStack.EMPTY;
            return resource.copy();
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (!powerOn || maxDrain <= 0) return FluidStack.EMPTY;
            Fluid current = getSelectedFluid();
            if (current == Fluids.EMPTY) return FluidStack.EMPTY;
            return new FluidStack(current, maxDrain);
        }
    };

    public BlockEntityCreativeFluidGeneratorSC(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static Fluid presetFluid(int preset) {
        if (preset == 0) return Fluids.WATER;
        if (preset == 1) return Fluids.LAVA;
        int scIdx = preset - 2;
        SCFluidId[] all = SCFluidId.values();
        if (scIdx >= 0 && scIdx < all.length) {
            return SCFluids.source(all[scIdx]).get();
        }
        return Fluids.WATER;
    }

    public static int presetIndexOf(Fluid fluid) {
        if (fluid == Fluids.WATER) return 0;
        if (fluid == Fluids.LAVA) return 1;
        SCFluidId[] all = SCFluidId.values();
        for (int i = 0; i < all.length; i++) {
            if (SCFluids.source(all[i]).get() == fluid) {
                return 2 + i;
            }
        }
        return -1;
    }

    private Fluid fluidForSlot(int tank) {
        if (mode != MODE_ALL_REAGENTS) {
            return getSelectedFluid();
        }
        if (tank == 0) return Fluids.WATER;
        int scIdx = tank - 1;
        SCFluidId[] all = SCFluidId.values();
        if (scIdx >= 0 && scIdx < all.length) {
            return SCFluids.source(all[scIdx]).get();
        }
        return Fluids.EMPTY;
    }

    public Fluid getSelectedFluid() {
        if (selectedPreset >= 0 && selectedPreset < PRESET_COUNT) {
            return presetFluid(selectedPreset);
        }
        return customFluid == null || customFluid == Fluids.EMPTY ? Fluids.WATER : customFluid;
    }

    public FluidStack getSelectedFluidStack(int amount) {
        Fluid f = getSelectedFluid();
        return f == Fluids.EMPTY ? FluidStack.EMPTY : new FluidStack(f, Math.max(1, amount));
    }

    public IFluidHandler getFluidHandler() { return fluidHandler; }
    public ItemStackHandler getBucketSlot() { return bucketSlot; }

    public boolean isPowerOn() { return powerOn; }
    public void setPowerOn(boolean on) {
        if (this.powerOn != on) {
            this.powerOn = on;
            if (!on) lastPushedMb = 0L;
            updateLitState();
            markDirtyAndSync();
        }
    }

    public int getMode() { return mode; }
    public void setMode(int newMode) {
        int clamped = Math.clamp(newMode, MODE_SINGLE, MODE_ALL_REAGENTS);
        if (this.mode != clamped) {
            this.mode = clamped;
            markDirtyAndSync();
        }
    }

    public int getSelectedPreset() { return selectedPreset; }
    public void selectPreset(int preset) {
        int clamped = Math.clamp(preset, 0, PRESET_COUNT - 1);
        this.selectedPreset = clamped;
        this.customFluid = presetFluid(clamped);
        this.mode = MODE_SINGLE;
        markDirtyAndSync();
    }

    public void setCustomFluid(Fluid fluid) {
        if (fluid == null || fluid == Fluids.EMPTY) return;
        int idx = presetIndexOf(fluid);
        this.selectedPreset = idx;
        this.customFluid = fluid;
        this.mode = MODE_SINGLE;
        markDirtyAndSync();
    }

    public int getRateIndex() { return rateIndex; }
    public int getRateMbPerTick() { return RATES_MB[Math.clamp(rateIndex, 0, RATES_MB.length - 1)]; }
    public void cycleRate() {
        rateIndex = (rateIndex + 1) % RATES_MB.length;
        markDirtyAndSync();
    }

    public long getLastPushedMb() { return lastPushedMb; }

    private void updateLitState() {
        if (level instanceof ServerLevel sl) {
            BlockState st = getBlockState();
            if (st.hasProperty(BlockCreativeFluidGeneratorSC.LIT)
                    && st.getValue(BlockCreativeFluidGeneratorSC.LIT) != powerOn) {
                sl.setBlock(worldPosition, st.setValue(BlockCreativeFluidGeneratorSC.LIT, powerOn), 3);
            }
        }
    }

    public void serverTick() {
        if (!(level instanceof ServerLevel sl)) return;
        updateLitState();
        processBucketSlot();

        if (!powerOn) {
            lastPushedMb = 0L;
            return;
        }

        int rate = getRateMbPerTick();
        long pushedTotal = 0L;

        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            if (!sl.hasChunkAt(neighborPos)) continue;
            IFluidHandler target = sl.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, dir.getOpposite());
            if (target == null || target == fluidHandler) continue;

            if (mode == MODE_SINGLE) {
                Fluid f = getSelectedFluid();
                if (f != Fluids.EMPTY) {
                    pushedTotal += target.fill(new FluidStack(f, rate), IFluidHandler.FluidAction.EXECUTE);
                }
            } else {
                List<Fluid> list = reagentsForTarget(sl, neighborPos);
                for (Fluid f : list) {
                    if (f == Fluids.EMPTY) continue;
                    pushedTotal += target.fill(new FluidStack(f, rate), IFluidHandler.FluidAction.EXECUTE);
                }
            }
        }

        lastPushedMb = pushedTotal;
    }

    private void processBucketSlot() {
        ItemStack st = bucketSlot.getStackInSlot(0);
        if (st.isEmpty()) return;

        // If container already holds a fluid -> adopt that fluid as the selected source
        var contained = FluidUtil.getFluidContained(st);
        if (contained.isPresent() && !contained.get().isEmpty()) {
            Fluid f = contained.get().getFluid();
            if (f != getSelectedFluid() || mode != MODE_SINGLE) {
                setCustomFluid(f);
            }
            return;
        }

        // If empty fluid container (bucket / cell / portable tank) -> fill it infinitely with selected fluid
        Fluid selected = getSelectedFluid();
        if (selected == Fluids.EMPTY) return;
        ItemStack single = st.copyWithCount(1);
        var filled = FluidUtil.tryFillContainer(single, fluidHandler, Integer.MAX_VALUE, null, true);
        if (filled.isSuccess() && !filled.getResult().isEmpty() && st.getCount() == 1) {
            bucketSlot.setStackInSlot(0, filled.getResult());
        }
    }

    private static List<Fluid> reagentsForTarget(ServerLevel level, BlockPos targetPos) {
        if (level.getBlockEntity(targetPos) instanceof HatchBlockEntity hatch) {
            BlockEntityFactoryControllerSC ctl = hatch.resolveController();
            if (ctl != null && ctl.isFormed()) {
                return factoryReagents(ctl.getPlantKind());
            }
        }
        List<Fluid> all = new ArrayList<>(1 + SCFluidId.values().length);
        all.add(Fluids.WATER);
        for (SCFluidId id : SCFluidId.values()) {
            all.add(SCFluids.source(id).get());
        }
        return all;
    }

    private static List<Fluid> factoryReagents(PlantKind kind) {
        return switch (kind) {
            case ORES, ORES_ADV -> List.of(Fluids.WATER);
            case CHEMISTRY -> List.of(Fluids.WATER);
            case ELECTRONICS -> List.of(
                    SCFluids.source(SCFluidId.OXYGEN).get(),
                    SCFluids.source(SCFluidId.ARGON).get(),
                    SCFluids.source(SCFluidId.PHOTORESIST).get(),
                    SCFluids.source(SCFluidId.DEVELOPER).get(),
                    SCFluids.source(SCFluidId.HF).get(),
                    SCFluids.source(SCFluidId.HCL).get(),
                    SCFluids.source(SCFluidId.BCL3).get(),
                    SCFluids.source(SCFluidId.PH3).get(),
                    SCFluids.source(SCFluidId.ASH3).get()
            );
            case ELECTRONICS_ADV -> List.of(
                    SCFluids.source(SCFluidId.OXYGEN).get(),
                    SCFluids.source(SCFluidId.ARGON).get(),
                    SCFluids.source(SCFluidId.PHOTORESIST).get(),
                    SCFluids.source(SCFluidId.DEVELOPER).get(),
                    SCFluids.source(SCFluidId.HF).get(),
                    SCFluids.source(SCFluidId.HCL).get(),
                    SCFluids.source(SCFluidId.BCL3).get(),
                    SCFluids.source(SCFluidId.PH3).get(),
                    SCFluids.source(SCFluidId.ASH3).get(),
                    SCFluids.source(SCFluidId.KRYPTON).get()
            );
            case CHEMISTRY_ADV -> {
                List<Fluid> list = new ArrayList<>(1 + SCFluidId.values().length);
                list.add(Fluids.WATER);
                for (SCFluidId id : SCFluidId.values()) {
                    list.add(SCFluids.source(id).get());
                }
                yield list;
            }
        };
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("PowerOn", powerOn);
        tag.putInt("Mode", mode);
        tag.putInt("Preset", selectedPreset);
        tag.putInt("RateIdx", rateIndex);
        ResourceLocation key = BuiltInRegistries.FLUID.getKey(getSelectedFluid());
        if (key != null) {
            tag.putString("FluidId", key.toString());
        }
        tag.put("BucketSlot", bucketSlot.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        powerOn = tag.getBoolean("PowerOn");
        mode = Math.clamp(tag.getInt("Mode"), MODE_SINGLE, MODE_ALL_REAGENTS);
        selectedPreset = tag.contains("Preset") ? Math.clamp(tag.getInt("Preset"), -1, PRESET_COUNT - 1) : 0;
        rateIndex = tag.contains("RateIdx") ? Math.clamp(tag.getInt("RateIdx"), 0, RATES_MB.length - 1) : 1;
        if (tag.contains("FluidId")) {
            ResourceLocation rl = ResourceLocation.tryParse(tag.getString("FluidId"));
            if (rl != null) {
                Fluid f = BuiltInRegistries.FLUID.get(rl);
                if (f != Fluids.EMPTY) {
                    customFluid = f;
                }
            }
        }
        if (tag.contains("BucketSlot")) {
            bucketSlot.deserializeNBT(registries, tag.getCompound("BucketSlot"));
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Nullable
    public static BlockEntityCreativeFluidGeneratorSC cast(@Nullable Object be) {
        return be instanceof BlockEntityCreativeFluidGeneratorSC c ? c : null;
    }
}
