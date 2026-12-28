package com.sc.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SCConfig {
    public static final ModConfigSpec COMMON_SPEC;
    public static final ModConfigSpec CLIENT_SPEC;

    public static final ModConfigSpec.BooleanValue EXPLOSIONS;
    public static final ModConfigSpec.DoubleValue EXPLOSION_POWER;
    public static final ModConfigSpec.BooleanValue OVERHEAT_BREAKS_BLOCKS;
    public static final ModConfigSpec.DoubleValue CONVERTER_FE_PER_EU;
    public static final ModConfigSpec.IntValue CONVERTER_LOSS_PERCENT;
    public static final ModConfigSpec.BooleanValue SERVER_UPDATE_CHECK;

    public static final ModConfigSpec.DoubleValue SOUND_VOLUME;
    public static final ModConfigSpec.BooleanValue MACHINE_SOUNDS;
    public static final ModConfigSpec.BooleanValue SITE_MESSAGE;
    public static final ModConfigSpec.BooleanValue UPDATE_CHECK;
    public static final ModConfigSpec.ConfigValue<String> UPDATE_CHANNEL;
    public static final ModConfigSpec.ConfigValue<String> UPDATE_URL;
    public static final ModConfigSpec.BooleanValue ARMOR_3D_MODELS;

    static {
        ModConfigSpec.Builder common = new ModConfigSpec.Builder();

        common.push("machines");

        EXPLOSIONS = common
                .comment("Enable machine explosions.")
                .define("explosions", true);

        EXPLOSION_POWER = common
                .comment("Machine explosion power multiplier.")
                .defineInRange("explosionPower", 1.0, 0.1, 5.0);

        OVERHEAT_BREAKS_BLOCKS = common
                .comment("Allow overheating machines to destroy surrounding blocks.")
                .define("overheatBreaksBlocks", false);

        common.pop();
        common.push("converter");

        CONVERTER_FE_PER_EU = common
                .comment("Amount of FE equivalent to one EU before conversion losses.")
                .defineInRange("converterFePerEu", 4.0, 0.1, 1000.0);

        CONVERTER_LOSS_PERCENT = common
                .comment("Energy conversion loss in percent.")
                .defineInRange("converterLossPercent", 4, 0, 50);

        common.pop();
        common.push("updates");

        SERVER_UPDATE_CHECK = common
                .comment("Check for newer Silicon Age releases on Dedicated Server startup (notifies operators on login).")
                .define("serverCheck", true);

        common.pop();
        COMMON_SPEC = common.build();

        ModConfigSpec.Builder client = new ModConfigSpec.Builder();

        client.push("sound");

        SOUND_VOLUME = client
                .comment("Silicon Age sound volume multiplier.")
                .defineInRange("soundVolume", 1.0, 0.0, 2.0);

        MACHINE_SOUNDS = client
                .comment("Enable machine operating sounds.")
                .define("machineSounds", true);

        client.pop();
        client.push("site");

        SITE_MESSAGE = client
                .comment("Show a chat message with links to silicon-age.site when joining a world or server.")
                .define("message", true);

        client.pop();
        client.push("updates");

        UPDATE_CHECK = client
                .comment("Check once per session if a newer Silicon Age release is available and print a download link in chat.")
                .define("check", true);

        UPDATE_CHANNEL = client
                .comment("Release channel to notify about: 'beta' (includes pre-releases) or 'stable' (full releases only).")
                .define("channel", "beta");

        UPDATE_URL = client
                .comment("URL used to check for Silicon Age 1.21.1 updates (supports GitHub Releases API and version.json).")
                .define("url", com.sc.util.UpdateCheckSC.DEFAULT_URL);

        client.pop();
        client.push("visuals");

        ARMOR_3D_MODELS = client
                .comment("Use 3D procedural Silicon Age armor models (Variant A2) with orbital animations; false restores classic 1.7.10 look.")
                .define("armor3dModels", true);

        client.pop();
        CLIENT_SPEC = client.build();
    }

    private SCConfig() {
    }

    public static boolean explosions() {
        return COMMON_SPEC.isLoaded() ? EXPLOSIONS.get() : true;
    }

    public static double explosionPower() {
        return COMMON_SPEC.isLoaded() ? EXPLOSION_POWER.get() : 1.0;
    }

    public static boolean overheatBreaksBlocks() {
        return COMMON_SPEC.isLoaded() ? OVERHEAT_BREAKS_BLOCKS.get() : false;
    }

    public static double converterFePerEu() {
        return COMMON_SPEC.isLoaded() ? CONVERTER_FE_PER_EU.get() : 4.0;
    }

    public static int converterLossPercent() {
        return COMMON_SPEC.isLoaded() ? CONVERTER_LOSS_PERCENT.get() : 4;
    }

    public static double soundVolume() {
        return CLIENT_SPEC.isLoaded() ? SOUND_VOLUME.get() : 1.0;
    }

    public static boolean machineSounds() {
        return CLIENT_SPEC.isLoaded() ? MACHINE_SOUNDS.get() : true;
    }

    public static boolean siteMessage() {
        return CLIENT_SPEC.isLoaded() ? SITE_MESSAGE.get() : true;
    }

    public static boolean updateCheck() {
        return CLIENT_SPEC.isLoaded() ? UPDATE_CHECK.get() : true;
    }

    public static String updateChannel() {
        return CLIENT_SPEC.isLoaded() ? UPDATE_CHANNEL.get() : "beta";
    }

    public static String updateUrl() {
        return CLIENT_SPEC.isLoaded() ? UPDATE_URL.get() : com.sc.util.UpdateCheckSC.DEFAULT_URL;
    }

    public static boolean serverUpdateCheck() {
        return COMMON_SPEC.isLoaded() ? SERVER_UPDATE_CHECK.get() : true;
    }

    public static boolean armor3dModels() {
        return CLIENT_SPEC.isLoaded() ? ARMOR_3D_MODELS.get() : true;
    }
}
