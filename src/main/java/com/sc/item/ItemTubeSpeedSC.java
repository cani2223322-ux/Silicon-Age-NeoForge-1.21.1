package com.sc.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ItemTubeSpeedSC extends Item {
    public static final int ITEMS_PER_UPGRADE = 4, MAX_ITEMS = 64;

    public ItemTubeSpeedSC() {
        super(new Properties().stacksTo(15));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal(
                "+" + ITEMS_PER_UPGRADE + " предмета за операцию передачи"));
        tooltip.add(Component.literal(
                "Максимум: " + MAX_ITEMS + " предмета за операцию"));
    }
}
