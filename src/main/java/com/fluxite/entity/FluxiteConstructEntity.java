package com.fluxite.entity;

import com.fluxite.config.DysonConfig;
import com.fluxite.registry.ModDamageTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.BossEvent;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.EnumSet;
import java.util.Locale;

/** Hostile humanoid boss-like mob. Fires paired hand lasers and a charged heavy beam, and sheds
 *  one of its 16 "damage*" armour bones for every sixteenth of max health it has lost.
 *  Animations are procedural (FluxiteConstructModel); beams are drawn by the renderer. */
public class FluxiteConstructEntity extends Monster implements GeoEntity {

    public static final int DAMAGE_BONE_COUNT = 16;

    public static final int STATE_IDLE = 0;
    public static final int STATE_HAND_CHARGE = 1;
    public static final int STATE_HAND_FIRE = 2;
    public static final int STATE_BIG_CHARGE = 3;
    public static final int STATE_BIG_FIRE = 4;
    public static final int STATE_DASH = 5;
    public static final int STATE_MELEE = 6;

    public static final int DASH_COOLDOWN = 200; // 10 s
    public static final int DASH_WINDUP_TICKS = 6;
    private static final int DASH_TICKS = 8;
    private static final double DASH_SPEED = 1.1; // blocks per tick

    public static final int MELEE_COOLDOWN = 30; // 1.5 s
    public static final int MELEE_WINDUP_TICKS = 6;
    public static final int MELEE_SWING_TICKS = 4;
    public static final int MELEE_TICKS = 12;
    public static final float MELEE_DAMAGE = 18.0F;
    public static final double MELEE_RANGE = 4.0;
    private static final float SWORD_LENGTH = 1.9F;

    public static final float HAND_DAMAGE = 10.0F;
    public static final float BIG_DAMAGE = 50.0F;
    public static final int HAND_COOLDOWN = 40;   // 2 s, shot to shot
    public static final int BIG_COOLDOWN = 400;   // 20 s after firing
    public static final int HAND_CHARGE_TICKS = 10;
    public static final int HAND_FIRE_TICKS = 6;
    public static final int BIG_CHARGE_TICKS = 40;
    public static final int BIG_FIRE_TICKS = 16;
    /** The aim stops tracking this many ticks before the shot, so it can be dodged. */
    private static final int HAND_AIM_LOCK = 3;
    private static final int BIG_AIM_LOCK = 10;
    private static final double ATTACK_RANGE = 24.0;
    private static final double BEAM_LENGTH = 32.0;
    private static final int REGEN_INTERVAL = 120; // 1 health per 6 s = 10 per minute
    private static final int JET_COOLDOWN = 40;
    private static final int MAX_JET_TICKS = 160;
    private static final double JET_CLIMB_SPEED = 0.35; // blocks per tick
    private static final double JET_MOVE_SPEED = 0.3;

