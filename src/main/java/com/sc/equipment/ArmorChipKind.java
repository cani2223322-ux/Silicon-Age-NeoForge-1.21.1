package com.sc.equipment;

import java.util.Locale;
import net.minecraft.world.item.ArmorItem;

/**
 * Functional and support upgrade chips installable into modular Silicon Age energy armor.
 * First 9 constants preserve legacy ordinals for backwards-compatible NBT migration.
 */
public enum ArmorChipKind {
    // --- Legacy 9 chips (ordinals 0..8 preserved) ---
    CRYO_LOOP(SlotBind.ANY, 1, null, null, 0, 0, false,
            "Крио-контур", "Cryo Loop Chip", "-35% расход гелия и газов"),
    CRYO_TANK(SlotBind.ANY, 1, null, null, 0, 0, false,
            "Крио-бак", "Cryo Tank Chip", "+50% объём всех баков детали"),
    DEFENSE(SlotBind.ANY, 1, null, null, 0, 0, false,
            "Усилитель защиты", "Defense Chip", "-25% расход EU на поглощение урона"),
    MOBILITY(SlotBind.LEGGINGS, 1, null, null, 40, 1, true,
            "Ускорение и шаг", "Mobility Chip", "Ускорение бега и авто-шаг 1 блок"),
    OXYGEN_REGEN(SlotBind.HELMET, 1, "oxygen", null, 20, 1, true,
            "Кислород и космос", "Oxygen & Space Chip", "Дыхание под водой и герметичность (O2)"),
    POWER(SlotBind.ANY, 1, null, null, 0, 0, false,
            "Энергоёмкость", "Power Capacity Chip", "+50% максимальный заряд EU детали"),
    RECUPERATOR(SlotBind.ANY, 2, null, null, 0, 0, false,
            "Рекуператор EU", "EU Recuperator Chip", "Возврат 20% EU при поглощении урона и умениях"),
    SENSOR(SlotBind.HELMET, 1, "krypton", null, 30, 1, true,
            "Ночное зрение", "Night Vision Sensor Chip", "Ночное зрение без бликов (Kr)"),
    UTILITY(SlotBind.CHESTPLATE, 2, null, null, 20, 1, true,
            "Магнит", "Magnet Chip", "Притягивание предметов и опыта в радиусе 8 бл."),

    // --- Helmet chips ---
    SEARCHLIGHT(SlotBind.HELMET, 2, "krypton", null, 20, 1, true,
            "Фонарь-прожектор", "Searchlight Chip", "Подвижный луч света впереди (Kr)"),
    CLEANSE(SlotBind.HELMET, 2, null, null, 400, 1, true,
            "Очистка эффектов", "Debuff Cleanse Chip", "Снимает яд, иссушение, голод и слепоту"),
    ORE_SCANNER(SlotBind.HELMET, 2, "krypton", null, 40, 2, true,
            "Сканер угроз", "Threat & Ore Scanner Chip", "Подсвечивает враждебных мобов рядом (Kr)"),
    SOLAR(SlotBind.HELMET, 3, null, null, 0, 0, true,
            "Солнечная панель", "Solar Charge Chip", "Подзарядка костюма под открытым небом"),
    BRIDGE_LINK(SlotBind.HELMET, 4, null, null, 20, 0, true,
            "Связь с мостом", "Bridge Link Chip", "Телеметрия и канал связи Звёздного моста"),

    // --- Chestplate chips ---
    REGENERATION(SlotBind.CHESTPLATE, 1, null, null, 200, 2, true,
            "Боевая регенерация", "Combat Regeneration Chip", "Восстановление здоровья за EU"),
    FLIGHT(SlotBind.CHESTPLATE, 2, "hydrogen", null, 120, 3, true,
            "Реактивный полёт", "Jetpack Flight Chip", "Управляемый полёт на водороде (H2)"),
    FIRE_BARRIER(SlotBind.CHESTPLATE, 2, "argon", null, 40, 1, true,
            "Огнезащитный барьер", "Fire Barrier Chip", "Защита от огня и лавы (Ar)"),
    PROJECTILE_SHIELD(SlotBind.CHESTPLATE, 2, null, null, 60, 1, true,
            "Щит снарядов", "Projectile Shield Chip", "Отражение враждебных стрел и снарядов"),
    EXPLOSION_SHIELD(SlotBind.CHESTPLATE, 3, null, null, 500, 2, true,
            "Анти-взрыв", "Explosion Shield Chip", "Поглощение взрывного урона и волны"),
    GRAV_FLIGHT(SlotBind.CHESTPLATE, 4, "liquid_helium", null, 200, 3, true,
            "Грави-полёт x3", "Gravitational Flight Chip", "Высокоскоростной полёт без инерции (He)"),
    ANTIMAGIC_HORIZON(SlotBind.CHESTPLATE, 4, "singular_matter", null, 80, 2, true,
            "Антимагия / Горизонт", "Anti-Magic Horizon Chip", "Щит от магии модов и поглощение урона в EU (СМ)"),

