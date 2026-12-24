package com.fluxite.client.gui;

import com.fluxite.FluxiteMod;
import com.fluxite.client.DysonSphereClientCache;
import com.fluxite.client.DysonSphereRenderer;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.SpherePixel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** The Railgun GUI's spinning cube pixel picker: 6 faces of gridSize x gridSize cells mapping 1:1
 *  onto DysonSphereSavedData's grid[face], over a smaller inner cube textured with the
 *  vanilla sun graphic. Drag to spin, click a cell on a face turned toward you to target it.
 *
 *  Orientation is a single accumulated quaternion, not yaw/pitch: each drag rotates about the
 *  screen's own axes, so dragging feels the same however the cube is currently turned. Render
 *  and hit-testing share the same "orientation * facePlacement" quaternion and projection, so
 *  a click can only land where it visually looks like it landed. */
public class SphereCubeWidget {

    public interface TargetSelectListener {
        void onSelect(int face, int pixel);
    }

    private static final ResourceLocation DYSON_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/dyson.png");
    private static final ResourceLocation SAIL_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/swarm.png");
    private static final ResourceLocation SUN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/sun.png");

    /** Render-space units per face edge; only affects how finely the gridlines are drawn. */
    private static final int LOCAL_RES = 64;
    private static final float INNER_CUBE_SCALE = 0.72f;

    private static final float ROTATE_SENSITIVITY = 0.6f;
    private static final double CLICK_MOVE_THRESHOLD = 4.0;

    /** MMB-drag pans the whole view (pixels, applied to the rendered centre); scroll zooms the
     *  cube between ZOOM_MIN and ZOOM_MAX. All of it lives in this per-screen widget instance,
     *  so closing and reopening the railgun screen resets rotation, pan and zoom to the initial
     *  face - the view is never persisted. */
    private static final float ZOOM_MIN = 0.5f;
    private static final float ZOOM_MAX = 2.5f;
    private static final float ZOOM_STEP = 1.12f;
    private static final int MAX_PAN = 100;

    /** The cube has real depth (+/- radius) while the panel background sits at z=0, so the near
     *  half would be clipped against it - pushing the whole cube forward avoids that. */
    private static final float FORWARD_Z = 80f;

    /** Per-face base rotation, applied before the shared drag orientation.
     *
     *  Derived from the WORLD cube's own face data (DysonSphereRenderer FACE_U / FACE_V /
     *  FACE_NORMAL), not hand-written, so the picker is the same cube the sun and the hologram
     *  draw: same faces on the same sides, same u/v direction inside each face, same row order.
     *
     *  A face's local square (u right, v down, outward normal on +z) is carried onto the cube by
     *  the columns [U/2, V/2, N]. Those world axes are y-up while GuiGraphics is y-down, so each
     *  is passed through Y-flip F; F * [U/2, V/2, N] is a pure rotation (the two reflections
     *  cancel), which is what mulPose needs. */
    private static final Quaternionf[] FACE_PLACEMENT = buildFacePlacement();

    private static Quaternionf[] buildFacePlacement() {
        Quaternionf[] out = new Quaternionf[6];
        for (int face = 0; face < 6; face++) {
            Vector3f u = DysonSphereRenderer.faceU(face).mul(0.5f);
            Vector3f v = DysonSphereRenderer.faceV(face).mul(0.5f);
            Vector3f n = DysonSphereRenderer.faceNormal(face);
            u.y = -u.y;
            v.y = -v.y;
            n.y = -n.y;
            out[face] = new Quaternionf().setFromNormalized(new org.joml.Matrix3f(u, v, n));
        }
        return out;
    }

    /** Opens on the -Z face, upright, turned 35 degrees and tipped to show a sliver of the top
     *  (the old start was an upside-down view that only looked right because of the mirrored layout). */
    private final Quaternionf orientation = new Quaternionf()
            .rotateX((float) Math.toRadians(-20))
            .rotateY((float) Math.toRadians(215));

    /** Camera drift on top of the rotation: translation + scale applied to the cube's rendered
     *  centre/radius, so pan/zoom shift whatever the drag rotation currently shows. */
    private int panX;
    private int panY;
    private float zoom = 1.0f;

    private boolean dragging;
    private boolean panning;
    private double dragTotalDist;

    // 笏笏笏 Public input hooks (screen forwards its own mouse events into these) 笏笏笏笏

