package com.sc.item;

import com.sc.SiliconAgeMod;
import com.sc.component.SCDataComponents;
import com.sc.energy.IEnergyItemSC;
import com.sc.energy.Tier;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ArmorCoreKind;
import com.sc.equipment.ArmorSuit;
import com.sc.equipment.SingularScheme;
import com.sc.machine.DrillHeadKind;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Modular Silicon Age energy armor items, energy cores, functional chips, and nanite paste.
 * Runtime tick/damage/effect logic lives in {@link ArmorLogicHandlerSC}.
 */
public final class EnergyArmorAndPasteSC {
    public static final int ARMOR_DATA_VERSION = 2;

    public static final int CORE_AUTO = 0;
    public static final int CORE_ON = 1;
    public static final int CORE_OFF = 2;

    public static final int POWER_NORMAL = 0;
    public static final int POWER_ECO = 1;
    public static final int POWER_COMBAT = 2;

    /** Glow LED tint palette (0 = suit's native colour, 1..9 = custom RGB). */
    public static final int[] GLOW_COLORS = {
            0, 0xFF4040, 0xFF9A30, 0xFFE040, 0x50FF70,
            0x40E0FF, 0x4A7CFF, 0xB060FF, 0xFF60C0, 0xFFFFFF
    };

    private static final String KEY_VER = "scArmorVer";
    private static final String KEY_CHIPS_MASK = "scChips";
    private static final String KEY_CHIP_IDS = "scChipIds";
    private static final String KEY_CHIP_OFF = "scChipOff";
    private static final String KEY_CORE = "scCore";
    private static final String KEY_CORE_MODE = "scCoreMode";
    private static final String KEY_POWER_MODE = "scPowerMode";
    private static final String KEY_SCHEME = "scScheme";
    private static final String KEY_GLOW_COLOR = "scGlowColor";
    private static final String KEY_SING_LVL = "scSingLvl";
    private static final String KEY_EMP_JAM = "scEmpJam";
    private static final String KEY_GASES = "scGases";
    private static final String KEY_HEAT = "scHeat";
    private static final String KEY_OVERHEAT = "scOverheat";
    private static final String KEY_FLYING = "scFlying";

    private EnergyArmorAndPasteSC() {}

