package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxiteLampBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Lamp geo model on the shared fluxite block atlas. */
public class FluxiteLampModel extends FluxiteBlockGeoModel<FluxiteLampBlockEntity> {

    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");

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