    /** Hit box is 2x the drawn radius: rotated corners render out to ~1.45x, so a tight box
     *  leaves face parts near up/down-pointing corners unclickable. Only this gate widens 窶・     *  hit-testing still projects with the drawn radius, so clicks land where they look. */
    private static final int HIT_BOX_SCALE = 2;

    /** The rendered cube's centre after the MMB pan is applied. */
    private int effCX(int centerX) { return centerX + panX; }

    /** The rendered cube's centre after the MMB pan is applied. */
    private int effCY(int centerY) { return centerY + panY; }

    /** The rendered half-edge after the scroll zoom is applied. */
    private int effR(int radius) { return Math.max(4, Math.round(radius * zoom)); }

    public boolean isOver(double mouseX, double mouseY, int centerX, int centerY, int radius) {
        int hit = effR(radius) * HIT_BOX_SCALE;
        int cx = effCX(centerX), cy = effCY(centerY);
        return mouseX >= cx - hit && mouseX <= cx + hit
                && mouseY >= cy - hit && mouseY <= cy + hit;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, int centerX, int centerY, int radius) {
        if (isOver(mouseX, mouseY, centerX, centerY, radius)) {
            if (button == 2) {
                panning = true;
                return true;
            }
            if (button == 0) {
                dragging = true;
                dragTotalDist = 0;
                return true;
            }
        }
        return false;
    }

    public boolean mouseScrolled(double delta) {
        if (delta == 0) return false;
        zoom = Mth.clamp(delta > 0 ? zoom * ZOOM_STEP : zoom / ZOOM_STEP, ZOOM_MIN, ZOOM_MAX);
        return true;
    }

    public boolean mouseDragged(double dx, double dy, int centerX, int centerY, int radius) {
        if (panning) {
            panX = Mth.clamp(panX + (int) Math.round(dx), -MAX_PAN, MAX_PAN);
            panY = Mth.clamp(panY + (int) Math.round(dy), -MAX_PAN, MAX_PAN);
            return true;
        }
        if (!dragging) return false;

        // Rotations are about fixed WORLD axes and pre-multiplied onto the accumulated
        // orientation, so "drag right/down" means the same on screen however the cube is turned.
        // Vertical drag is negated: screen Y grows downward, but +rotation about world X tips the
        // near face's top edge away from the camera.
        float yawRad = (float) Math.toRadians(dx * ROTATE_SENSITIVITY);
        float pitchRad = (float) Math.toRadians(-dy * ROTATE_SENSITIVITY);
        Quaternionf delta = new Quaternionf().rotateY(yawRad).rotateX(pitchRad);
        delta.mul(orientation, orientation);
        orientation.normalize();

        dragTotalDist += Math.abs(dx) + Math.abs(dy);
        return true;
    }

    public boolean mouseReleased(double mouseX, double mouseY, int centerX, int centerY, int radius, TargetSelectListener listener) {
        if (panning) {
            panning = false;
            return true;
        }
        if (!dragging) return false;
        dragging = false;
        if (dragTotalDist < CLICK_MOVE_THRESHOLD) {
            int[] hit = hitTest(mouseX, mouseY, centerX, centerY, radius);
            if (hit != null) {
                listener.onSelect(hit[0], hit[1]);
                return true;
            }
        }
        return false;
    }

    // 笏笏笏 Rendering 笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏笏

public void render(GuiGraphics g, int centerX, int centerY, int radius, int mouseX, int mouseY,
                    int myTargetFace, int myTargetPixel, int[] moveSource, float gameTimeT) {
        int[] hover = isOver(mouseX, mouseY, centerX, centerY, radius)
                ? hitTest(mouseX, mouseY, centerX, centerY, radius) : null;

        // A completed dyson frame may slide to any pixel the cube BFS can reach through unoccupied
        // cells - compute that set once per frame so every face's grid highlights agree with it.
        Set<Integer> reachable = (moveSource != null && moveSource.length == 2)
                ? DysonSphereClientCache.reachableMoveTargets(moveSource[0], moveSource[1])
                : Collections.emptySet();

        // Cells in-flight structure frames currently straddle, so the GUI cube animates the same
        // slides the world renderer draws (computed once per frame, not per face).
        List<int[]> movingCells = DysonSphereClientCache.movingStructureCells(gameTimeT);

        int innerRadius = Math.round(effR(radius) * INNER_CUBE_SCALE);
        for (int face = 0; face < 6; face++) {
            Quaternionf combined = new Quaternionf(orientation).mul(FACE_PLACEMENT[face]);
            if (!facesCamera(combined)) continue;
            renderInnerFace(g, combined, effCX(centerX), effCY(centerY), innerRadius);
        }

        for (int face = 0; face < 6; face++) {
            Quaternionf combined = new Quaternionf(orientation).mul(FACE_PLACEMENT[face]);
            if (!facesCamera(combined)) continue;
            renderGridFace(g, combined, face, effCX(centerX), effCY(centerY), effR(radius), myTargetFace, myTargetPixel, hover, moveSource, reachable, movingCells, gameTimeT);
        }
    }

