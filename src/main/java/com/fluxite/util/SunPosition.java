package com.fluxite.util;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Shared sun position math - used by railgun tracking, the beam renderer, the sky cube and the
 *  server-side line-of-sight check, so all of them are guaranteed to agree on where the sun is. */
public final class SunPosition {

    /** Vanilla sun distance (LevelRenderer#renderSky).  Beams and trackers use this as the point
     *  the sun sits at; raising it pushes the whole dyson sun out to where terrain parallax no
     *  longer shows behind it. It cannot exceed ~4x the level render distance (the level projection
     *  far plane is renderDistance*16*4), and the sky fence only holds if it stays further
     *  than the
     *  vanilla 100f - 384f is a good sky perch. */
    public static final float SUN_DISTANCE = 384f;

    /** The draw-distance factor over the distance the angular sizes were tuned at.  Rendering
     *  everything {SUN_DISTANCE}-bound but drawing it at the old 100f scale would shrink the whole
     *  dyson sun (cube, shell, dots) into a dot; scaling the drawn pose by this keeps the screen
     *  size identical while the sun actually lives further out. */
    public static final float SUN_DRAW_SCALE = SUN_DISTANCE / 100f;

    /** Half cube edge; vanilla quad is +/-30. */
    public static final float SUN_HALF_SIZE = 5f;

    private SunPosition() {}

    /** The sun's world-space direction, transcribed literally from vanilla's own sky transform
     *  (LevelRenderer#renderSky): rotateX(timeOfDay * 360) then rotateY(-90), applied to the
     *  sun quad's local (0,1,0). That reduces to (-sin(2*pi*t), cos(2*pi*t), 0), so t = 0 is
     *  noon straight up and 0.5 is midnight straight down.
     *
     *  Both the reference vector and the sign of the Y rotation are load-bearing: using the local
     *  Z axis instead put the sun 90 degrees out of phase (the railgun head "tracked" at the wrong
     *  time of day), and +90 mirrored the arc so the sun rose in the west. Being a transcription
     *  rather than a derivation, it can't drift out of phase with what the client draws.
     *
     *  The two rotations must stay two separate calls in this order: transform() applies its
     *  rotation immediately, so the results compose as Ry(-90) * Rx(...), as vanilla's mulPose does. */
    public static Vector3f direction(float timeOfDay) {
        Vector3f v = new Vector3f(0f, 1f, 0f);
        new Quaternionf().rotateX((float) Math.toRadians(timeOfDay * 360f)).transform(v);
        new Quaternionf().rotateY((float) Math.toRadians(-90f)).transform(v);
        return v.normalize();
    }

    /** The sun's centre relative to the camera: {@link #direction} scaled out to the distance
     *  vanilla draws it at, i.e. the offset anything meant to sit on the real sun is translated by. */
    public static Vector3f offsetFromCamera(float timeOfDay) {
        return direction(timeOfDay).mul(SUN_DISTANCE);
    }
}