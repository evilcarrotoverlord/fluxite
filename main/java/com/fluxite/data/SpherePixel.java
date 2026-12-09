package com.fluxite.data;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

public class SpherePixel {
    public UUID owner;
    public int sailCount;
    /** Dysonframes shipped into this pixel once its sails reach 100%. The dyson texture only
     *  appears once this reaches the frames-per-pixel config; partial fills boost the pixel's
     *  power output/storage proportionally (see DysonSphereSavedData#effectiveSails). */
    public int frameCount;
    /** Laser modules fired into this pixel by a laser-mode railgun. LASERS_PER_PIXEL completes it, and
     *  only a completed one contributes to the owner's max laser energy pool (see
     *  DysonSphereSavedData#laserPoolFor) or lets their Control Module fire at all. */
    public static final int LASERS_PER_PIXEL = 32;

    /** How far through its quota this pixel is, 0..LASERS_PER_PIXEL - shown in the GUI so a half-built one
     *  doesn't look like a broken one. */
    public int laserCount;

    /** FE sitting in THIS pixel's lens focus, charged up out of the owner's orbital network.
     *
     *  <p>The focus is deliberately its own little network rather than a slice of the main one.
     *  The module draws from here and nothing else, so the cost of a shot has to be paid for in
     *  advance - the beam can no longer be fired off whatever happens to be in the network at that
     *  instant, which is what let it go out and immediately shoot again. */
    public long focusStored;

    /** Sticky record that this pixel has been a finished dyson frame. Set the moment it earns
     *  it, and never cleared - see {@link #isComplete}. */
    public boolean dysonComplete;

/** How much one completed focus can hold. Scales with how many the owner has built. */
    public static final long FOCUS_CAPACITY = 400_000_000_000L;

    /** How fast one focus fills, per tick, drawing on the owner's orbital network. Also scales
     *  with the number of focuses: two arrays charge at double the rate and hold double the total,
     *  so building more is a straight multiplier on rate and capacity together. */
    public static final long FOCUS_CHARGE_PER_TICK = 400_000_000L;

    public SpherePixel() {
        this.owner = null;
        this.sailCount = 0;
        this.frameCount = 0;
        this.laserCount = 0;
        this.focusStored = 0;
    }

    /** True only when every module is in place.
     *
     *  <p>This is the gate for everything downstream - counting toward the owner's max laser
     *  energy pool, and letting their Control Module fire at all. A pixel one short is deliberately
     *  worth nothing: a partly assembled laser is not a working one, and letting partials
     *  contribute would mean a half-built pixel silently inflates the capacity readout. */
    public boolean isLaserComplete() {
        return laserCount >= LASERS_PER_PIXEL;
    }

/** True when this pixel is a fully-built dyson frame, OR was one at some point.
 *
 *  <p>The flag is what makes completion STICKY. Completion used to be re-derived from the live
 *  config every time it was asked, so a pixel built when a frame needed 40 modules stopped being
 *  complete the moment the requirement was changed - it silently dropped back to drawing as
 *  sails and stopped counting towards the network, with nothing in the save to explain it. Once
 *  earned, a frame stays a frame.
 *
 *  <p>The live test is still OR-ed in, so a pixel that genuinely meets the CURRENT requirement is
 *  complete with no flag set at all - the flag only ever has to catch the ones whose requirement
 *  has since moved. */
    public boolean isComplete(int sailsPerPixel, int framesPerPixel) {
        if (dysonComplete) return true;
        return sailCount >= sailsPerPixel && frameCount >= Math.max(1, framesPerPixel);
    }

    /** Re-decides completion after an EXPLICIT edit to this pixel's sail or frame counts.
     *
     *  <p>This sets OR clears, unlike {@link #markDysonComplete} which only ever sets. That
     *  asymmetry matters: a pixel whose frames were removed - by the clear command, by being
     *  emptied as the source of a structure move, or by a frame count written back to zero - would
     *  otherwise keep its flag forever and go on reporting itself as a finished frame with no
     *  frame on it at all.
     *
     *  <p>Only edits call this. A config change never does, which is what lets an already-finished
     *  structure survive the requirement moving underneath it. */
    public void refreshDysonComplete(int sailsPerPixel, int framesPerPixel) {
        dysonComplete = sailCount >= sailsPerPixel && frameCount >= Math.max(1, framesPerPixel);
    }

