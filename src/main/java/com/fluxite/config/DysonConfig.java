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
            .defineInRange("sailsPerPixel", 20_000, MIN_SAILS_PER_PIXEL, MAX_SAILS_PER_PIXEL);

    /** Dysonframes needed to finish-fill one pixel after its sails reach 100%. Until this fills
     *  the pixel keeps the sail texture; once full, a frame-dyed cell renders with the dyson
     *  frame texture and boosts the pixel's stored/free energy up to 2x by fill fraction. */
    public static final ModConfigSpec.IntValue FRAMES_PER_PIXEL = BUILDER
            .comment("Dysonframes to finish-fill one pixel after its sails reach 100%.",
                    "The pixel uses the sail texture until frames are full, then the dyson frame texture.",
                    "Frames boost the pixel's power output/storage by up to 2x with the fill fraction.",
                    "Range: " + MIN_FRAMES_PER_PIXEL + " - " + MAX_FRAMES_PER_PIXEL)
            .defineInRange("framesPerPixel", 10_000, MIN_FRAMES_PER_PIXEL, MAX_FRAMES_PER_PIXEL);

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
            .comment("Whether the orbital laser hurts entities caught in the beam.",
                    "A server-wide override: off means no shot from anyone hurts anything, which",
                    "is the switch to pull for a shared or event server.")
            .define("laserDamage", true);

    public static final ModConfigSpec.BooleanValue LASER_DESTRUCTION = BUILDER
            .comment("Whether the orbital laser is allowed to break blocks.",
                    "Separate from the damage switch, so a server can keep the beam hurting mobs",
                    "while refusing to let it flatten terrain.",
                    "This is the master switch only. Controlling it per beam - so one player's",
                    "laser digs and another's does not - is planned and not implemented yet.")
            .define("laserDestruction", true);

    public static final ModConfigSpec.DoubleValue LASER_BREAK_RADIUS_BONUS = BUILDER
            .comment("Extra blocks of destruction radius on top of the beam's own width.",
                    "The cut already matches the beam; this is only a margin. Raise it to widen",
                    "the crater, lower it to tighten the crater onto the beam.",
                    "Default: 2.0")
            .defineInRange("laserBreakRadiusBonus", 2.0D, 0.0D, 16.0D);

    public static final ModConfigSpec.IntValue LASER_BREAK_BLOCKS_PER_TICK = BUILDER
            .comment("Blocks the laser examines per server tick while carving. This is the main",
                    "lag control: a fully upgraded beam has a quarter of a million blocks in its",
                    "volume and chewing through them all in a few ticks spikes the server.",
                    "Lower it for a gentler crater, raise it for a deeper one.",
                    "Default: 512")
            .defineInRange("laserBreakBlocksPerTick", 512, 16, 65536);

    public static final ModConfigSpec.BooleanValue LASER_PORTAL_LIGHT = BUILDER
            .comment("Whether a sky-portal beam (Advanced Dyson Laser Control Module, fired with no",
                    "usable sun) lights the area around it. Implemented with real light blocks",
                    "placed along the beam while it runs and removed when it ends, because the",
                    "client renderer only samples light data a chunk rebuild has already uploaded -",
                    "writing to the client light engine directly has no visible effect.",
                    "Turning this off costs nothing but the glow.",
                    "Default: true")
            .define("laserPortalLight", true);

    public static final ModConfigSpec.IntValue LASER_BREAK_MAX_DEPTH = BUILDER
            .comment("Hard cap on how far past the target block the beam cuts, in blocks along",
                    "the beam's own line. 0 (the default) means no cap: the shot goes as deep as",
                    "its tick budget and the beam's remaining time allow, ending at the bottom of",
                    "the world or at a block it cannot break - normally bedrock.",
                    "Renamed from 'laserBreakReach', which defaulted to 12 and got written into",
                    "existing configs. NeoForge does not revisit a key's value, so that stale 12",
                    "kept capping the crater at a dozen blocks no matter what the default became;",
                    "a new key sidesteps it instead of asking everyone to hand-edit their toml.")
            .defineInRange("laserBreakMaxDepth", 0, 0, 320);

    public static final ModConfigSpec.DoubleValue LASER_BREAK_TICKS_PER_HARDNESS = BUILDER
            .comment("Ticks a block takes to break per point of hardness. Harder blocks therefore",
                    "resist proportionally longer. Dirt (0.5) is near instant; obsidian (50) at the",
                    "default takes 200 ticks (10s) and anything at or above laserMaxHardness is",
                    "left alone entirely.",
                    "Default: 4.0")
            .defineInRange("laserBreakTicksPerHardness", 4.0D, 0.1D, 100.0D);

    public static final ModConfigSpec.DoubleValue LASER_MAX_HARDNESS = BUILDER
            .comment("Blocks harder than this are not breakable by the laser at all. Bedrock and",
                    "barriers are excluded regardless, since their hardness is negative.",
                    "Default: 50.0 (obsidian is exactly 50, so it just barely breaks)")
            .defineInRange("laserMaxHardness", 50.0D, 0.0D, 100000.0D);

    public static final ModConfigSpec.BooleanValue LASER_BREAKS_BLOCK_ENTITIES = BUILDER
            .comment("Whether the laser may destroy blocks that hold inventories or other data",
                    "(chests, furnaces, spawners). Off by default: burning a claimed base's",
                    "chests with a stray shot is griefing, and the terrain around them is enough",
                    "of a crater on its own.")
            .define("laserBreaksBlockEntities", false);

    public static final ModConfigSpec.BooleanValue COLLECTOR_BEAM_BURNS = BUILDER
            .comment("Whether entities standing in a charging collector's sun beam are set on fire and hurt.",
                    "The beam stops at the first solid block, so a roof shields what is under it.")
            .define("collectorBeamBurns", true);

    public static final ModConfigSpec.DoubleValue COLLECTOR_BEAM_DAMAGE = BUILDER
            .comment("Fire damage dealt to each entity in the collector beam every 10 ticks, on top of",
                    "the burning it is set alight with. 2.0 = one heart.",
                    "Default: 2.0")
            .defineInRange("collectorBeamDamage", 2.0D, 0.0D, 1000.0D);

    public static final ModConfigSpec.IntValue CONSTRUCT_HEALTH = BUILDER
            .comment("Max health of a newly spawned Fluxite Construct.",
                    "Range: 16 - 1024")
            .defineInRange("constructHealth", 320, 16, 1024);

    public static final ModConfigSpec.BooleanValue USE_CRYSTALLIZED_RESIDUE;

    static {
        BUILDER.push("orbital_beam");
        USE_CRYSTALLIZED_RESIDUE = BUILDER
                .comment("Aggregates orbital beam drops into a Crystallized Residue block at the bottom of the crater",
                        "instead of spawning item entities. Set to false to drop raw items like before.",
                        "Default: true")
                .define("useCrystallizedResidue", true);
        BUILDER.pop();
    }

    public static final ModConfigSpec SPEC = BUILDER.build();

    /** True: orbital strikes leave one Crystallized Residue block; false: legacy item entities. */
    public static boolean useCrystallizedResidue() {
        return USE_CRYSTALLIZED_RESIDUE.get();
    }

    private DysonConfig() {}

    public static int constructHealth() {
        return CONSTRUCT_HEALTH.get();
    }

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

    public static boolean collectorBeamBurns() {
        return COLLECTOR_BEAM_BURNS.get();
    }

    public static double collectorBeamDamage() {
        return COLLECTOR_BEAM_DAMAGE.get();
    }

    /** Server-wide override for the orbital laser's entity damage. */
    public static boolean laserDamage() {
        return LASER_DAMAGE.get();
    }

    /** Master switch for the orbital laser's block destruction. Per-beam control is planned. */
    public static boolean laserDestruction() {
        return LASER_DESTRUCTION.get();
    }

    /** Whether a sky-portal beam lights the area it runs through. See {@link #LASER_PORTAL_LIGHT}. */
    public static boolean laserPortalLight() {
        return LASER_PORTAL_LIGHT.get();
    }

    public static double laserBreakRadiusBonus() {
        return LASER_BREAK_RADIUS_BONUS.get();
    }

    public static int laserBreakMaxDepth() {
        return LASER_BREAK_MAX_DEPTH.get();
    }

    public static double laserBreakTicksPerHardness() {
        return LASER_BREAK_TICKS_PER_HARDNESS.get();
    }

    public static double laserMaxHardness() {
        return LASER_MAX_HARDNESS.get();
    }

    public static boolean laserBreaksBlockEntities() {
        return LASER_BREAKS_BLOCK_ENTITIES.get();
    }

    public static int laserBreakBlocksPerTick() {
        return LASER_BREAK_BLOCKS_PER_TICK.get();
    }
}