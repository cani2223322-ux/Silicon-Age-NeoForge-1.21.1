package com.sc.menu;

import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.energy.Tier;
import com.sc.network.ISyncedMenuSC;
import com.sc.network.SCNetwork;
import com.sc.registry.SCSounds;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import org.jetbrains.annotations.Nullable;

/**
 * Compact no-inventory configuration menu for Transformer blocks (LV<->MV .. XV<->SV).
 * Syncs power, redstone, mode, amperage limit, circuit breaker, 6-face roles, live EU/t telemetry,
 * and connected neighbor descriptions for the interactive rotatable 3D cube in TransformerScreen.
 */
public class TransformerMenu extends AbstractContainerMenu implements ISyncedMenuSC {

    public static final int BTN_TOGGLE_MODE = 10;
    public static final int BTN_SET_AMP = 11;
    public static final int BTN_TOGGLE_BREAKER = 12;
    public static final int BTN_CYCLE_SIDE = 13;
    public static final int BTN_RESET_SIDES = 14;

    private static final int STATE_SIZE = 15;
    private static final double MAX_DISTANCE_SQR = 64.0D;

    private final Inventory playerInv;
    private final BlockPos pos;
    private final @Nullable BlockEntityTransformerSC be;

    private @Nullable long[] lastSentState;
    private @Nullable List<String> lastSentStrings;

    private long[] syncedState = new long[STATE_SIZE];
    private List<String> syncedNeighbors = List.of(
            "Не подключено|0", "Не подключено|0", "Не подключено|0",
            "Не подключено|0", "Не подключено|0", "Не подключено|0"
    );

    public TransformerMenu(
            MenuType<?> menuType, int containerId, Inventory playerInv, BlockEntityTransformerSC be
    ) {
        this(menuType, containerId, playerInv, Objects.requireNonNull(be, "be").getBlockPos(), be);
    }

    public TransformerMenu(
            MenuType<?> menuType, int containerId, Inventory playerInv, FriendlyByteBuf extraData
    ) {
        this(menuType, containerId, playerInv, extraData.readBlockPos());
    }

    private TransformerMenu(
            MenuType<?> menuType, int containerId, Inventory playerInv, BlockPos pos
    ) {
        this(
                menuType,
                containerId,
                playerInv,
                pos,
                playerInv.player.level().getBlockEntity(pos) instanceof BlockEntityTransformerSC tr
                        ? tr : null
        );
    }

    private TransformerMenu(
            MenuType<?> menuType, int containerId, Inventory playerInv,
            BlockPos pos, @Nullable BlockEntityTransformerSC be
    ) {
        super(menuType, containerId);
        this.playerInv = playerInv;
        this.pos = pos.immutable();
        this.be = be;
        if (be != null) {
            this.syncedState = captureState();
            this.syncedNeighbors = captureNeighbors();
        }
    }

    private long[] captureState() {
        long[] s = new long[STATE_SIZE];
        if (be == null) {
            return s;
        }
        Tier line = be.strongestAdjacentLineTier();
        s[0] = be.getEnergyStored();
        s[1] = be.getMaxEnergyStored();
        s[2] = be.isPowerOn() ? 1L : 0L;
        s[3] = be.getRedstoneMode();
        s[4] = be.getLowTier().ordinal();
        s[5] = be.isStepUp() ? 1L : 0L;
        s[6] = be.getAmpLimit();
        s[7] = be.isBreakerEnabled() ? 1L : 0L;
        s[8] = be.isBreakerTripped() ? 1L : 0L;
        s[9] = be.getTrippedTierOrd();
        s[10] = be.packSideRolesMask();
        s[11] = be.getLiveEuIn();
        s[12] = be.getLiveEuOut();
        s[13] = line != null ? line.ordinal() : -1L;
        s[14] = be.getFacing().ordinal();
        return s;
    }

    private List<String> captureNeighbors() {
        if (be == null) {
            return syncedNeighbors;
        }
        List<String> out = new ArrayList<>(6);
        for (Direction d : Direction.values()) {
            out.add(be.describeNeighbor(d));
        }
        return out;
    }

    @Override
    public BlockPos getMenuBlockPos() {
        return pos;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (!(playerInv.player instanceof ServerPlayer sp)
                || be == null
                || sp.containerMenu != this
                || !stillValid(sp)) {
            return;
        }
        long[] cur = captureState();
        List<String> curNeighbors = captureNeighbors();
        boolean stateChanged = !Arrays.equals(lastSentState, cur);
        boolean extrasChanged = !Objects.equals(lastSentStrings, curNeighbors);
        if (!stateChanged && !extrasChanged) {
            return;
        }
        if (stateChanged) {
            lastSentState = cur.clone();
            this.syncedState = cur;
            SCNetwork.sendMenuState(sp, containerId, cur, List.of());
        }
        if (extrasChanged) {
            lastSentStrings = List.copyOf(curNeighbors);
            this.syncedNeighbors = lastSentStrings;
            SCNetwork.sendMenuExtras(sp, containerId, curNeighbors, List.of());
        }
    }

