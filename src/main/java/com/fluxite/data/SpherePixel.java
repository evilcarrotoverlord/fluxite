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
    /** Laser modules fired into this pixel by a laser-mode railgun. Capped at
     *  {@link #LASERS_PER_PIXEL} - a pixel either carries a laser or it does not. A pixel with
     *  one is a laser pixel: it contributes to the owner's max laser energy pool (see
     *  DysonSphereSavedData#laserPoolFor), and their Dyson Laser Control Module needs at least
     *  one to fire at all. */
    /** How many laser modules one pixel takes. One: a pixel either carries a laser or it does not,
     *  and once it has one there is nothing more to install there. */
    public static final int LASERS_PER_PIXEL = 1;

    public int laserCount;

    public SpherePixel() {
        this.owner = null;
        this.sailCount = 0;
        this.frameCount = 0;
        this.laserCount = 0;
    }

    /** True when this pixel carries a laser module, which is what makes it count towards the
     *  owner's laser energy pool. Also its "full" state - see {@link #LASERS_PER_PIXEL}. */
    public boolean isLaserPixel() {
        return laserCount > 0;
    }

    /** True when this pixel cannot take another laser module. */
    public boolean isLaserComplete() {
        return laserCount >= LASERS_PER_PIXEL;
    }

    /** True when this pixel is a fully-built dyson frame: sails at 100% AND frames full. Such a
     *  pixel no longer shows sail/frame sprites - it is the completed structure cell itself. */
    public boolean isComplete(int sailsPerPixel, int framesPerPixel) {
        return sailCount >= sailsPerPixel && frameCount >= framesPerPixel;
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

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        if (owner != null) {
            tag.putUUID("Owner", owner);
        }
        tag.putInt("SailCount", sailCount);
        tag.putInt("FrameCount", frameCount);
        tag.putInt("LaserCount", laserCount);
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
        return pixel;
    }
}
