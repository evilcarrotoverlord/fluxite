package com.fluxite.client;

import com.fluxite.entity.FluxiteConstructEntity;
import com.fluxite.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.Comparator;

/** "Blood Ascendant" by DavidJBarrios, looped from a landed construct, audible within 64 blocks. */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class ConstructBossMusic {
    private static final double RANGE = 64.0;          // silent from here on
    private static final double FULL_RANGE = 24.0;     // full volume up to here
    private static final double KEEP_RANGE = 80.0;     // keeps playing silently, so the edge doesn't restart it
    private static final float VOLUME = 1.0F;
    private static final int FADE_TICKS = 40;

    private static final int GLITCH_TICKS = 20;

    // Both versions play in lockstep; phase two crossfades between them so the song never restarts.
    private static Track track;
    private static Track feralTrack;
    private static int retryDelay;

    private ConstructBossMusic() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            track = null;
            feralTrack = null;
            return;
        }
        if (mc.isPaused()) return;
        if (retryDelay > 0) retryDelay--;

        // The meteor flag clears on impact, which is what starts the music.
        var player = mc.player;
        FluxiteConstructEntity boss = mc.level.getEntitiesOfClass(FluxiteConstructEntity.class,
                        player.getBoundingBox().inflate(KEEP_RANGE), e -> e.isAlive() && !e.isMeteor())
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        double distance = boss == null ? Double.MAX_VALUE : boss.distanceTo(player);
        boolean fighting = distance <= KEEP_RANGE;
        boolean feral = fighting && boss.isFeral();

        // If either copy drops out, restart both so they stay in sync.
        if (track != null && (track.isStopped() || feralTrack.isStopped() || (retryDelay == 0
                && (!mc.getSoundManager().isActive(track) || !mc.getSoundManager().isActive(feralTrack))))) {
            mc.getSoundManager().stop(track);
            mc.getSoundManager().stop(feralTrack);
            track = null;
            feralTrack = null;
        }
        if (fighting && track == null && retryDelay == 0) {
            track = new Track(ModSounds.CONSTRUCT_MUSIC.get(), false, boss);
            feralTrack = new Track(ModSounds.CONSTRUCT_MUSIC_FERAL.get(), true, boss);
            retryDelay = 40;
            mc.getSoundManager().play(track);
            mc.getSoundManager().play(feralTrack);
        }
        if (track != null) {
            track.update(fighting ? boss : null, feral, distance);
            feralTrack.update(fighting ? boss : null, feral, distance);
            if (distance < RANGE) mc.getMusicManager().stopPlaying(); // no vanilla music over the top
        }
    }

    private static final class Track extends AbstractTickableSoundInstance {
        private final boolean glitched;
        private boolean wanted = true;
        private boolean feral;
        private float mix;          // 1 when this copy is the one to hear
        private float fade = 1.0F;  // end-of-fight fade
        private float proximity;    // distance falloff, 0 to 1

        private Track(SoundEvent sound, boolean glitched, FluxiteConstructEntity boss) {
            // RECORDS is the Jukebox/Note Blocks slider, so a low Music slider doesn't bury it.
            super(sound, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.glitched = glitched;
            this.feral = boss.isFeral();
            this.mix = glitched == feral ? 1.0F : 0.0F;
            this.looping = true;
            this.delay = 0;
            this.relative = false;
            // Positioned in the world for direction; the falloff is worked out in update().
            this.attenuation = Attenuation.NONE;
            this.volume = 0.0F;
            moveTo(boss);
        }

        private void moveTo(FluxiteConstructEntity boss) {
            this.x = boss.getX();
            this.y = boss.getEyeY();
            this.z = boss.getZ();
        }

        private void update(FluxiteConstructEntity boss, boolean secondPhase, double distance) {
            wanted = boss != null;
            if (boss == null) return; // keep the last position and phase while fading out
            moveTo(boss);
            feral = secondPhase;
            proximity = (float) Mth.clamp((RANGE - distance) / (RANGE - FULL_RANGE), 0.0, 1.0);
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            mix = Mth.clamp(mix + (glitched == feral ? 1.0F : -1.0F) / GLITCH_TICKS, 0.0F, 1.0F);
            // Full volume at once, a short fade out when the fight ends.
            fade = wanted ? 1.0F : fade - 1.0F / FADE_TICKS;
            volume = VOLUME * proximity * mix * Math.max(fade, 0.0F);
            if (fade <= 0.0F) stop();
        }
    }
}
