package com.sc.substrate;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.BlockArmorStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockSingularStationSC;
import com.sc.block.BlockChargePadSC;
import com.sc.block.BlockConduitBundleSC;
import com.sc.block.BlockCrusherSC;
import com.sc.block.BlockEnergyBankControllerSC;
import com.sc.block.BlockEnergyBankPortSC;
import com.sc.block.BlockEnergyConverterSC;
import com.sc.block.BlockEnergyStorageSC;
import com.sc.block.BlockFactoryPartSC;
import com.sc.block.BlockFarmSC;
import com.sc.block.BlockFieldGeneratorSC;
import com.sc.block.BlockGeneratorSC;
import com.sc.block.BlockMachineSC;
import com.sc.block.BlockReactorPartSC;
import com.sc.block.BlockReplicatorSC;
import com.sc.block.BlockSolidFuelGeneratorSC;
import com.sc.block.BlockTankSC;
import com.sc.block.BlockTransformerSC;
import com.sc.block.BlockWirelessSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgeControllerSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BlockBridgePartSC;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgeControllerBlockEntity;
import com.sc.bridge.BridgeBlocksAndEntitiesSC.BridgePartKind;
import com.sc.init.SCContent9;
import com.sc.machine.PlantKind;
import com.sc.substrate.SettlementEconomyAndSquadsSC.SettlementEconomySavedData;
import com.sc.tag.SCTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

/**
 * Total Embassy Campus protection & Trust-gated equipment access:
 * - Blocks breaking, placing, wrenching, tool modifications, fluid placement, and explosions
 *   (including from modded spells / FakePlayers!) across the entire Embassy campus.
 * - Enforces the Trust Ladder on Embassy machines & Space Bridge:
 *   - Trust < 10: view-only + trade with NPCs
 *   - Trust 10+ (Знакомый): Charge Pad, LV/MV machines, Armor Station, and Space Bridge Shuttle
 *     to Substrate Settlement (0,0) for 8 Credit Chips
 *   - Trust 25+ (Партнёр): Ore Plant MV & Chemistry Plant HV
 *   - Trust 50+ (Свой): Electronics Plant HV & Singular Station
 *   - Trust 100+ (Почётный): Full Space Bridge Controller GUI (any coordinates & dimensions!)
 *   - Power Center infrastructure (Singular Reactor, Energy Bank, Transformers, Generators, Tanks, Relay): Embassy engineers only.
 */
