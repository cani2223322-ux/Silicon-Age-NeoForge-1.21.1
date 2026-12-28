package com.sc.debug;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sc.SiliconAgeMod;
import com.sc.compat.SCGeneratorRecipeInfo;
import com.sc.util.SCTooltipProviderSC;
import com.sc.util.TooltipSC;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SiliconAgeMod.MODID)
@PrefixGameTestTemplate(false)
public final class TooltipParityGameTestsSC {

    private static final Pattern UNRESOLVED_FMT = Pattern.compile("%(?:\\d+\\$)?(?:\\.\\d+)?[sdf]");
    private static final Pattern RAW_LANG_KEY = Pattern.compile("\\bsc\\.[a-z][a-z0-9_]*\\.[a-z0-9_.]+");

    private TooltipParityGameTestsSC() {
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void allItemsHaveShiftAndCtrlTooltipsWithZeroLeaks(GameTestHelper h) {
        Map<String, String> ru = loadRuLang();
        if (ru.isEmpty()) {
            h.fail("Failed to load /assets/siliconage/lang/ru_ru.json");
            return;
        }
        RecipeManager recipes = h.getLevel().getRecipeManager();
        List<String> failures = new ArrayList<>();
        int checked = 0;

        TooltipSC.setTestLookup(ru::get);
        try {
            for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                if (!SiliconAgeMod.MODID.equals(id.getNamespace())) {
                    continue;
                }
                Item item = BuiltInRegistries.ITEM.get(id);
                ItemStack stack = new ItemStack(item);
                checked++;

                List<Component> base = new ArrayList<>();
                List<Component> shift = new ArrayList<>();
                List<Component> ctrl = new ArrayList<>();
                List<Component> both = new ArrayList<>();

                SCTooltipProviderSC.appendTooltip(stack, false, false, recipes, base);
                SCTooltipProviderSC.appendTooltip(stack, true, false, recipes, shift);
                SCTooltipProviderSC.appendTooltip(stack, false, true, recipes, ctrl);
                SCTooltipProviderSC.appendTooltip(stack, true, true, recipes, both);

                if (base.isEmpty()) {
                    failures.add(id + ": empty base tooltip");
                    continue;
                }
                String baseJoined = join(base);
                String shiftJoined = join(shift);
                String ctrlJoined = join(ctrl);
                String bothJoined = join(both);

                if (shiftJoined.equals(baseJoined)) {
                    failures.add(id + ": Shift did not expand tooltip");
                }
                if (ctrlJoined.equals(baseJoined)) {
                    failures.add(id + ": Ctrl did not expand tooltip");
                }
                String holdShift = ru.getOrDefault(TooltipSC.HOLD_SHIFT, "Удерживайте Shift");
                String holdCtrl = ru.getOrDefault(TooltipSC.HOLD_CTRL, "Удерживайте Ctrl");
                String holdUse = ru.getOrDefault(TooltipSC.HOLD_USE, "Удерживайте Ctrl");
                String holdMadeIn = ru.getOrDefault(TooltipSC.HOLD_MADEIN, "Удерживайте Ctrl");
                if (bothJoined.equals(baseJoined)) {
                    failures.add(id + ": Shift+Ctrl did not expand tooltip");
                }
                if (bothJoined.contains(holdShift) || bothJoined.contains(holdCtrl)
                        || bothJoined.contains(holdUse) || bothJoined.contains(holdMadeIn)) {
                    failures.add(id + ": Shift+Ctrl still contains hold hint");
                }
                for (Component c : shift) {
                    String line = c.getString();
                    if (!line.equals(holdShift) && !line.equals(holdCtrl)
                            && !line.equals(holdUse) && !line.equals(holdMadeIn)
                            && !bothJoined.contains(line)) {
                        failures.add(id + ": Shift+Ctrl missing Shift line '" + line + "'");
                        break;
                    }
                }
                for (Component c : ctrl) {
                    String line = c.getString();
                    if (!line.equals(holdShift) && !line.equals(holdCtrl)
                            && !line.equals(holdUse) && !line.equals(holdMadeIn)
                            && !bothJoined.contains(line)) {
                        failures.add(id + ": Shift+Ctrl missing Ctrl line '" + line + "'");
                        break;
                    }
                }

                auditLines(id, "base", base, failures);
                auditLines(id, "shift", shift, failures);
                auditLines(id, "ctrl", ctrl, failures);
                auditLines(id, "both", both, failures);
            }

            // Spot-check key canon items for authentic 1.7.10 Russian Shift/Ctrl content
            assertContains(recipes, "crusher", false, false, "Shift", failures);
            assertContains(recipes, "crusher", false, false, "Ctrl", failures);
            assertContains(recipes, "crusher", true, false, "дробилка", failures);
            assertContains(recipes, "crusher", false, true, "ПКМ", failures);
            assertContains(recipes, "tokamak", true, false, "Токамак", failures);
            assertContains(recipes, "bridge_controller", true, false, "мост", failures);
            assertContains(recipes, "energy_bank_controller", true, false, "3", failures);
            assertContains(recipes, "silicon_material_si_wafer", false, false, "кремниевая пластина", failures);
            assertContains(recipes, "silicon_material_si_wafer", false, true, "делается:", failures);
            assertContains(recipes, "upgrade_overclocker", true, false, "время рецепта", failures);

            // Populated modular stacks (chips, scheme, gases, core)
            ItemStack modGs = new ItemStack(com.sc.init.SCContent7.greatsword(com.sc.equipment.BladeType.SINGULAR).get());
            com.sc.item.ToolModulesSC.installChip(modGs, com.sc.equipment.ToolChipKind.GREATSWORD_CLEAVE);
            com.sc.item.ToolModulesSC.installChip(modGs, com.sc.equipment.ToolChipKind.GREATSWORD_TITAN_COLLAPSE);
            com.sc.item.PoweredCombatToolsSC.ItemBladeSC.setScheme(modGs, com.sc.equipment.SingularScheme.E);
            for (boolean s : new boolean[]{false, true}) {
                List<Component> lines = new ArrayList<>();
                SCTooltipProviderSC.appendTooltip(modGs, s, s, recipes, lines);
                auditLines(SiliconAgeMod.id("greatsword_singular"), "populated_" + s, lines, failures);
            }
            var chestItem = com.sc.init.SCContent7.armor(com.sc.equipment.ArmorSuit.SINGULAR,
                    net.minecraft.world.item.ArmorItem.Type.CHESTPLATE).get();
            ItemStack modChest = new ItemStack(chestItem);
            com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installCore(modChest, com.sc.equipment.ArmorCoreKind.SINGULAR);
            com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC.installChip(modChest, com.sc.equipment.ArmorChipKind.FULL_ENERGY_SHIELD);
            chestItem.fillGas(modChest, "liquid_helium", 1000, false);
            chestItem.fillGas(modChest, "deuterium", 500, false);
            for (boolean s : new boolean[]{false, true}) {
                List<Component> lines = new ArrayList<>();
                SCTooltipProviderSC.appendTooltip(modChest, s, s, recipes, lines);
                auditLines(SiliconAgeMod.id("armor_singular_chestplate"), "populated_" + s, lines, failures);
            }

            // en_us.json parity for all greatswords & greatsword chips
            Map<String, String> en = loadLang("/assets/siliconage/lang/en_us.json");
            for (com.sc.equipment.BladeType bt : com.sc.equipment.BladeType.values()) {
                String k = "item.siliconage.greatsword_" + bt.name().toLowerCase(java.util.Locale.ROOT);
                if (!en.containsKey(k)) failures.add("en_us.json missing " + k);
            }
            for (com.sc.equipment.ToolChipKind tc : com.sc.equipment.ToolChipKind.values()) {
                if (tc.category() == com.sc.equipment.ToolChipKind.Category.GREATSWORD) {
                    String k = "item.siliconage." + tc.id();
                    if (!en.containsKey(k)) failures.add("en_us.json missing " + k);
                }
            }
        } finally {
            TooltipSC.setTestLookup(null);
            SCTooltipProviderSC.clearCache();
        }

        if (checked < 500) {
            h.fail("Expected >= 500 siliconage items audited, got " + checked);
            return;
        }
        if (!failures.isEmpty()) {
            String msg = "Tooltip parity audit failed (" + failures.size() + " issues across "
                    + checked + " items): " + String.join(" | ", failures.subList(0, Math.min(8, failures.size())));
            if (msg.length() > 750) {
                msg = msg.substring(0, 750) + "...";
            }
            h.fail(msg);
            return;
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void generatorJeiEmiCardsHaveCleanRussianTelemetry(GameTestHelper h) {
        Map<String, String> ru = loadRuLang();
        if (ru.isEmpty()) {
            h.fail("Failed to load /assets/siliconage/lang/ru_ru.json");
            return;
        }
        List<String> failures = new ArrayList<>();
        TooltipSC.setTestLookup(ru::get);
        try {
            List<SCGeneratorRecipeInfo> cards = SCGeneratorRecipeInfo.buildAll();
            if (cards.size() < 20) {
                failures.add("Expected >= 20 generator recipe cards, got " + cards.size());
            }
            for (SCGeneratorRecipeInfo c : cards) {
                if (c.generatorStack().isEmpty()) {
                    failures.add(c.idSuffix() + ": empty generator stack");
                }
                for (String s : List.of(c.line1(), c.line2())) {
                    if (s == null || s.isBlank()) {
                        failures.add(c.idSuffix() + ": blank telemetry line");
                    } else {
                        if (s.contains("sc.nei.")) failures.add(c.idSuffix() + ": raw key " + s);
                        if (UNRESOLVED_FMT.matcher(s).find()) failures.add(c.idSuffix() + ": unresolved fmt " + s);
                        if (s.indexOf('\u00D7') >= 0) failures.add(c.idSuffix() + ": U+00D7 in " + s);
                        if (s.indexOf('\u00AB') >= 0 || s.indexOf('\u00BB') >= 0) failures.add(c.idSuffix() + ": guillemet in " + s);
                    }
                }
            }
        } finally {
            TooltipSC.setTestLookup(null);
        }
        if (!failures.isEmpty()) {
            String msg = String.join(" | ", failures);
            h.fail(msg.length() > 700 ? msg.substring(0, 700) : msg);
            return;
        }
        h.succeed();
    }

    private static void assertContains(
            RecipeManager recipes, String path, boolean shift, boolean ctrl,
            String needle, List<String> failures
    ) {
        ResourceLocation id = SiliconAgeMod.id(path);
        if (!BuiltInRegistries.ITEM.containsKey(id)) {
            failures.add("Missing spot-check item: " + id);
            return;
        }
        List<Component> lines = new ArrayList<>();
        SCTooltipProviderSC.appendTooltip(new ItemStack(BuiltInRegistries.ITEM.get(id)), shift, ctrl, recipes, lines);
        String text = join(lines).toLowerCase(java.util.Locale.ROOT);
        if (!text.contains(needle.toLowerCase(java.util.Locale.ROOT))) {
            failures.add("Spot-check " + path + " (S=" + shift + ",C=" + ctrl + ") missing '" + needle + "' in [" + text + "]");
        }
    }

    private static void auditLines(ResourceLocation id, String mode, List<Component> lines, List<String> failures) {
        for (Component c : lines) {
            String s = c.getString();
            if (RAW_LANG_KEY.matcher(s).find()) {
                failures.add(id + "[" + mode + "]: raw lang key in '" + s + "'");
            }
            if (UNRESOLVED_FMT.matcher(s).find()) {
                failures.add(id + "[" + mode + "]: unresolved format arg in '" + s + "'");
            }
            if (s.indexOf('\u00D7') >= 0) {
                failures.add(id + "[" + mode + "]: forbidden U+00D7 in '" + s + "'");
            }
            if (s.indexOf('\u00AB') >= 0 || s.indexOf('\u00BB') >= 0) {
                failures.add(id + "[" + mode + "]: forbidden guillemet in '" + s + "'");
            }
        }
    }

    private static String join(List<Component> lines) {
        StringBuilder sb = new StringBuilder();
        for (Component c : lines) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(c.getString());
        }
        return sb.toString();
    }

    private static Map<String, String> loadRuLang() {
        return loadLang("/assets/siliconage/lang/ru_ru.json");
    }

    private static Map<String, String> loadLang(String resourcePath) {
        Map<String, String> map = new HashMap<>();
        try (InputStream in = TooltipParityGameTestsSC.class.getResourceAsStream(resourcePath)) {
            if (in == null) {
                return map;
            }
            JsonObject obj = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : obj.entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    map.put(e.getKey(), e.getValue().getAsString());
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }
}
