package com.sc.substrate;

import static com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind.*;

import com.sc.SiliconAgeMod;
import com.sc.block.ArmorStationsAndBlocksSC.ArmorStationBlockEntity;
import com.sc.block.ArmorStationsAndBlocksSC.BlockArmorStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.BlockSingularStationSC;
import com.sc.block.ArmorStationsAndBlocksSC.SingularStationBlockEntity;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.EmpModuleKind;
import com.sc.init.SCContent1;
import com.sc.init.SCContent7;
import com.sc.init.SCContent8;
import com.sc.init.SCContent9;
import com.sc.init.SCContent10;
import com.sc.material.Material;
import com.sc.material.MaterialItemKind;
import com.sc.material.SiliconMaterial;
import com.sc.material.SimpleComponentId;
import com.sc.substrate.SubstrateEnumsSC.RelicKind;
import com.sc.substrate.SubstrateMobEnumsSC.CombatLootKind;
import com.sc.substrate.SubstrateMobEnumsSC.NpcProfessionKind;
import com.sc.substrate.SubstrateMobEnumsSC.SubstrateMobKind;
import com.sc.substrate.SubstrateMobEnumsSC.TrophyKind;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class SettlementEconomyAndSquadsSC {
    private SettlementEconomyAndSquadsSC() {}

    public static final long STATION_EU = 10_000L;
    public static final long SINGULAR_STATION_EU = 1_000_000L;
    public static final int MAX_SQUAD = 4;
    public static final float SQUAD_DAMAGE_SHARE = 0.10F;

    public static class ItemCombatLootSC extends Item {
        private final CombatLootKind kind;

        public ItemCombatLootSC(CombatLootKind kind, Item.Properties props) {
            super(props);
            this.kind = kind;
        }

        public CombatLootKind getKind() {
            return kind;
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag f) {
            lines.add(Component.translatable("sc.tooltip.loot." + kind.legacyCamelKey()).withStyle(ChatFormatting.GRAY));
        }
    }

    public static class ItemTrophySC extends Item {
        private final TrophyKind kind;

        public ItemTrophySC(TrophyKind kind, Item.Properties props) {
            super(props);
            this.kind = kind;
        }

        public TrophyKind getKind() {
            return kind;
        }

        public ItemStack realStack() {
            return SCContent10.realStackForTrophy(kind);
        }

        @Override
        public boolean doesSneakBypassUse(ItemStack s, LevelReader level, BlockPos pos, Player p) {
            var b = level.getBlockState(pos).getBlock();
            return b instanceof BlockArmorStationSC || b instanceof BlockSingularStationSC;
        }

        @Override
        public void appendHoverText(ItemStack s, TooltipContext c, List<Component> lines, TooltipFlag f) {
            lines.add(Component.translatable("sc.tooltip.trophy", realStack().getHoverName()).withStyle(ChatFormatting.GRAY));
        }
    }

    private static void give(Player p, ItemStack stack) {
        p.getInventory().add(stack);
        if (!stack.isEmpty()) {
            p.drop(stack, false);
        }
    }

    public static class SettlementEconomySavedData extends SavedData {
        private final Map<UUID, Integer> trust = new HashMap<>();
        private final Map<UUID, Long> enemyUntil = new HashMap<>();
        private final Map<UUID, Integer> progress = new HashMap<>();
        private final Map<UUID, String> contracts = new HashMap<>();
        private final Map<UUID, UUID> squads = new HashMap<>();
        private final Map<UUID, UUID> invites = new HashMap<>();

        public static SettlementEconomySavedData get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(SettlementEconomySavedData::new, SettlementEconomySavedData::load, null),
                    "siliconage_settlement_economy"
            );
        }

        public int getTrust(UUID u) { return trust.getOrDefault(u, 0); }
        public void setTrust(UUID u, int n) { trust.put(u, Math.clamp(n, -200, 1000)); setDirty(); }
        public void addTrust(UUID u, int n) { setTrust(u, (int) Math.clamp((long) getTrust(u) + n, -200L, 1000L)); }
        public long getEnemyUntil(UUID u) { return enemyUntil.getOrDefault(u, 0L); }
        public void setEnemyUntil(UUID u, long gameTime) {
            if (gameTime <= 0L) {
                if (enemyUntil.remove(u) != null) setDirty();
            } else {
                enemyUntil.put(u, gameTime);
                setDirty();
            }
        }

        public boolean takeContract(UUID u, String id) {
            if (id == null || id.isBlank() || contracts.containsKey(u)) return false;
            contracts.put(u, id);
            progress.put(u, 0);
            setDirty();
            return true;
        }

        public String getContract(UUID u) { return contracts.getOrDefault(u, ""); }
        public int getContractProgress(UUID u) { return progress.getOrDefault(u, 0); }
        public UUID getSquadId(UUID u) { return squads.get(u); }

        public Set<UUID> getSquadMates(UUID u) {
            UUID id = squads.get(u);
            if (id == null) return Set.of();
            Set<UUID> result = new HashSet<>();
            squads.forEach((v, s) -> { if (id.equals(s) && !u.equals(v)) result.add(v); });
            return Set.copyOf(result);
        }

        public boolean joinOrCreateSquad(UUID inviter, UUID invitee) {
            if (inviter.equals(invitee) || squads.containsKey(invitee) || getSquadMates(inviter).size() >= MAX_SQUAD - 1) {
                return false;
            }
            squads.put(invitee, squads.computeIfAbsent(inviter, u -> UUID.randomUUID()));
            invites.remove(invitee);
            setDirty();
            return true;
        }

        public boolean leaveSquad(UUID u) {
            UUID id = squads.remove(u);
            if (id == null) return false;
            if (Collections.frequency(squads.values(), id) == 1) squads.values().remove(id);
            invites.values().removeIf(u::equals);
            setDirty();
            return true;
        }

        public void recordKill(ServerPlayer killer, Map<UUID, Float> damageShares) {
            recordKill(killer, damageShares, List.of());
        }

        public void recordKill(ServerPlayer killer, Map<UUID, Float> damageShares, List<ServerPlayer> extraCandidates) {
            UUID k = killer.getUUID();
            Set<UUID> mates = getSquadMates(k);
            List<ServerPlayer> candidates = new ArrayList<>(killer.serverLevel().getServer().getPlayerList().getPlayers());
            for (ServerPlayer lp : killer.serverLevel().players()) {
                if (!candidates.contains(lp)) candidates.add(lp);
            }
            for (ServerPlayer ep : extraCandidates) {
                if (!candidates.contains(ep)) candidates.add(ep);
            }
            if (!candidates.contains(killer)) candidates.add(killer);

            for (ServerPlayer p : candidates) {
                UUID u = p.getUUID();
                if (!contracts.containsKey(u)) continue;
                boolean sameTeam = killer.getTeam() != null && killer.isAlliedTo(p);
                if (!u.equals(k)) {
                    float share = damageShares.getOrDefault(u, 0.0F);
                    if (share + 1.0E-4F < SQUAD_DAMAGE_SHARE || (!mates.contains(u) && !sameTeam)) continue;
                }
                if (progress.merge(u, 1, Integer::sum) >= 5) {
                    contracts.remove(u);
                    progress.remove(u);
                    addTrust(u, 15);
                    give(p, new ItemStack(SCContent9.CREDIT_CHIP.get(), 8));
                }
                setDirty();
            }
        }

        @Override
        public CompoundTag save(CompoundTag root, HolderLookup.Provider provider) {
            Set<UUID> ids = new HashSet<>(trust.keySet());
            ids.addAll(enemyUntil.keySet());
            ids.addAll(contracts.keySet());
            ids.addAll(squads.keySet());
            ids.addAll(invites.keySet());
            ListTag list = new ListTag();
            for (UUID u : ids) {
                CompoundTag t = new CompoundTag();
                t.putUUID("Player", u);
                t.putInt("Trust", getTrust(u));
                long eu = getEnemyUntil(u);
                if (eu > 0L) t.putLong("EnemyUntil", eu);
                t.putString("Contract", getContract(u));
                t.putInt("Progress", getContractProgress(u));
                if (squads.containsKey(u)) t.putUUID("Squad", squads.get(u));
                if (invites.containsKey(u)) t.putUUID("Invite", invites.get(u));
                list.add(t);
            }
            root.put("Players", list);
            return root;
        }

        public static SettlementEconomySavedData load(CompoundTag root, HolderLookup.Provider provider) {
            var d = new SettlementEconomySavedData();
            for (Tag entry : root.getList("Players", Tag.TAG_COMPOUND)) {
                CompoundTag t = (CompoundTag) entry;
                if (!t.hasUUID("Player")) continue;
                UUID u = t.getUUID("Player");
                d.trust.put(u, Math.clamp(t.getInt("Trust"), -200, 1000));
                if (t.contains("EnemyUntil")) {
                    long eu = t.getLong("EnemyUntil");
                    if (eu > 0L) d.enemyUntil.put(u, eu);
                }
                if (!t.getString("Contract").isBlank()) {
                    d.contracts.put(u, t.getString("Contract"));
                    d.progress.put(u, Math.clamp(t.getInt("Progress"), 0, 4));
                }
                if (t.hasUUID("Squad")) d.squads.put(u, t.getUUID("Squad"));
                if (t.hasUUID("Invite")) d.invites.put(u, t.getUUID("Invite"));
            }
            return d;
        }
    }

    private static SettlementEconomySavedData data(ServerPlayer p) {
        return SettlementEconomySavedData.get(p.serverLevel());
    }

    private static ItemStack chips(int n) { return new ItemStack(SCContent9.CREDIT_CHIP.get(), n); }
    private static ItemStack silicon(SiliconMaterial m, int n) { return new ItemStack(SCContent1.siliconItem(m).get(), n); }
    private static ItemStack controller(int n) { return silicon(SiliconMaterial.CONTROLLER, n); }
    private static ItemStack component(SimpleComponentId id, int n) { return new ItemStack(SCContent1.component(id).get(), n); }
    private static ItemStack ingot(Material m, int n) { return new ItemStack(SCContent1.materialItem(m, MaterialItemKind.INGOT).get(), n); }
    private static ItemStack combatLoot(CombatLootKind k, int n) { return new ItemStack(SCContent10.combatLoot(k).get(), n); }
    private static TagKey<Item> cTag(String path) { return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path)); }

    public static List<ItemStack> requiredPartsForStation(TrophyKind kind) {
        if (kind.isSingularOnly()) return List.of(new ItemStack(SCContent10.SINGULAR_CLOT.get()));
        return switch (kind.priceGroup()) {
            case 1 -> List.of(controller(1));
            case 2 -> List.of(controller(2), component(SimpleComponentId.FOCUS_LENS, 2));
            case 0 -> switch (kind.tierOrdinal()) {
                case 0 -> List.of(controller(2));
                case 1 -> List.of(new ItemStack(SCContent1.siliconItem(SiliconMaterial.MEMORY_CHIP).get(), 2), controller(2));
                case 2 -> List.of(combatLoot(CombatLootKind.SHIELD_CORE, 2), ingot(Material.TANTALUM, 2));
                default -> throw new IllegalArgumentException(kind.name());
            };
            default -> throw new IllegalArgumentException(kind.name());
        };
    }

    private static boolean pay(Player p, List<ItemStack> costs) {
        return payWithTag(p, null, 0, costs);
    }

    private static boolean payWithTag(Player p, @org.jetbrains.annotations.Nullable TagKey<Item> tagA,
                                      int tagACount, List<ItemStack> costs) {
        var inv = p.getInventory();
        int[] used = new int[inv.getContainerSize()];
        if (tagA != null && tagACount > 0) {
            int left = tagACount;
            for (int i = 0; i < used.length && left > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || !s.is(tagA)) continue;
                int n = Math.min(left, s.getCount() - used[i]);
                used[i] += n;
                left -= n;
            }
            if (left > 0) return false;
        }
        for (ItemStack cost : costs) {
            if (cost.isEmpty()) continue;
            int left = cost.getCount();
            for (int i = 0; i < used.length && left > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (!ItemStack.isSameItemSameComponents(s, cost)) continue;
                int n = Math.min(left, s.getCount() - used[i]);
                used[i] += n;
                left -= n;
            }
            if (left > 0) return false;
        }
        for (int i = 0; i < used.length; i++) {
            if (used[i] > 0) inv.removeItem(i, used[i]);
        }
        inv.setChanged();
        return true;
    }

    public static boolean canAfford(Player p, TradeOffer offer) {
        if (offer == null) return false;
        var inv = p.getInventory();
        int[] used = new int[inv.getContainerSize()];
        if (offer.costATag() != null && offer.costACount() > 0) {
            int left = offer.costACount();
            for (int i = 0; i < used.length && left > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (s.isEmpty() || !s.is(offer.costATag())) continue;
                int n = Math.min(left, s.getCount() - used[i]);
                used[i] += n;
                left -= n;
            }
            if (left > 0) return false;
        } else {
            ItemStack a = offer.costA().get();
            if (!a.isEmpty() && !consumeDry(inv, used, a)) return false;
        }
        ItemStack b = offer.costB().get();
        return b.isEmpty() || consumeDry(inv, used, b);
    }

    private static boolean consumeDry(Inventory inv, int[] used, ItemStack cost) {
        int left = cost.getCount();
        for (int i = 0; i < used.length && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (!ItemStack.isSameItemSameComponents(s, cost)) continue;
            int n = Math.min(left, s.getCount() - used[i]);
            used[i] += n;
            left -= n;
        }
        return left == 0;
    }

    public static boolean restoreTrophyAtStation(ServerLevel level, BlockPos pos, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(held.getItem() instanceof ItemTrophySC trophy) || player.level() != level || player.isSpectator()) return false;
        var be = level.getBlockEntity(pos);
        boolean singular = be instanceof SingularStationBlockEntity;
        if (!singular && (!(be instanceof ArmorStationBlockEntity) || trophy.getKind().isSingularOnly())) {
            if (trophy.getKind().isSingularOnly()) {
                player.displayClientMessage(Component.translatable("sc.restore.singularOnly"), true);
            }
            return false;
        }
        long eu = singular ? SINGULAR_STATION_EU : STATION_EU;
        long stored = singular ? ((SingularStationBlockEntity) be).getEnergyStored() : ((ArmorStationBlockEntity) be).getEnergyStored();
        ItemStack result = trophy.realStack();
        if (result.isEmpty() || stored < eu || (!player.isCreative() && !pay(player, requiredPartsForStation(trophy.getKind())))) {
            return false;
        }
        if (singular) ((SingularStationBlockEntity) be).setEnergyStoredDirect(stored - eu);
        else ((ArmorStationBlockEntity) be).setEnergyStoredDirect(stored - eu);
        be.setChanged();
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(hand, result);
        else give(player, result);
        return true;
    }

    @SubscribeEvent
    public static void onRightClickStation(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getItemStack().getItem() instanceof ItemTrophySC t)
                || !t.doesSneakBypassUse(e.getItemStack(), e.getLevel(), e.getPos(), e.getEntity())) {
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        if (e.getLevel() instanceof ServerLevel l) {
            restoreTrophyAtStation(l, e.getPos(), e.getEntity(), e.getHand());
        }
    }

    public record TradeOffer(
            String id,
            NpcProfessionKind profession,
            int minTrust,
            Supplier<ItemStack> costA,
            Supplier<ItemStack> costB,
            Supplier<ItemStack> result,
            int trustGain,
            @org.jetbrains.annotations.Nullable TagKey<Item> costATag,
            int costACount
    ) {
        public TradeOffer(String id, NpcProfessionKind profession, int minTrust,
                          Supplier<ItemStack> costA, Supplier<ItemStack> costB,
                          Supplier<ItemStack> result, int trustGain) {
            this(id, profession, minTrust, costA, costB, result, trustGain, null, 0);
        }

        public boolean isAvailableInPack() {
            if (costATag == null) {
                return !costA.get().isEmpty() && !result.get().isEmpty();
            }
            return !resolveTagSample(costATag, costACount).isEmpty() && !result.get().isEmpty();
        }

        public ItemStack displayCostA() {
            if (costATag != null) {
                ItemStack sample = resolveTagSample(costATag, costACount);
                if (!sample.isEmpty()) return sample;
            }
            return costA.get();
        }
    }

    public static ItemStack resolveTagSample(TagKey<Item> tag, int count) {
        var opt = BuiltInRegistries.ITEM.getTag(tag);
        if (opt.isEmpty()) return ItemStack.EMPTY;
        var set = opt.get();
        if (set.size() == 0) return ItemStack.EMPTY;
        // Prefer vanilla or siliconage item for clean recognizable icon
        Item first = null;
        for (var holder : set) {
            Item item = holder.value();
            if (first == null) first = item;
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
            if ("minecraft".equals(key.getNamespace()) || SiliconAgeMod.MODID.equals(key.getNamespace())) {
                return new ItemStack(item, Math.max(1, count));
            }
        }
        return first != null ? new ItemStack(first, Math.max(1, count)) : ItemStack.EMPTY;
    }

    private static TradeOffer tagSale(String id, NpcProfessionKind prof, TagKey<Item> tag, int count, int chipsOut) {
        return new TradeOffer(id, prof, -200, () -> resolveTagSample(tag, count),
                () -> ItemStack.EMPTY, () -> chips(chipsOut), 1, tag, count);
    }

    private static final List<TradeOffer> OFFERS = List.of(
            // --- Technologist ---
            new TradeOffer("techWafers", TECHNOLOGIST, -200, () -> silicon(SiliconMaterial.SI_WAFER, 16), () -> ItemStack.EMPTY, () -> chips(3), 1),
            new TradeOffer("techNaturalWafer", TECHNOLOGIST, -200, () -> combatLoot(CombatLootKind.NATURAL_WAFER, 4), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("techGaAs", TECHNOLOGIST, 10, () -> chips(6), () -> silicon(SiliconMaterial.SI_WAFER, 1), () -> silicon(SiliconMaterial.GAAS_WAFER, 1), 1),
            new TradeOffer("techControllers", TECHNOLOGIST, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> controller(2), 1),
            // --- Metallurgist ---
            tagSale("metGermanium", METALLURGIST, cTag("ingots/germanium"), 6, 2),
            new TradeOffer("metNiobium", METALLURGIST, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> ingot(Material.NIOBIUM, 2), 1),
            new TradeOffer("metTantalum", METALLURGIST, 0, () -> chips(6), () -> ItemStack.EMPTY, () -> ingot(Material.TANTALUM, 2), 1),
            new TradeOffer("metHafnium", METALLURGIST, 25, () -> chips(8), () -> ItemStack.EMPTY, () -> ingot(Material.HAFNIUM, 2), 1),
            // --- Gas Technician ---
            new TradeOffer("gasBoiledLoop", GAS_TECH, -200, () -> combatLoot(CombatLootKind.BOILED_LOOP, 1), () -> ItemStack.EMPTY, () -> chips(3), 1),
            new TradeOffer("gasPtfe", GAS_TECH, -200, () -> component(SimpleComponentId.PTFE_SHEET, 6), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("gasHelium", GAS_TECH, 0, () -> chips(6), () -> ItemStack.EMPTY, () -> component(SimpleComponentId.LIQUID_HE_CELL, 2), 1),
            new TradeOffer("gasDeuterium", GAS_TECH, 25, () -> chips(12), () -> ItemStack.EMPTY, () -> component(SimpleComponentId.DEUTERIUM_CELL, 1), 1),
            // --- Rift Cartographer ---
            new TradeOffer("cartLenses", CARTOGRAPHER, -200, () -> component(SimpleComponentId.LENS, 6), () -> ItemStack.EMPTY, () -> chips(1), 1),
            new TradeOffer("cartCapsule", CARTOGRAPHER, 0, () -> chips(8), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent8.RETURN_CAPSULE.get()), 1),
            new TradeOffer("cartMap", CARTOGRAPHER, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent9.SETTLEMENT_MAP.get()), 1),
            new TradeOffer("cartRuinFinder", CARTOGRAPHER, 25, () -> chips(10), () -> component(SimpleComponentId.FOCUS_LENS, 1), () -> new ItemStack(SCContent9.RUIN_FINDER.get()), 2),
            new TradeOffer("cartArenaCoordinator", CARTOGRAPHER, 100, () -> chips(16), () -> new ItemStack(SCContent10.SINGULAR_CRUMB.get()), () -> new ItemStack(SCContent9.ARENA_COORDINATOR.get()), 3),
            // --- Elder / Ambassador ---
            new TradeOffer("elderCargo", ELDER, -200, () -> combatLoot(CombatLootKind.STOLEN_CARGO, 1), () -> ItemStack.EMPTY, () -> chips(4), 15),
            new TradeOffer("elderRelay", ELDER, 50, () -> chips(24), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent9.RELAY.get()), 2),
            new TradeOffer("elderCrumb", ELDER, 100, () -> chips(16), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent10.SINGULAR_CRUMB.get()), 2),
            new TradeOffer("elderLithoModule", ELDER, 250, () -> chips(48), () -> new ItemStack(SCContent9.relic(RelicKind.BREAKDOWN_MATRIX).get()), () -> new ItemStack(SCContent9.LITHO_MODULE.get()), 5),
            // --- Power Engineer ---
            new TradeOffer("peParts", POWER_ENGINEER, -200, () -> component(SimpleComponentId.CAPACITOR, 4), () -> component(SimpleComponentId.RESISTOR, 2), () -> chips(1), 1),
            new TradeOffer("peCellHV", POWER_ENGINEER, 0, () -> chips(6), () -> ItemStack.EMPTY, () -> component(SimpleComponentId.ENERGY_CELL_HV, 1), 1),
            new TradeOffer("peHeLoop", POWER_ENGINEER, 25, () -> chips(12), () -> ItemStack.EMPTY, () -> component(SimpleComponentId.HE_LOOP_MODULE, 1), 1),
            // --- Armourer ---
            new TradeOffer("armDefenseChip", ARMOURER, 25, () -> chips(12), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent7.chip(ArmorChipKind.DEFENSE).get()), 1),
            new TradeOffer("armModCapacity", ARMOURER, 25, () -> chips(16), () -> component(SimpleComponentId.TANTALUM_CAPACITOR, 4), () -> new ItemStack(SCContent7.EMP_MODULES.get(EmpModuleKind.CAPACITY).get()), 1),
            new TradeOffer("armModCooling", ARMOURER, 25, () -> chips(16), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent7.EMP_MODULES.get(EmpModuleKind.COOLING).get()), 1),
            new TradeOffer("armModFocus", ARMOURER, 100, () -> chips(24), () -> component(SimpleComponentId.FOCUS_LENS, 2), () -> new ItemStack(SCContent7.EMP_MODULES.get(EmpModuleKind.FOCUS).get()), 2),
            // --- Salvager ---
            new TradeOffer("salFirmware", SALVAGER, -200, () -> combatLoot(CombatLootKind.SHELL_FIRMWARE, 4), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("salNanoScrap", SALVAGER, -200, () -> combatLoot(CombatLootKind.NANO_SCRAP, 2), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("salQuantumScrap", SALVAGER, -200, () -> combatLoot(CombatLootKind.QUANTUM_SCRAP, 2), () -> ItemStack.EMPTY, () -> chips(4), 1),
            new TradeOffer("salExoScrap", SALVAGER, -200, () -> combatLoot(CombatLootKind.EXO_SCRAP, 2), () -> ItemStack.EMPTY, () -> chips(6), 1),
            new TradeOffer("salSingularScrap", SALVAGER, -200, () -> combatLoot(CombatLootKind.SINGULAR_SCRAP, 2), () -> ItemStack.EMPTY, () -> chips(8), 1),
            new TradeOffer("salNaniteDust", SALVAGER, -200, () -> combatLoot(CombatLootKind.NANITE_DUST, 2), () -> ItemStack.EMPTY, () -> chips(3), 1),
            new TradeOffer("salInductionThread", SALVAGER, -200, () -> combatLoot(CombatLootKind.INDUCTION_THREAD, 4), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("salPlasmaCondensate", SALVAGER, -200, () -> combatLoot(CombatLootKind.PLASMA_CONDENSATE, 2), () -> ItemStack.EMPTY, () -> chips(3), 1),
            // --- Dispatcher (Embassy) ---
            new TradeOffer("dispEmbassyFinder", DISPATCHER, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent9.EMBASSY_FINDER.get()), 1),
            new TradeOffer("dispSettlementMap", DISPATCHER, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent9.SETTLEMENT_MAP.get()), 1),
            new TradeOffer("dispReturnCapsule", DISPATCHER, 10, () -> chips(8), () -> ItemStack.EMPTY, () -> new ItemStack(SCContent8.RETURN_CAPSULE.get()), 1),
            // --- Quartermaster (Embassy): sells electronics + buys Overworld & 1.21.1 modpack materials via Common Tags ---
            new TradeOffer("qmTransistors", QUARTERMASTER, 0, () -> chips(4), () -> ItemStack.EMPTY, () -> silicon(SiliconMaterial.TRANSISTOR, 8), 1),
            new TradeOffer("qmMemoryChips", QUARTERMASTER, 0, () -> chips(6), () -> ItemStack.EMPTY, () -> silicon(SiliconMaterial.MEMORY_CHIP, 2), 1),
            new TradeOffer("qmControllers", QUARTERMASTER, 0, () -> chips(8), () -> ItemStack.EMPTY, () -> controller(1), 1),
            new TradeOffer("qmBread", QUARTERMASTER, -200, () -> new ItemStack(Items.BREAD, 16), () -> ItemStack.EMPTY, () -> chips(1), 1),
            tagSale("qmLogs", QUARTERMASTER, ItemTags.LOGS, 32, 1),
            new TradeOffer("qmCoal", QUARTERMASTER, -200, () -> new ItemStack(Items.COAL, 16), () -> ItemStack.EMPTY, () -> chips(1), 1),
            new TradeOffer("qmBeef", QUARTERMASTER, -200, () -> new ItemStack(Items.COOKED_BEEF, 8), () -> ItemStack.EMPTY, () -> chips(1), 1),
            new TradeOffer("qmLeather", QUARTERMASTER, -200, () -> new ItemStack(Items.LEATHER, 8), () -> ItemStack.EMPTY, () -> chips(1), 1),
            tagSale("qmGlass", QUARTERMASTER, cTag("glass_blocks"), 32, 1),
            tagSale("qmObsidian", QUARTERMASTER, cTag("obsidians"), 8, 1),
            tagSale("qmRedstone", QUARTERMASTER, cTag("dusts/redstone"), 24, 1),
            tagSale("qmGlowstone", QUARTERMASTER, cTag("dusts/glowstone"), 16, 1),
            tagSale("qmLapis", QUARTERMASTER, cTag("gems/lapis"), 16, 1),
            tagSale("qmQuartz", QUARTERMASTER, cTag("gems/quartz"), 16, 1),
            tagSale("qmIron", QUARTERMASTER, cTag("ingots/iron"), 8, 2),
            tagSale("qmGold", QUARTERMASTER, cTag("ingots/gold"), 4, 2),
            new TradeOffer("qmBlaze", QUARTERMASTER, -200, () -> new ItemStack(Items.BLAZE_ROD, 4), () -> ItemStack.EMPTY, () -> chips(2), 1),
            new TradeOffer("qmPearl", QUARTERMASTER, -200, () -> new ItemStack(Items.ENDER_PEARL, 4), () -> ItemStack.EMPTY, () -> chips(2), 1),
            tagSale("qmEmerald", QUARTERMASTER, cTag("gems/emerald"), 2, 3),
            tagSale("qmDiamond", QUARTERMASTER, cTag("gems/diamond"), 1, 2),
            // 1.21.1 Tech/Magic Modpack Common Tags (automatically active when corresponding mod is installed!)
            tagSale("qmIngotCopper", QUARTERMASTER, cTag("ingots/copper"), 16, 1),
            tagSale("qmIngotTin", QUARTERMASTER, cTag("ingots/tin"), 16, 1),
            tagSale("qmIngotLead", QUARTERMASTER, cTag("ingots/lead"), 16, 1),
            tagSale("qmIngotSilver", QUARTERMASTER, cTag("ingots/silver"), 6, 2),
            tagSale("qmIngotBronze", QUARTERMASTER, cTag("ingots/bronze"), 12, 1),
            tagSale("qmIngotSteel", QUARTERMASTER, cTag("ingots/steel"), 8, 2),
            tagSale("qmIngotNickel", QUARTERMASTER, cTag("ingots/nickel"), 8, 2),
            tagSale("qmIngotZinc", QUARTERMASTER, cTag("ingots/zinc"), 12, 1),
            tagSale("qmIngotBrass", QUARTERMASTER, cTag("ingots/brass"), 6, 2),
            tagSale("qmIngotOsmium", QUARTERMASTER, cTag("ingots/osmium"), 8, 2),
            tagSale("qmIngotUranium", QUARTERMASTER, cTag("ingots/uranium"), 6, 2),
            tagSale("qmIngotElectrum", QUARTERMASTER, cTag("ingots/electrum"), 4, 2),
            tagSale("qmIngotInvar", QUARTERMASTER, cTag("ingots/invar"), 6, 2),
            tagSale("qmIngotAluminum", QUARTERMASTER, cTag("ingots/aluminum"), 12, 1),
            tagSale("qmIngotDesh", QUARTERMASTER, cTag("ingots/desh"), 2, 2),
            tagSale("qmIngotOstrum", QUARTERMASTER, cTag("ingots/ostrum"), 2, 3),
            tagSale("qmGemCertusQuartz", QUARTERMASTER, cTag("gems/certus_quartz"), 8, 1),
            tagSale("qmGemFluix", QUARTERMASTER, cTag("gems/fluix"), 4, 1),
            tagSale("qmIngotEnergeticAlloy", QUARTERMASTER, cTag("ingots/energetic_alloy"), 2, 2),
            tagSale("qmIngotVibrantAlloy", QUARTERMASTER, cTag("ingots/vibrant_alloy"), 1, 2),
            tagSale("qmIngotDarkSteel", QUARTERMASTER, cTag("ingots/dark_steel"), 4, 2)
    );

    public static List<TradeOffer> allOffers() {
        return OFFERS;
    }

    public static List<TradeOffer> offersFor(NpcProfessionKind profession) {
        return OFFERS.stream()
                .filter(o -> o.profession() == profession && o.isAvailableInPack())
                .toList();
    }

    public static boolean executeOffer(ServerPlayer player, TradeOffer offer) {
        if (offer == null || !OFFERS.contains(offer) || !offer.isAvailableInPack() || player.isSpectator()
                || data(player).getTrust(player.getUUID()) < offer.minTrust()) {
            return false;
        }
        ItemStack out = offer.result().get();
        if (out.isEmpty()) return false;
        boolean paid = offer.costATag() != null
                ? payWithTag(player, offer.costATag(), offer.costACount(), List.of(offer.costB().get()))
                : pay(player, List.of(offer.costA().get(), offer.costB().get()));
        if (!paid) return false;
        give(player, out);
        data(player).addTrust(player.getUUID(), offer.trustGain());
        return true;
    }

    public static class TunerTradeMenu extends AbstractContainerMenu {
        private final NpcProfessionKind prof;
        private final int entityId;
        private final DataSlot trust = DataSlot.standalone();
        private final Player owner;

        public static TunerTradeMenu fromNetwork(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
            return new TunerTradeMenu(id, inv, NpcProfessionKind.byOrdinal(buf.readVarInt()), buf.readVarInt());
        }

        public static final int BTN_CONTRACT = 1000;
        public static final int INV_X = 48;
        public static final int INV_Y = 142;
        public static final int HOTBAR_Y = 200;

        public TunerTradeMenu(int id, Inventory inv, NpcProfessionKind prof, int entityId) {
            super(SCContent10.TUNER_TRADE_MENU.get(), id);
            this.prof = prof;
            this.entityId = entityId;
            this.owner = inv.player;
            for (int i = 0; i < 27; i++) addSlot(new Slot(inv, i + 9, INV_X + i % 9 * 18, INV_Y + i / 9 * 18));
            for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, INV_X + i * 18, HOTBAR_Y));
            addDataSlot(trust);
            refresh();
        }

        private void refresh() {
            if (owner instanceof ServerPlayer p) trust.set(data(p).getTrust(p.getUUID()));
        }

        @Override public void broadcastChanges() { refresh(); super.broadcastChanges(); }
        public NpcProfessionKind getProfession() { return prof; }
        public int getSyncedTrust() { return trust.get(); }
        public List<TradeOffer> getOffers() { return offersFor(prof); }

        @Override
        public boolean stillValid(Player p) {
            if (p != owner) return false;
            if (entityId < 0) return true;
            return p.level().getEntity(entityId) instanceof Mob m
                    && m.isAlive()
                    && p.distanceToSqr(m) <= 64.0
                    && !(p instanceof ServerPlayer sp && SettlementAggroSC.isHostileTo(sp, m));
        }

        @Override public ItemStack quickMoveStack(Player p, int index) { return ItemStack.EMPTY; }

        @Override
        public boolean clickMenuButton(Player player, int buttonId) {
            if (!(player instanceof ServerPlayer p) || !stillValid(p) || p.isSpectator()) return false;
            if (buttonId == BTN_CONTRACT || buttonId == 100) return data(p).takeContract(p.getUUID(), "hunt_renegades");
            var list = getOffers();
            return buttonId >= 0 && buttonId < list.size() && executeOffer(p, list.get(buttonId));
        }
    }

    public static void openTunerTrade(ServerPlayer sp, Mob tuner, NpcProfessionKind prof) {
        sp.openMenu(
                new SimpleMenuProvider(
                        (id, inv, p) -> new TunerTradeMenu(id, inv, prof, tuner.getId()),
                        Component.translatable(prof.langKey())
                ),
                buf -> {
                    buf.writeVarInt(prof.ordinal());
                    buf.writeVarInt(tuner.getId());
                }
        );
    }

    public static List<Mob> spawnCaravan(ServerLevel level, BlockPos pos) {
        List<Mob> mobs = new ArrayList<>();
        for (int i = -1; i <= 1; i++) {
            SubstrateMobKind kind = i == 0 ? SubstrateMobKind.CARAVAN_MASTER : SubstrateMobKind.CARAVAN_GUARD;
            Mob m = SCContent10.entityType(kind).create(level);
            if (m != null) {
                m.moveTo(pos.getX() + 0.5 + i * 2, pos.getY(), pos.getZ() + 0.5, 0.0F, 0.0F);
                if (level.addFreshEntity(m)) mobs.add(m);
            }
        }
        return mobs;
    }

    public static boolean inviteToSquad(ServerPlayer from, ServerPlayer to) {
        var d = data(from);
        if (from == to || d.getSquadId(to.getUUID()) != null || d.getSquadMates(from.getUUID()).size() >= MAX_SQUAD - 1) {
            return false;
        }
        d.invites.put(to.getUUID(), from.getUUID());
        d.setDirty();
        if (to.connection != null) {
            to.sendSystemMessage(Component.literal(from.getScoreboardName() + " -> /scsquad accept | /scsquad decline"));
        }
        return true;
    }

    public static boolean acceptSquadInvite(ServerPlayer p) {
        var d = data(p);
        UUID inviter = d.invites.get(p.getUUID());
        return inviter != null && d.joinOrCreateSquad(inviter, p.getUUID());
    }

    @SubscribeEvent
    public static void onInvite(PlayerInteractEvent.EntityInteract e) {
        if (e.getEntity() instanceof ServerPlayer p
                && e.getTarget() instanceof ServerPlayer t
                && e.getItemStack().is(SCContent9.CREDIT_CHIP.get())) {
            inviteToSquad(p, t);
            e.setCanceled(true);
            e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));
        }
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("scsquad")
                .requires(s -> s.hasPermission(0))
                .then(Commands.literal("status").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    p.sendSystemMessage(Component.literal("Squad: " + data(p).getSquadId(p.getUUID())
                            + " mates=" + data(p).getSquadMates(p.getUUID()).size()));
                    return 1;
                }))
                .then(Commands.literal("leave").executes(c ->
                        data(c.getSource().getPlayerOrException()).leaveSquad(c.getSource().getPlayerOrException().getUUID()) ? 1 : 0))
                .then(Commands.literal("accept").executes(c ->
                        acceptSquadInvite(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("decline").executes(c -> {
                    var p = c.getSource().getPlayerOrException();
                    var d = data(p);
                    boolean removed = d.invites.remove(p.getUUID()) != null;
                    if (removed) d.setDirty();
                    return removed ? 1 : 0;
                }))
                .then(Commands.literal("invite").then(Commands.argument("target", EntityArgument.player()).executes(c ->
                        inviteToSquad(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "target")) ? 1 : 0))));
    }
}
