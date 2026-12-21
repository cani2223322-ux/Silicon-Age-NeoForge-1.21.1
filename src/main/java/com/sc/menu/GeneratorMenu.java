package com.sc.menu;

import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class GeneratorMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int BTN_CLEAR_TANK_BASE = 10;
    public static final int BTN_CREATIVE_TIER = 15;

    private static final int ITEM_END = 3;
    private static final int UPGRADE_START = 3;
    private static final int PLAYER_START = 7;
    private static final int HOTBAR_START = 34;
    private static final int PLAYER_END = 43;

    private static final int STATE_SIZE = 22;
    private static final int TANK_COUNT = 3;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private static final Tier[] TIERS = Tier.values();
    private static final GeneratorType[] TYPES = GeneratorType.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityGeneratorSC generator;

    @Nullable
    private long[] lastSentState;

    private List<SimpleFluidContent> lastSentFluids = List.of();
    private long[] syncedState = new long[STATE_SIZE];

    private List<SimpleFluidContent> syncedFluids = List.of(
            SimpleFluidContent.EMPTY,
            SimpleFluidContent.EMPTY,
            SimpleFluidContent.EMPTY
    );

    public GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityGeneratorSC generator
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(generator, "generator").getBlockPos(),
                generator
        );
    }

    public GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                pos,
                playerInv.player.level().getBlockEntity(pos)
                        instanceof BlockEntityGeneratorSC g ? g : null
        );
    }

    private GeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityGeneratorSC generator
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.generator = generator;

        IItemHandler items = generator != null
                ? generator.getItemInventory()
                : new ItemStackHandler(3);

        IItemHandler upgrades = generator != null
                ? generator.getUpgradeInventory()
                : new ItemStackHandler(4);

        GeneratorType initialType = generator != null
                ? generator.getGeneratorType()
                : GeneratorType.COMBUSTION;

        boolean creative = initialType == GeneratorType.CREATIVE;
        if (initialType == GeneratorType.COMBUSTION
                || initialType.kind() == GeneratorType.Kind.PASSIVE
                || initialType.kind() == GeneratorType.Kind.WATER
                || initialType == GeneratorType.STEAM_TURBINE
                || initialType == GeneratorType.GAS_TURBINE
                || initialType == GeneratorType.PLASMA_GENERATOR
                || initialType == GeneratorType.THERMOELECTRIC
                || initialType == GeneratorType.FUEL_CELL
                || initialType == GeneratorType.PLASMA_REACTOR
                || initialType == GeneratorType.EXO_REACTOR
                || creative) {
            addMachineSlot(items, 0, -2000, -2000);
            addMachineSlot(items, 1, -2000, -2000);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else if (initialType == GeneratorType.WIND_TURBINE) {
            addMachineSlot(items, 0, 16, 40);
            addMachineSlot(items, 1, -2000, -2000);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else if (initialType == GeneratorType.GEOTHERMAL) {
            addMachineSlot(items, 0, 13, 30);
            addMachineSlot(items, 1, -2000, -2000);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else if (initialType == GeneratorType.RTG) {
            addMachineSlot(items, 0, 16, 36);
            addMachineSlot(items, 1, 16, 70);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else if (initialType == GeneratorType.FUSION_REACTOR) {
            addMachineSlot(items, 0, 13, 42);
            addMachineSlot(items, 1, 13, 74);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else if (initialType == GeneratorType.TOKAMAK) {
            addMachineSlot(items, 0, 15, 95);
            addMachineSlot(items, 1, 113, 95);
            addMachineSlot(items, 2, SCMenuLayout.BATTERY_X, SCMenuLayout.BATTERY_Y);
        } else {
            addMachineSlot(items, 0, 46, 40);
            addMachineSlot(items, 1, 46, 62);
            addMachineSlot(items, 2, 152, 62);
        }

        if (generator != null) {
            syncedState[4] = initialType.ordinal();
            syncedState[5] = generator.outputTier().ordinal();
            syncedState[13] = generator.getTankCapacity();
            syncedState[14] = generator.getRatedOutputEu();
            syncedState[15] = generator.getFuelPercent();
            syncedState[16] = generator.getTokamakMask();
            syncedState[17] = generator.getCellBurnRemaining();
            syncedState[18] = generator.getModuleLifeRemaining();
            syncedState[19] = generator.runningHeat(600);
            syncedState[20] = (generator.isCoolingDown() ? 1L : 0L) | (generator.hasRadShielding() ? 2L : 0L);
            Tier line = generator.strongestAdjacentLineTier();
            syncedState[21] = line != null ? line.ordinal() : -1L;
        } else {
            syncedState[14] = initialType.euPerTick();
            syncedState[15] = 100L;
            syncedState[19] = 600L;
            syncedState[21] = -1L;
        }

        for (int i = 0; i < 4; i++) {
            addMachineSlot(
                    upgrades,
                    i,
                    creative ? -2000 : SCMenuLayout.UPG_X + i * 18,
                    creative ? -2000 : SCMenuLayout.UPG_Y
            );
        }

        SCMenuLayout.addPlayerInventory(
                playerInv,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y,
                SCMenuLayout.HOTBAR_Y,
                this::addSlot
        );
    }

    private void addMachineSlot(
            IItemHandler handler,
            int index,
            int x,
            int y
    ) {
        addSlot(new SlotItemHandler(handler, index, x, y) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return generator != null && super.mayPlace(stack);
            }
        });
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();

        if (!(playerInv.player instanceof ServerPlayer sp)
                || generator == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        Tier adjLine = generator.strongestAdjacentLineTier();
        long[] state = {
                generator.getEnergyStored(),
                generator.getMaxEnergyStored(),
                generator.isPowerOn() ? 1L : 0L,
                generator.getRedstoneMode(),
                generator.getGeneratorType().ordinal(),
                generator.outputTier().ordinal(),
                generator.getIgnitionEu(),
                generator.isIgnited() ? 1L : 0L,
                (long) generator.getHeat(),
                (long) generator.getRamp(),
                generator.getLastOutputEu(),
                generator.isStructureValid() ? 1L : 0L,
                generator.getCreativeTier().ordinal(),
                generator.getTankCapacity(),
                generator.getRatedOutputEu(),
                generator.getFuelPercent(),
                (long) generator.getTokamakMask(),
                (long) generator.getCellBurnRemaining(),
                (long) generator.getModuleLifeRemaining(),
                (long) generator.runningHeat(600),
                (generator.isCoolingDown() ? 1L : 0L) | (generator.hasRadShielding() ? 2L : 0L),
                adjLine != null ? adjLine.ordinal() : -1L
        };

        List<SimpleFluidContent> fluids = List.of(
                snapshot(generator.getFuelTankA()),
                snapshot(generator.getFuelTankB()),
                snapshot(generator.getOutputTank())
        );

        if (!Arrays.equals(lastSentState, state)
                || !lastSentFluids.equals(fluids)) {
            SCNetwork.sendMenuState(sp, containerId, state, fluids);
            lastSentState = state;
            lastSentFluids = fluids;
        }
    }

    private static SimpleFluidContent snapshot(@Nullable Object tank) {
        if (tank instanceof IFluidTank fluidTank) {
            return SimpleFluidContent.copyOf(fluidTank.getFluid());
        }

        if (tank instanceof FluidStack stack) {
            return SimpleFluidContent.copyOf(stack);
        }

        if (tank instanceof SimpleFluidContent content) {
            return content;
        }

        return SimpleFluidContent.EMPTY;
    }

    @Override
    public void applySyncedState(
            long[] longs,
            List<SimpleFluidContent> fluids
    ) {
        if (!playerInv.player.level().isClientSide
                || longs == null
                || longs.length != STATE_SIZE
                || fluids == null
                || fluids.size() != TANK_COUNT
                || fluids.stream().anyMatch(Objects::isNull)) {
            return;
        }

        syncedState = longs.clone();
        syncedFluids = List.copyOf(fluids);
    }

    public long getSyncedEnergy() {
        return syncedState[0];
    }

    public long getSyncedMaxEnergy() {
        return syncedState[1];
    }

    public boolean isSyncedPowerOn() {
        return syncedState[2] == 1L;
    }

    public int getSyncedRedstoneMode() {
        long mode = syncedState[3];
        return mode >= 0L && mode <= 2L ? (int) mode : 0;
    }

    public GeneratorType getSyncedGeneratorType() {
        long ordinal = syncedState[4];

        return ordinal >= 0L && ordinal < TYPES.length
                ? TYPES[(int) ordinal]
                : GeneratorType.COMBUSTION;
    }

    public Tier getSyncedOutputTier() {
        return syncedTier(5);
    }

    public long getSyncedIgnitionEu() {
        return Math.max(0L, syncedState[6]);
    }

    public boolean isSyncedIgnited() {
        return syncedState[7] == 1L;
    }

    public int getSyncedHeat() {
        return Math.clamp(syncedState[8], 0, Integer.MAX_VALUE);
    }

    public int getSyncedRamp() {
        return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE);
    }

    public long getSyncedLastOutputEu() {
        return syncedState[10];
    }

    public boolean isSyncedStructureValid() {
        return syncedState[11] == 1L;
    }

    public Tier getSyncedCreativeTier() {
        return syncedTier(12);
    }

    public int getSyncedTankCapacity() {
        return Math.clamp(syncedState[13], 0, Integer.MAX_VALUE);
    }

    public long getSyncedRatedOutputEu() {
        long rated = syncedState[14];
        return rated > 0L ? rated : getSyncedGeneratorType().euPerTick();
    }

    public int getSyncedFuelPercent() {
        long pct = syncedState[15];
        return pct > 0L ? (int) Math.min(pct, 10_000L) : 100;
    }

    public int getSyncedTokamakMask() {
        return (int) (syncedState[16] & 0xFFL);
    }

    public int getSyncedCellBurnRemaining() {
        return Math.clamp(syncedState[17], 0, Integer.MAX_VALUE);
    }

    public int getSyncedModuleLifeRemaining() {
        return Math.clamp(syncedState[18], 0, Integer.MAX_VALUE);
    }

    public int getSyncedRunningHeat() {
        long h = syncedState[19];
        return h > 0L ? (int) Math.min(h, 1000L) : 600;
    }

    public boolean isSyncedCoolingDown() {
        return (syncedState[20] & 1L) != 0L;
    }

    public boolean isSyncedRadShielded() {
        return (syncedState[20] & 2L) != 0L;
    }

    @Nullable
    public Tier getSyncedLineTier() {
        long ord = syncedState[21];
        return ord >= 0L && ord < TIERS.length ? TIERS[(int) ord] : null;
    }

    private Tier syncedTier(int index) {
        long ordinal = syncedState[index];

        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : Tier.LV;
    }

    public FluidStack getSyncedFuelTankA() {
        return syncedFluids.get(0).copy();
    }

    public FluidStack getSyncedFuelTankB() {
        return syncedFluids.get(1).copy();
    }

    public FluidStack getSyncedOutputTank() {
        return syncedFluids.get(2).copy();
    }

    public FluidStack getSyncedTank(int index) {
        return index >= 0 && index < TANK_COUNT
                ? syncedFluids.get(index).copy()
                : FluidStack.EMPTY;
    }

    public BlockPos getBlockPos() {
        return pos;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    @Override
    public void handleClientButton(
            ServerPlayer player,
            BlockPos pos,
            int buttonId,
            int arg
    ) {
        if (generator == null
                || !this.pos.equals(pos)
                || player.containerMenu != this
                || player != playerInv.player
                || !stillValid(player)
                || player.isSpectator()
                || !player.mayBuild()
                || !player.level().mayInteract(player, this.pos)
                || (buttonId != BTN_CREATIVE_TIER && arg != 0)) {
            return;
        }

        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                generator.setPowerOn(!generator.isPowerOn());

                SCSounds.playPowerClick(
                        player.serverLevel(),
                        this.pos,
                        generator.isPowerOn()
                );
            }

            case SCMenuLayout.BTN_REDSTONE ->
                    generator.setRedstoneMode(
                            (generator.getRedstoneMode() + 1) % 3
                    );

            case BTN_CLEAR_TANK_BASE,
                 BTN_CLEAR_TANK_BASE + 1,
                 BTN_CLEAR_TANK_BASE + 2 ->
                    generator.clearTank(buttonId - BTN_CLEAR_TANK_BASE);

            case BTN_CREATIVE_TIER -> {
                if (generator.getGeneratorType() != GeneratorType.CREATIVE) {
                    return;
                }
                if (arg >= 1 && arg <= TIERS.length) {
                    generator.setCreativeTier(TIERS[arg - 1]);
                } else if (arg == 0) {
                    generator.cycleCreativeTier();
                } else {
                    return;
                }
            }

            default -> {
                return;
            }
        }

        generator.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0
                || index >= slots.size()
                || player != playerInv.player
                || !stillValid(player)) {
            return ItemStack.EMPTY;
        }

        Slot source = slots.get(index);

        if (!source.hasItem() || !source.mayPickup(player)) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = source.getItem();
        ItemStack original = stack.copy();

        boolean moved;

        if (index < PLAYER_START) {
            moved = moveItemStackTo(
                    stack,
                    PLAYER_START,
                    PLAYER_END,
                    true
            );
        } else {
            moved = moveToMachine(stack, UPGRADE_START, PLAYER_START);

            if (!moved) {
                moved = moveToMachine(stack, 0, ITEM_END);
            }

            if (!moved) {
                moved = index < HOTBAR_START
                        ? moveItemStackTo(
                                stack, HOTBAR_START, PLAYER_END, false
                        )
                        : moveItemStackTo(
                                stack, PLAYER_START, HOTBAR_START, false
                        );
            }
        }

        if (!moved || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else if (index < PLAYER_START) {
            source.set(stack.copy());
        } else {
            source.setChanged();
        }

        source.onTake(player, stack);
        return original;
    }

    private boolean moveToMachine(ItemStack stack, int start, int end) {
        boolean moved = false;

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = start; i < end && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (target.hasItem() != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                ItemStack existing = target.getItem();

                if (!existing.isEmpty()
                        && !ItemStack.isSameItemSameComponents(
                                existing, stack
                        )) {
                    continue;
                }

                int limit = Math.min(
                        target.getMaxStackSize(stack),
                        stack.getMaxStackSize()
                );

                int amount = Math.min(
                        stack.getCount(),
                        limit - existing.getCount()
                );

                if (amount <= 0) {
                    continue;
                }

                target.set(stack.copyWithCount(existing.getCount() + amount));
                stack.shrink(amount);
                moved = true;
            }
        }

        return moved;
    }

    @Override
    public boolean stillValid(Player player) {
        if (player != playerInv.player || !player.isAlive()) {
            return false;
        }

        if (player.level().isClientSide) {
            return true;
        }

        return generator != null
                && !generator.isRemoved()
                && generator.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == generator
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
