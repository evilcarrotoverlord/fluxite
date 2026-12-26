package com.fluxite.registry;

import com.fluxite.FluxiteMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUND_EVENTS =
            DeferredRegister.create(Registries.SOUND_EVENT, FluxiteMod.MODID);

// Fixed range is the only way to control how far a sound carries. SoundEvent.getRange
// returns the event's own range and ignores playback volume entirely, so a variable-range
// event is stuck at 16 blocks no matter how loud it is played.
public static final float RAILGUN_SHOT_RANGE = 32.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> RAILGUN_SHOT = SOUND_EVENTS.register(
            "railgun_shot",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "railgun_shot"), RAILGUN_SHOT_RANGE)
    );

// The sun-beam spans the whole collector tower, so its hum still carries further than
// the railgun shot. Fixed range keeps the audible radius stable at any volume (see the
// railgun note above).
public static final float RECEIVER_BEAM_RANGE = 48.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> RECEIVER_BEAM = SOUND_EVENTS.register(
            "receiver_beam",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "receiver_beam"), RECEIVER_BEAM_RANGE)
    );

    // The orbital laser's three-part audio set: a one-shot start, a seamless loop held for as long
    // as the beam lives, and a one-shot end when it dies. Each event points at its own ogg (see
    // sounds.json), because a mod's sounds.json cannot borrow another namespace's sound file.
    // The start sample is 53 ticks long, which is what schedules the loop in
    // OrbitalLaserSoundHandler.
    public static final float ORBITAL_LASER_START_RANGE = 32.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_LASER_START = SOUND_EVENTS.register(
            "orbital_laser_start",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_start"),
                    ORBITAL_LASER_START_RANGE)
    );

    public static final float ORBITAL_LASER_LOOP_RANGE = 64.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_LASER_LOOP = SOUND_EVENTS.register(
            "orbital_laser_loop",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_loop"),
                    ORBITAL_LASER_LOOP_RANGE)
    );

    public static final float ORBITAL_LASER_END_RANGE = 64.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_LASER_END = SOUND_EVENTS.register(
            "orbital_laser_end",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_end"),
                    ORBITAL_LASER_END_RANGE)
    );

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }

    private ModSounds() {}

    /** Streamed looping track for the construct fight; see ConstructBossMusic. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSTRUCT_MUSIC = SOUND_EVENTS.register(
            "construct_music",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "construct_music")));

    /** Glitched copy of the construct track, same length, for the second phase. */
    public static final DeferredHolder<SoundEvent, SoundEvent> CONSTRUCT_MUSIC_FERAL = SOUND_EVENTS.register(
            "construct_music_feral",
            () -> SoundEvent.createVariableRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "construct_music_feral")));
}
