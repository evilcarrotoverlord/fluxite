package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Soft additive shapes: bright in the middle and fading to nothing at the edge, so they read as
 *  light and not as solid polygons. Coordinates are in the caller's pose space. */
final class GlowDraw {

    /** Additive, double sided, and no depth write so overlapping glows never cut into each other. */
    static final RenderType ADDITIVE = RenderType.create("fluxite_soft_glow", DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS, 1536, RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private static final int SEGMENTS = 24;

    private GlowDraw() {}

    /** A radial gradient disc in the plane spanned by the unit vectors u and v. */
    static void disc(VertexConsumer vc, Matrix4f m, Vec3 center, Vec3 u, Vec3 v, double radius,
                     float r, float g, float b, float alpha) {
        for (int i = 0; i < SEGMENTS; i++) {
            Vec3 p0 = ringPoint(center, u, v, radius, i);
            Vec3 p1 = ringPoint(center, u, v, radius, i + 1);
            vertex(vc, m, center, r, g, b, alpha);
            vertex(vc, m, p0, r, g, b, 0);
            vertex(vc, m, p1, r, g, b, 0);
            vertex(vc, m, center, r, g, b, alpha);
        }
    }

    /** A soft ring: full alpha at {@code radius}, fading out {@code width} to either side. */
    static void ring(VertexConsumer vc, Matrix4f m, Vec3 center, Vec3 u, Vec3 v, double radius, double width,
                     float r, float g, float b, float alpha) {
        double inner = Math.max(0, radius - width);
        for (int i = 0; i < SEGMENTS; i++) {
            Vec3 mid0 = ringPoint(center, u, v, radius, i);
            Vec3 mid1 = ringPoint(center, u, v, radius, i + 1);
            quad(vc, m, ringPoint(center, u, v, inner, i), mid0, mid1, ringPoint(center, u, v, inner, i + 1),
                    r, g, b, 0, alpha, alpha, 0);
            quad(vc, m, mid0, ringPoint(center, u, v, radius + width, i), ringPoint(center, u, v, radius + width, i + 1), mid1,
                    r, g, b, alpha, 0, 0, alpha);
        }
    }

    /** A camera-facing ribbon from a to b, bright along its spine. {@code eye} is the camera
     *  position in the same space. */
    static void streak(VertexConsumer vc, Matrix4f m, Vec3 eye, Vec3 a, Vec3 b, double halfWidth,
                       float r, float g, float bl, float alphaA, float alphaB) {
        Vec3 side = b.subtract(a).cross(eye.subtract(a));
        if (side.lengthSqr() < 1.0E-8) return;
        side = side.normalize().scale(halfWidth);
        quad(vc, m, a.subtract(side), a, b, b.subtract(side), r, g, bl, 0, alphaA, alphaB, 0);
        quad(vc, m, a, a.add(side), b.add(side), b, r, g, bl, alphaA, 0, 0, alphaB);
    }

    private static Vec3 ringPoint(Vec3 center, Vec3 u, Vec3 v, double radius, int i) {
        double angle = i * Math.PI * 2 / SEGMENTS;
        return center.add(u.scale(Math.cos(angle) * radius)).add(v.scale(Math.sin(angle) * radius));
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                             float r, float g, float b, float a0, float a1, float a2, float a3) {
        vertex(vc, m, p0, r, g, b, a0);
        vertex(vc, m, p1, r, g, b, a1);
        vertex(vc, m, p2, r, g, b, a2);
        vertex(vc, m, p3, r, g, b, a3);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z)
                .setColor(r, g, b, Math.max(0F, Math.min(1F, a)));
    }
}
