package com.sc.compat.emi;

import com.sc.SiliconAgeMod;
import com.sc.compat.SCCompatInspector;
import com.sc.init.SCContent0;
import com.sc.machine.MachineType;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;

@EmiEntrypoint
public final class SiliconAgeEmiPlugin implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        var manager = registry.getRecipeManager();

        EmiRecipeCategory crushing = new EmiRecipeCategory(
                SiliconAgeMod.id("crushing_lv"),
                EmiStack.of(SCContent0.CRUSHER.get())
        ) {
            @Override
            public Component getName() {
                return SCContent0.CRUSHER.get().getName();
            }
        };

        registry.addCategory(crushing);
        registry.addWorkstation(crushing, EmiStack.of(SCContent0.CRUSHER.get()));

        for (RecipeHolder<CrusherRecipe> holder :
                manager.getAllRecipesFor(CrusherRecipe.TYPE_INSTANCE)) {
            registry.addRecipe(new CrusherEmiRecipe(crushing, holder));
        }

        List<RecipeHolder<MachineRecipe>> recipes =
                manager.getAllRecipesFor(MachineRecipe.TYPE_INSTANCE);

        for (MachineType type : MachineType.values()) {
            EmiRecipeCategory category = new EmiRecipeCategory(
                    SiliconAgeMod.id("machine_" + type.name().toLowerCase(Locale.ROOT)),
                    EmiStack.of(SCCompatInspector.blockForMachine(type))
            ) {
                @Override
                public Component getName() {
                    return SCCompatInspector.blockForMachine(type).getName();
                }
            };

            registry.addCategory(category);
            registry.addWorkstation(
                    category, EmiStack.of(SCCompatInspector.blockForMachine(type)));

            for (Block controller : SCCompatInspector.plantControllersFor(type)) {
                registry.addWorkstation(category, EmiStack.of(controller));
            }

            for (RecipeHolder<MachineRecipe> holder : recipes) {
                if (holder.value().machineType() == type) {
                    registry.addRecipe(new MachineEmiRecipe(category, holder));
                }
            }
        }
    }

    private abstract static class BaseEmiRecipe implements EmiRecipe {
        private final EmiRecipeCategory category;
        private final ResourceLocation id;
        protected final List<EmiIngredient> inputs = new ArrayList<>();
        protected final List<EmiStack> outputs = new ArrayList<>();

        protected BaseEmiRecipe(EmiRecipeCategory category, ResourceLocation id) {
            this.category = category;
            this.id = id;
        }

        @Override public EmiRecipeCategory getCategory() { return category; }
        @Override public ResourceLocation getId() { return id; }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiStack> getOutputs() { return outputs; }
        @Override public int getDisplayWidth() { return 162; }
        @Override public int getDisplayHeight() { return 54; }

        protected static Component duration(int ticks) {
            return Component.literal(String.format(Locale.ROOT, "%.2f s", ticks / 20.0));
        }

        protected void addFluidInput(FluidStack fs) {
            if (!fs.isEmpty()) {
                inputs.add(EmiStack.of(fs.getFluid(), fs.getAmount()));
            }
        }

        protected void addFluidOutput(FluidStack fs) {
            if (!fs.isEmpty()) {
                outputs.add(EmiStack.of(fs.getFluid(), fs.getAmount()));
            }
        }
    }

    private static final class CrusherEmiRecipe extends BaseEmiRecipe {
        private final RecipeHolder<CrusherRecipe> holder;

        private CrusherEmiRecipe(
                EmiRecipeCategory category, RecipeHolder<CrusherRecipe> holder
        ) {
            super(category, holder.id());
            this.holder = holder;

            CrusherRecipe recipe = holder.value();
            inputs.add(EmiIngredient.of(recipe.ingredient(), recipe.inputCount()));
            outputs.add(EmiStack.of(recipe.primaryOutput()));

            ItemStack secondary = recipe.secondaryOutput();
            if (!secondary.isEmpty() && recipe.secondaryChance() > 0.0F) {
                EmiStack stack = EmiStack.of(secondary);
                stack.setChance(recipe.secondaryChance());
                outputs.add(stack);
            }
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            CrusherRecipe recipe = holder.value();

            widgets.addSlot(inputs.getFirst(), 30, 8);
            widgets.addFillingArrow(58, 8, recipe.ticks() * 50);

            for (int i = 0; i < outputs.size(); i++) {
                widgets.addSlot(outputs.get(i), 90 + i * 18, 8)
                        .recipeContext(this);
            }

            widgets.addText(duration(recipe.ticks()), 12, 36, 0xFF808080, false);
            widgets.addText(
                    Component.literal(recipe.euPerTick() + " EU/t"),
                    84, 36, 0xFF808080, false);
        }
    }

    private static final class MachineEmiRecipe extends BaseEmiRecipe {
        private final RecipeHolder<MachineRecipe> holder;
        private final int solidInputCount;

        private MachineEmiRecipe(
                EmiRecipeCategory category, RecipeHolder<MachineRecipe> holder
        ) {
            super(category, holder.id());
            this.holder = holder;

            MachineRecipe recipe = holder.value();

            for (MachineRecipe.CountedIngredient ci : recipe.itemInputs()) {
                inputs.add(EmiIngredient.of(ci.ingredient(), ci.count()));
            }
            solidInputCount = inputs.size();

            addFluidInput(recipe.fluidInputA());
            addFluidInput(recipe.fluidInputB());

            for (ItemStack stack : recipe.itemOutputs()) {
                outputs.add(EmiStack.of(stack));
            }

            for (MachineRecipe.ChancedOutput co : recipe.byproducts()) {
                if (!co.stack().isEmpty()) {
                    EmiStack s = EmiStack.of(co.stack());
                    s.setChance(co.chance());
                    outputs.add(s);
                }
            }

            addFluidOutput(recipe.fluidOutputA());
            addFluidOutput(recipe.fluidOutputB());
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            for (int i = 0; i < solidInputCount; i++) {
                widgets.addSlot(inputs.get(i), i * 18, 0);
            }

            for (int i = solidInputCount; i < inputs.size(); i++) {
                widgets.addSlot(inputs.get(i), (i - solidInputCount) * 18, 18);
            }

            widgets.addFillingArrow(58, 8, holder.value().ticks() * 50);

            for (int i = 0; i < outputs.size(); i++) {
                int x = 90 + (i % 4) * 18;
                int y = (i / 4) * 18;
                widgets.addSlot(outputs.get(i), x, y).recipeContext(this);
            }

            widgets.addText(
                    duration(holder.value().ticks()), 2, 41, 0xFF808080, false);
        }
    }
}
