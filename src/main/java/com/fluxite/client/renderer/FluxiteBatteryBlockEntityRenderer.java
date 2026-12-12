package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.client.model.FluxiteBatteryModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * Static battery renderer. Geometry comes from {@code geo/battery.geo.json}; frame bones are
 * hidden by the model. The charge-bar cube is drawn emissively with a tier tint and a rebuilt
 * 16x3 UV strip that scrolls from u 16 (empty) to u 32 (full).
 */
public class FluxiteBatteryBlockEntityRenderer extends GeoBlockRenderer<FluxiteBatteryBlockEntity> {

	private static final int[] TIER_COLORS = {
			0x39D34F,
			0xD9A441,
			0x3FD4E0
	};
	/** Corner accents glow and stay translucent so the cage reads as glass, not solid. */
	private static final int CORNER_TINT = 0xB4FFFFFF;
	private static final int BASE_COLOR = 0xFFFFFF;

	private MultiBufferSource currentBufferSource;

	public FluxiteBatteryBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new FluxiteBatteryModel());
	}

	@Override
	public void renderRecursively(PoseStack poseStack, FluxiteBatteryBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
		this.currentBufferSource = bufferSource;
		super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
				isReRender, partialTick, packedLight, packedOverlay, renderColor);
	}

	@Override
	public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
								  int packedLight, int packedOverlay, int renderColor) {
		if (bone.isHidden()) return;
		if ("charge bar".equals(bone.getName())) {
			FluxiteBatteryBlockEntity animatable = getAnimatable();
			float fill = Math.max(0.0f, Math.min(1.0f, animatable.getChargeFraction()));
			int color = 0xFF000000 | tierColorFor(animatable);
			VertexConsumer emissive = buffer;
			if (currentBufferSource != null) {
				emissive = currentBufferSource.getBuffer(RenderSupport.EMISSIVE);
				emissive = this.checkAndRefreshBuffer(false, emissive, currentBufferSource, RenderSupport.EMISSIVE);
			}
			for (GeoCube cube : bone.getCubes()) {
				poseStack.pushPose();
				ChargeBarUvConsumer consumer = new ChargeBarUvConsumer(emissive, fill);
				renderCube(poseStack, cube, consumer, RenderSupport.FULL_BRIGHT, packedOverlay, color);
				consumer.finish();
				poseStack.popPose();
			}
			return;
		}
		if (bone.getName().startsWith("corner_")) {
			VertexConsumer emissive = buffer;
			if (currentBufferSource != null) {
				emissive = currentBufferSource.getBuffer(RenderSupport.EMISSIVE);
				emissive = this.checkAndRefreshBuffer(false, emissive, currentBufferSource, RenderSupport.EMISSIVE);
			}
			for (GeoCube cube : bone.getCubes()) {
				poseStack.pushPose();
				renderCube(poseStack, cube, emissive, RenderSupport.FULL_BRIGHT, packedOverlay, CORNER_TINT);
				poseStack.popPose();
			}
			return;
		}
		super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, renderColor);
	}

	private static int tierColorFor(FluxiteBatteryBlockEntity animatable) {
		int tier = animatable.getStorageTier();
		if (tier >= 0 && tier < TIER_COLORS.length) return TIER_COLORS[tier];
		return BASE_COLOR;
	}
}
