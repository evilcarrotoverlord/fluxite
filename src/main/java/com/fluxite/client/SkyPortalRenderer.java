package com.fluxite.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/** Draws the conjured sky portal: eight frame segments snapping into place in sequence, then the
 *  portal surface fading in over the completed ring, tinted to the firer's network colour.
 *
 *  <h2>Why this is generated rather than loaded from a .geo.json</h2>
 *  <p>An earlier version parsed a GeckoLib model at runtime. That went wrong in five separate ways
 *  before it was abandoned - GeckoLib rotates cubes about a declared pivot rather than their centre,
 *  the four surface panels are large, thin and deliberately overlapping, and every one of those
 *  facts has to be reproduced exactly or the ring renders as a heap of overlapping slabs. Generating
 *  the shape directly makes the octagon exact, keeps the segments in a known order, and removes an
 *  entire class of "why did that segment land there" questions.
 *
 *  <p>Shape is a flat octagonal ring - eight bevelled segments on the circumcircle - with a matching
 *  disc inside it. {@link SkyPortalState#RADIUS} is the ring's outer radius.
 *
 *  <p>Drawn with {@code RenderType.beaconBeam}, whose format carries texture coordinates, so the
 *  model's sheet is still sampled, and which {@code SunBeamRenderHandler} already submits
 *  successfully from a {@code RenderLevelStageEvent} - the property that matters, since the entity
 *  render types compile fine but never reach the GPU from that stage. */
public final class SkyPortalRenderer {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("fluxite", "textures/entity/portal.png");

    /** Texture sheet is 16x16. */
    private static final float TEX = 16.0F;
    /** Frame segments in the ring. Also the pop-in count. */
    private static final int SEGMENTS = 8;
    /** Ticks over which the segments appear. */
    private static final int FRAME_TICKS = 16;
    /** Ticks over which the surface fades in once the ring is complete. */
    private static final int SURFACE_FADE_TICKS = 6;
    /** Peak opacity of the surface - partial so the ring reads through it. */
    private static final float SURFACE_ALPHA = 0.62F;
    /** Full brightness; the portal is its own light source. */
    private static final int FULL_BRIGHT = 15728880;

    /** UV rectangle of the sheet used for the frame, and for the surface. */
    private static final float[] FRAME_UV = { 12.0F / TEX, 5.0F / TEX, 1.0F, 9.0F / TEX };
    private static final float[] SURFACE_UV = { 12.0F / TEX, 0.0F, 1.0F, 4.0F / TEX };

    /** The ring keeps its own texture colour; only the surface is network-tinted. */
    private static final float[] FRAME_TINT = { 0.55F, 0.78F, 1.0F };

    private SkyPortalRenderer() {}

    public static void render(MultiBufferSource.BufferSource buffers, Vec3 camera, Level level,
                              long gameTime, float partialTick) {
        List<SkyPortalState.SkyPortal> portals = SkyPortalState.portals();
        if (portals.isEmpty()) return;

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1_000_000.0F);
        RenderSystem.setShaderFogEnd(2_000_000.0F);

        PoseStack poseStack = new PoseStack();
        Matrix4f m = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(RenderType.beaconBeam(TEXTURE, true));
        float time = (gameTime % 3600) + partialTick;

        for (SkyPortalState.SkyPortal portal : portals) {
            float growth = portal.scale(gameTime);
            if (growth <= 0.001F) continue;

            float radius = SkyPortalState.RADIUS * growth;
            Vec3 c = Vec3.atCenterOf(portal.anchor).subtract(camera);
            float cx = (float) c.x, cy = (float) c.y, cz = (float) c.z;

            // 1. Ring segments, in order, each popping in abruptly over its own slice of the window.
            int shown = shown(gameTime, partialTick, portal.openStart);
            for (int i = 0; i < shown; i++) {
                ringSegment(vc, m, cx, cy, cz, radius, i, time, FRAME_TINT, 1.0F);
            }

            // 2. Surface, once the ring is complete, fading up and tinted to the network colour.
            float fade = surfaceFade(gameTime, partialTick, portal.openStart);
            if (fade > 0.01F) {
                float[] rgb = {
                        ((portal.color >> 16) & 0xFF) / 255.0F,
                        ((portal.color >> 8) & 0xFF) / 255.0F,
                        (portal.color & 0xFF) / 255.0F };
                disc(vc, m, cx, cy, cz, radius * 0.86F, rgb, fade * SURFACE_ALPHA, time);
            }
        }

