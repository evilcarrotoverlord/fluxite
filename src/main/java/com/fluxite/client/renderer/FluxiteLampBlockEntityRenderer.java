package com.fluxite.client.renderer;

import com.fluxite.block.FluxiteLampBlockEntity;
import com.fluxite.client.model.FluxiteLampModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import software.bernie.geckolib.cache.object.GeoBone;

public class FluxiteLampBlockEntityRenderer extends GlowingBlockEntityRenderer<FluxiteLampBlockEntity> {

    private static final String GLOW_BONE = "bb_main";

    public FluxiteLampBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new FluxiteLampModel());
    }

    @Override
    protected void drawGlow(PoseStack poseStack, FluxiteLampBlockEntity animatable, GeoBone bone,
                            MultiBufferSource bufferSource, boolean isReRender, float partialTick,
                            int packedLight, int packedOverlay, int renderColor) {
        if (!bone.getName().equals(GLOW_BONE)) return;
        int glowColor = 0xFFFFFFFF;
        drawBone(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                bufferSource.getBuffer(RenderSupport.EMISSIVE), isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, glowColor);
    }
}
