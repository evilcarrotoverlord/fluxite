package com.fluxite.client.renderer;

import com.fluxite.block.CollectorExtenderBlockEntity;
import com.fluxite.client.model.CollectorExtenderModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** GeckoLib's GeoBlockRenderer already yaw-rotates the model off the block's FACING property
 *  (rotateBlock: NORTH=180, SOUTH=90, EAST=0, WEST=270), so the per-slot FACING chosen in
 *  CollectorExtenderBlock#calculateRingState is the only rotation applied. */
public class CollectorExtenderBlockEntityRenderer extends GeoBlockRenderer<CollectorExtenderBlockEntity> {

	// Compensates for the desaturated fluxiteblock atlas on the extender's fluxite parts (slightly lightened).
	private static final int SATURATE_COLOR = 0xFF3A9A9A;

	public CollectorExtenderBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new CollectorExtenderModel());
	}

	/** Set for the block entity being drawn, before its bones are. */
	private int[] faceLights;

	@Override
	public void render(CollectorExtenderBlockEntity animatable, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		packedLight = RenderSupport.lightFromCellAbove(animatable, packedLight);
		this.faceLights = CellLightVertexConsumer.faceLights(animatable, packedLight);
		super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
	}

	@Override
	public void renderRecursively(PoseStack poseStack, CollectorExtenderBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		boolean saturate = bone.getName().equals("saturate 1") || bone.getName().equals("saturate 2");
		VertexConsumer out = saturate ? new TopTintVertexConsumer(buffer, SATURATE_COLOR, poseStack.last().normal()) : buffer;
		super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource,
				new CellLightVertexConsumer(out, this.faceLights),
				isReRender, partialTick, packedLight, packedOverlay, renderColor);
	}
}
