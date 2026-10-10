package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Draws the orbital laser: the targeting outline on the block under the crosshair, then the two
 *  shot phases. Three thin beams start {@link #SPIN_START_RADIUS} blocks out, orbit the target
 *  evenly spaced (0/120/240 degrees) while spiralling in, and the moment they reach the centre
 *  they are replaced by one thick beam descending from above that thickens to the slot's maximum
 *  width. Where that damage phase would go is deliberately empty - the shot damages nothing yet.
 *
 *  <p>Drawn from AFTER_ENTITIES, where LevelRenderer has already loaded the frustum matrix into
 *  the model-view stack, so like the receiver-beam pass in SunBeamRenderHandler this handler
 *  leaves the stack untouched and feeds it camera-relative anchors (world - camera) directly.
 *  Fog is suppressed so the beams don't grey out against terrain. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserRenderHandler {

    /** The beam texture (fluxite:textures/gui/orbitallaser.png), same two-layer beacon-style
     *  split as the sun beam: a solid core column and a wider, fainter glow around it. */
    private static final ResourceLocation ORBITAL_LOCATION =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser.png");
    private static final RenderType ORBITAL_CORE = RenderType.beaconBeam(ORBITAL_LOCATION, false);
    private static final RenderType ORBITAL_GLOW = RenderType.beaconBeam(ORBITAL_LOCATION, true);

    /** How far out the three spin-in beams start, in blocks. */
    public static final float SPIN_START_RADIUS = 10.0F;
    /** Ticks the three beams spend orbiting in. */
    public static final float SPIN_TICKS = 45.0F;
    /** Ticks the single thick beam takes to descend and reach full width. */
    public static final float BEAM_TICKS = 30.0F;
    /** How far above the target the spin-in beams start, so they funnel down onto it rather than
     *  skimming the ground - a horizontal orbit at the block's own height is easy to lose behind
     *  terrain and reads as three lines sliding sideways instead of closing in. */
    private static final float SPIN_START_HEIGHT = 4.0F;
    private static final int SPIN_BEAM_COUNT = 3;
    /** Full turns the three beams make on their way to the centre. */
    private static final float SPIN_TURNS = 2.0F;
    /** Cross-section radius of each spin-in beam. */
    private static final float SPIN_BEAM_RADIUS = 0.2F;
    /** Below this orbit radius the beams have effectively met and the thick beam takes over. */
    private static final float SPIN_MIN_RADIUS = 0.05F;
    /** Radius the thick beam starts at, before it swells to maxWidth / 2. */
    private static final float BEAM_START_RADIUS = 0.15F;
    /** How far above the target the thick beam starts. */
    private static final float DESCEND_HEIGHT = 48.0F;
    /** Fraction of BEAM_TICKS spent fading the thick beam out at the end. */
    private static final float BEAM_FADE_FRACTION = 0.35F;

    private static final int FULL_BRIGHT = 15728880;
    private static final float TAU = (float) (Math.PI * 2.0);

    private OrbitalLaserRenderHandler() {}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) return;

        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        PoseStack poseStack = new PoseStack();
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        long gameTime = level.getGameTime();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);

        renderTargetOutline(buffers, minecraft, camera);
        renderShots(buffers, poseStack, camera, OrbitalLaserClientState.shots(), gameTime, partialTick);
    }

    /** Cyan-white selection box on the block being targeted, tinted with the player's own
     *  network colour. A small inflate keeps the lines from z-fighting the block faces. */
    private static void renderTargetOutline(MultiBufferSource.BufferSource buffers, Minecraft minecraft, Vec3 camera) {
        if (OrbitalLaserClientState.phase() != OrbitalLaserClientState.Phase.TARGETING) return;
        BlockPos pos = OrbitalLaserClientState.target();
        if (pos == null || minecraft.player == null) return;

        int color = DysonSphereClientCache.colorOf(minecraft.player.getUUID());
        float r = ((color >> 16) & 0xFF) / 255.0F;
        float g = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;

        float inflate = 0.002F;
        LevelRenderer.renderLineBox(new PoseStack(), buffers.getBuffer(RenderType.lines()),
                (float) (pos.getX() - camera.x) - inflate,
                (float) (pos.getY() - camera.y) - inflate,
                (float) (pos.getZ() - camera.z) - inflate,
                (float) (pos.getX() - camera.x) + 1.0F + inflate,
                (float) (pos.getY() - camera.y) + 1.0F + inflate,
                (float) (pos.getZ() - camera.z) + 1.0F + inflate,
                r, g, b, 1.0F);
        buffers.endBatch(RenderType.lines());
    }

    private static void renderShots(MultiBufferSource.BufferSource buffers, PoseStack poseStack, Vec3 camera,
                                     List<OrbitalLaserClientState.Shot> shots, long gameTime, float partialTick) {
        if (shots.isEmpty()) return;

        Matrix4f matrix = poseStack.last().pose();
        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1_000_000f);
        RenderSystem.setShaderFogEnd(2_000_000f);

        VertexConsumer core = buffers.getBuffer(ORBITAL_CORE);
        VertexConsumer glow = buffers.getBuffer(ORBITAL_GLOW);

        for (OrbitalLaserClientState.Shot shot : shots) {
            float elapsed = (gameTime - shot.startTime) + partialTick;
            if (elapsed < 0.0F) continue;

            Vector3f center = new Vector3f(
                    (float) (shot.pos.getX() + 0.5 - camera.x),
                    (float) (shot.pos.getY() + 0.5 - camera.y),
                    (float) (shot.pos.getZ() + 0.5 - camera.z));

            float r = ((shot.color >> 16) & 0xFF) / 255.0F;
            float g = ((shot.color >> 8) & 0xFF) / 255.0F;
            float b = (shot.color & 0xFF) / 255.0F;

            if (elapsed < SPIN_TICKS) {
                renderSpinIn(core, glow, matrix, center, r, g, b, elapsed, shot.phaseOffset);
            } else {
                renderThickBeam(core, glow, matrix, center, r, g, b, elapsed - SPIN_TICKS, shot.maxWidth);
            }
        }

        buffers.endBatch(ORBITAL_GLOW);
        buffers.endBatch(ORBITAL_CORE);

        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
    }

    /** Phase one: three thin beams orbiting the target, evenly spaced, spiralling in from
     *  SPIN_START_RADIUS blocks out to the centre over SPIN_TICKS while descending from
     *  SPIN_START_HEIGHT above. Returns once they have converged - drawing a zero-length column
     *  would normalise a null direction and scatter NaN vertices across the frame. */
    private static void renderSpinIn(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f center,
                                     float r, float g, float b, float elapsed, float phaseOffset) {
        float progress = Math.min(1.0F, elapsed / SPIN_TICKS);
        float radius = SPIN_START_RADIUS * (1.0F - progress);
        if (radius < SPIN_MIN_RADIUS) return;
        float angle = (phaseOffset + progress * SPIN_TURNS) * TAU;
        float height = SPIN_START_HEIGHT * (1.0F - progress);

        for (int i = 0; i < SPIN_BEAM_COUNT; i++) {
            float beamAngle = angle + i * (TAU / SPIN_BEAM_COUNT);
            Vector3f from = new Vector3f(center)
                    .add(new Vector3f((float) Math.cos(beamAngle) * radius, height,
                            (float) Math.sin(beamAngle) * radius));
            // Each beam runs from its orbit position inward to the centre.
            Vector3f to = new Vector3f(center).sub(from);

            addColumn(core, matrix, from, to, SPIN_BEAM_RADIUS, r, g, b, 1.0F, 0.0F, 1.0F);
            addColumn(glow, matrix, from, to, SPIN_BEAM_RADIUS * 2.5F, r, g, b, 48.0F / 255.0F, 0.0F, 1.0F);
        }
    }

    /** Phase two: one thick beam descending from DESCEND_HEIGHT above the target, swelling from
     *  BEAM_START_RADIUS to half the slot's maximum width over BEAM_TICKS, then fading out.
     *  The damage phase would start here once it exists. */
    private static void renderThickBeam(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f center,
                                        float r, float g, float b, float elapsed, float maxWidth) {
        float progress = Math.min(1.0F, elapsed / BEAM_TICKS);
        float radius = BEAM_START_RADIUS + (maxWidth * 0.5F - BEAM_START_RADIUS) * progress;

        float fadeStart = 1.0F - BEAM_FADE_FRACTION;
        float alpha = progress <= fadeStart ? 1.0F : Math.max(0.0F, (1.0F - progress) / BEAM_FADE_FRACTION);

        Vector3f base = new Vector3f(center);
        Vector3f top = new Vector3f(0.0F, DESCEND_HEIGHT, 0.0F);

        addColumn(core, matrix, base, top, radius, r, g, b, alpha, 0.0F, 1.0F);
        addColumn(glow, matrix, base, top, radius * 1.25F, r, g, b, alpha * 64.0F / 255.0F, 0.0F, 1.0F);
    }

    /** Two orthonormal axes perpendicular to the beam direction. */
    private static Vector3f[] perpendicularFrame(Vector3f axis) {
        Vector3f up = new Vector3f(0, 1, 0);
        Vector3f a = new Vector3f(up).cross(axis);
        if (a.lengthSquared() < 1e-6F) {
            a.set(1, 0, 0);
        }
        a.normalize();
        Vector3f b = new Vector3f(axis).cross(a).normalize();
        return new Vector3f[]{a, b};
    }

    /** Four side faces forming a square-section column from {@code base} running along
     *  {@code top}, the vanilla beacon's own cross-section. Camera-relative, matching the
     *  AFTER_ENTITIES stack the receiver-beam pass in SunBeamRenderHandler draws into. */
    private static void addColumn(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                  float radius, float r, float g, float b, float alpha, float v0, float v1) {
        Vector3f axis = new Vector3f(top).normalize();
        Vector3f[] frame = perpendicularFrame(axis);
        Vector3f u = frame[0];
        Vector3f v = frame[1];

        Vector3f c0 = new Vector3f(u).mul(-radius).add(new Vector3f(v).mul(-radius));
        Vector3f c1 = new Vector3f(u).mul(radius).add(new Vector3f(v).mul(-radius));
        Vector3f c2 = new Vector3f(u).mul(radius).add(new Vector3f(v).mul(radius));
        Vector3f c3 = new Vector3f(u).mul(-radius).add(new Vector3f(v).mul(radius));

        addFace(buffer, matrix, base, top, c0, c1, r, g, b, alpha, v0, v1);
        addFace(buffer, matrix, base, top, c1, c2, r, g, b, alpha, v0, v1);
        addFace(buffer, matrix, base, top, c2, c3, r, g, b, alpha, v0, v1);
        addFace(buffer, matrix, base, top, c3, c0, r, g, b, alpha, v0, v1);
    }

    private static void addFace(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                Vector3f cornerA, Vector3f cornerB,
                                float r, float g, float b, float alpha, float v0, float v1) {
        buffer.addVertex(matrix, base.x + top.x + cornerA.x, base.y + top.y + cornerA.y, base.z + top.z + cornerA.z)
                .setColor(r, g, b, alpha).setUv(0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + cornerA.x, base.y + cornerA.y, base.z + cornerA.z)
                .setColor(r, g, b, alpha).setUv(0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + cornerB.x, base.y + cornerB.y, base.z + cornerB.z)
                .setColor(r, g, b, alpha).setUv(1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + top.x + cornerB.x, base.y + top.y + cornerB.y, base.z + top.z + cornerB.z)
                .setColor(r, g, b, alpha).setUv(1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
    }
}