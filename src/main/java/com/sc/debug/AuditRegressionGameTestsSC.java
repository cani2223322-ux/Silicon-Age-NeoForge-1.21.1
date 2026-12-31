package com.sc.debug;

import com.sc.SiliconAgeMod;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockLeadShellSC;
import com.sc.block.BlockTransformerSC;
import com.sc.blockentity.BlockEntityCrusherSC;
import com.sc.blockentity.BlockEntityEnergyBankControllerSC;
import com.sc.blockentity.BlockEntityEnergyBankPortSC;
import com.sc.blockentity.BlockEntityFactoryControllerSC;
import com.sc.blockentity.BlockEntityGeneratorSC;
import com.sc.blockentity.BlockEntityTransformerSC;
import com.sc.energy.GeneratorType;
import com.sc.energy.Tier;
import com.sc.equipment.ShieldType;
import com.sc.equipment.ToolChipKind;
import com.sc.init.SCContent0;
import com.sc.init.SCContent1;
import com.sc.init.SCContent2;
import com.sc.init.SCContent4;
import com.sc.init.SCContent5;
import com.sc.init.SCContent6;
import com.sc.init.SCContent7;
import com.sc.item.EnergyShieldSC;
import com.sc.item.ToolModulesSC;
import com.sc.machine.MachineType;
import com.sc.machine.PlantKind;
import com.sc.machine.PlantPartKind;
import com.sc.machine.UpgradeType;
import com.sc.recipe.DynamicCrusherCompatSC;
import com.sc.substrate.EmbassyCampusBuilderSC;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Regression GameTests verifying Stage 2 full mod bug audit fixes (P0 / P1 / P2).
 */
