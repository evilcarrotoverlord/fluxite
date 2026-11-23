package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.block.RailgunBlockEntity;
import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.client.renderer.RailgunFireBeamRenderer;
import com.fluxite.util.SunPosition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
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
import org.joml.Matrix4fStack;
import org.joml.Vector3f;

import java.util.Map;

/** Renderer for sun-struck beams that must stay visible even when their source block entity ends
 *  up outside the camera frustum - a railgun shot flying overhead while the railgun sits behind
 *  the player, or a receiver's beam with the receiver below their feet. The fired shots are drawn
 *  from the AFTER_SKY stage (like DysonSphereRenderer) so they are never per-block culled; the
 *  receiver beam also draws from a render pass after the entities as a beacon-style light column
 *  (two-layer RenderType.beaconBeam look) aimed at the SUN and extended toward the far plane so it
 *  visibly passes the disc and continues into the sky like a beacon shaft - the user asked to
 *  "replicate what the beacon does, its not perfect but it does go further"; a depth-tested beam
 *  stopped dead at tall hills (visibly ending at Y~185 on high terrain instead of looking like it
 *  reached the sun), and the beacon's own depth-write/translucent split is what reads as a light
 *  column instead of a flat polygon floating in front of blocks.
 *  Fed by SunBeamClientState (railgun fire packet / receiver sync tag).
 *
 *  <p>Both AFTER_SKY and AFTER_ENTITIES render under the pure camera-rotation model-view matrix
 *  (RenderLevelStageEvent.getModelViewMatrix() = the level renderer's frustum matrix, which never
 *  carries a -camera translation), so ALL geometry here is placed camera-relative (anchors =
 *  world - camera). The two stages differ only in the RenderSystem model-view stack: AFTER_SKY
 *  runs before the frustum matrix is applied (so this handler multiplies it in, like
 *  DysonSphereRenderer), while AFTER_ENTITIES runs after LevelRenderer.renderLevel already applied
 *  it, so the receiver-beam pass leaves the stack untouched and draws its vertices straight
 *  through (the same recipe entities use). The old code multiplied the event matrix onto the
 *  already-frustum-loaded AFTER_ENTITIES stack (a double rotation that threw off the beam angles),
 *  and the later "absolute world coordinates" attempt compounded it by feeding world-space anchors
 *  into a rotation-only view (the beam floated far east/high of the receiver in multiplayer). */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class SunBeamRenderHandler {

    private static final float GROW_TICKS = 2.0F;
    private static final float FADE_TICKS = 6.0F;

    /** The collector ray's own beam texture (fluxite:textures/gui/sunbeam.png), reused for both the
     *  core and glow layers of the beacon-style column (see renderReceiverBeams / addBeaconColumn). */
    private static final ResourceLocation BEAM_LOCATION =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/sunbeam.png");
    private static final int FULL_BRIGHT = 15728880;
    private static final float CORE_RADIUS = 0.2F;
    private static final float GLOW_RADIUS = 0.25F;

    /** How far the receiver column's near end is sunk below the emitter cap (model y=13/16).
     *  The column is a square section of radius GLOW_RADIUS around its axis, so starting it at the
     *  cap put its top edge at 0.84+0.25 = 1.09 - just above the block's top face, and the beam
     *  visibly clipped out of the collector's silhouette when viewed from the side or below.
     *  Sinking it 0.3 keeps the whole section inside the block at any angle.
     *  Only the NEAR end moves: the far end is base+top == the scaled sun offset, so the column
     *  still reaches the sun unchanged (it just gets 0.3 blocks longer). */
    private static final float BASE_SINK = 0.3F;

    /** The sunbeam.png sprite is authored 8x24 but renders too squished at the raw tile rate (the
     *  vanilla formula repeats a 1-unit v tile every (0.5/r) blocks for the core and every 1 block
     *  for the glow). Treating it as an 8x48 sprite - the user's request to "assume it's 8x48 so it
     *  stretches a bit" - means each tile covers TWICE the shaft length, so the v repeat counts are
     *  halved (24/48 = 0.5). */
    private static final float BEAM_TILE_V_SCALE = 24.0F / 48.0F;

    // Hoisted: the beam's RenderTypes never change, so they're rebuilt once, not per frame.
    private static final RenderType BEAM_CORE = RenderType.beaconBeam(BEAM_LOCATION, false);
    private static final RenderType BEAM_GLOW = RenderType.beaconBeam(BEAM_LOCATION, true);

    private SunBeamRenderHandler() {}

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        if (level == null) return;
        // Sun beams are an overworld-only effect, and the recorded state is keyed by BlockPos with
        // no dimension attached. hasSkyLight() is not enough on its own: the Nether has skylight in
        // vanilla, so an overworld receiver's beam would keep drawing at the same coordinates after
        // the player walked through a portal. Drop the state instead and let the server re-broadcast
        // when the player returns.
        if (level.dimension() != Level.OVERWORLD) {
            SunBeamClientState.clear();
            return;
        }
        if (!level.dimensionType().hasSkyLight()) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vector3f sunDirection = SunPosition.direction(level.getTimeOfDay(partialTick));
        if (sunDirection.y <= 0.0F) return;

        // AFTER_SKY runs before LevelRenderer applies its frustum matrix, so it must be multiplied in
        // exactly like DysonSphereRenderer does (the stack base here is identity). AFTER_ENTITIES
        // runs AFTER LevelRenderer.renderLevel already multiplied the frustum matrix into the
        // model-view stack (before the entity pass), so that pass must NOT touch the stack - it
        // draws camera-relative vertices (world - camera) straight through, exactly like entities.
        PoseStack poseStack = new PoseStack();
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        boolean pushed = false;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            modelViewStack.pushMatrix().mul(event.getModelViewMatrix());
            RenderSystem.applyModelViewMatrix();
            pushed = true;
        }

        try {
            MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
            Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
            Vec3 sunOffset = sunlightContact(sunDirection);

            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                renderRailgunShots(level, poseStack, buffers, sunDirection, sunOffset, camera, partialTick);
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                renderReceiverBeams(level, poseStack, buffers, sunOffset, camera, partialTick);
            }
        } finally {
            if (pushed) {
                modelViewStack.popMatrix();
                RenderSystem.applyModelViewMatrix();
            }
        }
    }

    private static void renderRailgunShots(Level level, PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                           Vector3f sunDirection, Vec3 sunOffset, Vec3 camera, float partialTick) {
        long gameTime = level.getGameTime();
        SunBeamClientState.railgunShots().entrySet().removeIf(
                e -> gameTime - e.getValue().startTime >= RailgunBlockEntity.FIRE_EFFECT_DURATION_TICKS);

        for (var entry : SunBeamClientState.railgunShots().entrySet()) {
            BlockPos pos = entry.getKey();
            SunBeamClientState.Shot shot = entry.getValue();
            float ticksElapsed = (gameTime - shot.startTime) + partialTick;
            if (ticksElapsed < 0.0F) continue;

            float grow = Math.min(1.0F, ticksElapsed / GROW_TICKS);
            float fadeStart = RailgunBlockEntity.FIRE_EFFECT_DURATION_TICKS - FADE_TICKS;
            float alpha = ticksElapsed <= fadeStart
                    ? 1.0F : Math.max(0.0F, 1.0F - (ticksElapsed - fadeStart) / FADE_TICKS);

            Vec3 startWorld = RailgunFireBeamRenderer.shotStartWorld(pos, sunDirection);
            RailgunFireBeamRenderer.drawShotBeam(poseStack, buffers, startWorld.subtract(camera), sunOffset, grow, alpha);

            if (shot.lastParticleTick != gameTime) {
                shot.lastParticleTick = gameTime;
                // Particles are level-space, so they use the absolute world anchor points.
                RailgunFireBeamRenderer.spawnShotParticles(level, startWorld, camera.add(sunOffset), ticksElapsed);
            }
        }
    }

    private static void renderReceiverBeams(Level level, PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                        Vec3 sunOffset, Vec3 camera, float partialTick) {
        Map<BlockPos, SunBeamClientState.ReceiverBeam> beams = SunBeamClientState.receiverBeams();
        long gameTime = level.getGameTime();
        beams.keySet().removeIf(pos -> {
            SunBeamClientState.ReceiverBeam beam = beams.get(pos);
            if (gameTime - beam.lastSeenTick > 12000L) return true;
            // Chunk loaded: the tile entity is authoritative, so a missed stop packet can't
            // leave a phantom beam behind. Only trust it once the BE has had time to catch up
            // with the packet though - the BE sync trails ReceiverBeamPacket by a tick or two,
            // so pruning on a fresh packet drops the beam the instant charging starts and it
            // only comes back on the next 100-tick rebroadcast (the sound, which reads the
            // packet directly, would already be playing).
            if (gameTime - beam.lastSeenTick > 20L
                    && level.getBlockEntity(pos) instanceof ReceiverBlockEntity receiver) {
                return !receiver.charging;
            }
            return false;
        });
        if (beams.isEmpty()) return;

        Matrix4f matrix = poseStack.last().pose();
        float t = gameTime + partialTick;
        // The receiver ray is drawn EXACTLY like a vanilla beacon: a core column + a fainter glow
        // column through RenderType.beaconBeam (DefaultVertexFormat.BLOCK, additive-ish beam shader,
        // the beacon_beam texture). The user asked to "replicate what the beacon does - it's not
        // perfect but it does go further", so the same two-layer look and the same hard length are
        // used instead of the old flat translucent gloss. Unlike the beacon it is SUN-AIMED: the
        // column runs along the sun's direction from the collector's emitter cap, and its far end
        // reaches ~95% of the effective far plane (GameRenderer far = effectiveRenderDistance*64)
        // instead of stopping at the sun centre, so it visibly passes the sun and goes on into the
        // sky exactly like a beacon's 1024-tall column keeps going.
        VertexConsumer core = buffers.getBuffer(BEAM_CORE);
        VertexConsumer glow = buffers.getBuffer(BEAM_GLOW);

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1_000_000f);
        RenderSystem.setShaderFogEnd(2_000_000f);

        double farBlocks = Minecraft.getInstance().options.getEffectiveRenderDistance() * 64.0;
        float reach = (float) Math.max(SunPosition.SUN_DISTANCE, farBlocks * 0.95);
        // v-scroll phase, NEGATED vs the vanilla beacon: the collector's energy should crawl DOWN
        // the shaft toward the receiver, not up toward the sun.
        float scroll = -((float) Math.floorMod(gameTime, 40) + partialTick);
        float f2 = (float) (scroll * 0.2F - Math.floor(scroll * 0.1F));
        // Beam-axis spin, the same sweep the vanilla beacon applies to its own cross-section
        // (Axis.YP.rotationDegrees(f * 2.25F - 45.0F)) - here rotated around the sun-aimed shaft
        // instead of Y, so the scrolling energy visibly swirls around the column.
        float rotationDeg = ((float) Math.floorMod(gameTime, 40) + partialTick) * 2.25F - 45.0F;
        float spinCos = (float) Math.cos(rotationDeg * 0.0174532925F);
        float spinSin = (float) Math.sin(rotationDeg * 0.0174532925F);

        for (Map.Entry<BlockPos, SunBeamClientState.ReceiverBeam> entry : beams.entrySet()) {
            BlockPos pos = entry.getKey();
            SunBeamClientState.ReceiverBeam beam = entry.getValue();
            // Camera-relative anchors (world - camera), exactly like the AFTER_SKY sun-cube pass.
            // Base = the collector's emitter cap (model y=13/16) sunk BASE_SINK into the block, so
            // the column's square section can't poke out of the collector at an angle; top = the
            // point on the sun's line reach blocks away, so the shaft is parallel to the sun
            // direction and extends past the disc to ~the far plane - the beacon's "it goes
            // further" behaviour. Only pulls the far end closer when the sun centre itself would
            // sit past ~95% of the effective far plane (capped server view distance), which would
            // clip the shaft before the disc.
            Vector3f base = new Vector3f(
                    (float) (pos.getX() + 0.5 - camera.x),
                    (float) (pos.getY() + (13.5f / 16f - BASE_SINK) - camera.y),
                    (float) (pos.getZ() + 0.5 - camera.z));
            Vector3f top = new Vector3f(
                    (float) (sunOffset.x * (reach / SunPosition.SUN_DISTANCE) - base.x),
                    (float) (sunOffset.y * (reach / SunPosition.SUN_DISTANCE) - base.y),
                    (float) (sunOffset.z * (reach / SunPosition.SUN_DISTANCE) - base.z));
            if (top.lengthSquared() < 1e-4f) continue;

            // 0xRRGGBB -> 0..1 vertex colour for the beam tint.
            float r = ((beam.color >> 16) & 0xFF) / 255f;
            float g = ((beam.color >> 8) & 0xFF) / 255f;
            float b = (beam.color & 0xFF) / 255f;
            float scale = tierScale(beam.throughputPerTick);

            // Same UV layout as vanilla: v runs down the column (v0 at the far end, v1 at the
            // base), u across each face; the scroll frac makes the shaft crawl upward.
            float shaftLen = top.length();
            float v0 = f2;
            float coreV1 = shaftLen * (0.5F / CORE_RADIUS) * BEAM_TILE_V_SCALE + f2;
            addBeaconColumn(core, matrix, base, top, CORE_RADIUS * scale, r, g, b, 1.0F, v0, coreV1, spinSin, spinCos);
            addBeaconColumn(glow, matrix, base, top, GLOW_RADIUS * scale, r, g, b, 32F / 255F, v0, shaftLen * BEAM_TILE_V_SCALE + f2, spinSin, spinCos);
        }

        buffers.endBatch(BEAM_GLOW);
        buffers.endBatch(BEAM_CORE);

        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
    }

