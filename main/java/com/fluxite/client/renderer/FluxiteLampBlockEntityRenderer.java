package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.block.FluxiteLampBlockEntity;
import com.fluxite.block.LampOrientation;
import com.fluxite.client.model.FluxiteLampModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.cache.object.GeoBone;

public class FluxiteLampBlockEntityRenderer extends GlowingBlockEntityRenderer<FluxiteLampBlockEntity> {

	private static final String GLOW_BONE = "bb_main";

	public FluxiteLampBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new FluxiteLampModel());
	}

	/** Applies the lamp's full 24-way orientation about the block's centre, then lets GeckoLib draw the model
	 *  (base pass and glow pass both happen inside this transform, so they always agree). It is done here,
	 *  not in rotateBlock, because render() is handed the block entity directly - nothing has to be
	 *  captured and carried between GeckoLib callbacks.
	 *  Order is yaw, pitch, then roll about the front axis: exactly the matrix LampOrientation assumes. */
	@Override
	public void render(FluxiteLampBlockEntity animatable, float partialTick, PoseStack poseStack,
					   MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
		BlockState state = animatable.getBlockState();
		poseStack.pushPose();
		if (state.hasProperty(FluxiteLampBlock.FACING) && state.hasProperty(FluxiteLampBlock.SPIN)) {
			Direction front = state.getValue(FluxiteLampBlock.FACING);
			int yaw = LampOrientation.yawQuarters(front);
			int pitch = LampOrientation.pitchQuarters(front);
			int spin = state.getValue(FluxiteLampBlock.SPIN);

			poseStack.translate(0.5, 0.5, 0.5);
			if (yaw != 0) poseStack.mulPose(Axis.YP.rotationDegrees(90f * yaw));
			if (pitch != 0) poseStack.mulPose(Axis.XP.rotationDegrees(90f * pitch));
			if (spin != 0) poseStack.mulPose(Axis.ZP.rotationDegrees(90f * spin));
			poseStack.translate(-0.5, -0.5, -0.5);
		}
		super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
		poseStack.popPose();
	}

	/** Intentionally empty: GeckoLib's own facing rotation would stack on top of render()'s. */
	@Override
	protected void rotateBlock(Direction facing, PoseStack poseStack) {
	}

	@Override
	protected void drawGlow(PoseStack poseStack, FluxiteLampBlockEntity animatable, GeoBone bone,
							MultiBufferSource bufferSource, boolean isReRender, float partialTick,
							int packedLight, int packedOverlay, int renderColor) {
		if (!bone.getName().equals(GLOW_BONE)) return;
		int glowColor = 0xFFFFFFFF;
		drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
				bufferSource.getBuffer(RenderSupport.EMISSIVE), isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
	}
}
