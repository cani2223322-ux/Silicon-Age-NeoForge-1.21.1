package com.sc.util;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC;
import com.sc.block.BlockCableSC;
import com.sc.block.BlockChargePadSC;
import com.sc.block.BlockConduitBundleSC;
import com.sc.block.BlockCreativeFluidGeneratorSC;
import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockDisposalTankSC;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPartSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockEnergyConverterSC;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFarmSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockGeneratorSC;
import com.sc.block.BlockHeveaCutSC;
import com.sc.block.BlockHeveaLeavesSC;
import com.sc.block.BlockHeveaLogSC;
import com.sc.block.BlockHeveaSaplingSC;
import com.sc.block.BlockItemTubeSC;
import com.sc.block.BlockLatexCupSC;
import com.sc.block.BlockMachineSC;
import com.sc.block.BlockPipeSC;
import com.sc.block.BlockQuarrySC;
import com.sc.block.BlockReactorPartSC;
import com.sc.block.BlockReplicatorSC;
import com.sc.block.BlockShowerSC;
import com.sc.block.BlockSolidFuelGeneratorSC;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTransformerSC;
import com.sc.block.BlockWaterIntakeSC;
import com.sc.block.BlockWirelessSC;
import com.sc.blockentity.BlockEntityWirelessSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC;
import com.sc.bridge.BridgeItemsAndMenuSC;
import com.sc.component.SCDataComponents;
import com.sc.energy.CableType;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeType;
import com.sc.equipment.DrillType;
import com.sc.equipment.SawType;
import com.sc.equipment.WeaponType;
import com.sc.fluid.CorrosiveFluids;
import com.sc.fluid.SCFluidId;
import com.sc.init.SCContent1;
import com.sc.init.SCContent9;
import com.sc.item.EmpEquipmentSC;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyShieldSC;
import com.sc.item.ItemBatterySC;
import com.sc.item.ItemConverterModuleSC;
import com.sc.item.ItemEntangledCrystalSC;
import com.sc.item.ItemFluidBucketSC;
import com.sc.item.ItemFluidFilterSC;
import com.sc.item.ItemHeveaTapSC;
import com.sc.item.ItemItemFilterSC;
import com.sc.item.ItemLinkCardSC;
import com.sc.item.ItemReplicatorChipSC;
import com.sc.item.ItemSingularCellSC;
import com.sc.item.ItemToolSC;
import com.sc.item.ItemTubeSpeedSC;
import com.sc.item.ItemUpgradeSC;
import com.sc.item.ItemWrenchSC;
import com.sc.item.PoweredCombatToolsSC;
import com.sc.item.PoweredMiningToolsSC;
import com.sc.item.ToolModulesSC;
import com.sc.item.QuarryItemsSC;
import com.sc.item.RadiationItemsSC;
import com.sc.logistics.PipeType;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.QuarryModuleKind;
import com.sc.machine.SCToolType;
import com.sc.machine.UpgradeType;
import com.sc.manual.BookRegistrySC;
import com.sc.manual.HandbookAndCommandsSC;
import com.sc.recipe.MachineRecipe;
import com.sc.registry.SCBookLinks;
import com.sc.substrate.SettlementEconomyAndSquadsSC;
import com.sc.substrate.SubstrateBlocksAndItemsSC;
import com.sc.worldgen.OreEntry;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.block.Block;

/**
 * Exhaustive 1.7.10-faithful Shift / Ctrl tooltip generator for every registered siliconage:*
 * item and block. Used by SCTooltipEvents (Inventory, Creative Tabs, JEI, EMI) and audited
 * headlessly across 100% of registered content by TooltipParityGameTestsSC.
 */
public final class SCTooltipProviderSC {

    private static final Map<ResourceLocation, String> MADE_IN_CACHE = new ConcurrentHashMap<>();
    private static volatile @Nullable RecipeManager cachedRecipeManager;

    public static void clearCache() {
        MADE_IN_CACHE.clear();
        cachedRecipeManager = null;
    }

    private static final Map<String, String> SIMPLE_COMPONENT_CAMEL = Map.ofEntries(
            Map.entry("al_foil", "alFoil"),
            Map.entry("al_frame", "alFrame"),
            Map.entry("ceramic_package", "ceramicPackage"),
            Map.entry("ceramic_rod", "ceramicRod"),
            Map.entry("combustion_chamber", "combustionChamber"),
            Map.entry("copper_coil", "copperCoil"),
            Map.entry("deuterium_cell", "deuteriumCell"),
            Map.entry("energy_cell_lv", "energyCellLV"),
            Map.entry("energy_cell_mv", "energyCellMV"),
            Map.entry("energy_cell_hv", "energyCellHV"),
            Map.entry("focus_lens", "focusLens"),
            Map.entry("fusion_core", "fusionCore"),
            Map.entry("he_loop_module", "heLoopModule"),
            Map.entry("hfo2_die", "hfo2Die"),
            Map.entry("lead_frame_3", "leadFrame3"),
            Map.entry("lead_frame_16", "leadFrame16"),
            Map.entry("lead_frame_40", "leadFrame40"),
            Map.entry("li_blanket_module", "liBlanketModule"),
            Map.entry("liquid_he_cell", "liquidHeCell"),
            Map.entry("nb3sn_coil", "nb3SnCoil"),
            Map.entry("nb3sn_ingot", "nb3SnIngot"),
            Map.entry("nb3sn_plate", "nb3SnPlate"),
            Map.entry("polymer_handle", "polymerHandle"),
            Map.entry("polymer_plate", "polymerPlate"),
            Map.entry("power_core_frame", "powerCoreFrame"),
            Map.entry("ptfe_sheet", "ptfeSheet"),
            Map.entry("quartz_chamber", "quartzChamber"),
            Map.entry("quartz_emitter", "quartzEmitter"),
            Map.entry("rubber_blue", "rubberBlue"),
            Map.entry("rubber_heat_resist", "rubberHeatResist"),
            Map.entry("sputter_backing", "sputterBacking"),
            Map.entry("steel_casing", "steelCasing"),
            Map.entry("tantalum_capacitor", "tantalumCapacitor"),
            Map.entry("ti_casing", "tiCasing"),
            Map.entry("ti_frame", "tiFrame"),
            Map.entry("ti_plate", "tiPlate"),
            Map.entry("turbine_blade_titanium", "turbineBladeTitanium"),
            Map.entry("turbine_blade_tungsten", "turbineBladeTungsten"),
            Map.entry("w_barrel", "wBarrel"),
            Map.entry("w_ti_plate", "wTiPlate")
    );

    private SCTooltipProviderSC() {
    }

    public static void appendTooltip(
            ItemStack stack,
            boolean shift,
            boolean ctrl,
            @Nullable RecipeManager recipes,
            List<Component> out
    ) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        Item item = stack.getItem();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        if (id == null || !SiliconAgeMod.MODID.equals(id.getNamespace())) {
            return;
        }

        int before = out.size();
        String path = id.getPath();

        if (item instanceof BlockItem bi) {
            appendBlockTooltip(stack, bi.getBlock(), path, shift, ctrl, recipes, out);
        } else {
            appendItemTooltip(stack, item, path, shift, ctrl, recipes, out);
        }

