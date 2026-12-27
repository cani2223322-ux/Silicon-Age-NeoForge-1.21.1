package com.sc.item;

import com.sc.capability.SCCapabilities;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.EuCharge;
import com.sc.config.SCConfig;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

public class ItemBatterySC extends Item implements IEnergyItemSC {

    public enum BatteryTier {
        LV("battery_lv", Tier.LV, 40_000L, 32),
        MV("battery_mv", Tier.MV, 400_000L, 128),
        HV("battery_hv", Tier.HV, 4_000_000L, 512),
        EV("battery_ev", Tier.EV, 40_000_000L, 2_048),
        QV("battery_qv", Tier.QV, 400_000_000L, 8_192),
        XV("battery_xv", Tier.XV, 4_000_000_000L, 32_768),
        SV("battery_sv", Tier.SV, 16_000_000_000L, 131_072);

        private final String id;
        private final Tier tier;
        private final long capacity;
        private final int rate;

        BatteryTier(String id, Tier tier, long capacity, int rate) {
            this.id = id;
            this.tier = tier;
            this.capacity = capacity;
            this.rate = rate;
        }

        public String id() {
            return id;
        }

        public Tier tier() {
            return tier;
        }

        public long capacity() {
            return capacity;
        }

        public int rate() {
            return rate;
        }
    }

    public static final int MODE_OFF = 0;
    public static final int MODE_ARMOR = 1;
    public static final int MODE_HELD = 2;
    public static final int MODE_ALL = 3;

    private static final String MODE_KEY = "BatteryMode";
    private static final String FE_CREDIT_KEY = "BatteryFeCredit";
    private static final EuCharge EMPTY_CHARGE = new EuCharge(0L, 0L);

    private final BatteryTier batteryTier;

    public ItemBatterySC(BatteryTier batteryTier, Item.Properties properties) {
        super(properties.stacksTo(1));
        this.batteryTier = Objects.requireNonNull(batteryTier);
    }

    public BatteryTier getBatteryTier() {
        return batteryTier;
    }

    @Override
    public Tier getTier(ItemStack stack) {
        return batteryTier.tier();
    }

    @Override
    public long getEnergy(ItemStack stack) {
        EuCharge charge = stack.getOrDefault(
                SCDataComponents.EU_CHARGE.get(),
                EMPTY_CHARGE
        );

        return Math.clamp(charge.energy(), 0L, getMaxEnergy(stack));
    }

    @Override
    public long getMaxEnergy(ItemStack stack) {
        EuCharge charge = stack.getOrDefault(
                SCDataComponents.EU_CHARGE.get(),
                EMPTY_CHARGE
        );

        return charge.capacityOverride() > 0L
                ? charge.capacityOverride()
                : batteryTier.capacity();
    }

    private void setEnergy(ItemStack stack, long energy) {
        EuCharge previous = stack.getOrDefault(
                SCDataComponents.EU_CHARGE.get(),
                EMPTY_CHARGE
        );

        stack.set(
                SCDataComponents.EU_CHARGE.get(),
                new EuCharge(
                        Math.clamp(energy, 0L, getMaxEnergy(stack)),
                        previous.capacityOverride()
                )
        );
    }

    @Override
    public long charge(
            ItemStack stack,
            long maxReceive,
            Tier chargerTier,
            boolean simulate
    ) {
        if (stack.getCount() != 1
                || maxReceive <= 0L
                || chargerTier == null
                || chargerTier.ordinal() < batteryTier.tier().ordinal()) {
            return 0L;
        }

        long stored = getEnergy(stack);
        long accepted = Math.min(maxReceive, getMaxEnergy(stack) - stored);

        if (!simulate && accepted > 0L) {
            setEnergy(stack, stored + accepted);
        }

        return accepted;
    }

    @Override
    public long discharge(
            ItemStack stack,
            long maxExtract,
            Tier targetTier,
            boolean simulate
    ) {
        if (stack.getCount() != 1
                || maxExtract <= 0L
                || targetTier == null
                || targetTier.ordinal() < batteryTier.tier().ordinal()) {
            return 0L;
        }

        long stored = getEnergy(stack);
        long extracted = Math.min(maxExtract, stored);

        if (!simulate && extracted > 0L) {
            setEnergy(stack, stored - extracted);
        }

        return extracted;
    }

    public static int getMode(ItemStack stack) {
        CustomData data = stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        int mode = data.copyTag().getInt(MODE_KEY);
        return mode >= MODE_OFF && mode <= MODE_ALL ? mode : MODE_OFF;
    }

    public static void setMode(ItemStack stack, int mode) {
        int normalized = mode >= MODE_OFF && mode <= MODE_ALL
                ? mode
                : MODE_OFF;

        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> tag.putInt(MODE_KEY, normalized)
        );
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        if (!player.isShiftKeyDown()) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            int mode = (getMode(stack) + 1) % 4;
            setMode(stack, mode);

