package com.fluxite.client.renderer;

import com.fluxite.block.HeaterBlockEntity;
import com.fluxite.client.model.HeaterModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.entity.BlockEntity;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class HeaterBlockEntityRenderer extends GeoBlockRenderer<HeaterBlockEntity> {

    public HeaterBlockEntityRenderer() {
        super(new HeaterModel());
    }

    @Override
    public void render(HeaterBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        packedLight = RenderSupport.lightFromCellAbove(animatable, packedLight);
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }

    @Override
    public void renderRecursively(PoseStack poseStack, HeaterBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  int renderColor) {
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);

        if (bone.getName().equals("fins") && animatable.storedEnergy >= animatable.consumptionPerTick()) {
            float heat = 1.0F;
            int heatColor = ((int) (heat * 255.0F) << 24) | 0xFFFFFF;
            VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
            super.renderRecursively(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                    shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, heatColor);
        }
    }
}