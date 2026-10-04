package com.fluxite.client.renderer;

import com.fluxite.block.InfusedCapacitorBlockEntity;
import com.fluxite.client.model.CapacitorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;

public class InfusedCapacitorBlockEntityRenderer extends GlowingBlockEntityRenderer<InfusedCapacitorBlockEntity> {

    private static final float ALWAYS_GLOW_MIN = 0.35f;

    public InfusedCapacitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CapacitorModel("infused_capacitor"));
    }

    @Override
    protected void drawGlow(PoseStack poseStack, InfusedCapacitorBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        String name = bone.getName();
        boolean fins = name.startsWith("fins");
        boolean rim = name.equals("emmisive");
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
