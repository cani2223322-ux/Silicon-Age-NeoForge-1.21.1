package com.sc.item;

import com.sc.fluid.SCFluidId;
import java.util.Objects;
import java.util.function.Supplier;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * Non-placeable, single-use fluid container holding exactly 1000 mB.
 * Fluid transfer is available exclusively through the item capability.
 */
public final class ItemFluidBucketSC extends Item {

    private final SCFluidId fluidId;
    private final Supplier<? extends Fluid> fluidSupplier;

    public ItemFluidBucketSC(
            SCFluidId fluidId,
            Supplier<? extends Fluid> fluidSupplier,
            Item.Properties properties) {
        super(properties);
        this.fluidId = Objects.requireNonNull(fluidId, "fluidId");
        this.fluidSupplier = Objects.requireNonNull(fluidSupplier, "fluidSupplier");
    }

    public SCFluidId getFluidId() {
        return fluidId;
    }

    public Fluid getFluid() {
        return fluidSupplier.get();
    }

    public FluidStack createFluidStack() {
        return new FluidStack(getFluid(), FluidType.BUCKET_VOLUME);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(
                "sc.bucket.name",
                Component.translatable(fluidId.legacyLangKey()));
    }

    /**
     * Atomic, drain-only handler for a filled Silicon Age bucket.
     * Consumers must retrieve the replacement stack through getContainer().
     */
    public static final class FluidHandler implements IFluidHandlerItem {

        private final ItemFluidBucketSC bucketItem;
        private ItemStack container;

        public FluidHandler(ItemStack container) {
            Objects.requireNonNull(container, "container");

            if (!(container.getItem() instanceof ItemFluidBucketSC bucket)) {
                throw new IllegalArgumentException(
                        "Expected a Silicon Age fluid bucket");
            }

            this.bucketItem = bucket;
            this.container = container;
        }

        private boolean isFilled() {
            return container.getCount() == 1 && container.is(bucketItem);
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
            return tank == 0 && isFilled()
                    ? bucketItem.createFluidStack()
                    : FluidStack.EMPTY;
        }

        @Override
        public int getTankCapacity(int tank) {
            return tank == 0 ? FluidType.BUCKET_VOLUME : 0;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            if (!isFilled()
                    || resource.isEmpty()
                    || resource.getAmount() < FluidType.BUCKET_VOLUME) {
                return FluidStack.EMPTY;
            }

            if (!FluidStack.isSameFluidSameComponents(
                    resource, bucketItem.createFluidStack())) {
                return FluidStack.EMPTY;
            }

            return drain(resource.getAmount(), action);
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (!isFilled() || maxDrain < FluidType.BUCKET_VOLUME) {
                return FluidStack.EMPTY;
            }

            FluidStack drained = bucketItem.createFluidStack();

            if (action.execute()) {
                container = new ItemStack(Items.BUCKET);
            }

            return drained;
        }
    }
}
