package com.fluxite.client.renderer;

import com.fluxite.FluxiteMod;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Renderer plumbing shared across the block renderers: the constants for the emissive "glow" pass,
 * and the lighting rule the full-blocking collector-style blocks use.
 * <p>
 * The separate {@code *_glow.png} atlases are gone: the glow art now lives in the same
 * {@code fluxiteblock.png} atlas as the base art, so a glowing model is drawn a second time with
 * its UVs shifted down onto that strip and its alpha driven by the glow level.
 */
final class RenderSupport {

    /** The one atlas every block model and glow pass samples. */
    static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");

    /** Packed light for "draw at full brightness, ignore world light". */
    static final int FULL_BRIGHT = 15728880;

    /** 19/64 of the atlas height: the glow art sits 16+3 px below the base art. */
    static final float V_SHIFT = 0.296875f;

    static final RenderType EMISSIVE = RenderType.entityTranslucentEmissive(ATLAS);

    /**
     * Packed light for a block that fully blocks light (its own cell is always light level 0), so
     * it is lit from the cell above - the same light a regular block's upper faces would use.
     * Returns {@code packedLight} unchanged when the block entity has no level yet.
     */
    static int lightFromCellAbove(BlockEntity animatable, int packedLight) {
        Level level = animatable.getLevel();
        if (level == null) return packedLight;
        return LevelRenderer.getLightColor(level, animatable.getBlockPos().above());
    }

    private RenderSupport() {
    }
}