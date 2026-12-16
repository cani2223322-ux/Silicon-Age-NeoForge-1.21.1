package com.sc.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.sc.SiliconAgeMod;
import com.sc.item.ItemToolSC;
import com.sc.machine.MachineType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Universal recipe for all Silicon Age processing machines (up to 3 solid inputs,
 * 2 fluid inputs in either tank order, 3 guaranteed solid outputs, chanced byproducts,
 * 2 fluid outputs, tool wear vs whole-blank consumption, and defect chance).
 */
public final class MachineRecipe implements Recipe<MachineRecipe.MachineInput> {

    public static final RecipeType<MachineRecipe> TYPE_INSTANCE = new RecipeType<>() {
        @Override
        public String toString() {
            return SiliconAgeMod.MODID + ":machine_processing";
        }
    };

    public static final Serializer SERIALIZER_INSTANCE = new Serializer();

    public record CountedIngredient(Ingredient ingredient, int count) {
        public static final Codec<CountedIngredient> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(CountedIngredient::ingredient),
                Codec.INT.optionalFieldOf("count", 1).forGetter(CountedIngredient::count)
        ).apply(inst, CountedIngredient::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, CountedIngredient> STREAM_CODEC =
                StreamCodec.composite(
                        Ingredient.CONTENTS_STREAM_CODEC, CountedIngredient::ingredient,
                        ByteBufCodecs.VAR_INT, CountedIngredient::count,
                        CountedIngredient::new
                );

        public CountedIngredient {
            count = Math.max(1, count);
        }

        public boolean test(ItemStack stack, boolean requireUnwornTool) {
            if (stack.isEmpty() || stack.getCount() < count || !ingredient.test(stack)) {
                return false;
            }
            if (requireUnwornTool && stack.getItem() instanceof ItemToolSC && stack.getDamageValue() != 0) {
                return false;
            }
            return true;
        }
    }

    public record ChancedOutput(ItemStack stack, float chance) {
        public static final Codec<ChancedOutput> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                ItemStack.STRICT_CODEC.fieldOf("stack").forGetter(ChancedOutput::stack),
                Codec.FLOAT.fieldOf("chance").forGetter(ChancedOutput::chance)
        ).apply(inst, ChancedOutput::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, ChancedOutput> STREAM_CODEC =
                StreamCodec.composite(
                        ItemStack.STREAM_CODEC, ChancedOutput::stack,
                        ByteBufCodecs.FLOAT, ChancedOutput::chance,
                        ChancedOutput::new
                );

        public ChancedOutput {
            stack = stack.copy();
            chance = Math.clamp(chance, 0.0F, 1.0F);
        }
    }

    public record MachineInput(
            MachineType machineType,
            List<ItemStack> items,
            FluidStack fluidA,
            FluidStack fluidB
    ) implements RecipeInput {
        @Override
        public ItemStack getItem(int index) {
            return index >= 0 && index < items.size() ? items.get(index) : ItemStack.EMPTY;
        }

        @Override
        public int size() {
            return items.size();
        }

        @Override
        public boolean isEmpty() {
            for (ItemStack s : items) {
                if (!s.isEmpty()) {
                    return false;
                }
            }
            return fluidA.isEmpty() && fluidB.isEmpty();
        }
    }

    private final MachineType machineType;
    private final List<CountedIngredient> itemInputs;
    private final FluidStack fluidInputA;
    private final FluidStack fluidInputB;
    private final List<ItemStack> itemOutputs;
    private final List<ChancedOutput> byproducts;
    private final FluidStack fluidOutputA;
    private final FluidStack fluidOutputB;
    private final int ticks;
    private final float defectChance;
    private final boolean consumesToolsWhole;

