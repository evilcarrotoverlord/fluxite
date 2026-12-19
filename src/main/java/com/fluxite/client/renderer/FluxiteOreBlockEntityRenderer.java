package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteOreBlockEntity;
import com.fluxite.client.model.FluxiteOreModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Draws the ore geo with two textures: the stone/deepslate shell is lit normally and the fluxite
 *  core is redrawn full-bright, matching the emissive look of the old overlay. */
public class FluxiteOreBlockEntityRenderer extends GeoBlockRenderer<FluxiteOreBlockEntity> {

	// Compensates for the desaturated fluxiteblock atlas on fluxite ore crystals.
	private static final int ORE_SATURATE_COLOR = 0xFF185151;

	public FluxiteOreBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
		super(new FluxiteOreModel());
	}

	@Override
	public void renderRecursively(PoseStack poseStack, FluxiteOreBlockEntity animatable, GeoBone bone,
								  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
								  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
								  int renderColor) {
		switch (bone.getName()) {
			case "stone" -> {
				RenderType shell = OreRenderTypes.shell(block(animatable));
				super.renderRecursively(poseStack, animatable, bone, shell, bufferSource,
						bufferSource.getBuffer(shell), isReRender, partialTick,
						shellLight(animatable, packedLight), packedOverlay, renderColor);
			}
			case "ore" -> super.renderRecursively(poseStack, animatable, bone, OreRenderTypes.ORE, bufferSource,
					bufferSource.getBuffer(OreRenderTypes.ORE), isReRender, partialTick, RenderSupport.FULL_BRIGHT,
					packedOverlay, ORE_SATURATE_COLOR);
			default -> super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
					isReRender, partialTick, packedLight, packedOverlay, renderColor);
		}
	}

	private static Block block(FluxiteOreBlockEntity animatable) {
		return animatable.getBlockState().getBlock();
	}

	/**
	 * The vanilla ore model is lit per face, from the air cell each face looks into. A block entity
	 * is lit from its own cell instead, and an ore is a full solid block, so that cell is dark while
	 * a nearby torch only tints it through the warm, low-level lightmap - which is what made the
	 * stone shell read brown in world. Sample the brightest neighbouring cell so the shell gets the
	 * same light as the faces around it.
	 */
	private static int shellLight(FluxiteOreBlockEntity animatable, int packedLight) {
		Level level = animatable.getLevel();
		if (level == null) return packedLight;
		BlockPos pos = animatable.getBlockPos();
		int best = LevelRenderer.getLightColor(level, pos);
		for (Direction direction : Direction.values()) {
			int candidate = LevelRenderer.getLightColor(level, pos.relative(direction));
			if (brightness(candidate) > brightness(best)) {
				best = candidate;
			}
		}
		return best;
	}

	/** Sky light counts double: it is the neutral part of the lightmap, block light is warm. */
	private static int brightness(int packedLight) {
		int sky = packedLight >> 20 & 0xF;
		int block = packedLight >> 4 & 0xF;
		return sky * 2 + block;
	}
}
