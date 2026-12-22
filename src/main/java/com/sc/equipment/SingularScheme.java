package com.sc.equipment;

import java.util.Locale;

/**
 * 14 colour schemes for Singular Armor (matching textures singular_a..singular_n).
 */
public enum SingularScheme {
    A("a", "Аметист", 0xFF9E5BFF),
    B("b", "Рубин", 0xFFE8465A),
    C("c", "Изумруд", 0xFF39D97A),
    D("d", "Сапфир", 0xFF4287FF),
    E("e", "Золото", 0xFFFFC940),
    F("f", "Циан", 0xFF3AE8FF),
    G("g", "Плазма", 0xFFFF5CE1),
    H("h", "Янтарь", 0xFFFF8830),
    I("i", "Нефрит", 0xFF30C9B0),
    J("j", "Индиго", 0xFF6B5BFF),
    K("k", "Кварц", 0xFFE6EEFF),
    L("l", "Обсидиан", 0xFF565E70),
    M("m", "Багрянец", 0xFFC23268),
    N("n", "Бирюза", 0xFF54FFCC);

    private static final SingularScheme[] VALUES = values();

    private final String key;
    private final String ruName;
    private final int swatchArgb;

    SingularScheme(String key, String ruName, int swatchArgb) {
        this.key = key;
        this.ruName = ruName;
        this.swatchArgb = swatchArgb;
    }

    public String key() {
        return key;
    }

    public String ruName() {
        return ruName;
    }

    public int swatchArgb() {
        return swatchArgb;
    }

    public static SingularScheme byKey(String key) {
        if (key == null || key.isEmpty()) return A;
        String lower = key.toLowerCase(Locale.ROOT);
        for (SingularScheme s : VALUES) {
            if (s.key.equals(lower)) return s;
        }
        return A;
    }

    public static SingularScheme byOrdinal(int ordinal) {
        return VALUES[Math.clamp(ordinal, 0, VALUES.length - 1)];
    }
}
