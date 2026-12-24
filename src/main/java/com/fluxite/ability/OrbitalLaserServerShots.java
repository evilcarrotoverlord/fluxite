package com.fluxite.ability;

import com.fluxite.config.DysonConfig;
import com.fluxite.registry.ModDamageTypes;
import com.fluxite.util.SunPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Server-side record of every orbital laser currently in flight, so the beam can actually hurt
 *  what is standing in it. The visuals are client-side; this is the half that has to be
 *  authoritative.
 *
 *  <p>A shot pulses every 0.5s for as long as its beam is up, dealing
 *  {@code power modules x module tier x 0.5} to everything inside - see
 *  {@link OrbitalLaserAbility#powerTierTotal} and {@link OrbitalLaserAbility#damagePerPulse}.
 *  Entity damage is gated on {@link DysonConfig#laserDamage()} and applies in BOTH fire modes;
 *  the destruction toggle only decides whether the beam also digs through blocks, which is
 *  additionally gated on {@link DysonConfig#laserDestruction()}.
 *
 *  <p>The beam is the same cylinder the renderer draws: a column from the target block running
 *  along the sun's line, {@code maxWidth / 2} blocks across. Anything within that radius of the
 *  axis, between the target and the far end, is inside it. */
public final class OrbitalLaserServerShots {

    /** One shot in flight. {@code nextPulseTick} is stamped up front so the cadence follows the
     *  shot rather than whenever the tick happened to notice it. */
    public static final class ActiveShot {
        public final ServerLevel level;
        public final BlockPos pos;
        public final UUID owner;
        public final long startTick;
        public final float maxWidth;
        public final float damage;
        /** This shot's own full-width hold, which decides how long it lives. */
        public final int holdTicks;
        public long nextPulseTick;
        /** Terrain destruction state, built once from the shot's final width. */
        public OrbitalLaserBlockDestroyer.State destructionState;
        /** Set once the initial impact blast has gone off, so it lands exactly once. */
        boolean impacted;
        /** This shot's resolved fire mode, decided once at fire time from the module's own setting
         *  ANDed with the server's. Held on the shot rather than read from config per tick so a
         *  config change mid-flight cannot switch a beam's behaviour on halfway down a crater. */
        public final boolean destruction;
        /** Whether this shot came from a conjured sky portal rather than the sun, so it lights the
         *  world once the beam lands. Null until then, and null again after it is handed back. */
        public PortalBeamLight light;
        /** Whether this shot's light column has been placed yet. The beam is lit when it reaches
         *  the ground, not when the shot is fired - lighting the whole column during the spin-in
         *  would announce the strike a second and a half before anything hits. */
        private boolean lit;
        /** True when this shot fell from a sky portal, so the beam (and its damage column) runs
         *  straight down rather than along the sun's direction. */
        public final boolean portal;

        ActiveShot(ServerLevel level, BlockPos pos, UUID owner, long startTick,
                   float maxWidth, int holdTicks, float damage, boolean destruction,
                   boolean portal) {
            this.level = level;
            this.pos = pos.immutable();
            this.owner = owner;
            this.startTick = startTick;
            this.maxWidth = maxWidth;
            this.holdTicks = holdTicks;
            this.damage = damage;
            this.destruction = destruction;
            this.portal = portal;
            this.lit = !portal;
            // First pulse one full interval in, so it lands with the grown beam rather than the
            // instant the beam appears.
            this.nextPulseTick = startTick + OrbitalLaserAbility.DAMAGE_INTERVAL_TICKS;
            // The shot's own hold decides how deep it can cut, shared with the renderer.
            this.destructionState = OrbitalLaserBlockDestroyer.createState(this.pos,
                    level.getMinBuildHeight(), maxWidth, holdTicks);
        }

        /** Spin-in, swell, this shot's hold, then shrink away - the same total the client
         *  animates, so the damaging window and the visible beam end together. */
        public int lifetimeTicks() {
            return (int) (OrbitalLaserAbility.SPIN_TICKS
                    + OrbitalLaserAbility.GROW_TICKS + holdTicks + OrbitalLaserAbility.SHRINK_TICKS);
        }
    }

    /** A shot is identified by its dimension as well as its block position: the same coordinates
     *  in two dimensions are two independent shots. */
    private record ShotKey(ResourceKey<Level> dimension, BlockPos pos) {}

    private static final Map<ShotKey, ActiveShot> ACTIVE = new HashMap<>();

    private OrbitalLaserServerShots() {}

/** Hands back everything a shot put into the world - its light column and its crack overlay - so
     *  the area goes dark and looks un-mined again. Called when a shot expires, when the world
     *  unloads, and when a new shot replaces it at the same spot. */
    private static void retire(ActiveShot shot) {
        if (shot.level == null) return;
        // Everything the strike dropped becomes one crystal where the beam ends. This runs
        // for every way a shot can end (expiry, replacement, world unload), so no drops are lost;
        // a failure here must not stop the rest of the cleanup.
        try {
            BlockPos end = OrbitalLaserBlockDestroyer.beamEnd(shot.level, shot.pos, shot.maxWidth,
                    shot.destructionState, shot.portal);
            OrbitalLaserResidue.flush(shot.level, end, shot.destructionState.residue());
        } catch (RuntimeException e) {
            com.fluxite.FluxiteMod.LOGGER.error("Could not place Crystallized Residue for the shot at {}", shot.pos, e);
        }
        // Drop the crack overlay with the shot, so nothing is left looking half-mined.
        OrbitalLaserBlockDestroyer.clear(shot.level, shot.destructionState);
        // Hand back the column's light, so the area goes dark again with the beam.
        if (shot.light != null) {
            shot.light.clear(shot.level);
            shot.light = null;
        }
    }

    /** Records a fired shot. Called by the payload handler once every gate has passed. A new shot
     *  on an already-occupied block replaces the old one rather than stacking damage - so the
     *  replaced shot has to be retired first, or its light column and crack overlay stay in the
     *  world forever with nothing left running to clean them up. */
    public static void add(ServerLevel level, BlockPos pos, UUID owner, float maxWidth,
                            int holdTicks, float damage, boolean destruction,
                            boolean portal) {
        BlockPos key = pos.immutable();
        ActiveShot previous = ACTIVE.put(new ShotKey(level.dimension(), key), new ActiveShot(level, key, owner,
                level.getGameTime() + (portal ? OrbitalLaserAbility.PORTAL_OPEN_TICKS : 0), maxWidth, holdTicks,
                damage, destruction, portal));
        if (previous != null) retire(previous);
    }

    /** Drops every live shot without ticking them.
     *
     *  <p>ACTIVE is static and each shot holds a reference to the {@link ServerLevel} it was fired
     *  in. A shot still in flight when a world unloads would otherwise keep ticking against a
     *  level that no longer exists - and the map would carry that stale reference into the next
     *  world loaded in the same session. */
    public static void clearAll() {
        for (ActiveShot shot : ACTIVE.values()) {
            retire(shot);
        }
        ACTIVE.clear();
    }

    /** Advances every live shot and applies its damage pulse when due. Server tick. Each shot knows
     *  its own level, so this needs none - and the shots are not tied to the overworld, since a
     *  player can fire one from any dimension. */
    public static void tick() {
        if (ACTIVE.isEmpty()) return;

        Iterator<Map.Entry<ShotKey, ActiveShot>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveShot shot = it.next().getValue();
            ServerLevel level = shot.level;
            long gameTime = level.getGameTime();
            float elapsed = gameTime - shot.startTick;
            if (elapsed >= shot.lifetimeTicks()) {
                retire(shot);
                it.remove();
                continue;
            }
            // No damage until the thick beam has replaced the three spin-in beams.
            if (elapsed < OrbitalLaserAbility.THICK_BEAM_START_TICK) continue;

            // The beam has finished widening and is landing: light the world now, not at fire time.
            if (!shot.lit) {
                shot.lit = true;
                shot.light = PortalBeamLight.light(level, shot.pos);
            }


                        // Halfway through the beam's expansion to full width: it has finished focusing and is visibly
            // widening, which is the moment the shot reads as landing rather than still arriving.
            if (!shot.impacted && elapsed >= OrbitalLaserAbility.IMPACT_TICK) {
                shot.impacted = true;
                // Both modes get the blast. A damage-only shot explodes with no block interaction,
                // so it still hurts everything caught in it without touching the terrain - the two
                // modes differ in what they do to the world, not in whether the shot lands.
                OrbitalLaserExplosion.detonate(level, Vec3.atCenterOf(shot.pos),
                        OrbitalLaserAbility.impactPower(shot.maxWidth), shot.owner, shot.destruction,
                        shot.destructionState.residue());
            }

            if (shot.destruction && shot.impacted) {
                // Gated on the blast having gone off. The destroyer used to start as soon as the
                // thick beam appeared while the blast was still waiting out the beam's widening,
                // so the crater began eating itself before anything detonated. The blast now opens
                // the hole and the beam digs into it.
                // The shot's full width, not the swelling beam's current one - the rays sweep the
                // beam's final footprint from the first tick rather than growing into it.
                Entity firer = shot.owner == null ? null
                        : level.getServer().getPlayerList().getPlayer(shot.owner);
                OrbitalLaserBlockDestroyer.tick(level, shot.pos, firer, shot.owner,
                        shot.maxWidth * 0.5F, shot.destructionState, shot.portal);
            }

            if (gameTime < shot.nextPulseTick) continue;

            shot.nextPulseTick = gameTime + OrbitalLaserAbility.DAMAGE_INTERVAL_TICKS;
            if (DysonConfig.laserDamage()) applyDamage(shot, elapsed);
        }
    }

    /** Pulses entity damage to everything standing in the beam.
     *
     *  <p>Deliberately NOT gated on chunk claims. Claims protect land, and FTB Chunks' own entity
     *  rules are a separate protection type this does not consult - so the beam hurts whatever it
     *  reaches regardless of whose land that is, and regardless of how little of the beam overlaps
     *  the claim. Only {@link OrbitalLaserBlockDestroyer} asks about claims, because only it is
     *  actually taking the land apart. */
    private static void applyDamage(ActiveShot shot, float elapsed) {
        float radius = beamRadiusAt(shot, elapsed);
        if (radius <= 0.0F) return;

        Vec3 target = Vec3.atCenterOf(shot.pos);
        // The beam's axis. A sun shot arrives along the sun's direction; a portal shot falls
        // straight down out of the rift. The renderer makes the same choice for this shot, and
        // they must agree - otherwise the damage column and the drawn beam are different volumes,
        // which for a portal shot meant everything under the sky was in one and not the other.
        Vec3 axis;
        if (shot.portal) {
            axis = new Vec3(0.0D, 1.0D, 0.0D);
        } else {
            Vector3f sunDir = SunPosition.direction(shot.level.getTimeOfDay(1.0F));
            axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();
        }
        // The beam is drawn from BASE_EXTENSION plus the depth it is boring down the sun's line, so the
        // damage volume starts there too - otherwise an entity visibly inside the beam on the
        // underside was immune, and anything down in the shaft the beam is digging through was
        // outside it entirely. The depth comes from the same shared call the renderer uses, so the
        // damage follows the drawn beam exactly.
        int cutDepth = OrbitalLaserAbility.cutDepth(shot.pos.getY(),
                shot.level.getMinBuildHeight(), shot.maxWidth * 0.5F, shot.holdTicks);
        Vec3 beamStart = target.subtract(
                axis.scale(OrbitalLaserAbility.BASE_EXTENSION + cutDepth));

        // A generous box around the column, then an exact test per entity. The beam is 384 blocks
        // long but the world is only a few hundred tall, so the box stops where the axis leaves
        // the world (plus a margin) instead of spanning the whole diagonal - that box used to
        // cover hundreds of chunks for a sun that is not straight overhead.
        double reach = SunPosition.SUN_DISTANCE;
        if (Math.abs(axis.y) > 1.0E-4D) {
            double limitY = axis.y > 0.0D
                    ? shot.level.getMaxBuildHeight() + 64.0D
                    : shot.level.getMinBuildHeight() - 64.0D;
            double t = (limitY - target.y) / axis.y;
            if (t >= 0.0D) reach = Math.min(reach, t);
        }
        AABB search = new AABB(beamStart, target.add(axis.scale(reach)))
                .inflate(radius + 2.0D);
        // The firer is attached as the damage source's attacker. Not cosmetic: EnderDragon#hurt
        // only takes the ALWAYS_HURTS_ENDER_DRAGONS branch when the source has an entity, so an
        // unattributed source is refused by the dragon even with the damage type tagged.
        Entity firer = shot.owner == null ? null
                : shot.level.getServer().getPlayerList().getPlayer(shot.owner);

        for (LivingEntity entity : shot.level.getEntitiesOfClass(LivingEntity.class, search)) {
            // The firer is not caught in their own beam.
            if (entity instanceof ServerPlayer player && player.getUUID().equals(shot.owner)) continue;
            if (!intersectsBeam(entity.getBoundingBox(), beamStart, axis, radius)) continue;
            // The mod's own damage type, so a kill is attributed to the laser and named
            // "vaporized by an orbital laser" rather than showing as generic damage.
            entity.hurt(ModDamageTypes.orbitalLaser(shot.level, firer), shot.damage);
        }
    }

    /** Whether an entity's whole bounding box overlaps the beam cylinder.
     *
     *  <p>Tests the BOX, not the entity's feet: an Enderman standing with its feet just outside
     *  the beam still has most of its body inside it, and a feet-only point test missed that
     *  entirely. The radial gap is measured from the closest point of the box to the beam axis,
     *  and the box must also overlap the beam's length. */
    private static boolean intersectsBeam(AABB box, Vec3 beamStart, Vec3 axis, double radius) {
        Vec3 centre = box.getCenter();
        double along = centre.subtract(beamStart).dot(axis);

        // Project the box's centre onto the axis, then clamp that point into the box: what is
        // left is the point of the box nearest the axis.
        Vec3 onAxis = beamStart.add(axis.scale(along));
        Vec3 nearest = new Vec3(
                Math.max(box.minX, Math.min(onAxis.x, box.maxX)),
                Math.max(box.minY, Math.min(onAxis.y, box.maxY)),
                Math.max(box.minZ, Math.min(onAxis.z, box.maxZ)));

        Vec3 rel = nearest.subtract(beamStart);
        double dist = rel.dot(axis);
        if (dist < 0.0D) return false;   // entirely behind the start
        if (dist > SunPosition.SUN_DISTANCE) return false;
        return rel.subtract(axis.scale(dist)).lengthSqr() <= radius * radius;
    }

    /** The beam's radius at this moment, matching the renderer's swell curve. */
    private static float beamRadiusAt(ActiveShot shot, float elapsed) {
        float start = OrbitalLaserAbility.SPIN_BEAM_HALF_WIDTH;
        float full = shot.maxWidth * 0.5F;
        float grown = elapsed - OrbitalLaserAbility.THICK_BEAM_START_TICK;
        if (grown < OrbitalLaserAbility.GROW_TICKS) {
            return start + (full - start) * (grown / OrbitalLaserAbility.GROW_TICKS);
        }
        return full;
    }
}