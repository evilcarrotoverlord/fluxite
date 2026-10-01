package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.FluxiteLampBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** The fluxite lamp's GeckoLib model - same shared fluxiteblock.png atlas as every other
 *  block, but its own fluxite_lamp.geo.json (a 14x14x14 emissive cube + decorative frame). */
public class FluxiteLampModel extends DefaultedBlockGeoModel<FluxiteLampBlockEntity> {
    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public FluxiteLampModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "fluxite_lamp"));
    }

    @Override
    public ResourceLocation getModelResource(FluxiteLampBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/fluxite_lamp.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(FluxiteLampBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(FluxiteLampBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}