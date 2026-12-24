package com.fluxite.client;

import com.fluxite.FluxiteMod;
import com.fluxite.util.SunPosition;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

import org.joml.Vector3f;

import java.util.List;

/** Floor blast for the orbital laser: the ring of blocks the beam is landing on gets blown apart.
 *
 *  <p><b>Why the blast follows the beam's cross-section.</b> The beam is a column of finite width
 *  running along the sun's line, so its footprint on the ground is not a circle under the target -
 *  it is an ellipse, offset far to one side and stretched whenever the sun is low, and its rim sits
 *  at a different height on every side. An earlier pass scattered points on a horizontal disc and
 *  dropped them straight down, which was wrong twice over: it always found the same low block
 *  regardless of where across the beam the sample landed, and it ignored both the slant and any
 *  step in the terrain. Everything here instead works in the plane perpendicular to the sun's
 *  direction and traces along that direction, which is the only construction that gets all three
 *  right at once.
 *
 *  <p>In practice: a perpendicular basis is built around the sun vector, sample points are taken
 *  around the <em>rim</em> of the beam's cross-section, and each sample is raycast along the beam's
 *  own axis to find the surface that part of the beam actually strikes. A sample that lands on a
 *  ledge, a slope or the top of a wall finds that surface, because the cast follows the beam rather
 *  than a vertical drop.
 *
 *  <p>Driven off {@link OrbitalLaserRenderHandler#thickHalfWidth} rather than a timer of its own,
 *  so the blast grows with the beam, sits at full violence for exactly as long as the beam does, and
 *  dies on the same curve the beam shrinks away. Nothing is emitted during the spin-in, because
 *  there is no beam on the target to justify it.
 *
 *  <p>Layers, coarse to fine:
 *  <ul>
*  <li><b>Chunks</b> - the big ones, thrown furthest. These carry the sense of mass and they are
 *       what sits out on the beam's rim.</li>
 *  <li><b>Explosion clouds</b> - the blast's base, low on the surface and barely rising, with the
 *       faintest cast of the team's colour washed through them. This is the ground-level layer the
 *       lava and the plume rise out of.</li>
 *   <li><b>Ejecta</b> - dust in the shot's colour, the bulk of the spray, blasted outward. This is
 *       the layer that reads as the ground being torn open.</li>
 *   <li><b>Fire</b> - burning ejecta on the same outward vector as the dust, so the blast has heat
 *       in it rather than just coloured smoke.</li>
 *   <li><b>Sparks</b> - thrown up the beam's line at speed, the layer that actually shoots.</li>
 *   <li><b>End rods</b> - the white-hot point of the impact.</li>
 *   <li><b>Smoke</b> - slow, wide and dark, rising behind everything else. Carries the volume and
 *       the height; without it the blast is a flat scuff on the floor.</li>
 *  </ul>
 *
 *  <p>Note that vanilla drops ordinary particles outright past 32 blocks from the camera
 *  ({@code LevelRenderer} culls on {@code distanceToSqr > 1024}) and honours the player's particle
 *  setting, so this effect necessarily fades out at that range and thins out under "Decreased".
 *  Both are engine behaviour, not something this can opt out of.
 *
 *  <p>Client-side only, like the beam itself and the two loops. Costs each viewing client a few
 *  dozen particles per active shot and no network traffic at all.
 */
@EventBusSubscriber(modid = FluxiteMod.MODID, value = Dist.CLIENT)
public final class OrbitalLaserImpactParticles {

    // ── Per-tick cadence. Each layer is on its own clock so they interleave instead of pulsing
    //    together, which would read as a single throb rather than a continuous blast.
    private static final int SPARK_EVERY = 2;
    private static final int DRIP_EVERY = 2;
    private static final int CHUNK_EVERY = 3;
    private static final int SMOKE_EVERY = 6;
    private static final int ROD_EVERY = 2;
    private static final int CLOUD_EVERY = 3;
    private static final int TINT_EVERY = 4;

    // ── Footprint. Burst points around the rim of the beam's cross-section, and how wide each
    //    burst is before the rim placement is added on top.
    private static final float POINTS_PER_BLOCK = 1.0F;
    private static final int MAX_POINTS = 16;
    private static final float BURST_SPREAD = 1.0F;

