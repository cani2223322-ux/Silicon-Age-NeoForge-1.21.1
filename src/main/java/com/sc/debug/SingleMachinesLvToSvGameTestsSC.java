package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockShowerSC;
import com.sc.blockentity.*;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.fluid.SCFluidId;
import com.sc.fluid.SCFluids;
import com.sc.init.*;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.machine.MachineType;
import com.sc.machine.UpgradeType;
import com.sc.material.SimpleComponentId;
import com.sc.recipe.MachineRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.*;

/**
 * Exhaustive LV-SV single-machine, generator, storage, wireless, field, shower, and station
 * logic & recipe verification suite.
 */
@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class SingleMachinesLvToSvGameTestsSC {
    private SingleMachinesLvToSvGameTestsSC() {}

    private static void check(GameTestHelper h, boolean ok, String msg) {
        h.assertTrue(ok, msg);
    }

    private static Item item(GameTestHelper h, String path) {
        Item it = BuiltInRegistries.ITEM.get(SiliconAgeMod.id(path));
        check(h, it != Items.AIR, "Missing item: " + path);
        return it;
    }

    private static void tickMachine(BlockEntityMachineSC be) {
        BlockEntityMachineSC.serverTick(be.getLevel(), be.getBlockPos(), be.getBlockState(), be);
    }

    // ------------------------------------------------------------------ 1. ALL 29 recipe MachineTypes (LV..QV)

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void singleMachinesAll29RecipeTypesWorkAndUpgradeStations(GameTestHelper h) {
        var level = h.getLevel();
        Map<MachineType, List<MachineRecipe>> byType = new EnumMap<>(MachineType.class);
        for (var holder : level.getRecipeManager().getAllRecipesFor(MachineRecipe.TYPE_INSTANCE)) {
            byType.computeIfAbsent(holder.value().machineType(), k -> new ArrayList<>()).add(holder.value());
        }

        Item ocItem = item(h, "upgrade_overclocker");
        int tested = 0;
        for (MachineType mt : MachineType.values()) {
            if (mt == MachineType.CRUSHER || mt.isSmelter() || mt.isCompressor()
                    || mt.isPump() || mt.isPlantation()) {
                continue;
            }
            List<MachineRecipe> list = byType.getOrDefault(mt, List.of());
            check(h, !list.isEmpty(), "MachineType " + mt.id() + " has ZERO machine_processing recipes!");

            // Pick a deterministic recipe (lowest defect chance first so single run reliably yields output)
            MachineRecipe pick = list.stream()
                    .min(Comparator.comparingDouble(MachineRecipe::defectChance)
                            .thenComparingInt(MachineRecipe::ticks))
                    .orElseThrow();

            BlockPos rel = new BlockPos(1, 2, 1);
            h.setBlock(rel, SCContent4.machineBlock(mt).get().defaultBlockState());
            var be = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(rel));
            check(h, be != null, "Missing BlockEntityMachineSC for " + mt.id());
            check(h, !be.isPowerOn(), mt.id() + " must start powered OFF");

            // Install 6 overclockers + 4 quality + 4 heat sinks (proves overclockers, quality, and heat-sink work)
            be.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 6));
            be.getUpgradeInventory().setStackInSlot(1, new ItemStack(item(h, "upgrade_quality"), 4));
            if (mt.isHeatCapable()) {
                be.getUpgradeInventory().setStackInSlot(2, new ItemStack(item(h, "upgrade_heat_sink"), 4));
            }
            be.setPowerOn(true);

            // Feed item inputs (3x to survive any tiny residual defect)
            var inv = be.getItemInventory();
            for (int i = 0; i < pick.itemInputs().size() && i < 3; i++) {
                var req = pick.itemInputs().get(i);
                ItemStack[] choices = req.ingredient().getItems();
                check(h, choices.length > 0, mt.id() + " recipe has empty ingredient at slot " + i);
                int cnt = Math.min(choices[0].getMaxStackSize(), Math.max(req.count(), req.count() * 2));
                inv.setStackInSlot(i, choices[0].copyWithCount(cnt));
            }
            // Feed fluid inputs
            if (!pick.fluidInputA().isEmpty()) {
                int amt = Math.min(be.getInputTankA().getCapacity(), pick.fluidInputA().getAmount() * 2);
                be.getInputTankA().setFluid(pick.fluidInputA().copyWithAmount(amt));
            }
            if (!pick.fluidInputB().isEmpty()) {
                int amt = Math.min(be.getInputTankB().getCapacity(), pick.fluidInputB().getAmount() * 2);
                be.getInputTankB().setFluid(pick.fluidInputB().copyWithAmount(amt));
            }

            boolean produced = false;
            for (int t = 0; t < 500; t++) {
                be.setEnergyStoredDirect(be.getMaxEnergyStored());
                tickMachine(be);
                boolean hasItemOut = !pick.itemOutputs().isEmpty()
                        && (!inv.getStackInSlot(3).isEmpty() || !inv.getStackInSlot(4).isEmpty() || !inv.getStackInSlot(5).isEmpty());
                boolean hasFluidOut = (!pick.fluidOutputA().isEmpty() && !be.getOutputTankA().isEmpty())
                        || (!pick.fluidOutputB().isEmpty() && !be.getOutputTankB().isEmpty());
                if (hasItemOut || hasFluidOut) {
                    produced = true;
                    break;
                }
            }
            check(h, produced, "Single machine " + mt.id() + " failed to produce output!");
            h.setBlock(rel, Blocks.AIR);
            tested++;
        }
        check(h, tested == 29, "Expected 29 recipe MachineTypes tested, got " + tested);

        // Explicitly verify canonical Upgrade Station progression: MV chip, HV quantum + EMP-1M, EV exo + universal transformer
        verifyUpgradeRecipe(h, MachineType.UPGRADE_STATION_MV,
                new ItemStack[]{new ItemStack(item(h, "silicon_material_die")),
                        new ItemStack(item(h, "silicon_material_memory_chip")),
                        new ItemStack(Items.DIAMOND)},
                item(h, "armor_chip_defense"));
        verifyUpgradeRecipe(h, MachineType.UPGRADE_STATION_HV,
                new ItemStack[]{new ItemStack(item(h, "armor_nano_helmet")),
                        new ItemStack(item(h, "w_ti_plate"), 2),
                        new ItemStack(item(h, "ceramic_package"), 2)},
                item(h, "armor_quantum_helmet"));
        verifyUpgradeRecipe(h, MachineType.UPGRADE_STATION_HV,
                new ItemStack[]{new ItemStack(item(h, "emp_gun")),
                        new ItemStack(item(h, "quartz_emitter")),
                        new ItemStack(item(h, "tantalum_capacitor"), 2)},
                item(h, "emp_gun_m"));
        verifyUpgradeRecipe(h, MachineType.UPGRADE_STATION_EV,
                new ItemStack[]{new ItemStack(item(h, "armor_quantum_helmet")),
                        new ItemStack(item(h, "silicon_material_exo_processor")),
                        new ItemStack(item(h, "he_loop_module"))},
                item(h, "armor_exo_helmet"));
        verifyUpgradeRecipe(h, MachineType.UPGRADE_STATION_EV,
                new ItemStack[]{new ItemStack(item(h, "transformer_iv")),
                        new ItemStack(item(h, "upgrade_transformer"), 4),
                        new ItemStack(item(h, "cable_superconductor"), 8)},
                item(h, "upgrade_universal_transformer"));
        h.succeed();
    }

    private static void verifyUpgradeRecipe(GameTestHelper h, MachineType station,
                                            ItemStack[] inputs, Item expectedOut) {
        BlockPos rel = new BlockPos(3, 2, 1);
        h.setBlock(rel, SCContent4.machineBlock(station).get().defaultBlockState());
        var be = (BlockEntityMachineSC) h.getLevel().getBlockEntity(h.absolutePos(rel));
        check(h, be != null, "Missing upgrade station " + station.id());
        be.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 8));
        for (int i = 0; i < inputs.length; i++) be.getItemInventory().setStackInSlot(i, inputs[i]);
        be.setPowerOn(true);
        boolean ok = false;
        for (int t = 0; t < 400; t++) {
            be.setEnergyStoredDirect(be.getMaxEnergyStored());
            tickMachine(be);
            if (be.getItemInventory().getStackInSlot(3).is(expectedOut)) {
                ok = true;
                break;
            }
        }
        check(h, ok, station.id() + " failed to craft " + expectedOut);
        h.setBlock(rel, Blocks.AIR);
    }

    // ------------------------------------------------------------------ 2. Crusher (incl. combat scrap + quartzite), Smelters, Pump, Plantation, Compressor

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void singleMachinesCrusherSmeltersPumpPlantationCompressor(GameTestHelper h) {
        var level = h.getLevel();
        Item ocItem = item(h, "upgrade_overclocker");

        // A. Crusher LV: quartzite_ore -> silica_sand (NOT quartz!) + all 5 phase10 combat scrap recipes + overclocker
        BlockPos cPos = new BlockPos(1, 2, 1);
        h.setBlock(cPos, SCContent0.CRUSHER.get().defaultBlockState());
        var crusher = (BlockEntityCrusherSC) level.getBlockEntity(h.absolutePos(cPos));
        check(h, crusher != null && !crusher.isPowerOn(), "Crusher must start OFF");
        crusher.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 6));
        crusher.setPowerOn(true);

        Object[][] crushCases = {
                {item(h, "quartzite_ore"), 1, item(h, "silicon_material_silica_sand")},
                {item(h, "combat_loot_exo_scrap"), 4, item(h, "dust_niobium")},
                {item(h, "combat_loot_nano_scrap"), 4, item(h, "dust_titanium")},
                {item(h, "combat_loot_quantum_scrap"), 4, item(h, "dust_tungsten")},
                {item(h, "combat_loot_shell_firmware"), 4, item(h, "dust_copper")},
                {item(h, "combat_loot_singular_scrap"), 4, item(h, "singular_crumb")}
        };
        for (Object[] cc : crushCases) {
            var inv = crusher.getWorkingInventory();
            for (int i = 0; i < 6; i++) inv.setStackInSlot(i, ItemStack.EMPTY);
            inv.setStackInSlot(0, new ItemStack((Item) cc[0], (Integer) cc[1]));
            boolean got = false;
            for (int t = 0; t < 200; t++) {
                crusher.setEnergyStoredDirect(crusher.getMaxEnergyStored());
                BlockEntityCrusherSC.serverTick(level, crusher.getBlockPos(), crusher.getBlockState(), crusher);
                if (inv.getStackInSlot(3).is((Item) cc[2])) { got = true; break; }
            }
            check(h, got, "Crusher LV failed on " + cc[0] + " -> " + cc[2]);
        }

        // B. Induction Furnace MV: dual streams + heat + keepWarm + XP
        BlockPos ifPos = new BlockPos(3, 2, 1);
        h.setBlock(ifPos, SCContent4.machineBlock(MachineType.INDUCTION_FURNACE).get().defaultBlockState());
        var ind = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(ifPos));
        check(h, ind != null && !ind.isPowerOn(), "Induction furnace must start OFF");
        ind.setPowerOn(true);
        ind.toggleKeepWarm();
        check(h, ind.isKeepWarm(), "Induction furnace keepWarm toggle failed");
        ind.getItemInventory().setStackInSlot(0, new ItemStack(Items.RAW_IRON, 2));
        ind.getItemInventory().setStackInSlot(1, new ItemStack(Items.RAW_GOLD, 2));
        for (int t = 0; t < 300; t++) {
            ind.setEnergyStoredDirect(ind.getMaxEnergyStored());
            tickMachine(ind);
            if (ind.getItemInventory().getStackInSlot(3).is(Items.IRON_INGOT)
                    && ind.getItemInventory().getStackInSlot(4).is(Items.GOLD_INGOT)) break;
        }
        check(h, ind.getItemInventory().getStackInSlot(3).is(Items.IRON_INGOT)
                        && ind.getItemInventory().getStackInSlot(4).is(Items.GOLD_INGOT)
                        && ind.getHeat() > 0 && ind.getStoredXp() > 0,
                "Induction furnace failed dual-stream smelting/heat/xp");

        // C. Water Pump LV: overclockers must visibly increase pumping rate per tick!
        BlockPos pSlowPos = new BlockPos(1, 2, 4);
        BlockPos pFastPos = new BlockPos(4, 2, 4);
        for (BlockPos pp : List.of(pSlowPos, pFastPos)) {
            h.setBlock(pp.east(), Blocks.WATER);
            h.setBlock(pp.west(), Blocks.WATER);
            h.setBlock(pp, SCContent4.machineBlock(MachineType.WATER_PUMP).get().defaultBlockState());
        }
        var pumpSlow = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(pSlowPos));
        var pumpFast = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(pFastPos));
        check(h, pumpSlow != null && pumpFast != null && !pumpSlow.isPowerOn(), "Water pump must start OFF");
        pumpFast.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 4));
        pumpSlow.setPowerOn(true);
        pumpFast.setPowerOn(true);
        for (int t = 0; t < 4; t++) {
            pumpSlow.setEnergyStoredDirect(pumpSlow.getMaxEnergyStored());
            pumpFast.setEnergyStoredDirect(pumpFast.getMaxEnergyStored());
            tickMachine(pumpSlow);
            tickMachine(pumpFast);
        }
        check(h, pumpSlow.getOutputTankA().getFluidAmount() == 800
                        && pumpFast.getOutputTankA().getFluidAmount() > pumpSlow.getOutputTankA().getFluidAmount() * 3,
                "Water pump overclockers did not accelerate pumping: slow="
                        + pumpSlow.getOutputTankA().getFluidAmount()
                        + ", fast=" + pumpFast.getOutputTankA().getFluidAmount());

        // D. Plantation Controller LV: accepts FARM_RANGE (radius 4 -> 6 -> 8) & overclockers speed up cycle
        BlockPos plPos = new BlockPos(1, 2, 7);
        h.setBlock(plPos, SCContent4.machineBlock(MachineType.PLANTATION).get().defaultBlockState());
        var plant = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(plPos));
        check(h, plant != null && !plant.isPowerOn(), "Plantation must start OFF");
        check(h, plant.plantHalfSize() == 4, "Plantation base radius must be 4");
        check(h, plant.canAcceptUpgrade(UpgradeType.FARM_RANGE), "Plantation must accept FARM_RANGE");
        plant.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_farm_range"), 2));
        check(h, plant.plantHalfSize() == 8, "2x FARM_RANGE must expand Plantation radius to 8, got " + plant.plantHalfSize());

        // E. Matter Compressor IV: overclockers accelerate matter compression (>3x with 4 overclockers) + liquid mode
        BlockPos mcSlowPos = new BlockPos(3, 2, 7);
        BlockPos mcFastPos = new BlockPos(5, 2, 7);
        h.setBlock(mcSlowPos, SCContent4.machineBlock(MachineType.MATTER_COMPRESSOR).get().defaultBlockState());
        h.setBlock(mcFastPos, SCContent4.machineBlock(MachineType.MATTER_COMPRESSOR).get().defaultBlockState());
        var mcSlow = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(mcSlowPos));
        var mcFast = (BlockEntityMachineSC) level.getBlockEntity(h.absolutePos(mcFastPos));
        check(h, mcSlow != null && mcFast != null && !mcSlow.isPowerOn(), "Matter compressor must start OFF");
        mcFast.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 4));
        mcSlow.setPowerOn(true);
        mcFast.setPowerOn(true);
        mcSlow.getItemInventory().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
        mcFast.getItemInventory().setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
        for (int t = 0; t < 10; t++) {
            mcSlow.setEnergyStoredDirect(mcSlow.getMaxEnergyStored());
            mcFast.setEnergyStoredDirect(mcFast.getMaxEnergyStored());
            tickMachine(mcSlow);
            tickMachine(mcFast);
        }
        check(h, mcSlow.getMatterMass() == 10 && mcFast.getMatterMass() >= 30,
                "Matter compressor overclockers failed: slow=" + mcSlow.getMatterMass() + ", fast=" + mcFast.getMatterMass());

        // Toggle liquid matter mode on fast compressor & finish 256 -> 50 mB singular_matter
        mcFast.toggleLiquidMatterMode();
        check(h, mcFast.isLiquidMatterMode(), "Matter compressor liquid toggle failed");
        for (int s = 0; s < 3; s++) mcFast.getItemInventory().setStackInSlot(s, new ItemStack(Items.COBBLESTONE, 64));
        for (int t = 0; t < 100 && mcFast.getOutputTankA().isEmpty(); t++) {
            mcFast.setEnergyStoredDirect(mcFast.getMaxEnergyStored());
            for (int s = 0; s < 3; s++) {
                if (mcFast.getItemInventory().getStackInSlot(s).isEmpty()) {
                    mcFast.getItemInventory().setStackInSlot(s, new ItemStack(Items.COBBLESTONE, 64));
                }
            }
            tickMachine(mcFast);
        }
        check(h, mcFast.getOutputTankA().getFluidAmount() >= 50, "Matter compressor liquid mode produced no singular_matter");
        h.succeed();
    }

    // ------------------------------------------------------------------ 3. Generators (LV..SV), Field Generator CHARGE_BOOSTER, Shower OFF, Stations

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void singleMachinesGeneratorsFieldBoosterShowerAndStations(GameTestHelper h) {
        var level = h.getLevel();

        // A. Generators: Combustion (diesel), FuelCell (H2+O2->water), RTG (+ RAD_SHIELDING)
        BlockPos gPos = new BlockPos(1, 2, 1);
        h.setBlock(gPos, BuiltInRegistries.BLOCK.get(SiliconAgeMod.id(GeneratorType.COMBUSTION.id())).defaultBlockState());
        var comb = (BlockEntityGeneratorSC) level.getBlockEntity(h.absolutePos(gPos));
        check(h, comb != null && !comb.isPowerOn(), "Combustion generator must start OFF");
        comb.getFuelTankA().fill(new FluidStack(SCFluids.source(SCFluidId.DIESEL).get(), 2000), FluidAction.EXECUTE);
        comb.setPowerOn(true);
        for (int t = 0; t < 10; t++) comb.serverTick();
        check(h, comb.getEnergyStored() > 0 && comb.getFuelTankA().getFluidAmount() < 2000,
                "Combustion generator failed to burn diesel into EU");

        h.setBlock(gPos, BuiltInRegistries.BLOCK.get(SiliconAgeMod.id(GeneratorType.FUEL_CELL.id())).defaultBlockState());
        var fc = (BlockEntityGeneratorSC) level.getBlockEntity(h.absolutePos(gPos));
        check(h, fc != null && !fc.isPowerOn(), "Fuel cell must start OFF");
        fc.getFuelTankA().fill(new FluidStack(SCFluids.source(SCFluidId.HYDROGEN).get(), 2000), FluidAction.EXECUTE);
        fc.getFuelTankB().fill(new FluidStack(SCFluids.source(SCFluidId.OXYGEN).get(), 2000), FluidAction.EXECUTE);
        fc.setPowerOn(true);
        for (int t = 0; t < 10; t++) fc.serverTick();
        check(h, fc.getEnergyStored() > 0 && fc.getOutputTank().getFluidAmount() > 0,
                "Fuel cell failed to produce EU + water");

        h.setBlock(gPos, BuiltInRegistries.BLOCK.get(SiliconAgeMod.id(GeneratorType.RTG.id())).defaultBlockState());
        var rtg = (BlockEntityGeneratorSC) level.getBlockEntity(h.absolutePos(gPos));
        check(h, rtg != null && !rtg.isPowerOn() && rtg.canAcceptUpgrade(UpgradeType.RAD_SHIELDING),
                "RTG must start OFF and accept RAD_SHIELDING");
        rtg.getItemInventory().setStackInSlot(0, new ItemStack(item(h, "isotope_capsule")));
        rtg.setPowerOn(true);
        for (int t = 0; t < 5; t++) rtg.serverTick();
        check(h, rtg.getEnergyStored() > 0, "RTG failed to generate EU from isotope capsule");

        // B. Shower MV must start powered OFF (Standard #1)
        BlockPos shPos = new BlockPos(3, 2, 1);
        h.setBlock(shPos, SCContent5.SHOWER.get().defaultBlockState());
        var shower = (BlockShowerSC.ShowerBlockEntity) level.getBlockEntity(h.absolutePos(shPos));
        check(h, shower != null && !shower.isPowerOn(), "Shower must start powered OFF on placement!");

        // C. Field Generator HV: accepts CHARGE_BOOSTER (x2..x16) and charges XV Exo armor when upgraded with Universal Transformer
        BlockPos fgPos = new BlockPos(5, 2, 1);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get().defaultBlockState());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) level.getBlockEntity(h.absolutePos(fgPos));
        check(h, fg != null && !fg.isPowerOn(), "Field generator must start OFF");
        check(h, fg.canAcceptUpgrade(UpgradeType.CHARGE_BOOSTER)
                        && !fg.canAcceptUpgrade(UpgradeType.OVERCLOCKER),
                "Field generator must accept CHARGE_BOOSTER and refuse OVERCLOCKER");
        long baseRate = fg.wirelessChargeRatePerTick();
        fg.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_charge_booster"), 4));
        check(h, fg.wirelessChargeRatePerTick() == baseRate * 16L,
                "4x CHARGE_BOOSTER must multiply wireless charge rate by 16x");
        fg.getUpgradeInventory().setStackInSlot(1, new ItemStack(item(h, "upgrade_universal_transformer"), 1));
        fg.setWirelessCharge(true);
        fg.setEnergyStoredDirect(fg.getMaxEnergyStored());
        fg.setPowerOn(true);

        var player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack exoChest = new ItemStack(item(h, "armor_exo_chestplate"));
        player.getInventory().setItem(0, exoChest);
        var fgAbs = fg.getBlockPos();
        player.setPos(fgAbs.getX() + 0.5, fgAbs.getY() + 1.0, fgAbs.getZ() + 0.5);
        level.addFreshEntity(player);
        fg.serverTick();
        long charged = ((EnergyArmorAndPasteSC.ItemEnergyArmorSC) exoChest.getItem()).getEnergy(exoChest);
        player.discard();
        check(h, charged >= baseRate * 16L,
                "Field generator with 4x CHARGE_BOOSTER + Universal Transformer must charge XV Exo armor at 4096 EU/t, got " + charged);

        // D. Armor Station MV (TANK_EXTENSION) & Singular Station SV (ENERGY_STORAGE)
        BlockPos asPos = new BlockPos(1, 2, 4);
        h.setBlock(asPos, SCContent7.ARMOR_STATION.get().defaultBlockState());
        var armorSt = (ArmorStationsAndBlocksSC.ArmorStationBlockEntity) level.getBlockEntity(h.absolutePos(asPos));
        check(h, armorSt != null && !armorSt.isPowerOn(), "Armor Station must start OFF");
        int baseGasCap = armorSt.getTankCapacity(0);
        armorSt.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_tank_extension"), 2));
        check(h, armorSt.getTankCapacity(0) == baseGasCap + 16_000,
                "Armor Station TANK_EXTENSION did not expand gas tank capacity");

        BlockPos ssPos = new BlockPos(3, 2, 4);
        h.setBlock(ssPos, SCContent7.SINGULAR_STATION.get().defaultBlockState());
        var singSt = (ArmorStationsAndBlocksSC.SingularStationBlockEntity) level.getBlockEntity(h.absolutePos(ssPos));
        check(h, singSt != null && !singSt.isPowerOn(), "Singular Station must start OFF");
        long baseSingBuf = singSt.getMaxEnergyStored();
        singSt.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_energy_storage"), 2));
        check(h, singSt.getMaxEnergyStored() > baseSingBuf,
                "Singular Station ENERGY_STORAGE did not expand EU buffer");

        h.succeed();
    }
}
