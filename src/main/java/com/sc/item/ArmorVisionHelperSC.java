package com.sc.item;

import com.sc.equipment.ArmorChipKind;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Pure client-scoped helper for helmet vision chips (Thermal Vision and Threat Scanner).
 *
 * <p>Never mutates server-side entity state or applies {@code MobEffects.GLOWING}: outlines are
 * resolved strictly for the local viewer wearing an active helmet chip, so other players cannot
 * see someone else's highlights and players standing inside Force Fields / Anti-Magic domes remain
 * fully detectable by Thermal Vision.
 */
public final class ArmorVisionHelperSC {

    public static final double THERMAL_RANGE = 32.0;
    public static final double THREAT_SCANNER_RANGE = 24.0;
    private static final double THERMAL_RANGE_SQ = THERMAL_RANGE * THERMAL_RANGE;
    private static final double THREAT_RANGE_SQ = THREAT_SCANNER_RANGE * THREAT_SCANNER_RANGE;

    public static final int COLOR_THERMAL_PLAYER = 0xFF3A3A;
    public static final int COLOR_THERMAL_HOSTILE = 0xFF8C24;
    public static final int COLOR_THERMAL_NEUTRAL = 0x4CE6C8;
    public static final int COLOR_THREAT_SCANNER = 0xFFB830;

    public enum VisionMode {
        NONE,
        THERMAL,
        THREAT_SCANNER
    }

    private ArmorVisionHelperSC() {}

    /**
     * Determines whether {@code target} should be highlighted locally for {@code viewer}.
     */
    public static VisionMode classifyTarget(Player viewer, Entity target) {
        if (viewer == null || target == null || target == viewer || target.level() != viewer.level()) return VisionMode.NONE;
        if (!(target instanceof LivingEntity) || !target.isAlive() || target.isSpectator()) {
            return VisionMode.NONE;
        }
        ItemStack head = viewer.getItemBySlot(EquipmentSlot.HEAD);
        if (!(head.getItem() instanceof ItemEnergyArmorSC armor)) return VisionMode.NONE;

        double distSq = target.distanceToSqr(viewer);
        if (distSq <= THERMAL_RANGE_SQ && armor.canUseChip(head, ArmorChipKind.THERMAL_VISION)) {
            return VisionMode.THERMAL;
        }
        if (distSq <= THREAT_RANGE_SQ && target instanceof Enemy
                && armor.canUseChip(head, ArmorChipKind.ORE_SCANNER)) {
            return VisionMode.THREAT_SCANNER;
        }
        return VisionMode.NONE;
    }

    /**
     * Returns the 24-bit RGB outline color for a locally highlighted entity, or {@code -1} if none.
     */
    public static int outlineColor(VisionMode mode, Entity target) {
        if (mode == null || mode == VisionMode.NONE || target == null) return -1;
        if (mode == VisionMode.THERMAL) {
            if (target instanceof Player) return COLOR_THERMAL_PLAYER;
            if (target instanceof Enemy) return COLOR_THERMAL_HOSTILE;
            return COLOR_THERMAL_NEUTRAL;
        }
        return COLOR_THREAT_SCANNER;
    }
}
