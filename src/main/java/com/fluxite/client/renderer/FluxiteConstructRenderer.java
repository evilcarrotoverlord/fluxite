package com.fluxite.client.renderer;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import com.fluxite.client.LaserBeamFx;
import com.fluxite.client.model.FluxiteConstructModel;
import com.fluxite.entity.FluxiteConstructEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Full-bright glowing core, plus the construct's lasers: charge orbs, an aim line and layered
 *  beams (white core, cyan sheath, soft halo). */
public class FluxiteConstructRenderer extends GeoEntityRenderer<FluxiteConstructEntity> {

    public FluxiteConstructRenderer(EntityRendererProvider.Context context) {
        super(context, new FluxiteConstructModel());
        this.shadowRadius = 0.5F;
    }

    @Override
    public void renderRecursively(PoseStack poseStack, FluxiteConstructEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  int renderColor) {
        if (renderType == null) {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, renderColor);
            return;
        }
        ResourceLocation texture = getTextureLocation(animatable);
        boolean core = bone.getName().equals("core");
        // Fetch per bone: switching render type for the core closes the previous buffer.
        RenderType type = core ? RenderType.entityTranslucentEmissive(texture)
                : RenderType.entityTranslucent(texture);
        super.renderRecursively(poseStack, animatable, bone, type, bufferSource,
                bufferSource.getBuffer(type), isReRender, partialTick,
                core ? RenderSupport.FULL_BRIGHT : packedLight, packedOverlay, renderColor);