    private static final EntityDataAccessor<Integer> DAMAGE_MASK =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ATTACK_STATE =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.INT);
    /** Beam end relative to the entity's position (relative keeps float precision far from spawn). */
    private static final EntityDataAccessor<Vector3f> AIM_OFFSET =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.VECTOR3);

    private static final EntityDataAccessor<Boolean> METEOR =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> JETTING =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.BOOLEAN);
    private static final double METEOR_SPEED = 1.6; // blocks per tick
    private static final double IMPACT_RADIUS = 8.0;
    private static final float IMPACT_DAMAGE = 6.0F;
    private static final byte IMPACT_EVENT = 100;

    /** 1 = v1.00; every level is 10% stronger than the one before. */
    private static final EntityDataAccessor<Integer> CONSTRUCT_LEVEL =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.INT);

    private final ServerBossEvent bossEvent = new ServerBossEvent(
            bossName(Component.translatable("entity.fluxite.fluxite_construct")),
            BossEvent.BossBarColor.BLUE, BossEvent.BossBarOverlay.PROGRESS);
    private int meteorTicks;
    /** Client only: when it hit the ground, for the landing crouch. */
    private int landedTick = -1000;
    private Vec3 targetVelocity = Vec3.ZERO;
    private Vec3 lastTargetPos = Vec3.ZERO;
    private int trackedTargetId = -1;
    private double leadFactor = 0.75;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    /** tickCount when the current attack state began, on whichever side is reading it. */
    private int stateStartTick;
    private int handCooldown = 20;
    private int meleeCooldown = 0;
    private int dashCooldown = 60;
    private int bigCooldown = 200; // first heavy beam no sooner than 10 s after spawning
    private int jetCooldown = 0;
    private int jetTicks;
    private int regenTimer;
    private boolean meleeHitDone;

    public FluxiteConstructEntity(EntityType<? extends FluxiteConstructEntity> type, Level level) {
        super(type, level);
        this.xpReward = 50;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 320.0)
                .add(Attributes.MOVEMENT_SPEED, 0.28)
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.6);
    }

    /** Jet-assisted jump clears roughly three blocks instead of one. */
    @Override
    protected float getJumpPower() {
        return 0.72F;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        MobSpawnType spawnType, @Nullable SpawnGroupData data) {
        AttributeInstance health = getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(DysonConfig.constructHealth() * getPower());
            setHealth(getMaxHealth());
        }
        return super.finalizeSpawn(level, difficulty, spawnType, data);
    }

    public int getConstructLevel() {
        return entityData.get(CONSTRUCT_LEVEL);
    }

    /** Set before finalizeSpawn, which sizes the health pool from it. */
    public void setConstructLevel(int constructLevel) {
        entityData.set(CONSTRUCT_LEVEL, Math.max(1, constructLevel));
        bossEvent.setName(bossName(getDisplayName()));
    }

    /** Health and damage multiplier, rounded to the two decimals shown in the name. */
    public double getPower() {
        return Math.round(Math.pow(1.1, getConstructLevel() - 1) * 100.0) / 100.0;
    }

    @Override
    protected Component getTypeName() {
        return super.getTypeName().copy().append(String.format(Locale.ROOT, " v%.2f", getPower()));
    }

    /** Vanilla caps max health (1024), so any health beyond the cap becomes damage reduction. */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        double wanted = DysonConfig.constructHealth() * getPower();
        if (wanted > getMaxHealth() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            amount *= (float) (getMaxHealth() / wanted);
        }
        super.actuallyHurt(source, amount);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new LaserAttackGoal());
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DAMAGE_MASK, 0);
        builder.define(ATTACK_STATE, STATE_IDLE);
        builder.define(AIM_OFFSET, new Vector3f(0, 0, 1));
        builder.define(METEOR, false);
        builder.define(JETTING, false);
        builder.define(CONSTRUCT_LEVEL, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ATTACK_STATE.equals(key)) {
            stateStartTick = tickCount;
        }
    }

    public int getDamageMask() {
        return entityData.get(DAMAGE_MASK);
    }

    public int getAttackState() {
        return entityData.get(ATTACK_STATE);
    }

    public float getStateTime(float partialTick) {
        return tickCount - stateStartTick + partialTick;
    }

    public Vec3 getAimOffset() {
        Vector3f v = entityData.get(AIM_OFFSET);
        return new Vec3(v.x(), v.y(), v.z());
    }

    public boolean isJetting() {
        return entityData.get(JETTING);
    }

    /** Arm pitch during the sideways laser-sword slash; shared by the model and sword renderer. */
    public float getMeleeArmAngle(float partialTick) {
        float time = getStateTime(partialTick);
        float wind = Mth.clamp(time / MELEE_WINDUP_TICKS, 0.0F, 1.0F);
        float eased = 1.0F - (1.0F - wind) * (1.0F - wind);
        return Mth.lerp(eased, 0.15F, 1.5F);
    }

    /** Horizontal sweep of the slash: negative winds to the right, positive slashes left. */
    public float getMeleeSweep(float partialTick) {
        float time = getStateTime(partialTick);
        if (time <= MELEE_WINDUP_TICKS) {
            float wind = Mth.clamp(time / MELEE_WINDUP_TICKS, 0.0F, 1.0F);
            float eased = 1.0F - (1.0F - wind) * (1.0F - wind);
            return Mth.lerp(eased, 0.0F, -1.15F);
        }
        float swing = Mth.clamp((time - MELEE_WINDUP_TICKS) / MELEE_SWING_TICKS, 0.0F, 1.0F);
        return Mth.lerp(swing * swing, -1.15F, 1.05F);
    }

    /** Visible blade length, growing out of the hand then retracting after the swing. */
    public float getMeleeBladeLength(float partialTick) {
        float time = getStateTime(partialTick);
        float appear = Mth.clamp(time / 3.0F, 0.0F, 1.0F);
        float fade = Mth.clamp((MELEE_TICKS - time) / 2.0F, 0.0F, 1.0F);
        return SWORD_LENGTH * appear * fade;
    }

    private void setAttackState(int state) {
        entityData.set(ATTACK_STATE, state);
        stateStartTick = tickCount;
    }

    private Vec3 shoulderCentre() {
        return position().add(0, 22.0 / 16.0, 0);
    }

    @Override
    public void tick() {
        super.tick();
        if (getAttackState() != STATE_IDLE) {
            // Square the whole body to the aim on both sides so the hands line up with the beams.
            Vec3 aim = getAimOffset();
            float yaw = (float) (Mth.atan2(aim.z, aim.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
        }
        if (!level().isClientSide) {
            updateDamageBones();
            bossEvent.setProgress(Mth.clamp(getHealth() / getMaxHealth(), 0.0F, 1.0F));
            if (getHealth() < getMaxHealth() && ++regenTimer >= REGEN_INTERVAL) {
                regenTimer = 0;
                heal(1.0F);
            } else if (getHealth() >= getMaxHealth()) {
                regenTimer = 0;
            }
        } else if (isMeteor()) {
            for (int i = 0; i < 6; i++) {
                level().addAlwaysVisibleParticle(i < 3 ? ParticleTypes.FLAME : ParticleTypes.LARGE_SMOKE, true,
                        getRandomX(1.5), getY() + 1 + random.nextDouble() * 2.5, getRandomZ(1.5), 0, 0.1, 0);
            }
        }
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (handCooldown > 0) handCooldown--;
        if (meleeCooldown > 0) meleeCooldown--;
        if (bigCooldown > 0) bigCooldown--;
        if (dashCooldown > 0) dashCooldown--;
        if (jetCooldown > 0) jetCooldown--;
        tickJet();
        trackTargetMotion();
    }

    /** One random bone goes per sixteenth of max health lost; healing brings them back. */
    private void updateDamageBones() {
        float lost = getMaxHealth() - Math.max(getHealth(), 0.0F);
        int wanted = Mth.clamp((int) Math.floor(lost * DAMAGE_BONE_COUNT / getMaxHealth() + 1.0E-4F),
                0, DAMAGE_BONE_COUNT);
        int mask = getDamageMask();
        int current = Integer.bitCount(mask);
        if (current == wanted) return;
        while (current != wanted) {
            boolean removing = current < wanted;
            int choices = removing ? DAMAGE_BONE_COUNT - current : current;
            int pick = random.nextInt(choices);
            for (int i = 0; i < DAMAGE_BONE_COUNT; i++) {
                boolean off = (mask & (1 << i)) != 0;
                if (off != removing && pick-- == 0) {
                    mask ^= 1 << i;
                    break;
                }
            }
            current += removing ? 1 : -1;
        }
        entityData.set(DAMAGE_MASK, mask);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("DamageMask", getDamageMask());
        tag.putBoolean("Meteor", isMeteor());
        tag.putInt("ConstructLevel", getConstructLevel());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(CONSTRUCT_LEVEL, Math.max(1, tag.getInt("ConstructLevel")));
        entityData.set(DAMAGE_MASK, tag.getInt("DamageMask"));
        entityData.set(METEOR, tag.getBoolean("Meteor"));
        bossEvent.setName(bossName(getDisplayName()));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.IRON_GOLEM_DEATH;
    }

    /** Smoothed horizontal velocity of the current target, measured from its positions because a
     *  player's server-side movement vector is unreliable. */
    private void trackTargetMotion() {
        LivingEntity target = getTarget();
        if (target == null) {
            trackedTargetId = -1;
            return;
        }
        Vec3 position = target.position();
        Vec3 step = position.subtract(lastTargetPos).multiply(1, 0, 1);
        if (target.getId() != trackedTargetId || step.lengthSqr() > 4.0) {
            targetVelocity = Vec3.ZERO; // new target or teleport
        } else {
            targetVelocity = targetVelocity.scale(0.5).add(step.scale(0.5));
        }
        trackedTargetId = target.getId();
        lastTargetPos = position;
    }

    /** @param leadTicks ticks between the last aim update and the shot */
    private void aimAt(LivingEntity target, int leadTicks) {
        Vec3 from = shoulderCentre();
        Vec3 lead = targetVelocity.scale(leadTicks * leadFactor);
        Vec3 dir = target.getBoundingBox().getCenter().add(lead).subtract(from).normalize();
        Vec3 offset = from.add(dir.scale(BEAM_LENGTH)).subtract(position());
        entityData.set(AIM_OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
    }

    /** Traces the locked aim, stops at blocks, damages everything in the beam and shortens the
     *  synced end point to where it stopped. */
    private void fireBeam(float damage, double radius) {
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 from = shoulderCentre();
        Vec3 end = position().add(getAimOffset());
        HitResult block = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getLocation();
        }
        Vec3 offset = end.subtract(position());
        entityData.set(AIM_OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));

        DamageSource source = ModDamageTypes.constructLaser(level, this);
        AABB search = new AABB(from, end).inflate(radius + 1.0);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, search,
                e -> e != this && e.isAlive() && !(e instanceof FluxiteConstructEntity))) {
            AABB box = victim.getBoundingBox().inflate(radius);
            if (box.contains(from) || box.clip(from, end).isPresent()) {
                victim.hurt(source, (float) (damage * getPower()));
            }
        }
    }

    // ---- Boss bar ----

    private static Component bossName(Component name) {
        return Component.translatable("fluxite.boss.construct", name);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.setName(bossName(getDisplayName()));
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        bossEvent.setName(bossName(getDisplayName()));
    }

    // ---- Meteor arrival: falls straight down, lands hard, breaks nothing ----

    public void startMeteor() {
        entityData.set(METEOR, true);
    }

    public boolean isMeteor() {
        return entityData.get(METEOR);
    }

    public float getLandingTime(float partialTick) {
        return tickCount - landedTick + partialTick;
    }

    @Override
    protected boolean isImmobile() {
        return isMeteor() || super.isImmobile();
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        if (!source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (isMeteor() || source.is(DamageTypeTags.IS_FALL)
                    || source.is(DamageTypeTags.IS_DROWNING) || source.is(DamageTypes.LAVA)) {
                return true;
            }
        }
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return effect.getEffect().value() != MobEffects.POISON.value() && super.canBeAffected(effect);
    }

    @Override
    public boolean causeFallDamage(float fallDistance, float multiplier, DamageSource source) {
        return false;
    }

    private void startJet() {
        jetTicks = MAX_JET_TICKS;
        entityData.set(JETTING, true);
        getNavigation().stop();
        playSound(SoundEvents.PHANTOM_SWOOP, 1.5F, 0.7F);
    }

    private void stopJet() {
        if (!isJetting()) return;
        entityData.set(JETTING, false);
        jetTicks = 0;
        jetCooldown = JET_COOLDOWN;
        setDeltaMovement(getDeltaMovement().scale(0.2));
    }

    private void tickJet() {
        if (!isJetting()) return;
        LivingEntity target = getTarget();
        if (--jetTicks <= 0 || target == null || !target.isAlive()) {
            stopJet();
            return;
        }
        double dy = target.getY() - getY();
        double horizSqr = target.position().subtract(position()).multiply(1, 0, 1).lengthSqr();
        if ((dy <= 0.0 && horizSqr <= 1.8 * 1.8) || (onGround() && dy <= 0.6)) {
            stopJet();
        }
    }

    private void jetTravel() {
        if (level().isClientSide) return;
        LivingEntity target = getTarget();
        Vec3 flat = Vec3.ZERO;
        double vy = 0.0;
        if (target != null) {
            Vec3 to = target.position().subtract(position());
            Vec3 horizontal = new Vec3(to.x, 0, to.z);
            if (horizontal.lengthSqr() > 1.0E-4) flat = horizontal.normalize().scale(JET_MOVE_SPEED);
            if (to.y > -0.2) {
                vy = JET_CLIMB_SPEED;
            } else if (to.y < -2.0) {
                vy = -0.15;
            }
        }
        setDeltaMovement(flat.x, vy, flat.z);
        move(MoverType.SELF, getDeltaMovement());
        hasImpulse = true;
    }

    @Override
    public void travel(Vec3 input) {
        if (!isMeteor()) {
            if (isJetting()) {
                jetTravel();
                return;
            }
            super.travel(input);
            return;
        }
        if (level().isClientSide) return;
        setDeltaMovement(0, -METEOR_SPEED, 0);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround() || isInWater() || ++meteorTicks > 200) {
            impact();
        }
    }

    private void impact() {
        entityData.set(METEOR, false);
        setDeltaMovement(Vec3.ZERO);
        resetFallDistance();
        if (!(level() instanceof ServerLevel level)) return;

        BlockState ground = level.getBlockState(blockPosition().below());
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, getX(), getY() + 0.5, getZ(), 1, 0, 0, 0, 0);
        for (int i = 0; i < 48; i++) {
            double angle = Math.PI * 2 * i / 48;
            for (double r = 1.5; r <= 4.5; r += 1.5) {
                double x = getX() + Math.cos(angle) * r;
                double z = getZ() + Math.sin(angle) * r;
                if (!ground.isAir()) {
                    level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                            x, getY() + 0.1, z, 4, 0.2, 0.1, 0.2, 0.15);
                }
                if (r > 4) level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, x, getY() + 0.2, z, 1, 0.1, 0.05, 0.1, 0.02);
            }
        }
        playSound(SoundEvents.LIGHTNING_BOLT_THUNDER, 4.0F, 0.6F);
        playSound(SoundEvents.DRAGON_FIREBALL_EXPLODE, 4.0F, 0.5F);
        playSound(SoundEvents.ANVIL_LAND, 3.0F, 0.5F);

        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(IMPACT_RADIUS),
                e -> e != this && e.isAlive())) {
            double distance = victim.distanceTo(this);
            if (distance > IMPACT_RADIUS) continue;
            float strength = (float) (1.0 - distance / IMPACT_RADIUS);
            if (!victim.hurt(damageSources().mobAttack(this), (float) (IMPACT_DAMAGE * strength * getPower()))) continue;
            Vec3 away = victim.position().subtract(position()).multiply(1, 0, 1).normalize();
            victim.setDeltaMovement(away.x * 1.4 * strength, 0.3 + 0.5 * strength, away.z * 1.4 * strength);
            victim.hurtMarked = true;
        }
        level.broadcastEntityEvent(this, IMPACT_EVENT);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == IMPACT_EVENT) {
            landedTick = tickCount;
            com.fluxite.client.ConstructImpactShake.shake(this);
            return;
        }
        super.handleEntityEvent(id);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192.0 * 192.0;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        // Posed procedurally in FluxiteConstructModel.
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Chases to range, then runs the hand-laser and heavy-beam cycles. */
    private final class LaserAttackGoal extends Goal {

        LaserAttackGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = getTarget();
            return target != null && target.isAlive() && canAttack(target);
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            setAttackState(STATE_IDLE);
            getNavigation().stop();
        }

        @Override
        public void tick() {
            LivingEntity target = getTarget();
            if (target == null) return;
            int state = getAttackState();
            int time = (int) getStateTime(0);

            if (state == STATE_IDLE) {
                getLookControl().setLookAt(target, 30.0F, 30.0F);
                if (isJetting()) {
                    getNavigation().stop();
                    return;
                }
                boolean sees = getSensing().hasLineOfSight(target);
                double distance = distanceTo(target);
                double height = target.getY() - getY();
                if (jetCooldown <= 0 && onGround() && distance < 30.0
                        && height > 0.75 && height < 32.0) {
                    startJet();
                    return;
                }
                if (!sees || distance > 10.0) {
                    getNavigation().moveTo(target, 1.0);
                } else {
                    getNavigation().stop();
                }
                if (!sees || distance > ATTACK_RANGE) return;
                if (bigCooldown <= 0) {
                    bigCooldown = BIG_CHARGE_TICKS + BIG_COOLDOWN;
                    begin(STATE_BIG_CHARGE, target);
                    playSound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 2.0F, 0.6F);
                } else if (meleeCooldown <= 0 && distance <= MELEE_RANGE) {
                    meleeCooldown = MELEE_COOLDOWN;
                    beginMelee(target);
                } else if (dashCooldown <= 0 && onGround()) {
                    dashCooldown = DASH_COOLDOWN;
                    beginDash(target);
                    playSound(SoundEvents.PHANTOM_SWOOP, 1.5F, 0.7F);
                } else if (handCooldown <= 0) {
                    handCooldown = HAND_COOLDOWN;
                    begin(STATE_HAND_CHARGE, target);
                }
                return;
            }

            getNavigation().stop();
            switch (state) {
                case STATE_HAND_CHARGE -> {
                    if (time < HAND_CHARGE_TICKS - HAND_AIM_LOCK) aimAt(target, HAND_AIM_LOCK + 1);
                    if (time >= HAND_CHARGE_TICKS) {
                        setAttackState(STATE_HAND_FIRE);
                        fireBeam(HAND_DAMAGE, 0.1);
                        playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 1.8F);
                    }
                }
                case STATE_BIG_CHARGE -> {
                    if (time < BIG_CHARGE_TICKS - BIG_AIM_LOCK) aimAt(target, BIG_AIM_LOCK + 1);
                    if (time >= BIG_CHARGE_TICKS) {
                        setAttackState(STATE_BIG_FIRE);
                        fireBeam(BIG_DAMAGE, 0.6);
                        playSound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.8F);
                    }
                }
                case STATE_DASH -> {
                    if (time >= DASH_WINDUP_TICKS + DASH_TICKS) {
                        setDeltaMovement(getDeltaMovement().multiply(0.2, 1.0, 0.2));
                        setAttackState(STATE_IDLE);
                    } else if (time >= DASH_WINDUP_TICKS) {
                        Vec3 dir = getAimOffset().multiply(1, 0, 1).normalize();
                        // Pull up rather than overshooting a target that is right in front.
                        boolean arrived = distanceTo(target) < 2.5
                                && target.position().subtract(position()).dot(dir) > 0;
                        double speed = arrived ? 0.0 : DASH_SPEED;
                        double up = horizontalCollision && onGround() ? 0.5 : getDeltaMovement().y;
                        setDeltaMovement(dir.x * speed, up, dir.z * speed);
                        hasImpulse = true;
                    }
                }
                case STATE_MELEE -> {
                    if (time >= MELEE_TICKS) {
                        setAttackState(STATE_IDLE);
                    } else if (!meleeHitDone && time >= MELEE_WINDUP_TICKS) {
                        meleeHitDone = true;
                        meleeHit();
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.7F);
                    }
                }
                case STATE_HAND_FIRE -> {
                    if (time >= HAND_FIRE_TICKS) setAttackState(STATE_IDLE);
                }
                default -> {
                    if (time >= BIG_FIRE_TICKS) setAttackState(STATE_IDLE);
                }
            }
        }

        /** Closes in on a distant target; side-steps one that is already close. */
        private void beginDash(LivingEntity target) {
            getNavigation().stop();
            Vec3 toTarget = target.position().subtract(position()).multiply(1, 0, 1).normalize();
            Vec3 dir = toTarget;
            if (distanceTo(target) < 6.0) {
                double side = random.nextBoolean() ? 1 : -1;
                dir = new Vec3(-toTarget.z * side, 0, toTarget.x * side);
            }
            Vec3 offset = dir.scale(BEAM_LENGTH).add(0, 22.0 / 16.0, 0);
            entityData.set(AIM_OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
            setAttackState(STATE_DASH);
        }

        private void beginMelee(LivingEntity target) {
            getNavigation().stop();
            Vec3 dir = target.position().subtract(position()).multiply(1, 0, 1);
            if (dir.lengthSqr() < 1.0E-4) {
                float yaw = yBodyRot * Mth.DEG_TO_RAD;
                dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            }
            dir = dir.normalize();
            Vec3 offset = dir.scale(BEAM_LENGTH).add(0, 22.0 / 16.0, 0);
            entityData.set(AIM_OFFSET, new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
            meleeHitDone = false;
            setAttackState(STATE_MELEE);
        }

        private void meleeHit() {
            if (!(level() instanceof ServerLevel server)) return;
            float yaw = yBodyRot * Mth.DEG_TO_RAD;
            Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
            float damage = (float) (MELEE_DAMAGE * getPower());
            for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class,
                    getBoundingBox().inflate(MELEE_RANGE, 2.2, MELEE_RANGE),
                    e -> e != FluxiteConstructEntity.this && e.isAlive()
                            && !(e instanceof FluxiteConstructEntity))) {
                Vec3 to = victim.position().subtract(position());
                double flat = Math.sqrt(to.x * to.x + to.z * to.z);
                if (flat > MELEE_RANGE + victim.getBbWidth() * 0.5) continue;
                if (Math.abs(to.y) > 2.2) continue;
                if (flat > 0.1 && (to.x * forward.x + to.z * forward.z) / flat < 0.1) continue;
                if (!victim.hurt(damageSources().mobAttack(FluxiteConstructEntity.this), damage)) continue;
                Vec3 push = flat > 0.1 ? new Vec3(to.x / flat, 0, to.z / flat) : forward;
                victim.setDeltaMovement(victim.getDeltaMovement().add(push.x * 0.5, 0.25, push.z * 0.5));
                victim.hurtMarked = true;
            }
        }

        private void begin(int state, LivingEntity target) {
            getNavigation().stop();
            // Varies per shot, so a steady strafe is usually, but not always, caught.
            leadFactor = 0.35 + random.nextDouble() * 0.75;
            aimAt(target, (state == STATE_BIG_CHARGE ? BIG_AIM_LOCK : HAND_AIM_LOCK) + 1);
            setAttackState(state);
        }
    }
}
