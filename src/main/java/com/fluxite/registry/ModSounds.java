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

// Fixed range: a variable-range event's audible radius scales with playback volume,
// which collapses to a tiny bubble at low volume.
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

    // The orbital laser's two loops are vanilla sounds, but the vanilla SoundEvents are
    // variable-range, so their audible radius scales with playback volume and they die out
    // within a few blocks of the beam. Re-declaring them under our own ids in sounds.json -
    // pointing at the vanilla sound files, so nothing is duplicated - lets them be fixed-range
    // events instead, the same trick RAILGUN_SHOT uses.

    /** Charge hum, running from the moment the shot is fired. */
    public static final float ORBITAL_CHARGE_RANGE = 96.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_CHARGE = SOUND_EVENTS.register(
            "orbital_charge",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_charge"), ORBITAL_CHARGE_RANGE)
    );

    /** The thick-beam loop. Wider again than the charge hum: this is the one the user could not
     *  hear from outside the beam at all, since it only plays for the thick-beam phase. */
    public static final float ORBITAL_BEAM_RANGE = 128.0F;

    public static final DeferredHolder<SoundEvent, SoundEvent> ORBITAL_BEAM = SOUND_EVENTS.register(
            "orbital_beam",
            () -> SoundEvent.createFixedRangeEvent(
                    ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "orbital_beam"), ORBITAL_BEAM_RANGE)
    );

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }

    private ModSounds() {}
}
