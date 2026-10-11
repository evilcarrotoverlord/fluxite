package com.fluxite.ability;

import com.fluxite.compat.ChunkProtectionCompat;
import com.fluxite.config.DysonConfig;
import com.fluxite.util.SunPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/** Terrain destruction for the orbital laser: cuts the blocks out of the beam's path.
 *
 *  <p>Each shot owns a {@link State}. The work is precomputed once per shot as a list of block
 *  offsets sorted by distance from the target, and then consumed a budgeted slice at a time. That
 *  ordering is what makes the crater open outward from the impact point instead of appearing all at
 *  once, and the budget is what keeps a fully upgraded beam from melting a server tick - it simply
 *  takes a few seconds longer to chew through a bigger volume.
 *
 *  <p>Hardness is honoured as a duration rather than a filter: a block accumulates break progress
 *  while it is in the beam and pops when its own scaled timer runs out, with the crack overlay
 *  sent as it goes. Obsidian therefore visibly resists where dirt vanishes instantly.
 *
 *  <p>Protection is checked per block, not per shot - a beam wide enough to straddle a chunk border
 *  carves the unclaimed side and stops dead at the boundary of someone else's claim. */
public final class OrbitalLaserBlockDestroyer {

    /** Ceiling on the precomputed offset list. A fully upgraded beam's volume can exceed this, in
     *  which case the cut is simply shallower rather than the tick being unbounded. */
    private static final int MAX_OFFSETS = 400_000;
    /** Crack overlay stages, matching vanilla's ten. */
    private static final int CRACK_STAGES = 10;

    private static final AtomicInteger NEXT_CRACK_ID = new AtomicInteger(1);

    /** Per-shot destruction bookkeeping. */
    public static final class State {
        private final int crackId = NEXT_CRACK_ID.getAndIncrement();
        /** Block offsets from the target, as x/y/z triples, nearest first. */
        private final int[] offsets;
        private final int offsetCount;
        private int cursor;
        /** Resolved once here so the precomputed volume and the per-block test cannot disagree about
         *  how far the cut reaches - they used to each read the config independently.
         *
         *  <p>Both bounds are measured from the target along the beam's line: {@code down} toward
         *  the ground and {@code up} toward the sun. The sun side is almost entirely open sky, so it
         *  gets the short bound and all the depth goes underground. */
        private final int down;
        private final int up;
        /** Cells waiting on something in front of them. Held aside rather than dropped, so a column blocked
         *  by one stubborn block resumes when that block clears while the rest of the crater keeps
         *  going. */
        private final java.util.List<BlockPos> deferred = new ArrayList<>();
        /** Accumulated break progress per block, in ticks. */
        private final Map<BlockPos, Integer> progress = new HashMap<>();

        State(int[] offsets, int offsetCount, int down, int up) {
            this.offsets = offsets;
            this.offsetCount = offsetCount;
            this.down = down;
            this.up = up;
        }
    }

    private OrbitalLaserBlockDestroyer() {}

    /** Destruction radius at a given beam half-width.
     *
     *  <p>Measured to the beam's <em>core</em> width plus the configured margin. An earlier pass
     *  measured to the glow edge instead, which put the crater noticeably wider than the beam
     *  reads on screen: the glow's alpha is 32/255, so past a few blocks it is all but invisible
     *  and the beam's apparent edge is its bright core. {@code BEAM_GLOW_RATIO} is deliberately
     *  not applied here for that reason - it describes the drawn sprite, not the beam a player
     *  thinks they are looking at. */
    private static double destroyRadius(float beamRadius) {
        return beamRadius + DysonConfig.laserBreakRadiusBonus();
    }

