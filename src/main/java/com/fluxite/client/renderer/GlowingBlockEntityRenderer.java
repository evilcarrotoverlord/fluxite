package com.fluxite.client.renderer;

import com.fluxite.FluxiteMod;
import com.fluxite.block.BaseCapacitorBlockEntity;
import com.fluxite.client.util.GlowRamp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public abstract class GlowingBlockEntityRenderer<T extends BlockEntity & GeoAnimatable> extends GeoBlockRenderer<T> {

    protected static final int FULL_BRIGHT = 15728880;
    protected static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(FluxiteMod.MODID, "textures/block/fluxiteblock.png");
    protected static final float GLOW_V_SHIFT = 0.296875f;
    protected static final RenderType EMISSIVE = RenderType.entityTranslucentEmissive(TEXTURE);

    protected GlowingBlockEntityRenderer(GeoModel<T> model) {
        super(model);
    }

    @Override
    public void render(T animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        updateGlow(animatable, partialTick);
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }

    protected void updateGlow(BlockEntity animatable, float partialTick) {
        if (animatable instanceof BaseCapacitorBlockEntity cap && cap.getLevel() != null) {
            float now = cap.getLevel().getGameTime() + partialTick;
            cap.clientGlow = GlowRamp.update(now, cap.isActive(), GlowRamp.RATE_PER_SECOND,
                    cap.clientGlow, cap.glowLastTime);
            cap.glowLastTime = now;
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, T animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
        if (shouldDrawBasePass(bone)) {
            drawBone(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, renderColor);
        }
        drawGlow(poseStack, animatable, bone, bufferSource, isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    protected boolean shouldDrawBasePass(GeoBone bone) {
        return true;
    }

    protected void drawBone(PoseStack poseStack, T animatable, GeoBone bone,
                            RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                            boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    protected void drawGlow(PoseStack poseStack, T animatable, GeoBone bone, MultiBufferSource bufferSource,
                            boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
    }
}
