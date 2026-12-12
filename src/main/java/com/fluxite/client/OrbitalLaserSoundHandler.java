package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Start/loop/end audio for the orbital laser. Each fired shot gets its own set:
 *  <ul>
 *   <li>{@code orbital_laser_start} plays once when the beam's lifetime begins (portal shots wait
 *       for the portal to finish opening).</li>
 *   <li>{@code orbital_laser_loop} takes over when the 2.65 s start sample runs out and keeps
 *       looping until the shot is gone. The hand-off is a tick count because a sound instance
 *       cannot tell us when a non-looping sample finishes.</li>
 *   <li>{@code orbital_laser_end} plays once at the position the beam died. A shot that is dropped
 *       because the client changed dimension is stopped silently instead.</li>
 *  </ul>
 *
 *  <p>The shipped loop sample is pre-crossfaded (60 ms of its tail folded into its head), so it
 *  repeats without a click. The start sample's leading silence is trimmed and it fades out over
 *  its last 25 ms so the hand-off does not snap the speaker.
 *
 *  <p>Volumes are clamped by the engine, which is what actually decides the mix.
 *  {@code SoundEngine.calculateVolume} clamps to {@code [0, 1]} and
 *  {@code SoundEngine.calculatePitch} clamps to {@code [0.5, 2.0]}, so any volume above 1 or any
 *  pitch below 0.5 is silently discarded. All three are positional at the shot's target, so they
 *  move with the beam rather than sticking to the player. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserSoundHandler {

    /** Length of orbital_laser_start.ogg after its leading silence is trimmed: 2.65 s = 53 ticks. */
    private static final long START_TICKS = 53L;

    /** One audio set per live shot, so two beams do not steal each other's sound. */
    private static final Map<OrbitalLaserClientState.Shot, BeamAudio> ACTIVE = new IdentityHashMap<>();

    private OrbitalLaserSoundHandler() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            stopAll();
            return;
        }
        long gameTime = minecraft.level.getGameTime();
        List<OrbitalLaserClientState.Shot> shots = OrbitalLaserClientState.shots();

        // A shot that vanished has finished its lifetime (or belongs to another dimension, in
        // which case the tail would play in the wrong world and is skipped).
        for (Iterator<Map.Entry<OrbitalLaserClientState.Shot, BeamAudio>> it = ACTIVE.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<OrbitalLaserClientState.Shot, BeamAudio> entry = it.next();
            if (shots.contains(entry.getKey())) continue;
            OrbitalLaserClientState.Shot shot = entry.getKey();
            stop(entry.getValue());
            it.remove();
            if (shot.dimension.equals(minecraft.level.dimension())) {
                play(ModSounds.ORBITAL_LASER_END.get().getLocation(), shot.pos, false);
            }
        }

        for (OrbitalLaserClientState.Shot shot : shots) {
            long elapsed = gameTime - shot.startTime;
            if (elapsed < 0) continue; // portal shot still waiting on the portal
            BeamAudio audio = ACTIVE.computeIfAbsent(shot, s -> new BeamAudio());
            if (audio.start == null && audio.loop == null) {
                audio.start = play(ModSounds.ORBITAL_LASER_START.get().getLocation(), shot.pos, false);
            }
            if (audio.loop == null && elapsed >= START_TICKS) {
                stop(audio.start);
                audio.start = null;
                audio.loop = play(ModSounds.ORBITAL_LASER_LOOP.get().getLocation(), shot.pos, true);
            }
        }
    }

    private static SoundInstance play(ResourceLocation event, BlockPos pos, boolean looping) {
        PinnedSound sound = new PinnedSound(event, pos, looping);
        Minecraft.getInstance().getSoundManager().play(sound);
        return sound;
    }

    private static void stop(SoundInstance sound) {
        if (sound != null) Minecraft.getInstance().getSoundManager().stop(sound);
    }

    private static void stop(BeamAudio audio) {
        stop(audio.start);
        stop(audio.loop);
        audio.start = null;
        audio.loop = null;
    }

    private static void stopAll() {
        for (BeamAudio audio : ACTIVE.values()) stop(audio);
        ACTIVE.clear();
    }

    private static final class BeamAudio {
        SoundInstance start;
        SoundInstance loop;
    }

    /** A positional sound pinned to a block's centre. */
    private static final class PinnedSound extends AbstractSoundInstance {

        PinnedSound(ResourceLocation event, BlockPos pos, boolean looping) {
            super(event, SoundSource.BLOCKS, RandomSource.create());
            this.looping = looping;
            this.attenuation = Attenuation.LINEAR;
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
            this.volume = 1.0F;
            this.pitch = 1.0F;
        }
    }
}
