package com.fluxite.client.model;

import com.fluxite.FluxiteMod;
import com.fluxite.block.CollectorExtenderBlock;
import com.fluxite.block.CollectorExtenderBlockEntity;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/**
 * collector_extender.geo.json carries two authored orientations: the "collector extender s-w"
 * bone set (straight sides) and the "collector extender w" bone set (corners).
 * setCustomAnimations hides the inactive set based on the block's corner state; yaw rotation
 * is done by the renderer.
 */
public class CollectorExtenderModel extends DefaultedBlockGeoModel<CollectorExtenderBlockEntity> {

    private static final String[] STRAIGHT_BONES = {
            "collector extender s-w", "connectors", "outer ring", "middle ring", "inner ring"
    };
    private static final String[] CORNER_BONES = {
            "collector extender w", "connectors2", "outer_ring2", "middle_ring2", "inner_ring2"
    };

    // Hoisted: the texture never changes, so the RenderType is rebuilt once, not per frame.
    private static final RenderType RENDER_TYPE = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png"));

    public CollectorExtenderModel() {
        super(ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "collector_extender"));
    }

    @Override
    public ResourceLocation getModelResource(CollectorExtenderBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "geo/collector_extender.geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(CollectorExtenderBlockEntity object) {
        return ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    }

    @Override
    public RenderType getRenderType(CollectorExtenderBlockEntity animatable, ResourceLocation texture) {
        return RENDER_TYPE;
    }

    @Override
    public void setCustomAnimations(CollectorExtenderBlockEntity animatable, long instanceId, AnimationState<CollectorExtenderBlockEntity> animationState) {
        super.setCustomAnimations(animatable, instanceId, animationState);

        boolean isCorner = animatable.getBlockState().getValue(CollectorExtenderBlock.CORNER);
        for (String name : STRAIGHT_BONES) {
            getBone(name).ifPresent(bone -> bone.setHidden(isCorner));
        }
        for (String name : CORNER_BONES) {
            getBone(name).ifPresent(bone -> bone.setHidden(!isCorner));
        }
    }
}
