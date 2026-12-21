package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteLampBlock;
import com.fluxite.block.FluxiteLampBlockEntity;
import com.fluxite.client.model.FluxiteLampModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.cache.object.GeoBone;

import java.util.Set;

public class FluxiteLampBlockEntityRenderer extends GlowingBlockEntityRenderer<FluxiteLampBlockEntity> {

	private static final Set<String> TINTED_BONES = Set.of("base", "north", "east", "south", "west");
	private static final RenderType LAMP_EMISSIVE =
			RenderType.entityTranslucentEmissive(FluxiteLampModel.TEXTURE);

	public FluxiteLampBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new FluxiteLampModel());
	}

	/** All orientation is baked into the new model; GeckoLib must not apply its own facing rotation. */
	@Override
	protected void rotateBlock(Direction facing, PoseStack poseStack) {
	}

	@Override
	public void renderRecursively(PoseStack poseStack, FluxiteLampBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		BlockState state = animatable.getBlockState();
		int config = state.getValue(FluxiteLampBlock.CONFIG);
		String name = bone.getName();
		bone.setHidden(isHidden(name, state, config));

		float offsetY = offsetY(name, config);
		if (offsetY != 0f) {
			poseStack.pushPose();
			poseStack.translate(0f, offsetY, 0f);
			super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
					isReRender, partialTick, packedLight, packedOverlay, renderColor);
			poseStack.popPose();
		} else {
			super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
					isReRender, partialTick, packedLight, packedOverlay, renderColor);
		}
	}

	/** Shared with HeldItemPose so the item matches a placed block. */
	static boolean isHidden(String name, BlockState state, int config) {
		return switch (name) {
			case "1", "1config1", "1config2" -> config >= 3;
			case "2" -> config < 3;
			// 0..2 keep the whole layout-2 cage off; 3 = both configs off, 4/5 = one at a time.
			case "2config1" -> config != 4;
			case "2config2" -> config != 5;
			case "north" -> !state.getValue(FluxiteLampBlock.NORTH);
			case "east" -> !state.getValue(FluxiteLampBlock.EAST);
			case "south" -> !state.getValue(FluxiteLampBlock.SOUTH);
			case "west" -> !state.getValue(FluxiteLampBlock.WEST);
			default -> false;
		};
	}

	static float offsetY(String name, int config) {
		if (name.equals("1config1") && (config == 1 || config == 2)) {
			return -2f / 16f;
		}
		if (name.equals("1config2") && config == 2) {
			return -2f / 16f;
		}
		return 0f;
	}

	private static int tint(FluxiteLampBlockEntity animatable) {
		return 0xFF000000 | animatable.getDisplayColor().getTextureDiffuseColor();
	}

	@Override
	protected void drawBone(PoseStack poseStack, FluxiteLampBlockEntity animatable, GeoBone bone,
							RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
							boolean isReRender, float partialTick, int packedLight, int packedOverlay,
							int renderColor) {
		int color = TINTED_BONES.contains(bone.getName()) ? tint(animatable) : 0xFFFFFFFF;
		super.drawBone(poseStack, animatable, bone, renderType, bufferSource, buffer,
				isReRender, partialTick, packedLight, packedOverlay, color);
	}

	@Override
	protected void drawGlow(PoseStack poseStack, FluxiteLampBlockEntity animatable, GeoBone bone,
							MultiBufferSource bufferSource, boolean isReRender, float partialTick,
							int packedLight, int packedOverlay, int renderColor) {
		if (bone.isHidden() || !TINTED_BONES.contains(bone.getName())) return;
		drawBone(poseStack, animatable, bone, LAMP_EMISSIVE, bufferSource,
				bufferSource.getBuffer(LAMP_EMISSIVE), isReRender, partialTick, RenderSupport.FULL_BRIGHT,
				packedOverlay, tint(animatable));
	}
}
