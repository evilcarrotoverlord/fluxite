package com.fluxite.entity;

import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import java.util.UUID;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.resources.ResourceLocation;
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

    public static final int STATE_ROAR = 7;
    public static final int ROAR_TICKS = 30;
    /** Second phase only: the left hand's follow-up shot, and the sweeping heavy beam. */
    public static final int STATE_HAND_FIRE_LEFT = 8;
    public static final int STATE_SWEEP = 9;
    public static final int SWEEP_TICKS = 26;
    private static final float SWEEP_HALF_ARC = 1.1F; // radians either side of the locked aim
    private static final EntityDataAccessor<Boolean> SWEEP_REVERSE =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.BOOLEAN);
    private final Set<UUID> sweepHits = new HashSet<>();

    /** Last stand below 5% health: fly up and rain lasers. Times are real ticks. */
    public static final int STATE_BARRAGE = 10;
    public static final int BARRAGE_RISE_TICKS = 30;
    private static final int BARRAGE_LAST_STRIKE = 115;
    private static final int BARRAGE_TICKS = 150;
    public static final int STRIKE_WARN_TICKS = 12;
    public static final int STRIKE_BEAM_TICKS = 6;
    private static final int BARRAGE_COOLDOWN = 2400; // two minutes
    private static final float BARRAGE_DAMAGE = 12.0F;
    private static final float BARRAGE_HEIGHT = 7.0F;
    private static final EntityDataAccessor<CompoundTag> STRIKES =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private int barrageCooldown;
    private int strikeCount;
    private double barrageTopY;
    /** Movement and attack speed multiplier in the second phase. */
    private static final float FERAL_SPEED = 1.2F;
    private static final ResourceLocation FERAL_SPEED_ID =
            ResourceLocation.fromNamespaceAndPath("fluxite", "construct_feral_speed");
    private static final EntityDataAccessor<Boolean> FERAL =
            SynchedEntityData.defineId(FluxiteConstructEntity.class, EntityDataSerializers.BOOLEAN);
    private boolean meleeStepDone;

    public static final int DASH_COOLDOWN = 200; // 10 s
    public static final int DASH_WINDUP_TICKS = 6;
    private static final int DASH_TICKS = 8;
    private static final double DASH_SPEED = 1.1; // blocks per tick

    public static final int MELEE_COOLDOWN = 30; // 1.5 s
    public static final int MELEE_WINDUP_TICKS = 6;
    public static final int MELEE_SWING_TICKS = 4;
    public static final int MELEE_TICKS = 15;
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
    /** Crouch before the thrusters kick in. */
    public static final int JET_WINDUP_TICKS = 4;
    private static final double JET_CLIMB_SPEED = 0.95; // blocks per tick, at full thrust
    private static final double JET_MOVE_SPEED = 0.55;
    private int jetStartTick;
    private double jetStartY;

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
    private Vec3 landedPos = Vec3.ZERO;
    /** Server: dropping out of the barrage, so the touchdown gets the landing effect. */
    private boolean barrageFalling;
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
        builder.define(FERAL, false);
        builder.define(STRIKES, new CompoundTag());
        builder.define(SWEEP_REVERSE, false);
        builder.define(JETTING, false);
        builder.define(CONSTRUCT_LEVEL, 1);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (ATTACK_STATE.equals(key)) {
            stateStartTick = tickCount;
        }
        if (JETTING.equals(key) && entityData.get(JETTING)) {
            jetStartTick = tickCount;
            jetStartY = getY();
        }
    }

    public int getDamageMask() {
        return entityData.get(DAMAGE_MASK);
    }

    public int getAttackState() {
        return entityData.get(ATTACK_STATE);
    }

    public float getStateTime(float partialTick) {
        return (tickCount - stateStartTick + partialTick) * speedFactor();
    }

    /** True from half health onwards; never reverts, even if it regenerates. */
    public boolean isFeral() {
        return entityData.get(FERAL);
    }

    private float speedFactor() {
        return isFeral() ? FERAL_SPEED : 1.0F;
    }

    /** Unscaled time since the current state began. */
    public float getBarrageTime(float partialTick) {
        return tickCount - stateStartTick + partialTick;
    }

    /** Active strikes: world position "x", "y", "z" and the barrage time "t" each was marked. */
    public ListTag getStrikes() {
        return entityData.get(STRIKES).getList("s", Tag.TAG_COMPOUND);
    }

    private void tickBarrage() {
        if (barrageCooldown > 0) barrageCooldown--;
        LivingEntity target = getTarget();
        if (getAttackState() != STATE_BARRAGE) {
            if (barrageCooldown == 0 && isFeral() && getAttackState() == STATE_IDLE && !isJetting()
                    && !isMeteor() && getHealth() > 0 && getHealth() < getMaxHealth() * 0.05F
                    && target != null && target.isAlive()) {
                barrageCooldown = BARRAGE_COOLDOWN;
                strikeCount = 0;
                barrageTopY = getY() + BARRAGE_HEIGHT;
                entityData.set(STRIKES, new CompoundTag());
                getNavigation().stop();
                aimAt(target, 0);
                setAttackState(STATE_BARRAGE);
                playSound(SoundEvents.WARDEN_ROAR, 4.0F, 0.8F);
            }
            return;
        }
        int time = (int) getBarrageTime(0);
        if (target == null || !target.isAlive() || time >= BARRAGE_TICKS) {
            entityData.set(STRIKES, new CompoundTag());
            setAttackState(STATE_IDLE);
            barrageFalling = true;
            return;
        }
        aimAt(target, 0);

        ListTag strikes = new ListTag();
        boolean changed = false;
        for (Tag entry : getStrikes()) {
            CompoundTag strike = (CompoundTag) entry;
            int age = time - strike.getInt("t");
            if (age == STRIKE_WARN_TICKS) {
                fireStrike(new Vec3(strike.getDouble("x"), strike.getDouble("y"), strike.getDouble("z")));
            }
            if (age < STRIKE_WARN_TICKS + STRIKE_BEAM_TICKS) strikes.add(strike.copy());
            else changed = true;
        }
        if (time >= BARRAGE_RISE_TICKS && time <= BARRAGE_LAST_STRIKE && time % 3 == 0) {
            // Every third strike leads the target; the rest scatter around it.
            Vec3 point = target.position();
            if (strikeCount++ % 3 == 0) {
                point = point.add(targetVelocity.x * 8, 0, targetVelocity.z * 8);
            } else {
                point = point.add((random.nextDouble() - 0.5) * 11, 0, (random.nextDouble() - 0.5) * 11);
            }
            HitResult floor = level().clip(new ClipContext(point.add(0, 2, 0), point.add(0, -8, 0),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (floor.getType() != HitResult.Type.MISS) point = floor.getLocation();
            CompoundTag strike = new CompoundTag();
            strike.putDouble("x", point.x);
            strike.putDouble("y", point.y);
            strike.putDouble("z", point.z);
            strike.putInt("t", time);
            strikes.add(strike);
            changed = true;
        }
        if (changed) {
            CompoundTag tag = new CompoundTag();
            tag.put("s", strikes);
            entityData.set(STRIKES, tag);
        }
    }

    /** A beam to the marked spot with a small blast. Blocks in the way stop it, so cover works. */
    private void fireStrike(Vec3 point) {
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 from = shoulderCentre();
        HitResult block = level.clip(new ClipContext(from, point, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        Vec3 end = block.getType() == HitResult.Type.MISS ? point : block.getLocation();
        DamageSource source = ModDamageTypes.constructLaser(level, this);
        playSound(SoundEvents.BLAZE_SHOOT, 1.2F, 1.7F);
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                new AABB(from, end).inflate(2.0),
                e -> e != this && e.isAlive() && !(e instanceof FluxiteConstructEntity))) {
            AABB box = victim.getBoundingBox();
            if (box.inflate(0.25).clip(from, end).isPresent() || box.inflate(1.3).contains(end)) {
                victim.hurt(source, (float) (BARRAGE_DAMAGE * getPower()));
            }
        }
    }

    /** Climbs, hangs in the air for the barrage, then gravity takes it back down. */
    private void barrageTravel() {
        if (level().isClientSide) return;
        double vy = getBarrageTime(0) < BARRAGE_RISE_TICKS
                ? Mth.clamp((barrageTopY - getY()) * 0.15, 0.0, 0.8) : 0.0;
        setDeltaMovement(0, vy, 0);
        move(MoverType.SELF, getDeltaMovement());
    }

    private void tickPhase() {
        if (!isFeral() && getHealth() <= getMaxHealth() * 0.5F && getHealth() > 0
                && getAttackState() == STATE_IDLE && !isJetting() && !isMeteor()) {
            entityData.set(FERAL, true);
            AttributeInstance speed = getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                speed.addOrReplacePermanentModifier(new AttributeModifier(FERAL_SPEED_ID,
                        FERAL_SPEED - 1.0F, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
            getNavigation().stop();
            float facing = yBodyRot * Mth.DEG_TO_RAD;
            entityData.set(AIM_OFFSET, new Vector3f(-Mth.sin(facing) * 8.0F, 22.0F / 16.0F,
                    Mth.cos(facing) * 8.0F));
            setAttackState(STATE_ROAR);
            playSound(SoundEvents.WARDEN_ROAR, 3.0F, 1.3F);
        } else if (getAttackState() == STATE_ROAR && getStateTime(0) >= ROAR_TICKS) {
            setAttackState(STATE_IDLE);
        }
    }

    public Vec3 getAimOffset() {
        Vector3f v = entityData.get(AIM_OFFSET);
        return new Vec3(v.x(), v.y(), v.z());
    }

    public float getJetTime(float partialTick) {
        return (tickCount - jetStartTick + partialTick) * speedFactor();
    }

    public double getJetStartY() {
        return jetStartY;
    }

    public boolean isJetting() {
        return entityData.get(JETTING);
    }

    /** Progress of the slash at a state time: slightly negative while coiling, 0 to 1 through the cut. */
    public static float meleeProgress(float time) {
        if (time <= MELEE_WINDUP_TICKS) {
            float wind = Mth.clamp(time / MELEE_WINDUP_TICKS, 0.0F, 1.0F);
            return -0.08F * wind * wind;
        }
        float swing = Mth.clamp((time - MELEE_WINDUP_TICKS) / MELEE_SWING_TICKS, 0.0F, 1.0F);
        float rest = 1.0F - swing;
        return -0.08F + 1.08F * (1.0F - rest * rest * rest);
    }

    /** Feral rake progress: the right claw goes first, the left follows as it finishes. */
    public static float clawProgress(float time, boolean left) {
        float start = MELEE_WINDUP_TICKS + (left ? 3 : 0);
        float rest = 1.0F - Mth.clamp((time - start) / 3.0F, 0.0F, 1.0F);
        return 1.0F - rest * rest * rest;
    }

    /** Claw direction: each hand starts high and wide and tears down across the body. */
    public static float clawYaw(float time, boolean left) {
        float yaw = Mth.lerp(clawProgress(time, left), -1.6F, 1.0F);
        return left ? -yaw : yaw;
    }

    public static float clawElevation(float time, boolean left) {
        return Mth.lerp(clawProgress(time, left), 0.9F, -0.8F);
    }

    public static float clawTwist(float time) {
        return -0.7F + 1.4F * clawProgress(time, false) - 1.4F * clawProgress(time, true);
    }

    /** Blade yaw: negative is to the right, positive to the left. */
    public static float meleeYaw(float progress) {
        return Mth.lerp(progress, -1.9F, 1.6F);
    }

    /** Blade elevation: the cut runs from high on the right to low on the left. */
    public static float meleeElevation(float progress) {
        return Mth.lerp(progress, 0.85F, -0.6F);
    }

    /** Waist twist that throws the shoulders into the cut. */
    public static float meleeTwist(float progress) {
        return Mth.lerp(progress, -0.6F, 0.7F);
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
            if (getHealth() < getMaxHealth() && (regenTimer += isFeral() ? 2 : 1) >= REGEN_INTERVAL) {
                regenTimer = 0;
                heal(1.0F);
            } else if (getHealth() >= getMaxHealth()) {
                regenTimer = 0;
            }
        } else if (isJetting() && getJetTime(0) >= JET_WINDUP_TICKS) {
            // Exhaust trail, with a dust burst off the ground on ignition.
            boolean ignition = getJetTime(0) < JET_WINDUP_TICKS + 1;
            for (int i = 0; i < (ignition ? 24 : 3); i++) {
                double dx = (random.nextDouble() - 0.5) * (ignition ? 0.6 : 0.1);
                double dz = (random.nextDouble() - 0.5) * (ignition ? 0.6 : 0.1);
                level().addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.SOUL_FIRE_FLAME,
                        getRandomX(0.5), getY() + 0.1, getRandomZ(0.5), dx, ignition ? 0.03 : -0.3, dz);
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
        // Every fifth tick counts twice, so cooldowns run 20% faster.
        if (isFeral() && tickCount % 5 == 0) {
            handCooldown = Math.max(0, handCooldown - 1);
            meleeCooldown = Math.max(0, meleeCooldown - 1);
            bigCooldown = Math.max(0, bigCooldown - 1);
            dashCooldown = Math.max(0, dashCooldown - 1);
            jetCooldown = Math.max(0, jetCooldown - 1);
        }
        tickPhase();
        tickBarrage();
        if (barrageFalling && onGround()) {
            barrageFalling = false;
            playSound(SoundEvents.DRAGON_FIREBALL_EXPLODE, 3.0F, 0.6F);
            level().broadcastEntityEvent(this, IMPACT_EVENT);
        }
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
        tag.putBoolean("Feral", isFeral());
        tag.putInt("BarrageCooldown", barrageCooldown);
        tag.putInt("ConstructLevel", getConstructLevel());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        barrageCooldown = tag.getInt("BarrageCooldown");
        entityData.set(FERAL, tag.getBoolean("Feral"));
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

    /** Sweep yaw relative to the locked aim at a state time; positive is to the left. */
    public float getSweepAngle(float time) {
        float t = Mth.clamp(time / SWEEP_TICKS, 0.0F, 1.0F);
        float angle = Mth.lerp(t * t * (3.0F - 2.0F * t), -SWEEP_HALF_ARC, SWEEP_HALF_ARC);
        return entityData.get(SWEEP_REVERSE) ? -angle : angle;
    }

    /** Where the sweeping beam ends (relative to the entity), stopped by blocks. Works on both sides. */
    public Vec3 getSweepEnd(float time) {
        Vec3 aim = getAimOffset();
        float angle = getSweepAngle(time);
        double x = aim.x * Mth.cos(angle) + aim.z * Mth.sin(angle);
        double z = aim.z * Mth.cos(angle) - aim.x * Mth.sin(angle);
        Vec3 from = shoulderCentre();
        Vec3 end = position().add(x, aim.y, z);
        HitResult block = level().clip(new ClipContext(from, end, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, this));
        return (block.getType() == HitResult.Type.MISS ? end : block.getLocation()).subtract(position());
    }

    /** Each victim is hit once per sweep. Samples between ticks so nothing slips through a gap. */
    private void sweepDamage(float time) {
        if (!(level() instanceof ServerLevel level)) return;
        Vec3 from = shoulderCentre();
        DamageSource source = ModDamageTypes.constructLaser(level, this);
        for (int step = 0; step < 4; step++) {
            Vec3 end = position().add(getSweepEnd(time - step * 0.3F));
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class,
                    new AABB(from, end).inflate(1.5),
                    e -> e != this && e.isAlive() && !(e instanceof FluxiteConstructEntity))) {
                AABB box = victim.getBoundingBox().inflate(0.45);
                if ((box.contains(from) || box.clip(from, end).isPresent())
                        && sweepHits.add(victim.getUUID())) {
                    victim.hurt(source, (float) (BIG_DAMAGE * 0.7F * getPower()));
                }
            }
        }
    }

    /** Traces the locked aim, stops at blocks, damages everything in the beam and shortens the
     *  synced end point to where it stopped. */
    private void fireBeam(float damage, double radius) {
        fireBeam(damage, radius, false);
    }

    private void fireBeam(float damage, double radius, boolean pierceImmunity) {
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
                if (pierceImmunity) victim.invulnerableTime = 0;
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

    public Vec3 getLandedPos() {
        return landedPos;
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
        playSound(SoundEvents.PHANTOM_SWOOP, 1.5F, 0.6F);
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
        if (getJetTime(0) < JET_WINDUP_TICKS) return;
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
        float thrust = getJetTime(0) - JET_WINDUP_TICKS;
        if (target != null && thrust >= 0) {
            Vec3 to = target.position().subtract(position());
            Vec3 horizontal = new Vec3(to.x, 0, to.z);
            double distance = horizontal.length();
            if (distance > 0.01) {
                flat = horizontal.scale(Math.min(JET_MOVE_SPEED, 0.15 + distance * 0.15) / distance);
                float yaw = (float) (Mth.atan2(to.z, to.x) * Mth.RAD_TO_DEG) - 90.0F;
                setYRot(yaw);
                yBodyRot = yaw;
                yHeadRot = yaw;
            }
            if (to.y > -1.0) {
                // Kicks hard, then eases off just above the target's height.
                double full = Math.min(JET_CLIMB_SPEED, 0.65 + thrust * 0.1);
                vy = Mth.clamp((to.y + 1.0) * 0.3, 0.22, full);
            } else if (to.y < -2.0) {
                vy = -0.25;
            }
        }
        setDeltaMovement(flat.x * speedFactor(), vy * speedFactor(), flat.z * speedFactor());
        move(MoverType.SELF, getDeltaMovement());
        hasImpulse = true;
    }

    @Override
    public void travel(Vec3 input) {
        if (!isMeteor()) {
            if (getAttackState() == STATE_BARRAGE) {
                barrageTravel();
                return;
            }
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
        // Debris and soul fire thrown up and outwards.
        for (int i = 0; i < 90; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            double r = random.nextDouble() * 3.0;
            double x = getX() + Math.cos(angle) * r;
            double z = getZ() + Math.sin(angle) * r;
            if (!ground.isAir()) {
                level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                        x, getY() + 0.2, z, 3, 0.1, 0.6, 0.1, 0.6);
            }
            // A count of zero makes the offsets a velocity.
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, x, getY() + 0.1, z, 0,
                    Math.cos(angle), 0.6 * random.nextDouble(), Math.sin(angle), 0.45);
        }
        level.sendParticles(ParticleTypes.SONIC_BOOM, getX(), getY() + 1.0, getZ(), 1, 0, 0, 0, 0);
        playSound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 0.6F);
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
            landedPos = position();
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
                        fireBeam(isFeral() ? HAND_DAMAGE * 0.7F : HAND_DAMAGE, 0.1);
                        playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 1.8F);
                    }
                }
                case STATE_BIG_CHARGE -> {
                    if (time < BIG_CHARGE_TICKS - BIG_AIM_LOCK) aimAt(target, BIG_AIM_LOCK + 1);
                    if (time >= BIG_CHARGE_TICKS && isFeral()) {
                        sweepHits.clear();
                        setAttackState(STATE_SWEEP);
                        playSound(SoundEvents.WARDEN_SONIC_BOOM, 3.0F, 1.1F);
                    } else if (time >= BIG_CHARGE_TICKS) {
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
                        double speed = arrived ? 0.0 : DASH_SPEED * speedFactor();
                        double up = horizontalCollision && onGround() ? 0.5 : getDeltaMovement().y;
                        setDeltaMovement(dir.x * speed, up, dir.z * speed);
                        hasImpulse = true;
                    }
                }
                case STATE_MELEE -> {
                    if (time >= MELEE_TICKS) {
                        setAttackState(STATE_IDLE);
                    } else if (!meleeStepDone && time >= MELEE_WINDUP_TICKS && distanceTo(target) > 2.0) {
                        meleeStepDone = true;
                        // Step into the cut.
                        Vec3 step = getAimOffset().multiply(1, 0, 1).normalize().scale(isFeral() ? 1.0 : 0.6);
                        setDeltaMovement(step.x, getDeltaMovement().y, step.z);
                        hasImpulse = true;
                    } else if (!meleeHitDone && time > MELEE_WINDUP_TICKS) {
                        meleeHitDone = true;
                        meleeHit();
                        playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 2.0F, 0.7F);
                    }
                }
                case STATE_BARRAGE -> { } // ended by tickBarrage
                case STATE_ROAR -> { } // ended by tickPhase
                case STATE_HAND_FIRE -> {
                    if (time >= HAND_FIRE_TICKS && isFeral()) {
                        // Right hand has fired; snap onto the target again and fire the left.
                        aimAt(target, 1);
                        setAttackState(STATE_HAND_FIRE_LEFT);
                        fireBeam(HAND_DAMAGE * 0.7F, 0.1, true);
                        playSound(SoundEvents.BLAZE_SHOOT, 1.5F, 2.0F);
                    } else if (time >= HAND_FIRE_TICKS) {
                        setAttackState(STATE_IDLE);
                    }
                }
                case STATE_HAND_FIRE_LEFT -> {
                    if (time >= HAND_FIRE_TICKS) setAttackState(STATE_IDLE);
                }
                case STATE_SWEEP -> {
                    if (time >= SWEEP_TICKS) setAttackState(STATE_IDLE);
                    else sweepDamage(getStateTime(0));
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
            meleeStepDone = false;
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
            if (state == STATE_BIG_CHARGE) entityData.set(SWEEP_REVERSE, random.nextBoolean());
            aimAt(target, (state == STATE_BIG_CHARGE ? BIG_AIM_LOCK : HAND_AIM_LOCK) + 1);
            setAttackState(state);
        }
    }
}
