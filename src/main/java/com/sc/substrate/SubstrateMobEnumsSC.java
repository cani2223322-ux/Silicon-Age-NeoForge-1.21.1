package com.sc.substrate;

import net.minecraft.world.entity.MobCategory;

/**
 * Legacy-compatible enumeration containers for Phase 10 Substrate mobs, NPC professions, combat loot, and trophies.
 */
public final class SubstrateMobEnumsSC {

    private SubstrateMobEnumsSC() {
    }

    public enum SubstrateMobKind {
        LINEMAN("lineman", "lineman", MobCategory.MONSTER, 0.6F, 1.95F, 30.0, 4.0, 4.0, 0.25, 0x8A9BA8, 0xFFE040, true, "textures/entity/lineman.png", true),
        MARAUDER("marauder", "marauder", MobCategory.MONSTER, 0.6F, 1.95F, 40.0, 6.0, 8.0, 0.28, 0x5A4A3A, 0xFF9A30, true, "textures/entity/marauder.png", true),
        TUNER("tuner", "tuner", MobCategory.MISC, 0.6F, 1.95F, 20.0, 2.0, 2.0, 0.30, 0x6FA8A2, 0x7CFF9A, true, "textures/entity/tuner_technologist.png", false),
        WARDEN("warden", "warden", MobCategory.MISC, 0.6F, 1.95F, 80.0, 10.0, 14.0, 0.30, 0x4A5560, 0x3CD2C8, true, "textures/entity/warden.png", false),
        TROOPER("trooper", "trooper", MobCategory.MONSTER, 0.6F, 1.95F, 60.0, 8.0, 12.0, 0.28, 0x3A2026, 0xFF4040, true, "textures/entity/trooper.png", true),
        JAMMER("jammer", "jammer", MobCategory.MONSTER, 0.6F, 1.95F, 50.0, 6.0, 10.0, 0.28, 0x2A3348, 0x4A7CFF, true, "textures/entity/jammer.png", true),
        HOLLOW_SHELL("hollow_shell", "hollowShell", MobCategory.MONSTER, 0.6F, 1.95F, 45.0, 7.0, 8.0, 0.26, 0xB8C4CC, 0xFFFFFF, true, "textures/entity/hollow_shell.png", true),
        REPAIR_DRONE("repair_drone", "repairDrone", MobCategory.MONSTER, 0.5F, 0.5F, 20.0, 3.0, 4.0, 0.34, 0x8C8C7A, 0xFFE040, true, "textures/entity/repair_drone.png", true),
        EXECUTIONER("executioner", "executioner", MobCategory.MONSTER, 0.7F, 2.1F, 110.0, 14.0, 16.0, 0.27, 0x4A4F5A, 0x40E0FF, true, "textures/entity/executioner.png", true),
        NANITE("nanite", "nanite", MobCategory.MONSTER, 0.4F, 0.4F, 16.0, 3.0, 2.0, 0.35, 0x30343A, 0x50FF70, true, "textures/entity/nanite.png", false),
        SENTRY_DRONE("sentry_drone", "sentryDrone", MobCategory.MONSTER, 0.6F, 0.6F, 28.0, 5.0, 6.0, 0.32, 0x6A5A4A, 0xFF9A30, true, "textures/entity/sentry_drone.png", true),
        MIMIC("mimic", "mimic", MobCategory.MONSTER, 0.9F, 0.9F, 55.0, 9.0, 12.0, 0.24, 0x777777, 0xB060FF, true, "textures/entity/mimic.png", false),
        OVERHEATED("overheated", "overheated", MobCategory.MONSTER, 0.6F, 1.95F, 65.0, 10.0, 10.0, 0.30, 0xC84020, 0xF0F0F0, true, "textures/entity/overheated.png", true),
        WARLORD("warlord", "warlord", MobCategory.MONSTER, 0.7F, 2.1F, 160.0, 16.0, 18.0, 0.29, 0x7A1020, 0xFFC040, true, "textures/entity/warlord.png", true),
        SENTINEL("sentinel", "sentinel", MobCategory.MONSTER, 0.7F, 2.2F, 180.0, 18.0, 20.0, 0.28, 0x101018, 0x8040FF, true, "textures/entity/sentinel.png", true),
        ECLIPSE("eclipse", "eclipse", MobCategory.MONSTER, 0.6F, 2.0F, 150.0, 20.0, 18.0, 0.34, 0x0A0A0E, 0xFF2040, true, "textures/entity/eclipse.png", true),
        PHANTOM("phantom", "phantom", MobCategory.MONSTER, 0.6F, 1.8F, 40.0, 8.0, 4.0, 0.33, 0x9AC8E8, 0xE8F4FF, true, "textures/entity/phantom.png", false),
        LEECH("leech", "leech", MobCategory.MONSTER, 0.7F, 0.45F, 24.0, 5.0, 4.0, 0.30, 0x202020, 0xD08040, true, "textures/entity/leech.png", true),
        COLOSSUS("colossus", "colossus", MobCategory.MONSTER, 1.4F, 2.9F, 220.0, 18.0, 20.0, 0.22, 0xE0E0E8, 0x9A9AA8, true, "textures/entity/colossus.png", true),
        STRIDER("strider", "strider", MobCategory.MONSTER, 0.9F, 1.6F, 75.0, 11.0, 10.0, 0.32, 0x4A4F5A, 0x60B0FF, true, "textures/entity/strider.png", true),
        SCRAPPER("scrapper", "scrapper", MobCategory.MONSTER, 0.9F, 0.7F, 36.0, 6.0, 8.0, 0.30, 0x7A5A3A, 0xFFE040, true, "textures/entity/scrapper.png", false),
        WAFER_CRAB("wafer_crab", "waferCrab", MobCategory.CREATURE, 0.7F, 0.5F, 14.0, 1.0, 4.0, 0.26, 0x3FA8A0, 0xC080FF, true, "textures/entity/wafer_crab.png", true),
        BREAKDOWN_WARDEN("breakdown_warden", "breakdownWarden", MobCategory.MONSTER, 1.2F, 3.0F, 600.0, 24.0, 22.0, 0.28, 0x0C0A14, 0xE0C8FF, true, "textures/entity/breakdown_warden.png", true),
        CONTAINMENT_COIL("containment_coil", "containmentCoil", MobCategory.MISC, 0.9F, 1.8F, 80.0, 0.0, 12.0, 0.0, 0xB87333, 0x60C0FF, false, "textures/entity/containment_coil.png", true),
        CARAVAN_MASTER("caravan_master", "caravanMaster", MobCategory.MISC, 0.6F, 1.95F, 40.0, 3.0, 6.0, 0.28, 0x6FA8A2, 0xFFC040, false, "textures/entity/caravan_master.png", true),
        CARAVAN_GUARD("caravan_guard", "caravanGuard", MobCategory.MISC, 0.6F, 1.95F, 90.0, 12.0, 14.0, 0.30, 0x4A5560, 0x3CD2C8, false, "textures/entity/warden_captain.png", false),
        WANTED_RENEGADE("wanted_renegade", "wantedRenegade", MobCategory.MONSTER, 0.7F, 2.05F, 190.0, 18.0, 18.0, 0.30, 0x2A0A10, 0xFFC040, false, "textures/entity/warlord.png", true),
        GATHERER("gatherer", "gatherer", MobCategory.MISC, 0.6F, 1.95F, 24.0, 2.0, 2.0, 0.28, 0x6FA8A2, 0xC89A40, false, "textures/entity/tuner_salvager.png", false);

