package com.fluxite.ability;

import com.fluxite.config.DysonConfig;
import com.fluxite.registry.ModDamageTypes;
import com.fluxite.util.SunPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 *  Gated entirely on {@link DysonConfig#laserDamage()}; block destruction is not implemented yet
 *  and will sit behind the same switch when it lands.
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

        ActiveShot(ServerLevel level, BlockPos pos, UUID owner, long startTick,
                   float maxWidth, int holdTicks, float damage) {
            this.level = level;
            this.pos = pos.immutable();
            this.owner = owner;
            this.startTick = startTick;
            this.maxWidth = maxWidth;
            this.holdTicks = holdTicks;
            this.damage = damage;
            // First pulse one full interval in, so it lands with the grown beam rather than the
            // instant the beam appears.
            this.nextPulseTick = startTick + OrbitalLaserAbility.DAMAGE_INTERVAL_TICKS;
        }

        /** Spin-in, swell, this shot's hold, then shrink away - the same total the client
         *  animates, so the damaging window and the visible beam end together. */
        public int lifetimeTicks() {
            return (int) (OrbitalLaserAbility.SPIN_TICKS
                    + OrbitalLaserAbility.GROW_TICKS + holdTicks + OrbitalLaserAbility.SHRINK_TICKS);
        }
    }

    private static final Map<BlockPos, ActiveShot> ACTIVE = new HashMap<>();

    private OrbitalLaserServerShots() {}

    /** Records a fired shot. Called by the payload handler once every gate has passed. A new shot
     *  on an already-occupied block replaces the old one rather than stacking damage. */
    public static void add(ServerLevel level, BlockPos pos, UUID owner, float maxWidth,
                            int holdTicks, float damage) {
        ACTIVE.put(pos.immutable(), new ActiveShot(level, pos.immutable(), owner,
                level.getGameTime(), maxWidth, holdTicks, damage));
    }

    /** Advances every live shot and applies its damage pulse when due. Server tick. Each shot knows
     *  its own level, so this needs none - and the shots are not tied to the overworld, since a
     *  player can fire one from any dimension. */
    public static void tick() {
        if (ACTIVE.isEmpty()) return;

        Iterator<Map.Entry<BlockPos, ActiveShot>> it = ACTIVE.entrySet().iterator();
        while (it.hasNext()) {
            ActiveShot shot = it.next().getValue();
            ServerLevel level = shot.level;
            long gameTime = level.getGameTime();
            float elapsed = gameTime - shot.startTick;
            if (elapsed >= shot.lifetimeTicks()) {
                it.remove();
                continue;
            }
            // No damage until the thick beam has replaced the three spin-in beams.
            if (elapsed < OrbitalLaserAbility.THICK_BEAM_START_TICK) continue;
            if (gameTime < shot.nextPulseTick) continue;

            shot.nextPulseTick = gameTime + OrbitalLaserAbility.DAMAGE_INTERVAL_TICKS;
            if (DysonConfig.laserDamage()) applyDamage(shot, elapsed);
        }
    }

    private static void applyDamage(ActiveShot shot, float elapsed) {
        float radius = beamRadiusAt(shot, elapsed);
        if (radius <= 0.0F) return;

        Vec3 target = Vec3.atCenterOf(shot.pos);
        Vector3f sunDir = SunPosition.direction(shot.level.getTimeOfDay(1.0F));
        Vec3 axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();
        // The beam is drawn from BASE_EXTENSION BEHIND the target down the sun's line, so the
        // damage volume starts there too - otherwise an entity visibly inside the beam on the
        // underside was immune.
        Vec3 beamStart = target.subtract(axis.scale(OrbitalLaserAbility.BASE_EXTENSION));

        // A generous box around the whole column, then an exact test per entity.
        AABB search = new AABB(beamStart, target.add(axis.scale(SunPosition.SUN_DISTANCE)))
                .inflate(radius + 2.0D);
        for (LivingEntity entity : shot.level.getEntitiesOfClass(LivingEntity.class, search)) {
            // The firer is not caught in their own beam.
            if (entity instanceof ServerPlayer player && player.getUUID().equals(shot.owner)) continue;
            if (!intersectsBeam(entity.getBoundingBox(), beamStart, axis, radius)) continue;
            // The mod's own damage type, so a kill is attributed to the laser and named
            // "vaporized by an orbital laser" rather than showing as generic damage.
            entity.hurt(ModDamageTypes.orbitalLaser(shot.level), shot.damage);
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

        if (nearest.subtract(beamStart).dot(axis) < 0.0D) return false;   // entirely behind the start
        if (nearest.subtract(beamStart).dot(axis) > SunPosition.SUN_DISTANCE) return false;
        return nearest.subtract(beamStart).subtract(axis.scale(nearest.subtract(beamStart).dot(axis)))
                .length() <= radius;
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