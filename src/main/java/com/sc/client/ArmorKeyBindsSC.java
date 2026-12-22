package com.sc.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.sc.equipment.ArmorChipKind;
import com.sc.equipment.ToolChipKind;
import com.sc.item.EnergyArmorAndPasteSC.ItemEnergyArmorSC;
import com.sc.item.ToolModulesSC;
import com.sc.network.SCNetwork;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import org.lwjgl.glfw.GLFW;

/**
 * 1.7.10-canonical per-function armor & tool keybind system for NeoForge 1.21.1:
 * - Bind any keyboard key (+ Ctrl / Shift / Alt) or middle/side mouse button (M3-M5)
 *   to ANY armor chip, active armor skill (Dash, Annihilation, Time Slow, Grav Dome, Grav Well),
 *   tool/blade/weapon/EMP chip or action, or mode cycle directly inside [K]!
 * - Persisted in config/siliconage_armorkeys.json.
 */
public final class ArmorKeyBindsSC {

    public static final int CTRL = 1;
    public static final int SHIFT = 2;
    public static final int ALT = 4;
    public static final int MOUSE_BASE = -100;

    public static final String BIND_CORE_CYCLE = "mode_core_cycle";
    public static final String BIND_POWER_CYCLE = "mode_power_cycle";
    public static final String BIND_TOOL_MODE = "mode_tool_cycle";

    private static final EquipmentSlot[] EQS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<String, int[]> BINDS = new LinkedHashMap<>();
    private static final Map<String, Boolean> WAS_DOWN = new HashMap<>();
    private static boolean loaded;

    private ArmorKeyBindsSC() {}

    public static String keyForChip(ArmorChipKind chip) {
        return "chip_" + chip.slug();
    }

