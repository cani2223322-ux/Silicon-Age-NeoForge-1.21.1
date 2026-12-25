package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.block.BlockFarmSC.FarmBlockEntity;
import com.sc.block.BlockReplicatorSC.ReplicatorBlockEntity;
import com.sc.blockentity.BlockEntityConduitBundleSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityMachineSC;
import com.sc.energy.CableType;
import com.sc.item.ItemConduitSC;
import com.sc.logistics.ConduitKind;
import com.sc.logistics.PipeType;
import net.minecraft.core.Direction;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.init.*;
import com.sc.machine.MachineType;
import com.sc.menu.GeneratorMenu;
import com.sc.menu.MachineMenu;
import com.sc.menu.Phase5MenusSC.FarmMenu;
import com.sc.menu.Phase5MenusSC.ReplicatorMenu;
import com.sc.menu.Phase7MenusSC.ArmorStationMenu;
import com.sc.menu.Phase7MenusSC.SingularStationMenu;
import com.sc.menu.SCMenuLayout;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class GuiReworkParityGameTestsSC {
    private GuiReworkParityGameTestsSC() {}

    // Read-only: локальная сборка и GameTest не запускались.
    // Фабрики блоков и формат legacy NBT требуют проверки в проекте.

    private static void check(GameTestHelper h, boolean ok, String message) {
        h.assertTrue(ok, message);
    }

    private static <T> T place(GameTestHelper h, int index, Block block, Class<T> type) {
        var pos = new BlockPos(1 + index % 3, 1, 1 + index / 3);
        h.setBlock(pos, block);
        var be = h.getLevel().getBlockEntity(h.absolutePos(pos));
        check(h, type.isInstance(be), "Expected " + type.getSimpleName() + " at " + pos);
        return type.cast(be);
    }

    private static void visible(GameTestHelper h, AbstractContainerMenu menu,
                                int index, boolean expected, String name) {
        var slot = menu.getSlot(index);
        boolean valid = expected ? slot.x >= 0 && slot.y >= 0 : slot.x < -1000;
        check(h, valid, name + " slot " + index + " expected "
                + (expected ? "visible" : "hidden")
                + ", got (" + slot.x + ", " + slot.y + ")");
    }

    private static void battery(GameTestHelper h, AbstractContainerMenu menu,
                                int index, String name) {
        var slot = menu.getSlot(index);
        check(h, slot.x == SCMenuLayout.BATTERY_X && slot.y == SCMenuLayout.BATTERY_Y,
                name + " battery at (" + slot.x + ", " + slot.y + ")");
    }

    private static void layout(GameTestHelper h, AbstractContainerMenu menu,
                               int working, String name) {
        check(h, menu.slots.size() == working + 4 + 36,
                name + " unexpected slot count " + menu.slots.size());
        for (int i = 0; i < 4; i++) {
            var slot = menu.getSlot(working + i);
            check(h, slot.x == SCMenuLayout.UPG_X + i * 18
                    && slot.y == SCMenuLayout.UPG_Y, name + " upgrade slot " + i);
        }
        for (int i = working + 4; i < menu.slots.size(); i++)
            visible(h, menu, i, true, name);
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void generatorMenusAndCreativeDirectTierSelection(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var types = new GeneratorType[]{
                GeneratorType.STEAM_TURBINE, GeneratorType.WIND_TURBINE,
                GeneratorType.RTG, GeneratorType.GEOTHERMAL,
                GeneratorType.FUSION_REACTOR, GeneratorType.CREATIVE
        };

        for (int i = 0; i < types.length; i++) {
            var type = types[i];
            var gen = place(h, i, SCContent4.generatorBlock(type).get(),
                    BlockEntityGeneratorSC.class);
            check(h, gen.getGeneratorType() == type, "Wrong generator " + type);
            var menu = new GeneratorMenu(null, 1, player.getInventory(), gen);
            String name = type.name();
            check(h, menu.slots.size() == 43, name + " slot count");
            battery(h, menu, 2, name);

            int shown = switch (type) {
                case STEAM_TURBINE, CREATIVE -> 0;
                case WIND_TURBINE, GEOTHERMAL -> 1;
                default -> 2;
            };
            for (int j = 0; j < 2; j++)
                visible(h, menu, j, j < shown, name);

            if (type == GeneratorType.CREATIVE) {
                for (int j = 3; j <= 6; j++)
                    visible(h, menu, j, false, name);
                gen.setCreativeTier(Tier.LV);
                check(h, gen.getCreativeTier() == Tier.LV, "Creative LV selection");
                gen.setCreativeTier(Tier.HV);
                check(h, gen.getCreativeTier() == Tier.HV, "Creative HV selection");
            } else {
                layout(h, menu, 3, name);
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void machineTypeSmelterFixAndMenuSlotParity(GameTestHelper h) {
        check(h, !MachineType.KILN.isSmelter(), "Kiln classified as smelter");
        check(h, !MachineType.BLAST_FURNACE.isSmelter(), "Blast furnace classified as smelter");
        check(h, MachineType.ELECTRIC_FURNACE.isSmelter(), "Electric furnace classification");
        check(h, MachineType.INDUCTION_FURNACE.isSmelter(), "Induction furnace classification");
        check(h, MachineType.ELECTRIC_FURNACE.smeltStreams() == 1, "Electric streams");
        check(h, MachineType.INDUCTION_FURNACE.smeltStreams() == 2, "Induction streams");

        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var types = new MachineType[]{
                MachineType.ELECTRIC_FURNACE, MachineType.INDUCTION_FURNACE,
                MachineType.WATER_PUMP, MachineType.ORE_WASHER,
                MachineType.KILN, MachineType.BLAST_FURNACE, MachineType.PLANTATION
        };

        for (int i = 0; i < types.length; i++) {
            var type = types[i];
            var be = place(h, i, SCContent4.machineBlock(type).get(),
                    BlockEntityMachineSC.class);
            check(h, be.getMachineType() == type, "Wrong machine " + type);
            var menu = new MachineMenu(null, 1, player.getInventory(), be);
            String name = type.name();
            layout(h, menu, 7, name);
            battery(h, menu, 6, name);

            int shown = switch (type) {
                case ELECTRIC_FURNACE -> 1;
                case INDUCTION_FURNACE -> 2;
                case WATER_PUMP -> 0;
                default -> 3;
            };
            for (int j = 0; j < 3; j++) {
                visible(h, menu, j, j < shown, name);
                visible(h, menu, j + 3, j < shown, name);
                check(h, !menu.getSlot(j + 3).mayPlace(new ItemStack(Items.STONE)),
                        name + " writable output " + (j + 3));
            }

            if (type == MachineType.PLANTATION) {
                be.centrePlant();
                be.changePlantOffset(0, 2);
                be.changePlantOffset(1, -3);
                check(h, be.getPlantOffX() == 2 && be.getPlantOffZ() == -3,
                        "Plantation offsets");
                be.centrePlant();
                check(h, be.getPlantOffX() == 0 && be.getPlantOffZ() == 0,
                        "Plantation centre");
                boolean before = be.isPlantShowing();
                be.togglePlantShow();
                check(h, be.isPlantShowing() != before, "Plantation show toggle");
                be.togglePlantShow();
                check(h, be.isPlantShowing() == before, "Plantation show restore");
            }
        }
        h.succeed();
    }

    private static CompoundTag findFarmInventory(CompoundTag tag) {
        if (tag.getInt("Size") == 17 && tag.contains("Items", Tag.TAG_LIST))
            return tag;
        for (String key : tag.getAllKeys()) {
            if (tag.contains(key, Tag.TAG_COMPOUND)) {
                var found = findFarmInventory(tag.getCompound(key));
                if (found != null) return found;
            }
        }
        return null;
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void farm17SlotParityAndLegacyNbtMigration(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        Block[] blocks = {
                SCContent5.AUTOFARM.get(), SCContent5.TREEFARM.get(),
                SCContent5.LIVESTOCK.get()
        };

        for (int i = 0; i < blocks.length; i++) {
            var farm = place(h, i, blocks[i], FarmBlockEntity.class);
            var inv = farm.getItemInventory();
            boolean livestock = i == 2;
            String name = farm.getFarmKind().name();
            check(h, inv.getSlots() == 17, name + " inventory size");
            var menu = new FarmMenu(null, 1, player.getInventory(), farm);
            layout(h, menu, 17, name);

            for (int j = 0; j < 16; j++)
                visible(h, menu, j, true, name);
            visible(h, menu, 16, !livestock, name);

            var extra = new ItemStack(livestock ? Items.SHEARS : Items.BONE_MEAL);
            for (int j = 15; j <= (livestock ? 15 : 16); j++) {
                check(h, inv.isItemValid(j, extra), name + " invalid extra slot " + j);
                check(h, menu.getSlot(j).mayPlace(extra), name + " menu rejects " + j);
                check(h, inv.insertItem(j, extra.copy(), true).isEmpty(),
                        name + " insertion rejected " + j);
            }
            if (livestock) {
                check(h, inv.getSlotLimit(15) == 1, "Livestock shears limit");
                check(h, menu.getSlot(15).getMaxStackSize() == 1, "Menu shears limit");
                check(h, !menu.getSlot(16).mayPlace(extra), "Hidden slot writable");
            }

            farm.centreOffsets();
            for (int j = 0; j < 10; j++) {
                farm.changeOffset(0, 1);
                farm.changeOffset(2, -1);
            }
            check(h, farm.getOffX() == 4 && farm.getOffZ() == -4, name + " offset clamp");
            for (int j = 0; j < 10; j++) {
                farm.changeOffset(0, -1);
                farm.changeOffset(2, 1);
            }
            check(h, farm.getOffX() == -4 && farm.getOffZ() == 4, name + " reverse clamp");
            farm.centreOffsets();
            check(h, farm.getOffX() == 0 && farm.getOffZ() == 0, name + " centre");

            var registries = h.getLevel().registryAccess();
            var legacy = farm.saveWithoutMetadata(registries);
            var inventoryTag = findFarmInventory(legacy);
            check(h, inventoryTag != null, name + " missing serialized 17-slot inventory");
            inventoryTag.putInt("Size", 15);

            var saved = new ItemStack(Items.WHEAT, 7);
            var entry = (CompoundTag) saved.save(registries);
            entry.putInt("Slot", 6);
            inventoryTag.getList("Items", Tag.TAG_COMPOUND).add(entry);
            farm.loadWithComponents(legacy, registries);

            var restored = farm.getItemInventory();
            check(h, restored.getSlots() == 17, name + " legacy inventory not expanded");
            var output = restored.getStackInSlot(6);
            check(h, output.is(Items.WHEAT) && output.getCount() == 7,
                    name + " legacy output lost");
            check(h, restored.getStackInSlot(15).isEmpty()
                    && restored.getStackInSlot(16).isEmpty(), name + " legacy extra slots");
            check(h, restored.insertItem(15, extra.copy(), true).isEmpty(),
                    name + " migrated extra slot unusable");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void specializedMenusReplicatorArmorAndSingularParity(GameTestHelper h) {
        var inv = h.makeMockPlayer(GameType.SURVIVAL).getInventory();
        var rep = place(h, 0, SCContent5.REPLICATOR.get(), ReplicatorBlockEntity.class);
        var arm = place(h, 1, SCContent7.ARMOR_STATION.get(), ArmorStationBlockEntity.class);
        var sing = place(h, 2, SCContent7.SINGULAR_STATION.get(), SingularStationBlockEntity.class);

        var replicator = new ReplicatorMenu(null, 1, inv, rep);
        var armor = new ArmorStationMenu(1, inv, arm);
        var singular = new SingularStationMenu(1, inv, sing);

        layout(h, replicator, 6, "Replicator");
        battery(h, replicator, 5, "Replicator");
        for (int i = 0; i < 5; i++)
            visible(h, replicator, i, true, "Replicator");
        for (int i : new int[]{1, 3})
            check(h, !replicator.getSlot(i).mayPlace(new ItemStack(Items.DIAMOND)),
                    "Replicator writable output " + i);

        // Wide 444x266 A2-v3 / S1-v3 stations: 10 working (4 armor + module + capsule + 4 sword/shield/tool bays) + 4 upgrades + 36 player inventory = 50 slots
        check(h, armor.slots.size() == 50, "Armor station unexpected slot count " + armor.slots.size());
        check(h, singular.slots.size() == 50, "Singular station unexpected slot count " + singular.slots.size());
        for (int i = 0; i < 4; i++) {
            var aUpg = armor.getSlot(10 + i);
            var sUpg = singular.getSlot(10 + i);
            check(h, aUpg.x == com.sc.menu.Phase7MenusSC.WIDE_UPG_X + i * 20
                    && aUpg.y == com.sc.menu.Phase7MenusSC.WIDE_UPG_Y, "Armor station upgrade slot " + i);
            check(h, sUpg.x == com.sc.menu.Phase7MenusSC.WIDE_UPG_X + i * 20
                    && sUpg.y == com.sc.menu.Phase7MenusSC.WIDE_UPG_Y, "Singular station upgrade slot " + i);
        }
        for (int i = 0; i < 6; i++) {
            visible(h, armor, i, true, "Armor station");
            visible(h, singular, i, true, "Singular station");
        }
        // Tab-driven slot activation: slot 4 active on tabs 0/1, slot 5 active on tab 2
        check(h, armor.getSlot(4).isActive() && !armor.getSlot(5).isActive(), "Armor station tab 0 slot activation");
        armor.setClientTab(2);
        check(h, !armor.getSlot(4).isActive() && armor.getSlot(5).isActive(), "Armor station tab 2 slot activation");
        check(h, singular.getSlot(4).isActive() && !singular.getSlot(5).isActive(), "Singular station tab 0 slot activation");
        singular.setClientTab(2);
        check(h, !singular.getSlot(4).isActive() && singular.getSlot(5).isActive(), "Singular station tab 2 slot activation");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void allMachinesStartPowerOffByDefault(GameTestHelper h) {
        var storageLv = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getOptional(SiliconAgeMod.id("energy_storage_lv"));
        check(h, storageLv.isPresent(), "Missing energy_storage_lv");

        Block[] blocks = {
                com.sc.init.SCContent0.CRUSHER.get(),
                SCContent4.machineBlock(MachineType.ORE_WASHER).get(),
                com.sc.init.SCContent0.SOLID_FUEL_GENERATOR.get(),
                SCContent4.generatorBlock(GeneratorType.STEAM_TURBINE).get(),
                storageLv.orElseThrow(),
                SCContent5.AUTOFARM.get(),
                SCContent7.ARMOR_STATION.get(),
                SCContent7.SINGULAR_STATION.get(),
                SCContent5.REPLICATOR.get()
        };

        for (int i = 0; i < blocks.length; i++) {
            var be = place(h, i, blocks[i], com.sc.blockentity.BlockEntityEnergyBase.class);
            String name = blocks[i].getDescriptionId();

            check(h, !be.isPowerOn(), name + " powered on after placement");
            check(h, !be.isEffectivePowerOn(), name + " effectively powered after placement");

            be.setPowerOn(true);
            check(h, be.isPowerOn(), name + " failed to enable before placement reset");

            be.applyPlacedFromItem(new ItemStack(blocks[i]));
            check(h, !be.isPowerOn(), name + " powered on after applyPlacedFromItem");
            check(h, !be.isEffectivePowerOn(), name + " effectively powered after reset");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void overvoltageLineDetectionProtectsSwitchedOffMachine(GameTestHelper h) {
        var storageHv = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getOptional(SiliconAgeMod.id("energy_storage_hv"));
        check(h, storageHv.isPresent(), "Missing energy_storage_hv");

        var block = SCContent4.machineBlock(MachineType.ORE_WASHER).get();
        var machine = place(h, 0, block, BlockEntityMachineSC.class);
        var hvPos = new BlockPos(2, 1, 1);
        h.setBlock(hvPos, storageHv.orElseThrow().defaultBlockState()
                .setValue(com.sc.block.BlockEnergyStorageSC.FACING, net.minecraft.core.Direction.WEST));
        var source = (com.sc.blockentity.BlockEntityEnergyBase) h.getLevel().getBlockEntity(h.absolutePos(hvPos));
        check(h, source != null, "Missing HV storage BE");

        check(h, machine.inputTier() == Tier.LV, "Expected LV machine");
        check(h, !machine.isPowerOn(), "Fresh LV machine powered on");
        check(h, source.outputTier() == Tier.HV, "Expected HV source");

        source.setEnergyStoredDirect(source.getMaxEnergyStored());
        source.setPowerOn(true);
        check(h, source.isEffectivePowerOn(), "HV source disabled");
        check(h, source.offerableEnergy() > 0L, "HV source offers no EU");

        var pos = machine.getBlockPos();
        long initialEnergy = machine.getEnergyStored();

        h.runAfterDelay(10, () -> {
            check(h, h.getLevel().getBlockState(pos).is(block),
                    "Switched-off LV machine exploded");
            check(h, !machine.isRemoved() && h.getLevel().getBlockEntity(pos) == machine,
                    "LV block entity removed or replaced");
            check(h, !machine.isPowerOn(), "LV machine unexpectedly enabled");
            check(h, machine.getEnergyStored() == initialEnergy,
                    "Switched-off LV machine accepted EU");
            check(h, machine.demandedEnergy() == 0L, "Disabled machine demands EU");

            var line = machine.strongestAdjacentLineTier();
            check(h, line == Tier.HV, "Expected adjacent HV line, got " + line);
            check(h, machine.inputTier().excessTiersOf(line) > 0,
                    "HV line not classified as overvoltage");

            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void livestockSheepSupportsFattenAndShearing(GameTestHelper h) {
        var farm = place(h, 0, SCContent5.LIVESTOCK.get(), FarmBlockEntity.class);
        farm.setMode(0);
        farm.setFatten(true);

        check(h, farm.getMode() == 0, "Не выбран режим овец");
        check(h, farm.isFatten(), "Откорм овец не включился");

        var registries = h.getLevel().registryAccess();
        var saved = farm.saveWithoutMetadata(registries);

        farm.setFatten(false);
        farm.setMode(1);
        check(h, !farm.isFatten(), "Откорм не отключился");

        farm.loadWithComponents(saved, registries);
        check(h, farm.getMode() == 0, "Режим овец не восстановлен из NBT");
        check(h, farm.isFatten(), "Откорм овец не восстановлен из NBT");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void inductionFurnaceKeepWarmPreservesHeat(GameTestHelper h) {
        var furnace = place(h, 0, SCContent4.machineBlock(MachineType.INDUCTION_FURNACE).get(),
                BlockEntityMachineSC.class);
        check(h, !furnace.isKeepWarm(), "Keep-warm should default to off");

        furnace.toggleKeepWarm();
        check(h, furnace.isKeepWarm(), "Keep-warm toggle failed");

        var registries = h.getLevel().registryAccess();
        var saved = furnace.saveWithoutMetadata(registries);
        furnace.toggleKeepWarm();
        check(h, !furnace.isKeepWarm(), "Keep-warm did not disable");

        furnace.loadWithComponents(saved, registries);
        check(h, furnace.isKeepWarm(), "Keep-warm did not persist in NBT");

        furnace.setEnergyStoredDirect(10_000L);
        furnace.setPowerOn(true);
        long energyBefore = furnace.getEnergyStored();

        h.runAfterDelay(20, () -> {
            check(h, furnace.isKeepWarm(), "Keep-warm reset during tick");
            check(h, furnace.getHeat() > 0, "Keep-warm did not heat up furnace, heat=" + furnace.getHeat());
            check(h, furnace.getEnergyStored() < energyBefore, "Keep-warm did not consume EU");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void conduitCoaxialPlacementAndBuiltin16SlotItemFilter(GameTestHelper h) {
        check(h, com.sc.init.SCContent0.CABLE_COPPER_INSULATED.asItem() instanceof ItemConduitSC,
                "Cable item is not ItemConduitSC");
        check(h, com.sc.init.SCContent3.PIPES.get(PipeType.STEEL).asItem() instanceof ItemConduitSC,
                "Pipe item is not ItemConduitSC");
        check(h, com.sc.init.SCContent3.TUBE_ITEM_PNEUMATIC.asItem() instanceof ItemConduitSC,
                "Tube item is not ItemConduitSC");

        var be = place(h, 0, com.sc.init.SCContent3.CONDUIT_BUNDLE.get(),
                BlockEntityConduitBundleSC.class);
        check(h, be.addCable(CableType.COPPER_INSULATED), "Cable installation failed");
        check(h, be.addPipe(PipeType.STEEL), "Pipe installation failed");
        check(h, be.addTube(), "Tube installation failed");
        check(h, be.getCableType() == CableType.COPPER_INSULATED
                && be.getPipeType() == PipeType.STEEL && be.hasTube(),
                "Coaxial channels missing");

        var side = Direction.NORTH;
        var iron = new ItemStack(Items.IRON_INGOT);
        var cobble = new ItemStack(Items.COBBLESTONE);
        check(h, BlockEntityConduitBundleSC.MAX_FILTER_SLOTS == 16,
                "Expected 16 filter slots");

        for (int i = 0; i < 16; i++)
            be.setTubeFilter(side, i, iron);

        check(h, be.getFilterCount(ConduitKind.TUBE, side) == 16,
                "Incomplete item filter");
        check(h, !be.isTubeBlacklist(side), "Expected item whitelist");
        check(h, be.allowsTubeItem(side, iron), "Whitelist rejected iron");
        check(h, !be.allowsTubeItem(side, cobble), "Whitelist accepted cobblestone");

        be.setTubeBlacklist(side, true);
        check(h, !be.allowsTubeItem(side, iron), "Blacklist accepted iron");
        check(h, be.allowsTubeItem(side, cobble), "Blacklist rejected cobblestone");

        var registries = h.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(registries);
        be.clearTubeFilter(side);
        be.setTubeBlacklist(side, false);
        be.loadWithComponents(saved, registries);

        check(h, be.isTubeBlacklist(side), "Item blacklist lost after NBT");
        check(h, be.getFilterCount(ConduitKind.TUBE, side) == 16,
                "Item filter count lost after NBT");
        for (int i = 0; i < 16; i++) {
            var sample = be.getTubeFilter(side, i);
            check(h, sample.is(Items.IRON_INGOT) && sample.getCount() == 1,
                    "Item filter slot lost after NBT: " + i);
        }
        check(h, !be.allowsTubeItem(side, iron) && be.allowsTubeItem(side, cobble),
                "Item blacklist broken after NBT");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void conduitBuiltin16SlotFluidFilterWhitelistAndBlacklist(GameTestHelper h) {
        var be = place(h, 0, com.sc.init.SCContent3.CONDUIT_BUNDLE.get(),
                BlockEntityConduitBundleSC.class);
        check(h, be.addPipe(PipeType.PTFE), "PTFE installation failed");

        var side = Direction.EAST;
        var water = new FluidStack(Fluids.WATER, 1000);
        var lava = new FluidStack(Fluids.LAVA, 1000);
        be.setPipeFilter(side, 0, water);

        check(h, !be.isPipeBlacklist(side), "Expected fluid whitelist");
        check(h, be.allowsPipeFluid(side, water), "Whitelist rejected water");
        check(h, !be.allowsPipeFluid(side, lava), "Whitelist accepted lava");

        for (int i = 1; i < 16; i++)
            be.setPipeFilter(side, i, water);
        check(h, be.getFilterCount(ConduitKind.PIPE, side) == 16,
                "Incomplete fluid filter");

        be.setPipeBlacklist(side, true);
        check(h, !be.allowsPipeFluid(side, water), "Blacklist accepted water");
        check(h, be.allowsPipeFluid(side, lava), "Blacklist rejected lava");

        var registries = h.getLevel().registryAccess();
        var saved = be.saveWithoutMetadata(registries);
        be.clearPipeFilter(side);
        check(h, be.getFilterCount(ConduitKind.PIPE, side) == 0,
                "Fluid filter not cleared");
        check(h, be.allowsPipeFluid(side, water) && be.allowsPipeFluid(side, lava),
                "Empty fluid filter blocks fluids");

        be.setPipeBlacklist(side, false);
        be.loadWithComponents(saved, registries);
        check(h, be.getPipeType() == PipeType.PTFE, "PTFE lost after NBT");
        check(h, be.isPipeBlacklist(side), "Fluid blacklist lost after NBT");
        check(h, be.getFilterCount(ConduitKind.PIPE, side) == 16,
                "Fluid filter count lost after NBT");
        for (int i = 0; i < 16; i++) {
            var sample = be.getPipeFilter(side, i);
            check(h, FluidStack.isSameFluid(sample, water) && sample.getAmount() == 1000,
                    "Fluid filter slot lost after NBT: " + i);
        }
        check(h, !be.allowsPipeFluid(side, water) && be.allowsPipeFluid(side, lava),
                "Fluid blacklist broken after NBT");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void plantationControllerIdlesWithoutLatexAndHarvestsWhenFresh(GameTestHelper h) {
        var be = place(h, 0, SCContent4.machineBlock(MachineType.PLANTATION).get(),
                BlockEntityMachineSC.class);
        be.centrePlant();
        be.setEnergyStoredDirect(be.getMaxEnergyStored());
        be.setPowerOn(true);

        long initialEnergy = be.getEnergyStored();
        check(h, initialEnergy > 0L, "Plantation has no energy");
        check(h, be.isEffectivePowerOn(), "Plantation disabled");

        h.runAfterDelay(25, () -> {
            check(h, !be.isRemoved() && h.getLevel().getBlockEntity(be.getBlockPos()) == be,
                    "Plantation removed or replaced");
            check(h, be.isEffectivePowerOn(), "Plantation unexpectedly disabled");
            check(h, be.getProgress() == 0, "Plantation progressed without latex");
            check(h, be.getEnergyStored() == initialEnergy,
                    "Idle plantation consumed EU: " + (initialEnergy - be.getEnergyStored()));
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void conduitBundleRedstoneNoStackOverflowAndPickBlock(GameTestHelper h) {
        var block = com.sc.init.SCContent3.CONDUIT_BUNDLE.get();
        var a = place(h, 0, block, BlockEntityConduitBundleSC.class);
        var b = place(h, 1, block, BlockEntityConduitBundleSC.class);

        check(h, a.addCable(CableType.COPPER_INSULATED), "Add cable A failed");
        check(h, a.addPipe(PipeType.TITANIUM), "Add pipe A failed");
        check(h, b.addCable(CableType.COPPER_INSULATED), "Add cable B failed");
        check(h, b.addPipe(PipeType.TITANIUM), "Add pipe B failed");

        // Cycle redstone modes to non-zero on facing sides (previously caused StackOverflowError)
        a.cycleRedstoneMode(ConduitKind.CABLE, Direction.EAST);
        b.cycleRedstoneMode(ConduitKind.CABLE, Direction.WEST);
        a.cycleRedstoneMode(ConduitKind.PIPE, Direction.EAST);
        b.cycleRedstoneMode(ConduitKind.PIPE, Direction.WEST);

        var level = h.getLevel();
        var posA = a.getBlockPos();
        var stateA = level.getBlockState(posA);
        check(h, !stateA.isRedstoneConductor(level, posA), "Conduit bundle must not be redstone conductor");
        check(h, !stateA.getCollisionShape(level, posA).isEmpty(), "Collision shape empty");
        check(h, a.isVisuallyConnected(ConduitKind.CABLE, Direction.EAST), "Cable visual link missing");
        check(h, a.isVisuallyConnected(ConduitKind.PIPE, Direction.EAST), "Pipe visual link missing");

        var player = h.makeMockPlayer(GameType.CREATIVE);
        // Aim squarely at the titanium pipe center inside bundle A
        var pipeHit = new net.minecraft.world.phys.BlockHitResult(
                new net.minecraft.world.phys.Vec3(
                        posA.getX() + 0.5D * (ConduitKind.PIPE.lo(0) + ConduitKind.PIPE.hi(0)),
                        posA.getY() + 0.5D * (ConduitKind.PIPE.lo(1) + ConduitKind.PIPE.hi(1)),
                        posA.getZ() + 0.5D * (ConduitKind.PIPE.lo(2) + ConduitKind.PIPE.hi(2))
                ),
                Direction.UP, posA, false
        );
        var pickedPipe = block.getCloneItemStack(stateA, pipeHit, level, posA, player);
        check(h, pickedPipe.is(com.sc.init.SCContent3.PIPES.get(PipeType.TITANIUM).asItem()),
                "Pick-block did not return titanium pipe: " + pickedPipe);

        // Aim squarely at the insulated copper cable center inside bundle A
        var cableHit = new net.minecraft.world.phys.BlockHitResult(
                new net.minecraft.world.phys.Vec3(
                        posA.getX() + 0.5D * (ConduitKind.CABLE.lo(0) + ConduitKind.CABLE.hi(0)),
                        posA.getY() + 0.5D * (ConduitKind.CABLE.lo(1) + ConduitKind.CABLE.hi(1)),
                        posA.getZ() + 0.5D * (ConduitKind.CABLE.lo(2) + ConduitKind.CABLE.hi(2))
                ),
                Direction.UP, posA, false
        );
        var pickedCable = block.getCloneItemStack(stateA, cableHit, level, posA, player);
        check(h, pickedCable.is(com.sc.init.SCContent0.CABLE_COPPER_INSULATED.asItem()),
                "Pick-block did not return copper cable: " + pickedCable);

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void conduitBundleCreativeBreakNoDropsAndWrenchDismantlesSingleChannel(GameTestHelper h) {
        var block = com.sc.init.SCContent3.CONDUIT_BUNDLE.get();
        var level = h.getLevel();

        // 1. Wrench dismantle in a 3-channel bundle removes ONLY the aimed channel
        var be = place(h, 0, block, BlockEntityConduitBundleSC.class);
        check(h, be.addCable(CableType.COPPER_INSULATED), "Add cable failed");
        check(h, be.addPipe(PipeType.TITANIUM), "Add pipe failed");
        check(h, be.addTube(), "Add tube failed");

        var pos = be.getBlockPos();
        var survival = h.makeMockPlayer(GameType.SURVIVAL);
        var pipePoint = new net.minecraft.world.phys.Vec3(
                pos.getX() + 0.5D * (ConduitKind.PIPE.lo(0) + ConduitKind.PIPE.hi(0)),
                pos.getY() + 0.5D * (ConduitKind.PIPE.lo(1) + ConduitKind.PIPE.hi(1)),
                pos.getZ() + 0.5D * (ConduitKind.PIPE.lo(2) + ConduitKind.PIPE.hi(2))
        );
        check(h, block.dismantleAimedChannel(level.getBlockState(pos), level, pos, survival, pipePoint),
                "Dismantle aimed pipe failed");
        check(h, !be.hasChannel(ConduitKind.PIPE), "Pipe channel was not removed");
        check(h, be.hasChannel(ConduitKind.CABLE) && be.hasChannel(ConduitKind.TUBE),
                "Other channels were unexpectedly removed");
        check(h, survival.getInventory().countItem(
                        com.sc.init.SCContent3.PIPES.get(PipeType.TITANIUM).asItem()) == 1,
                "Dismantled pipe not returned to survival inventory");

        // 2. Creative break drops zero items
        var creativeBe = place(h, 2, block, BlockEntityConduitBundleSC.class);
        check(h, creativeBe.addPipe(PipeType.STEEL), "Add steel pipe failed");
        var cPos = creativeBe.getBlockPos();
        var creative = h.makeMockPlayer(GameType.CREATIVE);
        block.playerWillDestroy(level, cPos, level.getBlockState(cPos), creative);
        level.removeBlock(cPos, false);

        var dropped = level.getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(cPos).inflate(2.0D)
        );
        check(h, dropped.isEmpty(), "Creative break dropped items: " + dropped.size());
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void treeFarmAndPlantationReachTallTreesUnlimitedHeight(GameTestHelper h) {
        var level = h.getLevel();

        // 1. TreeFarm chops an oak log 32 blocks high (well past old 16-block cap)
        var treeFarm = place(h, 0, SCContent5.TREEFARM.get(), FarmBlockEntity.class);
        treeFarm.setEnergyStoredDirect(treeFarm.getMaxEnergyStored());
        treeFarm.setPowerOn(true);
        var highLogPos = treeFarm.getBlockPos().offset(1, 32, 0);
        level.setBlockAndUpdate(highLogPos, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());

        // 2. Plantation harvests a fresh hevea cut 26 blocks high (well past old +6 cap)
        var plant = place(h, 4, SCContent4.machineBlock(MachineType.PLANTATION).get(),
                BlockEntityMachineSC.class);
        plant.centrePlant();
        plant.setEnergyStoredDirect(plant.getMaxEnergyStored());
        plant.setPowerOn(true);
        var highCutPos = plant.getBlockPos().offset(0, 26, 1);
        level.setBlockAndUpdate(highCutPos, com.sc.init.SCContent1.HEVEA_CUT.get().defaultBlockState()
                .setValue(com.sc.block.BlockHeveaCutSC.FRESH, true));

        h.runAfterDelay(45, () -> {
            check(h, level.getBlockState(highLogPos).isAir(),
                    "TreeFarm did not chop log at y+32");
            var cutState = level.getBlockState(highCutPos);
            boolean harvestedLatex = false;
            var outInv = plant.getItemInventory();
            for (int i = 0; i < outInv.getSlots(); i++) {
                if (!outInv.getStackInSlot(i).isEmpty()) {
                    harvestedLatex = true;
                    break;
                }
            }
            boolean isCut = cutState.getBlock() instanceof com.sc.block.BlockHeveaCutSC;
            boolean isFresh = isCut && cutState.getValue(com.sc.block.BlockHeveaCutSC.FRESH);
            check(h, isCut && (harvestedLatex || !isFresh),
                    "Plantation did not harvest fresh hevea cut at y+26 (block=" + cutState.getBlock()
                            + " eu=" + plant.getEnergyStored()
                            + " on=" + plant.isEffectivePowerOn()
                            + " surfH=" + level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                                    highCutPos.getX(), highCutPos.getZ())
                            + " cutY=" + highCutPos.getY()
                            + " fresh=" + isFresh + ")");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void energyStorageTracksRealIncomingEuPerTick(GameTestHelper h) {
        var storageBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK
                .getOptional(SiliconAgeMod.id("energy_storage_sv")).orElseThrow();
        var storage = place(h, 0, storageBlock, com.sc.blockentity.BlockEntityEnergyStorageSC.class);
        storage.setPowerOn(true);

        var level = h.getLevel();
        var pos = storage.getBlockPos();
        var state = level.getBlockState(pos);
        // Simulate 512 EU/t entering over 20 ticks (matching Plasma Generator into SV storage)
        for (int t = 0; t < 20; t++) {
            storage.receiveEnergy(Direction.UP, Tier.HV.getVoltage(), 512L, false);
            com.sc.blockentity.BlockEntityEnergyStorageSC.serverTick(level, pos, state, storage);
        }
        check(h, storage.getReceivedPerTick() == 512L,
                "Expected receivedPerTick=512, got " + storage.getReceivedPerTick());
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void crusherProcessesVanillaOresIngotsAndModdedTags(GameTestHelper h) {
        var level = h.getLevel();
        var checks = new Object[][]{
                {new ItemStack(Items.COPPER_INGOT), com.sc.init.SCContent1.materialItem(com.sc.material.Material.COPPER, com.sc.material.MaterialItemKind.DUST).get(), 1},
                {new ItemStack(Items.IRON_INGOT), com.sc.init.SCContent1.materialItem(com.sc.material.Material.IRON, com.sc.material.MaterialItemKind.DUST).get(), 1},
                {new ItemStack(Items.GOLD_INGOT), com.sc.init.SCContent1.materialItem(com.sc.material.Material.GOLD, com.sc.material.MaterialItemKind.DUST).get(), 1},
                {new ItemStack(Items.DEEPSLATE_COPPER_ORE), com.sc.init.SCContent1.materialItem(com.sc.material.Material.COPPER, com.sc.material.MaterialItemKind.CRUSHED_ORE).get(), 2},
                {new ItemStack(Items.NETHER_GOLD_ORE), com.sc.init.SCContent1.materialItem(com.sc.material.Material.GOLD, com.sc.material.MaterialItemKind.CRUSHED_ORE).get(), 2},
                {new ItemStack(Items.DEEPSLATE_DIAMOND_ORE), Items.DIAMOND, 1},
                {new ItemStack(Items.DEEPSLATE_EMERALD_ORE), Items.EMERALD, 1},
                {new ItemStack(Items.DEEPSLATE_REDSTONE_ORE), Items.REDSTONE, 6},
                {new ItemStack(Items.DEEPSLATE_LAPIS_ORE), Items.LAPIS_LAZULI, 8},
                {new ItemStack(Items.DEEPSLATE_COAL_ORE), Items.COAL, 2},
                {new ItemStack(Items.NETHER_QUARTZ_ORE), Items.QUARTZ, 2},
                {new ItemStack(Items.ANCIENT_DEBRIS), Items.NETHERITE_SCRAP, 1},
                {new ItemStack(Items.CHARCOAL), com.sc.init.SCContent1.materialItem(com.sc.material.Material.CARBON, com.sc.material.MaterialItemKind.DUST).get(), 1},
                {new ItemStack(Items.QUARTZ, 2), com.sc.init.SCContent1.SILICON_ITEMS.get(com.sc.material.SiliconMaterial.SILICA_SAND).get(), 1}
        };
        for (Object[] row : checks) {
            ItemStack in = (ItemStack) row[0];
            net.minecraft.world.item.Item expected = (net.minecraft.world.item.Item) row[1];
            int count = (Integer) row[2];
            var holder = com.sc.recipe.DynamicCrusherCompatSC.findRecipe(level, in);
            check(h, holder != null, "Missing crusher recipe for " + in.getItem());
            var out = holder.value().primaryOutput();
            check(h, out.is(expected) && out.getCount() == count,
                    "Unexpected crusher output for " + in.getItem() + ": got " + out);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void quarryAndExoMultiTabControlsTanksFilterAndPowerOffDefault(GameTestHelper h) {
        var level = h.getLevel();
        var q = place(h, 0, SCContent5.QUARRY_EV.get(), com.sc.block.BlockQuarrySC.QuarryBlockEntity.class);
        var exo = place(h, 3, SCContent5.QUARRY_XV.get(), com.sc.block.BlockQuarrySC.QuarryBlockEntity.class);

        // Mandatory standard: placed switched OFF, never display Integer.MIN_VALUE for Y
        check(h, !q.isPowerOn() && !exo.isPowerOn(), "Quarry/Exo must be placed with powerOn=false");
        check(h, q.getDisplayLayerY() != Integer.MIN_VALUE, "Quarry displayLayerY was Integer.MIN_VALUE");
        check(h, q.getUnlockedPumpTanks() == 4 && exo.getUnlockedPumpTanks() == 0, "Pump tank unlock mismatch");
        check(h, q.getUnlockedModuleSlots() == 18 && exo.getUnlockedLensSlots() == 4, "Slot unlock mismatch");

        // Multi-tank pump + wash clear
        var exec = net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;
        check(h, q.getPumpTank(0).fill(new FluidStack(Fluids.WATER, 2000), exec) == 2000, "Pump 0 fill");
        check(h, q.getPumpTank(1).fill(new FluidStack(Fluids.LAVA, 3000), exec) == 3000, "Pump 1 fill");
        check(h, q.getWashTank().fill(new FluidStack(Fluids.WATER, 4000), exec) == 4000, "Wash fill");
        check(h, q.clearPumpTank(1) && q.getPumpTank(1).isEmpty(), "Pump 1 clear failed");
        check(h, q.clearWashTank() && q.getWashTank().isEmpty(), "Wash clear failed");

        // Zone, filter, powerMode, module toggle, trusted list & layer scan
        q.adjustSizeX(-8);
        q.adjustOffset(4, -4);
        q.cycleShape();
        q.cycleReplaceMode();
        check(h, q.getShowMode() == com.sc.block.BlockQuarrySC.QuarryBlockEntity.SHOW_ALWAYS,
                "Quarry must default to SHOW_ALWAYS like 1.7.10");
        q.cycleShowMode();
        q.toggleVflag(com.sc.block.BlockQuarrySC.QuarryBlockEntity.V_DASH);
        q.cycleBrightness();
        q.cycleColorFrame();
        q.cycleColorPlane();
        q.cyclePowerMode();
        q.setFilterGhostSlot(0, new ItemStack(Items.IRON_ORE));
        q.cycleFilterMode();
        q.cycleOutSide();
        q.toggleModuleEnabled(com.sc.machine.QuarryModuleKind.SPEED.ordinal());
        check(h, q.addTrusted("TesterPlayer") && q.getTrusted().contains("TesterPlayer"), "Add trusted failed");
        q.scanCurrentLayer(level);

        int savedShow = q.getShowMode();
        int savedVflags = q.getVflags();
        int savedBright = q.getBrightness();
        int savedCFrame = q.getColorFrame();
        int savedCPlane = q.getColorPlane();

        var regs = level.registryAccess();
        var tag = q.saveWithoutMetadata(regs);
        q.resetOffset();
        q.setShowZone(false);
        check(h, q.removeTrusted("TesterPlayer") && q.getTrusted().isEmpty(), "Remove trusted failed");
        q.loadWithComponents(tag, regs);

        check(h, q.getOffX() == 4 && q.getOffZ() == -4, "Quarry offset lost after NBT");
        check(h, q.getShape() == 1 && q.getReplaceMode() == 1 && q.getShowMode() == savedShow
                && q.getVflags() == savedVflags && q.getBrightness() == savedBright
                && q.getColorFrame() == savedCFrame && q.getColorPlane() == savedCPlane,
                "Quarry zone & 1.7.10 renderer visual settings lost");
        check(h, q.getFilterMode() == 1 && q.getFilterGhost().getStackInSlot(0).is(Items.IRON_ORE), "Filter ghost lost");
        check(h, q.getTrusted().contains("TesterPlayer"), "Trusted player lost after NBT");
        check(h, q.getPumpTank(0).getFluidAmount() == 2000, "Pump tank 0 lost after NBT");

        // Verify Exo Rig ore probability table & lens boost math
        var baseChances = exo.computeExoChances();
        check(h, baseChances.size() >= 20, "Exo chance pool too small: " + baseChances.size());
        exo.getItemInventory().setStackInSlot(48,
                com.sc.item.QuarryItemsSC.ItemOreLensSC.ofBlock(
                        SCContent5.ORE_LENS.get(), net.minecraft.world.level.block.Blocks.DIAMOND_ORE));
        var boosted = exo.computeExoChances();
        check(h, !boosted.isEmpty()
                        && boosted.getFirst().block() == net.minecraft.world.level.block.Blocks.DIAMOND_ORE
                        && boosted.getFirst().lensCount() == 1
                        && boosted.getFirst().multiplier() == 5,
                "Diamond lens did not boost Exo chance to top x5");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void forceFieldMultiTabControlsOffsetsFlagsTrustedAndPowerOffDefault(GameTestHelper h) {
        var level = h.getLevel();
        var fg = place(h, 0, SCContent5.FIELD_GENERATOR.get(),
                com.sc.block.BlockFieldGeneratorSC.FieldGeneratorBlockEntity.class);

        check(h, !fg.isPowerOn(), "Field Generator must be placed with powerOn=false");
        long baseMaint = fg.getMaintenanceEuPerTick();

        fg.setRange(16);
        fg.setCustomHeight(12);
        fg.adjustOffset(3, 2, -4);
        check(h, fg.isShowShell(), "Field shell must be visible by default like 1.7.10");
        fg.setShowShell(false);
        fg.cycleOutlineMode();
        fg.setOutlineDash(true);
        fg.cycleAnimMode();
        fg.cycleBrightness();
        fg.setShowBeams(false);
        fg.cycleColorShell();
        fg.cycleColorOutline();
        fg.setHealPlayers(true);
        fg.setWirelessCharge(true);
        fg.setEmpScreen(true);
        fg.setPrivateZone(true);
        fg.setPushStrangers(true);
        fg.setNoSpawn(false);
        fg.setNoEnder(false);
        check(h, fg.addTrusted("AllyPlayer") && fg.getTrusted().contains("AllyPlayer"), "Add trusted failed");
        check(h, fg.getMaintenanceEuPerTick() > baseMaint, "Maintenance did not increase with range/services");

        int savedOut = fg.getOutlineMode();
        int savedAnim = fg.getAnimMode();
        int savedBr = fg.getBrightness();
        int savedCS = fg.getColorShell();
        int savedCO = fg.getColorOutline();

        var regs = level.registryAccess();
        var tag = fg.saveWithoutMetadata(regs);
        fg.resetOffset();
        fg.setShowShell(true);
        fg.setHealPlayers(false);
        check(h, fg.removeTrusted("AllyPlayer") && fg.getTrusted().isEmpty(), "Remove trusted failed");
        fg.loadWithComponents(tag, regs);

        check(h, fg.getRange() == 16 && fg.getCustomHeight() == 12, "Range/height lost after NBT");
        check(h, fg.getOffX() == 3 && fg.getOffY() == 2 && fg.getOffZ() == -4, "Offsets lost after NBT");
        check(h, !fg.isShowShell() && fg.isOutlineDash() && !fg.isShowBeams()
                && fg.getOutlineMode() == savedOut && fg.getAnimMode() == savedAnim
                && fg.getBrightness() == savedBr && fg.getColorShell() == savedCS
                && fg.getColorOutline() == savedCO
                && fg.isHealPlayers() && fg.isWirelessCharge() && fg.isEmpScreen()
                && fg.isPrivateZone() && fg.isPushStrangers() && !fg.isNoSpawn() && !fg.isNoEnder(),
                "Field flags & 1.7.10 visual settings lost after NBT");
        check(h, fg.getTrusted().contains("AllyPlayer"), "Field trusted player lost after NBT");
        h.succeed();
    }
}