/** The sun's centre as a camera-relative offset - exactly how DysonSphereRenderer positions the
 *  cube (the camera is the origin of this space). The contact point is the CENTRE, not the near
 *  face: the near-face formula shrinks with the player's sun-size multiplier, so a large saved sun
 *  pulled the aim down into a stubby shaft that stopped short of the disc. The centre is
 *  size-independent, so shots aimed here always land on the sun (the opaque cube's near-face depth
 *  occludes them just past the surface). The receiver beam uses this to READ the sun direction and
 *  extends past it: the column is the sun centre scaled out toward the effective far plane
 *  (see renderReceiverBeams). */
    private static Vec3 sunlightContact(Vector3f sunDir) {
        return new Vec3(sunDir.x * SunPosition.SUN_DISTANCE,
                sunDir.y * SunPosition.SUN_DISTANCE,
                sunDir.z * SunPosition.SUN_DISTANCE);
    }

    /** Beam thickness multiplier from the energy actually flowing through the beam (FE/t), so the
     *  shaft visibly swells with real throughput rather than with the structure's fixed rating.
     *  One decade per step: 1 k -> 0.1, 10 k -> 0.25, 100 k -> 0.5, 1 M -> 1, 10 M -> 2, 100 M -> 3,
     *  1 G -> 4, 10 G -> 5, 100 G -> 6, 1 T -> 7, 10 T -> 8, 100 T -> 9, 1000 T -> 10.
     *  1.0 is the reference width (the vanilla beacon beam this was forked from); the sub-1.0
     *  steps give a low-throughput beam a visibly thinner core instead of a barely-there sliver.
     *  Values under 1 kFE/t clamp to the thinnest step, so a beam never disappears entirely. */
    private static float tierScale(long throughputPerTick) {
        if (throughputPerTick < 1_000L) return 0.1F;
        if (throughputPerTick < 10_000L) return 0.25F;
        if (throughputPerTick < 100_000L) return 0.5F;
        if (throughputPerTick < 1_000_000L) return 1.0F;
        if (throughputPerTick < 10_000_000L) return 2.0F;
        if (throughputPerTick < 100_000_000L) return 3.0F;
        if (throughputPerTick < 1_000_000_000L) return 4.0F;
        if (throughputPerTick < 10_000_000_000L) return 5.0F;
        if (throughputPerTick < 100_000_000_000L) return 6.0F;
        if (throughputPerTick < 1_000_000_000_000L) return 7.0F;
        if (throughputPerTick < 10_000_000_000_000L) return 8.0F;
        if (throughputPerTick < 100_000_000_000_000L) return 9.0F;
        return 10.0F;
    }

    private static Vector3f[] perpendicularFrame(Vector3f axis) {
        Vector3f up = new Vector3f(0, 1, 0);
        Vector3f a = new Vector3f(up).cross(axis);
        if (a.lengthSquared() < 1e-6f) {
            a.set(1, 0, 0);
        }
        a.normalize();
        Vector3f b = new Vector3f(axis).cross(a).normalize();
        return new Vector3f[]{a, b};
    }

    /** Four side faces forming a square-section column from {@code base} running along {@code top},
     *  the direct analogue of the vanilla beacon's renderPart/renderQuad (four quads around a
     *  radius, v scrolling down the length). The column is built camera-relative (world - camera)
     *  against the AFTER_ENTITIES frustum-matrix stack, exactly like the receiver pass' anchors. */
    private static void addBeaconColumn(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                        float radius, float r, float g, float b, float alpha,
                                        float v0, float v1, float spinSin, float spinCos) {
        Vector3f axis = new Vector3f(top).normalize();
        Vector3f[] frame = perpendicularFrame(axis);
        Vector3f u = frame[0];
        Vector3f v = frame[1];

        // Spin the cross-section around the beam axis by the frame rotation, exactly like the
        // vanilla beacon's own sweep. u and v are orthonormal in the plane perpendicular to the
        // shaft, so a 2D rotation in their span is a rotation about the axis.
        float ux = u.x * spinCos + v.x * spinSin;
        float uy = u.y * spinCos + v.y * spinSin;
        float uz = u.z * spinCos + v.z * spinSin;
        float vx = -u.x * spinSin + v.x * spinCos;
        float vy = -u.y * spinSin + v.y * spinCos;
        float vz = -u.z * spinSin + v.z * spinCos;
        u = new Vector3f(ux, uy, uz);
        v = new Vector3f(vx, vy, vz);

        // Four cross-section corners in the plane perpendicular to the shaft.
        Vector3f c0 = new Vector3f(u).mul(-radius).add(new Vector3f(v).mul(-radius));
        Vector3f c1 = new Vector3f(u).mul(radius).add(new Vector3f(v).mul(-radius));
        Vector3f c2 = new Vector3f(u).mul(radius).add(new Vector3f(v).mul(radius));
        Vector3f c3 = new Vector3f(u).mul(-radius).add(new Vector3f(v).mul(radius));

        addBeaconFace(buffer, matrix, base, top, c0, c1, r, g, b, alpha, v0, v1);
        addBeaconFace(buffer, matrix, base, top, c1, c2, r, g, b, alpha, v0, v1);
        addBeaconFace(buffer, matrix, base, top, c2, c3, r, g, b, alpha, v0, v1);
        addBeaconFace(buffer, matrix, base, top, c3, c0, r, g, b, alpha, v0, v1);
    }

    private static void addBeaconFace(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                      Vector3f cornerA, Vector3f cornerB,
                                      float r, float g, float b, float alpha, float v0, float v1) {
        // Vanilla addVertex order: far corner first, then base; u runs 0..1 across the face.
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