        private final String id;
        private final String legacyCamelName;
        private final MobCategory category;
        private final float width;
        private final float height;
        private final double maxHp;
        private final double attackDamage;
        private final double armor;
        private final double moveSpeed;
        private final int eggPrimary;
        private final int eggSecondary;
        private final boolean hasSpawnEgg;
        private final String texturePath;
        private final boolean twoByOneUv;

        SubstrateMobKind(String id,
                         String legacyCamelName,
                         MobCategory category,
                         float width,
                         float height,
                         double maxHp,
                         double attackDamage,
                         double armor,
                         double moveSpeed,
                         int eggPrimary,
                         int eggSecondary,
                         boolean hasSpawnEgg,
                         String texturePath,
                         boolean twoByOneUv) {
            this.id = id;
            this.legacyCamelName = legacyCamelName;
            this.category = category;
            this.width = width;
            this.height = height;
            this.maxHp = maxHp;
            this.attackDamage = attackDamage;
            this.armor = armor;
            this.moveSpeed = moveSpeed;
            this.eggPrimary = eggPrimary;
            this.eggSecondary = eggSecondary;
            this.hasSpawnEgg = hasSpawnEgg;
            this.texturePath = texturePath;
            this.twoByOneUv = twoByOneUv;
        }

        public String id() { return id; }
        public String legacyCamelName() { return legacyCamelName; }
        public MobCategory category() { return category; }
        public float width() { return width; }
        public float height() { return height; }
        public double maxHp() { return maxHp; }
        public double attackDamage() { return attackDamage; }
        public double armor() { return armor; }
        public double moveSpeed() { return moveSpeed; }
        public int eggPrimary() { return eggPrimary; }
        public int eggSecondary() { return eggSecondary; }
        public boolean hasSpawnEgg() { return hasSpawnEgg; }
        public String texturePath() { return texturePath; }
        public boolean twoByOneUv() { return twoByOneUv; }
        public String legacyTranslationKey() { return "entity.SiliconAge." + legacyCamelName + ".name"; }
        public int trackingRange() { return this == BREAKDOWN_WARDEN || this == CONTAINMENT_COIL ? 128 : 80; }
    }