    public static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void putInt(ItemStack s, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putInt(key, value));
    }

    public static synchronized void installRadiationHook() {
        ArmorLogicHandlerSC.installRadiationHook();
    }

    public static class ItemEnergyArmorSC extends ArmorItem implements IEnergyItemSC {
        private final ArmorSuit suit;
        private final ArmorItem.Type slot;

        public ItemEnergyArmorSC(ArmorSuit suit, Holder<ArmorMaterial> material,
                                 ArmorItem.Type slotType, Item.Properties props) {
            super(material, slotType, props.stacksTo(1));
            this.suit = suit;
            this.slot = slotType;
        }

        public ArmorSuit getSuit() {
            return suit;
        }

        public ArmorItem.Type getSlotType() {
            return slot;
        }

        @Override
        public net.minecraft.resources.ResourceLocation getArmorTexture(
                ItemStack stack, net.minecraft.world.entity.Entity entity,
                net.minecraft.world.entity.EquipmentSlot eqSlot,
                ArmorMaterial.Layer layer, boolean innerModel) {
            String base = suit == ArmorSuit.SINGULAR
                    ? "singular_" + getScheme(stack).key()
                    : suit.slug();
            return SiliconAgeMod.id("textures/models/armor/" + base + "_layer_" + (innerModel ? 2 : 1) + ".png");
        }

        // ---- NBT versioned migration ----

        public static void ensureMigrated(ItemStack s) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC)) return;
            CompoundTag t = data(s);
            if (t.getInt(KEY_VER) >= ARMOR_DATA_VERSION) return;
            int legacyMask = t.getInt(KEY_CHIPS_MASK);
            ListTag ids = t.contains(KEY_CHIP_IDS, Tag.TAG_LIST)
                    ? t.getList(KEY_CHIP_IDS, Tag.TAG_STRING)
                    : new ListTag();
            Set<String> seen = new LinkedHashSet<>();
            for (int i = 0; i < ids.size(); i++) {
                ArmorChipKind k = ArmorChipKind.bySlug(ids.getString(i));
                if (k != null) seen.add(k.slug());
            }
            for (ArmorChipKind k : ArmorChipKind.values()) {
                if (k.ordinal() < 31 && (legacyMask & (1 << k.ordinal())) != 0) {
                    seen.add(k.slug());
                }
            }
            ListTag rebuilt = new ListTag();
            int rebuiltMask = 0;
            for (String slug : seen) {
                ArmorChipKind k = ArmorChipKind.bySlug(slug);
                if (k != null) {
                    rebuilt.add(StringTag.valueOf(k.slug()));
                    if (k.ordinal() < 31) rebuiltMask |= (1 << k.ordinal());
                }
            }
            t.put(KEY_CHIP_IDS, rebuilt);
            t.putInt(KEY_CHIPS_MASK, rebuiltMask);
            t.putInt(KEY_VER, ARMOR_DATA_VERSION);
            s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        }

        // ---- Singular level & colour scheme ----

        public int getSingularLevel(ItemStack s) {
            return suit == ArmorSuit.SINGULAR ? Math.clamp(data(s).getInt(KEY_SING_LVL), 1, 5) : 1;
        }

        public void setSingularLevel(ItemStack s, int level) {
            if (suit != ArmorSuit.SINGULAR) return;
            putInt(s, KEY_SING_LVL, Math.clamp(level, 1, 5));
            s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(getEnergy(s), 0L));
            clampAllGases(s);
        }

        public static SingularScheme getScheme(ItemStack s) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a) || a.suit != ArmorSuit.SINGULAR) {
                return SingularScheme.A;
            }
            return SingularScheme.byKey(data(s).getString(KEY_SCHEME));
        }

        public static void setScheme(ItemStack s, SingularScheme scheme) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a) || a.suit != ArmorSuit.SINGULAR || scheme == null) {
                return;
            }
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putString(KEY_SCHEME, scheme.key()));
        }

        public static int getGlowColorIndex(ItemStack s) {
            return Math.clamp(data(s).getInt(KEY_GLOW_COLOR), 0, GLOW_COLORS.length - 1);
        }

        public static void setGlowColorIndex(ItemStack s, int index) {
            putInt(s, KEY_GLOW_COLOR, Math.clamp(index, 0, GLOW_COLORS.length - 1));
        }

        public static int getGlowColorRgb(ItemStack s) {
            return GLOW_COLORS[getGlowColorIndex(s)];
        }

        private int scale(ItemStack s) {
            return 100 + 15 * (getSingularLevel(s) - 1);
        }

        // ---- EMP suppression ----

        public static int getJamTicks(ItemStack s) {
            return Math.max(0, data(s).getInt(KEY_EMP_JAM));
        }

        public static void setJamTicks(ItemStack s, int ticks) {
            putInt(s, KEY_EMP_JAM, Math.max(0, ticks));
        }

        public static boolean isJammed(ItemStack s) {
            return getJamTicks(s) > 0;
        }

        // ---- Thermal Heat & Overheat (100% triggers overheat; cools below 60% to resume) ----

        public int getMaxHeat(ItemStack s) {
            return Math.max(50, suit.heatCapacity() * scale(s) / 100);
        }

        public int getHeat(ItemStack s) {
            return Math.clamp(data(s).getInt(KEY_HEAT), 0, getMaxHeat(s));
        }

        public int getHeatPercent(ItemStack s) {
            return getHeat(s) * 100 / Math.max(1, getMaxHeat(s));
        }

        public static boolean isOverheated(ItemStack s) {
            return data(s).getBoolean(KEY_OVERHEAT);
        }

        public static boolean isFlightVisualActive(ItemStack s) {
            return data(s).getBoolean(KEY_FLYING);
        }

        public static void setFlightVisualActive(ItemStack s, boolean active) {
            if (isFlightVisualActive(s) == active) return;
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                if (active) t.putBoolean(KEY_FLYING, true);
                else t.remove(KEY_FLYING);
            });
        }

        public void setHeat(ItemStack s, int heat) {
            int max = getMaxHeat(s);
            int cur = getHeat(s);
            int clamped = Math.clamp(heat, 0, max);
            boolean wasOver = isOverheated(s);
            boolean nextOver = wasOver ? (clamped > max * 60 / 100) : (clamped >= max);
            if (clamped == cur && nextOver == wasOver) return;
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                t.putInt(KEY_HEAT, clamped);
                if (nextOver) t.putBoolean(KEY_OVERHEAT, true);
                else t.remove(KEY_OVERHEAT);
            });
        }

        /** Adds (or subtracts) heat and returns true if piece just transitioned into overheat. */
        public boolean addHeat(ItemStack s, int delta) {
            if (delta == 0) return false;
            boolean before = isOverheated(s);
            setHeat(s, getHeat(s) + delta);
            return !before && isOverheated(s);
        }

        // ---- Power mode ----

        public static int getPowerMode(ItemStack s) {
            return Math.clamp(data(s).getInt(KEY_POWER_MODE), 0, 2);
        }

        public static void setPowerMode(ItemStack s, int mode) {
            putInt(s, KEY_POWER_MODE, Math.clamp(mode, 0, 2));
        }

        public static String powerModeName(int mode) {
            return switch (Math.clamp(mode, 0, 2)) {
                case POWER_ECO -> "ЭКОНОМ";
                case POWER_COMBAT -> "БОЙ";
                default -> "СТАНДАРТ";
            };
        }

        // ---- Energy Core (chestplate micro-reactor, Deuterium) ----

        public static ArmorCoreKind getCore(ItemStack s) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a) || a.slot != Type.CHESTPLATE) return null;
            return ArmorCoreKind.bySlug(data(s).getString(KEY_CORE));
        }

        public static int getCoreMode(ItemStack s) {
            return Math.clamp(data(s).getInt(KEY_CORE_MODE), CORE_AUTO, CORE_OFF);
        }

        public static void setCoreMode(ItemStack s, int mode) {
            putInt(s, KEY_CORE_MODE, Math.clamp(mode, CORE_AUTO, CORE_OFF));
        }

        public static String coreModeName(int mode) {
            return switch (Math.clamp(mode, CORE_AUTO, CORE_OFF)) {
                case CORE_ON -> "ВКЛ";
                case CORE_OFF -> "ВЫКЛ";
                default -> "АВТО";
            };
        }

        public static boolean canInstallCore(ItemStack s, ArmorCoreKind core) {
            return core != null
                    && s.getItem() instanceof ItemEnergyArmorSC a
                    && a.slot == Type.CHESTPLATE
                    && core.canInstallInto(a.suit)
                    && getCore(s) == null;
        }

        public static boolean installCore(ItemStack s, ArmorCoreKind core) {
            if (!canInstallCore(s, core)) return false;
            ensureMigrated(s);
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.putString(KEY_CORE, core.slug()));
            return true;
        }

        /**
         * Removes the installed Energy Core from the chestplate.
         * Returns the removed core and drains any leftover deuterium into {@code returnedGases}.
         */
        public static ArmorCoreKind removeCore(ItemStack s, Map<String, Integer> returnedGases) {
            ArmorCoreKind existing = getCore(s);
            if (existing == null || !(s.getItem() instanceof ItemEnergyArmorSC a)) return null;
            int leftoverD2 = a.getGasMb(s, "deuterium");
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                t.remove(KEY_CORE);
                CompoundTag gases = t.getCompound(KEY_GASES);
                gases.remove("deuterium");
                t.put(KEY_GASES, gases);
            });
            if (leftoverD2 > 0 && returnedGases != null) {
                returnedGases.merge("deuterium", leftoverD2, Integer::sum);
            }
            return existing;
        }

        // ---- Modular Chips (hybrid slot cap + tier gating + piece binding) ----

        public static List<ArmorChipKind> getInstalledChips(ItemStack s) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC)) return List.of();
            CompoundTag t = data(s);
            Set<ArmorChipKind> out = EnumSet.noneOf(ArmorChipKind.class);
            if (t.contains(KEY_CHIP_IDS, Tag.TAG_LIST)) {
                ListTag list = t.getList(KEY_CHIP_IDS, Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    ArmorChipKind k = ArmorChipKind.bySlug(list.getString(i));
                    if (k != null) out.add(k);
                }
            } else {
                int mask = t.getInt(KEY_CHIPS_MASK);
                for (ArmorChipKind k : ArmorChipKind.values()) {
                    if (k.ordinal() < 31 && (mask & (1 << k.ordinal())) != 0) out.add(k);
                }
            }
            return new ArrayList<>(out);
        }

        public static int getChipMask(ItemStack s) {
            int mask = 0;
            for (ArmorChipKind k : getInstalledChips(s)) {
                if (k.ordinal() < 31) mask |= (1 << k.ordinal());
            }
            return mask;
        }

        public static boolean hasChip(ItemStack s, ArmorChipKind k) {
            return k != null && getInstalledChips(s).contains(k);
        }

        public static int getMaxChipSlots(ItemStack s) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) return 0;
            return a.suit.maxChipSlots(a.slot, a.getSingularLevel(s));
        }

        public static boolean canInstallChip(ItemStack s, ArmorChipKind k) {
            if (k == null || !(s.getItem() instanceof ItemEnergyArmorSC a)) return false;
            if (!k.matchesSlot(a.slot) || !k.matchesSuit(a.suit)) return false;
            List<ArmorChipKind> current = getInstalledChips(s);
            return !current.contains(k) && current.size() < getMaxChipSlots(s);
        }

        public static String explainChipReject(ItemStack s, ArmorChipKind k) {
            if (k == null || !(s.getItem() instanceof ItemEnergyArmorSC a)) return "Неподходящий предмет";
            if (!k.matchesSlot(a.slot)) return "Чип только для: " + k.slotBind().ruLabel();
            if (!k.matchesSuit(a.suit)) return "Требуется броня тира T" + k.tier() + "+";
            List<ArmorChipKind> current = getInstalledChips(s);
            if (current.contains(k)) return "Чип уже установлен";
            if (current.size() >= getMaxChipSlots(s)) return "Нет свободных слотов (" + current.size() + "/" + getMaxChipSlots(s) + ")";
            return "";
        }

        public static boolean installChip(ItemStack s, ArmorChipKind k) {
            if (!canInstallChip(s, k)) return false;
            ensureMigrated(s);
            List<ArmorChipKind> chips = new ArrayList<>(getInstalledChips(s));
            chips.add(k);
            writeChipList(s, chips);
            return true;
        }

        /**
         * Removes an installed chip from armor and returns any excess/orphaned gases into {@code returnedGases}.
         */
        public static boolean removeChip(ItemStack s, ArmorChipKind k, Map<String, Integer> returnedGases) {
            if (k == null || !(s.getItem() instanceof ItemEnergyArmorSC a) || !hasChip(s, k)) return false;
            ensureMigrated(s);
            Map<String, Integer> before = snapshotAllGases(s);
            List<ArmorChipKind> chips = new ArrayList<>(getInstalledChips(s));
            chips.remove(k);
            writeChipList(s, chips);
            setChipDisabled(s, k, false);
            clampAndCollectExcessGases(s, before, returnedGases);
            if (k == ArmorChipKind.POWER) {
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(a.getEnergy(s), 0L));
            }
            return true;
        }

        public static List<ArmorChipKind> removeAllChips(ItemStack s, Map<String, Integer> returnedGases) {
            List<ArmorChipKind> removed = new ArrayList<>(getInstalledChips(s));
            if (removed.isEmpty() || !(s.getItem() instanceof ItemEnergyArmorSC a)) return List.of();
            ensureMigrated(s);
            Map<String, Integer> before = snapshotAllGases(s);
            writeChipList(s, List.of());
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.remove(KEY_CHIP_OFF));
            clampAndCollectExcessGases(s, before, returnedGases);
            s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(a.getEnergy(s), 0L));
            return removed;
        }

        private static void writeChipList(ItemStack s, List<ArmorChipKind> chips) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                ListTag list = new ListTag();
                int mask = 0;
                for (ArmorChipKind c : chips) {
                    list.add(StringTag.valueOf(c.slug()));
                    if (c.ordinal() < 31) mask |= (1 << c.ordinal());
                }
                t.put(KEY_CHIP_IDS, list);
                t.putInt(KEY_CHIPS_MASK, mask);
                t.putInt(KEY_VER, ARMOR_DATA_VERSION);
            });
        }

        // ---- Per-chip toggle switches ----

        public static boolean isChipDisabled(ItemStack s, ArmorChipKind k) {
            if (k == null || !k.toggleable()) return false;
            CompoundTag t = data(s);
            if (!t.contains(KEY_CHIP_OFF, Tag.TAG_LIST)) return false;
            ListTag list = t.getList(KEY_CHIP_OFF, Tag.TAG_STRING);
            String slug = k.slug();
            for (int i = 0; i < list.size(); i++) {
                if (slug.equals(list.getString(i))) return true;
            }
            return false;
        }

        public static void setChipDisabled(ItemStack s, ArmorChipKind k, boolean disabled) {
            if (k == null || !k.toggleable()) return;
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                Set<String> off = new LinkedHashSet<>();
                if (t.contains(KEY_CHIP_OFF, Tag.TAG_LIST)) {
                    ListTag list = t.getList(KEY_CHIP_OFF, Tag.TAG_STRING);
                    for (int i = 0; i < list.size(); i++) off.add(list.getString(i));
                }
                if (disabled) off.add(k.slug());
                else off.remove(k.slug());
                ListTag out = new ListTag();
                for (String slug : off) out.add(StringTag.valueOf(slug));
                t.put(KEY_CHIP_OFF, out);
            });
        }

        // ---- Centralized operational checks (EU + mandatory Liquid Helium + EMP) ----

        /**
         * True when the piece can run active EU barrier and chips:
         * not EMP-jammed, has EU > 0, AND has mandatory liquid_helium > 0.
         */
        public boolean canOperate(ItemStack s) {
            return !isJammed(s) && !isOverheated(s) && getEnergy(s) > 0L && getGasMb(s, "liquid_helium") > 0;
        }

        /**
         * True when the chestplate micro-reactor can generate EU from deuterium.
         * Intentionally allows startup at 0 EU so players are never soft-locked!
         */
        public boolean canCoreOperate(ItemStack s) {
            return slot == Type.CHESTPLATE
                    && !isJammed(s)
                    && !isOverheated(s)
                    && getCore(s) != null
                    && getCoreMode(s) != CORE_OFF
                    && getGasMb(s, "liquid_helium") > 0
                    && getGasMb(s, "deuterium") > 0;
        }

        public boolean canUseChip(ItemStack s, ArmorChipKind k) {
            if (k == null || !canOperate(s) || !hasChip(s, k) || isChipDisabled(s, k)) return false;
            if (k.requiredGas() != null && getGasMb(s, k.requiredGas()) <= 0) return false;
            if (k.secondaryGas() != null && getGasMb(s, k.secondaryGas()) <= 0) return false;
            return true;
        }

        // ---- Energy storage ----

        @Override
        public long getMaxEnergy(ItemStack s) {
            return suit.maxCharge() * scale(s) * (hasChip(s, ArmorChipKind.POWER) ? 150L : 100L) / 10000L;
        }

        @Override
        public long getEnergy(ItemStack s) {
            var c = s.get(SCDataComponents.EU_CHARGE.get());
            return c == null ? 0L : Math.clamp(c.energy(), 0L, getMaxEnergy(s));
        }

        @Override
        public Tier getTier(ItemStack s) {
            return suit.chargeTier();
        }

        @Override
        public long charge(ItemStack s, long amount, Tier chargerTier, boolean simulate) {
            if (amount <= 0 || chargerTier == null || chargerTier.ordinal() < suit.chargeTier().ordinal()) return 0L;
            long stored = getEnergy(s);
            long n = Math.min(amount, getMaxEnergy(s) - stored);
            if (!simulate && n > 0) {
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored + n, 0L));
            }
            return n;
        }

        /** Internal micro-reactor / solar charge bypasses external charger tier gate. */
        public long chargeInternal(ItemStack s, long amount) {
            if (amount <= 0) return 0L;
            long stored = getEnergy(s);
            long n = Math.min(amount, getMaxEnergy(s) - stored);
            if (n > 0) {
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored + n, 0L));
            }
            return n;
        }

        @Override
        public long discharge(ItemStack s, long amount, Tier targetTier, boolean simulate) {
            if (amount <= 0 || targetTier == null) return 0L;
            long stored = getEnergy(s);
            long n = Math.min(amount, stored);
            if (!simulate && n > 0) {
                s.set(SCDataComponents.EU_CHARGE.get(), new SCDataComponents.EuCharge(stored - n, 0L));
            }
            return n;
        }

        @Override
        public boolean isBarVisible(ItemStack s) {
            return true;
        }

        @Override
        public int getBarWidth(ItemStack s) {
            long max = Math.max(1L, getMaxEnergy(s));
            return (int) Math.round(13.0 * getEnergy(s) / max);
        }

        @Override
        public int getBarColor(ItemStack s) {
            if (isJammed(s) || getEnergy(s) <= 0L) return 0xFF4040;
            if (getGasMb(s, "liquid_helium") <= 0) return 0xFFAA30; // EU present, missing mandatory He cooling!
            return 0x30D5FF;
        }

        // ---- Dynamic Gas Tanks (mandatory liquid_helium + Core D2 + installed chip gases) ----

        private static int cap(ArmorSuit suit, int n, int q, int e, int s) {
            return switch (suit) {
                case NANO -> n;
                case QUANTUM -> q;
                case EXO -> e;
                case SINGULAR -> s;
            };
        }

        /**
         * Dynamic list of gas paths currently unlocked on this specific armor piece:
         * always liquid_helium, deuterium when Chestplate has an Energy Core, and any gas required by installed chips.
         */
        public List<String> getUnlockedGases(ItemStack s) {
            Set<String> gases = new LinkedHashSet<>();
            gases.add("liquid_helium");
            if (slot == Type.CHESTPLATE && getCore(s) != null) {
                gases.add("deuterium");
            }
            for (ArmorChipKind chip : getInstalledChips(s)) {
                if (chip.requiredGas() != null) gases.add(chip.requiredGas());
                if (chip.secondaryGas() != null) gases.add(chip.secondaryGas());
            }
            return new ArrayList<>(gases);
        }

        public static int baseGasCapacityMb(ArmorSuit suit, ArmorItem.Type slot, String gasPath) {
            boolean chest = slot == Type.CHESTPLATE;
            boolean head = slot == Type.HELMET;
            boolean legs = slot == Type.LEGGINGS;
            boolean feet = slot == Type.BOOTS;
            if (gasPath == null || !(chest || head || legs || feet)) return 0;
            return switch (gasPath) {
                // Mandatory liquid helium on EVERY piece of ALL 4 tiers (including Nano!)
                case "liquid_helium" -> chest
                        ? cap(suit, 2000, 6000, 12000, 24000)
                        : cap(suit, 1000, 2000, 4000, 8000);
                case "deuterium" -> chest ? cap(suit, 2000, 4000, 8000, 16000) : 0;
                case "oxygen" -> head ? cap(suit, 2000, 4000, 8000, 12000) : 0;
                case "krypton" -> head ? cap(suit, 1000, 2000, 4000, 6000) : 0;
                case "hydrogen" -> chest ? cap(suit, 2000, 4000, 8000, 12000) : 0;
                case "argon" -> (chest || legs) ? cap(suit, 1000, 2000, 4000, 6000) : 0;
                case "heavy_water" -> legs ? cap(suit, 2000, 4000, 8000, 12000) : 0;
                case "singular_matter" -> (chest || feet) ? cap(suit, 500, 1000, 2000, 4000) : 0;
                default -> 0;
            };
        }

        public int getGasCapacityMb(ItemStack s, String gas) {
            if (gas == null || !getUnlockedGases(s).contains(gas)) return 0;
            return baseGasCapacityMb(suit, slot, gas) * scale(s)
                    * (hasChip(s, ArmorChipKind.CRYO_TANK) ? 150 : 100) / 10000;
        }

        public int getGasMb(ItemStack s, String gas) {
            int max = getGasCapacityMb(s, gas);
            return max == 0 ? 0 : Math.clamp(data(s).getCompound(KEY_GASES).getInt(gas), 0, max);
        }

        private void setGas(ItemStack s, String gas, int amount) {
            CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
                CompoundTag gases = t.getCompound(KEY_GASES);
                if (amount > 0) gases.putInt(gas, amount);
                else gases.remove(gas);
                t.put(KEY_GASES, gases);
            });
        }

        public int fillGas(ItemStack s, String gas, int mb, boolean simulate) {
            int old = getGasMb(s, gas);
            int n = Math.min(Math.max(0, mb), getGasCapacityMb(s, gas) - old);
            if (!simulate && n > 0) setGas(s, gas, old + n);
            return n;
        }

        public int drainGas(ItemStack s, String gas, int mb, boolean simulate) {
            int old = getGasMb(s, gas);
            int n = Math.min(Math.max(0, mb), old);
            if (!simulate && n > 0) setGas(s, gas, old - n);
            return n;
        }

        private static Map<String, Integer> snapshotAllGases(ItemStack s) {
            Map<String, Integer> map = new LinkedHashMap<>();
            CompoundTag gases = data(s).getCompound(KEY_GASES);
            for (String key : gases.getAllKeys()) {
                int v = gases.getInt(key);
                if (v > 0) map.put(key, v);
            }
            return map;
        }

        private void clampAllGases(ItemStack s) {
            clampAndCollectExcessGases(s, snapshotAllGases(s), null);
        }

        private static void clampAndCollectExcessGases(ItemStack s, Map<String, Integer> before,
                                                       Map<String, Integer> returned) {
            if (!(s.getItem() instanceof ItemEnergyArmorSC a)) return;
            CompoundTag t = data(s);
            CompoundTag gases = t.getCompound(KEY_GASES);
            for (Map.Entry<String, Integer> e : before.entrySet()) {
                String gas = e.getKey();
                int oldVal = e.getValue();
                int maxCap = a.getGasCapacityMb(s, gas);
                int clamped = Math.min(oldVal, maxCap);
                int excess = oldVal - clamped;
                if (clamped > 0) gases.putInt(gas, clamped);
                else gases.remove(gas);
                if (excess > 0 && returned != null) {
                    returned.merge(gas, excess, Integer::sum);
                }
            }
            t.put(KEY_GASES, gases);
            s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
        }
    }

    public static class ItemArmorChipSC extends Item {
        private final ArmorChipKind kind;

        public ItemArmorChipSC(ArmorChipKind kind, Properties props) {
            super(props.stacksTo(16));
            this.kind = kind;
        }

        public ArmorChipKind getKind() {
            return kind;
        }
    }

    public static class ItemArmorCoreSC extends Item {
        private final ArmorCoreKind kind;

        public ItemArmorCoreSC(ArmorCoreKind kind, Properties props) {
            super(props.stacksTo(1));
            this.kind = kind;
        }

        public ArmorCoreKind getKind() {
            return kind;
        }
    }

    public static class ItemNanitePasteSC extends Item {
        public ItemNanitePasteSC(Properties props) {
            super(props.stacksTo(64));
        }
    }

    public static class PasteRepairRecipe extends CustomRecipe {
        public static final float REPAIR_SHARE = 0.25F;
        public static final int MAX_REPAIRS = 3, MAX_PASTES = 8;
        public static final String NBT_KEY = "scPasteRepairs";
        public static final SimpleCraftingRecipeSerializer<PasteRepairRecipe> SERIALIZER =
                new SimpleCraftingRecipeSerializer<>(PasteRepairRecipe::new);

        public PasteRepairRecipe(CraftingBookCategory category) {
            super(category);
        }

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

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !find(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack result = find(input).copyWithCount(1);
            if (result.isEmpty()) return ItemStack.EMPTY;
            result.setDamageValue(Math.max(0, result.getDamageValue() - (int) Math.ceil(result.getMaxDamage() * REPAIR_SHARE)));
            putInt(result, NBT_KEY, data(result).getInt(NBT_KEY) + 1);
            return result;
        }

        @Override
        public boolean canCraftInDimensions(int w, int h) {
            return w * h >= 2;
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SERIALIZER;
        }
    }
}
