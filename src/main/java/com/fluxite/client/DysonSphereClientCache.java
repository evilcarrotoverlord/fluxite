package com.fluxite.client;

import com.fluxite.data.CubeGrid;
import com.fluxite.data.SailMoveTask;
import com.fluxite.data.SpherePixel;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Client mirror of the sphere grid, colours, sun size and in-flight sail moves. */
public final class DysonSphereClientCache {
    private static volatile SpherePixel[][] grid = emptyGrid();
    private static volatile int gridSize = 16;
    private static volatile Map<UUID, Integer> colors = Collections.emptyMap();
    private static volatile Map<UUID, String> names = Collections.emptyMap();
    private static volatile float sunSizeMultiplier = 1.0f;
    private static volatile List<SailMoveTask> moves = Collections.emptyList();

    /** Structure-move routes by (packedSrc << 32 | packedDst), cleared on every sync. The world
     *  renderer and GUI cube ask per frame; the route only changes when the grid does (which
     *  always arrives as a fresh sync with fresh task objects). Copy-on-write: update() runs on
     *  the network thread, reads on the render thread. */
    private static volatile Map<Long, int[]> structurePaths = Collections.emptyMap();

    private DysonSphereClientCache() {}

    public static void update(SpherePixel[][] newGrid, Map<UUID, Integer> newColors, Map<UUID, String> newNames, float sunSize, int newGridSize, List<SailMoveTask> newMoves) {
        grid = newGrid;
        gridSize = newGridSize;
        colors = newColors;
        names = newNames;
        sunSizeMultiplier = sunSize;
        moves = new ArrayList<>(newMoves);
        structurePaths = Collections.emptyMap();
    }

    public static float sunSizeMultiplier() {
        return sunSizeMultiplier;
    }

    /** Sphere pixels per face edge the last sync carried. */
    public static int gridSize() {
        return gridSize;
    }

    /** In-flight sail moves (dots flying on the sun), read-only snapshot. */
    public static List<SailMoveTask> moves() {
        return moves;
    }

    /** True when a sail move is currently working this pixel, i.e. it is locked. */
    public static boolean isPixelLocked(int face, int index) {
        for (SailMoveTask task : moves) {
            if (task.touchesPixel(face, index)) return true;
        }
        return false;
    }

    /** True when a completed dyson frame is being carried off this pixel by a structure move
     *  (its cell renders as the shifting structure instead of the stationary one). */
    public static boolean isBeingStructureMovedFrom(int face, int index) {
        for (SailMoveTask task : moves) {
            if (task.structure && task.srcFace == face && task.srcPixel == index) return true;
        }
        return false;
    }

    /** True when any move (sail or structure) is currently using this pixel as src or dst. */
    public static boolean isBeingMoved(int face, int index) {
        for (SailMoveTask task : moves) {
            if ((task.srcFace == face && task.srcPixel == index)
                    || (task.dstFace == face && task.dstPixel == index)) return true;
        }
        return false;
    }

    /** In-flight sail-move dots for the GUI cube: {face, index, rgb, alpha}. */
    public static List<int[]> movingSailDots(float gameTimeT) {
        List<int[]> out = new ArrayList<>();
        for (SailMoveTask task : moves) {
            if (task.structure || task.dotCount <= 0 || task.durationTicks <= 0) continue;
            int area = gridSize * gridSize;
            int[] path = CubeGrid.of(gridSize).path(task.srcFace, task.srcPixel, task.dstFace, task.dstPixel,
                    DysonSphereClientCache::isEmpty);
            if (path == null || path.length < 2) path = new int[]{
                    task.srcFace * area + task.srcPixel,
                    task.dstFace * area + task.dstPixel
            };
            int steps = path.length - 1;
            int rgb = colorOf(task.owner) & 0xFFFFFF;
            for (int i = 0; i < task.dotCount; i++) {
                float launchedAt = SailMoveTask.launchTick(task.waveStartTick, i, task.durationTicks);
                float flown = (gameTimeT - launchedAt) / (float) task.durationTicks;
                if (flown < 0f || flown > 1f) continue;
                float scaled = flown * steps;
                int step = Mth.clamp((int) scaled, 0, steps - 1);
                int id = path[Math.min(step + (scaled - step >= 0.5f ? 1 : 0), steps)];
                out.add(new int[]{id / area, id % area, rgb, 220});
            }
        }
        return out;
    }

    /** Cached cube-BFS route for one structure move (null when unreachable — also cached).
     *  Routes only depend on grid occupancy, which changes exclusively via {@link #update}. */
    public static int[] structurePath(SailMoveTask task) {
        int area = gridSize * gridSize;
        long key = ((long) (task.srcFace * area + task.srcPixel) << 32)
                | (task.dstFace * area + task.dstPixel);
        Map<Long, int[]> cache = structurePaths;
        if (cache.containsKey(key)) return cache.get(key);
        int[] path = CubeGrid.of(gridSize).path(task.srcFace, task.srcPixel,
                task.dstFace, task.dstPixel, DysonSphereClientCache::isEmpty);
        Map<Long, int[]> updated = new java.util.HashMap<>(cache);
        updated.put(key, path);
        structurePaths = updated;
        return path;
    }

