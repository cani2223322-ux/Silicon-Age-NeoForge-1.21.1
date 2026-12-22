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
        if (!c.isLineEnabled(BlockEntityFactoryControllerSC.EADV_PROCESSOR)) {
            c.toggleLine(BlockEntityFactoryControllerSC.EADV_PROCESSOR);
        }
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

        // End-to-end 1.7.10 canon 9-stage pipeline with FULL 64-ingot stack + order 128 + CreativeFluidGenerator:
        // Add a FLUID_HATCH and place CreativeFluidGenerator (MODE_ALL_REAGENTS) directly adjacent to verify WATER + 6 gases!
        BlockPos hatchRel = new BlockPos(3, 2, 0);
        BlockPos fluidGenRel = new BlockPos(3, 2, -1);
        h.setBlock(hatchRel, part(PlantKind.ELECTRONICS, FLUID_HATCH));
        h.setBlock(fluidGenRel, SCContent3.CREATIVE_FLUID_GENERATOR.get());
        c.scanStructure(h.getLevel());
        check(h, c.isFormed(), "ELECTRONICS must stay formed after placing fluid hatch");
        var fluidGen = (com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC)
                h.getLevel().getBlockEntity(h.absolutePos(fluidGenRel));
        check(h, fluidGen != null, "Missing CreativeFluidGenerator BE");
        fluidGen.setMode(com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS);
        fluidGen.setPowerOn(true);
        for (int t = 0; t < 20; t++) fluidGen.serverTick();
        check(h, c.getFluidAmount(Fluids.WATER) >= 16_000
                && c.getFluidAmount(fluid(h, "oxygen")) >= 16_000
                && c.getFluidAmount(fluid(h, "argon")) >= 16_000
                && c.getFluidAmount(fluid(h, "photoresist")) >= 16_000
                && c.getFluidAmount(fluid(h, "developer")) >= 16_000
                && c.getFluidAmount(fluid(h, "hf")) >= 16_000
                && c.getFluidAmount(fluid(h, "bcl3")) >= 16_000,
                "CreativeFluidGenerator MODE_ALL_REAGENTS must fill WATER + all 6 ELECTRONICS reagents");

        // Put diamond_wire into SPARE slot 38 -> verify auto-promotion to working slot 24!
        // Put 1 working + 1 spare photomask (16 uses each) so mid-run tool wear promotes the spare automatically!
        var inv = c.getItemInventory();
        put(h, inv, BlockEntityFactoryControllerSC.SPARE_TOOL_START, item(h, "diamond_wire"), 1);
        put(h, inv, 25, item(h, "photomask"), 1);
        put(h, inv, BlockEntityFactoryControllerSC.SPARE_TOOL_START + 1, item(h, "photomask"), 1);
        put(h, inv, 26, item(h, "sputter_target_copper"), 1);
        put(h, inv, 27, item(h, "diamond_blade"), 1);
        put(h, inv, 0, item(h, "silicon_material_si_ingot"), 64);
        c.changeElecOrder(128);

        Item die = item(h, "silicon_material_die");
        int maxParallelNodes = 0;
        int ticksToFirstDie = -1;
        for (int step = 0; step < 12_000 && !c.isElecOrderDone(); step++) {
            if (step % 40 == 0) fluidGen.serverTick();
            if (inv.getStackInSlot(25).isEmpty()
                    && inv.getStackInSlot(BlockEntityFactoryControllerSC.SPARE_TOOL_START + 1).isEmpty()
                    && c.getElecLost() > 0) {
                put(h, inv, 25, item(h, "photomask"), 1);
            }
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
            int runningNow = 0;
            for (int n = 0; n < BlockEntityFactoryControllerSC.ELEC_NODES; n++) {
                if (c.isElecNodeRunning(n)) runningNow++;
            }
            if (runningNow > maxParallelNodes) maxParallelNodes = runningNow;
            if (ticksToFirstDie < 0 && output(inv, die) >= 0) ticksToFirstDie = step;
        }
        check(h, ticksToFirstDie > 0 && ticksToFirstDie < 3_500,
                "ELECTRONICS 64-ingot pipeline stalled (anneal starvation?), ticksToFirstDie=" + ticksToFirstDie);
        check(h, maxParallelNodes >= 3,
                "ELECTRONICS stations must run in parallel, maxParallelNodes=" + maxParallelNodes);
        check(h, c.isElecOrderDone() && c.getElecMade() == 128,
                "ELECTRONICS did not finish order 128, made=" + c.getElecMade());
        check(h, inv.getStackInSlot(BlockEntityFactoryControllerSC.SPARE_TOOL_START + 1).isEmpty(),
                "Spare photomask should have been auto-promoted after working photomask wore out");
        check(h, c.getElecRate() > 0, "Expected positive silicon dies/min rate");
        check(h, c.getElecIngotsLeft() >= 32,
                "WIRE_SAW must not over-cut all 64 ingots for a 128-die order, ingotsLeft=" + c.getElecIngotsLeft());
        check(h, c.getElecDopant() == 1, "Expected BCl3 active dopant telemetry");

        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS casing must turn dark when switched OFF");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void allExistingFactoriesRunStationsInParallel(GameTestHelper h) {
        // 1. ORES (5x3x5, 9/9 optimal layout): multiple stages must run simultaneously
        var ores = build(h, PlantKind.ORES, 1,
                CRUSHER, CRUSHER, ORE_WASHER, ORE_WASHER,
                CENTRIFUGE, CENTRIFUGE, CENTRIFUGE, CENTRIFUGE, INDUCTION_FURNACE);
        check(h, ores.fillFluid(Fluids.WATER, 16_000, false) == 16_000, "ORES water rejected");
        var oresInv = ores.getItemInventory();
        put(h, oresInv, 0, SCContent0.CHALCOPYRITE_ORE.get().asItem(), 16);
        Item copper = item(h, "ingot_copper");
        int oresMaxStages = 0;
        for (int step = 0; step < 3_000 && output(oresInv, copper) < 0; step++) {
            ores.setEnergyStoredDirect(ores.getMaxEnergyStored());
            tick(ores);
            int run = 0;
            for (int s = 0; s < BlockEntityFactoryControllerSC.STAGES; s++) {
                if (ores.isStageRunning(s)) run++;
            }
            if (run > oresMaxStages) oresMaxStages = run;
        }
        check(h, output(oresInv, copper) >= 0, "ORES parallel plant produced no copper ingots");
        check(h, oresMaxStages >= 3, "ORES must run >=3 stages in parallel, got " + oresMaxStages);

        // 2. ORES_ADV (7x3x7, all 8 kinds + 2x Crusher/Kiln/Cell/Blast): multiple lines & kinds simultaneously (including Steel coke!)
        var adv = build(h, PlantKind.ORES_ADV, 6,
                CRUSHER, CRUSHER, ORE_WASHER, CENTRIFUGE, CENTRIFUGE, INDUCTION_FURNACE,
                KILN, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE);
        if (!adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_STEEL)) {
            adv.toggleLine(BlockEntityFactoryControllerSC.LINE_STEEL);
        }
        check(h, adv.fillFluid(Fluids.WATER, 32_000, false) == 32_000, "ORES_ADV water rejected");
        var advInv = adv.getItemInventory();
        put(h, advInv, 0, SCContent0.CHALCOPYRITE_ORE.get().asItem(), 8);
        put(h, advInv, 1, item(h, "magnesite_ore"), 8);
        put(h, advInv, 2, item(h, "bauxite_ore"), 8);
        put(h, advInv, 3, Items.IRON_INGOT, 8);
        put(h, advInv, 4, Items.COAL, 32);
        Item steel = item(h, "ingot_steel");
        Item mg = item(h, "ingot_magnesium");
        Item al = item(h, "ingot_aluminium");
        int advMaxKinds = 0;
        int advMaxLines = 0;
        for (int step = 0; step < 4_000
                && (output(advInv, steel) < 0 || output(advInv, mg) < 0 || output(advInv, al) < 0); step++) {
            adv.setEnergyStoredDirect(adv.getMaxEnergyStored());
            tick(adv);
            int runK = 0;
            for (int k = 0; k < BlockEntityFactoryControllerSC.ADV_KINDS; k++) {
                if (adv.isKindRunning(k)) runK++;
            }
            if (runK > advMaxKinds) advMaxKinds = runK;
            int runL = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.ADV_LINES; l++) {
                if (adv.getLineState(l) == BlockEntityFactoryControllerSC.L_WORK) runL++;
            }
            if (runL > advMaxLines) advMaxLines = runL;
        }
        check(h, output(advInv, steel) >= 0 && output(advInv, mg) >= 0 && output(advInv, al) >= 0,
                "ORES_ADV parallel plant missed steel/mg/al outputs");
        check(h, advMaxKinds >= 4, "ORES_ADV must run >=4 machine kinds in parallel, got " + advMaxKinds);
        check(h, advMaxLines >= 2, "ORES_ADV must run >=2 lines in parallel, got " + advMaxLines);

        // 3. CHEMISTRY (5x3x5, 9/9 optimal layout): multiple stages & chemical lines simultaneously
        var chem = build(h, PlantKind.CHEMISTRY, 11,
                CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                REFINERY, REFINERY, AIR_SEPARATOR);
        check(h, chem.fillFluid(Fluids.WATER, 32_000, false) == 32_000, "CHEMISTRY water rejected");
        var chemInv = chem.getItemInventory();
        put(h, chemInv, 0, item(h, "halite_ore"), 32);
        put(h, chemInv, 1, Items.COAL, 32);
        put(h, chemInv, 2, item(h, "dust_lithium"), 32);
        put(h, chemInv, 3, item(h, "dust_platinum"), 8);
        Fluid fPhoto = fluid(h, "photoresist");
        Fluid fHf = fluid(h, "hf");
        Fluid fBcl3 = fluid(h, "bcl3");
        int chemMaxStages = 0;
        int chemMaxLines = 0;
        for (int step = 0; step < 3_000
                && (chem.getFluidAmount(fPhoto) <= 0 || chem.getFluidAmount(fHf) <= 0 || chem.getFluidAmount(fBcl3) <= 0); step++) {
            chem.setEnergyStoredDirect(chem.getMaxEnergyStored());
            tick(chem);
            int runS = 0;
            for (int s = 0; s < BlockEntityFactoryControllerSC.STAGES; s++) {
                if (chem.isStageRunning(s)) runS++;
            }
            if (runS > chemMaxStages) chemMaxStages = runS;
            int runL = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_LINES; l++) {
                if (chem.getChemLineState(l) == BlockEntityFactoryControllerSC.C_WORK) runL++;
            }
            if (runL > chemMaxLines) chemMaxLines = runL;
        }
        check(h, chem.getFluidAmount(fPhoto) > 0 && chem.getFluidAmount(fHf) > 0 && chem.getFluidAmount(fBcl3) > 0,
                "CHEMISTRY parallel plant did not produce photoresist/hf/bcl3");
        check(h, chemMaxStages >= 3, "CHEMISTRY must run >=3 stages in parallel, got " + chemMaxStages);
        check(h, chemMaxLines >= 2, "CHEMISTRY must run >=2 chemical lines in parallel, got " + chemMaxLines);

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void elecAdvPlantAllSixLinesParallelCreativeFluidAndLit(GameTestHelper h) {
        // 0. Freshly placed ELECTRONICS_ADV controller must start powered OFF with 1.7.10 default mask 0b001111
        BlockPos freshPos = new BlockPos(0, 8, 0);
        h.setBlock(freshPos, part(PlantKind.ELECTRONICS_ADV, CONTROLLER).defaultBlockState()
                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
        var fresh = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(freshPos));
        check(h, fresh != null && !fresh.isPowerOn()
                && fresh.isLineEnabled(0) && fresh.isLineEnabled(1)
                && fresh.isLineEnabled(2) && fresh.isLineEnabled(3)
                && !fresh.isLineEnabled(4) && !fresh.isLineEnabled(5),
                "ELECTRONICS_ADV must start OFF with canonical 1.7.10 default lines (0..3 ON, 4..5 OFF)");
        h.setBlock(freshPos, Blocks.AIR);

        // 1. Build 7x3x7 ELECTRONICS_ADV with all 13 machine types + 4 radiators + FLUID_HATCH + CreativeFluidGenerator
        var c = build(h, PlantKind.ELECTRONICS_ADV, 1,
                WIRE_SAW, OXIDATION_FURNACE, PHOTORESIST_COATER, STEPPER_EV,
                ETCHING_BATH, ION_IMPLANTER, SPUTTERER, DICING_SAW,
                ROLLING_MACHINE, CHEM_REACTOR, PACKAGER, PACKAGER, KILN, EUV_LITHOGRAPH);
        BlockPos hatchRel = new BlockPos(4, 2, 0);
        BlockPos fluidGenRel = new BlockPos(4, 2, -1);
        h.setBlock(hatchRel, part(PlantKind.ELECTRONICS_ADV, FLUID_HATCH));
        h.setBlock(fluidGenRel, SCContent3.CREATIVE_FLUID_GENERATOR.get());
        c.scanStructure(h.getLevel());
        check(h, c.isFormed() && c.getRadiatorCount() >= 4, "ELECTRONICS_ADV must form with >=4 radiators");

        c.setPowerOn(false);
        tick(c);
        for (int k = 0; k < BlockEntityFactoryControllerSC.EADV_KINDS; k++) {
            check(h, c.getEAdvKindCount(k) >= 1, "ELECTRONICS_ADV kind " + k + " missing while OFF");
        }
        check(h, c.getElecNeedRadiators() == 4, "Expected 4 radiators needed for Stepper EV + Implanter");

        // Verify LIT OFF -> ON
        BlockPos wallSample = c.getBoxOrigin().offset(1, 1, 0);
        check(h, c.getLevel().getBlockState(wallSample).hasProperty(BlockFactoryPartSC.LIT)
                && !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS_ADV casing must be dark while OFF");

        c.setPowerOn(true);
        c.setEnergyStoredDirect(c.getMaxEnergyStored());
        tick(c);
        check(h, c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS_ADV casing must illuminate when ON");

        // Verify CreativeFluidGenerator MODE_ALL_REAGENTS fills ALL 8 canonical fluids (WATER + 6 + KRYPTON!)
        var fluidGen = (com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC)
                h.getLevel().getBlockEntity(h.absolutePos(fluidGenRel));
        check(h, fluidGen != null, "Missing CreativeFluidGenerator BE");
        fluidGen.setMode(com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC.MODE_ALL_REAGENTS);
        fluidGen.setPowerOn(true);
        for (int t = 0; t < 30; t++) fluidGen.serverTick();
        check(h, c.getFluidAmount(Fluids.WATER) >= 16_000
                && c.getFluidAmount(fluid(h, "oxygen")) >= 16_000
                && c.getFluidAmount(fluid(h, "argon")) >= 16_000
                && c.getFluidAmount(fluid(h, "photoresist")) >= 16_000
                && c.getFluidAmount(fluid(h, "developer")) >= 16_000
                && c.getFluidAmount(fluid(h, "hf")) >= 16_000
                && c.getFluidAmount(fluid(h, "bcl3")) >= 16_000
                && c.getFluidAmount(fluid(h, "krypton")) >= 16_000,
                "CreativeFluidGenerator must fill WATER + all 7 ELECTRONICS_ADV gases including Krypton");

        // Verify Store tab exposes 8 working + 8 spare tool slots
        var pInv = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory();
        var menu = new com.sc.menu.FactoryMenu(SCContent6.FACTORY_MENU.get(), 3, pInv, c);
        menu.setClientTab(com.sc.menu.FactoryMenu.TAB_STORE);
        check(h, menu.getSlot(com.sc.menu.FactoryMenu.TOOL_START + 7).isActive()
                && menu.getSlot(com.sc.menu.FactoryMenu.SPARE_TOOL_START + 7).isActive(),
                "ELECTRONICS_ADV Store tab must expose 8 working + 8 spare tool slots");

        // Enable HfO2 (4) and Processors (5) so ALL 6 lines run simultaneously!
        c.toggleLine(BlockEntityFactoryControllerSC.EADV_HFO2);
        c.toggleLine(BlockEntityFactoryControllerSC.EADV_PROCESSOR);
        c.changeEAdvOrder(BlockEntityFactoryControllerSC.EADV_TRANSISTOR, 16);
        check(h, c.getEAdvLineOrder(BlockEntityFactoryControllerSC.EADV_TRANSISTOR) == 16, "EAdv order +16 failed");
        c.changeEAdvOrder(BlockEntityFactoryControllerSC.EADV_TRANSISTOR, -16);
        check(h, c.getEAdvLineOrder(BlockEntityFactoryControllerSC.EADV_TRANSISTOR) == 0, "EAdv order reset failed");

        var inv = c.getItemInventory();
        put(h, inv, 24, item(h, "diamond_wire"), 1);
        put(h, inv, 25, item(h, "photomask"), 1);
        put(h, inv, BlockEntityFactoryControllerSC.SPARE_TOOL_START + 1, item(h, "photomask"), 1);
        put(h, inv, 26, item(h, "sputter_target_copper"), 1);
        put(h, inv, 27, item(h, "diamond_blade"), 1);
        put(h, inv, 28, item(h, "mold_lead_frame_3"), 1);
        put(h, inv, 29, item(h, "mold_lead_frame_16"), 1);
        put(h, inv, 30, item(h, "mold_lead_frame_40"), 1);
        put(h, inv, 31, item(h, "euv_mask"), 1);

        // Feed raw materials including VANILLA copper_ingot!
        put(h, inv, 0, item(h, "silicon_material_si_ingot"), 32);
        put(h, inv, 1, Items.COPPER_INGOT, 64);
        put(h, inv, 2, item(h, "polymer_plate"), 32);
        put(h, inv, 3, item(h, "dust_aluminium_oxide"), 64);
        put(h, inv, 4, item(h, "dust_hafnium"), 16);

        Item die = item(h, "silicon_material_die");
        Item transistor = item(h, "silicon_material_transistor");
        Item memory = item(h, "silicon_material_memory_chip");
        Item controllerItem = item(h, "silicon_material_controller");
        Item hfo2 = item(h, "hfo2_die");
        Item processor = item(h, "silicon_material_processor");
        Item copperBlock = item(h, "metal_block_copper");

        int maxParallelNodes = 0;
        int maxParallelLines = 0;
        for (int step = 0; step < 12_000; step++) {
            if (step % 40 == 0) fluidGen.serverTick();
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
            int runN = 0;
            for (int n = 0; n < BlockEntityFactoryControllerSC.EADV_NODES; n++) {
                if (c.isEAdvNodeRunning(n)) runN++;
            }
            if (runN > maxParallelNodes) maxParallelNodes = runN;
            int runL = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.EADV_LINES; l++) {
                if (c.getEAdvLineState(l) == BlockEntityFactoryControllerSC.L_WORK) runL++;
            }
            if (runL > maxParallelLines) maxParallelLines = runL;
            if (output(inv, die) >= 0
                    && output(inv, transistor) >= 0
                    && output(inv, memory) >= 0
                    && output(inv, controllerItem) >= 0
                    && output(inv, hfo2) >= 0
                    && output(inv, processor) >= 0) {
                break;
            }
        }

        check(h, output(inv, die) >= 0, "ELECTRONICS_ADV missed silicon_material_die");
        check(h, output(inv, transistor) >= 0, "ELECTRONICS_ADV missed silicon_material_transistor");
        check(h, output(inv, memory) >= 0, "ELECTRONICS_ADV missed silicon_material_memory_chip");
        check(h, output(inv, controllerItem) >= 0, "ELECTRONICS_ADV missed silicon_material_controller");
        check(h, output(inv, hfo2) >= 0, "ELECTRONICS_ADV missed hfo2_die");
        check(h, output(inv, processor) >= 0, "ELECTRONICS_ADV missed silicon_material_processor");
        check(h, output(inv, copperBlock) < 0, "ELECTRONICS_ADV Rolling Machine must NOT press copper into metal_block_copper!");
        check(h, maxParallelNodes >= 4, "ELECTRONICS_ADV must run >=4 nodes in parallel, got " + maxParallelNodes);
        check(h, maxParallelLines >= 3, "ELECTRONICS_ADV must run >=3 lines in parallel, got " + maxParallelLines);

        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "ELECTRONICS_ADV casing must turn dark when switched OFF");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 600)
    public static void chemAdvPlantAll22SubstancesParallelModesAndLit(GameTestHelper h) {
        // 0. Fresh CHEMISTRY_ADV controller starts OFF with all 22 lines ON, 64k base tank, 16-bucket defaults
        BlockPos freshPos = new BlockPos(0, 8, 0);
        h.setBlock(freshPos, part(PlantKind.CHEMISTRY_ADV, CONTROLLER).defaultBlockState()
                .setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
        var fresh = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(freshPos));
        check(h, fresh != null && !fresh.isPowerOn()
                && fresh.getTankCapacityMb() == 64_000
                && fresh.isLineEnabled(0) && fresh.isLineEnabled(21)
                && fresh.getChemAdvTargetBuckets(0) == 16
                && fresh.getChemAdvMode(0) == BlockEntityFactoryControllerSC.CA_MODE_GIVE,
                "CHEMISTRY_ADV must start OFF with all 22 lines ON and 64k tank");
        h.setBlock(freshPos, Blocks.AIR);

        // 1. Build 7x3x7 CHEMISTRY_ADV with all 4 machine types (multi-instance for parallelism) + Disposal Tank
        var c = build(h, PlantKind.CHEMISTRY_ADV, 1,
                AIR_SEPARATOR, AIR_SEPARATOR,
                CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER, CHLOR_ALKALI_ELECTROLYZER,
                CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR, CHEM_REACTOR,
                REFINERY, REFINERY);
        // Place Disposal Tank inside interior for CA_MODE_SPILL testing
        BlockPos dispAbs = c.getBoxOrigin().offset(5, 1, 5);
        h.getLevel().setBlock(dispAbs, SCContent3.DISPOSAL_TANK.get().defaultBlockState(), 3);
        BlockPos hatchRel = new BlockPos(4, 2, 0);
        h.setBlock(hatchRel, part(PlantKind.CHEMISTRY_ADV, FLUID_HATCH));
        c.scanStructure(h.getLevel());
        check(h, c.isFormed() && c.hasDisposalTank(), "CHEMISTRY_ADV must form with Disposal Tank");

        // Verify client sync packet on bound fluid hatch (pipe connection invariant 7.12)
        var hatchBe = (BlockFactoryPartSC.HatchBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(hatchRel));
        check(h, hatchBe != null && hatchBe.getUpdatePacket() != null
                && hatchBe.getUpdateTag(h.getLevel().registryAccess()).contains("ControllerPos"),
                "CHEMISTRY_ADV fluid hatch must sync ControllerPos to client");

        // Verify Tank Extension step = +32 000 mB (1.7.10 canon -> 96 000 mB with 1 upgrade)
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_tank_extension"), 1));
        check(h, c.getTankCapacityMb() == 96_000,
                "CHEMISTRY_ADV Tank Extension must add +32 000 mB, got " + c.getTankCapacityMb());
        c.getUpgradeInventory().setStackInSlot(0, ItemStack.EMPTY);

        // Verify 6 tabs & 18 input + 8 output slots on Store tab
        var pInv = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL).getInventory();
        var menu = new com.sc.menu.FactoryMenu(SCContent6.FACTORY_MENU.get(), 4, pInv, c);
        check(h, menu.getTabCount() == 6, "CHEMISTRY_ADV must have 6 tabs");
        menu.setClientTab(com.sc.menu.FactoryMenu.TAB_STORE);
        check(h, menu.getSlot(com.sc.menu.FactoryMenu.INPUT_START + 11).isActive()
                && menu.getSlot(com.sc.menu.FactoryMenu.REAGENT_START + 5).isActive()
                && menu.getSlot(com.sc.menu.FactoryMenu.OUTPUT_START + 7).isActive()
                && !menu.getSlot(com.sc.menu.FactoryMenu.OUTPUT_START + 8).isActive(),
                "CHEMISTRY_ADV Store tab must expose 18 material slots + 8 output slots");

        // Verify LIT OFF -> ON
        BlockPos wallSample = c.getBoxOrigin().offset(1, 1, 0);
        check(h, c.getLevel().getBlockState(wallSample).hasProperty(BlockFactoryPartSC.LIT)
                && !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY_ADV casing must be dark while OFF");

        c.setPowerOn(true);
        c.setEnergyStoredDirect(c.getMaxEnergyStored());
        // Lower targets to 2 buckets so all 22 substances produce quickly within test window
        for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
            c.changeChemAdvTarget(l, -14); // 16 -> 2 buckets
        }
        tick(c);
        check(h, c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY_ADV casing must illuminate when ON");

        // Supply all 11 canonical feedstocks into the 18-slot Store + water
        var inv = c.getItemInventory();
        put(h, inv, 0, item(h, "halite_ore"), 64);
        put(h, inv, 1, Items.COAL, 64);
        put(h, inv, 2, item(h, "dust_lithium"), 32);
        put(h, inv, 3, item(h, "dust_neodymium"), 16);
        put(h, inv, 4, item(h, "dust_platinum"), 2);
        put(h, inv, 5, item(h, "dust_arsenic"), 16);
        put(h, inv, 6, item(h, "dust_titanium"), 16);
        put(h, inv, 7, item(h, "dust_carbon"), 32);
        put(h, inv, 8, item(h, "dust_zirconium"), 32);
        put(h, inv, 9, item(h, "silicon_material_metallurgical_si"), 16);
        put(h, inv, 10, item(h, "dust_cerium"), 16);
        put(h, inv, 11, item(h, "halite_ore"), 64);

        int maxParallelStages = 0;
        int maxParallelLines = 0;
        for (int step = 0; step < 6_000; step++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 32_000) {
                c.fillFluid(Fluids.WATER, 32_000, false);
            }
            tick(c);
            int runSt = 0;
            for (int s = 0; s < 4; s++) {
                if (c.isStageRunning(s)) runSt++;
            }
            if (runSt > maxParallelStages) maxParallelStages = runSt;
            int runL = 0;
            for (int l = 0; l < BlockEntityFactoryControllerSC.CHEM_ADV_LINES; l++) {
                if (c.getChemAdvLineState(l) == BlockEntityFactoryControllerSC.C_WORK) runL++;
            }
            if (runL > maxParallelLines) maxParallelLines = runL;

            boolean all22Made = true;
            for (int f = 1; f < BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS; f++) {
                if (c.getChemAdvFluidMb(f) <= 0) { all22Made = false; break; }
            }
            if (all22Made && maxParallelStages >= 3 && maxParallelLines >= 3) {
                break;
            }
        }

        // Verify ALL 22 canonical substances were synthesized!
        for (int f = 1; f < BlockEntityFactoryControllerSC.CHEM_ADV_FLUIDS; f++) {
            check(h, c.getChemAdvFluidMb(f) > 0,
                    "CHEMISTRY_ADV failed to produce fluid #" + f + " ("
                            + BlockEntityFactoryControllerSC.CHEM_ADV_TANK_FLUIDS[f] + ")");
        }
        check(h, maxParallelStages >= 3, "CHEMISTRY_ADV must run >=3 machine stages in parallel, got " + maxParallelStages);
        check(h, maxParallelLines >= 3, "CHEMISTRY_ADV must run >=3 substance lines in parallel, got " + maxParallelLines);
        check(h, output(inv, item(h, "rubber")) >= 0 || output(inv, item(h, "polymer_plate")) >= 0,
                "CHEMISTRY_ADV Refinery must deliver rubber/polymer_plate byproducts to Output");

        // Verify output modes: OWN blocks drain, GIVE allows drain, SPILL drains excess with Disposal Tank
        Fluid o2 = BlockEntityFactoryControllerSC.chemAdvFluid(1);
        c.fillFluid(o2, 8_000, false);
        c.setChemAdvMode(0, BlockEntityFactoryControllerSC.CA_MODE_OWN);
        check(h, c.getChemAdvSpareMb(1) == 0, "CA_MODE_OWN must report 0 spare mB");
        var fh = c.getHatchFluidHandler(0, null);
        check(h, fh.drain(new net.neoforged.neoforge.fluids.FluidStack(o2, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE).isEmpty(),
                "CA_MODE_OWN must block hatch fluid drain");

        c.setChemAdvMode(0, BlockEntityFactoryControllerSC.CA_MODE_GIVE);
        check(h, !fh.drain(new net.neoforged.neoforge.fluids.FluidStack(o2, 1000),
                net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE).isEmpty(),
                "CA_MODE_GIVE must allow hatch fluid drain");

        c.setChemAdvMode(0, BlockEntityFactoryControllerSC.CA_MODE_SPILL);
        for (int t = 0; t < 25; t++) tick(c);
        check(h, c.getChemAdvFluidMb(1) <= c.getChemAdvTargetBuckets(0) * 1000 + 2000,
                "CA_MODE_SPILL with Disposal Tank must pour off excess above target");

        // Verify LIT turns OFF when powered down
        c.setPowerOn(false);
        tick(c);
        check(h, !c.getLevel().getBlockState(wallSample).getValue(BlockFactoryPartSC.LIT),
                "CHEMISTRY_ADV casing must turn dark when switched OFF");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void factoryOverclockersAndTitaniumOnlyLine(GameTestHelper h) {
        // 1. Controller Overclockers must accelerate factory processing per 1.7.10 canon (0.7^n ticks, 1.6^n EU/t)
        BlockEntityFactoryControllerSC slow = build(h, PlantKind.ORES, 1, CRUSHER, ELECTRIC_FURNACE);
        BlockEntityFactoryControllerSC fast = build(h, PlantKind.ORES, 5, CRUSHER, ELECTRIC_FURNACE);
        check(h, slow.isFormed() && fast.isFormed(), "ORES plants for overclocker test did not form");

        Item ocItem = item(h, "upgrade_overclocker");
        fast.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 4));
        check(h, fast.upgradeCount(com.sc.machine.UpgradeType.OVERCLOCKER) == 4,
                "Controller did not register 4 overclockers");

        slow.setPowerOn(true);
        fast.setPowerOn(true);
        put(h, slow.getItemInventory(), 0, Items.IRON_ORE, 1);
        put(h, fast.getItemInventory(), 0, Items.IRON_ORE, 1);

        int slowTicks = 0;
        for (int t = 1; t <= 2000; t++) {
            slow.setEnergyStoredDirect(slow.getMaxEnergyStored());
            tick(slow);
            if (output(slow.getItemInventory(), Items.IRON_INGOT) >= 0) {
                slowTicks = t;
                break;
            }
        }
        int fastTicks = 0;
        for (int t = 1; t <= 2000; t++) {
            fast.setEnergyStoredDirect(fast.getMaxEnergyStored());
            tick(fast);
            if (output(fast.getItemInventory(), Items.IRON_INGOT) >= 0) {
                fastTicks = t;
                break;
            }
        }
        check(h, slowTicks > 0 && fastTicks > 0,
                "Overclocker test failed to finish: slow=" + slowTicks + ", fast=" + fastTicks);
        check(h, fastTicks * 3 < slowTicks,
                "4 controller overclockers must speed up plant >3x: slow=" + slowTicks + ", fast=" + fastTicks);

        // Verify workBuffer grows automatically at high overclockers so buffer never blocks a working tick
        long baseBuf = fast.getMaxEnergyStored();
        fast.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 16));
        check(h, fast.getMaxEnergyStored() > baseBuf,
                "Controller workBuffer must expand with 16 overclockers: base=" + baseBuf
                        + ", now=" + fast.getMaxEnergyStored());

        // 2. ORES_ADV Titanium-only mode: LINE_ORES/MG/AL/STEEL all OFF, halite never crushed, coke accepted
        BlockEntityFactoryControllerSC adv = build(h, PlantKind.ORES_ADV, 9,
                CRUSHER, CENTRIFUGE, KILN, CHLOR_ALKALI_ELECTROLYZER, CHEM_REACTOR, BLAST_FURNACE);
        check(h, adv.isFormed(), "ORES_ADV did not form for titanium-only test");

        // Turn OFF Ores, Magnesium, Aluminium (Steel is already OFF by default) -> ONLY Titanium ON!
        adv.toggleLine(BlockEntityFactoryControllerSC.LINE_ORES);
        adv.toggleLine(BlockEntityFactoryControllerSC.LINE_MAGNESIUM);
        adv.toggleLine(BlockEntityFactoryControllerSC.LINE_ALUMINIUM);
        check(h, !adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_ORES)
                        && !adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_MAGNESIUM)
                        && !adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_ALUMINIUM)
                        && !adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_STEEL)
                        && adv.isLineEnabled(BlockEntityFactoryControllerSC.LINE_TITANIUM),
                "Failed to isolate LINE_TITANIUM");

        // Verify siliconage:halite_ore is never dynamically crushed into third-party salt
        Item halite = item(h, "halite_ore");
        check(h, com.sc.recipe.DynamicCrusherCompatSC.findRecipe(h.getLevel(), new ItemStack(halite)) == null,
                "halite_ore must never resolve a dynamic crusher recipe");

        // Verify siliconage:coke is accepted in coal/coke reagent slot 32
        var advInv = adv.getItemInventory();
        Item coke = item(h, "coke");
        check(h, advInv.isItemValid(32, new ItemStack(coke)), "siliconage:coke rejected from reagent slot 32");

        adv.getUpgradeInventory().setStackInSlot(0, new ItemStack(ocItem, 4));
        adv.setPowerOn(true);
        check(h, adv.fillFluid(Fluids.WATER, 8000, false) == 8000, "Water rejected for titanium-only test");
        put(h, advInv, 0, item(h, "ilmenite_ore"), 2);
        put(h, advInv, 32, coke, 4);
        put(h, advInv, 34, halite, 4);
        put(h, advInv, 36, item(h, "ingot_magnesium"), 4);

        Item tiIngot = item(h, "ingot_titanium");
        runUntil(h, adv, () -> output(advInv, tiIngot) >= 0,
                "Titanium-only ORES_ADV (with LINE_ORES OFF and coke) did not produce ingot_titanium");

        h.succeed();
    }

    /** ORES_ADV with a Disposal Tank: the NaOH byproduct is destroyed automatically, chlorine stays for titanium. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void advPlantDisposalTankDestroysLye(GameTestHelper h) {
        var c = build(h, PlantKind.ORES_ADV, 1, CRUSHER);
        check(h, c.hasDisposalTank(), "ORES_ADV test plant must have a Disposal Tank");
        Fluid naoh = fluid(h, "naoh"), cl = fluid(h, "chlorine");
        c.fillFluid(naoh, 32_000, false);
        c.fillFluid(cl, 4_000, false);
        for (int t = 0; t < 25; t++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            tick(c);
        }
        check(h, c.getFluidAmount(naoh) == 0, "Disposal Tank must destroy NaOH, left " + c.getFluidAmount(naoh));
        check(h, c.getFluidAmount(cl) == 4_000, "Chlorine must not be destroyed, left " + c.getFluidAmount(cl));
        h.succeed();
    }

    // ------------------------------------------------------------------ all modules in all 6 plants

    /** Ticks until the plant finishes its first operation (-1: never in 4000 ticks). */
    private static int ticksToFirstOp(BlockEntityFactoryControllerSC c) {
        long start = c.getProcessedCount();
        for (int t = 1; t <= 4000; t++) {
            c.setEnergyStoredDirect(c.getMaxEnergyStored());
            if (c.getFluidAmount(Fluids.WATER) < 8000) c.fillFluid(Fluids.WATER, 16_000, false);
            tick(c);
            if (c.getProcessedCount() > start) return t;
        }
        return -1;
    }

    private static void checkOverclockers(GameTestHelper h, PlantKind kind,
            java.util.function.Consumer<BlockEntityFactoryControllerSC> feed, MachineType... machines) {
        var slow = build(h, kind, 1, machines);
        var fast = build(h, kind, 5, machines);
        fast.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_overclocker"), 4));
        check(h, fast.upgradeCount(UpgradeType.OVERCLOCKER) == 4, kind + ": controller rejected overclockers");
        feed.accept(slow);
        feed.accept(fast);
        int ts = ticksToFirstOp(slow), tf = ticksToFirstOp(fast);
        check(h, ts > 0 && tf > 0, kind + ": plant did not process anything, slow=" + ts + " fast=" + tf);
        check(h, tf * 2 < ts, kind + ": 4 controller overclockers must at least halve the time, slow="
                + ts + " fast=" + tf);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockOres(GameTestHelper h) {
        checkOverclockers(h, PlantKind.ORES,
                c -> put(h, c.getItemInventory(), 0, Items.IRON_ORE, 4), CRUSHER, ELECTRIC_FURNACE);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockOresAdv(GameTestHelper h) {
        checkOverclockers(h, PlantKind.ORES_ADV,
                c -> put(h, c.getItemInventory(), 0, Items.IRON_ORE, 4), CRUSHER, ELECTRIC_FURNACE);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockChemistry(GameTestHelper h) {
        checkOverclockers(h, PlantKind.CHEMISTRY, c -> {}, AIR_SEPARATOR);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockChemistryAdv(GameTestHelper h) {
        checkOverclockers(h, PlantKind.CHEMISTRY_ADV, c -> {}, AIR_SEPARATOR);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockElectronics(GameTestHelper h) {
        checkOverclockers(h, PlantKind.ELECTRONICS, c -> {
            put(h, c.getItemInventory(), 24, item(h, "diamond_wire"), 1);
            put(h, c.getItemInventory(), 0, item(h, "silicon_material_si_ingot"), 4);
        }, WIRE_SAW);
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesOverclockElectronicsAdv(GameTestHelper h) {
        checkOverclockers(h, PlantKind.ELECTRONICS_ADV, c -> {
            put(h, c.getItemInventory(), 24, item(h, "diamond_wire"), 1);
            put(h, c.getItemInventory(), 0, item(h, "silicon_material_si_ingot"), 4);
        }, WIRE_SAW);
    }

    /** Every other module (Transformer, Universal, Storage, Tank) works in every plant; foreign modules are refused. */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesAllWorkInEveryPlant(GameTestHelper h) {
        int base = 1;
        for (PlantKind kind : PlantKind.values()) {
            var c = build(h, kind, base);
            base += 4;
            var up = c.getUpgradeInventory();
            long buf0 = c.getMaxEnergyStored();
            int tank0 = c.getTankCapacityMb();
            com.sc.energy.Tier tier0 = c.inputTier();

            up.setStackInSlot(0, new ItemStack(item(h, "upgrade_energy_storage"), 2));
            check(h, c.getMaxEnergyStored() > buf0, kind + ": Energy Storage module has no effect");
            up.setStackInSlot(1, new ItemStack(item(h, "upgrade_tank_extension"), 2));
            check(h, c.getTankCapacityMb() > tank0, kind + ": Tank Extension module has no effect");
            up.setStackInSlot(2, new ItemStack(item(h, "upgrade_transformer"), 1));
            check(h, c.inputTier().ordinal() == Math.min(com.sc.energy.Tier.max().ordinal(), tier0.ordinal() + 1),
                    kind + ": Transformer module has no effect, " + tier0 + " -> " + c.inputTier());
            up.setStackInSlot(3, new ItemStack(item(h, "upgrade_universal_transformer"), 1));
            check(h, c.acceptsAnyVoltage(), kind + ": Universal Transformer module has no effect");

            for (UpgradeType t : new UpgradeType[]{UpgradeType.EJECTOR, UpgradeType.PULLER, UpgradeType.OVERCLOCKER}) {
                check(h, c.canAcceptUpgrade(t), kind + ": controller must accept " + t);
            }
            for (UpgradeType t : new UpgradeType[]{UpgradeType.QUALITY, UpgradeType.HEAT_SINK, UpgradeType.OVERDRIVE}) {
                check(h, !c.canAcceptUpgrade(t), kind + ": controller must refuse " + t + " (not a plant module)");
            }
        }
        h.succeed();
    }

    /** Ejector pushes the Output out of an item hatch, Puller pulls the neighbour into the plant (real server ticks). */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void modulesEjectorAndPullerMoveItems(GameTestHelper h) {
        var c = build(h, PlantKind.ORES, 1);
        // ORES item hatch sits at (1, 2, 0); the chest goes on its outer (north) side
        BlockPos chestRel = new BlockPos(1, 2, -1);
        h.setBlock(chestRel, Blocks.CHEST);
        var chest = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(chestRel), Direction.SOUTH);
        check(h, chest != null, "Missing chest handler");
        c.getUpgradeInventory().setStackInSlot(0, new ItemStack(item(h, "upgrade_ejector"), 1));
        c.getUpgradeInventory().setStackInSlot(1, new ItemStack(item(h, "upgrade_puller"), 1));
        c.getItemInventory().setStackInSlot(12, new ItemStack(Items.GOLD_INGOT, 8));
        chest.insertItem(0, new ItemStack(Items.DIAMOND, 4), false);
        h.succeedWhen(() -> {
            boolean ejected = false;
            for (int i = 0; i < chest.getSlots(); i++) {
                if (chest.getStackInSlot(i).is(Items.GOLD_INGOT)) ejected = true;
            }
            boolean pulled = false;
            for (int i = 0; i < 12; i++) {
                if (c.getItemInventory().getStackInSlot(i).is(Items.DIAMOND)) pulled = true;
            }
            h.assertTrue(ejected, "Ejector did not push the Output into the chest");
            h.assertTrue(pulled, "Puller did not pull the chest into the plant input");
        });
    }
}
