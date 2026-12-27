package com.sc.item;

import com.sc.block.BlockFieldGeneratorSC;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

public final class ItemSingularCellSC extends Item {
    public static final int CAPACITY = 1_000;
    private static final String KEY = "SingularMatterMb";

    public ItemSingularCellSC(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC));
    }

    private static Fluid matter() {
        return SCFluids.source(SCFluidId.SINGULAR_MATTER).get();
    }

    public static int amountOf(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0
                : Mth.clamp(data.copyTag().getInt(KEY), 0, CAPACITY);
    }

    public static void setAmount(ItemStack stack, int mb) {
        int amount = Mth.clamp(mb, 0, CAPACITY);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (amount == 0) tag.remove(KEY);
            else tag.putInt(KEY, amount);
        });
    }

    public static ItemStack filled(Item cellItem, int mb) {
        ItemStack stack = new ItemStack(cellItem);
        setAmount(stack, mb);
        return stack;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return amountOf(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * amountOf(stack) / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xC85AFF;
    }

    public Rarity getRarity(ItemStack stack) {
        return stack.getOrDefault(DataComponents.RARITY, Rarity.EPIC);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
                                List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(SCFluidId.SINGULAR_MATTER.legacyLangKey())
                .append(": " + amountOf(stack) + " / " + CAPACITY + " mB")
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var stack = context.getItemInHand();
        if (stack.getCount() != 1) return InteractionResult.PASS;
        Player player = context.getPlayer();
        if (player != null) {
            if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, context.getClickedPos())) {
                return InteractionResult.FAIL;
            }
            if (level instanceof ServerLevel sl
                    && BlockFieldGeneratorSC.FieldGeneratorBlockEntity
                            .isPrivateInteractionBlocked(sl, context.getClickedPos(), player)) {
                return InteractionResult.FAIL;
            }
        }

        IFluidHandler block = level.getCapability(
                Capabilities.FluidHandler.BLOCK,
                context.getClickedPos(), context.getClickedFace());
        if (block == null) return InteractionResult.PASS;

        FluidHandler cell = new FluidHandler(stack);
        boolean execute = !level.isClientSide();
        boolean extract = amountOf(stack) == 0
                || (context.getPlayer() != null
                && context.getPlayer().isShiftKeyDown());

        FluidStack moved = extract
                ? FluidUtil.tryFluidTransfer(cell, block,
                        new FluidStack(matter(), CAPACITY), execute)
                : FluidUtil.tryFluidTransfer(block, cell, CAPACITY, execute);

        return moved.isEmpty() ? InteractionResult.PASS
                : InteractionResult.sidedSuccess(level.isClientSide());
    }

    public static final class FluidHandler implements IFluidHandlerItem {
        private final ItemStack container;

        public FluidHandler(ItemStack container) {
            this.container = container;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            int amount = amountOf(container);
            return tank == 0 && amount > 0
                    ? new FluidStack(matter(), amount) : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? CAPACITY : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return tank == 0 && !stack.isEmpty() && stack.getFluid() == matter();
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (container.getCount() != 1 || !isFluidValid(0, resource)) return 0;
            int current = amountOf(container);
            int accepted = Math.min(CAPACITY - current, resource.getAmount());
            if (accepted > 0 && action.execute()) {
                setAmount(container, current + accepted);
            }
            return accepted;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!isFluidValid(0, resource)
                    || !FluidStack.isSameFluidSameComponents(
                            resource, getFluidInTank(0))) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (container.getCount() != 1 || maxDrain <= 0) return FluidStack.EMPTY;
            int current = amountOf(container);
            int drained = Math.min(current, maxDrain);
            if (drained == 0) return FluidStack.EMPTY;
            if (action.execute()) setAmount(container, current - drained);
            return new FluidStack(matter(), drained);
        }
    }
}