    /** Precomputes the block volume this shot can destroy, ordered so the crater opens outward
     *  from the target. Built from the shot's <em>final</em> width, so it is done once and does not
     *  have to be rebuilt as the beam swells.
     *
     *  <p>The cut runs as deep as the shot can pay for: {@code down} is what its tick budget covers
     *  spread over the beam's cross-section, and the cut ends either there or at a block it cannot
     *  break - normally bedrock, which has negative hardness and is rejected.
     *
     *  <p><b>Enumeration walks the beam's own axis, not the world's.</b> The cut is a cylinder lying
     *  along the sun's line, so for a slanted beam its far end is a long way sideways from the
     *  target - at 45 degrees and a depth of 138 blocks it reaches 159 blocks out. An earlier pass
     *  enumerated a vertical cylinder around the target and tried to widen it enough to cover the
     *  slant, which cannot work: covering 159 blocks of radius means twelve million candidate cells
     *  to find the two hundred thousand that are actually in the beam, and capping that widening
     *  just makes the bore stop following the beam partway down.
     *
     *  <p>So the volume is walked slab by slab along whichever of the beam's three components is
     *  largest. Each slab is one block thick, its centre is placed on the beam's line, and only the
     *  square around that centre is examined - which is the beam's own cross-section, so the cells
     *  thrown away are a border around the tube rather than a multiple of the whole volume. Every
     *  cell that survives is genuinely inside the beam. Choosing the slab axis by magnitude rather
     *  than assuming Y also keeps this working near sunrise and sunset, when the beam is nearly
     *  horizontal and a Y-sliced pass would degenerate into slivers.
     *
     *  <p>{@code minY} is the level's build floor, passed in rather than read from a level this
     *  method does not hold. */
    public static State createState(BlockPos target, float maxWidth, int minY, Vector3f axis,
                                    int holdTicks) {
        double radius = destroyRadius(maxWidth * 0.5F);
        int r = (int) Math.ceil(radius);
        // Shared with the renderer, so the beam drawn on screen extends down through exactly the
        // shaft this is boring rather than stopping flush at the target.
        int down = OrbitalLaserAbility.cutDepth(target.getY(), minY, maxWidth * 0.5F, holdTicks);
        // Toward the sun is open sky, so it only needs to cover the beam's own over-extension.
        int up = (int) Math.ceil(OrbitalLaserAbility.BASE_EXTENSION);

        final double ax = axis.x;
        final double ay = axis.y;
        final double az = axis.z;
        final double cx = target.getX() + 0.5;
        final double cy = target.getY() + 0.5;
        final double cz = target.getZ() + 0.5;
        final double radiusSq = radius * radius;

        // Slab along whichever component of the beam's direction is largest, so the slices stay
        // square-on to the beam instead of edge-on when it is low in the sky.
        int slabAxis = 0;
        double best = Math.abs(ax);
        if (Math.abs(ay) > best) {
            slabAxis = 1;
            best = Math.abs(ay);
        }
        if (Math.abs(az) > best) {
            slabAxis = 2;
            best = Math.abs(az);
        }
        double slabComponent = slabAxis == 0 ? ax : slabAxis == 1 ? ay : az;
        // A near-zero component would divide by zero below. A beam that flat cannot be fired at
        // anyway, so clamp to a hair rather than special-casing it.
        if (Math.abs(slabComponent) < 1e-6) slabComponent = slabComponent < 0.0 ? -1e-6 : 1e-6;
        final int primary = slabAxis == 0 ? 1 : 0;
        final int secondary = slabAxis == 2 ? 1 : 2;

        final double origin = slabAxis == 0 ? cx : slabAxis == 1 ? cy : cz;
        // Order the two ends of the beam's line rather than assuming `component * -down` is the
        // lower one. The sun's X component is negative for the whole firing window, so assuming
        // that made slabFrom greater than slabTo and the loop never ran at all - the crater
        // silently stopped existing for every hour the laser can actually fire.
        double endDown = origin + slabComponent * -down;
        double endUp = origin + slabComponent * up;
        int slabFrom = (int) Math.floor(Math.min(endDown, endUp) - r - 1);
        int slabTo = (int) Math.ceil(Math.max(endDown, endUp) + r + 1);

        // Capacity counts CELLS, and the array is three ints per cell. These used to be conflated: the
        // allocation was sized as though it were already in ints while the guard counted cells, so
        // `found * 3` ran three times past the end of the array and threw
        // ArrayIndexOutOfBoundsException partway through any wide beam. Grown on demand as well,
        // so an under-estimate costs a copy rather than blocks the estimate decided to skip.
        int capacity = Math.max(64, (int) (Math.PI * radiusSq * (down + up) * 1.6) + 64);
        int[] cells = new int[capacity * 3];
        int found = 0;

        for (int slab = slabFrom; slab <= slabTo; slab++) {
            double along = (slab + 0.5 - origin) / slabComponent;
            if (along < -down || along > up) continue;

            // Each cross-section centre starts from ITS OWN axis's target coordinate, not from
            // the slab axis's. Seeding both from `origin` happens to be correct only when the
            // target's x, y and z are all equal, which is why it survived a symmetric test case
            // and then destroyed nothing at all for any real target.
            double centreA = axisCentre(primary, cx, cy, cz) + component(primary, ax, ay, az) * along;
            double centreB = axisCentre(secondary, cx, cy, cz) + component(secondary, ax, ay, az) * along;
            int fromA = (int) Math.floor(centreA - r - 1);
            int toA = (int) Math.ceil(centreA + r + 1);
            int fromB = (int) Math.floor(centreB - r - 1);
            int toB = (int) Math.ceil(centreB + r + 1);

            for (int a = fromA; a <= toA; a++) {
                for (int b = fromB; b <= toB; b++) {
                    double px = slabAxis == 0 ? slab : primary == 0 ? a : secondary == 0 ? b : 0;
                    double py = slabAxis == 1 ? slab : primary == 1 ? a : secondary == 1 ? b : 0;
                    double pz = slabAxis == 2 ? slab : primary == 2 ? a : secondary == 2 ? b : 0;

                    double rx = px - cx;
                    double ry = py - cy;
                    double rz = pz - cz;
                    double t = rx * ax + ry * ay + rz * az;
                    if (t < -down || t > up) continue;
                    // Perp component of the offset: total squared minus the along-axis part.
                    double perpSq = rx * rx + ry * ry + rz * rz - t * t;
                    if (perpSq > radiusSq) continue;

                    if (found == capacity) {
                        capacity *= 2;
                        cells = java.util.Arrays.copyOf(cells, capacity * 3);
                    }
                    cells[found * 3] = (int) rx;
                    cells[found * 3 + 1] = (int) ry;
                    cells[found * 3 + 2] = (int) rz;
                    found++;
                }
            }
        }
        return orderByCut(cells, found, ax, ay, az, down, up);
    }

