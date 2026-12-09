package com.fluxite.client.renderer;

import com.fluxite.block.BaseCapacitorBlockEntity;
import com.fluxite.block.InfusedCapacitorBlockEntity;
import com.fluxite.client.model.CapacitorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.mojang.math.Axis;
import software.bernie.geckolib.cache.object.GeoBone;

public class InfusedCapacitorBlockEntityRenderer extends GlowingBlockEntityRenderer<InfusedCapacitorBlockEntity> {

    private static final float ALWAYS_GLOW_MIN = 0.35f;

    private static final java.util.Set<String> STATE_BONES = java.util.Set.of(
            "single", "corner 1", "corner 2", "straight 1", "straight 2", "center", "face");

    public InfusedCapacitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CapacitorModel("infused_capacitor"));
    }

    @Override
    public void render(InfusedCapacitorBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        int yaw = animatable.getMultiblockYaw();
        boolean mirror = animatable.getMultiblockMirror();
        if (yaw != 0 || mirror) {
            poseStack.pushPose();
            poseStack.translate(0.5, 0.5, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
            int pitch = animatable.getMultiblockPitch();
            if (pitch != 0) poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            int roll = animatable.getMultiblockRoll();
            if (roll != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(roll));
            if (mirror) poseStack.scale(1f, -1f, 1f);
            poseStack.translate(-0.5, -0.5, -0.5);
            super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
            poseStack.popPose();
        } else {
            super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, InfusedCapacitorBlockEntity animatable, GeoBone bone,
                                  net.minecraft.client.renderer.RenderType renderType, MultiBufferSource bufferSource,
                                  VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight,
                                  int packedOverlay, int renderColor) {
        if (STATE_BONES.contains(bone.getName())) {
            String active = animatable.getMultiblockRole();
            if (!bone.getName().equals(active)) {
                return;
            }
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    @Override
    protected void drawGlow(PoseStack poseStack, InfusedCapacitorBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        String name = bone.getName();
        boolean fins = name.startsWith("fins");
        boolean rim = name.startsWith("emmisive");
        if (!fins && !rim) return;

        if (fins) {
            float glow = animatable.clientGlow;
            if (glow <= 0.001f) return;
            int glowColor = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
            VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
            drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                    shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
        } else {
            float glow = Math.max(animatable.clientGlow, ALWAYS_GLOW_MIN);
            int glowColor = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
            drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                    bufferSource.getBuffer(RenderSupport.EMISSIVE), isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
        }
    }
}
