package com.fluxite.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.fluxite.block.OreAssemblerBlock;
import com.fluxite.block.OreAssemblerBlockEntity;
import com.fluxite.client.model.OreAssemblerModel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

public class OreAssemblerBlockEntityRenderer extends GeoBlockRenderer<OreAssemblerBlockEntity> {

    private static final String ORE_BONE = "ore";

    /** Idle beams: barely there and uncoloured. */
    private static final int IDLE_COLOR = 0x59FFFFFF;
    /** Working beams: full cyan. */
    private static final int WORKING_COLOR = 0xFF00E5FF;

    private static final float SPIN_PER_FRAME = 0.32f;

    /** The ore cube is authored at y 5..11 and x/z -3..3, i.e. a 6x6x6 block dead centre. */
    private static final float ORE_SCALE = 6f / 16f;
    private static final float ORE_CENTRE_Y = 8f / 16f;

    private boolean hideOreCube;
    private int beamColor = IDLE_COLOR;

    public OreAssemblerBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new OreAssemblerModel());
    }

    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case NORTH -> 0f;
            case SOUTH -> 180f;
            case EAST  -> 270f;
            case WEST  -> 90f;
            default    -> 0f;
        }));
    }

    @Override
    public void render(OreAssemblerBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        boolean running = animatable.getLevel() != null && animatable.isRunning();
        if (running) {
            animatable.clientBeamAngle = (animatable.clientBeamAngle + SPIN_PER_FRAME) % ((float) (Math.PI * 2.0));
        } else {
            animatable.clientBeamAngle = 0f;
        }

        ItemStack ore = animatable.getOreStack();
        hideOreCube = !ore.isEmpty();
        beamColor = running ? WORKING_COLOR : IDLE_COLOR;

        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

        hideOreCube = false;

        // The geo's ore cube is only a stand-in for an empty slot. With an ore block inserted we
        // draw that block itself in its place, so the cube wears the ore's own texture on all six
        // faces instead of the fluxiteblock atlas. renderSingleBlock draws the block's baked model
        // over the full 0..1 cube, which is why the centring translate below is needed here - it
        // would be wrong for renderStatic, which already renders items centred on the origin.
if (!ore.isEmpty() && animatable.getLevel() != null) {
            BlockState oreState = ore.getItem() instanceof BlockItem blockItem
                    ? blockItem.getBlock().defaultBlockState() : null;
            if (oreState != null && !oreState.isAir()) {
                poseStack.pushPose();
                poseStack.translate(0.5, 0.0, 0.5);
                if (animatable.getBlockState().hasProperty(OreAssemblerBlock.FACING)) {
                    rotateBlock(animatable.getBlockState().getValue(OreAssemblerBlock.FACING), poseStack);
                }
                poseStack.translate(0.0, ORE_CENTRE_Y, 0.0);
                poseStack.scale(ORE_SCALE, ORE_SCALE, ORE_SCALE);
                poseStack.translate(-0.5, -0.5, -0.5);

                Minecraft.getInstance().getBlockRenderer()
                        .renderSingleBlock(oreState, poseStack, bufferSource, 0xF000F0, packedOverlay);

                poseStack.popPose();
            }
        }
    }

    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                 int packedLight, int packedOverlay, int renderColor) {
        if (bone.getName().equals(ORE_BONE)) {
            // Only the placeholder cube is suppressed; GeckoLib's own hidden-bone pass would
            // take the beams (this bone's siblings under "beams") down with it if we hid the
            // bone instead.
            for (GeoCube cube : bone.getCubes()) {
                if (hideOreCube) continue;
                renderCube(poseStack, cube, buffer, packedLight, packedOverlay, renderColor);
            }
            return;
        }
        if (isBeamBone(bone.getName())) {
            for (GeoCube cube : bone.getCubes()) {
                renderCube(poseStack, cube, buffer, packedLight, packedOverlay, beamColor);
            }
            return;
        }
        super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, renderColor);
    }

    private static boolean isBeamBone(String name) {
        for (String bone : OreAssemblerModel.BEAM_BONES) {
            if (bone.equals(name)) return true;
        }
        return false;
    }
}
