package com.fluxite.client.renderer;

import com.fluxite.client.model.InfusionBridgeModel;
import com.fluxite.compat.draconicevolution.InfusionBridgeBlock;
import com.fluxite.compat.draconicevolution.InfusionBridgeBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** GeckoLib pitches and yaws the baked model by the block's mount rotation, which sticks the
 *  bridge's bottom to the stabilizer face it clings to (top, side or bottom) and turns its front
 *  to the player. Renders translucent (the window slats have alpha). */
public class InfusionBridgeBlockEntityRenderer extends GeoBlockRenderer<InfusionBridgeBlockEntity> {

    private BlockState renderState;

    public InfusionBridgeBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new InfusionBridgeModel());
    }

    @Override
    public void render(InfusionBridgeBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        // The block fully blocks light (its own cell is always light level 0), so light the model
        // from the cell above - the same light a regular block's upper faces would use.
        Level level = animatable.getLevel();
        if (level != null) {
            packedLight = LevelRenderer.getLightColor(level, animatable.getBlockPos().above());
        }
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }

    @Override
    protected Direction getFacing(InfusionBridgeBlockEntity animatable) {
        renderState = animatable.getBlockState();
        return super.getFacing(animatable);
    }

    /** Replaces GeckoLib's plain yaw with the full mount rotation (bottom onto the stabilizer face,
     *  then yaw about it to face the player), spun about the block's centre line. */
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        if (renderState == null) return;
        Quaternionf mount = InfusionBridgeBlock.mountRotation(facing,
                renderState.getValue(InfusionBridgeBlock.ATTACH_FACE),
                renderState.getValue(InfusionBridgeBlock.BASE));
        poseStack.translate(0, 0.5, 0);
        poseStack.mulPose(mount);
        poseStack.translate(0, -0.5, 0);
    }
}