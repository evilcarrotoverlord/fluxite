package com.fluxite.client.renderer;

import com.fluxite.block.SynapticCapacitorBlockEntity;
import com.fluxite.client.model.CapacitorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import com.mojang.math.Axis;
import software.bernie.geckolib.cache.object.GeoBone;

public class SynapticCapacitorBlockEntityRenderer extends GlowingBlockEntityRenderer<SynapticCapacitorBlockEntity> {

    private static final java.util.Set<String> STATE_BONES = java.util.Set.of(
            "single", "corner 1", "corner 2", "straight 1", "straight 2", "center", "face");

    public SynapticCapacitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CapacitorModel("synaptic_capacitor"));
    }

    @Override
    public void render(SynapticCapacitorBlockEntity animatable, float partialTick, PoseStack poseStack,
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
    protected boolean shouldDrawBasePass(GeoBone bone) {
        String name = bone.getName();
        if (name.startsWith("Glass")) return false; // drawn in glow pass
        return true;
    }

    @Override
    public void renderRecursively(PoseStack poseStack, SynapticCapacitorBlockEntity animatable, GeoBone bone,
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
    protected void drawGlow(PoseStack poseStack, SynapticCapacitorBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        String name = bone.getName();
        if (name.startsWith("Glass")) {
            RenderType glass = animatable.getMultiblockMirror()
                    ? GlassRenderType.ATLAS_GLASS_TWO_SIDED : GlassRenderType.ATLAS_GLASS;
            drawBone(poseStack, animatable, bone, glass, bufferSource,
                    bufferSource.getBuffer(glass), isReRender, partialTick, packedLight, packedOverlay, renderColor);
            return;
        }
        if (!name.startsWith("fins")) return;
        float glow = animatable.clientGlow;
        if (glow <= 0.001f) return;
        int glowColor = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
        VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
        drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
    }
}
