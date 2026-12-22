package com.sc.debug;

import com.mojang.authlib.GameProfile;
import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.bridge.BridgeCoreSC;
import com.sc.equipment.ArmorSuit;
import com.sc.init.SCContent1;
import com.sc.init.SCContent7;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
import com.sc.material.SiliconMaterial;
import com.sc.substrate.SettlementEconomyAndSquadsSC;
import com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData;
import com.sc.substrate.SubstrateBlocksAndItemsSC.BreakdownConsoleBlockEntity;
import com.sc.substrate.SubstrateDimensionSC;
import com.sc.substrate.SubstrateEntitiesSC.BreakdownWardenBossSC;
import com.sc.substrate.SubstrateEntitiesSC.ContainmentCoilEntitySC;
import com.sc.substrate.SubstrateEntitiesSC.ISubstrateNativeSC;
import com.sc.substrate.SubstrateEntitiesSC.SettlementTunerEntitySC;
import com.sc.substrate.SubstrateEnumsSC.ArenaBlockKind;
import com.sc.substrate.SubstrateEnumsSC.BreachProtocolKind;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateMobEnumsSC.CombatLootKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import com.sc.substrate.SubstrateMobEnumsSC.TrophyKind;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class Phase10GameTestsSC {
    private Phase10GameTestsSC() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void all28EntitiesSpawnAndNativeBridgeRestriction(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (SubstrateMobKind kind : SubstrateMobKind.values()) {
            Mob mob = SCContent10.entityType(kind).create(level);
            helper.assertTrue(mob != null, "Failed to create entity for " + kind);
            helper.assertTrue(mob instanceof ISubstrateNativeSC n && n.getMobKind() == kind,
                    "Entity must implement ISubstrateNativeSC for " + kind);
            helper.assertTrue(Math.abs(mob.getMaxHealth() - (float) kind.maxHp()) < 0.01F,
                    "Unexpected max health for " + kind + ": " + mob.getMaxHealth());
            helper.assertTrue(!mob.getName().getString().isBlank(), "Blank localized name for " + kind);
            helper.assertFalse(BridgeCoreSC.mayCrossDimension.test(mob, Level.OVERWORLD),
                    "Substrate native must not cross to Overworld: " + kind);
            helper.assertTrue(BridgeCoreSC.mayCrossDimension.test(mob, SubstrateDimensionSC.SUBSTRATE_LEVEL),
                    "Substrate native must be allowed into Substrate: " + kind);
            if (kind == SubstrateMobKind.MARAUDER) {
                helper.assertTrue(!mob.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).isEmpty(),
                        "Marauder must spawn equipped with Nano armor");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void breakdownConsoleSpawnsBossAndOverloadDropsMatrixJournalAndPe1mTrophy(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos consolePos = helper.absolutePos(new BlockPos(2, 14, 2));
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = 0; dy <= 5; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    level.setBlockAndUpdate(consolePos.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                }
            }
        }
        level.setBlockAndUpdate(consolePos, SCContent9.arena(ArenaBlockKind.BREAKDOWN_CONSOLE).get().defaultBlockState());
        helper.assertTrue(level.getBlockEntity(consolePos) instanceof BreakdownConsoleBlockEntity,
                "Expected BreakdownConsoleBlockEntity");
        BreakdownConsoleBlockEntity console = (BreakdownConsoleBlockEntity) level.getBlockEntity(consolePos);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(consolePos.getX() + 0.5, consolePos.getY() + 1.0, consolePos.getZ() + 0.5);
        ItemStack shortFuse = new ItemStack(SCContent9.breachProtocol(BreachProtocolKind.SHORT_FUSE).get());
        level.getBlockState(consolePos).useItemOn(shortFuse, level, player, InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(consolePos.getCenter(), net.minecraft.core.Direction.UP, consolePos, false));
        helper.assertTrue(console.getActiveProtocol() == BreachProtocolKind.SHORT_FUSE, "Expected SHORT_FUSE protocol set");

        ItemStack key = new ItemStack(SCContent9.relic(RelicKind.BREAKDOWN_KEY).get());
        helper.assertTrue(console.activateEncounter(level, player, key), "Boss encounter activation failed");

        AABB box = new AABB(consolePos).inflate(8.0);
        List<BreakdownWardenBossSC> bosses = level.getEntitiesOfClass(BreakdownWardenBossSC.class, box);
        List<ContainmentCoilEntitySC> coils = level.getEntitiesOfClass(ContainmentCoilEntitySC.class, box);
        helper.assertTrue(bosses.size() == 1, "Expected 1 BreakdownWardenBossSC, got " + bosses.size());
        helper.assertTrue(coils.size() == 4, "Expected 4 ContainmentCoilEntitySC, got " + coils.size());

        BreakdownWardenBossSC boss = bosses.getFirst();
        float hpBefore = boss.getHealth();
        boss.hurt(level.damageSources().genericKill(), 40.0F);
        float shieldedDrop = hpBefore - boss.getHealth();

        for (ContainmentCoilEntitySC c : coils) c.discard();
        boss.invulnerableTime = 0;
        float hpMid = boss.getHealth();
        boss.hurt(level.damageSources().genericKill(), 40.0F);
        float unshieldedDrop = hpMid - boss.getHealth();
        helper.assertTrue(unshieldedDrop > shieldedDrop * 1.5F,
                "Active Containment Coils should halve incoming boss damage");

        boss.invulnerableTime = 0;
        boss.hurt(level.damageSources().genericKill(), 2000.0F);
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, box);
        boolean hasMatrix = drops.stream().anyMatch(i -> i.getItem().is(SCContent9.relic(RelicKind.BREAKDOWN_MATRIX).get()));
        boolean hasJournal = drops.stream().anyMatch(i -> i.getItem().is(SCContent9.JOURNAL_SC.get()));
        boolean hasClot2 = drops.stream().anyMatch(i -> i.getItem().is(SCContent10.SINGULAR_CLOT.get()) && i.getItem().getCount() == 2);
        boolean hasPe1mTrophy = drops.stream().anyMatch(i -> i.getItem().is(SCContent10.trophy(TrophyKind.PE1M).get()));
        boss.discard();
        drops.forEach(ItemEntity::discard);

        helper.assertTrue(hasMatrix && hasJournal && hasClot2 && hasPe1mTrophy,
                "Missing Breakdown Warden OVERLOAD drops: matrix=" + hasMatrix + " journal=" + hasJournal
                        + " clot2=" + hasClot2 + " pe1m=" + hasPe1mTrophy);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void trophyRestorationAtArmorAndSingularStations(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos plainPos = helper.absolutePos(new BlockPos(1, 2, 1));
        BlockPos singPos = helper.absolutePos(new BlockPos(3, 2, 1));

        level.setBlockAndUpdate(plainPos, SCContent7.ARMOR_STATION.get().defaultBlockState());
        level.setBlockAndUpdate(singPos, SCContent7.SINGULAR_STATION.get().defaultBlockState());
        ArmorStationBlockEntity plainBe = (ArmorStationBlockEntity) level.getBlockEntity(plainPos);
        SingularStationBlockEntity singBe = (SingularStationBlockEntity) level.getBlockEntity(singPos);
        plainBe.setEnergyStoredDirect(25_000L);
        singBe.setEnergyStoredDirect(2_000_000L);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.moveTo(plainPos.getX() + 0.5, plainPos.getY() + 1.0, plainPos.getZ() + 0.5);

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SCContent10.trophy(TrophyKind.NANO_CHESTPLATE).get()));
        player.getInventory().add(new ItemStack(SCContent1.siliconItem(SiliconMaterial.CONTROLLER).get(), 2));
        helper.assertTrue(SettlementEconomyAndSquadsSC.restoreTrophyAtStation(level, plainPos, player, InteractionHand.MAIN_HAND),
                "Nano chestplate trophy should restore at Armor Station");
        helper.assertTrue(player.getMainHandItem().is(SCContent7.armor(ArmorSuit.NANO, ArmorItem.Type.CHESTPLATE).get()),
                "Expected restored Nano chestplate in main hand");
        helper.assertTrue(plainBe.getEnergyStored() == 15_000L, "Expected 10,000 EU deducted from Armor Station");

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SCContent10.trophy(TrophyKind.PE1M).get()));
        player.getInventory().add(new ItemStack(SCContent10.SINGULAR_CLOT.get(), 1));
        helper.assertFalse(SettlementEconomyAndSquadsSC.restoreTrophyAtStation(level, plainPos, player, InteractionHand.MAIN_HAND),
                "Singular PE-1M trophy must be refused at plain Armor Station");
        helper.assertTrue(SettlementEconomyAndSquadsSC.restoreTrophyAtStation(level, singPos, player, InteractionHand.MAIN_HAND),
                "Singular PE-1M trophy must restore at Singular Station");
        helper.assertTrue(player.getMainHandItem().is(SCContent7.EMP_GUN_M.get()),
                "Expected restored PE-1M in main hand");
        helper.assertTrue(singBe.getEnergyStored() == 1_000_000L, "Expected 1,000,000 EU deducted from Singular Station");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void tunerTradesCaravanProtectionAndSquadSharedContract(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos corePos = helper.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(corePos, SCContent9.SETTLEMENT_CORE.get().defaultBlockState());

        SettlementTunerEntitySC tuner = (SettlementTunerEntitySC) SCContent10.entityType(SubstrateMobKind.TUNER).create(level);
        tuner.moveTo(corePos.getX() + 1.5, corePos.getY() + 1.0, corePos.getZ() + 0.5);
        tuner.setProfession(NpcProfessionKind.ELDER);
        level.addFreshEntity(tuner);

        Player survivalAttacker = helper.makeMockPlayer(GameType.SURVIVAL);
        helper.assertTrue(tuner.isInvulnerableTo(level.damageSources().playerAttack(survivalAttacker)),
                "Tuner inside Settlement Core radius must be protected from non-creative player attacks");

        List<Mob> caravan = SettlementEconomyAndSquadsSC.spawnCaravan(level, corePos.above(2));
        helper.assertTrue(caravan.size() == 3, "Expected 3 caravan NPCs (1 master + 2 guards)");
        caravan.forEach(Mob::discard);
        tuner.discard();

        ServerPlayer p1 = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "SquadA"), ClientInformation.createDefault());
        ServerPlayer p2 = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "SquadB"), ClientInformation.createDefault());
        p1.getInventory().add(new ItemStack(SCContent10.combatLoot(CombatLootKind.STOLEN_CARGO).get(), 1));
        var elderCargoOffer = SettlementEconomyAndSquadsSC.offersFor(NpcProfessionKind.ELDER).getFirst();
        helper.assertTrue(SettlementEconomyAndSquadsSC.executeOffer(p1, elderCargoOffer),
                "Elder Stolen Cargo trade should succeed");

        SettlementEconomySavedData data = SettlementEconomySavedData.get(level);
        helper.assertTrue(data.getTrust(p1.getUUID()) == 15, "Expected +15 trust from returning Stolen Cargo");

        helper.assertTrue(SettlementEconomyAndSquadsSC.inviteToSquad(p1, p2), "Squad invite should succeed");
        helper.assertTrue(SettlementEconomyAndSquadsSC.acceptSquadInvite(p2), "Squad accept should succeed");
        helper.assertTrue(data.getSquadMates(p1.getUUID()).contains(p2.getUUID()), "p2 must be p1's squad mate");

        data.takeContract(p1.getUUID(), "hunt_renegades");
        data.takeContract(p2.getUUID(), "hunt_renegades");
        for (int i = 0; i < 5; i++) {
            data.recordKill(p1, Map.of(p1.getUUID(), 0.85F, p2.getUUID(), 0.15F), List.of(p1, p2));
        }
        helper.assertTrue(data.getContract(p1.getUUID()).isEmpty() && data.getContract(p2.getUUID()).isEmpty(),
                "Both squad mates with >= 10% damage share should complete the 5-kill contract");
        helper.assertTrue(data.getTrust(p2.getUUID()) == 15, "Squad mate p2 should receive +15 contract trust");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void tradeTableAllProfessionsTagsAntiArbitrageAndScrollMenu(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var chipItem = SCContent9.CREDIT_CHIP.get();

        // 1. Every non-guard trading profession must have >= 2 valid offers
        java.util.Set<net.minecraft.world.item.Item> boughtForChips = new java.util.HashSet<>();
        java.util.Set<net.minecraft.world.item.Item> soldForChips = new java.util.HashSet<>();

        for (NpcProfessionKind prof : NpcProfessionKind.values()) {
            if (prof.isGuard()) continue;
            var list = SettlementEconomyAndSquadsSC.offersFor(prof);
            helper.assertTrue(list.size() >= 2, "Profession " + prof + " has too few offers: " + list.size());
            for (var offer : list) {
                ItemStack costA = offer.displayCostA();
                ItemStack out = offer.result().get();
                helper.assertTrue(!costA.isEmpty() && !out.isEmpty(),
                        "Offer " + offer.id() + " has empty costA or result");
                if (out.is(chipItem) && !costA.is(chipItem)) {
                    boughtForChips.add(costA.getItem());
                } else if (costA.is(chipItem) && !out.is(chipItem)) {
                    soldForChips.add(out.getItem());
                }
            }
        }

        // 2. Anti-arbitrage (Rule PO-7): no non-chip item may be both bought for chips and sold for chips!
        for (var item : boughtForChips) {
            helper.assertFalse(soldForChips.contains(item),
                    "Arbitrage violation (PO-7): item is both bought and sold for chips: " + item);
        }

        // 3. Quartermaster must have > 10 active offers (scrollable) and accept Common Tags (#minecraft:logs, #c:ingots/iron)
        var qmOffers = SettlementEconomyAndSquadsSC.offersFor(NpcProfessionKind.QUARTERMASTER);
        helper.assertTrue(qmOffers.size() >= 15,
                "Expected >= 15 Quartermaster offers (vanilla + tags), got " + qmOffers.size());

        ServerPlayer trader = new ServerPlayer(level.getServer(), level,
                new GameProfile(UUID.randomUUID(), "TagTrader"), ClientInformation.createDefault());

        // Test #minecraft:logs tag with Birch Logs (proving any wood type / modded log works!)
        trader.getInventory().add(new ItemStack(net.minecraft.world.item.Items.BIRCH_LOG, 32));
        var logsOffer = qmOffers.stream().filter(o -> o.id().equals("qmLogs")).findFirst().orElse(null);
        helper.assertTrue(logsOffer != null, "Missing qmLogs tag offer");
        helper.assertTrue(SettlementEconomyAndSquadsSC.executeOffer(trader, logsOffer),
                "Quartermaster failed to accept 32 Birch Logs via #minecraft:logs tag");

        // Test clicking high-index offer (> 6) via TunerTradeMenu to verify unlimited scroll indices!
        int copperIdx = -1;
        for (int i = 0; i < qmOffers.size(); i++) {
            if (qmOffers.get(i).id().equals("qmIngotCopper")) {
                copperIdx = i;
                break;
            }
        }
        helper.assertTrue(copperIdx >= 6, "Expected qmIngotCopper index >= 6, got " + copperIdx);
        trader.getInventory().add(new ItemStack(net.minecraft.world.item.Items.COPPER_INGOT, 16));
        var menu = new SettlementEconomyAndSquadsSC.TunerTradeMenu(
                1, trader.getInventory(), NpcProfessionKind.QUARTERMASTER, -1
        );
        helper.assertTrue(menu.clickMenuButton(trader, copperIdx),
                "TunerTradeMenu failed to execute offer at scrolled index " + copperIdx);

        helper.succeed();
    }
}
