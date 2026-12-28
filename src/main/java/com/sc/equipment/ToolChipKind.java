package com.sc.equipment;

import java.util.Locale;

/**
 * Modular upgrade and function chips installable into Silicon Age powered tools, blades,
 * energy weapons, and EMP suppressors inside the Service Stations (MV / SV).
 */
public enum ToolChipKind {
    // --- Universal (all 5 equipment categories) ---
    CAPACITOR(Category.ANY, 1, false, false, false, 0,
            "Энергоконденсатор", "Energy Capacitor Chip",
            "Удваивает максимальный запас EU инструмента или оружия"),
    CRYO_COOLER(Category.ANY, 1, false, false, false, 0,
            "Крио-охладитель", "Cryo Cooler Chip",
            "Снижает нагрев на 40% и ускоряет остывание в 2 раза"),

    // --- Shared Mining (Drills + Saws) ---
    MAGNET(Category.MINING, 1, true, true, false, 10,
            "Магнит добычи", "Drop Magnet Chip",
            "Телепортирует добытые блоки и лут сразу в инвентарь"),
    ECO(Category.MINING, 1, true, false, false, 0,
            "Эко-режим", "Eco Mode Chip",
            "Расход EU вдвое ниже, скорость копания и рубки x0.5"),
    FORTUNE(Category.MINING, 2, true, true, false, 40,
            "Удача", "Fortune Chip",
            "Увеличивает добычу руд и саженцев (Удача III, на Экзо/Синг. - V)"),
    AUTOSMELT(Category.MINING, 3, true, false, false, 60,
            "Автоплавка / Уголь", "Auto-Smelt & Charcoal Chip",
            "Переплавляет руды буром и превращает брёвна пилы в древесный уголь"),

    // --- Drill-specific ---
    DRILL_TORCH(Category.DRILL, 1, true, true, false, 20,
            "Установка факелов", "Torch Placer Chip",
            "ПКМ по блоку ставит факел из инвентаря без смены инструмента"),
    DRILL_3X3(Category.DRILL, 2, true, true, false, 0,
            "Область 3x3", "Area 3x3 Chip",
            "Бурит квадратную грань 3x3 блока за один проход"),
    DRILL_SILK(Category.DRILL, 2, true, false, false, 40,
            "Шёлковое касание", "Silk Touch Chip",
            "Добывает блоки целиком (руды, стекло, дёрн); имеет приоритет над Удачей"),
    DRILL_VEIN(Category.DRILL, 2, true, false, false, 50,
            "Жильный бур", "Vein Miner Chip",
            "Одним сломом добывает всю рудную жилу до 32 блоков"),
    DRILL_5X5(Category.DRILL, 3, true, false, false, 0,
            "Область 5x5 и Туннель", "Area 5x5 & Tunnel Chip",
            "Бурение 5x5 (перекрывает 3x3) и проходка туннеля вглубь"),
    DRILL_LASER(Category.DRILL, 3, true, true, true, 1200,
            "Буровой лазер", "Mining Laser Chip",
            "Активный луч пробивает до 8 блоков вперёд по бинду или Shift+ПКМ"),
    DRILL_FUNNEL(Category.DRILL, 4, true, false, false, 100,
            "Грав-воронка и Осушение", "Grav Funnel & Drain Chip",
            "Мега-зона 7x7 и автоматическое осушение воды и лавы вокруг"),

    // --- Saw-specific ---
    SAW_SAPLING(Category.SAW, 1, true, true, false, 20,
            "Посадка саженца", "Sapling Planter Chip",
            "ПКМ сажает саженец из инвентаря прямо на почву"),
    SAW_FELL(Category.SAW, 2, true, true, false, 0,
            "Валка дерева", "Tree Feller Chip",
            "Срубает всё натуральное дерево и листву (игнорирует брёвна игрока)"),
    SAW_SHEARS(Category.SAW, 2, true, false, false, 20,
            "Ножницы", "Shears Mode Chip",
            "Добывает листву, паутину, лозу и шерсть целиком"),
    SAW_GROVE(Category.SAW, 3, true, false, false, 40,
            "Роща и Косьба 5x5", "Grove & Mow 5x5 Chip",
            "Валит соседние деревья в радиусе 5 блоков и косит листву/траву 5x5"),
    SAW_LASER(Category.SAW, 3, true, true, true, 1000,
            "Лесной лазер и Тушение", "Forest Laser & Extinguish Chip",
            "Луч срезает древесину на 8 блоков вперёд и тушит огонь вокруг"),