        // Guaranteed safety net: no siliconage:* item is ever left without Shift/Ctrl info
        if (out.size() == before) {
            appendBookFallback(stack, id, shift, ctrl, recipes, out);
        }
    }

    // ------------------------------------------------------------------ Blocks

    private static void appendBlockTooltip(
            ItemStack stack, Block block, String path,
            boolean shift, boolean ctrl, @Nullable RecipeManager recipes,
            List<Component> out
    ) {
        // 1. Machines (BlockMachineSC & BlockCrusherSC)
        if (block instanceof BlockMachineSC bm) {
            appendMachine(stack, bm.getMachineType(), shift, ctrl, out);
            return;
        }
        if (block instanceof BlockCrusherSC) {
            appendMachine(stack, MachineType.CRUSHER, shift, ctrl, out);
            return;
        }

        // 2. Generators (BlockGeneratorSC & BlockSolidFuelGeneratorSC)
        if (block instanceof BlockGeneratorSC bg) {
            appendGenerator(stack, bg.getGeneratorType(), shift, ctrl, out);
            return;
        }
        if (block instanceof BlockSolidFuelGeneratorSC) {
            appendGenerator(stack, GeneratorType.SOLID_FUEL, shift, ctrl, out);
            return;
        }

        // 3. Factories (all 6 multiblock factories)
        if (block instanceof BlockFactoryPartSC bf) {
            appendFactory(bf.getPlantKind(), bf.getPartKind(), shift, ctrl, out);
            return;
        }

        // 4. Stargate Bridges (controller, 10 parts, vortex)
        if (block instanceof BridgeBlocksAndEntitiesSC.BlockBridgeControllerSC) {
            appendBridgePart("controller", shift, ctrl, out);
            return;
        }
        if (block instanceof BridgeBlocksAndEntitiesSC.BlockBridgePartSC bp) {
            appendBridgePart(bridgeCamel(bp.getKind()), shift, ctrl, out);
            return;
        }
        if (block instanceof BridgeBlocksAndEntitiesSC.BlockBridgeVortexSC) {
            TooltipSC.wrap(out, "Активный портальный вихрь Звёздного моста.", "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Технический блок прохода между точками A и B. При закрытии моста исчезает автоматически.",
                    "Зайдите в вихрь для телепортации в целевую точку или обратно на мост.");
            return;
        }

        // 5. Energy Bank
        if (block instanceof BlockEnergyBankControllerSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.energyBank.controller"), "\u00a77");
            String howto = TooltipSC.tr("sc.tooltip.energyBank.howto") + "\n" + TooltipSC.tr("sc.tooltip.energyBank.emptySv");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.energyBank.details", 3, 9), howto);
            return;
        }
        if (block instanceof BlockEnergyBankPortSC port) {
            Tier t = port.getTier();
            long rate = Math.max(t.getVoltage(), t.getVoltage() * 4L);
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.energyBank.port", t.name(), TooltipSC.fmt(rate), TooltipSC.fmt(rate)), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.energyBank.details", 3, 9), TooltipSC.tr("sc.tooltip.energyBank.howto"));
            return;
        }
        if (block instanceof BlockEnergyBankPartSC) {
            String line;
            String howto = TooltipSC.tr("sc.tooltip.energyBank.howto");
            if (path.contains("cell4")) {
                line = TooltipSC.tr("sc.tooltip.energyBank.cell", TooltipSC.fmt(4_000_000_000L));
                howto = howto + "\n" + TooltipSC.tr("sc.tooltip.energyBank.emptySv");
            } else if (path.contains("cell16")) {
                line = TooltipSC.tr("sc.tooltip.energyBank.cell", TooltipSC.fmt(16_000_000_000L));
            } else {
                line = TooltipSC.tr("sc.tooltip.energyBank.casing");
            }
            TooltipSC.wrap(out, line, "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.energyBank.details", 3, 9), howto);
            return;
        }

        // 6. Energy Storages & Charge Pads
        if (block instanceof BlockChargePadSC cp) {
            appendEnergyStorage(stack, cp.getTier(), true, shift, ctrl, out);
            return;
        }
        if (block instanceof BlockEnergyStorageSC es) {
            appendEnergyStorage(stack, es.getTier(), false, shift, ctrl, out);
            return;
        }

        // 7. Transformers
        if (block instanceof BlockTransformerSC tr) {
            Tier high = tr.getHighTier();
            Tier low = tr.getLowTier();
            TooltipSC.add(out, TooltipSC.tr("sc.transformer.tooltip.faces", high.name(), high.getVoltage(), low.name(), low.getVoltage()));
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    "Преобразование " + high.name() + " (" + high.getVoltage() + " EU) <-> "
                            + low.name() + " (" + low.getVoltage() + " EU). Настройка каждой из 6 граней, "
                            + "ограничитель ампеража (1A-Макс) и автомат защиты от перенапряжения.",
                    "ПКМ по блоку открывает пульт управления с 3D-настройкой граней, осциллографом и автоматом защиты. "
                            + "Ключ поворачивает переднюю грань; редстоун (режим 4) переключает понижение/повышение.");
            return;
        }

        // 8. Energy Converter
        if (block instanceof BlockEnergyConverterSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.conv.tooltip.summary"), "\u00a77");
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.conv.tooltip.details", "4 FE", 5, "LV", 32),
                    TooltipSC.tr("sc.conv.tooltip.howto"));
            return;
        }

        // 9. Wireless Energy
        if (block instanceof BlockWirelessSC wl) {
            if (wl.getKind() == BlockEntityWirelessSC.WirelessKind.QUANTUM) {
                TooltipSC.wrap(out, TooltipSC.tr("sc.wl.tooltip.quantum", 32768, 256), "\u00a77");
                pickaxeOnly(out);
                TooltipSC.more(out, shift, ctrl,
                        "Мгновенная беспроводная передача энергии между любыми измерениями без потерь через пару спутанных кристаллов.",
                        TooltipSC.tr("sc.wl.tooltip.quantum2"));
            } else {
                Tier t = wl.getTier();
                TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.wl.tooltip.rate", t.getVoltage()));
                pickaxeOnly(out);
                String role = wl.getKind() == BlockEntityWirelessSC.WirelessKind.TRANSMITTER
                        ? "Передатчик беспроводной сети уровня " + t.name() + " (до " + t.getVoltage() + " EU/t)."
                        : "Приёмник беспроводной сети уровня " + t.name() + " (до " + t.getVoltage() + " EU/t).";
                TooltipSC.more(out, shift, ctrl, role, TooltipSC.tr("sc.wl.tooltip.card"));
            }
            return;
        }

        // 10. Cables, Pipes, Item Tubes, Conduit Bundle
        if (block instanceof BlockCableSC bc) {
            // Note: ItemConduitSC.appendHoverText already outputs Tier/Max/Loss lines
            CableType ct = bc.getCableType();
            String details = TooltipSC.trOr("sc.cable.tooltip." + ct.name().toLowerCase(Locale.ROOT),
                    TooltipSC.tr("sc.manual.energy.cableline", ct.tier.name(), ct.tier.getVoltage(), ct.maxThroughput(), ct.maxAmps, ct.lossPerBlock));
            String howto = "Подключает генераторы, накопители и машины. ПКМ по блоку трубного пучка добавляет кабель внутрь одного блока вместе с трубами.";
            TooltipSC.more(out, shift, ctrl, details, howto);
            return;
        }
        if (block instanceof BlockPipeSC bp) {
            // Note: ItemConduitSC.appendHoverText already outputs throughput & corrosion line
            PipeType pt = bp.getPipeType();
            String details = pt == PipeType.PTFE
                    ? TooltipSC.tr("sc.pipe.tooltip.ptfe") + " (" + pt.throughputMbPerTick + " мБ/т)."
                    : TooltipSC.tr("sc.pipe.tooltip.corrosive", 30) + " (" + pt.throughputMbPerTick + " мБ/т).";
            TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.pipe.tooltip.howto"));
            return;
        }
        if (block instanceof BlockItemTubeSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tube.tooltip"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tube.tooltip.details"), TooltipSC.tr("sc.tube.tooltip.howto"));
            return;
        }
        if (block instanceof BlockConduitBundleSC) {
            TooltipSC.wrap(out, "Объединяет энергокабель, жидкостную трубу и предметную трубку в одном блоке.", "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Внутри одного пучка одновременно работают до 3 каналов (энергия, жидкости/газы, предметы) с независимой настройкой сторон и фильтров.",
                    "ПКМ кабелем, трубой или трубкой по пучку - установить канал; ПКМ пустой рукой - открыть меню настройки каналов и граней.");
            return;
        }

        // 11. Tanks, Water Intake, Disposal Tank, Creative Fluid Generator
        if (block instanceof BlockTankSC tank) {
            if (!stack.has(SCDataComponents.SAVED_MACHINE.get())) {
                TooltipSC.add(out, TooltipSC.tr("sc.tank.tooltip.empty", tank.getTankTier().capacityMb()));
            }
            pickaxeOnly(out);
            String details = "Переносной бак объёмом " + TooltipSC.fmt(tank.getTankTier().capacityMb())
                    + " мБ для любых жидкостей и газов. При сносе киркой сохраняет содержимое внутри.";
            TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.tank.tooltip.howto"));
            return;
        }
        if (block instanceof BlockWaterIntakeSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.intake.tooltip", 1000));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.intake.tooltip.more", 2, 1000, 16000),
                    TooltipSC.tr("sc.intake.tooltip.howto", 2));
            return;
        }
        if (block instanceof BlockDisposalTankSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.disposal.tooltip"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.disposal.tooltip.more"), TooltipSC.tr("sc.disposal.tooltip.howto"));
            return;
        }
        if (block instanceof BlockCreativeFluidGeneratorSC) {
            TooltipSC.wrap(out, "Творческий бесконечный источник любых жидкостей и газов.", "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Мгновенно выдаёт выбранную жидкость или газ в соседние трубы, баки и порты с настраиваемой скоростью.",
                    "ПКМ - открыть меню выбора жидкости/газа; ПКМ ведром - быстро задать нужную жидкость.");
            return;
        }

        // 12. Reactor parts, Armor Station, Singular Station, Grav Stabiliser, Shower, Field, Replicator, Farms, Quarries
        if (block instanceof BlockReactorPartSC rp) {
            switch (rp.getPartKind()) {
                case TOKAMAK_COIL -> {
                    TooltipSC.wrap(out, TooltipSC.tr("sc.tokamakCoil.tooltip"), "\u00a77");
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl,
                            "Магнитная катушка удержания плазмы токамака. Через неё также можно подводить энергию розжига и забирать выход.",
                            TooltipSC.tr("sc.tokamakCoil.tooltip.howto"));
                }
                case GRAVITY_COIL -> {
                    TooltipSC.wrap(out, TooltipSC.tr("sc.gravityCoil.tooltip"), "\u00a77");
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.gravityCoil.tooltip.more"), TooltipSC.tr("sc.gravityCoil.tooltip.howto"));
                }
                case DATA_PORT -> {
                    TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.dataPort"), "\u00a77");
                    TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.dataPort.details"), TooltipSC.tr("sc.tooltip.dataPort.howto"));
                }
                case CAPSULE_PORT -> {
                    TooltipSC.wrap(out, "Порт подачи и выгрузки капсул массы Сингулярного реактора.", "\u00a77");
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl,
                            "Ставится в стену корпуса Сингулярного реактора 7x5x7 и позволяет автоматически подавать капсулы материи трубами и воронками.",
                            "Встройте в корпус Сингулярного реактора и подключите предметную трубку или воронку.");
                }
            }
            return;
        }
        if (block instanceof ArmorStationsAndBlocksSC.BlockArmorStationSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.armorStation.tooltip"));
            pickaxeOnly(out);
            String details = TooltipSC.tr("sc.armorStation.details", 20, 4)
                    + "\n" + TooltipSC.tr("sc.armorStation.tanks.tooltip", 16000, 16000)
                    + "\n" + TooltipSC.tr("sc.armorStation.modules.tooltip", 4, 4);
            TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.armorStation.howto"));
            return;
        }
        if (block instanceof ArmorStationsAndBlocksSC.BlockSingularStationSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.singStation.tooltip"));
            pickaxeOnly(out);
            String details = TooltipSC.tr("sc.singStation.details", 16000, 64000)
                    + "\n" + TooltipSC.tr("sc.singStation.details2", 25, 4, 8, 50);
            TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.singStation.howto"));
            return;
        }
        if (block instanceof ArmorStationsAndBlocksSC.BlockGravStabiliserSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.gravStabiliser.tooltip"));
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.gravStabiliser.details", 25, 4),
                    TooltipSC.tr("sc.gravStabiliser.howto", 6, 2));
            return;
        }
        if (block instanceof BlockShowerSC) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.shower.tooltip", 32, 20));
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    "Дезактивационная кабина быстро снимает накопленную радиационную дозу при подаче энергии и воды.",
                    TooltipSC.tr("sc.shower.hint"));
            return;
        }
        if (block instanceof BlockFieldGeneratorSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.field.tooltip.summary"), "\u00a77");
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.field.tooltip.details") + "\n" + TooltipSC.tr("sc.field.tooltip.details2"),
                    TooltipSC.tr("sc.field.tooltip.howto"));
            return;
        }
        if (block instanceof BlockReplicatorSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.replicator.tooltip.desc"), "\u00a77");
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.replicator.tooltip.tier"));
            pickaxeOnly(out);
            TooltipSC.more(out, shift, ctrl,
                    "Сканирует предметы в память (до " + BlockReplicatorSC.ReplicatorBlockEntity.MAX_PATTERNS + " шаблонов) и синтезирует их копии из жидкой Сингулярной материи и энергии XV (32768 EU/t).",
                    "Подведите энергию XV и жидкую Сингулярную материю, положите образец в слот сканирования и нажмите Сканировать. Чип памяти переносит шаблоны между репликаторами.");
            return;
        }
        if (block instanceof BlockFarmSC farm) {
            switch (farm.getFarmKind()) {
                case AUTOFARM -> {
                    TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.autofarm.tooltip"));
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl,
                            TooltipSC.tr("sc.autofarm.details", 9, 9, 120, 40, 100, 16000),
                            TooltipSC.tr("sc.autofarm.howto"));
                }
                case TREEFARM -> {
                    TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.treefarm.tooltip"));
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl,
                            TooltipSC.tr("sc.treefarm.details", 9, 9, 24, 150, 200, 80, 100),
                            TooltipSC.tr("sc.treefarm.howto"));
                }
                case LIVESTOCK -> {
                    TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.livestock.tooltip"));
                    pickaxeOnly(out);
                    TooltipSC.more(out, shift, ctrl,
                            TooltipSC.tr("sc.livestock.details", 9, 9, 2, 32, 100, 150, 200),
                            TooltipSC.tr("sc.livestock.howto"));
                }
            }
            return;
        }
        if (block instanceof BlockQuarrySC quarry) {
            if (quarry.isExo()) {
                TooltipSC.add(out, TooltipSC.tr("sc.quarry.tooltip.exo", TooltipSC.fmt(32000)));
                pickaxeOnly(out);
                TooltipSC.more(out, shift, ctrl,
                        TooltipSC.tr("sc.quarry.tooltip.exo2"),
                        TooltipSC.tr("sc.quarry.tooltip.exocraft"));
            } else {
                Tier t = quarry.getQuarryTier();
                int size = switch (t) {
                    case LV -> 16;
                    case MV -> 32;
                    case HV -> 64;
                    default -> 96;
                };
                int slots = switch (t) {
                    case LV -> 2;
                    case MV -> 3;
                    case HV -> 4;
                    default -> 6;
                };
                TooltipSC.add(out, TooltipSC.tr("sc.quarry.tooltip.size", size, size, t.name()));
                TooltipSC.add(out, TooltipSC.tr("sc.quarry.tooltip.slots", slots));
                pickaxeOnly(out);
                TooltipSC.more(out, shift, ctrl,
                        "Автоматический буровой карьер уровня " + t.name() + ". Копает выделенную область слой за слоем, поддерживает буровые головки, сканер и до " + slots + " модулей.",
                        TooltipSC.tr("sc.quarry.tooltip.hint"));
            }
            return;
        }

        // 13. Ores, Limestone, Lead, Hevea, Metal blocks
        if (block instanceof SubstrateBlocksAndItemsSC.BlockSubstrateOreSC subOre) {
            OreEntry ore = subOre.getOre();
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.substrateOre"));
            TooltipSC.add(out, "\u00a78" + TooltipSC.tr("sc.manual.ores.tool",
                    TooltipSC.tr("sc.manual.ores.tool." + ore.tool().name().toLowerCase(Locale.ROOT))));
            String where = TooltipSC.tr("sc.tooltip.substrateOre.details") + "\n"
                    + TooltipSC.tr("sc.manual.ores.where", ore.minY(), ore.maxY(), ore.veinSize(), ore.veinsPerChunk());
            TooltipSC.more(out, shift, ctrl, where, TooltipSC.tr("sc.ore.tooltip.howto"));
            return;
        }
        OreEntry overworldOre = findOverworldOre(block, path);
        if (overworldOre != null) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.manual.ores.tool",
                    TooltipSC.tr("sc.manual.ores.tool." + overworldOre.tool().name().toLowerCase(Locale.ROOT))));
            String details = TooltipSC.tr("sc.manual.ores.where",
                    overworldOre.minY(), overworldOre.maxY(), overworldOre.veinSize(), overworldOre.veinsPerChunk());
            TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.ore.tooltip.howto"));
            return;
        }
        if ("limestone".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.limestone.tooltip"));
            TooltipSC.add(out, "\u00a78" + TooltipSC.tr("sc.manual.ores.tool", TooltipSC.tr("sc.manual.ores.tool.stone")));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.manual.ores.where", 16, 64, 18, 6),
                    TooltipSC.tr("sc.ore.tooltip.howto"));
            return;
        }
        if ("lead_block".equals(path) || "lead_glass".equals(path)) {
            boolean glass = "lead_glass".equals(path);
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr(glass ? "sc.lead.tooltip.glass" : "sc.lead.tooltip.block", glass ? 25 : 5));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.lead.tooltip.more"),
                    "Используется для радиационной защиты и постройки корпусов реакторов (Токамак XV и Сингулярный реактор SV).");
            return;
        }
        if (block instanceof BlockHeveaLogSC || block instanceof BlockHeveaCutSC
                || block instanceof BlockHeveaLeavesSC || block instanceof BlockHeveaSaplingSC
                || block instanceof BlockLatexCupSC) {
            String k = switch (path) {
                case "hevea_log" -> "sc.hevea.log";
                case "hevea_cut" -> "sc.hevea.cut";
                case "hevea_leaves" -> "sc.hevea.leaves";
                case "hevea_sapling" -> "sc.hevea.sapling";
                default -> "sc.hevea.cup";
            };
            TooltipSC.wrap(out, TooltipSC.trOr(k + ".tooltip", "Блок гевеи для добычи натурального латекса."), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".more", "Гевея служит возобновляемым источником латекса и резины."),
                    TooltipSC.trOr(k + ".howto", "Сделайте надрез ножом для гевеи по стволу и повесьте чашку для сбора латекса."));
            return;
        }
        if (path.startsWith("block_") || path.endsWith("_block")) {
            for (var entry : SCContent1.METAL_BLOCKS.entrySet()) {
                if (entry.getValue().get() == block) {
                    TooltipSC.wrap(out, "Декоративный и складской блок из 9 слитков.", "\u00a77");
                    TooltipSC.more(out, shift, ctrl,
                            "Компактное хранение слитков (1 блок = 9 слитков). Можно разбирать обратно на верстаке.",
                            "Крафтится из 9 слитков на верстаке и разбирается обратно в 9 слитков.");
                    return;
                }
            }
        }

        // 14. Substrate / Ruin / Camp / Arena / Airfield / Settlement / Embassy / Relay blocks
        if (appendSubstrateBlock(path, shift, ctrl, out)) {
            return;
        }
        if ("light_sc".equals(path)) {
            TooltipSC.wrap(out, "Временный энергетический источник света.", "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Создаётся инструментами или бронёй SiliconAge для освещения тёмных участков.",
                    "Исчезает при разрушении или смене блока.");
        }
    }

    // ------------------------------------------------------------------ Items

    private static void appendItemTooltip(
            ItemStack stack, Item item, String path,
            boolean shift, boolean ctrl, @Nullable RecipeManager recipes,
            List<Component> out
    ) {
        // 1. Upgrades
        if (item instanceof ItemUpgradeSC up) {
            UpgradeType t = up.getUpgradeType();
            String name = t.name().toLowerCase(Locale.ROOT);
            String details = TooltipSC.trOr("sc.upgrade.tooltip." + name, "Модуль улучшения механизмов.");
            if (t.storageOnly()) {
                String shortLine = TooltipSC.trOr("sc.upgrade.tooltip.short." + name, null);
                if (shortLine != null) {
                    TooltipSC.wrap(out, shortLine, "\u00a77");
                }
                String howto = TooltipSC.trOr("sc.upgrade.tooltip.howto." + name, "")
                        + "\n" + TooltipSC.trOr("sc.upgrade.tooltip.slot.storage", "Вставляется в слоты модулей накопителя энергии.");
                TooltipSC.more(out, shift, ctrl, details, howto);
            } else {
                TooltipSC.more(out, shift, ctrl, details,
                        TooltipSC.tr("sc.upgrade.tooltip.slot.where", upgradeWhere(t)));
            }
            return;
        }

        // 2. Batteries (ItemBatterySC.appendHoverText already adds charge + mode)
        if (item instanceof ItemBatterySC bat) {
            ItemBatterySC.BatteryTier bt = bat.getBatteryTier();
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.battery.tier", bt.tier().name(), bt.rate()));
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.battery.chargesupto", bt.tier().name()));
            String details = TooltipSC.trOr("sc.battery.tooltip." + bt.name().toLowerCase(Locale.ROOT),
                    "Портативный аккумулятор уровня " + bt.tier().name() + ": ёмкость "
                            + TooltipSC.fmt(bt.capacity()) + " EU, отдача до " + TooltipSC.fmt(bt.rate()) + " EU/t.");
            TooltipSC.moreCtrl(out, shift, ctrl, details, TooltipSC.tr("sc.battery.hint"));
            return;
        }

        // 3. Wrenches
        if (item instanceof ItemWrenchSC w) {
            ItemWrenchSC.WrenchTier wt = w.getWrenchTier();
            if (wt != ItemWrenchSC.WrenchTier.BASIC) {
                TooltipSC.add(out, TooltipSC.tr("sc.wrench.charge", w.getEnergy(stack),
                        w.getMaxEnergy(stack), wt.chargeTier().name()));
            }
            String details = TooltipSC.tr("sc.tooltip.wrench.stats",
                    wt == ItemWrenchSC.WrenchTier.BASIC ? 0 : 100,
                    wt == ItemWrenchSC.WrenchTier.BASIC ? 0 : 200,
                    wt.chargeTier().name());
            String howto = TooltipSC.tr("sc.tooltip.wrench.howto." + wt.name().toLowerCase(Locale.ROOT))
                    + "\n" + TooltipSC.tr("sc.tooltip.wrench.netview");
            if (wt != ItemWrenchSC.WrenchTier.BASIC) {
                howto += "\n" + TooltipSC.tr("sc.tooltip.wrench.charging", wt.chargeTier().name());
                TooltipSC.moreCtrl(out, shift, ctrl, details, howto);
            } else {
                TooltipSC.more(out, shift, ctrl, details, howto);
            }
            return;
        }

        // 4. Energy Armor
        if (item instanceof EnergyArmorAndPasteSC.ItemEnergyArmorSC arm) {
            ArmorSuit suit = arm.getSuit();
            String tierColor = switch (suit) {
                case NANO -> "\u00a7b";
                case QUANTUM -> "\u00a7e";
                case EXO -> "\u00a7a";
                case SINGULAR -> "\u00a7d";
            };
            TooltipSC.add(out, tierColor + "Тир брони: T" + suit.maxChipTier() + " (" + suit.ruName()
                    + ", " + suit.chargeTier().name() + ") - чипы до T" + suit.maxChipTier());
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    arm.getEnergy(stack), arm.getMaxEnergy(stack)));
            int he = arm.getGasMb(stack, "liquid_helium");
            int heCap = arm.getGasCapacityMb(stack, "liquid_helium");
            TooltipSC.add(out, (he > 0 ? "\u00a7b" : "\u00a7c") + "Охлаждение He: " + he + " / " + heCap + " mB"
                    + (he <= 0 ? " (модули отключены)" : ""));
            int heatPct = arm.getHeatPercent(stack);
            boolean over = EnergyArmorAndPasteSC.ItemEnergyArmorSC.isOverheated(stack);
            if (over || heatPct > 0) {
                TooltipSC.add(out, (over || heatPct >= 80 ? "\u00a7c" : heatPct >= 50 ? "\u00a7e" : "\u00a7a")
                        + (over ? "ПЕРЕГРЕВ! " : "Нагрев: ") + heatPct + "% ("
                        + arm.getHeat(stack) + " / " + arm.getMaxHeat(stack) + ")");
            }
            var core = EnergyArmorAndPasteSC.ItemEnergyArmorSC.getCore(stack);
            if (core != null) {
                TooltipSC.add(out, "\u00a76Ядро: " + core.ruName() + " (+" + core.euPerTick() + " EU/t, "
                        + EnergyArmorAndPasteSC.ItemEnergyArmorSC.coreModeName(
                                EnergyArmorAndPasteSC.ItemEnergyArmorSC.getCoreMode(stack)) + ")");
            }
            var chips = EnergyArmorAndPasteSC.ItemEnergyArmorSC.getInstalledChips(stack);
            TooltipSC.add(out, "\u00a77Чипы: " + chips.size() + " / "
                    + EnergyArmorAndPasteSC.ItemEnergyArmorSC.getMaxChipSlots(stack));
            if (suit == ArmorSuit.SINGULAR) {
                TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.singular.level", arm.getSingularLevel(stack), 5)
                        + " | Схема: " + EnergyArmorAndPasteSC.ItemEnergyArmorSC.getScheme(stack).ruName());
            }
            if (arm.getEnergy(stack) <= 0L) {
                TooltipSC.add(out, "\u00a7eБез EU работает только физическая оболочка брони.");
            }
            StringBuilder details = new StringBuilder();
            details.append("Броня тира T").append(suit.maxChipTier()).append(" (").append(suit.chargeTier().name())
                    .append("): буфер ").append(TooltipSC.fmt(suit.maxCharge())).append(" EU, расход ")
                    .append(suit.euPerDamage()).append(" EU за удар. Обязательно охлаждение жидким гелием (He).");
            if (!chips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < chips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(chips.get(i).ruName());
                }
            }
            StringBuilder howto = new StringBuilder();
            howto.append(suit.requiresSingularStation()
                    ? "Обслуживание, заправка, ядра и чипы - на Сингулярной станции (SV)."
                    : "Обслуживание, заправка, ядра и чипы - на Станции обслуживания брони (MV).");
            howto.append(" Консоль брони: [K], Рывок: [R], Быстр. НВ/HUD: [V].");
            if (suit == ArmorSuit.EXO) {
                howto.append("\nКонверсия Экзо -> Сингулярная доступна на Сингулярной станции.");
            }
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto.toString());
            return;
        }

        // 5. Armor Chips
        if (item instanceof EnergyArmorAndPasteSC.ItemArmorChipSC chip) {
            var kind = chip.getKind();
            String tc = switch (kind.tier()) {
                case 1 -> "\u00a7b";
                case 2 -> "\u00a7e";
                case 3 -> "\u00a7a";
                default -> "\u00a7d";
            };
            TooltipSC.add(out, tc + "Тир чипа: T" + kind.tier() + " | Деталь: " + kind.slotBind().ruLabel()
                    + (kind.requiredGas() != null ? (" | Газ: " + kind.gasShortBadge()) : ""));
            TooltipSC.wrap(out, kind.ruSummary(), "\u00a77");
            String details = "Назначение: " + kind.slotBind().ruLabel()
                    + " | Требуется броня тира T" + kind.tier() + "+"
                    + (kind.requiredGas() != null ? (" | Открывает бак: " + kind.gasShortBadge()) : " | Без газа")
                    + (kind.euCost() > 0 ? (" | Расход: " + kind.euCost() + " EU") : " | Пассивный модуль");
            String howto = kind.tier() >= 3
                    ? "Устанавливается в Экзо и Сингулярную броню на Сингулярной станции обслуживания (SV). Переключение в консоли [K]."
                    : "Устанавливается в Станции обслуживания брони (MV) или Сингулярной станции (SV). Переключение в консоли [K].";
            TooltipSC.more(out, shift, ctrl, details, howto);
            return;
        }

        // 5b. Armor Energy Cores (Micro-Reactors)
        if (item instanceof EnergyArmorAndPasteSC.ItemArmorCoreSC coreItem) {
            var kind = coreItem.getKind();
            String tc = switch (kind.tier()) {
                case 1 -> "\u00a7b";
                case 2 -> "\u00a7e";
                case 3 -> "\u00a7a";
                default -> "\u00a7d";
            };
            TooltipSC.add(out, tc + "Тир ядра: T" + kind.tier() + " (" + kind.minSuit().ruName() + "+) | Только нагрудник");
            TooltipSC.wrap(out, "Микротермоядерный реактор нагрудника: +" + kind.euPerTick() + " EU/t на дейтерии (D2).", "\u00a76");
            String details = "Только для нагрудника (" + kind.minSuit().ruName() + "+). Заряжает все 4 элемента брони и инструмент в руке. "
                    + "Режимы: АВТО (<95%), ВКЛ, ВЫКЛ. Запускается даже с 0 EU при наличии He и D2.";
            String howto = kind.tier() >= 3
                    ? "Устанавливается на вкладке Сборка Сингулярной станции (SV). Заправляется дейтерием на вкладке Баки."
                    : "Устанавливается на вкладке Сборка Станции обслуживания брони (MV). Заправляется дейтерием на вкладке Баки.";
            TooltipSC.more(out, shift, ctrl, details, howto);
            return;
        }

        // 6. Nanite Paste
        if (item instanceof EnergyArmorAndPasteSC.ItemNanitePasteSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.nanitePaste"), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.nanitePaste.details",
                            Math.round(EnergyArmorAndPasteSC.PasteRepairRecipe.REPAIR_SHARE * 100.0F),
                            EnergyArmorAndPasteSC.PasteRepairRecipe.MAX_REPAIRS),
                    TooltipSC.tr("sc.tooltip.nanitePaste.howto"));
            return;
        }

        // 7. Blades, Weapons, Drills, Saws & Modular Tool Chips
        if (item instanceof ToolModulesSC.ItemToolChipSC tc) {
            var k = tc.getKind();
            String tCol = ToolModulesSC.getTierColorCode(k.tier());
            TooltipSC.add(out, tCol + "Тир чипа: T" + k.tier() + " | Назначение: " + k.category().ruLabel());
            TooltipSC.wrap(out, k.ruSummary(), "\u00a77");
            String details = "Категория: " + k.category().ruLabel()
                    + " | Требуется снаряжение тира T" + k.tier() + "+"
                    + (k.euCost() > 0 ? (" | Расход: " + k.euCost() + " EU") : " | Пассивный / режимный модуль");
            String howto = k.tier() >= 3
                    ? "Устанавливается на Сингулярной станции обслуживания (SV) в слоты Оружия/Щита/Бура/Пилы. Управление и бинд: [K]."
                    : "Устанавливается на Станции обслуживания (MV) или Сингулярной станции (SV). Управление и бинд: [K].";
            TooltipSC.more(out, shift, ctrl, details, howto);
            return;
        }
        if (item instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC gs) {
            BladeType bt = gs.getBladeType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            boolean on = PoweredCombatToolsSC.ItemBladeSC.isActive(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир двуручника: T" + tier
                    + " (" + bt.suit().ruName() + ", " + bt.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    gs.getEnergy(stack), gs.getMaxEnergy(stack)));
            String state = TooltipSC.tr(on ? "sc.tooltip.state.on" : "sc.tooltip.state.off");
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.blade.state", state,
                    on ? gs.baseOnDamage() : gs.baseOffDamage(), ToolModulesSC.getHeatPercent(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            String spd = String.format(Locale.ROOT, "%.2f", gs.attackSpeedPerSec());
            String rch = String.format(Locale.ROOT, "%.2f", gs.reachBonus());
            TooltipSC.add(out, "\u00a77Скорость: " + spd + " уд/с | Дальн.: +" + rch
                    + " бл. | Чипы: " + tChips.size() + " / " + ToolModulesSC.getMaxSlots(stack));
            StringBuilder details = new StringBuilder();
            details.append("Тяжёлый двуручный энергоклинок (Вариант B): ")
                    .append("урон ").append(gs.baseOffDamage()).append(" / ").append(gs.baseOnDamage())
                    .append(", расход ").append(gs.baseEuPerHit()).append(" EU/удар, ")
                    .append(gs.baseIdlePerSecond()).append(" EU/с (вкл). ")
                    .append("Мягкий двуручник: 100% урона со свободной левой рукой, -25% с предметом или щитом в левой руке.");
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Shift+ПКМ - вкл/выкл лезвия. ПКМ - активный приём двуручника (или зажим для Силовой стойки со свободной левой рукой). Совместим с универсальными чипами, чипами клинков и 8 уникальными чипами двуручника. Бинды: [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof PoweredCombatToolsSC.ItemBladeSC blade) {
            BladeType bt = blade.getBladeType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            boolean on = PoweredCombatToolsSC.ItemBladeSC.isActive(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир клинка: T" + tier
                    + " (" + bt.suit().ruName() + ", " + bt.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    blade.getEnergy(stack), blade.getMaxEnergy(stack)));
            String state = TooltipSC.tr(on ? "sc.tooltip.state.on" : "sc.tooltip.state.off");
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.blade.state", state, on ? bt.onDamage() : bt.offDamage(), ToolModulesSC.getHeatPercent(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            TooltipSC.add(out, "\u00a77Чипы: " + tChips.size() + " / " + ToolModulesSC.getMaxSlots(stack));
            StringBuilder details = new StringBuilder();
            details.append(TooltipSC.tr("sc.tooltip.blade.stats", bt.euPerHit(), bt.idlePerSecond(), bt.chargeTier().name()));
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Shift+ПКМ - вкл/выкл лезвия. Чипы (Размах, Волна, Выпад, Формы) ставятся в слот Меча Станции обслуживания; защита и парирование — на Энергощите в левой руке. Бинды: [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof EnergyShieldSC.ItemEnergyShieldSC sh) {
            var st = sh.getShieldType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир щита: T" + tier
                    + " (" + st.suit().ruName() + ", " + st.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    sh.getEnergy(stack), sh.getMaxEnergy(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            TooltipSC.add(out, "\u00a77Сектор блока: " + Math.round(st.blockArcDeg())
                    + "° | Чипы: " + tChips.size() + " / " + ToolModulesSC.getMaxSlots(stack));
            StringBuilder details = new StringBuilder();
            details.append("Энергощит тира T").append(tier).append(" (").append(st.chargeTier().name())
                    .append("): не ломается пока есть EU (").append(st.euPerDamage())
                    .append(" EU/урон, подпитка от нагрудника). При 0 EU остаётся слабый физический блок.");
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Держите в левой руке (offhand) и зажимайте ПКМ для блока. Чипы (Рикошет, Парирование x2, Рипост, Таран, ЭМИ-экран, Барьер 360) ставятся в слот Щита Станции обслуживания; консоль и бинды: [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof EnergyBowSC.ItemEnergyBowSC bow) {
            var bt = bow.getBowType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир лука: T" + tier
                    + " (" + bt.suit().ruName() + ", " + bt.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    bow.getEnergy(stack), bow.getMaxEnergy(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            String drawSec = String.format(Locale.ROOT, "%.2f", bow.effectiveDrawTicks(stack) / 20.0);
            TooltipSC.add(out, "\u00a77Урон: " + Math.round(bt.baseDamage())
                    + " | Натяг: " + drawSec + " с | Нагрев: " + ToolModulesSC.getHeatPercent(stack)
                    + "% | Чипы: " + tChips.size() + " / " + ToolModulesSC.getMaxSlots(stack));
            StringBuilder details = new StringBuilder();
            details.append("Энерголук тира T").append(tier).append(" (").append(bt.chargeTier().name())
                    .append("): стреляет чистыми энергострелами за EU (обычные стрелы не требуются). ")
                    .append("Базовый выстрел: ").append(bt.euPerShot()).append(" EU, скорость ")
                    .append(String.format(Locale.ROOT, "%.1f", bt.arrowVelocity()))
                    .append(", режим: ").append(EnergyBowSC.ItemEnergyBowSC.activeModeShortRu(stack))
                    .append(". Подпитывается от нагрудника при разряде.");
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Зажмите ПКМ для натяжения и отпустите для выстрела энергострелой. Чипы лука (Ускоренный натяг, Прицел, Баллистический вычислитель, Пробитие, Веерный залп, Шоковая дуга, Плазма, Самонаведение, Рельсотрон, Воронка, Перенос) ставятся в боевой слот Станции обслуживания; консоль и бинды: [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof PoweredCombatToolsSC.ItemWeaponSC weap) {
            WeaponType wt = weap.getWeaponType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            long energy = weap.getEnergy(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир оружия: T" + tier
                    + " (" + wt.tier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.weapon.charge", energy, weap.getMaxEnergy(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            TooltipSC.add(out, "\u00a77Чипы: " + tChips.size() + " / " + ToolModulesSC.getMaxSlots(stack));
            String reload = String.format(Locale.ROOT, "%.1f", wt.cooldownTicks() / 20.0);
            StringBuilder details = new StringBuilder();
            details.append(TooltipSC.tr("sc.tooltip.weapon.stats", wt.damagePerHit(), wt.shotsPerUse(), wt.range(), reload))
                    .append("\n").append(TooltipSC.tr("sc.tooltip.weapon.shots", wt.euPerShot(), energy / Math.max(1, wt.euPerShot()), wt.tier().name()));
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(),
                    "ПКМ - выстрел. Чипы (Перегрузка, Пробитие, Поджог) ставятся в слот Оружия Станции обслуживания; переключение в [K].");
            return;
        }
        if (item instanceof PoweredMiningToolsSC.ItemDrillSC drill) {
            DrillType dt = drill.getDrillType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир бура: T" + tier
                    + " (" + dt.suit().ruName() + ", " + dt.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    drill.getEnergy(stack), drill.getMaxEnergy(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            int sz = 2 * drill.getAreaRadius(stack) + 1;
            String schemeSuffix = dt == DrillType.SINGULAR
                    ? " | \u00a7dСхема: " + PoweredMiningToolsSC.getScheme(stack).ruName()
                    : "";
            TooltipSC.add(out, "\u00a77Режим: " + sz + "x" + sz + " | Чипы: " + tChips.size()
                    + " / " + ToolModulesSC.getMaxSlots(stack) + schemeSuffix);
            StringBuilder details = new StringBuilder();
            details.append(TooltipSC.tr("sc.tooltip.drill.stats", dt.euPerBlock(), 4));
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Базовая добыча 1x1 работает сразу. Чипы (3x3, 5x5, Шёлк, Удача, Жила, Автоплавка, Лазер) ставятся в слот Бура Станции обслуживания; управление и бинды в [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof PoweredMiningToolsSC.ItemSawSC saw) {
            SawType st = saw.getSawType();
            int tier = ToolModulesSC.getEquipmentTier(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир пилы: T" + tier
                    + " (" + st.suit().ruName() + ", " + st.chargeTier().name() + ") - чипы до T" + tier);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.armor.charge",
                    saw.getEnergy(stack), saw.getMaxEnergy(stack)));
            var tChips = ToolModulesSC.getInstalledChips(stack);
            String modePrefix = ToolModulesSC.hasChip(stack, com.sc.equipment.ToolChipKind.SAW_FELL)
                    ? "Режим: " + (saw.isTreeMode(stack) ? "Валка" : "1 блок") + " | "
                    : "";
            String schemeSuffix = st == SawType.SINGULAR
                    ? " | \u00a7dСхема: " + PoweredMiningToolsSC.getScheme(stack).ruName()
                    : "";
            TooltipSC.add(out, "\u00a77" + modePrefix + "Чипы: " + tChips.size()
                    + " / " + ToolModulesSC.getMaxSlots(stack) + schemeSuffix);
            StringBuilder details = new StringBuilder();
            details.append(TooltipSC.trOr("sc.tooltip.saw.stats",
                    "Расход: %d EU/блок, уровень топора %d, удар %d сердец.",
                    st.euPerBlock(), 4, Math.max(1, Math.round(st.attackDamage() / 2.0f))));
            if (!tChips.isEmpty()) {
                details.append("\nУстановлено: ");
                for (int i = 0; i < tChips.size(); i++) {
                    if (i > 0) details.append(", ");
                    details.append(tChips.get(i).ruName());
                }
            }
            String howto = "Базовая рубка работает сразу. Чипы (Валка дерева, Ножницы, Роща, Уголь, Лазер) ставятся в слот Пилы Станции обслуживания; управление и бинды в [K].";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }

        // 8. EMP Gun & Modules
        if (item instanceof EmpEquipmentSC.ItemEmpGunSC gun) {
            int tier = ToolModulesSC.getEquipmentTier(stack);
            TooltipSC.add(out, ToolModulesSC.getTierColorCode(tier) + "Тир ПЭ-1: T" + tier
                    + " (" + gun.getTier(stack).name() + ") | Режим: " + gun.getMode(stack).ruName);
            TooltipSC.add(out, TooltipSC.tr("sc.tooltip.weapon.charge",
                    gun.getEnergy(stack), gun.getMaxEnergy(stack)));
            TooltipSC.add(out, "\u00a77Модули: " + ToolModulesSC.getUsedSlots(stack) + " / " + ToolModulesSC.getMaxSlots(stack));
            StringBuilder details = new StringBuilder();
            details.append("Базовый режим ТОЧЕЧНЫЙ (POINT) работает сразу. Режимы ИМПУЛЬС и СИФОН открываются чипами; модули ПЭ-1 усиливают ёмкость, дальность и охват.");
            var tChips = ToolModulesSC.getInstalledChips(stack);
            var eMods = gun.getInstalledModules(stack);
            if (!tChips.isEmpty() || !eMods.isEmpty()) {
                details.append("\nУстановлено: ");
                boolean first = true;
                for (var c : tChips) { if (!first) details.append(", "); details.append(c.ruName()); first = false; }
                for (var m : eMods) { if (!first) details.append(", "); details.append(ToolModulesSC.empModuleRuName(m)); first = false; }
            }
            String howto = (gun.isModernised() ? "Сингулярная станция (SV)" : "Станция обслуживания (MV)")
                    + ": слот Меча/Оружия — установка и снятие чипов режимов и модулей ЭМИ. Shift+ПКМ — смена режима, [K] — консоль.";
            TooltipSC.moreCtrl(out, shift, ctrl, details.toString(), howto);
            return;
        }
        if (item instanceof EmpEquipmentSC.ItemEmpModuleSC mod) {
            var kind = mod.getKind();
            TooltipSC.add(out, "\u00a7eМодуль подавителя ПЭ-1 / ПЭ-1М");
            TooltipSC.wrap(out, ToolModulesSC.empModuleRuDesc(kind), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    ToolModulesSC.empModuleRuName(kind) + ": " + ToolModulesSC.empModuleRuDesc(kind),
                    "Устанавливается и снимается на Станции обслуживания (слот Меча/Оружия) или через Shift+ПКМ из второй руки.");
            return;
        }

        // 9. Bridge items
        if (item instanceof BridgeItemsAndMenuSC.ItemCoordinatorSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.coordinator"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.coordinator.details"), TooltipSC.tr("sc.tooltip.coordinator.howto"));
            return;
        }
        if (item instanceof BridgeItemsAndMenuSC.ItemBridgeRemoteSC rem) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.bridgeRemote"), "\u00a77");
            TooltipSC.add(out, "\u00a7b" + TooltipSC.tr("sc.tooltip.remote.charge",
                    TooltipSC.shortEu(rem.getCharge(stack)), TooltipSC.shortEu(rem.getMaxEnergy(stack)), rem.getTier(stack).name()));
            TooltipSC.moreCtrl(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.bridgeRemote.details", TooltipSC.shortEu(100_000L)),
                    TooltipSC.tr("sc.tooltip.bridgeRemote.howto"));
            return;
        }
        if (item instanceof BridgeItemsAndMenuSC.ItemBridgeLinkModuleSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.bridgeLinkModule"), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.bridgeLinkModule.details", 8, 25),
                    TooltipSC.tr("sc.tooltip.bridgeLinkModule.howto"));
            return;
        }
        if (item instanceof BridgeItemsAndMenuSC.ItemReturnCapsuleSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.returnCapsule"), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.returnCapsule.details", 5),
                    TooltipSC.tr("sc.tooltip.returnCapsule.howto"));
            return;
        }

        // 10. Radiation & Singular Cell & Replicator Chip & Quarry items
        if (item instanceof RadiationItemsSC.LeadArmorItem) {
            TooltipSC.add(out, "\u00a7a" + TooltipSC.tr("sc.leadsuit.tooltip.prot", 22));
            TooltipSC.add(out, "\u00a7c" + TooltipSC.tr("sc.leadsuit.tooltip.weight", 7));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.leadsuit.tooltip.full", 88),
                    "Наденьте все 4 части свинцового костюма при работе рядом с радиоактивными рудами, отходами и реакторами.");
            return;
        }
        if (item instanceof RadiationItemsSC.DosimeterItem) {
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.dosimeter.tooltip.1"), TooltipSC.tr("sc.dosimeter.tooltip.2"));
            return;
        }
        if (item instanceof RadiationItemsSC.RadioprotectorItem) {
            TooltipSC.add(out, "\u00a7a" + TooltipSC.tr("sc.radioprotector.tooltip", 30));
            TooltipSC.more(out, shift, ctrl,
                    "Мгновенно снижает накопленную дозу радиации на 30 ед. при употреблении.",
                    "Удерживайте ПКМ, чтобы принять препарат. Если дозы нет, предмет не тратится.");
            return;
        }
        if (item instanceof ItemSingularCellSC) {
            // ItemSingularCellSC.appendHoverText already shows current mB/capacity
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.cell.sm.details", ItemSingularCellSC.CAPACITY),
                    TooltipSC.tr("sc.cell.sm.howto"));
            return;
        }
        if (item instanceof ItemReplicatorChipSC) {
            // ItemReplicatorChipSC.appendHoverText already shows patterns count
            TooltipSC.more(out, shift, ctrl,
                    "Хранит до " + ItemReplicatorChipSC.MAX_PATTERNS + " отсканированных шаблонов репликации.",
                    "Положите чип в слот памяти Репликатора и нажмите кнопку Чип для двусторонней синхронизации шаблонов.");
            return;
        }
        if (item instanceof QuarryItemsSC.ItemQuarryModuleSC qm) {
            QuarryModuleKind k = qm.getKind();
            String slug = k.slug();
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr("sc.quarrymodule.tooltip." + slug, "Модуль карьера."),
                    TooltipSC.tr("sc.quarrymodule.tooltip.slot", 1));
            return;
        }
        if (item instanceof QuarryItemsSC.ItemDrillHeadSC) {
            TooltipSC.wrap(out, "Буровая головка для автоматического карьера.", "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Определяет максимальный уровень добываемых блоков и скорость бурения. Изнашивается во время копки.",
                    "Вставьте в слот буровой головки в интерфейсе карьера.");
            return;
        }
        if (item instanceof QuarryItemsSC.ItemAreaCardSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Запоминает прямоугольную область для бурения карьером (включая измерение и высоту).",
                    TooltipSC.tr("sc.areacard.hint"));
            return;
        }
        if (item instanceof QuarryItemsSC.ItemOreScannerSC) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.item.oreScanner.tooltip"), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Сканирует рудные жилы в области работы карьера и отображает карту залежей.",
                    "Вставьте в слот сканера карьера или используйте ПКМ для разведки под собой.");
            return;
        }
        if (item instanceof QuarryItemsSC.ItemOreLensSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Фокусирует Экзо-буровую установку на добыче конкретной выбранной руды.",
                    TooltipSC.tr("sc.orelens.tooltip", 5));
            return;
        }
        if (item instanceof BlockFieldGeneratorSC.ItemFieldLinkModule) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.fieldlink.tooltip.short"));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.fieldlink.tooltip.details", 64, 16),
                    TooltipSC.tr("sc.fieldlink.tooltip.howto"));
            return;
        }

        // 11. Logistics & Converter items that already have basic appendHoverText lines
        if (item instanceof ItemConverterModuleSC cm) {
            String key = cm.getKind().shortKey();
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr("sc.conv.module.details." + key, "Модуль энергопреобразователя."),
                    TooltipSC.tr("sc.conv.module.howto"));
            return;
        }
        if (item instanceof ItemEntangledCrystalSC ec) {
            String howto = ec.isHalf()
                    ? TooltipSC.tr("sc.crystal.tooltip.half")
                    : TooltipSC.tr("sc.crystal.tooltip.whole") + " " + TooltipSC.tr("sc.crystal.tooltip.whole2");
            TooltipSC.more(out, shift, ctrl,
                    "Связанная квантовая пара для межпространственного квантового транслятора энергии.",
                    howto);
            return;
        }
        if (item instanceof ItemLinkCardSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Привязывает беспроводные приёмники энергии к выбранному передатчику.",
                    TooltipSC.tr("sc.linkcard.tooltip.empty"));
            return;
        }
        if (item instanceof ItemItemFilterSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Фильтрует предметы в предметных трубках и трубных пучках (белый или чёрный список).",
                    TooltipSC.tr("sc.filter.howto"));
            return;
        }
        if (item instanceof ItemFluidFilterSC) {
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.fluidfilter.details"),
                    TooltipSC.tr("sc.fluidfilter.howto"));
            return;
        }
        if (item instanceof ItemTubeSpeedSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Ускоряет перемещение предметов по предметным трубкам и пучкам.",
                    TooltipSC.tr("sc.tubespeed.tooltip"));
            return;
        }
        if (item instanceof ItemHeveaTapSC) {
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.hevea.tap.more", 64),
                    TooltipSC.tr("sc.hevea.tap.howto"));
            return;
        }

        // 12. Tools (photomask, diamond wire/blade, molds, EUV mask)
        if (item instanceof ItemToolSC tool) {
            SCToolType tt = tool.getToolType();
            String key = "sc.tool.tooltip." + tt.id();
            String desc = TooltipSC.trOr(key, null);
            if (desc != null) {
                TooltipSC.wrap(out, desc, "\u00a77");
            }
            String made = madeInText(stack, recipes);
            TooltipSC.moreMadeIn(out, shift, ctrl,
                    "Многоразовый технологический инструмент для производственных линий и заводов.",
                    made != null ? made : "Крафтится на верстаке или в станках и вставляется в слот оснастки машины.");
            return;
        }

        // 13. Fluid Buckets
        if (item instanceof ItemFluidBucketSC bucket) {
            SCFluidId fid = bucket.getFluidId();
            boolean gas = fid.isGaseous();
            boolean corrosive = fid.isCorrosive() || CorrosiveFluids.isCorrosive(bucket.getFluid());
            StringBuilder details = new StringBuilder();
            details.append(gas ? "Ёмкость с газом (1000 мБ)." : "Ведро с жидкостью (1000 мБ).");
            if (corrosive) {
                details.append(" Агрессивная среда - требует химостойкие PTFE-трубы!");
            }
            TooltipSC.more(out, shift, ctrl, details.toString(), TooltipSC.tr("sc.bucket.tooltip"));
            return;
        }

        // 14. Manual (Handbook)
        if (item instanceof HandbookAndCommandsSC.ItemManualSC) {
            TooltipSC.more(out, shift, ctrl,
                    "Полное иллюстрированное руководство по всем машинам, заводам, реакторам, мостам и цепочкам SiliconAge.",
                    "ПКМ с книгой в руке или клавиша G открывают справочник из любого места.");
            return;
        }

        // 15. Combat Loot, Trophies, Spawn Eggs, Relics, Breach Protocols, Finale items
        if (item instanceof SettlementEconomyAndSquadsSC.ItemCombatLootSC loot) {
            String camel = loot.getKind().legacyCamelKey();
            String k = "sc.tooltip.loot." + camel;
            String howto = switch (camel) {
                case "shellFirmware" -> TooltipSC.trOr(k + ".howto", "Используется в переработке.", 2, 25);
                case "exoScrap", "nanoScrap", "quantumScrap", "shieldCore" -> TooltipSC.trOr(k + ".howto", "Используется в переработке.", 2);
                default -> TooltipSC.trOr(k + ".howto", "Используется в контрактах поселений и крафте.", 10, 5);
            };
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Боевой трофей Подложки."),
                    howto);
            return;
        }
        if (item instanceof SettlementEconomyAndSquadsSC.ItemTrophySC) {
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.trophy.details"),
                    TooltipSC.tr("sc.tooltip.trophy.salvage"));
            return;
        }
        if (item instanceof SpawnEggItem) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.spawnEgg"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.spawnEgg.details"), TooltipSC.tr("sc.tooltip.spawnEgg.howto"));
            return;
        }
        if (appendSubstrateItem(path, shift, ctrl, out)) {
            return;
        }

        // 16. Silicon items, Simple Components, Material items (crushed / purified / dust / dust_tiny / ingot)
        if (appendMaterialOrComponent(stack, path, shift, ctrl, recipes, out)) {
            return;
        }
    }

    // ------------------------------------------------------------------ Helpers

    private static void appendMachine(ItemStack stack, MachineType type, boolean shift, boolean ctrl, List<Component> out) {
        TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.machine.tooltip.info",
                type.tier().name(), type.tier().getVoltage(), type.euPerTick()));
        appendSavedMachineData(stack, out);
        pickaxeOnly(out);
        String details = TooltipSC.trOr("sc.manual.machine." + type.id(),
                "Электрическая машина уровня " + type.tier().name() + ".");
        TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.machine.tooltip.howto"));
    }

    private static void appendGenerator(ItemStack stack, GeneratorType type, boolean shift, boolean ctrl, List<Component> out) {
        int max = type == GeneratorType.SINGULAR_REACTOR ? 131072
                : type == GeneratorType.WIND_TURBINE ? Tier.MV.getVoltage()
                : type.euPerTick();
        String tierStr = type == GeneratorType.TOKAMAK_XV ? type.tier().name() + " / " + Tier.SV.name() : type.tier().name();
        TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.generator.tooltip.info", tierStr, max));
        appendSavedMachineData(stack, out);
        pickaxeOnly(out);
        String details = TooltipSC.trOr("sc.manual.generator." + type.id(),
                "Генератор уровня " + tierStr + ", выработка до " + TooltipSC.fmt(max) + " EU/t.");
        TooltipSC.more(out, shift, ctrl, details, TooltipSC.tr("sc.generator.tooltip.howto"));
    }

    private static void appendSavedMachineData(ItemStack stack, List<Component> out) {
        if (!stack.has(SCDataComponents.SAVED_MACHINE.get())) {
            return;
        }
        SCDataComponents.SavedMachineData data = stack.get(SCDataComponents.SAVED_MACHINE.get());
        if (data == null) {
            return;
        }
        if (data.energy() > 0L) {
            TooltipSC.add(out, TooltipSC.tr("sc.machine.tooltip.energy", TooltipSC.fmt(data.energy())));
        }
    }

    private static void appendFactory(PlantKind plant, PlantPartKind part, boolean shift, boolean ctrl, List<Component> out) {
        String key = switch (plant) {
            case ORES -> "factory";
            case ORES_ADV -> "factoryAdv";
            case CHEMISTRY -> "factoryChem";
            case CHEMISTRY_ADV -> "factoryChemAdv";
            case ELECTRONICS -> "factoryElec";
            case ELECTRONICS_ADV -> "factoryElecAdv";
        };
        String partKey = switch (part) {
            case CASING -> "casing";
            case VENT -> "vent";
            case SOCKET -> "socket";
            case CONTROLLER -> "controller";
            case ITEM_HATCH -> "itemHatch";
            case FLUID_HATCH -> "fluidHatch";
            case RADIATOR -> "radiator";
        };
        String tip = "sc.tooltip." + key + ".";
        String base = TooltipSC.trOr(tip + partKey, "Блок мультиблочного завода.");
        TooltipSC.wrap(out, base, "\u00a77");
        int bonus = plant == PlantKind.ORES_ADV ? 35 : 20;
        String details = TooltipSC.trOr(tip + "details",
                "Мультиблочный завод " + plant.footprintSide() + "x" + plant.minHeight() + "x" + plant.footprintSide() + ".", bonus);
        String howto = TooltipSC.trOr(tip + "howto",
                "Соберите каркас из корпусов, вставьте контроллер, розетку энергии и люки, а внутрь поставьте машины.");
        TooltipSC.more(out, shift, ctrl, details, howto);
    }

    private static void appendBridgePart(String camelName, boolean shift, boolean ctrl, List<Component> out) {
        TooltipSC.wrap(out, TooltipSC.trOr("sc.bridge." + camelName + ".tooltip", "Блок Звёздного моста."), "\u00a77");
        pickaxeOnly(out);
        String moreKey = "sc.bridge." + camelName + ".more";
        String more = switch (camelName) {
            case "capacitor" -> TooltipSC.tr(moreKey, TooltipSC.shortEu(50_000_000L));
            case "gasPort" -> TooltipSC.tr(moreKey, 25);
            case "receiverBeacon" -> TooltipSC.tr(moreKey, 64, 50);
            case "ringCooler" -> TooltipSC.tr(moreKey, 60, 15, 25);
            default -> TooltipSC.trOr(moreKey, "Часть конструкции Звёздного моста.");
        };
        String howto = TooltipSC.trOr("sc.bridge." + camelName + ".howto",
                "Встраивается в кольцо или обвязку Звёздного моста.");
        TooltipSC.more(out, shift, ctrl, more, howto);
    }

    private static String bridgeCamel(BridgeBlocksAndEntitiesSC.BridgePartKind kind) {
        return switch (kind) {
            case ENERGY_PORT -> "energyPort";
            case GAS_PORT -> "gasPort";
            case CAPACITOR -> "capacitor";
            case FOCUSER -> "focuser";
            case COOLER -> "ringCooler";
            case MASS_COMPENSATOR -> "massCompensator";
            case NAV_COMPUTER -> "navComputer";
            case PORTAL_SHIELD -> "portalShield";
            case DIM_ANCHOR -> "dimAnchor";
            case RECEIVER_BEACON -> "receiverBeacon";
        };
    }

    private static void appendEnergyStorage(ItemStack stack, Tier tier, boolean pad, boolean shift, boolean ctrl, List<Component> out) {
        long cap = storageBaseCapacity(tier);
        long stored = 0L;
        var saved = stack.get(SCDataComponents.SAVED_MACHINE.get());
        if (saved != null) {
            stored = Math.max(0L, saved.energy());
            int storageUpgrades = 0;
            for (ItemStack upg : saved.upgrades().nonEmptyItems()) {
                if (com.sc.item.ItemUpgradeSC.typeOf(upg) == UpgradeType.ENERGY_STORAGE) {
                    storageUpgrades += upg.getCount();
                }
            }
            if (storageUpgrades > 0) {
                cap += UpgradeType.storageBonus(storageUpgrades);
            }
            if (stored > cap) cap = stored;
        }
        TooltipSC.add(out, TooltipSC.tr("sc.storage.tooltip.charge", TooltipSC.fmt(stored), TooltipSC.fmt(cap)));
        pickaxeOnly(out);
        StringBuilder details = new StringBuilder();
        details.append(TooltipSC.tr("sc.storage.tooltip.in", tier.getVoltage(), tier.name()));
        details.append("\n").append(TooltipSC.tr("sc.storage.tooltip.out", tier.getVoltage()));
        if (pad) {
            details.append("\n").append(TooltipSC.tr("sc.pad.tooltip", tier.name(), tier.getVoltage()));
        }
        String howto = pad
                ? "Встаньте сверху для зарядки брони, инструментов и батарей. Грань с точкой - выход энергии; ключом можно повернуть выход."
                : "Подведите энергию к любой грани кроме выходной (с точкой). Ключ поворачивает выход; в GUI доступны слоты зарядки и модулей.";
        TooltipSC.more(out, shift, ctrl, details.toString(), howto);
    }

    private static long storageBaseCapacity(Tier tier) {
        return switch (tier) {
            case LV -> 40_000L;
            case MV -> 400_000L;
            case HV -> 4_000_000L;
            case EV -> 40_000_000L;
            case IV -> 100_000_000L;
            case QV -> 400_000_000L;
            case XV -> 2_000_000_000L;
            case SV -> 4_000_000_000L;
        };
    }

    private static String upgradeWhere(UpgradeType t) {
        if (t.treeFarmOnly()) {
            return TooltipSC.trOr("block.siliconage.treefarm", "Лесопилка");
        }
        if (t.plantationOnly()) {
            return TooltipSC.trOr("block.siliconage.plantation", "Плантация");
        }
        List<String> parts = new ArrayList<>();
        if (t.forStandardMachines()) {
            parts.add(TooltipSC.trOr("sc.book.modules.w.machines", "машины"));
            parts.add(TooltipSC.trOr("sc.book.modules.w.factory", "заводы"));
        }
        if (t.forGenerators()) {
            parts.add(TooltipSC.trOr("sc.book.modules.w.generators", "генераторы"));
        }
        if (t.storageOnly() || t == UpgradeType.ENERGY_STORAGE || t == UpgradeType.TRANSFORMER) {
            parts.add(TooltipSC.trOr("sc.book.modules.w.storages", "накопители"));
        }
        if (t.fieldOnly()) {
            parts.add(TooltipSC.trOr("sc.book.modules.w.field", "генератор поля"));
        }
        if (parts.isEmpty()) {
            parts.add(TooltipSC.trOr("sc.book.modules.w.machines", "машины"));
        }
        return String.join(", ", parts);
    }

    private static @Nullable OreEntry findOverworldOre(Block block, String path) {
        if ("chalcopyrite_ore".equals(path) || "deepslate_chalcopyrite_ore".equals(path)) {
            return OreEntry.CHALCOPYRITE;
        }
        for (var e : SCContent1.STONE_ORES.entrySet()) {
            if (e.getValue().get() == block) {
                return e.getKey();
            }
        }
        for (var e : SCContent1.DEEPSLATE_ORES.entrySet()) {
            if (e.getValue().get() == block) {
                return e.getKey();
            }
        }
        return null;
    }

    private static boolean appendSubstrateBlock(String path, boolean shift, boolean ctrl, List<Component> out) {
        if ("crystal_druse".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.crystalDruse"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.crystalDruse.details"), TooltipSC.tr("sc.tooltip.crystalDruse.howto"));
            return true;
        }
        if ("settlement_core".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.settlementCore"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.settlementCore.details"), TooltipSC.tr("sc.tooltip.settlementCore.howto"));
            return true;
        }
        if ("settlement_glass".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.settlementDecor"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.settlementDecor.details"), TooltipSC.tr("sc.tooltip.settlementDecor.howto"));
            return true;
        }
        if ("dock_plate".equals(path) || "dock_beacon".equals(path)) {
            String k = "dock_plate".equals(path) ? "sc.tooltip.dock.plate" : "sc.tooltip.dock.beacon";
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr(k));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr(k + ".details"), TooltipSC.tr(k + ".howto"));
            return true;
        }
        if ("embassy_ring".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.embassyRing"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.embassyRing.details"), TooltipSC.tr("sc.tooltip.embassyRing.howto"));
            return true;
        }
        if ("relay".equals(path) || "relay_relay".equals(path) || "relay_mast".equals(path)) {
            boolean mast = "relay_mast".equals(path);
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.relay." + (mast ? "mast" : "relay")), "\u00a77");
            String details = mast
                    ? TooltipSC.tr("sc.tooltip.relay.mast.details")
                    : TooltipSC.tr("sc.tooltip.relay.relay.details", 5, 3);
            String howto = mast
                    ? TooltipSC.tr("sc.tooltip.relay.mast.howto")
                    : TooltipSC.tr("sc.tooltip.relay.relay.howto", "Друг", 1, 1, 2);
            TooltipSC.more(out, shift, ctrl, details, howto);
            return true;
        }
        if (path.startsWith("substrate_rock_")) {
            String k = "sc.tooltip.substrateRock." + snakeToCamel(path.substring("substrate_rock_".length()));
            TooltipSC.add(out, "\u00a77" + TooltipSC.trOr(k, "Порода Подложки."));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Генерируется в измерении Подложка."),
                    TooltipSC.trOr(k + ".howto", "Добывается киркой.", 1, 3));
            return true;
        }
        if (path.startsWith("wild_")) {
            String camel = snakeToCamel(path.substring("wild_".length()));
            String k = "sc.tooltip.wild." + camel;
            TooltipSC.add(out, "\u00a77" + TooltipSC.trOr(k, "Объект дикой Подложки."));
            String howto = switch (camel) {
                case "arcCrack" -> TooltipSC.trOr(k + ".howto", "Источник энергии Подложки.", 128, 6, 0, 5, 3);
                case "crackedRtg" -> TooltipSC.trOr(k + ".howto", "Источник радиации Подложки.", "50%", 8);
                case "diodeMoss" -> TooltipSC.trOr(k + ".howto", "Светящийся мох Подложки.", 5);
                case "fumarole" -> TooltipSC.trOr(k + ".howto", "Источник жидкого гелия Подложки.", 20, 50);
                case "ionGeyser" -> TooltipSC.trOr(k + ".howto", "Ионный гейзер Подложки.", 15, 25, 8, 4, 10);
                case "pillarCore" -> TooltipSC.trOr(k + ".howto", "Ядро столба Подложки.", 15);
                default -> TooltipSC.trOr(k + ".howto", "Исследуйте Подложку в защитной броне.");
            };
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Встречается в диких зонах Подложки."),
                    howto);
            return true;
        }
        if (path.startsWith("ruin_")) {
            String suffix = path.substring("ruin_".length());
            String k = "sc.tooltip.ruin." + snakeToCamel(suffix);
            TooltipSC.add(out, "\u00a77" + TooltipSC.trOr(k, "Блок древних руин Подложки."));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Находится в руинах Подложки."),
                    TooltipSC.trOr(k + ".howto", "Разбирается на ресурсы.", 25, 15));
            return true;
        }
        if (path.startsWith("camp_")) {
            String suffix = path.substring("camp_".length());
            String k = "sc.tooltip.camp." + snakeToCamel(suffix);
            TooltipSC.add(out, "\u00a77" + TooltipSC.trOr(k, "Оборудование лагеря мародёров."));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Встречается в лагерях Подложки.", 32, 128),
                    TooltipSC.trOr(k + ".howto", "Можно захватить или взломать.", 32, 128));
            return true;
        }
        if (path.startsWith("arena_")) {
            String suffix = path.substring("arena_".length());
            String k = "sc.tooltip.arena." + snakeToCamel(suffix);
            TooltipSC.wrap(out, TooltipSC.trOr(k, "Блок арены Пробоя."), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Конструкция Эпицентра Пробоя."),
                    TooltipSC.trOr(k + ".howto", "Встречается только в Эпицентре Пробоя."));
            return true;
        }
        if (path.startsWith("airfield_")) {
            String suffix = path.substring("airfield_".length());
            String k = "sc.tooltip.embassyAirfield." + snakeToCamel(suffix);
            TooltipSC.add(out, "\u00a77" + TooltipSC.trOr(k, "Покрытие ВПП посольства."));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.embassyAirfield.details"),
                    TooltipSC.tr("sc.tooltip.airfield.howto"));
            return true;
        }
        return false;
    }

    private static boolean appendSubstrateItem(String path, boolean shift, boolean ctrl, List<Component> out) {
        if ("matter_capsule".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.matterCapsule"));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.matterCapsule.details", 1000),
                    TooltipSC.tr("sc.tooltip.matterCapsule.howto"));
            return true;
        }
        if ("singular_crumb".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.singcrumb"));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.singcrumb.details", 500, 3, 2),
                    TooltipSC.tr("sc.tooltip.singcrumb.howto", 10));
            return true;
        }
        if ("singular_clot".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.singclot"));
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.singclot.details", 1000),
                    TooltipSC.tr("sc.tooltip.singclot.howto"));
            return true;
        }
        if ("ruin_finder".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.ruinFinder"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.ruinFinder.details"), TooltipSC.tr("sc.tooltip.ruinFinder.howto", 16));
            return true;
        }
        if ("credit_chip".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.creditChip"), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.creditChip.details", 50),
                    TooltipSC.tr("sc.tooltip.creditChip.howto", 100));
            return true;
        }
        if ("settlement_map".equals(path)) {
            TooltipSC.add(out, "\u00a77" + TooltipSC.tr("sc.tooltip.settlementMap"));
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.settlementMap.details", 8), TooltipSC.tr("sc.tooltip.settlementMap.howto"));
            return true;
        }
        if ("arena_coordinator".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.arenaCoordinator"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.arenaCoordinator.details"), TooltipSC.tr("sc.tooltip.arenaCoordinator.howto"));
            return true;
        }
        if ("journal_sc".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.journal"), "\u00a77\u00a7o");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.journal.details"), TooltipSC.tr("sc.tooltip.journal.howto"));
            return true;
        }
        if ("paint_scheme_lithographer".equals(path) || "paint_scheme_tuner".equals(path)) {
            String k = "paint_scheme_lithographer".equals(path) ? "sc.tooltip.paint.lithographer" : "sc.tooltip.paint.tuner";
            TooltipSC.wrap(out, TooltipSC.tr(k), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr(k + ".details"), TooltipSC.tr(k + ".howto", 15));
            return true;
        }
        if ("litho_module".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.lithoModule"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.lithoModule.details", 50), TooltipSC.tr("sc.tooltip.lithoModule.howto"));
            return true;
        }
        if ("nav_record".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.navRecord"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.navRecord.details.on"), TooltipSC.tr("sc.tooltip.navRecord.howto"));
            return true;
        }
        if ("embassy_finder".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.embassyFinder"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.embassyFinder.details", 2000), TooltipSC.tr("sc.tooltip.embassyFinder.howto"));
            return true;
        }
        if ("wanted_token".equals(path)) {
            TooltipSC.wrap(out, TooltipSC.tr("sc.tooltip.wantedToken"), "\u00a77");
            TooltipSC.more(out, shift, ctrl, TooltipSC.tr("sc.tooltip.wantedToken.details", 25), TooltipSC.tr("sc.tooltip.wantedToken.howto", 3));
            return true;
        }
        if (path.startsWith("relic_")) {
            String k = "sc.tooltip.relic." + snakeToCamel(path.substring("relic_".length()));
            TooltipSC.wrap(out, TooltipSC.trOr(k, "Реликвия Подложки."), "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.trOr(k + ".details", "Ценная находка из руин Подложки."),
                    TooltipSC.trOr(k + ".howto", "Используется для доступа к тайникам и Пробою.", 4));
            return true;
        }
        if (path.startsWith("breach_protocol_")) {
            String k = "sc.tooltip.breachProtocol." + snakeToCamel(path.substring("breach_protocol_".length()));
            TooltipSC.wrap(out, TooltipSC.trOr(k, "Протокол Пробоя.", 15, 2, 10), "\u00a7d");
            TooltipSC.more(out, shift, ctrl,
                    TooltipSC.tr("sc.tooltip.breachProtocol.details", 3, 2, 25, 3),
                    TooltipSC.tr("sc.tooltip.breachProtocol.howto"));
            return true;
        }
        return false;
    }

    private static boolean appendMaterialOrComponent(
            ItemStack stack, String path,
            boolean shift, boolean ctrl, @Nullable RecipeManager recipes,
            List<Component> out
    ) {
        // 1. Silicon items (registryId = "silicon_material_<key>", lang = "sc.si.tooltip.<key>")
        String siSuffix = path.startsWith("silicon_material_")
                ? path.substring("silicon_material_".length())
                : path;
        String siKey = "sc.si.tooltip." + siSuffix;
        if (TooltipSC.hasKey(siKey)) {
            TooltipSC.wrap(out, TooltipSC.tr(siKey), "\u00a77");
            String made = madeInText(stack, recipes);
            String howto = TooltipSC.trOr(siKey + ".howto", made);
            String details = "Этап полупроводниковой цепочки SiliconAge (кремниевая электроника).";
            if (TooltipSC.hasKey(siKey + ".howto")) {
                TooltipSC.more(out, shift, ctrl, details, howto);
            } else {
                TooltipSC.moreMadeIn(out, shift, ctrl, details,
                        howto != null ? howto : "Производится в станках и на заводах электроники.");
            }
            return true;
        }

        // 2. Wear parts (wind_rotor, isotope_capsule)
        if ("wind_rotor".equals(path) || "isotope_capsule".equals(path)) {
            String k = "wind_rotor".equals(path) ? "windRotor" : "isotopeCapsule";
            String desc = TooltipSC.trOr("sc.wear." + k, "Сменный расходник генератора.");
            TooltipSC.wrap(out, desc, "\u00a77");
            TooltipSC.more(out, shift, ctrl,
                    "Износостойкий компонент, расходующий ресурс во время генерации энергии.",
                    "Установите в специальный слот соответствующего генератора.");
            return true;
        }

        // 3. Material items by prefix (crushed_ore_, purified_crushed_ore_, dust_tiny_, dust_, ingot_)
        String matKind = null;
        if (path.startsWith("crushed_ore_")) matKind = "crushedOre";
        else if (path.startsWith("purified_crushed_ore_")) matKind = "purifiedCrushedOre";
        else if (path.startsWith("dust_tiny_")) matKind = "dustTiny";
        else if (path.startsWith("dust_")) matKind = "dust";
        else if (path.startsWith("ingot_")) matKind = "ingot";

        if (matKind != null) {
            String what = TooltipSC.trOr("sc.item." + matKind + ".tooltip", null);
            if (what != null) {
                TooltipSC.wrap(out, what, "\u00a77");
            }
            String details = switch (matKind) {
                case "crushedOre" -> "Получается дроблением руды (x2). Промойте в промывочной машине или отправьте в завод переработки для бонусного выхода.";
                case "purifiedCrushedOre" -> "Очищена от примесей. Отправьте в центрифугу для получения пыли и редких побочных продуктов.";
                case "dustTiny" -> "9 кучек пыли объединяются в 1 полную пыль на верстаке или в сборщике.";
                case "dust" -> "Переплавляется в слиток в печи, электропечи или доменной печи и участвует в химических реакциях.";
                default -> "Базовый металлургический слиток для крафта механизмов, пластин, кабелей и сплавов.";
            };
            String made = madeInText(stack, recipes);
            TooltipSC.moreMadeIn(out, shift, ctrl, details,
                    made != null ? made : "Переработка руды: Дробилка -> Промывка -> Центрифуга -> Печь / Доменная печь.");
            return true;
        }

        // 4. Simple components (sc.item.<camel>.tooltip)
        String camel = SIMPLE_COMPONENT_CAMEL.getOrDefault(path, snakeToCamel(path));
        String itemKey = "sc.item." + camel + ".tooltip";
        if (TooltipSC.hasKey(itemKey)) {
            TooltipSC.wrap(out, TooltipSC.tr(itemKey), "\u00a77");
            String made = madeInText(stack, recipes);
            TooltipSC.moreMadeIn(out, shift, ctrl,
                    "Промышленный компонент SiliconAge для сборки механизмов, генераторов и оборудования.",
                    made != null ? made : "Изготавливается в станках, заводах или на верстаке (см. рецепт в JEI/EMI).");
            return true;
        }

        return false;
    }

    private static void appendBookFallback(
            ItemStack stack, ResourceLocation id,
            boolean shift, boolean ctrl, @Nullable RecipeManager recipes,
            List<Component> out
    ) {
        BookRegistrySC.BookArticle article = BookRegistrySC.articleFor(id);
        String chapterTitle = article != null ? TooltipSC.trOr(article.chapter().titleKey(), "Silicon Age") : "Silicon Age";
        String chapterDesc = article != null ? TooltipSC.trOr(article.chapter().descKey(), null) : null;
        if (chapterDesc != null) {
            TooltipSC.wrap(out, chapterDesc, "\u00a77");
        }
        String details = "Раздел справочника: " + chapterTitle + ".";
        String made = madeInText(stack, recipes);
        TooltipSC.moreMadeIn(out, shift, ctrl, details,
                made != null ? made : "Откройте справочник (клавиша G) или посмотрите рецепт в JEI/EMI.");
    }

    private static @Nullable String madeInText(ItemStack stack, @Nullable RecipeManager recipes) {
        if (recipes == null) {
            return null;
        }
        if (cachedRecipeManager != recipes) {
            MADE_IN_CACHE.clear();
            cachedRecipeManager = recipes;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            return null;
        }
        String cached = MADE_IN_CACHE.get(id);
        if (cached != null) {
            return cached.isEmpty() ? null : cached;
        }
        Set<MachineType> machines = new LinkedHashSet<>();
        for (RecipeHolder<?> holder : recipes.getRecipes()) {
            if (holder.value() instanceof MachineRecipe mr) {
                boolean hit = false;
                for (ItemStack o : mr.itemOutputs()) {
                    if (!o.isEmpty() && o.getItem() == stack.getItem()) {
                        hit = true;
                        break;
                    }
                }
                if (!hit) {
                    for (var bp : mr.byproducts()) {
                        if (!bp.stack().isEmpty() && bp.stack().getItem() == stack.getItem()) {
                            hit = true;
                            break;
                        }
                    }
                }
                if (hit) {
                    machines.add(mr.machineType());
                }
            } else if (holder.value() instanceof com.sc.recipe.CrusherRecipe cr) {
                if ((!cr.primaryOutput().isEmpty() && cr.primaryOutput().getItem() == stack.getItem())
                        || (!cr.secondaryOutput().isEmpty() && cr.secondaryOutput().getItem() == stack.getItem())) {
                    machines.add(MachineType.CRUSHER);
                }
            }
        }
        if (machines.isEmpty()) {
            MADE_IN_CACHE.put(id, "");
            return null;
        }
        StringBuilder sb = new StringBuilder();
        for (MachineType mt : machines) {
            if (sb.length() > 0) {
                sb.append(", ");
            }
            sb.append(TooltipSC.trOr("block.siliconage." + mt.id(), mt.id()));
        }
        String line = TooltipSC.tr("sc.tooltip.madein", sb.toString());
        MADE_IN_CACHE.put(id, line);
        return line;
    }

    private static void pickaxeOnly(List<Component> out) {
        TooltipSC.add(out, "\u00a78" + TooltipSC.tr("sc.tooltip.pickaxeOnly"));
    }

    private static String snakeToCamel(String snake) {
        StringBuilder sb = new StringBuilder(snake.length());
        boolean upper = false;
        for (int i = 0; i < snake.length(); i++) {
            char c = snake.charAt(i);
            if (c == '_') {
                upper = true;
            } else if (upper) {
                sb.append(Character.toUpperCase(c));
                upper = false;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
