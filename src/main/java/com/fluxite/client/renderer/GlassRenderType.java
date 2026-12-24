package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Translucent entity-style glass that tints but never hides: it writes no depth, so whatever is
 *  inside the pane is drawn in full even if it is rendered after the glass. Shared by every
 *  atlas-textured "glass" bone. */
final class GlassRenderType {

    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("fluxite", "textures/block/fluxiteblock.png");

    static final RenderType ATLAS_GLASS = create("fluxite_glass", RenderStateShard.CULL);
    /** For mirrored models, where the winding is flipped and culling would drop the near faces. */
    static final RenderType ATLAS_GLASS_TWO_SIDED = create("fluxite_glass_two_sided", RenderStateShard.NO_CULL);

    private static RenderType create(String name, RenderStateShard.CullStateShard cull) {
        return RenderType.create(name, DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                1536, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.RENDERTYPE_ENTITY_TRANSLUCENT_SHADER)
                        .setTextureState(new RenderStateShard.TextureStateShard(TEXTURE, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(cull)
                        .setLightmapState(RenderStateShard.LIGHTMAP)
                        .setOverlayState(RenderStateShard.OVERLAY)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false));
    }

    private GlassRenderType() {
    }
}
