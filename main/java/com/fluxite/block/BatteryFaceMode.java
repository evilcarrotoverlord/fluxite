package com.fluxite.block;

/** The four per-face states of the Fluxite Battery: DISABLED (plate hidden, nothing happens),
 *  NEUTRAL (grey, both pushes its energy out into whatever touches it and pulls energy in),
 *  PUSH (blue, exports energy through that face) and PULL (red, imports energy through that
 *  face). Clicking a face in the battery GUI advances DISABLED -> NEUTRAL -> PUSH -> PULL;
 *  right-clicking reverses it. */
public enum BatteryFaceMode {
    DISABLED,
    NEUTRAL,
    PUSH,
    PULL;

    public BatteryFaceMode next() {
        return switch (this) {
            case DISABLED -> NEUTRAL;
            case NEUTRAL -> PUSH;
            case PUSH -> PULL;
            case PULL -> DISABLED;
        };
    }

    public BatteryFaceMode previous() {
        return switch (this) {
            case DISABLED -> PULL;
            case PULL -> PUSH;
            case PUSH -> NEUTRAL;
            case NEUTRAL -> DISABLED;
        };
    }
}