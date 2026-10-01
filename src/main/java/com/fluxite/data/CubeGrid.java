package com.fluxite.data;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;

/** Cube-surface adjacency for the dyson sphere grid: which (face, index) cells touch which,
 *  including across cube edges. Built purely from the same face-origin/edge layout the sky renderer
 *  uses, so the neighbour table never disagrees with what is drawn.
 *
 *  Rather than hand-deriving the 12 cube-edge rules, two cells are considered adjacent iff their
 *  unit-cube corner sets share exactly two corner points - i.e. they share a full edge segment. A
 *  cube vertex is the corner of up to three cells that touch only at that single point, so the
 *  two-corner test alone correctly separates edge neighbours from corner-touching ones.
 *
 *  The BFS here is the single source of truth for "where can a dyson frame slide?" on both the
 *  server (DysonSphereSavedData#startSailMove) and the client (RailgunScreen's cube highlight):
 *  a frame may travel to any cell reachable through unoccupied cells, in any direction, including
 *  wrapping around a face edge. */
public final class CubeGrid {

    private static final Map<Integer, CubeGrid> CACHE = new HashMap<>();

    /** The cube's six faces in the picker/renderer order: 0 = +Z, 1 = -Z, 2 = +X, 3 = -X,
     *  4 = +Y, 5 = -Y. Entries are in units of half the cube's edge (the cube spans -1..1 per
     *  axis): the (u=0, v=0) corner plus the edge vectors that walk u across and v down a face.
     *  Must stay byte-for-byte in step with DysonSphereRenderer#FACE_ORIGIN/U/V. */
    private static final FixedVec[] ORIGIN = {
            new FixedVec(-1, 1, 1),   // +Z
            new FixedVec(1, 1, -1),   // -Z
            new FixedVec(1, 1, 1),    // +X
            new FixedVec(-1, 1, -1),  // -X
            new FixedVec(-1, 1, -1),  // +Y
            new FixedVec(-1, -1, 1),  // -Y
    };
    private static final FixedVec[] U = {
            new FixedVec(2, 0, 0), new FixedVec(-2, 0, 0), new FixedVec(0, 0, -2),
            new FixedVec(0, 0, 2), new FixedVec(2, 0, 0), new FixedVec(2, 0, 0),
    };
    private static final FixedVec[] V = {
            new FixedVec(0, -2, 0), new FixedVec(0, -2, 0), new FixedVec(0, -2, 0),
            new FixedVec(0, -2, 0), new FixedVec(0, 0, 2), new FixedVec(0, 0, -2),
    };

    private final int gridSize;
    private final int[][] neighbors;
    /** Per-cell cross-cube-edge neighbours, cells*4 (edge N/S/W/E = 0/1/2/3): packed id of the
     *  cell across that shared cube edge, or -1 when the cell isn't on it. Pure geometry, built
     *  once per gridSize — the renderer's per-frame cross-edge scoring becomes a table lookup. */
    private final int[] crossFace;

    /** Edge ids for {@link #crossFaceNeighbor}: N/S/W/E. */
    public static final int EDGE_NORTH = 0, EDGE_SOUTH = 1, EDGE_WEST = 2, EDGE_EAST = 3;

    private CubeGrid(int gridSize) {
        this.gridSize = gridSize;
        this.neighbors = buildNeighbors(gridSize);
        this.crossFace = buildCrossFace(gridSize, neighbors);
    }

    public static CubeGrid of(int gridSize) {
        if (gridSize < 1) gridSize = 1;
        return CACHE.computeIfAbsent(gridSize, CubeGrid::new);
    }

    /** Packed cell id = face * area + index (index = row * gridSize + col). */
    private static int cellId(int gridSize, int face, int index) {
        return face * gridSize * gridSize + index;
    }

    /** A unit-cube corner point of cell (col,row), scaled to whole integers (scale = gridSize,
     *  so each cell is one unit wide and corners are exact). */
    private static long cornerKey(int gridSize, int face, int col, int row) {
        FixedVec o = ORIGIN[face];
        FixedVec u = U[face];
        FixedVec v = V[face];
        int x = o.x * gridSize + u.x * col + v.x * row;
        int y = o.y * gridSize + u.y * col + v.y * row;
        int z = o.z * gridSize + u.z * col + v.z * row;
        int bias = gridSize * 2 + 1;
        return (long) (x + bias) << 32 | (long) (y + bias) << 16 | (z + bias);
    }

    /** Cell centre, doubled to whole integers (avoids fractions: true centre is this / 2). */
    private static int[] center2x(int gridSize, int face, int col, int row) {
        FixedVec o = ORIGIN[face], u = U[face], v = V[face];
        return new int[]{
                2 * o.x * gridSize + 2 * u.x * col + 2 * v.x * row + u.x + v.x,
                2 * o.y * gridSize + 2 * u.y * col + 2 * v.y * row + u.y + v.y,
                2 * o.z * gridSize + 2 * u.z * col + 2 * v.z * row + u.z + v.z};
    }

