package com.fluxite.util;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Which way the dyson sun cube is turned on a given day - shared by the real sun and the
 *  terminal hologram so they always agree.
 *
 *  <p>The turn is a pure function of the world's day time (no saved state), so a server restart,
 *  a client rejoin or a different client all show the same cube. The cube turns once per night,
 *  at {@link #ROTATE_AT_TICK} (midnight, when the sun is far below the horizon and not drawn),
 *  alternating a quarter turn "left" then a quarter turn "down":
 *
 *  <pre>
 *    day  1  2  3  4  5  6  7  8 ...
 *    face 3  1  4  2  0  5  3  1 ...   (period 6)
 *  </pre>
 *
 *  "The face of the day" is the one that looks straight down at the player when the sun is at
 *  its noon peak. Faces are numbered as in the rest of the mod: 0 = +Z, 1 = -Z, 2 = +X, 3 = -X,
 *  4 = -Y, 5 = +Y.
 *
 *  <p>The "viewer" frame for left/down: at noon the sun is straight up, the cube's near face
 *  points down (-Y), screen-right is east (+X) and screen-up is south (+Z). "Left" brings the face
 *  that was on the right to the front; "down" brings the face that was on top to the front. Six
 *  steps return to exactly the starting orientation, so the cycle repeats with no roll drift. */
public final class SunCubeOrientation {

    /** Day time (ticks) at which the cube turns: 18000 = midnight. Day 1 is the first stretch of
     *  world time, from tick 0 until the first midnight. */
    public static final long ROTATE_AT_TICK = 18000L;

    /** Length of the repeating cycle, in days. */
    public static final int CYCLE_DAYS = 6;

    /** Face looking at the player at noon, for day 1, 2, 3 ... of the cycle. */
    public static final int[] FACE_CYCLE = {3, 1, 4, 2, 0, 5};

    private static final Quaternionf[] BY_DAY = build();

    private SunCubeOrientation() {}

    /** 0-based day number for a world day time; flips at {@link #ROTATE_AT_TICK} each day. */
    public static long dayIndex(long dayTime) {
        return Math.floorDiv(dayTime + (24000L - ROTATE_AT_TICK), 24000L);
    }

    /** The face that looks at the player at noon on the day {@code dayTime} falls in. */
    public static int faceOfDay(long dayTime) {
        return FACE_CYCLE[(int) Math.floorMod(dayIndex(dayTime), (long) CYCLE_DAYS)];
    }

    /** World-axis rotation to apply to the axis-aligned cube (cube coords -> world). Shared
     *  instance: read it, don't modify it. */
    public static Quaternionf forDayTime(long dayTime) {
        return BY_DAY[(int) Math.floorMod(dayIndex(dayTime), (long) CYCLE_DAYS)];
    }

    private static Quaternionf[] build() {
        Quaternionf[] out = new Quaternionf[CYCLE_DAYS];
        // Cube-local face normals of what is at the front / top / right of the viewer's frame.
        // Day 1: -X in front, -Y on top, -Z on the right (right x up = front, a proper frame).
        Vector3f front = new Vector3f(-1f, 0f, 0f);
        Vector3f up = new Vector3f(0f, -1f, 0f);
        Vector3f right = new Vector3f(0f, 0f, -1f);

        // Where those three must point in the world at noon: right = east (+X), up = south (+Z),
        // front = toward the viewer under the sun (-Y).
        Matrix3f world = new Matrix3f(new Vector3f(1f, 0f, 0f), new Vector3f(0f, 0f, 1f), new Vector3f(0f, -1f, 0f));

        for (int day = 0; day < CYCLE_DAYS; day++) {
            Matrix3f local = new Matrix3f(right, up, front);
            Matrix3f rotation = world.mul(local.transpose(new Matrix3f()), new Matrix3f());
            out[day] = new Quaternionf().setFromNormalized(rotation).normalize();

            if (day % 2 == 0) {
                // left: the face on the right comes to the front
                Vector3f newFront = new Vector3f(right);
                Vector3f newRight = new Vector3f(front).negate();
                front = newFront;
                right = newRight;
            } else {
                // down: the face on top comes to the front
                Vector3f newFront = new Vector3f(up);
                Vector3f newUp = new Vector3f(front).negate();
                front = newFront;
                up = newUp;
            }
        }
        return out;
    }
}
