package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.config.DysonConfig;
import com.fluxite.data.CubeGrid;
import com.fluxite.data.SailMoveTask;
import com.fluxite.data.SpherePixel;
import com.fluxite.util.SunCubeOrientation;
import com.fluxite.util.SunPosition;

import com.mojang.blaze3d.shaders.FogShape;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.UUID;

/** Sky cube carrying the Dyson sphere grid, drawn at the vanilla sun position. */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class DysonSphereRenderer {

    /** The dyson layer rides just clear of the sun cube. */
    private static final float OVERLAY_SCALE = 1.08f;
    /** Opaque sun-cube faces within ~6 degrees of edge-on draw as a thin yellow sliver stuck on the
     *  silhouette ("sides of the sun through the sun"), so they are culled there while any genuinely
     *  facing cube face still renders. The translucent dyson grid keeps going right down to the rim. */
    private static final float SUN_FACE_DOT = 0.1f;
    private static final float MIN_SUN_ELEVATION = -0.15f;

    private static final ResourceLocation SUN_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/sun.png");
    /** The dyson structure's texture - a 4x4 sheet of connection tiles (dyson.png). A fully-built
     *  cell samples the one tile matching its live connections to complete neighbours owned by the
     *  same player, so the frame reads as one connected structure across a player's territory. */
    private static final ResourceLocation DYSON_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/dyson.png");
    /** A single sail's sprite, drawn over un-finished cells while their sails accumulate. */
    private static final ResourceLocation SAIL_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/swarm.png");

    /** A laser array bolted onto a finished frame. One flat cell - no connection atlas - because
     *  an array is a fitting ON the cell, not a link in a run of frames, so it reads the same
     *  whatever its neighbours happen to be doing. */
    private static final ResourceLocation LASER_TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/gui/laser.png");

    // Direction bits for the 4x4 dyson atlas: a cell's mask says which of its four neighbours are
    // dyson-complete and owned by the same player.  Each of the 16 masks maps to exactly one tile,
    // so a fully-built cell samples the tile whose struts it must connect to, and a player's
    // structure reads as one connected frame across their own territory.
    private static final int DIR_SOUTH = 1;
    private static final int DIR_WEST = 2;
    private static final int DIR_EAST = 4;
    private static final int DIR_NORTH = 8;

    /** The 4x4 connection map, rows north->south as presented (top row 1 = north edge of the face),
     *  columns west->east: row 1 / col 1 is the north-west block. */
    private static final int[][] DYSON_MAP = {
            {5, 1, 3, 0},          // se / s / sw / none
            {4, 15, 2, 9},         // e / nswe / w / ns
            {12, 8, 10, 6},        // ne / n / nw / ew
            {14, 13, 11, 7},       // ewn / nse / nsw / ews
    };

    /** Inverse of {@link #DYSON_MAP}: a connection mask (0..15) to the atlas tile showing it.
     *  Every mask appears exactly once, so the lookup is a flat table built once.  Value is the
     *  row-major tile index (row * 4 + col) inside the 4x4 dyson.png sheet. */
    private static final int[] MASK_TO_TILE = new int[DYSON_MAP.length * DYSON_MAP[0].length];

    static {
        for (int r = 0; r < DYSON_MAP.length; r++) {
            for (int c = 0; c < DYSON_MAP[r].length; c++) {
                MASK_TO_TILE[DYSON_MAP[r][c]] = r * DYSON_MAP[r].length + c;
            }
        }
    }

    /** The cube's six faces in the GUI picker's order (see SphereCubeWidget#FACE_PLACEMENT):
     *  0 = +Z, 1 = -Z, 2 = +X, 3 = -X, 4 = -Y, 5 = +Y (top/bottom swapped on the in-game sun).
     *
     *  Entries are in units of half the cube's edge (so the cube spans -1..+1 per axis): the
     *  (u = 0, v = 0) corner, plus the edge vectors that walk u across the face and v down it as
     *  seen from outside. Cell (col, row) is then the 1/N slice from (col/N, row/N) for an
     *  N x N grid - the same u/v convention the GUI uses, which is what makes pixel index
     *  row * N + col land in the same place in both cubes. */
    private static final Vector3f[] FACE_ORIGIN = {
            new Vector3f(-1f, 1f, 1f),    // +Z: top-left, looking at the face from outside
            new Vector3f(1f, 1f, -1f),    // -Z
            new Vector3f(1f, 1f, 1f),     // +X
            new Vector3f(-1f, 1f, -1f),   // -X
            new Vector3f(-1f, -1f, 1f),   // face 4 = -Y: south-west corner, looking up at it
            new Vector3f(-1f, 1f, -1f),   // face 5 = +Y: north-west corner, looking down at it
    };

    private static final Vector3f[] FACE_U = {
            new Vector3f(2f, 0f, 0f),     // +Z: +X runs "right" across this face
            new Vector3f(-2f, 0f, 0f),    // -Z: mirrored, so it still runs right seen from outside
            new Vector3f(0f, 0f, -2f),    // +X: -Z runs "right", seen from +X
            new Vector3f(0f, 0f, 2f),     // -X
            new Vector3f(2f, 0f, 0f),     // face 4 = -Y
            new Vector3f(2f, 0f, 0f),     // face 5 = +Y: +X runs "right", looking down
    };

    private static final Vector3f[] FACE_V = {
            new Vector3f(0f, -2f, 0f),    // every side face steps "down" along -Y
            new Vector3f(0f, -2f, 0f),
            new Vector3f(0f, -2f, 0f),
            new Vector3f(0f, -2f, 0f),
            new Vector3f(0f, 0f, -2f),    // face 4 = -Y: -Z (north) runs "down", looking up
            new Vector3f(0f, 0f, 2f),     // face 5 = +Y: +Z (south) runs "down", looking down
    };

    private static final Vector3f[] FACE_NORMAL = {
            new Vector3f(0f, 0f, 1f),
            new Vector3f(0f, 0f, -1f),
            new Vector3f(1f, 0f, 0f),
            new Vector3f(-1f, 0f, 0f),
            new Vector3f(0f, -1f, 0f),
            new Vector3f(0f, 1f, 0f),
    };

    /** Face edge vectors / normal for other views of the same cube (the GUI picker derives its
     *  face placement from these, so it can never be a mirror image of the world cube). Copies. */
    public static Vector3f faceU(int face) { return new Vector3f(FACE_U[face]); }
    public static Vector3f faceV(int face) { return new Vector3f(FACE_V[face]); }
    public static Vector3f faceNormal(int face) { return new Vector3f(FACE_NORMAL[face]); }

    /** The sun cube + dyson cells use the vanilla render types exactly as named - Iris shader packs
 *  map vanilla render types onto their own pipeline, so this survives shaders, where a custom
 *  render type / custom core shader goes invisible.  NEW_ENTITY vertices (the format these render
 *  types require) carry a neutral overlay/fullbright-lightmap/up-normal payload.
 *
 *  The sun itself uses {@link RenderType#entityCutoutNoCull}: opaque + depth-writing (unlike the
 *  translucent cell layers), so far-side dyson cells behind its near faces get depth-culled no
 *  matter what order anything draws in - the grid can only ever sit in front of the sun, never
 *  through it.  Cull is off specifically because the FACE_V grid convention winds each face
 *  clockwise as seen from outside, which a terrain "solid" pass would back-face cull (the sun
 *  vanished entirely when that happened). */
    private static final RenderType SUN_CUBE = RenderType.entityCutoutNoCull(SUN_TEXTURE);
    private static final RenderType SAIL_CELL_FILL = RenderType.entityTranslucentEmissive(SAIL_TEXTURE);
    private static final RenderType DYSON_CELL_FILL = RenderType.entityTranslucentEmissive(DYSON_TEXTURE);
    private static final RenderType LASER_CELL_FILL = RenderType.entityTranslucentEmissive(LASER_TEXTURE);

    /** Flat untextured quads, still used for the sail-move dots. */
    private static final RenderType SUN_CELL_FILL = RenderType.create(
            "fluxite_dyson_cell_dots",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            8192,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false));