    // --- Blade / Saber-specific ---
    BLADE_EDGE(Category.BLADE, 1, true, true, false, 50,
            "Режущая кромка", "Cutting Edge Chip",
            "+4 к урону активного клинка и мгновенный срез паутины/листвы/шерсти"),
    BLADE_BLOCK(Category.SHIELD, 1, true, true, false, 0,
            "Усиленный энергобарьер", "Reinforced Energy Barrier Chip",
            "Снижает расход EU щита на 30% и расширяет сектор блока на +30°"),
    BLADE_LOOTING(Category.BLADE, 1, true, true, false, 150,
            "Добыча (Looting)", "Looting Chip",
            "Дополнительный лут с убитых мобов (аналог Добычи III-V по тиру)"),
    BLADE_BEHEADING(Category.BLADE, 1, true, false, false, 1500,
            "Обезглавливание", "Beheading Chip",
            "Шанс выпадения голов мобов (Нано 15%, Квант 30%, Экзо 65%, Синг. 85%)"),
    BLADE_PIERCE(Category.BLADE, 2, true, true, false, 120,
            "Бронебойность", "Armor Pierce Chip",
            "Наносит +4 чистого дополнительного урона бронированным целям"),
    BLADE_DEFLECT(Category.SHIELD, 1, true, true, false, 100,
            "Рикошет снарядов", "Projectile Ricochet Chip",
            "Поднятый щит разворачивает стрелы, трезубцы и фаерболы обратно в стрелка"),
    BLADE_SWEEP(Category.BLADE, 2, true, true, true, 1500,
            "Размах (Sweep)", "Sweep Attack Chip",
            "Активный круговой удар по всем врагам в радиусе 3.5 блоков"),
    BLADE_EXECUTE(Category.BLADE, 3, true, true, false, 300,
            "Казнь (Execute)", "Execute Chip",
            "Умножает урон на x1.5 по целям ниже 30% здоровья"),
    BLADE_WAVE(Category.BLADE, 3, true, true, true, 3000,
            "Энерговолна (Wave)", "Energy Wave Chip",
            "Активный режущий луч на 12 блоков сквозь всех врагов"),
    BLADE_LUNGE(Category.BLADE, 3, true, true, true, 2000,
            "Выпад (Lunge)", "Lunge Strike Chip",
            "Активный рывок вперёд с уроном всем врагам на пути"),
    BLADE_SINGULAR(Category.BLADE, 4, true, true, true, 4000,
            "Сингулярные формы и Разлом", "Singular Forms & Rift Chip",
            "Открывает 6 форм Сингулярного клинка, Грав-притяжение и Шаг разлома"),

    // --- Ranged Energy Weapons ---
    WEAPON_OVERCHARGE(Category.WEAPON, 1, true, false, false, 0,
            "Перегрузка луча", "Beam Overcharge Chip",
            "+40% урона выстрела ценой +50% расхода EU и нагрева"),
    WEAPON_IGNITE(Category.WEAPON, 1, true, true, false, 40,
            "Плазменный поджог", "Plasma Ignite Chip",
            "Поджигает поражённую цель на 5 секунд"),
    WEAPON_PIERCE(Category.WEAPON, 2, true, true, false, 80,
            "Пробитие насквозь", "Beam Piercing Chip",
            "Луч пробивает до 3 целей по линии огня"),

    // --- EMP Suppressor (mode unlock chips; complement existing 5 EmpModuleKind) ---
    EMP_PULSE(Category.EMP, 2, true, true, false, 0,
            "Режим ЭМИ: Импульс", "EMP Pulse Mode Chip",
            "Открывает режим PULSE (отключение машин и джам брони 8 с)"),
    EMP_SIPHON(Category.EMP, 2, true, true, false, 0,
            "Режим ЭМИ: Сифон", "EMP Siphon Mode Chip",
            "Открывает режим SIPHON (выкачка EU из цели или машины себе)"),