    public enum NpcProfessionKind {
        ELDER("elder", false, "textures/entity/tuner_elder.png"),
        TECHNOLOGIST("technologist", false, "textures/entity/tuner_technologist.png"),
        METALLURGIST("metallurgist", false, "textures/entity/tuner_metallurgist.png"),
        GAS_TECH("gasTech", false, "textures/entity/tuner_gas_tech.png"),
        CARTOGRAPHER("cartographer", false, "textures/entity/tuner_cartographer.png"),
        SENTRY("sentry", true, "textures/entity/warden.png"),
        SENIOR_WARDEN("seniorWarden", true, "textures/entity/warden.png"),
        POWER_ENGINEER("powerEngineer", false, "textures/entity/tuner_power_engineer.png"),
        ARMOURER("armourer", false, "textures/entity/tuner_armourer.png"),
        SALVAGER("salvager", false, "textures/entity/tuner_salvager.png"),
        CAPTAIN("captain", true, "textures/entity/warden_captain.png"),
        COMMANDANT("commandant", true, "textures/entity/warden_commandant.png"),
        DISPATCHER("dispatcher", false, "textures/entity/tuner_dispatcher.png"),
        QUARTERMASTER("quartermaster", false, "textures/entity/tuner_quartermaster.png");

        private final String key;
        private final boolean guard;
        private final String texturePath;

        NpcProfessionKind(String key, boolean guard, String texturePath) {
            this.key = key;
            this.guard = guard;
            this.texturePath = texturePath;
        }

        public String key() { return key; }
        public boolean isGuard() { return guard; }
        public String texturePath() { return texturePath; }
        public String langKey() { return "sc.settle.kind." + key; }
        public String langKey(boolean embassy) { return embassy && this == ELDER ? "sc.settle.kind.ambassador" : langKey(); }

        public static NpcProfessionKind byOrdinal(int ord) {
            NpcProfessionKind[] values = values();
            return ord >= 0 && ord < values.length ? values[ord] : ELDER;
        }
    }

    public enum CombatLootKind {
        SHELL_FIRMWARE("combat_loot_shell_firmware", "shellFirmware", "item/loot_shell_firmware"),
        NANO_SCRAP("combat_loot_nano_scrap", "nanoScrap", "item/loot_nano_scrap"),
        STOLEN_CARGO("combat_loot_stolen_cargo", "stolenCargo", "item/loot_stolen_cargo"),
        QUANTUM_SCRAP("combat_loot_quantum_scrap", "quantumScrap", "item/loot_quantum_scrap"),
        EXO_SCRAP("combat_loot_exo_scrap", "exoScrap", "item/loot_exo_scrap"),
        NANITE_DUST("combat_loot_nanite_dust", "naniteDust", "item/loot_nanite_dust"),
        SHIELD_CORE("combat_loot_shield_core", "shieldCore", "item/loot_shield_core"),
        BOILED_LOOP("combat_loot_boiled_loop", "boiledLoop", "item/loot_boiled_loop"),
        INDUCTION_THREAD("combat_loot_induction_thread", "inductionThread", "item/loot_induction_thread"),
        PLASMA_CONDENSATE("combat_loot_plasma_condensate", "plasmaCondensate", "item/loot_plasma_condensate"),
        SINGULAR_SCRAP("combat_loot_singular_scrap", "singularScrap", "item/loot_singular_scrap"),
        NATURAL_WAFER("combat_loot_natural_wafer", "naturalWafer", "item/loot_natural_wafer");

        private final String itemId;
        private final String legacyCamelKey;
        private final String textureName;

        CombatLootKind(String itemId, String legacyCamelKey, String textureName) {
            this.itemId = itemId;
            this.legacyCamelKey = legacyCamelKey;
            this.textureName = textureName;
        }

