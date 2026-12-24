package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.ability.OrbitalLaserAbility;
import com.fluxite.util.SunPosition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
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

/** Draws the orbital laser.
 *
 *  <p>The beam geometry here is a deliberate FORK of the collector sun-beam in
 *  {@link SunBeamRenderHandler} - the same two-layer beacon columns, the same UV layout and
 *  v-scroll, the same cross-section spin, the same reach-to-the-far-plane, down to the same
 *  constants and the same guard on a degenerate axis. That is the point: rather than a bespoke
 *  rounded prism that has to be debugged on its own, this starts from the one beam in this mod
 *  that is already known to look right, and the laser only changes what the sun-beam does not
 *  decide: where the columns start, how wide they are, and when they appear.
 *
 *  <p>Those differences, and nothing else:
 *  <ul>
 *   <li>Width comes from the module's slotted power upgrades instead of FE throughput, so the
 *       sun-beam's {@code tierScale} is replaced by {@link #beamScale} and the requested width is
 *       reached through the identical {@code CORE_RADIUS * scale} expression.</li>
 *   <li>Phase one adds three of the sun-beam's own columns at 120 degree spacing around the
 *       target, converging on it.</li>
 *   <li>Phase two is a single column that swells, holds at full width, then shrinks away.</li>
 *   <li>The texture is orbitallaser.png rather than sunbeam.png.</li>
 *  </ul>
 *
 *  <p>Like the receiver pass, this draws from AFTER_ENTITIES, where LevelRenderer has already
 *  loaded the frustum matrix into the model-view stack, so the stack is left untouched and
 *  camera-relative anchors (world - camera) are fed straight through. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserRenderHandler {

    // ── Forked verbatim from SunBeamRenderHandler ───────────────────────────
    /** The orbital laser's own beam texture, same role as sunbeam.png has there. */
    private static final ResourceLocation ORBITAL_LOCATION =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/orbitallaser.png");
    private static final RenderType ORBITAL_CORE = orbitalBeam(true);
    private static final RenderType ORBITAL_GLOW = orbitalBeam(true);
    private static final int FULL_BRIGHT = 15728880;
    private static final float CORE_RADIUS = 0.2F;
    private static final float GLOW_RADIUS = CORE_RADIUS * OrbitalLaserAbility.BEAM_GLOW_RATIO;
    // The fork's BEAM_TILE_V_SCALE (24/48) is superseded by V_TILE_BLOCKS below, which states
    // the same rate in the units that actually matter here.
    private static final float GLOW_ALPHA = 32F / 255F;
    /** The beam is translucent so you can stand inside it and still see out, and still see its
     *  texture on the far walls. The core used to be opaque (alpha 1) on the fork's non-transparent
     *  render type, which hid everything behind it; it now shares the glow's translucent type. */
    private static final float CORE_ALPHA = 0.6F;
    // ── End fork ────────────────────────────────────────────────────────────

    /** {@link RenderType#beaconBeam} with culling switched off, and nothing else changed.
     *
     *  <p>The beam is a thin translucent shell you can stand inside, and beaconBeam's composite
     *  state takes the builder's default cull state - back faces are discarded. From outside
     *  that is what you want; from inside it means the far walls vanish and you see no beam at
     *  all, just the world. Culling here has to be off in the render type's own state rather
     *  than via a RenderSystem call, because the composite state re-applies its cull setting
     *  every time the batch is flushed.
     *
     *  <p>The shard order and the transparent/non-transparent pairs are transcribed from
     *  beaconBeam's own composite state (bytecode, not guesswork): beam shader, the texture at
     *  no-mipmap/no-blur, TRANSLUCENT+COLOR_WRITE when transparent and
     *  NO_TRANSPARENCY+COLOR_DEPTH_WRITE when not, in a BLOCK-format quad buffer. */
    private static RenderType orbitalBeam(boolean transparent) {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
                .setShaderState(RenderStateShard.RENDERTYPE_BEACON_BEAM_SHADER)
                .setTextureState(new RenderStateShard.TextureStateShard(ORBITAL_LOCATION, false, false))
                .setTransparencyState(transparent
                        ? RenderStateShard.TRANSLUCENT_TRANSPARENCY : RenderStateShard.NO_TRANSPARENCY)
                .setWriteMaskState(transparent
                        ? RenderStateShard.COLOR_WRITE : RenderStateShard.COLOR_DEPTH_WRITE)
                .setCullState(RenderStateShard.NO_CULL)
                .createCompositeState(false);
        return RenderType.create("fluxite_orbital_beam", DefaultVertexFormat.BLOCK,
                VertexFormat.Mode.QUADS, 256, state);
    }

    /** Ticks the three spin-in beams spend converging. */
    public static final float SPIN_TICKS = 45.0F;
    /** Ticks the thick beam takes to swell out to its full width. */
    public static final float GROW_TICKS = 30.0F;
    /** Ticks it then spends shrinking back down to nothing. Its full-width hold in between comes
     *  from the shot itself (OrbitalLaserAbility.holdTicks), not from here. */
    public static final float SHRINK_TICKS = 30.0F;

    private static final float SPIN_START_RADIUS = 10.0F;
    private static final float SPIN_MIN_RADIUS = 0.05F;
    private static final float SPIN_TURNS = 2.0F;
    private static final int SPIN_BEAM_COUNT = 3;
    /** Half-width of each spin-in beam, in blocks. They are a hairline; only the merged beam
     *  is sized by the module's upgrades. */
    private static final float SPIN_BEAM_HALF_WIDTH = 0.1F;
    /** How far the near end of every column is pushed back down the beam's line, past the
     *  target block. Lives on OrbitalLaserAbility so the server-side damage volume uses the same
     *  figure - what is hit has to match what is drawn.
     *  {@link com.fluxite.ability.OrbitalLaserAbility#BASE_EXTENSION} */
    private static final float BASE_EXTENSION = OrbitalLaserAbility.BASE_EXTENSION;
    /** Faces the beam's circular cross-section is built from. The collector beam uses four,
     *  which is a square; the laser needs to read as a round column, and it can be tens of
     *  blocks across, where four sides is visibly a box. */
    private static final int BEAM_SIDES = 16;
    /** Multiplier on the collector's texture scroll rate. At the collector's pace the crawl is
     *  barely perceptible along a beam hundreds of blocks long. */
    private static final float SCROLL_SPEED = 4.0F;
    /** Blocks of beam width one copy of the sprite covers. Tiling once per block packed a 33-block
     *  beam with 33 copies of an 8px texture and read as a field of dots. */
    private static final float U_TILE_BLOCKS = 8.0F;
    /** Blocks of beam LENGTH one copy of the sprite covers - this is the "how big does the
     *  texture look" knob along the beam, and it was the one that mattered.
     *
     *  <p>The collector sun-beam's own rate works out at one copy every 2 blocks, which over a
     *  400-block orbital beam is ~200 glow copies (and ~500 core copies, since the core tile is
     *  2.5x longer). That is far too fine to read as anything but noise. At 8 the same beam
     *  carries ~50, four times fewer, which is what makes the sprite legible.
     *
     *  <p>Expressed as blocks-per-copy rather than as the fork's raw multiplier so the number
     *  here means what it says; V_TILE_BLOCKS = 2 reproduces the collector's rate exactly. */
    private static final float V_TILE_BLOCKS = 16.0F;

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
        // The light-emitting layers (white-hot core, halos, rings, flares) go on top of the base beam.
        OrbitalLaserEffects.render(buffers, camera, OrbitalLaserClientState.shots(), level,
                gameTime, partialTick);
        // Sky portals for advanced-module shots. Drawn after the ordinary beams so the falling
        // column sits in front of the rift that spawned it.
        SkyPortalRenderer.render(buffers, camera, level, gameTime, partialTick);
    }

    /** Selection box on the block being targeted, tinted with the player's own network colour. */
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

        // Rough footprint: solid ring for the beam itself, dashed ring for the impact blast.
        float width = OrbitalLaserClientState.targetWidth();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        radiusOutline(lines, minecraft.level, camera, pos, width * 0.5F, false, r, g, b, 1.0F);
        radiusOutline(lines, minecraft.level, camera, pos, OrbitalLaserAbility.impactPower(width), true,
                r, g, b, 0.75F);
        buffers.endBatch(RenderType.lines());
    }

    /** How far above and below the target the outline looks for ground to hug. */
    private static final int OUTLINE_SEARCH = 12;

    private static void radiusOutline(VertexConsumer lines, Level level, Vec3 camera, BlockPos target,
                                      float radius, boolean dashed, float r, float g, float b, float a) {
        if (level == null) return;
        PoseStack.Pose pose = new PoseStack().last();
        int segments = Math.max(32, Math.min(160, Math.round(radius * 10.0F)));
        Vec3 previous = outlinePoint(level, target, radius, 0);
        for (int i = 1; i <= segments; i++) {
            Vec3 next = outlinePoint(level, target, radius, i * Math.PI * 2.0 / segments);
            if (!dashed || (i & 1) == 0) {
                Vec3 along = next.subtract(previous).normalize();
                for (Vec3 p : new Vec3[]{previous, next}) {
                    lines.addVertex(pose.pose(), (float) (p.x - camera.x), (float) (p.y - camera.y), (float) (p.z - camera.z))
                            .setColor(r, g, b, a)
                            .setNormal(pose, (float) along.x, (float) along.y, (float) along.z);
                }
            }
            previous = next;
        }
    }

    /** A point on the circle around the target, dropped onto the nearest ground below the search
     *  ceiling; at the target's own height if there is none. */
    private static Vec3 outlinePoint(Level level, BlockPos target, float radius, double angle) {
        double x = target.getX() + 0.5 + Math.cos(angle) * radius;
        double z = target.getZ() + 0.5 + Math.sin(angle) * radius;
        BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
        boolean openAbove = false;
        for (int dy = OUTLINE_SEARCH; dy >= -OUTLINE_SEARCH; dy--) {
            probe.set(x, target.getY() + dy, z);
            var shape = level.getBlockState(probe).getCollisionShape(level, probe);
            if (shape.isEmpty()) {
                openAbove = true;
            } else if (openAbove) {
                return new Vec3(x, probe.getY() + shape.max(net.minecraft.core.Direction.Axis.Y) + 0.05, z);
            }
        }
        return new Vec3(x, target.getY() + 1.05, z);
    }

    private static void renderShots(MultiBufferSource.BufferSource buffers, PoseStack poseStack, Vec3 camera,
                                     List<OrbitalLaserClientState.Shot> shots, Level level,
                                     long gameTime, float partialTick) {
        if (shots.isEmpty()) return;

        Matrix4f matrix = poseStack.last().pose();

        // ── Forked from SunBeamRenderHandler.renderReceiverBeams ───────────
        Vector3f sunDirection = SunPosition.direction(level.getTimeOfDay(partialTick));
        // The sun's centre as a camera-relative offset.
        Vector3f sunOffset = new Vector3f(sunDirection).mul(SunPosition.SUN_DISTANCE);

        float fogStart = RenderSystem.getShaderFogStart();
        float fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setShaderFogStart(1_000_000f);
        RenderSystem.setShaderFogEnd(2_000_000f);

        try {
        VertexConsumer core = buffers.getBuffer(ORBITAL_CORE);
        VertexConsumer glow = buffers.getBuffer(ORBITAL_GLOW);

        double farBlocks = Minecraft.getInstance().options.getEffectiveRenderDistance() * 64.0;
        float reach = (float) Math.max(SunPosition.SUN_DISTANCE, farBlocks * 0.95);
        // v-scroll phase, negated vs the vanilla beacon so energy crawls DOWN toward the target.
        // Same construction as the collector beam, sped up: at the collector's rate the crawl
        // is barely perceptible over a beam hundreds of blocks long.
        float scroll = -((float) Math.floorMod(gameTime, 40) + partialTick) * SCROLL_SPEED;
        float f2 = (float) (scroll * 0.2F - Math.floor(scroll * 0.1F));
        // Cross-section spin, the same sweep the vanilla beacon applies to its own cross-section.
        float rotationDeg = ((float) Math.floorMod(gameTime, 40) + partialTick) * 2.25F - 45.0F;
        float spinCos = (float) Math.cos(rotationDeg * 0.0174532925F);
        float spinSin = (float) Math.sin(rotationDeg * 0.0174532925F);
        // ── End fork ────────────────────────────────────────────────────────

        for (OrbitalLaserClientState.Shot shot : shots) {
            float elapsed = (gameTime - shot.startTime) + partialTick;
            if (elapsed < 0.0F) continue;

            Vector3f centre = new Vector3f(
                    (float) (shot.pos.getX() + 0.5 - camera.x),
                    (float) (shot.pos.getY() + 0.5 - camera.y),
                    (float) (shot.pos.getZ() + 0.5 - camera.z));
            // The drawn column starts below/past the target down the beam's own line, so it
            // still reads as reaching the block from any angle instead of stopping flush on the
            // near face. The extension is the depth this shot is actually boring, not a fixed
            // over-extension, so the beam carries on down through the shaft it is digging
            // instead of leaving the excavation hanging below it with nothing reaching into it.
            int cutDepth = OrbitalLaserAbility.cutDepth(shot.pos.getY(),
                    level.getMinBuildHeight(), shot.maxWidth * 0.5F, shot.holdTicks);
            float extension = BASE_EXTENSION + cutDepth;

            // A sun shot arrives along the sun's direction from the sun itself. A portal shot has
            // no sun behind it - that is the whole reason the portal exists - so it falls straight
            // down from the rift instead. Without this the beam still tracks the sun/moon position,
            // which at night points at nothing and leaves the column visibly off-target.
            Vector3f origin;
            Vector3f direction;
            if (shot.portal) {
                BlockPos anchor = SkyPortalState.anchorFor(shot.pos, level.getMaxBuildHeight());
                origin = new Vector3f(
                        (float) (anchor.getX() + 0.5 - camera.x),
                        (float) (anchor.getY() + 0.5 - camera.y),
                        (float) (anchor.getZ() + 0.5 - camera.z));
                direction = new Vector3f(0.0F, 1.0F, 0.0F);
            } else {
                origin = sunOffset;
                direction = sunDirection;
            }
            Vector3f base = new Vector3f(centre).sub(new Vector3f(direction).mul(extension));

            float r = ((shot.color >> 16) & 0xFF) / 255.0F;
            float g = ((shot.color >> 8) & 0xFF) / 255.0F;
            float b = (shot.color & 0xFF) / 255.0F;

            if (elapsed < SPIN_TICKS) {
                renderSpinIn(core, glow, matrix, base, origin, reach, r, g, b, elapsed,
                        shot.phaseOffset, f2, spinSin, spinCos);
            } else {
                renderThickBeam(core, glow, matrix, base, origin, reach, r, g, b,
                        elapsed - SPIN_TICKS, shot.maxWidth, shot.holdTicks, f2, spinSin, spinCos);
            }
        }

        buffers.endBatch(ORBITAL_GLOW);
        buffers.endBatch(ORBITAL_CORE);
        } finally {
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
    }

    /** Phase one: three of the collector beam's columns, evenly spaced around the target,
     *  running in along the sun's line while their spacing closes so they converge on it. */
    private static void renderSpinIn(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f base,
                                     Vector3f sunOffset, float reach, float r, float g, float b,
                                     float elapsed, float phaseOffset, float vScroll,
                                     float spinSin, float spinCos) {
        float progress = Math.min(1.0F, elapsed / SPIN_TICKS);
        float radius = SPIN_START_RADIUS * (1.0F - progress);
        if (radius < SPIN_MIN_RADIUS) return;

        float angle = (phaseOffset + progress * SPIN_TURNS) * TAU;
        // Orbit circle lies in the plane perpendicular to the sun, matching how the sun-beam
        // builds its perpendicular frame around the shaft.
        Vector3f[] frame = perpendicularFrame(sunOffset);

        for (int i = 0; i < SPIN_BEAM_COUNT; i++) {
            float beamAngle = angle + i * (TAU / SPIN_BEAM_COUNT);
            Vector3f foot = new Vector3f(base)
                    .add(new Vector3f(frame[0]).mul((float) Math.cos(beamAngle) * radius))
                    .add(new Vector3f(frame[1]).mul((float) Math.sin(beamAngle) * radius));
            Vector3f top = farPointFrom(sunOffset, reach, foot);
            if (top.lengthSquared() < 1e-4f) continue;

            addBeamColumn(core, glow, matrix, foot, top, beamScale(SPIN_BEAM_HALF_WIDTH),
                    r, g, b, vScroll, spinSin, spinCos);
        }
    }

    /** Phase two: one collector-beam column swelling out to full width, holding, then
     *  shrinking away. The damage phase would sit in the hold, once it exists. */
    private static void renderThickBeam(VertexConsumer core, VertexConsumer glow, Matrix4f matrix, Vector3f base,
                                        Vector3f sunOffset, float reach, float r, float g, float b,
                                        float elapsed, float maxWidth, int holdTicks,
                                        float vScroll, float spinSin, float spinCos) {
        float halfWidth = thickHalfWidth(elapsed, maxWidth, holdTicks);
        if (halfWidth <= 0.0F) return;

        Vector3f top = farPointFrom(sunOffset, reach, base);
        if (top.lengthSquared() < 1e-4f) return;

        addBeamColumn(core, glow, matrix, base, top, beamScale(halfWidth), r, g, b,
                vScroll, spinSin, spinCos);
    }

    /** The thick beam's half-width in blocks at {@code elapsed} ticks past the spin-in, or 0 once
     *  it has shrunk away. Shared so anything that tracks the beam's width - currently just the
     *  floor particle spray - stays in step with what is actually drawn instead of repeating the
     *  curve and drifting out of sync with it. */
    public static float thickHalfWidth(float elapsed, float maxWidth, int holdTicks) {
        float full = maxWidth * 0.5F;

        if (elapsed < 0.0F) return 0.0F; // still in the spin-in: no thick beam yet
        if (elapsed < GROW_TICKS) {
            return SPIN_BEAM_HALF_WIDTH + (full - SPIN_BEAM_HALF_WIDTH) * (elapsed / GROW_TICKS);
        }
        if (elapsed < GROW_TICKS + holdTicks) {
            return full;
        }
        float shrink = (elapsed - GROW_TICKS - holdTicks) / SHRINK_TICKS;
        if (shrink >= 1.0F) return 0.0F;
        return full * (1.0F - shrink);
    }

    /** Converts a desired half-width in blocks into the sun-beam's scale factor, so the forked
     *  {@code CORE_RADIUS * scale} expression lands on exactly that width. */
    private static float beamScale(float halfWidth) {
        return halfWidth / CORE_RADIUS;
    }

    /** The sun-beam's far end, expressed as the delta it wants from {@code base}. Forked from
     *  renderReceiverBeams: the sun centre scaled out toward the effective far plane, minus the
     *  base so the column runs along the sun's line. */
    static Vector3f farPointFrom(Vector3f sunOffset, float reach, Vector3f base) {
        float k = reach / SunPosition.SUN_DISTANCE;
        return new Vector3f(
                sunOffset.x * k - base.x,
                sunOffset.y * k - base.y,
                sunOffset.z * k - base.z);
    }

    /** The collector beam's own two-layer draw, plus horizontal tiling.
     *
     *  <p>Tiling: the fork's UVs run u 0..1 across a face, which is correct for the collector's
     *  hairline beam but smears the sprite across a 33-block-wide orbital beam. {@code u1} is
     *  therefore the number of texture repeats across the face, floored at one, so a narrow beam
     *  keeps the original single-tile look while a wide one tiles instead of stretching.
     *
     *  <p>There is deliberately no inner shell. An earlier pass added a narrower third column
     *  to give the beam an inside, which just stacked another translucent layer over the same
     *  view. Standing inside works off the existing walls instead: culling is off for the draw,
     *  so the far walls are textured and visible from within while still reading as see-through. */
    private static void addBeamColumn(VertexConsumer core, VertexConsumer glow, Matrix4f matrix,
                                      Vector3f base, Vector3f top, float scale,
                                      float r, float g, float b, float vScroll,
                                      float spinSin, float spinCos) {
        float shaftLen = top.length();
        float v0 = vScroll;
        // One copy of the sprite every V_TILE_BLOCKS along the beam, instead of the collector's
        // one-every-2. The core keeps its 0.5 / CORE_RADIUS lead over the glow, so the two layers
        // still crawl at different rates exactly as the forked beam does.
        float tiles = shaftLen / V_TILE_BLOCKS;
        float coreV1 = tiles * (0.5F / CORE_RADIUS) + vScroll;
        float glowV1 = tiles + vScroll;

        float coreRadius = CORE_RADIUS * scale;
        float glowRadius = GLOW_RADIUS * scale;

        addBeaconColumn(core, matrix, base, top, coreRadius, r, g, b, CORE_ALPHA,
                v0, coreV1, tilesAcross(coreRadius), spinSin, spinCos);
        addBeaconColumn(glow, matrix, base, top, glowRadius, r, g, b, GLOW_ALPHA,
                v0, glowV1, tilesAcross(glowRadius), spinSin, spinCos);
    }

    /** Texture repeats across a face of the given half-width. One repeat every {@link #U_TILE_BLOCKS}
     *  blocks of width, floored at a single tile. Tiling once per block (the earlier setting)
     *  packed a 33-block beam with 33 copies of an 8px sprite, which read as a field of dots
     *  rather than a beam; a repeat every 8 blocks gives the sprite room to actually be seen. */
    static float tilesAcross(float halfWidth) {
        return Math.max(1.0F, halfWidth * 2.0F / U_TILE_BLOCKS);
    }

    // ── Forked verbatim from SunBeamRenderHandler ───────────────────────────
    static Vector3f[] perpendicularFrame(Vector3f axis) {
        Vector3f up = new Vector3f(0, 1, 0);
        Vector3f a = new Vector3f(up).cross(axis);
        if (a.lengthSquared() < 1e-6f) {
            a.set(1, 0, 0);
        }
        a.normalize();
        Vector3f b = new Vector3f(axis).cross(a).normalize();
        return new Vector3f[]{a, b};
    }

    /** A closed round column of {@link #BEAM_SIDES} flat faces running from {@code base} along
     *  {@code top}. Structurally the collector beam's addBeaconColumn - same perpendicular
     *  frame, same cross-section spin, same face vertex order and UVs - with the four square
     *  corners replaced by points around a circle, so the beam reads as round instead of as a
     *  box. Forked from SunBeamRenderHandler with two changes: the circle, and {@code u1}
     *  replacing the hardcoded u = 1 so the sprite tiles across a wide face. */
    static void addBeaconColumn(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                        float radius, float r, float g, float b, float alpha,
                                        float v0, float v1, float u1, float spinSin, float spinCos) {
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

        // Consecutive points around the circle, one quad between each pair. Every face shares
        // u = 0 -> u1 across it, so the tiling stays continuous around the circumference.
        // Plain float maths with a sin/cos table: this runs for every beam, twice (core and glow),
        // every frame, and used to allocate about eight vectors per side. Each side's second corner
        // is the next side's first, so every ring point is computed once.
        float ax = u.x * (SIDE_COS[0] * radius) + v.x * (SIDE_SIN[0] * radius);
        float ay = u.y * (SIDE_COS[0] * radius) + v.y * (SIDE_SIN[0] * radius);
        float az = u.z * (SIDE_COS[0] * radius) + v.z * (SIDE_SIN[0] * radius);
        for (int i = 1; i <= BEAM_SIDES; i++) {
            float bx = u.x * (SIDE_COS[i] * radius) + v.x * (SIDE_SIN[i] * radius);
            float by = u.y * (SIDE_COS[i] * radius) + v.y * (SIDE_SIN[i] * radius);
            float bz = u.z * (SIDE_COS[i] * radius) + v.z * (SIDE_SIN[i] * radius);
            addBeaconFace(buffer, matrix, base, top, ax, ay, az, bx, by, bz, r, g, b, alpha, v0, v1, u1);
            ax = bx;
            ay = by;
            az = bz;
        }
    }

    private static final float[] SIDE_COS = new float[BEAM_SIDES + 1];
    private static final float[] SIDE_SIN = new float[BEAM_SIDES + 1];
    static {
        for (int i = 0; i <= BEAM_SIDES; i++) {
            float angle = i * TAU / BEAM_SIDES;
            SIDE_COS[i] = (float) Math.cos(angle);
            SIDE_SIN[i] = (float) Math.sin(angle);
        }
    }

    private static void addBeaconFace(VertexConsumer buffer, Matrix4f matrix, Vector3f base, Vector3f top,
                                      float aX, float aY, float aZ, float bX, float bY, float bZ,
                                      float r, float g, float b, float alpha, float v0, float v1, float u1) {
        // Vanilla addVertex order: far corner first, then base; u runs 0..u1 across the face.
        buffer.addVertex(matrix, base.x + top.x + aX, base.y + top.y + aY, base.z + top.z + aZ)
                .setColor(r, g, b, alpha).setUv(0, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + aX, base.y + aY, base.z + aZ)
                .setColor(r, g, b, alpha).setUv(0, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + bX, base.y + bY, base.z + bZ)
                .setColor(r, g, b, alpha).setUv(u1, v1)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
        buffer.addVertex(matrix, base.x + top.x + bX, base.y + top.y + bY, base.z + top.z + bZ)
                .setColor(r, g, b, alpha).setUv(u1, v0)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(0, 1, 0);
    }
    // ── End fork ────────────────────────────────────────────────────────────
}