    private static boolean facesCamera(Quaternionf combined) {
        Vector3f normal = combined.transform(new Vector3f(0f, 0f, 1f));
        // Keep a face for as long as it truly faces the viewer: any positive z-component. A face
        // that has turned edge-on or past it is invisible anyway (zero-area sliver), so culling
        // exactly at the edge can't hide a still-visible side.
        return normal.z > 0f;
    }

    /** Side faces (0..3) are flipped vertically relative to the world's V direction. */
    private static boolean isSideFace(int face) {
        return face < 4;
    }

    /** The cell under the mouse on a camera-facing face, or null. Shared by render()'s hover
     *  highlight and the screen's hover tooltip so they can't disagree about the cursor. */
    public int[] hoveredCell(double mouseX, double mouseY, int centerX, int centerY, int radius) {
        if (!isOver(mouseX, mouseY, centerX, centerY, radius)) return null;
        return hitTest(mouseX, mouseY, centerX, centerY, radius);
    }

    private void renderInnerFace(GuiGraphics g, Quaternionf combined, int centerX, int centerY, int radius) {
        g.pose().pushPose();
        g.pose().translate(centerX, centerY, FORWARD_Z);
        g.pose().scale(radius, radius, radius);
        g.pose().mulPose(combined);
        g.pose().translate(-1f, -1f, 1f);
        g.blit(SUN_TEXTURE, 0, 0, 0, 0, 2, 2, 2, 2);
        g.pose().popPose();
    }

    private void renderGridFace(GuiGraphics g, Quaternionf combined, int face, int centerX, int centerY, int radius,
                                 int myTargetFace, int myTargetPixel, int[] hover, int[] moveSource,
                                 Set<Integer> reachable, List<int[]> movingCells, float gameTimeT) {
        g.pose().pushPose();
        g.pose().translate(centerX, centerY, FORWARD_Z);
        g.pose().scale(radius, radius, radius);
        g.pose().mulPose(combined);
        g.pose().translate(-1f, -1f, 1f);
        g.pose().scale(2f / LOCAL_RES, 2f / LOCAL_RES, 1f);

        // Grid is pure lines now - no background texture, the inner sun cube shows through.
        int n = DysonSphereClientCache.gridSize();
        int cellRes = LOCAL_RES / n;
        for (int i = 0; i <= n; i++) {
            int p = (i == n) ? LOCAL_RES - 1 : i * LOCAL_RES / n;
            g.fill(p, 0, p + 1, LOCAL_RES, 0x66FFFFFF);
            g.fill(0, p, LOCAL_RES, p + 1, 0x66FFFFFF);
        }

        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();
        for (int row = 0; row < n; row++) {
            for (int col = 0; col < n; col++) {
                int dataRow = row;
                int index = dataRow * n + col;
                // A moving pixel renders as the animated move instead (sail dots or structure slide).
                if (DysonSphereClientCache.isBeingMoved(face, index)) continue;
                SpherePixel pixel = DysonSphereClientCache.pixel(face, index);
                if (pixel.sailCount <= 0 || pixel.owner == null) continue;
                blitCellTile(g, face, index, col, row, n, pixel, sailsPerPixel, framesPerPixel);
            }
        }

        int[] src = (moveSource != null && moveSource.length == 2) ? moveSource : null;
        if (src != null && src[0] == face) {
            int sc = src[1] % n;
            int sr = (src[1] / n);
            fillCell(g, sc, sr, n, 0xFF66FF88);
        }
        if (face == myTargetFace && myTargetPixel >= 0) {
            int tc = myTargetPixel % n;
            int tr = (myTargetPixel / n);
            fillCell(g, tc, tr, n, 0xAAFFFFFF);
        }
        // Every reachable pixel a slide is allowed to land on: translucent fill so the occupied
        // frames blotted out by the BFS sit in dark contrast inside the reachable region.
        Set<Integer> reachIds = reachable;
        if (!reachIds.isEmpty() && src != null) {
            for (int index : reachIds) {
                if (index / (n * n) != face) continue;
                int i = index % (n * n);
                boolean hovered = hover != null && hover[0] == face && hover[1] == i;
                int rc = i % n;
                int rr = (i / n);
                fillCell(g, rc, rr, n, hovered ? 0x99AAFF88 : 0x44336622);
            }
        }
        if (hover != null && hover[0] == face) {
            int hc = hover[1] % n;
            int hr = (hover[1] / n);
            fillCell(g, hc, hr, n, 0x66FFFFFF);
        }

        // In-flight moves animate on the GUI cube (same data as sun/hologram):
        // structure moves = folding mask-0 frame tile; sail moves = owner-tinted dots along route.
        int area = n * n;
        for (int[] m : movingCells) {
            int rgb = m[2];
            if (m[0] / area == face) {
                int idx = m[0] % area;
                int c = idx % n;
                int r = (idx / n);
                blitMovingCell(g, r * n + c, n, rgb, m[3]);
            }
            if (m[1] / area == face) {
                int idx = m[1] % area;
                int c = idx % n;
                int r = (idx / n);
                blitMovingCell(g, r * n + c, n, rgb, m[4]);
            }
        }

        for (int[] d : DysonSphereClientCache.movingSailDots(gameTimeT)) {
            if (d[0] != face) continue;
            int c = d[1] % n;
            int r = (d[1] / n);
            blitMovingDot(g, c, r, n, d[2], d[3]);
        }

        g.pose().popPose();
    }

