package com.fluxite.client.renderer;

import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.client.ReceiverBeamSoundHandler;
import com.fluxite.client.model.CollectorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Renders the collector model. The sun-beam itself is drawn from the AFTER_ENTITIES pass by
 *  SunBeamRenderHandler (not here), so it keeps rendering even when this block-entity renderer
 *  is frustum-culled - e.g. the receiver sitting under the player's feet. */
public class ReceiverBlockEntityRenderer extends GeoBlockRenderer<ReceiverBlockEntity> {

	// Compensates for the desaturated fluxiteblock atlas on the collector's fluxite part (slightly lightened).
	private static final int SATURATE_COLOR = 0xFF3A9A9A;

	public ReceiverBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new CollectorModel());
	}

	/** Set for the block entity being drawn, before its bones are. */
	private int[] faceLights;

	@Override
	public void render(ReceiverBlockEntity animatable, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		ReceiverBeamSoundHandler.tick(animatable);
		packedLight = RenderSupport.lightFromCellAbove(animatable, packedLight);
		this.faceLights = CellLightVertexConsumer.faceLights(animatable, packedLight);
		super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
	}

	@Override
	public void renderRecursively(PoseStack poseStack, ReceiverBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		VertexConsumer out = bone.getName().equals("saturate")
				? new TopTintVertexConsumer(buffer, SATURATE_COLOR, poseStack.last().normal()) : buffer;
		super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource,
				new CellLightVertexConsumer(out, this.faceLights),
				isReRender, partialTick, packedLight, packedOverlay, renderColor);
	}
}
