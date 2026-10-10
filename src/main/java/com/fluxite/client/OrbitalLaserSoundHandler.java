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

import java.util.List;

/** Looping audio for the orbital laser, both loops plain vanilla sounds:
 *  <ul>
 *   <li>{@code ambient.basalt_deltas.loop} runs from the moment the shot is actually fired until
 *       it is completely over. Deliberately NOT started by arming the target - the silence while
 *       aiming is what makes the confirm press feel like it did something. Kept deliberately
 *       quiet and low-pitched so it sits under the strike rather than competing with it.</li>
 *   <li>{@code entity.bee.loop} starts when the thick beam takes over from the three spin-in
 *       beams and runs until the beam disappears. This is the loud, present one - it is the
 *       impact, so it should be the sound that carries.</li>
 *  </ul>
 *
 *  <p><b>Both loops are clamped by the engine, which is what actually decides the mix.</b>
 *  {@code SoundEngine.calculateVolume} clamps to {@code [0, 1]} and
 *  {@code SoundEngine.calculatePitch} clamps to {@code [0.5, 2.0]}, so any volume above 1 or any
 *  pitch below 0.5 is silently discarded - passing 4.0 volume or 0.4 pitch does nothing at all.
 *  The usable volume window is therefore 0..1 (below 1 genuinely ducks a loop) and the usable
 *  pitch window is 0.5..2.0.
 *
 *  <p>Both are positional at the block being acted on, so they move with the target rather than
 *  sticking to the player. A loop that needs to relocate (a different shot became the newest, or
 *  it ended) is stopped and restarted at the new position rather than teleported, since a sound
 *  instance's x/y/z are fixed at construction. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserSoundHandler {

    private OrbitalLaserSoundHandler() {}

    /** The spin-in and strike hum. */
    private static SoundInstance charge;
    private static BlockPos chargePos;
    /** The thick beam alone. */
    private static SoundInstance strike;
    private static BlockPos strikePos;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            stopAll();
            return;
        }
        long gameTime = minecraft.level.getGameTime();

        setCharge(chargePosition());
        setStrike(strikePosition(gameTime));
    }

    /** Where the charge loop belongs: the block of the newest shot still on screen. Armed
     *  targeting alone never counts - the loop starts on the fire. */
    private static BlockPos chargePosition() {
        List<OrbitalLaserClientState.Shot> shots = OrbitalLaserClientState.shots();
        return shots.isEmpty() ? null : shots.get(shots.size() - 1).pos;
    }

    /** Where the strike loop belongs: the newest shot that has actually reached phase two. */
    private static BlockPos strikePosition(long gameTime) {
        List<OrbitalLaserClientState.Shot> shots = OrbitalLaserClientState.shots();
        for (int i = shots.size() - 1; i >= 0; i--) {
            OrbitalLaserClientState.Shot shot = shots.get(i);
            if (gameTime - shot.startTime >= OrbitalLaserRenderHandler.SPIN_TICKS) {
                return shot.pos;
            }
        }
        return null;
    }

    private static void setCharge(BlockPos pos) {
        if (pos == null) {
            stopCharge();
            return;
        }
        // Restart on a move: the instance holds a fixed position and cannot be dragged.
        if (charge != null && pos.equals(chargePos)) return;
stopCharge();
// These used to be the vanilla basalt-delta and bee loops. Both are variable-range
        // events, and SoundEvent.getRange returns a fixed 16.0 for them while ignoring volume
        // entirely, so both died past 16 blocks from the target no matter how they were played -
        // and because the engine clamps playback volume to [0,1] and pitch to [0.5,2.0], the
        // old 4.0/4.5 volumes were worth nothing and the bee's 0.4 pitch was silently raised to
        // the 0.5 floor. They now use our own beam samples via ModSounds, where the range is a
        // real fixed value rather than a 16-block ceiling.
        charge = new Loop(ModSounds.ORBITAL_LASER_CHARGE.get().getLocation(), pos, 1.0F, 1.0F);
        chargePos = pos;
        Minecraft.getInstance().getSoundManager().play(charge);
    }

    private static void setStrike(BlockPos pos) {
        if (pos == null) {
            stopStrike();
            return;
        }
        if (strike != null && pos.equals(strikePos)) return;
        stopStrike();
        // The impact. Carries 64 blocks against the charge's 24, so the moment the thick beam
        // lands is the loud, far-reaching one - the reverse of how the vanilla loops behaved.
        strike = new Loop(ModSounds.ORBITAL_LASER_STRIKE.get().getLocation(), pos, 1.0F, 1.0F);
        strikePos = pos;
        Minecraft.getInstance().getSoundManager().play(strike);
    }

    private static void stopCharge() {
        if (charge != null) Minecraft.getInstance().getSoundManager().stop(charge);
        charge = null;
        chargePos = null;
    }

    private static void stopStrike() {
        if (strike != null) Minecraft.getInstance().getSoundManager().stop(strike);
        strike = null;
        strikePos = null;
    }

    private static void stopAll() {
        stopCharge();
        stopStrike();
    }

/** A positional looping sound pinned to a block's centre. */
    private static final class Loop extends AbstractSoundInstance {

        Loop(ResourceLocation event, BlockPos pos, float volume, float pitch) {
            super(event, SoundSource.BLOCKS, RandomSource.create());
            this.looping = true;
            this.attenuation = Attenuation.LINEAR;
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
            this.volume = volume;
            this.pitch = pitch;
        }
    }
}