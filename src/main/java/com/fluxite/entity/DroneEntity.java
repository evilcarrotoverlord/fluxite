package com.fluxite.entity;

import com.fluxite.item.ResistorNodeItem;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/** Fluxite Drone, spawned in pairs by FluxiteDroneAbility: glued just above its owner (one
 *  to each side, see repositionOnOwner) and independent only in targeting. It fires one
 *  beam per cycle - at whatever the owner is aiming at (a narrow cone), otherwise at the
 *  nearest living entity. A real Entity rather
 *  than a client-side effect, so position sync/interpolation and a renderer come free.
 *  Drawn as plain blue boxes plus laser flashes (DroneRenderer). */
public class DroneEntity extends Entity {

    private static final EntityDataAccessor<Integer> OWNER_ID =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> TARGET_ID =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
    /** Laser animation phase, its length in ticks, and whether this is a heavy drone. */
    private static final EntityDataAccessor<Integer> BEAM_STATE =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> BEAM_LENGTH =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> HEAVY =
            SynchedEntityData.defineId(DroneEntity.class, EntityDataSerializers.BOOLEAN);

    public static final int BEAM_IDLE = 0;
    public static final int BEAM_CHARGE = 1;
    public static final int BEAM_FIRE = 2;
    private static final int HEAVY_CHARGE_TICKS = 40;
    private static final int HEAVY_FIRE_TICKS = 16;
    private static final int HEAVY_SHOTS = 5;       // as many as a normal drone gets
    private static final int HEAVY_LIFE_TICKS = 285;
    public static final float HEAVY_DAMAGE_MULTIPLIER = 4.0F;
    private static final int SMALL_CHARGE_TICKS = 10;
    private static final int SMALL_FIRE_TICKS = 6;

    public static final int LIFE_TICKS = 100;       // despawns after 5s
    public static final int BASE_FIRE_INTERVAL = 20; // shoots once per second baseline
    public static final float BASE_DAMAGE = 1.0F;
    private static final double TARGET_RANGE = 16.0;
    /** How narrow a cone counts as "where the player is looking" - ~25.8 degrees half-angle. */
    private static final double AIM_MIN_DOT = 0.9;
    private static final double HOVER_SIDE_OFFSET = 0.9;
    private static final double HOVER_HEIGHT_OFFSET = 0.4;

    private int lifeTicks = 0;
    private int beamTicks = 0;
    private int shotsFired = 0;
    private int beamStartTick;       // tickCount when the phase began, on either side
    /** Client only: where the beam last pointed, so it outlives a target killed by the shot. */
    public Vec3 lastBeamEnd;
    private int fireCooldown = 0;
    private double damageMultiplier = 1.0; // from that ability slot's power modules
    private int speedPercent = 0;          // from that ability slot's speed chips
    private int side = 1;                  // -1 = hovers on the owner's left, +1 = right
    /** Persisted across chunk reloads; the synced runtime owner id is not saved by vanilla. */
    @Nullable
    private UUID ownerUuid;

    public DroneEntity(EntityType<? extends DroneEntity> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(OWNER_ID, -1);
        builder.define(TARGET_ID, -1);
        builder.define(BEAM_STATE, BEAM_IDLE);
        builder.define(BEAM_LENGTH, 1);
        builder.define(HEAVY, false);
    }

    public void setOwnerEntity(Entity owner) {
        this.ownerUuid = owner.getUUID();
        this.entityData.set(OWNER_ID, owner.getId());
    }

    /** -1 to hover on the owner's left, +1 for the right - set once at spawn. */
    public void setSide(int side) {
        this.side = side;
    }

    /** Flat damage multiplier per shot from the launching ability slot's power modules. */
    public void setDamageMultiplier(double damageMultiplier) {
        this.damageMultiplier = damageMultiplier;
    }

    /** Fire-rate bonus (e.g. 50 = +50% fire rate, so it shoots more often) from that slot's speed chips. */
    public void setSpeedPercent(int speedPercent) {
        this.speedPercent = speedPercent;
        // First shot waits a full interval, same as every later one.
        this.fireCooldown = isHeavy() ? chargeTicks() : interval();
    }

