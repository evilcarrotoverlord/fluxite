package com.fluxite.data;

/** What a railgun launches.
 *
 *  <p>{@link #AUTO} is the default and reads the ammunition slot to decide: a solar sail means
 *  sail work, a dyson frame means frame work. It exists so a railgun on a pipe or hopper can be
 *  fed without anyone toggling it first. The explicit {@link #SAIL} and {@link #FRAME} modes are
 *  for automation that wants to pin the behaviour, and {@link #LASER} is the mode that fires
 *  orbital laser modules into a pixel the owner already owns. */
public enum RailgunMode {

    /** Reads the item slot: solar sail = sail, dyson frame = frame. The default. */
    AUTO("AUTO", 0xAAAAAA),
    /** Explicitly fires solar sails to fill an unbuilt pixel. */
    SAIL("SAIL", 0x88DDFF),
    /** Explicitly fires dyson frames into the owner's own sail-complete pixels. */
    FRAME("FRAME", 0xFF88FF),
    /** Fires orbital laser modules into the owner's own pixel. */
    LASER("LASER", 0xFFB347);

    private final String label;
    private final int colour;

    RailgunMode(String label, int colour) {
        this.label = label;
        this.colour = colour;
    }

    public String label() {
        return label;
    }

    /** GUI colour for the mode button. */
    public int colour() {
        return colour;
    }

    /** The next mode in the button's cycle, starting from this one. */
    public RailgunMode next() {
        RailgunMode[] values = values();
        return values[(ordinal() + 1) % values.length];
    }

    /** Whether this mode launches solar sails. AUTO resolves against the slot at the call site. */
    public boolean isSail() {
        return this == SAIL;
    }

    /** Whether this mode launches dyson frames. */
    public boolean isFrame() {
        return this == FRAME;
    }

    public boolean isLaser() {
        return this == LASER;
    }

    public static RailgunMode byOrdinal(int ordinal) {
        RailgunMode[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : AUTO;
    }
}