package com.fluxite.client.renderer;

import com.fluxite.block.BatteryFaceMode;
import com.fluxite.block.FluxiteBatteryBlockEntity;
import com.fluxite.client.model.FluxiteBatteryModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Battery renderer. The six side plates are redrawn opaque and tinted by their face mode
 *  (muted blue PUSH, muted red PULL) sampling fluxiteblock.png; NEUTRAL plates fall through to the base
 *  pass uncoloured. The 1.6-size glass corners live inside the "frame" bone and take their
 *  translucency from the texture itself (FluxiteBatteryModel renders the model translucent).
 *  Of the charge-bar assembly (bones "bone","bone2".."bone6", each holding an 8x1x1 bar plus
 *  small corner brackets/pads) ONLY the 8x1x1 bar cubes are coloured: they are tinted by the
 *  installed storage-cell tier and their UVs shifted right by fill*16px so the bar samples
 *  16 (empty) -> 32 (full). All other cubes of those bones render through the normal pass. */
public class FluxiteBatteryBlockEntityRenderer extends GeoBlockRenderer<FluxiteBatteryBlockEntity> {

    private MultiBufferSource currentBufferSource;

    private static final int COLOR_PUSH = 0xA9C3E8;   // muted blue - exports through this face
    private static final int COLOR_PULL = 0xE8B0A9;   // muted red - imports through this face

    // Hoisted: the plate pass' RenderType is rebuilt once, not per frame per bone.
    private static final RenderType SOLID = RenderType.entitySolid(RenderSupport.ATLAS);

    private static final int[] TIER_COLORS = {
            0x158528, // Tier 1: green
            0x845216, // Tier 2: orange
            0x157985  // Tier 3: teal
    };
    private static final int BASE_COLOR = 0xFFFFFF;

    private static final String[] SIDE_BONES = {
            "top", "bottom", "north", "south", "east", "west"
    };
    private static final Direction[] DIRECTIONS = {
            Direction.UP, Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST
    };
    /** The six bar-carrying bones of the charge-bar assembly. */
    private static final String[] BAR_BONES = {
            "bone", "bone2", "bone3", "bone4", "bone5", "bone6"
    };

    public FluxiteBatteryBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new FluxiteBatteryModel());
    }

    @Override
    public void render(FluxiteBatteryBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
        // Subtle whole-battery glow pass.
        try {
            software.bernie.geckolib.cache.object.BakedGeoModel model =
                    getGeoModel().getBakedModel(getGeoModel().getModelResource(animatable, this));
            for (software.bernie.geckolib.cache.object.GeoBone bone : model.topLevelBones()) {
                super.renderRecursively(poseStack, animatable, bone, RenderSupport.EMISSIVE, bufferSource,
                        bufferSource.getBuffer(RenderSupport.EMISSIVE), false, partialTick,
                        RenderSupport.FULL_BRIGHT, packedOverlay, 0x30FFFFFF);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void renderRecursively(PoseStack poseStack, FluxiteBatteryBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay, int renderColor) {
        this.currentBufferSource = bufferSource;
        int tint = tintFor(bone.getName(), animatable);
        if (tint >= 0) {
            // Side plates: drawn OPAQUE (entity_solid - no blending) and full-bright so the plate
            // never looks see-through, tinted by its face mode and keeping its authored UVs. Only
            // the 1.6-size glass corners (above) stay translucent.
            super.renderRecursively(poseStack, animatable, bone, SOLID, bufferSource,
                    bufferSource.getBuffer(SOLID), isReRender, partialTick, RenderSupport.FULL_BRIGHT, packedOverlay,
                    0xFF000000 | tint);
            return;
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    /** Within a bar-carrying bone, only the 8x1x1 bar cube is recoloured (tier tint + UV slide);
     *  the corner brackets and pads keep the normal base pass so they stay dark/neutral. */
    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                  int packedLight, int packedOverlay, int renderColor) {
        for (String barBone : BAR_BONES) {
            if (bone.getName().equals(barBone)) {
                FluxiteBatteryBlockEntity animatable = (FluxiteBatteryBlockEntity) getAnimatable();
                float fill = Math.min(1f, Math.max(0f, animatable.getChargeFraction()));
                int color = animatable.getStorageTier() >= 0 ? tierColorFor(animatable) : BASE_COLOR;
                VertexConsumer emissiveBuffer = (currentBufferSource != null)
                        ? currentBufferSource.getBuffer(RenderSupport.EMISSIVE) : buffer;
                VertexConsumer shifted = new UVShiftVertexConsumer(emissiveBuffer, fill * 0.25f, 0f);
                for (GeoCube cube : bone.getCubes()) {
                    poseStack.pushPose();
                    if (isBarCube(cube)) {
                        renderCube(poseStack, cube, shifted, RenderSupport.FULL_BRIGHT, packedOverlay, 0xFF000000 | color);
                    } else {
                        renderCube(poseStack, cube, buffer, packedLight, packedOverlay, renderColor);
                    }
                    poseStack.popPose();
                }
                return;
            }
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, renderColor);
    }

    private static boolean isBarCube(GeoCube cube) {
        Vec3 size = cube.size();
        return size.x() == 8.0 && size.y() == 1.0 && size.z() == 1.0;
    }

    /** -1 for bones that get the normal pass. PUSH/PULL get the RGB tint for the emissive plate pass;
     *  NEUTRAL plates are drawn uncoloured through the base pass (neutral is ALWAYS the base
     *  texture). DISABLED plates are hidden by the model so the skipped pass is moot. */
    private int tintFor(String boneName, FluxiteBatteryBlockEntity animatable) {
        for (int i = 0; i < SIDE_BONES.length; i++) {
            if (boneName.equals(SIDE_BONES[i])) {
                BatteryFaceMode mode = animatable.getFace(DIRECTIONS[i]);
                if (mode == BatteryFaceMode.PUSH) return COLOR_PUSH;
                if (mode == BatteryFaceMode.PULL) return COLOR_PULL;
                return -1;
            }
        }
        return -1;
    }

    /** 0-based storage-cell tier (0-2) mapped to its bar/fill colour, or the default blue. */
    private int tierColorFor(FluxiteBatteryBlockEntity animatable) {
        int tier = animatable.getStorageTier();
        if (tier >= 0 && tier < TIER_COLORS.length) return TIER_COLORS[tier];
        return BASE_COLOR;
    }
}