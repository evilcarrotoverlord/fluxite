package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.util.SunPosition;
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
 *  shot phases. This is a solar weapon, so both phases are aimed along
 *  {@link SunPosition#direction} rather than straight up - at noon that is straight down, but
 *  across the day the beams lean with the sun exactly like the collector's sun-beam they are
 *  modelled on. Phase one is three round beams standing {@link #SPIN_START_RADIUS} blocks out
 *  from the target, evenly spaced 120 degrees apart, revolving around the sun's axis while they
 *  descend and close in. When they converge on the centre they are replaced by phase two: a
 *  single round beam coming down the sun's line that swells to the slot's maximum width. Where
 *  the damage phase would go is deliberately empty - the shot damages nothing yet.
 *
 *  <p>Drawn from AFTER_ENTITIES, where LevelRenderer has already loaded the frustum matrix into
 *  the model-view stack, so like the receiver-beam pass in SunBeamRenderHandler this handler
 *  leaves the stack alone and feeds it camera-relative anchors (world - camera) directly.
 *  Fog is suppressed so the beams don't grey out against terrain. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserRenderHandler {

    /** The beam texture (fluxite:textures/gui/orbitallaser.png), same two-layer beacon-style
     *  split as the sun beam: a solid core column and a wider, fainter glow around it. */
    private static final ResourceLocation ORBITAL_LOCATION =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser.png");
    private static final RenderType ORBITAL_CORE = RenderType.beaconBeam(ORBITAL_LOCATION, false);
    private static final RenderType ORBITAL_GLOW = RenderType.beaconBeam(ORBITAL_LOCATION, true);

    /** How far out the three spin-in beams stand from the target, in blocks. */
    public static final float SPIN_START_RADIUS = 10.0F;
    /** Ticks the three beams spend revolving in. */
    public static final float SPIN_TICKS = 45.0F;
    /** Ticks the single thick beam takes to descend and reach full width. */
    public static final float BEAM_TICKS = 30.0F;
    /** How far above the target the beams come down from, along the sun's line. Both phases start
     *  here. */
    private static final float DESCEND_HEIGHT = 48.0F;
    /** Where the spin-in beams have descended to by the time they converge - they stop well short
     *  of the block so the thick beam has a clear run to the target. */
    private static final float SPIN_END_HEIGHT = 7.0F;
    private static final int SPIN_BEAM_COUNT = 3;
    /** Full turns the three beams make on their way in. */
    private static final float SPIN_TURNS = 2.0F;
    /** Cross-section radius of each spin-in beam. */
    private static final float SPIN_BEAM_RADIUS = 0.2F;
    /** Below this orbit radius the beams have effectively met and the thick beam takes over. */
    private static final float SPIN_MIN_RADIUS = 0.05F;
    /** Radius the thick beam starts at, before it swells to maxWidth / 2. */
    private static final float BEAM_START_RADIUS = 0.15F;
    /** Fraction of BEAM_TICKS spent fading the thick beam out at the end. */
    private static final float BEAM_FADE_FRACTION = 0.35F;
    /** Sides of the prism a beam is built from. 12 reads as a clean circle at the spin-in width
     *  and still holds up when the thick beam is tens of blocks across. */
    private static final int BEAM_SIDES = 12;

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
        renderShots(buffers, poseStack, camera, OrbitalLaserClientState.shots(), level,
                gameTime, partialTick);
    }

    /** Selection box on the block being targeted, tinted with the player's own network colour.
     *  A small inflate keeps the lines from z-fighting the block faces. */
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
                                     List<OrbitalLaserClientState.Shot> shots, Level level,
                                     long gameTime, float partialTick) {
        if (shots.isEmpty()) return;

        // The laser comes from the sun, so every beam is aimed along the sun's own direction -
        // the same SunPosition.direction the receiver sun-beam uses, so the two always agree on
        // where the sun is. The firing window (08:00-18:00) is what guarantees this points up
        // rather than back down at the ground.
        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(partialTick));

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
                renderSpinIn(core, glow, matrix, center, sunDir, r, g, b, elapsed, shot.phaseOffset);
            } else {
                renderThickBeam(core, glow, matrix, center, sunDir, r, g, b, elapsed - SPIN_TICKS, shot.maxWidth);
            }
        }

        buffers.endBatch(ORBITAL_GLOW);
        buffers.endBatch(ORBITAL_CORE);

        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
    }