    // ── Size. The lava set is deliberately not scaled up: vanilla's lava particles already read as
    //    molten because of how they arc and fall, and blowing them up just makes them read as
    //    oversized orange blobs. Only the team's own colour needs the large scales.
    private static final float DUST_SCALE = 3.6F;
    private static final float CHUNK_SCALE = 9.0F;

    /** Lava blobs thrown per burst. This is the layer that carries the effect. */
    private static final int LAVA_PER_BURST = 9;
    private static final int SOUL_PER_BURST = 3;

    // ── Speeds, in blocks per tick, all scaled by power()
    private static final float SPREAD_SPEED = 0.30F;
    private static final float CHUNK_SPEED = 0.50F;
    private static final float RISE_SPEED = 0.15F;
    /** Upward speed of the lava throw. Vanilla's lava particle decelerates and falls under gravity,
     *  so this is what sets how high the arc peaks before it drops back. */
    private static final float LAVA_RISE_SPEED = 0.42F;
    /** Upward speed of the soul fire, which climbs well past the lava. */
    private static final float SOUL_RISE_SPEED = 0.26F;
    private static final float SPARK_RISE_SPEED = 0.80F;
    private static final float SMOKE_RISE_SPEED = 0.085F;

    /** Upward speed of the ground clouds. Deliberately the slowest thing emitted - these are the
     *  blast's base sitting on the surface, not part of the plume rising off it. */
    private static final float CLOUD_RISE_SPEED = 0.035F;

    /** How far the tint layer's colour is pushed toward white. Vanilla's explosion particle takes
     *  no colour argument at all - {@code ParticleTypes.EXPLOSION} is a plain SimpleParticleType -
     *  so the hint of the team's colour cannot come from tinting the cloud. It comes instead from
     *  a separate dust particle this washed out, layered into the same clouds. At 0.82 the result
     *  still reads as a grey explosion cloud with the faintest cast of the player's colour in it. */
    private static final float TINT_WHITEN = 0.82F;

    /** Highest a particle is emitted from, in blocks above the surface. Part of what gives the
     *  blast vertical extent rather than a single flat layer. */
    private static final float EMIT_HEIGHT = 1.6F;

    /** Smallest blast a 1-block-wide beam produces, so a hairline still visibly hits. */
    private static final float MIN_POWER = 0.6F;
    /** Half-width of the beam that maps to power 1.0; beyond this the blast scales linearly. */
    private static final float POWER_PER_BLOCK = 1.2F;

    /** The one-off blast is drawn out to this range; it is far bigger than the spray. */
    private static final double IMPACT_DISTANCE = 192.0;
    private static final float IMPACT_LATE_TICKS = 5.0F;

    /** Beyond this the beam's own renderer has nothing drawn either, so there is nothing to sell. */
    private static final double MAX_DISTANCE = 32.0;
    /** Within this many blocks a shot gets its full particle detail; see {@link #blast}. */
    private static final double DETAIL_FULL_DISTANCE = 16.0;
    /** How far up the beam's axis to start the trace. Generous, so terrain standing well above the
     *  target is still found rather than being started inside. */
    private static final double CAST_TOWARD_SUN = 256.0;
    /** How far past the sample to keep tracing, to catch ground well below the target. */
    private static final double CAST_PAST_TARGET = 200.0;

    private static final RandomSource RANDOM = RandomSource.create();
    private static final float TAU = (float) (Math.PI * 2.0);
    /** Scratch buffer for {@link #inSphere}, so the burst allocates nothing per particle. */
    private static final double[] SPHERE_POINT = new double[3];

