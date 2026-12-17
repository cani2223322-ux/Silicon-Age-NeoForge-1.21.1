package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.blockentity.BlockEntitySolidFuelGeneratorSC;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent11;
import com.sc.manual.BookRegistrySC;
import com.sc.manual.BookRegistrySC.BookChapter;
import com.sc.manual.HandbookAndCommandsSC;
import com.sc.material.SiliconMaterial;
import com.sc.registry.SCBookLinks;
import java.util.List;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase11GameTestsSC {
    private Phase11GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void full100PercentHandbookCoverageChaptersSearchAndRecipeLookup(GameTestHelper helper) {
        BookRegistrySC.invalidate();
        List<ResourceLocation> unbound = SCBookLinks.findUnboundRegisteredContent();
        helper.assertTrue(unbound.isEmpty(),
                "Every non-technical Silicon Age block & item must be bound in SCBookLinks; missing: " + unbound);

        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (!SiliconAgeMod.MODID.equals(id.getNamespace()) || SCBookLinks.isTechnical(id)) continue;
            helper.assertTrue(BookRegistrySC.articleFor(id) != null,
                    "BookRegistrySC missing article for registered item: " + id);
        }
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (!SiliconAgeMod.MODID.equals(id.getNamespace()) || SCBookLinks.isTechnical(id)) continue;
            helper.assertTrue(BookRegistrySC.articleFor(id) != null,
                    "BookRegistrySC missing article for registered block: " + id);
        }

        for (BookChapter ch : BookChapter.values()) {
            helper.assertFalse(BookRegistrySC.articlesIn(ch).isEmpty(),
                    "Every BookChapter must contain at least 1 article: " + ch);
        }

        helper.assertFalse(BookRegistrySC.search("tokamak").isEmpty(),
                "Handbook search for 'tokamak' must return articles");

        ServerLevel level = helper.getLevel();
        ItemStack manual = new ItemStack(SCContent11.MANUAL.get());
        helper.assertFalse(BookRegistrySC.recipesFor(level.getRecipeManager(), level.registryAccess(), manual).isEmpty(),
                "BookRegistrySC.recipesFor must find crafting recipe for manual");
        ItemStack transistor = new ItemStack(SCContent1.siliconItem(SiliconMaterial.TRANSISTOR).get());
        helper.assertFalse(BookRegistrySC.recipesFor(level.getRecipeManager(), level.registryAccess(), transistor).isEmpty(),
                "BookRegistrySC.recipesFor must find MachineRecipe entries for transistor");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void all44AdvancementsLoadedAndEnergyAndUpdateCommandsWork(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var advManager = level.getServer().getAdvancements();
        long scMainCount = advManager.getAllAdvancements().stream()
                .map(AdvancementHolder::id)
                .filter(id -> SiliconAgeMod.MODID.equals(id.getNamespace()) && id.getPath().startsWith("main/"))
                .count();
        helper.assertTrue(scMainCount == 44L,
                "Expected all 44 Silicon Age progression advancements loaded, found: " + scMainCount);
        helper.assertTrue(advManager.get(SiliconAgeMod.id("main/start")) != null
                        && advManager.get(SiliconAgeMod.id("main/warden")) != null
                        && advManager.get(SiliconAgeMod.id("main/singular_matrix")) != null,
                "Expected key root and endgame advancements present");

        BlockPos pos = helper.absolutePos(new BlockPos(2, 2, 2));
        HandbookAndCommandsSC.startUpdateProfiler();
        helper.assertTrue(HandbookAndCommandsSC.isUpdateProfilerRunning(), "Update profiler should be running");

        level.setBlockAndUpdate(pos, SCContent0.SOLID_FUEL_GENERATOR.get().defaultBlockState());
        BlockEntitySolidFuelGeneratorSC gen = (BlockEntitySolidFuelGeneratorSC) level.getBlockEntity(pos);
        helper.assertTrue(gen != null, "Expected BlockEntitySolidFuelGeneratorSC");
        gen.setEnergyStoredDirect(1_234L);
        gen.markDirtyAndSync();

        List<String> energyLines = HandbookAndCommandsSC.describeEnergyArea(level, pos, 4);
        helper.assertTrue(energyLines.stream().anyMatch(l -> l.contains("E=1234/")),
                "Expected /scenergy diagnostics to report E=1234/ for SolidFuelGenerator, got: " + energyLines);

        String updReport = HandbookAndCommandsSC.stopUpdateProfiler(10);
        helper.assertFalse(HandbookAndCommandsSC.isUpdateProfilerRunning(), "Update profiler should stop");
        helper.assertTrue(updReport.contains("siliconage:solid_fuel"),
                "Expected /scupdates report to record siliconage:solid_fuel sync, got: " + updReport);
        helper.succeed();
    }
}