/** Phase one: three round beams coming down out of the sky, standing
     *  SPIN_START_RADIUS blocks out from the target and evenly spaced around it. They revolve
     *  around the sun's axis while descending along it and their spacing closes to nothing, so
     *  the three visibly collapse into the centre and hand over to the thick beam.
     *
     *  <p>Each beam runs along {@code sunDir} rather than straight up, so it arrives from
     *  wherever the sun actually is: at noon that is straight down, but through the morning and
     *  afternoon it visibly leans with the sun, exactly like the collector's sun-beam.
     *
     *  <p>Stops drawing once the orbit radius gets tiny - a zero-length column would normalise a
     *  null direction and scatter NaN vertices across the frame on the final frames. */
    private static void renderSpinIn(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f center,
                                     Vector3f sunDir, float r, float g, float b,
                                     float elapsed, float phaseOffset) {
        float progress = Math.min(1.0F, elapsed / SPIN_TICKS);
        float radius = SPIN_START_RADIUS * (1.0F - progress);
        if (radius < SPIN_MIN_RADIUS) return;

        float angle = (phaseOffset + progress * SPIN_TURNS) * TAU;
        // The beams come down from DESCEND_HEIGHT and stop at SPIN_END_HEIGHT, leaving the last
        // stretch to the thick beam rather than having three stubs sitting on the block.
        float height = DESCEND_HEIGHT + (SPIN_END_HEIGHT - DESCEND_HEIGHT) * progress;

        // The orbit circle lies in the plane perpendicular to the sun, so the three stay evenly
        // spaced around the incoming beam instead of bunching onto one side of it.
        Vector3f[] frame = perpendicularFrame(sunDir);
        Vector3f along = new Vector3f(sunDir).mul(height);

        for (int i = 0; i < SPIN_BEAM_COUNT; i++) {
            float beamAngle = angle + i * (TAU / SPIN_BEAM_COUNT);
            // Foot of the beam sits out on the orbit circle at the target's own height.
            Vector3f base = new Vector3f(center)
                    .add(new Vector3f(frame[0]).mul((float) Math.cos(beamAngle) * radius))
                    .add(new Vector3f(frame[1]).mul((float) Math.sin(beamAngle) * radius));

            addCylinder(core, matrix, base, along, SPIN_BEAM_RADIUS, r, g, b, 1.0F, 0.0F, 1.0F);
            addCylinder(glow, matrix, base, along, SPIN_BEAM_RADIUS * 2.5F, r, g, b, 48.0F / 255.0F, 0.0F, 1.0F);
        }
    }

    /** Phase two: one round beam coming down the sun's line onto the target, swelling from
     *  BEAM_START_RADIUS to half the slot's maximum width over BEAM_TICKS, then fading out.
     *  The damage phase would start here once it exists. */
    private static void renderThickBeam(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f center,
                                        Vector3f sunDir, float r, float g, float b,
                                        float elapsed, float maxWidth) {
        float progress = Math.min(1.0F, elapsed / BEAM_TICKS);
        float radius = BEAM_START_RADIUS + (maxWidth * 0.5F - BEAM_START_RADIUS) * progress;

        float fadeStart = 1.0F - BEAM_FADE_FRACTION;
        float alpha = progress <= fadeStart ? 1.0F : Math.max(0.0F, (1.0F - progress) / BEAM_FADE_FRACTION);

        Vector3f base = new Vector3f(center);
        Vector3f top = new Vector3f(sunDir).mul(DESCEND_HEIGHT);

        addCylinder(core, matrix, base, top, radius, r, g, b, alpha, 0.0F, 1.0F);
        addCylinder(glow, matrix, base, top, radius * 1.25F, r, g, b, alpha * 64.0F / 255.0F, 0.0F, 1.0F);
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

    /** A closed prism of {@code sides} flat faces forming a round column from {@code base} along
     *  {@code top} (a delta, so the far end is base + top). This replaces the four-face square
     *  section the vanilla beacon uses, which read as a box rather than a beam. Camera-relative,
     *  matching the AFTER_ENTITIES stack the receiver-beam pass draws into. */
    private static void addCylinder(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                    float radius, float r, float g, float b, float alpha, float v0, float v1) {
        Vector3f axis = new Vector3f(top).normalize();
        Vector3f[] frame = perpendicularFrame(axis);
        Vector3f u = frame[0];
        Vector3f v = frame[1];

        for (int i = 0; i < BEAM_SIDES; i++) {
            float angleA = i * TAU / BEAM_SIDES;
            float angleB = (i + 1) * TAU / BEAM_SIDES;
            Vector3f cornerA = new Vector3f(u).mul((float) Math.cos(angleA) * radius)
                    .add(new Vector3f(v).mul((float) Math.sin(angleA) * radius));
            Vector3f cornerB = new Vector3f(u).mul((float) Math.cos(angleB) * radius)
                    .add(new Vector3f(v).mul((float) Math.sin(angleB) * radius));
            addFace(buffer, matrix, base, top, cornerA, cornerB, r, g, b, alpha, v0, v1);
        }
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