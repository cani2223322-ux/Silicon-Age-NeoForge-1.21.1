package com.sc.compat.emi;

import com.sc.SiliconAgeMod;
import com.sc.compat.SCCompatInspector;
import com.sc.compat.SCGeneratorRecipeInfo;
import com.sc.compat.SCRecipeViewRendererSC;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent0;
import com.sc.machine.MachineType;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import com.sc.util.TooltipSC;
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
        for (Block controller : SCCompatInspector.plantControllersFor(MachineType.CRUSHER)) {
            registry.addWorkstation(crushing, EmiStack.of(controller));
        }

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

        // Generator recipes (1.7.10 GeneratorRecipeHandlerSC parity)
        EmiRecipeCategory generators = new EmiRecipeCategory(
                SiliconAgeMod.id("generators"),
                EmiStack.of(SCContent0.SOLID_FUEL_GENERATOR.get())
        ) {
            @Override
            public Component getName() {
                return Component.translatable("sc.nei.gen.name");
            }
        };
        registry.addCategory(generators);
        for (GeneratorType gt : GeneratorType.values()) {
            if (gt != GeneratorType.CREATIVE) {
                registry.addWorkstation(generators, EmiStack.of(SCCompatInspector.blockForGenerator(gt)));
            }
        }
        for (SCGeneratorRecipeInfo info : SCGeneratorRecipeInfo.buildAll()) {
            registry.addRecipe(new GeneratorEmiRecipe(generators, info));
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
        @Override public int getDisplayWidth() { return SCRecipeViewRendererSC.W; }
        @Override public int getDisplayHeight() { return SCRecipeViewRendererSC.H; }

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
            float[] chances = outputs.size() > 1 ? new float[]{1.0F, recipe.secondaryChance()} : new float[]{1.0F};

            widgets.addDrawable(0, 0, SCRecipeViewRendererSC.W, SCRecipeViewRendererSC.H,
                    (g, mx, my, delta) -> SCRecipeViewRendererSC.drawMachineCard(
                            g, MachineType.CRUSHER, SCContent0.CRUSHER.get().getName(),
                            recipe.euPerTick(), recipe.ticks(), 0.0F,
                            1, FluidStack.EMPTY, FluidStack.EMPTY,
                            outputs.size(), FluidStack.EMPTY, FluidStack.EMPTY, chances
                    ));

            var inPos = SCRecipeViewRendererSC.inputItemPos(0, 1);
            widgets.addSlot(inputs.getFirst(), inPos.x() - 1, inPos.y() - 1).drawBack(false);

            for (int i = 0; i < outputs.size(); i++) {
                var outPos = SCRecipeViewRendererSC.outputItemPos(i, outputs.size(), false);
                var sw = widgets.addSlot(outputs.get(i), outPos.x() - 1, outPos.y() - 1)
                        .drawBack(false)
                        .recipeContext(this);
                if (i == 1 && recipe.secondaryChance() < 0.999F) {
                    sw.appendTooltip(Component.literal(
                            TooltipSC.tr("sc.nei.chance", SCRecipeViewRendererSC.percentage(recipe.secondaryChance()).replace("%", ""))));
                }
            }

            addPowerTooltip(widgets, MachineType.CRUSHER, recipe.euPerTick(), recipe.ticks());
        }
    }

    private static final class MachineEmiRecipe extends BaseEmiRecipe {
        private final RecipeHolder<MachineRecipe> holder;
        private final List<EmiIngredient> itemIn = new ArrayList<>();
        private final List<EmiStack> itemOut = new ArrayList<>();
        private final List<Float> outChances = new ArrayList<>();

        private MachineEmiRecipe(
                EmiRecipeCategory category, RecipeHolder<MachineRecipe> holder
        ) {
            super(category, holder.id());
            this.holder = holder;

            MachineRecipe recipe = holder.value();
            for (MachineRecipe.CountedIngredient ci : recipe.itemInputs()) {
                EmiIngredient ing = EmiIngredient.of(ci.ingredient(), ci.count());
                inputs.add(ing);
                itemIn.add(ing);
            }
            addFluidInput(recipe.fluidInputA());
            addFluidInput(recipe.fluidInputB());

            for (ItemStack stack : recipe.itemOutputs()) {
                EmiStack es = EmiStack.of(stack);
                outputs.add(es);
                itemOut.add(es);
                outChances.add(1.0F);
            }
            for (MachineRecipe.ChancedOutput co : recipe.byproducts()) {
                if (!co.stack().isEmpty()) {
                    EmiStack s = EmiStack.of(co.stack());
                    s.setChance(co.chance());
                    outputs.add(s);
                    itemOut.add(s);
                    outChances.add(co.chance());
                }
            }
            addFluidOutput(recipe.fluidOutputA());
            addFluidOutput(recipe.fluidOutputB());
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            MachineRecipe r = holder.value();
            MachineType type = r.machineType();
            int shownIn = Math.min(3, itemIn.size());
            int shownOut = Math.min(4, itemOut.size());
            int outFluids = (r.fluidOutputA().isEmpty() ? 0 : 1) + (r.fluidOutputB().isEmpty() ? 0 : 1);
            float[] chances = new float[shownOut];
            for (int i = 0; i < shownOut; i++) {
                chances[i] = outChances.get(i);
            }

            widgets.addDrawable(0, 0, SCRecipeViewRendererSC.W, SCRecipeViewRendererSC.H,
                    (g, mx, my, delta) -> SCRecipeViewRendererSC.drawMachineCard(
                            g, type, SCCompatInspector.blockForMachine(type).getName(),
                            type.euPerTick(), r.ticks(), r.defectChance(),
                            shownIn, r.fluidInputA(), r.fluidInputB(),
                            shownOut, r.fluidOutputA(), r.fluidOutputB(), chances
                    ));

            for (int i = 0; i < shownIn; i++) {
                var p = SCRecipeViewRendererSC.inputItemPos(i, shownIn);
                widgets.addSlot(itemIn.get(i), p.x() - 1, p.y() - 1).drawBack(false);
            }

            int fi = 0;
            if (!r.fluidInputA().isEmpty()) {
                var p = SCRecipeViewRendererSC.inputTankPos(fi++, shownIn > 0);
                addFluidTank(widgets, r.fluidInputA(), p.x(), p.y(), false);
            }
            if (!r.fluidInputB().isEmpty()) {
                var p = SCRecipeViewRendererSC.inputTankPos(fi++, shownIn > 0);
                addFluidTank(widgets, r.fluidInputB(), p.x(), p.y(), false);
            }

            int fo = 0;
            if (!r.fluidOutputA().isEmpty()) {
                var p = SCRecipeViewRendererSC.outputTankPos(fo++, outFluids, shownOut > 0);
                addFluidTank(widgets, r.fluidOutputA(), p.x(), p.y(), true);
            }
            if (!r.fluidOutputB().isEmpty()) {
                var p = SCRecipeViewRendererSC.outputTankPos(fo++, outFluids, shownOut > 0);
                addFluidTank(widgets, r.fluidOutputB(), p.x(), p.y(), true);
            }

            for (int i = 0; i < shownOut; i++) {
                var p = SCRecipeViewRendererSC.outputItemPos(i, shownOut, outFluids > 0);
                var sw = widgets.addSlot(itemOut.get(i), p.x() - 1, p.y() - 1)
                        .drawBack(false)
                        .recipeContext(this);
                if (chances[i] < 0.999F) {
                    sw.appendTooltip(Component.literal(
                            TooltipSC.tr("sc.nei.chance", SCRecipeViewRendererSC.percentage(chances[i]).replace("%", ""))));
                }
            }

            addPowerTooltip(widgets, type, type.euPerTick(), r.ticks());
        }

        private void addFluidTank(WidgetHolder widgets, FluidStack fs, int x, int y, boolean output) {
            int cap = Math.max(1000, fs.getAmount());
            var tw = widgets.addTank(EmiStack.of(fs.getFluid(), fs.getAmount()),
                    x - 1, y - 1, SCRecipeViewRendererSC.TANK_W + 2, SCRecipeViewRendererSC.TANK_H + 2, cap)
                    .drawBack(false);
            if (output) {
                tw.recipeContext(this);
            }
        }
    }

    private static final class GeneratorEmiRecipe extends BaseEmiRecipe {
        private final SCGeneratorRecipeInfo info;

        private GeneratorEmiRecipe(EmiRecipeCategory category, SCGeneratorRecipeInfo info) {
            super(category, SiliconAgeMod.id("/generator_" + info.idSuffix()));
            this.info = info;
            if (info.type() == GeneratorType.SOLID_FUEL && !info.fuelItems().isEmpty()) {
                inputs.add(EmiIngredient.of(info.fuelItems().stream().map(EmiStack::of).toList()));
            } else {
                for (ItemStack s : info.fuelItems()) {
                    inputs.add(EmiStack.of(s));
                }
            }
            for (FluidStack f : info.fuelFluids()) {
                inputs.add(EmiStack.of(f.getFluid(), f.getAmount()));
            }
            outputs.add(EmiStack.of(info.generatorStack()));
        }

        @Override
        public void addWidgets(WidgetHolder widgets) {
            widgets.addDrawable(0, 0, SCRecipeViewRendererSC.W, SCRecipeViewRendererSC.H,
                    (g, mx, my, delta) -> SCRecipeViewRendererSC.drawGeneratorCard(g, info));

            boolean hasFuelItems = !info.fuelItems().isEmpty();
            if (info.type() == GeneratorType.SOLID_FUEL && hasFuelItems) {
                var p = SCRecipeViewRendererSC.genFuelItemPos(0, 1);
                var alt = EmiIngredient.of(info.fuelItems().stream().map(EmiStack::of).toList());
                widgets.addSlot(alt, p.x() - 1, p.y() - 1).drawBack(false);
            } else {
                int fuelItems = Math.min(2, info.fuelItems().size());
                for (int i = 0; i < fuelItems; i++) {
                    var p = SCRecipeViewRendererSC.genFuelItemPos(i, fuelItems);
                    widgets.addSlot(EmiStack.of(info.fuelItems().get(i)), p.x() - 1, p.y() - 1).drawBack(false);
                }
            }

            int fuelFluids = Math.min(2, info.fuelFluids().size());
            for (int i = 0; i < fuelFluids; i++) {
                FluidStack fs = info.fuelFluids().get(i);
                var p = SCRecipeViewRendererSC.genFuelTankPos(i, hasFuelItems);
                widgets.addTank(EmiStack.of(fs.getFluid(), fs.getAmount()),
                        p.x() - 1, p.y() - 1, SCRecipeViewRendererSC.TANK_W + 2, SCRecipeViewRendererSC.TANK_H + 2,
                        Math.max(1000, fs.getAmount())).drawBack(false);
            }

            var gp = SCRecipeViewRendererSC.genBlockPos();
            widgets.addSlot(EmiStack.of(info.generatorStack()), gp.x() - 1, gp.y() - 1)
                    .drawBack(false)
                    .recipeContext(this);

            widgets.addTooltipText(List.of(
                    Component.literal(info.line1()),
                    Component.literal(info.line2())
            ), SCRecipeViewRendererSC.POWER_X, SCRecipeViewRendererSC.POWER_BTN_Y,
                    SCRecipeViewRendererSC.POWER_W, SCRecipeViewRendererSC.HOLO_H);
        }
    }

    private static void addPowerTooltip(WidgetHolder widgets, MachineType type, int euPerTick, int ticks) {
        long total = (long) euPerTick * Math.max(1, ticks);
        String sec = String.format(Locale.ROOT, "%.1f", ticks / 20.0F);
        widgets.addTooltipText(List.of(
                Component.literal("Уровень: " + type.tier().name() + " (до " + type.tier().getVoltage() + " EU/t)"),
                Component.literal("Потребление: " + euPerTick + " EU/t"),
                Component.literal("Цикл: " + sec + " с (" + TooltipSC.shortEu(total) + " EU)")
        ), SCRecipeViewRendererSC.POWER_X, SCRecipeViewRendererSC.POWER_BTN_Y,
                SCRecipeViewRendererSC.POWER_W, SCRecipeViewRendererSC.HOLO_H);
    }
}
