package com.sc.item;

import com.sc.equipment.BladeType;
import com.sc.equipment.DrillType;
import com.sc.equipment.EmpModuleKind;
import com.sc.equipment.SawType;
import com.sc.equipment.ToolChipKind;
import com.sc.equipment.WeaponType;
import com.sc.item.EmpEquipmentSC.ItemEmpGunSC;
import com.sc.item.EnergyBowSC.ItemEnergyBowSC;
import com.sc.item.EnergyShieldSC.ItemEnergyShieldSC;
import com.sc.item.PoweredCombatToolsSC.ItemBladeSC;
import com.sc.item.PoweredCombatToolsSC.ItemWeaponSC;
import com.sc.item.PoweredMiningToolsSC.ItemDrillSC;
import com.sc.item.PoweredMiningToolsSC.ItemSawSC;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Unified modular chip storage, compatibility, slot caps, and toggle state for all
 * Silicon Age powered tools, blades, ranged energy weapons, and EMP suppressors.
 */
public final class ToolModulesSC {
    private ToolModulesSC() {}

    private static final String KEY_CHIPS = "scToolChips";
    private static final String KEY_DISABLED = "scToolDisabled";

    public static class ItemToolChipSC extends Item {
        private final ToolChipKind kind;

        public ItemToolChipSC(ToolChipKind kind, Properties props) {
            super(props.stacksTo(16));
            this.kind = kind;
        }

        public ToolChipKind getKind() {
            return kind;
        }
    }

    public static boolean isModularEquipment(ItemStack s) {
        if (s == null || s.isEmpty()) return false;
        Item it = s.getItem();
        return it instanceof ItemDrillSC
                || it instanceof ItemSawSC
                || it instanceof ItemBladeSC
                || it instanceof ItemEnergyShieldSC
                || it instanceof ItemEnergyBowSC
                || it instanceof ItemWeaponSC
                || it instanceof ItemEmpGunSC;
    }

    public static boolean isCombatSlotItem(ItemStack s) {
        if (s == null || s.isEmpty()) return false;
        Item it = s.getItem();
        return it instanceof ItemBladeSC
                || it instanceof ItemEnergyBowSC
                || it instanceof ItemWeaponSC
                || it instanceof ItemEmpGunSC;
    }

    public static boolean requiresSingularStation(ItemStack s) {
        if (s == null || s.isEmpty()) return false;
        Item it = s.getItem();
        if (it instanceof ItemDrillSC d) return d.getDrillType().suit().requiresSingularStation();
        if (it instanceof ItemSawSC sw) return sw.getSawType().suit().requiresSingularStation();
        if (it instanceof ItemBladeSC b) return b.getBladeType().suit().requiresSingularStation();
        if (it instanceof ItemEnergyShieldSC sh) return sh.getShieldType().suit().requiresSingularStation();
        if (it instanceof ItemEnergyBowSC bw) return bw.getBowType().suit().requiresSingularStation();
        if (it instanceof ItemEmpGunSC g) return g.isModernised();
        return false; // Weapons (LV/MV/HV) and PE-1 (HV) fit in regular MV station
    }

    /** Equipment tier 1..4 (matches chip tier 1..4). */
    public static int getEquipmentTier(ItemStack s) {
        if (s == null || s.isEmpty()) return 0;
        Item it = s.getItem();
        if (it instanceof ItemDrillSC d) return d.getDrillType().suit().maxChipTier();
        if (it instanceof ItemSawSC sw) return sw.getSawType().suit().maxChipTier();
        if (it instanceof ItemBladeSC b) return b.getBladeType().suit().maxChipTier();
        if (it instanceof ItemEnergyShieldSC sh) return sh.getShieldType().suit().maxChipTier();
        if (it instanceof ItemEnergyBowSC bw) return bw.getBowType().suit().maxChipTier();
        if (it instanceof ItemWeaponSC w) {
            return switch (w.getWeaponType()) {
                case ION_CUTTER -> 1;
                case PULSE_EMITTER, PLASMA_RIFLE -> 2;
            };
        }
        if (it instanceof ItemEmpGunSC g) return g.isModernised() ? 3 : 2;
        return 0;
    }

