package com.fluxite.client.renderer;

import com.fluxite.client.model.FluxiteContainerModel;
import com.fluxite.block.FluxiteContainerBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Draws the container; the doors are animated by the block entity's controller. */
public class FluxiteContainerBlockEntityRenderer extends GeoBlockRenderer<FluxiteContainerBlockEntity> {

    public FluxiteContainerBlockEntityRenderer() {
        super(new FluxiteContainerModel());
    }

    /** Same facing convention as the other machines: the model's front (-Z) points along FACING. */
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case NORTH -> 0f;
            case SOUTH -> 180f;
            case EAST -> 270f;
            case WEST -> 90f;
            default -> 0f;
        }));
    }
}