    private static double component(int axis, double ax, double ay, double az) {
        return axis == 0 ? ax : axis == 1 ? ay : az;
    }

    private static double axisCentre(int axis, double cx, double cy, double cz) {
        return axis == 0 ? cx : axis == 1 ? cy : cz;
    }

        /** Orders the gathered cells so the cut advances front to back along the beam.
     *
     *  <p>Primary key is depth along the beam's line, nearest the sun first, so the laser eats in
     *  the order it is actually travelling. Secondary is radial distance, so each layer goes from
     *  the middle out. Ordering purely by distance from the target instead treats every direction
     *  alike, which let the far wall of a crater come down alongside the near one - a layer of
     *  obsidian facing the beam was skipped while the sandstone behind it was already gone, leaving
     *  a hole straight through with the obsidian still standing in the middle of it.
     *
     *  <p>Two stable counting passes, one per key. A single combined integer key would have to span
     *  the product of both ranges, which at full depth is tens of millions of buckets; the passes
     *  need only as many buckets as the widest single range. Stable matters on the second pass -
     *  without it the radial order from the first would be scrambled. */
    private static State orderByCut(int[] cells, int found, double ax, double ay, double az,
                                    int down, int up) {
        if (found == 0) return new State(new int[0], 0, down, up);

        // 64 steps per block: fine enough that adjacent blocks never share a bucket.
        final int scale = 64;
        int[] alongStep = new int[found];
        int maxAlong = 0;
        int maxRadial = 0;

        for (int i = 0; i < found; i++) {
            int rx = cells[i * 3];
            int ry = cells[i * 3 + 1];
            int rz = cells[i * 3 + 2];
            int a = (int) Math.round((rx * ax + ry * ay + rz * az) * scale);
            int radial = (int) Math.round(
                    Math.sqrt((double) rx * rx + (double) ry * ry + (double) rz * rz) * scale);
            alongStep[i] = a;
            maxAlong = Math.max(maxAlong, Math.abs(a));
            maxRadial = Math.max(maxRadial, radial);
        }

        // Pass one: radial, ascending.
        int[] radialOf = new int[found];
        int[] cursor = new int[maxRadial + 2];
        for (int i = 0; i < found; i++) {
            radialOf[i] = (int) Math.round(
                    Math.sqrt((double) cells[i * 3] * cells[i * 3]
                            + (double) cells[i * 3 + 1] * cells[i * 3 + 1]
                            + (double) cells[i * 3 + 2] * cells[i * 3 + 2]) * scale);
            cursor[radialOf[i] + 1]++;
        }
        for (int i = 0; i <= maxRadial; i++) {
            cursor[i + 1] += cursor[i];
        }

        int[] midCells = new int[found * 3];
        int[] midAlong = new int[found];
        for (int i = 0; i < found; i++) {
            int at = cursor[radialOf[i]]++;
            midCells[at * 3] = cells[i * 3];
            midCells[at * 3 + 1] = cells[i * 3 + 1];
            midCells[at * 3 + 2] = cells[i * 3 + 2];
            midAlong[at] = alongStep[i];
        }

        // Pass two: depth along the beam, descending - front first. Stable, so the radial ordering
        // survives within each layer.
        int[] alongCursor = new int[2 * maxAlong + 2];
        for (int i = 0; i < found; i++) {
            alongCursor[maxAlong - midAlong[i] + 1]++;
        }
        for (int i = 0; i <= 2 * maxAlong; i++) {
            alongCursor[i + 1] += alongCursor[i];
        }

        // Cells past the cap never make it into the cut. Truncating here keeps the front of the
        // bore, so an oversized beam still eats inward from where it is pointing.
        int count = Math.min(found, MAX_OFFSETS);
        int[] offsets = new int[count * 3];
        for (int i = 0; i < found; i++) {
            int at = alongCursor[maxAlong - midAlong[i]]++;
            if (at >= count) continue;
            offsets[at * 3] = midCells[i * 3];
            offsets[at * 3 + 1] = midCells[i * 3 + 1];
            offsets[at * 3 + 2] = midCells[i * 3 + 2];
        }
        return new State(offsets, count, down, up);
    }

