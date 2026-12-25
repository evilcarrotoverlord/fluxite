package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Draws any block entity as an anomalous block. To use it, register it for the block entity type
 *  and give the block RenderShape.ENTITYBLOCK_ANIMATED. */
public class AnomalyBlockEntityRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {

    @Override
    public void render(T entity, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       int packedLight, int packedOverlay) {
        AnomalyRender.block(poseStack, buffers);
    }
}
