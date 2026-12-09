package com.fluxite.client.renderer;

import com.fluxite.block.ReceiverBlockEntity;
import com.fluxite.client.ReceiverBeamSoundHandler;
import com.fluxite.client.model.CollectorModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Renders the collector model. The sun-beam itself is drawn from the AFTER_ENTITIES pass by
 *  SunBeamRenderHandler (not here), so it keeps rendering even when this block-entity renderer
 *  is frustum-culled - e.g. the receiver sitting under the player's feet. */
public class ReceiverBlockEntityRenderer extends GeoBlockRenderer<ReceiverBlockEntity> {

    public ReceiverBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new CollectorModel());
    }

    @Override
    public void render(ReceiverBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        ReceiverBeamSoundHandler.tick(animatable);
        packedLight = RenderSupport.lightFromCellAbove(animatable, packedLight);
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }
}