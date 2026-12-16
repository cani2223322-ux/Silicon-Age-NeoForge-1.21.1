package com.sc.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sc.SiliconAgeMod;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;

public final class CrusherRecipe implements Recipe<SingleRecipeInput> {

    public static final RecipeType<CrusherRecipe> TYPE_INSTANCE =
            new RecipeType<>() {
                @Override
                public String toString() {
                    return SiliconAgeMod.MODID + ":crushing";
                }
            };

    public static final Serializer SERIALIZER_INSTANCE = new Serializer();

    private final Ingredient ingredient;
    private final int inputCount;
    private final ItemStack primaryOutput;
    private final ItemStack secondaryOutput;
    private final float secondaryChance;
    private final int ticks;
    private final int euPerTick;

    public CrusherRecipe(
            Ingredient ingredient,
            int inputCount,
            ItemStack primaryOutput,
            ItemStack secondaryOutput,
            float secondaryChance,
            int ticks,
            int euPerTick
    ) {
        if (ingredient.isEmpty()) {
            throw new IllegalArgumentException("ingredient must not be empty");
        }
        if (inputCount < 1) {
            throw new IllegalArgumentException("input_count must be >= 1");
        }
        if (primaryOutput.isEmpty()) {
            throw new IllegalArgumentException("result must not be empty");
        }
        if (!Float.isFinite(secondaryChance)
                || secondaryChance < 0.0F
                || secondaryChance > 1.0F) {
            throw new IllegalArgumentException(
                    "secondary_chance must be between 0.0 and 1.0");
        }
        if (ticks < 1) {
            throw new IllegalArgumentException("ticks must be >= 1");
        }
        if (euPerTick < 1) {
            throw new IllegalArgumentException("eu_per_tick must be >= 1");
        }

        this.ingredient = ingredient;
        this.inputCount = inputCount;
        this.primaryOutput = primaryOutput.copy();
        this.secondaryOutput = secondaryOutput.copy();
        this.secondaryChance = secondaryChance;
        this.ticks = ticks;
        this.euPerTick = euPerTick;
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return !input.item().isEmpty()
                && ingredient.test(input.item())
                && input.item().getCount() >= inputCount;
    }

    @Override
    public ItemStack assemble(
            SingleRecipeInput input,
            HolderLookup.Provider registries
    ) {
        return primaryOutput.copy();
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return primaryOutput.copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        return NonNullList.of(Ingredient.EMPTY, ingredient);
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public boolean isSpecial() {
        return false;
    }

    @Override
    public RecipeType<CrusherRecipe> getType() {
        return TYPE_INSTANCE;
    }

    @Override
    public RecipeSerializer<CrusherRecipe> getSerializer() {
        return SERIALIZER_INSTANCE;
    }

    public Ingredient ingredient() {
        return ingredient;
    }

    public int inputCount() {
        return inputCount;
    }

    public ItemStack primaryOutput() {
        return primaryOutput.copy();
    }

    public ItemStack secondaryOutput() {
        return secondaryOutput.copy();
    }

    public float secondaryChance() {
        return secondaryChance;
    }

    public int ticks() {
        return ticks;
    }

    public int euPerTick() {
        return euPerTick;
    }

    public static final class Serializer implements RecipeSerializer<CrusherRecipe> {

        public static final MapCodec<CrusherRecipe> CODEC =
                RecordCodecBuilder.mapCodec(instance -> instance.group(
                        Ingredient.CODEC_NONEMPTY
                                .fieldOf("ingredient")
                                .forGetter(CrusherRecipe::ingredient),
                        Codec.INT
                                .optionalFieldOf("input_count", 1)
                                .forGetter(CrusherRecipe::inputCount),
                        ItemStack.STRICT_CODEC
                                .fieldOf("result")
                                .forGetter(recipe -> recipe.primaryOutput),
                        ItemStack.OPTIONAL_CODEC
                                .optionalFieldOf("secondary_result", ItemStack.EMPTY)
                                .forGetter(recipe -> recipe.secondaryOutput),
                        Codec.FLOAT
                                .optionalFieldOf("secondary_chance", 0.0F)
                                .forGetter(CrusherRecipe::secondaryChance),
                        Codec.INT
                                .optionalFieldOf("ticks", 200)
                                .forGetter(CrusherRecipe::ticks),
                        Codec.INT
                                .optionalFieldOf("eu_per_tick", 8)
                                .forGetter(CrusherRecipe::euPerTick)
                ).apply(instance, CrusherRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, CrusherRecipe>
                STREAM_CODEC = StreamCodec.of(
                        Serializer::toNetwork,
                        Serializer::fromNetwork
                );

        @Override
        public MapCodec<CrusherRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, CrusherRecipe> streamCodec() {
            return STREAM_CODEC;
        }

        private static void toNetwork(
                RegistryFriendlyByteBuf buffer,
                CrusherRecipe recipe
        ) {
            Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, recipe.ingredient);
            ByteBufCodecs.VAR_INT.encode(buffer, recipe.inputCount);
            ItemStack.STREAM_CODEC.encode(buffer, recipe.primaryOutput);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buffer, recipe.secondaryOutput);
            ByteBufCodecs.FLOAT.encode(buffer, recipe.secondaryChance);
            ByteBufCodecs.VAR_INT.encode(buffer, recipe.ticks);
            ByteBufCodecs.VAR_INT.encode(buffer, recipe.euPerTick);
        }

        private static CrusherRecipe fromNetwork(RegistryFriendlyByteBuf buffer) {
            return new CrusherRecipe(
                    Ingredient.CONTENTS_STREAM_CODEC.decode(buffer),
                    ByteBufCodecs.VAR_INT.decode(buffer),
                    ItemStack.STREAM_CODEC.decode(buffer),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer),
                    ByteBufCodecs.FLOAT.decode(buffer),
                    ByteBufCodecs.VAR_INT.decode(buffer),
                    ByteBufCodecs.VAR_INT.decode(buffer)
            );
        }
    }
}
