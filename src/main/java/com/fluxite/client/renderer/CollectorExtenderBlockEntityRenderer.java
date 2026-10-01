package com.fluxite.client.renderer;

import com.fluxite.block.CollectorExtenderBlockEntity;
import com.fluxite.client.model.CollectorExtenderModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** GeckoLib's GeoBlockRenderer already yaw-rotates the model off the block's FACING property
 *  (rotateBlock: NORTH=180, SOUTH=90, EAST=0, WEST=270), so the per-slot FACING chosen in
 *  CollectorExtenderBlock#calculateRingState is the only rotation applied. */
public class CollectorExtenderBlockEntityRenderer extends GeoBlockRenderer<CollectorExtenderBlockEntity> {

    public CollectorExtenderBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CollectorExtenderModel());
    }

    @Override
    public void render(CollectorExtenderBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // The block fully blocks light (its own cell is always light level 0), so light the model
        // from the cell above — the same light a regular block's upper faces would use.
        Level level = animatable.getLevel();
        if (level != null) {
            packedLight = LevelRenderer.getLightColor(level, animatable.getBlockPos().above());
        }
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }
}