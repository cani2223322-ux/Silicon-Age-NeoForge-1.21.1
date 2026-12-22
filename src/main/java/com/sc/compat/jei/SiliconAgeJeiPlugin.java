package com.sc.compat.jei;

import com.sc.SiliconAgeMod;
import com.sc.client.gui.CrusherScreen;
import com.sc.client.gui.GeneratorScreen;
import com.sc.client.gui.MachineScreen;
import com.sc.client.gui.SolidFuelGeneratorScreen;
import com.sc.compat.SCCompatInspector;
import com.sc.compat.SCGeneratorRecipeInfo;
import com.sc.compat.SCRecipeViewRendererSC;
import com.sc.energy.GeneratorType;
import com.sc.init.SCContent0;
import com.sc.machine.MachineType;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import com.sc.util.TooltipSC;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.fluids.FluidStack;

@JeiPlugin
public final class SiliconAgeJeiPlugin implements IModPlugin {
    public static final RecipeType<CrusherRecipe> CRUSHER_JEI_TYPE =
            RecipeType.create(SiliconAgeMod.MODID, "crushing_lv", CrusherRecipe.class);

    public static final RecipeType<SCGeneratorRecipeInfo> GENERATOR_JEI_TYPE =
            RecipeType.create(SiliconAgeMod.MODID, "generators", SCGeneratorRecipeInfo.class);

    public static final Map<MachineType, RecipeType<MachineRecipe>> MACHINE_JEI_TYPES;

    static {
        Map<MachineType, RecipeType<MachineRecipe>> types = new EnumMap<>(MachineType.class);
        for (MachineType type : MachineType.values()) {
            types.put(type, RecipeType.create(
                    SiliconAgeMod.MODID,
                    "machine_" + type.name().toLowerCase(Locale.ROOT),
                    MachineRecipe.class
            ));
        }
        MACHINE_JEI_TYPES = Map.copyOf(types);
    }

    @Override
    public ResourceLocation getPluginUid() {
        return SiliconAgeMod.id("jei_plugin");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new CrusherCategory(gui));
        for (MachineType type : MachineType.values()) {
            registration.addRecipeCategories(new MachineCategory(gui, type));
        }
        registration.addRecipeCategories(new GeneratorCategory(gui));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;

        var manager = level.getRecipeManager();
        List<CrusherRecipe> crushers = manager.getAllRecipesFor(CrusherRecipe.TYPE_INSTANCE)
                .stream().map(RecipeHolder::value).toList();
        registration.addRecipes(CRUSHER_JEI_TYPE, crushers);

