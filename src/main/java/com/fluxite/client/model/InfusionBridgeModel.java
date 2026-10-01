package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.compat.draconicevolution.InfusionBridgeBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/** Static infusion_bridge.geo.json model: the central pedestal (bb_main), the output filament
 *  (out) and the intake filament (in). Renders translucent so the semi-transparent window texels
 *  in the 0.1-thick slats show through; orientation follows the block's FACING (north faces the
 *  player, ports on the sides - with FACING=NORTH the intake lands on the world-east face). */
public class InfusionBridgeModel extends DefaultedBlockGeoModel<InfusionBridgeBlockEntity> {

    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public InfusionBridgeModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "infusion_bridge"));
    }

    @Override
    public ResourceLocation getModelResource(InfusionBridgeBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/infusion_bridge.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(InfusionBridgeBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(InfusionBridgeBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }
}