    public static String getEquipmentCategoryRu(ItemStack s) {
        if (s == null || s.isEmpty()) return "";
        Item it = s.getItem();
        if (it instanceof ItemDrillSC) return "Бур";
        if (it instanceof ItemSawSC) return "Пила";
        if (it instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC) return "Двуруч";
        if (it instanceof ItemBladeSC) return "Клинок";
        if (it instanceof ItemEnergyShieldSC) return "Щит";
        if (it instanceof ItemEnergyBowSC) return "Лук";
        if (it instanceof ItemWeaponSC) return "Оружие";
        if (it instanceof ItemEmpGunSC) return "ПЭ-1";
        return "";
    }

    public static String getTierColorCode(int tier) {
        return switch (tier) {
            case 1 -> "\u00a7b";
            case 2 -> "\u00a7e";
            case 3 -> "\u00a7a";
            default -> "\u00a7d";
        };
    }

    /**
     * Slot cap per equipment item:
     * - Drill / Saw / Blade: Nano 3, Quantum 5, Exo 7, Singular 9
     * - Weapon: Ion Cutter 2, Pulse Emitter 3, Plasma Rifle 4
     * - EMP Gun: PE-1 3, PE-1M 5 (shared across ToolChipKind + EmpModuleKind)
     */
    public static int getMaxSlots(ItemStack s) {
        if (s == null || s.isEmpty()) return 0;
        Item it = s.getItem();
        if (it instanceof ItemDrillSC d) return slotsForSuitTier(d.getDrillType().suit().maxChipTier());
        if (it instanceof ItemSawSC sw) return slotsForSuitTier(sw.getSawType().suit().maxChipTier());
        if (it instanceof ItemBladeSC b) return slotsForSuitTier(b.getBladeType().suit().maxChipTier());
        if (it instanceof ItemEnergyShieldSC sh) return slotsForSuitTier(sh.getShieldType().suit().maxChipTier());
        if (it instanceof ItemEnergyBowSC bw) return slotsForSuitTier(bw.getBowType().suit().maxChipTier());
        if (it instanceof ItemWeaponSC w) {
            return switch (w.getWeaponType()) {
                case ION_CUTTER -> 2;
                case PULSE_EMITTER -> 3;
                case PLASMA_RIFLE -> 4;
            };
        }
        if (it instanceof ItemEmpGunSC g) return g.isModernised() ? 5 : 3;
        return 0;
    }

    private static int slotsForSuitTier(int t) {
        return switch (t) {
            case 1 -> 3;
            case 2 -> 5;
            case 3 -> 7;
            default -> 9;
        };
    }

    public static int getUsedSlots(ItemStack s) {
        int n = getInstalledChips(s).size();
        if (s.getItem() instanceof ItemEmpGunSC g) {
            n += g.installedModuleCount(s);
        }
        return n;
    }

    public static boolean matchesCategory(ItemStack s, ToolChipKind k) {
        if (k == null || !isModularEquipment(s)) return false;
        Item it = s.getItem();
        return switch (k.category()) {
            case ANY -> true;
            case MINING -> it instanceof ItemDrillSC || it instanceof ItemSawSC;
            case DRILL -> it instanceof ItemDrillSC;
            case SAW -> it instanceof ItemSawSC;
            case BLADE -> it instanceof ItemBladeSC;
            case GREATSWORD -> it instanceof com.sc.item.GreatswordCombatSC.ItemGreatswordSC;
            case SHIELD -> it instanceof ItemEnergyShieldSC;
            case BOW -> it instanceof ItemEnergyBowSC;
            case WEAPON -> it instanceof ItemWeaponSC;
            case EMP -> it instanceof ItemEmpGunSC;
        };
    }

