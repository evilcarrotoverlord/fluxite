package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.CrystallizedResidueBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** The residue crystal. It uses the shared block atlas and an emissive render type, so it
 *  stays lit in the dark. */
public class CrystallizedResidueModel extends FluxiteBlockGeoModel<CrystallizedResidueBlockEntity> {
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");

    public CrystallizedResidueModel() {
        super("crystallized_residue", "geo/crystallized_residue.geo.json", TRANSLUCENT);
    }

    @Override
    public ResourceLocation getTextureResource(CrystallizedResidueBlockEntity object) {
        return TEXTURE;
    }

    @Override
    public RenderType getRenderType(CrystallizedResidueBlockEntity animatable, ResourceLocation texture) {
        return RenderType.entityTranslucentEmissive(TEXTURE);
    }
}