    private static int[][] buildNeighbors(int gridSize) {
        int area = gridSize * gridSize;
        int cells = 6 * area;
        int[][] out = new int[cells][];

        // corner point -> every cell that touches it
        Map<Long, List<Integer>> cornerOwner = new HashMap<>();
        for (int face = 0; face < 6; face++) {
            for (int row = 0; row < gridSize; row++) {
                for (int col = 0; col < gridSize; col++) {
                    int id = cellId(gridSize, face, row * gridSize + col);
                    for (int dc = 0; dc <= 1; dc++) {
                        for (int dr = 0; dr <= 1; dr++) {
                            cornerOwner.computeIfAbsent(
                                    cornerKey(gridSize, face, col + dc, row + dr),
                                    k -> new ArrayList<>()).add(id);
                        }
                    }
                }
            }
        }

        // Two cells are neighbours iff they share exactly two corner points (a full edge).
        for (int face = 0; face < 6; face++) {
            for (int row = 0; row < gridSize; row++) {
                for (int col = 0; col < gridSize; col++) {
                    int id = cellId(gridSize, face, row * gridSize + col);
                    Set<Integer> shared = new HashSet<>();
                    for (int dc = 0; dc <= 1; dc++) {
                        for (int dr = 0; dr <= 1; dr++) {
                            for (int other : cornerOwner.get(cornerKey(gridSize, face, col + dc, row + dr))) {
                                if (other != id && sharesTwoCorners(gridSize, id, other)) {
                                    shared.add(other);
                                }
                            }
                        }
                    }
                    int[] nbrs = new int[shared.size()];
                    int i = 0;
                    for (int n : shared) nbrs[i++] = n;
                    out[id] = nbrs;
                }
            }
        }
        return out;
    }

    private static boolean sharesTwoCorners(int gridSize, int a, int b) {
        int area = gridSize * gridSize;
        int fa = a / area, ia = a % area;
        int fb = b / area, ib = b % area;
        int c1 = ia % gridSize, r1 = ia / gridSize;
        int c2 = ib % gridSize, r2 = ib / gridSize;

        int count = 0;
        for (int da = 1; da <= 2; da++) {
            for (int ra = 1; ra <= 2; ra++) {
                for (int db = 1; db <= 2; db++) {
                    for (int rb = 1; rb <= 2; rb++) {
                        if (cornerKey(gridSize, fa, c1 + da - 1, r1 + ra - 1)
                                == cornerKey(gridSize, fb, c2 + db - 1, r2 + rb - 1)) {
                            count++;
                        }
                    }
                }
            }
        }
        return count == 2;
    }

