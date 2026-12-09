package com.fluxite.data;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** One in-flight sail relocation: a completed pixel is emptied, wave by wave, into an empty pixel
 *  somewhere else on the sphere. All state is persisted with the sphere save, and the wave clock
 *  is measured in world game-time (which a world save preserves), so a server restart simply
 *  resumes the move where it left off instead of dropping it. */
public class SailMoveTask {
    public int srcFace;
    public int srcPixel;
    public int dstFace;
    public int dstPixel;
    public UUID owner;

    /** Wave currently flying: how many dots it holds and when (in game ticks) it launched. */
    public int dotCount;
    public long waveStartTick;

    /** How long one wave takes to reach its destination, fixed when the move starts so a config
     *  change mid-flight can't change the animation speed (and desync clients mid-wave). */
    public int durationTicks;

    /** True for a completed dyson frame move: the WHOLE pixel (owner, sails, frames) transfers in
     *  one step on arrival, and clients render it as the cell shifting across rather than sailing
     *  dots. False = the classic sail wave move. */
    public boolean structure;

    public SailMoveTask(int srcFace, int srcPixel, int dstFace, int dstPixel, UUID owner,
                        int dotCount, long waveStartTick, int durationTicks, boolean structure) {
        this.srcFace = srcFace;
        this.srcPixel = srcPixel;
        this.dstFace = dstFace;
        this.dstPixel = dstPixel;
        this.owner = owner;
        this.dotCount = dotCount;
        this.waveStartTick = waveStartTick;
        this.durationTicks = durationTicks;
        this.structure = structure;
    }

    /** How many dots launch together at one stagger step (dots stream out two at a time). */
    public static final int DOTS_PER_LAUNCH = 2;

    /** The world tick this wave's dots touch down (and the next wave, if any, can launch). The
     *  wave is staggered - trains of {@link #DOTS_PER_LAUNCH} dots launch a few ticks after the
     *  previous train - so the whole wave has arrived only after the last train has flown its
     *  full duration. */
    public long arrivalTick() {
        int launches = (dotCount + DOTS_PER_LAUNCH - 1) / DOTS_PER_LAUNCH;
        return waveStartTick + durationTicks + (long) Math.max(0, launches - 1) * staggerTicks(durationTicks);
    }

    /** Ticks between successive dot trains leaving the source within one wave. Shared by the
     *  server (arrival bookkeeping) and every client (wave animation), so clients stay in
     *  lock-step with when the server applies each wave's transfer. */
    public static int staggerTicks(int durationTicks) {
        return Math.max(1, Math.round(durationTicks * 0.12f));
    }

    /** The world tick a given dot (by wave index) left the source: the first train (indexes
     *  0..DOTS_PER_LAUNCH-1) all leave at {@code waveStartTick}. */
    public static long launchTick(long waveStartTick, int dotIndex, int durationTicks) {
        return waveStartTick + (long) (dotIndex / DOTS_PER_LAUNCH) * staggerTicks(durationTicks);
    }

    public boolean touchesPixel(int face, int pixel) {
        return (face == srcFace && pixel == srcPixel) || (face == dstFace && pixel == dstPixel);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SrcFace", srcFace);
        tag.putInt("SrcPixel", srcPixel);
        tag.putInt("DstFace", dstFace);
        tag.putInt("DstPixel", dstPixel);
        tag.putUUID("Owner", owner);
        tag.putInt("Dots", dotCount);
        tag.putLong("WaveStart", waveStartTick);
        tag.putInt("Duration", durationTicks);
        tag.putBoolean("Structure", structure);
        return tag;
    }

    public static SailMoveTask load(CompoundTag tag) {
        if (!tag.hasUUID("Owner")) return null;
        int duration = Math.max(1, tag.getInt("Duration"));
        return new SailMoveTask(
                tag.getInt("SrcFace"), tag.getInt("SrcPixel"),
                tag.getInt("DstFace"), tag.getInt("DstPixel"),
                tag.getUUID("Owner"),
                Math.max(0, tag.getInt("Dots")),
                tag.getLong("WaveStart"),
                duration,
                tag.getBoolean("Structure"));
    }
}