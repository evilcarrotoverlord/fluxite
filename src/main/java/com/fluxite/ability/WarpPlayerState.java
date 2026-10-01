package com.fluxite.ability;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Transient Warp state in a non-persisted attachment (ModAttachments), so a bookmark
 *  is lost on relog. */
public class WarpPlayerState {
    /** Bookmarked position from the last shift+press, or null if nothing has ever been
     *  bookmarked. A successful (or failed) warp does NOT clear this - it's a reusable
     *  waypoint; only another shift+press replaces it. */
    @Nullable
    public BlockPos savedPos;
    @Nullable
    public ResourceKey<Level> savedDimension;
}