    /** The in-flight structure frame's tile (the atlas' unconnected mask-0 tile, like the world's
     *  folded cell) on one GUI-grid cell, tinted by the owner and scaled by how far along the leg
     *  the frame has crossed. */
    private static void blitMovingCell(GuiGraphics g, int index, int n, int rgb, int alpha) {
        int col = index % n, row = index / n;
        int x0 = col * LOCAL_RES / n;
        int y0 = row * LOCAL_RES / n;
        int x1 = (col + 1) * LOCAL_RES / n;
        int y1 = (row + 1) * LOCAL_RES / n;
        float[] uv = new float[4];
        DysonSphereRenderer.dysonTileUv(0, uv);
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float gr = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;
        g.setColor(r, gr, b, alpha / 255f);
        g.blit(DYSON_TEXTURE, x0, y0, x1 - x0, y1 - y0,
                uv[0] * 64f, uv[1] * 64f, 16, 16, 64, 64);
        g.setColor(1f, 1f, 1f, 1f);
    }

    private static void blitMovingDot(GuiGraphics g, int col, int row, int n, int rgb, int alpha) {
        int x0 = col * LOCAL_RES / n;
        int y0 = row * LOCAL_RES / n;
        int x1 = (col + 1) * LOCAL_RES / n;
        int y1 = (row + 1) * LOCAL_RES / n;
        int cx = (x0 + x1) / 2;
        int cy = (y0 + y1) / 2;
        int s = Math.max(1, (x1 - x0) / 5);
        int a = Mth.clamp(alpha, 40, 255);
        int argb = (a << 24) | (rgb & 0xFFFFFF);
        g.fill(cx - s, cy - s, cx + s + 1, cy + s + 1, argb);
    }

    private static void fillCell(GuiGraphics g, int col, int row, int n, int argb) {
        int x0 = col * LOCAL_RES / n;
        int y0 = row * LOCAL_RES / n;
        int x1 = (col + 1) * LOCAL_RES / n;
        int y1 = (row + 1) * LOCAL_RES / n;
        g.fill(x0, y0, x1, y1, argb);
    }

