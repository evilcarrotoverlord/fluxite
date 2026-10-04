package com.fluxite.client.renderer;

import com.fluxite.block.SynapticCapacitorBlockEntity;
import com.fluxite.client.model.CapacitorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;

public class SynapticCapacitorBlockEntityRenderer extends GlowingBlockEntityRenderer<SynapticCapacitorBlockEntity> {

    private static final RenderType GLASS = RenderType.entityTranslucent(RenderSupport.ATLAS);

    public SynapticCapacitorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CapacitorModel("synaptic_capacitor"));
    }

    @Override
    protected boolean shouldDrawBasePass(GeoBone bone) {
        return !"Glass".equals(bone.getName());
    }

    @Override
    protected void drawGlow(PoseStack poseStack, SynapticCapacitorBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        if ("Glass".equals(bone.getName())) {
            drawBone(poseStack, animatable, bone, GLASS, bufferSource,
                    bufferSource.getBuffer(GLASS), isReRender, partialTick, packedLight, packedOverlay, renderColor);
            return;
        }
        if (!bone.getName().startsWith("fins")) return;
        float glow = animatable.clientGlow;
        if (glow <= 0.001f) return;
        int glowColor = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
        VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
        drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
    }
}
