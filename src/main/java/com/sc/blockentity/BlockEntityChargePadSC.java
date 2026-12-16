package com.sc.blockentity;

import com.sc.block.BlockChargePadSC;
import com.sc.energy.Tier;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class BlockEntityChargePadSC extends BlockEntityEnergyStorageSC {

    private static final int CHARGE_INTERVAL = 5;

    private int chargeTicks;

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
