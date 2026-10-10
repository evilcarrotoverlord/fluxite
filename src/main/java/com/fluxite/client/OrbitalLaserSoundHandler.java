package com.fluxite.client;

import com.fluxite.FluxiteMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import java.util.List;

/** Looping audio for the orbital laser, both loops plain vanilla sounds:
 *  <ul>
 *   <li>{@code ambient.basalt_deltas.loop} at volume 2.0 / pitch 2.0 runs from the moment the
 *       shot is actually fired until it is completely over. Deliberately NOT started by arming
 *       the target - the silence while aiming is what makes the confirm press feel like it did
 *       something.</li>
 *   <li>{@code entity.bee.loop} at volume 2.0 / pitch 0.5 starts when the thick beam takes over
 *       from the three spin-in beams and runs until the beam disappears.</li>
 *  </ul>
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
        // AMBIENT_BASALT_DELTAS_LOOP is a Holder.Reference in 1.21.1, so it needs unwrapping;
        // BEE_LOOP is a plain SoundEvent.
// Back on the vanilla events. An attempt to re-declare these under our own ids in sounds.json
        // (referencing the vanilla sound files) so they could be fixed-range produced TOTAL
        // SILENCE - neither loop played at all. Referencing another namespace's sound file from
        // a mod's sounds.json does not resolve the way the mod's own files do, so the definition
        // never resolved and the engine dropped the playback silently.
        //
        // These are variable-range events, whose audible radius is roughly volume x 16 blocks, so
        // the volume IS the range control. Targets: charge carries ~64 blocks, the thick beam's
        // loop ~72.
        charge = new Loop(SoundEvents.AMBIENT_BASALT_DELTAS_LOOP.value(), pos, 4.0F, 2.0F);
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
        strike = new Loop(SoundEvents.BEE_LOOP, pos, 4.5F, 0.4F);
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

        Loop(SoundEvent event, BlockPos pos, float volume, float pitch) {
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