package com.fluxite.client.renderer;

import com.fluxite.block.ResidueExtractorBlockEntity;
import com.fluxite.client.model.ResidueExtractorModel;
import com.fluxite.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.cache.object.GeoBone;

/** Renders the residue extractor and, when a crystal is loaded, shows a crystallized residue
 *  block at the model's crystal bone. */
public class ResidueExtractorBlockEntityRenderer extends GlowingBlockEntityRenderer<ResidueExtractorBlockEntity> {
	private static final BlockState CRYSTAL_STATE = ModBlocks.CRYSTALLIZED_RESIDUE.get().defaultBlockState();

	public ResidueExtractorBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new ResidueExtractorModel());
	}

	@Override
	public void renderRecursively(PoseStack poseStack, ResidueExtractorBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		if ("crystal".equals(bone.getName())) {
			bone.setHidden(true);
			super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
					isReRender, partialTick, packedLight, packedOverlay, renderColor);
			if (!isReRender && animatable.hasCrystal()) {
				// Pose is at the bone; cube origin is (-2,10,-2) px, size 4 px.
				poseStack.pushPose();
				poseStack.translate(-0.125f, 0.625f, -0.125f);
				poseStack.scale(0.25f, 0.25f, 0.25f);
				Minecraft.getInstance().getBlockRenderer().renderSingleBlock(CRYSTAL_STATE, poseStack, bufferSource,
						packedLight, OverlayTexture.NO_OVERLAY);
				poseStack.popPose();
			}
			return;
		}
		super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
				isReRender, partialTick, packedLight, packedOverlay, renderColor);
	}
}
