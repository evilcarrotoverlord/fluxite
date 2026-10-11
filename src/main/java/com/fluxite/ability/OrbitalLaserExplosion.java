package com.fluxite.ability;

import com.fluxite.compat.ChunkProtectionCompat;
import com.fluxite.config.DysonConfig;
import com.fluxite.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** The orbital laser's initial impact: a real, TNT-shaped detonation at the target.
 *
 *  <p>Written rather than delegated to {@code ServerLevel#explode} because that call takes no
 *  per-block filter, and both of this laser's rules are per-block. It has to honour FTB claims -
 *  a blast straddling a border must tear down the unclaimed half and stop - and it has to respect
 *  the config's block-entity and hardness policy. Vanilla's explosion would have blown straight
 *  through both, because it knows nothing about either.
 *
 *  <p>Damage maths follows vanilla's shape: a block survives when its hardness holds the resulting
 *  damage below the threshold, so obsidian resists a weak beam and a fully upgraded one takes it
 *  out. The resistance it measures against is the block's <em>hardness</em> and the same
 *  {@code laserMaxHardness} ceiling the boring uses - not vanilla's blast resistance, which marks
 *  obsidian indestructible and would have made this carve out everything around it while leaving it
 *  standing. Hardness below zero still means indestructible, which is how vanilla spells bedrock.
 *
 *  <p>This is the punch-out at the start of a shot. The boring afterwards is
 *  {@link OrbitalLaserBlockDestroyer}'s job, and the two deliberately disagree about pace: this is
 *  instant, that one is scaled by hardness, so the blast opens a crater and the beam then drives
 *  down through what is left. */
public final class OrbitalLaserExplosion {

    private static final RandomSource RANDOM = RandomSource.create();

/** Fraction of peak damage a block must take to be destroyed. */
    private static final float DESTROY_THRESHOLD = 0.3F;

    private OrbitalLaserExplosion() {}

    /** Detonates at {@code centre}. {@code power} is both the radius in blocks and the strength. */
    public static void detonate(ServerLevel level, Vec3 centre, float power, UUID owner) {
        if (power <= 0.0F) return;

        Entity firer = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        double maxHardness = DysonConfig.laserMaxHardness();
        boolean breakEntities = DysonConfig.laserBreaksBlockEntities();

        int reach = Mth.ceil(power);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dy = -reach; dy <= reach; dy++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    double distanceSq = dx * dx + dy * dy + dz * dz;
                    if (distanceSq > power * power) continue;

                    BlockPos pos = BlockPos.containing(centre.x + dx, centre.y + dy, centre.z + dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir() || !state.getFluidState().isEmpty()) continue;

                    float hardness = state.getDestroySpeed(level, pos);
                    // Hardness, not vanilla's blast resistance. Obsidian's blast resistance is 1200
                    // and the destroyer's is 50, so checking blast resistance made the blast skip
                    // exactly the blocks the laser is supposed to chew through while tearing out
                    // the sandstone around them - which is what left a hole straight through with
                    // an obsidian plug still standing in the middle of it. One rule for the whole
                    // weapon, and it is the laser's.
                    if (hardness < 0.0F) continue;

                    // Same ceiling the boring uses, so the blast does not become the weak link that
                    // chews through obsidian the moment the beam itself is set not to.
                    if (hardness > maxHardness) continue;
                    if (!breakEntities && state.hasBlockEntity()) continue;
                    if (!ChunkProtectionCompat.canModify(level, pos, owner)) continue;

                    float distance = (float) Math.sqrt(distanceSq);
                    float exposure = 1.0F - (distance / power);
                    float damage = exposure * (power * 3.0F + 1.0F) / (hardness + 1.0F);
                    if (damage < DESTROY_THRESHOLD) continue;

                    level.destroyBlock(pos, true, firer);
                }
            }
        }

        damageEntities(level, centre, power, owner);
        level.playSound(null, centre.x, centre.y, centre.z, SoundEvents.GENERIC_EXPLODE,
                SoundSource.BLOCKS, Math.min(4.0F, power * 0.25F),
                0.7F + RANDOM.nextFloat() * 0.2F);
    }

    /** The blast's entity damage, scaled by how much of each entity is actually exposed to it.
     *
     *  <p>Uses the squared exposure that vanilla uses, which makes an entity standing right in the
     *  middle take the full blast while one clipping the edge takes almost nothing - the same shape
     *  that makes a block beside the centre survive but one at the rim fly apart. */
    private static void damageEntities(ServerLevel level, Vec3 centre, float power, UUID owner) {
        List<Entity> entities = level.getEntitiesOfClass(Entity.class,
                new AABB(centre, centre).inflate(power), e -> e.isAlive() && !e.isSpectator());
        for (Entity entity : entities) {
            if (owner != null && entity.getUUID().equals(owner)) continue;

            double distance = entity.distanceToSqr(centre);
            double radiusSq = power * power;
            if (distance > radiusSq) continue;

            double exposure = 1.0 - Math.sqrt(distance) / power;
            float damage = (float) ((exposure * exposure) * (7.0 * power + 1.0));
            if (damage <= 0.0F) continue;
            entity.hurt(ModDamageTypes.orbitalLaser(level), damage);
        }
    }

    
}