        public String itemId() { return itemId; }
        public String legacyCamelKey() { return legacyCamelKey; }
        public String textureName() { return textureName; }
    }

    public enum TrophyKind {
        NANO_HELMET("trophy_nano_helmet", "nanoHelmet", 0, 0, false, "item/armor_nano_helmet"),
        NANO_CHESTPLATE("trophy_nano_chestplate", "nanoChestplate", 0, 0, false, "item/armor_nano_chestplate"),
        NANO_LEGGINGS("trophy_nano_leggings", "nanoLeggings", 0, 0, false, "item/armor_nano_leggings"),
        NANO_BOOTS("trophy_nano_boots", "nanoBoots", 0, 0, false, "item/armor_nano_boots"),

        QUANTUM_HELMET("trophy_quantum_helmet", "quantumHelmet", 1, 0, false, "item/armor_quantum_helmet"),
        QUANTUM_CHESTPLATE("trophy_quantum_chestplate", "quantumChestplate", 1, 0, false, "item/armor_quantum_chestplate"),
        QUANTUM_LEGGINGS("trophy_quantum_leggings", "quantumLeggings", 1, 0, false, "item/armor_quantum_leggings"),
        QUANTUM_BOOTS("trophy_quantum_boots", "quantumBoots", 1, 0, false, "item/armor_quantum_boots"),

        EXO_HELMET("trophy_exo_helmet", "exoHelmet", 2, 0, false, "item/armor_exo_helmet"),
        EXO_CHESTPLATE("trophy_exo_chestplate", "exoChestplate", 2, 0, false, "item/armor_exo_chestplate"),
        EXO_LEGGINGS("trophy_exo_leggings", "exoLeggings", 2, 0, false, "item/armor_exo_leggings"),
        EXO_BOOTS("trophy_exo_boots", "exoBoots", 2, 0, false, "item/armor_exo_boots"),

        SINGULAR_HELMET("trophy_singular_helmet", "singularHelmet", 3, 0, true, "item/armor_singular_helmet_a"),
        SINGULAR_CHESTPLATE("trophy_singular_chestplate", "singularChestplate", 3, 0, true, "item/armor_singular_chestplate_a"),
        SINGULAR_LEGGINGS("trophy_singular_leggings", "singularLeggings", 3, 0, true, "item/armor_singular_leggings_a"),
        SINGULAR_BOOTS("trophy_singular_boots", "singularBoots", 3, 0, true, "item/armor_singular_boots_a"),

        BLADE_NANO("trophy_blade_nano", "bladeNano", 0, 1, false, "item/blade_nano"),
        BLADE_QUANTUM("trophy_blade_quantum", "bladeQuantum", 1, 1, false, "item/blade_quantum"),
        BLADE_EXO("trophy_blade_exo", "bladeExo", 2, 1, false, "item/blade_exo"),
        BLADE_SINGULAR("trophy_blade_singular", "bladeSingular", 3, 1, true, "item/blade_singular_a"),

        ION_CUTTER("trophy_ion_cutter", "ionCutter", 0, 1, false, "item/ion_cutter"),
        PULSE_EMITTER("trophy_pulse_emitter", "pulseEmitter", 1, 1, false, "item/pulse_emitter"),
        PLASMA_RIFLE("trophy_plasma_rifle", "plasmaRifle", 1, 1, false, "item/plasma_rifle"),

        PE1("trophy_pe1", "pe1", 2, 2, false, "item/emp_gun"),
        PE1M("trophy_pe1m", "pe1m", 3, -1, true, "item/emp_gun_m");

        public static final String OVERLAY_TEXTURE = "item/trophy_overlay";

        private final String itemId;
        private final String legacyKey;
        private final int tierOrdinal;
        private final int priceGroup;
        private final boolean singularOnly;
        private final String layer0Texture;

        TrophyKind(String itemId,
                   String legacyKey,
                   int tierOrdinal,
                   int priceGroup,
                   boolean singularOnly,
                   String layer0Texture) {
            this.itemId = itemId;
            this.legacyKey = legacyKey;
            this.tierOrdinal = tierOrdinal;
            this.priceGroup = priceGroup;
            this.singularOnly = singularOnly;
            this.layer0Texture = layer0Texture;
        }

        public String itemId() { return itemId; }
        public String legacyKey() { return legacyKey; }
        public int tierOrdinal() { return tierOrdinal; }
        public int priceGroup() { return priceGroup; }
        public boolean isSingularOnly() { return singularOnly; }
        public String layer0Texture() { return layer0Texture; }
    }
}
