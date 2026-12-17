package com.sc.menu;

import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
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
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

public class SolidFuelGeneratorMenu extends AbstractContainerMenu
        implements ISyncedMenuSC {

    private static final int FUEL_SLOT = 0;
    private static final int UPGRADE_START = 1;
    private static final int UPGRADE_END = 5;
    private static final int PLAYER_START = 5;
    private static final int HOTBAR_START = 32;
    private static final int PLAYER_END = 41;

    private static final int STATE_SIZE = 11;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private static final Tier[] TIERS = Tier.values();

    private final Inventory playerInv;
    private final BlockPos pos;

    @Nullable
    private final BlockEntitySolidFuelGeneratorSC generator;

    @Nullable
    private long[] lastSentState;

    private long[] syncedState = new long[STATE_SIZE];

    public SolidFuelGeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockEntitySolidFuelGeneratorSC generator
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                Objects.requireNonNull(generator, "generator").getBlockPos(),
                generator
        );
    }

    public SolidFuelGeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private SolidFuelGeneratorMenu(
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
                        instanceof BlockEntitySolidFuelGeneratorSC g ? g : null
        );
    }

    private SolidFuelGeneratorMenu(
            MenuType<?> menuType,
            int containerId,
            Inventory playerInv,
            BlockPos pos,
            @Nullable BlockEntitySolidFuelGeneratorSC generator
    ) {
        super(menuType, containerId);

        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.generator = generator;

        IItemHandler fuelInv = generator != null
                ? generator.getFuelInventory()
                : new ItemStackHandler(1);

        IItemHandler upgradeInv = generator != null
                ? generator.getUpgradeInventory()
                : new ItemStackHandler(4) {
                    @Override
                    public boolean isItemValid(int slot, ItemStack stack) {
                        com.sc.machine.UpgradeType t = com.sc.item.ItemUpgradeSC.typeOf(stack);
                        return t != null && t.forGenerators();
                    }
                };

        // Variant C fuel slot coordinate beside the cylindrical combustion chamber.
        addSlot(new SlotItemHandler(fuelInv, 0, 72, 36) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return BlockEntitySolidFuelGeneratorSC.getFuelTicks(stack) > 0
                        && super.mayPlace(stack);
            }
        });

        for (int i = 0; i < 4; i++) {
            addSlot(new SlotItemHandler(
                    upgradeInv,
                    i,
                    SCMenuLayout.UPG_X + i * 18,
                    SCMenuLayout.UPG_Y
            ) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return generator != null && super.mayPlace(stack);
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
                || generator == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }

        long[] state = {
                generator.getEnergyStored(),
                generator.getMaxEnergyStored(),
                generator.isPowerOn() ? 1L : 0L,
                generator.getRedstoneMode(),
                generator.outputTier().ordinal(),
                generator.getBurnTicksRemainingInt(),
                generator.getBurnTicksTotal(),
                generator.getLastOutputEu(),
                generator.effectiveOutputEuPerTick(),
                Math.round(generator.fuelConsumptionPerTick() * 1000.0D),
                generator.getBurningFuelKind()
        };

        if (!Arrays.equals(lastSentState, state)) {
            SCNetwork.sendMenuState(
                    sp,
                    containerId,
                    state,
                    List.of()
            );

            lastSentState = state;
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
                || !fluids.isEmpty()) {
            return;
        }

        syncedState = longs.clone();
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

    public Tier getSyncedOutputTier() {
        long ordinal = syncedState[4];

        return ordinal >= 0L && ordinal < TIERS.length
                ? TIERS[(int) ordinal]
                : Tier.LV;
    }

    public int getSyncedBurnRemaining() {
        return Math.clamp(syncedState[5], 0, Integer.MAX_VALUE);
    }

    public int getSyncedBurnTotal() {
        return Math.clamp(syncedState[6], 0, Integer.MAX_VALUE);
    }

    public long getSyncedLastOutputEu() {
        return syncedState[7];
    }

    public long getSyncedRatedOutput() {
        return syncedState[8] > 0L ? syncedState[8] : BlockEntitySolidFuelGeneratorSC.BASE_EU_PER_TICK;
    }

    public double getSyncedFuelMultiplier() {
        return syncedState[9] > 0L ? syncedState[9] / 1000.0D : 1.0D;
    }

    public int getSyncedBurningFuelKind() {
        return (int) syncedState[10];
    }

    public BlockPos getBlockPos() {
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
                || arg != 0) {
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

            case SCMenuLayout.BTN_REDSTONE -> {
                int nextMode = (generator.getRedstoneMode() + 1) % 3;
                generator.setRedstoneMode(nextMode);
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
            moved = moveToUpgradeSlots(stack);

            if (!moved && slots.get(FUEL_SLOT).mayPlace(stack)) {
                moved = moveItemStackTo(
                        stack,
                        FUEL_SLOT,
                        FUEL_SLOT + 1,
                        false
                );
            }

            if (!moved) {
                if (index < HOTBAR_START) {
                    moved = moveItemStackTo(
                            stack,
                            HOTBAR_START,
                            PLAYER_END,
                            false
                    );
                } else {
                    moved = moveItemStackTo(
                            stack,
                            PLAYER_START,
                            HOTBAR_START,
                            false
                    );
                }
            }
        }

        if (!moved || stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }

        if (stack.isEmpty()) {
            source.setByPlayer(ItemStack.EMPTY);
        } else {
            source.setChanged();

            // Ensure handler callbacks observe partial machine extraction.
            if (index < PLAYER_START) {
                source.set(stack.copy());
            }
        }

        source.onTake(player, stack);

        return original;
    }

    private boolean moveToUpgradeSlots(ItemStack stack) {
        boolean moved = false;

        // Merge compatible stacks before occupying empty slots.
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int i = UPGRADE_START;
                    i < UPGRADE_END && !stack.isEmpty();
                    i++) {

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

                    // Trigger upgrade recalculation after an in-place merge.
                    target.set(target.getItem().copy());
                }
            }
        }

        return moved;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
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