    /** Advances this shot's destruction by one tick. {@code radius} must be the shot's FINAL beam
     *  radius, not its current width: the offset list is walked exactly once, so a cell the beam is
     *  not yet wide enough to reach has to be kept, not consumed. The beam's swell is a second or so
     *  out of a hold that is tens of seconds, so cutting at full width immediately costs nothing
     *  visible and buys a crater that actually matches the beam. */
    public static void tick(ServerLevel level, BlockPos target, UUID owner, float radius,
                            State state) {
        if (state.cursor >= state.offsetCount) {
            // Everything queued is done; from here on only progress on blocks still being heated
            // matters.
            finishProgress(level, target, owner, radius, state);
            return;
        }

        int examined = 0;
        int budget = DysonConfig.laserBreakBlocksPerTick();
        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(1.0F));
        Vec3 axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();

        // Retry the columns held back last tick before taking on new ground, so a block that cleared
        // its obstruction starts mining the moment it does rather than whenever the scan next
        // reaches it - which, with the list ordered front to back, could be a long way off.
        int deferredBudget = budget / 2;
        for (int i = 0; i < state.deferred.size(); i++) {
            BlockPos pos = state.deferred.get(i);
            if (!blockedInFront(level, pos, axis, owner)) {
                state.deferred.remove(i);
                i--;
                damage(level, pos, owner, state);
                if (--deferredBudget <= 0) break;
            }
        }

