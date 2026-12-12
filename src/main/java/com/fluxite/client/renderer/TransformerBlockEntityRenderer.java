package com.fluxite.client.renderer;

import com.fluxite.client.renderer.UVShiftVertexConsumer;
import com.fluxite.block.TransformerBlockEntity;
import com.fluxite.client.model.TransformerModel;
import com.fluxite.client.util.GlowRamp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** GeckoLib's GeoBlockRenderer yaw-rotates the model off the block's FACING property
 *  (4.8.4 rotateBlock: SOUTH=180, WEST=90, NORTH=0, EAST=270). TransformerBlock sets FACING
 *  to the direction toward the capacitor, so this renderer adds a fixed 180 degree flip that
 *  corrects the authored model: the model-south (+Z) connection plate then always presses
 *  against the capacitor.
 *  The body renders cutout; the "glass" bone is redrawn translucent so its glazing texture
 *  actually shows through. The "radiator" bone is redrawn emissive (white, alpha = clientGlow).
 *  The glow ramps up 2%/s while power is flowing through the block (lastExported > 0) and drains
 *  at the same rate when it stops, via the shared GlowRamp helper.
 *  The "energy" connector rod is aimed and hidden entirely by TransformerModel (which owns the
 *  eased link state), so no pose math is needed here. */
public class TransformerBlockEntityRenderer extends GeoBlockRenderer<TransformerBlockEntity> {

    private static final RenderType GLASS = RenderType.entityTranslucent(RenderSupport.ATLAS);

    public TransformerBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new TransformerModel());
    }

    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        poseStack.mulPose(Axis.YP.rotationDegrees(180f));
        super.rotateBlock(facing, poseStack);
    }

    private float updateClientGlow(TransformerBlockEntity be, float partialTick) {
        if (be.getLevel() == null) return be.clientGlow;
        float now = (float) be.getLevel().getGameTime() + partialTick;
        be.clientGlow = GlowRamp.update(now, be.lastExported > 0, GlowRamp.RATE_PER_SECOND,
                be.clientGlow, be.glowLastTime);
        be.glowLastTime = now;
        return be.clientGlow;
    }

    @Override
    public void renderRecursively(PoseStack poseStack, TransformerBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
        // The model body is cutout; only the glass pane keeps its alpha.
        if (bone.getName().equals("glass")) {
            super.renderRecursively(poseStack, animatable, bone, GLASS, bufferSource,
                    bufferSource.getBuffer(GLASS), isReRender, partialTick, packedLight, packedOverlay, renderColor);
            return;
        }

        // Draw the base pass exactly like the capacitor: the model's own render type for every
        // bone, then layer the radiator glow on top. The previous "solid radiator base" pass
        // depth-wrote the fins, and the translucent glow's depth test fought that write at
        // glancing angles - the fin appeared to randomly swap between lit and unlit as you orbit.
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
        if (!bone.getName().equals("radiator")) return;

        float glow = updateClientGlow(animatable, partialTick);
        if (glow <= 0.001f) return;
        int color = ((int) (glow * 255.0F) << 24) | 0xFFFFFF;
        VertexConsumer shifted = new UVShiftVertexConsumer(bufferSource.getBuffer(RenderSupport.EMISSIVE), 0f, RenderSupport.V_SHIFT);
        super.renderRecursively(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                shifted, isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay, color);
    }
}
