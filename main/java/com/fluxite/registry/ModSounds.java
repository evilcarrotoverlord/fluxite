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

    // The orbital laser's two loops. These carry their own ogg files (beam1/beam2), which is what
    // finally makes the range tunable: an earlier pass tried to point fixed-range events at the
    // vanilla basalt-delta and bee files and got total silence, because a mod's sounds.json cannot
    // borrow another namespace's sound file. Shipping our own samples sidesteps that entirely.
    //
    // Charge is the wind-up hum and is deliberately short-range; the strike is the impact and
    // carries much further, which is the opposite of how the vanilla loops behaved in practice.
    public static final float ORBITAL_LASER_CHARGE_RANGE = 24.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_LASER_CHARGE = SOUND_EVENTS.register(
            "orbital_laser_charge",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_charge"),
                    ORBITAL_LASER_CHARGE_RANGE)
    );

    public static final float ORBITAL_LASER_STRIKE_RANGE = 64.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_LASER_STRIKE = SOUND_EVENTS.register(
            "orbital_laser_strike",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_laser_strike"),
                    ORBITAL_LASER_STRIKE_RANGE)
    );

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }

    private ModSounds() {}
}
