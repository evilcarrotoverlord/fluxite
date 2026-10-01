package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.BaseCapacitorBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

public class CapacitorModel<T extends BaseCapacitorBlockEntity> extends DefaultedBlockGeoModel<T> {
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    private final String registryName;

    public CapacitorModel(String registryName) {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, registryName));
        this.registryName = registryName;
    }

    @Override
    public ResourceLocation getModelResource(T object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/" + registryName + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}
