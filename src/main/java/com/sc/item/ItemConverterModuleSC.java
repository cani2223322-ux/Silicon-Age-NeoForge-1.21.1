package com.sc.item;

import java.util.List;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

public class ItemConverterModuleSC extends Item {

    public enum Kind {
        AMPLIFIER("converter_module_amplifier", "amplifier", 3),
        EFFICIENCY("converter_module_efficiency", "efficiency", 2),
        CARD_MEKANISM("converter_module_card_mekanism", "card_mekanism", 1),
        CARD_GALACTICRAFT(
                "converter_module_card_galacticraft",
                "card_galacticraft",
                1
        );

        private final String id;
        private final String shortKey;
        private final int maxEffective;

        Kind(String id, String shortKey, int maxEffective) {
            this.id = id;
            this.shortKey = shortKey;
            this.maxEffective = maxEffective;
        }

        public String id() {
            return id;
        }

        public String shortKey() {
            return shortKey;
        }

        public int maxEffective() {
            return maxEffective;
        }
    }

    private final Kind kind;

    public ItemConverterModuleSC(Kind kind, Item.Properties properties) {
        super(properties.stacksTo(16));
        this.kind = Objects.requireNonNull(kind);
    }

    public Kind getKind() {
        return kind;
    }

    @Nullable
    public static Kind kindOf(ItemStack stack) {
        return stack.getItem() instanceof ItemConverterModuleSC module
                ? module.getKind()
                : null;
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag
    ) {
        super.appendHoverText(stack, context, tooltip, flag);

        tooltip.add(Component.translatable(
                "sc.converter.module." + kind.shortKey()
        ));

        tooltip.add(Component.translatable(
                "sc.converter.module.max_effective",
                kind.maxEffective()
        ));
    }
}
