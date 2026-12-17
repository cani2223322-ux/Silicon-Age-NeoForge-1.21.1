package com.sc.compat.jei;

import com.sc.SiliconAgeMod;
import com.sc.compat.SCCompatInspector;
import com.sc.init.SCContent0;
import com.sc.machine.MachineType;
import com.sc.recipe.CrusherRecipe;
import com.sc.recipe.MachineRecipe;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.IRecipeSlotBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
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
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(new ItemStack(SCContent0.CRUSHER.get()), CRUSHER_JEI_TYPE);
        for (MachineType type : MachineType.values()) {
            RecipeType<MachineRecipe> jeiType = MACHINE_JEI_TYPES.get(type);
            registration.addRecipeCatalyst(
                    new ItemStack(SCCompatInspector.blockForMachine(type)), jeiType);
            for (Block plantController : SCCompatInspector.plantControllersFor(type)) {
                registration.addRecipeCatalyst(new ItemStack(plantController), jeiType);
            }
        }
    }

    private static String percentage(float chance) {
        return String.format(Locale.ROOT, "%.1f%%", chance * 100.0F).replace(".0%", "%");
    }

    private static final class CrusherCategory implements IRecipeCategory<CrusherRecipe> {
        private final IDrawable icon;

        CrusherCategory(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(SCContent0.CRUSHER.get()));
        }

        @Override public RecipeType<CrusherRecipe> getRecipeType() { return CRUSHER_JEI_TYPE; }
        @Override public Component getTitle() { return SCContent0.CRUSHER.get().getName(); }
        @Override public int getWidth() { return 148; }
        @Override public int getHeight() { return 44; }
        @Override public IDrawable getIcon() { return icon; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, CrusherRecipe r, IFocusGroup focuses) {
            builder.addInputSlot(8, 14)
                    .addItemStacks(Arrays.stream(r.ingredient().getItems())
                            .map(s -> s.copyWithCount(r.inputCount())).toList())
                    .setStandardSlotBackground();

            builder.addOutputSlot(82, 14)
                    .addItemStack(r.primaryOutput())
                    .setOutputSlotBackground();

            ItemStack secondary = r.secondaryOutput();
            if (!secondary.isEmpty()) {
                builder.addOutputSlot(104, 14)
                        .addItemStack(secondary)
                        .setStandardSlotBackground();
            }
        }

        @Override
        public void draw(CrusherRecipe r, IRecipeSlotsView slots, GuiGraphics graphics,
                         double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            graphics.drawString(font, r.ticks() + "t · " + r.euPerTick() + " EU/t",
                    4, 34, 0xFF404040, false);
            graphics.drawString(font, "->", 48, 18, 0xFF404040, false);
            if (!r.secondaryOutput().isEmpty()) {
                String chance = percentage(r.secondaryChance());
                graphics.drawString(font, chance, 112 - font.width(chance) / 2, 2,
                        0xFF805000, false);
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
        @Override public int getWidth() { return 166; }
        @Override public int getHeight() { return 56; }
        @Override public IDrawable getIcon() { return icon; }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, MachineRecipe r, IFocusGroup focuses) {
            var inputs = r.itemInputs();
            for (int i = 0; i < Math.min(3, inputs.size()); i++) {
                var ci = inputs.get(i);
                builder.addInputSlot(4 + i * 18, 6)
                        .addItemStacks(Arrays.stream(ci.ingredient().getItems())
                                .map(s -> s.copyWithCount(ci.count())).toList())
                        .setStandardSlotBackground();
            }

            addFluid(builder, r.fluidInputA(), 4, true);
            addFluid(builder, r.fluidInputB(), 22, true);

            var outputs = r.itemOutputs();
            for (int i = 0; i < Math.min(3, outputs.size()); i++) {
                builder.addOutputSlot(86 + i * 18, 6)
                        .addItemStack(outputs.get(i))
                        .setStandardSlotBackground();
            }

            var byproducts = r.byproducts();
            for (int i = 0; i < Math.min(2, byproducts.size()); i++) {
                var bp = byproducts.get(i);
                if (bp.stack().isEmpty()) continue;
                builder.addOutputSlot(86 + i * 18, 28)
                        .addItemStack(bp.stack().copy())
                        .setStandardSlotBackground()
                        .addRichTooltipCallback((slot, tooltip) ->
                                tooltip.add(Component.literal(percentage(bp.chance()))));
            }

            addFluid(builder, r.fluidOutputA(), 126, false);
            addFluid(builder, r.fluidOutputB(), 144, false);
        }

        private static void addFluid(IRecipeLayoutBuilder builder, FluidStack fs, int x, boolean input) {
            if (fs.isEmpty()) return;
            IRecipeSlotBuilder slot = input ? builder.addInputSlot(x, 28) : builder.addOutputSlot(x, 28);
            slot.addFluidStack(fs.getFluid(), fs.getAmount())
                    .setFluidRenderer(Math.max(1000L, fs.getAmount()), false, 16, 16)
                    .setStandardSlotBackground();
        }

        @Override
        public void draw(MachineRecipe r, IRecipeSlotsView slots, GuiGraphics graphics,
                         double mouseX, double mouseY) {
            var font = Minecraft.getInstance().font;
            String text = r.ticks() + "t";
            if (r.defectChance() > 0) text += " · Defect: " + percentage(r.defectChance());
            graphics.drawString(font, text, 4, 47, 0xFF404040, false);
            graphics.drawString(font, "->", 64, 18, 0xFF404040, false);
        }
    }
}
