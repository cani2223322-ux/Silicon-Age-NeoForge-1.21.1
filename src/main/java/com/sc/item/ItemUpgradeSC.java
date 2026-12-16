package com.sc.item;

import com.sc.machine.UpgradeType;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public class ItemUpgradeSC extends Item {

    private final UpgradeType upgradeType;

    public ItemUpgradeSC(UpgradeType upgradeType, Properties properties) {
        super(properties);
        this.upgradeType = Objects.requireNonNull(upgradeType, "upgradeType");
    }

    public UpgradeType getUpgradeType() {
        return upgradeType;
    }

    @Nullable
    public static UpgradeType typeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        return stack.getItem() instanceof ItemUpgradeSC upg ? upg.getUpgradeType() : null;
    }
}
