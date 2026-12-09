package com.fluxite.client;

import net.minecraft.core.BlockPos;

import java.util.HashMap;
import java.util.Map;

/** Client-side registry of sun-struck effects that must keep rendering even when their source
 *  block entity ends up outside the camera frustum or in an unloaded chunk - a railgun shot
 *  flying overhead while the railgun sits behind the player, or a receiver's beam where the
 *  receiver is far away. Both are fed by packets (rain gun fire / receiver beam sync) and drawn
 *  every frame by SunBeamRenderHandler, independent of the client-side block entity. */
public final class SunBeamClientState {

    /** A railgun shot effect: when it was fired so the sky pass can animate grow/fade. */
    public static final class Shot {
        public final long startTime;
        public long lastParticleTick = Long.MIN_VALUE;

        Shot(long startTime) {
            this.startTime = startTime;
        }
    }

    /** A receiver that is mid-charging, sized by how much energy actually reached it from the
     *  owner's network last tick and timestamped so stale entries (e.g. a missed stop packet) can
     *  be pruned. Also carries the beam colour as the owner's Dyson-sphere colour (0xRRGGBB), set
     *  on the server from PlayerNetworkData. */
    public static final class ReceiverBeam {
        /** FE per tick actually pulled out of the network into this collector - drives beam width. */
        public final long throughputPerTick;
        public final long lastSeenTick;
        public final int color;

        ReceiverBeam(long throughputPerTick, long lastSeenTick, int color) {
            this.throughputPerTick = throughputPerTick;
            this.lastSeenTick = lastSeenTick;
            this.color = color;
        }
    }

    private static final Map<BlockPos, Shot> RAILGUN_SHOTS = new HashMap<>();
    private static final Map<BlockPos, ReceiverBeam> RECEIVER_BEAMS = new HashMap<>();

    private SunBeamClientState() {}

    public static void registerRailgunShot(BlockPos pos, long gameTime) {
        RAILGUN_SHOTS.put(pos.immutable(), new Shot(gameTime));
    }

    public static void setReceiverBeam(BlockPos pos, boolean charging, long throughputPerTick, int color, long gameTime) {
        if (charging) {
            RECEIVER_BEAMS.put(pos.immutable(), new ReceiverBeam(throughputPerTick, gameTime, color));
        } else {
            RECEIVER_BEAMS.remove(pos.immutable());
        }
    }

    public static Map<BlockPos, Shot> railgunShots() {
        return RAILGUN_SHOTS;
    }

    public static Map<BlockPos, ReceiverBeam> receiverBeams() {
        return RECEIVER_BEAMS;
    }

    /** Drops every recorded shot and beam.
     *
     *  <p>Both maps are keyed by {@link BlockPos} alone and carry no dimension, so an entry
     *  recorded while standing in the overworld is indistinguishable from one recorded in whatever
     *  dimension the player is in now. Walking through a portal would otherwise leave the beam
     *  rendering at the same coordinates in the Nether, where the receiver it belongs to does not
     *  even exist. Cleared on entering any non-overworld dimension so the state cannot outlive it. */
    public static void clear() {
        if (RAILGUN_SHOTS.isEmpty() && RECEIVER_BEAMS.isEmpty()) return;
        RAILGUN_SHOTS.clear();
        RECEIVER_BEAMS.clear();
    }
}