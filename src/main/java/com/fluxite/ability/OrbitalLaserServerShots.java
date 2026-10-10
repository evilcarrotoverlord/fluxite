package com.fluxite.ability;

import com.fluxite.config.DysonConfig;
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
        // SunPosition returns a JOML Vector3f, which has no Vec3 conversion.
        Vector3f sunDir = SunPosition.direction(shot.level.getTimeOfDay(1.0F));
        Vec3 axis = new Vec3(sunDir.x, sunDir.y, sunDir.z).normalize();

        // A generous box around the whole column, then an exact radius test per entity.
        AABB search = new AABB(target, target.add(axis.scale(SunPosition.SUN_DISTANCE)))
                .inflate(radius + 2.0D);
        for (Entity entity : shot.level.getEntitiesOfClass(LivingEntity.class, search)) {
            // The firer is not caught in their own beam.
            if (entity instanceof ServerPlayer player && player.getUUID().equals(shot.owner)) continue;
            if (distanceToAxis(entity.position(), target, axis) > radius) continue;
            entity.hurt(shot.level.damageSources().generic(), shot.damage);
        }
    }

    /** Distance from {@code point} to the ray through {@code target} along {@code axis}. Returns
     *  MAX_VALUE for anything behind the target, which is not in the beam. */
    private static double distanceToAxis(Vec3 point, Vec3 target, Vec3 axis) {
        Vec3 rel = point.subtract(target);
        double along = rel.dot(axis);
        if (along < 0.0D) return Double.MAX_VALUE;
        return rel.subtract(axis.scale(along)).length();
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