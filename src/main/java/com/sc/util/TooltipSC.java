package com.sc.util;

import java.util.IllegalFormatException;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javax.annotation.Nullable;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * 1.7.10-faithful tooltip helper: short summary, "hold Shift" for details, "hold Ctrl" for
 * how to use / controls & charging / where it is made; long lines word-wrapped at 44 visible chars.
 * Pure data helper (no client-only Screen calls here) so GameTests can audit every item headlessly.
 */
public final class TooltipSC {

    /** Visible characters per tooltip line before wrapping (exact 1.7.10 canon). */
    public static final int WIDTH = 44;

    public static final String HOLD_SHIFT = "sc.tooltip.hold.shift";
    public static final String HOLD_USE = "sc.tooltip.hold.use";
    public static final String HOLD_CTRL = "sc.tooltip.hold.ctrl";
    public static final String HOLD_MADEIN = "sc.tooltip.hold.madein";

    /** Optional lookup override used only by headless GameTests loading ru_ru.json directly. */
    private static volatile @Nullable Function<String, String> testLookup;

    private TooltipSC() {
    }

    public static void setTestLookup(@Nullable Function<String, String> lookup) {
        testLookup = lookup;
    }

    public static boolean hasKey(String key) {
        Function<String, String> custom = testLookup;
        if (custom != null) {
            return custom.apply(key) != null;
        }
        return Language.getInstance().has(key);
    }

    public static String tr(String key, Object... args) {
        String raw = rawLookup(key);
        if (raw == null) {
            return key;
        }
        String formatted = raw;
        if (args != null && args.length > 0) {
            try {
                formatted = String.format(Locale.ROOT, raw, args);
            } catch (IllegalFormatException ignored) {
                formatted = raw;
            }
        }
        return sanitize(formatted);
    }

    public static @Nullable String trOr(String key, @Nullable String fallback, Object... args) {
        if (!hasKey(key)) {
            return fallback == null ? null : sanitize(fallback);
        }
        return tr(key, args);
    }

    private static @Nullable String rawLookup(String key) {
        Function<String, String> custom = testLookup;
        if (custom != null) {
            return custom.apply(key);
        }
        Language lang = Language.getInstance();
        return lang.has(key) ? lang.getOrDefault(key) : null;
    }

    /** Enforces Silicon Age font safety: ASCII x instead of U+00D7, straight quotes instead of guillemets. */
    public static String sanitize(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        String out = s;
        if (out.indexOf('\u00D7') >= 0) {
            out = out.replace('\u00D7', 'x');
        }
        if (out.indexOf('\u00AB') >= 0 || out.indexOf('\u00BB') >= 0) {
            out = out.replace('\u00AB', '"').replace('\u00BB', '"');
        }
        if (out.indexOf('\u201E') >= 0 || out.indexOf('\u201C') >= 0 || out.indexOf('\u201D') >= 0) {
            out = out.replace('\u201E', '"').replace('\u201C', '"').replace('\u201D', '"');
        }
        return out;
    }

    public static void add(List<Component> list, String text) {
        if (text != null && !text.isEmpty()) {
            list.add(Component.literal(sanitize(text)));
        }
    }

    public static void hintShift(List<Component> list) {
        add(list, tr(HOLD_SHIFT));
    }

    public static void hintCtrl(List<Component> list) {
        add(list, tr(HOLD_CTRL));
    }

    public static void hintUse(List<Component> list) {
        add(list, tr(HOLD_USE));
    }

    public static void hintMadeIn(List<Component> list) {
        add(list, tr(HOLD_MADEIN));
    }

    /**
     * Standard tooltip tail: `details` under Shift, `howto` under Ctrl ("how to use").
     * Shows both when both keys are held; shows a subtle hint for each hidden section.
     */
    public static void more(List<Component> list, boolean shift, boolean ctrl,
                            @Nullable String details, @Nullable String howto) {
        more(list, shift, ctrl, details, howto, HOLD_USE);
    }

    /** Variant for rechargeable armor / blades / tools / weapons: Ctrl says "controls and charging". */
    public static void moreCtrl(List<Component> list, boolean shift, boolean ctrl,
                                @Nullable String details, @Nullable String howto) {
        more(list, shift, ctrl, details, howto, HOLD_CTRL);
    }

