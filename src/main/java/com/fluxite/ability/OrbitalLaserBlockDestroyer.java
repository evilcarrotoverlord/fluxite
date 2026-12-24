package com.fluxite.ability;

import com.fluxite.compat.ChunkProtectionCompat;
import com.fluxite.config.DysonConfig;
import com.fluxite.util.SunPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockDestructionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import com.fluxite.FluxiteMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * EXPERIMENTAL terrain destruction for the orbital laser. Reverted-to point is
 * {@code revert/safe-destruction} (v0.45.6) if this turns out worse.
 *
 * <p>Traces one ray per column of the beam, exactly as the impact particles do, and works on
 * whatever each ray hits first. Three things fall out of that for free:
 *
 * <ul>
 *   <li><b>Front to back, per column, with no ordering code at all.</b> A ray always returns the
 *       block nearest the sun, and the block behind it cannot be returned until that one is gone.
 *       The previous version had to sort a quarter of a million cell offsets into the right order and
 *       then refuse to touch anything behind an obstruction, which needed a deferred queue and
 *       still let one stubborn block stall every other column.</li>
 *   <li><b>Columns are independent.</b> Obsidian in one place stops only that ray. Previously it
 *       stopped the whole beam.</li>
 *   <li><b>No precomputed volume.</b> The old version built and held an offset list per shot, sized
 *       by the beam's area times its depth. That is megabytes per shot and had to be capped, and the
 *       cap is what made wide beams cut short.</li>
 * </ul>
 *
 * <p>The cost is one voxel traversal per column per tick - about pi*r^2 of them, which is a few
 * thousand at the widest beam. {@link DysonConfig#laserBreakBlocksPerTick()} now caps columns per
 * tick and the scan rotates by a row each tick so a capped beam still covers its whole footprint
 * rather than only one edge.
 *
 * <p>Hardness is a duration: a block accumulates break progress each tick while its ray is on it and
 * pops when its own scaled timer runs out, with the crack overlay sent as it goes.
 */
public final class OrbitalLaserBlockDestroyer {

    /** How far up the beam's line a ray starts, in blocks. Generous enough to clear terrain
     *  standing above the target, which the ray must pass through on its way down. */
    private static final double CAST_HEADROOM = 64.0;
    /** Crack overlay stages, matching vanilla's ten. */
    private static final int CRACK_STAGES = 10;
    /** Floor on the per-tick column budget, so a tiny beam can never starve itself. */
    private static final int MIN_COLUMN_BUDGET = 64;

    private static final AtomicInteger NEXT_CRACK_ID = new AtomicInteger(1);

    /** Per-shot destruction bookkeeping. */
    public static final class State {
        private final int crackId = NEXT_CRACK_ID.getAndIncrement();
        /** How far down the beam's line this shot may cut. Resolved once from its time budget. */
        final int down;
        /** Rotating scan start, so a column-capped beam still sweeps its whole width. */
        private int rowCursor;
        /** Accumulated break progress per block, in ticks. */
        private final Map<BlockPos, Progress> progress = new HashMap<>();

        /** Where this shot's drops collect when Crystallized Residue is on, else null (drops spawn
         *  as items). Decided once at creation so a config change cannot flip a shot mid-crater. */
        private final OrbitalLaserResidue.Collector residue;

        State(int down) {
            this.down = down;
            this.residue = DysonConfig.useCrystallizedResidue() ? new OrbitalLaserResidue.Collector() : null;
        }

        /** The shot's drop collector, or null in legacy item-drop mode. */
        public OrbitalLaserResidue.Collector residue() {
            return this.residue;
        }
    }

    /** Mutable per-block progress, so the hot loops do not box an Integer per block per tick, and
     *  so the last crack stage sent is remembered: the overlay packet only needs to go out when the
     *  stage actually changes. */
    private static final class Progress {
        int ticks;
        int stage = -1;
    }

    /** Vanilla drops a crack overlay the client has not heard about for 400 ticks, so an unchanged
     *  stage is still refreshed this often. */
    private static final int CRACK_REFRESH_TICKS = 100;

    private OrbitalLaserBlockDestroyer() {}

    /** Destruction radius at a given beam half-width.
     *
     *  <p>Measured to the beam's <em>core</em> width plus the configured margin. An earlier pass
     *  measured to the glow edge instead, which put the crater noticeably wider than the beam reads
     *  on screen: the glow's alpha is 32/255, so past a few blocks it is all but invisible and the
     *  beam's apparent edge is its bright core. */
    private static double destroyRadius(float beamRadius) {
        return beamRadius + DysonConfig.laserBreakRadiusBonus();
    }

    /** Shared with the renderer, so the drawn beam extends down through exactly the shaft this is
     *  boring rather than stopping flush at the target. */
    public static State createState(BlockPos target, int minY, float maxWidth, int holdTicks) {
        int down = OrbitalLaserAbility.cutDepth(target.getY(), minY, maxWidth * 0.5F, holdTicks);
        return new State(down);
    }

    /** The open block where the beam's centre line ends: the same ray the columns use, traced
     *  once down the middle. It is the block in front of whatever the ray still hits, so a tilted
     *  beam ends off to the side of the target, at the bottom of its own slanted shaft. */
    static BlockPos beamEnd(ServerLevel level, BlockPos target, float maxWidth, State state, boolean portal) {
        Vector3f sunDir = portal ? new Vector3f(0.0F, 1.0F, 0.0F)
                : SunPosition.direction(level.getTimeOfDay(1.0F));
        Vec3 axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();
        Vec3 base = Vec3.atCenterOf(target);
        // The impact blast can open the hole past the beam's cut depth, so look that much further.
        double reach = state.down + 2.0 * OrbitalLaserAbility.impactPower(maxWidth);
        Vec3 from = base.add(axis.scale(CAST_HEADROOM));
        BlockHitResult hit = level.clip(new ClipContext(from, base.subtract(axis.scale(reach)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        // Nothing left to hit: the beam ends at its own cut depth.
        Vec3 end = hit.getType() == BlockHitResult.Type.BLOCK
                ? hit.getLocation().add(axis.scale(0.01))
                : base.subtract(axis.scale(state.down));

        // Back up toward the sun until the spot is inside the world and free.
        for (int step = 0; step < 256; step++) {
            BlockPos pos = BlockPos.containing(end);
            if (pos.getY() >= level.getMinBuildHeight() && pos.getY() < level.getMaxBuildHeight()
                    && OrbitalLaserResidue.isOpen(level.getBlockState(pos))) {
                return pos;
            }
            end = end.add(axis.scale(0.5));
        }
        return target.above();
    }

    /** Advances this shot's destruction by one tick.
     *
     *  @param portal true when the shot came from a conjured sky portal, in which case the bore
     *                runs straight down instead of along the sun's direction. */
    public static void tick(ServerLevel level, BlockPos target, Entity viewer, UUID owner, float radius,
                            State state, boolean portal) {
        float destroyRadius = (float) destroyRadius(radius);
        int r = (int) Math.ceil(destroyRadius);
        double destroyRadiusSq = destroyRadius * destroyRadius;

        Vec3 base = Vec3.atCenterOf(target);
        // The beam's axis. A sun shot digs along the sun's direction; a portal shot falls straight
        // down out of the rift. This must agree with OrbitalLaserServerShots#applyDamage and with
        // the renderer, or the beam visibly lands one way and chews terrain another - which is
        // exactly what happened while this still hard-coded the sun and the renderer had already
        // been taught about portals.
        Vector3f sunDir = portal ? new Vector3f(0.0F, 1.0F, 0.0F)
                : SunPosition.direction(level.getTimeOfDay(1.0F));
        double ax = sunDir.x;
        double ay = sunDir.y;
        double az = sunDir.z;
        double len = Math.sqrt(ax * ax + ay * ay + az * az);
        if (len < 1e-6) return;
        ax /= len;
        ay /= len;
        az /= len;

        // Two axes spanning the plane the beam's cross-section lives in - the same construction the
        // impact particles use, so the crater and the spray cover the same footprint.
        double[] u;
        double[] v;
        if (Math.abs(ay) >= Math.abs(ax) && Math.abs(ay) >= Math.abs(az)) {
            u = new double[]{1.0, 0.0, 0.0};
        } else if (Math.abs(ax) >= Math.abs(az)) {
            u = new double[]{0.0, 1.0, 0.0};
        } else {
            u = new double[]{0.0, 0.0, 1.0};
        }
        // v = axis x u
        v = new double[]{ay * u[2] - az * u[1], az * u[0] - ax * u[2], ax * u[1] - ay * u[0]};
        double vLen = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        if (vLen < 1e-6) return;
        v[0] /= vLen;
        v[1] /= vLen;
        v[2] /= vLen;

        int rows = 2 * r + 1;
        int budget = Math.max(MIN_COLUMN_BUDGET, DysonConfig.laserBreakBlocksPerTick());
        int startRow = state.rowCursor % rows;
        int examined = 0;

        double castLength = CAST_HEADROOM + state.down;
        boolean breakEntities = DysonConfig.laserBreaksBlockEntities();
        double maxHardness = DysonConfig.laserMaxHardness();
        // One claim memo for the whole pass: this loop can examine up to the per-tick block budget
        // (512 by default) across far fewer distinct chunks, and the underlying FTB lookup is
        // reflective. Held only for this tick, so it cannot outlive a claim change.
        ChunkProtectionCompat.Cache claims = new ChunkProtectionCompat.Cache();
        // The same for every column, so build it once per pass rather than once per ray.
        CollisionContext context = viewer == null
                ? CollisionContext.empty()
                : CollisionContext.of(viewer);

        for (int k = 0; k < rows && examined < budget; k++) {
            int a = (startRow + k) % rows - r;
            for (int b = -r; b <= r && examined < budget; b++) {
                if (a * a + b * b > destroyRadiusSq) continue;
                examined++;

                // This column's centre line, in the plane through the target.
                double px = base.x + u[0] * a + v[0] * b;
                double py = base.y + u[1] * a + v[1] * b;
                double pz = base.z + u[2] * a + v[2] * b;

                Vec3 from = new Vec3(px + ax * CAST_HEADROOM, py + ay * CAST_HEADROOM,
                        pz + az * CAST_HEADROOM);
                Vec3 to = new Vec3(px - ax * (castLength - CAST_HEADROOM),
                        py - ay * (castLength - CAST_HEADROOM), pz - az * (castLength - CAST_HEADROOM));

                // viewer is the firer, looked up by UUID - and it is null the moment they log out
                // or the world closes. ClipContext's Entity overload dereferences it immediately
                // (EntityCollisionContext calls isDescending on it), so handing it null crashed the
                // server on quit with a live shot in flight. CollisionContext.empty() is the
                // no-entity equivalent and is what a null viewer should always have used.
                BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.ANY, context));
                if (hit == null || hit.getType() != BlockHitResult.Type.BLOCK) continue;

                BlockPos pos = hit.getBlockPos();
                BlockState state2 = level.getBlockState(pos);
                if (!isBreakable(level, pos, state2, maxHardness, breakEntities)) continue;
                if (!claims.canModify(level, pos, owner)) continue;

                state.progress.computeIfAbsent(pos, p -> new Progress()).ticks++;
            }
        }
        state.rowCursor = (startRow + 1) % rows;

        finishProgress(level, owner, viewer, state);

        // A crater this size drops a lot of items; fold the loose ones together as they land. With
        // residue on the drops are not entities at all, so there is nothing to merge.
        if (state.residue == null) OrbitalLaserDropMerger.mergeNear(level, target);
    }

    /** Clears the crack overlay when a shot ends so no block is left looking half-mined. */
    public static void clear(ServerLevel level, State state) {
        for (BlockPos pos : state.progress.keySet()) {
            broadcast(level, state.crackId, pos, -1);
        }
        state.progress.clear();
    }

    private static void finishProgress(ServerLevel level, UUID owner, Entity firer, State state) {
        if (state.progress.isEmpty()) return;
        double ticksPerHardness = DysonConfig.laserBreakTicksPerHardness();
        double maxHardness = DysonConfig.laserMaxHardness();
        boolean breakEntities = DysonConfig.laserBreaksBlockEntities();
        // Its own memo for the same reason as the examination pass above: this walks every block the
        // beam has damaged so far, which spans many chunks but only a handful of distinct ones.
        ChunkProtectionCompat.Cache claims = new ChunkProtectionCompat.Cache();

        Iterator<Map.Entry<BlockPos, Progress>> it = state.progress.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<BlockPos, Progress> entry = it.next();
            BlockPos pos = entry.getKey();
            Progress progress = entry.getValue();

            BlockState blockState = level.getBlockState(pos);
            if (!isBreakable(level, pos, blockState, maxHardness, breakEntities)
                    || !claims.canModify(level, pos, owner)) {
                broadcast(level, state.crackId, pos, -1);
                it.remove();
                continue;
            }

            int ticks = ++progress.ticks;

            float hardness = hardnessOf(level, pos, blockState);
            int needed = Math.max(1, (int) Math.round(hardness * ticksPerHardness));

            if (ticks >= needed) {
                broadcast(level, state.crackId, pos, -1);
                it.remove();
// Drops and the durability cost go to the firer, so this reads as the shot breaking
                // the block rather than the world eating itself.
                if (blockState.getBlock() instanceof LiquidBlock) {
                    // Both calls below leave a block's fluid behind, which for a fluid is itself.
                    level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                } else if (state.residue != null) {
                    OrbitalLaserResidue.breakInto(level, pos, blockState, dropsFor(blockState), firer, state.residue);
                } else {
                    level.destroyBlock(pos, dropsFor(blockState), firer);
                }
            } else {
                int stage = Math.min(CRACK_STAGES - 1, (int) ((long) ticks * CRACK_STAGES / needed));
                // Only when it changed (or is due a refresh): this used to send one packet per
                // damaged block per tick to every player in the dimension.
                if (stage != progress.stage || ticks % CRACK_REFRESH_TICKS == 0) {
                    progress.stage = stage;
                    broadcast(level, state.crackId, pos, stage);
                }
            }
        }
    }

/** Common fill - stone, dirt, netherrack and the like - is the bulk of any crater, and dropping
     *  all of it turns a single shot into an item pile nobody wants to pick up. Those drop at
     *  {@link #LOW_YIELD_CHANCE} instead. Anything else drops as normal, so ore and anything
     *  crafted is untouched.
     *
     *  <p>The set is a block tag rather than a hardcoded list, so a pack can add its own filler
     *  (or clear the behaviour) without a code change. */
    private static final TagKey<Block> LOW_YIELD_DROPS =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(
                    FluxiteMod.MODID, "low_yield_drops"));
    private static final float LOW_YIELD_CHANCE = 0.40f;

    /** Whether this block actually drops anything when the beam takes it. Liquids have no loot table
     *  to speak of, so they never drop; everything else drops as normal unless it is tagged. */
    private static boolean dropsFor(BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) return false;
        if (!state.is(LOW_YIELD_DROPS)) return true;
        return ThreadLocalRandom.current().nextFloat() < LOW_YIELD_CHANCE;
    }

    /** Water counts as hardness 1 and lava as 2 (vanilla rates both 100, to shrug off blasts).
     *  Other fluids count like water. */
    private static float hardnessOf(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof LiquidBlock) {
            return state.getFluidState().is(FluidTags.LAVA) ? 2.0F : 1.0F;
        }
        return state.getDestroySpeed(level, pos);
    }

    /** Whether the block is something the laser can chew through at all. Takes the level and
     *  position because {@code getDestroySpeed} needs them to resolve hardness. */
    private static boolean isBreakable(ServerLevel level, BlockPos pos, BlockState state,
                                       double maxHardness, boolean breakEntities) {
        if (state.isAir()) return false;
        // Negative hardness is how vanilla marks unbreakable blocks: bedrock, barriers, portals.
        float hardness = hardnessOf(level, pos, state);
        if (hardness < 0.0F) return false;
        if (hardness > maxHardness) return false;
        if (!breakEntities && state.hasBlockEntity()) return false;
        return true;
    }

    private static void broadcast(ServerLevel level, int crackId, BlockPos pos, int stage) {
        // Plain packets, not payloads, so PacketDistributor cannot be used. Broadcasting to the whole
        // dimension is blunt but correct - crack overlays are a handful of bytes and only exist
        // while a shot is actually in the air.
        level.getServer().getPlayerList().broadcastAll(
                new ClientboundBlockDestructionPacket(crackId, pos, stage), level.dimension());
    }
}