    // --- Leggings chips ---
    RAD_SHIELD(SlotBind.LEGGINGS, 2, "heavy_water", null, 25, 1, true,
            "Радиационный щит", "Radiation Shield Chip", "Защита от радиации до 100% (D2O)"),
    DASH(SlotBind.LEGGINGS, 3, null, null, 2000, 2, true,
            "Фазовый рывок", "Phase Dash Chip", "Мгновенный рывок вперёд по клавише [R]"),
    GRAV_ANCHOR(SlotBind.LEGGINGS, 4, "heavy_water", null, 20, 1, true,
            "Грави-якорь", "Gravitational Anchor Chip", "Полный иммунитет к отбрасыванию (D2O)"),
    STABILIZER(SlotBind.LEGGINGS, 4, "argon", null, 20, 1, true,
            "Стабилизатор хода", "Motion Stabilizer Chip", "Игнор паутины, песка душ и замедления (Ar)"),

    // --- Boots chips ---
    FALL_DAMPING(SlotBind.BOOTS, 1, null, null, 200, 1, true,
            "Гашение падения", "Fall Damping Chip", "Полное поглощение урона от падения"),
    JUMP_BOOST(SlotBind.BOOTS, 2, null, null, 20, 1, true,
            "Усиленный прыжок", "Jump Boost Chip", "Высокий прыжок с электроприводом"),
    WATER_WALK(SlotBind.BOOTS, 3, null, null, 40, 1, true,
            "Ходьба по жидкостям", "Water & Lava Walk Chip", "Бег по поверхности воды и лавы"),
    GRAV_STRIKE(SlotBind.BOOTS, 4, null, null, 800, 2, true,
            "Грави-удар", "Gravitational Strike Chip", "Ударная волна по мобам при приземлении"),
    VOID_RESCUE(SlotBind.BOOTS, 4, "singular_matter", null, 5000, 1, true,
            "Спасение из пустоты", "Void Rescue Chip", "Возврат из пустоты и плавное парение (СМ)"),

    // --- Full Energy Shield & 1.7.10 Exo/Singular Chips (appended to preserve legacy NBT ordinals) ---
    FULL_ENERGY_SHIELD(SlotBind.CHESTPLATE, 3, "liquid_helium", null, 1000, 2, true,
            "Полный энергощит", "Full Energy Shield Chip",
            "При полном комплекте Экзо/Синг. блокирует 100% любого урона (кроме пустоты) за 1000 EU/ед."),
    BOOSTER(SlotBind.CHESTPLATE, 2, "hydrogen", null, 80, 2, true,
            "Форсаж двигателя", "Engine Booster Chip",
            "Ускоряет полёт x2, усиливает рывок (+40%) и смягчает посадку на водороде (H2)"),
    ANNIHILATION(SlotBind.CHESTPLATE, 3, "liquid_helium", null, 0, 40, true,
            "Импульс аннигиляции", "Annihilation Pulse Chip",
            "По бинду: сжигает 95% энергии костюма, уничтожая врагов в 7 бл. (100 урона боссам)"),
    HEAT_VENT(SlotBind.CHESTPLATE, 4, "liquid_helium", null, 2000, 0, true,
            "Аварийный сброс тепла", "Emergency Heat Vent Chip",
            "При 100% перегреве автоматически отбрасывает врагов и мгновенно сбрасывает 50% нагрева"),
    TIME_SLOW(SlotBind.CHESTPLATE, 4, "singular_matter", null, 15000, 12, true,
            "Замедление времени", "Time Dilation Chip",
            "По бинду: на 6 с замедляет всех врагов и снаряды в радиусе 16 блоков (СМ)"),
    GRAV_DOME(SlotBind.CHESTPLATE, 4, "liquid_helium", null, 10000, 8, true,
            "Гравитационный купол", "Gravitational Dome Chip",
            "По бинду: на 8 с создаёт купол радиусом 5 бл., отталкивающий врагов и снаряды (He)"),
    THERMAL_VISION(SlotBind.HELMET, 3, "krypton", null, 50, 2, true,
            "Тепловизор", "Thermal Vision Chip",
            "Подсвечивает всех живых существ и игроков сквозь стены в радиусе 32 бл. (Kr)"),
    GRAV_WELL(SlotBind.CHESTPLATE, 4, "singular_matter", null, 20000, 15, true,
            "Грави-сингулярность", "Gravity Well Chip",
            "По бинду: стягивает врагов в точку перед игроком и наносит гравитационный взрыв (СМ)"),
    AUTO_FEED(SlotBind.HELMET, 1, null, null, 750, 1, true,
            "Автопитание", "Auto-Feed Chip",
            "Полностью восполняет голод (20/20) и насыщение за EU без еды в инвентаре");

