package com.fluxite.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** The laser animations shared by the Fluxite Construct and the drones. All points are relative
 *  to the pose stack; the consumer must be RenderType.lightning(). Times are in ticks. */
public final class LaserBeamFx {

    private static final int SIDES = 8;

    private LaserBeamFx() {}

    public static void smallCharge(VertexConsumer vc, Matrix4f mat, Vec3 at, float charge) {
        orb(vc, mat, at, 0.03F + 0.07F * charge);
    }

    public static void smallFire(VertexConsumer vc, Matrix4f mat, Vec3 from, Vec3 to, float time, float duration) {
        float fade = Mth.clamp(1 - time / duration, 0, 1);
        laser(vc, mat, from, to, 0.03F * (0.4F + 0.6F * fade), fade);
        orb(vc, mat, from, 0.12F * fade);
        orb(vc, mat, to, 0.2F * fade);
    }

    /** Growing orb, sparks spiralling in and a warning line along the aim. */
    public static void bigCharge(VertexConsumer vc, Matrix4f mat, Vec3 centre, Vec3 end, Vec3 right,
                                 float charge, float age) {
        orb(vc, mat, centre, 0.05F + 0.25F * charge);
        for (int i = 0; i < 4; i++) {
            float a = age * 0.6F + i * Mth.HALF_PI;
            double r = 0.6 * (1 - charge) + 0.2;
            Vec3 spark = centre.add(right.scale(Mth.cos(a) * r)).add(0, Mth.sin(a) * r, 0);
            laser(vc, mat, spark, centre, 0.008F, charge);
        }
        tube(vc, mat, centre, end, 0.008F + 0.012F * charge, 0.3F, 0.95F, 1.0F, 0.25F + 0.4F * charge);
    }

    public static void bigFire(VertexConsumer vc, Matrix4f mat, Vec3 centre, Vec3 end, float time,
                               float duration, float age) {
        float fade = Mth.clamp((duration - time) / 6.0F, 0, 1);
        float radius = 0.16F * fade * (1 + 0.12F * Mth.sin(age * 2.2F));
        laser(vc, mat, centre, end, radius, fade);
        helix(vc, mat, centre, end, radius * 3.0F, age, fade);
        orb(vc, mat, centre, radius * 2.5F);
        orb(vc, mat, end, radius * 4.0F);
    }

    /** White-hot core inside two increasingly faint cyan sheaths. */
    public static void laser(VertexConsumer vc, Matrix4f mat, Vec3 from, Vec3 to, float radius, float alpha) {
        tube(vc, mat, from, to, radius, 0.9F, 1.0F, 1.0F, alpha);
        tube(vc, mat, from, to, radius * 2.0F, 0.25F, 0.9F, 1.0F, 0.4F * alpha);
        tube(vc, mat, from, to, radius * 3.5F, 0.1F, 0.55F, 1.0F, 0.14F * alpha);
    }

    /** Two thin strands spiralling down the heavy beam. */
    private static void helix(VertexConsumer vc, Matrix4f mat, Vec3 from, Vec3 to, float radius,
                              float age, float alpha) {
        Vec3 axis = to.subtract(from);
        double length = axis.length();
        if (length < 0.1) return;
        Vec3 dir = axis.scale(1 / length);
        Vec3 u = perpendicular(dir);
        Vec3 v = dir.cross(u);
        int segments = Math.min(96, (int) (length * 4) + 1);
        for (int strand = 0; strand < 2; strand++) {
            Vec3 previous = null;
            for (int i = 0; i <= segments; i++) {
                double d = length * i / segments;
                double a = d * 2.5 - age * 0.8 + strand * Math.PI;
                Vec3 point = from.add(dir.scale(d)).add(u.scale(Math.cos(a) * radius))
                        .add(v.scale(Math.sin(a) * radius));
                if (previous != null) {
                    tube(vc, mat, previous, point, 0.025F, 0.5F, 0.95F, 1.0F, 0.7F * alpha);
                }
                previous = point;
            }
        }
    }

    public static void orb(VertexConsumer vc, Matrix4f mat, Vec3 at, float radius) {
        if (radius <= 0.001F) return;
        octahedron(vc, mat, at, radius * 0.55F, 0.9F, 1.0F, 1.0F, 0.95F);
        octahedron(vc, mat, at, radius, 0.25F, 0.9F, 1.0F, 0.5F);
        octahedron(vc, mat, at, radius * 1.6F, 0.1F, 0.55F, 1.0F, 0.18F);
    }

    private static void octahedron(VertexConsumer vc, Matrix4f mat, Vec3 c, float s,
                                   float r, float g, float b, float a) {
        for (int x = -1; x <= 1; x += 2) {
            for (int y = -1; y <= 1; y += 2) {
                for (int z = -1; z <= 1; z += 2) {
                    Vec3 px = c.add(x * s, 0, 0);
                    Vec3 py = c.add(0, y * s, 0);
                    Vec3 pz = c.add(0, 0, z * s);
                    // Keep the winding outward in all eight octants.
                    boolean flip = x * y * z < 0;
                    vertex(vc, mat, px, r, g, b, a);
                    vertex(vc, mat, flip ? pz : py, r, g, b, a);
                    vertex(vc, mat, flip ? py : pz, r, g, b, a);
                    vertex(vc, mat, flip ? py : pz, r, g, b, a);
                }
            }
        }
    }

    private static Vec3 perpendicular(Vec3 dir) {
        Vec3 helper = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        return dir.cross(helper).normalize();
    }

    private static void tube(VertexConsumer vc, Matrix4f mat, Vec3 from, Vec3 to, float radius,
                             float r, float g, float b, float a) {
        Vec3 axis = to.subtract(from);
        if (axis.lengthSqr() < 1.0E-6 || radius <= 0) return;
        Vec3 dir = axis.normalize();
        Vec3 u = perpendicular(dir);
        Vec3 v = dir.cross(u);
        for (int i = 0; i < SIDES; i++) {
            double a0 = Math.PI * 2 * i / SIDES;
            double a1 = Math.PI * 2 * (i + 1) / SIDES;
            Vec3 o0 = u.scale(Math.cos(a0) * radius).add(v.scale(Math.sin(a0) * radius));
            Vec3 o1 = u.scale(Math.cos(a1) * radius).add(v.scale(Math.sin(a1) * radius));
            vertex(vc, mat, from.add(o0), r, g, b, a);
            vertex(vc, mat, from.add(o1), r, g, b, a);
            vertex(vc, mat, to.add(o1), r, g, b, a);
            vertex(vc, mat, to.add(o0), r, g, b, a);
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f mat, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }
}
