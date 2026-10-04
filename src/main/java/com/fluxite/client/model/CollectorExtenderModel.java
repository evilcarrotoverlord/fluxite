package com.fluxite.client.model;

import com.fluxite.block.CollectorExtenderBlock;
import com.fluxite.block.CollectorExtenderBlockEntity;
import software.bernie.geckolib.animation.AnimationState;

/**
 * collector_extender.geo.json carries two authored piece shapes, identified by which faces
 * their connector bumps sit on:
 * "collector extender s-w" has connectors on the north and south faces (mirrored east/west
 * arms), so it is the straight piece and it joins a ring edge by reaching north and south.
 * "collector extender w" has connectors on the north and west faces (an L of east/south arms),
 * so it is the corner piece and it joins a north neighbour to a west neighbour.
 * setCustomAnimations hides the inactive set based on the block's corner state; yaw rotation
 * is done by the renderer.
 */
public class CollectorExtenderModel extends FluxiteBlockGeoModel<CollectorExtenderBlockEntity> {

    private static final String[] STRAIGHT_BONES = {
            "collector extender s-w", "connectors", "outer ring", "middle ring", "inner ring"
    };
    private static final String[] CORNER_BONES = {
            "collector extender w", "connectors2", "outer_ring2", "middle_ring2", "inner_ring2"
    };

    public CollectorExtenderModel() {
        super("collector_extender", "geo/collector_extender.geo.json", CUTOUT);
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
