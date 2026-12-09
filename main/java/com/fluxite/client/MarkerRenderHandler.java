package com.fluxite.client;

import com.fluxite.ability.FluxiteBlinkStrikeAbility;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;

/** Draws a floating cone above the entity the local player marked with Fluxite Blink Strike
 *  (only that player's client is told about it - see MarkedEntityPayload).
 *  The colour lerps from blue to red over the last WARNING_WINDOW blocks of mark range.
 *
 *  Drawn via RenderType.lightning(): triangles are submitted as degenerate quads in both
 *  windings, since that render type only takes quads and is unlit/no-cull.
 *
 *  The GAME-bus element is removal-deprecated upstream, but dropping it would silently move
 *  this to the MOD bus where RenderLivingEvent never fires — keep until NeoForge documents
 *  the replacement. */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = "fluxite", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class MarkerRenderHandler {

    private static final int CONE_SEGMENTS = 8;
    private static final float CONE_RADIUS = 0.28f;
    private static final float CONE_HEIGHT = 0.5f;
    private static final float TIP_Y_OFFSET = 0.35f; // above the entity's head
    private static final float ALPHA = 0.9f;

    // Color endpoints of the blue -> red warning gradient.
    private static final float SAFE_R = 0.25f, SAFE_G = 0.55f, SAFE_B = 1.0f;   // blue: safely close
    private static final float WARN_R = 1.0f, WARN_G = 0.15f, WARN_B = 0.15f;   // red: about to disconnect
    private static final double WARNING_WINDOW = 5.0; // last N blocks of range where it reddens

    /** Blink Strike's mark range is a fixed constant (power modules only add teleports and
     *  knockback, never range - see FluxiteBlinkStrikeAbility), so no per-tick recompute. */
    private static final double MARK_RANGE = FluxiteBlinkStrikeAbility.BASE_MARK_RANGE;

    private MarkerRenderHandler() {}

    @SubscribeEvent
    public static void onRenderLiving(RenderLivingEvent.Post<?, ?> event) {
        Player localPlayer = Minecraft.getInstance().player;
        if (localPlayer == null) return;
        if (event.getEntity().getId() != ClientMarkerState.get()) return;

        double distance = localPlayer.distanceTo(event.getEntity());
        float[] color = colorForDistance(distance, MARK_RANGE);

        float tipY = event.getEntity().getBbHeight() + TIP_Y_OFFSET;
        float baseY = tipY + CONE_HEIGHT;

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();

        drawCone(vc, mat, tipY, baseY, color);
    }

    private static float[] colorForDistance(double distance, double range) {
        double warnStart = Math.max(0.0, range - WARNING_WINDOW);
        double span = range - warnStart;
        double t = span <= 0.0 ? 1.0 : Mth.clamp((distance - warnStart) / span, 0.0, 1.0);
        float r = (float) Mth.lerp(t, SAFE_R, WARN_R);
        float g = (float) Mth.lerp(t, SAFE_G, WARN_G);
        float b = (float) Mth.lerp(t, SAFE_B, WARN_B);
        return new float[]{r, g, b};
    }

    private static void drawCone(VertexConsumer vc, Matrix4f mat, float tipY, float baseY, float[] color) {
        float apexX = 0, apexZ = 0;
        float centerX = 0, centerZ = 0;

        for (int i = 0; i < CONE_SEGMENTS; i++) {
            double a1 = (i / (double) CONE_SEGMENTS) * Math.PI * 2.0;
            double a2 = ((i + 1) / (double) CONE_SEGMENTS) * Math.PI * 2.0;
            float x1 = (float) (Math.cos(a1) * CONE_RADIUS);
            float z1 = (float) (Math.sin(a1) * CONE_RADIUS);
            float x2 = (float) (Math.cos(a2) * CONE_RADIUS);
            float z2 = (float) (Math.sin(a2) * CONE_RADIUS);

            // Side face: apex to the two adjacent base ring points.
            triangleBothSides(vc, mat, color,
                    apexX, tipY, apexZ,
                    x1, baseY, z1,
                    x2, baseY, z2);

            // Base cap face: center of the base to the same two ring points.
            triangleBothSides(vc, mat, color,
                    centerX, baseY, centerZ,
                    x2, baseY, z2,
                    x1, baseY, z1);
        }
    }

    /** Submits triangle (p0,p1,p2) as a degenerate quad (p2 repeated), then again with the
     *  opposite winding, so the face is visible from either side regardless of culling. */
    private static void triangleBothSides(VertexConsumer vc, Matrix4f mat, float[] color,
                                           float x0, float y0, float z0,
                                           float x1, float y1, float z1,
                                           float x2, float y2, float z2) {
        quad(vc, mat, color, x0, y0, z0, x1, y1, z1, x2, y2, z2, x2, y2, z2);
        quad(vc, mat, color, x0, y0, z0, x2, y2, z2, x1, y1, z1, x1, y1, z1);
    }

    private static void quad(VertexConsumer vc, Matrix4f mat, float[] color,
                              float x1, float y1, float z1, float x2, float y2, float z2,
                              float x3, float y3, float z3, float x4, float y4, float z4) {
        vc.addVertex(mat, x1, y1, z1).setColor(color[0], color[1], color[2], ALPHA);
        vc.addVertex(mat, x2, y2, z2).setColor(color[0], color[1], color[2], ALPHA);
        vc.addVertex(mat, x3, y3, z3).setColor(color[0], color[1], color[2], ALPHA);
        vc.addVertex(mat, x4, y4, z4).setColor(color[0], color[1], color[2], ALPHA);
    }
}