    public enum SlotBind {
        ANY("Любая деталь"),
        HELMET("Шлем"),
        CHESTPLATE("Нагрудник"),
        LEGGINGS("Поножи"),
        BOOTS("Ботинки");

        private final String ruLabel;

        SlotBind(String ruLabel) {
            this.ruLabel = ruLabel;
        }

        public String ruLabel() {
            return ruLabel;
        }

        public boolean matches(ArmorItem.Type type) {
            if (type == null) return false;
            return switch (this) {
                case ANY -> true;
                case HELMET -> type == ArmorItem.Type.HELMET;
                case CHESTPLATE -> type == ArmorItem.Type.CHESTPLATE;
                case LEGGINGS -> type == ArmorItem.Type.LEGGINGS;
                case BOOTS -> type == ArmorItem.Type.BOOTS;
            };
        }
    }

    private static final ArmorChipKind[] VALUES = values();

    private final SlotBind slotBind;
    private final int tier;
    private final String requiredGas;
    private final String secondaryGas;
    private final int euCost;
    private final int heat;
    private final boolean toggleable;
    private final String ruName;
    private final String enName;
    private final String ruSummary;

    ArmorChipKind(SlotBind slotBind, int tier, String requiredGas, String secondaryGas,
                  int euCost, int heat, boolean toggleable,
                  String ruName, String enName, String ruSummary) {
        this.slotBind = slotBind;
        this.tier = tier;
        this.requiredGas = requiredGas;
        this.secondaryGas = secondaryGas;
        this.euCost = euCost;
        this.heat = heat;
        this.toggleable = toggleable;
        this.ruName = ruName;
        this.enName = enName;
        this.ruSummary = ruSummary;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "armor_chip_" + slug();
    }

    public String textureName() {
        return "chip_" + slug();
    }

    public SlotBind slotBind() {
        return slotBind;
    }

    public int tier() {
        return tier;
    }

    public String requiredGas() {
        return requiredGas;
    }

    public String secondaryGas() {
        return secondaryGas;
    }

    public int euCost() {
        return euCost;
    }

    public int heat() {
        return heat;
    }

    public boolean toggleable() {
        return toggleable;
    }

    public String ruName() {
        return ruName;
    }

    public String enName() {
        return enName;
    }

    public String ruSummary() {
        return ruSummary;
    }

    public boolean matchesSlot(ArmorItem.Type type) {
        return slotBind.matches(type);
    }

    public boolean matchesSuit(ArmorSuit suit) {
        return suit != null && suit.maxChipTier() >= tier;
    }

    public String gasShortBadge() {
        if (requiredGas == null) return "";
        return switch (requiredGas) {
            case "liquid_helium" -> "He";
            case "oxygen" -> "O2";
            case "hydrogen" -> "H2";
            case "argon" -> "Ar";
            case "krypton" -> "Kr";
            case "heavy_water" -> "D2O";
            case "deuterium" -> "D2";
            case "singular_matter" -> "СМ";
            default -> requiredGas;
        };
    }

    public static ArmorChipKind bySlug(String slug) {
        if (slug == null || slug.isEmpty()) return null;
        String lower = slug.toLowerCase(Locale.ROOT);
        for (ArmorChipKind k : VALUES) {
            if (k.slug().equals(lower) || k.id().equals(lower)) return k;
        }
        return null;
    }

    public static ArmorChipKind byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
