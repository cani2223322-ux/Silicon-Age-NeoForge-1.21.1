package com.sc.debug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.component.SCDataComponents;
import com.sc.component.SCDataComponents.SavedMachineData;
import com.sc.init.SCContent4;
import com.sc.machine.MachineType;
import com.sc.menu.SCMenuLayout;
import com.sc.recipe.TankUpgradeRecipe;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class ParityAuditGameTestsSC {

    private static final int WATER_AMOUNT = 1_234;

    private static final List<String> REQUIRED_LANG_KEYS = List.of(
            "sc.gui.upgrades",
            "gui.siliconage.upgrades",
            "sc.converter.module.amplifier",
            "sc.crystal.split",
            "sc.tooltip.wl.clear"
    );

    private static final List<String> CORE_OUTPUTS = List.of(
            "crusher",
            "solid_fuel",
            "blast_furnace",
            "centrifuge",
            "tokamak",
            "exo_reactor",
            "singular_reactor",
            "armor_station",
            "singular_station",
            "bridge_controller",
            "wrench"
    );

    private ParityAuditGameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void legacyCableAndPipeRecipesMatch1710(GameTestHelper helper) {
        assertCraft(helper, "cable_singular", 4, 3, 3,
                sc("ingot_hafnium"), sc("cable_exo"), sc("ingot_hafnium"),
                sc("cable_exo"), sc("he_loop_module"), sc("cable_exo"),
                sc("ingot_hafnium"), sc("cable_exo"), sc("ingot_hafnium")
        );

        assertCraft(helper, "cable_exo", 2, 3, 2,
                sc("cable_quantum"), sc("ingot_hafnium"), sc("cable_quantum"),
                sc("ingot_tantalum"), sc("silicon_material_controller"), empty()
        );

        assertCraft(helper, "cable_quantum", 2, 3, 2,
                sc("cable_niobium_titanium"), sc("ingot_platinum"), sc("cable_niobium_titanium"),
                sc("nb3_sn_plate"), sc("liquid_he_cell"), empty()
        );

        assertCraft(helper, "cable_copper_bare", 8, 2, 1,
                stack(Items.COPPER_INGOT), stack(Items.COPPER_INGOT)
        );

        assertCraft(helper, "pipe_steel", 4, 3, 3,
                empty(), sc("ingot_steel"), empty(),
                sc("ingot_steel"), empty(), sc("ingot_steel"),
                empty(), sc("ingot_steel"), empty()
        );

        assertCraft(helper, "pipe_ptfe", 4, 1, 2,
                sc("ptfe_sheet"),
                sc("ptfe_sheet")
        );

        assertCraft(helper, "tube_item_pneumatic", 4, 2, 2,
                stack(Items.GLASS), sc("rubber"),
                empty(), stack(Items.IRON_INGOT)
        );

        assertCraft(helper, "tank_steel", 1, 3, 3,
                sc("ingot_steel"), stack(Items.GLASS), sc("ingot_steel"),
                stack(Items.GLASS), empty(), stack(Items.GLASS),
                sc("ingot_steel"), stack(Items.GLASS), sc("ingot_steel")
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void tankUpgradeRecipePreservesSavedFluidAndMatches1710(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        SavedMachineData expected = new SavedMachineData(
                1,
                true,
                0,
                0L,
                ItemContainerContents.EMPTY,
                SimpleFluidContent.copyOf(new FluidStack(Fluids.WATER, WATER_AMOUNT)),
                SimpleFluidContent.EMPTY,
                CustomData.EMPTY
        );

        ItemStack source = sc("tank_superconductor");
        source.set(SCDataComponents.SAVED_MACHINE.get(), expected);

        CraftingInput input = grid(3, 3,
                sc("ingot_hafnium"), sc("cable_singular"), sc("ingot_hafnium"),
                stack(Items.GLASS), source, stack(Items.GLASS),
                sc("ingot_hafnium"), sc("cable_singular"), sc("ingot_hafnium")
        );

        RecipeHolder<CraftingRecipe> holder = findCraft(level, input, "tank_singular");
        helper.assertTrue(
                holder.value() instanceof TankUpgradeRecipe,
                "Expected TankUpgradeRecipe, got " + holder.id()
        );

        ItemStack result = holder.value().assemble(input, level.registryAccess());
        assertOutput(helper, result, "tank_singular", 1);

        SavedMachineData actual = result.get(SCDataComponents.SAVED_MACHINE.get());
        helper.assertTrue(actual != null, "Upgrade lost SAVED_MACHINE component");
        helper.assertTrue(Objects.equals(expected, actual), "Upgrade mutated SAVED_MACHINE component");
        assertWater(helper, actual.tank1().copy(), "Upgraded singular tank item");

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void legacyRecipeVolumeAndNoMissingCoreOutputs(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var manager = level.getRecipeManager();

        long legacyCount = manager.getRecipes().stream()
                .filter(holder -> holder.id().getNamespace().equals(SiliconAgeMod.MODID))
                .filter(holder -> holder.id().getPath().startsWith("legacy_"))
                .count();

        helper.assertTrue(
                legacyCount >= 450L,
                "Expected >= 450 legacy recipes, got " + legacyCount
        );

        List<RecipeHolder<CraftingRecipe>> crafting = manager.getAllRecipesFor(RecipeType.CRAFTING);
        for (String path : CORE_OUTPUTS) {
            Item output = item(path);
            boolean found = crafting.stream().anyMatch(holder -> {
                CraftingRecipe recipe = holder.value();
                if (recipe.isIncomplete()) {
                    return false;
                }
                ItemStack result = recipe.getResultItem(level.registryAccess());
                return !result.isEmpty()
                        && result.is(output)
                        && result.getCount() > 0
                        && recipe.getIngredients().stream().anyMatch(ing -> !ing.isEmpty());
            });
            helper.assertTrue(found, "Missing valid crafting recipe for " + id(path));
        }

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void machineClearTankAndMatterModeServerLogic(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();

        BlockEntityMachineSC reactor = placeMachine(helper, MachineType.CHEM_REACTOR, new BlockPos(1, 2, 1));
        reactor.getInputTankA().setFluid(new FluidStack(Fluids.WATER, WATER_AMOUNT));
        assertWater(helper, reactor.getInputTankA().getFluid(), "Chemical reactor input A");

        // Without EU, clearTank(0) must refuse and preserve fluid (costs ceil(mb/10) EU).
        helper.assertFalse(
                reactor.clearTank(0),
                "clearTank(0) must fail without sufficient EU"
        );
        assertWater(helper, reactor.getInputTankA().getFluid(), "Chemical reactor input A without EU");

        reactor.setEnergyStoredDirect(10_000L);
        helper.assertTrue(
                reactor.clearTank(0),
                "clearTank(0) must succeed with sufficient EU"
        );
        helper.assertTrue(
                reactor.getInputTankA().getFluid().isEmpty(),
                "clearTank(0) did not empty input A"
        );
        helper.assertFalse(
                reactor.clearTank(0),
                "Repeated clearTank(0) on empty tank must return false"
        );

        BlockEntityMachineSC compressor = placeMachine(helper, MachineType.MATTER_COMPRESSOR, new BlockPos(2, 2, 1));
        boolean initial = compressor.isLiquidMatterMode();
        compressor.toggleLiquidMatterMode();
        helper.assertTrue(
                compressor.isLiquidMatterMode() != initial,
                "Matter compressor mode did not toggle"
        );
        boolean toggled = compressor.isLiquidMatterMode();

        CompoundTag saved = compressor.saveCustomOnly(level.registryAccess());
        compressor.toggleLiquidMatterMode();
        helper.assertTrue(
                compressor.isLiquidMatterMode() == initial,
                "Second toggle did not restore initial mode"
        );
        compressor.loadCustomOnly(saved.copy(), level.registryAccess());
        helper.assertTrue(
                compressor.isLiquidMatterMode() == toggled,
                "Liquid matter mode did not survive NBT round-trip"
        );

        // Layout geometry invariants: upgrade summary fits strictly between 4 upgrade slots and power/battery column.
        helper.assertTrue(
                SCMenuLayout.UPG_TEXT_X >= SCMenuLayout.UPG_X + 4 * 18,
                "Upgrade summary overlaps upgrade slots"
        );
        helper.assertTrue(
                SCMenuLayout.UPG_TEXT_X + SCMenuLayout.UPG_TEXT_W <= SCMenuLayout.GAUGE_X - 4,
                "Upgrade summary overlaps gauge/battery column"
        );
        helper.assertTrue(
                SCMenuLayout.SEPARATOR_Y > SCMenuLayout.UPG_Y + 18,
                "Separator overlaps upgrade slots"
        );

        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void localizationResourcesHaveRequiredKeysAndNoForbiddenChars(GameTestHelper helper) {
        for (String locale : List.of("ru_ru", "en_us")) {
            String path = "/assets/" + SiliconAgeMod.MODID + "/lang/" + locale + ".json";
            try (InputStream stream = ParityAuditGameTestsSC.class.getResourceAsStream(path)) {
                helper.assertTrue(stream != null, "Missing localization resource " + path);
                try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    JsonElement root = JsonParser.parseReader(reader);
                    helper.assertTrue(root.isJsonObject(), "Expected JSON object in " + path);
                    JsonObject translations = root.getAsJsonObject();

                    for (String key : REQUIRED_LANG_KEYS) {
                        JsonElement value = translations.get(key);
                        helper.assertTrue(
                                value != null
                                        && value.isJsonPrimitive()
                                        && value.getAsJsonPrimitive().isString()
                                        && !value.getAsString().isBlank(),
                                "Missing or blank localization key " + locale + ": " + key
                        );
                    }

                    for (var entry : translations.entrySet()) {
                        String key = entry.getKey();
                        JsonElement value = entry.getValue();
                        helper.assertTrue(
                                value.isJsonPrimitive() && value.getAsJsonPrimitive().isString(),
                                "Invalid translation value " + locale + ": " + key
                        );
                        assertAllowedCharacters(helper, locale, key, key);
                        assertAllowedCharacters(helper, locale, key, value.getAsString());
                    }
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Cannot read localization resource " + path, ex);
            }
        }
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SiliconAgeMod.MODID, path);
    }

    private static Item item(String path) {
        ResourceLocation key = id(path);
        return BuiltInRegistries.ITEM.getOptional(key)
                .orElseThrow(() -> new IllegalStateException("Missing registered item " + key));
    }

    private static ItemStack sc(String path) {
        return new ItemStack(item(path));
    }

    private static ItemStack stack(Item item) {
        return new ItemStack(item);
    }

    private static ItemStack empty() {
        return ItemStack.EMPTY;
    }

    private static CraftingInput grid(int width, int height, ItemStack... stacks) {
        if (stacks.length != width * height) {
            throw new IllegalArgumentException(
                    "Invalid crafting grid " + width + "x" + height + ", supplied " + stacks.length + " slots"
            );
        }
        return CraftingInput.of(width, height, Arrays.asList(stacks));
    }

    private static RecipeHolder<CraftingRecipe> findCraft(
            ServerLevel level,
            CraftingInput input,
            String expectedPath
    ) {
        return level.getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, input, level)
                .orElseThrow(() -> new IllegalStateException(
                        "No matching crafting recipe for " + id(expectedPath) + ", input=" + input.items()
                ));
    }

    private static void assertCraft(
            GameTestHelper helper,
            String expectedPath,
            int expectedCount,
            int width,
            int height,
            ItemStack... stacks
    ) {
        ServerLevel level = helper.getLevel();
        CraftingInput input = grid(width, height, stacks);
        RecipeHolder<CraftingRecipe> holder = findCraft(level, input, expectedPath);
        ItemStack result = holder.value().assemble(input, level.registryAccess());
        assertOutput(helper, result, expectedPath, expectedCount);
    }

    private static void assertOutput(
            GameTestHelper helper,
            ItemStack result,
            String expectedPath,
            int expectedCount
    ) {
        helper.assertTrue(
                !result.isEmpty() && result.is(item(expectedPath)) && result.getCount() == expectedCount,
                "Expected " + expectedCount + "x " + id(expectedPath) + ", got " + result
        );
    }

    private static BlockEntityMachineSC placeMachine(
            GameTestHelper helper,
            MachineType type,
            BlockPos relativePos
    ) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(relativePos);
        level.setBlockAndUpdate(pos, SCContent4.machineBlock(type).get().defaultBlockState());
        BlockEntity entity = level.getBlockEntity(pos);
        helper.assertTrue(entity instanceof BlockEntityMachineSC, "Missing machine BE for " + type);
        BlockEntityMachineSC machine = (BlockEntityMachineSC) entity;
        helper.assertTrue(machine.getMachineType() == type, "Expected " + type + ", got " + machine.getMachineType());
        return machine;
    }

    private static void assertWater(GameTestHelper helper, FluidStack fluid, String context) {
        helper.assertTrue(
                !fluid.isEmpty() && fluid.getFluid() == Fluids.WATER && fluid.getAmount() == WATER_AMOUNT,
                context + " must contain exactly 1234 mB water, got " + fluid
        );
    }

    private static void assertAllowedCharacters(
            GameTestHelper helper,
            String locale,
            String key,
            String text
    ) {
        for (int forbidden : new int[]{0x00D7, 0x00AB, 0x00BB}) {
            long count = text.codePoints().filter(cp -> cp == forbidden).count();
            helper.assertTrue(
                    count == 0L,
                    locale + ": " + key + " contains " + count + " occurrences of "
                            + String.format("U+%04X", forbidden)
            );
        }
    }
}
