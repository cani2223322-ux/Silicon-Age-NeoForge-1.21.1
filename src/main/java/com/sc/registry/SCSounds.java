package com.sc.registry;

import com.sc.SiliconAgeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public final class SCSounds {
    public static final int PERIOD = 38;

    private static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> ENTRIES =
            new LinkedHashMap<>();

    public static final Map<String, DeferredHolder<SoundEvent, SoundEvent>> BY_KEY =
            Collections.unmodifiableMap(ENTRIES);

    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_HUM =
            register("machine.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_GRIND =
            register("machine.grind");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FURNACE =
            register("machine.furnace");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FLUID =
            register("machine.fluid");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_LASER =
            register("machine.laser");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_SAW =
            register("machine.saw");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_SPIN =
            register("machine.spin");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FACTORY =
            register("machine.factory");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FACTORY_ADV =
            register("machine.factory_adv");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FACTORY_ELEC =
            register("machine.factory_elec");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FACTORY_ELEC_ADV =
            register("machine.factory_elec_adv");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_FACTORY_CHEM =
            register("machine.factory_chem");
    public static final DeferredHolder<SoundEvent, SoundEvent> MACHINE_DONE =
            register("machine.done");

    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_ENGINE =
            register("gen.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_FIRE =
            register("gen.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_TURBINE =
            register("gen.turbine");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_WATER =
            register("gen.water");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_REACTOR =
            register("gen.reactor");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEN_GEIGER =
            register("gen.geiger");

    public static final DeferredHolder<SoundEvent, SoundEvent> QUARRY_DRILL =
            register("quarry.drill");
    public static final DeferredHolder<SoundEvent, SoundEvent> QUARRY_BEAM =
            register("quarry.beam");

    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_ON =
            register("power.on");
    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_OFF =
            register("power.off");
    public static final DeferredHolder<SoundEvent, SoundEvent> FIELD_ZAP =
            register("field.zap");
    public static final DeferredHolder<SoundEvent, SoundEvent> BATTERY_MODE =
            register("battery.mode");
    public static final DeferredHolder<SoundEvent, SoundEvent> RAD_CLICK =
            register("rad.click");

    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_CHARGE =
            register("emp.charge");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_HUM =
            register("emp.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_SHOT =
            register("emp.shot");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_PULSE =
            register("emp.pulse");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_SIPHON =
            register("emp.siphon");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_OVERHEAT =
            register("emp.overheat");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_SUPPRESS =
            register("emp.suppress");
    public static final DeferredHolder<SoundEvent, SoundEvent> EMP_REBOOT =
            register("emp.reboot");

    public static final DeferredHolder<SoundEvent, SoundEvent> MOB_BEAM_AIM =
            register("mob.beam.aim");
    public static final DeferredHolder<SoundEvent, SoundEvent> MOB_BEAM_SHOT =
            register("mob.beam.shot");
    public static final DeferredHolder<SoundEvent, SoundEvent> WEAPON_SHOT =
            register("weapon.shot");

    public static final DeferredHolder<SoundEvent, SoundEvent> STORM_SIREN =
            register("storm.siren");
    public static final DeferredHolder<SoundEvent, SoundEvent> STORM_CRACKLE =
            register("storm.crackle");

    public static final DeferredHolder<SoundEvent, SoundEvent> WARDEN_HOLD =
            register("warden.hold");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARDEN_SILENCE =
            register("warden.silence");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARDEN_SIREN =
            register("warden.siren");
    public static final DeferredHolder<SoundEvent, SoundEvent> WARDEN_BLAST =
            register("warden.blast");

    private SCSounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String key) {
        if (ENTRIES.containsKey(key)) {
            throw new IllegalStateException("Duplicate sound event: " + key);
        }

        DeferredHolder<SoundEvent, SoundEvent> holder =
                SCRegistries.SOUNDS.register(key,
                        () -> SoundEvent.createVariableRangeEvent(SiliconAgeMod.id(key)));

        ENTRIES.put(key, holder);
        return holder;
    }

    public static void init() {
        // Calling this method triggers static registration.
    }

    public static void playLoop(
            ServerLevel level,
            BlockPos pos,
            Holder<SoundEvent> sound,
            SoundSource category,
            float volume,
            float pitch
    ) {
        long offset = (pos.getX() * 31L
                + pos.getY() * 7L
                + pos.getZ() * 17L) & 0x3FL;

        if ((level.getGameTime() + offset) % PERIOD != 0L) {
            return;
        }

        if (volume <= 0.0F || pitch <= 0.0F
                || !Float.isFinite(volume) || !Float.isFinite(pitch)) {
            return;
        }

        // Client-specific volume settings must be applied on the client.
        level.playSound(null, pos, sound.value(), category, volume, pitch);
    }

    public static void playPowerClick(ServerLevel level, BlockPos pos, boolean on) {
        SoundEvent sound = on ? POWER_ON.get() : POWER_OFF.get();
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}