    /** Variant for materials / components: Ctrl says "where it is made". */
    public static void moreMadeIn(List<Component> list, boolean shift, boolean ctrl,
                                  @Nullable String details, @Nullable String madeIn) {
        more(list, shift, ctrl, details, madeIn, HOLD_MADEIN);
    }

    public static void more(List<Component> list, boolean shift, boolean ctrl,
                            @Nullable String details, @Nullable String howto, String ctrlHintKey) {
        boolean hasDetails = details != null && !details.isBlank();
        boolean hasHowto = howto != null && !howto.isBlank();
        if (hasDetails && shift) {
            wrapAll(list, details, "\u00a77");
        }
        if (hasHowto && ctrl) {
            wrapAll(list, howto, "\u00a77");
        }
        if (hasDetails && !shift) {
            hintShift(list);
        }
        if (hasHowto && !ctrl) {
            add(list, tr(ctrlHintKey));
        }
    }

    public static void wrapAll(List<Component> list, String text, String color) {
        if (text == null || text.isBlank()) {
            return;
        }
        for (String part : sanitize(text).split("\n")) {
            if (!part.isBlank()) {
                wrap(list, part, color);
            }
        }
    }

    /** Wraps `text` at WIDTH visible characters (formatting codes don't count), prefixing each line with `color`. */
    public static void wrap(List<Component> list, String text, String color) {
        String clean = sanitize(text).trim();
        if (clean.isEmpty()) {
            return;
        }
        StringBuilder line = new StringBuilder();
        int visible = 0;
        for (String word : clean.split(" ")) {
            if (word.isEmpty()) {
                continue;
            }
            int len = visibleLength(word);
            if (visible > 0 && visible + 1 + len > WIDTH) {
                list.add(Component.literal(color + line));
                line.setLength(0);
                visible = 0;
            }
            if (visible > 0) {
                line.append(' ');
                visible++;
            }
            line.append(word);
            visible += len;
        }
        if (line.length() > 0) {
            list.add(Component.literal(color + line));
        }
    }

    /**
     * Two items per line ("+ name" green when on, "- name" dark-gray when off), second column at 22;
     * long entries wrap cleanly to their own line.
     */
    public static void pairs(List<Component> list, List<String> names, List<Boolean> on) {
        for (int i = 0; i < names.size(); i += 2) {
            String a = mark(names.get(i), on.get(i));
            if (i + 1 < names.size()) {
                String b = mark(names.get(i + 1), on.get(i + 1));
                int first = visibleLength(names.get(i));
                if (first <= 19) {
                    StringBuilder line = new StringBuilder(a);
                    for (int k = first; k < 20; k++) {
                        line.append(' ');
                    }
                    line.append(b);
                    if (visibleLength(line.toString()) <= WIDTH) {
                        list.add(Component.literal(line.toString()));
                        continue;
                    }
                }
                list.add(Component.literal(a));
                list.add(Component.literal(b));
            } else {
                list.add(Component.literal(a));
            }
        }
    }

    private static String mark(String name, boolean on) {
        return (on ? "\u00a7a+ " : "\u00a78- ") + sanitize(name);
    }

    public static int visibleLength(String s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\u00a7' && i + 1 < s.length()) {
                i++;
            } else {
                n++;
            }
        }
        return n;
    }

    /** Formats 4000000000 as "4 000 000 000" (exact 1.7.10 style). */
    public static String fmt(long v) {
        String s = Long.toString(v);
        boolean neg = v < 0;
        if (neg) {
            s = s.substring(1);
        }
        StringBuilder b = new StringBuilder(s.length() + s.length() / 3 + 1);
        if (neg) {
            b.append('-');
        }
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) {
                b.append(' ');
            }
            b.append(s.charAt(i));
        }
        return b.toString();
    }

    public static String shortEu(long v) {
        if (v >= 1_000_000_000L) {
            double g = v / 1_000_000_000.0;
            String s = (g == Math.floor(g)) ? Long.toString((long) g) : String.format(Locale.ROOT, "%.1f", g);
            return s + " " + trOr("sc.bridge.unit.g", "G");
        }
        if (v >= 1_000_000L) {
            double m = v / 1_000_000.0;
            String s = (m == Math.floor(m)) ? Long.toString((long) m) : String.format(Locale.ROOT, "%.1f", m);
            return s + " " + trOr("sc.bridge.unit.m", "M");
        }
        return fmt(v);
    }
}