    /** Cross-edge table: for every cell sitting on a face edge, the neighbour across the shared
     *  cube edge in that direction (same "farthest along the face axis" rule the renderer used
     *  to score candidates per frame). Corners fill two entries. */
    private static int[] buildCrossFace(int gridSize, int[][] neighbors) {
        int area = gridSize * gridSize;
        int[] out = new int[6 * area * 4];
        java.util.Arrays.fill(out, -1);
        // edge -> (dirU, dirV): N (row 0), S (row n-1), W (col 0), E (col n-1).
        int[][] dirs = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int face = 0; face < 6; face++) {
            for (int row = 0; row < gridSize; row++) {
                for (int col = 0; col < gridSize; col++) {
                    int id = cellId(gridSize, face, row * gridSize + col);
                    int[] src = center2x(gridSize, face, col, row);
                    FixedVec uAxis = U[face], vAxis = V[face];
                    for (int edge = 0; edge < 4; edge++) {
                        boolean onEdge = edge == EDGE_NORTH ? row == 0
                                : edge == EDGE_SOUTH ? row == gridSize - 1
                                : edge == EDGE_WEST ? col == 0 : col == gridSize - 1;
                        if (!onEdge) continue;
                        int dirU = dirs[edge][0], dirV = dirs[edge][1];
                        int best = -1;
                        int bestScore = Integer.MIN_VALUE;
                        for (int nb : neighbors[id]) {
                            int nbFace = nb / area;
                            if (nbFace == face) continue;
                            int nbIndex = nb % area;
                            int[] nc = center2x(gridSize, nbFace, nbIndex % gridSize, nbIndex / gridSize);
                            int dx = nc[0] - src[0], dy = nc[1] - src[1], dz = nc[2] - src[2];
                            int score = dirU * (dx * uAxis.x + dy * uAxis.y + dz * uAxis.z)
                                    + dirV * (dx * vAxis.x + dy * vAxis.y + dz * vAxis.z);
                            if (score > bestScore) {
                                bestScore = score;
                                best = nb;
                            }
                        }
                        out[id * 4 + edge] = best;
                    }
                }
            }
        }
        return out;
    }

    /** Packed id of the cell across the shared cube edge in the given EDGE_* direction, or -1
     *  when (face, index) isn't on that edge. */
    public int crossFaceNeighbor(int face, int index, int edge) {
        int area = gridSize * gridSize;
        if (face < 0 || face >= 6 || index < 0 || index >= area || edge < 0 || edge > 3) return -1;
        return crossFace[(face * area + index) * 4 + edge];
    }

    /** The packed ids of every cell adjacent to (face, index): in-plane, same-face neighbours plus
     *  the single cell across a touched cube edge when the cell sits on that edge. Returned ids are
     *  packed like {@link #cellId cellId(gridSize, face, index)}. */
    public int[] neighborsOf(int face, int index) {
        return neighbors[cellId(gridSize, face, index)];
    }

    /** All cells reachable from {@code src} by stepping through unoccupied cells ({@code free}
     *  fails on walls / the destination cannot cross them). The source itself is never returned.
     *  Returned ids are packed like {@link #cellId cellId(gridSize, face, index)}. */
    public Set<Integer> reachableCells(int srcFace, int srcIndex, BiPredicate<Integer, Integer> free) {
        int area = gridSize * gridSize;
        int src = cellId(gridSize, srcFace, srcIndex);
        Set<Integer> visited = new HashSet<>();
        Deque<Integer> queue = new ArrayDeque<>();
        visited.add(src);
        queue.add(src);
        while (!queue.isEmpty()) {
            int id = queue.poll();
            for (int nb : neighbors[id]) {
                if (visited.contains(nb)) continue;
                int f = nb / area, i = nb % area;
                if (!free.test(f, i)) continue;
                visited.add(nb);
                queue.add(nb);
            }
        }
        visited.remove(src);
        return visited;
    }

    /** True when {@code dst} is reachable from {@code src} through unoccupied cells only. */
    public boolean isReachable(int srcFace, int srcIndex, int dstFace, int dstIndex,
                               BiPredicate<Integer, Integer> free) {
        int area = gridSize * gridSize;
        int src = cellId(gridSize, srcFace, srcIndex);
        int dst = cellId(gridSize, dstFace, dstIndex);
        if (src == dst) return true;
        if (!free.test(dstFace, dstIndex)) return false;
        Set<Integer> visited = new HashSet<>();
        Deque<Integer> queue = new ArrayDeque<>();
        visited.add(src);
        queue.add(src);
        while (!queue.isEmpty()) {
            int id = queue.poll();
            for (int nb : neighbors[id]) {
                if (!visited.add(nb)) continue;
                int f = nb / area, i = nb % area;
                if (!free.test(f, i)) continue;
                if (nb == dst) return true;
                queue.add(nb);
            }
        }
        return false;
    }

    /** The shortest cell-by-cell route from src to dst that never steps on an occupied pixel, or
     *  {@code null} when unreachable. Returned ids are packed like {@link #cellId} and start at
     *  src, end at dst. Used by the renderer so an in-flight frame follows the path instead of
     *  skimming straight over occupied cells between a non-adjacent src and dst. */
    public int[] path(int srcFace, int srcIndex, int dstFace, int dstIndex,
                      BiPredicate<Integer, Integer> free) {
        int area = gridSize * gridSize;
        int src = cellId(gridSize, srcFace, srcIndex);
        int dst = cellId(gridSize, dstFace, dstIndex);
        if (src == dst) return new int[]{src};
        if (!free.test(dstFace, dstIndex)) return null;

        int cells = 6 * area;
        int[] parent = new int[cells];
        java.util.Arrays.fill(parent, -1);
        Deque<Integer> queue = new ArrayDeque<>();
        parent[src] = src;
        queue.add(src);
        while (!queue.isEmpty()) {
            int id = queue.poll();
            if (id == dst) break;
            for (int nb : neighbors[id]) {
                if (parent[nb] != -1) continue;
                int f = nb / area, i = nb % area;
                if (nb != src && !free.test(f, i)) continue;
                parent[nb] = id;
                queue.add(nb);
            }
        }
        if (parent[dst] == -1) return null;

        List<Integer> chain = new ArrayList<>();
        for (int id = dst; id != src; id = parent[id]) chain.add(id);
        chain.add(src);
        int len = chain.size();
        int[] out = new int[len];
        for (int i = 0; i < len; i++) out[i] = chain.get(len - 1 - i);
        return out;
    }

    /** Integer cube corner (fixed scale, see {@link #cornerKey}). */
    private record FixedVec(int x, int y, int z) {}
}