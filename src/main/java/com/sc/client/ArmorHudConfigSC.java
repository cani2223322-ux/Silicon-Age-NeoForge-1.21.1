package com.sc.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sc.SiliconAgeMod;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.loading.FMLPaths;

/**
 * Client-side persistent configuration for the Armor & Equipment HUD:
 * - visibility toggle (ON/OFF)
 * - 2 display styles (0 = Full 3D, 1 = Compact)
 * - auto-adaptive scaling vs manual scale (45%..130%)
 * - normalized screen position posX / posY in [0.0 .. 1.0] so resizing the window
 *   never pushes the HUD off-screen or overlaps the hotbar.
 */
public final class ArmorHudConfigSC {

    public static final int STYLE_FULL = 0;
    public static final int STYLE_COMPACT = 1;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static boolean loaded = false;
    private static Data data = new Data();

    private static final class Data {
        boolean visible = true;
        int style = STYLE_FULL;
        boolean autoScale = true;
        float manualScale = 1.0F;
        float posX = 0.0F;
        float posY = 0.0F;
    }

    private ArmorHudConfigSC() {}

    private static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve("siliconage_armor_hud.json");
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        try {
            Path p = configPath();
            if (Files.exists(p)) {
                String raw = Files.readString(p, StandardCharsets.UTF_8);
                Data parsed = GSON.fromJson(raw, Data.class);
                if (parsed != null) {
                    parsed.style = parsed.style == STYLE_COMPACT ? STYLE_COMPACT : STYLE_FULL;
                    parsed.manualScale = Math.clamp(parsed.manualScale, 0.45F, 1.30F);
                    parsed.posX = Math.clamp(parsed.posX, 0.0F, 1.0F);
                    parsed.posY = Math.clamp(parsed.posY, 0.0F, 1.0F);
                    data = parsed;
                }
            }
        } catch (Exception e) {
            SiliconAgeMod.LOGGER.warn("Failed to load siliconage_armor_hud.json: {}", e.getMessage());
        }
    }

    private static void save() {
        try {
            Path p = configPath();
            Files.createDirectories(p.getParent());
            Files.writeString(p, GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SiliconAgeMod.LOGGER.warn("Failed to save siliconage_armor_hud.json: {}", e.getMessage());
        }
    }

    public static boolean isVisible() {
        ensureLoaded();
        return data.visible;
    }

    public static void setVisible(boolean visible) {
        ensureLoaded();
        if (data.visible != visible) {
            data.visible = visible;
            save();
        }
    }

    public static void toggleVisible() {
        ensureLoaded();
        data.visible = !data.visible;
        save();
    }

    public static int getStyle() {
        ensureLoaded();
        return data.style;
    }

    public static void setStyle(int style) {
        ensureLoaded();
        int s = style == STYLE_COMPACT ? STYLE_COMPACT : STYLE_FULL;
        if (data.style != s) {
            data.style = s;
            save();
        }
    }

    public static void toggleStyle() {
        ensureLoaded();
        data.style = data.style == STYLE_FULL ? STYLE_COMPACT : STYLE_FULL;
        save();
    }

    public static String styleNameRu() {
        return getStyle() == STYLE_COMPACT ? "Компакт" : "Полный 3D";
    }

    public static boolean isAutoScale() {
        ensureLoaded();
        return data.autoScale;
    }

    public static void setAutoScale(boolean autoScale) {
        ensureLoaded();
        if (data.autoScale != autoScale) {
            data.autoScale = autoScale;
            save();
        }
    }

    public static float getManualScale() {
        ensureLoaded();
        return data.manualScale;
    }

    public static void setManualScale(float scale) {
        ensureLoaded();
        float clamped = Math.clamp(Math.round(scale * 100.0F) / 100.0F, 0.45F, 1.30F);
        data.autoScale = false;
        data.manualScale = clamped;
        save();
    }

    public static void adjustScale(float delta, float currentEffectiveScale) {
        ensureLoaded();
        float base = data.autoScale ? currentEffectiveScale : data.manualScale;
        setManualScale(base + delta);
    }

    public static float getPosX() {
        ensureLoaded();
        return data.posX;
    }

    public static float getPosY() {
        ensureLoaded();
        return data.posY;
    }

    public static void setPosition(float nx, float ny) {
        ensureLoaded();
        data.posX = Math.clamp(nx, 0.0F, 1.0F);
        data.posY = Math.clamp(ny, 0.0F, 1.0F);
        save();
    }

    public static void nudge(float dx, float dy) {
        ensureLoaded();
        setPosition(data.posX + dx, data.posY + dy);
    }

    /** 0 = Top-Left, 1 = Top-Right, 2 = Bottom-Left, 3 = Bottom-Right */
    public static void setCorner(int corner) {
        switch (corner) {
            case 1 -> setPosition(1.0F, 0.0F);
            case 2 -> setPosition(0.0F, 1.0F);
            case 3 -> setPosition(1.0F, 1.0F);
            default -> setPosition(0.0F, 0.0F);
        }
    }

    public static void reset() {
        ensureLoaded();
        data = new Data();
        save();
    }
}
