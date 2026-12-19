package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFactoryPartSC.SocketBlockEntity;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.capability.SCCapabilities;
import com.sc.energy.*;
import com.sc.init.*;
import com.sc.machine.*;
import com.sc.registry.SCBookLinks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static com.sc.machine.MachineType.*;
import static com.sc.machine.PlantPartKind.*;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase6GameTestsSC {
    private Phase6GameTestsSC() {}

    private static void check(GameTestHelper h, boolean ok, String message) {
        h.assertTrue(ok, message);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(SiliconAgeMod.MODID, path);
    }

    private static Item item(GameTestHelper h, String path) {
        Item result = BuiltInRegistries.ITEM.get(id(path));
        check(h, result != Items.AIR, "Missing item " + path);
        return result;
    }

    private static Fluid fluid(GameTestHelper h, String path) {
        Fluid result = BuiltInRegistries.FLUID.get(id(path));
        check(h, result != Fluids.EMPTY, "Missing fluid " + path);
        return result;
    }

    private static BlockFactoryPartSC part(PlantKind kind, PlantPartKind type) {
        return SCContent6.plantBlock(kind, type).get();
    }

    private static void put(GameTestHelper h, IItemHandler inv, int slot, Item item, int count) {
        check(h, inv.insertItem(slot, new ItemStack(item, count), false).isEmpty(),
                "Rejected " + item + " in slot " + slot);
    }

    private static int output(IItemHandler inv, Item item) {
        for (int i = 12; i < 24; i++)
            if (inv.getStackInSlot(i).is(item)) return i;
        return -1;
    }

    private static void tick(BlockEntityFactoryControllerSC c) {
        BlockEntityFactoryControllerSC.serverTick(
                c.getLevel(), c.getBlockPos(), c.getBlockState(), c);
    }

    private static void runUntil(GameTestHelper h, BlockEntityFactoryControllerSC c,
            java.util.function.BooleanSupplier done, String label) {
        for (int i = 0; i < 20_000 && !done.getAsBoolean(); i++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        check(h, done.getAsBoolean(), label + ", processed=" + c.getProcessedCount());
    }

    private static BlockEntityFactoryControllerSC build(GameTestHelper h,
            PlantKind kind, int base, MachineType... machines) {
        int side = kind.footprintSide(), mid = side / 2;
        check(h, side == 5 || side == 7, "Unexpected footprint " + side);
        check(h, base >= 1, "Invalid base Y");
        BlockPos front = new BlockPos(mid, base + 1, 0);
        for (int x = 0; x < side; x++)
            for (int z = 0; z < side; z++)
                for (int y = 0; y < 3; y++) {
                    var p = new BlockPos(x, base + y, z);
                    boolean shell = x == 0 || z == 0 || x == side - 1
                            || z == side - 1 || y != 1;
                    if (!shell) {
                        h.setBlock(p, Blocks.AIR);
                        continue;
                    }
                    if (p.equals(front)) {
                        h.setBlock(p, part(kind, CONTROLLER).defaultBlockState()
                                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
                        continue;
                    }
                    PlantPartKind type = CASING;
                    if (kind == PlantKind.ORES && p.equals(front.west())) type = ITEM_HATCH;
                    if ((kind == PlantKind.ORES || kind == PlantKind.CHEMISTRY)
                            && p.equals(front.east())) type = FLUID_HATCH;
                    if (kind == PlantKind.ORES && p.equals(front.below())) type = SOCKET;
                    if (kind == PlantKind.ORES_ADV && p.equals(front.west())) type = SOCKET;
                    if (kind == PlantKind.ELECTRONICS_ADV && y == 2 && z == 2
                            && x >= 1 && x <= 4) type = RADIATOR;
                    h.setBlock(p, part(kind, type));
                }
        for (int i = 0; i < machines.length; i++) {
            Block block = machines[i] == CRUSHER ? SCContent0.CRUSHER.get()
                    : SCContent4.machineBlock(machines[i]).get();
            h.setBlock(new BlockPos(1 + i % (side - 2), base + 1,
                    1 + i / (side - 2)), block);
        }
        if (kind == PlantKind.ORES_ADV)
            h.setBlock(new BlockPos(5, base + 1, 5), SCContent3.DISPOSAL_TANK.get());
        var c = (BlockEntityFactoryControllerSC)
                h.getLevel().getBlockEntity(h.absolutePos(front));
        check(h, c != null, "Missing controller " + kind);
        c.setPowerOn(true);
        tick(c);
        check(h, c.isFormed() && c.getFormedHeight() == 3, "Unformed " + kind);
        check(h, c.getStations().size() == machines.length, "Station count " + kind);
        return c;
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void phase6RegistryAndHandbookCoverage(GameTestHelper h) {
        check(h, PlantKind.values().length == 6, "Expected six plant kinds");
        int total = 0, seven = 0;
        for (var kind : PlantKind.values()) {
            var seen = java.util.EnumSet.noneOf(PlantPartKind.class);
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!(block instanceof BlockFactoryPartSC b) || b.getPlantKind() != kind)
                    continue;
                var key = BuiltInRegistries.BLOCK.getKey(b);
                check(h, key.getNamespace().equals(SiliconAgeMod.MODID)
                        && BuiltInRegistries.BLOCK.get(key) == b
                        && part(kind, b.getPartKind()) == b, "Block registry " + key);
                check(h, seen.add(b.getPartKind()), "Duplicate part " + key);
                var registered = BuiltInRegistries.ITEM.get(key);
                check(h, registered instanceof BlockItem bi && bi.getBlock() == b
                        && b.asItem() == registered, "Missing BlockItem " + key);
                total++;
            }
            check(h, seen.containsAll(java.util.EnumSet.of(CONTROLLER, CASING,
                    ITEM_HATCH, FLUID_HATCH, SOCKET)), "Missing parts " + kind);
            check(h, seen.size() == 6 || seen.size() == 7, "Part count " + kind);
            if (seen.size() == 7) seven++;
        }
        check(h, total == 38 && seven == 2, "Expected 4*6 + 2*7 blocks, got " + total);
        var missing = SCBookLinks.findUnboundRegisteredContent();
        check(h, missing.isEmpty(), "Unbound handbook content " + missing);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void orePlant5x3x5HatchesSocketCapabilitiesAndFullChain(GameTestHelper h) {
        var c = build(h, PlantKind.ORES, 1, CRUSHER, ORE_WASHER,
                CENTRIFUGE, ELECTRIC_FURNACE);
        var l = h.getLevel();
        var front = h.absolutePos(new BlockPos(2, 2, 0));
        var socketPos = h.absolutePos(new BlockPos(2, 1, 0));
        var side = Direction.NORTH;
        check(h, c.getBoundHatchCount() == 2 && c.getBoundSocketCount() == 1, "Binding");
        check(h, l.getCapability(SCCapabilities.EU_BLOCK, socketPos, side) != null,
                "Missing socket EU capability");
        check(h, l.getCapability(SCCapabilities.EU_BLOCK, front, side) == null,
                "Controller exposes EU");
        check(h, l.getCapability(SCCapabilities.EU_BLOCK,
                h.absolutePos(new BlockPos(0, 2, 0)), side) == null, "Casing exposes EU");
        var items = l.getCapability(Capabilities.ItemHandler.BLOCK,
                h.absolutePos(new BlockPos(1, 2, 0)), side);
        var fluids = l.getCapability(Capabilities.FluidHandler.BLOCK,
                h.absolutePos(new BlockPos(3, 2, 0)), side);
        check(h, items != null && fluids != null, "Missing hatch capabilities");
        var socket = (SocketBlockEntity) l.getBlockEntity(socketPos);
        check(h, socket != null && socket.resolveController() == c, "Socket binding");
        int voltage = socket.inputTier().getVoltage();
        check(h, socket.receiveEnergy(side, voltage, voltage, false) > 0, "EU rejected");
        check(h, fluids.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE)
                == 4000, "Water rejected");
        Item copperIngot = item(h, "ingot_copper");
        put(h, items, 0, SCContent0.CHALCOPYRITE_ORE.get().asItem(), 1);
        for (int i = 0; i < 20_000 && output(items, copperIngot) < 0; i++) {
            socket.receiveEnergy(side, voltage, voltage, false);
            tick(c);
        }
        int slot = output(items, copperIngot);
        check(h, slot >= 0, "No copper ingot, processed=" + c.getProcessedCount());
        check(h, c.getProcessedCount() >= 4 && c.getFluidAmount(Fluids.WATER) < 4000,
                "Incomplete ore chain");
        var extracted = items.extractItem(slot, 1, false);
        check(h, extracted.is(copperIngot) && extracted.getCount() == 1,
                "Copper extraction failed");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void advOrePlant7x3x7KrollTitaniumAndDisposal(GameTestHelper h) {
        var c = build(h, PlantKind.ORES_ADV, 1,
                CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE);
        check(h, c.hasDisposalTank() && c.getBoundSocketCount() == 1, "Disposal/socket");
        var inv = c.getItemInventory();
        check(h, c.fillFluid(Fluids.WATER, 16_000, false) > 0, "Water rejected");
        put(h, inv, 0, item(h, "halite_ore"), 16);
        put(h, inv, 1, item(h, "dust_titanium"), 8);
        put(h, inv, 2, item(h, "dust_carbon"), 16);
        put(h, inv, 3, item(h, "ingot_magnesium"), 16);
        Item titanium = item(h, "ingot_titanium");
        runUntil(h, c, () -> output(inv, titanium) >= 0, "Kroll titanium missing");
        check(h, c.getProcessedCount() >= 3, "Incomplete Kroll chain");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void chemPlant5x3x5AndAdvElectronics7x3x7EuvProcessor(GameTestHelper h) {
        var chem = build(h, PlantKind.CHEMISTRY, 1, AIR_SEPARATOR);
        var hatch = h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK,
                h.absolutePos(new BlockPos(3, 2, 0)), Direction.NORTH);
        check(h, hatch != null, "Missing chemistry fluid hatch");
        check(h, hatch.fill(new FluidStack(Fluids.WATER, 4000), FluidAction.EXECUTE)
                == 4000, "Chemistry water rejected");
        Fluid helium = fluid(h, "liquid_helium"), oxygen = fluid(h, "oxygen");
        runUntil(h, chem, () -> chem.getFluidAmount(helium) > 0
                || chem.getFluidAmount(oxygen) > 0, "Air separation failed");
        Fluid product = chem.getFluidAmount(helium) > 0 ? helium : oxygen;
        int before = chem.getFluidAmount(product);
        var drained = hatch.drain(new FluidStack(product, before), FluidAction.EXECUTE);
        check(h, drained.getFluid() == product && drained.getAmount() == before
                && chem.getFluidAmount(product) == 0, "Product drain failed");

        var c = build(h, PlantKind.ELECTRONICS_ADV, 5, EUV_LITHOGRAPH, PACKAGER);
        check(h, c.getRadiatorCount() >= 2, "Missing radiators");
        if (c.isLineEnabled(0)) c.toggleLine(0);
        var inv = c.getItemInventory();
        Item mask = item(h, "euv_mask");
        put(h, inv, 24, mask, 1);
        int damage = inv.getStackInSlot(24).getDamageValue();
        check(h, c.fillFluid(fluid(h, "krypton"), 4000, false) == 4000, "Krypton rejected");
        // Supply 8 wafers so the 7.5% EUV defect chance cannot make this test flaky.
        put(h, inv, 0, item(h, "silicon_material_metallized_wafer"), 8);
        put(h, inv, 1, item(h, "lead_frame40"), 8);
        put(h, inv, 2, item(h, "ceramic_package"), 8);
        Item processor = item(h, "silicon_material_processor");
        runUntil(h, c, () -> output(inv, processor) >= 0, "EUV processor missing");
        var tool = inv.getStackInSlot(24);
        check(h, tool.is(mask) && tool.getDamageValue() >= damage + 1, "EUV mask wear");
        check(h, chem.isFormed(), "Chemistry plant disturbed");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void factoryStartsPowerOffOpensFromAnyBlockAndTracksBuildDiagnostics(GameTestHelper h) {
        int side = 5, base = 1;
        BlockPos front = new BlockPos(2, base + 1, 0);
        for (int x = 0; x < side; x++)
            for (int z = 0; z < side; z++)
                for (int y = 0; y < 3; y++) {
                    var p = new BlockPos(x, base + y, z);
                    boolean shell = x == 0 || z == 0 || x == side - 1 || z == side - 1 || y != 1;
                    if (!shell) {
                        h.setBlock(p, Blocks.AIR);
                    } else if (p.equals(front)) {
                        h.setBlock(p, part(PlantKind.ORES, CONTROLLER).defaultBlockState()
                                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
                    } else if (p.equals(front.west())) {
                        h.setBlock(p, part(PlantKind.ORES, ITEM_HATCH));
                    } else if (p.equals(front.below())) {
                        h.setBlock(p, part(PlantKind.ORES, SOCKET));
                    } else {
                        h.setBlock(p, part(PlantKind.ORES, CASING));
                    }
                }

        var c = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(front));
        check(h, c != null, "Missing controller");
        check(h, !c.isPowerOn(), "Factory controller must start with powerOn=false");
        tick(c);
        check(h, c.isFormed(), "Factory should form even while powerOn=false");
        check(h, c.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_OFF,
                "Expected STATUS_OFF while switched off, got " + c.getStatusCode());

        // Clicking/finding controller from ANY casing wall block
        BlockPos cornerCasing = h.absolutePos(new BlockPos(0, base, 0));
        BlockPos backCasing = h.absolutePos(new BlockPos(4, base + 2, 4));
        check(h, BlockEntityFactoryControllerSC.findControllerContaining(h.getLevel(), cornerCasing) == c,
                "Controller not found from corner casing");
        check(h, BlockEntityFactoryControllerSC.findControllerContaining(h.getLevel(), backCasing) == c,
                "Controller not found from back roof casing");

        // Verify FactoryMenu 12+12 slots + tab visibility + hatch mode + sort
        var inv = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory();
        var menu = new com.sc.menu.FactoryMenu(SCContent6.FACTORY_MENU.get(), 1, inv, c);
        check(h, menu.slots.size() == com.sc.menu.FactoryMenu.PLAYER_END, "Unexpected FactoryMenu slot count");
        menu.setClientTab(com.sc.menu.FactoryMenu.TAB_STORE);
        check(h, menu.getSlot(0).isActive() && menu.getSlot(11).isActive()
                && menu.getSlot(12).isActive() && menu.getSlot(23).isActive(),
                "All 12+12 store slots must be active on Store tab");
        check(h, !menu.getSlot(com.sc.menu.FactoryMenu.UPGRADE_START).isActive(),
                "Upgrade slots should be hidden on Store tab");
        menu.setClientTab(com.sc.menu.FactoryMenu.TAB_MODULES);
        check(h, menu.getSlot(com.sc.menu.FactoryMenu.UPGRADE_START).isActive()
                && !menu.getSlot(com.sc.menu.FactoryMenu.TOOL_START).isActive(),
                "Only upgrade slots must be active on Modules tab (tools live on Electronics Store tab)");
        check(h, !menu.getSlot(0).isActive(), "Store slots should be hidden on Modules tab");
        check(h, menu.getSlot(com.sc.menu.FactoryMenu.BATTERY_SLOT).isActive(),
                "Battery slot must remain visible on all tabs");

        check(h, c.setHatchMode(0, BlockFactoryPartSC.HatchBlockEntity.MODE_OUT), "Failed to set hatch mode");
        check(h, c.getHatches().get(0).getMode() == BlockFactoryPartSC.HatchBlockEntity.MODE_OUT, "Hatch mode mismatch");

        // Break one casing -> verify diagnostics capture the exact missing block
        h.setBlock(new BlockPos(0, base + 1, 2), Blocks.AIR);
        tick(c);
        check(h, !c.isFormed(), "Factory should unform when wall block removed");
        check(h, c.getBadPositions().contains(h.absolutePos(new BlockPos(0, base + 1, 2))),
                "Missing block coordinate not reported in badPositions");
        check(h, !c.getBadSummary().isEmpty(), "Missing Russian badSummary");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void factoryQueueHoldsIntermediatesWithoutWaterAndAcceptsMidStageOres(GameTestHelper h) {
        var c = build(h, PlantKind.ORES, 1, CRUSHER, ORE_WASHER, CENTRIFUGE, ELECTRIC_FURNACE);
        var inv = c.getItemInventory();
        Item copperIngot = item(h, "ingot_copper");
        Item crushedCopper = SCContent0.CRUSHED_ORE_COPPER.get();
        Item purifiedCopper = item(h, "purified_crushed_ore_copper");

        // 1. Feed raw chalcopyrite ore with ZERO water: must crush & hold in internal buffer, NEVER eject or smelt unwashed!
        put(h, inv, 0, SCContent0.CHALCOPYRITE_ORE.get().asItem(), 2);
        for (int i = 0; i < 1500; i++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        check(h, output(inv, copperIngot) < 0, "Unwashed ore was illegally smelted without water");
        check(h, output(inv, crushedCopper) < 0, "Crushed ore was illegally dumped to output instead of queued");
        check(h, c.getStatusCode() == BlockEntityFactoryControllerSC.STATUS_NO_WATER,
                "Expected STATUS_NO_WATER while waiting for water, got " + c.getStatusCode());
        check(h, !c.getPersistentData().getList("scPlantWork", net.minecraft.nbt.Tag.TAG_COMPOUND).isEmpty(),
                "Crushed ore missing from internal work queue");

        // 2. Now add water: queued crushed ore must flow through Washer -> Centrifuge -> Furnace to copper ingot
        check(h, c.fillFluid(Fluids.WATER, 8000, false) == 8000, "Water fill failed");
        runUntil(h, c, () -> output(inv, copperIngot) >= 0, "Queued crushed ore did not resume after water added");

        // Clear all outputs
        for (int i = 12; i < 24; i++) inv.setStackInSlot(i, ItemStack.EMPTY);

        // 3. Mid-stage intake: feed CRUSHED ore directly into input slot 0
        put(h, inv, 0, crushedCopper, 2);
        runUntil(h, c, () -> output(inv, copperIngot) >= 0, "Mid-stage crushed ore was not processed to ingot");

        // Clear inputs, queue, and outputs before Step 4
        for (int i = 0; i < 24; i++) inv.setStackInSlot(i, ItemStack.EMPTY);
        c.getPersistentData().remove("scPlantWork");

        // 4. Mid-stage intake: feed PURIFIED crushed ore directly into input slot 0
        put(h, inv, 0, purifiedCopper, 1);
        runUntil(h, c, () -> output(inv, copperIngot) >= 0, "Mid-stage purified crushed ore was not processed to ingot");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void improvedFactoryFiveLinesOrdersReagentsAndDynamicLit(GameTestHelper h) {
        // 0. Freshly placed ORES_ADV controller must start powered OFF
        BlockPos freshPos = new BlockPos(0, 6, 0);
        h.setBlock(freshPos, part(PlantKind.ORES_ADV, CONTROLLER).defaultBlockState()
                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
        var fresh = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(freshPos));
        check(h, fresh != null && !fresh.isPowerOn(), "ORES_ADV must start powered OFF on placement");
        h.setBlock(freshPos, Blocks.AIR);

        BlockEntityFactoryControllerSC c = build(h, PlantKind.ORES_ADV, 1,
                CRUSHER, ORE_WASHER, CENTRIFUGE, ELECTRIC_FURNACE, KILN,
                CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE);
        check(h, c.isFormed(), "ORES_ADV did not form");
        c.setPowerOn(false);
        tick(c);

        // Verify 1.7.10 default line mask: Ores/Mg/Al/Ti ON, Steel OFF
        check(h, c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_ORES), "ORES line must start ON");
        check(h, c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_MAGNESIUM), "MAGNESIUM line must start ON");
        check(h, c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_ALUMINIUM), "ALUMINIUM line must start ON");
        check(h, !c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_STEEL), "STEEL line must start OFF");
        check(h, c.isLineEnabled(BlockEntityFactoryControllerSC.LINE_TITANIUM), "TITANIUM line must start ON");

        // Verify orders (+16, recordMade -> L_DONE, -16 -> reset)
        c.changeLineOrder(BlockEntityFactoryControllerSC.LINE_ALUMINIUM, 16);
        check(h, c.getLineOrder(BlockEntityFactoryControllerSC.LINE_ALUMINIUM) == 16, "Order +16 failed");
        c.recordLineMade(BlockEntityFactoryControllerSC.LINE_ALUMINIUM, 16);
        check(h, c.isLineOrderDone(BlockEntityFactoryControllerSC.LINE_ALUMINIUM), "Order did not complete");
        c.changeLineOrder(BlockEntityFactoryControllerSC.LINE_ALUMINIUM, -16);
        check(h, c.getLineOrder(BlockEntityFactoryControllerSC.LINE_ALUMINIUM) == 0
                && !c.isLineOrderDone(BlockEntityFactoryControllerSC.LINE_ALUMINIUM), "Order reset failed");

        // Verify 6 dedicated reagent slots (32..37: Coal, Halite, Magnesium)
        var inv = c.getItemInventory();
        check(h, inv.isItemValid(32, new ItemStack(Items.COAL)), "Coal rejected from slot 32");
        check(h, !inv.isItemValid(32, new ItemStack(Items.COPPER_ORE)), "Copper ore wrongly accepted in coal slot");
        check(h, inv.isItemValid(34, new ItemStack(item(h, "halite_ore"))), "Halite rejected from slot 34");
        check(h, inv.isItemValid(36, new ItemStack(item(h, "ingot_magnesium"))), "Magnesium rejected from slot 36");

        // Verify dynamic LIT on ORES_ADV casing (OFF -> false, ON -> true, OFF -> false)
        BlockPos wallSample = c.getBoxOrigin().offset(1, 1, 0);
        check(h, c.getLevel().getBlockState(wallSample).hasProperty(BlockFactoryPartSC.LIT),
                "ORES_ADV casing missing LIT property");
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ORES_ADV casing must be unlit when OFF");

        c.setPowerOn(true);
        c.setEnergyStoredDirect(c.getMaxEnergyStored());
        tick(c);
        check(h, c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ORES_ADV casing must illuminate when ON");

        // End-to-end 1.7.10 canon check for ALL 4 special ORES_ADV branches:
        // 1) Magnesium: magnesite_ore -> Crusher -> Kiln (dust_magnesia) -> Electrolyzer -> ingot_magnesium
        Item mgIngot = item(h, "ingot_magnesium");
        put(h, inv, 0, item(h, "magnesite_ore"), 2);
        runUntil(h, c, () -> output(inv, mgIngot) >= 0, "Magnesite ore did not produce magnesium ingots");

        // 2) Aluminium: bauxite_ore -> Crusher -> Centrifuge (dust_aluminium_oxide) -> Electrolyzer -> ingot_aluminium
        Item alIngot = item(h, "ingot_aluminium");
        put(h, inv, 1, item(h, "bauxite_ore"), 2);
        runUntil(h, c, () -> output(inv, alIngot) >= 0, "Bauxite ore did not produce aluminium ingots");

        // 3) Steel: iron_ingot + coal (reagent slot 32) -> Blast Furnace -> ingot_steel
        c.toggleLine(BlockEntityFactoryControllerSC.LINE_STEEL);
        Item steelIngot = item(h, "ingot_steel");
        put(h, inv, 2, Items.IRON_INGOT, 2);
        put(h, inv, 32, Items.COAL, 4);
        runUntil(h, c, () -> output(inv, steelIngot) >= 0, "Iron + coal did not produce steel ingots");

        // 4) Titanium (Kroll): ilmenite_ore -> Crusher -> Centrifuge -> Chem Reactor (TiCl4) -> Blast Furnace -> ingot_titanium
        check(h, c.fillFluid(Fluids.WATER, 8000, false) > 0, "Water rejected for titanium");
        put(h, inv, 3, item(h, "ilmenite_ore"), 2);
        put(h, inv, 34, item(h, "halite_ore"), 4);
        put(h, inv, 36, mgIngot, 4);
        Item tiIngot = item(h, "ingot_titanium");
        runUntil(h, c, () -> output(inv, tiIngot) >= 0, "Ilmenite ore did not produce titanium ingots");

        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ORES_ADV casing must turn dark when switched OFF");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void chemPlantSevenLinesTargetsSpillAndDynamicLit(GameTestHelper h) {
        // 0. Freshly placed CHEMISTRY controller must start powered OFF
        BlockPos freshPos = new BlockPos(0, 6, 0);
        h.setBlock(freshPos, part(PlantKind.CHEMISTRY, CONTROLLER).defaultBlockState()
                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
        var fresh = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(freshPos));
        check(h, fresh != null && !fresh.isPowerOn(), "CHEMISTRY must start powered OFF on placement");
        h.setBlock(freshPos, Blocks.AIR);

        BlockEntityFactoryControllerSC c = build(h, PlantKind.CHEMISTRY, 1,
                AIR_SEPARATOR, CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, REFINERY);
        check(h, c.isFormed(), "CHEMISTRY did not form");
        c.setPowerOn(false);
        tick(c);

        // Stage counts must be populated even while OFF (fixes Build/Chain tab showing 0!)
        check(h, c.getStageCount(0) == 1 && c.getStageCount(1) == 1
                        && c.getStageCount(2) == 1 && c.getStageCount(3) == 1,
                "CHEMISTRY stageCounts must reflect installed machines while OFF");

        // Verify 1.7.10 default 7-fluid mask: O2..BCl3 ON, HCl OFF
        for (int i = 0; i < 6; i++) {
            check(h, c.isLineEnabled(i), "Chem line " + i + " must start ON");
        }
        check(h, !c.isLineEnabled(6), "Chem HCl line (6) must start OFF");

        // Verify target buckets +4 / -4
        int baseTarget = c.getChemTargetBuckets(0);
        c.changeChemTarget(0, 4);
        check(h, c.getChemTargetBuckets(0) == baseTarget + 4, "Chem target +4 failed");
        c.changeChemTarget(0, -4);
        check(h, c.getChemTargetBuckets(0) == baseTarget, "Chem target -4 failed");

        // Verify byproduct spill switches
        check(h, !c.isChemSpillEnabled(0) && !c.isChemSpillEnabled(4), "Chem spills must start OFF");
        c.toggleChemSpill(0);
        c.toggleChemSpill(4);
        check(h, c.isChemSpillEnabled(0) && c.isChemSpillEnabled(4), "Chem spill toggle ON failed");
        c.toggleChemSpill(0);
        check(h, !c.isChemSpillEnabled(0), "Chem spill toggle OFF failed");

        // Verify fluid hatch pinning cycles cleanly (null -> minecraft:water -> siliconage:oxygen)
        check(h, c.getBoundHatchCount() == 1, "Expected 1 fluid hatch");
        check(h, c.getHatches().get(0).getPinnedFluid() == null, "Fluid hatch must start unpinned");
        check(h, c.cycleHatchFluidPin(0), "Failed to cycle fluid hatch pin 1");
        check(h, ResourceLocation.parse("minecraft:water").equals(c.getHatches().get(0).getPinnedFluid()),
                "First pin must be minecraft:water");
        check(h, c.cycleHatchFluidPin(0), "Failed to cycle fluid hatch pin 2");
        check(h, ResourceLocation.parse("siliconage:oxygen").equals(c.getHatches().get(0).getPinnedFluid()),
                "Second pin must be siliconage:oxygen");

        // Verify dynamic LIT on CHEMISTRY casing (OFF -> false, ON -> true, OFF -> false)
        BlockPos wallSample = c.getBoxOrigin().offset(1, 1, 0);
        check(h, c.getLevel().getBlockState(wallSample).hasProperty(BlockFactoryPartSC.LIT),
                "CHEMISTRY casing missing LIT property");
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY casing must be unlit when OFF");

        c.setPowerOn(true);
        c.setEnergyStoredDirect(c.getMaxEnergyStored());
        tick(c);
        check(h, c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY casing must illuminate when ON");

        // End-to-end 1.7.10 canon check: ALL 7 fluids produced cleanly with zero stray EV fluids!
        c.toggleLine(6); // Enable HCl too so all 7 lines run
        for (int i = 0; i < 7; i++) {
            c.changeChemTarget(i, -(c.getChemTargetBuckets(i) - 1)); // target 1 bucket each for fast test
        }
        check(h, c.fillFluid(Fluids.WATER, 16_000, false) == 16_000, "Chem water rejected");
        var cinv = c.getItemInventory();
        put(h, cinv, 0, item(h, "halite_ore"), 16);
        put(h, cinv, 1, Items.COAL, 16);
        put(h, cinv, 2, item(h, "dust_lithium"), 8);
        put(h, cinv, 3, item(h, "dust_platinum"), 4);

        Fluid fO2 = fluid(h, "oxygen");
        Fluid fAr = fluid(h, "argon");
        Fluid fRes = fluid(h, "photoresist");
        Fluid fDev = fluid(h, "developer");
        Fluid fHf = fluid(h, "hf");
        Fluid fBcl3 = fluid(h, "bcl3");
        Fluid fHcl = fluid(h, "hcl");
        runUntil(h, c, () -> c.getFluidAmount(fO2) > 0
                && c.getFluidAmount(fAr) > 0
                && c.getFluidAmount(fRes) > 0
                && c.getFluidAmount(fDev) > 0
                && c.getFluidAmount(fHf) > 0
                && c.getFluidAmount(fBcl3) > 0
                && c.getFluidAmount(fHcl) > 0,
                "CHEMISTRY plant did not produce all 7 canonical fluids");
        check(h, c.getFluidAmount(fluid(h, "deuterium")) == 0
                && c.getFluidAmount(fluid(h, "liquid_helium")) == 0
                && c.getFluidAmount(fluid(h, "heavy_water")) == 0
                && c.getFluidAmount(fluid(h, "diesel")) == 0,
                "CHEMISTRY plant leaked non-HV fluids");

        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY casing must turn dark when switched OFF");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void elecPlantNineStagePipelineToolsRadiatorsAndLit(GameTestHelper h) {
        // 0. Freshly placed ELECTRONICS controller must start powered OFF
        BlockPos freshPos = new BlockPos(0, 6, 0);
        h.setBlock(freshPos, part(PlantKind.ELECTRONICS, CONTROLLER).defaultBlockState()
                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
        var fresh = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(freshPos));
        check(h, fresh != null && !fresh.isPowerOn(), "ELECTRONICS must start powered OFF on placement");
        h.setBlock(freshPos, Blocks.AIR);

        // Build 5x3x5 ELECTRONICS with all 8 fab machines + 4 radiators in roof
        var c = build(h, PlantKind.ELECTRONICS, 1,
                WIRE_SAW, OXIDATION_FURNACE, PHOTORESIST_COATER, STEPPER,
                ETCHING_BATH, ION_IMPLANTER, SPUTTERER, DICING_SAW);
        for (int rx = 1; rx <= 3; rx++) {
            h.setBlock(new BlockPos(rx, 3, 2), part(PlantKind.ELECTRONICS, RADIATOR));
        }
        h.setBlock(new BlockPos(2, 3, 3), part(PlantKind.ELECTRONICS, RADIATOR));
        c.scanStructure(h.getLevel());
        check(h, c.isFormed() && c.getRadiatorCount() == 4, "ELECTRONICS must form with 4 radiators");

        c.setPowerOn(false);
        tick(c);

        // Verify all 8 machine kinds counted immediately even while OFF
        for (int k = 0; k < BlockEntityFactoryControllerSC.ELEC_KINDS; k++) {
            check(h, c.getElecKindCount(k) == 1, "ELECTRONICS kind " + k + " missing while OFF");
        }
        check(h, c.getElecNeedRadiators() == 4, "Expected 4 radiators needed for Stepper + Ion Implanter");

        // Verify order control (+64 / -64)
        c.changeElecOrder(64);
        check(h, c.getElecOrder() == 64 && !c.isElecOrderDone(), "Elec order +64 failed");
        c.changeElecOrder(-64);
        check(h, c.getElecOrder() == 0, "Elec order reset failed");

        // Verify dynamic LIT OFF -> ON
        BlockPos wallSample = c.getBoxOrigin().offset(1, 1, 0);
        check(h, c.getLevel().getBlockState(wallSample).hasProperty(BlockFactoryPartSC.LIT),
                "ELECTRONICS casing missing LIT property");
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS casing must be unlit when OFF");

        c.setPowerOn(true);
        c.setEnergyStoredDirect(c.getMaxEnergyStored());
        tick(c);
        check(h, c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS casing must illuminate when ON");

        // Verify Store tab shows 4 working + 4 spare tool slots & spare auto-promotes into empty working slot
        var pInv = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory();
        var eMenu = new com.sc.menu.FactoryMenu(SCContent6.FACTORY_MENU.get(), 2, pInv, c);
        eMenu.setClientTab(com.sc.menu.FactoryMenu.TAB_STORE);
        check(h, eMenu.getSlot(com.sc.menu.FactoryMenu.TOOL_START).isActive()
                && eMenu.getSlot(com.sc.menu.FactoryMenu.TOOL_START + 3).isActive()
                && !eMenu.getSlot(com.sc.menu.FactoryMenu.TOOL_START + 4).isActive()
                && eMenu.getSlot(com.sc.menu.FactoryMenu.SPARE_TOOL_START).isActive()
                && eMenu.getSlot(com.sc.menu.FactoryMenu.SPARE_TOOL_START + 3).isActive(),
                "ELECTRONICS Store tab must expose 4 working + 4 spare tool slots");

        // End-to-end 1.7.10 canon 9-stage pipeline:
        // Put diamond_wire into SPARE slot 38 -> verify auto-promotion to working slot 24!
        var inv = c.getItemInventory();
        put(h, inv, BlockEntityFactoryControllerSC.SPARE_TOOL_START, item(h, "diamond_wire"), 1);
        put(h, inv, 25, item(h, "photomask"), 1);
        put(h, inv, 26, item(h, "sputter_target_copper"), 1);
        put(h, inv, 27, item(h, "diamond_blade"), 1);
        put(h, inv, 0, item(h, "silicon_material_si_ingot"), 4);

        check(h, c.fillFluid(Fluids.WATER, 16_000, false) == 16_000, "Elec water rejected");
        check(h, c.fillFluid(fluid(h, "oxygen"), 4_000, false) == 4_000, "Elec oxygen rejected");
        check(h, c.fillFluid(fluid(h, "photoresist"), 4_000, false) == 4_000, "Elec photoresist rejected");
        check(h, c.fillFluid(fluid(h, "argon"), 4_000, false) == 4_000, "Elec argon rejected");
        check(h, c.fillFluid(fluid(h, "developer"), 4_000, false) == 4_000, "Elec developer rejected");
        check(h, c.fillFluid(fluid(h, "hf"), 4_000, false) == 4_000, "Elec hf rejected");
        check(h, c.fillFluid(fluid(h, "bcl3"), 4_000, false) == 4_000, "Elec bcl3 rejected");

        Item die = item(h, "silicon_material_die");
        runUntil(h, c, () -> output(inv, die) >= 0, "ELECTRONICS 9-stage pipeline did not produce silicon dies");
        check(h, c.getElecDopant() == 1, "Expected BCl3 active dopant telemetry");

        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS casing must turn dark when switched OFF");

        h.succeed();
    }
}