@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EmbassyAccessSC {

    public static final int TRUST_WORKSHOP = 10;
    public static final int TRUST_FACTORIES = 25;
    public static final int TRUST_HIGH_TECH = 50;
    public static final int TRUST_FREE_BRIDGE = 100;
    public static final int BRIDGE_SHUTTLE_CHIPS = 8;

    private EmbassyAccessSC() {}

    /**
     * Returns required trust to interact with this block inside an Embassy:
     * - 0: unrestricted (doors, signs, non-machine blocks)
     * - -1: permanently restricted to Embassy engineers (Power Center & grid infrastructure)
     * - >0: minimum Trust required
     */
    public static int requiredTrustForBlock(Block block) {
        if (block instanceof BlockGeneratorSC
                || block instanceof BlockSolidFuelGeneratorSC
                || block instanceof BlockReactorPartSC
                || block instanceof BlockTankSC
                || block instanceof BlockFieldGeneratorSC
                || block instanceof BlockEnergyBankControllerSC
                || block instanceof BlockEnergyBankPortSC
                || block instanceof BlockTransformerSC
                || block instanceof BlockConduitBundleSC
                || block instanceof BlockWirelessSC
                || block instanceof BlockEnergyConverterSC
                || block instanceof BlockFarmSC
                || block instanceof SubstrateBlocksAndItemsSC.BlockRelaySC) {
            return -1;
        }
        if (block instanceof BlockEnergyStorageSC && !(block instanceof BlockChargePadSC)) {
            return -1;
        }
        if (block instanceof BlockChargePadSC
                || block instanceof BlockCrusherSC
                || block instanceof BlockMachineSC
                || block instanceof BlockArmorStationSC) {
            return TRUST_WORKSHOP;
        }
        if (block instanceof BlockFactoryPartSC fp) {
            return fp.getPlantKind() == PlantKind.ELECTRONICS || fp.getPlantKind() == PlantKind.ELECTRONICS_ADV
                    ? TRUST_HIGH_TECH
                    : TRUST_FACTORIES;
        }
        if (block instanceof BlockSingularStationSC
                || block instanceof BlockReplicatorSC) {
            return TRUST_HIGH_TECH;
        }
        return 0;
    }

    private static boolean isProtected(ServerLevel sl, BlockPos pos) {
        return EmbassyWorldGenSC.isInsideEmbassyCampus(sl, pos);
    }

    private static boolean isCreativeRealPlayer(Player p) {
        return p != null && p.isCreative() && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel sl
                && !isCreativeRealPlayer(e.getPlayer())
                && isProtected(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPlace(BlockEvent.EntityPlaceEvent e) {
        if (e.getLevel() instanceof ServerLevel sl && isProtected(sl, e.getPos())) {
            if (e.getEntity() instanceof Player p && isCreativeRealPlayer(p)) return;
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent e) {
        if (e.getLevel() instanceof ServerLevel sl && isProtected(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onToolModify(BlockEvent.BlockToolModificationEvent e) {
        if (e.getLevel() instanceof ServerLevel sl
                && !isCreativeRealPlayer(e.getPlayer())
                && isProtected(sl, e.getPos())) {
            e.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionStart(ExplosionEvent.Start e) {
        if (e.getLevel() instanceof ServerLevel sl) {
            BlockPos center = BlockPos.containing(e.getExplosion().center());
            if (isProtected(sl, center)) {
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel sl) {
            e.getAffectedBlocks().removeIf(p -> isProtected(sl, p));
            e.getAffectedEntities().removeIf(ent -> isProtected(sl, ent.blockPosition()));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onPiston(PistonEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel sl)) return;
        if (isProtected(sl, e.getPos()) || isProtected(sl, e.getFaceOffsetPos())) {
            e.setCanceled(true);
            return;
        }
        PistonStructureResolver resolver = e.getStructureHelper();
        if (resolver != null && resolver.resolve()) {
            for (BlockPos bp : resolver.getToPush()) {
                if (isProtected(sl, bp) || isProtected(sl, bp.relative(e.getDirection()))) {
                    e.setCanceled(true);
                    return;
                }
            }
            for (BlockPos bp : resolver.getToDestroy()) {
                if (isProtected(sl, bp)) {
                    e.setCanceled(true);
                    return;
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getLevel() instanceof ServerLevel sl)) return;
        Player player = e.getEntity();
        if (isCreativeRealPlayer(player)) return;
        BlockPos pos = e.getPos();
        if (!isProtected(sl, pos)) return;

        // Forbid wrenching / dismantling any Embassy machine
        if (e.getItemStack().is(SCTags.WRENCHES)) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Оборудование Посольства защищено от демонтажа.")
                        .withStyle(ChatFormatting.RED), true);
            }
            return;
        }

        Block block = sl.getBlockState(pos).getBlock();

        // Special handling for the Embassy Space Bridge Terminal & all adjacent Bridge Parts!
        if (block instanceof BlockBridgeControllerSC) {
            handleEmbassyBridgeClick(e, sl, pos, player);
            return;
        }
        if (block instanceof BlockBridgePartSC part) {
            int trust = SettlementEconomySavedData.get(sl).getTrust(player.getUUID());
            if (trust >= TRUST_FREE_BRIDGE) {
                return;
            }
            if (part.getKind() == BridgePartKind.GAS_PORT
                    && e.getItemStack().getCapability(Capabilities.FluidHandler.ITEM) != null) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal(
                            "Газовые порты Звёздного моста доступны с Доверия " + TRUST_FREE_BRIDGE + "+."
                    ).withStyle(ChatFormatting.GOLD), true);
                }
                return;
            }
            BridgeControllerBlockEntity ctl = BridgeBlocksAndEntitiesSC.findFormedBridgeContaining(sl, pos);
            if (ctl != null && !player.isShiftKeyDown()) {
                handleEmbassyBridgeClick(e, sl, ctl.getBlockPos(), player);
                return;
            }
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal(
                        "Узлы Звёздного моста доступны с Доверия " + TRUST_FREE_BRIDGE + "+."
                ).withStyle(ChatFormatting.GOLD), true);
            }
            return;
        }

        int req = requiredTrustForBlock(block);
        if (req == -1) {
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.FAIL);
            if (player instanceof ServerPlayer sp) {
                sp.displayClientMessage(Component.literal("Энергосеть Посольства управляется только инженерами Наладчиков.")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return;
        }
        if (req > 0) {
            int trust = SettlementEconomySavedData.get(sl).getTrust(player.getUUID());
            if (trust < req) {
                e.setCanceled(true);
                e.setCancellationResult(InteractionResult.FAIL);
                if (player instanceof ServerPlayer sp) {
                    sp.displayClientMessage(Component.literal(
                            "Доступ к оборудованию Посольства: требуется Доверие " + req + "+ (сейчас: " + trust + ")."
                    ).withStyle(ChatFormatting.GOLD), true);
                }
            }
        }
    }

    private static void handleEmbassyBridgeClick(
            PlayerInteractEvent.RightClickBlock e, ServerLevel sl, BlockPos pos, Player player
    ) {
        int trust = SettlementEconomySavedData.get(sl).getTrust(player.getUUID());
        // Trust 100+ (Почётный): full unrestricted Space Bridge GUI access!
        if (trust >= TRUST_FREE_BRIDGE) {
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.CONSUME);
        if (!(player instanceof ServerPlayer sp)) return;

        if (trust < TRUST_WORKSHOP) {
            sp.displayClientMessage(Component.literal(
                    "Вокзал Звёздного моста: нужно Доверие " + TRUST_WORKSHOP
                            + "+ для рейса в Подложку (" + BRIDGE_SHUTTLE_CHIPS
                            + " кр. чипов) или " + TRUST_FREE_BRIDGE + "+ для свободных координат."
            ).withStyle(ChatFormatting.GOLD), true);
            return;
        }

        if (!(sl.getBlockEntity(pos) instanceof BridgeControllerBlockEntity ctl)) {
            return;
        }
        if (ctl.isVortexOpen()) {
            sp.displayClientMessage(Component.literal("Портал рейса уже открыт — проходите в вихрь!")
                    .withStyle(ChatFormatting.GREEN), true);
            return;
        }
        if (!consumeCreditChips(sp, BRIDGE_SHUTTLE_CHIPS)) {
            sp.displayClientMessage(Component.literal(
                    "Рейс Посольство -> Подложка стоит " + BRIDGE_SHUTTLE_CHIPS
                            + " кредит-чипов. (Свободные координаты: Доверие " + TRUST_FREE_BRIDGE + "+)"
            ).withStyle(ChatFormatting.YELLOW), true);
            return;
        }

        var site0 = SubstrateDimensionSC.siteForCell(sl.getSeed(), 0, 0);
        GlobalPos target = GlobalPos.of(SubstrateDimensionSC.SUBSTRATE_LEVEL, site0.center().offset(0, 1, 8));
        if (ctl.openEmbassyShuttleTo(sl, target)) {
            sp.displayClientMessage(Component.literal(
                    "Рейс в Поселение Подложки открыт (списано " + BRIDGE_SHUTTLE_CHIPS
                            + " кр. чипов)! Проходите в зелёный вихрь."
            ).withStyle(ChatFormatting.GREEN), true);
        } else {
            // Refund if bridge couldn't open (e.g. obstacle inside ring)
            sp.getInventory().add(new ItemStack(SCContent9.CREDIT_CHIP.get(), BRIDGE_SHUTTLE_CHIPS));
            sp.displayClientMessage(Component.literal("Не удалось открыть вихрь — чипы возвращены.")
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    public static boolean consumeCreditChips(Player player, int amount) {
        var chip = SCContent9.CREDIT_CHIP.get();
        var inv = player.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(chip)) total += s.getCount();
        }
        if (total < amount) return false;
        int left = amount;
        for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!s.is(chip)) continue;
            int take = Math.min(left, s.getCount());
            inv.removeItem(i, take);
            left -= take;
        }
        inv.setChanged();
        return true;
    }
}
