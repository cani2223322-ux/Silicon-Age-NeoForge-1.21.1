package com.sc.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class ItemItemFilterSC extends Item {
    private final boolean advanced;

    public ItemItemFilterSC(boolean advanced) {
        super(new Properties().stacksTo(1));
        this.advanced = advanced;
    }

    public boolean isAdvanced() {
        return advanced;
    }

    private int maxEntries() {
        return advanced ? 10 : 5;
    }

    public static boolean isBlacklist(ItemStack filter) {
        return filter.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getBoolean("Blacklist");
    }

    public static void setBlacklist(ItemStack filter, boolean bl) {
        CustomData.update(DataComponents.CUSTOM_DATA, filter,
                tag -> tag.putBoolean("Blacklist", bl));
    }

    static List<ResourceLocation> readEntries(ItemStack filter, String key, int limit) {
        ListTag list = filter.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY)
                .copyTag().getList(key, Tag.TAG_STRING);
        List<ResourceLocation> entries = new ArrayList<>();

        for (int i = 0; i < list.size() && entries.size() < limit; i++) {
            ResourceLocation id = ResourceLocation.tryParse(list.getString(i));
            if (id != null && !entries.contains(id)) {
                entries.add(id);
            }
        }
        return entries;
    }

    static boolean toggleId(ItemStack filter, String key, ResourceLocation id,
                            List<ResourceLocation> entries, int limit) {
        if (!entries.remove(id)) {
            if (entries.size() >= limit) {
                return false;
            }
            entries.add(id);
        }

        ListTag list = new ListTag();
        for (ResourceLocation entry : entries) {
            list.add(StringTag.valueOf(entry.toString()));
        }
        CustomData.update(DataComponents.CUSTOM_DATA, filter, tag -> tag.put(key, list));
        return true;
    }

    public static List<ResourceLocation> getEntries(ItemStack filter) {
        int limit = filter.getItem() instanceof ItemItemFilterSC item
                ? item.maxEntries() : 5;
        return readEntries(filter, "Items", limit);
    }

    public static boolean toggleEntry(ItemStack filter, Item item) {
        if (!(filter.getItem() instanceof ItemItemFilterSC type)) {
            return false;
        }
        return toggleId(filter, "Items", BuiltInRegistries.ITEM.getKey(item),
                getEntries(filter), type.maxEntries());
    }

    public static boolean matches(ItemStack filter, ItemStack candidate) {
        if (filter.isEmpty() || candidate.isEmpty()) {
            return filter.isEmpty();
        }

        boolean blacklist = isBlacklist(filter);
        List<ResourceLocation> entries = getEntries(filter);
        if (!blacklist && entries.isEmpty()) {
            return true;
        }

        boolean found = entries.contains(BuiltInRegistries.ITEM.getKey(candidate.getItem()));
        return blacklist ? !found : found;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                   InteractionHand hand) {
        ItemStack filter = player.getItemInHand(hand);
        ItemStack other = player.getOffhandItem();

        if (!player.isShiftKeyDown()
                && (hand != InteractionHand.MAIN_HAND || other.isEmpty())) {
            return InteractionResultHolder.pass(filter);
        }

        if (!level.isClientSide) {
            if (player.isShiftKeyDown()) {
                boolean bl = !isBlacklist(filter);
                setBlacklist(filter, bl);
                player.displayClientMessage(Component.literal(
                        bl ? "Режим: чёрный список" : "Режим: белый список"), true);
            } else {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(other.getItem());
                boolean removing = getEntries(filter).contains(id);

                if (toggleEntry(filter, other.getItem())) {
                    player.displayClientMessage(Component.literal(
                            removing ? "Удалено: " : "Добавлено: ")
                            .append(other.getHoverName()), true);
                } else {
                    player.displayClientMessage(Component.literal(
                            "Фильтр заполнен (" + maxEntries() + ")"), true);
                }
            }
        }

        return InteractionResultHolder.sidedSuccess(filter, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        List<ResourceLocation> entries = getEntries(stack);
        tooltip.add(Component.literal(isBlacklist(stack)
                ? "Чёрный список" : "Белый список"));
        tooltip.add(Component.literal("Предметы: " + entries.size() + "/" + maxEntries()));

        if (entries.isEmpty()) {
            tooltip.add(Component.literal("Без ограничений"));
        }
        for (ResourceLocation id : entries) {
            tooltip.add(Component.literal(" • " + id));
        }

        tooltip.add(Component.literal("ПКМ — добавить или убрать предмет из второй руки"));
        tooltip.add(Component.literal("Shift + ПКМ — сменить режим"));
    }
}