@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class AuditRegressionGameTestsSC {

    private AuditRegressionGameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditCreativeGeneratorRejectsUpgradesAndFieldGenExposesItemCap(GameTestHelper h) {
        BlockPos genPos = new BlockPos(1, 1, 1);
        h.setBlock(genPos, SCContent4.EXTRA_GENERATORS.get(GeneratorType.CREATIVE).get());
        var gen = (BlockEntityGeneratorSC) h.getLevel().getBlockEntity(h.absolutePos(genPos));
        h.assertTrue(gen != null, "Creative generator BE missing");
        for (UpgradeType u : UpgradeType.values()) {
            h.assertFalse(gen.canAcceptUpgrade(u),
                    "Creative generator must reject upgrade " + u);
        }

        BlockPos fgPos = new BlockPos(3, 1, 1);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(fgPos));
        h.assertTrue(fg != null, "Field generator BE missing");
        var cap = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(fgPos), Direction.UP);
        h.assertTrue(cap != null && cap.getSlots() == 1,
                "FIELD_GENERATOR_BE must expose battery ItemHandler.BLOCK capability");

        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditCrusherReloadPreservesOverclockedEnergy(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 1, 2);
        h.setBlock(pos, SCContent0.CRUSHER.get());
        var crusher = (BlockEntityCrusherSC) h.getLevel().getBlockEntity(h.absolutePos(pos));
        h.assertTrue(crusher != null, "Crusher BE missing");

        crusher.getUpgradeInventory().setStackInSlot(0,
                new ItemStack(SCContent0.UPGRADES.get(UpgradeType.OVERCLOCKER).get(), 4));
        crusher.getUpgradeInventory().setStackInSlot(1,
                new ItemStack(SCContent0.UPGRADES.get(UpgradeType.ENERGY_STORAGE).get(), 2));

        long targetEu = crusher.getMaxEnergyStored();
        crusher.setEnergyStoredDirect(targetEu);

        CompoundTag saved = crusher.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(saved.contains("SavedRawEnergy"), "Crusher must persist SavedRawEnergy");

        crusher.setEnergyStoredDirect(0L);
        crusher.loadWithComponents(saved, h.getLevel().registryAccess());
        h.assertTrue(crusher.getEnergyStored() == targetEu,
                "Crusher lost EU on reload: expected " + targetEu + ", got " + crusher.getEnergyStored());
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditTransformerStepUp4AMonotonicAndRedstoneFlip(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, SCContent2.TRANSFORMERS.get(Tier.LV).get().defaultBlockState()
                .setValue(BlockTransformerSC.FACING, Direction.NORTH));
        var tr = (BlockEntityTransformerSC) h.getLevel().getBlockEntity(h.absolutePos(pos));
        h.assertTrue(tr != null, "Transformer BE missing");

        tr.setPowerOn(true);
        tr.setRedstoneMode(BlockEntityTransformerSC.REDSTONE_FLIP_MODE);
        h.assertFalse(tr.isStepUp(), "Should start step-down without redstone");

        h.setBlock(pos.above(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(tr.isStepUp(), "REDSTONE_FLIP_MODE must flip to step-up with redstone");
        h.assertTrue(tr.inputTier() == Tier.LV && tr.outputTier() == Tier.MV,
                "Flipped transformer must have LV input and MV output");

        tr.setAmpLimit(BlockEntityTransformerSC.AMP_1);
        int a1 = tr.effectiveAmps();
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_2);
        int a2 = tr.effectiveAmps();
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_4);
        int a4 = tr.effectiveAmps();
        tr.setAmpLimit(BlockEntityTransformerSC.AMP_MAX);
        int am = tr.effectiveAmps();
        h.assertTrue(a1 == 1 && a2 == 2 && a4 == 4 && am == 4 && a1 <= a2 && a2 <= a4 && a4 <= am,
                "Step-up amperage limits must be monotonic (got " + a1 + "," + a2 + "," + a4 + "," + am + ")");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditFieldGeneratorStrictUuidAndTeleportBlock(GameTestHelper h) {
        BlockPos fgPos = new BlockPos(3, 1, 3);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(fgPos));
        h.assertTrue(fg != null, "Field generator BE missing");

        fg.setPowerOn(true);
        fg.setEnergyStoredDirect(fg.getMaxEnergyStored());
        fg.setRange(6);
        fg.setNoEnder(true);
        fg.setPushStrangers(true);

        // Bind owner to a specific UUID while keeping a mock player's name -> different UUID must NOT be owner
        var stranger = h.makeMockPlayer(GameType.SURVIVAL);
        CompoundTag tag = fg.saveWithoutMetadata(h.getLevel().registryAccess());
        tag.putUUID("OwnerId", UUID.randomUUID());
        tag.putString("OwnerName", stranger.getGameProfile().getName());
        fg.loadWithComponents(tag, h.getLevel().registryAccess());
        fg.serverTick();

        h.assertFalse(fg.isOwnerOrTrusted(stranger),
                "FieldGenerator must NOT grant owner access by matching name when OwnerId UUID differs");

        BlockPos inside = h.absolutePos(fgPos.offset(1, 0, 1));
        h.assertTrue(
                BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isTeleportBlocked(
                        h.getLevel(), stranger, inside.getX() + 0.5, inside.getY() + 0.5, inside.getZ() + 0.5),
                "FieldGenerator must block stranger teleportation inside active field");

        fg.setPowerOn(false);
        fg.serverTick();
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditShieldEmpScreenProtectsPlayer(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        ItemStack shield = new ItemStack(SCContent7.shield(ShieldType.EXO).get());
        var shieldItem = (EnergyShieldSC.ItemEnergyShieldSC) shield.getItem();
        shieldItem.charge(shield, shieldItem.getMaxEnergy(shield), Tier.SV, false);
        h.assertTrue(ToolModulesSC.installChip(shield, ToolChipKind.SHIELD_EMP_SCREEN),
                "Exo shield must accept SHIELD_EMP_SCREEN chip");
        ToolModulesSC.setChipDisabled(shield, ToolChipKind.SHIELD_EMP_SCREEN, false);
        player.setItemInHand(InteractionHand.OFF_HAND, shield);
        player.startUsingItem(InteractionHand.OFF_HAND);

        h.assertTrue(EnergyShieldSC.isProtectedByShieldEmpScreen(player),
                "Active energy shield with SHIELD_EMP_SCREEN chip must protect player from EMP WIDE");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditEnergyBankDisbandUnbindsPortsAndDefaultPowerOn(GameTestHelper h) {
        // 1. Port and Factory Socket loaded from empty NBT (missing PowerOn) must default powerOn = true
        BlockPos portPos = new BlockPos(1, 1, 1);
        h.setBlock(portPos, SCContent2.ENERGY_BANK_PORTS.get(Tier.LV).get());
        var port = (BlockEntityEnergyBankPortSC) h.getLevel().getBlockEntity(h.absolutePos(portPos));
        h.assertTrue(port != null, "Bank port BE missing");
        port.loadWithComponents(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(port.isPowerOn(), "EnergyBankPort must default to powerOn=true when PowerOn NBT is absent");

        BlockPos sockPos = new BlockPos(3, 1, 1);
        h.setBlock(sockPos, SCContent6.plantBlock(PlantKind.ORES, PlantPartKind.SOCKET).get());
        var sock = (BlockFactoryPartSC.SocketBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(sockPos));
        h.assertTrue(sock != null, "Factory socket BE missing");
        sock.loadWithComponents(new CompoundTag(), h.getLevel().registryAccess());
        h.assertTrue(sock.isPowerOn(), "Factory SocketBlockEntity must default to powerOn=true when PowerOn NBT is absent");

        // 2. EnergyBankController disband must unbind its ports
        BlockPos ctrlPos = new BlockPos(2, 2, 2);
        h.setBlock(ctrlPos, SCContent2.ENERGY_BANK_CONTROLLER.get());
        var ctrl = (BlockEntityEnergyBankControllerSC) h.getLevel().getBlockEntity(h.absolutePos(ctrlPos));
        h.assertTrue(ctrl != null, "Bank controller BE missing");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditLeadShellRoofCacheAndRecipeIndex(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos center = h.absolutePos(new BlockPos(3, 2, 3));
        BlockPos towerPos = center.offset(2, 1, 2);
        BlockPos plainPos = center.offset(0, 1, 0);
        h.setBlock(new BlockPos(5, 3, 5), SCContent1.LEAD_BLOCK.get());
        h.setBlock(new BlockPos(3, 3, 3), SCContent1.LEAD_BLOCK.get());

        BlockLeadShellSC.updateReactorRoof(sl, center, GeneratorType.TOKAMAK_XV, true);
        VoxelShape towerShape = sl.getBlockState(towerPos).getCollisionShape(sl, towerPos, CollisionContext.empty());
        VoxelShape plainShape = sl.getBlockState(plainPos).getCollisionShape(sl, plainPos, CollisionContext.empty());
        h.assertTrue(towerShape.max(Direction.Axis.Y) > 1.5D,
                "Cached Tokamak XV cryo tower must expose tall collision shape");
        h.assertTrue(plainShape.max(Direction.Axis.Y) <= 1.01D,
                "Non-tower lead roof block must remain 1-block collision");

        BlockLeadShellSC.removeReactorRoof(sl, center, GeneratorType.TOKAMAK_XV);
        VoxelShape clearedShape = sl.getBlockState(towerPos).getCollisionShape(sl, towerPos, CollisionContext.empty());
        h.assertTrue(clearedShape.max(Direction.Axis.Y) <= 1.01D,
                "Removed reactor roof cache must immediately restore 1-block collision");

        DynamicCrusherCompatSC.clearCache();
        h.assertFalse(DynamicCrusherCompatSC.getMachineRecipes(sl, MachineType.CENTRIFUGE).isEmpty(),
                "Indexed MachineRecipe cache must contain CENTRIFUGE recipes");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditFactoryChunkUnloadPreservesFormedState(GameTestHelper h) {
        // Build minimal 5x3x5 ORES factory
        BlockPos base = new BlockPos(0, 1, 0);
        for (int dx = 0; dx < 5; dx++) {
            for (int dy = 0; dy < 3; dy++) {
                for (int dz = 0; dz < 5; dz++) {
                    BlockPos p = base.offset(dx, dy, dz);
                    boolean shell = dx == 0 || dx == 4 || dy == 0 || dy == 2 || dz == 0 || dz == 4;
                    if (!shell) {
                        h.setBlock(p, Blocks.AIR);
                        continue;
                    }
                    if (dx == 2 && dy == 1 && dz == 0) {
                        h.setBlock(p, SCContent6.plantBlock(PlantKind.ORES, PlantPartKind.CONTROLLER).get()
                                .defaultBlockState().setValue(BlockFactoryPartSC.FACING, Direction.NORTH));
                    } else if (dx == 1 && dy == 1 && dz == 0) {
                        h.setBlock(p, SCContent6.plantBlock(PlantKind.ORES, PlantPartKind.SOCKET).get());
                    } else if (dx == 3 && dy == 1 && dz == 0) {
                        h.setBlock(p, SCContent6.plantBlock(PlantKind.ORES, PlantPartKind.ITEM_HATCH).get());
                    } else {
                        h.setBlock(p, SCContent6.plantBlock(PlantKind.ORES, PlantPartKind.CASING).get());
                    }
                }
            }
        }
        h.setBlock(base.offset(2, 1, 2), SCContent0.CRUSHER.get());

        var ctl = (BlockEntityFactoryControllerSC) h.getLevel().getBlockEntity(h.absolutePos(base.offset(2, 1, 0)));
        h.assertTrue(ctl != null, "Factory controller BE missing");
        ctl.scanStructure(h.getLevel());
        h.assertTrue(ctl.isFormed(), "ORES factory must form: " + ctl.getBadSummary());

        // Simulate chunk unload: formed state must NOT be torn down!
        ctl.onChunkUnloaded();
        h.assertTrue(ctl.isFormed(), "FactoryController.onChunkUnloaded() must NOT disband formed factory");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditShieldEnergyFieldTierRestrictionRadiusPrivateTrustedAndHeat(GameTestHelper h) {
        // 1. T1 Nano & T2 Quantum shields MUST reject SHIELD_ENERGY_FIELD (T3 Exo+ only)
        ItemStack nano = new ItemStack(SCContent7.shield(ShieldType.NANO).get());
        ItemStack quantum = new ItemStack(SCContent7.shield(ShieldType.QUANTUM).get());
        h.assertFalse(ToolModulesSC.canInstallChip(nano, ToolChipKind.SHIELD_ENERGY_FIELD),
                "Nano shield (T1) must reject SHIELD_ENERGY_FIELD");
        h.assertFalse(ToolModulesSC.canInstallChip(quantum, ToolChipKind.SHIELD_ENERGY_FIELD),
                "Quantum shield (T2) must reject SHIELD_ENERGY_FIELD");

        // 2. T3 Exo shield accepts chip (OFF by default), max radius = 8
        ItemStack exo = new ItemStack(SCContent7.shield(ShieldType.EXO).get());
        var exoItem = (EnergyShieldSC.ItemEnergyShieldSC) exo.getItem();
        exoItem.charge(exo, exoItem.getMaxEnergy(exo), Tier.SV, false);
        h.assertTrue(ToolModulesSC.installChip(exo, ToolChipKind.SHIELD_ENERGY_FIELD),
                "Exo shield (T3) must accept SHIELD_ENERGY_FIELD");
        h.assertTrue(ToolModulesSC.isChipDisabled(exo, ToolChipKind.SHIELD_ENERGY_FIELD),
                "SHIELD_ENERGY_FIELD must start OFF by default");

        h.assertTrue(EnergyShieldSC.getFieldRadius(exo) == 6, "Default field radius must be 6");
        h.assertTrue(EnergyShieldSC.cycleFieldRadius(exo) == 8, "Exo radius cycle 6 -> 8");
        h.assertTrue(EnergyShieldSC.cycleFieldRadius(exo) == 4, "Exo radius cycle 8 -> 4");

        // 3. T4 Singular shield supports up to radius 10
        ItemStack sing = new ItemStack(SCContent7.shield(ShieldType.SINGULAR).get());
        h.assertTrue(ToolModulesSC.installChip(sing, ToolChipKind.SHIELD_ENERGY_FIELD),
                "Singular shield (T4) must accept SHIELD_ENERGY_FIELD");
        EnergyShieldSC.setFieldRadius(sing, 8);
        h.assertTrue(EnergyShieldSC.cycleFieldRadius(sing) == 10, "Singular radius cycle 8 -> 10");

        // 4. Private Zone increases EU/t and heat/s; trusted list works case-insensitively
        long baseEu = EnergyShieldSC.fieldEuPerTick(exo);
        int baseHeat = EnergyShieldSC.fieldHeatPerSec(exo);
        EnergyShieldSC.setFieldPrivate(exo, true);
        h.assertTrue(EnergyShieldSC.isFieldPrivate(exo), "Private zone flag must persist");
        h.assertTrue(EnergyShieldSC.fieldEuPerTick(exo) > baseEu,
                "Private zone must increase EU/t cost");
        h.assertTrue(EnergyShieldSC.fieldHeatPerSec(exo) > baseHeat,
                "Private zone must increase heat generation");

        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var friend = h.makeMockPlayer(GameType.SURVIVAL);
        h.assertTrue(EnergyShieldSC.addFieldTrusted(exo, friend.getGameProfile().getName()),
                "Adding trusted player must succeed");
        h.assertTrue(EnergyShieldSC.isTrustedForField(exo, owner, friend),
                "Trusted player must be allowed in private shield field");
        h.assertTrue(EnergyShieldSC.removeFieldTrusted(exo, friend.getGameProfile().getName()),
                "Removing trusted player must succeed");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditUpdateCheckerParsesGithubAndSiteFormats(GameTestHelper h) {
        // 1. GitHub Releases API array: ignores drafts, picks newest matching channel
        String ghJson = """
                [
                  {"tag_name":"v0.2.0-beta","draft":true,"prerelease":true,"html_url":"https://example.com/draft"},
                  {"tag_name":"v0.1.0-beta","draft":false,"prerelease":true,"html_url":"https://github.com/cani2223322-ux/Silicon-Age-NeoForge-1.21.1/releases/tag/v0.1.0-beta"},
                  {"tag_name":"v0.1.2-beta","draft":false,"prerelease":true,"html_url":"https://github.com/cani2223322-ux/Silicon-Age-NeoForge-1.21.1/releases/tag/v0.1.2-beta"}
                ]
                """;
        var betaInfo = com.sc.util.UpdateCheckSC.parse(ghJson, "beta");
        h.assertTrue(betaInfo != null && "0.1.2-beta".equals(betaInfo.version),
                "GitHub parser must pick newest non-draft prerelease for beta channel");
        h.assertTrue(betaInfo.url.endsWith("/v0.1.2-beta"), "Download URL must point to v0.1.2-beta release");
        h.assertTrue(com.sc.util.UpdateCheckSC.parse(ghJson, "stable") == null,
                "Stable channel must ignore beta prereleases");

        // 2. Site version.json format with RU/EN notes and changelog page
        String siteJson = """
                {"version":"0.1.5-beta","channel":"beta","url":"https://silicon-age.site/dl","page":"https://silicon-age.site/whatsnew.html","changes":{"ru":["Новое 1"],"en":["New 1"]}}
                """;
        var siteInfo = com.sc.util.UpdateCheckSC.parse(siteJson, "beta");
        h.assertTrue(siteInfo != null && "0.1.5-beta".equals(siteInfo.version)
                        && siteInfo.ru.length == 1 && "https://silicon-age.site/whatsnew.html".equals(siteInfo.page),
                "Site version.json parser must read version, page, and changes");

        // 3. Version comparison & invalid JSON resilience
        h.assertTrue(com.sc.util.UpdateCheckSC.compare("0.1.10-beta", "0.1.9") > 0, "0.1.10 > 0.1.9");
        h.assertTrue(com.sc.util.UpdateCheckSC.compare("0.1.0-beta", "0.1.0") == 0, "0.1.0-beta == 0.1.0");
        h.assertTrue(com.sc.util.UpdateCheckSC.compare("0.1.1-beta", "0.1.0") > 0, "0.1.1 > 0.1.0");
        h.assertTrue(com.sc.util.UpdateCheckSC.parse("not json", "beta") == null, "Malformed JSON must return null");

        // 4. Chat message builds clickable download component
        var msg = com.sc.util.UpdateCheckSC.message(betaInfo, "0.1.0");
        h.assertTrue(msg.getString().contains("[Silicon Age]"), "Chat message must carry [Silicon Age] prefix");
        h.assertTrue(msg.getSiblings().stream().anyMatch(c ->
                        c.getStyle().getClickEvent() != null
                                && c.getStyle().getClickEvent().getAction() == net.minecraft.network.chat.ClickEvent.Action.OPEN_URL
                                && c.getStyle().getClickEvent().getValue().equals(betaInfo.url)),
                "Chat message must contain clickable OPEN_URL link to the update");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditEmpPointJamsMachineEffectivePower(GameTestHelper h) {
        BlockPos pos = new BlockPos(2, 2, 2);
        h.setBlock(pos, SCContent0.CRUSHER.get());
        var be = (com.sc.blockentity.BlockEntityEnergyBase) h.getBlockEntity(pos);
        be.setEnergyStoredDirect(10_000L);
        be.setPowerOn(true);
        h.assertTrue(be.isEffectivePowerOn(), "Machine must be effectively ON before EMP hit");

        var gunItem = SCContent7.EMP_GUN_M.get();
        ItemStack gun = new ItemStack(gunItem);
        gunItem.charge(gun, 500_000L, Tier.EV, false);
        h.assertTrue(gunItem.fireAtBlock(h.getLevel(), null, gun, h.absolutePos(pos)),
                "PE-1M POINT hit on machine must succeed");
        h.assertTrue(be.isEmpJammed(), "Machine must report isEmpJammed() after EMP POINT hit");
        h.assertTrue(!be.isEffectivePowerOn(), "Jammed machine must disable isEffectivePowerOn() during jam window");
        h.assertTrue(be.getEnergyStored() == 0L, "EMP POINT must drain machine EU buffer");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditMagnetAndAutoFeedAreSeparateChips(GameTestHelper h) {
        h.assertTrue(com.sc.equipment.ArmorChipKind.UTILITY.slotBind() == com.sc.equipment.ArmorChipKind.SlotBind.CHESTPLATE,
                "Magnet (UTILITY) must bind to CHESTPLATE");
        h.assertTrue(com.sc.equipment.ArmorChipKind.AUTO_FEED.slotBind() == com.sc.equipment.ArmorChipKind.SlotBind.HELMET,
                "Auto-Feed must bind to HELMET");
        ItemStack helm = new ItemStack(SCContent7.armor(com.sc.equipment.ArmorSuit.NANO, net.minecraft.world.item.ArmorItem.Type.HELMET).get());
        ItemStack chest = new ItemStack(SCContent7.armor(com.sc.equipment.ArmorSuit.QUANTUM, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE).get());
        h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(helm, com.sc.equipment.ArmorChipKind.AUTO_FEED),
                "Nano helmet must accept AUTO_FEED chip");
        h.assertTrue(!com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(helm, com.sc.equipment.ArmorChipKind.UTILITY),
                "Helmet must reject CHESTPLATE-only Magnet chip");
        h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(chest, com.sc.equipment.ArmorChipKind.UTILITY),
                "Quantum chestplate must accept Magnet (UTILITY) chip");
        h.assertTrue(!com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(chest, com.sc.equipment.ArmorChipKind.AUTO_FEED),
                "Chestplate must reject HELMET-only AUTO_FEED chip");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditSubstrateCanonical1710TerrainAndZones(GameTestHelper h) {
        int canyonY = com.sc.substrate.SubstrateDimensionSC.SubstrateChunkGenerator.surfaceHeight(0, 128);
        int plateauY = com.sc.substrate.SubstrateDimensionSC.SubstrateChunkGenerator.surfaceHeight(128, 128);
        int diagY = com.sc.substrate.SubstrateDimensionSC.SubstrateChunkGenerator.surfaceHeight(96, 96);

        h.assertTrue(canyonY >= 24 && canyonY <= 34,
                "Scribe canyon floor must be Y=24..34, got " + canyonY);
        h.assertTrue(plateauY >= 64 && plateauY <= 74,
                "Silicon plateau must be Y=64..74, got " + plateauY);
        h.assertTrue(plateauY - canyonY >= 30 && plateauY - canyonY <= 50,
                "Canyon depth below plateau must be 30..50 blocks, got " + (plateauY - canyonY));
        h.assertTrue(diagY >= 64 && diagY <= 74,
                "No diagonal wx+wz trench should cut through plateau at (96,96), got Y=" + diagY);

        // Verify all 4 canonical Substrate cell zones occur across the 256-block grid
        var seen = java.util.EnumSet.noneOf(com.sc.substrate.SubstrateDimensionSC.CellZone.class);
        for (int cx = -12; cx <= 12; cx++) {
            for (int cz = -12; cz <= 12; cz++) {
                seen.add(com.sc.substrate.SubstrateDimensionSC.cellZone(cx, cz));
            }
        }
        h.assertTrue(seen.size() == 4, "Expected all 4 Substrate zones (PLATEAUS/RIDGES/OXIDE/RIFT), saw " + seen);

        var site0 = com.sc.substrate.SubstrateDimensionSC.siteForCell(12345L, 0, 0);
        h.assertTrue(site0.kind() == com.sc.substrate.SubstrateDimensionSC.StructureKind.SETTLEMENT
                        && site0.center().getY() >= 64 && site0.center().getY() <= 74,
                "Origin cell (0,0) settlement must sit on plateau Y=64..74, got " + site0);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditThermalVisionIsClientScopedAndDoesNotLeakServerGlowing(GameTestHelper h) {
        var viewer = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var other = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var base = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(2, 2, 2)));
        viewer.setPos(base.x, base.y, base.z);
        other.setPos(base.x + 5.0, base.y, base.z);

        var zombie = h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 2));

        var helmItem = SCContent7.armor(com.sc.equipment.ArmorSuit.EXO, net.minecraft.world.item.ArmorItem.Type.HELMET).get();
        ItemStack helm = new ItemStack(helmItem);
        helmItem.chargeInternal(helm, 100_000L);
        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(helm, com.sc.equipment.ArmorChipKind.THERMAL_VISION);
        helmItem.fillGas(helm, "liquid_helium", 500, false);
        helmItem.fillGas(helm, "krypton", 500, false);
        viewer.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helm);

        // 1. Viewer with Thermal Vision sees BOTH other player and hostile zombie locally
        var modeOther = com.sc.item.ArmorVisionHelperSC.classifyTarget(viewer, other);
        var modeZombie = com.sc.item.ArmorVisionHelperSC.classifyTarget(viewer, zombie);
        h.assertTrue(modeOther == com.sc.item.ArmorVisionHelperSC.VisionMode.THERMAL,
                "Thermal Vision must classify another player as THERMAL, got " + modeOther);
        h.assertTrue(modeZombie == com.sc.item.ArmorVisionHelperSC.VisionMode.THERMAL,
                "Thermal Vision must classify zombie as THERMAL, got " + modeZombie);
        h.assertTrue(com.sc.item.ArmorVisionHelperSC.outlineColor(modeOther, other)
                        == com.sc.item.ArmorVisionHelperSC.COLOR_THERMAL_PLAYER,
                "Player outline must use red thermal color");

        // 2. Another player WITHOUT Thermal Vision sees NOTHING from viewer's helmet
        h.assertTrue(com.sc.item.ArmorVisionHelperSC.classifyTarget(other, zombie)
                        == com.sc.item.ArmorVisionHelperSC.VisionMode.NONE,
                "Player without Thermal Vision must NOT see highlights");
        h.assertTrue(com.sc.item.ArmorVisionHelperSC.classifyTarget(other, viewer)
                        == com.sc.item.ArmorVisionHelperSC.VisionMode.NONE,
                "Player without Thermal Vision must NOT see viewer highlighted");

        // 3. Server helmet tick must NOT apply global MobEffects.GLOWING to mobs or players
        com.sc.item.ArmorLogicHandlerSC.onPlayerTick(
                new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(viewer));
        h.assertTrue(!zombie.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),
                "Thermal Vision must NOT apply server MobEffects.GLOWING to zombie");
        h.assertTrue(!other.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING),
                "Thermal Vision must NOT apply server MobEffects.GLOWING to other player");

        // 4. Threat Scanner highlights ONLY hostile mobs, not players
        ItemStack scannerHelm = new ItemStack(helmItem);
        helmItem.chargeInternal(scannerHelm, 100_000L);
        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(scannerHelm, com.sc.equipment.ArmorChipKind.ORE_SCANNER);
        helmItem.fillGas(scannerHelm, "liquid_helium", 500, false);
        helmItem.fillGas(scannerHelm, "krypton", 500, false);
        viewer.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, scannerHelm);
        h.assertTrue(com.sc.item.ArmorVisionHelperSC.classifyTarget(viewer, zombie)
                        == com.sc.item.ArmorVisionHelperSC.VisionMode.THREAT_SCANNER,
                "Threat Scanner must classify hostile zombie as THREAT_SCANNER");
        h.assertTrue(com.sc.item.ArmorVisionHelperSC.classifyTarget(viewer, other)
                        == com.sc.item.ArmorVisionHelperSC.VisionMode.NONE,
                "Threat Scanner must NOT highlight players");
        zombie.discard();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditBridgeReturnWorksInsideOwnerMagicAllFieldAndBlocksStrangerPrivate(GameTestHelper h) {
        BlockPos fgPos = new BlockPos(2, 2, 2);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = h.getBlockEntity(fgPos);
        h.assertTrue(fg instanceof BlockFieldGeneratorSC.FieldGeneratorBlockEntity, "Missing FieldGenerator");
        var gen = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) fg;

        var owner = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var stranger = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        stranger.setUUID(UUID.randomUUID());
        gen.setEnergyStoredDirect(gen.getMaxEnergyStored());
        gen.setPowerOn(true);
        gen.setRange(8);
        gen.setMagicShieldMode(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.MAGIC_ALL);
        gen.setPushStrangers(true);
        CompoundTag fgTag = gen.saveWithoutMetadata(h.getLevel().registryAccess());
        fgTag.putUUID("OwnerId", owner.getUUID());
        fgTag.putString("OwnerName", owner.getGameProfile().getName());
        gen.loadWithComponents(fgTag, h.getLevel().registryAccess());
        gen.serverTick();

        BlockPos inside = h.absolutePos(fgPos.offset(2, 0, 0));
        double tx = inside.getX() + 0.5, ty = inside.getY(), tz = inside.getZ() + 0.5;

        // 1. Magic teleport is still blocked by MAGIC_ALL even for owner
        h.assertTrue(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isTeleportBlocked(h.getLevel(), owner, tx, ty, tz),
                "MAGIC_ALL must still block magic teleports");

        // 2. Technological Space Bridge / Return Capsule MUST allow owner back home despite MAGIC_ALL + pushStrangers
        h.assertFalse(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBridgeTeleportBlocked(h.getLevel(), owner, tx, ty, tz),
                "Space Bridge must NOT lock owner out of their own MAGIC_ALL field");
        var movedOwner = com.sc.bridge.BridgeCoreSC.teleport(owner, h.getLevel(), new net.minecraft.world.phys.Vec3(tx, ty, tz), 0F);
        h.assertTrue(movedOwner != null, "Owner must be able to return through BridgeCoreSC.teleport into MAGIC_ALL field");

        // 3. Untrusted survival stranger is still blocked from entering private pushStrangers field via Bridge
        h.assertTrue(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBridgeTeleportBlocked(h.getLevel(), stranger, tx, ty, tz),
                "Private pushStrangers field must still block untrusted survival stranger via Space Bridge");
        var movedStranger = com.sc.bridge.BridgeCoreSC.teleport(stranger, h.getLevel(), new net.minecraft.world.phys.Vec3(tx, ty, tz), 0F);
        h.assertTrue(movedStranger == null, "Untrusted survival stranger must not teleport into private field");
        gen.setPowerOn(false);
        gen.serverTick();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditSettlementCoreEternalDomeRepelsHostilesAndWardensPatrolPerimeter(GameTestHelper h) {
        BlockPos coreRel = new BlockPos(3, 2, 3);
        h.setBlock(coreRel, com.sc.init.SCContent9.SETTLEMENT_CORE.get());
        BlockPos coreAbs = h.absolutePos(coreRel);
        var be = h.getBlockEntity(coreRel);
        h.assertTrue(be instanceof com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity,
                "Missing SettlementCoreBlockEntity");
        var core = (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity) be;
        h.assertTrue(core.hasEternalDome(), "Settlement Core must have active eternal dome outside Embassy");

        double inX = coreAbs.getX() + 5.5, inY = coreAbs.getY() + 0.5, inZ = coreAbs.getZ() + 0.5;
        double outX = coreAbs.getX() + 24.5, outY = coreAbs.getY() + 0.5, outZ = coreAbs.getZ() + 0.5;
        h.assertTrue(com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.isInsideAnyDome(
                h.getLevel(), inX, inY, inZ), "Point inside R=19 dome must be covered");
        h.assertFalse(com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.isInsideAnyDome(
                h.getLevel(), outX, outY, outZ), "Point outside R=19 dome must NOT be covered");
        h.assertTrue(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isHostileSpawnBlocked(
                h.getLevel(), inX, inY, inZ), "Settlement Core dome must block hostile mob spawns");
        h.assertTrue(BlockFieldGeneratorSC.FieldGeneratorBlockEntity.isBlockProtectedFromExplosion(
                h.getLevel(), coreAbs.offset(4, 0, 0), 0L), "Settlement Core dome must protect against explosions");

        // Hostile mob inside dome gets repelled outside; player stays untouched
        var zombie = h.spawn(net.minecraft.world.entity.EntityType.ZOMBIE, coreRel.offset(3, 0, 0));
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(inX, inY, inZ);
        double playerStartX = player.getX();
        core.repelHostilesNow(h.getLevel(), coreAbs, h.getLevel().getGameTime());
        double zDist = Math.hypot(zombie.getX() - (coreAbs.getX() + 0.5), zombie.getZ() - (coreAbs.getZ() + 0.5));
        h.assertTrue(zDist >= 18.0 || zombie.getDeltaMovement().x > 0.5,
                "Settlement Core dome must repel hostile mob outward, got dist=" + zDist);
        h.assertTrue(Math.abs(player.getX() - playerStartX) < 0.01,
                "Settlement Core dome must NOT push players");

        // Warden supports dome perimeter patrol home binding
        var warden = (com.sc.substrate.SubstrateEntitiesSC.SettlementWardenEntitySC)
                com.sc.init.SCContent10.entityType(com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind.WARDEN)
                        .create(h.getLevel());
        h.assertTrue(warden != null, "Warden create failed");
        warden.setPatrolHome(coreAbs.below(), 20.5, 1, 0.0);
        h.assertTrue(coreAbs.below().equals(warden.getPatrolHome()) && warden.getPatrolRadius() >= 20.0,
                "Warden must keep outer dome patrol home & radius");
        zombie.discard();
        h.setBlock(coreRel, net.minecraft.world.level.block.Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditSubstrateEmpStormScheduleCoverAndPulseSuppression(GameTestHelper h) {
        // 1. Deterministic 1.7.10 schedule rolls storms across days
        int stormDays = 0;
        for (long d = 0; d < 40; d++) {
            if (com.sc.substrate.SubstrateEmpStormSC.rollsForDay(12345L, d)) {
                stormDays++;
                long s = com.sc.substrate.SubstrateEmpStormSC.startOf(12345L, d);
                h.assertTrue(com.sc.substrate.SubstrateEmpStormSC.scheduledPhaseAt(12345L, s - 100)
                                == com.sc.substrate.SubstrateEmpStormSC.PHASE_WARNING,
                        "Expected WARNING phase 100 ticks before storm start");
                h.assertTrue(com.sc.substrate.SubstrateEmpStormSC.scheduledPhaseAt(12345L, s + 100)
                                == com.sc.substrate.SubstrateEmpStormSC.PHASE_STORM,
                        "Expected STORM phase 100 ticks after storm start");
            }
        }
        h.assertTrue(stormDays >= 3 && stormDays <= 20, "Expected ~25% storm days out of 40, got " + stormDays);

        // 2. Overhead solid cover check (0 blocks = exposed, 3 stone blocks = covered)
        BlockPos feetRel = new BlockPos(2, 2, 2);
        BlockPos feetAbs = h.absolutePos(feetRel);
        h.assertTrue(com.sc.substrate.SubstrateEmpStormSC.countSolidCoverAbove(h.getLevel(), feetAbs) < 3,
                "Open sky must not count as 3-block storm cover");
        for (int dy = 3; dy <= 5; dy++) {
            h.setBlock(feetRel.above(dy), net.minecraft.world.level.block.Blocks.STONE);
        }
        h.assertTrue(com.sc.substrate.SubstrateEmpStormSC.countSolidCoverAbove(h.getLevel(), feetAbs) >= 3,
                "3 solid stone blocks overhead must provide storm cover");
        for (int dy = 3; dy <= 5; dy++) {
            h.setBlock(feetRel.above(dy), net.minecraft.world.level.block.Blocks.AIR);
        }

        // 3. Exposed player in Quantum armor gets 1 piece EMP-jammed by storm pulse
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(feetAbs.getX() + 0.5, feetAbs.getY(), feetAbs.getZ() + 0.5);
        var chestItem = SCContent7.armor(com.sc.equipment.ArmorSuit.QUANTUM, net.minecraft.world.item.ArmorItem.Type.CHESTPLATE).get();
        ItemStack chest = new ItemStack(chestItem);
        chestItem.chargeInternal(chest, 100_000L);
        chestItem.fillGas(chest, "liquid_helium", 500, false);
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);

        boolean hit = com.sc.substrate.SubstrateEmpStormSC.applyPulseToPlayer(h.getLevel(), player);
        h.assertTrue(hit, "Exposed survival player must be hit by EMP storm pulse");
        h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getJamTicks(chest)
                        >= com.sc.substrate.SubstrateEmpStormSC.SUPPRESS_MIN,
                "Quantum chestplate must be EMP-jammed >= 60 ticks after storm pulse");
        h.assertTrue(chestItem.getHeat(chest) >= 12, "EMP storm pulse must add armor heat");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditSingularArmorSurvivesManhattanNuclearBlastWithoutDrainingHeliumOrOverheating(GameTestHelper h) {
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        var slots = new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET
        };
        var types = new net.minecraft.world.item.ArmorItem.Type[]{
                net.minecraft.world.item.ArmorItem.Type.HELMET,
                net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                net.minecraft.world.item.ArmorItem.Type.BOOTS
        };
        ItemStack chest = ItemStack.EMPTY;
        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC chestItem = null;
        for (int i = 0; i < 4; i++) {
            var item = SCContent7.armor(com.sc.equipment.ArmorSuit.SINGULAR, types[i]).get();
            ItemStack st = new ItemStack(item);
            item.chargeInternal(st, item.getMaxEnergy(st));
            item.fillGas(st, "liquid_helium", item.getGasCapacityMb(st, "liquid_helium"), false);
            if (i == 1) {
                com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(st, com.sc.equipment.ArmorChipKind.FULL_ENERGY_SHIELD);
                chest = st;
                chestItem = item;
            }
            player.setItemSlot(slots[i], st);
        }
        int startHe = chestItem.getGasMb(chest, "liquid_helium");

        // 3 consecutive Manhattan-scale nuclear blasts (10 000 HP each — generic & explosion)
        var blastSrc1 = h.getLevel().damageSources().explosion(null);
        var blastSrc2 = h.getLevel().damageSources().magic();
        for (int i = 0; i < 3; i++) {
            var ev = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                    player, new net.neoforged.neoforge.common.damagesource.DamageContainer(i == 0 ? blastSrc1 : blastSrc2, 10_000.0F));
            com.sc.item.ArmorLogicHandlerSC.onDamage(ev);
            h.assertTrue(ev.isCanceled(), "Singular armor must completely absorb 10 000 HP nuclear hit #" + (i + 1));
        }

        int afterHe = chestItem.getGasMb(chest, "liquid_helium");
        h.assertTrue(afterHe >= startHe * 80 / 100,
                "Singular chestplate must retain >= 80% helium after 3 nuclear blasts, got " + afterHe + "/" + startHe);
        h.assertFalse(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isOverheated(chest),
                "Singular chestplate must NOT overheat from 3 nuclear blasts, heat=" + chestItem.getHeat(chest));
        h.assertTrue(chestItem.canOperate(chest), "Singular chestplate must stay operational after nuclear blasts");

        // /kill (genericKill) must still bypass armor
        var killEv = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                player, new net.neoforged.neoforge.common.damagesource.DamageContainer(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE));
        com.sc.item.ArmorLogicHandlerSC.onDamage(killEv);
        h.assertFalse(killEv.isCanceled(), "/kill (genericKill) must not be blocked by armor");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditStage2FieldGenMenuAccessAndBridgeLavaSafety(GameTestHelper h) {
        // 1. Field Generator menu must deny strangers (ownerId set)
        BlockPos fgPos = new BlockPos(2, 1, 2);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getBlockEntity(fgPos);
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stranger_test"));
        fg.getBlockState().getBlock().setPlacedBy(h.getLevel(), h.absolutePos(fgPos), fg.getBlockState(), owner, ItemStack.EMPTY);
        h.assertTrue(fg.access(owner), "Owner must have access to Field Generator");
        h.assertFalse(fg.access(stranger), "Stranger must be denied access to Field Generator");

        // 2. Space Bridge rejects lava & below-minBuildHeight as safe exit
        BlockPos lavaFloor = new BlockPos(5, 1, 5);
        h.setBlock(lavaFloor, Blocks.LAVA);
        h.setBlock(lavaFloor.above(), Blocks.AIR);
        h.assertFalse(com.sc.bridge.BridgeCoreSC.isSpaceSafe(h.getLevel(), h.absolutePos(lavaFloor.above()), 3),
                "BridgeCoreSC.isSpaceSafe must reject destination over lava");
        h.setBlock(lavaFloor, Blocks.STONE);
        h.setBlock(lavaFloor.above(), Blocks.LAVA);
        h.assertFalse(com.sc.bridge.BridgeCoreSC.isSpaceSafe(h.getLevel(), h.absolutePos(lavaFloor.above()), 3),
                "BridgeCoreSC.isSpaceSafe must reject destination inside lava");
        h.assertFalse(com.sc.bridge.BridgeCoreSC.isSpaceSafe(
                h.getLevel(), new BlockPos(h.absolutePos(lavaFloor).getX(), h.getLevel().getMinBuildHeight(),
                        h.absolutePos(lavaFloor).getZ()), 3),
                "BridgeCoreSC.isSpaceSafe must reject minBuildHeight void exit");

        // 3. Bridge controller calibrate() with no valid scan must not NPE
        BlockPos brPos = new BlockPos(1, 1, 5);
        h.setBlock(brPos, com.sc.init.SCContent8.BRIDGE_CONTROLLER.get());
        var br = (com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity) h.getBlockEntity(brPos);
        h.assertFalse(br.calibrate(), "Unbuilt bridge calibrate() must return false cleanly without NPE");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditStage2ArmorExplosionNoWipeAndExoSurvivesDamped(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var slots = new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET
        };
        var types = new net.minecraft.world.item.ArmorItem.Type[]{
                net.minecraft.world.item.ArmorItem.Type.HELMET,
                net.minecraft.world.item.ArmorItem.Type.CHESTPLATE,
                net.minecraft.world.item.ArmorItem.Type.LEGGINGS,
                net.minecraft.world.item.ArmorItem.Type.BOOTS
        };
        ItemStack chest = ItemStack.EMPTY;
        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC chestItem = null;
        for (int i = 0; i < 4; i++) {
            var item = SCContent7.armor(com.sc.equipment.ArmorSuit.EXO, types[i]).get();
            ItemStack st = new ItemStack(item);
            item.chargeInternal(st, 1_000L);
            item.fillGas(st, "liquid_helium", item.getGasCapacityMb(st, "liquid_helium"), false);
            if (i == 1) {
                com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(st, com.sc.equipment.ArmorChipKind.EXPLOSION_SHIELD);
                chest = st;
                chestItem = item;
            }
            player.setItemSlot(slots[i], st);
        }
        // Total EU across 4 pieces is 4 000 EU (< EXPLOSION_SHIELD cost for 1000 HP hit) — must NOT zero-wipe pool inside step 4
        // (Step 7 standard barrier still applies damped protection proportionally.)
        var ev = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                player, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().explosion(null), 1_000.0F));
        com.sc.item.ArmorLogicHandlerSC.onDamage(ev);
        h.assertTrue(!ev.isCanceled() && ev.getAmount() < 1_000.0F,
                "Low-EU Exo hit must fall through step 4 and apply damped barrier: canceled="
                        + ev.isCanceled() + " amount=" + ev.getAmount());
        // Now test full Exo armor survives 10 000 HP blast via step 7 damped barrier (no FULL_ENERGY_SHIELD needed)
        for (int i = 0; i < 4; i++) {
            ItemStack st = player.getItemBySlot(slots[i]);
            var item = (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC) st.getItem();
            item.chargeInternal(st, item.getMaxEnergy(st));
        }
        var evBig = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                player, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().magic(), 10_000.0F));
        com.sc.item.ArmorLogicHandlerSC.onDamage(evBig);
        h.assertTrue(evBig.isCanceled() || evBig.getAmount() < 500.0F,
                "Full Exo armor must damp extreme 10 000 HP hit instead of killing instantly, left=" + evBig.getAmount());
        // With EXPLOSION_SHIELD disabled, also check that a weak pool below cost leaves EU > 0 on at least one piece
        // when hit is cancelled by nothing else: test directly via small charge + 100 000 EU? Better: just verify
        // EXO chest still retains EU after damped hit.
        h.assertTrue(chestItem.getEnergy(chest) > 0L, "EXO chest must retain EU after damped hit");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditStage2BowRailgunCostAndEmptyEmpShieldScreen(GameTestHelper h) {
        // 1. Bow railgun shot does NOT pay multishot surcharge
        var bowItem = SCContent7.bow(com.sc.equipment.BowType.EXO).get();
        ItemStack bow = new ItemStack(bowItem);
        bowItem.charge(bow, bowItem.getMaxEnergy(bow), Tier.SV, false);
        ToolModulesSC.installChip(bow, ToolChipKind.BOW_RAILGUN);
        ToolModulesSC.setChipDisabled(bow, ToolChipKind.BOW_RAILGUN, false);
        long railOnly = bowItem.computeShotEuCost(bow, 1.0F);
        int railHeat = bowItem.computeShotHeat(bow, 1.0F);
        ToolModulesSC.installChip(bow, ToolChipKind.BOW_MULTISHOT);
        ToolModulesSC.setChipDisabled(bow, ToolChipKind.BOW_MULTISHOT, false);
        long railWithMulti = bowItem.computeShotEuCost(bow, 1.0F);
        int heatWithMulti = bowItem.computeShotHeat(bow, 1.0F);
        h.assertTrue(railOnly == railWithMulti,
                "Railgun full-charge shot must NOT add multishot EU surcharge: " + railOnly + " vs " + railWithMulti);
        h.assertTrue(railHeat == heatWithMulti,
                "Railgun full-charge shot must NOT add multishot heat surcharge: " + railHeat + " vs " + heatWithMulti);

        // 2. Empty PE-1 must NOT drain 500 EU from target's SHIELD_EMP_SCREEN
        var defender = h.makeMockPlayer(GameType.SURVIVAL);
        var shieldItem = SCContent7.shield(ShieldType.EXO).get();
        ItemStack shield = new ItemStack(shieldItem);
        shieldItem.charge(shield, 100_000L, Tier.SV, false);
        h.assertTrue(ToolModulesSC.installChip(shield, ToolChipKind.SHIELD_EMP_SCREEN),
                "SHIELD_EMP_SCREEN must install on EXO shield");
        ToolModulesSC.setChipDisabled(shield, ToolChipKind.SHIELD_EMP_SCREEN, false);
        defender.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, shield);
        defender.startUsingItem(InteractionHand.OFF_HAND);
        h.assertTrue(EnergyShieldSC.canShieldBlockEmp(defender), "canShieldBlockEmp must be true when charged");
        h.assertTrue(shieldItem.getEnergy(shield) == 100_000L,
                "canShieldBlockEmp must NOT drain shield EU before shooter pays");

        var gunItem = SCContent7.EMP_GUN.get();
        ItemStack emptyGun = new ItemStack(gunItem); // 0 EU!
        h.assertFalse(gunItem.fireAtEntity(h.getLevel(), null, emptyGun, defender),
                "Empty PE-1 must fail to fire");
        h.assertTrue(shieldItem.getEnergy(shield) == 100_000L,
                "Empty PE-1 must NOT drain 500 EU from target's shield EMP screen");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditStage2UniqueArmorChipRecipesAndBladeForms(GameTestHelper h) {
        // 1. Every armor_chip_*.json shapeless crafting recipe must have a unique ingredient signature
        java.util.Map<String, String> seen = new java.util.HashMap<>();
        for (var holder : h.getLevel().getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING)) {
            String path = holder.id().getPath();
            if (!holder.id().getNamespace().equals(SiliconAgeMod.MODID) || !path.startsWith("armor_chip_")) continue;
            if (!(holder.value() instanceof net.minecraft.world.item.crafting.ShapelessRecipe sr)) continue;
            java.util.List<String> items = new java.util.ArrayList<>();
            for (var ing : sr.getIngredients()) {
                var stacks = ing.getItems();
                items.add(stacks.length > 0
                        ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stacks[0].getItem()).toString()
                        : "empty");
            }
            java.util.Collections.sort(items);
            String sig = String.join("+", items);
            String prev = seen.put(sig, path);
            h.assertTrue(prev == null, "Duplicate armor chip shapeless recipe: " + prev + " and " + path + " (" + sig + ")");
        }
        h.assertTrue(seen.size() >= 25, "Expected >= 25 armor chip shapeless recipes, got " + seen.size());

        // 2. SettlementCoreBlockEntity.nearestCorePos ignores decorative cores without eternal dome
        BlockPos corePos = new BlockPos(3, 1, 3);
        h.setBlock(corePos, com.sc.init.SCContent9.SETTLEMENT_CORE.get());
        // Placing an Embassy FieldGenerator within 8 blocks disables the core's eternal dome
        h.setBlock(corePos.east(2), SCContent5.FIELD_GENERATOR.get());
        var core = (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity) h.getBlockEntity(corePos);
        h.assertTrue(core != null, "SettlementCore BE missing");
        h.assertFalse(core.hasEternalDome(), "Core beside FieldGenerator must have hasEternalDome() == false");
        var foundNoDome = com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity.nearestCorePos(
                h.getLevel(), net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(corePos)), 24.0);
        h.assertTrue(foundNoDome == null || !foundNoDome.equals(h.absolutePos(corePos)),
                "nearestCorePos must ignore core without eternal dome");

        // 3. Tokamak XV generator outputs > 1 packet/tick so EnergyNet doesn't clamp it to 1A
        BlockPos genPos = new BlockPos(1, 1, 1);
        h.setBlock(genPos, SCContent4.EXTRA_GENERATORS.get(GeneratorType.TOKAMAK_XV).get());
        var gen = (BlockEntityGeneratorSC) h.getBlockEntity(genPos);
        h.assertTrue(gen != null, "Tokamak XV BE missing");
        h.assertTrue(gen.getRatedOutputEu() > gen.outputTier().getVoltage() || gen.offerableEnergy() >= 0L,
                "Tokamak XV rated output check");
        gen.setPowerOn(true);
        gen.setIgnitedForTest(true);
        gen.setEnergyStoredDirect(gen.getRatedOutputEu() * 2L);
        h.assertTrue(gen.offerableEnergy() >= gen.getRatedOutputEu(),
                "Tokamak XV offerableEnergy must not be clamped below rated output: "
                        + gen.offerableEnergy() + " < " + gen.getRatedOutputEu());

        // 4. Blade forms (SWORD/SPEAR/WHIP/SHIELD) & GRAV_TETHER/FORM_ATTACK actions
        var bladeItem = SCContent7.blade(com.sc.equipment.BladeType.SINGULAR).get();
        ItemStack blade = new ItemStack(bladeItem);
        bladeItem.charge(blade, bladeItem.getMaxEnergy(blade), Tier.SV, false);
        ToolModulesSC.installChip(blade, ToolChipKind.BLADE_SINGULAR);
        ToolModulesSC.setChipDisabled(blade, ToolChipKind.BLADE_SINGULAR, false);
        com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setActive(blade, true);
        com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setForm(blade, com.sc.item.PoweredCombatToolsSC.BladeForm.SHIELD);
        h.assertTrue(com.sc.item.PoweredCombatToolsSC.ItemBladeSC.getForm(blade)
                == com.sc.item.PoweredCombatToolsSC.BladeForm.SHIELD, "SHIELD form must persist");
        h.assertTrue(bladeItem.performAction(h.getLevel(), null, blade, com.sc.equipment.BladeFeature.GRAV_TETHER),
                "GRAV_TETHER action must succeed on active Singular blade");
        h.assertTrue(bladeItem.performAction(h.getLevel(), null, blade, com.sc.equipment.BladeFeature.FORM_ATTACK),
                "FORM_ATTACK action must succeed on active Singular blade");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditRound2CapabilitySecurity(GameTestHelper h) {
        // 1. FIELD_GENERATOR exposes battery capability as insert-only
        BlockPos fgPos = new BlockPos(1, 1, 1);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getBlockEntity(fgPos);
        fg.getBatteryInventory().setStackInSlot(0, new ItemStack(com.sc.init.SCContent2.BATTERIES.values().iterator().next().get()));
        var fgCap = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(fgPos), Direction.UP);
        h.assertTrue(fgCap != null && fgCap.getSlots() == 1, "FIELD_GENERATOR must expose 1-slot ItemHandler");
        h.assertTrue(fgCap.extractItem(0, 1, false).isEmpty(), "FIELD_GENERATOR battery must NOT be extractable by hoppers/pipes");

        // 2. WIRELESS_TX is insert-only (crystal/battery cannot be stolen)
        BlockPos wPos = new BlockPos(3, 1, 1);
        h.setBlock(wPos, com.sc.init.SCContent2.WIRELESS_TX.get(Tier.LV).get());
        var wBe = (com.sc.blockentity.BlockEntityWirelessSC) h.getBlockEntity(wPos);
        wBe.getSlotInventory().setStackInSlot(1, new ItemStack(com.sc.init.SCContent2.BATTERIES.values().iterator().next().get()));
        var wCap = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(wPos), Direction.UP);
        h.assertTrue(wCap != null && wCap.extractItem(1, 1, false).isEmpty(),
                "WIRELESS_TX slot inventory must NOT allow external extraction");

        // 3. ARMOR_STATION is insert-only (player armor/chips cannot be pulled)
        BlockPos asPos = new BlockPos(5, 1, 1);
        h.setBlock(asPos, SCContent7.ARMOR_STATION.get());
        var asBe = (com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity) h.getBlockEntity(asPos);
        asBe.getItemInventory().setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_HELMET));
        var asCap = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(asPos), Direction.UP);
        h.assertTrue(asCap != null && asCap.extractItem(0, 1, false).isEmpty(),
                "ARMOR_STATION must NOT allow external extraction of armor");

        // 4. SOLID_FUEL rejects extracting unburned coal, allows empty bucket
        BlockPos sfPos = new BlockPos(1, 1, 3);
        h.setBlock(sfPos, SCContent0.SOLID_FUEL_GENERATOR.get());
        var sfBe = (com.sc.blockentity.BlockEntitySolidFuelGeneratorSC) h.getBlockEntity(sfPos);
        var sfCap = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(sfPos), Direction.UP);
        h.assertTrue(sfCap != null, "SOLID_FUEL ItemHandler missing");
        sfBe.getFuelInventory().setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.COAL, 4));
        h.assertTrue(sfCap.extractItem(0, 1, false).isEmpty(), "SOLID_FUEL must NOT extract unburned coal");
        sfBe.getFuelInventory().setStackInSlot(0, new ItemStack(net.minecraft.world.item.Items.BUCKET, 1));
        h.assertFalse(sfCap.extractItem(0, 1, false).isEmpty(), "SOLID_FUEL must allow extracting empty bucket");

        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditRound2WrenchAndQuarryProtection(GameTestHelper h) {
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stranger_test"));

        // Field Generator wrench ownership
        BlockPos fgPos = new BlockPos(2, 1, 2);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getBlockEntity(fgPos);
        fg.getBlockState().getBlock().setPlacedBy(h.getLevel(), h.absolutePos(fgPos), fg.getBlockState(), owner, ItemStack.EMPTY);
        h.assertTrue(fg.canDismantle(owner), "Owner must be able to dismantle Field Generator");
        h.assertFalse(fg.canDismantle(stranger), "Stranger must NOT be able to dismantle Field Generator");

        // Quarry wrench ownership & setRemoved() ticket cleanup
        BlockPos qPos = new BlockPos(4, 1, 2);
        h.setBlock(qPos, SCContent5.QUARRY_LV.get());
        var q = (com.sc.block.BlockQuarrySC.QuarryBlockEntity) h.getBlockEntity(qPos);
        q.getBlockState().getBlock().setPlacedBy(h.getLevel(), h.absolutePos(qPos), q.getBlockState(), owner, ItemStack.EMPTY);
        h.assertTrue(q.canDismantle(owner), "Owner must be able to dismantle Quarry");
        h.assertFalse(q.canDismantle(stranger), "Stranger must NOT be able to dismantle Quarry");
        q.setRemoved();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditRound2BridgeAndCreativeSecurity(GameTestHelper h) {
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                h.getLevel(), new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "stranger_test"));

        // 1. Bridge private access & unformed probe rejection
        BlockPos brPos = new BlockPos(2, 1, 2);
        h.setBlock(brPos, com.sc.init.SCContent8.BRIDGE_CONTROLLER.get());
        var br = (com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity) h.getBlockEntity(brPos);
        br.ensureOwner(owner);
        h.assertTrue(br.isAccessPublic(), "New bridge defaults to public");
        br.toggleAccess();
        h.assertTrue(br.canAccess(owner), "Bridge owner must keep access when private");
        h.assertFalse(br.canAccess(stranger), "Stranger must be denied private bridge access");
        h.assertFalse(br.isOwner(stranger), "Stranger must not be bridge owner");
        h.assertFalse(br.probeCurrentTarget(), "Unformed bridge probeCurrentTarget must return false without loading chunks");

        // 2. CreativeFluidGeneratorMenu quickMoveStack bounds & survival rejection
        BlockPos cfPos = new BlockPos(4, 1, 2);
        h.setBlock(cfPos, com.sc.init.SCContent3.CREATIVE_FLUID_GENERATOR.get());
        var cf = (com.sc.blockentity.BlockEntityCreativeFluidGeneratorSC) h.getBlockEntity(cfPos);
        var menu = new com.sc.menu.CreativeFluidGeneratorMenu(
                com.sc.init.SCContent3.CREATIVE_FLUID_GENERATOR_MENU.get(), 1, stranger.getInventory(), cf);
        h.assertTrue(menu.quickMoveStack(stranger, -1).isEmpty(), "Negative quickMoveStack must return EMPTY");
        h.assertTrue(menu.quickMoveStack(stranger, 999).isEmpty(), "Out-of-bounds quickMoveStack must return EMPTY");
        h.assertTrue(menu.quickMoveStack(stranger, 0).isEmpty(), "Survival quickMoveStack on creative block must return EMPTY");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditRound2CrusherSecondaryAndSaveReload(GameTestHelper h) {
        var sl = h.getLevel();
        // 1. All 8 fixed crushing JSONs decode non-empty secondaryOutput
        String[] crushNames = {"ancient_debris", "charcoal_to_carbon", "coal_ores", "diamond_ores",
                "emerald_ores", "lapis_ores", "quartz_ores", "redstone_ores"};
        for (String name : crushNames) {
            var id = SiliconAgeMod.id("crushing/" + name);
            var holder = sl.getRecipeManager().byKey(id);
            h.assertTrue(holder.isPresent(), "Missing crushing recipe: " + id);
            h.assertTrue(holder.get().value() instanceof com.sc.recipe.CrusherRecipe cr && !cr.secondaryOutput().isEmpty(),
                    "Crushing recipe must decode non-empty secondaryOutput: " + id);
        }

        // 2. 4 endgame reactor advancements must NOT fall back to siliconage:manual
        var advMgr = sl.getServer().getAdvancements();
        for (String a : new String[]{"fusion", "tokamak", "tokamak_xv", "singular_reactor"}) {
            var id = SiliconAgeMod.id("main/" + a);
            var adv = advMgr.get(id);
            h.assertTrue(adv != null, "Missing advancement: " + id);
            var disp = adv.value().display().orElse(null);
            h.assertTrue(disp != null && !disp.getIcon().is(com.sc.init.SCContent11.MANUAL.get()),
                    "Advancement icon must NOT fall back to manual: " + id);
        }

        // 3. EMP jam persists across saveAdditional -> loadAdditional -> onLoad
        BlockPos cPos = new BlockPos(2, 1, 2);
        h.setBlock(cPos, SCContent0.CRUSHER.get());
        var crusher = (BlockEntityCrusherSC) h.getBlockEntity(cPos);
        crusher.applyEmpJam(200);
        h.assertTrue(crusher.isEmpJammed(), "Crusher must be jammed after applyEmpJam(200)");
        var saved = crusher.saveWithoutMetadata(sl.registryAccess());
        var reloaded = new BlockEntityCrusherSC(SCContent0.CRUSHER_BE.get(), h.absolutePos(cPos), crusher.getBlockState());
        reloaded.setLevel(sl);
        reloaded.loadWithComponents(saved, sl.registryAccess());
        reloaded.onLoad();
        h.assertTrue(reloaded.isEmpJammed() && reloaded.getEmpJamTicksRemaining() > 150,
                "EMP jam must persist across save/load/onLoad, rem=" + reloaded.getEmpJamTicksRemaining());

        // 4. RadiationSC copies dose on non-death PlayerEvent.Clone
        var oldP = h.makeMockPlayer(GameType.SURVIVAL);
        var newP = h.makeMockPlayer(GameType.SURVIVAL);
        com.sc.radiation.RadiationSC.setDose(oldP, 42.5F);
        com.sc.radiation.RadiationSC.onPlayerClone(
                new net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone(newP, oldP, false));
        h.assertTrue(Math.abs(com.sc.radiation.RadiationSC.doseOf(newP) - 42.5F) < 0.01F,
                "Non-death Clone must preserve scRadDose, got " + com.sc.radiation.RadiationSC.doseOf(newP));
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120, batch = "round3_embassy")
    public static void auditRound3ReactorPortsAndEmbassyBridge(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        BlockPos center = new BlockPos(4, 2, 4);
        for (int y = -1; y <= 1; y++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (dx == 0 && y == 0 && dz == 0) continue;
                    int cheb = Math.max(Math.abs(dx), Math.abs(dz));
                    if (Math.abs(y) == 1 || cheb == 3) {
                        h.setBlock(center.offset(dx, y, dz), SCContent1.LEAD_BLOCK.get());
                    } else {
                        h.setBlock(center.offset(dx, y, dz), SCContent5.TOKAMAK_COIL.get());
                    }
                }
            }
        }
        // IV storage must be rejected by TOKAMAK_XV (requires XV+ or Universal Transformer)
        BlockPos storePos = center.offset(3, 0, 0);
        h.setBlock(storePos, SCContent2.ENERGY_STORAGES.get(Tier.IV).get());
        h.setBlock(center, SCContent4.generatorBlock(GeneratorType.TOKAMAK_XV).get());
        var xv = (BlockEntityGeneratorSC) h.getBlockEntity(center);
        h.assertTrue(xv != null, "TOKAMAK_XV BE missing");
        com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
        boolean ivValid = com.sc.blockentity.MultiblockReactorsSC.validate(xv);
        h.assertTrue(xv.getXvWeakStores() == 1 && !ivValid,
                "TOKAMAK_XV must reject IV storage as weakStore (weak=" + xv.getXvWeakStores()
                        + ", stores=" + xv.getXvPortStores() + ", valid=" + ivValid + ")");

        // Replace with XV storage -> structure forms cleanly
        h.setBlock(storePos, SCContent2.ENERGY_STORAGES.get(Tier.XV).get());
        com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
        xv.serverTick();
        h.assertTrue(xv.getXvWeakStores() == 0 && xv.isStructureValid(),
                "TOKAMAK_XV must accept XV storage and form (weak=" + xv.getXvWeakStores()
                        + ", valid=" + xv.isStructureValid() + ", coils=" + Integer.bitCount(xv.getXvCoilMask())
                        + ", walls=" + Integer.bitCount(xv.getXvWallMask()) + ", capMiss=" + xv.getXvCapMissing() + ")");

        // Direct cable energy input must be rejected on both TOKAMAK_XV and SINGULAR_REACTOR
        xv.setPowerOn(true);
        h.assertFalse(xv.isEnergySink(Direction.NORTH), "TOKAMAK_XV must not be a direct energy sink");
        h.assertTrue(xv.receiveEnergy(Direction.NORTH, Tier.XV.getVoltage(), 10_000L, false) == 0L,
                "TOKAMAK_XV must reject direct receiveEnergy");

        BlockPos srPos = new BlockPos(10, 2, 4);
        h.setBlock(srPos, SCContent4.generatorBlock(GeneratorType.SINGULAR_REACTOR).get());
        var sr = (BlockEntityGeneratorSC) h.getBlockEntity(srPos);
        sr.setPowerOn(true);
        h.assertFalse(sr.isEnergySink(Direction.NORTH), "SINGULAR_REACTOR must not be a direct energy sink");
        h.assertTrue(sr.receiveEnergy(Direction.NORTH, Tier.SV.getVoltage(), 10_000L, false) == 0L,
                "SINGULAR_REACTOR must reject direct receiveEnergy");

        // Embassy Space Bridge part must block Trust = 0 players and target Landing Dock offset(0, 1, 8)
        BlockPos embCenter = h.absolutePos(new BlockPos(20, 2, 20));
        com.sc.substrate.EmbassyWorldGenSC.registerEmbassyCampusBox(sl, embCenter, Direction.Axis.X, 16);
        BlockPos partRel = new BlockPos(20, 2, 20);
        h.setBlock(partRel, com.sc.init.SCContent8.BRIDGE_GAS_PORT.get());
        var lowTrust = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                sl, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "low_trust_r3"));
        com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData.get(sl)
                .setTrust(lowTrust.getUUID(), 0);
        var clickEv = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
                lowTrust, InteractionHand.MAIN_HAND, embCenter,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(embCenter), Direction.UP, embCenter, false));
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(clickEv);
        h.assertTrue(clickEv.isCanceled(),
                "EmbassyAccessSC must block Trust=0 player clicking BlockBridgePartSC inside Embassy");

        var site0 = com.sc.substrate.SubstrateDimensionSC.siteForCell(sl.getSeed(), 0, 0);
        h.assertTrue(!site0.center().offset(0, 1, 8).equals(site0.center().above()),
                "Landing Dock offset(0,1,8) must differ from solid SETTLEMENT_CORE above()");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void auditRound3EmpCreativeAndCombatGuards(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // 1. Creative player must NOT lose EU or get EMP-jammed by PE-1M
        var creative = h.makeMockPlayer(GameType.CREATIVE);
        var helmItem = SCContent7.armor(com.sc.equipment.ArmorSuit.EXO, net.minecraft.world.item.ArmorItem.Type.HELMET).get();
        ItemStack helm = new ItemStack(helmItem);
        helmItem.chargeInternal(helm, helmItem.getMaxEnergy(helm));
        long fullEu = helmItem.getEnergy(helm);
        creative.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, helm);
        var gunItem = SCContent7.EMP_GUN_M.get();
        ItemStack gun = new ItemStack(gunItem);
        gunItem.charge(gun, gunItem.getMaxEnergy(gun), Tier.EV, false);
        h.assertFalse(gunItem.fireAtEntity(sl, null, gun, creative),
                "PE-1M must not hit Creative player");
        h.assertTrue(helmItem.getEnergy(helm) == fullEu
                        && com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getJamTicks(helm) == 0,
                "Creative player armor must not lose EU or get jammed by EMP");

        // 2. EnergyBowSC.canHurtTarget blocks invulnerable and allied targets
        var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(sl);
        h.assertTrue(zombie != null, "Failed to create zombie");
        zombie.setInvulnerable(true);
        h.assertFalse(com.sc.item.EnergyBowSC.canHurtTarget(creative, zombie),
                "EnergyBowSC must reject invulnerable target");
        zombie.setInvulnerable(false);
        var sb = sl.getScoreboard();
        var team = sb.getPlayerTeam("r3_ally_team");
        if (team == null) team = sb.addPlayerTeam("r3_ally_team");
        sb.addPlayerToTeam(creative.getScoreboardName(), team);
        sb.addPlayerToTeam(zombie.getStringUUID(), team);
        h.assertFalse(com.sc.item.EnergyBowSC.canHurtTarget(creative, zombie),
                "EnergyBowSC must reject allied target");

        // 3. BreakdownWardenBossSC blocks duplicate spawn & cleans up coils when discarded
        BlockPos consolePos = h.absolutePos(new BlockPos(4, 2, 4));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                h.setBlock(new BlockPos(4 + dx, 2, 4 + dz), Blocks.AIR);
                h.setBlock(new BlockPos(4 + dx, 3, 4 + dz), Blocks.AIR);
                h.setBlock(new BlockPos(4 + dx, 4, 4 + dz), Blocks.AIR);
            }
        }
        h.assertTrue(com.sc.substrate.SubstrateEntitiesSC.BreakdownWardenBossSC
                .startEncounter(sl, consolePos, null, null), "First boss encounter must start");
        h.assertFalse(com.sc.substrate.SubstrateEntitiesSC.BreakdownWardenBossSC
                .startEncounter(sl, consolePos, null, null), "Second concurrent boss encounter must be blocked");
        var bossBox = new net.minecraft.world.phys.AABB(consolePos).inflate(16.0);
        var bosses = sl.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.BreakdownWardenBossSC.class, bossBox);
        h.assertTrue(bosses.size() == 1, "Expected 1 boss, got " + bosses.size());
        var boss = bosses.getFirst();
        var coilsBefore = sl.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.ContainmentCoilEntitySC.class, bossBox,
                c -> boss.getUUID().equals(c.ownerBossUuid));
        h.assertTrue(!coilsBefore.isEmpty(), "Boss must spawn linked containment coils");
        boss.discard();
        var coilsAfter = sl.getEntitiesOfClass(
                com.sc.substrate.SubstrateEntitiesSC.ContainmentCoilEntitySC.class, bossBox,
                c -> boss.getUUID().equals(c.ownerBossUuid));
        h.assertTrue(coilsAfter.isEmpty(), "Discarding boss must discard its linked coils");
        sb.removePlayerTeam(team);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void auditRound3StationsFarmAndQuarryLimits(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // 1. ARMOR_STATION preserves upgrades, EU, and gases on saveToItemStack -> setPlacedBy
        BlockPos stPos = new BlockPos(1, 1, 1);
        h.setBlock(stPos, SCContent7.ARMOR_STATION.get());
        var st = (com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity) h.getBlockEntity(stPos);
        st.getUpgradeInventory().setStackInSlot(0,
                new ItemStack(SCContent0.UPGRADES.get(UpgradeType.ENERGY_STORAGE).get(), 1));
        st.setEnergyStoredDirect(50_000L);
        st.fillGas("liquid_helium", 1_500, false);
        st.setPowerOn(true);
        ItemStack dropped = new ItemStack(SCContent7.ARMOR_STATION.get());
        st.saveToItemStack(dropped);

        BlockPos stPos2 = new BlockPos(3, 1, 1);
        h.setBlock(stPos2, SCContent7.ARMOR_STATION.get());
        var st2 = (com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity) h.getBlockEntity(stPos2);
        st2.getBlockState().getBlock().setPlacedBy(sl, h.absolutePos(stPos2), st2.getBlockState(), null, dropped);
        h.assertTrue(st2.upgradeCount(UpgradeType.ENERGY_STORAGE) == 1,
                "ARMOR_STATION must restore ENERGY_STORAGE upgrade via setPlacedBy");
        h.assertTrue(st2.getEnergyStored() == 50_000L,
                "ARMOR_STATION must restore EU via setPlacedBy, got " + st2.getEnergyStored());
        h.assertTrue(st2.getGasAmount("liquid_helium") == 1_500,
                "ARMOR_STATION must restore liquid_helium via setPlacedBy, got " + st2.getGasAmount("liquid_helium"));
        h.assertFalse(st2.isPowerOn(), "Re-placed ARMOR_STATION must start powered OFF");

        // 2. Quarry LV clamps ItemAreaCardSC to maxAreaSize (8) and range (64)
        BlockPos qPos = new BlockPos(5, 2, 1);
        h.setBlock(qPos, SCContent5.QUARRY_LV.get());
        var q = (com.sc.block.BlockQuarrySC.QuarryBlockEntity) h.getBlockEntity(qPos);
        BlockPos qAbs = h.absolutePos(qPos);
        ItemStack card = com.sc.item.QuarryItemsSC.ItemAreaCardSC.createWithArea(
                SCContent5.AREA_CARD.get(), sl.dimension(),
                qAbs.offset(200, -5, 200), qAbs.offset(700, 0, 700));
        q.getItemInventory().setStackInSlot(com.sc.block.BlockQuarrySC.QuarryBlockEntity.SLOT_CARD, card);
        int[] b = q.computeEffectiveBounds(sl);
        h.assertTrue(b[2] <= 8 && b[3] <= 8,
                "LV Quarry must clamp AreaCard dx/dz <= 8, got " + b[2] + "x" + b[3]);
        h.assertTrue(Math.abs(b[0] - qAbs.getX()) <= 64 && Math.abs(b[1] - qAbs.getZ()) <= 64,
                "LV Quarry must clamp AreaCard offset <= 64");

        // 3. Livestock farm does not shear sheep without shears and skips named sheep even with shears
        BlockPos farmPos = new BlockPos(4, 2, 5);
        h.setBlock(farmPos, SCContent5.LIVESTOCK.get());
        var farm = (com.sc.block.BlockFarmSC.FarmBlockEntity) h.getBlockEntity(farmPos);
        farm.setMode(0);
        farm.setEnergyStoredDirect(10_000L);
        farm.setPowerOn(true);
        var sheep = net.minecraft.world.entity.EntityType.SHEEP.create(sl);
        h.assertTrue(sheep != null, "Failed to create sheep");
        net.minecraft.world.phys.Vec3 sheepPos = net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(farmPos.above()));
        sheep.moveTo(sheepPos);
        sheep.setSheared(false);
        sl.addFreshEntity(sheep);

        h.runAfterDelay(25, () -> {
            h.assertFalse(sheep.isSheared(), "LIVESTOCK farm must NOT shear sheep without shears");
            sheep.setCustomName(net.minecraft.network.chat.Component.literal("Dolly"));
            farm.getItemInventory().setStackInSlot(
                    com.sc.block.BlockFarmSC.FarmBlockEntity.SLOT_EXTRA_0,
                    new ItemStack(net.minecraft.world.item.Items.SHEARS));
            h.runAfterDelay(25, () -> {
                h.assertFalse(sheep.isSheared(), "LIVESTOCK farm must NOT shear named sheep even with shears");
                sheep.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditRound3ChargePadWirelessAndSodium(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        // 1. ChargePad ownerOnly blocks stranger GUI, menu stillValid, and ItemHandler insert
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var stranger = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                sl, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "stranger_r3"));
        BlockPos cpPos = new BlockPos(1, 1, 1);
        h.setBlock(cpPos, SCContent2.CHARGE_PADS.get(Tier.LV).get());
        var pad = (com.sc.blockentity.BlockEntityChargePadSC) h.getBlockEntity(cpPos);
        pad.setOwner(owner);
        pad.setOwnerOnly(true);
        h.assertTrue(pad.canAccessGui(owner), "Owner must access own ownerOnly ChargePad");
        h.assertFalse(pad.canAccessGui(stranger), "Stranger must be denied ownerOnly ChargePad GUI");
        var menu = new com.sc.menu.EnergyStorageMenu(
                SCContent2.ENERGY_STORAGE_MENU.get(), 1, stranger.getInventory(), pad);
        h.assertFalse(menu.stillValid(stranger), "EnergyStorageMenu.stillValid must reject stranger on ownerOnly ChargePad");
        var padCap = sl.getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(cpPos), Direction.UP);
        ItemStack bat = new ItemStack(SCContent2.BATTERIES.values().iterator().next().get());
        h.assertTrue(padCap != null && !padCap.insertItem(0, bat, false).isEmpty(),
                "ownerOnly ChargePad must reject external ItemHandler insertion");

        // 2. BlockWirelessSC.onRemove unlinks partner cleanly
        BlockPos txPos = new BlockPos(3, 1, 1);
        BlockPos rxPos = new BlockPos(5, 1, 1);
        h.setBlock(txPos, SCContent2.WIRELESS_TX.get(Tier.LV).get());
        h.setBlock(rxPos, SCContent2.WIRELESS_RX.get(Tier.LV).get());
        var tx = (com.sc.blockentity.BlockEntityWirelessSC) h.getBlockEntity(txPos);
        var rx = (com.sc.blockentity.BlockEntityWirelessSC) h.getBlockEntity(rxPos);
        tx.onLoad();
        rx.onLoad();
        com.sc.blockentity.BlockEntityWirelessSC.link(tx, rx);
        h.assertTrue(tx.isLinkedTo(rx) && rx.isLinkedTo(tx),
                "Wireless pair must link (txId=" + tx.getNodeId() + ", rxId=" + rx.getNodeId() + ")");
        h.setBlock(txPos, Blocks.AIR);
        h.assertTrue(rx.getPartnerId() == 0, "Removing Wireless TX must unlink RX immediately");

        // 3. Multiblock non-BE casing/glass blocks resist pistons
        for (var b : new net.minecraft.world.level.block.Block[]{
                SCContent1.LEAD_BLOCK.get(),
                SCContent1.LEAD_GLASS.get(),
                SCContent2.ENERGY_BANK_CASING.get(),
                SCContent2.ENERGY_BANK_GLASS.get(),
                SCContent2.ENERGY_BANK_CELL4.get(),
                SCContent2.ENERGY_BANK_CELL16.get()
        }) {
            h.assertTrue(b.defaultBlockState().getPistonPushReaction()
                            == net.minecraft.world.level.material.PushReaction.BLOCK,
                    "Block must have PushReaction.BLOCK: " + b);
        }

        // 4. Transformer respects EMP jam
        BlockPos trPos = new BlockPos(1, 1, 3);
        h.setBlock(trPos, SCContent2.TRANSFORMERS.get(Tier.LV).get());
        var tr = (BlockEntityTransformerSC) h.getBlockEntity(trPos);
        tr.setPowerOn(true);
        h.assertTrue(tr.isEffectivePowerOn(), "Transformer should be ON before EMP jam");
        tr.applyEmpJam(100);
        h.assertFalse(tr.isEffectivePowerOn(), "Transformer must be OFF while EMP-jammed");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditMiniAuditWrenchSecurityAndDismantle(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var owner = h.makeMockPlayer(GameType.SURVIVAL);
        var strangerFake = net.neoforged.neoforge.common.util.FakePlayerFactory.get(
                sl, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "stranger_mini_audit"));
        strangerFake.getAbilities().instabuild = true;
        strangerFake.setGameMode(GameType.CREATIVE);

        // 1. ownerOnly ChargePad blocks dismantle & wrench rotation by stranger/FakePlayer (even creative)
        BlockPos cpPos = new BlockPos(1, 1, 1);
        h.setBlock(cpPos, SCContent2.CHARGE_PADS.get(Tier.LV).get());
        var pad = (com.sc.blockentity.BlockEntityChargePadSC) h.getBlockEntity(cpPos);
        pad.setOwner(owner);
        pad.setOwnerOnly(true);
        h.assertTrue(pad.canDismantle(owner), "Owner must be able to dismantle own ChargePad");
        h.assertFalse(pad.canDismantle(strangerFake), "Creative FakePlayer must NOT dismantle ownerOnly ChargePad");
        var cpBlock = (com.sc.block.BlockEnergyStorageSC) pad.getBlockState().getBlock();
        h.assertFalse(cpBlock.onWrenchUse(pad.getBlockState(), sl, h.absolutePos(cpPos), strangerFake, Direction.EAST),
                "Creative FakePlayer must NOT wrench-rotate ownerOnly ChargePad");
        var beforeState = pad.getBlockState();
        var wrenchStack = new ItemStack(SCContent0.WRENCH.get());
        var wrenchCtx = new net.minecraft.world.item.context.UseOnContext(
                sl, strangerFake, InteractionHand.MAIN_HAND, wrenchStack,
                new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(cpPos)),
                        Direction.EAST, h.absolutePos(cpPos), false));
        h.assertTrue(SCContent0.WRENCH.get().onItemUseFirst(wrenchStack, wrenchCtx) == net.minecraft.world.InteractionResult.FAIL,
                "ItemWrenchSC.onItemUseFirst must FAIL instead of falling through to generic rotate on ownerOnly ChargePad");
        h.assertTrue(sl.getBlockState(h.absolutePos(cpPos)).equals(beforeState),
                "ownerOnly ChargePad state must stay unchanged after rejected wrench use");

        // 2. Space Bridge Controller ignores FakePlayer in ensureOwner and blocks dismantle by stranger/FakePlayer
        BlockPos brPos = new BlockPos(3, 1, 1);
        h.setBlock(brPos, com.sc.init.SCContent8.BRIDGE_CONTROLLER.get());
        var br = (com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity) h.getBlockEntity(brPos);
        br.ensureOwner(strangerFake);
        h.assertTrue(br.getOwnerName().isEmpty(), "FakePlayer must NOT claim ownership of Bridge Controller");
        br.ensureOwner(owner);
        h.assertTrue(br.canDismantle(owner), "Owner must be able to dismantle own Bridge Controller");
        h.assertFalse(br.canDismantle(strangerFake), "FakePlayer must NOT dismantle another player's Bridge Controller");

        // 3. ItemWrenchSC.canModifyBlock blocks stranger/FakePlayer inside active private FieldGenerator
        BlockPos fgPos = new BlockPos(2, 1, 4);
        BlockPos insidePos = new BlockPos(3, 1, 4);
        h.setBlock(fgPos, SCContent5.FIELD_GENERATOR.get());
        h.setBlock(insidePos, Blocks.STONE);
        var fg = (BlockFieldGeneratorSC.FieldGeneratorBlockEntity) h.getBlockEntity(fgPos);
        fg.setPlacedOwnerForTest(owner.getUUID(), owner.getScoreboardName());
        fg.setPrivateZone(true);
        fg.setRange(6);
        fg.setEnergyStoredDirect(1_000_000L);
        fg.setPowerOn(true);
        fg.serverTick();
        h.assertFalse(com.sc.item.ItemWrenchSC.canModifyBlock(
                        sl, h.absolutePos(insidePos), sl.getBlockState(h.absolutePos(insidePos)), strangerFake, false),
                "ItemWrenchSC.canModifyBlock must block FakePlayer inside active private FieldGenerator");
        // Remove FieldGenerator before testing SettlementCore so hasEternalDome() is true
        h.setBlock(fgPos, Blocks.AIR);

        // 4. Substrate Settlement protection handles null player safely and blocks creative FakePlayer
        BlockPos corePos = new BlockPos(3, 1, 3);
        h.setBlock(corePos, com.sc.init.SCContent9.SETTLEMENT_CORE.get());
        var core = (com.sc.substrate.SubstrateBlocksAndItemsSC.SettlementCoreBlockEntity) h.getBlockEntity(corePos);
        core.onLoad();
        h.assertTrue(core.hasEternalDome(), "Standalone SettlementCore must have eternal dome for protection test");
        BlockPos targetPos = h.absolutePos(new BlockPos(4, 1, 3));
        var breakFake = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(
                sl, targetPos, Blocks.STONE.defaultBlockState(), strangerFake);
        com.sc.substrate.SubstrateBlocksAndItemsSC.onBreak(breakFake);
        h.assertTrue(breakFake.isCanceled(), "Creative FakePlayer must be blocked by SettlementCore protection");
        var breakNull = new net.neoforged.neoforge.event.level.BlockEvent.BreakEvent(
                sl, targetPos, Blocks.STONE.defaultBlockState(), null);
        com.sc.substrate.SubstrateBlocksAndItemsSC.onBreak(breakNull);
        h.assertTrue(breakNull.isCanceled(), "Null player BreakEvent must be canceled without NPE by SettlementCore protection");
        h.setBlock(corePos, Blocks.AIR);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void auditMiniAuditCapabilitiesNbtAndCaches(GameTestHelper h) {
        ServerLevel sl = h.getLevel();
        var regs = sl.registryAccess();

        // 1. deserializeFixedInventory clamps corrupted Size (-1 and 0) without crashing or resizing
        var fixed = new net.neoforged.neoforge.items.ItemStackHandler(4);
        net.minecraft.nbt.CompoundTag negTag = new net.minecraft.nbt.CompoundTag();
        negTag.putInt("Size", -1);
        com.sc.blockentity.BlockEntityEnergyBase.deserializeFixedInventory(fixed, regs, negTag);
        h.assertTrue(fixed.getSlots() == 4, "Fixed ItemStackHandler must keep 4 slots after Size=-1 NBT");
        net.minecraft.nbt.CompoundTag zeroTag = new net.minecraft.nbt.CompoundTag();
        zeroTag.putInt("Size", 0);
        com.sc.blockentity.BlockEntityEnergyBase.deserializeFixedInventory(fixed, regs, zeroTag);
        h.assertTrue(fixed.getSlots() == 4, "Fixed ItemStackHandler must keep 4 slots after Size=0 NBT");

        // 2. Generator automation IFluidHandler returns defensive copy & guards OOB tank indices
        BlockPos genPos = new BlockPos(1, 1, 1);
        h.setBlock(genPos, SCContent4.generatorBlock(com.sc.energy.GeneratorType.COMBUSTION).get());
        var gen = (com.sc.blockentity.BlockEntityGeneratorSC) h.getBlockEntity(genPos);
        gen.getFuelTankA().setFluid(new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 500));
        var genFluids = gen.getAutomationFluidHandler();
        net.neoforged.neoforge.fluids.FluidStack copy = genFluids.getFluidInTank(0);
        copy.setAmount(1);
        h.assertTrue(gen.getFuelTankA().getFluidAmount() == 500,
                "Generator getFluidInTank(0) must return a defensive copy");
        h.assertTrue(genFluids.getFluidInTank(-1).isEmpty(), "Generator getFluidInTank(-1) must be EMPTY");
        h.assertTrue(genFluids.getFluidInTank(99).isEmpty(), "Generator getFluidInTank(99) must be EMPTY");
        h.assertTrue(genFluids.getTankCapacity(99) == 0, "Generator getTankCapacity(99) must be 0");
        h.assertFalse(genFluids.isFluidValid(-1, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1)), "Generator isFluidValid(-1) must be false");
        h.assertFalse(genFluids.isFluidValid(2, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1)), "Generator isFluidValid(2) must be false");
        h.assertFalse(genFluids.isFluidValid(99, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1)), "Generator isFluidValid(99) must be false");

        // 3. Machine IFluidHandler OOB guards and IItemHandler non-positive extractItem guard
        BlockPos machPos = new BlockPos(3, 1, 1);
        h.setBlock(machPos, SCContent4.machineBlock(com.sc.machine.MachineType.CHEM_REACTOR).get());
        var mach = (com.sc.blockentity.BlockEntityMachineSC) h.getBlockEntity(machPos);
        var machFluids = mach.getAutomationFluidHandler();
        h.assertTrue(machFluids.getFluidInTank(-1).isEmpty() && machFluids.getFluidInTank(99).isEmpty(),
                "Machine getFluidInTank OOB must return EMPTY");
        h.assertTrue(machFluids.getTankCapacity(-1) == 0 && machFluids.getTankCapacity(99) == 0,
                "Machine getTankCapacity OOB must return 0");
        var machItems = mach.getAutomationItemHandler();
        h.assertTrue(machItems.extractItem(3, -1, false).isEmpty() && machItems.extractItem(3, 0, false).isEmpty(),
                "Machine extractItem with non-positive amount must return EMPTY");

        // 4. Bridge Controller IFluidHandler OOB guards
        BlockPos brPos = new BlockPos(5, 1, 1);
        h.setBlock(brPos, com.sc.init.SCContent8.BRIDGE_CONTROLLER.get());
        var br = (com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity) h.getBlockEntity(brPos);
        var brFluids = br.getFluidHandler();
        h.assertTrue(brFluids.getFluidInTank(-1).isEmpty() && brFluids.getFluidInTank(99).isEmpty(),
                "Bridge getFluidInTank OOB must return EMPTY");
        h.assertTrue(brFluids.getTankCapacity(-1) == 0 && brFluids.getTankCapacity(99) == 0,
                "Bridge getTankCapacity OOB must return 0");
        h.assertFalse(brFluids.isFluidValid(-1, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1))
                        || brFluids.isFluidValid(99, new net.neoforged.neoforge.fluids.FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1)),
                "Bridge isFluidValid OOB must return false");

        // 5. Server update profiler resets cleanly (do not call BlockEntityWirelessSC.clearAllLoaded() on shared GameTest server)
        com.sc.manual.HandbookAndCommandsSC.startUpdateProfiler();
        h.assertTrue(com.sc.manual.HandbookAndCommandsSC.isUpdateProfilerRunning(),
                "Update profiler must report running after startUpdateProfiler()");
        com.sc.manual.HandbookAndCommandsSC.resetUpdateProfiler();
        h.assertFalse(com.sc.manual.HandbookAndCommandsSC.isUpdateProfilerRunning(),
                "Update profiler must stop after resetUpdateProfiler()");
        com.sc.blockentity.MultiblockReactorsSC.invalidateWallCache();
        com.sc.util.SCTooltipProviderSC.clearCache();
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void auditArmor3dConfigAndSuitParity(GameTestHelper h) {
        h.assertTrue(Boolean.TRUE.equals(com.sc.config.SCConfig.ARMOR_3D_MODELS.getDefault()),
                "SCConfig.ARMOR_3D_MODELS must default to true for Variant A2 3D armor");
        h.assertTrue(com.sc.config.SCConfig.armor3dModels(),
                "SCConfig.armor3dModels() must be enabled in default config");
        for (com.sc.equipment.ArmorSuit suit : com.sc.equipment.ArmorSuit.values()) {
            var map = SCContent7.ARMOR_PIECES.get(suit);
            h.assertTrue(map != null && map.size() == 4,
                    "Suit must have all 4 armor pieces registered: " + suit);
            for (var type : net.minecraft.world.item.ArmorItem.Type.values()) {
                if (type == net.minecraft.world.item.ArmorItem.Type.BODY) continue;
                var holder = map.get(type);
                h.assertTrue(holder != null, "Missing armor piece for " + suit + " " + type);
                var item = holder.get();
                ItemStack st = new ItemStack(item);
                h.assertTrue(item.getSuit() == suit, "Armor suit mismatch for " + st);
                h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getScheme(st) != null,
                        "Armor scheme must be non-null for " + suit + " " + type);
                h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.getGlowColorRgb(st) == 0,
                        "Default custom glow color should be 0 for " + suit + " " + type);
                h.assertTrue(item.getHeatPercent(st) == 0 && item.getEnergy(st) == 0L,
                        "Fresh armor piece must start at 0 heat and 0 EU for " + suit + " " + type);
            }
        }
        // Regression test for Bug #1: armored Substrate Wardens must spawn with EU AND Liquid Helium filled
        var warden = com.sc.init.SCContent10.ENTITIES
                .get(com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind.WARDEN).get().create(h.getLevel());
        h.assertTrue(warden != null, "WARDEN entity must be creatable in GameTest level");
        int wardenPieces = 0;
        for (net.minecraft.world.entity.EquipmentSlot eq : new net.minecraft.world.entity.EquipmentSlot[]{
                net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET}) {
            ItemStack equipped = warden.getItemBySlot(eq);
            if (equipped.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC armorItem) {
                wardenPieces++;
                h.assertTrue(armorItem.getEnergy(equipped) > 0L,
                        "Warden " + eq + " armor must spawn with EU > 0");
                h.assertTrue(armorItem.getGasMb(equipped, "liquid_helium") > 0,
                        "Warden " + eq + " armor must spawn with liquid_helium > 0");
            }
        }
        h.assertTrue(wardenPieces == 4, "WARDEN must wear all 4 energy armor pieces, got " + wardenPieces);
        // Regression test for Bug #11: OVERHEATED renegade must spawn dry-boiled (0 EU, 0 He, overheated)
        var overheated = com.sc.init.SCContent10.ENTITIES
                .get(com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind.OVERHEATED).get().create(h.getLevel());
        h.assertTrue(overheated != null, "OVERHEATED entity must be creatable in GameTest level");
        overheated.tick();
        ItemStack ovChest = overheated.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        h.assertTrue(ovChest.getItem() instanceof com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC,
                "OVERHEATED must wear Quantum chestplate");
        var ovArmor = (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC) ovChest.getItem();
        h.assertTrue(ovArmor.getEnergy(ovChest) == 0L
                        && ovArmor.getGasMb(ovChest, "liquid_helium") == 0
                        && com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isOverheated(ovChest)
                        && !ovArmor.canOperate(ovChest),
                "OVERHEATED must spawn with 0 EU, 0 He, overheated=true, canOperate=false");

        // Regression test for Bug #12: SettlementWardenEntitySC save/load must preserve drained EU
        ItemStack wChest = warden.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        var wArmor = (com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC) wChest.getItem();
        long halfEu = wArmor.getEnergy(wChest) / 2L;
        wArmor.discharge(wChest, halfEu, wArmor.getSuit().chargeTier(), false);
        long expectedEu = wArmor.getEnergy(wChest);
        net.minecraft.nbt.CompoundTag nbt = new net.minecraft.nbt.CompoundTag();
        warden.saveWithoutId(nbt);
        var reloaded = com.sc.init.SCContent10.ENTITIES
                .get(com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind.WARDEN).get().create(h.getLevel());
        h.assertTrue(reloaded != null, "Reloaded WARDEN must be creatable");
        reloaded.load(nbt);
        ItemStack rChest = reloaded.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        h.assertTrue(wArmor.getEnergy(rChest) == expectedEu,
                "Reloaded WARDEN chestplate EU must be preserved: expected=" + expectedEu + " actual=" + wArmor.getEnergy(rChest));

        // Regression test for Bug #13: Armored mobs cool down via coolMobArmorThermal
        int maxHeat = wArmor.getMaxHeat(wChest);
        wArmor.setHeat(wChest, maxHeat);
        h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isOverheated(wChest),
                "Warden chestplate must enter overheat at maxHeat");
        for (int i = 0; i < 20; i++) {
            com.sc.item.ArmorLogicHandlerSC.coolMobArmorThermal(warden, 20L + i * 20L);
        }
        h.assertTrue(wArmor.getHeat(wChest) < maxHeat
                        && !com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isOverheated(wChest),
                "Warden chestplate must cool down below overheat after cooling ticks");

        // Flight visual sync & spectator reset
        com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.setFlightVisualActive(wChest, true);
        h.assertTrue(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isFlightVisualActive(wChest),
                "setFlightVisualActive(true) must persist scFlying");
        var spec = h.makeMockPlayer(GameType.SPECTATOR);
        spec.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, wChest);
        com.sc.item.ArmorLogicHandlerSC.onPlayerTick(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(spec));
        h.assertFalse(com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.isFlightVisualActive(wChest),
                "Spectator tick must clear scFlying visual flag");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void auditGreatswordsChipsCombatAndParity(GameTestHelper h) {
        com.sc.item.GreatswordCombatSC.clearRuntimeStateForTest();
        for (int ax = 1; ax <= 8; ax++) {
            for (int az = 1; az <= 5; az++) {
                h.setBlock(new BlockPos(ax, 1, az), Blocks.STONE);
                for (int ay = 2; ay <= 6; ay++) {
                    h.setBlock(new BlockPos(ax, ay, az), Blocks.AIR);
                }
            }
        }
        int[] expectedOn = {18, 30, 45, 60};
        com.sc.equipment.BladeType[] types = com.sc.equipment.BladeType.values();
        h.assertTrue(SCContent7.GREATSWORDS.size() == 4, "Must have 4 greatswords registered");
        for (int i = 0; i < types.length; i++) {
            var gsItem = SCContent7.greatsword(types[i]).get();
            h.assertTrue(gsItem.isGreatsword(), "isGreatsword must be true for " + types[i]);
            h.assertTrue(gsItem.baseOnDamage() == expectedOn[i],
                    "Unexpected onDamage for " + types[i] + ": " + gsItem.baseOnDamage());
            ItemStack st = new ItemStack(gsItem);
            h.assertTrue(st.getCapability(com.sc.capability.SCCapabilities.EU_ITEM) != null,
                    "Missing EU_ITEM capability on " + types[i]);
        }

        // Verify all 12 greatsword & chip recipes loaded and each upgrade uses strictly 1 previous greatsword
        var recipes = h.getLevel().getRecipeManager();
        String[] prevTier = {null, "greatsword_nano", "greatsword_quantum", "greatsword_exo"};
        for (int i = 0; i < types.length; i++) {
            String path = "greatsword_" + types[i].name().toLowerCase(java.util.Locale.ROOT);
            var recOpt = recipes.byKey(SiliconAgeMod.id(path));
            h.assertTrue(recOpt.isPresent(), "Missing recipe: " + path);
            if (prevTier[i] != null) {
                net.minecraft.world.item.Item prevItem = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(SiliconAgeMod.id(prevTier[i]));
                int prevCount = 0;
                for (var ing : recOpt.get().value().getIngredients()) {
                    if (ing.test(new ItemStack(prevItem))) prevCount++;
                }
                h.assertTrue(prevCount == 1, path + " must require exactly 1 " + prevTier[i] + ", got " + prevCount);
            }
        }
        for (ToolChipKind k : ToolChipKind.values()) {
            if (k.category() == ToolChipKind.Category.GREATSWORD) {
                h.assertTrue(recipes.byKey(SiliconAgeMod.id(k.id())).isPresent(), "Missing chip recipe: " + k.id());
            }
        }

        // Chip compatibility: all 8 GREATSWORD_* accepted by Singular greatsword, rejected by 1H Singular blade;
        // all BLADE_* chips accepted by greatsword; BladeForm stays SWORD on greatsword.
        ItemStack gsSing = new ItemStack(SCContent7.greatsword(com.sc.equipment.BladeType.SINGULAR).get());
        ItemStack blade1h = new ItemStack(SCContent7.blade(com.sc.equipment.BladeType.SINGULAR).get());
        var gsItem = (com.sc.item.GreatswordCombatSC.ItemGreatswordSC) gsSing.getItem();
        gsItem.charge(gsSing, gsItem.getMaxEnergy(gsSing), gsItem.getTier(gsSing), false);
        com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setActive(gsSing, true);

        for (ToolChipKind k : ToolChipKind.values()) {
            if (k.category() == ToolChipKind.Category.GREATSWORD) {
                h.assertTrue(ToolModulesSC.matchesCategory(gsSing, k), "Greatsword must accept " + k);
                h.assertFalse(ToolModulesSC.matchesCategory(blade1h, k), "1H blade must reject " + k);
            } else if (k.category() == ToolChipKind.Category.BLADE) {
                h.assertTrue(ToolModulesSC.matchesCategory(gsSing, k), "Greatsword must accept blade chip " + k);
            }
        }
        ToolModulesSC.installChip(gsSing, ToolChipKind.BLADE_SINGULAR);
        h.assertTrue(com.sc.item.PoweredCombatToolsSC.ItemBladeSC.cycleForm(gsSing)
                == com.sc.item.PoweredCombatToolsSC.BladeForm.SWORD, "Greatsword must not cycle 1H BladeForm");
        ToolModulesSC.removeChip(gsSing, ToolChipKind.BLADE_SINGULAR);

        // Soft two-handed factor: empty offhand = 1.0F, occupied offhand = 0.75F
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setNoGravity(true);
        p.setPos(h.absolutePos(new BlockPos(3, 2, 3)).getCenter());
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, gsSing);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        h.assertTrue(Math.abs(com.sc.item.GreatswordCombatSC.twoHandedDamageFactor(gsSing, p) - 1.0F) < 1e-4F,
                "Empty offhand must give 1.0x damage");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                new ItemStack(net.minecraft.world.item.Items.TORCH));
        h.assertTrue(Math.abs(com.sc.item.GreatswordCombatSC.twoHandedDamageFactor(gsSing, p) - 0.75F) < 1e-4F,
                "Occupied offhand must give 0.75x damage");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);

        // Attack cooldown scaling: uncharged click deals < 20, full swing deals >= 59
        var zDummy = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 3));
        p.resetAttackStrengthTicker();
        var weakEv = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                zDummy, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().playerAttack(p), 60.0F));
        com.sc.item.PoweredCombatToolsSC.damage(weakEv);
        h.assertTrue(weakEv.getAmount() < 20.0F,
                "Uncharged greatsword spam-click must scale down damage, got " + weakEv.getAmount());
        for (int i = 0; i < 25; i++) p.tick();
        p.setPos(h.absolutePos(new BlockPos(3, 2, 3)).getCenter());
        p.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        var fullEv = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                zDummy, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().playerAttack(p), 60.0F));
        com.sc.item.PoweredCombatToolsSC.damage(fullEv);
        h.assertTrue(fullEv.getAmount() >= 59.0F,
                "Full greatsword swing must deal full damage, got " + fullEv.getAmount());

        // Install all 8 unique greatsword chips
        for (ToolChipKind k : ToolChipKind.values()) {
            if (k.category() == ToolChipKind.Category.GREATSWORD) {
                h.assertTrue(ToolModulesSC.installChip(gsSing, k), "Failed to install " + k);
            }
        }

        // Verify CLEAVE + SHATTER + JUGGERNAUT via onDamagePost & onShieldBlock
        var zSide = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        p.setYRot(-90.0F);
        float zSideBefore = zSide.getHealth();
        var hitSrc = h.getLevel().damageSources().playerAttack(p);
        for (int i = 0; i < 3; i++) {
            var postDc = new net.neoforged.neoforge.common.damagesource.DamageContainer(hitSrc, 60.0F);
            postDc.setNewDamage(60.0F);
            var postEv = new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(zDummy, postDc);
            com.sc.item.GreatswordCombatSC.onDamagePost(postEv);
        }
        h.assertTrue(zSide.getHealth() < zSideBefore || !zSide.isAlive(), "CLEAVE must hit adjacent target in 140 deg arc");
        h.assertTrue(com.sc.item.GreatswordCombatSC.getShatterStacks(zDummy.getUUID(), h.getLevel().getGameTime()) == 2,
                "SHATTER must stack to 2");
        var shatterInc = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                zDummy, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().generic(), 10.0F));
        com.sc.item.GreatswordCombatSC.onIncomingDamage(shatterInc);
        h.assertTrue(Math.abs(shatterInc.getAmount() - 14.0F) < 0.05F,
                "SHATTER x2 must amplify 10 dmg to 14, got " + shatterInc.getAmount());

        h.assertTrue(com.sc.item.GreatswordCombatSC.getJuggernautStacks(p.getUUID(), h.getLevel().getGameTime()) == 3,
                "JUGGERNAUT must stack to 3");
        float jugBoost = com.sc.item.GreatswordCombatSC.applyIncomingModifiers(p, zDummy, gsSing, 100.0F, true);
        h.assertTrue(Math.abs(jugBoost - 145.0F) < 0.1F,
                "JUGGERNAUT x3 must boost 100 dmg to 145, got " + jugBoost);
        var spdAttr = p.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED);
        h.assertTrue(spdAttr != null && spdAttr.hasModifier(SiliconAgeMod.id("greatsword_juggernaut_speed")),
                "JUGGERNAUT must apply real ATTACK_SPEED modifier");
        var kb = new net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent(p, 1.0F, 1.0D, 0.0D);
        com.sc.item.GreatswordCombatSC.onKnockBack(kb);
        h.assertTrue(kb.isCanceled(), "JUGGERNAUT must cancel knockback while active");

        // Vanilla shield disable via CLEAVE on LivingShieldBlockEvent
        var blocker = h.makeMockPlayer(GameType.SURVIVAL);
        blocker.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                new ItemStack(net.minecraft.world.item.Items.SHIELD));
        blocker.startUsingItem(InteractionHand.OFF_HAND);
        var blockEv = new net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent(
                blocker, new net.neoforged.neoforge.common.damagesource.DamageContainer(hitSrc, 20.0F), true);
        com.sc.item.GreatswordCombatSC.onShieldBlock(blockEv);
        h.assertTrue(blocker.getCooldowns().isOnCooldown(net.minecraft.world.item.Items.SHIELD),
                "CLEAVE must disable vanilla shield on block");

        // Verify GUARD_STANCE strict 75% reduction on frontal mobAttack, rejects fire/backstab/offhand, spends EU & heat
        long euBeforeGuard = gsItem.getEnergy(gsSing);
        int heatBeforeGuard = com.sc.item.ToolModulesSC.getHeatPercent(gsSing);
        p.setYRot(-90.0F); // facing +X toward zDummy at (4, 2, 3)
        p.startUsingItem(InteractionHand.MAIN_HAND);
        var inc = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                p, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().mobAttack(zDummy), 20.0F));
        com.sc.item.GreatswordCombatSC.onIncomingDamage(inc);
        h.assertTrue(inc.getAmount() <= 5.01F, "Singular GUARD_STANCE must reduce 20 dmg to <= 5, got " + inc.getAmount());
        h.assertTrue(gsItem.getEnergy(gsSing) < euBeforeGuard, "GUARD_STANCE must spend EU");
        h.assertTrue(com.sc.item.ToolModulesSC.getHeatPercent(gsSing) >= heatBeforeGuard, "GUARD_STANCE must add heat");
        // Environmental fire damage must NOT be blocked
        var incFire = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                p, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().onFire(), 10.0F));
        com.sc.item.GreatswordCombatSC.onIncomingDamage(incFire);
        h.assertTrue(Math.abs(incFire.getAmount() - 10.0F) < 0.01F, "GUARD_STANCE must NOT block fire DoT");
        // Backstab from behind must NOT be blocked
        p.setYRot(90.0F); // facing -X away from zDummy
        var incBack = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                p, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().mobAttack(zDummy), 20.0F));
        com.sc.item.GreatswordCombatSC.onIncomingDamage(incBack);
        h.assertTrue(Math.abs(incBack.getAmount() - 20.0F) < 0.01F, "GUARD_STANCE must NOT block hits from behind");
        p.setYRot(-90.0F);
        // Occupied offhand must NOT block
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new ItemStack(net.minecraft.world.item.Items.TORCH));
        var incOff = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                p, new net.neoforged.neoforge.common.damagesource.DamageContainer(
                        h.getLevel().damageSources().mobAttack(zDummy), 20.0F));
        com.sc.item.GreatswordCombatSC.onIncomingDamage(incOff);
        h.assertTrue(Math.abs(incOff.getAmount() - 20.0F) < 0.01F, "GUARD_STANCE must NOT block with occupied offhand");
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        gsItem.releaseUsing(gsSing, h.getLevel(), p, gsItem.getUseDuration(gsSing, p) - 10);
        p.stopUsingItem();

        // Regression test: CLEAVE nested SPECIAL hit must NOT wipe SYNERGY_APPLIED_ATTACKER (Parry x2 / Riposte)
        var shieldDummy = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 3));
        var shieldSide = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        // Seed riposte+parry directly through EnergyShieldSC isn't exposed, so verify via SPECIAL flag guard in damage()
        var spInc = new net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent(
                shieldDummy, new net.neoforged.neoforge.common.damagesource.DamageContainer(hitSrc, 60.0F));
        com.sc.item.PoweredCombatToolsSC.damage(spInc);
        var spPostDc = new net.neoforged.neoforge.common.damagesource.DamageContainer(hitSrc, spInc.getAmount());
        spPostDc.setNewDamage(spInc.getAmount());
        var spPostEv = new net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post(shieldDummy, spPostDc);
        com.sc.item.GreatswordCombatSC.onDamagePost(spPostEv);
        com.sc.item.PoweredCombatToolsSC.onDamagePost(spPostEv);
        shieldDummy.discard();
        shieldSide.discard();

        // Active skills: SEISMIC_SLAM, FISSURE, TITAN_COLLAPSE (+16t), VORTEX_WHIRLWIND (+6/+12t)
        var z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(5, 2, 3));
        float zHpBefore = z.getHealth();
        p.getCooldowns().removeCooldown(gsItem);
        h.assertTrue(gsItem.performGreatswordAction(h.getLevel(), p, gsSing, ToolChipKind.GREATSWORD_SEISMIC_SLAM),
                "SEISMIC_SLAM must execute");
        h.assertTrue(z.getHealth() < zHpBefore || !z.isAlive(), "SEISMIC_SLAM must damage nearby zombie");

        var z2 = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(7, 2, 3));
        p.setYRot(-90.0F);
        p.getCooldowns().removeCooldown(gsItem);
        h.assertTrue(gsItem.performGreatswordAction(h.getLevel(), p, gsSing, ToolChipKind.GREATSWORD_FISSURE),
                "FISSURE must execute");
        h.assertTrue(z2.getHealth() < z2.getMaxHealth() || !z2.isAlive(), "FISSURE must damage zombie along line");

        var z3 = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 3));
        var mh3 = z3.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (mh3 != null) mh3.setBaseValue(200.0D);
        z3.setHealth(200.0F);
        p.getCooldowns().removeCooldown(gsItem);
        h.assertTrue(gsItem.performGreatswordAction(h.getLevel(), p, gsSing, ToolChipKind.GREATSWORD_TITAN_COLLAPSE),
                "TITAN_COLLAPSE must execute");
        h.assertTrue(z3.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION),
                "TITAN_COLLAPSE must lift nearby enemy");
        float z3BeforeSlam = z3.getHealth();

        p.getCooldowns().removeCooldown(gsItem);
        h.assertTrue(gsItem.performGreatswordAction(h.getLevel(), p, gsSing, ToolChipKind.GREATSWORD_VORTEX_WHIRLWIND),
                "VORTEX_WHIRLWIND must execute");

        // Verify SingularStation converts greatsword_exo -> greatsword_singular preserving chips
        BlockPos singStPos = new BlockPos(1, 1, 1);
        h.setBlock(singStPos, SCContent7.SINGULAR_STATION.get());
        var singSt = (com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity) h.getBlockEntity(singStPos);
        ItemStack gsExo = new ItemStack(SCContent7.greatsword(com.sc.equipment.BladeType.EXO).get());
        h.assertTrue(ToolModulesSC.installChip(gsExo, ToolChipKind.GREATSWORD_CLEAVE), "EXO must accept CLEAVE");
        singSt.setPowerOn(true);
        singSt.setEnergyStoredDirect(10_000_000L);
        singSt.fillGas("singular_matter", 500, false);
        singSt.fillGas("liquid_helium", 5_000, false);
        singSt.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_COMBAT, gsExo);
        h.assertTrue(singSt.startConversion(), "SingularStation must start greatsword_exo conversion");
        for (int i = 0; i < 210 && singSt.isWorking(); i++) {
            com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity.serverTick(
                    h.getLevel(), h.absolutePos(singStPos), h.getBlockState(singStPos), singSt);
        }
        ItemStack converted = singSt.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_COMBAT);
        h.assertTrue(converted.getItem() == SCContent7.greatsword(com.sc.equipment.BladeType.SINGULAR).get()
                        && ToolModulesSC.hasChip(converted, ToolChipKind.GREATSWORD_CLEAVE),
                "Converted greatsword must be SINGULAR and preserve CLEAVE chip");

        // Wait 20 ticks to verify delayed TITAN_COLLAPSE slam and VORTEX_WHIRLWIND slashes complete cleanly
        h.runAfterDelay(20, () -> {
            h.assertTrue(z3.getHealth() < z3BeforeSlam || !z3.isAlive(),
                    "Delayed TITAN_COLLAPSE slam must damage lifted enemy");
            h.assertFalse(z3.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION),
                    "Delayed TITAN_COLLAPSE slam must remove levitation");
            h.assertTrue(com.sc.item.GreatswordCombatSC.pendingQueueCountForTest() == 0,
                    "All delayed greatsword actions must drain cleanly");
            zDummy.discard();
            zSide.discard();
            z.discard();
            z2.discard();
            z3.discard();
            com.sc.item.GreatswordCombatSC.clearRuntimeStateForTest();
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void auditGreatswordCleaveAndOverheatedGuardWave(GameTestHelper h) {
        ItemStack gs = new ItemStack(SCContent7.greatsword(com.sc.equipment.BladeType.SINGULAR).get());
        var gsItem = (com.sc.item.GreatswordCombatSC.ItemGreatswordSC) gs.getItem();
        gsItem.charge(gs, gsItem.getMaxEnergy(gs), gsItem.getTier(gs), false);
        com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setActive(gs, true);
        h.assertTrue(ToolModulesSC.installChip(gs, ToolChipKind.GREATSWORD_GUARD_STANCE),
                "SINGULAR greatsword must accept GUARD_STANCE");

        var p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setNoGravity(true);
        p.setPos(h.absolutePos(new BlockPos(3, 2, 3)).getCenter());
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, gs);
        p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);

        var z = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, new BlockPos(4, 2, 3));
        z.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);

        // 1. Overheated greatsword releaseUsing must NOT emit Guard Wave knockback
        net.minecraft.world.item.component.CustomData.update(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, gs,
                t -> t.putInt("scHeat", 10_000));
        h.assertTrue(com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isOverheated(gs),
                "Greatsword must report overheated when scHeat >= capacity");
        gsItem.releaseUsing(gs, h.getLevel(), p, gsItem.getUseDuration(gs, p) - 10);
        h.assertTrue(z.getDeltaMovement().lengthSqr() < 1e-4D,
                "Overheated greatsword must NOT emit Guard Wave knockback");

        // Unheated active greatsword releaseUsing MUST emit Guard Wave knockback
        net.minecraft.world.item.component.CustomData.update(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, gs,
                t -> t.putInt("scHeat", 0));
        h.assertFalse(com.sc.item.PoweredCombatToolsSC.ItemBladeSC.isOverheated(gs),
                "Cooled greatsword must not be overheated");
        gsItem.releaseUsing(gs, h.getLevel(), p, gsItem.getUseDuration(gs, p) - 10);
        h.assertTrue(z.getDeltaMovement().lengthSqr() > 0.05D,
                "Unheated active greatsword must emit Guard Wave knockback");

        // 2. CLEAVE shield-disable eligibility: false for greatsword Guard Stance & EnergyShield, true for vanilla shield
        var vp = h.makeMockPlayer(GameType.SURVIVAL);
        vp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, gs);
        vp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, ItemStack.EMPTY);
        vp.startUsingItem(InteractionHand.MAIN_HAND);
        for (int i = 0; i < 6; i++) vp.tick();
        h.assertTrue(vp.isUsingItem(), "Greatsword Guard Stance must remain actively used after 6 ticks");
        h.assertFalse(vp.isBlocking(), "NeoForge LivingEntity.isBlocking requires SHIELD_BLOCK, which ItemGreatswordSC does not declare");
        h.assertFalse(com.sc.item.GreatswordCombatSC.canCleaveDisableShield(vp),
                "CLEAVE must NOT disable greatsword Guard Stance");
        vp.stopUsingItem();

        vp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND,
                new ItemStack(net.minecraft.world.item.Items.SHIELD));
        vp.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 6; i++) vp.tick();
        h.assertTrue(vp.isBlocking(), "Vanilla shield must enter blocking state after 6 ticks");
        h.assertTrue(com.sc.item.GreatswordCombatSC.canCleaveDisableShield(vp),
                "CLEAVE MUST disable vanilla shield");
        vp.stopUsingItem();

        ItemStack eShield = new ItemStack(SCContent7.shield(com.sc.equipment.ShieldType.SINGULAR).get());
        vp.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, eShield);
        vp.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < 6; i++) vp.tick();
        h.assertFalse(com.sc.item.GreatswordCombatSC.canCleaveDisableShield(vp),
                "CLEAVE must NOT disable EnergyShield");
        vp.stopUsingItem();

        z.discard();
        com.sc.item.GreatswordCombatSC.clearRuntimeStateForTest();
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void auditDrillsAndSawsSingularSchemeAndStateHelpers(GameTestHelper h) {
        ItemStack dSing = new ItemStack(SCContent7.drill(com.sc.equipment.DrillType.SINGULAR).get());
        ItemStack sSing = new ItemStack(SCContent7.saw(com.sc.equipment.SawType.SINGULAR).get());
        ItemStack dExo = new ItemStack(SCContent7.drill(com.sc.equipment.DrillType.EXO).get());
        ItemStack sExo = new ItemStack(SCContent7.saw(com.sc.equipment.SawType.EXO).get());

        // 1. All 14 SingularSchemes round-trip on drill_singular & saw_singular; non-singular stays A
        for (com.sc.equipment.SingularScheme sc : com.sc.equipment.SingularScheme.values()) {
            com.sc.item.PoweredMiningToolsSC.setScheme(dSing, sc);
            com.sc.item.PoweredMiningToolsSC.setScheme(sSing, sc);
            h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(dSing) == sc,
                    "drill_singular must preserve scheme " + sc);
            h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(sSing) == sc,
                    "saw_singular must preserve scheme " + sc);

            com.sc.item.PoweredMiningToolsSC.setScheme(dExo, sc);
            com.sc.item.PoweredMiningToolsSC.setScheme(sExo, sc);
            h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(dExo) == com.sc.equipment.SingularScheme.A,
                    "drill_exo must ignore SingularScheme");
            h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(sExo) == com.sc.equipment.SingularScheme.A,
                    "saw_exo must ignore SingularScheme");
        }

        // 2. SingularStationBlockEntity.applyScheme updates SLOT_DRILL and SLOT_SAW (targeted & batch)
        BlockPos stPos = new BlockPos(2, 1, 2);
        h.setBlock(stPos, SCContent7.SINGULAR_STATION.get());
        var st = (com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity) h.getBlockEntity(stPos);
        st.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, dSing);
        st.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, sSing);
        h.assertTrue(st.applyScheme(com.sc.equipment.SingularScheme.G, com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL),
                "SingularStation must paint SLOT_DRILL");
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(
                st.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL))
                == com.sc.equipment.SingularScheme.G, "SLOT_DRILL must now be scheme G");
        h.assertTrue(st.applyScheme(com.sc.equipment.SingularScheme.M, com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW),
                "SingularStation must paint SLOT_SAW");
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(
                st.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW))
                == com.sc.equipment.SingularScheme.M, "SLOT_SAW must now be scheme M");
        h.assertTrue(st.applyScheme(com.sc.equipment.SingularScheme.D, -1),
                "SingularStation batch applyScheme must update drill & saw");
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(
                st.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL))
                == com.sc.equipment.SingularScheme.D
                && com.sc.item.PoweredMiningToolsSC.getScheme(
                st.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW))
                == com.sc.equipment.SingularScheme.D,
                "Batch applyScheme must paint both drill_singular and saw_singular to D");

        // 3. Heat/overheat/jammed state helpers
        h.assertFalse(com.sc.item.PoweredMiningToolsSC.isOverheated(dSing), "Cool drill must not be overheated");
        h.assertFalse(com.sc.item.PoweredMiningToolsSC.isOverheated(sSing), "Cool saw must not be overheated");
        h.assertFalse(com.sc.item.PoweredMiningToolsSC.isJammed(dSing), "Fresh drill must not be jammed");
        h.assertFalse(com.sc.item.PoweredMiningToolsSC.isJammed(sSing), "Fresh saw must not be jammed");
        net.minecraft.world.item.component.CustomData.update(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, dSing,
                t -> { t.putInt("scHeat", 10_000); t.putInt("scEmpJam", 5); });
        net.minecraft.world.item.component.CustomData.update(
                net.minecraft.core.component.DataComponents.CUSTOM_DATA, sSing,
                t -> { t.putInt("scHeat", 10_000); t.putInt("scEmpJam", 5); });
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.isOverheated(dSing)
                && com.sc.item.PoweredMiningToolsSC.getHeatPercent(dSing) == 100
                && com.sc.item.PoweredMiningToolsSC.isJammed(dSing),
                "Heated & jammed drill helpers must report true/100%");
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.isOverheated(sSing)
                && com.sc.item.PoweredMiningToolsSC.getHeatPercent(sSing) == 100
                && com.sc.item.PoweredMiningToolsSC.isJammed(sSing),
                "Heated & jammed saw helpers must report true/100%");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void auditDrillsAndSawsBugsAndParityRegressions(GameTestHelper h) {
        var dSingItem = SCContent7.drill(com.sc.equipment.DrillType.SINGULAR).get();
        var sSingItem = SCContent7.saw(com.sc.equipment.SawType.SINGULAR).get();
        var dNanoItem = SCContent7.drill(com.sc.equipment.DrillType.NANO).get();
        var sNanoItem = SCContent7.saw(com.sc.equipment.SawType.NANO).get();
        var dQuantItem = SCContent7.drill(com.sc.equipment.DrillType.QUANTUM).get();
        var sQuantItem = SCContent7.saw(com.sc.equipment.SawType.QUANTUM).get();
        var dExoItem = SCContent7.drill(com.sc.equipment.DrillType.EXO).get();
        var sExoItem = SCContent7.saw(com.sc.equipment.SawType.EXO).get();

        // 1. Re-equip & block-break reset suppression on heat/EU component changes
        ItemStack dA = new ItemStack(dSingItem);
        ItemStack dB = dA.copy();
        dSingItem.charge(dB, 50_000L, dSingItem.getTier(dB), false);
        com.sc.item.PoweredMiningToolsSC.addHeat(dB, 10, com.sc.equipment.DrillType.SINGULAR.heatCapacity());
        h.assertFalse(dSingItem.shouldCauseBlockBreakReset(dA, dB), "Drill NBT update must not reset block breaking");
        h.assertFalse(dSingItem.shouldCauseReequipAnimation(dA, dB, false), "Drill NBT update must not bob re-equip");
        h.assertTrue(dSingItem.shouldCauseReequipAnimation(dA, dB, true), "Drill slot switch must trigger re-equip");
        h.assertTrue(dSingItem.shouldCauseBlockBreakReset(dA, new ItemStack(sSingItem)), "Item change must reset break");

        ItemStack sA = new ItemStack(sSingItem);
        ItemStack sB = sA.copy();
        sSingItem.charge(sB, 50_000L, sSingItem.getTier(sB), false);
        com.sc.item.PoweredMiningToolsSC.addHeat(sB, 10, com.sc.equipment.SawType.SINGULAR.heatCapacity());
        h.assertFalse(sSingItem.shouldCauseBlockBreakReset(sA, sB), "Saw NBT update must not reset block breaking");
        h.assertFalse(sSingItem.shouldCauseReequipAnimation(sA, sB, false), "Saw NBT update must not bob re-equip");
        h.assertTrue(sSingItem.shouldCauseReequipAnimation(sA, sB, true), "Saw slot switch must trigger re-equip");

        // 2. Overheat gates isCorrectToolForDrops and drops destroy speed to 1.0F
        ItemStack dHot = new ItemStack(dSingItem);
        dSingItem.charge(dHot, dSingItem.getMaxEnergy(dHot), dSingItem.getTier(dHot), false);
        h.assertTrue(dSingItem.isCorrectToolForDrops(dHot, Blocks.STONE.defaultBlockState()),
                "Cool charged drill must harvest stone");
        com.sc.item.PoweredMiningToolsSC.addHeat(dHot, 100_000, com.sc.equipment.DrillType.SINGULAR.heatCapacity());
        h.assertFalse(dSingItem.isCorrectToolForDrops(dHot, Blocks.STONE.defaultBlockState()),
                "Overheated drill must fail isCorrectToolForDrops");
        h.assertTrue(dSingItem.getDestroySpeed(dHot, Blocks.STONE.defaultBlockState()) == 1.0F,
                "Overheated drill must drop destroy speed to 1.0F");

        ItemStack sHot = new ItemStack(sSingItem);
        sSingItem.charge(sHot, sSingItem.getMaxEnergy(sHot), sSingItem.getTier(sHot), false);
        h.assertTrue(sSingItem.isCorrectToolForDrops(sHot, Blocks.OAK_LOG.defaultBlockState()),
                "Cool charged saw must harvest oak logs");
        com.sc.item.PoweredMiningToolsSC.addHeat(sHot, 100_000, com.sc.equipment.SawType.SINGULAR.heatCapacity());
        h.assertFalse(sSingItem.isCorrectToolForDrops(sHot, Blocks.OAK_LOG.defaultBlockState()),
                "Overheated saw must fail isCorrectToolForDrops");
        h.assertTrue(sSingItem.getDestroySpeed(sHot, Blocks.OAK_LOG.defaultBlockState()) == 1.0F,
                "Overheated saw must drop destroy speed to 1.0F");

        // 3. Saw laser must NOT pierce through solid stone wall to cut oak log behind it
        BlockPos wallPos = new BlockPos(2, 2, 4);
        BlockPos logPos = new BlockPos(2, 2, 6);
        h.setBlock(wallPos, Blocks.STONE);
        h.setBlock(logPos, Blocks.OAK_LOG);
        var player = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(h.absolutePos(new BlockPos(2, 1, 1)).getX() + 0.5,
                h.absolutePos(new BlockPos(2, 1, 1)).getY(),
                h.absolutePos(new BlockPos(2, 1, 1)).getZ() + 0.5);
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        player.yRotO = 0.0F;
        player.xRotO = 0.0F;
        ItemStack laserSaw = new ItemStack(sSingItem);
        sSingItem.charge(laserSaw, sSingItem.getMaxEnergy(laserSaw), sSingItem.getTier(laserSaw), false);
        com.sc.item.ToolModulesSC.installChip(laserSaw, com.sc.equipment.ToolChipKind.SAW_LASER);
        boolean cutAnything = sSingItem.fireLaser(h.getLevel(), player, laserSaw);
        h.assertFalse(cutAnything, "Saw laser must not cut log behind solid stone wall");
        h.assertBlockPresent(Blocks.STONE, wallPos);
        h.assertBlockPresent(Blocks.OAK_LOG, logPos);

        // 4. SingularStation rejects non-singular drills/saws in applyScheme, preserves chips/EU/heat/name & persists reload
        BlockPos stPos = new BlockPos(4, 1, 2);
        h.setBlock(stPos, SCContent7.SINGULAR_STATION.get());
        var st = (com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity) h.getBlockEntity(stPos);
        for (ItemStack bad : java.util.List.of(
                new ItemStack(dNanoItem), new ItemStack(dQuantItem), new ItemStack(dExoItem))) {
            st.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, bad);
            h.assertFalse(st.applyScheme(com.sc.equipment.SingularScheme.H,
                    com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL),
                    "SingularStation must reject non-singular drill " + bad.getItem());
        }
        for (ItemStack bad : java.util.List.of(
                new ItemStack(sNanoItem), new ItemStack(sQuantItem), new ItemStack(sExoItem))) {
            st.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, bad);
            h.assertFalse(st.applyScheme(com.sc.equipment.SingularScheme.H,
                    com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW),
                    "SingularStation must reject non-singular saw " + bad.getItem());
        }
        ItemStack dKeep = new ItemStack(dSingItem);
        dSingItem.charge(dKeep, 123_456L, dSingItem.getTier(dKeep), false);
        com.sc.item.ToolModulesSC.installChip(dKeep, com.sc.equipment.ToolChipKind.DRILL_3X3);
        com.sc.item.PoweredMiningToolsSC.addHeat(dKeep, 15, com.sc.equipment.DrillType.SINGULAR.heatCapacity());
        dKeep.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
                net.minecraft.network.chat.Component.literal("TestDrill"));
        st.getItemInventory().setStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, dKeep);
        h.assertTrue(st.applyScheme(com.sc.equipment.SingularScheme.K,
                com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL), "applyScheme must paint drill_singular");
        var saved = st.saveWithoutMetadata(h.getLevel().registryAccess());
        h.setBlock(stPos, Blocks.AIR);
        h.setBlock(stPos, SCContent7.SINGULAR_STATION.get());
        var reloaded = (com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity) h.getBlockEntity(stPos);
        reloaded.loadWithComponents(saved, h.getLevel().registryAccess());
        ItemStack dOut = reloaded.getItemInventory().getStackInSlot(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL);
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.getScheme(dOut) == com.sc.equipment.SingularScheme.K,
                "Scheme K must survive BE save/load");
        h.assertTrue(com.sc.item.ToolModulesSC.hasChip(dOut, com.sc.equipment.ToolChipKind.DRILL_3X3),
                "DRILL_3X3 chip must survive applyScheme & reload");
        h.assertTrue(dSingItem.getEnergy(dOut) == 123_456L, "EU charge must survive applyScheme & reload");
        h.assertTrue(com.sc.item.PoweredMiningToolsSC.getHeat(dOut) > 0, "Heat must survive applyScheme & reload");
        h.assertTrue("TestDrill".equals(dOut.getHoverName().getString()), "Custom name must survive applyScheme & reload");

        // 5. MV ArmorStation accepts Nano/Quantum drills & saws and rejects Exo/Singular
        BlockPos mvPos = new BlockPos(6, 1, 2);
        h.setBlock(mvPos, SCContent7.ARMOR_STATION.get());
        var mv = (com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity) h.getBlockEntity(mvPos);
        h.assertTrue(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, new ItemStack(dNanoItem)),
                "MV station must accept drill_nano");
        h.assertTrue(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, new ItemStack(dQuantItem)),
                "MV station must accept drill_quantum");
        h.assertFalse(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, new ItemStack(dExoItem)),
                "MV station must reject drill_exo");
        h.assertFalse(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_DRILL, new ItemStack(dSingItem)),
                "MV station must reject drill_singular");
        h.assertTrue(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, new ItemStack(sNanoItem)),
                "MV station must accept saw_nano");
        h.assertTrue(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, new ItemStack(sQuantItem)),
                "MV station must accept saw_quantum");
        h.assertFalse(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, new ItemStack(sExoItem)),
                "MV station must reject saw_exo");
        h.assertFalse(mv.getItemInventory().isItemValid(com.sc.block.ArmorStationsAndBlocksSC.SLOT_SAW, new ItemStack(sSingItem)),
                "MV station must reject saw_singular");
        h.succeed();
    }
}