    // --- Energy Shield-specific (Variant B Armored Plasma Bastions) ---
    SHIELD_SHOCK(Category.SHIELD, 1, true, true, false, 250,
            "Электрошок-контратака", "Electroshock Counter Chip",
            "При ударе в поднятый щит бьёт атакующего током (6 урона), отбрасывает и замедляет"),
    SHIELD_ANTI_AXE(Category.SHIELD, 1, false, true, false, 0,
            "Укреплённый каркас (Анти-топор)", "Anti-Axe Frame Chip",
            "Защищает щит от сбития топором (-80% КД на T1-T2, полный иммунитет на T3-T4)"),
    SHIELD_PARRY(Category.SHIELD, 2, true, true, false, 0,
            "Идеальное парирование", "Perfect Parry Chip",
            "Блок за первые 0.35 с бесплатен по EU, замедляет врагов и даёт x2 урон следующему удару клинка"),
    SHIELD_BASH(Category.SHIELD, 2, true, true, true, 1200,
            "Таран щитом (Bash)", "Shield Bash Chip",
            "По бинду: мощный рывок щитом вперёд, сбивающий и ранящий врагов на пути"),
    SHIELD_RECUPERATOR(Category.SHIELD, 2, false, true, false, 0,
            "Рекуператор блока", "Block Recuperator Chip",
            "Возвращает 25% потраченных на блок EU в нагрудник или клинок в правой руке"),
    SHIELD_PHALANX(Category.SHIELD, 3, true, true, false, 600,
            "Фаланга / Анти-взрыв", "Phalanx Anti-Explosion Chip",
            "Поднятый щит полностью гасит взрывную волну крипера/TNT перед собой"),
    SHIELD_RIPOSTE(Category.SHIELD, 3, true, true, false, 0,
            "Рипост (Накопитель отдачи)", "Riposte Charge Chip",
            "Накапливает 50% заблокированного урона (до +20) для следующего удара клинка"),
    SHIELD_EMP_SCREEN(Category.SHIELD, 3, true, true, false, 500,
            "ЭМИ-экран щита", "Shield EMP Screen Chip",
            "Поднятый щит блокирует выстрелы ПЭ-1 и защищает броню и клинок от глушения"),
    SHIELD_HORIZON(Category.SHIELD, 4, true, true, false, 400,
            "Горизонт поглощения", "Absorption Horizon Chip",
            "Блокирует магию модов и накапливает до 8 зарядов (+25% урона следующей Энерговолне клинка)"),
    SHIELD_GRAV_BARRIER(Category.SHIELD, 4, true, true, false, 150,
            "Гравитационный барьер 360", "Gravitational Barrier 360 Chip",
            "Круговая защита 360 при поднятом щите + поле отталкивания врагов в 3.5 бл."),
    SHIELD_ENERGY_FIELD(Category.SHIELD, 3, true, false, false, 3000,
            "Энергетическое поле", "Energy Field Chip",
            "Создаёт видимый купол поля вокруг игрока: защищает всех внутри от враждебных мобов и снарядов; опция Приватной зоны выталкивает чужих игроков (высокий расход EU и нагрев)"),

    // --- Energy Bow-specific (Variant A: Tactical Rail-Bows) ---
    BOW_QUICK_DRAW(Category.BOW, 1, true, true, false, 50,
            "Ускоренный натяг", "Quick Draw Chip",
            "Ускоряет заряд тетивы на 35% (+15% к расходу EU на выстрел)"),
    BOW_IGNITE(Category.BOW, 1, true, true, false, 60,
            "Плазменный поджог", "Plasma Ignite Chip",
            "Поджигает поражённую цель на 6 секунд и оставляет плазменный след"),
    BOW_OPTIC_ZOOM(Category.BOW, 1, true, true, false, 0,
            "Оптический прицел", "Optical Scope Chip",
            "Плавное снайперское приближение камеры (зум x1.8) при натяжении тетивы"),
    BOW_TRAJECTORY(Category.BOW, 1, true, true, false, 0,
            "Баллистический вычислитель", "Ballistic Trajectory Chip",
            "Проецирует в мире точную 3D-траекторию полёта энергострелы, точку попадания и подсветку цели (учитывает залп, рельсотрон и радиус взрыва/воронки)"),
    BOW_PIERCE(Category.BOW, 2, true, true, false, 140,
            "Бронебойное пробитие", "Armor Piercing Chip",
            "Энергострела пробивает до 3 врагов насквозь и добавляет чистый урон по броне"),
    BOW_MULTISHOT(Category.BOW, 2, true, false, false, 350,
            "Веерный залп", "Fan Multishot Chip",
            "Выпускает веер из 3 энергострел за один выстрел (переключается в [K])"),
    BOW_SHOCK(Category.BOW, 2, true, true, false, 220,
            "Шоковая дуга", "Shock Arc Chip",
            "Замедляет цель на 3 с, бьёт цепной молнией по соседним врагам и сбивает щит"),
    BOW_EXPLOSIVE(Category.BOW, 3, true, false, false, 600,
            "Разрывная плазма", "Explosive Plasma Chip",
            "Плазменный взрыв в радиусе 3.5 бл. без разрушения блоков (переключается в [K])"),
    BOW_HOMING(Category.BOW, 3, true, true, false, 300,
            "Самонаведение", "Homing Guidance Chip",
            "Энергострела плавно доворачивает к ближайшему врагу в конусе прицела"),
    BOW_RAILGUN(Category.BOW, 3, true, false, false, 1200,
            "Рельсотронный импульс", "Railgun Pulse Chip",
            "На полном натяге мгновенный прямой луч с x1.4 уроном без падения траектории (высокий нагрев)"),
    BOW_GRAV_VORTEX(Category.BOW, 4, true, true, false, 1500,
            "Гравитационная воронка", "Gravity Vortex Chip",
            "В точке попадания на 2.5 с открывается мини-сингулярность, стягивающая врагов в радиусе 5 бл."),
    BOW_PHASE_TELEPORT(Category.BOW, 4, true, false, false, 2500,
            "Фазовый перенос", "Phase Teleport Chip",
            "Режим телепорт-стрелы: переносит игрока в точку попадания с короткой защитой (переключается в [K])"),