        while (state.cursor < state.offsetCount && examined < budget) {
            int i = state.cursor * 3;
            int dx = state.offsets[i];
            int dy = state.offsets[i + 1];
            int dz = state.offsets[i + 2];

            BlockPos pos = target.offset(dx, dy, dz);

            // Nothing behind a block may be touched until that block has actually gone. Ordering
            // the list front to back is not enough on its own: every cell starts mining the moment
            // it is reached, so a sandstone wall behind obsidian was already six ticks into a
            // six-tick break while the obsidian in front of it was still working through a
            // two-hundred-tick one. The sandstone finished first, from behind, and left a hole with
            // the obsidian still standing in it.
            //
            // Held aside rather than halting the scan. Halting made a single stubborn block anywhere
            // in the footprint stop the whole beam - every other column, which had no obstacle at
            // all, went cold behind it. Deferring blocks only its own column, which is what "only
            // once the block before it is mined" actually asks for.
            if (blockedInFront(level, pos, axis, owner)) {
                state.deferred.add(pos);
                state.cursor++;
                examined++;
                continue;
            }

            state.cursor++;
            examined++;

            // Consumed whether or not it counts. That is only safe because the radius is fixed for
            // the whole shot - see the caller. An earlier version advanced the cursor past cells the
            // beam was not yet wide enough to reach, so a growing beam never got to them and the
            // crater stayed the width of the beam at spawn.
            if (inBeam(level, pos, target, radius, state)) {
                damage(level, pos, owner, state);
            }
        }
        finishProgress(level, target, owner, radius, state);
        // A crater this size drops a lot of items; fold the loose ones together as they land.
        OrbitalLaserDropMerger.mergeNear(level, target);
    }

    /** Whether a block of solid, laser-breakable, modifiable material sits just in front of this one
     *  along the beam's line - in other words, whether it has to wait its turn.
     *
     *  <p>Anything the laser could never clear anyway is ignored rather than waited on: a block past
     *  {@code laserMaxHardness}, or one inside someone else's claim, would otherwise stall the beam
     *  indefinitely instead of being worked around. Only material that will genuinely break is
     *  worth waiting for. */
    private static boolean blockedInFront(ServerLevel level, BlockPos pos, Vec3 axis, UUID owner) {
        Vec3 front = Vec3.atCenterOf(pos).add(axis.scale(FRONT_LOOKAHEAD));
        BlockPos frontPos = BlockPos.containing(front);
        if (frontPos.equals(pos)) return false;

        BlockState state = level.getBlockState(frontPos);
        if (state.isAir() || !state.getFluidState().isEmpty()) return false;
        if (!isBreakable(level, frontPos, state, DysonConfig.laserMaxHardness(),
                DysonConfig.laserBreaksBlockEntities())) {
            return false;
        }
        return ChunkProtectionCompat.canModify(level, frontPos, owner);
    }

    /** How far ahead of a block to look for something still standing, in blocks along the beam.
     *  A little over one, so it catches the next block of a multi-block-thick layer. */
    private static final double FRONT_LOOKAHEAD = 1.5;

    /** Clears the crack overlay when a shot ends so no block is left looking half-mined. */
    public static void clear(ServerLevel level, State state) {
        state.deferred.clear();
        for (BlockPos pos : state.progress.keySet()) {
            broadcast(level, state.crackId, pos, -1);
        }
        state.progress.clear();
    }

    private static void finishProgress(ServerLevel level, BlockPos target, UUID owner, float radius,
                                       State state) {
        if (state.progress.isEmpty()) return;
        double ticksPerHardness = DysonConfig.laserBreakTicksPerHardness();
        double maxHardness = DysonConfig.laserMaxHardness();
        boolean breakEntities = DysonConfig.laserBreaksBlockEntities();

        Iterator<Map.Entry<BlockPos, Integer>> it = state.progress.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Integer> entry = it.next();
            BlockPos pos = entry.getKey();

            // A block that left the beam stops heating, and the shot moving away from it lets it go.
            if (!inBeam(level, pos, target, radius, state)) {
                broadcast(level, state.crackId, pos, -1);
                it.remove();
                continue;
            }
            BlockState blockState = level.getBlockState(pos);
            if (!isBreakable(level, pos, blockState, maxHardness, breakEntities)
                    || !ChunkProtectionCompat.canModify(level, pos, owner)) {
                broadcast(level, state.crackId, pos, -1);
                it.remove();
                continue;
            }

            int ticks = entry.getValue() + 1;
            entry.setValue(ticks);

            float hardness = blockState.getDestroySpeed(level, pos);
            int needed = Math.max(1, (int) Math.round(hardness * ticksPerHardness));

            if (ticks >= needed) {
                broadcast(level, state.crackId, pos, -1);
                it.remove();
                // Drops and the durability cost go to the firer, so this reads as the shot breaking
                // the block rather than the world eating itself.
                Entity entity = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
                level.destroyBlock(pos, true, entity);
            } else {
                int stage = Math.min(CRACK_STAGES - 1, (int) ((long) ticks * CRACK_STAGES / needed));
                broadcast(level, state.crackId, pos, stage);
            }
        }
    }

    /** Whether the block is something the laser can chew through at all. Takes the level and
     *  position because {@code getDestroySpeed} needs them to resolve hardness - some blocks are
     *  harder in the world than their base state suggests. */
    private static boolean isBreakable(ServerLevel level, BlockPos pos, BlockState state,
                                       double maxHardness, boolean breakEntities) {
        if (state.isAir()) return false;
        if (!state.getFluidState().isEmpty()) return false;
        // Negative hardness is how vanilla marks unbreakable blocks: bedrock, barriers, portals.
        float hardness = state.getDestroySpeed(level, pos);
        if (hardness < 0.0F) return false;
        if (hardness > maxHardness) return false;
        if (!breakEntities && state.hasBlockEntity()) return false;
        return true;
    }

    /** Whether a block position lies inside the beam's cylinder. Uses the reach resolved into
     *  {@code state} rather than re-reading the config, so the test and the precomputed volume are
     *  always talking about the same shape. */
    private static boolean inBeam(ServerLevel level, BlockPos pos, BlockPos target, float radius,
                                  State state) {
        float destroyRadius = (float) destroyRadius(radius);
        Vec3 centre = Vec3.atCenterOf(pos);
        Vec3 base = Vec3.atCenterOf(target);
        Vector3f sunDir = SunPosition.direction(level.getTimeOfDay(1.0F));
        Vec3 axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();

        // Measured from the TARGET. The beam's own BASE_EXTENSION sits in the up bound already, and
        // offsetting the origin here only shifted the whole window along the axis - which put the
        // sunward half of it in open sky and clipped the cut off about twenty blocks underground.
        double along = centre.subtract(base).dot(axis);
        if (along < -state.down || along > state.up) return false;

        Vec3 onAxis = base.add(axis.scale(along));
        return onAxis.distanceToSqr(centre) <= destroyRadius * destroyRadius;
    }

    /** Accounts one tick of beam on a block, dropping anything that has become untouchable. */
    private static void damage(ServerLevel level, BlockPos pos, UUID owner, State state) {
        BlockState blockState = level.getBlockState(pos);
        if (!isBreakable(level, pos, blockState, DysonConfig.laserMaxHardness(),
                DysonConfig.laserBreaksBlockEntities())) {
            return;
        }
        if (!ChunkProtectionCompat.canModify(level, pos, owner)) {
            return;
        }
        state.progress.merge(pos, 1, Integer::sum);
    }

    private static void broadcast(ServerLevel level, int crackId, BlockPos pos, int stage) {
        // Plain packets, not payloads, so PacketDistributor cannot be used. Broadcasting to the whole
        // dimension is blunt but correct - crack overlays are a handful of bytes and only exist
        // while a shot is actually in the air.
        level.getServer().getPlayerList().broadcastAll(
                new ClientboundBlockDestructionPacket(crackId, pos, stage), level.dimension());
    }
}