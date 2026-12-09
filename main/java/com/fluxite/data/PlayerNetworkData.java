package com.fluxite.data;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

public class PlayerNetworkData {
    public int color;
    public long totalStoredEnergy;
    public int totalSails;
    public BlockPos mainReceiverPos;
    public ResourceKey<Level> mainReceiverDim;

    /** The pixel this player's SAIL-mode railguns shoot at; (-1,-1) means no target.
     *  Frame-mode railguns use {@link #frameTargetFace}/{@link #frameTargetPixel} instead, so a
     *  sail railgun finishing its pixel never wipes a frame target (and vice versa). */
    public int targetFace = -1;
    public int targetPixel = -1;

    /** The pixel this player's FRAME-mode railguns shoot at; (-1,-1) means no target. */
    public int frameTargetFace = -1;
    public int frameTargetPixel = -1;

    /** The pixel this player's LASER-mode railguns shoot at; (-1,-1) means no target. A third
     *  independent pair, so neither sail nor frame railguns can be disturbed by laser work. */
    public int laserTargetFace = -1;
    public int laserTargetPixel = -1;

    /** World tick before which this player's Control Module may not fire again. Set when a beam
     *  goes out; see DysonSphereSavedData#LASER_COOLDOWN_TICKS. Persisted so a server restart
     *  mid-cooldown does not hand out a free shot. */
    public long nextLaserShotTick;

    public PlayerNetworkData() {
        this.color = 0xFFFFFF; // Default white
        this.totalStoredEnergy = 0;
        this.totalSails = 0;
        this.mainReceiverPos = null;
        this.mainReceiverDim = null;
    }

    public boolean hasActiveTarget() {
        return targetFace >= 0 && targetPixel >= 0;
    }

    public void clearTarget() {
        targetFace = -1;
        targetPixel = -1;
    }

    public boolean hasFrameTarget() {
        return frameTargetFace >= 0 && frameTargetPixel >= 0;
    }

    public void clearFrameTarget() {
        frameTargetFace = -1;
        frameTargetPixel = -1;
    }

    public boolean hasLaserTarget() {
        return laserTargetFace >= 0 && laserTargetPixel >= 0;
    }

    public void clearLaserTarget() {
        laserTargetFace = -1;
        laserTargetPixel = -1;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Color", color);
        tag.putLong("TotalStoredEnergy", totalStoredEnergy);
        tag.putInt("TotalSails", totalSails);
        tag.putInt("TargetFace", targetFace);
        tag.putInt("TargetPixel", targetPixel);
        tag.putInt("FrameTargetFace", frameTargetFace);
        tag.putInt("FrameTargetPixel", frameTargetPixel);
        tag.putInt("LaserTargetFace", laserTargetFace);
        tag.putInt("LaserTargetPixel", laserTargetPixel);
        tag.putLong("NextLaserShotTick", nextLaserShotTick);
        if (mainReceiverPos != null && mainReceiverDim != null) {
            tag.putLong("MainReceiverPos", mainReceiverPos.asLong());
            tag.putString("MainReceiverDim", mainReceiverDim.location().toString());
        }
        return tag;
    }

    public static PlayerNetworkData load(CompoundTag tag) {
        PlayerNetworkData data = new PlayerNetworkData();
        data.color = tag.getInt("Color");
        data.totalStoredEnergy = tag.getLong("TotalStoredEnergy");
        data.totalSails = tag.getInt("TotalSails");
        data.targetFace = tag.contains("TargetFace") ? tag.getInt("TargetFace") : -1;
        data.targetPixel = tag.contains("TargetPixel") ? tag.getInt("TargetPixel") : -1;
        data.frameTargetFace = tag.contains("FrameTargetFace") ? tag.getInt("FrameTargetFace") : -1;
        data.frameTargetPixel = tag.contains("FrameTargetPixel") ? tag.getInt("FrameTargetPixel") : -1;
        data.laserTargetFace = tag.contains("LaserTargetFace") ? tag.getInt("LaserTargetFace") : -1;
        data.laserTargetPixel = tag.contains("LaserTargetPixel") ? tag.getInt("LaserTargetPixel") : -1;
        data.nextLaserShotTick = tag.getLong("NextLaserShotTick");
        if (tag.contains("MainReceiverPos") && tag.contains("MainReceiverDim")) {
            data.mainReceiverPos = BlockPos.of(tag.getLong("MainReceiverPos"));
            data.mainReceiverDim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("MainReceiverDim")));
        }
        return data;
    }
}
