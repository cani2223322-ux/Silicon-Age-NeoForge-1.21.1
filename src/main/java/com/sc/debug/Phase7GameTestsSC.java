package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.BlockLightSC;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.capability.SCCapabilities;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.BladeFeature;
import com.sc.equipment.BladeType;
import com.sc.equipment.BowType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.ShieldType;
import com.sc.equipment.SingularScheme;
import com.sc.equipment.ToolChipKind;
import com.sc.equipment.WeaponType;
import com.sc.item.ArmorLogicHandlerSC;
import com.sc.item.EnergyArmorAndPasteSC;
import com.sc.item.ToolModulesSC;
import com.sc.init.SCContent0;
import com.sc.init.SCContent4;
import com.sc.init.SCContent7;
import com.sc.item.EmpEquipmentSC.EmpMode;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.EnergyBowSC;
import com.sc.item.EnergyBowSC.EnergyArrowEntitySC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.PoweredCombatToolsSC.BladeForm;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.PoweredCombatToolsSC.ItemWeaponSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import com.sc.item.PoweredMiningToolsSC.PlacedLogsData;
import com.sc.machine.SCToolType;
import com.sc.radiation.RadiationSC;
import com.sc.registry.SCBookLinks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase7GameTestsSC {
    private Phase7GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void phase7RegistryCapabilitiesAndHandbookCoverage(GameTestHelper h) {
        int armors = 0;
        for (ArmorSuit suit : ArmorSuit.values()) {
            for (ArmorItem.Type slot : new ArmorItem.Type[]{
                    ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE,
                    ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
                ItemStack s = new ItemStack(SCContent7.armor(suit, slot).get());
                h.assertTrue(s.getCapability(SCCapabilities.EU_ITEM) != null,
                        "Missing EU_ITEM on " + BuiltInRegistries.ITEM.getKey(s.getItem()));
                armors++;
            }
        }
        h.assertTrue(armors == 16, "Expected 16 energy armor pieces");
        h.assertTrue(ArmorChipKind.values().length == 39, "Expected 39 armor chips, got " + ArmorChipKind.values().length);
        h.assertTrue(ArmorCoreKind.values().length == 4, "Expected 4 armor cores");
        h.assertTrue(ToolChipKind.values().length == 65, "Expected 65 tool/shield/bow/greatsword chips, got " + ToolChipKind.values().length);
        for (DrillType d : DrillType.values())
            h.assertTrue(new ItemStack(SCContent7.drill(d).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Drill EU_ITEM");
        for (SawType sw : SawType.values())
            h.assertTrue(new ItemStack(SCContent7.saw(sw).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Saw EU_ITEM");
        for (BladeType b : BladeType.values())
            h.assertTrue(new ItemStack(SCContent7.blade(b).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Blade EU_ITEM");
        for (BladeType b : BladeType.values())
            h.assertTrue(new ItemStack(SCContent7.greatsword(b).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Greatsword EU_ITEM");
        for (ShieldType sh : ShieldType.values())
            h.assertTrue(new ItemStack(SCContent7.shield(sh).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Shield EU_ITEM");
        for (BowType bw : BowType.values())
            h.assertTrue(new ItemStack(SCContent7.bow(bw).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Bow EU_ITEM");
        for (WeaponType w : WeaponType.values())
            h.assertTrue(new ItemStack(SCContent7.weapon(w).get()).getCapability(SCCapabilities.EU_ITEM) != null, "Weapon EU_ITEM");
        h.assertTrue(new ItemStack(SCContent7.EMP_GUN.get()).getCapability(SCCapabilities.EU_ITEM) != null, "EMP gun EU_ITEM");
        h.assertTrue(new ItemStack(SCContent7.EMP_GUN_M.get()).getCapability(SCCapabilities.EU_ITEM) != null, "EMP gun M EU_ITEM");

        var unbound = SCBookLinks.findUnboundRegisteredContent();
        h.assertTrue(unbound.isEmpty(), "Unbound handbook content: " + unbound);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void drill3x3ChestplateFeedAndSawNaturalTreeFelling(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.getAbilities().mayBuild = true;

        // Build 3x3 stone wall inside plot (x=1..3, y=2..4, z=2)
        for (int x = 1; x <= 3; x++)
            for (int y = 2; y <= 4; y++)
                h.setBlock(new BlockPos(x, y, zPos(2)), Blocks.STONE);

        ItemDrillSC drillItem = SCContent7.drill(DrillType.QUANTUM).get();
        ItemStack drill = new ItemStack(drillItem);
        // Without DRILL_3X3 chip, drill stays at base 1x1!
        h.assertTrue(drillItem.getAreaRadius(drill) == 0, "Bare Quantum drill without DRILL_3X3 chip must stay 1x1");
        h.assertTrue(ToolModulesSC.installChip(drill, ToolChipKind.DRILL_3X3), "DRILL_3X3 chip install failed");
        drillItem.setAreaRadius(drill, 1); // 3x3

        // Drill has 0 EU; chestplate provides all EU!
        ItemEnergyArmorSC chestItem = SCContent7.armor(ArmorSuit.QUANTUM, ArmorItem.Type.CHESTPLATE).get();
        ItemStack chest = new ItemStack(chestItem);
        chestItem.charge(chest, 50_000L, Tier.HV, false);
        player.setItemSlot(EquipmentSlot.CHEST, chest);

        int broken = ItemDrillSC.breakArea(level, player, drill, h.absolutePos(new BlockPos(2, 3, 2)), Direction.NORTH);
        h.assertTrue(broken == 9, "Expected 9 stone blocks mined in 3x3, got " + broken);
        h.assertTrue(chestItem.getEnergy(chest) < 50_000L, "Chestplate EU was not drawn by drill");

        // Natural 3-log trunk at (1,1..3,4) vs player-placed log at (2,1,4)
        BlockPos placedLog = h.absolutePos(new BlockPos(2, 1, 4));
        for (int y = 1; y <= 3; y++) {
            BlockPos nat = h.absolutePos(new BlockPos(1, y, 4));
            level.setBlockAndUpdate(nat, Blocks.OAK_LOG.defaultBlockState());
            PlacedLogsData.clearPlaced(level, nat);
        }
        level.setBlockAndUpdate(placedLog, Blocks.OAK_LOG.defaultBlockState());
        PlacedLogsData.markPlaced(level, placedLog);

        ItemSawSC sawItem = SCContent7.saw(SawType.QUANTUM).get();
        ItemStack saw = new ItemStack(sawItem);
        sawItem.charge(saw, 10_000L, Tier.HV, false);
        h.assertTrue(!sawItem.isTreeMode(saw), "Bare saw without SAW_FELL chip must not fell whole trees");
        h.assertTrue(ToolModulesSC.installChip(saw, ToolChipKind.SAW_FELL), "SAW_FELL chip install failed");
        int felled = ItemSawSC.fellNaturalTree(level, player, saw, h.absolutePos(new BlockPos(1, 1, 4)));
        h.assertTrue(felled == 3, "Expected 3 natural logs felled, got " + felled);
        h.assertTrue(level.getBlockState(placedLog).is(Blocks.OAK_LOG), "Player-placed log must NOT be felled by saw");
        PlacedLogsData.clearPlaced(level, placedLog);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void bladeFeaturesWeaponsAndNanitePasteRepair(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 1; x <= 3; x++)
            for (int y = 1; y <= 4; y++)
                for (int z = 1; z <= 4; z++)
                    h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(h.absolutePos(new BlockPos(2, 2, 2)).getBottomCenter());

        ItemBladeSC bladeItem = SCContent7.blade(BladeType.SINGULAR).get();
        ItemStack blade = new ItemStack(bladeItem);
        bladeItem.charge(blade, 1_000_000L, Tier.SV, false);
        ItemBladeSC.setActive(blade, true);
        h.assertTrue(ItemBladeSC.isActive(blade), "Blade failed to activate");
        // Without modular chips, SWEEP & Singular forms stay locked
        h.assertTrue(ItemBladeSC.cycleForm(blade) == BladeForm.SWORD, "Bare blade without BLADE_SINGULAR must stay SWORD");
        h.assertTrue(ToolModulesSC.installChip(blade, ToolChipKind.BLADE_SINGULAR), "BLADE_SINGULAR chip install failed");
        h.assertTrue(ToolModulesSC.installChip(blade, ToolChipKind.BLADE_SWEEP), "BLADE_SWEEP chip install failed");
        h.assertTrue(ItemBladeSC.cycleForm(blade) != BladeForm.SWORD, "Singular blade form did not cycle after BLADE_SINGULAR");

        Zombie target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 4));
        float hpBefore = target.getHealth();
        h.assertTrue(bladeItem.performAction(level, player, blade, BladeFeature.SWEEP), "Blade SWEEP failed");
        h.assertTrue(target.getHealth() < hpBefore, "Blade SWEEP did not damage nearby zombie");
        target.discard();

        // Plasma rifle raycast test (inside 0..4 empty air box; sync yHeadRot on mock Player!)
        Zombie farTarget = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 4));
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, farTarget.getEyePosition());
        player.setYHeadRot(player.getYRot());
        ItemWeaponSC rifleItem = SCContent7.weapon(WeaponType.PLASMA_RIFLE).get();
        ItemStack rifle = new ItemStack(rifleItem);
        rifleItem.charge(rifle, 100_000L, Tier.HV, false);
        float rifleHpBefore = farTarget.getHealth();
        h.assertTrue(rifleItem.fire(level, player, rifle), "Plasma rifle failed to fire");
        h.assertTrue(farTarget.getHealth() < rifleHpBefore || !farTarget.isAlive(),
                "Plasma rifle did not hit target: look=" + player.getLookAngle()
                        + " eye=" + player.getEyePosition() + " box=" + farTarget.getBoundingBox());
        farTarget.discard();

        // Nanite paste progressive repair test (1, 2, 3 pastes, then capped at 3 repairs; weight 1 on PHOTOMASK)
        ItemStack mask = new ItemStack(SCContent4.tool(SCToolType.PHOTOMASK).get());
        mask.setDamageValue(mask.getMaxDamage() - 1);
        for (int rep = 1; rep <= 3; rep++) {
            List<ItemStack> grid = new ArrayList<>();
            grid.add(mask.copy());
            for (int p = 0; p < rep; p++) grid.add(new ItemStack(SCContent7.NANITE_PASTE.get()));
            CraftingInput in = CraftingInput.of(grid.size(), 1, grid);
            var rec = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, in, level);
            h.assertTrue(rec.isPresent(), "PasteRepairRecipe missing for repair #" + rep);
            ItemStack out = rec.get().value().assemble(in, level.registryAccess());
            h.assertTrue(out.getDamageValue() < mask.getDamageValue(), "Durability did not improve on repair #" + rep);
            mask = out;
        }
        // 4th repair must be rejected
        List<ItemStack> fourth = List.of(mask.copy(),
                new ItemStack(SCContent7.NANITE_PASTE.get()),
                new ItemStack(SCContent7.NANITE_PASTE.get()),
                new ItemStack(SCContent7.NANITE_PASTE.get()),
                new ItemStack(SCContent7.NANITE_PASTE.get()));
        h.assertTrue(level.getRecipeManager().getRecipeFor(
                RecipeType.CRAFTING, CraftingInput.of(5, 1, fourth), level).isEmpty(),
                "4th nanite paste repair should be rejected");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void armorStationServiceRadiationShieldAndSearchlight(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos stPos = new BlockPos(2, 1, 2);
        h.setBlock(stPos, SCContent7.ARMOR_STATION.get());
        ArmorStationBlockEntity st = (ArmorStationBlockEntity) level.getBlockEntity(h.absolutePos(stPos));
        h.assertTrue(st != null, "Missing ArmorStationBlockEntity");
        st.setPowerOn(true);
        st.setEnergyStoredDirect(400_000L);
        st.fillGas("oxygen", 8_000, false);
        st.fillGas("liquid_helium", 8_000, false);

        ItemEnergyArmorSC helmItem = SCContent7.armor(ArmorSuit.QUANTUM, ArmorItem.Type.HELMET).get();
        ItemStack helm = new ItemStack(helmItem);
        // Armor Station MV MUST reject EXO/SINGULAR armor (those require Singular Station SV)
        ItemStack exoReject = new ItemStack(SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.HELMET).get());
        h.assertTrue(!st.getItemInventory().insertItem(0, exoReject, false).isEmpty(),
                "Armor Station MV must reject EXO armor");

        st.getItemInventory().insertItem(0, helm, false);
        st.getItemInventory().insertItem(4, new ItemStack(SCContent7.chip(ArmorChipKind.OXYGEN_REGEN).get()), false);
        h.assertTrue(st.installChipIntoSlots(), "OXYGEN_REGEN chip installation failed");
        st.getItemInventory().insertItem(4, new ItemStack(SCContent7.chip(ArmorChipKind.POWER).get()), false);
        h.assertTrue(st.installChipIntoSlots(), "POWER chip installation failed");

        for (int i = 0; i < 40; i++)
            ArmorStationBlockEntity.serverTick(level, h.absolutePos(stPos), st.getBlockState(), st);

        ItemStack serviced = st.getItemInventory().getStackInSlot(0);
        h.assertTrue(ItemEnergyArmorSC.hasChip(serviced, ArmorChipKind.POWER), "POWER chip missing on helmet");
        h.assertTrue(ItemEnergyArmorSC.hasChip(serviced, ArmorChipKind.OXYGEN_REGEN), "OXYGEN_REGEN chip missing on helmet");
        h.assertTrue(helmItem.getEnergy(serviced) > 0L, "Helmet was not charged in Armor Station");
        h.assertTrue(helmItem.getGasMb(serviced, "liquid_helium") > 0, "Mandatory liquid_helium was not filled");
        h.assertTrue(helmItem.getGasMb(serviced, "oxygen") > 0, "Dynamic oxygen tank was not filled after OXYGEN_REGEN chip");

        // Searchlight self-cleanup block test
        BlockPos lightPos = h.absolutePos(new BlockPos(2, 3, 2));
        BlockLightSC.placeSearchlight(level, lightPos);
        h.assertTrue(level.getBlockState(lightPos).is(SCContent7.LIGHT_SC.get()), "Searchlight block not placed");

        // Radiation shield hook: requires RAD_SHIELD chip on leggings + EU + mandatory He + D2O!
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setPos(h.absolutePos(new BlockPos(3, 2, 3)).getCenter());
        RadiationSC.clearAllForTest();
        RadiationSC.report(level, h.absolutePos(new BlockPos(3, 2, 1)), 10.0F, 12);
        float unshielded = RadiationSC.computeEffectiveLevel(p);

        var legsItem = SCContent7.armor(ArmorSuit.SINGULAR, ArmorItem.Type.LEGGINGS).get();
        ItemStack legs = new ItemStack(legsItem);
        legsItem.charge(legs, 1_000_000L, Tier.SV, false);
        // Without RAD_SHIELD & He -> zero radiation protection
        p.setItemSlot(EquipmentSlot.LEGS, legs);
        float bareSuitRad = RadiationSC.computeEffectiveLevel(p);
        h.assertTrue(bareSuitRad > unshielded * 0.9F, "Bare armor without He/RAD_SHIELD should not block radiation");

        // Install RAD_SHIELD + fill mandatory He + dynamic heavy_water -> full protection!
        h.assertTrue(ItemEnergyArmorSC.installChip(legs, ArmorChipKind.RAD_SHIELD), "RAD_SHIELD install failed");
        legsItem.fillGas(legs, "liquid_helium", 2000, false);
        legsItem.fillGas(legs, "heavy_water", 2000, false);
        float shielded = RadiationSC.computeEffectiveLevel(p);
        RadiationSC.clearAllForTest();
        h.assertTrue(unshielded > 1.0F && shielded < unshielded * 0.1F,
                "Singular leggings with RAD_SHIELD+He+D2O did not shield radiation: " + unshielded + " -> " + shielded);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void singularStationConversionRefundAndEmpSuppression(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos stPos = new BlockPos(2, 1, 2);
        h.setBlock(stPos, SCContent7.SINGULAR_STATION.get());
        h.setBlock(new BlockPos(1, 1, 2), SCContent7.GRAV_STABILISER.get());
        h.setBlock(new BlockPos(3, 1, 2), SCContent7.GRAV_STABILISER.get());

        SingularStationBlockEntity st = (SingularStationBlockEntity) level.getBlockEntity(h.absolutePos(stPos));
        h.assertTrue(st != null && st.countNearbyStabilisers() == 2, "Expected 2 nearby Grav Stabilisers");
        st.setPowerOn(true);
        st.setEnergyStoredDirect(100_000_000L);
        st.fillGas("singular_matter", 5_000, false);
        st.fillGas("liquid_helium", 16_000, false);

        ItemEnergyArmorSC exoChestItem = SCContent7.armor(ArmorSuit.EXO, ArmorItem.Type.CHESTPLATE).get();
        ItemStack exoChest = new ItemStack(exoChestItem);
        ItemEnergyArmorSC.installChip(exoChest, ArmorChipKind.DEFENSE);
        exoChestItem.charge(exoChest, 1_000_000L, Tier.EV, false);
        st.getItemInventory().insertItem(0, exoChest, false);

        h.assertTrue(st.startConversion(), "Exo -> Singular conversion did not start");
        for (int i = 0; i < 250 && st.isWorking(); i++)
            SingularStationBlockEntity.serverTick(level, h.absolutePos(stPos), st.getBlockState(), st);

        ItemStack singChest = st.getItemInventory().getStackInSlot(0);
        h.assertTrue(singChest.is(SCContent7.armor(ArmorSuit.SINGULAR, ArmorItem.Type.CHESTPLATE).get()),
                "Exo chestplate did not convert into Singular chestplate");
        h.assertTrue(ItemEnergyArmorSC.hasChip(singChest, ArmorChipKind.DEFENSE),
                "Installed armor chip was lost during Exo -> Singular conversion");

        // Start Lv.1 -> Lv.2 modernisation, then cancel & verify 50% refund!
        long euBefore = st.getEnergyStored();
        int smBefore = st.getGasAmount("singular_matter");
        h.assertTrue(st.startModernisation(), "Singular modernisation did not start");
        long euAfterStart = st.getEnergyStored();
        int smAfterStart = st.getGasAmount("singular_matter");
        h.assertTrue(euAfterStart < euBefore && smAfterStart < smBefore, "Resources not drawn upfront");
        h.assertTrue(st.cancelProcess(), "cancelProcess failed");
        h.assertTrue(st.getEnergyStored() == euAfterStart + (euBefore - euAfterStart) / 2, "50% EU refund mismatch");
        h.assertTrue(st.getGasAmount("singular_matter") == smAfterStart + (smBefore - smAfterStart) / 2, "50% SM refund mismatch");

        // EMP PE-1M suppression against armored mob & machine (POINT works out of box; PULSE & SIPHON require chips!)
        ItemEmpGunSC gunItem = SCContent7.EMP_GUN_M.get();
        ItemStack gun = new ItemStack(gunItem);
        h.assertTrue(gunItem.isModeUnlocked(gun, EmpMode.POINT), "EMP POINT must work out of the box");
        h.assertTrue(!gunItem.isModeUnlocked(gun, EmpMode.PULSE), "EMP PULSE must require EMP_PULSE chip");
        h.assertTrue(!gunItem.isModeUnlocked(gun, EmpMode.SIPHON), "EMP SIPHON must require EMP_SIPHON chip");
        h.assertTrue(ToolModulesSC.installChip(gun, ToolChipKind.EMP_PULSE), "EMP_PULSE chip install failed");
        h.assertTrue(ToolModulesSC.installChip(gun, ToolChipKind.EMP_SIPHON), "EMP_SIPHON chip install failed");
        h.assertTrue(gunItem.installModule(gun, EmpModuleKind.CAPACITY), "EMP CAPACITY install failed");
        h.assertTrue(gunItem.installModule(gun, EmpModuleKind.EFFICIENT), "EMP EFFICIENT install failed");
        gunItem.charge(gun, 1_000_000L, Tier.EV, false);
        h.assertTrue(gunItem.setMode(gun, EmpMode.SIPHON), "EMP setMode(SIPHON) failed after EMP_SIPHON chip");

        Zombie victim = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(4, 1, 2));
        victim.setItemSlot(EquipmentSlot.CHEST, singChest.copy());
        long gunBefore = gunItem.getEnergy(gun);
        h.assertTrue(gunItem.fireAtEntity(level, null, gun, victim), "EMP SIPHON at entity failed");
        ItemStack victimChest = victim.getItemBySlot(EquipmentSlot.CHEST);
        h.assertTrue(ItemEnergyArmorSC.isJammed(victimChest), "Victim armor was not EMP-jammed");
        h.assertTrue(gunItem.getEnergy(gun) > gunBefore - 5_000L, "EMP SIPHON did not recover EU");
        victim.discard();

        // EMP PULSE shuts down active machine
        BlockPos crusherPos = new BlockPos(4, 1, 4);
        h.setBlock(crusherPos, SCContent0.CRUSHER.get());
        var crusher = (com.sc.blockentity.BlockEntityEnergyBase) level.getBlockEntity(h.absolutePos(crusherPos));
        crusher.setPowerOn(true);
        crusher.setEnergyStoredDirect(10_000L);
        gunItem.setMode(gun, EmpMode.PULSE);
        h.assertTrue(gunItem.fireAtBlock(level, null, gun, h.absolutePos(crusherPos)), "EMP PULSE at machine failed");
        h.assertTrue(!crusher.isPowerOn() && crusher.getEnergyStored() == 0L, "EMP PULSE did not disable/drain machine");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void modularArmorHeliumCoreChipsSchemesAndStations(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.getAbilities().mayBuild = true;

        // 1. Mandatory Liquid Helium gate on NANO chestplate (and Nano now has real He tank!)
        ItemEnergyArmorSC nanoChestItem = SCContent7.armor(ArmorSuit.NANO, ArmorItem.Type.CHESTPLATE).get();
        ItemStack nanoChest = new ItemStack(nanoChestItem);
        nanoChestItem.charge(nanoChest, 50_000L, Tier.MV, false);
        h.assertTrue(nanoChestItem.getGasCapacityMb(nanoChest, "liquid_helium") >= 2000, "Nano chestplate missing mandatory He tank");
        h.assertTrue(!nanoChestItem.canOperate(nanoChest), "Charged armor with 0 He must NOT operate active systems");
        h.assertTrue(nanoChestItem.getGasCapacityMb(nanoChest, "deuterium") == 0, "Deuterium tank must stay locked before Energy Core installed");

        // Fill He -> operates!
        nanoChestItem.fillGas(nanoChest, "liquid_helium", 1000, false);
        h.assertTrue(nanoChestItem.canOperate(nanoChest), "Charged armor with He > 0 must operate");

        // 2. Modular slot cap (Variant 2 + chestplate +2: NANO helmet=4, chestplate=6, T1 only), piece binding, no duplicates
        h.assertTrue(ItemEnergyArmorSC.getMaxChipSlots(nanoChest) == 6, "NANO chestplate must have 6 chip slots");
        ItemStack nanoHelm = new ItemStack(SCContent7.armor(ArmorSuit.NANO, ArmorItem.Type.HELMET).get());
        h.assertTrue(ItemEnergyArmorSC.getMaxChipSlots(nanoHelm) == 4, "NANO helmet must have 4 chip slots");
        h.assertTrue(!ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.SENSOR), "Helmet chip must be rejected on chestplate");
        h.assertTrue(!ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.FLIGHT), "T2 chip must be rejected on NANO (T1)");
        h.assertTrue(ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.REGENERATION), "T1 chestplate chip install failed");
        h.assertTrue(!ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.REGENERATION), "Duplicate chip must be rejected");
        h.assertTrue(ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.CRYO_LOOP), "2nd T1 chip failed");
        h.assertTrue(ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.POWER), "3rd T1 chip failed");
        h.assertTrue(ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.DEFENSE), "4th T1 chip failed");
        h.assertTrue(ItemEnergyArmorSC.installChip(nanoChest, ArmorChipKind.CRYO_TANK), "5th T1 chip failed");

        // 3. Chestplate Energy Core (Micro-Reactor): starts even at 0 EU with He + D2!
        ItemEnergyArmorSC qChestItem = SCContent7.armor(ArmorSuit.QUANTUM, ArmorItem.Type.CHESTPLATE).get();
        ItemStack qChest = new ItemStack(qChestItem);
        ItemEnergyArmorSC qHelmItem = SCContent7.armor(ArmorSuit.QUANTUM, ArmorItem.Type.HELMET).get();
        ItemStack qHelm = new ItemStack(qHelmItem);
        h.assertTrue(ItemEnergyArmorSC.installCore(qChest, ArmorCoreKind.QUANTUM), "Quantum core install failed");
        h.assertTrue(!ItemEnergyArmorSC.installCore(qHelm, ArmorCoreKind.QUANTUM), "Core must be chestplate-only");
        h.assertTrue(qChestItem.getGasCapacityMb(qChest, "deuterium") > 0, "Core must dynamically unlock deuterium tank");

        qChestItem.fillGas(qChest, "liquid_helium", 1000, false);
        qChestItem.fillGas(qChest, "deuterium", 500, false);
        h.assertTrue(qChestItem.getEnergy(qChest) == 0L && qChestItem.canCoreOperate(qChest),
                "Energy Core must be able to start from 0 EU when He > 0 and D2 > 0");

        ItemStack drainedTool = new ItemStack(SCContent7.drill(DrillType.NANO).get());
        player.setItemSlot(EquipmentSlot.MAINHAND, drainedTool);
        player.setItemSlot(EquipmentSlot.CHEST, qChest);
        player.setItemSlot(EquipmentSlot.HEAD, qHelm);
        for (int t = 1; t <= 20; t++) {
            h.runAfterDelay(t, () ->
                    ArmorLogicHandlerSC.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player)));
        }
        h.runAfterDelay(22, () -> {
            h.assertTrue(qChestItem.getEnergy(qChest) > 0L, "Chestplate micro-reactor did not generate EU from 0 EU");
            h.assertTrue(qHelmItem.getEnergy(qHelm) > 0L, "Chestplate micro-reactor did not charge helmet");
            var drillEu = (com.sc.energy.IEnergyItemSC) drainedTool.getItem();
            h.assertTrue(drillEu.getEnergy(drainedTool) > 0L, "Chestplate did not charge held tool across 20 ticks");

            // 4. Station eject returns leftover Deuterium / chip gas back into station buffer (zero resource loss!)
            BlockPos stPos = new BlockPos(2, 1, 2);
            h.setBlock(stPos, SCContent7.ARMOR_STATION.get());
            ArmorStationBlockEntity st = (ArmorStationBlockEntity) level.getBlockEntity(h.absolutePos(stPos));
            h.assertTrue(st != null && !st.isPowerOn(), "Armor Station must start OFF on placement");
            st.getItemInventory().setStackInSlot(1, qChest.copy());
            int d2InSuit = qChestItem.getGasMb(st.getItemInventory().getStackInSlot(1), "deuterium");
            h.assertTrue(d2InSuit > 0 && st.ejectCoreFromSlot(1, player), "Core eject failed");
            h.assertTrue(st.getGasAmount("deuterium") == d2InSuit,
                    "Ejecting Energy Core must return leftover Deuterium into station buffer: expected " + d2InSuit + ", got " + st.getGasAmount("deuterium"));

            // 5. Singular Station: 14 schemes + T4 chips + L5 14-slot chestplate cap + dedicated tool/blade slots (6..8)
            BlockPos singPos = new BlockPos(4, 1, 2);
            h.setBlock(singPos, SCContent7.SINGULAR_STATION.get());
            SingularStationBlockEntity singSt = (SingularStationBlockEntity) level.getBlockEntity(h.absolutePos(singPos));
            h.assertTrue(singSt != null && !singSt.isPowerOn(), "Singular Station must start OFF on placement");
            ItemEnergyArmorSC sChestItem = SCContent7.armor(ArmorSuit.SINGULAR, ArmorItem.Type.CHESTPLATE).get();
            ItemStack sChest = new ItemStack(sChestItem);
            sChestItem.setSingularLevel(sChest, 5);
            h.assertTrue(ItemEnergyArmorSC.getMaxChipSlots(sChest) == 14, "Singular L5 chestplate must have 14 chip slots");

            // Test dedicated station equipment slots (SLOT_DRILL=7, SLOT_COMBAT=6) + chip install/eject!
            ItemStack qDrill = new ItemStack(SCContent7.drill(DrillType.QUANTUM).get());
            st.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_DRILL, qDrill);
            st.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.toolChip(ToolChipKind.DRILL_3X3).get()));
            h.assertTrue(st.installModuleIntoSlot(ArmorStationsAndBlocksSC.SLOT_DRILL), "Station DRILL_3X3 install in SLOT_DRILL failed");
            h.assertTrue(ToolModulesSC.hasChip(st.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_DRILL), ToolChipKind.DRILL_3X3),
                    "DRILL_3X3 missing after station install");
            h.assertTrue(st.ejectToolChipFromSlot(ArmorStationsAndBlocksSC.SLOT_DRILL, ToolChipKind.DRILL_3X3, player),
                    "Station DRILL_3X3 eject failed");
            h.assertTrue(!ToolModulesSC.hasChip(st.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_DRILL), ToolChipKind.DRILL_3X3),
                    "DRILL_3X3 still present after eject");

            // Test dedicated SLOT_SHIELD=9 in Service Station MV + shield chip install/eject!
            ItemStack qShield = new ItemStack(SCContent7.shield(ShieldType.QUANTUM).get());
            st.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_SHIELD, qShield);
            st.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.toolChip(ToolChipKind.SHIELD_PARRY).get()));
            h.assertTrue(st.installModuleIntoSlot(ArmorStationsAndBlocksSC.SLOT_SHIELD), "Station SHIELD_PARRY install in SLOT_SHIELD failed");
            h.assertTrue(ToolModulesSC.hasChip(st.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_SHIELD), ToolChipKind.SHIELD_PARRY),
                    "SHIELD_PARRY missing after station install");
            h.assertTrue(st.ejectToolChipFromSlot(ArmorStationsAndBlocksSC.SLOT_SHIELD, ToolChipKind.SHIELD_PARRY, player),
                    "Station SHIELD_PARRY eject failed");

            // Test FULL_ENERGY_SHIELD + BOOSTER + GRAV_FLIGHT install on Singular chestplate
            singSt.getItemInventory().setStackInSlot(1, sChest);
            h.assertTrue(singSt.applyScheme(SingularScheme.G, 1), "Singular scheme apply failed");
            h.assertTrue(ItemEnergyArmorSC.getScheme(singSt.getItemInventory().getStackInSlot(1)) == SingularScheme.G,
                    "Singular scheme G not persisted");

            singSt.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.chip(ArmorChipKind.FULL_ENERGY_SHIELD).get()));
            h.assertTrue(singSt.installModuleIntoSlot(1), "FULL_ENERGY_SHIELD install failed");
            singSt.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.chip(ArmorChipKind.BOOSTER).get()));
            h.assertTrue(singSt.installModuleIntoSlot(1), "BOOSTER install failed");

            singSt.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.chip(ArmorChipKind.ANTIMAGIC_HORIZON).get()));
            h.assertTrue(singSt.installModuleIntoSlot(1), "T4 ANTIMAGIC_HORIZON install failed on Singular Station");
            ItemStack upgraded = singSt.getItemInventory().getStackInSlot(1);
            h.assertTrue(ItemEnergyArmorSC.hasChip(upgraded, ArmorChipKind.ANTIMAGIC_HORIZON), "T4 chip missing");
            h.assertTrue(sChestItem.getGasCapacityMb(upgraded, "singular_matter") > 0, "ANTIMAGIC_HORIZON must unlock singular_matter tank");

            // EMP jam shuts down canOperate immediately
            sChestItem.charge(upgraded, 100_000L, Tier.SV, false);
            sChestItem.fillGas(upgraded, "liquid_helium", 1000, false);
            h.assertTrue(sChestItem.canOperate(upgraded), "Singular chest should operate before EMP");
            ItemEnergyArmorSC.setJamTicks(upgraded, 40);
            h.assertTrue(!sChestItem.canOperate(upgraded), "EMP jam must disable armor operation");

            // 6. Armor Thermal Overheat (100% triggers overheat, 60% hysteresis clears it, He cools faster)
            ItemEnergyArmorSC.setJamTicks(upgraded, 0);
            sChestItem.setHeat(upgraded, sChestItem.getMaxHeat(upgraded));
            h.assertTrue(ItemEnergyArmorSC.isOverheated(upgraded), "100% heat must trigger overheat");
            h.assertTrue(!sChestItem.canOperate(upgraded), "Overheated armor must disable active systems");
            sChestItem.setHeat(upgraded, sChestItem.getMaxHeat(upgraded) * 75 / 100);
            h.assertTrue(ItemEnergyArmorSC.isOverheated(upgraded), "Hysteresis: 75% heat must remain overheated");
            sChestItem.setHeat(upgraded, sChestItem.getMaxHeat(upgraded) * 55 / 100);
            h.assertTrue(!ItemEnergyArmorSC.isOverheated(upgraded) && sChestItem.canOperate(upgraded),
                    "Cooling below 60% must clear overheat and restore operation");

            // Active Liquid Helium cryo-cooling reduces heat and consumes He
            player.setItemSlot(EquipmentSlot.CHEST, upgraded);
            int heatBefore = sChestItem.getHeat(upgraded);
            int heBefore = sChestItem.getGasMb(upgraded, "liquid_helium");
            ArmorLogicHandlerSC.tickArmorThermal(player, false, 20L);
            h.assertTrue(sChestItem.getHeat(upgraded) < heatBefore, "Armor thermal cooling did not reduce heat");
            h.assertTrue(sChestItem.getGasMb(upgraded, "liquid_helium") < heBefore, "Liquid Helium cryo-cooling did not consume He");

            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void energyBowsModularChipsAndCombat(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.getAbilities().mayBuild = true;

        // 1. All 4 tiers: slot caps 3/5/7/9, base EU capacities, universal Capacitor & Cryo-Cooler
        ItemEnergyBowSC nanoItem = SCContent7.bow(BowType.NANO).get();
        ItemEnergyBowSC quantItem = SCContent7.bow(BowType.QUANTUM).get();
        ItemEnergyBowSC exoItem = SCContent7.bow(BowType.EXO).get();
        ItemEnergyBowSC singItem = SCContent7.bow(BowType.SINGULAR).get();

        ItemStack nano = new ItemStack(nanoItem);
        ItemStack quant = new ItemStack(quantItem);
        ItemStack exo = new ItemStack(exoItem);
        ItemStack sing = new ItemStack(singItem);

        h.assertTrue(ToolModulesSC.getMaxSlots(nano) == 3, "Nano bow must have 3 slots");
        h.assertTrue(ToolModulesSC.getMaxSlots(quant) == 5, "Quantum bow must have 5 slots");
        h.assertTrue(ToolModulesSC.getMaxSlots(exo) == 7, "Exo bow must have 7 slots");
        h.assertTrue(ToolModulesSC.getMaxSlots(sing) == 9, "Singular bow must have 9 slots");
        h.assertTrue(ToolModulesSC.isCombatSlotItem(nano) && ToolModulesSC.isCombatSlotItem(sing),
                "Energy bows must fit in Service Station SLOT_COMBAT");
        h.assertTrue(!ToolModulesSC.requiresSingularStation(quant) && ToolModulesSC.requiresSingularStation(exo),
                "Nano/Quantum bows use MV station; Exo/Singular use SV station");

        // Tier gating & cross-category rejection
        h.assertTrue(!ToolModulesSC.installChip(nano, ToolChipKind.DRILL_3X3), "Drill chip must be rejected on bow");
        h.assertTrue(!ToolModulesSC.installChip(nano, ToolChipKind.BOW_PIERCE), "T2 bow chip must be rejected on T1 Nano bow");
        h.assertTrue(ToolModulesSC.installChip(nano, ToolChipKind.CAPACITOR), "Universal CAPACITOR failed on Nano bow");
        h.assertTrue(nanoItem.getMaxEnergy(nano) == 200_000L, "CAPACITOR must double Nano bow max EU to 200k");
        h.assertTrue(ToolModulesSC.installChip(nano, ToolChipKind.BOW_QUICK_DRAW), "BOW_QUICK_DRAW failed on Nano bow");
        h.assertTrue(nanoItem.effectiveDrawTicks(nano) < BowType.NANO.drawTicks(),
                "BOW_QUICK_DRAW must reduce effective draw ticks");
        h.assertTrue(ToolModulesSC.installChip(nano, ToolChipKind.BOW_TRAJECTORY),
                "BOW_TRAJECTORY failed on T1 Nano bow");
        h.assertTrue(ToolModulesSC.isChipActive(nano, ToolChipKind.BOW_TRAJECTORY),
                "BOW_TRAJECTORY must be active by default");
        ToolModulesSC.setChipDisabled(nano, ToolChipKind.BOW_TRAJECTORY, true);
        h.assertTrue(!ToolModulesSC.isChipActive(nano, ToolChipKind.BOW_TRAJECTORY),
                "BOW_TRAJECTORY must toggle OFF");
        ToolModulesSC.setChipDisabled(nano, ToolChipKind.BOW_TRAJECTORY, false);
        h.assertTrue(ToolModulesSC.isChipActive(nano, ToolChipKind.BOW_TRAJECTORY),
                "BOW_TRAJECTORY must toggle ON");
        ItemStack testDrill = new ItemStack(SCContent7.drill(DrillType.NANO).get());
        h.assertTrue(!ToolModulesSC.installChip(testDrill, ToolChipKind.BOW_TRAJECTORY),
                "BOW_TRAJECTORY must be rejected on a Drill");

        // 2. Service Station MV accepts Nano/Quantum in SLOT_COMBAT, rejects Exo; Singular Station converts Exo -> Singular keeping chips
        BlockPos mvPos = new BlockPos(2, 1, 2);
        h.setBlock(mvPos, SCContent7.ARMOR_STATION.get());
        ArmorStationBlockEntity mvSt = (ArmorStationBlockEntity) level.getBlockEntity(h.absolutePos(mvPos));
        h.assertTrue(mvSt != null, "MV station missing");
        h.assertTrue(mvSt.getItemInventory().isItemValid(ArmorStationsAndBlocksSC.SLOT_COMBAT, quant),
                "MV station SLOT_COMBAT must accept Quantum bow");
        h.assertTrue(!mvSt.getItemInventory().isItemValid(ArmorStationsAndBlocksSC.SLOT_COMBAT, exo),
                "MV station SLOT_COMBAT must reject Exo bow");

        mvSt.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT, quant);
        mvSt.getItemInventory().setStackInSlot(4, new ItemStack(SCContent7.toolChip(ToolChipKind.BOW_MULTISHOT).get()));
        h.assertTrue(mvSt.installModuleIntoSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT),
                "Station BOW_MULTISHOT install in SLOT_COMBAT failed");
        h.assertTrue(ToolModulesSC.hasChip(mvSt.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT),
                ToolChipKind.BOW_MULTISHOT), "BOW_MULTISHOT missing after station install");

        BlockPos svPos = new BlockPos(4, 1, 2);
        h.setBlock(svPos, SCContent7.SINGULAR_STATION.get());
        SingularStationBlockEntity svSt = (SingularStationBlockEntity) level.getBlockEntity(h.absolutePos(svPos));
        h.assertTrue(svSt != null, "SV station missing");
        svSt.setPowerOn(true);
        svSt.setEnergyStoredDirect(100_000_000L);
        svSt.fillGas("singular_matter", 2000, false);
        svSt.fillGas("liquid_helium", 10000, false);
        h.assertTrue(ToolModulesSC.installChip(exo, ToolChipKind.BOW_HOMING), "BOW_HOMING install on Exo bow failed");
        svSt.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT, exo);
        h.assertTrue(svSt.startConversion(), "Singular station failed to start Exo Bow -> Singular Bow conversion");
        for (int t = 0; t < 205; t++) {
            SingularStationBlockEntity.serverTick(level, h.absolutePos(svPos),
                    level.getBlockState(h.absolutePos(svPos)), svSt);
        }
        ItemStack convertedBow = svSt.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT);
        h.assertTrue(convertedBow.getItem() == singItem, "Exo Bow was not converted to Singular Bow");
        h.assertTrue(ToolModulesSC.hasChip(convertedBow, ToolChipKind.BOW_HOMING),
                "Installed bow chips must be preserved across Exo -> Singular conversion");
        h.assertTrue(svSt.applyScheme(SingularScheme.I, ArmorStationsAndBlocksSC.SLOT_COMBAT),
                "Singular scheme apply failed on Singular Bow");
        h.assertTrue(EnergyBowSC.getScheme(convertedBow) == SingularScheme.I,
                "Singular Bow scheme I not persisted");
        for (SingularScheme sc : SingularScheme.values()) {
            h.assertTrue(EnergyBowSC.singularSchemeRgb(sc) == (sc.swatchArgb() & 0xFFFFFF),
                    "SingularScheme RGB mismatch for " + sc.name());
        }
        ItemStack singBlade = new ItemStack(SCContent7.blade(BladeType.SINGULAR).get());
        svSt.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT, singBlade);
        h.assertTrue(svSt.applyScheme(SingularScheme.F, ArmorStationsAndBlocksSC.SLOT_COMBAT),
                "Singular scheme apply failed on Singular Blade");
        h.assertTrue(ItemBladeSC.getScheme(svSt.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT)) == SingularScheme.F,
                "Singular Blade scheme F not persisted");
        svSt.getItemInventory().setStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT, convertedBow);

        // 3. Pure EU firing (0 vanilla arrows in inventory!), Multishot spawns 3 EnergyArrowEntitySC (pickup disallowed!)
        ItemStack qLive = mvSt.getItemInventory().getStackInSlot(ArmorStationsAndBlocksSC.SLOT_COMBAT).copy();
        quantItem.charge(qLive, 500_000L, Tier.HV, false);
        ToolModulesSC.setChipDisabled(qLive, ToolChipKind.BOW_MULTISHOT, false);
        Vec3 shootPos = Vec3.atCenterOf(h.absolutePos(new BlockPos(3, 2, 1)));
        player.setPos(shootPos.x, shootPos.y, shootPos.z);
        player.setYRot(0.0F);
        player.setYHeadRot(0.0F);
        player.setXRot(0.0F);
        long euBefore = quantItem.getEnergy(qLive);
        int spawned = quantItem.fireBowShot(level, player, qLive, 1.0F);
        h.assertTrue(spawned == 3, "Multishot must spawn 3 energy arrows, got " + spawned);
        h.assertTrue(quantItem.getEnergy(qLive) < euBefore, "Firing bow did not consume EU");
        h.assertTrue(ToolModulesSC.getHeat(qLive) > 0, "Firing bow did not add heat");

        List<EnergyArrowEntitySC> arrows = level.getEntitiesOfClass(EnergyArrowEntitySC.class,
                new AABB(shootPos, shootPos).inflate(10.0));
        h.assertTrue(arrows.size() == 3, "Expected 3 EnergyArrowEntitySC entities in world, got " + arrows.size());
        for (EnergyArrowEntitySC arr : arrows) {
            h.assertTrue(arr.pickup == net.minecraft.world.entity.projectile.AbstractArrow.Pickup.DISALLOWED,
                    "Energy arrows must never be pickable");
            arr.discard();
        }

        // 4. EMP Jam blocks firing cleanly
        EnergyBowSC.setJammed(qLive, 40);
        h.assertTrue(quantItem.fireBowShot(level, player, qLive, 1.0F) == 0,
                "EMP-jammed bow must not fire");

        // 5. Singular Bow Railgun + Ignite + Shock + Grav Vortex instant hit test
        singItem.charge(sing, 5_000_000L, Tier.SV, false);
        h.assertTrue(ToolModulesSC.installChip(sing, ToolChipKind.BOW_RAILGUN), "BOW_RAILGUN install failed");
        h.assertTrue(ToolModulesSC.installChip(sing, ToolChipKind.BOW_IGNITE), "BOW_IGNITE install failed");
        h.assertTrue(ToolModulesSC.installChip(sing, ToolChipKind.BOW_SHOCK), "BOW_SHOCK install failed");
        h.assertTrue(ToolModulesSC.installChip(sing, ToolChipKind.BOW_GRAV_VORTEX), "BOW_GRAV_VORTEX install failed");
        ToolModulesSC.setChipDisabled(sing, ToolChipKind.BOW_RAILGUN, false);

        for (int y = 1; y <= 4; y++)
            for (int z = 1; z <= 4; z++)
                h.setBlock(new BlockPos(3, y, z), Blocks.AIR);
        Zombie target = h.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(3, 1, 4));
        float hpBefore = target.getHealth();
        Vec3 shooterFloor = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 1, 1)));
        player.setPos(shooterFloor.x, shooterFloor.y, shooterFloor.z);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        player.setYHeadRot(player.getYRot());
        int railFired = singItem.fireBowShot(level, player, sing, 1.0F);
        h.assertTrue(railFired == 1, "Railgun beam shot failed");
        h.assertTrue(!target.isAlive() || target.getHealth() < hpBefore,
                "Railgun beam did not damage target zombie");
        h.assertTrue(EnergyBowSC.activeVortexCount(level) >= 1,
                "BOW_GRAV_VORTEX must spawn an active server vortex");
        EnergyBowSC.clearVorticesForTest(level);
        target.discard();

        h.succeed();
    }

    private static int zPos(int z) { return z; }
}
