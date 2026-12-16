package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.energy.GeneratorType;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.SCContent4;
import com.sc.machine.MachineType;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;
import com.sc.recipe.MachineRecipe;
import com.sc.registry.SCBookLinks;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase4GameTestsSC {

    private Phase4GameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void phase4RegistryAndEveryRecipeSelectsItself(GameTestHelper h) {
        h.assertTrue(MachineType.values().length == 35, "Expected 35 machines");
        h.assertTrue(GeneratorType.values().length == 23, "Expected 23 generators");
        h.assertTrue(SCToolType.values().length == 17, "Expected 17 tools");

        for (var t : MachineType.values())
            assertBlock(h, SCContent4.machineBlock(t).get(), t.id());
        for (var g : GeneratorType.values())
            assertBlock(h, SCContent4.generatorBlock(g).get(), g.id());
        for (var tool : SCToolType.values())
            h.assertTrue(item(h, tool.id()) == SCContent4.tool(tool).get(),
                    "Wrong tool registration: " + tool);

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        h.assertTrue(unbound.isEmpty(), "Missing handbook bindings: " + unbound);
        var recipes = h.getLevel().getRecipeManager().getAllRecipesFor(MachineRecipe.TYPE_INSTANCE);
        h.assertTrue(recipes.size() >= 60, "Only " + recipes.size() + " processing recipes");

        for (RecipeHolder<MachineRecipe> holder : recipes) {
            var r = holder.value();
            List<ItemStack> stacks = new ArrayList<>();
            for (var required : r.itemInputs()) {
                ItemStack sample = ItemStack.EMPTY;
                for (var candidate : required.ingredient().getItems()) {
                    var copy = candidate.copyWithCount(required.count());
                    if (required.test(copy, r.consumesToolsWhole())) {
                        sample = copy;
                        break;
                    }
                }
                h.assertTrue(!sample.isEmpty(), "Unresolved ingredient: " + holder.id());
                stacks.add(sample);
            }
            h.assertTrue(stacks.size() <= 3, "Too many inputs: " + holder.id());
            while (stacks.size() < 3) stacks.add(ItemStack.EMPTY);
            var input = new MachineRecipe.MachineInput(r.machineType(), stacks,
                    r.fluidInputA(), r.fluidInputB());
            h.assertTrue(r.matches(input, h.getLevel()), "Self-match failed: " + holder.id());
            var selected = select(h, input);
            h.assertTrue(selected.specificity() >= r.specificity(),
                    "Less specific recipe selected for " + holder.id());
        }

        var rolling = select(h, new MachineRecipe.MachineInput(MachineType.ROLLING_MACHINE,
                List.of(tool(SCToolType.MOLD_PLATE), stack(h, "ingot_titanium", 1),
                        ItemStack.EMPTY), FluidStack.EMPTY, FluidStack.EMPTY));
        h.assertTrue(rolling.itemOutputs().stream().anyMatch(s -> s.is(item(h, "ti_plate"))),
                "Titanium and plate mold must select TI_PLATE");

        var air = select(h, new MachineRecipe.MachineInput(MachineType.AIR_SEPARATOR,
                List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY),
                new FluidStack(Fluids.WATER, 1_000), FluidStack.EMPTY));
        var outputs = List.of(air.fluidOutputA(), air.fluidOutputB());
        for (var id : List.of(SCFluidId.LIQUID_HELIUM, SCFluidId.KRYPTON))
            h.assertTrue(outputs.stream().anyMatch(f -> !f.isEmpty()
                    && f.getFluid() == SCFluids.source(id).get()), "Missing output: " + id);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void rollingMachineWearsMoldWhileEuvUpgradeConsumesBlankWhole(GameTestHelper h) {
        var rolling = machine(h, new BlockPos(1, 1, 1), MachineType.ROLLING_MACHINE);
        var station = machine(h, new BlockPos(3, 1, 1), MachineType.UPGRADE_STATION_EV);
        prepare(h, rolling, 8, 0);
        prepare(h, station, 8, 0);
        var a = rolling.getItemInventory();
        var b = station.getItemInventory();
        a.setStackInSlot(0, stack(h, "ingot_aluminium", 1));
        a.setStackInSlot(1, tool(SCToolType.MOLD_PLATE));
        b.setStackInSlot(0, tool(SCToolType.PHOTOMASK));
        b.setStackInSlot(1, stack(h, "ingot_tungsten", 4));
        b.setStackInSlot(2, stack(h, "quartz_chamber", 2));

        h.runAfterDelay(80, () -> {
            h.assertTrue(hasOutput(rolling, item(h, "al_foil")), "Missing AL_FOIL");
            var mold = a.getStackInSlot(1);
            h.assertTrue(mold.is(SCContent4.tool(SCToolType.MOLD_PLATE).get())
                    && mold.getCount() == 1 && mold.getDamageValue() == 1,
                    "Plate mold must survive with exactly one damage");
            h.assertTrue(hasOutput(station, SCContent4.tool(SCToolType.EUV_MASK).get()),
                    "Missing EUV_MASK");
            h.assertTrue(b.getStackInSlot(0).isEmpty(), "PHOTOMASK was not consumed whole");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void sphaleriteYieldsGalliumIndiumAndSwappedFluidsMatch(GameTestHelper h) {
        var zinc = select(h, new MachineRecipe.MachineInput(MachineType.CENTRIFUGE,
                List.of(stack(h, "purified_crushed_ore_zinc", 1), ItemStack.EMPTY,
                        ItemStack.EMPTY), FluidStack.EMPTY, FluidStack.EMPTY));
        assertByproduct(h, zinc, "dust_gallium", 0.35F);
        assertByproduct(h, zinc, "dust_indium", 0.30F);

        var cvd = machine(h, new BlockPos(2, 1, 2), MachineType.CVD_CHAMBER);
        prepare(h, cvd, 8, 4);
        var a = cvd.getInputTankA();
        var b = cvd.getInputTankB();
        fill(h, a, SCFluidId.HYDROGEN, 4_000);
        fill(h, b, SCFluidId.SIHCL3, 4_000);
        var recipe = select(h, new MachineRecipe.MachineInput(MachineType.CVD_CHAMBER,
                List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY),
                a.getFluid().copy(), b.getFluid().copy()));
        h.assertTrue(recipe.fluidInputA().getFluid() == SCFluids.source(SCFluidId.SIHCL3).get()
                && recipe.fluidInputB().getFluid() == SCFluids.source(SCFluidId.HYDROGEN).get(),
                "CVD recipe does not exercise swapped tank order");

        h.runAfterDelay(35, () -> {
            h.assertTrue(hasOutput(cvd, item(h, "silicon_material_electronic_grade_si"))
                    || hasOutput(cvd, item(h, "dust_scrap")), "Missing CVD result or scrap");
            h.assertTrue(a.getFluidAmount() < 4_000 && b.getFluidAmount() < 4_000,
                    "CVD did not consume both swapped fluids");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void matterCompressorSolidAndLiquidModes(GameTestHelper h) {
        var solid = machine(h, new BlockPos(1, 1, 3), MachineType.MATTER_COMPRESSOR);
        var liquid = machine(h, new BlockPos(3, 1, 3), MachineType.MATTER_COMPRESSOR);
        liquid.toggleLiquidMatterMode();
        h.assertTrue(!solid.isLiquidMatterMode() && liquid.isLiquidMatterMode(),
                "Incorrect compressor modes");

        // compress() consumes one item per tick. Advance 240 real processing
        // steps synchronously and leave the final 16 to normal world ticking.
        for (var be : List.of(solid, liquid)) {
            var inv = be.getItemInventory();
            for (int i = 0; i < 3; i++)
                inv.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
            for (int i = 0; i < 240; i++) {
                if (i == 64) {
                    h.assertTrue(inv.getStackInSlot(0).isEmpty(), "First stack not consumed");
                    inv.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
                }
                be.setEnergyStoredDirect(be.getMaxEnergyStored());
                BlockEntityMachineSC.serverTick(h.getLevel(), be.getBlockPos(),
                        be.getBlockState(), be);
            }
            h.assertTrue(be.getMatterMass() == 240, "Expected 240 accumulated matter");
            be.setEnergyStoredDirect(be.getMaxEnergyStored());
        }

        h.runAfterDelay(20, () -> {
            h.assertTrue(hasOutput(solid, item(h, "matter_capsule")), "Missing matter capsule");
            var fluid = liquid.getOutputTankA().getFluid();
            h.assertTrue(fluid.getFluid() == SCFluids.source(SCFluidId.SINGULAR_MATTER).get()
                    && fluid.getAmount() == 50, "Expected 50 mB singular matter");
            for (var be : List.of(solid, liquid)) {
                h.assertTrue(be.getMatterMass() == 0, "Residual matter mass");
                for (int i = 0; i < 3; i++)
                    h.assertTrue(be.getItemInventory().getStackInSlot(i).isEmpty(),
                            "Compressor did not consume all 256 items");
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void steamTurbineFuelCellAndRtgGenerateEu(GameTestHelper h) {
        var steam = generator(h, new BlockPos(1, 1, 2), GeneratorType.STEAM_TURBINE);
        var cell = generator(h, new BlockPos(2, 1, 2), GeneratorType.FUEL_CELL);
        var rtg = generator(h, new BlockPos(3, 1, 2), GeneratorType.RTG);
        fill(h, steam.getFuelTankA(), SCFluidId.STEAM, 2_000);
        fill(h, cell.getFuelTankA(), SCFluidId.HYDROGEN, 1_000);
        fill(h, cell.getFuelTankB(), SCFluidId.OXYGEN, 1_000);
        for (int i = 0; i < 2; i++)
            rtg.getItemInventory().setStackInSlot(i, tool(SCToolType.ISOTOPE_CAPSULE));

        h.runAfterDelay(10, () -> {
            for (var be : List.of(steam, cell, rtg))
                h.assertTrue(be.getEnergyStored() > 0L, "No EU from " + be.getGeneratorType());
            var water = cell.getOutputTank().getFluid();
            h.assertTrue(water.getFluid() == Fluids.WATER && water.getAmount() > 0,
                    "Fuel cell produced no water");
            h.succeed();
        });
    }

    private static MachineRecipe select(GameTestHelper h, MachineRecipe.MachineInput input) {
        var level = h.getLevel();
        MachineRecipe best = null;
        for (var holder : level.getRecipeManager().getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)) {
            var r = holder.value();
            if (r.matches(input, level) && (best == null || r.specificity() > best.specificity()))
                best = r;
        }
        h.assertTrue(best != null, "No matching recipe: " + input);
        return best;
    }

    private static void assertByproduct(GameTestHelper h, MachineRecipe r, String id, float chance) {
        var expected = item(h, id);
        h.assertTrue(r.byproducts().stream().anyMatch(p -> p.stack().is(expected)
                && p.stack().getCount() == 1 && Math.abs(p.chance() - chance) < 0.00001F),
                "Missing whole " + id + " at chance " + chance);
    }

    private static BlockEntityMachineSC machine(GameTestHelper h, BlockPos pos, MachineType type) {
        h.setBlock(pos, SCContent4.machineBlock(type).get());
        var be = entity(h, pos, BlockEntityMachineSC.class);
        h.assertTrue(be.getMachineType() == type, "Wrong machine at " + pos);
        be.setPowerOn(true);
        return be;
    }

    private static BlockEntityGeneratorSC generator(GameTestHelper h, BlockPos pos, GeneratorType type) {
        h.setBlock(pos, SCContent4.generatorBlock(type).get());
        var be = entity(h, pos, BlockEntityGeneratorSC.class);
        h.assertTrue(be.getGeneratorType() == type, "Wrong generator at " + pos);
        be.setPowerOn(true);
        be.setEnergyStoredDirect(0L);
        return be;
    }

    private static void prepare(GameTestHelper h, BlockEntityMachineSC be, int clocks, int quality) {
        // The supplied sources expose upgradeInventory as an inherited protected field.
        try {
            var field = BlockEntityMachineSC.class.getSuperclass().getDeclaredField("upgradeInventory");
            field.setAccessible(true);
            var inv = (ItemStackHandler) field.get(be);
            install(h, inv, UpgradeType.OVERCLOCKER, clocks);
            if (quality > 0) install(h, inv, UpgradeType.QUALITY, quality);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot access machine upgrades", e);
        }
        be.setEnergyStoredDirect(be.getMaxEnergyStored());
        for (int i = 1; i <= 80; i++)
            h.runAfterDelay(i, () -> be.setEnergyStoredDirect(be.getMaxEnergyStored()));
    }

    private static void install(GameTestHelper h, ItemStackHandler inv, UpgradeType type, int count) {
        String name = type.name().toLowerCase(Locale.ROOT);
        String id = BuiltInRegistries.ITEM.containsKey(SiliconAgeMod.id("upgrade_" + name))
                ? "upgrade_" + name : name + "_upgrade";
        var left = stack(h, id, count);
        for (int i = 0; i < inv.getSlots() && !left.isEmpty(); i++)
            left = inv.insertItem(i, left, false);
        h.assertTrue(left.isEmpty(), "Could not install " + count + " " + type);
    }

    private static boolean hasOutput(BlockEntityMachineSC be, Item item) {
        for (int i = 3; i <= 5; i++)
            if (be.getItemInventory().getStackInSlot(i).is(item)) return true;
        return false;
    }

    private static void fill(GameTestHelper h, FluidTank tank, SCFluidId id, int amount) {
        int filled = tank.fill(new FluidStack(SCFluids.source(id).get(), amount), FluidAction.EXECUTE);
        h.assertTrue(filled == amount, "Accepted only " + filled + " mB of " + id);
    }

    private static ItemStack tool(SCToolType type) {
        return new ItemStack(SCContent4.tool(type).get());
    }

    private static ItemStack stack(GameTestHelper h, String id, int count) {
        return new ItemStack(item(h, id), count);
    }

    private static Item item(GameTestHelper h, String path) {
        var item = BuiltInRegistries.ITEM.get(SiliconAgeMod.id(path));
        h.assertTrue(item != Items.AIR, "Missing item: " + path);
        return item;
    }

    private static void assertBlock(GameTestHelper h, Block block, String path) {
        h.assertTrue(SiliconAgeMod.id(path).equals(BuiltInRegistries.BLOCK.getKey(block))
                && item(h, path) == block.asItem(), "Incorrect block registration: " + path);
    }

    private static <T extends BlockEntity> T entity(GameTestHelper h, BlockPos pos, Class<T> type) {
        var be = h.getLevel().getBlockEntity(h.absolutePos(pos));
        h.assertTrue(type.isInstance(be), "Expected " + type.getSimpleName() + " at " + pos);
        return type.cast(be);
    }
}
