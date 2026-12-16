package com.sc.item;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

import java.util.List;
import java.util.Optional;

public class ItemFluidFilterSC extends Item {
    private static final int MAX_ENTRIES = 5;

    public ItemFluidFilterSC() {
        super(new Properties().stacksTo(1));
    }

    public static boolean isBlacklist(ItemStack filter) {
        return ItemItemFilterSC.isBlacklist(filter);
    }

    public static void setBlacklist(ItemStack filter, boolean bl) {
        ItemItemFilterSC.setBlacklist(filter, bl);
    }

    public static List<ResourceLocation> getEntries(ItemStack filter) {
        return ItemItemFilterSC.readEntries(filter, "Fluids", MAX_ENTRIES);
    }

    public static boolean toggleFluid(ItemStack filter, Fluid fluid) {
        if (!(filter.getItem() instanceof ItemFluidFilterSC)) {
            return false;
        }
        return ItemItemFilterSC.toggleId(filter, "Fluids",
                BuiltInRegistries.FLUID.getKey(fluid), getEntries(filter), MAX_ENTRIES);
    }

    public static boolean matches(ItemStack filter, FluidStack candidate) {
        if (filter.isEmpty()) {
            return true;
        }
        if (candidate.isEmpty()) {
            return false;
        }

        boolean blacklist = isBlacklist(filter);
        List<ResourceLocation> entries = getEntries(filter);
        if (!blacklist && entries.isEmpty()) {
            return true;
        }

        boolean found = entries.contains(BuiltInRegistries.FLUID.getKey(candidate.getFluid()));
        return blacklist ? !found : found;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player,
                                                   InteractionHand hand) {
        ItemStack filter = player.getItemInHand(hand);

        if (player.isShiftKeyDown()) {
            if (!level.isClientSide) {
                boolean bl = !isBlacklist(filter);
                setBlacklist(filter, bl);
                player.displayClientMessage(Component.literal(
                        bl ? "Режим: чёрный список" : "Режим: белый список"), true);
            }
            return InteractionResultHolder.sidedSuccess(filter, level.isClientSide);
        }

        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(filter);
        }

        Optional<FluidStack> contained = FluidUtil.getFluidContained(player.getOffhandItem());
        if (contained.isEmpty() || contained.get().isEmpty()) {
            return InteractionResultHolder.pass(filter);
        }

        if (!level.isClientSide) {
            FluidStack fluid = contained.get();
            ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid.getFluid());
            boolean removing = getEntries(filter).contains(id);

            if (toggleFluid(filter, fluid.getFluid())) {
                player.displayClientMessage(Component.literal(
                        removing ? "Удалено: " : "Добавлено: ")
                        .append(fluid.getHoverName()), true);
            } else {
                player.displayClientMessage(Component.literal(
                        "Фильтр заполнен (" + MAX_ENTRIES + ")"), true);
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
        tooltip.add(Component.literal("Жидкости: " + entries.size() + "/" + MAX_ENTRIES));

        if (entries.isEmpty()) {
            tooltip.add(Component.literal("Без ограничений"));
        }
        for (ResourceLocation id : entries) {
            tooltip.add(Component.literal(" • " + id));
        }

        tooltip.add(Component.literal("ПКМ — добавить или убрать жидкость из второй руки"));
        tooltip.add(Component.literal("Shift + ПКМ — сменить режим"));
    }
}