    /** The cells every in-flight structure move currently straddles, for the GUI cube to animate
     *  along with the world's folded frame. Each entry is {packedFrom, packedTo, rgb, alphaFrom,
     *  alphaTo}: the two adjacent path cells of the move's current leg, weighted by how far the
     *  frame has slid between them (weights sum to 255, so the frame reads as one cell bleeding
     *  across the shared edge - which wraps onto another face at a cube edge). Packed ids are
     *  (face * area + index). Empty when no structure move is mid-flight. */
    public static List<int[]> movingStructureCells(float gameTimeT) {
        List<int[]> out = new ArrayList<>();
        for (SailMoveTask task : moves) {
            if (!task.structure || task.durationTicks <= 0) continue;
            float p = Mth.clamp((gameTimeT - task.waveStartTick) / (float) task.durationTicks, 0f, 1f);
            if (p <= 0f || p >= 1f) continue;
            int[] path = structurePath(task);
            if (path == null || path.length < 2) continue;
            int steps = path.length - 1;
            float scaled = p * steps;
            int step = Mth.clamp((int) scaled, 0, steps - 1);
            float t = scaled - step;
            out.add(new int[]{path[step], path[step + 1],
                    colorOf(task.owner) & 0xFFFFFF,
                    Math.round((1f - t) * 255f), Math.round(t * 255f)});
        }
        return out;
    }

    /** The whole cached grid, so client-side code can run the same whole-sphere queries the server
     *  does (see DysonSphereSavedData.laserPoolFor) instead of approximating from per-face
     *  lookups. Read-only: callers must not mutate it. */
    public static SpherePixel[][] grid() {
        return grid;
    }

    public static SpherePixel pixel(int face, int index) {
        if (face < 0 || face >= 6 || index < 0) return EMPTY_PIXEL;
        SpherePixel[] facePixels = grid[face];
        if (facePixels == null || index >= facePixels.length) return EMPTY_PIXEL;
        SpherePixel p = facePixels[index];
        return p != null ? p : EMPTY_PIXEL;
    }

    /** One face's pixel array (shared helper for neighbour scans like connection bonuses). */
    public static SpherePixel[] pixels(int face) {
        if (face < 0 || face >= 6) return EMPTY_FACE;
        SpherePixel[] facePixels = grid[face];
        return facePixels != null ? facePixels : EMPTY_FACE;
    }

    /** True when a pixel is unoccupied (no sails, no frames, no owner) - a dyson frame may slide
     *  over / land on it. Mirrors the server's rule exactly. */
    public static boolean isEmpty(int face, int index) {
        SpherePixel p = pixel(face, index);
        return p.sailCount == 0 && p.frameCount == 0 && p.owner == null;
    }

    /** Packed ids of every cell an in-flight structure move is travelling through (its cube-BFS
     *  route, src to dst inclusive). These are reserved: a new move must never be aimed onto a cell
     *  a flying frame is about to cross, or the two frames would collide mid-flight. */
    public static Set<Integer> structurePathCells() {
        Set<Integer> out = new HashSet<>();
        for (SailMoveTask task : moves) {
            if (!task.structure || task.durationTicks <= 0) continue;
            int[] path = structurePath(task);
            if (path == null) continue;
            for (int id : path) out.add(id);
        }
        return out;
    }

    /** Every pixel a completed dyson frame at (srcFace, srcIndex) may move to: all cells the cube
     *  BFS can reach across the six faces without crossing an occupied pixel, minus the cells any
     *  in-flight structure move is currently travelling through. Packed ids are
     *  (face * area + index) where area = gridSize * gridSize. */
    public static Set<Integer> reachableMoveTargets(int srcFace, int srcIndex) {
        if (srcFace < 0 || srcFace >= 6 || srcIndex < 0) return Collections.emptySet();
        Set<Integer> reserved = structurePathCells();
        int area = gridSize * gridSize;
        return CubeGrid.of(gridSize).reachableCells(srcFace, srcIndex,
                (f, i) -> !reserved.contains(f * area + i) && isEmpty(f, i));
    }

    /** True when dst is a valid, path-reachable landing spot for a frame moving from src - never a
     *  cell another in-flight structure move is crossing. */
    public static boolean isReachableMoveTarget(int srcFace, int srcIndex, int dstFace, int dstIndex) {
        if (srcFace < 0 || srcFace >= 6 || srcIndex < 0) return false;
        Set<Integer> reserved = structurePathCells();
        int area = gridSize * gridSize;
        return CubeGrid.of(gridSize).isReachable(srcFace, srcIndex, dstFace, dstIndex,
                (f, i) -> !reserved.contains(f * area + i) && isEmpty(f, i));
    }

    public static int colorOf(UUID owner) {
        if (owner == null) return 0xFFFFFF;
        return colors.getOrDefault(owner, 0xFFFFFF);
    }

    /** The owning player's name for a pixel's owner UUID, or null when unknown. */
    public static String nameOf(UUID owner) {
        if (owner == null) return null;
        return names.get(owner);
    }

    /** Immediate client-side update for one player's colour - lets the Railgun GUI's colour
     *  selector respond on click instead of waiting for the next sphere broadcast. */
    public static void setColor(UUID owner, int rgb) {
        Map<UUID, Integer> updated = new java.util.HashMap<>(colors);
        updated.put(owner, rgb);
        colors = updated;
    }

    private static final SpherePixel EMPTY_PIXEL = new SpherePixel();

    private static final SpherePixel[] EMPTY_FACE = new SpherePixel[0];

    private static SpherePixel[][] emptyGrid() {
        SpherePixel[][] g = new SpherePixel[6][256];
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < 256; j++) g[i][j] = new SpherePixel();
        }
        return g;
    }
}