    private static CompoundTag data(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    @SuppressWarnings("deprecation")
    private static CompoundTag readOnlyData(ItemStack s) {
        return s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
    }

    public static List<ToolChipKind> getInstalledChips(ItemStack s) {
        if (!isModularEquipment(s)) return List.of();
        CompoundTag t = readOnlyData(s);
        if (!t.contains(KEY_CHIPS, Tag.TAG_LIST)) return List.of();
        ListTag list = t.getList(KEY_CHIPS, Tag.TAG_STRING);
        Set<ToolChipKind> out = EnumSet.noneOf(ToolChipKind.class);
        for (int i = 0; i < list.size(); i++) {
            ToolChipKind k = ToolChipKind.bySlug(list.getString(i));
            if (k != null) out.add(k);
        }
        return new ArrayList<>(out);
    }

    public static boolean hasChip(ItemStack s, ToolChipKind k) {
        if (k == null || !isModularEquipment(s)) return false;
        CompoundTag t = readOnlyData(s);
        if (!t.contains(KEY_CHIPS, Tag.TAG_LIST)) return false;
        ListTag list = t.getList(KEY_CHIPS, Tag.TAG_STRING);
        String slug = k.slug();
        for (int i = 0; i < list.size(); i++) {
            if (slug.equals(list.getString(i))) return true;
        }
        return false;
    }

    public static boolean isChipDisabled(ItemStack s, ToolChipKind k) {
        if (k == null || !isModularEquipment(s)) return true;
        CompoundTag t = readOnlyData(s);
        if (!t.contains(KEY_DISABLED, Tag.TAG_LIST)) return false;
        ListTag list = t.getList(KEY_DISABLED, Tag.TAG_STRING);
        String slug = k.slug();
        for (int i = 0; i < list.size(); i++) {
            if (slug.equals(list.getString(i))) return true;
        }
        return false;
    }

    public static boolean isChipActive(ItemStack s, ToolChipKind k) {
        return hasChip(s, k) && !isChipDisabled(s, k);
    }

    public static void setChipDisabled(ItemStack s, ToolChipKind k, boolean disabled) {
        if (k == null || !isModularEquipment(s)) return;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            ListTag cur = t.contains(KEY_DISABLED, Tag.TAG_LIST)
                    ? t.getList(KEY_DISABLED, Tag.TAG_STRING) : new ListTag();
            ListTag next = new ListTag();
            String slug = k.slug();
            for (int i = 0; i < cur.size(); i++) {
                String v = cur.getString(i);
                if (!slug.equals(v)) next.add(StringTag.valueOf(v));
            }
            if (disabled) next.add(StringTag.valueOf(slug));
            t.put(KEY_DISABLED, next);
        });
    }

    public static boolean canInstallChip(ItemStack s, ToolChipKind k) {
        if (k == null || !matchesCategory(s, k)) return false;
        if (getEquipmentTier(s) < k.tier()) return false;
        if (hasChip(s, k)) return false;
        return getUsedSlots(s) < getMaxSlots(s);
    }

    public static String explainReject(ItemStack s, ToolChipKind k) {
        if (k == null || !isModularEquipment(s)) return "Неподходящий предмет";
        if (!matchesCategory(s, k)) return "Чип только для: " + k.category().ruLabel();
        if (getEquipmentTier(s) < k.tier()) return "Требуется тир T" + k.tier() + "+";
        if (hasChip(s, k)) return "Чип уже установлен";
        if (getUsedSlots(s) >= getMaxSlots(s)) {
            return "Нет свободных слотов (" + getUsedSlots(s) + "/" + getMaxSlots(s) + ")";
        }
        return "";
    }

    public static boolean installChip(ItemStack s, ToolChipKind k) {
        if (!canInstallChip(s, k)) return false;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            ListTag cur = t.contains(KEY_CHIPS, Tag.TAG_LIST)
                    ? t.getList(KEY_CHIPS, Tag.TAG_STRING) : new ListTag();
            cur.add(StringTag.valueOf(k.slug()));
            t.put(KEY_CHIPS, cur);
        });
        if (k.toggleable() && !k.onByDefault()) {
            setChipDisabled(s, k, true);
        }
        return true;
    }

    public static boolean removeChip(ItemStack s, ToolChipKind k) {
        if (k == null || !hasChip(s, k)) return false;
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            ListTag cur = t.getList(KEY_CHIPS, Tag.TAG_STRING);
            ListTag next = new ListTag();
            String slug = k.slug();
            for (int i = 0; i < cur.size(); i++) {
                String v = cur.getString(i);
                if (!slug.equals(v)) next.add(StringTag.valueOf(v));
            }
            t.put(KEY_CHIPS, next);
        });
        setChipDisabled(s, k, false);
        return true;
    }

    public static List<ToolChipKind> removeAllChips(ItemStack s) {
        List<ToolChipKind> existing = getInstalledChips(s);
        if (existing.isEmpty()) return List.of();
        CustomData.update(DataComponents.CUSTOM_DATA, s, t -> {
            t.put(KEY_CHIPS, new ListTag());
            t.put(KEY_DISABLED, new ListTag());
        });
        return existing;
    }

    /** Universal Capacitor multiplier (x2 max EU). */
    public static long applyCapacityMultiplier(ItemStack s, long baseMax) {
        return hasChip(s, ToolChipKind.CAPACITOR) ? baseMax * 2L : baseMax;
    }

    /** Universal Cryo-Cooler heat gain multiplier (-40% heat added). */
    public static int applyHeatGain(ItemStack s, int rawHeat) {
        if (rawHeat <= 0) return rawHeat;
        if (!hasChip(s, ToolChipKind.CRYO_COOLER)) return rawHeat;
        return Math.max(1, (rawHeat * 60 + 50) / 100);
    }

    /** Universal Cryo-Cooler dissipation multiplier (x2 cooling rate). */
    public static int applyCooling(ItemStack s, int baseDissipation) {
        return hasChip(s, ToolChipKind.CRYO_COOLER) ? baseDissipation * 2 : baseDissipation;
    }

    public static String empModuleRuName(EmpModuleKind k) {
        return switch (k) {
            case CAPACITY -> "ЭМИ: Ёмкость (x2 EU)";
            case COOLING -> "ЭМИ: Охлаждение (x2)";
            case EFFICIENT -> "ЭМИ: Эффективность (-25% EU)";
            case FOCUS -> "ЭМИ: Фокус (x1.5 дальн.)";
            case WIDE -> "ЭМИ: Широкий охват (3.5 бл.)";
        };
    }

    public static String empModuleRuDesc(EmpModuleKind k) {
        return switch (k) {
            case CAPACITY -> "Удваивает буфер EU подавителя ПЭ-1 / ПЭ-1М.";
            case COOLING -> "Удваивает скорость остывания подавителя после выстрелов.";
            case EFFICIENT -> "Снижает расход EU на 25% и повышает КПД сифона до 75%.";
            case FOCUS -> "Увеличивает дальность луча в 1.5 раза.";
            case WIDE -> "Поражает дополнительные цели в радиусе 3.5 блоков вокруг точки попадания.";
        };
    }

    public static int getHeat(ItemStack s) {
        return Math.max(0, data(s).getInt("scHeat"));
    }

    public static int getHeatCapacity(ItemStack s) {
        Item it = s.getItem();
        if (it instanceof ItemDrillSC d) return d.getDrillType().heatCapacity();
        if (it instanceof ItemSawSC sw) return sw.getSawType().heatCapacity();
        if (it instanceof ItemBladeSC b) return b.getBladeType().heatCapacity();
        if (it instanceof ItemEnergyShieldSC sh) return sh.getShieldType().heatCapacity();
        if (it instanceof ItemEnergyBowSC bw) return bw.getBowType().heatCapacity();
        if (it instanceof ItemWeaponSC w) return w.getWeaponType().tier().ordinal() * 80 + 120;
        if (it instanceof ItemEmpGunSC g) return g.isModernised() ? 350 : 200;
        return 100;
    }

    public static int getHeatPercent(ItemStack s) {
        return Math.clamp(getHeat(s) * 100 / Math.max(1, getHeatCapacity(s)), 0, 100);
    }

    /** Copies installed ToolChipKind + disabled flags when converting Exo tool -> Singular tool. */
    public static void copyToolChips(ItemStack from, ItemStack to) {
        CompoundTag src = data(from);
        CustomData.update(DataComponents.CUSTOM_DATA, to, t -> {
            if (src.contains(KEY_CHIPS, Tag.TAG_LIST)) {
                t.put(KEY_CHIPS, src.getList(KEY_CHIPS, Tag.TAG_STRING).copy());
            }
            if (src.contains(KEY_DISABLED, Tag.TAG_LIST)) {
                t.put(KEY_DISABLED, src.getList(KEY_DISABLED, Tag.TAG_STRING).copy());
            }
        });
    }
}