    public static String keyForToolChip(ToolChipKind chip) {
        return "tool_" + chip.slug();
    }

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("siliconage_armorkeys.json");
    }

    public static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        BINDS.clear();
        Path file = configPath();
        if (!Files.exists(file)) return;
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
            for (var entry : root.entrySet()) {
                if (!entry.getValue().isJsonPrimitive()) continue;
                int[] parsed = parse(entry.getValue().getAsString());
                if (parsed != null) BINDS.put(entry.getKey(), parsed);
            }
        } catch (Exception ignored) {
        }
    }

    private static void saveAll() {
        try {
            Path file = configPath();
            Files.createDirectories(file.getParent());
            JsonObject root = new JsonObject();
            for (var e : BINDS.entrySet()) {
                int[] b = e.getValue();
                root.addProperty(e.getKey(), b[0] + ":" + b[1]);
            }
            Files.writeString(file, GSON.toJson(root) + "\n", StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    private static int[] parse(String v) {
        if (v == null || !v.contains(":")) return null;
        try {
            String[] p = v.split(":");
            if (p.length < 2) return null;
            int key = Integer.parseInt(p[0].trim());
            int mods = Integer.parseInt(p[1].trim()) & (CTRL | SHIFT | ALT);
            if (key == 0) return null;
            if (key < 0 && (key < MOUSE_BASE || key > MOUSE_BASE + 7)) return null;
            if (key > 0 && key > GLFW.GLFW_KEY_LAST) return null;
            return new int[]{key, mods};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static int[] get(String bindId) {
        ensureLoaded();
        return BINDS.get(bindId);
    }

    public static void set(String bindId, int key, int mods) {
        ensureLoaded();
        BINDS.put(bindId, new int[]{key, mods & (CTRL | SHIFT | ALT)});
        saveAll();
    }

    public static void clear(String bindId) {
        ensureLoaded();
        if (BINDS.remove(bindId) != null) {
            WAS_DOWN.remove(bindId);
            saveAll();
        }
    }

    public static boolean isModifierKey(int glfwKey) {
        return glfwKey == GLFW.GLFW_KEY_LEFT_CONTROL || glfwKey == GLFW.GLFW_KEY_RIGHT_CONTROL
                || glfwKey == GLFW.GLFW_KEY_LEFT_SHIFT || glfwKey == GLFW.GLFW_KEY_RIGHT_SHIFT
                || glfwKey == GLFW.GLFW_KEY_LEFT_ALT || glfwKey == GLFW.GLFW_KEY_RIGHT_ALT;
    }

    public static int modifiersDown() {
        long win = Minecraft.getInstance().getWindow().getWindow();
        int m = 0;
        if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_LEFT_CONTROL)
                || InputConstants.isKeyDown(win, GLFW.GLFW_KEY_RIGHT_CONTROL)) m |= CTRL;
        if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_LEFT_SHIFT)
                || InputConstants.isKeyDown(win, GLFW.GLFW_KEY_RIGHT_SHIFT)) m |= SHIFT;
        if (InputConstants.isKeyDown(win, GLFW.GLFW_KEY_LEFT_ALT)
                || InputConstants.isKeyDown(win, GLFW.GLFW_KEY_RIGHT_ALT)) m |= ALT;
        return m;
    }

    public static String describe(int[] b) {
        if (b == null || b[0] == 0) return "---";
        StringBuilder sb = new StringBuilder();
        if ((b[1] & CTRL) != 0) sb.append("Ctrl+");
        if ((b[1] & SHIFT) != 0) sb.append("Shift+");
        if ((b[1] & ALT) != 0) sb.append("Alt+");
        if (b[0] < 0) {
            sb.append("M").append((b[0] - MOUSE_BASE) + 1);
        } else {
            String keyName = InputConstants.Type.KEYSYM.getOrCreate(b[0]).getDisplayName().getString();
            sb.append(keyName.toUpperCase());
        }
        return sb.toString();
    }

    public static List<String> conflicts(String bindId) {
        ensureLoaded();
        List<String> out = new ArrayList<>();
        int[] b = BINDS.get(bindId);
        if (b == null || b[0] == 0) return out;
        for (var e : BINDS.entrySet()) {
            if (!e.getKey().equals(bindId) && e.getValue()[0] == b[0] && e.getValue()[1] == b[1]) {
                out.add(displayNameOf(e.getKey()));
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null && b[0] > 0) {
            for (KeyMapping km : mc.options.keyMappings) {
                if (km != null && km.getKey().getType() == InputConstants.Type.KEYSYM
                        && km.getKey().getValue() == b[0]) {
                    out.add(Component.translatable(km.getName()).getString());
                }
            }
        }
        return out;
    }

    public static String displayNameOf(String bindId) {
        if (BIND_CORE_CYCLE.equals(bindId)) return "Режим энергоядра";
        if (BIND_POWER_CYCLE.equals(bindId)) return "Режим мощности";
        if (BIND_TOOL_MODE.equals(bindId)) return "Режим инструмента";
        if (bindId != null && bindId.startsWith("chip_")) {
            ArmorChipKind k = ArmorChipKind.bySlug(bindId.substring(5));
            if (k != null) return k.ruName();
        }
        if (bindId != null && bindId.startsWith("tool_")) {
            ToolChipKind k = ToolChipKind.bySlug(bindId.substring(5));
            if (k != null) return k.ruName();
        }
        return bindId;
    }

    public static boolean isInstantSkill(ArmorChipKind chip) {
        return chip == ArmorChipKind.DASH
                || chip == ArmorChipKind.ANNIHILATION
                || chip == ArmorChipKind.TIME_SLOW
                || chip == ArmorChipKind.GRAV_DOME
                || chip == ArmorChipKind.GRAV_WELL;
    }

    private static boolean isDown(long win, int[] b) {
        boolean pressed = b[0] < 0
                ? GLFW.glfwGetMouseButton(win, b[0] - MOUSE_BASE) == GLFW.GLFW_PRESS
                : b[0] > 0 && InputConstants.isKeyDown(win, b[0]);
        if (!pressed) return false;
        int held = modifiersDown();
        if ((held & b[1]) != b[1]) return false;
        for (int[] o : BINDS.values()) {
            if (o != b && o[0] == b[0] && (held & o[1]) == o[1]
                    && (o[1] & b[1]) == b[1] && o[1] != b[1]) {
                return false;
            }
        }
        return true;
    }

    public static void tick(Minecraft mc) {
        ensureLoaded();
        if (BINDS.isEmpty()) return;
        Player p = mc.player;
        if (p == null || mc.screen != null) {
            WAS_DOWN.clear();
            return;
        }
        long win = mc.getWindow().getWindow();
        for (var entry : BINDS.entrySet()) {
            String id = entry.getKey();
            boolean down = isDown(win, entry.getValue());
            boolean prev = Boolean.TRUE.equals(WAS_DOWN.get(id));
            WAS_DOWN.put(id, down);
            if (down && !prev) {
                fireBind(p, id);
            }
        }
    }

    private static void fireBind(Player p, String id) {
        if (BIND_CORE_CYCLE.equals(id)) {
            ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
            if (ItemEnergyArmorSC.getCore(chest) != null) {
                int next = (ItemEnergyArmorSC.getCoreMode(chest) + 1) % 3;
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_CORE_MODE, 1, next);
                p.displayClientMessage(Component.literal("Энергоядро: " + ItemEnergyArmorSC.coreModeName(next))
                        .withStyle(ChatFormatting.GOLD), true);
            }
            return;
        }
        if (BIND_POWER_CYCLE.equals(id)) {
            ItemStack chest = p.getItemBySlot(EquipmentSlot.CHEST);
            if (chest.getItem() instanceof ItemEnergyArmorSC) {
                int next = (ItemEnergyArmorSC.getPowerMode(chest) + 1) % 3;
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_POWER_MODE, 1, next);
                p.displayClientMessage(Component.literal("Режим брони: " + ItemEnergyArmorSC.powerModeName(next))
                        .withStyle(ChatFormatting.AQUA), true);
            }
            return;
        }
        if (BIND_TOOL_MODE.equals(id)) {
            int handIdx = ToolModulesSC.isModularEquipment(p.getMainHandItem()) ? 0
                    : ToolModulesSC.isModularEquipment(p.getOffhandItem()) ? 1 : -1;
            if (handIdx >= 0) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_MODE, handIdx, 0);
            }
            return;
        }
        if (id.startsWith("tool_")) {
            ToolChipKind tc = ToolChipKind.bySlug(id.substring(5));
            if (tc == null) return;
            int handIdx = ToolModulesSC.hasChip(p.getMainHandItem(), tc) ? 0
                    : ToolModulesSC.hasChip(p.getOffhandItem(), tc) ? 1 : -1;
            if (handIdx < 0) return;
            ItemStack held = handIdx == 0 ? p.getMainHandItem() : p.getOffhandItem();
            if (tc.isAction()) {
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_TRIGGER, handIdx, tc.ordinal());
            } else if (tc.toggleable()) {
                boolean wasOff = ToolModulesSC.isChipDisabled(held, tc);
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOOL_TOGGLE, handIdx, tc.ordinal());
                p.displayClientMessage(Component.literal(tc.ruName() + ": " + (wasOff ? "ВКЛ" : "ВЫКЛ"))
                        .withStyle(wasOff ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
            }
            return;
        }
        if (!id.startsWith("chip_")) return;
        ArmorChipKind chip = ArmorChipKind.bySlug(id.substring(5));
        if (chip == null || !chip.toggleable()) return;

        if (isInstantSkill(chip)) {
            SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_SKILL, 1, chip.ordinal());
            return;
        }

        for (int i = 0; i < 4; i++) {
            ItemStack piece = p.getItemBySlot(EQS[i]);
            if (piece.getItem() instanceof ItemEnergyArmorSC && ItemEnergyArmorSC.hasChip(piece, chip)) {
                boolean wasOff = ItemEnergyArmorSC.isChipDisabled(piece, chip);
                SCNetwork.sendArmorAction(SCNetwork.ARMOR_ACT_TOGGLE_CHIP, i, chip.ordinal());
                p.displayClientMessage(Component.literal(chip.ruName() + ": " + (wasOff ? "ВКЛ" : "ВЫКЛ"))
                        .withStyle(wasOff ? ChatFormatting.GREEN : ChatFormatting.GRAY), true);
                return;
            }
        }
    }
}
