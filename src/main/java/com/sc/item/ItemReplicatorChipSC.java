package com.sc.item;

import java.util.LinkedHashSet;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

public final class ItemReplicatorChipSC extends Item {
    public static final int MAX_PATTERNS = 32;
    private static final String KEY = "Patterns";

    public ItemReplicatorChipSC(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static List<String> getPatterns(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return List.of();

        ListTag list = data.copyTag().getList(KEY, Tag.TAG_STRING);
        var patterns = new LinkedHashSet<String>();
        for (int i = 0; i < list.size() && patterns.size() < MAX_PATTERNS; i++) {
            String pattern = list.getString(i);
            if (!pattern.isBlank()) patterns.add(pattern);
        }
        return List.copyOf(patterns);
    }

    public static void setPatterns(ItemStack stack, List<String> patterns) {
        ListTag list = new ListTag();
        patterns.stream()
                .filter(s -> s != null && !s.isBlank())
                .distinct()
                .limit(MAX_PATTERNS)
                .forEach(s -> list.add(StringTag.valueOf(s)));

        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (list.isEmpty()) tag.remove(KEY);
            else tag.put(KEY, list);
        });
    }

    public static int merge(List<String> machinePatterns, ItemStack chip) {
        var machine = new LinkedHashSet<String>();
        for (String pattern : machinePatterns) {
            if (pattern != null && !pattern.isBlank()) machine.add(pattern);
        }

        var stored = new LinkedHashSet<>(getPatterns(chip));
        int before = machine.size() + stored.size();

        for (String pattern : stored) {
            if (machine.size() >= MAX_PATTERNS) break;
            machine.add(pattern);
        }
        for (String pattern : machine) {
            if (stored.size() >= MAX_PATTERNS) break;
            stored.add(pattern);
        }

        machinePatterns.clear();
        machinePatterns.addAll(machine);
        setPatterns(chip, List.copyOf(stored));
        return machine.size() + stored.size() - before;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        List<String> patterns = getPatterns(stack);
        tooltip.add(Component.literal(patterns.size() + " / " + MAX_PATTERNS)
                .withStyle(ChatFormatting.AQUA));

        int visible = flag.isAdvanced() ? patterns.size() : Math.min(5, patterns.size());
        for (int i = 0; i < visible; i++) {
            tooltip.add(Component.literal("• " + patterns.get(i))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (visible < patterns.size()) {
            tooltip.add(Component.literal("+" + (patterns.size() - visible))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
