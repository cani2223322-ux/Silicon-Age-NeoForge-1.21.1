package com.sc.blockentity;

import com.sc.block.BlockChargePadSC;
import com.sc.energy.Tier;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Team;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

public class BlockEntityChargePadSC extends BlockEntityEnergyStorageSC {

    private static final int CHARGE_INTERVAL = 5;

    private int chargeTicks;

    @Nullable
    private UUID ownerUuid;
    private String ownerName = "";
    private boolean ownerOnly;

    public BlockEntityChargePadSC(
            BlockEntityType<?> type,
            BlockPos pos,
            BlockState state,
            Tier tier
    ) {
        super(type, pos, state, tier);
    }

    @Override
    public boolean isChargePad() {
        return true;
    }

    @Override
    public boolean isPadOwnerOnly() {
        return ownerOnly;
    }

    public boolean hasOwner() {
        return ownerUuid != null || (ownerName != null && !ownerName.isEmpty());
    }

    public String getOwnerName() {
        return ownerName == null ? "" : ownerName;
    }

    public void setOwner(@Nullable Player player) {
        if (player == null || player instanceof FakePlayer) {
            return;
        }
        ownerUuid = player.getUUID();
        ownerName = player.getScoreboardName();
        setChanged();
    }

    public boolean isOwner(@Nullable Player player) {
        if (player == null) {
            return false;
        }
        if (ownerUuid != null) {
            return ownerUuid.equals(player.getUUID());
        }
        if (ownerName != null && !ownerName.isEmpty()
                && ownerName.equalsIgnoreCase(player.getScoreboardName())) {
            ownerUuid = player.getUUID();
            setChanged();
            return true;
        }
        return false;
    }

    public boolean isOwnerOnly() {
        return ownerOnly;
    }

    public void setOwnerOnly(boolean on) {
        if (ownerOnly == on) {
            return;
        }
        ownerOnly = on;
        if (level != null) {
            level.invalidateCapabilities(worldPosition);
        }
        markDirtyAndSync();
    }

    public boolean canAccessGui(Player player) {
        if (!ownerOnly || !hasOwner()) {
            return true;
        }
        if (player instanceof net.neoforged.neoforge.common.util.FakePlayer) {
            return false;
        }
        return isOwner(player) || player.isCreative();
    }

    @Override
    public boolean canDismantle(@Nullable Player player) {
        return player == null || canAccessGui(player);
    }

    public boolean mayCharge(Player player) {
        if (!ownerOnly || !hasOwner() || isOwner(player)) {
            return true;
        }
        if (level == null || ownerName == null || ownerName.isEmpty()) {
            return false;
        }
        PlayerTeam ownerTeam = level.getScoreboard().getPlayersTeam(ownerName);
        Team playerTeam = player.getTeam();
        return ownerTeam != null && playerTeam != null && ownerTeam.isAlliedTo(playerTeam);
    }

    private void setActive(ServerLevel level, boolean active) {
        BlockState state = getBlockState();

        if (!state.hasProperty(BlockChargePadSC.ACTIVE)
                || state.getValue(BlockChargePadSC.ACTIVE) == active) {
            return;
        }

        level.setBlock(
                worldPosition,
                state.setValue(BlockChargePadSC.ACTIVE, active),
                Block.UPDATE_CLIENTS
        );
    }

    @Override
    protected void tickPoweredOff(ServerLevel level) {
        chargeTicks = 0;
        setActive(level, false);
    }

    @Override
    protected void tickExtra(ServerLevel level) {
        if (energyStored <= 0L) {
            chargeTicks = 0;
            setActive(level, false);
            return;
        }

        if (++chargeTicks < CHARGE_INTERVAL) {
            return;
        }

        chargeTicks = 0;

        AABB area = new AABB(worldPosition.above())
                .expandTowards(0.0D, 0.5D, 0.0D);

        List<Player> players = level.getEntitiesOfClass(
                Player.class,
                area,
                player -> player.isAlive() && !player.isSpectator()
        );

        long budget = Math.min(
                energyStored,
                (long) outputTier().getVoltage() * CHARGE_INTERVAL
        );

        boolean active = false;

        for (Player player : players) {
            if (budget <= 0L || energyStored <= 0L) {
                break;
            }
            if (!mayCharge(player)) {
                continue;
            }

            long before = energyStored;
            long remainderBefore = getFeRemainder();

            budget = chargePlayer(player, budget);

            if (before != energyStored
                    || remainderBefore != getFeRemainder()) {
                active = true;
                player.getInventory().setChanged();
                player.containerMenu.broadcastChanges();
            }
        }

        setActive(level, active);
    }

    @Override
    protected void saveAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.saveAdditional(tag, registries);

        if (ownerUuid != null) {
            tag.putUUID("PadOwnerId", ownerUuid);
        }
        if (ownerName != null && !ownerName.isEmpty()) {
            tag.putString("PadOwner", ownerName);
        }
        tag.putBoolean("PadOwnerOnly", ownerOnly);
    }

    @Override
    protected void loadAdditional(
            CompoundTag tag,
            HolderLookup.Provider registries
    ) {
        super.loadAdditional(tag, registries);

        ownerUuid = tag.hasUUID("PadOwnerId") ? tag.getUUID("PadOwnerId") : null;
        ownerName = tag.getString("PadOwner");
        ownerOnly = tag.getBoolean("PadOwnerOnly");
    }

    @Override
    protected void writeSavedExtra(CompoundTag tag) {
        super.writeSavedExtra(tag);

        if (ownerOnly) {
            tag.putBoolean("PadOwnerOnly", true);
        }
    }

    @Override
    protected void readSavedExtra(CompoundTag tag) {
        super.readSavedExtra(tag);

        ownerOnly = tag.getBoolean("PadOwnerOnly");
    }

    private long chargePlayer(Player player, long budget) {
        Inventory inventory = player.getInventory();

        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();

        ItemStack activeStack = player.isUsingItem()
                ? player.getUseItem()
                : ItemStack.EMPTY;

        for (ItemStack armor : player.getArmorSlots()) {
            if (budget <= 0L || energyStored <= 0L) {
                return budget;
            }

            if (armor != activeStack) {
                budget -= chargeItem(armor, budget);
            }
        }

        if (budget > 0L && mainHand != activeStack) {
            budget -= chargeItem(mainHand, budget);
        }

        if (budget > 0L && offHand != activeStack) {
            budget -= chargeItem(offHand, budget);
        }

        /*
         * Inventory.items содержит основной инвентарь и хотбар.
         * Выбранный предмет уже обработан как mainHand.
         */
        for (ItemStack stack : inventory.items) {
            if (budget <= 0L || energyStored <= 0L) {
                break;
            }

            if (stack.isEmpty()
                    || stack == mainHand
                    || stack == offHand
                    || stack == activeStack) {
                continue;
            }

            budget -= chargeItem(stack, budget);
        }

        return budget;
    }
}