    public MachineRecipe(
            MachineType machineType,
            List<CountedIngredient> itemInputs,
            FluidStack fluidInputA,
            FluidStack fluidInputB,
            List<ItemStack> itemOutputs,
            List<ChancedOutput> byproducts,
            FluidStack fluidOutputA,
            FluidStack fluidOutputB,
            int ticks,
            float defectChance,
            boolean consumesToolsWhole
    ) {
        this.machineType = machineType;
        this.itemInputs = List.copyOf(itemInputs);
        this.fluidInputA = fluidInputA == null ? FluidStack.EMPTY : fluidInputA.copy();
        this.fluidInputB = fluidInputB == null ? FluidStack.EMPTY : fluidInputB.copy();
        this.itemOutputs = itemOutputs.stream().filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        this.byproducts = List.copyOf(byproducts);
        this.fluidOutputA = fluidOutputA == null ? FluidStack.EMPTY : fluidOutputA.copy();
        this.fluidOutputB = fluidOutputB == null ? FluidStack.EMPTY : fluidOutputB.copy();
        this.ticks = Math.max(1, ticks);
        this.defectChance = Math.clamp(defectChance, 0.0F, 1.0F);
        this.consumesToolsWhole = consumesToolsWhole;
    }

    public MachineType machineType() {
        return machineType;
    }

    public List<CountedIngredient> itemInputs() {
        return itemInputs;
    }

    public FluidStack fluidInputA() {
        return fluidInputA.copy();
    }

    public FluidStack fluidInputB() {
        return fluidInputB.copy();
    }

    public List<ItemStack> itemOutputs() {
        return itemOutputs.stream().map(ItemStack::copy).toList();
    }

    public List<ChancedOutput> byproducts() {
        return byproducts;
    }

    public FluidStack fluidOutputA() {
        return fluidOutputA.copy();
    }

    public FluidStack fluidOutputB() {
        return fluidOutputB.copy();
    }

    public int ticks() {
        return ticks;
    }

    public float defectChance() {
        return defectChance;
    }

    public boolean consumesToolsWhole() {
        return consumesToolsWhole;
    }

    public int specificity() {
        int score = itemInputs.size() * 10;
        for (CountedIngredient ci : itemInputs) {
            score += Math.min(9, ci.count());
        }
        if (!fluidInputA.isEmpty()) {
            score += 5;
        }
        if (!fluidInputB.isEmpty()) {
            score += 5;
        }
        return score;
    }

