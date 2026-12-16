package com.sc.item;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public class ItemEntangledCrystalSC extends Item {

    public static final int LIFE_MAX = 100_000;

    private static final String PAIR_KEY = "PairSC";
    private static final String HALF_KEY = "HalfSC";
    private static final String LIFE_KEY = "LifeSC";

    private final boolean half;

    @Nullable
    private final Supplier<? extends Item> halfItemSupplier;

    public ItemEntangledCrystalSC(
            boolean half,
            @Nullable Supplier<? extends Item> halfItemSupplier,
            Item.Properties properties
    ) {
        super(properties.stacksTo(half ? 1 : 16));
        this.half = half;
        this.halfItemSupplier = halfItemSupplier;
    }

    public boolean isHalf() {
        return half;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(
            Level level,
            Player player,
            InteractionHand hand
    ) {
        ItemStack stack = player.getItemInHand(hand);

        if (half
                || !player.isShiftKeyDown()
                || stack.isEmpty()
                || halfItemSupplier == null) {
            return InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide) {
            Item halfItem = halfItemSupplier.get();

            if (!(halfItem instanceof ItemEntangledCrystalSC crystal)
                    || !crystal.isHalf()) {
                return InteractionResultHolder.fail(stack);
            }

            long pairId = (level.random.nextLong() & Long.MAX_VALUE) | 1L;

            ItemStack first = createHalf(halfItem, pairId, 1);
            ItemStack second = createHalf(halfItem, pairId, 2);

            stack.shrink(1);

            giveOrDrop(player, first);
            giveOrDrop(player, second);
        }

        return InteractionResultHolder.sidedSuccess(
                player.getItemInHand(hand),
                level.isClientSide
        );
    }

    private static void giveOrDrop(Player player, ItemStack halfStack) {
        // В творческом режиме Inventory.add может поглотить остаток.
        if (player.getInventory().getFreeSlot() < 0) {
            player.drop(halfStack, false);
            return;
        }

        player.getInventory().add(halfStack);

        if (!halfStack.isEmpty()) {
            player.drop(halfStack, false);
        }
    }

    public static ItemStack createHalf(
            Item halfItem,
            long pairId,
            int halfNo
    ) {
        Objects.requireNonNull(halfItem, "halfItem");

        if (pairId <= 0L) {
            throw new IllegalArgumentException("Invalid pair ID: " + pairId);
        }

        if (halfNo != 1 && halfNo != 2) {
            throw new IllegalArgumentException("Invalid half number: " + halfNo);
        }

        ItemStack stack = new ItemStack(halfItem);

        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> {
                    tag.putLong(PAIR_KEY, pairId);
                    tag.putInt(HALF_KEY, halfNo);
                    tag.putInt(LIFE_KEY, LIFE_MAX);
                }
        );

        return stack;
    }

    public static long pairOf(ItemStack stack) {
        CustomData data = stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        return Math.max(0L, data.copyTag().getLong(PAIR_KEY));
    }

    public static int halfOf(ItemStack stack) {
        CustomData data = stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        int value = data.copyTag().getInt(HALF_KEY);
        return value == 1 || value == 2 ? value : 0;
    }

    public static int lifeOf(ItemStack stack) {
        CustomData data = stack.getOrDefault(
                DataComponents.CUSTOM_DATA,
                CustomData.EMPTY
        );

        return Math.clamp(data.copyTag().getInt(LIFE_KEY), 0, LIFE_MAX);
    }

    public static void wear(ItemStack stack, int steps) {
        if (steps <= 0
                || stack.isEmpty()
                || !(stack.getItem() instanceof ItemEntangledCrystalSC crystal)
                || !crystal.isHalf()) {
            return;
        }

        int life = lifeOf(stack);

        if (life <= 0) {
            return;
        }

        int remaining = Math.max(0, life - steps);

        CustomData.update(
                DataComponents.CUSTOM_DATA,
                stack,
                tag -> tag.putInt(LIFE_KEY, remaining)
        );
    }

    public static String pairName(long pairId) {
        return String.format("%04X", (int) (pairId & 0xFFFF));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return half;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return half
                ? (int) Math.round(13.0D * lifeOf(stack) / LIFE_MAX)
                : 0;
    }

    @Override
    public int getBarColor(ItemStack stack) {
        if (!half) {
            return 0;
        }

        float fraction = (float) lifeOf(stack) / LIFE_MAX;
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

        if (!half) {
            tooltip.add(Component.translatable("sc.crystal.split"));
            return;
        }

        tooltip.add(Component.translatable(
                "sc.crystal.pair",
                pairName(pairOf(stack))
        ));

        tooltip.add(Component.translatable(
                "sc.crystal.half",
                halfOf(stack)
        ));

        tooltip.add(Component.translatable(
                "sc.crystal.life",
                lifeOf(stack),
                LIFE_MAX
        ));
    }
}
