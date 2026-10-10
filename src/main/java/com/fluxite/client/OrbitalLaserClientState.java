package com.fluxite.client;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Client-only orbital-laser state: whether the key is currently arming a target, and the
 *  visual shots already in flight. Nothing here is authoritative - the shot is cosmetic for now,
 *  so it never leaves the client and a missed server round-trip can't desync it. */
public final class OrbitalLaserClientState {

    /** How long the key stays armed before giving up when no block was locked in (5s). */
    public static final long TARGET_TIMEOUT_TICKS = 100L;

    /** Total lifetime of one shot's visuals: spin-in, then the thick beam, then gone. */
    public static final long SHOT_LIFETIME_TICKS =
            (long) (OrbitalLaserRenderHandler.SPIN_TICKS + OrbitalLaserRenderHandler.BEAM_TICKS);

    public enum Phase { IDLE, TARGETING }

    /** One fired shot, kept alive for SHOT_LIFETIME_TICKS and then dropped. */
    public static final class Shot {
        public final BlockPos pos;
        public final long startTime;
        public final float maxWidth;
        public final int color;
        /** Randomises the spin phase so two shots on the same block don't animate in lockstep. */
        public final float phaseOffset;

        Shot(BlockPos pos, long startTime, float maxWidth, int color, float phaseOffset) {
            this.pos = pos.immutable();
            this.startTime = startTime;
            this.maxWidth = maxWidth;
            this.color = color;
            this.phaseOffset = phaseOffset;
        }
    }

    private static Phase phase = Phase.IDLE;
    /** The block currently being highlighted, refreshed every tick while targeting so the
     *  outline tracks the crosshair as the player moves. Null when not targeting. */
    private static BlockPos target = null;
    private static long armedTick = 0L;
    private static final List<Shot> shots = new ArrayList<>();

    private OrbitalLaserClientState() {}

    public static Phase phase() {
        return phase;
    }

    public static BlockPos target() {
        return target;
    }

    /** Arms the key on the given block and starts the 5s window. */
    public static void arm(BlockPos pos, long gameTime) {
        phase = Phase.TARGETING;
        target = pos;
        armedTick = gameTime;
    }

    /** Moves the highlighted block without restarting the timeout window. */
    public static void setTarget(BlockPos pos) {
        target = pos;
    }

    public static void disarm() {
        phase = Phase.IDLE;
        target = null;
    }

    /** Drops the arm window once it lapses. Called every client tick. */
    public static void expireIfStale(long gameTime) {
        if (phase == Phase.TARGETING && gameTime - armedTick >= TARGET_TIMEOUT_TICKS) {
            disarm();
        }
    }

    public static void addShot(BlockPos pos, long gameTime, float maxWidth, int color, float phaseOffset) {
        shots.add(new Shot(pos, gameTime, maxWidth, color, phaseOffset));
    }

    /** Drops finished shots. Called every client tick. */
    public static void pruneShots(long gameTime) {
        for (Iterator<Shot> it = shots.iterator(); it.hasNext(); ) {
            if (gameTime - it.next().startTime >= SHOT_LIFETIME_TICKS) it.remove();
        }
    }

    public static List<Shot> shots() {
        return shots;
    }

    /** Clears everything - used when leaving a world or opening a menu. */
    public static void reset() {
        disarm();
        shots.clear();
    }
}