            player.displayClientMessage(
                    Component.translatable(
                            "sc.battery.modeset",
                            Component.translatable("sc.battery.mode." + mode)
                    ),
                    true
            );
        }

        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void inventoryTick(
            ItemStack stack,
            Level level,
            Entity entity,
            int slotId,
            boolean isSelected
    ) {
        if (level.isClientSide
                || stack.getCount() != 1
                || level.getGameTime() % 10L != 0L
                || !(entity instanceof Player player)) {
            return;
        }

        int mode = getMode(stack);

        if (mode == MODE_OFF) {
            return;
        }

        long stored = getEnergy(stack);

        if (stored <= 0L) {
            return;
        }

        long budget = Math.min(stored, (long) batteryTier.rate() * 10L);
        long remaining = budget;

        Set<ItemStack> visited = Collections.newSetFromMap(
                new IdentityHashMap<>()
        );

        visited.add(stack);

        if (mode == MODE_ARMOR || mode == MODE_ALL) {
            for (ItemStack target : player.getInventory().armor) {
                if (remaining <= 0L) {
                    break;
                }

                remaining -= transfer(stack, target, remaining, visited);
            }
        }

        if (mode == MODE_HELD) {
            remaining -= transfer(
                    stack,
                    player.getMainHandItem(),
                    remaining,
                    visited
            );

            remaining -= transfer(
                    stack,
                    player.getOffhandItem(),
                    remaining,
                    visited
            );

            for (int i = 0; i < 9 && remaining > 0L; i++) {
                remaining -= transfer(
                        stack,
                        player.getInventory().items.get(i),
                        remaining,
                        visited
                );
            }
        } else if (mode == MODE_ALL) {
            remaining -= transfer(
                    stack,
                    player.getOffhandItem(),
                    remaining,
                    visited
            );

            for (ItemStack target : player.getInventory().items) {
                if (remaining <= 0L) {
                    break;
                }

                remaining -= transfer(stack, target, remaining, visited);
            }
        }

        long spent = budget - remaining;

        if (spent > 0L) {
            setEnergy(stack, stored - spent);
        }
    }

    private long transfer(
            ItemStack source,
            ItemStack target,
            long remaining,
            Set<ItemStack> visited
    ) {
        if (remaining <= 0L
                || target.isEmpty()
                || target == source
                || target.getItem() instanceof ItemBatterySC
                || !visited.add(target)) {
            return 0L;
        }

        IEnergyItemSC cap = target.getCapability(SCCapabilities.EU_ITEM);

        if (cap != null) {
            long accepted = cap.charge(
                    target,
                    remaining,
                    batteryTier.tier(),
                    false
            );

            return Math.clamp(accepted, 0L, remaining);
        }

        IEnergyStorage storage = target.getCapability(
                Capabilities.EnergyStorage.ITEM
        );

        if (storage == null || !storage.canReceive()) {
            return 0L;
        }

        return transferFe(source, storage, remaining);
    }

    private static long transferFe(
            ItemStack source,
            IEnergyStorage storage,
            long remaining
    ) {
        double ratio = SCConfig.converterFePerEu();

        if (!Double.isFinite(ratio) || ratio <= 0.0D) {
            return 0L;
        }

        CustomData data = source.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        // Остаток уже оплаченной энергии после дробного преобразования.
        double credit = data.copyTag().getDouble(FE_CREDIT_KEY);

        if (!Double.isFinite(credit) || credit < 0.0D) {
            credit = 0.0D;
        }

        double available = remaining * ratio + credit;
        int offered = (int) Math.min(Integer.MAX_VALUE, Math.floor(available));

        if (offered <= 0) {
            return 0L;
        }

        int received = Math.clamp(
                storage.receiveEnergy(offered, false),
                0,
                offered
        );

        if (received <= 0) {
            return 0L;
        }

        double unpaid = Math.max(0.0D, received - credit);
        long spent = Math.clamp(
                (long) Math.ceil(unpaid / ratio),
                0L,
                remaining
        );

        double nextCredit = Math.max(
                0.0D,
                credit + spent * ratio - received
        );

        if (nextCredit != credit) {
            CustomData.update(
                    DataComponents.CUSTOM_DATA,
                    source,
                    tag -> {
                        if (nextCredit > 0.0D) {
                            tag.putDouble(FE_CREDIT_KEY, nextCredit);
                        } else {
                            tag.remove(FE_CREDIT_KEY);
                        }
                    }
            );
        }

        return spent;
    }

    public static int getChargeStep(ItemStack stack) {
        if (!(stack.getItem() instanceof ItemBatterySC battery)) {
            return 0;
        }

        long energy = battery.getEnergy(stack);
        long capacity = battery.getMaxEnergy(stack);

        if (energy <= 0L || capacity <= 0L) {
            return 0;
        }

        double fraction = (double) energy / capacity;

        if (fraction >= 0.95D) {
            return 4;
        }

        if (fraction >= 2.0D / 3.0D) {
            return 3;
        }

        return fraction >= 1.0D / 3.0D ? 2 : 1;
    }

    public static boolean isModeActive(ItemStack stack) {
        return stack.getItem() instanceof ItemBatterySC battery
                && getMode(stack) != MODE_OFF
                && battery.getEnergy(stack) > 0L;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        long capacity = getMaxEnergy(stack);

        return capacity > 0L
                ? (int) Math.round(13.0D * getEnergy(stack) / capacity)
                : 0;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        long capacity = getMaxEnergy(stack);
        float fraction = capacity > 0L
                ? (float) getEnergy(stack) / capacity
                : 0.0F;

        return Mth.hsvToRgb(fraction / 3.0F, 1.0F, 1.0F);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, tooltip, flag);

        tooltip.add(Component.literal(
                getEnergy(stack) + " / " + getMaxEnergy(stack) + " EU"
        ));

        tooltip.add(Component.translatable(
                "sc.battery.mode." + getMode(stack)
        ));
    }
}