    /** Call before setSpeedPercent. */
    public void setHeavy(boolean heavy) {
        this.entityData.set(HEAVY, heavy);
    }

    public boolean isHeavy() {
        return this.entityData.get(HEAVY);
    }

    public int getBeamState() {
        return this.entityData.get(BEAM_STATE);
    }

    public int getBeamLength() {
        return this.entityData.get(BEAM_LENGTH);
    }

    public float getBeamTime(float partialTick) {
        return tickCount - beamStartTick + partialTick;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (BEAM_STATE.equals(key)) {
            beamStartTick = tickCount;
        }
    }

    private int chargeTicks() {
        float rate = 1.0F + speedPercent / 100.0F;
        return isHeavy() ? Math.max(SMALL_CHARGE_TICKS, Math.round(HEAVY_CHARGE_TICKS / rate))
                : SMALL_CHARGE_TICKS;
    }

    private int interval() {
        return isHeavy() ? chargeTicks() + HEAVY_FIRE_TICKS
                : Math.max(1, Math.round(BASE_FIRE_INTERVAL / (1.0F + speedPercent / 100.0F)));
    }

    private void setBeam(int state, int length) {
        this.entityData.set(BEAM_LENGTH, Math.max(1, length));
        this.entityData.set(BEAM_STATE, state);
        beamTicks = length;
    }

    @Nullable
    public Entity getOwnerEntity() {
        int id = this.entityData.get(OWNER_ID);
        Entity owner = id == -1 ? null : level().getEntity(id);
        if (owner == null && ownerUuid != null && level() instanceof ServerLevel serverLevel) {
            owner = serverLevel.getEntity(ownerUuid);
            if (owner != null) this.entityData.set(OWNER_ID, owner.getId());
        }
        return owner;
    }

    @Nullable
    public Entity getTargetEntity() {
        int id = this.entityData.get(TARGET_ID);
        return id == -1 ? null : level().getEntity(id);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) return;

        Entity owner = getOwnerEntity();
        if (owner == null || !owner.isAlive()) {
            this.discard();
            return;
        }

        lifeTicks++;
        if (lifeTicks > (isHeavy() ? HEAVY_LIFE_TICKS : LIFE_TICKS)) {
            this.discard();
            return;
        }

        repositionOnOwner(owner);

        if (getBeamState() == BEAM_FIRE && --beamTicks <= 0) {
            setBeam(BEAM_IDLE, 0);
        }
        if (isHeavy() && shotsFired >= HEAVY_SHOTS) {
            if (getBeamState() == BEAM_IDLE) this.discard();
            return;
        }

        fireCooldown--;
        boolean startCharge = getBeamState() == BEAM_IDLE && fireCooldown <= chargeTicks() && fireCooldown > 0;
        if (!startCharge && fireCooldown > 0) return;

        // One beam per drone: what the owner is aiming at, otherwise the nearest.
        List<LivingEntity> candidates = level().getEntitiesOfClass(LivingEntity.class,
                this.getBoundingBox().inflate(TARGET_RANGE),
                e -> e.isAlive() && !e.isSpectator() && e != owner);
        LivingEntity aimed = findAimTarget(owner, candidates);
        LivingEntity target = aimed != null ? aimed : findNearestTarget(candidates);

        if (target == null) {
            if (fireCooldown <= 0) {
                fireCooldown = isHeavy() ? chargeTicks() : 5;
                setBeam(BEAM_IDLE, 0);
            }
            return;
        }
        this.entityData.set(TARGET_ID, target.getId());

        if (startCharge) {
            if (isHeavy()) fireCooldown = chargeTicks(); // always the full wind-up
            setBeam(BEAM_CHARGE, fireCooldown);
            return;
        }