        if (core) {
            // Additive shell around the core, pulsing faster while the heavy beam charges.
            boolean charging = animatable.getAttackState() == FluxiteConstructEntity.STATE_BIG_CHARGE;
            float age = animatable.tickCount + partialTick;
            float pulse = Mth.sin(age * (charging ? 0.9F : animatable.isFeral() ? 0.45F : 0.12F));
            float scale = 1.12F + 0.05F * pulse + (charging ? 0.08F : 0.0F);
            RenderType glow = RenderType.eyes(texture);
            poseStack.pushPose();
            poseStack.translate(0.0F, 28.0F / 16.0F, 0.0F);
            poseStack.scale(scale, scale, scale);
            poseStack.translate(0.0F, -28.0F / 16.0F, 0.0F);
            super.renderRecursively(poseStack, animatable, bone, glow, bufferSource,
                    bufferSource.getBuffer(glow), true, partialTick, RenderSupport.FULL_BRIGHT,
                    packedOverlay, 0xFF406060);
            poseStack.popPose();
        }
    }

    @Override
    public boolean shouldRender(FluxiteConstructEntity entity, Frustum frustum, double x, double y, double z) {
        // Beams reach far outside the hitbox.
        return entity.isMeteor() || entity.isJetting()
                || entity.getAttackState() != FluxiteConstructEntity.STATE_IDLE
                || super.shouldRender(entity, frustum, x, y, z);
    }

    @Override
    public void render(FluxiteConstructEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
        if (entity.isMeteor()) {
            // Fireball around the body with a long tail above it.
            VertexConsumer fire = buffer.getBuffer(RenderType.lightning());
            Matrix4f pose = poseStack.last().pose();
            Vec3 middle = new Vec3(0, 1.0, 0);
            float flicker = 1.0F + 0.12F * Mth.sin((entity.tickCount + partialTick) * 2.0F);
            LaserBeamFx.orb(fire, pose, middle, 1.1F * flicker);
            LaserBeamFx.laser(fire, pose, middle, middle.add(0, 7, 0), 0.22F * flicker, 0.6F);
            LaserBeamFx.laser(fire, pose, middle, middle.add(0, 14, 0), 0.08F, 0.4F);
            return;
        }
        int state = entity.getAttackState();
        boolean jetting = entity.isJetting();
        if (!jetting && (state == FluxiteConstructEntity.STATE_IDLE || !entity.isAlive())) return;

        float time = entity.getStateTime(partialTick);
        float age = entity.tickCount + partialTick;
        float yaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        boolean sweeping = state == FluxiteConstructEntity.STATE_SWEEP;
        Vec3 end = sweeping ? entity.getSweepEnd(time) : entity.getAimOffset();
        Vec3 shoulders = new Vec3(0, 22.0 / 16.0, 0);
        Vec3 reach = end.subtract(shoulders).normalize().scale(11.0 / 16.0);
        boolean heavy = sweeping || state == FluxiteConstructEntity.STATE_BIG_CHARGE
                || state == FluxiteConstructEntity.STATE_BIG_FIRE;
        double spread = heavy ? 3.5 / 16.0 : 6.0 / 16.0;
        Vec3 rightHand = shoulders.add(reach).add(right.scale(spread));
        Vec3 leftHand = shoulders.add(reach).subtract(right.scale(spread));
        Vec3 centre = shoulders.add(reach.scale(1.25));

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();

        if (jetting) {
            jetEffects(entity, partialTick, vc, mat, right);
        }
        if (entity.getLandingTime(partialTick) < 50.0F) {
            landingEffects(entity, partialTick, vc, mat);
        }
        if (state == FluxiteConstructEntity.STATE_IDLE || !entity.isAlive()) return;

        switch (state) {
            case FluxiteConstructEntity.STATE_HAND_CHARGE -> {
                float charge = Mth.clamp(time / FluxiteConstructEntity.HAND_CHARGE_TICKS, 0, 1);
                LaserBeamFx.smallCharge(vc, mat, rightHand, charge);
                LaserBeamFx.smallCharge(vc, mat, leftHand, charge);
            }
            case FluxiteConstructEntity.STATE_HAND_FIRE -> {
                // In the second phase this is only the first of two shots, from the right hand.
                for (Vec3 hand : entity.isFeral() ? new Vec3[]{rightHand} : new Vec3[]{rightHand, leftHand}) {
                    LaserBeamFx.smallFire(vc, mat, hand, end, time, FluxiteConstructEntity.HAND_FIRE_TICKS);
                }
            }
            case FluxiteConstructEntity.STATE_BARRAGE -> barrage(entity, partialTick, vc, mat, centre);
            case FluxiteConstructEntity.STATE_HAND_FIRE_LEFT -> LaserBeamFx.smallFire(vc, mat, leftHand, end,
                    time, FluxiteConstructEntity.HAND_FIRE_TICKS);
            case FluxiteConstructEntity.STATE_SWEEP -> {
                LaserBeamFx.bigFire(vc, mat, centre, end, time, FluxiteConstructEntity.SWEEP_TICKS, age);
                // Fading afterimages along the path just swept.
                for (int i = 1; i <= 6; i++) {
                    float past = time - i * 0.6F;
                    if (past <= 0) break;
                    LaserBeamFx.laser(vc, mat, centre, entity.getSweepEnd(past), 0.05F, 0.5F * (1 - i / 7.0F));
                }
            }
            case FluxiteConstructEntity.STATE_BIG_CHARGE -> LaserBeamFx.bigCharge(vc, mat, centre, end, right,
                    Mth.clamp(time / FluxiteConstructEntity.BIG_CHARGE_TICKS, 0, 1), age);
            case FluxiteConstructEntity.STATE_BIG_FIRE -> LaserBeamFx.bigFire(vc, mat, centre, end, time,
                    FluxiteConstructEntity.BIG_FIRE_TICKS, age);
            case FluxiteConstructEntity.STATE_DASH -> {
                if (time < FluxiteConstructEntity.DASH_WINDUP_TICKS) return;
                // Energy streaks trailing from the shoulders, hips and core.
                Vec3 back = new Vec3(-end.x, 0, -end.z).normalize().scale(1.8);
                for (double side : new double[]{-0.35, 0, 0.35}) {
                    Vec3 from = right.scale(side).add(0, side == 0 ? 1.7 : 1.2, 0);
                    LaserBeamFx.laser(vc, mat, from, from.add(back), 0.025F, 0.7F);
                    Vec3 low = right.scale(side * 0.6).add(0, 0.5, 0);
                    LaserBeamFx.laser(vc, mat, low, low.add(back.scale(0.6)), 0.015F, 0.45F);
                }
            }
            case FluxiteConstructEntity.STATE_MELEE -> slash(entity, partialTick, vc, mat, right);
            default -> { }
        }
    }

    private void jetEffects(FluxiteConstructEntity entity, float partialTick, VertexConsumer vc, Matrix4f mat,
                            Vec3 right) {
        float time = entity.getJetTime(partialTick);
        float thrust = time - FluxiteConstructEntity.JET_WINDUP_TICKS;
        Vec3 forward = new Vec3(right.z, 0, -right.x);
        if (thrust < 0) {
            for (double side : new double[]{-0.25, 0.25}) {
                LaserBeamFx.orb(vc, mat, right.scale(side).add(0, 0.1, 0),
                        0.3F * time / FluxiteConstructEntity.JET_WINDUP_TICKS);
            }
            return;
        }
        // Short hot flames from both feet and the back; longer on ignition.
        float boost = 1.0F + Math.max(0, 1 - thrust / 8.0F);
        float age = entity.tickCount + partialTick;
        for (int i = 0; i < 4; i++) {
            boolean foot = i < 2;
            Vec3 from = right.scale(i % 2 == 0 ? -0.25 : 0.25)
                    .add(forward.scale(foot ? 0 : -0.3)).add(0, foot ? 0.1 : 1.35, 0);
            double length = (foot ? 0.8 : 0.55) * boost * (1 + 0.25 * Math.sin(age * 4.3 + i * 2.1));
            Vec3 tail = from.add(forward.scale(-0.25 * length)).add(0, -length, 0);
            LaserBeamFx.laser(vc, mat, from, from.lerp(tail, 0.5), 0.07F, 0.9F);
            LaserBeamFx.laser(vc, mat, from, tail, 0.035F, 0.6F);
            LaserBeamFx.orb(vc, mat, from, foot ? 0.13F : 0.1F);
        }
        // Shockwave ring left behind on the ground.
        if (thrust < 8) {
            double floor = entity.getJetStartY() - Mth.lerp(partialTick, entity.yOld, entity.getY()) + 0.05;
            double radius = 0.4 + thrust * 0.35;
            float alpha = 1.0F - thrust / 8.0F;
            for (int i = 0; i < 24; i++) {
                double a = i * Math.PI / 12, b = (i + 1) * Math.PI / 12;
                LaserBeamFx.laser(vc, mat, new Vec3(Math.cos(a) * radius, floor, Math.sin(a) * radius),
                        new Vec3(Math.cos(b) * radius, floor, Math.sin(b) * radius), 0.04F, alpha);
            }
        }
    }

    private void barrage(FluxiteConstructEntity entity, float partialTick, VertexConsumer vc, Matrix4f mat,
                         Vec3 centre) {
        float time = entity.getBarrageTime(partialTick);
        Vec3 origin = entity.getPosition(partialTick);
        LaserBeamFx.orb(vc, mat, centre, 0.35F + 0.08F * Mth.sin(time * 1.5F));
        ListTag strikes = entity.getStrikes();
        for (int i = 0; i < strikes.size(); i++) {
            CompoundTag strike = strikes.getCompound(i);
            Vec3 point = new Vec3(strike.getDouble("x"), strike.getDouble("y") + 0.05, strike.getDouble("z"))
                    .subtract(origin);
            float age = time - strike.getInt("t");
            if (age < 0) continue;
            if (age < FluxiteConstructEntity.STRIKE_WARN_TICKS) {
                // Warning: a faint sight line and a ring closing in on the spot.
                float near = age / FluxiteConstructEntity.STRIKE_WARN_TICKS;
                LaserBeamFx.laser(vc, mat, centre, point, 0.012F, 0.25F + 0.3F * near);
                double radius = 1.3 * (1.6 - 0.6 * near);
                for (int k = 0; k < 16; k++) {
                    double a = k * Math.PI / 8, b = (k + 1) * Math.PI / 8;
                    LaserBeamFx.laser(vc, mat, point.add(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                            point.add(Math.cos(b) * radius, 0, Math.sin(b) * radius), 0.03F, 0.4F + 0.5F * near);
                }
            } else {
                float fade = Math.max(0.0F, 1.0F - (age - FluxiteConstructEntity.STRIKE_WARN_TICKS)
                        / FluxiteConstructEntity.STRIKE_BEAM_TICKS);
                LaserBeamFx.laser(vc, mat, centre, point, 0.16F * fade, fade);
                LaserBeamFx.orb(vc, mat, point, 0.8F * fade);
            }
        }
    }

    /** Light pillar, shockwaves and glowing cracks, pinned to where it touched down. */
    private void landingEffects(FluxiteConstructEntity entity, float partialTick, VertexConsumer vc,
                                Matrix4f mat) {
        float time = entity.getLandingTime(partialTick);
        Vec3 ground = entity.getLandedPos().subtract(entity.getPosition(partialTick)).add(0, 0.06, 0);
        if (time < 14.0F) {
            float fade = 1.0F - time / 14.0F;
            LaserBeamFx.laser(vc, mat, ground, ground.add(0, 40, 0), 1.1F * fade, fade);
            LaserBeamFx.orb(vc, mat, ground.add(0, 0.5, 0), 2.5F * fade);
        }
        // Three shockwaves, one after another, reaching the edge of the blast.
        for (int wave = 0; wave < 3; wave++) {
            float age = time - wave * 3.0F;
            if (age < 0 || age > 14.0F) continue;
            double radius = 8.5 * (1.0 - Math.pow(1.0 - age / 14.0, 2));
            float alpha = 1.0F - age / 14.0F;
            for (int i = 0; i < 40; i++) {
                double a = i * Math.PI / 20, b = (i + 1) * Math.PI / 20;
                LaserBeamFx.laser(vc, mat, ground.add(Math.cos(a) * radius, 0.15 * wave, Math.sin(a) * radius),
                        ground.add(Math.cos(b) * radius, 0.15 * wave, Math.sin(b) * radius),
                        0.11F * alpha, alpha);
            }
        }
        // Jagged cracks that race outwards, then cool.
        float glow = 1.0F - Mth.clamp((time - 15.0F) / 35.0F, 0.0F, 1.0F);
        double reach = 5.0 * Math.min(1.0F, time / 4.0F);
        for (int crack = 0; crack < 11; crack++) {
            double heading = crack * Math.PI * 2 / 11 + Math.sin(crack * 7.3 + entity.getId());
            Vec3 previous = ground;
            for (int k = 1; k <= 5; k++) {
                double angle = heading + 0.28 * Math.sin(k * 12.9 + crack * 4.1);
                double distance = reach * k / 5.0;
                Vec3 next = ground.add(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
                LaserBeamFx.laser(vc, mat, previous, next, 0.07F * (1.0F - k / 7.0F), glow);
                previous = next;
            }
        }
    }

    private static Vec3 turned(Vec3 forward, Vec3 right, float yaw) {
        return forward.scale(Mth.cos(yaw)).add(right.scale(-Mth.sin(yaw)));
    }

    /** Hand position and claw direction, allowing for the feral crouch. */
    private static Vec3[] claw(float time, boolean left, Vec3 right) {
        Vec3 forward = new Vec3(right.z, 0, -right.x);
        float elevation = FluxiteConstructEntity.clawElevation(time, left);
        Vec3 arm = turned(forward, right, FluxiteConstructEntity.clawYaw(time, left))
                .scale(Mth.cos(elevation)).add(0, Mth.sin(elevation), 0);
        float twist = FluxiteConstructEntity.clawTwist(time);
        Vec3 across = right.scale(Mth.cos(twist)).add(forward.scale(Mth.sin(twist)));
        Vec3 shoulder = across.scale(left ? -6.0 / 16.0 : 6.0 / 16.0).add(forward.scale(0.4)).add(0, 0.95, 0);
        return new Vec3[]{shoulder.add(arm.scale(9.0 / 16.0)), arm};
    }

    /** Three laser claws on each hand, each hand leaving a torn streak while it rakes. */
    private void claws(float time, float length, VertexConsumer vc, Matrix4f mat, Vec3 right) {
        for (boolean left : new boolean[]{false, true}) {
            Vec3[] now = claw(time, left, right);
            Vec3 side = now[1].cross(new Vec3(0, 1, 0)).cross(now[1]).normalize().scale(0.13);
            float start = FluxiteConstructEntity.MELEE_WINDUP_TICKS + (left ? 3 : 0);
            float from = Math.max(start, time - 2.0F);
            boolean raking = time > start && from < start + 3.0F;
            for (int k = -1; k <= 1; k++) {
                Vec3 base = now[0].add(side.scale(k));
                LaserBeamFx.laser(vc, mat, base, base.add(now[1].scale(length)).add(side.scale(k * 0.8)),
                        0.028F, 0.95F);
                if (!raking) continue;
                Vec3 previous = null;
                for (int i = 0; i <= 10; i++) {
                    Vec3[] at = claw(Mth.lerp(i / 10.0F, from, time), left, right);
                    Vec3 point = at[0].add(at[1].scale(length)).add(side.scale(k * 1.8));
                    if (previous != null) {
                        LaserBeamFx.laser(vc, mat, previous, point, 0.035F, 0.8F * i / 10.0F);
                    }
                    previous = point;
                }
            }
            LaserBeamFx.orb(vc, mat, now[0], 0.09F);
        }
    }

    /** Hand position and blade direction at a state time, matching the model's arm. */
    private static Vec3[] blade(float time, Vec3 right) {
        Vec3 forward = new Vec3(right.z, 0, -right.x);
        float progress = FluxiteConstructEntity.meleeProgress(time);
        float elevation = FluxiteConstructEntity.meleeElevation(progress);
        Vec3 arm = turned(forward, right, FluxiteConstructEntity.meleeYaw(progress))
                .scale(Mth.cos(elevation)).add(0, Mth.sin(elevation), 0);
        float twist = FluxiteConstructEntity.meleeTwist(progress);
        Vec3 shoulder = right.scale(Mth.cos(twist)).add(forward.scale(Mth.sin(twist)))
                .scale(6.0 / 16.0).add(0, 21.0 / 16.0, 0);
        return new Vec3[]{shoulder.add(arm.scale(9.0 / 16.0)), arm};
    }

    private void slash(FluxiteConstructEntity entity, float partialTick, VertexConsumer vc, Matrix4f mat,
                       Vec3 right) {
        float length = entity.getMeleeBladeLength(partialTick);
        if (length <= 0.02F) return;
        float time = entity.getStateTime(partialTick);
        if (entity.isFeral()) {
            claws(entity.getStateTime(partialTick), length * 0.7F, vc, mat, right);
            return;
        }
        Vec3[] now = blade(time, right);
        Vec3 tip = now[0].add(now[1].scale(length));
        LaserBeamFx.laser(vc, mat, now[0], tip, 0.055F, 0.95F);
        LaserBeamFx.orb(vc, mat, now[0], 0.11F);
        LaserBeamFx.orb(vc, mat, tip, 0.07F);

        // Crescent trail: the blade's recent positions, fading with age.
        float start = Math.max(FluxiteConstructEntity.MELEE_WINDUP_TICKS, time - 3.0F);
        if (time <= start) return;
        final int steps = 18;
        Vec3[] previous = null;
        for (int i = 0; i <= steps; i++) {
            Vec3[] at = blade(Mth.lerp(i / (float) steps, start, time), right);
            Vec3[] edge = {at[0].add(at[1].scale(length * 0.3)), at[0].add(at[1].scale(length * 1.08))};
            if (previous != null) {
                float older = 0.75F * (i - 1) / steps;
                float newer = 0.75F * i / steps;
                Vec3[] points = {previous[0], previous[1], edge[1], edge[0]};
                float[] alpha = {older * 0.15F, older, newer, newer * 0.15F};
                for (int k = 0; k < 4; k++) trailVertex(vc, mat, points[k], alpha[k]);
                for (int k = 3; k >= 0; k--) trailVertex(vc, mat, points[k], alpha[k]);
            }
            previous = edge;
        }
    }

    private static void trailVertex(VertexConsumer vc, Matrix4f mat, Vec3 p, float alpha) {
        vc.addVertex(mat, (float) p.x, (float) p.y, (float) p.z).setColor(0.35F, 0.95F, 1.0F, alpha);
    }
}
