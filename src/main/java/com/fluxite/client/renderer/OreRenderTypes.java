package com.fluxite.client.renderer;

import com.fluxite.registry.ModBlocks;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Per-bone render types for the ore geo: the geo UVs are authored for the vanilla 16x16 stone
 *  (and deepslate) texture plus the fluxite atlas, so the shell and core cannot share one texture. */
final class OreRenderTypes {

	private static final RenderType STONE = RenderType.entityCutout(
			ResourceLocation.withDefaultNamespace("textures/block/stone.png"));
	private static final RenderType DEEPSLATE = RenderType.entityCutout(
			ResourceLocation.withDefaultNamespace("textures/block/deepslate.png"));
	static final RenderType ORE = RenderSupport.EMISSIVE;

	private OreRenderTypes() {
	}

	static RenderType shell(Block block) {
		return block == ModBlocks.DEEPSLATE_FLUXITE_ORE.get() ? DEEPSLATE : STONE;
	}
}
