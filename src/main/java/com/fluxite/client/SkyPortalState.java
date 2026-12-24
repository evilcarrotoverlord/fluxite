package com.fluxite.client;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Client-side state for a sky portal conjured by an {@code AdvancedDysonModuleItem} shot.
 *
 *  <p>When the firer has no usable sun - wrong dimension, night, or simply no sun in the sky - the
 *  module pays the surcharge and tears a hole in the sky instead. This tracks where that hole is,
 *  how far through forming or collapsing it is, and therefore when the beam that falls out of it is
 *  live. The shot itself is still an ordinary {@link OrbitalLaserClientState.Shot}; all this adds
 *  is the origin it comes from and the delay before it starts.
 *
 *  <p>Everything is driven off {@code Level.getGameTime()}, matching the shot state, so a portal and
 *  its beam stay in lockstep without any extra ticking - each portal just computes its own progress
 *  from the current time when it is drawn. */
public final class SkyPortalState {

    /** Ticks the portal takes to form before the beam starts - about one second, as specced. */
    public static final int OPEN_TICKS = com.fluxite.ability.OrbitalLaserAbility.PORTAL_OPEN_TICKS;
    /** Ticks it takes to collapse once the shot is over. */
    public static final int CLOSE_TICKS = 20;
    /** Radius of the portal disc in blocks. */
    public static final float RADIUS = 2.5F;
    /** How far above the world's build ceiling the portal floats. */
    public static final int SKY_OFFSET = 10;

    /** One open (or opening, or closing) portal. */
    public static final class SkyPortal {
        /** Where the beam starts - high above the target, flat, looking straight down. */
        public final BlockPos anchor;
        /** What the beam lands on. */
        public final BlockPos target;
        /** The firer's network colour, same as the beam. */
        public final int color;
        /** The dimension this portal was opened in.
         *
         *  <p>Positions here are bare {@link BlockPos}s with no dimension attached, so without this
         *  a portal still standing when its owner walks through a portal would keep drawing at the
         *  same coordinates in the dimension they arrived in - a rift hanging over their own base
         *  that was conjured a dimension away. */
        public final ResourceKey<Level> dimension;
        /** Game time the portal began forming. */
        public final long openStart;
        /** Game time the beam stopped; the collapse runs from here. */
        public final long closeStart;

        SkyPortal(BlockPos target, int color, ResourceKey<Level> dimension,
                  long openStart, long closeStart, int ignoredBuildHeight) {
            this.target = target.immutable();
            this.color = color;
            this.dimension = dimension;
            this.openStart = openStart;
            this.closeStart = closeStart;
            this.anchor = anchorFor(target, ignoredBuildHeight);
        }

        /** 0 at the moment it starts forming, 1 once fully open. */
        public float openProgress(long gameTime) {
            return ease(clamp01((gameTime - openStart) / (float) OPEN_TICKS));
        }

        /** 1 while still open, 0 once fully collapsed. Negative gameTime slack means "not yet". */
        public float closeProgress(long gameTime) {
            if (gameTime <= closeStart) return 1.0F;
            return ease(1.0F - clamp01((gameTime - closeStart) / (float) CLOSE_TICKS));
        }

        /** How open the portal looks right now: forms, holds, collapses. This is what the renderer
         *  scales and fades by, so a half-formed portal is visibly half-formed rather than either
         *  fully there or absent. */
        public float scale(long gameTime) {
            return Math.min(openProgress(gameTime), closeProgress(gameTime));
        }

        /** Whether the beam descending out of this portal should be drawn at this moment. It starts
         *  only once the portal has finished forming, and stops when the shot does. */
        public boolean beamActive(long gameTime) {
            return gameTime >= openStart + OPEN_TICKS && gameTime < closeStart;
        }

        /** Whether the portal is still worth drawing at all. */
        public boolean alive(long gameTime) {
            return gameTime < closeStart + CLOSE_TICKS;
        }

        /** Smoothstep, so the portal eases in and out instead of popping. */
        private static float ease(float t) {
            return t * t * (3.0F - 2.0F * t);
        }

        private static float clamp01(float v) {
            return v < 0.0F ? 0.0F : (v > 1.0F ? 1.0F : v);
        }
    }

    private static final List<SkyPortal> portals = new ArrayList<>();

    private SkyPortalState() {}

    /** Where a portal for {@code target} sits: {@link
     *  com.fluxite.ability.OrbitalLaserAbility#PORTAL_SKY_OFFSET} blocks above the world's build
     *  ceiling, straight above the target.
     *
     *  <p>Single source of truth for the position. The beam renderer needs the same anchor to aim
     *  the falling beam, and two definitions of "where the portal is" would eventually disagree and
     *  leave the beam pointing at empty sky. */
    public static BlockPos anchorFor(BlockPos target, int maxBuildHeight) {
        return new BlockPos(target.getX(),
                maxBuildHeight + com.fluxite.ability.OrbitalLaserAbility.PORTAL_SKY_OFFSET,
                target.getZ());
    }

    /** Opens a portal over {@code target}. {@code closeStart} is when the shot ends, after which
     *  it collapses over {@link #CLOSE_TICKS}. */
    public static SkyPortal open(BlockPos target, int color, long gameTime, long closeStart, Level level) {
        SkyPortal portal = new SkyPortal(target, color,
                level == null ? Level.OVERWORLD : level.dimension(),
                gameTime, closeStart,
                level == null ? 320 : level.getMaxBuildHeight());
        portals.add(portal);
        return portal;
    }

    /** Drops anything whose open/close animation has run out, and anything left over from another
     *  dimension. Called every client tick, so walking through a portal mid-shot clears the old
     *  dimension's state instead of leaving it to draw there. */
    public static void prune(long gameTime, ResourceKey<Level> dimension) {
        Iterator<SkyPortal> it = portals.iterator();
        while (it.hasNext()) {
            SkyPortal portal = it.next();
            if (!portal.alive(gameTime) || !portal.dimension.equals(dimension)) {
                it.remove();
            }
        }
    }

    public static List<SkyPortal> portals() {
        return portals;
    }

    public static void clear() {
        portals.clear();
    }
}