private DysonSphereRenderer() {}
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;

        Minecraft minecraft = Minecraft.getInstance();
        Level level = minecraft.level;
        // Only dimensions with a sun: the Nether/End draw their own skies.
        if (level == null || !level.dimensionType().hasSkyLight()) return;

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vector3f sunDirection = SunPosition.direction(level.getTimeOfDay(partialTick));
        if (sunDirection.y <= MIN_SUN_ELEVATION) return;

        // Vanilla fades its own sun out in rain (LevelRenderer#renderSky); match that instead
        // of hanging a cube in a sky that has no sun in it.
        float fade = 1f - level.getRainLevel(partialTick);
        if (fade <= 0.001f) return;

        // AFTER_SKY is dispatched with a null pose stack, so make one.
        PoseStack poseStack = new PoseStack();

        // The level's passes set the model-view matrix and then place geometry relative to the
        // camera; pushing it here lets the translations below be plain world-space offsets.
        Matrix4fStack modelViewStack = RenderSystem.getModelViewStack();
        modelViewStack.pushMatrix().mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();

        try {
            // The sky is drawn with fog switched off; our cube is 384 blocks away, straight in the
            // path of the main pass's fog, which would otherwise wash it out to fully transparent
            // (the vanilla emissive program multiplies by linear_fog_fade() by distance).  Sink the
            // whole draw into a fog-free window and put the caller's fog back once flushed.
            float fogStart = RenderSystem.getShaderFogStart();
            float fogEnd = RenderSystem.getShaderFogEnd();
            float[] fogColor = RenderSystem.getShaderFogColor();
            FogShape fogShape = RenderSystem.getShaderFogShape();
            RenderSystem.setShaderFogStart(Float.MAX_VALUE);
            RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
            renderSunCube(poseStack, minecraft.renderBuffers().bufferSource(), sunDirection, fade,
                    level.getGameTime() + partialTick, level.getDayTime());
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
            RenderSystem.setShaderFogColor(fogColor[0], fogColor[1], fogColor[2], fogColor[3]);
            RenderSystem.setShaderFogShape(fogShape);
        } finally {
            modelViewStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    // ─── Sun shader-light pinning ────────────────────────────────────────────

    /** The opaque cutout sun shades vertices through minecraft_mix_light(Light0,Light1,Normal,Color)
     *  (light.glsl: lightAccum = min(1.0, (light0+light1)*0.6 + 0.4)), so whatever light directions
     *  that frame moment happens to carry dims the cube - the gui item pair both point down and would
     *  hold the up-normal faces at ~0.4, the old unlit look being the reference.  Pinning both lights
     *  to straight-up makes every cube face (normal +Y or its world rotation) saturate to exactly 1.0
     *  brightness, and captures the previous directions from the currently bound shader so the frame
     *  can be restored. Never touches the GL colour clamp (BufferBuilder.setColor writes a raw byte,
     *  so >1.0 vertex colours wrap): the pin lives entirely in the shader uniforms. */
    private static Vector3f[] pinSunLights() {
        Vector3f[] previous = null;
        ShaderInstance shader = RenderSystem.getShader();
        if (shader != null && shader.LIGHT0_DIRECTION != null && shader.LIGHT1_DIRECTION != null) {
            previous = new Vector3f[] {
                    new Vector3f(shader.LIGHT0_DIRECTION.getFloatBuffer()),
                    new Vector3f(shader.LIGHT1_DIRECTION.getFloatBuffer())
            };
        }
        RenderSystem.setShaderLights(new Vector3f(0f, 1f, 0f), new Vector3f(0f, 1f, 0f));
        return previous;
    }

    private static void unpinSunLights(Vector3f[] previous) {
        if (previous != null) {
            RenderSystem.setShaderLights(previous[0], previous[1]);
        }
    }

    /** Renders the sun cube + dyson cell layers as a small hologram centered at the current pose origin. */
    public static void renderHologram(PoseStack poseStack, MultiBufferSource.BufferSource buffers, float gameTimeT,
                                      long dayTime) {
        // Same turn as the real sun today, plus a slow hover: each axis drifts back and forth
        // inside a HOLOGRAM_DRIFT_RANGE_DEG-wide window, every axis on its own period/phase so
        // it never looks like a loop.
        poseStack.pushPose();
        float half = (float) Math.toRadians(HOLOGRAM_DRIFT_RANGE_DEG * 0.5);
        poseStack.mulPose(new Quaternionf().rotationXYZ(
                half * Mth.sin(gameTimeT * Mth.TWO_PI / HOLOGRAM_DRIFT_PERIOD_X),
                half * Mth.sin(gameTimeT * Mth.TWO_PI / HOLOGRAM_DRIFT_PERIOD_Y + 2.1f),
                half * Mth.sin(gameTimeT * Mth.TWO_PI / HOLOGRAM_DRIFT_PERIOD_Z + 4.2f)));
        poseStack.mulPose(SunCubeOrientation.forDayTime(dayTime));
        try {
            renderHologramCube(poseStack, buffers, gameTimeT);
        } finally {
            poseStack.popPose();
        }
    }

    /** Total width, in degrees, of the hologram's hover on each axis (+/- half of it). */
    private static final float HOLOGRAM_DRIFT_RANGE_DEG = 2f;
    /** Hover periods in ticks, deliberately unrelated so the three axes drift out of step. */
    private static final float HOLOGRAM_DRIFT_PERIOD_X = 211f;
    private static final float HOLOGRAM_DRIFT_PERIOD_Y = 277f;
    private static final float HOLOGRAM_DRIFT_PERIOD_Z = 347f;

    private static void renderHologramCube(PoseStack poseStack, MultiBufferSource.BufferSource buffers, float gameTimeT) {
        float halfSize = 0.28f * 0.8f;
        float scale = halfSize / (SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier());
        float world = SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier() * scale;
        Matrix4f pose = poseStack.last().pose();
        for (int face = 0; face < 6; face++) {
            emitFaceScaled(buffers.getBuffer(SUN_CUBE), pose, face, scale, 1f);
        }
        for (int face = 0; face < 6; face++) {
            renderCellLayersScaled(buffers, pose, face, 1f, scale * OVERLAY_SCALE);
        }
        emitMoveDotsScaled(buffers.getBuffer(SUN_CELL_FILL), pose, gameTimeT, 1f, world);
        emitStructureMoveScaled(buffers, pose, gameTimeT, 1f, scale * OVERLAY_SCALE);
    }

    /** Draws just the in-flight move visuals in cube-local space. The real sun and the terminal
     *  hologram already share this path through their own pose stacks; the GUI cube calls it with a
     *  unit cube so its pixel moves arc and fold exactly like the two 3D views. */
    public static void renderMoves(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                   float gameTimeT, float fade, float worldSize, float dotScale) {
        renderMoves(poseStack, buffers, gameTimeT, fade, worldSize, dotScale, null);
    }

    /** {@code cullOrientation}, when supplied, hides geometry on faces turned away from the viewer
     *  (the GUI cube has no depth buffer, so the world sun's occlusion can't be reused there). */
    public static void renderMoves(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                   float gameTimeT, float fade, float worldSize, float dotScale,
                                   Quaternionf cullOrientation) {
        Matrix4f pose = poseStack.last().pose();
        emitMoveDotsScaled(buffers.getBuffer(SUN_CELL_FILL), pose, gameTimeT, fade, worldSize, dotScale,
                cullOrientation);
        emitStructureMoveScaled(buffers, pose, gameTimeT, fade, OVERLAY_SCALE, worldSize, cullOrientation);
        buffers.endBatch(SUN_CELL_FILL);
        buffers.endBatch(DYSON_CELL_FILL);
    }

    private static boolean facesViewer(Quaternionf cullOrientation, Vector3f point) {
        if (cullOrientation == null) return true;
        return cullOrientation.transform(new Vector3f(point.x, -point.y, point.z)).z > 0f;
    }

    private static void renderSunCube(PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                      Vector3f sunDirection, float fade, float gameTimeT, long dayTime) {
        poseStack.pushPose();
        poseStack.translate(sunDirection.x * SunPosition.SUN_DISTANCE,
                sunDirection.y * SunPosition.SUN_DISTANCE,
                sunDirection.z * SunPosition.SUN_DISTANCE);

        // The sun now lives far out on the sky (SUN_DISTANCE ~4x vanilla), so terrain parallax no
        // longer shows behind it.  Rescale the whole drawing about the cube's own centre by the
        // distance factor so the on-screen size stays exactly what it was at the old 100f perch.
        float sunScale = SunPosition.SUN_DRAW_SCALE;
        poseStack.scale(sunScale, sunScale, sunScale);

        // The cube turns once per night (see SunCubeOrientation): a pure function of the world's
        // day time, so restarts and rejoins never change it. Everything below (faces, cells,
        // move dots, structure moves) is emitted in cube space, so it all turns together.
        Quaternionf cubeTurn = SunCubeOrientation.forDayTime(dayTime);
        poseStack.mulPose(cubeTurn);

        Matrix4f pose = poseStack.last().pose();

        // World-space outward normal of every cube face, with today's turn applied.
        Vector3f[] worldNormals = new Vector3f[6];
        for (int face = 0; face < 6; face++) {
            worldNormals[face] = new Vector3f(FACE_NORMAL[face]).rotate(cubeTurn);
        }

        // The sun is a solid cube: paint its texture square on every face that genuinely faces the
        // camera. Shell faces facing away or edge-on flush FIRST (their rim wraps stay visible
        // outside the sun's silhouette), the OPAQUE + depth-writing sun cube SECOND so it covers and
        // occludes any far shell geometry inside its silhouette, and the faces pointing back at the
        // camera LAST so the grid visibly sits in front of the sun.
        for (int face = 0; face < 6; face++) {
            if (worldNormals[face].dot(sunDirection) >= 0f) {
                renderCellLayers(buffers, pose, face, fade);
            }
        }
        buffers.endBatch(SAIL_CELL_FILL);
        buffers.endBatch(DYSON_CELL_FILL);
        buffers.endBatch(LASER_CELL_FILL);

        // Opaque sun cube. Faces near edge-on (dot ~ -SUN_FACE_DOT) are culled so they never show
        // as thin opaque slivers sticking off the outline - real sides stay, only the grazing
        // shimmer goes. The shader lights are pinned full-bright around this flush (see above) so
        // the mix_light term saturates the cube to the pure luminous look instead of a shaded slab.
        Vector3f[] previousSunLights = pinSunLights();
        try {
            for (int face = 0; face < 6; face++) {
                if (worldNormals[face].dot(sunDirection) <= -SUN_FACE_DOT) {
                    emitFace(buffers.getBuffer(SUN_CUBE), pose, face, fade);
                }
            }
            buffers.endBatch(SUN_CUBE);
        } finally {
            unpinSunLights(previousSunLights);
        }

        // The dyson structure stays fully visible on every face that points back at the camera
        // (world normal against the sun direction), so the grid wraps the sun as the days turn it.
        for (int face = 0; face < 6; face++) {
            if (worldNormals[face].dot(sunDirection) < 0f) {
                renderCellLayers(buffers, pose, face, fade);
            }
        }
        emitMoveDots(buffers.getBuffer(SUN_CELL_FILL), pose, gameTimeT, fade);
        emitStructureMove(buffers, pose, gameTimeT, fade);
        buffers.endBatch();
        poseStack.popPose();
    }

    // ─── Sail-move dots ──────────────────────────────────────────────────────

    /** How far off the face the dots ride, so they never z-fight the cell quads underneath. */
    private static final float MOVE_DOT_LIFT = 0.012f;
/** Peak of the outward bow as a fraction of the hop's own length. */
    private static final float MOVE_DOT_BOW = 0.5f;

/** Moving-dot size in unit-cube half-extent.
     *  <p>Small on purpose: a wave is dozens of dots strung along one arc, so anything larger
     *  than this and consecutive dots touch and read as a solid ribbon rather than a stream. */
    private static final float DOT_HALF = 0.008f;

/** Deterministic arc between two cells, bowing OUTWARD from the sun.
     *
     *  <p>The path interpolates straight between the two cell centres and lifts away from the
     *  cube in between, peaking mid-flight. The bow is radial - it leaves the face, bulges out
     *  over the sun and comes back down - so a hop reads as the sails arcing around the sphere
     *  rather than sliding along its surface.
     *
     *  <p>Phase p in [0,1]; a full wave of dots travels this in one flight. */
    private static Vector3f moveDotPosition(Vector3f src, Vector3f dst, float p) {
        Vector3f chord = new Vector3f(dst).sub(src);
        float span = chord.length();
        Vector3f pos = new Vector3f(src).add(new Vector3f(chord).mul(p));

        // The radial direction at the point currently being flown. Taken from the midpoint rather
        // than the source so the bulge stays square-on to the sun across a long or cross-face hop
        // instead of leaning off to one side.
        Vector3f outward = new Vector3f(pos).normalize();
        if (outward.lengthSquared() < 1e-8f) outward.set(0f, 1f, 0f);

        // sin() gives zero lift at both ends, so dots still leave and land exactly on their cells.
        float lift = (float) Math.sin(Math.PI * p);
        return pos.add(new Vector3f(outward).mul(MOVE_DOT_BOW * span * lift + MOVE_DOT_LIFT));
    }

    /** How many of {@code face,index}'s sails are currently on the wing.
     *
     *  <p>The server only deducts a wave from its source when that wave LANDS, so between launch
     *  and arrival the source pixel still holds every sail it started with. Drawing that straight
     *  meant a full block of sails sat on the sun for the whole flight with the dots arcing over
     *  the top of it - the move looked like it was leaving a solid line behind. Subtracting what is
     *  actually in transit makes the cell visibly empty out as the dots leave, and refill as they
     *  arrive at the destination (which the server does increment on arrival).
     *
     *  <p>Structure moves are excluded: those shift a whole finished cell, not a stream of sails. */
    private static int sailsInFlightAt(int face, int index) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return 0;
        long now = (long) (minecraft.level.getGameTime()
                + minecraft.getTimer().getGameTimeDeltaPartialTick(false));
        int perDot = (int) Math.max(1L, DysonConfig.moveSailsPerDot());

        int inFlight = 0;
        for (SailMoveTask task : DysonSphereClientCache.moves()) {
            if (task.structure || task.durationTicks <= 0) continue;
            if (task.srcFace != face || task.srcPixel != index) continue;
            long landsAt = task.waveStartTick + task.durationTicks;
            for (int i = 0; i < task.dotCount; i++) {
                long launchedAt = SailMoveTask.launchTick(task.waveStartTick, i, task.durationTicks);
                if (now >= launchedAt && now < landsAt) inFlight += perDot;
            }
        }
        return inFlight;
    }

    /** Draws the dots of every in-flight sail move: small owner-tinted quads billboarded against
     *  the radial direction so they stay face-on to the camera at the sun's distance. */
    private static void emitMoveDots(VertexConsumer consumer, Matrix4f pose, float gameTimeT, float fade) {
        emitMoveDotsScaled(consumer, pose, gameTimeT, fade, SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier());
    }

    private static void emitMoveDotsScaled(VertexConsumer consumer, Matrix4f pose, float gameTimeT, float fade, float world) {
        emitMoveDotsScaled(consumer, pose, gameTimeT, fade, world, 1f);
    }

    private static void emitMoveDotsScaled(VertexConsumer consumer, Matrix4f pose, float gameTimeT, float fade,
                                           float world, float dotScale) {
        emitMoveDotsScaled(consumer, pose, gameTimeT, fade, world, dotScale, null);
    }

    private static void emitMoveDotsScaled(VertexConsumer consumer, Matrix4f pose, float gameTimeT, float fade,
                                           float world, float dotScale, Quaternionf cullOrientation) {
        if (fade <= 0.001f) return;
        int gridSize = DysonSphereClientCache.gridSize();
        float half = DOT_HALF * dotScale * world;

        for (SailMoveTask task : DysonSphereClientCache.moves()) {
            if (task.dotCount <= 0 || task.durationTicks <= 0) continue;
            if (task.structure) continue; // structure moves render as the shifting cell, not dots
            Vector3f src = pixelCenter(task.srcFace, task.srcPixel, gridSize);
            Vector3f dst = pixelCenter(task.dstFace, task.dstPixel, gridSize);

// The owner's own network colour, so a dot is identifiable as theirs. An earlier pass hardcoded
            // these red purely to make the arc's shape legible against the grid; the colour was
            // never the point, and on a busy grid a dozen owners' own colours is exactly what you
            // want here.
            int rgb = DysonSphereClientCache.colorOf(task.owner) & 0xFFFFFF;
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;
            float a = fade * 0.9f;

for (int i = 0; i < task.dotCount; i++) {
                float launchedAt = SailMoveTask.launchTick(task.waveStartTick, i, task.durationTicks);
                float flown = (gameTimeT - launchedAt) / (float) task.durationTicks;

                // Not launched yet. These used to be clamped to p=0 and drawn AT THE SOURCE,
                // which is what stacked the whole wave into a solid line of dots sitting on the
                // cell before a single one of them had moved. A dot does not exist until its
                // launch tick.
                if (flown < 0f) continue;
                // Already landed - it is on the destination now, so it despawns here. These used
                // to be parked at the destination for half a stagger, which piled every arrived
                // dot into a second solid line sitting on the target for the rest of the wave.
                if (flown > 1f) continue;

                Vector3f center = moveDotPosition(src, dst, flown);
                if (!facesViewer(cullOrientation, center)) continue;
// Spread the wave sideways across the arc's plane, perpendicular to both the hop and the
                // radial bow, so a wave reads as a travelling line rather than one dot copied.
                Vector3f chord = new Vector3f(dst).sub(src);
                Vector3f across = new Vector3f(chord).cross(new Vector3f(src).normalize());
                if (across.lengthSquared() < 1e-8f) across.set(0f, 1f, 0f);
                across.normalize();
                float lateral = (hash01(i) - 0.5f) * 0.30f * Math.max(1e-4f, chord.length());
                center.add(new Vector3f(across).mul(lateral)).mul(world);

// One quad per dot, no halo. The halo was 1.65x the core at low alpha, which looked fine for a
                // single dot and terrible for a wave: dozens of them overlapped along one arc and
                // the accumulated alpha drew a solid line where the path should have been. That
                // line was the artefact, not the motion - the motion was already right.
                emitDotQuad(consumer, pose, center, half, r, g, b, a);
            }
        }
    }

    /** Draws in-flight structure moves: a completed dyson frame leaves its pixel and travels to its
     *  destination along the cube-BFS path found by CubeGrid - cell by cell, never skimming over an
     *  occupied pixel, even when src and dst are far apart. The frame shows the atlas' unconnected
     *  tile (mask 0, sheet cell 4,1). The destination is shown by the cube GUI's reachable-cell
     *  highlight, never drawn on the sun. The source cell is skipped in {@link #renderCellLayers},
     *  and once the move lands the real cell appears at its destination in the normal pass.
     *
     *  Each path step slides one cell into its neighbour; because the neighbour can sit on another
     *  face (the route may wrap around a cube edge), the quad is folded across the shared edge by
     *  interpolating each corner of the source cell's quad towards the matching corner of the
     *  neighbour's quad. The two corners on the shared edge stay put (same point in both quads),
     *  and the two free corners rotate around that edge - so the frame visibly turns the corner
     *  instead of un-drawing and popping back in on the far face.
     *
     *  The progress is linear in time and the duration was sized as pixels * per-pixel ticks in
     *  {@link DysonSphereSavedData#startSailMove}, so across any distance the cell crosses every
     *  pixel at the same speed. */
    private static void emitStructureMove(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                          float gameTimeT, float fade) {
        emitStructureMoveScaled(buffers, pose, gameTimeT, fade, OVERLAY_SCALE);
    }

    private static void emitStructureMoveScaled(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                                float gameTimeT, float fade, float scale) {
        emitStructureMoveScaled(buffers, pose, gameTimeT, fade, scale,
                SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier());
    }

    private static void emitStructureMoveScaled(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                                 float gameTimeT, float fade, float scale, float world) {
        emitStructureMoveScaled(buffers, pose, gameTimeT, fade, scale, world, null);
    }

    private static void emitStructureMoveScaled(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                                 float gameTimeT, float fade, float scale, float world,
                                                 Quaternionf cullOrientation) {
        if (fade <= 0.001f) return;
        int gridSize = DysonSphereClientCache.gridSize();

        for (SailMoveTask task : DysonSphereClientCache.moves()) {
            if (!task.structure || task.durationTicks <= 0) continue;
            float p = Mth.clamp((gameTimeT - task.waveStartTick) / (float) task.durationTicks, 0f, 1f);
            if (p <= 0f || p >= 1f) continue;

            int[] path = CubeGrid.of(gridSize).path(task.srcFace, task.srcPixel, task.dstFace, task.dstPixel,
                    DysonSphereClientCache::isEmpty);
            if (path == null || path.length < 2) continue;

            // Walk the path cell-by-cell: the linear progress is distributed across the steps, and
            // each step only moves within the pair of adjacent (empty) cells it connects.
            int steps = path.length - 1;
            float scaled = p * steps;
            int step = Mth.clamp((int) scaled, 0, steps - 1);
            float t = scaled - step;

            Vector3f[] from = cellQuadUnit(gridSize, path[step]);
            Vector3f[] to = cellQuadUnit(gridSize, path[step + 1]);
            Vector3f[] moving = movingCellQuad(from, to, t);

            int rgb = DysonSphereClientCache.colorOf(task.owner) & 0xFFFFFF;
            float r = ((rgb >> 16) & 0xFF) / 255f;
            float g = ((rgb >> 8) & 0xFF) / 255f;
            float b = (rgb & 0xFF) / 255f;

            // Faint route under the flying frame: every cell the cube-BFS route crosses, on
            // whatever face it sits on, so the slide reads as a path and not a teleport.
            int area = gridSize * gridSize;
            float cell = 1f / gridSize;
            VertexConsumer pathConsumer = buffers.getBuffer(SUN_CELL_FILL);
            for (int id : path) {
                int pf = id / area, curCol = id % area % gridSize, curRow = id % area / gridSize;
                if (!facesViewer(cullOrientation, FACE_NORMAL[pf])) continue;
                emitFlatFaceQuad(pathConsumer, pose, pf,
                        curCol * cell, curRow * cell, (curCol + 1) * cell, (curRow + 1) * cell,
                        scale, world, r, g, b, fade * 0.05f);
            }

            // Unconnected tile (no live neighbours while it is in flight), not the whole atlas.
            Vector3f mid = new Vector3f();
            for (Vector3f corner : moving) mid.add(corner);
            if (facesViewer(cullOrientation, mid)) {
                float[] uv = new float[4];
                dysonTileUv(0, uv);
                emitTexturedCornerQuad(buffers.getBuffer(DYSON_CELL_FILL), pose, moving,
                        uv[0], uv[1], uv[2], uv[3], r, g, b, fade, scale, world);
            }
        }
    }

    /** Deterministic [0,1) hash so each dot keeps the same jitter frame to frame (no per-frame
     *  Random(), no flicker). */
    private static float hash01(int i) {
        int x = i * 1103515245 + 12345;
        return ((x >> 8) & 0xFFFF) / 65535f;
    }

    /** The four corners of the cell quad at packed cube id in unit-cube space (coordinates in
     *  -1..1), in TL/TR/BR/BL order. */
    private static Vector3f[] cellQuadUnit(int gridSize, int packed) {
        int area = gridSize * gridSize;
        int face = packed / area;
        int index = packed % area;
        int col = index % gridSize;
        int row = index / gridSize;
        float cell = 1f / gridSize;
        float u0 = col * cell, v0 = row * cell;
        float u1 = u0 + cell, v1 = v0 + cell;
        return new Vector3f[]{
                cornerOnFaceUnit(face, u0, v0),
                cornerOnFaceUnit(face, u1, v0),
                cornerOnFaceUnit(face, u1, v1),
                cornerOnFaceUnit(face, u0, v1),
        };
    }

    /** A unit-cube-space point (coordinates in -1..1) at face-local (u, v), before world-size
     *  scaling is applied at emission. */
    private static Vector3f cornerOnFaceUnit(int face, float faceU, float faceV) {
        Vector3f origin = FACE_ORIGIN[face];
        Vector3f alongU = FACE_U[face];
        Vector3f alongV = FACE_V[face];
        return new Vector3f(
                origin.x + alongU.x * faceU + alongV.x * faceV,
                origin.y + alongU.y * faceU + alongV.y * faceV,
                origin.z + alongU.z * faceU + alongV.z * faceV);
    }

    /** Folds the moving cell quad between two adjacent cells at progress t: each corner of the
     *  source quad interpolates to the matching corner of the neighbour's quad in cube space. Two
     *  of the corners are the shared edge (the same point in both quads), so they stay put while
     *  the other two pivot around that edge - the frame visibly turns the corner when the route
     *  wraps onto another face. */
    private static Vector3f[] movingCellQuad(Vector3f[] from, Vector3f[] to, float t) {
        Vector3f[] out = new Vector3f[4];
        for (int i = 0; i < 4; i++) {
            out[i] = new Vector3f(
                    Mth.lerp(t, from[i].x, to[i].x),
                    Mth.lerp(t, from[i].y, to[i].y),
                    Mth.lerp(t, from[i].z, to[i].z));
        }
        return out;
    }

    /** Emits a textured quad from four explicit unit-cube-space corners, scaled onto the dyson
     *  shell ({@link #OVERLAY_SCALE}). Used by the folding structure-move cell, whose corners are
     *  not all on one face and so can't go through {@link #emitTexturedCellQuad}. */
    private static void emitTexturedCornerQuad(VertexConsumer consumer, Matrix4f pose,
                                               Vector3f[] corners,
                                               float uvU0, float uvV0, float uvU1, float uvV1,
                                               float r, float g, float b, float a) {
        emitTexturedCornerQuad(consumer, pose, corners, uvU0, uvV0, uvU1, uvV1, r, g, b, a, OVERLAY_SCALE);
    }

    private static void emitTexturedCornerQuad(VertexConsumer consumer, Matrix4f pose,
                                               Vector3f[] corners,
                                               float uvU0, float uvV0, float uvU1, float uvV1,
                                               float r, float g, float b, float a, float scale) {
        emitTexturedCornerQuad(consumer, pose, corners, uvU0, uvV0, uvU1, uvV1, r, g, b, a, scale,
                SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier());
    }

    private static void emitTexturedCornerQuad(VertexConsumer consumer, Matrix4f pose,
                                               Vector3f[] corners,
                                               float uvU0, float uvV0, float uvU1, float uvV1,
                                               float r, float g, float b, float a, float scale, float world) {
        float size = world * scale;
        emitCornerVertex(consumer, pose, corners[0], uvU0, uvV0, size, r, g, b, a);
        emitCornerVertex(consumer, pose, corners[1], uvU1, uvV0, size, r, g, b, a);
        emitCornerVertex(consumer, pose, corners[2], uvU1, uvV1, size, r, g, b, a);
        emitCornerVertex(consumer, pose, corners[3], uvU0, uvV1, size, r, g, b, a);
    }

    private static void emitCornerVertex(VertexConsumer consumer, Matrix4f pose, Vector3f corner,
                                         float uvU, float uvV, float size,
                                         float r, float g, float b, float a) {
        float x = corner.x * size;
        float y = corner.y * size;
        float z = corner.z * size;
        consumer.addVertex(pose, x, y, z)
                .setColor(r, g, b, a)
                .setUv(uvU, uvV)
                .setUv1(0, 10)          // OverlayTexture.NO_OVERLAY: full-alpha white texel, no tint
                .setUv2(240, 240)       // fullbright lightmap (cutout sun shades via this; emissive cells ignore it)
                .setNormal(0f, 1f, 0f); // up: minecraft_mix_light saturates ~1.0 on every face
    }

    private static void emitDotQuad(VertexConsumer consumer, Matrix4f pose, Vector3f center,
                                    float half, float r, float g, float b, float a) {
        Vector3f radial = new Vector3f(center).normalize();
        Vector3f up = Math.abs(radial.y) < 0.9f
                ? new Vector3f(0f, 1f, 0f) : new Vector3f(1f, 0f, 0f);
        Vector3f right = new Vector3f(radial).cross(up).normalize();
        Vector3f upNorm = new Vector3f(right).cross(radial).normalize();

        float dx1 = right.x * half, dy1 = right.y * half, dz1 = right.z * half;
        float dx2 = upNorm.x * half, dy2 = upNorm.y * half, dz2 = upNorm.z * half;
        float cx = center.x, cy = center.y, cz = center.z;

        consumer.addVertex(pose, cx + dx1 + dx2, cy + dy1 + dy2, cz + dz1 + dz2).setColor(r, g, b, a);
        consumer.addVertex(pose, cx - dx1 + dx2, cy - dy1 + dy2, cz - dz1 + dz2).setColor(r, g, b, a);
        consumer.addVertex(pose, cx - dx1 - dx2, cy - dy1 - dy2, cz - dz1 - dz2).setColor(r, g, b, a);
        consumer.addVertex(pose, cx + dx1 - dx2, cy + dy1 - dy2, cz + dz1 - dz2).setColor(r, g, b, a);
    }

    /** A pixel's centre as a point on the unit cube (coordinates in -1..1 space), using the same
     *  face-origin/edge convention as {@link #renderCellLayers} so the dots leave from the exact
     *  middle of the pixel they are draining. */
    private static Vector3f pixelCenter(int face, int pixel, int gridSize) {
        int col = pixel % gridSize;
        int row = pixel / gridSize;
        float u = (col + 0.5f) / gridSize;
        float v = (row + 0.5f) / gridSize;
        Vector3f origin = FACE_ORIGIN[face];
        Vector3f alongU = FACE_U[face];
        Vector3f alongV = FACE_V[face];
        return new Vector3f(
                origin.x + alongU.x * u + alongV.x * v,
                origin.y + alongU.y * u + alongV.y * v,
                origin.z + alongU.z * u + alongV.z * v);
    }

    private static void emitFace(VertexConsumer consumer, Matrix4f pose, int face, float fade) {
        emitTexturedQuad(consumer, pose, face, 0f, 0f, 1f, 1f, 1f, 1f, 1f, 1f, fade);
    }

    private static void emitFaceScaled(VertexConsumer consumer, Matrix4f pose, int face, float scale, float fade) {
        emitTexturedQuad(consumer, pose, face, 0f, 0f, 1f, 1f, scale, 1f, 1f, 1f, fade);
    }

    /** One full-texture quad across the given face region; the texture coordinates are just the
     *  face-local (u, v) themselves. */
    private static void emitTexturedQuad(VertexConsumer consumer, Matrix4f pose, int face,
                                         float u0, float v0, float u1, float v1, float scale,
                                         float r, float g, float b, float a) {
        emitTexturedVertex(consumer, pose, face, u0, v0, scale, u0, v0, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u1, v0, scale, u1, v0, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u1, v1, scale, u1, v1, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u0, v1, scale, u0, v1, r, g, b, a);
    }

    /** Textured counterpart of the flat cell rig: same position, but the UV rect is remapped onto
     *  the whole cell, rather than across the whole face. The sail layer passes 0..1 (its own full
     *  sprite); a fully-built dyson cell passes the atlas sub-rect of its connection tile. */
    private static void emitTexturedCellQuad(VertexConsumer consumer, Matrix4f pose, int face,
                                             float u0, float v0, float u1, float v1, float scale,
                                             float uvU0, float uvV0, float uvU1, float uvV1,
                                             float r, float g, float b, float a) {
        emitTexturedCellQuadRot(consumer, pose, face, u0, v0, u1, v1, scale,
                uvU0, uvV0, uvU1, uvV0, uvU1, uvV1, uvU0, uvV1, r, g, b, a);
    }

    /** Same as {@link #emitTexturedCellQuad} but takes the four UV corners explicitly, so a cell
     *  can sample its sprite rotated in 90-degree steps (used to break up the repeated sail grid). */
    private static void emitTexturedCellQuadRot(VertexConsumer consumer, Matrix4f pose, int face,
                                                float u0, float v0, float u1, float v1, float scale,
                                                float uv0u, float uv0v, float uv1u, float uv1v,
                                                float uv2u, float uv2v, float uv3u, float uv3v,
                                                float r, float g, float b, float a) {
        emitTexturedVertex(consumer, pose, face, u0, v0, scale, uv0u, uv0v, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u1, v0, scale, uv1u, uv1v, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u1, v1, scale, uv2u, uv2v, r, g, b, a);
        emitTexturedVertex(consumer, pose, face, u0, v1, scale, uv3u, uv3v, r, g, b, a);
    }

    /** The four UV corner pairs (TL, TR, BR, BL) of a full 0..1 sprite sampled in 90-degree steps. */
    private static final float[][] SAIL_ROT_UV = {
            {0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f}, // 0
            {0f, 1f, 0f, 0f, 1f, 0f, 1f, 1f}, // 90 CW
            {1f, 1f, 0f, 1f, 0f, 0f, 1f, 0f}, // 180
            {1f, 0f, 1f, 1f, 0f, 1f, 0f, 0f}  // 270 CW
    };

    /** NEW_ENTITY vertex for the textured shells: cube-local position on the given face, the UVs and
     *  the vertex colour, plus dummy overlay/fullbright-lightmap/normal elements the emissive
     *  program ignores (they are part of the format, but the shader does not shade or light).
     *  Position math is inline (no Vector3f): this runs 4x per cell per frame. */
    private static void emitTexturedVertex(VertexConsumer consumer, Matrix4f pose, int face,
                                           float faceU, float faceV, float scale,
                                           float uvU, float uvV,
                                           float r, float g, float b, float a) {
        Vector3f origin = FACE_ORIGIN[face];
        Vector3f alongU = FACE_U[face];
        Vector3f alongV = FACE_V[face];
        float size = SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier() * scale;
        consumer.addVertex(pose,
                        (origin.x + alongU.x * faceU + alongV.x * faceV) * size,
                        (origin.y + alongU.y * faceU + alongV.y * faceV) * size,
                        (origin.z + alongU.z * faceU + alongV.z * faceV) * size)
                .setColor(r, g, b, a)
                .setUv(uvU, uvV)
                .setUv1(0, 10)          // OverlayTexture.NO_OVERLAY: full-alpha white texel, no tint
                .setUv2(240, 240)       // fullbright lightmap (cutout sun shades via this; emissive cells ignore it)
                .setNormal(0f, 1f, 0f); // up: minecraft_mix_light saturates ~1.0 on every face
    }

    /** Flat untextured quad across a face-cell region (POSITION_COLOR, e.g. the faint move-route
     *  cells), world-scaled like {@link #emitTexturedVertex} but with no UV data. */
    private static void emitFlatFaceQuad(VertexConsumer consumer, Matrix4f pose, int face,
                                         float u0, float v0, float u1, float v1, float scale,
                                         float r, float g, float b, float a) {
        emitFlatFaceQuad(consumer, pose, face, u0, v0, u1, v1, scale,
                SunPosition.SUN_HALF_SIZE * DysonSphereClientCache.sunSizeMultiplier(), r, g, b, a);
    }

    private static void emitFlatFaceQuad(VertexConsumer consumer, Matrix4f pose, int face,
                                         float u0, float v0, float u1, float v1, float scale, float world,
                                         float r, float g, float b, float a) {
        float size = world * scale;
        emitFaceVertex(consumer, pose, face, u0, v0, size, r, g, b, a);
        emitFaceVertex(consumer, pose, face, u1, v0, size, r, g, b, a);
        emitFaceVertex(consumer, pose, face, u1, v1, size, r, g, b, a);
        emitFaceVertex(consumer, pose, face, u0, v1, size, r, g, b, a);
    }

    private static void emitFaceVertex(VertexConsumer consumer, Matrix4f pose, int face,
                                       float faceU, float faceV, float size,
                                       float r, float g, float b, float a) {
        Vector3f origin = FACE_ORIGIN[face];
        Vector3f alongU = FACE_U[face];
        Vector3f alongV = FACE_V[face];
        consumer.addVertex(pose,
                (origin.x + alongU.x * faceU + alongV.x * faceV) * size,
                (origin.y + alongU.y * faceU + alongV.y * faceV) * size,
                (origin.z + alongU.z * faceU + alongV.z * faceV) * size).setColor(r, g, b, a);
    }

    /** Sail-fill bucket top in quarters: (0,0.25]ↁE.25 … (0.75,1]ↁE. Alpha has 4 steps, so a
     *  face-bake only rebakes when a cell crosses a 25% threshold, not on every sail. */
    public static float sailQuantum(float progress) {
        if (progress <= 0f) return 0f;
        return Math.min(1f, ((int) Math.ceil(progress * 4f - 1e-6f)) / 4f);
    }

    /** Frame-blend bucket top in quarters; 0 = no frames (sail only). Doubles as the bake key. */
    public static float frameQuantum(float frameProgress) {
        if (frameProgress <= 0f) return 0f;
        return Math.min(1f, ((int) Math.ceil(frameProgress * 4f - 1e-6f)) / 4f);
    }

    /** Emits the dyson layer over every pixel that has at least one sail. Un-finished cells draw the
     *  sail sprite across the whole cell, fading in from a single sail. A fully-built cell renders
     *  the connection tile matching its live mask of complete same-player neighbours. */
    private static void renderCellLayers(MultiBufferSource.BufferSource buffers, Matrix4f pose, int face, float fade) {
        renderCellLayersScaled(buffers, pose, face, fade, OVERLAY_SCALE);
    }

    private static void renderCellLayersScaled(MultiBufferSource.BufferSource buffers, Matrix4f pose, int face, float fade, float scale) {
        int pixelsPerEdge = DysonSphereClientCache.gridSize();
        float cell = 1f / pixelsPerEdge;
        int sailsPerPixel = DysonConfig.sailsPerPixel();
        int framesPerPixel = DysonConfig.framesPerPixel();
        float[] uv = new float[4];

        for (int row = 0; row < pixelsPerEdge; row++) {
            for (int col = 0; col < pixelsPerEdge; col++) {
                SpherePixel pixel = DysonSphereClientCache.pixel(face, row * pixelsPerEdge + col);
                if (pixel.sailCount <= 0 || pixel.owner == null) continue;
                if (DysonSphereClientCache.isBeingStructureMovedFrom(face, row * pixelsPerEdge + col)) continue;

                int rgb = DysonSphereClientCache.colorOf(pixel.owner) & 0xFFFFFF;
                float r = ((rgb >> 16) & 0xFF) / 255f;
                float g = ((rgb >> 8) & 0xFF) / 255f;
                float b = (rgb & 0xFF) / 255f;

                // Draw only the sails still sitting in this cell: whatever a move has put on the wing is

                // already drawn as a dot, so counting it here too is what drew a second, solid row of sails

                // underneath the arc.

                int shownSails = Math.max(0, pixel.sailCount - sailsInFlightAt(face, row * pixelsPerEdge + col));

                float progress = Math.min(1f, shownSails / (float) sailsPerPixel);
                float frameProgress = Math.min(1f, pixel.frameCount / (float) Math.max(1, framesPerPixel));
                float qp = sailQuantum(progress);
                float qf = frameQuantum(frameProgress);
                float cellU = col * cell;
                float cellV = row * cell;

                // Sticky completion, not the raw frame count. Deriving this from frameCount/framesPerPixel
                // was why a sphere built under a different requirement quietly redrew itself as
                // sails: the ratio fell below 1, the dyson branch was skipped, and the laser
                // array - which only ever lands on a finished frame - went with it.
                boolean complete = pixel.isComplete(sailsPerPixel, framesPerPixel);

if (complete) {
                    // A cell carrying any laser module is drawn as the array INSTEAD of the
                    // atlas tile. The array is a fitting on the cell, not a link in a run of
                    // frames, so it reads the same whatever its neighbours are doing - the
                    // atlas would otherwise chop it into disconnected stubs the moment a run
                    // of frames ended next to it.
                    //
                    // It replaces rather than overlays: drawn on top at the same OVERLAY_SCALE
                    // the two quads are exactly coplanar, and the second one loses the depth
                    // test and never appears at all. The cell still counts towards its owner's
                    // network and still travels as a structure move - that is all decided from
                    // the pixel's data, not from what is drawn.
                    if (pixel.laserCount > 0) {
                        emitTexturedCellQuad(buffers.getBuffer(LASER_CELL_FILL), pose, face,
                                cellU, cellV, cellU + cell, cellV + cell,
                                scale, 0f, 0f, 1f, 1f,
                                r, g, b, fade);
                    } else {
                        // A fully-built dyson cell: the atlas tile for this cell's live connections
                        // to complete same-player neighbours, so adjacent cells read as one
                        // structure.
                        dysonTileUv(dysonMask(pixelsPerEdge, face, row * pixelsPerEdge + col,
                                pixel.owner, sailsPerPixel, framesPerPixel), uv);
                        VertexConsumer consumer = buffers.getBuffer(DYSON_CELL_FILL);
                        emitTexturedCellQuad(consumer, pose, face,
                                cellU, cellV, cellU + cell, cellV + cell,
                                scale, uv[0], uv[1], uv[2], uv[3],
                                r, g, b, fade);
                    }
                } else {
                    VertexConsumer consumer = buffers.getBuffer(SAIL_CELL_FILL);
                    float transparency = 0.20f * (1f - qp);
                    float a = (1f - transparency) * qp * (1f - qf) * fade;
                    // Rotate each not-yet-finished sail in a stable 90-degree step so the repeated
                    // swarm sprites don't read as one copy-paste grid; complete cells keep their
                    // connection-tile UVs (direction matters there).
                    int cellIndex = row * pixelsPerEdge + col;
                    int rotation = ((int) (hash01(face * pixelsPerEdge * pixelsPerEdge + col) * 4) + 1) & 3;
                    float[] rot = SAIL_ROT_UV[rotation];
                    emitTexturedCellQuadRot(consumer, pose, face,
                            cellU, cellV, cellU + cell, cellV + cell,
                            scale, rot[0], rot[1], rot[2], rot[3], rot[4], rot[5], rot[6], rot[7],
                            r, g, b, a);
if (qf > 0f) {
                        dysonTileUv(dysonMask(pixelsPerEdge, face, row * pixelsPerEdge + col,
                                pixel.owner, sailsPerPixel, framesPerPixel), uv);
                        VertexConsumer frameConsumer = buffers.getBuffer(DYSON_CELL_FILL);
                        emitTexturedCellQuad(frameConsumer, pose, face,
                                cellU, cellV, cellU + cell, cellV + cell,
                                scale, uv[0], uv[1], uv[2], uv[3],
                                r, g, b, qf * fade);
                    }
                }

            }
        }
    }

    /** The UV rect of the atlas tile for {@code mask} (a cell's live DIR_* connection bits): fills
     *  {@code out} with u0, v0, u1, v1 on the 4x4 dyson.png sheet. Shared by the world renderer and
     *  the Railgun GUI cube. */
    public static void dysonTileUv(int mask, float[] out) {
        int tile = MASK_TO_TILE[mask & 0xF];
        float u0 = (tile & 3) / 4f;
        float v0 = (tile >> 2) / 4f;
        out[0] = u0;
        out[1] = v0;
        out[2] = u0 + 0.25f;
        out[3] = v0 + 0.25f;
    }

    /** A cell's connection mask: the DIR_* bit for each neighbour that is dyson-complete and owned
     *  by the same player, in the row-major N->S / W->E layout {@link #DYSON_MAP} uses. An edge cell
     *  folds its out-of-face neighbour across the shared cube edge via {@link #crossFaceNeighbour},
     *  so the frame reads as one connected structure across face boundaries. Shared by the world
     *  renderer and the Railgun GUI cube. */
    public static int dysonMask(int gridSize, int face, int index, UUID owner,
                                int sailsPerPixel, int framesPerPixel) {
        int mask = 0;
        int row = index / gridSize, col = index % gridSize;
        if (isCompleteDysonNeighbour(gridSize, face, row - 1, col, owner, sailsPerPixel, framesPerPixel)) mask |= DIR_NORTH;
        if (isCompleteDysonNeighbour(gridSize, face, row + 1, col, owner, sailsPerPixel, framesPerPixel)) mask |= DIR_SOUTH;
        if (isCompleteDysonNeighbour(gridSize, face, row, col - 1, owner, sailsPerPixel, framesPerPixel)) mask |= DIR_WEST;
        if (isCompleteDysonNeighbour(gridSize, face, row, col + 1, owner, sailsPerPixel, framesPerPixel)) mask |= DIR_EAST;
        return mask;
    }

    /** Whether the (row, col) neighbour of an edge cell is dyson-complete and owned by
     *  {@code owner}: in-bounds neighbours resolve on the same face, out-of-bounds ones on the
     *  adjacent face across the shared cube edge. */
    private static boolean isCompleteDysonNeighbour(int gridSize, int face, int row, int col,
                                                    UUID owner, int sailsPerPixel, int framesPerPixel) {
        if (row >= 0 && row < gridSize && col >= 0 && col < gridSize) {
            return isCompleteDyson(gridSize, face, row, col, owner, sailsPerPixel, framesPerPixel);
        }
        int nb = crossFaceNeighbour(gridSize, face, row, col);
        if (nb < 0) return false;
        int area = gridSize * gridSize;
        return isCompleteDyson(gridSize, nb / area, (nb % area) / gridSize, (nb % area) % gridSize,
                owner, sailsPerPixel, framesPerPixel);
    }

    /** Whether the cell at (row, col) is dyson-complete and owned by {@code owner}. */
    private static boolean isCompleteDyson(int gridSize, int face, int row, int col,
                                           UUID owner, int sailsPerPixel, int framesPerPixel) {
        if (row < 0 || row >= gridSize || col < 0 || col >= gridSize) return false;
        SpherePixel p = DysonSphereClientCache.pixel(face, row * gridSize + col);
        return owner != null && p.owner != null && owner.equals(p.owner)
                && p.isComplete(sailsPerPixel, framesPerPixel);
    }

    /** The packed id of the cell on the face sharing the cube edge this out-of-bounds neighbour
     *  would sit on, or -1 when none exists. Exactly one of (row, col) is OOB: row -1 = north edge,
     *  row gridSize = south, col -1 = west, col gridSize = east. Resolved from CubeGrid's permanent
     *  cross-edge table (same farthest-along-axis rule, no per-frame vectors). */
    private static int crossFaceNeighbour(int gridSize, int face, int outRow, int outCol) {
        int n = gridSize;
        int srcRow, srcCol, edge;
        if (outRow == -1) { srcRow = 0; srcCol = outCol; edge = CubeGrid.EDGE_NORTH; }
        else if (outRow == n) { srcRow = n - 1; srcCol = outCol; edge = CubeGrid.EDGE_SOUTH; }
        else if (outCol == -1) { srcRow = outRow; srcCol = 0; edge = CubeGrid.EDGE_WEST; }
        else { srcRow = outRow; srcCol = n - 1; edge = CubeGrid.EDGE_EAST; }
        if (srcRow < 0 || srcRow >= n || srcCol < 0 || srcCol >= n) return -1;
        return CubeGrid.of(n).crossFaceNeighbor(face, srcRow * n + srcCol, edge);
    }
}