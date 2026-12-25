package com.fluxite.client.renderer;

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
            float pulse = Mth.sin(age * (charging ? 0.9F : 0.12F));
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
        Vec3 end = entity.getAimOffset();
        Vec3 shoulders = new Vec3(0, 22.0 / 16.0, 0);
        Vec3 reach = end.subtract(shoulders).normalize().scale(11.0 / 16.0);
        boolean heavy = state == FluxiteConstructEntity.STATE_BIG_CHARGE
                || state == FluxiteConstructEntity.STATE_BIG_FIRE;
        double spread = heavy ? 3.5 / 16.0 : 6.0 / 16.0;
        Vec3 rightHand = shoulders.add(reach).add(right.scale(spread));
        Vec3 leftHand = shoulders.add(reach).subtract(right.scale(spread));
        Vec3 centre = shoulders.add(reach.scale(1.25));

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f mat = poseStack.last().pose();

        if (jetting) {
            float flicker = 0.9F + 0.12F * Mth.sin(age * 2.2F);
            Vec3 down = new Vec3(0, -1.8 * flicker, 0);
            for (double side : new double[]{-0.35, 0, 0.35}) {
                Vec3 from = right.scale(side).add(0, side == 0 ? 1.7 : 1.2, 0);
                LaserBeamFx.laser(vc, mat, from, from.add(down), 0.025F, 0.7F);
                Vec3 low = right.scale(side * 0.6).add(0, 0.5, 0);
                LaserBeamFx.laser(vc, mat, low, low.add(down.scale(0.6)), 0.015F, 0.45F);
            }
        }
        if (state == FluxiteConstructEntity.STATE_IDLE || !entity.isAlive()) return;

        switch (state) {
            case FluxiteConstructEntity.STATE_HAND_CHARGE -> {
                float charge = Mth.clamp(time / FluxiteConstructEntity.HAND_CHARGE_TICKS, 0, 1);
                LaserBeamFx.smallCharge(vc, mat, rightHand, charge);
                LaserBeamFx.smallCharge(vc, mat, leftHand, charge);
            }
            case FluxiteConstructEntity.STATE_HAND_FIRE -> {
                for (Vec3 hand : new Vec3[]{rightHand, leftHand}) {
                    LaserBeamFx.smallFire(vc, mat, hand, end, time, FluxiteConstructEntity.HAND_FIRE_TICKS);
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
            case FluxiteConstructEntity.STATE_MELEE -> {
                float blade = entity.getMeleeBladeLength(partialTick);
                if (blade <= 0.02F) break;
                Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
                float pitch = entity.getMeleeArmAngle(partialTick);
                float sweep = entity.getMeleeSweep(partialTick);
                Vec3 horizontal = forward.scale(Mth.cos(sweep)).add(right.scale(-Mth.sin(sweep))).normalize();
                Vec3 arm = horizontal.scale(Mth.sin(pitch)).add(0, -Mth.cos(pitch), 0).normalize();
                Vec3 hand = shoulders.add(right.scale(6.0 / 16.0)).add(forward.scale(1.0 / 16.0))
                        .add(arm.scale(7.0 / 16.0));
                Vec3 tip = hand.add(arm.scale(blade));
                LaserBeamFx.laser(vc, mat, hand, tip, 0.045F, 0.95F);
                LaserBeamFx.orb(vc, mat, hand, 0.09F);
                LaserBeamFx.orb(vc, mat, tip, 0.05F);
            }
            default -> { }
        }
    }
}
