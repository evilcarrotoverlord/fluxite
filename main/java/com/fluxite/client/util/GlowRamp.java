package com.fluxite.client.util;

/** Shared frame-rate-independent ramp for client-side block glows. Given the current
 *  game time (ticks + partialTick), the previous value with its timestamp, and whether
 *  the block is active, the value steps toward 1 (active) or back toward 0 (idle) at the
 *  given rate per second. Used by the railgun fins, the capacitor fins while the receiver
 *  beam is charging, and the transformer radiator while it exports power. */
public final class GlowRamp {

    /** Ramp rate both the railgun fins, capacitor fins and transformer radiator use
     *  (2% per second in either direction). */
    public static final float RATE_PER_SECOND = 0.02f;

    private GlowRamp() {}

    public static float update(float now, boolean active, float rate,
                               float value, float lastTime) {
        // now/lastTime are in game TICKS; the rate is per SECOND, so divide dt by 20.
        float dt = (Float.isNaN(lastTime) ? 0f : Math.max(0f, now - lastTime)) / 20.0f;
        if (active) {
            return Math.min(1f, value + rate * dt);
        }
        return Math.max(0f, value - rate * dt);
    }
}