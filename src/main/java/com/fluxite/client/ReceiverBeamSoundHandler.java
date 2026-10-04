package com.fluxite.client;

import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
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
        // Use packet-driven state from SunBeamClientState for immediate sync, fall back to BE field
        boolean charging = SunBeamClientState.receiverBeams().containsKey(pos.immutable()) || receiver.charging;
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
