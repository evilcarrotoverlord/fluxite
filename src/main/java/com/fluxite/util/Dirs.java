package com.fluxite.util;

import net.minecraft.core.Direction;

/** Shared, never-mutated copy of {@link Direction#values()}. {@code values()} clones the array on
 *  every call, which adds up in per-tick neighbour loops - iterate this instead. */
public final class Dirs {

    public static final Direction[] ALL = Direction.values();

    private Dirs() {}
}
