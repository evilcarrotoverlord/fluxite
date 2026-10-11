package com.fluxite.client;

import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** Manages the looping positional sun-beam hum for each charging receiver. The renderer
 *  calls {@link #tick} every frame; a rising edge in the charge flag starts the loop and
 *  a falling edge stops it. An in-flight sound for a removed or unloaded receiver is also
 *  cleaned up automatically via a client-tick sweep. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ReceiverBeamSoundHandler {

    private static final Map<BlockPos, SoundInstance> ACTIVE = new HashMap<>();

    private ReceiverBeamSoundHandler() {}

    /** Called once per rendered receiver per frame. Starts the hum loop when the receiver
     *  starts charging and stops it when charging ends. Uses SunBeamClientState (packet-driven)
     *  so the sound starts immediately when the beam packet arrives, not waiting for BE sync. */
    public static void tick(ReceiverBlockEntity receiver) {
        BlockPos pos = receiver.getBlockPos();
        // Use packet-driven state from SunBeamClientState for immediate sync, fall back to BE field.
        // Gated on the overworld for the same reason the visuals are: the packet state is keyed by
        // BlockPos with no dimension, so a receiver standing in the Nether would otherwise hum at
        // coordinates belonging to somebody else's overworld beam.
        var level = Minecraft.getInstance().level;
        boolean inOverworld = level != null && level.dimension() == Level.OVERWORLD;
        boolean charging = inOverworld
                && (SunBeamClientState.receiverBeams().containsKey(pos.immutable()) || receiver.charging);
        boolean playing = ACTIVE.containsKey(pos);

        if (charging && !playing) {
            BeamLoop sound = new BeamLoop(pos);
            Minecraft.getInstance().getSoundManager().play(sound);
            ACTIVE.put(pos, sound);
        } else if (!charging && playing) {
            SoundInstance sound = ACTIVE.remove(pos);
            if (sound != null) {
                Minecraft.getInstance().getSoundManager().stop(sound);
            }
        }
    }

    /** Catches any receivers that stopped charging while off-screen (renderer no longer
     *  calling {@link #tick} for them). */
    public static void cleanupOffScreen() {
        // Leaving the overworld must silence every beam, not just the ones whose receiver happens
        // to still be ticking. Otherwise a loop started in the overworld keeps playing after a
        // portal, because the receiver is off-screen and so cleanup would never get a chance to
        // re-evaluate it frame by frame.
        var currentLevel = Minecraft.getInstance().level;
        if (currentLevel == null || currentLevel.dimension() != Level.OVERWORLD) {
            Iterator<SoundInstance> stop = ACTIVE.values().iterator();
            while (stop.hasNext()) {
                Minecraft.getInstance().getSoundManager().stop(stop.next());
                stop.remove();
            }
            return;
        }

        Iterator<Map.Entry<BlockPos, SoundInstance>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, SoundInstance> entry = it.next();
            // Check both packet state and BE existence
            boolean stillCharging = SunBeamClientState.receiverBeams().containsKey(entry.getKey().immutable());
            boolean beExists = Minecraft.getInstance().level != null
                    && Minecraft.getInstance().level.getBlockEntity(entry.getKey()) != null;
            if (!stillCharging && !beExists) {
                Minecraft.getInstance().getSoundManager().stop(entry.getValue());
                it.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        cleanupOffScreen();
    }

    /** A positional, looping ambient hum that plays at the receiver block's centre. */
    private static class BeamLoop extends AbstractSoundInstance {

        BeamLoop(BlockPos pos) {
            super(ModSounds.RECEIVER_BEAM.get().getLocation(), SoundSource.BLOCKS,
                    RandomSource.create());
            this.looping = true;
            this.attenuation = Attenuation.LINEAR;
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
            this.volume = 1.0F;
        }
    }
}