        fireAt(target);
        setBeam(BEAM_FIRE, isHeavy() ? HEAVY_FIRE_TICKS : SMALL_FIRE_TICKS);
        shotsFired++;
        fireCooldown = interval();
    }

    private void fireAt(LivingEntity target) {
        Entity owner = getOwnerEntity();
        target.hurt(damageSourceFor(owner), computeDamage(target));
        if (level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                    4, 0.2, 0.2, 0.2, 0.01);
        }
    }

    /** Drone lasers aren't an all-or-nothing defence check: damage is simply scaled down
     *  by the target's Resistor tier (20/40/60%), whatever the drone's own power tier is. */
    private float computeDamage(LivingEntity target) {
        float damage = (float) (BASE_DAMAGE * damageMultiplier);
        if (isHeavy()) damage *= HEAVY_DAMAGE_MULTIPLIER;
        if (target instanceof Player targetPlayer) {
            int resistorTier = ResistorNodeItem.findTier(targetPlayer);
            if (resistorTier != -1) {
                damage *= (1.0F - ResistorNodeItem.DRONE_REDUCTION[resistorTier]);
            }
        }
        return damage;
    }

    /** Hovers over the owner's left/right side, rotating with their facing so left/right stays
     *  visually consistent as they turn. Public so a freshly spawned drone can be snapped into
     *  place instead of sitting at the world origin for one frame. */
    public void repositionOnOwner(Entity owner) {
        double yawRad = Math.toRadians(owner.getYRot());
        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);
        double x = owner.getX() + rightX * side * HOVER_SIDE_OFFSET;
        double y = owner.getY() + owner.getBbHeight() + HOVER_HEIGHT_OFFSET;
        double z = owner.getZ() + rightZ * side * HOVER_SIDE_OFFSET;
        this.setPos(x, y, z);
    }

    @Nullable
    private LivingEntity findNearestTarget(List<LivingEntity> candidates) {
        // Filtered to LivingEntity, so other drones (plain Entity) can never be candidates.
        LivingEntity nearest = null;
        double nearestDistSq = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            double distSq = candidate.distanceToSqr(this);
            if (distSq < nearestDistSq) {
                nearestDistSq = distSq;
                nearest = candidate;
            }
        }
        return nearest;
    }

    /** Living entity within TARGET_RANGE most aligned with the OWNER's aim (>= AIM_MIN_DOT),
     *  i.e. what the player is looking at. Player owners only; null otherwise. */
    @Nullable
    private LivingEntity findAimTarget(Entity owner, List<LivingEntity> candidates) {
        if (!(owner instanceof Player player)) return null;

        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getViewVector(1.0F);
        LivingEntity best = null;
        double bestDot = AIM_MIN_DOT;
        for (LivingEntity candidate : candidates) {
            Vec3 toCandidate = candidate.getEyePosition().subtract(eyePos);
            if (toCandidate.lengthSqr() < 1.0E-4) continue;
            double dot = toCandidate.normalize().dot(lookVec);
            if (dot > bestDot) {
                bestDot = dot;
                best = candidate;
            }
        }
        return best;
    }

    private DamageSource damageSourceFor(@Nullable Entity owner) {
        if (owner instanceof Player player) {
            return level().damageSources().playerAttack(player);
        }
        return level().damageSources().generic();
    }

    // Persisted so a chunk reload does not reset the drone's lifetime or its owner.
    @Override
    protected void readAdditionalSaveData(net.minecraft.nbt.CompoundTag compound) {
        lifeTicks = compound.getInt("LifeTicks");
        fireCooldown = compound.getInt("FireCooldown");
        damageMultiplier = compound.contains("DamageMultiplier") ? compound.getDouble("DamageMultiplier") : 1.0;
        speedPercent = compound.getInt("SpeedPercent");
        side = compound.contains("Side") ? compound.getInt("Side") : 1;
        if (compound.hasUUID("Owner")) ownerUuid = compound.getUUID("Owner");
    }

    @Override
    protected void addAdditionalSaveData(net.minecraft.nbt.CompoundTag compound) {
        compound.putInt("LifeTicks", lifeTicks);
        compound.putInt("FireCooldown", fireCooldown);
        compound.putDouble("DamageMultiplier", damageMultiplier);
        compound.putInt("SpeedPercent", speedPercent);
        compound.putInt("Side", side);
        if (ownerUuid != null) compound.putUUID("Owner", ownerUuid);
    }
}
