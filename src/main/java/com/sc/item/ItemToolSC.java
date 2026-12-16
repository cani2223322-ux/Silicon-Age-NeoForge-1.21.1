package com.sc.item;

import com.sc.machine.SCToolType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Durability-based tool item bound to a {@link SCToolType}.
 */
public class ItemToolSC extends Item {

    private final SCToolType toolType;

    public ItemToolSC(SCToolType toolType, Item.Properties properties) {
        super(properties.durability(toolType.durability()));
        this.toolType = toolType;
    }

    public SCToolType getToolType() {
        return toolType;
    }

    /**
     * Resolves the tool type of the given stack.
     *
     * @return the tool type, or {@code null} if the stack is not an {@link ItemToolSC} or is empty
     */
    @Nullable
    public static SCToolType typeOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        if (stack.getItem() instanceof ItemToolSC tool) {
            return tool.getToolType();
        }
        return null;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Item.TooltipContext context,
                                List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);

        int maxDamage = stack.getMaxDamage();
        int remaining = Math.max(0, maxDamage - stack.getDamageValue());
        tooltipComponents.add(
                Component.literal(remaining + " / " + maxDamage).withStyle(ChatFormatting.GRAY)
        );
    }
}
