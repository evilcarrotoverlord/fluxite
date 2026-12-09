package com.fluxite.client.renderer;

import com.fluxite.block.CableFaceMode;
import com.fluxite.block.FluxiteCableBlockEntity;
import com.fluxite.client.model.FluxiteCableModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Cable renderer. Each strut's collar bone (main/main2..main6) carries the hand-painted 7x7 art
 *  at fluxiteblock.png [8,0]. A configured port is dyed through the normal textured pass: the collar is
 *  multiplied blue when the face is OUTPUT (push) and red when it is INPUT (pull). NEUTRAL faces
 *  (and everything else) render exactly as the base pass did, uncoloured. */
public class FluxiteCableBlockEntityRenderer extends GeoBlockRenderer<FluxiteCableBlockEntity> {

    private static final int COLOR_PUSH = 0xA9C3E8;   // muted blue - pushing energy through this face
    private static final int COLOR_PULL = 0xE8B0A9;   // muted red - pulling energy through this face

    private static final String[] COLLAR_BONES = {
            "main4", "main5", "main2", "main", "main6", "main3"
    };
    private static final Direction[] DIRECTIONS = {
            Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };

    public FluxiteCableBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new FluxiteCableModel());
    }

    @Override
    public void renderRecursively(PoseStack poseStack, FluxiteCableBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
        Integer tint = tintFor(bone.getName(), animatable);
        if (tint != null) {
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource,
                    bufferSource.getBuffer(renderType), isReRender, partialTick, packedLight, packedOverlay,
                    0xFF000000 | tint);
            return;
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    /** The RGB tint for a configured collar bone, or null when the face is NEUTRAL (or the bone
     *  isn't a collar) so it keeps the normal textured pass. PUSH = OUTPUT = blue,
     *  PULL = INPUT = red. */
    private Integer tintFor(String boneName, FluxiteCableBlockEntity animatable) {
        for (int i = 0; i < COLLAR_BONES.length; i++) {
            if (boneName.equals(COLLAR_BONES[i])) {
                CableFaceMode mode = animatable.getFace(DIRECTIONS[i]);
                if (mode == CableFaceMode.OUTPUT) return COLOR_PUSH;
                if (mode == CableFaceMode.INPUT) return COLOR_PULL;
                return null;
            }
        }
        return null;
    }
}