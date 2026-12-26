package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.entity.FluxiteConstructEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;

/** Player-style procedural animation plus the damage-bone visibility. Bone state lives on the
 *  baked model shared by every construct, so everything is written on every frame. */
public class FluxiteConstructModel extends GeoModel<FluxiteConstructEntity> {

    /** Bit order of the entity's damage mask. */
    private static final String[] DAMAGE_BONES = {
            "damagebody1", "damagebody2", "damagebody3", "damagebody4",
            "damagehead1", "damagehead2", "damagehead3", "damagehead4",
            "damagerightArm1", "damagerightArm2", "damageleftArm1", "damageleftArm2",
            "damageleftLeg1", "damageleftLeg2", "damagerightleg1", "damagerightleg2"
    };

    private static ResourceLocation asset(String path) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, path);
    }

    @Override
    public ResourceLocation getModelResource(FluxiteConstructEntity entity) {
        return asset("geo/fluxite_construct.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(FluxiteConstructEntity entity) {
        return asset("textures/entity/fluxite_construct.png");
    }

    @Override
    public ResourceLocation getAnimationResource(FluxiteConstructEntity entity) {
        return asset("animations/entity/fluxite_construct.animation.json");
    }

    /** Translucent so the glass bones show what is behind them. */
    @Override
    public RenderType getRenderType(FluxiteConstructEntity entity, ResourceLocation texture) {
        return RenderType.entityTranslucent(texture);
    }

    @Override
    public void setCustomAnimations(FluxiteConstructEntity entity, long instanceId,
                                    AnimationState<FluxiteConstructEntity> state) {
        super.setCustomAnimations(entity, instanceId, state);

        int mask = entity.getDamageMask();
        for (int i = 0; i < DAMAGE_BONES.length; i++) {
            boolean off = (mask & (1 << i)) != 0;
            getBone(DAMAGE_BONES[i]).ifPresent(bone -> bone.setHidden(off));
        }

        float partial = state.getPartialTick();
        float age = entity.tickCount + partial;
        float swing = entity.walkAnimation.position(partial);
        float amount = Math.min(entity.walkAnimation.speed(partial), 1.0F);
        // Heavy mechanical march: slow stride, forward hunch, shoulders twisting and arms trailing.
        float phase = swing * 0.5F;
        float step = Mth.cos(phase);
        float lift = Mth.sin(phase);
        float sway = Mth.sin(age * 0.067F) * 0.05F;
        float breathe = Mth.cos(age * 0.09F) * 0.05F + 0.05F;

        // Positive X rotation lifts a hanging limb forwards.
        float rightArm = -0.45F * amount - step * 0.35F * amount + sway;
        float leftArm = -0.45F * amount + step * 0.35F * amount - sway;
        float spread = breathe + 0.22F * amount;
        float inward = 0.0F;
        float lean = -0.22F * amount;
        float twist = step * 0.2F * amount;
        float roll = lift * 0.07F * amount;
        float rightLeg = step * 0.9F * amount;
        float leftLeg = -rightLeg;
        float rightLift = Math.max(0, -lift) * 2.5F * amount;
        float leftLift = Math.max(0, lift) * 2.5F * amount;
        float bob = Math.abs(lift) * 1.2F * amount;

        int attack = entity.getAttackState();
        if (attack == FluxiteConstructEntity.STATE_DASH) {
            // Crouch during the wind-up, then lunge with the arms swept back.
            float time = entity.getStateTime(partial);
            boolean lunging = time >= FluxiteConstructEntity.DASH_WINDUP_TICKS;
            float wind = Mth.clamp(time / FluxiteConstructEntity.DASH_WINDUP_TICKS, 0, 1);
            lean = lunging ? -0.6F : -0.3F * wind;
            rightArm = leftArm = lunging ? -1.3F : -0.7F * wind;
            spread = 0.3F;
            twist = roll = 0;
            rightLeg = lunging ? 0.8F : 0.3F * wind;
            leftLeg = lunging ? -0.9F : -0.3F * wind;
            rightLift = leftLift = 0;
            bob = lunging ? 1.0F : -1.5F * wind;
        } else if (attack == FluxiteConstructEntity.STATE_MELEE) {
            float time = entity.getStateTime(partial);
            float progress = FluxiteConstructEntity.meleeProgress(time);
            float cut = Mth.clamp(progress, 0.0F, 1.0F);
            // Eases into the coil and back out to the walking pose afterwards.
            float weight = Mth.clamp(time / 4.0F, 0.0F, 1.0F)
                    * Mth.clamp((FluxiteConstructEntity.MELEE_TICKS - time) / 4.0F, 0.0F, 1.0F);
            float turn = FluxiteConstructEntity.meleeTwist(progress);
            twist = turn * weight;
            roll = Mth.lerp(cut, -0.12F, 0.15F) * weight;
            lean = Mth.lerp(weight, lean, Mth.lerp(cut, 0.15F, -0.4F));
            rightArm = Mth.lerp(weight, rightArm,
                    Mth.HALF_PI + FluxiteConstructEntity.meleeElevation(progress));
            inward = (FluxiteConstructEntity.meleeYaw(progress) - turn) * weight;
            leftArm = Mth.lerp(weight, leftArm, Mth.lerp(cut, 1.1F, -0.9F));
            spread = Mth.lerp(weight, spread, 0.35F);
            rightLeg = Mth.lerp(weight, rightLeg, Mth.lerp(cut, -0.45F, 0.65F));
            leftLeg = Mth.lerp(weight, leftLeg, Mth.lerp(cut, 0.45F, -0.55F));
            rightLift = leftLift = 0.0F;
            bob = Mth.lerp(weight, bob, -0.6F - 1.2F * Mth.sin(cut * Mth.PI));
        } else if (attack == FluxiteConstructEntity.STATE_ROAR) {
            float time = entity.getStateTime(partial);
            // Doubles over, then rears back with arms flung wide, shaking.
            float rear = Mth.clamp((time - 8.0F) / 4.0F, 0.0F, 1.0F)
                    * Mth.clamp((FluxiteConstructEntity.ROAR_TICKS - time) / 5.0F, 0.0F, 1.0F);
            float curl = Mth.clamp(time / 8.0F, 0.0F, 1.0F) * (1.0F - rear);
            float shake = Mth.sin(age * 4.0F) * 0.08F * rear;
            lean = -0.8F * curl + 0.35F * rear;
            twist = shake;
            roll = shake * 0.5F;
            rightArm = 0.9F * curl - 0.5F * rear + shake;
            leftArm = 0.9F * curl - 0.5F * rear - shake;
            spread = 0.1F + 1.5F * rear;
            rightLeg = 0.45F;
            leftLeg = -0.45F;
            rightLift = leftLift = 0.0F;
            bob = -2.5F * curl - 0.5F * rear;
        } else if (attack != FluxiteConstructEntity.STATE_IDLE) {
            twist = roll = 0;
            float time = entity.getStateTime(partial);
            Vec3 aim = entity.getAimOffset();
            double flat = Math.sqrt(aim.x * aim.x + aim.z * aim.z);
            float aimed = Mth.HALF_PI + (float) Mth.atan2(aim.y - 22.0 / 16.0, flat);
            float blend = 1.0F;
            lean = 0.0F;
            float kick = 0.0F;
            switch (attack) {
                case FluxiteConstructEntity.STATE_HAND_CHARGE -> blend = Mth.clamp(time / 6.0F, 0, 1);
                case FluxiteConstructEntity.STATE_HAND_FIRE ->
                        kick = 0.25F * Math.max(0, 1 - time / FluxiteConstructEntity.HAND_FIRE_TICKS);
                case FluxiteConstructEntity.STATE_BIG_CHARGE -> {
                    blend = Mth.clamp(time / 15.0F, 0, 1);
                    lean = 0.12F * Mth.clamp(time / FluxiteConstructEntity.BIG_CHARGE_TICKS, 0, 1);
                    // Tremble that builds with the charge.
                    kick = Mth.sin(age * 2.5F) * 0.04F * time / FluxiteConstructEntity.BIG_CHARGE_TICKS;
                }
                default -> {
                    float fade = Math.max(0, 1 - time / FluxiteConstructEntity.BIG_FIRE_TICKS);
                    kick = 0.35F * fade;
                    lean = 0.2F * fade;
                }
            }
            rightArm = Mth.lerp(blend, rightArm, aimed + kick - lean);
            leftArm = Mth.lerp(blend, leftArm, aimed + kick - lean);
            // Hands close in for the heavy beam and stay shoulder-width for the small ones.
            boolean heavy = attack >= FluxiteConstructEntity.STATE_BIG_CHARGE;
            spread = Mth.lerp(blend, spread, 0.0F);
            // A raised arm moves sideways by yaw, not roll.
            inward = heavy ? 0.25F * blend : 0.0F;
        }

        if (entity.isJetting() && attack == FluxiteConstructEntity.STATE_IDLE) {
            float time = entity.getJetTime(partial);
            float windup = FluxiteConstructEntity.JET_WINDUP_TICKS;
            twist = roll = inward = 0.0F;
            rightLift = leftLift = 0.0F;
            if (time < windup) {
                // Fast crouch, arms thrown back.
                float crouch = Mth.clamp(time / (windup - 1.0F), 0.0F, 1.0F);
                lean = -0.6F * crouch;
                rightArm = leftArm = -1.0F * crouch;
                rightLeg = 0.8F * crouch;
                leftLeg = -0.8F * crouch;
                spread = 0.3F;
                bob = -3.5F * crouch;
            } else {
                // Snaps straight with a fist overhead, then tips forward once the climb slows.
                float snap = Mth.clamp((time - windup) / 2.0F, 0.0F, 1.0F);
                float climb = Mth.clamp((float) (entity.getY() - entity.yOld) / 0.6F, 0.0F, 1.0F);
                lean = Mth.lerp(climb, -0.75F, -0.12F) * snap;
                rightArm = Mth.lerp(snap, -1.0F, Mth.lerp(climb, 2.0F, 3.0F));
                leftArm = Mth.lerp(snap, -1.0F, -0.5F);
                spread = 0.2F + 0.05F * Mth.sin(age * 0.9F);
                rightLeg = Mth.lerp(climb, -0.2F, 0.7F) * snap;
                leftLeg = -0.35F * snap;
                rightLift = 2.5F * climb * snap;
                bob = 0.0F;
            }
        }

        float twitch = 0.0F;
        float headTilt = 0.0F;
        float leftClawYaw = Float.NaN;
        if (entity.isFeral() && attack != FluxiteConstructEntity.STATE_ROAR) {
            // Violent spasms, a constant heaving breath and a head that will not stay still.
            float spasm = (float) Math.pow(Math.max(0.0F, Mth.sin(age * 0.75F) * Mth.sin(age * 0.31F)), 4);
            twitch = Mth.sin(age * 3.7F) * spasm;
            float heave = Mth.sin(age * 0.45F);
            float tremor = Mth.sin(age * 4.6F) * 0.06F;
            headTilt = 0.35F * Mth.sin(age * 0.17F) + 0.8F * twitch;
            float time = entity.getStateTime(partial);
            Vec3 aim = entity.getAimOffset();
            float aimed = Mth.HALF_PI
                    + (float) Mth.atan2(aim.y - 22.0 / 16.0, Math.sqrt(aim.x * aim.x + aim.z * aim.z));
            rightLift = leftLift = 0.0F;
            inward = 0.0F;
            switch (attack) {
                case FluxiteConstructEntity.STATE_IDLE -> {
                    if (entity.isJetting()) {
                        // Diving at its prey, claws first, legs thrashing.
                        lean = -0.9F;
                        rightArm = 2.3F + 0.25F * Mth.sin(age * 1.9F);
                        leftArm = 2.3F - 0.25F * Mth.sin(age * 2.3F);
                        spread = 0.55F;
                        rightLeg = -0.5F + 0.4F * Mth.sin(age * 1.5F);
                        leftLeg = -0.5F - 0.4F * Mth.sin(age * 1.5F);
                        twist = tremor;
                        roll = twitch * 0.2F;
                        bob = 0.0F;
                    } else {
                        // Galloping crouch, arms almost raking the ground.
                        lean = -0.95F - 0.1F * heave - 0.1F * amount;
                        rightArm = 1.0F + step * 1.5F * amount + 0.15F * heave + twitch * 0.8F;
                        leftArm = 1.0F - step * 1.5F * amount - 0.15F * heave - twitch * 0.6F;
                        spread = 0.6F + 0.12F * heave;
                        twist = step * 0.5F * amount + twitch * 0.3F;
                        roll = lift * 0.25F * amount;
                        rightLeg = 0.35F + step * 1.4F * amount;
                        leftLeg = -0.35F - step * 1.4F * amount;
                        bob = -3.2F + Math.abs(lift) * 3.5F * amount + 0.5F * heave;
                    }
                }
                case FluxiteConstructEntity.STATE_MELEE -> {
                    // Coiled on its haunches, then a lunging right-left rake with laser claws.
                    float coil = Mth.clamp(time / (FluxiteConstructEntity.MELEE_WINDUP_TICKS - 1.0F), 0.0F, 1.0F);
                    float lunge = FluxiteConstructEntity.clawProgress(time, false);
                    float second = FluxiteConstructEntity.clawProgress(time, true);
                    float weight = Mth.clamp((FluxiteConstructEntity.MELEE_TICKS - time) / 3.0F, 0.0F, 1.0F);
                    twist = FluxiteConstructEntity.clawTwist(time) * coil * weight;
                    lean = -0.75F;
                    rightArm = Mth.HALF_PI + FluxiteConstructEntity.clawElevation(time, false) - lean;
                    leftArm = Mth.HALF_PI + FluxiteConstructEntity.clawElevation(time, true) - lean;
                    inward = FluxiteConstructEntity.clawYaw(time, false) - twist;
                    leftClawYaw = FluxiteConstructEntity.clawYaw(time, true) - twist;
                    spread = 0.0F;
                    roll = (0.35F * lunge - 0.7F * second + 0.35F * coil) * weight * 0.6F;
                    headTilt = -roll + tremor * 4.0F;
                    rightLeg = Mth.lerp(lunge, 0.9F, -0.7F);
                    leftLeg = Mth.lerp(lunge, -0.6F, 1.0F);
                    bob = -4.5F * coil + 3.5F * Mth.sin(lunge * Mth.PI) + 1.5F * Mth.sin(second * Mth.PI);
                }
                case FluxiteConstructEntity.STATE_BARRAGE -> {
                    float t = entity.getBarrageTime(partial);
                    float open = Mth.clamp(t / 10.0F, 0.0F, 1.0F);
                    float firing = Mth.clamp((t - FluxiteConstructEntity.BARRAGE_RISE_TICKS) / 4.0F, 0.0F, 1.0F);
                    float stab = Mth.sin(t * Mth.PI / 3.0F);
                    // Arches back with arms flung wide, then hunches over and claws beams downward.
                    lean = Mth.lerp(firing, 0.45F * open, -0.5F);
                    rightArm = Mth.lerp(firing, -0.4F * open, 1.1F + 0.9F * stab);
                    leftArm = Mth.lerp(firing, -0.4F * open, 1.1F - 0.9F * stab);
                    spread = Mth.lerp(firing, 1.7F * open, 0.8F);
                    twist = stab * 0.3F * firing + tremor;
                    roll = tremor * 2.0F;
                    rightLeg = -0.3F + 0.25F * Mth.sin(age * 1.3F);
                    leftLeg = -0.3F - 0.25F * Mth.sin(age * 1.3F);
                    bob = 0.0F;
                }
                case FluxiteConstructEntity.STATE_DASH -> {
                    boolean lunging = time >= FluxiteConstructEntity.DASH_WINDUP_TICKS;
                    lean = lunging ? -1.25F : -0.8F;
                    rightArm = lunging ? 2.2F + twitch : -0.8F;
                    leftArm = lunging ? 2.0F - twitch : -0.8F;
                    spread = 0.7F;
                    rightLeg = lunging ? -0.9F : 0.8F;
                    leftLeg = lunging ? -0.5F : -0.8F;
                    bob = -3.0F;
                }
                case FluxiteConstructEntity.STATE_HAND_CHARGE, FluxiteConstructEntity.STATE_BIG_CHARGE -> {
                    boolean big = attack == FluxiteConstructEntity.STATE_BIG_CHARGE;
                    float charge = Mth.clamp(time / (big ? FluxiteConstructEntity.BIG_CHARGE_TICKS
                            : FluxiteConstructEntity.HAND_CHARGE_TICKS), 0.0F, 1.0F);
                    float blend = Mth.clamp(time / 6.0F, 0.0F, 1.0F);
                    // A big charge winds the torso round to where the sweep will start.
                    twist = big ? entity.getSweepAngle(0.0F) * 0.6F * blend + tremor * charge * 2.0F : tremor;
                    lean = -0.55F * blend;
                    rightArm = leftArm = (aimed - lean) * blend + tremor * (1.0F + 2.0F * charge);
                    inward = big ? entity.getSweepAngle(0.0F) * 0.4F * blend : 0.0F;
                    spread = big ? 0.0F : 0.3F * (1.0F - charge);
                    roll = tremor * charge;
                    rightLeg = 0.6F * blend;
                    leftLeg = -0.6F * blend;
                    bob = -3.0F * blend;
                }
                case FluxiteConstructEntity.STATE_HAND_FIRE, FluxiteConstructEntity.STATE_HAND_FIRE_LEFT -> {
                    // One arm stabs forward with a hard recoil while the other rips back.
                    boolean left = attack == FluxiteConstructEntity.STATE_HAND_FIRE_LEFT;
                    float kick = Math.max(0.0F, 1.0F - time / FluxiteConstructEntity.HAND_FIRE_TICKS);
                    twist = (left ? -0.5F : 0.5F);
                    lean = -0.45F + 0.3F * kick;
                    float firing = aimed - lean + 0.6F * kick;
                    float drawn = -0.9F;
                    rightArm = left ? drawn : firing;
                    leftArm = left ? firing : drawn;
                    // Counter the torso twist so the firing hand stays on target.
                    inward = -twist;
                    spread = 0.15F;
                    roll = (left ? 0.15F : -0.15F) * kick;
                    rightLeg = left ? -0.6F : 0.7F;
                    leftLeg = left ? 0.7F : -0.6F;
                    bob = -2.5F;
                }
                case FluxiteConstructEntity.STATE_SWEEP -> {
                    float angle = entity.getSweepAngle(time);
                    lean = -0.6F;
                    twist = angle * 0.6F + tremor;
                    inward = angle * 0.4F;
                    rightArm = leftArm = aimed - lean + tremor;
                    spread = 0.0F;
                    roll = angle * 0.2F;
                    rightLeg = 0.8F;
                    leftLeg = -0.8F;
                    bob = -3.5F + tremor * 6.0F;
                }
                default -> { }
            }
        }

        float landing = entity.getLandingTime(partial);
        if (entity.isMeteor()) {
            // Curled up on the way down.
            lean = -0.6F;
            rightArm = leftArm = 1.1F;
            rightLeg = 1.0F;
            leftLeg = 0.6F;
        } else if (landing < 40.0F) {
            // Three-point landing: fist in the ground, held, then it surges up with arms flung wide.
            float crouch = 1.0F - Mth.clamp((landing - 18.0F) / 8.0F, 0.0F, 1.0F);
            float flare = Mth.sin(Mth.clamp((landing - 20.0F) / 20.0F, 0.0F, 1.0F) * Mth.PI);
            lean = -0.9F * crouch + 0.3F * flare;
            twist = 0.35F * crouch;
            roll = 0.0F;
            rightArm = 1.4F * crouch - 0.4F * flare;
            leftArm = -1.1F * crouch - 0.4F * flare;
            inward = 0.0F;
            spread = 0.45F * crouch + 1.4F * flare;
            rightLeg = 1.25F * crouch + 0.2F * flare;
            leftLeg = -0.9F * crouch - 0.2F * flare;
            rightLift = leftLift = 0.0F;
            bob = -5.0F * crouch;
        }

        pose("waist", lean, twist, roll);
        pose("rightArm", rightArm, inward, spread);
        boolean sameYaw = entity.isFeral() && (attack == FluxiteConstructEntity.STATE_HAND_FIRE_LEFT
                || attack == FluxiteConstructEntity.STATE_SWEEP
                || attack == FluxiteConstructEntity.STATE_BIG_CHARGE);
        if (!Float.isNaN(leftClawYaw)) {
            pose("leftArm", leftArm, leftClawYaw, 0.0F);
        } else if (sameYaw) {
            pose("leftArm", leftArm, inward, -spread);
        } else pose("leftArm", leftArm, attack == FluxiteConstructEntity.STATE_MELEE && !entity.isFeral() ? 0.0F : -inward, -spread);
        pose("rightleg", rightLeg, 0, 0);
        pose("leftLeg", leftLeg, 0, 0);
        offsetY("rightleg", rightLift);
        offsetY("leftLeg", leftLift);
        offsetY("root", bob);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot)
                - Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot));
        pose("head", -entity.getViewXRot(partial) * Mth.DEG_TO_RAD - lean,
                -headYaw * Mth.DEG_TO_RAD - twist + twitch * 0.35F, -roll + headTilt);
    }

    private void offsetY(String name, float pixels) {
        getBone(name).ifPresent((GeoBone bone) -> bone.setPosY(pixels));
    }

    private void pose(String name, float x, float y, float z) {
        getBone(name).ifPresent((GeoBone bone) -> {
            bone.setRotX(x);
            bone.setRotY(y);
            bone.setRotZ(z);
        });
    }
}
