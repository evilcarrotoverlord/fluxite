package com.fluxite.client;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Camera shake for the orbital laser.
 *
 * <p>There is no vanilla shake API on this mapping - {@code Entity} has no shake method and
 * NeoForge adds none - so this drives {@link ViewportEvent.ComputeCameraAngles} directly and
 * offsets the camera's own rotations by a decaying wobble. Roll is used as well as yaw and
 * pitch: a shake with no roll reads as the player swivelling rather than the ground moving.
 *
 * <p>Two kinds, deliberately different in shape. An <em>impact</em> is one sharp kick that decays
 * over about half a second, scaled by how close the player stood to the blast. A <em>beam</em> is
 * a faint continuous tremor while the shot is in the air, which is the sustained "this is still
 * happening" cue. Aiming is left alone - the shot is aimed before it fires and yanking the
 * crosshair around mid-flight is just annoying, not communicative.
 *
 * <p>The decay runs on {@link ClientTickEvent}, NOT inside the camera handler. The viewport event
 * can fire more than once per frame (once per viewport pass), so decaying there applied the falloff
 * several times as fast as intended and the whole kick was gone within a couple of frames.
 */
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT)
public final class OrbitalLaserShake {

    /** Beyond this the player cannot feel the shot at all, so nothing is applied. */
    private static final double MAX_DISTANCE = 48.0;

    /** Peak roll, in degrees, of an impact standing right on top of the blast. */
    private static final float IMPACT_ROLL = 9.0f;
    private static final float IMPACT_YAW = 4.0f;
    private static final float IMPACT_PITCH = 3.0f;
    /** Fraction of the kick left after one tick; ~0.5s to be imperceptible at 20tps. */
    private static final double IMPACT_DECAY_PER_TICK = 0.86;

    /** Tremor while the beam is up - felt as a constant low rumble rather than a jolt. */
    private static final float BEAM_ROLL = 0.45f;
    private static final float BEAM_YAW = 0.22f;
    private static final float BEAM_PITCH = 0.18f;

    private static double impact;
    private static double beam;
    private static boolean loggedCameraHook;

    private OrbitalLaserShake() {}

    /** One kick, scaled by how near {@code distanceSq} is to the blast centre. */
    public static void impact(double distanceSq) {
        if (distanceSq > MAX_DISTANCE * MAX_DISTANCE) return;
        double distance = Math.sqrt(distanceSq);
        double s = 1.0 - Math.min(1.0, distance / MAX_DISTANCE);
        // Squared falloff: standing on the crater floor really does hit, and it drops off fast
        // enough that someone two screens away is not made to ride it.
        impact = Math.max(impact, s * s);
        if (impact > 0.01) {
            LogUtils.getLogger().debug("[Fluxite] laser impact shake {} at {} blocks",
                    String.format("%.2f", impact), String.format("%.1f", distance));
        }
    }

    /** Sets the ongoing tremor for this frame. Call every tick with the beam's strength, or zero
     *  when no beam is live. */
    public static void setBeam(double strength) {
        beam = Math.max(0.0, strength);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        // Decay exactly once per tick, here, rather than once per viewport event.
        if (impact > 0.0) {
            impact *= IMPACT_DECAY_PER_TICK;
            if (impact < 0.001) impact = 0.0;
        }
    }

    @SubscribeEvent
    public static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (!loggedCameraHook) {
            loggedCameraHook = true;
            LogUtils.getLogger().info("[Fluxite] orbital laser camera-shake hook is live");
        }
        if (impact <= 0.001 && beam <= 0.001) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        double t = (mc.level.getGameTime() + mc.getTimer().getGameTimeDeltaPartialTick(false)) * 0.35;
        // Three incommensurate frequencies so the wobble never visibly loops.
        float roll = (float) (Math.sin(t) * 0.6 + Math.sin(t * 1.87) * 0.4);
        float yaw = (float) (Math.sin(t * 1.31 + 1.1) * 0.7 + Math.sin(t * 2.13) * 0.3);
        float pitch = (float) (Math.sin(t * 1.73 + 2.4) * 0.7 + Math.sin(t * 2.61) * 0.3);

        float rollAmt = (float) (IMPACT_ROLL * impact + BEAM_ROLL * beam);
        float yawAmt = (float) (IMPACT_YAW * impact + BEAM_YAW * beam);
        float pitchAmt = (float) (IMPACT_PITCH * impact + BEAM_PITCH * beam);

        event.setRoll(event.getRoll() + roll * rollAmt);
        event.setYaw(event.getYaw() + yaw * yawAmt);
        event.setPitch(Mth.clamp(event.getPitch() + pitch * pitchAmt, -90.0f, 90.0f));
    }

    /** Clears any in-flight wobble, so leaving the world does not leave the camera moving. */
    public static void reset() {
        impact = 0.0;
        beam = 0.0;
    }
}