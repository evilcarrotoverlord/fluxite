package com.fluxite.ability;

/** Transient Fluxite-totem cooldown state, kept in a non-persisted attachment (ModAttachments).
 *  readyTick is the level gameTime at which the totem may trigger again; a relog resets it
 *  (same tradeoff as the warp transient states). */
public class TotemPlayerState {
    /** Level gameTime when the totem becomes usable again, or 0 if never triggered. */
    public long readyTick = 0;
}
