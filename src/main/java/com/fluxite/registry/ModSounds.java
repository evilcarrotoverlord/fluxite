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

    // NOTE: an earlier pass declared the orbital laser's two loops here as fixed-range events
    // pointing at the vanilla basalt-delta and bee sound files, on the theory that a mod's
    // sounds.json could borrow another namespace's file. That produced total silence - the
    // definitions never resolved and the engine dropped playback without complaint. The loops
    // use the vanilla SoundEvents directly and get their range from playback volume instead.

    public static void register(IEventBus modBus) {
        SOUND_EVENTS.register(modBus);
    }

    private ModSounds() {}
}
