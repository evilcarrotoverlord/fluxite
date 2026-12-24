package com.fluxite.client;

import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

public final class RailgunFireEffectClientHandler {

    private RailgunFireEffectClientHandler() {}

    public static void handleChargeStart(BlockPos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        if (level.getBlockEntity(pos) instanceof RailgunBlockEntity railgun) {
            railgun.chargeEffectEndTime = level.getGameTime() + RailgunBlockEntity.CHARGE_TICKS;
        }
    }

    public static void handle(BlockPos pos) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;

        // Register the shot even if the railgun's block entity isn't loaded/visible so the
        // sky-pass beam (SunBeamRenderHandler) keeps rendering over the player's head.
        SunBeamClientState.registerRailgunShot(pos, level.getGameTime());

        if (level.getBlockEntity(pos) instanceof RailgunBlockEntity railgun) {
            railgun.chargeEffectEndTime = Long.MIN_VALUE;
            railgun.shotEffectTime = level.getGameTime();
            railgun.finHeat = Math.min(1.0F, railgun.finHeat + RailgunBlockEntity.FIN_HEAT_PER_SHOT);
            railgun.lastHeatDecayTick = level.getGameTime();
        }

        // The shot's loudness is scaled by how far the listener is from the railgun right now.
        // This is done here, on top of the engine's own positional attenuation, because the
        // MC sound engine keeps sound volume constant out to the event's attenuation distance
        // and only starts fading past it - without the explicit distance curve the shot reads
        // as an unnaturally even loudness no matter how close or far you stand. Beyond the
        // audible range we skip the call entirely (the effect timers above still run so the
        // beam shows as soon as the block comes back into view).
        Vec3 cameraPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dist = Math.sqrt(cameraPos.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
        float fade = (float) Mth.smoothstep(1.0 - dist / ModSounds.RAILGUN_SHOT_RANGE);
        float volume = 0.7F * Mth.clamp(fade, 0.0F, 1.0F);
        if (volume < 0.01F) return;

        Minecraft.getInstance().getSoundManager().play(new ShotSound(pos, volume));
    }

    /** Short, block-anchored shot: LINEAR attenuation so it clearly comes from the railgun
     *  and dies off with distance, never following the camera. The volume passed in already
     *  contains this frame's distance falloff (see {@link #handle}). */
    private static final class ShotSound extends AbstractSoundInstance {
        ShotSound(BlockPos pos, float volume) {
            super(ModSounds.RAILGUN_SHOT.get().getLocation(), SoundSource.BLOCKS, RandomSource.create());
            this.attenuation = Attenuation.LINEAR;
            this.x = pos.getX() + 0.5;
            this.y = pos.getY() + 0.5;
            this.z = pos.getZ() + 0.5;
            this.volume = volume;
            this.pitch = 1.0F;
        }
    }
}