    // --- Two-Handed Energy Greatsword-specific (Variant B: Heavy Armored Claymores) ---
    GREATSWORD_CLEAVE(Category.GREATSWORD, 1, true, true, false, 140,
            "Широкое рассечение", "Wide Cleave Chip",
            "Каждый удар режет врагов по дуге 140° (3.2 бл., 65% урона) и сбивает ванильные щиты"),
    GREATSWORD_SHATTER(Category.GREATSWORD, 1, true, true, false, 160,
            "Раскол брони", "Armor Shatter Chip",
            "Накладывает Раскол на 5 с (+20% получаемого урона до 2 стаков) и усиливает отбрасывание"),
    GREATSWORD_SEISMIC_SLAM(Category.GREATSWORD, 2, true, true, true, 1800,
            "Сейсмический удар", "Seismic Slam Chip",
            "Ударная волна радиусом 5.5 бл., подбрасывает врагов; в падении урон до x1.5"),
    GREATSWORD_GUARD_STANCE(Category.GREATSWORD, 2, true, true, false, 200,
            "Силовая стойка", "Power Guard Stance Chip",
            "Зажим ПКМ со свободной левой рукой блокирует 55-75% урона за EU и отталкивает врагов при отпускании"),
    GREATSWORD_JUGGERNAUT(Category.GREATSWORD, 3, true, true, false, 120,
            "Натиск титана", "Titan Juggernaut Chip",
            "Иммунитет к отбрасыванию при активном клинке + серия ударов за 3 с разгоняет урон до +45% и скорость"),
    GREATSWORD_FISSURE(Category.GREATSWORD, 3, true, true, true, 2600,
            "Плазменный разлом", "Plasma Fissure Chip",
            "Пускает вперёд на 14 бл. огненную трещину, подбрасывает, поджигает и пробивает броню без поломки блоков"),
    GREATSWORD_TITAN_COLLAPSE(Category.GREATSWORD, 4, true, true, true, 4200,
            "Гравитационный коллапс", "Titan Gravity Collapse Chip",
            "Поднимает врагов в радиусе 6 бл. на 0.8 с и с силой впечатывает в землю (x1.6 урона + ослабление)"),
    GREATSWORD_VORTEX_WHIRLWIND(Category.GREATSWORD, 4, true, true, true, 3800,
            "Вихрь сингулярности", "Singularity Whirlwind Chip",
            "Серия из 3 круговых ударов вокруг игрока (4.5 бл.) с притяжением врагов и плазменными дугами");

    public enum Category {
        ANY("Любой инструмент / оружие"),
        MINING("Бур / Пила"),
        DRILL("Бур"),
        SAW("Пила"),
        BLADE("Клинок / Сабля"),
        GREATSWORD("Двуручный клинок"),
        SHIELD("Энергощит"),
        BOW("Энерголук"),
        WEAPON("Энергооружие"),
        EMP("Подавитель ПЭ-1");

        private final String ruLabel;

        Category(String ruLabel) {
            this.ruLabel = ruLabel;
        }

        public String ruLabel() {
            return ruLabel;
        }
    }

    private static final ToolChipKind[] VALUES = values();

    private final Category category;
    private final int tier;
    private final boolean toggleable;
    private final boolean onByDefault;
    private final boolean action;
    private final int euCost;
    private final String ruName;
    private final String enName;
    private final String ruSummary;

    ToolChipKind(Category category, int tier, boolean toggleable, boolean onByDefault,
                 boolean action, int euCost, String ruName, String enName, String ruSummary) {
        this.category = category;
        this.tier = tier;
        this.toggleable = toggleable;
        this.onByDefault = onByDefault;
        this.action = action;
        this.euCost = euCost;
        this.ruName = ruName;
        this.enName = enName;
        this.ruSummary = ruSummary;
    }

    public String slug() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String id() {
        return "tool_chip_" + slug();
    }

    public String textureName() {
        return "tool_chip_" + slug();
    }

    public Category category() {
        return category;
    }

    public int tier() {
        return tier;
    }

    public boolean toggleable() {
        return toggleable;
    }

    public boolean onByDefault() {
        return onByDefault;
    }

    public boolean isAction() {
        return action;
    }

    public int euCost() {
        return euCost;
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

    public static ToolChipKind bySlug(String slug) {
        if (slug == null || slug.isEmpty()) return null;
        String lower = slug.toLowerCase(Locale.ROOT);
        for (ToolChipKind k : VALUES) {
            if (k.slug().equals(lower) || k.id().equals(lower)) return k;
        }
        return null;
    }

    public static ToolChipKind byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