        buffers.endBatch(RenderType.beaconBeam(TEXTURE, true));

        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
    }

    /** How many segments have popped in. Each appears abruptly rather than fading, which is what
     *  gives the ring its assembling look. */
    private static int shown(long gameTime, float partialTick, long openStart) {
        float elapsed = (gameTime - openStart) + partialTick;
        if (elapsed <= 0.0F) return 0;
        float per = (float) FRAME_TICKS / SEGMENTS;
        return Math.min(SEGMENTS, (int) (elapsed / per) + 1);
    }

    private static float surfaceFade(long gameTime, float partialTick, long openStart) {
        float since = (gameTime - openStart) + partialTick - FRAME_TICKS;
        if (since <= 0.0F) return 0.0F;
        return Math.min(1.0F, since / SURFACE_FADE_TICKS);
    }

    /** One bevelled segment of the octagonal ring, sitting tangent to the circumcircle.
     *
     *  <p>Drawn as a full box rather than a quad so it has visible thickness from the side, which is
     *  most of how you will see it - the portal is above you and you are looking at it edge-on. */
    private static void ringSegment(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                                    float radius, int index, float time, float[] rgb, float alpha) {
        // Side length and apothem of a regular octagon with the given circumradius.
        double step = Math.PI * 2.0 / SEGMENTS;
        double angle = index * step;
        double side = 2.0 * radius * Math.sin(step * 0.5);
        double apothem = radius * Math.cos(step * 0.5);

        float half = (float) (side * 0.5);
        float thick = 0.28F;      // how far the segment sticks in/out of the ring
        float height = 0.22F;     // how tall it is

        // Centre of this segment, pushed out to the octagon's edge and slowly turning with the rift.
        float drift = (float) Math.sin(time * 0.03 + index) * 0.02F;
        float sx = cx + (float) (Math.cos(angle) * (apothem + drift));
        float sz = cz + (float) (Math.sin(angle) * (apothem + drift));
        // The segment's long axis is tangent to the circle at this angle.
        float yaw = (float) (-angle + Math.PI * 0.5);

        box(vc, m, sx, cy, sz, half, thick * 0.5F, height * 0.5F, yaw, rgb, alpha, FRAME_UV);
    }

    /** An axis-aligned-in-Y box, rotated about its own centre by {@code yaw} radians. */
    private static void box(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                            float halfX, float halfY, float halfZ, float yaw,
                            float[] rgb, float alpha, float[] uv) {
        float cos = (float) Math.cos(yaw), sin = (float) Math.sin(yaw);

        // Corner offsets in local space -> world.
        float[][] corners = {
                { cx - halfX * cos + halfZ * sin, cz - halfX * sin - halfZ * cos },
                { cx + halfX * cos + halfZ * sin, cz + halfX * sin - halfZ * cos },
                { cx + halfX * cos - halfZ * sin, cz + halfX * sin + halfZ * cos },
                { cx - halfX * cos - halfZ * sin, cz - halfX * sin + halfZ * cos } };
        float y0 = cy - halfY, y1 = cy + halfY;

        float[] a = corners[0], b = corners[1], c2 = corners[2], d = corners[3];
        // top and bottom, with the normal the texture is oriented against
        quad(vc, m, a[0], y1, a[1], b[0], y1, b[1], c2[0], y1, c2[1], d[0], y1, d[1], rgb, alpha, 0, 1, 0, uv);
        quad(vc, m, d[0], y0, d[1], c2[0], y0, c2[1], b[0], y0, b[1], a[0], y0, a[1], rgb, alpha, 0, -1, 0, uv);
        // the four sides
        quad(vc, m, a[0], y0, a[1], b[0], y0, b[1], b[0], y1, b[1], a[0], y1, a[1], rgb, alpha, 0, 0, -1, uv);
        quad(vc, m, c2[0], y0, c2[1], d[0], y0, d[1], d[0], y1, d[1], c2[0], y1, c2[1], rgb, alpha, 0, 0, 1, uv);
        quad(vc, m, b[0], y0, b[1], c2[0], y0, c2[1], c2[0], y1, c2[1], b[0], y1, b[1], rgb, alpha, 1, 0, 0, uv);
        quad(vc, m, d[0], y0, d[1], a[0], y0, a[1], a[0], y1, a[1], d[0], y1, d[1], rgb, alpha, -1, 0, 0, uv);
    }

    /** A flat octagonal disc, the portal surface, with a brighter core. */
    private static void disc(VertexConsumer vc, Matrix4f m, float cx, float cy, float cz,
                             float radius, float[] rgb, float alpha, float time) {
        float[] uvs = SURFACE_UV;
        double step = Math.PI * 2.0 / SEGMENTS;
        float pulse = 0.9F + 0.1F * (float) Math.sin(time * 0.05);

        float prevX = cx + radius, prevZ = cz;
        for (int i = 1; i <= SEGMENTS; i++) {
            float a = (float) (i * step);
            float ex = cx + (float) Math.cos(a) * radius;
            float ez = cz + (float) Math.sin(a) * radius;
            tri(vc, m, cx, cy, cz, prevX, cy, prevZ, ex, cy, ez, rgb, alpha * pulse, 0, 1, 0, uvs);
            prevX = ex;
            prevZ = ez;
        }
        // Hot core so the middle does not read as a flat wash.
        float core = radius * 0.45F;
        float prevCoreX = cx + core, prevCoreZ = cz;
        for (int i = 1; i <= SEGMENTS; i++) {
            float a = (float) (i * step);
            float ex = cx + (float) Math.cos(a) * core;
            float ez = cz + (float) Math.sin(a) * core;
            tri(vc, m, cx, cy, cz, prevCoreX, cy, prevCoreZ, ex, cy, ez, rgb, alpha * 1.4F, 0, 1, 0, uvs);
            prevCoreX = ex;
            prevCoreZ = ez;
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             float[] rgb, float alpha, float nx, float ny, float nz, float[] uv) {
        float u0 = uv[0], v0 = uv[1], u1 = uv[2], v1 = uv[3];
        vertex(vc, m, x0, y0, z0, u0, v0, rgb, alpha, nx, ny, nz);
        vertex(vc, m, x1, y1, z1, u1, v0, rgb, alpha, nx, ny, nz);
        vertex(vc, m, x2, y2, z2, u1, v1, rgb, alpha, nx, ny, nz);
        vertex(vc, m, x0, y0, z0, u0, v0, rgb, alpha, nx, ny, nz);
        vertex(vc, m, x2, y2, z2, u1, v1, rgb, alpha, nx, ny, nz);
        vertex(vc, m, x3, y3, z3, u0, v1, rgb, alpha, nx, ny, nz);
    }

    private static void tri(VertexConsumer vc, Matrix4f m,
                            float x0, float y0, float z0, float x1, float y1, float z1,
                            float x2, float y2, float z2, float[] rgb, float alpha,
                            float nx, float ny, float nz, float[] uv) {
        vertex(vc, m, x0, y0, z0, uv[0], uv[1], rgb, alpha, nx, ny, nz);
        vertex(vc, m, x1, y1, z1, uv[2], uv[1], rgb, alpha, nx, ny, nz);
        vertex(vc, m, x2, y2, z2, uv[2], uv[3], rgb, alpha, nx, ny, nz);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z,
                               float u, float v, float[] rgb, float alpha,
                               float nx, float ny, float nz) {
        vc.addVertex(m, x, y, z)
                .setColor(rgb[0], rgb[1], rgb[2], alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT)
                .setNormal(nx, ny, nz);
    }
}
