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
            float slash = Mth.clamp((time - FluxiteConstructEntity.MELEE_WINDUP_TICKS)
                    / FluxiteConstructEntity.MELEE_SWING_TICKS, 0.0F, 1.0F);
            twist = roll = 0;
            rightArm = entity.getMeleeArmAngle(partial);
            inward = entity.getMeleeSweep(partial);
            leftArm = -0.4F - 0.25F * slash;
            spread = 0.12F;
            lean = 0.08F * slash;
            rightLeg = 0.25F + 0.25F * slash;
            leftLeg = -0.35F - 0.2F * slash;
            bob = 0.0F;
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
            lean = -0.35F;
            twist = roll = 0;
            rightArm = leftArm = -1.0F;
            inward = 0.0F;
            spread = 0.3F;
            rightLeg = 0.35F;
            leftLeg = -0.35F;
            rightLift = leftLift = 0;
            bob = 0.0F;
        }

        float landing = entity.getLandingTime(partial);
        if (entity.isMeteor()) {
            // Curled up on the way down.
            lean = -0.6F;
            rightArm = leftArm = 1.1F;
            rightLeg = 1.0F;
            leftLeg = 0.6F;
        } else if (landing < 30.0F) {
            // Deep crouch on impact, rising slowly.
            float crouch = 1.0F - Mth.clamp((landing - 10.0F) / 20.0F, 0, 1);
            lean = -0.7F * crouch;
            rightArm = leftArm = 0.8F * crouch;
            rightLeg = 0.7F * crouch;
            leftLeg = -0.7F * crouch;
            bob = -2.0F * crouch;
        }

        pose("waist", lean, twist, roll);
        pose("rightArm", rightArm, inward, spread);
        pose("leftArm", leftArm, -inward, -spread);
        pose("rightleg", rightLeg, 0, 0);
        pose("leftLeg", leftLeg, 0, 0);
        offsetY("rightleg", rightLift);
        offsetY("leftLeg", leftLift);
        offsetY("root", bob);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partial, entity.yHeadRotO, entity.yHeadRot)
                - Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot));
        pose("head", -entity.getViewXRot(partial) * Mth.DEG_TO_RAD - lean,
                -headYaw * Mth.DEG_TO_RAD - twist, -roll);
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
