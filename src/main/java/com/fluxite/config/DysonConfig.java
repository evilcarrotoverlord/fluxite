package com.fluxite.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Dyson-sphere balance numbers, editable from the mods list's Config button. */
public final class DysonConfig {

    public static final int MIN_GRID_SIZE = 4;
    public static final int MAX_GRID_SIZE = 32;
    public static final int MIN_SAILS_PER_PIXEL = 1;
    public static final int MAX_SAILS_PER_PIXEL = 1_000_000;
    public static final int MIN_FRAMES_PER_PIXEL = 1;
    public static final int MAX_FRAMES_PER_PIXEL = 1_000_000;
    public static final long MIN_CAPACITY_PER_SAIL = 1L;
    public static final long MAX_CAPACITY_PER_SAIL = 1_000_000_000_000L;
    public static final long MIN_GENERATION_PER_SAIL = 1L;
    public static final long MAX_GENERATION_PER_SAIL = 1_000_000_000L;
    public static final int MIN_MOVE_DOTS = 1;
    public static final int MAX_MOVE_DOTS = 512;
    public static final long MIN_MOVE_SAILS_PER_DOT = 1L;
    public static final long MAX_MOVE_SAILS_PER_DOT = 1_000_000L;
    public static final int MIN_MOVE_DURATION_TICKS = 20;
    public static final int MAX_MOVE_DURATION_TICKS = 1200;

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    /** Sphere pixels per face edge. Applied when a world's sphere save is first created; existing
     *  worlds keep their own grid size. Power-of-two values divide the 256x256 mask texture
     *  cleanly. */
    public static final ModConfigSpec.IntValue GRID_SIZE = BUILDER
            .comment("Pixels per face edge of the Dyson sphere grid (default 16).",
                    "Applies when a world's sphere save is first created; existing worlds keep their own grid size.",
                    "Power-of-two values divide the 256x256 mask texture cleanly.",
                    "Range: " + MIN_GRID_SIZE + " - " + MAX_GRID_SIZE)
            .defineInRange("gridSize", 16, MIN_GRID_SIZE, MAX_GRID_SIZE);

    /** Sails needed for one sphere pixel to complete. */
    public static final ModConfigSpec.IntValue SAILS_PER_PIXEL = BUILDER
            .comment("Sails needed for one sphere pixel to complete.",
                    "Range: " + MIN_SAILS_PER_PIXEL + " - " + MAX_SAILS_PER_PIXEL)
            .defineInRange("sailsPerPixel", 32_768, MIN_SAILS_PER_PIXEL, MAX_SAILS_PER_PIXEL);

    /** Dysonframes needed to finish-fill one pixel after its sails reach 100%. Until this fills
     *  the pixel keeps the sail texture; once full, a frame-dyed cell renders with the dyson
     *  frame texture and boosts the pixel's stored/free energy up to 2x by fill fraction. */
    public static final ModConfigSpec.IntValue FRAMES_PER_PIXEL = BUILDER
            .comment("Dysonframes to finish-fill one pixel after its sails reach 100%.",
                    "The pixel uses the sail texture until frames are full, then the dyson frame texture.",
                    "Frames boost the pixel's power output/storage by up to 2x with the fill fraction.",
                    "Range: " + MIN_FRAMES_PER_PIXEL + " - " + MAX_FRAMES_PER_PIXEL)
            .defineInRange("framesPerPixel", 4096, MIN_FRAMES_PER_PIXEL, MAX_FRAMES_PER_PIXEL);

    /** FE of network storage granted per sail. */
    public static final ModConfigSpec.LongValue CAPACITY_PER_SAIL = BUILDER
            .comment("FE of network storage granted per sail.",
                    "Range: " + MIN_CAPACITY_PER_SAIL + " - " + MAX_CAPACITY_PER_SAIL)
            .defineInRange("capacityPerSail", 60_000_000L, MIN_CAPACITY_PER_SAIL, MAX_CAPACITY_PER_SAIL);

