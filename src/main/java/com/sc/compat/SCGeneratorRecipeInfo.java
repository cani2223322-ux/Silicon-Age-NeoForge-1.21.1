package com.sc.compat;

import com.sc.SiliconAgeMod;
import com.sc.energy.GeneratorType;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.util.TooltipSC;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Shared generator recipe cards for JEI and EMI (1.7.10 GeneratorRecipeHandlerSC parity).
 */
public record SCGeneratorRecipeInfo(
        String idSuffix,
        GeneratorType type,
        List<ItemStack> fuelItems,
        List<FluidStack> fuelFluids,
        ItemStack generatorStack,
        String line1,
        String line2
) {

    public static List<SCGeneratorRecipeInfo> buildAll() {
        List<SCGeneratorRecipeInfo> out = new ArrayList<>();
        for (GeneratorType type : GeneratorType.values()) {
            if (type == GeneratorType.CREATIVE) {
                continue;
            }
            ItemStack genStack = new ItemStack(SCCompatInspector.blockForGenerator(type));
            if (type == GeneratorType.COMBUSTION) {
                out.add(fluidGenerator(type, genStack, "diesel"));
                out.add(solidCombustion(type, genStack));
                continue;
            }
            switch (type.kind()) {
                case SOLID -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type,
                        List.of(new ItemStack(Items.COAL), new ItemStack(Items.CHARCOAL), new ItemStack(Items.COAL_BLOCK)),
                        List.of(), genStack,
                        TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                        TooltipSC.tr("sc.nei.gen.solid", "80.0", TooltipSC.fmt(1600L * type.euPerTick()))
                ));
                case FLUID_FUEL, DUAL_FLUID, EXO -> out.add(fluidGenerator(type, genStack, type.id()));
                case PASSIVE -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type, List.of(), List.of(), genStack,
                        TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                        TooltipSC.tr("sc.nei.gen.solar")
                ));
                case WIND -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type,
                        itemList("wind_rotor"), List.of(), genStack,
                        TooltipSC.tr("sc.nei.gen.output", 128, type.tier().name()),
                        "Зависит от высоты и погоды (нужен ротор)"
                ));
                case WATER -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type,
                        List.of(), List.of(new FluidStack(Fluids.WATER, 1000)), genStack,
                        TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                        "Работает от прилегающих блоков текущей воды"
                ));
                case THERMO -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type,
                        List.of(), List.of(new FluidStack(Fluids.LAVA, 1000), new FluidStack(Fluids.WATER, 1000)), genStack,
                        TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                        "Перепад температур: горячий и холодный блоки рядом"
                ));
                case RTG -> out.add(new SCGeneratorRecipeInfo(
                        type.id(), type,
                        itemList("isotope_capsule"), List.of(), genStack,
                        TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                        "Постоянная генерация от изотопных капсул"
                ));
                case FUSION -> out.add(fusionGenerator(type, genStack));
                case SINGULAR -> {
                    List<ItemStack> items = itemList("matter_capsule");
                    List<FluidStack> fluids = new ArrayList<>();
                    FluidStack he = resolveFluid("liquid_helium", 1000);
                    FluidStack d = resolveFluid("deuterium", 1000);
                    if (!he.isEmpty()) fluids.add(he);
                    if (!d.isEmpty()) fluids.add(d);
                    out.add(new SCGeneratorRecipeInfo(
                            type.id(), type, items, fluids, genStack,
                            TooltipSC.tr("sc.nei.gen.sing1", type.ignitionThreshold() / 1_000_000L, 1000, 131072),
                            TooltipSC.tr("sc.nei.gen.sing2", 2)
                    ));
                }
                default -> {
                }
            }
        }
        return List.copyOf(out);
    }

    private static SCGeneratorRecipeInfo solidCombustion(GeneratorType type, ItemStack genStack) {
        return new SCGeneratorRecipeInfo(
                type.id() + "_solid", type,
                List.of(new ItemStack(Items.COAL), new ItemStack(Items.CHARCOAL)),
                List.of(), genStack,
                TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                TooltipSC.tr("sc.nei.gen.solid", "40.0", TooltipSC.fmt(800L * type.euPerTick()))
        );
    }

    private static SCGeneratorRecipeInfo fluidGenerator(GeneratorType type, ItemStack genStack, String suffix) {
        List<FluidStack> fluids = new ArrayList<>();
        if (type.fuelFluidId() != null) {
            FluidStack f1 = resolveFluid(type.fuelFluidId(), Math.max(1000, type.fuelRateMb() * 20));
            if (!f1.isEmpty()) fluids.add(f1);
        }
        if (type.fuel2FluidId() != null) {
            FluidStack f2 = resolveFluid(type.fuel2FluidId(), Math.max(1000, type.fuel2RateMb() * 20));
            if (!f2.isEmpty()) fluids.add(f2);
        }
        int rate = Math.max(1, type.fuelRateMb());
        double secPerBucket = (1000.0 / rate) / 20.0;
        long euPerBucket = Math.round((1000.0 / rate) * type.euPerTick());
        String line1 = TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name());
        String line2 = TooltipSC.tr("sc.nei.gen.fluid", rate,
                String.format(Locale.ROOT, "%.1f", secPerBucket), TooltipSC.fmt(euPerBucket));
        return new SCGeneratorRecipeInfo(suffix, type, List.of(), fluids, genStack, line1, line2);
    }

    private static SCGeneratorRecipeInfo fusionGenerator(GeneratorType type, ItemStack genStack) {
        List<ItemStack> items = new ArrayList<>();
        items.addAll(itemList("deuterium_cell"));
        items.addAll(itemList("li_blanket_module"));
        List<FluidStack> fluids = new ArrayList<>();
        if (type == GeneratorType.TOKAMAK_XV) {
            FluidStack d = resolveFluid("deuterium", 1000);
            FluidStack he = resolveFluid("liquid_helium", 1000);
            if (!d.isEmpty()) fluids.add(d);
            if (!he.isEmpty()) fluids.add(he);
            return new SCGeneratorRecipeInfo(
                    type.id(), type, items, fluids, genStack,
                    TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), "XV / SV"),
                    TooltipSC.tr("sc.nei.gen.xv1", TooltipSC.shortEu(type.ignitionThreshold()), 1000, 12)
            );
        }
        return new SCGeneratorRecipeInfo(
                type.id(), type, items, fluids, genStack,
                TooltipSC.tr("sc.nei.gen.output", type.euPerTick(), type.tier().name()),
                TooltipSC.tr("sc.nei.gen.fusion1", TooltipSC.shortEu(type.ignitionThreshold()), 8)
        );
    }

    private static List<ItemStack> itemList(String path) {
        ResourceLocation id = SiliconAgeMod.id(path);
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            return List.of();
        }
        Item it = BuiltInRegistries.ITEM.get(id);
        return it == Items.AIR ? List.of() : List.of(new ItemStack(it));
    }

    private static FluidStack resolveFluid(String fluidId, int amount) {
        if ("lava".equals(fluidId)) {
            return new FluidStack(Fluids.LAVA, amount);
        }
        if ("water".equals(fluidId)) {
            return new FluidStack(Fluids.WATER, amount);
        }
        for (SCFluidId fid : SCFluidId.values()) {
            if (fid.id().equals(fluidId)) {
                Fluid f = SCFluids.source(fid).get();
                return new FluidStack(f, amount);
            }
        }
        return FluidStack.EMPTY;
    }
}
