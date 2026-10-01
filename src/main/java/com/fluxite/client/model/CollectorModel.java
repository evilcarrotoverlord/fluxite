package com.fluxite.client.model;

import com.fluxite.FluxiteMod;

import com.fluxite.block.ReceiverBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

public class CollectorModel extends DefaultedBlockGeoModel<ReceiverBlockEntity> {
    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public CollectorModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "collector"));
    }

    @Override
    public ResourceLocation getModelResource(ReceiverBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/collector.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(ReceiverBlockEntity object) {
        // Shared fluxiteblock.png atlas - collector.geo.json's UVs are authored against it.
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(ReceiverBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}
