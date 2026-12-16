package com.sc.recipe;

import com.mojang.serialization.MapCodec;
import com.sc.block.BlockTankSC;
import com.sc.component.SCDataComponents;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

public class TankUpgradeRecipe extends ShapedRecipe {

    public static final Serializer SERIALIZER_INSTANCE = new Serializer();

    private final ShapedRecipe base;

    public TankUpgradeRecipe(ShapedRecipe base) {
        super(
                base.getGroup(),
                base.category(),
                new ShapedRecipePattern(
                        base.getWidth(),
                        base.getHeight(),
                        base.getIngredients(),
                        Optional.empty()
                ),
                base.getResultItem(null).copy(),
                base.showNotification()
        );
        this.base = base;
    }

    private static TankUpgradeRecipe fromShaped(ShapedRecipe base) {
        return new TankUpgradeRecipe(base);
    }

    private ShapedRecipe toShaped() {
        return base;
    }

    @Override
    public ItemStack assemble(
            CraftingInput input, HolderLookup.Provider registries
    ) {
        ItemStack result = super.assemble(input, registries);

        for (ItemStack stack : input.items()) {
            if (stack.getItem() instanceof BlockItem bi
                    && bi.getBlock() instanceof BlockTankSC) {
                var data = stack.get(SCDataComponents.SAVED_MACHINE.get());

                if (data != null) {
                    result.set(SCDataComponents.SAVED_MACHINE.get(), data);
                }

                break;
            }
        }

        return result;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER_INSTANCE;
    }

    public static final class Serializer implements RecipeSerializer<TankUpgradeRecipe> {

        private static final MapCodec<TankUpgradeRecipe> CODEC =
                RecipeSerializer.SHAPED_RECIPE.codec().xmap(
                        TankUpgradeRecipe::fromShaped,
                        TankUpgradeRecipe::toShaped
                );

        private static final StreamCodec<RegistryFriendlyByteBuf, TankUpgradeRecipe>
                STREAM_CODEC = RecipeSerializer.SHAPED_RECIPE.streamCodec().map(
                        TankUpgradeRecipe::fromShaped,
                        TankUpgradeRecipe::toShaped
                );

        @Override
        public MapCodec<TankUpgradeRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TankUpgradeRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
