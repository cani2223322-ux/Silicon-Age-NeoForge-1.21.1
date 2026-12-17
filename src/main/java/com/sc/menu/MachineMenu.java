package com.sc.menu;

import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.energy.Tier;
import com.sc.machine.MachineType;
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
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class MachineMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    public static final int BTN_CLEAR_TANK_BASE = 10;
    public static final int BTN_TOGGLE_MATTER_MODE = 14;
    public static final int BTN_TAKE_XP = 15;
    public static final int BTN_PLANT_X_MINUS = 20;
    public static final int BTN_PLANT_X_PLUS = 21;
    public static final int BTN_PLANT_Z_MINUS = 22;
    public static final int BTN_PLANT_Z_PLUS = 23;
    public static final int BTN_PLANT_CENTRE = 24;
    public static final int BTN_PLANT_SHOW = 25;
    public static final int BTN_TOGGLE_KEEP_WARM = 26;

    private static final int INPUT_START = 0;
    private static final int OUTPUT_START = 3;
    private static final int BATTERY_SLOT = 6;
    private static final int UPGRADE_START = 7;
    private static final int PLAYER_START = 11;
    private static final int HOTBAR_START = 38;
    private static final int PLAYER_END = 47;

    private static final int STATE_SIZE = 23;
    private static final int TANK_COUNT = 4;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private static final Tier[] TIERS = Tier.values();
    private static final MachineType[] TYPES = MachineType.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntityMachineSC machine;

    @Nullable
    private long[] lastSentState;

    private List<SimpleFluidContent> lastSentFluids = List.of();
    private List<SimpleFluidContent> syncedFluids = List.of();
    private long[] syncedState = new long[STATE_SIZE];

    public MachineMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntityMachineSC machine
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(machine, "machine").getBlockPos(),
                machine
        );
    }

    public MachineMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private MachineMenu(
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
                        instanceof BlockEntityMachineSC m ? m : null
        );
    }

    private MachineMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntityMachineSC machine
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.machine = machine;

        IItemHandler items = machine != null
                ? machine.getItemInventory()
                : new ItemStackHandler(7);

        IItemHandler upgrades = machine != null
                ? machine.getUpgradeInventory()
                : new ItemStackHandler(4);

        MachineType initialType = machine != null
                ? machine.getMachineType()
                : MachineType.ORE_WASHER;

        if (machine != null) {
            syncedState[4] = initialType.ordinal();
            syncedState[17] = -1L;
        } else {
            syncedState[17] = -1L;
        }

        boolean electricFurnace = initialType == MachineType.ELECTRIC_FURNACE;
        boolean inductionFurnace = initialType == MachineType.INDUCTION_FURNACE;
        boolean oreWasher = initialType == MachineType.ORE_WASHER;
        boolean waterPump = initialType == MachineType.WATER_PUMP;
        boolean leftColumn3x3 = !electricFurnace && !inductionFurnace && !oreWasher && !waterPump;
        boolean batteryUnderGauge = true;

        for (int i = 0; i < 3; i++) {
            final int slotIndex = i;
            int sx;
            int sy;
            if (electricFurnace) {
                sx = i == 0 ? 22 : -2000;
                sy = i == 0 ? 30 : -2000;
            } else if (inductionFurnace) {
                sx = i < 2 ? 14 + i * 20 : -2000;
                sy = i < 2 ? 29 : -2000;
            } else if (waterPump) {
                sx = -2000;
                sy = -2000;
            } else if (oreWasher) {
                sx = 46 + i * 20;
                sy = 40;
            } else {
                sx = 14 + i * 20;
                sy = 29;
            }
            addSlot(new SlotItemHandler(items, slotIndex, sx, sy) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    if (waterPump
                            || (electricFurnace && slotIndex > 0)
                            || (inductionFurnace && slotIndex > 1)) {
                        return false;
                    }
                    return super.mayPlace(stack);
                }
            });
        }

        for (int i = 0; i < 3; i++) {
            int sx;
            int sy;
            if (electricFurnace) {
                sx = i == 0 ? 22 : -2000;
                sy = i == 0 ? 89 : -2000;
            } else if (inductionFurnace) {
                sx = i < 2 ? 14 + i * 20 : -2000;
                sy = i < 2 ? 89 : -2000;
            } else if (waterPump) {
                sx = -2000;
                sy = -2000;
            } else if (oreWasher) {
                sx = 128 + i * 20;
                sy = 91;
            } else {
                sx = 14 + i * 20;
                sy = 89;
            }
            addSlot(new SlotItemHandler(
                    items, OUTPUT_START + i, sx, sy
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }
            });
        }

        int batX = batteryUnderGauge ? SCMenuLayout.BATTERY_X : 152;
        int batY = batteryUnderGauge ? SCMenuLayout.BATTERY_Y : 70;
        addSlot(new SlotItemHandler(items, BATTERY_SLOT, batX, batY) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return machine != null && super.mayPlace(stack);
            }
        });

        for (int i = 0; i < 4; i++) {
            addSlot(new SlotItemHandler(
                    upgrades,
                    i,
                    SCMenuLayout.UPG_X + i * 18,
                    SCMenuLayout.UPG_Y
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return machine != null && super.mayPlace(stack);
                }
            });
        }

        SCMenuLayout.addPlayerInventory(
                playerInv,
                SCMenuLayout.INV_X,
                SCMenuLayout.INV_Y,
                SCMenuLayout.HOTBAR_Y,
                this::addSlot
        );
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();

        if (!(playerInv.player instanceof ServerPlayer sp)
                || machine == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        Tier lineTier = machine.strongestAdjacentLineTier();
        long[] state = {
                machine.getEnergyStored(),
                machine.getMaxEnergyStored(),
                machine.isPowerOn() ? 1L : 0L,
                machine.getRedstoneMode(),
                machine.getMachineType().ordinal(),
                machine.inputTier().ordinal(),
                machine.acceptsAnyVoltage() ? 1L : 0L,
                machine.getProgressTicks(),
                machine.getTotalTicks(),
                machine.getHeat(),
                machine.isCoolingDown() ? 1L : 0L,
                machine.getEffectiveEuPerTick(),
                machine.getTankCapacity(),
                machine.getMatterMass(),
                machine.isLiquidMatterMode() ? 1L : 0L,
                Math.round(machine.getStoredXp() * 100.0F),
                machine.isWorkingNow() ? 1L : 0L,
                lineTier == null ? -1L : lineTier.ordinal(),
                machine.getPumpFacesMask(),
                machine.getPlantOffX(),
                machine.getPlantOffZ(),
                (machine.getPlantTreeCount() << 1) | (machine.isPlantShowing() ? 1L : 0L),
                machine.isKeepWarm() ? 1L : 0L
        };

        List<SimpleFluidContent> fluids = List.of(
                SimpleFluidContent.copyOf(machine.getInputTankA().getFluid()),
                SimpleFluidContent.copyOf(machine.getInputTankB().getFluid()),
                SimpleFluidContent.copyOf(machine.getOutputTankA().getFluid()),
                SimpleFluidContent.copyOf(machine.getOutputTankB().getFluid())
        );

        if (!Arrays.equals(lastSentState, state)
                || !lastSentFluids.equals(fluids)) {
            SCNetwork.sendMenuState(sp, containerId, state, fluids);

            lastSentState = state;
            lastSentFluids = fluids;
        }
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

    public MachineType getSyncedMachineType() {
        long ordinal = syncedState[4];

        return ordinal >= 0L && ordinal < TYPES.length
                ? TYPES[(int) ordinal]
                : MachineType.CRUSHER;
    }

    public Tier getSyncedInputTier() {
        long ordinal = syncedState[5];

        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : Tier.LV;
    }

    public boolean acceptsSyncedAnyVoltage() {
        return syncedState[6] == 1L;
    }

    public int getSyncedProgressTicks() {
        return Math.clamp(syncedState[7], 0, Integer.MAX_VALUE);
    }

    public int getSyncedTotalTicks() {
        return Math.clamp(syncedState[8], 0, Integer.MAX_VALUE);
    }

    public int getSyncedHeat() {
        return Math.clamp(syncedState[9], 0, Integer.MAX_VALUE);
    }

    public boolean isSyncedCoolingDown() {
        return syncedState[10] == 1L;
    }

    public long getSyncedEffectiveEuPerTick() {
        return syncedState[11];
    }

    public int getSyncedTankCapacity() {
        return Math.clamp(syncedState[12], 0, Integer.MAX_VALUE);
    }

    public long getSyncedMatterMass() {
        return syncedState[13];
    }

    public boolean isSyncedLiquidMatterMode() {
        return syncedState[14] == 1L;
    }

    public float getSyncedStoredXp() {
        return Math.max(0.0F, syncedState[15] / 100.0F);
    }

    public boolean isSyncedWorking() {
        return syncedState[16] == 1L;
    }

    @Nullable
    public Tier getSyncedLineTier() {
        long ordinal = syncedState[17];
        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : null;
    }

    public int getSyncedPumpFacesMask() {
        return (int) (syncedState[18] & 0x3FL);
    }

    public int getSyncedPlantOffX() {
        return Math.clamp(syncedState[19], -4, 4);
    }

    public int getSyncedPlantOffZ() {
        return Math.clamp(syncedState[20], -4, 4);
    }

    public boolean isSyncedPlantShowing() {
        return (syncedState[21] & 1L) != 0L;
    }

    public int getSyncedPlantTreeCount() {
        return (int) Math.clamp(syncedState[21] >> 1, 0L, 99L);
    }

    public boolean isSyncedKeepWarm() {
        return syncedState[22] == 1L;
    }

    public FluidStack getSyncedFluid(int index) {
        if (index < 0 || index >= syncedFluids.size()) {
            return FluidStack.EMPTY;
        }

        return syncedFluids.get(index).copy();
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
        if (machine == null
                || !this.pos.equals(pos)
                || player.containerMenu != this
                || player != playerInv.player
                || !stillValid(player)
                || player.isSpectator()
                || !player.mayBuild()
                || !player.level().mayInteract(player, this.pos)
                || arg != 0) {
            return;
        }

        if (buttonId >= BTN_CLEAR_TANK_BASE
                && buttonId < BTN_CLEAR_TANK_BASE + TANK_COUNT) {
            machine.clearTank(buttonId - BTN_CLEAR_TANK_BASE);
        } else {
            switch (buttonId) {
                case SCMenuLayout.BTN_POWER -> {
                    machine.setPowerOn(!machine.isPowerOn());

                    SCSounds.playPowerClick(
                            player.serverLevel(),
                            this.pos,
                            machine.isPowerOn()
                    );
                }

                case SCMenuLayout.BTN_REDSTONE ->
                        machine.setRedstoneMode(
                                (machine.getRedstoneMode() + 1) % 3
                        );

                case BTN_TOGGLE_MATTER_MODE -> {
                    if (!machine.getMachineType().isCompressor()) {
                        return;
                    }

                    machine.toggleLiquidMatterMode();
                }

                case BTN_TAKE_XP -> {
                    if (!machine.getMachineType().isSmelter()) {
                        return;
                    }

                    machine.takeXp(player);
                }

                case BTN_PLANT_X_MINUS -> machine.changePlantOffset(0, -1);
                case BTN_PLANT_X_PLUS -> machine.changePlantOffset(0, 1);
                case BTN_PLANT_Z_MINUS -> machine.changePlantOffset(1, -1);
                case BTN_PLANT_Z_PLUS -> machine.changePlantOffset(1, 1);
                case BTN_PLANT_CENTRE -> machine.centrePlant();
                case BTN_PLANT_SHOW -> machine.togglePlantShow();
                case BTN_TOGGLE_KEEP_WARM -> {
                    if (machine.getMachineType() != MachineType.INDUCTION_FURNACE) {
                        return;
                    }
                    machine.toggleKeepWarm();
                }

                default -> {
                    return;
                }
            }
        }

        machine.setChanged();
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
            moved = moveToMachineSlots(
                    stack, UPGRADE_START, PLAYER_START
            );

            if (!moved) {
                moved = moveToMachineSlots(
                        stack, BATTERY_SLOT, BATTERY_SLOT + 1
                );
            }

            if (!moved) {
                moved = moveToMachineSlots(
                        stack, INPUT_START, OUTPUT_START
                );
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

    private boolean moveToMachineSlots(
            ItemStack stack,
            int start,
            int end
    ) {
        boolean moved = false;

        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = start; i < end && !stack.isEmpty(); i++) {
                Slot target = slots.get(i);

                if (target.hasItem() != (pass == 0)
                        || !target.mayPlace(stack)) {
                    continue;
                }

                if (target.hasItem()
                        && !ItemStack.isSameItemSameComponents(
                                target.getItem(), stack
                        )) {
                    continue;
                }

                int before = stack.getCount();

                if (moveItemStackTo(stack, i, i + 1, false)
                        && stack.getCount() < before) {
                    moved = true;

                    if (pass == 0) {
                        target.set(target.getItem().copy());
                    }
                }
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

        return machine != null
                && !machine.isRemoved()
                && machine.getLevel() == player.level()
                && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == machine
                && player.distanceToSqr(Vec3.atCenterOf(pos))
                        <= MAX_DISTANCE_SQR;
    }
}
