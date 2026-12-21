package com.fluxite.util;

import com.fluxite.config.DysonConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.LinkedHashSet;
import java.util.Set;

/** Shared (client + server safe) geometry of the collector's sun beam, plus the server-side burn.
 *
 *  <p>The renderer (SunBeamRenderHandler) and the damage here read the SAME numbers - emitter
 *  point, sun direction, glow radius and throughput tier - so what you see is what burns. */
public final class CollectorBeam {

    /** Radius of the faint outer glow layer at tier scale 1. The hurt zone is this wide. */
    public static final float GLOW_RADIUS = 0.25F;

    /** Emitter cap height in the collector model (y = 13/16) plus a hair. */
    private static final double EMITTER_Y = 14.0 / 16.0;

    /** Longest stretch of beam checked for entities, in blocks. */
    private static final double MAX_LENGTH = 320.0;
    /** Entity lookup is done in boxes of this many blocks along the beam. */
    private static final double SEGMENT = 16.0;

    private CollectorBeam() {}

    /** Beam thickness multiplier from the FE/t actually flowing through it. One decade per step:
     *  1 k -> 0.1, 10 k -> 0.25, 100 k -> 0.5, 1 M -> 1, 10 M -> 2 ... 1000 T -> 10. */
    public static float tierScale(long throughputPerTick) {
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

    /** Burns every entity standing in the beam of the collector at {@code pos}. Call while the
     *  collector is charging, about every 10 ticks (matching vanilla's hurt-immunity window).
     *
     *  <p>The beam is a square column of half-width {@link #GLOW_RADIUS} x tier scale running
     *  from the emitter cap toward the sun. It stops at the first solid block, so a roof or a
     *  hillside shields what is under it. Fire-immune entities are untouched (hurt/ignite handle
     *  that); creative players are invulnerable as usual. */
    public static void burn(ServerLevel level, BlockPos pos, long throughputPerTick) {
        if (!DysonConfig.collectorBeamBurns()) return;

        Vector3f dir = SunPosition.direction(level.getTimeOfDay(1.0F));
        if (dir.y <= 0.05F) return;

        Vec3 start = new Vec3(pos.getX() + 0.5, pos.getY() + EMITTER_Y, pos.getZ() + 0.5);
        double toTop = (level.getMaxBuildHeight() - start.y) / dir.y;
        double length = Math.min(MAX_LENGTH, toTop);
        if (length <= 0) return;
        Vec3 axis = new Vec3(dir.x, dir.y, dir.z);
        Vec3 end = start.add(axis.scale(length));

        // Shielded by the first solid block along the beam.
        var hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
        if (hit.getType() == HitResult.Type.BLOCK) {
            end = hit.getLocation();
        }

        double radius = GLOW_RADIUS * tierScale(throughputPerTick);
        double total = start.distanceTo(end);
        Set<Entity> candidates = new LinkedHashSet<>();
        for (double d = 0; d < total; d += SEGMENT) {
            Vec3 a = start.add(axis.scale(d));
            Vec3 b = start.add(axis.scale(Math.min(total, d + SEGMENT)));
            candidates.addAll(level.getEntities((Entity) null, new AABB(a, b).inflate(radius + 1.0),
                    e -> e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof ItemEntity)));
        }

        float damage = (float) DysonConfig.collectorBeamDamage();
        for (Entity entity : candidates) {
            AABB box = entity.getBoundingBox().inflate(radius);
            if (!box.contains(start) && box.clip(start, end).isEmpty()) continue;
            entity.igniteForSeconds(8.0F);
            entity.hurt(level.damageSources().inFire(), damage);
        }
    }
}
