package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/**
 * Shared plumbing for every block model in the mod: one geo file, one texture atlas
 * ({@code textures/block/fluxiteblock.png}), one render type.
 * <p>
 * The asset id handed to {@link DefaultedBlockGeoModel} is also what GeckoLib derives the
 * animation path from, so it must stay the real id. It is not always the geo file's name
 * (the battery's {@code fluxite_battery} id maps to {@code geo/battery.geo.json}), which is
 * why {@code geoPath} is passed separately instead of being derived from the id.
 * <p>
 * Subclass only to add a {@code setCustomAnimations} override; a model with no animation can be
 * used directly: {@code new FluxiteBlockGeoModel<>(id, geo, CUTOUT)}.
 */
public class FluxiteBlockGeoModel<T extends GeoAnimatable> extends DefaultedBlockGeoModel<T> {

    private static final ResourceLocation ATLAS =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");

    // Hoisted: the atlas never changes, so the RenderTypes are built once, not per frame.
    /** Opaque cutout. Default for models with no alpha in their geometry. */
    protected static final RenderType CUTOUT = RenderType.entityCutoutNoCull(ATLAS);
    /** Keeps texture alpha, for models whose geo relies on it (battery glass, energy cores). */
    protected static final RenderType TRANSLUCENT = RenderType.entityTranslucent(ATLAS);

    private final String geoPath;
    private final RenderType renderType;

    /**
     * @param assetName   registry name of the animated asset, e.g. {@code fluxite_battery}
     * @param geoPath     geo file path relative to {@code assets/fluxite/}, e.g. {@code geo/battery.geo.json}
     * @param renderType  {@link #CUTOUT} or {@link #TRANSLUCENT}
     */
    public FluxiteBlockGeoModel(String assetName, String geoPath, RenderType renderType) {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, assetName));
        this.geoPath = geoPath;
        this.renderType = renderType;
    }

    @Override
    public ResourceLocation getModelResource(T object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, geoPath);
    }

    @Override
    public ResourceLocation getTextureResource(T object) {
        return ATLAS;
    }

    @Override
    public RenderType getRenderType(T animatable, ResourceLocation texture) {
        return renderType;
    }
}