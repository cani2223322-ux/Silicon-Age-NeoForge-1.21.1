package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorSuit;
import com.sc.component.SCDataComponents;
import com.sc.machine.DrillHeadKind;
import com.sc.machine.SCToolType;
import com.sc.radiation.RadiationSC;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = SiliconAgeMod.MODID)
public final class EnergyArmorAndPasteSC {
    private static final ResourceLocation FLIGHT = SiliconAgeMod.id("energy_armor_flight");
    private static boolean radiationInstalled;
    private EnergyArmorAndPasteSC() {}

    private static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }
    private static void put(ItemStack s, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(key, value));
    }

    // IEnergyItemSC signatures and SCDataComponents package assumed from task.
    public static class ItemEnergyArmorSC extends ArmorItem implements IEnergyItemSC {
        private final ArmorSuit suit;
        private final ArmorItem.Type slot;

        public ItemEnergyArmorSC(ArmorSuit suit, Holder<ArmorMaterial> material,
                                 ArmorItem.Type slotType, Item.Properties props) {
            super(material, slotType, props.stacksTo(1));
            this.suit = suit;
            this.slot = slotType;
        }
        public ArmorSuit getSuit() { return suit; }
        public int getSingularLevel(ItemStack s) {
            return suit == ArmorSuit.SINGULAR ? Math.clamp(data(s).getInt("scSingLvl"), 1, 5) : 1;
        }
        public void setSingularLevel(ItemStack s, int level) {
            if (suit != ArmorSuit.SINGULAR) return;
            put(s, "scSingLvl", Math.clamp(level, 1, 5));
            s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(getEnergy(s), 0L));
            CompoundTag t = data(s), gases = t.getCompound("scGases");
            for (String gas : gases.getAllKeys())
                gases.putInt(gas, Math.clamp(gases.getInt(gas), 0, getGasCapacityMb(s, gas)));
            t.put("scGases", gases);
            s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        }
        private int scale(ItemStack s) { return 100 + 15 * (getSingularLevel(s) - 1); }
        public static int getJamTicks(ItemStack s) { return Math.max(0, data(s).getInt("scEmpJam")); }
        public static void setJamTicks(ItemStack s, int ticks) { put(s, "scEmpJam", Math.max(0, ticks)); }
        public static boolean isJammed(ItemStack s) { return getJamTicks(s) > 0; }
        public static int getChipMask(ItemStack s) { return data(s).getInt("scChips"); }
        public static boolean hasChip(ItemStack s, ArmorChipKind k) {
            return (getChipMask(s) & (1 << k.ordinal())) != 0;
        }
        public static boolean installChip(ItemStack s, ArmorChipKind k) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC) || hasChip(s, k)) return false;
            put(s, "scChips", getChipMask(s) | (1 << k.ordinal()));
            return true;
        }

        public long getMaxEnergy(ItemStack s) {
            return suit.maxCharge() * scale(s) * (hasChip(s, ArmorChipKind.POWER) ? 125L : 100L) / 10000L;
        }
        public long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }
        @Override public Tier getTier(ItemStack s) { return suit.chargeTier(); }
        @Override public long charge(ItemStack s, long amount, Tier chargerTier, boolean simulate) {
            if (amount <= 0 || chargerTier == null || chargerTier.ordinal() < suit.chargeTier().ordinal()) return 0L;
            long stored = getEnergy(s), n = Math.min(amount, getMaxEnergy(s) - stored);
            if (!simulate && n > 0)
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored + n, 0L));
            return n;
        }
        @Override public long discharge(ItemStack s, long amount, Tier targetTier, boolean simulate) {
            if (amount <= 0 || targetTier == null) return 0L;
            long stored = getEnergy(s), n = Math.min(amount, stored);
            if (!simulate && n > 0)
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored - n, 0L));
            return n;
        }
        @Override public boolean isBarVisible(ItemStack s) { return true; }
        @Override public int getBarWidth(ItemStack s) {
            return (int) Math.round(13.0 * getEnergy(s) / getMaxEnergy(s));
        }
        @Override public int getBarColor(ItemStack s) {
            return isJammed(s) ? 0xFF4040 : 0x30D5FF;
        }

        private static int cap(ArmorSuit suit, int n, int q, int e, int s) {
            return switch (suit) {
                case NANO -> n;
                case QUANTUM -> q;
                case EXO -> e;
                case SINGULAR -> s;
            };
        }
        public static int baseGasCapacityMb(ArmorSuit suit, ArmorItem.Type slot, String gasPath) {
            boolean chest = slot == Type.CHESTPLATE, head = slot == Type.HELMET;
            boolean legs = slot == Type.LEGGINGS, feet = slot == Type.BOOTS;
            if (gasPath == null || !(chest || head || legs || feet)) return 0;
            return switch (gasPath) {
                case "liquid_helium" -> chest ? cap(suit, 2000, 6000, 12000, 24000)
                        : cap(suit, 0, 1000, 2000, 4000);
                case "oxygen" -> head ? cap(suit, 2000, 4000, 8000, 12000) : 0;
                case "hydrogen" -> chest ? cap(suit, 0, 4000, 8000, 6000)
                        : feet ? cap(suit, 0, 2000, 4000, 8000) : 0;
                case "argon" -> chest ? cap(suit, 0, 1000, 2000, 4000) : 0;
                case "krypton" -> head ? cap(suit, 0, 1000, 1000, 4000) : 0;
                case "heavy_water" -> legs ? cap(suit, 0, 4000, 8000, 12000) : 0;
                case "deuterium" -> chest ? cap(suit, 0, 0, 4000, 8000) : 0;
                case "singular_matter" -> chest ? cap(suit, 0, 0, 0, 1000) : 0;
                default -> 0;
            };
        }
        public int getGasCapacityMb(ItemStack s, String gas) {
            return baseGasCapacityMb(suit, slot, gas) * scale(s)
                    * (hasChip(s, ArmorChipKind.CRYO_TANK) ? 150 : 100) / 10000;
        }
        public int getGasMb(ItemStack s, String gas) {
            int max = getGasCapacityMb(s, gas);
            return max == 0 ? 0 : Math.clamp(data(s).getCompound("scGases").getInt(gas), 0, max);
        }
        private void setGas(ItemStack s, String gas, int amount) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                CompoundTag gases = t.getCompound("scGases");
                if (amount > 0) gases.putInt(gas, amount); else gases.remove(gas);
                t.put("scGases", gases);
            });
        }
        public int fillGas(ItemStack s, String gas, int mb, boolean simulate) {
            int old = getGasMb(s, gas), n = Math.min(Math.max(0, mb), getGasCapacityMb(s, gas) - old);
            if (!simulate && n > 0) setGas(s, gas, old + n);
            return n;
        }
        public int drainGas(ItemStack s, String gas, int mb, boolean simulate) {
            int old = getGasMb(s, gas), n = Math.min(Math.max(0, mb), old);
            if (!simulate && n > 0) setGas(s, gas, old - n);
            return n;
        }
    }

    private static ItemEnergyArmorSC active(ItemStack s) {
        return s.getItem() instanceof ItemEnergyArmorSC a && !ItemEnergyArmorSC.isJammed(s)
                && a.getEnergy(s) > 0 ? a : null;
    }
    public static synchronized void installRadiationHook() {
        if (radiationInstalled) return;
        var previous = RadiationSC.fieldShield;
        RadiationSC.fieldShield = (p, incoming) -> {
            float absorbed = previous.shield(p, incoming);
            if (!(incoming > 0F) || p.level().isClientSide) return absorbed;
            absorbed = Float.isFinite(absorbed) ? Math.clamp(absorbed, 0F, incoming) : 0F;
            float remaining = incoming - absorbed, fraction = 0F;
            for (ItemStack s : p.getArmorSlots()) {
                var a = active(s);
                if (a == null || a.suit == ArmorSuit.NANO || a.getEnergy(s) < 20 || remaining <= 0) continue;
                a.discharge(s, 20, a.suit.chargeTier(), false);
                fraction += a.suit == ArmorSuit.SINGULAR ? 0.25F : 0.24F;
                if (a.slot == ArmorItem.Type.LEGGINGS && a.getGasMb(s, "heavy_water") > 0)
                    fraction += 0.04F;
            }
            return absorbed + remaining * Math.min(1F, fraction);
        };
        radiationInstalled = true;
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        float damage = event.getAmount(), absorbed = 0F;
        if (!(damage > 0F) || !Float.isFinite(damage)) return;
        for (ItemStack s : event.getEntity().getArmorSlots()) {
            var a = active(s);
            if (a == null) continue;
            float share = damage * 0.25F * switch (a.suit) {
                case NANO -> 0.85F;
                case QUANTUM -> 0.95F;
                case EXO -> 0.99F;
                case SINGULAR -> 1F;
            };
            double cost = a.suit.euPerDamage() * (ItemEnergyArmorSC.hasChip(s, ArmorChipKind.DEFENSE) ? 0.8 : 1.0);
            long paid = a.discharge(s, (long) Math.ceil(share * cost), a.suit.chargeTier(), false);
            absorbed += Math.min(share, (float) (paid / cost));
        }
        if (absorbed > 0F) event.setAmount(Math.max(0F, damage - absorbed));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player p = event.getEntity();
        if (p.level().isClientSide) return;
        for (ItemStack s : p.getArmorSlots()) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC)) continue;
            int jam = ItemEnergyArmorSC.getJamTicks(s);
            if (jam > 0) ItemEnergyArmorSC.setJamTicks(s, jam - 1);
        }
        ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
        var a = active(chest);
        boolean fly = false;
        if (a != null) {
            long budget = a.suit.chargeTier().getVoltage() * (ItemEnergyArmorSC.hasChip(chest, ArmorChipKind.POWER) ? 2L : 1L);
            for (int i = -2; i < 9 && budget > 0; i++) {
                if (i == p.getInventory().selected) continue;
                ItemStack target = i == -2 ? p.getMainHandItem() : i == -1 ? p.getOffhandItem() : p.getInventory().getItem(i);
                if (target == chest || !(target.getItem() instanceof IEnergyItemSC item)) continue;
                long offered = Math.min(budget, a.getEnergy(chest));
                if (offered <= 0) break;
                long accepted = item.charge(target, offered, a.suit.chargeTier(), false);
                budget -= a.discharge(chest, accepted, a.suit.chargeTier(), false);
            }
            if (a.getEnergy(chest) > 0) {
                if (a.suit.isExoClass()) {
                    long flightCost = a.suit == ArmorSuit.SINGULAR ? 32L : 16L;
                    if (p.getAbilities().flying) a.discharge(chest, flightCost, a.suit.chargeTier(), false);
                    fly = a.getEnergy(chest) >= flightCost;
                } else if (a.suit == ArmorSuit.QUANTUM) {
                    if (p.getAbilities().flying && p.tickCount % 20 == 0) a.drainGas(chest, "hydrogen", 1, false);
                    fly = a.getGasMb(chest, "hydrogen") > 0;
                }
            }
        }
        var flight = p.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight != null) {
            if (fly && flight.getModifier(FLIGHT) == null)
                flight.addTransientModifier(new AttributeModifier(FLIGHT, 1D, AttributeModifier.Operation.ADD_VALUE));
            if (!fly && flight.getModifier(FLIGHT) != null) flight.removeModifier(FLIGHT);
        }
        ItemStack helmet = p.getItemBySlot(EquipmentSlot.HEAD);
        var h = active(helmet);
        if (h != null && p.isUnderWater() && p.getAirSupply() < p.getMaxAirSupply()
                && (ItemEnergyArmorSC.hasChip(helmet, ArmorChipKind.OXYGEN_REGEN)
                || h.drainGas(helmet, "oxygen", 1, false) == 1)) p.setAirSupply(p.getMaxAirSupply());
        if (active(p.getItemBySlot(EquipmentSlot.FEET)) != null) p.fallDistance = 0F;
    }

    public static class ItemArmorChipSC extends Item {
        private final ArmorChipKind kind;
        public ItemArmorChipSC(ArmorChipKind kind, Properties props) { super(props.stacksTo(16)); this.kind = kind; }
        public ArmorChipKind getKind() { return kind; }
    }
    public static class ItemNanitePasteSC extends Item {
        public ItemNanitePasteSC(Properties props) { super(props.stacksTo(64)); }
    }

    public static class PasteRepairRecipe extends CustomRecipe {
        public static final float REPAIR_SHARE = 0.25F;
        public static final int MAX_REPAIRS = 3, MAX_PASTES = 8;
        public static final String NBT_KEY = "scPasteRepairs";
        public static final SimpleCraftingRecipeSerializer<PasteRepairRecipe> SERIALIZER =
                new SimpleCraftingRecipeSerializer<>(PasteRepairRecipe::new);
        public PasteRepairRecipe(CraftingBookCategory category) { super(category); }
        private static int weight(ItemStack s) {
            if (s.getItem() instanceof QuarryItemsSC.ItemDrillHeadSC drill) {
                var k = drill.getKind();
                return k.isUnbreakable() ? 0 : k == DrillHeadKind.DIAMOND ? 3 : k == DrillHeadKind.TUNGSTEN ? 2 : 1;
            }
            if (!(s.getItem() instanceof ItemToolSC tool)) return 0;
            return switch (tool.getToolType()) {
                case PHOTOMASK, SPUTTER_TARGET_COPPER, SPUTTER_TARGET_ALUMINIUM,
                        SPUTTER_TARGET_TUNGSTEN, DIAMOND_WIRE, DIAMOND_BLADE -> 1;
                case EUV_MASK -> 2;
                default -> 0;
            };
        }
        private static ItemStack find(CraftingInput input) {
            ItemStack tool = ItemStack.EMPTY;
            int pastes = 0;
            for (int i = 0; i < input.size(); i++) {
                ItemStack s = input.getItem(i);
                if (s.isEmpty()) continue;
                if (s.getItem() instanceof ItemNanitePasteSC) pastes++;
                else if (tool.isEmpty() && s.getDamageValue() > 0 && weight(s) > 0) tool = s;
                else return ItemStack.EMPTY;
            }
            if (tool.isEmpty()) return ItemStack.EMPTY;
            int done = data(tool).getInt(NBT_KEY);
            return done >= 0 && done < MAX_REPAIRS && pastes == Math.min(MAX_PASTES, (done + 1) * weight(tool))
                    ? tool : ItemStack.EMPTY;
        }
        @Override public boolean matches(CraftingInput input, Level level) { return !find(input).isEmpty(); }
        @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack result = find(input).copyWithCount(1);
            if (result.isEmpty()) return ItemStack.EMPTY;
            result.setDamageValue(Math.max(0, result.getDamageValue() - (int) Math.ceil(result.getMaxDamage() * REPAIR_SHARE)));
            put(result, NBT_KEY, data(result).getInt(NBT_KEY) + 1);
            return result;
        }
        @Override public boolean canCraftInDimensions(int w, int h) { return w * h >= 2; }
        @Override public RecipeSerializer<?> getSerializer() { return SERIALIZER; }
    }
}
