package com.fluxite.client;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Client-only orbital-laser state: whether the key is currently arming a target, and the
 *  visual shots already in flight. Nothing here is authoritative - the server decides whether a
 *  shot happens at all and says so if not (see OrbitalLaserFailPayload). */
public final class OrbitalLaserClientState {

    /** How long the key stays armed before giving up when no block was locked in (5s). */
    public static final long TARGET_TIMEOUT_TICKS = 100L;

    public enum Phase { IDLE, TARGETING }

    /** One fired shot, kept alive for its own lifetime and then dropped. The length varies per
     *  shot because the full-width hold scales with the module's power upgrades. */
    public static final class Shot {
        public final BlockPos pos;
        public final long startTime;
        public final float maxWidth;
        /** Ticks the beam sits at full width before shrinking away. */
        public final int holdTicks;
        public final int color;
        /** Randomises the spin phase so two shots on the same block don't animate in lockstep. */
        public final float phaseOffset;
        /** Set once the shot's initial impact burst has fired, so it happens exactly once when the
         *  thick beam replaces the spin-in rather than on every tick afterwards. */
        public boolean exploded;

        Shot(BlockPos pos, long startTime, float maxWidth, int holdTicks, int color, float phaseOffset) {
            this.pos = pos.immutable();
            this.startTime = startTime;
            this.maxWidth = maxWidth;
            this.holdTicks = holdTicks;
            this.color = color;
            this.phaseOffset = phaseOffset;
        }

        /** Spin-in, grow, hold, then shrink away - the whole visual life of this shot. */
        public int lifetimeTicks() {
            return (int) (OrbitalLaserRenderHandler.SPIN_TICKS
                    + (OrbitalLaserRenderHandler.GROW_TICKS + holdTicks + OrbitalLaserRenderHandler.SHRINK_TICKS));
        }
    }

    private static Phase phase = Phase.IDLE;
    /** Which core ability slot the armed shot belongs to, so the fire can read that module's own
     *  settings. -1 when idle. */
    private static int activeSlot = -1;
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

    /** The core ability slot the current shot is being aimed from, or -1. */
    public static int activeSlot() {
        return activeSlot;
    }

    /** Arms the key on the given block and starts the 5s window. */
    public static void arm(BlockPos pos, long gameTime, int slotIndex) {
        phase = Phase.TARGETING;
        target = pos;
        activeSlot = slotIndex;
        armedTick = gameTime;
    }

    /** Moves the highlighted block without restarting the timeout window. */
    public static void setTarget(BlockPos pos) {
        target = pos;
    }

    public static void disarm() {
        phase = Phase.IDLE;
        target = null;
        activeSlot = -1;
    }

    /** Drops the arm window once it lapses. Called every client tick. */
    public static void expireIfStale(long gameTime) {
        if (phase == Phase.TARGETING && gameTime - armedTick >= TARGET_TIMEOUT_TICKS) {
            disarm();
        }
    }

    public static void addShot(BlockPos pos, long gameTime, float maxWidth, int holdTicks, int color,
                               float phaseOffset) {
        shots.add(new Shot(pos, gameTime, maxWidth, holdTicks, color, phaseOffset));
    }

    /** Drops finished shots. Called every client tick. */
    public static void pruneShots(long gameTime) {
        for (Iterator<Shot> it = shots.iterator(); it.hasNext(); ) {
            Shot shot = it.next();
            if (gameTime - shot.startTime >= shot.lifetimeTicks()) it.remove();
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