    private OrbitalLaserImpactParticles() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) {
            OrbitalLaserShake.reset();
            return;
        }

        // Zeroed up front, not at the end: this method returns early in several places, and a
        // reset after the loop left the tremor running forever once any shot went out of range.
        // The loop then raises it back to the strongest beam actually in view this tick.
        OrbitalLaserShake.setBeam(0.0);
        double strongestBeam = 0.0;

        List<OrbitalLaserClientState.Shot> shots = OrbitalLaserClientState.shots();
        if (shots.isEmpty()) return;

        long gameTime = level.getGameTime();
        // The same normalised sun vector the beam is drawn along, so the blast lands exactly where
        // the beam is drawn.
        float timeOfDay = level.getTimeOfDay(minecraft.getTimer().getGameTimeDeltaPartialTick(false));
        Vector3f sunDirection = SunPosition.direction(timeOfDay);

        for (OrbitalLaserClientState.Shot shot : shots) {
            float thickElapsed = (gameTime - shot.startTime) - OrbitalLaserRenderHandler.SPIN_TICKS;
            // Negative during the spin-in, 0 once the beam has shrunk away: both mean no beam.
            float halfWidth = OrbitalLaserRenderHandler.thickHalfWidth(thickElapsed, shot.maxWidth, shot.holdTicks);
            if (halfWidth <= 0.0F) continue;

            double distanceSq = shot.pos.distToCenterSqr(minecraft.player.getX(),
                    minecraft.player.getY(), minecraft.player.getZ());
            // The big blast goes off on the tick the thick beam starts, once per shot, and is
            // visible from much further than the sustained spray below. A shot that is already
            // well under way (it just came into range) does not get a late one.
            if (!shot.exploded) {
                shot.exploded = true;
                if (thickElapsed <= IMPACT_LATE_TICKS && distanceSq <= IMPACT_DISTANCE * IMPACT_DISTANCE) {
                    impactExplosion(level, shot.pos, shot.maxWidth, new Vector3f(
                            ((shot.color >> 16) & 0xFF) / 255.0F,
                            ((shot.color >> 8) & 0xFF) / 255.0F,
                            (shot.color & 0xFF) / 255.0F));
                    OrbitalLaserShake.impact(distanceSq);
                }
            }

            if (distanceSq > MAX_DISTANCE * MAX_DISTANCE) continue;

            Vector3f colour = new Vector3f(
                    ((shot.color >> 16) & 0xFF) / 255.0F,
                    ((shot.color >> 8) & 0xFF) / 255.0F,
                    (shot.color & 0xFF) / 255.0F);

            // Sustained tremor for as long as the beam is up. The strongest one in view wins, so
            // two overlapping shots read as one louder beam rather than two silent ones.
            double near = 1.0 - Math.sqrt(distanceSq) / MAX_DISTANCE;
            strongestBeam = Math.max(strongestBeam, near * near * widthShakeScale(halfWidth));

            // Distant beams are a small part of the screen, so they get fewer burst points: full
            // detail out to DETAIL_FULL_DISTANCE, easing to half by MAX_DISTANCE.
            double distance = Math.sqrt(distanceSq);
            float detail = distance <= DETAIL_FULL_DISTANCE ? 1.0F
                    : (float) (1.0 - 0.5 * (distance - DETAIL_FULL_DISTANCE) / (MAX_DISTANCE - DETAIL_FULL_DISTANCE));
            blast(level, minecraft.player, shot.pos, halfWidth, colour, sunDirection, gameTime, detail);
        }

        OrbitalLaserShake.setBeam(strongestBeam);
    }

    /** How hard a beam of this width rattles the camera, relative to a beam one block across. */
    private static double widthShakeScale(float halfWidth) {
        return Math.min(2.5, Math.max(0.0, halfWidth));
    }

    /** How hard the beam is hitting. Everything that should feel proportional to the beam's size
     *  runs through this, so widening the beam widens and intensifies the blast together. */
    private static float power(float halfWidth) {
        return Math.max(MIN_POWER, halfWidth * POWER_PER_BLOCK);
    }

    /** Radius of the initial impact burst per block of beam width. */
    private static final float EXPLOSION_RADIUS_PER_WIDTH = 0.55F;
    private static final int MAX_EXPLOSION_EMITTERS = 16;
    private static final int MAX_EXPLOSION_PUFFS = 220;
    private static final int MAX_EXPLOSION_FIRE = 180;
    private static final double TAU_BURST = Math.PI * 2.0;

    /** The one-off burst when the thick beam lands on the target, scaled by how wide the beam is.
     *
     *  <p>Purely visual. The terrain work belongs to {@code OrbitalLaserBlockDestroyer}, and firing
     *  a real {@code ServerLevel#explode} here would have bulldozed blocks instantly - skipping the
     *  hardness curve the laser is supposed to respect, and skipping the chunk-claim check, so a
     *  shot straddling someone else's claim would have torn through it regardless. What explodes is
     *  the light and the debris, not the world. */
    private static void impactExplosion(ClientLevel level, BlockPos pos, float maxWidth,
                                        Vector3f colour) {
        float radius = Math.max(1.0F, maxWidth * EXPLOSION_RADIUS_PER_WIDTH);
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.5;
        double cz = pos.getZ() + 0.5;

        // The white flash. Few and large, right on the target.
        int emitters = Math.min(MAX_EXPLOSION_EMITTERS, Math.max(3, Math.round(radius * 0.8F)));
        for (int i = 0; i < emitters; i++) {
            inSphere(radius, SPHERE_POINT);
            level.addParticle(ParticleTypes.EXPLOSION_EMITTER, true,
                    cx + SPHERE_POINT[0], cy + SPHERE_POINT[1], cz + SPHERE_POINT[2], 0.0, 0.0, 0.0);
        }

        // The body of the blast, thrown outward from the centre.
        int puffs = Math.min(MAX_EXPLOSION_PUFFS, Math.max(20, Math.round(radius * radius * 7.0F)));
        for (int i = 0; i < puffs; i++) {
            inSphere(radius, SPHERE_POINT);
            double speed = 0.16 + RANDOM.nextDouble() * 0.22;
            level.addParticle(ParticleTypes.EXPLOSION, true,
                    cx + SPHERE_POINT[0], cy + SPHERE_POINT[1], cz + SPHERE_POINT[2],
                    SPHERE_POINT[0] * speed, SPHERE_POINT[1] * speed, SPHERE_POINT[2] * speed);
        }

        // Fire in the core, which is what sells it as burning rather than as a puff of smoke.
        int flames = Math.min(MAX_EXPLOSION_FIRE, Math.max(16, Math.round(radius * radius * 6.0F)));
        for (int i = 0; i < flames; i++) {
            inSphere(radius * 0.75, SPHERE_POINT);
            level.addParticle(ParticleTypes.FLAME, true,
                    cx + SPHERE_POINT[0], cy + SPHERE_POINT[1], cz + SPHERE_POINT[2],
                    SPHERE_POINT[0] * 0.12,
                    SPHERE_POINT[1] * 0.12 + 0.08,
                    SPHERE_POINT[2] * 0.12);
        }

        // A wash of the team's own colour through the middle, so the burst still reads as theirs.
        DustParticleOptions tint = new DustParticleOptions(colour, 3.0F);
        int motes = Math.min(120, Math.max(10, Math.round(radius * 4.0F)));
        for (int i = 0; i < motes; i++) {
            inSphere(radius * 1.1, SPHERE_POINT);
            level.addParticle(tint, true,
                    cx + SPHERE_POINT[0], cy + SPHERE_POINT[1], cz + SPHERE_POINT[2],
                    SPHERE_POINT[0] * 0.2, SPHERE_POINT[1] * 0.2, SPHERE_POINT[2] * 0.2);
        }
    }

    /** A point uniformly distributed through a sphere of the given radius, written into {@code out}.
     *  Uses {@code cbrt} so the points fill the volume evenly rather than bunching at the centre. */
    private static void inSphere(double radius, double[] out) {
        double u = RANDOM.nextDouble();
        double v = RANDOM.nextDouble();
        double theta = u * TAU_BURST;
        double cosPhi = 2 * v - 1;
        double sinPhi = Math.sqrt(Math.max(0.0, 1.0 - cosPhi * cosPhi));
        double r = radius * Math.cbrt(RANDOM.nextDouble());
        out[0] = r * sinPhi * Math.cos(theta);
        out[1] = r * cosPhi;
        out[2] = r * sinPhi * Math.sin(theta);
    }

    /** Scatters burst points around the rim of the beam's cross-section and fires each one at
     *  whatever surface the beam actually strikes there. */
    private static void blast(ClientLevel level, Entity viewer, BlockPos pos, float halfWidth,
                              Vector3f colour, Vector3f sunDirection, long gameTime, float detail) {
        // Two axes spanning the plane the beam's cross-section lives in. Picking the world-up as the
        // seed fails when the sun is overhead, which is exactly when the plane is horizontal, so
        // the seed swaps over near vertical.
        Vector3f axisU = Math.abs(sunDirection.y) < 0.99F
                ? new Vector3f(0.0F, 1.0F, 0.0F).cross(sunDirection)
                : new Vector3f(1.0F, 0.0F, 0.0F).cross(sunDirection);
        axisU.normalize();
        Vector3f axisV = new Vector3f(sunDirection).cross(axisU);

        double centreX = pos.getX() + 0.5;
        double centreY = pos.getY() + 0.5;
        double centreZ = pos.getZ() + 0.5;

        int points = Math.min(MAX_POINTS, Math.max(2, Math.round(halfWidth * POINTS_PER_BLOCK)));
        if (detail < 1.0F) points = Math.max(2, Math.round(points * detail));

        // Particle options only depend on the shot's colour, so build them once per pass instead of
        // once per burst point.
        DustParticleOptions dust = new DustParticleOptions(colour, DUST_SCALE);
        DustParticleOptions chunk = new DustParticleOptions(colour, CHUNK_SCALE);
        // The same colour pushed most of the way to white, for the tint inside the ground clouds.
        DustParticleOptions tint = new DustParticleOptions(new Vector3f(
                colour.x + (1.0F - colour.x) * TINT_WHITEN,
                colour.y + (1.0F - colour.y) * TINT_WHITEN,
                colour.z + (1.0F - colour.z) * TINT_WHITEN), 2.0F);

        for (int i = 0; i < points; i++) {
            double x = centreX;
            double y = centreY;
            double z = centreZ;

            // Sample the whole cross-section, not a band on its edge. An earlier pass pushed every sample out
            // between RIM_INNER and 1.0 of the half-width, which left an obvious empty ring: bursts
            // ringing the beam, nothing from a fifth of the radius out to that band, then the
            // centre. Uniform-by-area over the full disc covers the footprint evenly instead.
            // The first burst is still pinned dead centre so there is a hot core under the beam no
            // matter how few samples the footprint gets.
            if (i > 0) {
                float angle = RANDOM.nextFloat() * TAU;
                float radius = (float) Math.sqrt(RANDOM.nextFloat()) * halfWidth;
                x += axisU.x * Math.cos(angle) * radius + axisV.x * Math.sin(angle) * radius;
                y += axisU.y * Math.cos(angle) * radius + axisV.y * Math.sin(angle) * radius;
                z += axisU.z * Math.cos(angle) * radius + axisV.z * Math.sin(angle) * radius;
            }

            BlockPos struck = surfaceAlongBeam(level, viewer, x, y, z, sunDirection);
            if (struck == null) continue;

            // Sit on the block that was actually hit, not on the sub-block point that was sampled,
            // so the spray centres itself on the block the beam is landing on.
            double floorY = struck.getY()
                    + level.getBlockState(struck).getCollisionShape(level, struck).max(Direction.Axis.Y);

            burst(level, struck.getX() + 0.5, floorY, struck.getZ() + 0.5, halfWidth, dust, chunk, tint, gameTime);
        }
    }

    /** The first solid block the beam meets when traced along its own axis, or null if the trace
     *  never hits anything. Starting far up the sun side means a block standing above the target is
     *  still reached, and keeping the trace going well past the sample means ground below the
     *  target is too. */
    private static BlockPos surfaceAlongBeam(ClientLevel level, Entity viewer, double x, double y,
                                             double z, Vector3f sunDirection) {
        Vec3 from = new Vec3(x, y, z).add(sunDirection.x * CAST_TOWARD_SUN,
                sunDirection.y * CAST_TOWARD_SUN, sunDirection.z * CAST_TOWARD_SUN);
        Vec3 to = new Vec3(x, y, z).subtract(sunDirection.x * CAST_PAST_TARGET,
                sunDirection.y * CAST_PAST_TARGET, sunDirection.z * CAST_PAST_TARGET);

        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, viewer));
        if (hit == null || hit.getType() != BlockHitResult.Type.BLOCK) return null;

        BlockPos hitPos = hit.getBlockPos();
        VoxelShape shape = level.getBlockState(hitPos).getCollisionShape(level, hitPos);
        return shape.isEmpty() ? null : hitPos;
    }

    /** One burst: the full layer stack, at a single struck block. */
    private static void burst(ClientLevel level, double centreX, double floorY, double centreZ,
                              float halfWidth, DustParticleOptions dust, DustParticleOptions chunk,
                              DustParticleOptions tint, long gameTime) {
        float power = power(halfWidth);
        float spread = SPREAD_SPEED * power;
        float rise = RISE_SPEED * power;
        float radius = BURST_SPREAD;

        // ── Ground clouds: the blast's base, sitting on the surface at the bottom of the plume. These are
        //    the explosion clouds, kept low and barely rising so they read as the blast expanding
        //    along the floor rather than as part of the fire above them.
        if (gameTime % CLOUD_EVERY == 0) {
            for (int i = 0; i < 2; i++) {
                float angle = RANDOM.nextFloat() * TAU;
                float offset = (float) Math.sqrt(RANDOM.nextFloat()) * radius * 1.2F;
                float lateral = spread * (0.3F + RANDOM.nextFloat() * 0.5F);
                level.addParticle(ParticleTypes.EXPLOSION,
                        centreX + Math.cos(angle) * offset,
                        floorY + 0.1 + RANDOM.nextFloat() * 0.3,
                        centreZ + Math.sin(angle) * offset,
                        Math.cos(angle) * lateral,
                        CLOUD_RISE_SPEED * power * (0.6F + RANDOM.nextFloat() * 0.8F),
                        Math.sin(angle) * lateral);
            }
        }

        // ── The faint tint inside those clouds. A near-white dust particle in the player's colour,
        //    emitted into the same volume as the explosions so the cast of colour is spread through
        //    the cloud rather than sitting on top of it as a separate coloured puff.
        if (gameTime % TINT_EVERY == 0) {
            for (int i = 0; i < 3; i++) {
                float angle = RANDOM.nextFloat() * TAU;
                float offset = (float) Math.sqrt(RANDOM.nextFloat()) * radius * 1.2F;
                level.addParticle(tint,
                        centreX + Math.cos(angle) * offset,
                        floorY + 0.1 + RANDOM.nextFloat() * 0.4,
                        centreZ + Math.sin(angle) * offset,
                        Math.cos(angle) * spread * 0.2F,
                        CLOUD_RISE_SPEED * power * (0.6F + RANDOM.nextFloat() * 0.8F),
                        Math.sin(angle) * spread * 0.2F);
            }
        }

        // ── Lava: the molten mass of the blast. Vanilla's lava particle decelerates and falls back under
        //    gravity, so a hard upward throw gives exactly the arc of lava popping off a source
        //    rather than a flat spray, which is what the earlier all-dust version was missing.
        for (int i = 0; i < LAVA_PER_BURST; i++) {
            float angle = RANDOM.nextFloat() * TAU;
            float offset = (float) Math.sqrt(RANDOM.nextFloat()) * radius;
            float lateral = spread * (0.2F + RANDOM.nextFloat() * 0.6F);
            level.addParticle(ParticleTypes.LAVA,
                    centreX + Math.cos(angle) * offset,
                    floorY + RANDOM.nextFloat() * EMIT_HEIGHT * 0.5,
                    centreZ + Math.sin(angle) * offset,
                    Math.cos(angle) * lateral,
                    LAVA_RISE_SPEED * power * (0.55F + RANDOM.nextFloat() * 0.9F),
                    Math.sin(angle) * lateral);
        }

        // ── Soul fire: rises further and burns slower, the tall part of the plume.
        for (int i = 0; i < SOUL_PER_BURST; i++) {
            float angle = RANDOM.nextFloat() * TAU;
            float offset = RANDOM.nextFloat() * radius;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                    centreX + Math.cos(angle) * offset,
                    floorY + RANDOM.nextFloat() * EMIT_HEIGHT * 0.4,
                    centreZ + Math.sin(angle) * offset,
                    (RANDOM.nextFloat() - 0.5F) * 0.03,
                    SOUL_RISE_SPEED * power * (0.6F + RANDOM.nextFloat() * 0.8F),
                    (RANDOM.nextFloat() - 0.5F) * 0.03);
        }

        // ── Drips: molten blobs that come off the edge and fall. Gravity is left to do the work,
        //    so these only get a token outward nudge.
        if (gameTime % DRIP_EVERY == 0) {
            for (int i = 0; i < 3; i++) {
                float angle = RANDOM.nextFloat() * TAU;
                float offset = radius * (0.4F + RANDOM.nextFloat() * 0.6F);
                level.addParticle(RANDOM.nextBoolean() ? ParticleTypes.FALLING_LAVA : ParticleTypes.DRIPPING_LAVA,
                        centreX + Math.cos(angle) * offset,
                        floorY + 0.35 + RANDOM.nextFloat() * EMIT_HEIGHT * 0.6,
                        centreZ + Math.sin(angle) * offset,
                        Math.cos(angle) * spread * 0.2F,
                        rise * 0.3F,
                        Math.sin(angle) * spread * 0.2F);
            }
        }

        // ── Chunks: the big ones, thrown furthest. These carry the mass and they sit out on the
        //    beam's rim, so they are the first thing drawn and the last thing to settle. Also the
        //    only layer in the player's own colour, which is what identifies the shot as theirs.
        if (gameTime % CHUNK_EVERY == 0) {
            for (int i = 0; i < 2; i++) {
                float angle = RANDOM.nextFloat() * TAU;
                float offset = RANDOM.nextFloat() * radius;
                float speed = CHUNK_SPEED * power * (0.7F + RANDOM.nextFloat() * 0.6F);
                level.addParticle(chunk,
                        centreX + Math.cos(angle) * offset,
                        floorY + RANDOM.nextFloat() * EMIT_HEIGHT * 0.7,
                        centreZ + Math.sin(angle) * offset,
                        Math.cos(angle) * speed,
                        rise * (0.6F + RANDOM.nextFloat() * 0.8F),
                        Math.sin(angle) * speed);
            }
        }

        // ── Ejecta: a little coloured dust thrown outward across the floor, tying the team's colour
        //    into the lava at ground level.
        for (int i = 0; i < 3; i++) {
            float angle = RANDOM.nextFloat() * TAU;
            float offset = (float) Math.sqrt(RANDOM.nextFloat()) * radius;
            // Jitter the speed per particle so the front is ragged, not a clean expanding ring.
            float speed = spread * (0.55F + RANDOM.nextFloat() * 0.9F);
            level.addParticle(dust,
                    centreX + Math.cos(angle) * offset,
                    floorY + RANDOM.nextFloat() * EMIT_HEIGHT,
                    centreZ + Math.sin(angle) * offset,
                    Math.cos(angle) * speed,
                    rise * (0.4F + RANDOM.nextFloat()),
                    Math.sin(angle) * speed);
        }

        // ── Sparks: thrown up the beam's line at speed.
        if (gameTime % SPARK_EVERY == 0) {
            for (int i = 0; i < 3; i++) {
                float angle = RANDOM.nextFloat() * TAU;
                float offset = RANDOM.nextFloat() * radius;
                level.addParticle(ParticleTypes.ELECTRIC_SPARK,
                        centreX + Math.cos(angle) * offset,
                        floorY + RANDOM.nextFloat() * EMIT_HEIGHT * 0.5,
                        centreZ + Math.sin(angle) * offset,
                        Math.cos(angle) * spread * 0.35F,
                        SPARK_RISE_SPEED * power * (0.6F + RANDOM.nextFloat() * 0.8F),
                        Math.sin(angle) * spread * 0.35F);
            }
        }

        // ── Smoke: slow, wide and dark. Thinned back hard now that the lava carries the volume;
        //    at the old rate it just muddied the lava's colour.
        if (gameTime % SMOKE_EVERY == 0) {
            float angle = RANDOM.nextFloat() * TAU;
            float offset = RANDOM.nextFloat() * radius;
            level.addParticle(ParticleTypes.LARGE_SMOKE,
                    centreX + Math.cos(angle) * offset,
                    floorY + 0.5 + RANDOM.nextFloat() * EMIT_HEIGHT,
                    centreZ + Math.sin(angle) * offset,
                    Math.cos(angle) * spread * 0.25F,
                    SMOKE_RISE_SPEED * power * (0.7F + RANDOM.nextFloat() * 0.7F),
                    Math.sin(angle) * spread * 0.25F);
        }

        // ── The white-hot point of the impact.
        if (gameTime % ROD_EVERY == 0) {
            level.addParticle(ParticleTypes.END_ROD, centreX, floorY + 0.15, centreZ,
                    0.0, SPARK_RISE_SPEED * power * 0.15, 0.0);
        }
    }
}