package com.fluxite.client.model;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.GeoModel;

/** Shared GeckoLib item model pinned to explicit asset paths, so block items can reuse the
 *  same geo/texture files as their in-world block entity models. Uses translucent rendering
 *  so the semi-transparent glass texels in fluxiteblock.png show through in item form too. */
public class FluxiteItemGeoModel<T extends Item & GeoAnimatable> extends GeoModel<T> {

    private final ResourceLocation model;
    private final ResourceLocation texture;
    private final ResourceLocation animation;
    private RenderType renderType; // resolved once (texture is fixed per item)

    public FluxiteItemGeoModel(ResourceLocation model, ResourceLocation texture, ResourceLocation animation) {
        this.model = model;
        this.texture = texture;
        this.animation = animation;
    }

    @Override
    public ResourceLocation getModelResource(T animatable) {
        return this.model;
    }

    @Override
    public ResourceLocation getTextureResource(T animatable) {
        return this.texture;
    }

    @Override
    public ResourceLocation getAnimationResource(T animatable) {
        return this.animation;
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture) {
        if (this.renderType == null) {
            // Rebuilt once per item (the texture parameter is fixed for the life of the model).
            this.renderType = RenderType.entityTranslucent(texture);
        }
        return this.renderType;
    }
}