    /** Draws one grid cell's dyson/swarm art on the GUI cube, tinted by the owner's colour.
     *  Fully-built cells sample the dyson connection tile matching their live mask (same as the
     *  world renderer, so the menu previews the actual structure); in-progress cells draw the
     *  swarm sprite at an alpha scaled by sail progress. */
    private static void blitCellTile(GuiGraphics g, int face, int index, int col, int row, int n,
                                     SpherePixel pixel,
                                     int sailsPerPixel, int framesPerPixel) {
        int x0 = col * LOCAL_RES / n;
        int y0 = row * LOCAL_RES / n;
        int x1 = (col + 1) * LOCAL_RES / n;
        int y1 = (row + 1) * LOCAL_RES / n;
        int rgb = DysonSphereClientCache.colorOf(pixel.owner) & 0xFFFFFF;
        float r = ((rgb >> 16) & 0xFF) / 255f;
        float gr = ((rgb >> 8) & 0xFF) / 255f;
        float b = (rgb & 0xFF) / 255f;

        if (pixel.isComplete(sailsPerPixel, framesPerPixel)) {
            float[] uv = new float[4];
            DysonSphereRenderer.dysonTileUv(
                    DysonSphereRenderer.dysonMask(n, face, index, pixel.owner,
                            sailsPerPixel, framesPerPixel), uv);
            // Sample the 16x16 dyson tile this mask points at (64px sheet) and stretch it to the cell.
            g.setColor(r, gr, b, 1f);
            g.blit(DYSON_TEXTURE, x0, y0, x1 - x0, y1 - y0, uv[0] * 64f, uv[1] * 64f, 16, 16, 64, 64);
            g.setColor(1f, 1f, 1f, 1f);
        } else {
            float alpha = Mth.clamp(60 + (195 * pixel.sailCount) / sailsPerPixel, 60, 255) / 255f;
            g.setColor(r, gr, b, alpha);
            g.blit(SAIL_TEXTURE, x0, y0, x1 - x0, y1 - y0, 0f, 0f, 16, 16, 16, 16);
            g.setColor(1f, 1f, 1f, 1f);
        }
    }

    // 笏笏笏 Hit-testing (same quaternion + projection formula as render()) 笏笏笏笏笏笏笏笏笏

    /** The cell under the mouse on a camera-facing face, or null. Shared by render()'s hover
     *  highlight, the screen's hover tooltip, and the movement-mode destination picker. */
    public int[] hitTest(double mouseX, double mouseY, int centerX, int centerY, int radius) {
        centerX = effCX(centerX);
        centerY = effCY(centerY);
        radius = effR(radius);
        for (int face = 0; face < 6; face++) {
            Quaternionf combined = new Quaternionf(orientation).mul(FACE_PLACEMENT[face]);
            if (!facesCamera(combined)) continue;

            float[] c00 = project(combined, 0f, 0f, centerX, centerY, radius);
            float[] c10 = project(combined, 1f, 0f, centerX, centerY, radius);
            float[] c01 = project(combined, 0f, 1f, centerX, centerY, radius);

            float edgeUx = c10[0] - c00[0], edgeUy = c10[1] - c00[1];
            float edgeVx = c01[0] - c00[0], edgeVy = c01[1] - c00[1];
            float det = edgeUx * edgeVy - edgeUy * edgeVx;
            if (Math.abs(det) < 1e-4f) continue;

            float px = (float) mouseX - c00[0];
            float py = (float) mouseY - c00[1];
            float u = (px * edgeVy - py * edgeVx) / det;
            float v = (edgeUx * py - edgeUy * px) / det;

            if (u >= 0f && u <= 1f && v >= 0f && v <= 1f) {
                int n = DysonSphereClientCache.gridSize();
                int col = Mth.clamp((int) (u * n), 0, n - 1);
                int screenRow = Mth.clamp((int) (v * n), 0, n - 1);
                int worldRow = screenRow;
                return new int[]{face, worldRow * n + col};
            }
        }
        return null;
    }

    /** Projects a face-local UV (0..1) to screen pixels - the same convention renderGridFace's
     *  pose stack uses (local = u*2-1, v*2-1, z=+1), evaluated on the CPU instead of the GPU.
     *
     *  Y is deliberately not flipped: GuiGraphics already has +Y pointing down the screen and
     *  nothing in render()'s pose chain inverts it. Negating it mirrors every hit-test vertically
     *  against what was drawn, so hovering the visual top of a face hits its bottom row. */
    private static float[] project(Quaternionf combined, float u, float v, int centerX, int centerY, int radius) {
        Vector3f local = new Vector3f(u * 2f - 1f, v * 2f - 1f, 1f);
        Vector3f p = combined.transform(local);
        return new float[]{centerX + radius * p.x, centerY + radius * p.y};
    }
}
