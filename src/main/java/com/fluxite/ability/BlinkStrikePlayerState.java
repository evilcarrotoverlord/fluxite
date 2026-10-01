package com.fluxite.ability;

import java.util.UUID;

/** Transient Blink Strike lock-on state, kept in a non-persisted attachment (ModAttachments). */
public class BlinkStrikePlayerState {
    /** UUID of the marked (locked-on) entity, or null if none. */
    public UUID markedEntity;
    /** Remaining orbit-lock ticks (0 = not locked). */
    public int lockedTicks;
    /** Teleports left in the current lock-on chain (1 + power tier at mark time). */
    public int teleportsRemaining;
    /** Knockback strength stored at teleport (2 + power tier), applied by the punch. */
    public double punchKnockback;
    /** Server game time before a NEW lock-on chain may start (60s cooldown). */
    public long readyTick;
}