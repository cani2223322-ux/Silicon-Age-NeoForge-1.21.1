package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.init.*;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.UpgradeType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static com.sc.machine.MachineType.*;
import static com.sc.machine.PlantPartKind.*;

/**
 * Exhaustive end-to-end verification of all 6 industrial multiblock factories:
 * every material/branch, logical chain isolation & ordering, reagent/catalyst variants,
 * and high-concurrency parallel station execution.
 */
@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class AllFactoriesStressGameTestsSC {
    private AllFactoriesStressGameTestsSC() {}

    private static void check(GameTestHelper h, boolean ok, String msg) {
        h.assertTrue(ok, msg);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SiliconAgeMod.MODID, path);
    }

    private static Item item(GameTestHelper h, String path) {
        Item it = BuiltInRegistries.ITEM.get(id(path));
        check(h, it != Items.AIR, "Missing item: " + path);
        return it;
    }

    private static Fluid fluid(GameTestHelper h, String path) {
        Fluid fl = BuiltInRegistries.FLUID.get(id(path));
        check(h, fl != Fluids.EMPTY, "Missing fluid: " + path);
        return fl;
    }

    private static BlockFactoryPartSC part(PlantKind kind, PlantPartKind type) {
        return SCContent6.plantBlock(kind, type).get();
    }

    private static void put(GameTestHelper h, IItemHandler inv, int slot, Item it, int count) {
        check(h, inv.insertItem(slot, new ItemStack(it, count), false).isEmpty(),
                "Rejected " + it + " in slot " + slot);
    }

    private static int countOutput(IItemHandler inv, Item it) {
        int sum = 0;
        for (int i = 12; i < 24; i++) {
            ItemStack st = inv.getStackInSlot(i);
            if (st.is(it)) sum += st.getCount();
        }
        return sum;
    }

    private static void clearOutputs(BlockEntityFactoryControllerSC c) {
        var inv = c.getItemInventory();
        for (int i = 12; i < 24; i++) inv.setStackInSlot(i, ItemStack.EMPTY);
    }

    private static void tick(BlockEntityFactoryControllerSC c) {
        BlockEntityFactoryControllerSC.serverTick(c.getLevel(), c.getBlockPos(), c.getBlockState(), c);
    }

    private static BlockEntityFactoryControllerSC build(GameTestHelper h, PlantKind kind, int baseY, int height,
                                                      boolean disposal, int radiators, MachineType... machines) {
        int side = kind.footprintSide();
        int mid = side / 2;
        BlockPos front = new BlockPos(mid, baseY + 1, 0);
        int radPlaced = 0;
        for (int x = 0; x < side; x++) {
            for (int z = 0; z < side; z++) {
                for (int y = 0; y < height; y++) {
                    BlockPos p = new BlockPos(x, baseY + y, z);
                    boolean shell = x == 0 || z == 0 || x == side - 1 || z == side - 1 || y == 0 || y == height - 1;
                    if (!shell) {
                        h.setBlock(p, Blocks.AIR);
                        continue;
                    }
                    if (p.equals(front)) {
                        h.setBlock(p, part(kind, CONTROLLER).defaultBlockState()
                                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
                        continue;
                    }
                    PlantPartKind pk = CASING;
                    if (p.equals(front.west())) pk = ITEM_HATCH;
                    else if (p.equals(front.east())) pk = FLUID_HATCH;
                    else if (p.equals(front.below())) pk = SOCKET;
                    else if (kind.hasRadiator() && y == height - 1 && x > 0 && x < side - 1
                            && z > 0 && z < side - 1 && radPlaced < radiators) {
                        pk = RADIATOR;
                        radPlaced++;
                    }
                    h.setBlock(p, part(kind, pk));
                }
            }
        }
        int inner = side - 2;
        int innerLayers = height - 2;
        int maxCells = inner * inner * innerLayers;
        check(h, machines.length + (disposal ? 1 : 0) <= maxCells,
                "Too many interior blocks for " + kind + " h=" + height);
        int idx = 0;
        for (int ly = 0; ly < innerLayers && idx < machines.length; ly++) {
            for (int lz = 0; lz < inner && idx < machines.length; lz++) {
                for (int lx = 0; lx < inner && idx < machines.length; lx++) {
                    MachineType mt = machines[idx++];
                    Block blk = mt == CRUSHER ? SCContent0.CRUSHER.get() : SCContent4.machineBlock(mt).get();
                    h.setBlock(new BlockPos(1 + lx, baseY + 1 + ly, 1 + lz), blk);
                }
            }
        }
        if (disposal) {
            h.setBlock(new BlockPos(side - 2, baseY + height - 2, side - 2), SCContent3.DISPOSAL_TANK.get());
        }
        var c = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(front));
        check(h, c != null, "Missing controller " + kind);
        c.setPowerOn(true);
        tick(c);
        check(h, c.isFormed() && c.getFormedHeight() == height, "Unformed " + kind + " h=" + height);
        check(h, c.getStations().size() == machines.length,
                kind + " station count mismatch: " + c.getStations().size() + " != " + machines.length);
        return c;
    }

    // ------------------------------------------------------------------ #1 ORES (MV 5x3x5)

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void stressFactory1OresAllOresAndParallelStages(GameTestHelper h) {
        var c = build(h, PlantKind.ORES, 1, 3, false, 0,
                CRUSHER, CRUSHER, ORE_WASHER, ORE_WASHER,
                CENTRIFUGE, CENTRIFUGE, CENTRIFUGE, ELECTRIC_FURNACE, INDUCTION_FURNACE);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        var inv = c.getItemInventory();

        // Batch A: 12 metal ores (vanilla + SiliconAge washed/centrifuged/smelted chains)
        Item[][] batchA = {
                {Items.IRON_ORE, Items.IRON_INGOT},
                {Items.GOLD_ORE, Items.GOLD_INGOT},
                {Items.COPPER_ORE, item(h, "ingot_copper")},
                {item(h, "chalcopyrite_ore"), item(h, "ingot_copper")},
                {item(h, "cassiterite_ore"), item(h, "ingot_tin")},
                {item(h, "galena_ore"), item(h, "ingot_lead")},
                {item(h, "sphalerite_ore"), item(h, "ingot_zinc")},
                {item(h, "argyrodite_ore"), item(h, "ingot_germanium")},
                {item(h, "spodumene_ore"), item(h, "ingot_lithium")},
                {item(h, "sperrylite_ore"), item(h, "ingot_platinum")},
                {item(h, "wolframite_ore"), item(h, "ingot_tungsten")},
                {item(h, "tantalite_ore"), item(h, "ingot_tantalum")}
        };
        for (int i = 0; i < batchA.length; i++) put(h, inv, i, batchA[i][0], 2);

        int maxParallelStages = 0;
        boolean[] producedA = new boolean[batchA.length];
        for (int step = 0; step < 3_000; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 8_000) c.fillFluid(Fluids.WATER, 16_000, false);
            tick(c);
            int run = 0;
            for (int s = 0; s < 4; s++) if (c.isStageRunning(s)) run++;
            if (run > maxParallelStages) maxParallelStages = run;

            boolean allDone = true;
            for (int i = 0; i < batchA.length; i++) {
                if (countOutput(inv, batchA[i][1]) > 0) producedA[i] = true;
                if (!producedA[i]) allDone = false;
            }
            // Clear finished outputs periodically so 12 output slots never saturate during multi-ore batch
            int usedOut = 0;
            for (int i = 12; i < 24; i++) if (!inv.getStackInSlot(i).isEmpty()) usedOut++;
            if (usedOut >= 9) clearOutputs(c);
            if (allDone && maxParallelStages == 4) break;
        }
        for (int i = 0; i < batchA.length; i++) {
            check(h, producedA[i], "ORES batchA failed to produce " + batchA[i][1] + " from " + batchA[i][0]);
        }
        check(h, maxParallelStages == 4, "ORES must run ALL 4 stages in parallel, got " + maxParallelStages);

        // Drain batch A completely, then run Batch B: remaining SA + gem/special ores
        for (int step = 0; step < 1_000; step++) {
            clearOutputs(c);
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 8_000) c.fillFluid(Fluids.WATER, 16_000, false);
            tick(c);
        }
        clearOutputs(c);
        check(h, c.getPersistentData().getList("scPlantWork", Tag.TAG_COMPOUND).isEmpty(),
                "ORES left stranded items in WORK buffer after batch A");

        Item[][] batchB = {
                {item(h, "baddeleyite_ore"), item(h, "ingot_zirconium")},
                {item(h, "monazite_ore"), item(h, "ingot_neodymium")},
                {item(h, "bauxite_ore"), item(h, "dust_aluminium_oxide")},
                {item(h, "ilmenite_ore"), item(h, "ingot_titanium")},
                {item(h, "magnesite_ore"), item(h, "crushed_ore_magnesium")},
                {item(h, "quartzite_ore"), item(h, "silicon_material_silica_sand")},
                {Items.COAL_ORE, Items.COAL},
                {Items.DIAMOND_ORE, Items.DIAMOND},
                {Items.EMERALD_ORE, Items.EMERALD},
                {Items.REDSTONE_ORE, Items.REDSTONE},
                {Items.LAPIS_ORE, Items.LAPIS_LAZULI},
                {Items.ANCIENT_DEBRIS, Items.NETHERITE_SCRAP}
        };
        for (int i = 0; i < batchB.length; i++) put(h, inv, i, batchB[i][0], 1);

        boolean[] producedB = new boolean[batchB.length];
        for (int step = 0; step < 2_500; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 8_000) c.fillFluid(Fluids.WATER, 16_000, false);
            tick(c);
            boolean allDone = true;
            for (int i = 0; i < batchB.length; i++) {
                if (countOutput(inv, batchB[i][1]) > 0) producedB[i] = true;
                if (!producedB[i]) allDone = false;
            }
            int usedOut = 0;
            for (int i = 12; i < 24; i++) if (!inv.getStackInSlot(i).isEmpty()) usedOut++;
            if (usedOut >= 9) clearOutputs(c);
            if (allDone) break;
        }
        for (int i = 0; i < batchB.length; i++) {
            check(h, producedB[i], "ORES batchB failed to produce " + batchB[i][1] + " from " + batchB[i][0]);
        }

        // Verify lastStage=0 stops at crushed ore (never washes/smelts)
        for (int step = 0; step < 600; step++) {
            clearOutputs(c);
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        clearOutputs(c);
        c.setLastStage(0);
        put(h, inv, 0, item(h, "chalcopyrite_ore"), 1);
        for (int step = 0; step < 400 && countOutput(inv, item(h, "crushed_ore_copper")) == 0; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        check(h, countOutput(inv, item(h, "crushed_ore_copper")) > 0
                        && countOutput(inv, item(h, "ingot_copper")) == 0,
                "ORES lastStage=0 must stop at crushed_ore_copper");
        h.succeed();
    }

    // ------------------------------------------------------------------ #2 ORES_ADV (HV 7x5x7)

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void stressFactory2OresAdvAll5LinesParallelAutoMgAndOrders(GameTestHelper h) {
        // Part A: 7x4x7 ORES_ADV running ALL 5 lines simultaneously (including raw iron_ore -> steel and raw_titanium -> titanium!)
        var c = build(h, PlantKind.ORES_ADV, 1, 4, true, 0,
                CRUSHER, CRUSHER, CRUSHER,
                ORE_WASHER, ORE_WASHER,
                CENTRIFUGE, CENTRIFUGE, CENTRIFUGE,
                INDUCTION_FURNACE, INDUCTION_FURNACE,
                KILN, KILN,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                CHEM_REACTOR, CHEM_REACTOR,
                BLAST_FURNACE, BLAST_FURNACE);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        if (!c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_STEEL)) {
            c.toggleLine(BlockEntityFactoryControllerSC.LINE_STEEL);
        }
        var inv = c.getItemInventory();
        put(h, inv, 0, item(h, "chalcopyrite_ore"), 8);
        put(h, inv, 1, item(h, "wolframite_ore"), 6);
        put(h, inv, 2, item(h, "magnesite_ore"), 12);
        put(h, inv, 3, item(h, "bauxite_ore"), 8);
        put(h, inv, 4, Items.IRON_ORE, 8);          // Full ore -> smelt -> steel chain!
        put(h, inv, 5, item(h, "ilmenite_ore"), 6);
        put(h, inv, 6, item(h, "deepslate_ilmenite_ore"), 4); // Also verify deepslate ilmenite!
        put(h, inv, 32, Items.COAL, 32);
        put(h, inv, 34, item(h, "halite_ore"), 24);
        put(h, inv, 36, item(h, "ingot_magnesium"), 16);

        Item[] expected = {
                item(h, "ingot_copper"),
                item(h, "ingot_tungsten"),
                item(h, "ingot_magnesium"),
                item(h, "ingot_aluminium"),
                item(h, "ingot_steel"),
                item(h, "ingot_titanium")
        };
        boolean[] got = new boolean[expected.length];
        int maxKinds = 0;
        int maxLines = 0;
        for (int step = 0; step < 3_500; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 16_000) c.fillFluid(Fluids.WATER, 32_000, false);
            tick(c);
            int rk = 0;
            for (int k = 0; k < BlockEntityFactoryControllerSC.ADV_KINDS; k++) if (c.isKindRunning(k)) rk++;
            if (rk > maxKinds) maxKinds = rk;
            int rl = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.ADV_LINES; l++) {
                if (c.getLineState(l) == BlockEntityFactoryControllerSC.L_WORK) rl++;
            }
            if (rl > maxLines) maxLines = rl;

            boolean all = true;
            for (int i = 0; i < expected.length; i++) {
                if (countOutput(inv, expected[i]) > 0) got[i] = true;
                if (!got[i]) all = false;
            }
            int usedOut = 0;
            for (int i = 12; i < 24; i++) if (!inv.getStackInSlot(i).isEmpty()) usedOut++;
            if (usedOut >= 10) clearOutputs(c);
            if (all && maxKinds >= 6 && maxLines >= 4) break;
        }
        for (int i = 0; i < expected.length; i++) {
            check(h, got[i], "ORES_ADV all-5-lines missed output: " + expected[i]);
        }
        check(h, maxKinds >= 6, "ORES_ADV must run >=6 machine kinds in parallel, got " + maxKinds);
        check(h, maxLines >= 4, "ORES_ADV must run >=4 lines in parallel, got " + maxLines);
        // Verify Disposal Tank keeps NaOH destroyed
        for (int t = 0; t < 25; t++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        check(h, c.getFluidAmount(fluid(h, "naoh")) <= 4000, "ORES_ADV Disposal Tank failed to keep NaOH low");

        // Part B: Auto-Magnesium for Titanium when LINE_MAGNESIUM is OFF + Order completion limit
        var b = build(h, PlantKind.ORES_ADV, 6, 3, true, 0,
                CRUSHER, CENTRIFUGE, KILN, CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE);
        b.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        b.toggleLine(BlockEntityFactoryControllerSC.LINE_ORES);
        b.toggleLine(BlockEntityFactoryControllerSC.LINE_MAGNESIUM);
        b.toggleLine(BlockEntityFactoryControllerSC.LINE_ALUMINIUM);
        // Now ONLY LINE_TITANIUM is enabled! Set order = 2 ingots
        b.changeLineOrder(BlockEntityFactoryControllerSC.LINE_TITANIUM, 2);
        var bInv = b.getItemInventory();
        put(h, bInv, 0, item(h, "ilmenite_ore"), 4);
        put(h, bInv, 1, item(h, "magnesite_ore"), 8); // NO pre-made magnesium ingots!
        put(h, bInv, 32, item(h, "coke"), 8);
        put(h, bInv, 34, item(h, "halite_ore"), 8);
        Item ti = item(h, "ingot_titanium");
        Item mg = item(h, "ingot_magnesium");
        for (int step = 0; step < 3_000 && !b.isLineOrderDone(BlockEntityFactoryControllerSC.LINE_TITANIUM); step++) {
            b.setEnergyStoredDirect(b.getMaxEnergyStored());
            if (b.getFluidAmount(Fluids.WATER) < 12_000) b.fillFluid(Fluids.WATER, 32_000, false);
            tick(b);
        }
        check(h, countOutput(bInv, ti) >= 2 && b.isLineOrderDone(BlockEntityFactoryControllerSC.LINE_TITANIUM),
                "ORES_ADV failed auto-magnesium-for-titanium with LINE_MAGNESIUM OFF: ti="
                        + countOutput(bInv, ti) + ", made=" + b.getLineMade(BlockEntityFactoryControllerSC.LINE_TITANIUM));
        check(h, countOutput(bInv, mg) == 0,
                "Magnesium made for Titanium must stay internal and not leak to Output while LINE_MAGNESIUM is OFF");
        h.succeed();
    }

    // ------------------------------------------------------------------ #3 CHEMISTRY (HV 5x3x5)

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void stressFactory3ChemistryAll7FluidsCatalystsAndParallel(GameTestHelper h) {
        var c = build(h, PlantKind.CHEMISTRY, 1, 3, true, 0,
                AIR_SEPARATOR,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR,
                REFINERY);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        // Enable 7th line (HCl, OFF by default) -> ALL 7 lines ON!
        c.toggleLine(6);
        check(h, c.isLineEnabled(6), "CHEMISTRY HCl line must be enabled");
        // Lower targets to 4 buckets so all 7 reach target fast
        for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_LINES; l++) {
            int cur = c.getChemTargetBuckets(l);
            if (cur > 4) c.changeChemTarget(l, 4 - cur);
        }

        var inv = c.getItemInventory();
        put(h, inv, 0, item(h, "halite_ore"), 64);
        put(h, inv, 1, Items.COAL, 64);
        put(h, inv, 2, item(h, "dust_lithium"), 32);
        // Use Palladium catalyst (verify 4-run catalyst works in CHEMISTRY too)
        put(h, inv, 3, item(h, "dust_palladium"), 4);
        // Also place EV dust_zirconium to prove HV CHEMISTRY strictly blocks EV zrcl4 synthesis!
        put(h, inv, 4, item(h, "dust_zirconium"), 8);
        put(h, inv, 5, item(h, "dust_carbon"), 16);

        Fluid[] all7 = {
                fluid(h, "oxygen"), fluid(h, "argon"), fluid(h, "photoresist"),
                fluid(h, "developer"), fluid(h, "hf"), fluid(h, "bcl3"), fluid(h, "hcl")
        };
        int maxStages = 0;
        int maxLines = 0;
        for (int step = 0; step < 3_000; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 16_000) c.fillFluid(Fluids.WATER, 32_000, false);
            tick(c);
            int rs = 0;
            for (int s = 0; s < 4; s++) if (c.isStageRunning(s)) rs++;
            if (rs > maxStages) maxStages = rs;
            int rl = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_LINES; l++) {
                if (c.getChemLineState(l) == BlockEntityFactoryControllerSC.C_WORK) rl++;
            }
            if (rl > maxLines) maxLines = rl;

            boolean allOk = true;
            for (Fluid f : all7) if (c.getFluidAmount(f) <= 0) { allOk = false; break; }
            if (allOk && maxStages == 4 && maxLines >= 4) break;
        }
        for (int i = 0; i < all7.length; i++) {
            check(h, c.getFluidAmount(all7[i]) > 0,
                    "CHEMISTRY missed fluid #" + i + " (" + BlockEntityFactoryControllerSC.CHEM_LINE_FLUIDS[i] + ")");
        }
        check(h, c.getFluidAmount(fluid(h, "zrcl4")) == 0,
                "HV CHEMISTRY must NOT synthesize EV zrcl4!");
        check(h, countOutput(inv, item(h, "polymer_plate")) > 0 || countOutput(inv, item(h, "ptfe_sheet")) > 0,
                "CHEMISTRY Refinery (palladium) must output polymer_plate/ptfe_sheet");
        check(h, maxStages == 4, "CHEMISTRY must run all 4 machine stages in parallel, got " + maxStages);
        check(h, maxLines >= 4, "CHEMISTRY must run >=4 lines in parallel, got " + maxLines);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void stressFactory3ChemistryHydrogenWithFullO2AndHatchProtection(GameTestHelper h) {
        // Reproduce live deadlock: O2 tank 100% full, no Disposal Tank, O2 spill OFF -> alkaline_water must still make H2 -> photoresist & HF!
        var c = build(h, PlantKind.CHEMISTRY, 1, 3, false, 0,
                AIR_SEPARATOR,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                CHEM_REACTOR, CHEM_REACTOR,
                REFINERY);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        Fluid o2 = fluid(h, "oxygen");
        Fluid naoh = fluid(h, "naoh");
        Fluid h2 = fluid(h, "hydrogen");
        Fluid f2 = fluid(h, "fluorine");
        Fluid oil = fluid(h, "crude_oil");
        Fluid resist = fluid(h, "photoresist");
        Fluid hf = fluid(h, "hf");

        c.fillFluid(o2, c.getTankCapacityMb(), false);
        c.fillFluid(naoh, 4_000, false);
        c.fillFluid(Fluids.WATER, c.getTankCapacityMb(), false);

        // Verify fluid hatch NEVER drains input Water or internal intermediates (H2, F2, crude_oil)
        c.fillFluid(h2, 1_000, false);
        c.fillFluid(f2, 1_000, false);
        c.fillFluid(oil, 1_000, false);
        var fh = c.getHatchFluidHandler(0, null);
        check(h, fh.drain(new net.neoforged.neoforge.fluids.FluidStack(Fluids.WATER, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "CHEMISTRY hatch must never drain input Water");
        check(h, fh.drain(new net.neoforged.neoforge.fluids.FluidStack(h2, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "CHEMISTRY hatch must never drain internal Hydrogen");
        check(h, fh.drain(new net.neoforged.neoforge.fluids.FluidStack(f2, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "CHEMISTRY hatch must never drain internal Fluorine");
        check(h, fh.drain(new net.neoforged.neoforge.fluids.FluidStack(oil, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE).isEmpty(),
                "CHEMISTRY hatch must never drain internal Crude Oil");
        c.drainFluid(h2, 1_000, false);
        c.drainFluid(f2, 1_000, false);
        c.drainFluid(oil, 1_000, false);

        var inv = c.getItemInventory();
        put(h, inv, 0, Items.COAL, 32);
        put(h, inv, 1, item(h, "dust_lithium"), 16);
        put(h, inv, 2, item(h, "dust_platinum"), 4);

        for (int step = 0; step < 2_500; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 16_000) c.fillFluid(Fluids.WATER, 32_000, false);
            tick(c);
            if (c.getFluidAmount(resist) > 0 && c.getFluidAmount(hf) > 0) break;
        }
        check(h, c.getFluidAmount(resist) > 0, "CHEMISTRY must synthesize Photoresist via alkaline_water even with O2 tank 100% full");
        check(h, c.getFluidAmount(hf) > 0, "CHEMISTRY must synthesize HF via alkaline_water even with O2 tank 100% full");
        h.succeed();
    }

    // ------------------------------------------------------------------ #4 CHEMISTRY_ADV (EV 7x4x7)

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void stressFactory4ChemistryAdvAll22SubstancesAltCatalystsAndParallel(GameTestHelper h) {
        var c = build(h, PlantKind.CHEMISTRY_ADV, 1, 4, true, 0,
                AIR_SEPARATOR, AIR_SEPARATOR, AIR_SEPARATOR,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR,
                REFINERY, REFINERY, REFINERY);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
            c.changeChemAdvTarget(l, -14); // 16 -> 2 buckets
        }
        var inv = c.getItemInventory();
        put(h, inv, 0, item(h, "halite_ore"), 64);
        put(h, inv, 1, Items.COAL, 64);
        put(h, inv, 2, item(h, "dust_lithium"), 32);
        put(h, inv, 3, item(h, "dust_neodymium"), 16);
        put(h, inv, 4, item(h, "dust_palladium"), 2);  // Alternative catalyst Pd (1 = 4 runs!)
        put(h, inv, 5, item(h, "dust_arsenic"), 16);
        put(h, inv, 6, item(h, "dust_titanium"), 16);
        put(h, inv, 7, item(h, "coke"), 32);           // Coke instead of dust_carbon!
        put(h, inv, 8, item(h, "dust_zirconium"), 32);
        put(h, inv, 9, item(h, "silicon_material_metallurgical_si"), 16);
        put(h, inv, 10, item(h, "dust_lanthanum"), 16); // Alternative cracking catalyst La!
        put(h, inv, 11, item(h, "halite_ore"), 64);

        int maxStages = 0;
        int maxLines = 0;
        for (int step = 0; step < 3_500; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 32_000) c.fillFluid(Fluids.WATER, 64_000, false);
            tick(c);
            int rs = 0;
            for (int s = 0; s < 4; s++) if (c.isStageRunning(s)) rs++;
            if (rs > maxStages) maxStages = rs;
            int rl = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
                if (c.getChemAdvLineState(l) == BlockEntityFactoryControllerSC.C_WORK) rl++;
            }
            if (rl > maxLines) maxLines = rl;

            boolean all22 = true;
            for (int f = 1; f < BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS; f++) {
                if (c.getChemAdvFluidMb(f) <= 0) { all22 = false; break; }
            }
            if (all22 && maxStages == 4 && maxLines >= 5) break;
        }
        for (int f = 1; f < BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS; f++) {
            check(h, c.getChemAdvFluidMb(f) > 0,
                    "CHEMISTRY_ADV alt-catalysts missed fluid #" + f + " ("
                            + BlockEntityFactoryControllerSC.CHEM_ADV_TANK_FLUIDS[f] + ")");
        }
        check(h, countOutput(inv, item(h, "rubber")) > 0, "Lanthanum cracking must output rubber");
        check(h, countOutput(inv, item(h, "ptfe_sheet")) > 0, "Palladium polymerization must output ptfe_sheet");
        check(h, maxStages == 4, "CHEMISTRY_ADV must run all 4 machine stages in parallel, got " + maxStages);
        check(h, maxLines >= 5, "CHEMISTRY_ADV must run >=5 substance lines in parallel, got " + maxLines);
        h.succeed();
    }

    // ------------------------------------------------------------------ #5 ELECTRONICS (HV 5x3x5)

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void stressFactory5ElectronicsAllDopantsTargetsGaAsAndParallel(GameTestHelper h) {
        String[][] combos = {
                {"bcl3", "sputter_target_copper"},
                {"ph3", "sputter_target_aluminium"},
                {"ash3", "sputter_target_tungsten"}
        };
        int maxNodesOverall = 0;
        for (int ci = 0; ci < combos.length; ci++) {
            var c = build(h, PlantKind.ELECTRONICS, 1 + ci * 4, 3, false, 6,
                    WIRE_SAW, OXIDATION_FURNACE, OXIDATION_FURNACE, PHOTORESIST_COATER,
                    STEPPER, ETCHING_BATH, ION_IMPLANTER, SPUTTERER, DICING_SAW);
            c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
            var inv = c.getItemInventory();
            put(h, inv, 24, item(h, "diamond_wire"), 1);
            put(h, inv, 25, item(h, "photomask"), 1);
            put(h, inv, 26, item(h, combos[ci][1]), 1);
            put(h, inv, 27, item(h, "diamond_blade"), 1);
            put(h, inv, 0, item(h, "silicon_material_si_ingot"), 16);
            if (ci == 0) {
                // Also verify GaAs ingots are sliced cleanly without stalling the fab (4 ingots avoids defect RNG flake)
                put(h, inv, 1, item(h, "silicon_material_gaas_ingot"), 4);
            }
            Fluid dopant = fluid(h, combos[ci][0]);
            Item die = item(h, "silicon_material_die");
            int maxNodes = 0;
            for (int step = 0; step < 2_500; step++) {
                c.setEnergyStoredDirect(c.getMaxEnergyStored());
                refillElecFluids(h, c, dopant);
                tick(c);
                int rn = 0;
                for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
                    if (c.isElecNodeRunning(n)) rn++;
                }
                if (rn > maxNodes) maxNodes = rn;
                if (countOutput(inv, die) >= 16 && maxNodes >= 5
                        && (ci != 0 || countOutput(inv, item(h, "silicon_material_gaas_wafer")) >= 1)) {
                    break;
                }
            }
            if (maxNodes > maxNodesOverall) maxNodesOverall = maxNodes;
            check(h, countOutput(inv, die) >= 16,
                    "ELECTRONICS combo " + combos[ci][0] + "+" + combos[ci][1]
                            + " produced only " + countOutput(inv, die) + " dies");
            if (ci == 0) {
                check(h, countOutput(inv, item(h, "silicon_material_gaas_wafer")) >= 1,
                        "ELECTRONICS failed to slice gaas_ingot -> gaas_wafer");
            }
        }
        check(h, maxNodesOverall >= 5,
                "ELECTRONICS must run >=5 chain nodes in parallel, got " + maxNodesOverall);
        h.succeed();
    }

    private static void refillElecFluids(GameTestHelper h, BlockEntityFactoryControllerSC c, Fluid dopant) {
        Fluid[] base = {
                Fluids.WATER, fluid(h, "oxygen"), fluid(h, "argon"),
                fluid(h, "photoresist"), fluid(h, "developer"), fluid(h, "hf"), dopant
        };
        for (Fluid f : base) {
            if (c.getFluidAmount(f) < 8_000) c.fillFluid(f, 16_000, false);
        }
    }

    // ------------------------------------------------------------------ #6 ELECTRONICS_ADV (HV/EV 7x4x7)

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void stressFactory6ElectronicsAdvAll6LinesIsolationAltReagentsAndParallel(GameTestHelper h) {
        // Part A: Full 7x4x7 fab, ALL 6 lines ON, SA ingot_copper + PH3 dopant + Tungsten target
        var c = build(h, PlantKind.ELECTRONICS_ADV, 1, 4, false, 12,
                WIRE_SAW, WIRE_SAW,
                OXIDATION_FURNACE, OXIDATION_FURNACE, OXIDATION_FURNACE,
                PHOTORESIST_COATER, PHOTORESIST_COATER,
                STEPPER_EV, STEPPER_EV,
                ETCHING_BATH, ETCHING_BATH,
                ION_IMPLANTER, ION_IMPLANTER,
                SPUTTERER, SPUTTERER,
                DICING_SAW, DICING_SAW,
                ROLLING_MACHINE, ROLLING_MACHINE, ROLLING_MACHINE,
                CHEM_REACTOR, CHEM_REACTOR,
                KILN, KILN,
                EUV_LITHOGRAPH, EUV_LITHOGRAPH,
                PACKAGER, PACKAGER, PACKAGER, PACKAGER);
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        c.toggleLine(BlockEntityFactoryControllerSC.EADV_HFO2);
        c.toggleLine(BlockEntityFactoryControllerSC.EADV_PROCESSOR);

        var inv = c.getItemInventory();
        put(h, inv, 24, item(h, "diamond_wire"), 1);
        put(h, inv, 25, item(h, "photomask"), 1);
        put(h, inv, BlockEntityFactoryControllerSC.SPARE_TOOL_START + 1, item(h, "photomask"), 1);
        put(h, inv, 26, item(h, "sputter_target_tungsten"), 1);
        put(h, inv, 27, item(h, "diamond_blade"), 1);
        put(h, inv, 28, item(h, "mold_lead_frame_3"), 1);
        put(h, inv, 29, item(h, "mold_lead_frame_16"), 1);
        put(h, inv, 30, item(h, "mold_lead_frame_40"), 1);
        put(h, inv, 31, item(h, "euv_mask"), 1);

        put(h, inv, 0, item(h, "silicon_material_si_ingot"), 48);
        put(h, inv, 1, item(h, "ingot_copper"), 64); // SiliconAge copper ingot
        put(h, inv, 2, item(h, "polymer_plate"), 48);
        put(h, inv, 3, item(h, "dust_aluminium_oxide"), 64);
        put(h, inv, 4, item(h, "dust_hafnium"), 24);

        Item[] products = {
                item(h, "silicon_material_die"),
                item(h, "silicon_material_transistor"),
                item(h, "silicon_material_memory_chip"),
                item(h, "silicon_material_controller"),
                item(h, "hfo2_die"),
                item(h, "silicon_material_processor")
        };
        Fluid ph3 = fluid(h, "ph3");
        Fluid krypton = fluid(h, "krypton");
        int maxNodes = 0;
        int maxLines = 0;
        for (int step = 0; step < 3_500; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            refillElecFluids(h, c, ph3);
            if (c.getFluidAmount(krypton) < 8_000) c.fillFluid(krypton, 16_000, false);
            tick(c);
            int rn = 0;
            for (int n = 0; n < BlockEntityFactoryControllerSC.EADV_NODES; n++) if (c.isEAdvNodeRunning(n)) rn++;
            if (rn > maxNodes) maxNodes = rn;
            int rl = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                if (c.getEAdvLineState(l) == BlockEntityFactoryControllerSC.L_WORK) rl++;
            }
            if (rl > maxLines) maxLines = rl;

            boolean all = true;
            for (Item p : products) if (countOutput(inv, p) <= 0) { all = false; break; }
            if (all && maxNodes >= 7 && maxLines >= 5) break;
        }
        for (Item p : products) {
            check(h, countOutput(inv, p) > 0, "ELECTRONICS_ADV missed product: " + p);
        }
        check(h, maxNodes >= 7, "ELECTRONICS_ADV must run >=7 nodes in parallel, got " + maxNodes);
        check(h, maxLines >= 5, "ELECTRONICS_ADV must run >=5 lines in parallel, got " + maxLines);

        // Part B: Processor-only isolation (lines 0..4 OFF, line 5 ON) — Dicing Saw must NOT steal wafers!
        var pOnly = build(h, PlantKind.ELECTRONICS_ADV, 6, 3, false, 6,
                WIRE_SAW, OXIDATION_FURNACE, PHOTORESIST_COATER, STEPPER_EV,
                ETCHING_BATH, ION_IMPLANTER, SPUTTERER, DICING_SAW,
                ROLLING_MACHINE, KILN, EUV_LITHOGRAPH, PACKAGER);
        pOnly.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 6));
        for (int l = 0; l < 4; l++) pOnly.toggleLine(l); // Turn OFF 0..3
        pOnly.toggleLine(BlockEntityFactoryControllerSC.EADV_PROCESSOR); // Turn ON 5
        var pInv = pOnly.getItemInventory();
        put(h, pInv, 24, item(h, "diamond_wire"), 1);
        put(h, pInv, 25, item(h, "photomask"), 1);
        put(h, pInv, 26, item(h, "sputter_target_copper"), 1);
        put(h, pInv, 27, item(h, "diamond_blade"), 1);
        put(h, pInv, 30, item(h, "mold_lead_frame_40"), 1);
        put(h, pInv, 31, item(h, "euv_mask"), 1);
        put(h, pInv, 0, item(h, "silicon_material_si_ingot"), 8);
        put(h, pInv, 1, Items.COPPER_INGOT, 32);
        put(h, pInv, 2, item(h, "dust_aluminium_oxide"), 32);

        Fluid bcl3 = fluid(h, "bcl3");
        Item proc = item(h, "silicon_material_processor");
        Item die = item(h, "silicon_material_die");
        for (int step = 0; step < 3_000 && countOutput(pInv, proc) == 0; step++) {
            pOnly.setEnergyStoredDirect(pOnly.getMaxEnergyStored());
            refillElecFluids(h, pOnly, bcl3);
            if (pOnly.getFluidAmount(krypton) < 8_000) pOnly.fillFluid(krypton, 16_000, false);
            tick(pOnly);
        }
        check(h, countOutput(pInv, proc) > 0, "Processor-only ELECTRONICS_ADV failed to produce processors");
        check(h, countOutput(pInv, die) == 0, "Processor-only mode must NOT leak silicon_material_die to Output");
        h.succeed();
    }
}
