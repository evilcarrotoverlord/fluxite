package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.SolarGeneratorBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** The solar generator's GeckoLib model, rendered off the shared fluxiteblock.png atlas
 *  (geo/fluxite_solar_generator.geo.json). Static - no animated bones. */
public class SolarGeneratorModel extends DefaultedBlockGeoModel<SolarGeneratorBlockEntity> {
    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public SolarGeneratorModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "fluxite_solar_generator"));
    }

    @Override
    public ResourceLocation getModelResource(SolarGeneratorBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/fluxite_solar_generator.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(SolarGeneratorBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(SolarGeneratorBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}