    /** FE generated per tick per sail. */
    public static final ModConfigSpec.LongValue GENERATION_PER_SAIL = BUILDER
            .comment("FE generated per tick per sail.",
                    "Range: " + MIN_GENERATION_PER_SAIL + " - " + MAX_GENERATION_PER_SAIL)
            .defineInRange("generationPerSailPerTick", 1000L, MIN_GENERATION_PER_SAIL, MAX_GENERATION_PER_SAIL);

    /** Dots launched per move wave (sail-relocation animation on the sun). Tweak with the wave
     *  duration to control how long a full pixel move takes. */
    public static final ModConfigSpec.IntValue MOVE_DOTS_MAX = BUILDER
            .comment("Max dots per sail-move wave (default 64).",
                    "Range: " + MIN_MOVE_DOTS + " - " + MAX_MOVE_DOTS)
            .defineInRange("solarMoveMaxDots", 64, MIN_MOVE_DOTS, MAX_MOVE_DOTS);

    /** Sails represented by one moving dot on the sun. */
    public static final ModConfigSpec.LongValue MOVE_SAILS_PER_DOT = BUILDER
            .comment("Sails moved by each dot during a sail move (default 10).",
                    "Range: " + MIN_MOVE_SAILS_PER_DOT + " - " + MAX_MOVE_SAILS_PER_DOT)
            .defineInRange("solarMoveSailsPerDot", 10L, MIN_MOVE_SAILS_PER_DOT, MAX_MOVE_SAILS_PER_DOT);

    /** Game ticks one wave of dots takes to travel source -> orbit -> destination. */
    public static final ModConfigSpec.IntValue MOVE_DURATION_TICKS = BUILDER
            .comment("Game ticks a sail-move wave takes to reach its destination (default 60).",
                    "Range: " + MIN_MOVE_DURATION_TICKS + " - " + MAX_MOVE_DURATION_TICKS)
            .defineInRange("solarMoveDurationTicks", 60, MIN_MOVE_DURATION_TICKS, MAX_MOVE_DURATION_TICKS);

    /** Game ticks a completed dyson cell takes to slide one pixel of its route during a structure
     *  move (5 seconds per pixel at the default 100). The move's total duration is this times the
     *  route's pixel count, so a frame crosses short and long distances at the same speed. */
    public static final ModConfigSpec.IntValue MOVE_TICKS_PER_PIXEL = BUILDER
            .comment("Game ticks per pixel a dyson-structure move travels (default 100 = 5s per pixel).",
                    "A structure move's duration is this times the pixel count of its route.",
                    "Range: 20 - 1200")
            .defineInRange("solarMoveTicksPerPixel", 100, 20, 1200);

    public static final ModConfigSpec.BooleanValue LASER_DAMAGE = BUILDER
            .comment("Whether the orbital laser damages entities caught in the beam.",
                    "The laser is currently a damage-only weapon; block destruction is planned",
                    "but not implemented yet, and will sit behind this same switch when it lands.")
            .define("laserDamage", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private DysonConfig() {}

    public static int gridSize() {
        return GRID_SIZE.get();
    }

    public static int sailsPerPixel() {
        return SAILS_PER_PIXEL.get();
    }

    public static int framesPerPixel() {
        return FRAMES_PER_PIXEL.get();
    }

    public static long capacityPerSail() {
        return CAPACITY_PER_SAIL.get();
    }

    public static long generationPerSailPerTick() {
        return GENERATION_PER_SAIL.get();
    }

    public static int moveMaxDots() {
        return MOVE_DOTS_MAX.get();
    }

    public static long moveSailsPerDot() {
        return MOVE_SAILS_PER_DOT.get();
    }

    public static int moveDurationTicks() {
        return MOVE_DURATION_TICKS.get();
    }

    public static int moveTicksPerPixel() {
        return MOVE_TICKS_PER_PIXEL.get();
    }

    /** Master switch for the orbital laser's effect on entities. */
    public static boolean laserDamage() {
        return LASER_DAMAGE.get();
    }
}