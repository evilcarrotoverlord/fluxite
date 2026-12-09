package com.fluxite.block;

/** The four per-face states of a cable: NEUTRAL (grey, connects to other cables),
 *  INPUT/PULL (red, pulls energy in from whatever it touches), OUTPUT/PUSH (blue,
 *  pushes energy out into whatever it touches) and NONE/OFF (dark, the face is cut:
 *  it can never connect to anything and the whole segment bone is hidden). Wrench-clicking
 *  a face advances NEUTRAL -> INPUT (pull) -> OUTPUT (push) -> NONE (cut) -> NEUTRAL;
 *  sneaking reverses it. */
public enum CableFaceMode {
    NEUTRAL,
    OUTPUT,
    INPUT,
    NONE;

    public CableFaceMode next() {
        return switch (this) {
            case NEUTRAL -> INPUT;   // first click: pull
            case INPUT -> OUTPUT;    // then push
            case OUTPUT -> NONE;     // then cut the whole segment
            case NONE -> NEUTRAL;    // then auto
        };
    }

    public CableFaceMode previous() {
        return switch (this) {
            case NEUTRAL -> NONE;
            case NONE -> OUTPUT;
            case OUTPUT -> INPUT;
            case INPUT -> NEUTRAL;
        };
    }
}