    /** Marks this pixel as a finished frame, so later config changes cannot un-complete it.
     *  Only ever sets - see {@link #refreshDysonComplete}. */
    public void markDysonComplete(int sailsPerPixel, int framesPerPixel) {
        if (sailCount >= sailsPerPixel && frameCount >= Math.max(1, framesPerPixel)) {
            dysonComplete = true;
        }
    }

    /** How many of this pixel's same-face neighbours are fully-built dyson frames owned by the
     *  same player (0..4). Each connection adds a +10% generation bonus (max +40%), applied in
     *  DysonSphereSavedData#effectiveSails and shown in the railgun GUI's tooltip. */
    public static int connectionCount(SpherePixel[] face, int gridSize, int index, UUID owner,
                                      int sailsPerPixel, int framesPerPixel) {
        if (face == null) return 0;
        int col = index % gridSize, row = index / gridSize;
        int count = 0;
        if (isConnected(face, row - 1, col, gridSize, owner, sailsPerPixel, framesPerPixel)) count++;
        if (isConnected(face, row + 1, col, gridSize, owner, sailsPerPixel, framesPerPixel)) count++;
        if (isConnected(face, row, col - 1, gridSize, owner, sailsPerPixel, framesPerPixel)) count++;
        if (isConnected(face, row, col + 1, gridSize, owner, sailsPerPixel, framesPerPixel)) count++;
        return count;
    }

    private static boolean isConnected(SpherePixel[] face, int row, int col, int gridSize,
                                       UUID owner, int sailsPerPixel, int framesPerPixel) {
        if (row < 0 || row >= gridSize || col < 0 || col >= gridSize) return false;
        SpherePixel neighbour = face[row * gridSize + col];
        return neighbour != null
                && owner != null
                && owner.equals(neighbour.owner)
                && neighbour.isComplete(sailsPerPixel, framesPerPixel);
    }

// ---- Focus accounting, shared by the server and the client's cached grid -----------------------
    //
    // These take the grid rather than reaching for saved data, so the railgun GUI computes exactly
    // what the server validates against from its own copy and the two can never disagree.

    /** How many of {@code owner}'s cells hold a complete 16-module focus. */
    public static int focusCount(SpherePixel[][] grid, UUID owner) {
        if (grid == null || owner == null) return 0;
        int count = 0;
        for (SpherePixel[] face : grid) {
            if (face == null) continue;
            for (SpherePixel pixel : face) {
                if (pixel != null && pixel.isLaserComplete() && owner.equals(pixel.owner)) count++;
            }
        }
        return count;
    }

    /** Total FE this owner's focuses can hold between them. */
    public static long focusCapacity(SpherePixel[][] grid, UUID owner) {
        return (long) focusCount(grid, owner) * FOCUS_CAPACITY;
    }

    /** Total FE currently banked across this owner's focuses. */
    public static long focusStored(SpherePixel[][] grid, UUID owner) {
        if (grid == null || owner == null) return 0L;
        long total = 0L;
        for (SpherePixel[] face : grid) {
            if (face == null) continue;
            for (SpherePixel pixel : face) {
                if (pixel != null && pixel.isLaserComplete() && owner.equals(pixel.owner)) {
                    long stored = pixel.focusStored;
                    total = stored > Long.MAX_VALUE - total ? Long.MAX_VALUE : total + stored;
                }
            }
        }
        return total;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putInt("SailCount", sailCount);
        tag.putInt("FrameCount", frameCount);
        tag.putInt("LaserCount", laserCount);
        tag.putLong("FocusStored", focusStored);
        tag.putBoolean("DysonComplete", dysonComplete);
        return tag;
    }

    public static SpherePixel load(CompoundTag tag) {
        SpherePixel pixel = new SpherePixel();
        if (tag.hasUUID("Owner")) {
            pixel.owner = tag.getUUID("Owner");
        }
        pixel.sailCount = tag.getInt("SailCount");
        pixel.frameCount = tag.getInt("FrameCount");
        pixel.laserCount = tag.getInt("LaserCount");
        pixel.focusStored = Math.max(0L, tag.getLong("FocusStored"));
        // Absent in every save written before this flag existed, which defaults to false - the
        // live test in isComplete still completes those pixels, and the startup backfill below
        // stamps them so they stay complete if the requirement moves later.
        pixel.dysonComplete = tag.getBoolean("DysonComplete");
        // A focus belongs to the module that filled it. Shrinking the array below its quota
        // would otherwise leave a half-built cell holding a full lens' worth of charge.
        if (!pixel.isLaserComplete()) pixel.focusStored = 0;
        return pixel;
    }
}
