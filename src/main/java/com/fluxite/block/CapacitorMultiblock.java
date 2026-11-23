package com.fluxite.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

/**
 * Detects capacitor multiblocks: solid squares (odd W and L, W == L) of capacitor blocks,
 * 1..8 blocks tall. A lone 1x1x1 capacitor is always valid ("single"). Larger groups are
 * valid only when every cell of their bounding box is filled with a capacitor of the same
 * tier, giving a bonus based on the total block count.
 */
public final class CapacitorMultiblock {

    private CapacitorMultiblock() {}

    public static boolean isCapacitor(BlockState state) {
        return state.getBlock() instanceof BaseCapacitorBlock;
    }

    /** Connected component of capacitors (6-connectivity) containing pos. */
    public static Set<BlockPos> component(Level level, BlockPos start) {
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos nb = cur.relative(d);
                if (visited.contains(nb)) continue;
                BlockState ns = level.getBlockState(nb);
                if (!(ns.getBlock() instanceof BaseCapacitorBlock)) continue;
                // mixing of capacitor types is allowed
                visited.add(nb);
                queue.add(nb);
            }
        }
        return visited;
    }

    public static class Info {
        public final int width, length, height;
        public final int size; // total block count
        public final boolean valid;
        public Info(int w, int l, int h, int size, boolean valid) {
            this.width = w; this.length = l; this.height = h; this.size = size; this.valid = valid;
        }
    }

    /** Finds the receiver this capacitor is connected to (walking through capacitors and
     *  collector extenders), or null if none. */
    public static ReceiverBlockEntity findReceiver(Level level, BlockPos start) {
        if (level == null) return null;
        Set<BlockPos> visited = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(start);
        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            for (net.minecraft.core.Direction d : net.minecraft.core.Direction.values()) {
                BlockPos nb = cur.relative(d);
                if (visited.contains(nb)) continue;
                visited.add(nb);
                var be = level.getBlockEntity(nb);
                if (be instanceof ReceiverBlockEntity r) {
                    return r;
                } else if (be instanceof BaseCapacitorBlockEntity || be instanceof CollectorExtenderBlockEntity) {
                    queue.add(nb);
                }
            }
        }
        return null;
    }

    public static Info analyze(Level level, BlockPos pos) {
        if (level == null) return new Info(1, 1, 1, 1, true);
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BaseCapacitorBlock)) {
            return new Info(1, 1, 1, 1, false);
        }
        Set<BlockPos> comp = component(level, pos);
        ReceiverBlockEntity receiver = findReceiver(level, pos);

        int rings = (receiver != null) ? receiver.completedRingCount : 0;
        int maxW = (receiver != null) ? Math.min(2 * rings + 1, 9) : 1;

        // Try to find the largest solid odd square cuboid within the connected component that
        // contains pos. This way an extra capacitor placed to the side does not invalidate the
        // original multiblock.
        int bestSize = 1;
        int bestHeight = 1;
        boolean bestValid = true; // single is always valid

        int[] sizes = {9, 7, 5, 3, 1};
        for (int size : sizes) {
            if (size > 1 && size > maxW) continue; // ring limit
            if (size % 2 == 0) continue;
            for (int height = 8; height >= 1; height--) {
                // origins so that pos is inside the box
                for (int ox = pos.getX() - size + 1; ox <= pos.getX(); ox++) {
                    for (int oz = pos.getZ() - size + 1; oz <= pos.getZ(); oz++) {
                        for (int oy = pos.getY() - height + 1; oy <= pos.getY(); oy++) {
                            // check all cells present
                            boolean ok = true;
                            for (int dx = 0; dx < size && ok; dx++) {
                                for (int dz = 0; dz < size && ok; dz++) {
                                    for (int dy = 0; dy < height && ok; dy++) {
                                        BlockPos cell = new BlockPos(ox + dx, oy + dy, oz + dz);
                                        if (!comp.contains(cell)) { ok = false; break; }
                                        if (size > 1 && receiver != null) {
                                            int rdx = Math.abs(cell.getX() - receiver.getBlockPos().getX());
                                            int rdz = Math.abs(cell.getZ() - receiver.getBlockPos().getZ());
                                            if (Math.max(rdx, rdz) > rings) { ok = false; break; }
                                        }
                                    }
                                }
                            }
                            if (ok) {
                                // ring validity for multi requires receiver
                                if (size > 1 && receiver == null) { ok = false; }
                            }
                            if (ok) {
                                bestSize = size;
                                bestHeight = height;
                                bestValid = true;
                                // return immediately: largest size first, then height
                                return new Info(bestSize, bestSize, bestHeight, bestSize * bestSize * bestHeight, true);
                            }
                        }
                    }
                }
            }
        }

        // fallback single
        if (bestSize == 1) {
            return new Info(1, 1, 1, 1, true);
        }
        return new Info(bestSize, bestSize, bestHeight, bestSize * bestSize * bestHeight, bestValid);
    }

    /** Bonus multiplier for a capacitor that is part of a valid multiblock of given size.
     *  Lone blocks give 1.0; valid multiblocks give 1 + size/100. */
    public static double bonusMultiplier(int size, boolean valid) {
        if (!valid) return 0.0; // invalid multi contributes nothing
        if (size <= 1) return 1.0;
        return 1.0 + (size / 100.0);
    }

    /** Role bone name for rendering. */
    public static String role(Level level, BlockPos pos) {
        if (level == null) return "single";
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BaseCapacitorBlock)) return "single";

        boolean centerColumn = isCenterColumn(level, pos);

        boolean n = isCap(level, pos.north());
        boolean e = isCap(level, pos.east());
        boolean s = isCap(level, pos.south());
        boolean w = isCap(level, pos.west());
        int hCount = (n?1:0)+(e?1:0)+(s?1:0)+(w?1:0);

        boolean hasUp = isCap(level, pos.above());
        boolean hasDown = isCap(level, pos.below());
        boolean oneHigh = !hasUp && !hasDown;
        boolean middleLayer = hasUp && hasDown; // has vertical neighbors both sides
        // cap layer = top or bottom of structure (no neighbor on one vertical side)

        Info info = analyze(level, pos);
        if (info.size > 1 && !info.valid) {
            return "single";
        }

        if (centerColumn) {
            return "center";
        }

        // isolated (no horizontal neighbors)
        if (hCount == 0) {
            if (oneHigh) return "single";
            // vertical pillar in middle of nowhere -> straight
            return "straight 2";
        }

        // corner: two adjacent horizontal neighbors
        boolean cornerNE = n && e && !s && !w;
        boolean cornerES = e && s && !n && !w;
        boolean cornerSW = s && w && !n && !e;
        boolean cornerWN = w && n && !e && !s;
        boolean isCorner = cornerNE || cornerES || cornerSW || cornerWN;

        if (isCorner) {
            if (oneHigh) return "corner 1";
            if (middleLayer) return "straight 2"; // per 3x3x3 layout: middle-layer corners are straight 2
            return "corner 2";
        }

        // edge-middle: 3 neighbors or 2 opposite
        boolean oppNS = n && s && !e && !w;
        boolean oppEW = e && w && !n && !s;
        boolean edgeMiddle = (hCount == 3) || oppNS || oppEW;
        if (edgeMiddle) {
            if (oneHigh) return "straight 1";
            if (middleLayer) return "face";
            return "straight 2";
        }

        // interior / fallback
        if (oneHigh) return "straight 1";
        return "face";
    }

    private static boolean isCap(Level level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof BaseCapacitorBlock;
    }

    private static boolean isCenterColumn(Level level, BlockPos pos) {
        // walk up through capacitors
        BlockPos cur = pos;
        while (isCap(level, cur.above())) {
            cur = cur.above();
        }
        // cur is top capacitor; block above should be receiver or extender
        net.minecraft.world.level.block.Block above = level.getBlockState(cur.above()).getBlock();
        return above instanceof ReceiverBlock;
    }

    /** Yaw (degrees) to apply to the model for this role/position. */
    public static int yaw(Level level, BlockPos pos) {
        if (level == null) return 0;
        boolean n = isCap(level, pos.north());
        boolean e = isCap(level, pos.east());
        boolean s = isCap(level, pos.south());
        boolean w = isCap(level, pos.west());

        boolean hasUp = isCap(level, pos.above());
        boolean hasDown = isCap(level, pos.below());
        boolean middleLayer = hasUp && hasDown;
        // corner yaw: model is NE. NW and SE are correct; NE and SW swapped.
        if (middleLayer) {
            // middle layer: swapped SW<->NW and SE<->NE
            if (n && e && !s && !w) return 270 + 180; // NE (was SE)
            if (e && s && !n && !w) return 270 + 90;  // SE (was NE)
            if (s && w && !n && !e) return 270;       // SW (was NW)
            if (w && n && !e && !s) return 270 + 270; // NW (was SW)
        }
        if (n && e && !s && !w) return 180; // NE
        if (e && s && !n && !w) return 90;  // SE
        if (s && w && !n && !e) return 0;   // SW
        if (w && n && !e && !s) return 270; // NW

        // edge-middle: face the open (missing) side
        int missing = (!n?1:0)+(!e?1:0)+(!s?1:0)+(!w?1:0);
        if (missing == 1) {
            if (!n) return 0;
            if (!e) return 270; // east/west straight parts swapped
            if (!s) return 180;
            if (!w) return 90;
        }

        // straight line (two opposite neighbors)
        if (n && s && !e && !w) return 0; // NS line
        if (e && w && !n && !s) return 90; // EW line
        // single neighbor
        if (n && !e && !s && !w) return 0;
        if (e && !n && !s && !w) return 270;
        if (s && !n && !e && !w) return 180;
        if (w && !n && !e && !s) return 90;

        return 0;
    }

    /** True when this block needs a vertical mirror (top-to-bottom flip) of its model. */
    public static boolean mirror(Level level, BlockPos pos) {
        if (level == null) return false;
        boolean hasUp = isCap(level, pos.above());
        boolean hasDown = isCap(level, pos.below());
        boolean oneHigh = !hasUp && !hasDown;
        if (oneHigh) return false;
        boolean bottomCap = hasUp && !hasDown;  // bottom layer of a multi-high structure
        return bottomCap;
    }

    /** Pitch (X rotation, degrees) for middle-layer corners - disabled (using roll instead). */
    public static int pitch(Level level, BlockPos pos) {
        return 0;
    }

    /** Roll (Z rotation, degrees) for middle-layer corners. */
    public static int roll(Level level, BlockPos pos) {
        if (level == null) return 0;
        boolean hasUp = isCap(level, pos.above());
        boolean hasDown = isCap(level, pos.below());
        boolean middleLayer = hasUp && hasDown;
        if (!middleLayer) return 0;
        boolean n = isCap(level, pos.north());
        boolean e = isCap(level, pos.east());
        boolean s = isCap(level, pos.south());
        boolean w = isCap(level, pos.west());
        boolean cornerNE = n && e && !s && !w;
        boolean cornerES = e && s && !n && !w;
        boolean cornerSW = s && w && !n && !e;
        boolean cornerWN = w && n && !e && !s;
        if (cornerNE || cornerES || cornerSW || cornerWN) {
            return 90;
        }
        return 0;
    }
}