    @Override
    public boolean matches(MachineInput input, Level level) {
        if (input.machineType() != machineType) {
            return false;
        }
        boolean straight = fluidSatisfied(fluidInputA, input.fluidA())
                && fluidSatisfied(fluidInputB, input.fluidB());
        boolean swapped = fluidSatisfied(fluidInputA, input.fluidB())
                && fluidSatisfied(fluidInputB, input.fluidA());
        if (!straight && !swapped) {
            return false;
        }

        boolean[] used = new boolean[input.items().size()];
        for (CountedIngredient req : itemInputs) {
            boolean found = false;
            for (int i = 0; i < input.items().size(); i++) {
                if (!used[i] && req.test(input.items().get(i), consumesToolsWhole)) {
                    used[i] = true;
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        return true;
    }

    public static boolean fluidSatisfied(FluidStack required, FluidStack provided) {
        if (required.isEmpty()) {
            return true;
        }
        return !provided.isEmpty()
                && FluidStack.isSameFluidSameComponents(required, provided)
                && provided.getAmount() >= required.getAmount();
    }

    @Override
    public ItemStack assemble(MachineInput input, HolderLookup.Provider registries) {
        return itemOutputs.isEmpty() ? ItemStack.EMPTY : itemOutputs.getFirst().copy();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return itemOutputs.isEmpty() ? ItemStack.EMPTY : itemOutputs.getFirst().copy();
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        for (CountedIngredient ci : itemInputs) {
            list.add(ci.ingredient());
        }
        return list;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER_INSTANCE;
    }

    @Override
    public RecipeType<?> getType() {
        return TYPE_INSTANCE;
    }

    public static final class Serializer implements RecipeSerializer<MachineRecipe> {

        private static final Codec<MachineType> MACHINE_CODEC = Codec.STRING.xmap(
                s -> {
                    MachineType t = MachineType.byId(s.toLowerCase(Locale.ROOT));
                    return t != null ? t : MachineType.valueOf(s.toUpperCase(Locale.ROOT));
                },
                MachineType::id
        );

        public static final MapCodec<MachineRecipe> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
                MACHINE_CODEC.fieldOf("machine").forGetter(MachineRecipe::machineType),
                CountedIngredient.CODEC.listOf().optionalFieldOf("item_inputs", List.of()).forGetter(MachineRecipe::itemInputs),
                FluidStack.OPTIONAL_CODEC.optionalFieldOf("fluid_input_a", FluidStack.EMPTY).forGetter(r -> r.fluidInputA),
                FluidStack.OPTIONAL_CODEC.optionalFieldOf("fluid_input_b", FluidStack.EMPTY).forGetter(r -> r.fluidInputB),
                ItemStack.STRICT_CODEC.listOf().optionalFieldOf("item_outputs", List.of()).forGetter(r -> r.itemOutputs),
                ChancedOutput.CODEC.listOf().optionalFieldOf("byproducts", List.of()).forGetter(MachineRecipe::byproducts),
                FluidStack.OPTIONAL_CODEC.optionalFieldOf("fluid_output_a", FluidStack.EMPTY).forGetter(r -> r.fluidOutputA),
                FluidStack.OPTIONAL_CODEC.optionalFieldOf("fluid_output_b", FluidStack.EMPTY).forGetter(r -> r.fluidOutputB),
                Codec.INT.optionalFieldOf("ticks", 200).forGetter(MachineRecipe::ticks),
                Codec.FLOAT.optionalFieldOf("defect_chance", 0.0F).forGetter(MachineRecipe::defectChance),
                Codec.BOOL.optionalFieldOf("consumes_tools_whole", false).forGetter(MachineRecipe::consumesToolsWhole)
        ).apply(inst, MachineRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> STREAM_CODEC =
                StreamCodec.of(Serializer::encode, Serializer::decode);

        @Override
        public MapCodec<MachineRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, MachineRecipe> streamCodec() {
            return STREAM_CODEC;
        }

        private static void encode(RegistryFriendlyByteBuf buf, MachineRecipe r) {
            ByteBufCodecs.VAR_INT.encode(buf, r.machineType.ordinal());
            CountedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, r.itemInputs);
            FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, r.fluidInputA);
            FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, r.fluidInputB);
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, r.itemOutputs);
            ChancedOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, r.byproducts);
            FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, r.fluidOutputA);
            FluidStack.OPTIONAL_STREAM_CODEC.encode(buf, r.fluidOutputB);
            ByteBufCodecs.VAR_INT.encode(buf, r.ticks);
            ByteBufCodecs.FLOAT.encode(buf, r.defectChance);
            ByteBufCodecs.BOOL.encode(buf, r.consumesToolsWhole);
        }

        private static MachineRecipe decode(RegistryFriendlyByteBuf buf) {
            MachineType type = MachineType.byOrdinal(ByteBufCodecs.VAR_INT.decode(buf));
            List<CountedIngredient> inputs = new ArrayList<>(CountedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf));
            FluidStack fa = FluidStack.OPTIONAL_STREAM_CODEC.decode(buf);
            FluidStack fb = FluidStack.OPTIONAL_STREAM_CODEC.decode(buf);
            List<ItemStack> outputs = new ArrayList<>(ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf));
            List<ChancedOutput> byp = new ArrayList<>(ChancedOutput.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf));
            FluidStack oa = FluidStack.OPTIONAL_STREAM_CODEC.decode(buf);
            FluidStack ob = FluidStack.OPTIONAL_STREAM_CODEC.decode(buf);
            int ticks = ByteBufCodecs.VAR_INT.decode(buf);
            float defect = ByteBufCodecs.FLOAT.decode(buf);
            boolean whole = ByteBufCodecs.BOOL.decode(buf);
            return new MachineRecipe(type, inputs, fa, fb, outputs, byp, oa, ob, ticks, defect, whole);
        }
    }
}
