package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxiteLampBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Lamp geo model, using its own atlas whose body region is desaturated so the dye tint reads as one
 *  of the sixteen Minecraft colours. The inner cage keeps the neutral metal tones from the atlas. */
public class FluxiteLampModel extends FluxiteBlockGeoModel<FluxiteLampBlockEntity> {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxite_lamp.png");

    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(TEXTURE);

    public FluxiteLampModel() {
        super("fluxite_lamp", "geo/fluxite_lamp.geo.json", CUTOUT);
    }

    @Override
    public ResourceLocation getTextureResource(FluxiteLampBlockEntity object) {
        return TEXTURE;
    }

    @Override
    public RenderType getRenderType(FluxiteLampBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}
