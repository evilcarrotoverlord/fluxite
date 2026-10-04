package com.fluxite.client.renderer;

import com.fluxite.block.BaseCapacitorBlockEntity;
import com.fluxite.client.model.CapacitorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;

public class BaseCapacitorBlockEntityRenderer extends GlowingBlockEntityRenderer<BaseCapacitorBlockEntity> {

    public BaseCapacitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CapacitorModel("capacitor"));
    }

    @Override
    protected void drawGlow(PoseStack poseStack, BaseCapacitorBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        if (!bone.getName().startsWith("fins")) return;
        float glow = animatable.clientGlow;
        if (glow <= 0.001f) return;
        int glowColor = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
        VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
        drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
    }
}
