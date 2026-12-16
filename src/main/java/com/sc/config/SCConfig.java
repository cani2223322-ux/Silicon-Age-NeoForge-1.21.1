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

    public static final ModConfigSpec.DoubleValue SOUND_VOLUME;
    public static final ModConfigSpec.BooleanValue MACHINE_SOUNDS;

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
}