    @Override
    public void applySyncedState(long[] values, List<SimpleFluidContent> fluids) {
        if (values != null && values.length >= STATE_SIZE) {
            syncedState = Arrays.copyOf(values, STATE_SIZE);
        }
    }

    @Override
    public void applySyncedExtras(List<String> extraStrings, List<ItemStack> ghostItems) {
        if (extraStrings != null && extraStrings.size() >= 6) {
            syncedNeighbors = List.copyOf(extraStrings.subList(0, 6));
        }
    }

    @Override
    public void handleClientButton(ServerPlayer player, BlockPos clickPos, int buttonId, int arg) {
        if (be == null || !Objects.equals(pos, clickPos) || player.containerMenu != this
                || !player.mayBuild() || player.isSpectator() || !stillValid(player)) {
            return;
        }
        switch (buttonId) {
            case SCMenuLayout.BTN_POWER -> {
                if (arg == 0) {
                    boolean next = !be.isPowerOn();
                    be.setPowerOn(next);
                    SCSounds.playPowerClick(player.serverLevel(), pos, next);
                }
            }
            case SCMenuLayout.BTN_REDSTONE -> {
                if (arg == 0) {
                    be.cycleRedstoneMode();
                    SCSounds.playPowerClick(player.serverLevel(), pos, true);
                }
            }
            case BTN_TOGGLE_MODE -> {
                be.setStepUp(!be.isBaseStepUp());
                SCSounds.playPowerClick(player.serverLevel(), pos, be.isBaseStepUp());
            }
            case BTN_SET_AMP -> {
                be.setAmpLimit(arg);
                SCSounds.playPowerClick(player.serverLevel(), pos, true);
            }
            case BTN_TOGGLE_BREAKER -> {
                be.setBreakerEnabled(!be.isBreakerEnabled());
                SCSounds.playPowerClick(player.serverLevel(), pos, be.isBreakerEnabled());
            }
            case BTN_CYCLE_SIDE -> {
                if (arg >= 0 && arg < 6) {
                    be.cycleSideRole(Direction.values()[arg]);
                    SCSounds.playPowerClick(player.serverLevel(), pos, true);
                }
            }
            case BTN_RESET_SIDES -> {
                be.resetSidesToDefault();
                SCSounds.playPowerClick(player.serverLevel(), pos, true);
            }
            default -> {
                return;
            }
        }
        be.setChanged();
        broadcastChanges();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (be != null && (be.isRemoved() || player.level() != be.getLevel())) {
            return false;
        }
        return player.distanceToSqr(Vec3.atCenterOf(pos)) <= MAX_DISTANCE_SQR;
    }

    // -------------------------------------------------------------------------
    // Synced getters for TransformerScreen
    // -------------------------------------------------------------------------

    public long getSyncedEnergy() { return syncedState[0]; }
    public long getSyncedMaxEnergy() { return Math.max(1L, syncedState[1]); }
    public boolean isSyncedPowerOn() { return syncedState[2] != 0L; }
    public int getSyncedRedstoneMode() { return (int) syncedState[3]; }
    public Tier getSyncedLowTier() { return Tier.byOrdinal((int) syncedState[4]); }
    public Tier getSyncedHighTier() { return Tier.byOrdinal(getSyncedLowTier().ordinal() + 1); }
    public boolean isSyncedStepUp() { return syncedState[5] != 0L; }
    public int getSyncedAmpLimit() { return (int) syncedState[6]; }
    public boolean isSyncedBreakerEnabled() { return syncedState[7] != 0L; }
    public boolean isSyncedBreakerTripped() { return syncedState[8] != 0L; }
    public @Nullable Tier getSyncedTrippedTier() {
        return syncedState[9] < 0L ? null : Tier.byOrdinal((int) syncedState[9]);
    }
    public int getSyncedSideMask() { return (int) syncedState[10]; }
    public int getSyncedSideRole(Direction d) {
        return BlockEntityTransformerSC.unpackSideRole(getSyncedSideMask(), d);
    }
    public long getSyncedEuIn() { return syncedState[11]; }
    public long getSyncedEuOut() { return syncedState[12]; }
    public @Nullable Tier getSyncedLineTier() {
        return syncedState[13] < 0L ? null : Tier.byOrdinal((int) syncedState[13]);
    }
    public Direction getSyncedFacing() {
        int ord = (int) syncedState[14];
        return ord >= 0 && ord < 6 ? Direction.values()[ord] : Direction.NORTH;
    }
    public Tier getSyncedInputTier() {
        return isSyncedStepUp() ? getSyncedLowTier() : getSyncedHighTier();
    }
    public Tier getSyncedOutputTier() {
        return isSyncedStepUp() ? getSyncedHighTier() : getSyncedLowTier();
    }
    public String getSyncedNeighbor(Direction d) {
        int i = d.ordinal();
        return i >= 0 && i < syncedNeighbors.size() ? syncedNeighbors.get(i) : "Не подключено|0";
    }
}