        Map<MachineType, List<MachineRecipe>> grouped = new EnumMap<>(MachineType.class);
        for (var holder : manager.getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)) {
            MachineRecipe mr = holder.value();
            grouped.computeIfAbsent(mr.machineType(), ignored -> new ArrayList<>()).add(mr);
        }
        grouped.forEach((type, recipes) -> {
            if (!recipes.isEmpty()) {
                registration.addRecipes(MACHINE_JEI_TYPES.get(type), recipes);
            }
        });

        registration.addRecipes(GENERATOR_JEI_TYPE, SCGeneratorRecipeInfo.buildAll());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(SCContent0.CRUSHER.get()), CRUSHER_JEI_TYPE);
        for (Block plantController : SCCompatInspector.plantControllersFor(MachineType.CRUSHER)) {
            registration.addRecipeCatalyst(new ItemStack(plantController), CRUSHER_JEI_TYPE);
        }
        for (MachineType type : MachineType.values()) {
            RecipeType<MachineRecipe> jeiType = MACHINE_JEI_TYPES.get(type);
            registration.addRecipeCatalyst(
                    new ItemStack(SCCompatInspector.blockForMachine(type)), jeiType);
            for (Block plantController : SCCompatInspector.plantControllersFor(type)) {
                registration.addRecipeCatalyst(new ItemStack(plantController), jeiType);
            }
        }
        for (GeneratorType gt : GeneratorType.values()) {
            if (gt != GeneratorType.CREATIVE) {
                registration.addRecipeCatalyst(
                        new ItemStack(SCCompatInspector.blockForGenerator(gt)), GENERATOR_JEI_TYPE);
            }
        }
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // Clickable progress arrow & 2.5D scene inside CrusherScreen -> opens both Crusher & Phase-10 Crusher recipes
        RecipeType<MachineRecipe> crusherMachineType = MACHINE_JEI_TYPES.get(MachineType.CRUSHER);
        if (crusherMachineType != null) {
            registration.addRecipeClickArea(CrusherScreen.class, 33, 46, 20, 22, CRUSHER_JEI_TYPE, crusherMachineType);
            registration.addRecipeClickArea(CrusherScreen.class, 82, 25, 121, 64, CRUSHER_JEI_TYPE, crusherMachineType);
        } else {
            registration.addRecipeClickArea(CrusherScreen.class, 33, 46, 20, 22, CRUSHER_JEI_TYPE);
            registration.addRecipeClickArea(CrusherScreen.class, 82, 25, 121, 64, CRUSHER_JEI_TYPE);
        }

        // Dynamic click area inside MachineScreen -> avoids ORE_WASHER input slots & PLANTATION 3D drag viewport
        registration.addGuiContainerHandler(MachineScreen.class, new IGuiContainerHandler<>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(
                    MachineScreen screen, double guiMouseX, double guiMouseY) {
                MachineType type = screen.getMenu().getSyncedMachineType();
                RecipeType<MachineRecipe> jeiType = MACHINE_JEI_TYPES.get(type);
                if (jeiType == null || type == MachineType.PLANTATION) {
                    return List.of();
                }
                if (type == MachineType.ORE_WASHER) {
                    return List.of(IGuiClickableArea.createBasic(106, 24, 34, 42, jeiType));
                }
                return List.of(IGuiClickableArea.createBasic(64, 24, 72, 42, jeiType));
            }
        });

        // Clickable scene inside SolidFuelGeneratorScreen & dynamic safe rects inside GeneratorScreen
        registration.addRecipeClickArea(SolidFuelGeneratorScreen.class, 72, 24, 96, 62, GENERATOR_JEI_TYPE);
        registration.addGuiContainerHandler(GeneratorScreen.class, new IGuiContainerHandler<>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(
                    GeneratorScreen screen, double guiMouseX, double guiMouseY) {
                GeneratorType gt = screen.getMenu().getSyncedGeneratorType();
                if (gt == null || gt == GeneratorType.CREATIVE) {
                    return List.of();
                }
                if (gt == GeneratorType.TOKAMAK_XV || gt == GeneratorType.SINGULAR_REACTOR) {
                    if (screen.getMenu().getXvActiveTab() != 0) {
                        return List.of();
                    }
                    return List.of(IGuiClickableArea.createBasic(96, 52, 92, 56, GENERATOR_JEI_TYPE));
                }
                return List.of(IGuiClickableArea.createBasic(64, 24, 90, 56, GENERATOR_JEI_TYPE));
            }
        });
    }

    private static boolean overPowerPillar(double mouseX, double mouseY) {
        return mouseX >= SCRecipeViewRendererSC.POWER_X
                && mouseX <= SCRecipeViewRendererSC.POWER_X + SCRecipeViewRendererSC.POWER_W
                && mouseY >= SCRecipeViewRendererSC.POWER_BTN_Y
                && mouseY <= SCRecipeViewRendererSC.POWER_BTN_Y + SCRecipeViewRendererSC.HOLO_H;
    }

    private static final class CrusherCategory implements IRecipeCategory<CrusherRecipe> {
        private final IDrawable icon;

        CrusherCategory(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(SCContent0.CRUSHER.get()));
        }

        @Override public RecipeType<CrusherRecipe> getRecipeType() { return CRUSHER_JEI_TYPE; }
        @Override public Component getTitle() { return SCContent0.CRUSHER.get().getName(); }
        @Override public int getWidth() { return SCRecipeViewRendererSC.W; }
        @Override public int getHeight() { return SCRecipeViewRendererSC.H; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public boolean needsRecipeBorder() { return false; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, CrusherRecipe r, IFocusGroup focuses) {
            var inPos = SCRecipeViewRendererSC.inputItemPos(0, 1);
            builder.addInputSlot(inPos.x(), inPos.y())
                    .addItemStacks(Arrays.stream(r.ingredient().getItems())
                            .map(s -> s.copyWithCount(r.inputCount())).toList());

            ItemStack secondary = r.secondaryOutput();
            int totalOut = secondary.isEmpty() ? 1 : 2;
            var out0 = SCRecipeViewRendererSC.outputItemPos(0, totalOut, false);
            builder.addOutputSlot(out0.x(), out0.y())
                    .addItemStack(r.primaryOutput());

            if (!secondary.isEmpty()) {
                var out1 = SCRecipeViewRendererSC.outputItemPos(1, totalOut, false);
                builder.addOutputSlot(out1.x(), out1.y())
                        .addItemStack(secondary)
                        .addRichTooltipCallback((slot, tooltip) ->
                                tooltip.add(Component.literal(TooltipSC.tr("sc.nei.chance",
                                        SCRecipeViewRendererSC.percentage(r.secondaryChance()).replace("%", "")))));
            }
        }

        @Override
        public void draw(CrusherRecipe r, IRecipeSlotsView slots, GuiGraphics graphics,
                         double mouseX, double mouseY) {
            boolean hasSec = !r.secondaryOutput().isEmpty();
            float[] chances = hasSec ? new float[]{1.0F, r.secondaryChance()} : new float[]{1.0F};
            SCRecipeViewRendererSC.drawMachineCard(
                    graphics, MachineType.CRUSHER, getTitle(),
                    r.euPerTick(), r.ticks(), 0.0F,
                    1, FluidStack.EMPTY, FluidStack.EMPTY,
                    hasSec ? 2 : 1, FluidStack.EMPTY, FluidStack.EMPTY, chances
            );
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, CrusherRecipe r, IRecipeSlotsView view,
                               double mouseX, double mouseY) {
            if (overPowerPillar(mouseX, mouseY)) {
                long total = (long) r.euPerTick() * Math.max(1, r.ticks());
                String sec = String.format(Locale.ROOT, "%.1f", r.ticks() / 20.0F);
                tooltip.add(Component.literal("Уровень: LV (до 32 EU/t)"));
                tooltip.add(Component.literal("Потребление: " + r.euPerTick() + " EU/t"));
                tooltip.add(Component.literal("Цикл: " + sec + " с (" + TooltipSC.shortEu(total) + " EU)"));
            }
        }
    }

    private static final class MachineCategory implements IRecipeCategory<MachineRecipe> {
        private final MachineType type;
        private final IDrawable icon;

        MachineCategory(IGuiHelper gui, MachineType type) {
            this.type = type;
            icon = gui.createDrawableItemStack(new ItemStack(SCCompatInspector.blockForMachine(type)));
        }

        @Override public RecipeType<MachineRecipe> getRecipeType() { return MACHINE_JEI_TYPES.get(type); }
        @Override public Component getTitle() { return SCCompatInspector.blockForMachine(type).getName(); }
        @Override public int getWidth() { return SCRecipeViewRendererSC.W; }
        @Override public int getHeight() { return SCRecipeViewRendererSC.H; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public boolean needsRecipeBorder() { return false; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, MachineRecipe r, IFocusGroup focuses) {
            var inputs = r.itemInputs();
            int shownIn = Math.min(3, inputs.size());
            for (int i = 0; i < shownIn; i++) {
                var ci = inputs.get(i);
                var p = SCRecipeViewRendererSC.inputItemPos(i, shownIn);
                builder.addInputSlot(p.x(), p.y())
                        .addItemStacks(Arrays.stream(ci.ingredient().getItems())
                                .map(s -> s.copyWithCount(ci.count())).toList());
            }

            int fi = 0;
            if (!r.fluidInputA().isEmpty()) {
                var p = SCRecipeViewRendererSC.inputTankPos(fi++, shownIn > 0);
                addFluid(builder, r.fluidInputA(), p.x(), p.y(), true);
            }
            if (!r.fluidInputB().isEmpty()) {
                var p = SCRecipeViewRendererSC.inputTankPos(fi++, shownIn > 0);
                addFluid(builder, r.fluidInputB(), p.x(), p.y(), true);
            }

            List<ItemStack> allOut = new ArrayList<>();
            List<Float> chances = new ArrayList<>();
            for (ItemStack s : r.itemOutputs()) {
                if (allOut.size() < 4) {
                    allOut.add(s);
                    chances.add(1.0F);
                }
            }
            for (var bp : r.byproducts()) {
                if (!bp.stack().isEmpty() && allOut.size() < 4) {
                    allOut.add(bp.stack().copy());
                    chances.add(bp.chance());
                }
            }

            int outFluids = (r.fluidOutputA().isEmpty() ? 0 : 1) + (r.fluidOutputB().isEmpty() ? 0 : 1);
            int fo = 0;
            if (!r.fluidOutputA().isEmpty()) {
                var p = SCRecipeViewRendererSC.outputTankPos(fo++, outFluids, !allOut.isEmpty());
                addFluid(builder, r.fluidOutputA(), p.x(), p.y(), false);
            }
            if (!r.fluidOutputB().isEmpty()) {
                var p = SCRecipeViewRendererSC.outputTankPos(fo++, outFluids, !allOut.isEmpty());
                addFluid(builder, r.fluidOutputB(), p.x(), p.y(), false);
            }

            for (int i = 0; i < allOut.size(); i++) {
                var p = SCRecipeViewRendererSC.outputItemPos(i, allOut.size(), outFluids > 0);
                float ch = chances.get(i);
                IRecipeSlotBuilder slot = builder.addOutputSlot(p.x(), p.y())
                        .addItemStack(allOut.get(i));
                if (ch < 0.999F) {
                    slot.addRichTooltipCallback((s, tooltip) ->
                            tooltip.add(Component.literal(TooltipSC.tr("sc.nei.chance",
                                    SCRecipeViewRendererSC.percentage(ch).replace("%", "")))));
                }
            }
        }

        private static void addFluid(IRecipeLayoutBuilder builder, FluidStack fs, int x, int y, boolean input) {
            if (fs.isEmpty()) return;
            IRecipeSlotBuilder slot = input ? builder.addInputSlot(x, y) : builder.addOutputSlot(x, y);
            long cap = Math.max(1000L, fs.getAmount());
            slot.addFluidStack(fs.getFluid(), fs.getAmount())
                    .setFluidRenderer(cap, false, SCRecipeViewRendererSC.TANK_W, SCRecipeViewRendererSC.TANK_H);
        }

        @Override
        public void draw(MachineRecipe r, IRecipeSlotsView slots, GuiGraphics graphics,
                         double mouseX, double mouseY) {
            int inCount = Math.min(3, r.itemInputs().size());
            List<Float> chList = new ArrayList<>();
            for (int i = 0; i < r.itemOutputs().size() && chList.size() < 4; i++) {
                chList.add(1.0F);
            }
            for (var bp : r.byproducts()) {
                if (!bp.stack().isEmpty() && chList.size() < 4) {
                    chList.add(bp.chance());
                }
            }
            float[] chances = new float[chList.size()];
            for (int i = 0; i < chList.size(); i++) {
                chances[i] = chList.get(i);
            }
            SCRecipeViewRendererSC.drawMachineCard(
                    graphics, type, getTitle(),
                    type.euPerTick(), r.ticks(), r.defectChance(),
                    inCount, r.fluidInputA(), r.fluidInputB(),
                    chances.length, r.fluidOutputA(), r.fluidOutputB(), chances
            );
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, MachineRecipe r, IRecipeSlotsView view,
                               double mouseX, double mouseY) {
            if (overPowerPillar(mouseX, mouseY)) {
                long total = (long) type.euPerTick() * Math.max(1, r.ticks());
                String sec = String.format(Locale.ROOT, "%.1f", r.ticks() / 20.0F);
                tooltip.add(Component.literal("Уровень: " + type.tier().name()
                        + " (до " + type.tier().getVoltage() + " EU/t)"));
                tooltip.add(Component.literal("Потребление: " + type.euPerTick() + " EU/t"));
                tooltip.add(Component.literal("Цикл: " + sec + " с (" + TooltipSC.shortEu(total) + " EU)"));
            }
        }
    }

    private static final class GeneratorCategory implements IRecipeCategory<SCGeneratorRecipeInfo> {
        private final IDrawable icon;

        GeneratorCategory(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(SCContent0.SOLID_FUEL_GENERATOR.get()));
        }

        @Override public RecipeType<SCGeneratorRecipeInfo> getRecipeType() { return GENERATOR_JEI_TYPE; }
        @Override public Component getTitle() { return Component.translatable("sc.nei.gen.name"); }
        @Override public int getWidth() { return SCRecipeViewRendererSC.W; }
        @Override public int getHeight() { return SCRecipeViewRendererSC.H; }
        @Override public IDrawable getIcon() { return icon; }
        @Override public boolean needsRecipeBorder() { return false; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, SCGeneratorRecipeInfo info, IFocusGroup focuses) {
            int fuelItems = Math.min(2, info.fuelItems().size());
            if (info.type() == GeneratorType.SOLID_FUEL
                    || (info.type() == GeneratorType.COMBUSTION && !info.fuelItems().isEmpty())) {
                var p = SCRecipeViewRendererSC.genFuelItemPos(0, 1);
                builder.addInputSlot(p.x(), p.y()).addItemStacks(info.fuelItems());
            } else {
                for (int i = 0; i < fuelItems; i++) {
                    var p = SCRecipeViewRendererSC.genFuelItemPos(i, fuelItems);
                    builder.addInputSlot(p.x(), p.y()).addItemStack(info.fuelItems().get(i));
                }
            }

            int fuelFluids = Math.min(2, info.fuelFluids().size());
            for (int i = 0; i < fuelFluids; i++) {
                FluidStack fs = info.fuelFluids().get(i);
                var p = SCRecipeViewRendererSC.genFuelTankPos(i, fuelItems > 0);
                builder.addInputSlot(p.x(), p.y())
                        .addFluidStack(fs.getFluid(), fs.getAmount())
                        .setFluidRenderer(Math.max(1000L, fs.getAmount()), false,
                                SCRecipeViewRendererSC.TANK_W, SCRecipeViewRendererSC.TANK_H);
            }

            var gp = SCRecipeViewRendererSC.genBlockPos();
            builder.addOutputSlot(gp.x(), gp.y()).addItemStack(info.generatorStack());
        }

        @Override
        public void draw(SCGeneratorRecipeInfo info, IRecipeSlotsView slots, GuiGraphics graphics,
                         double mouseX, double mouseY) {
            SCRecipeViewRendererSC.drawGeneratorCard(graphics, info);
        }

        @Override
        public void getTooltip(ITooltipBuilder tooltip, SCGeneratorRecipeInfo info, IRecipeSlotsView view,
                               double mouseX, double mouseY) {
            if (overPowerPillar(mouseX, mouseY)) {
                tooltip.add(Component.literal(info.line1()));
                tooltip.add(Component.literal(info.line2()));
            }
        }
    }
}
