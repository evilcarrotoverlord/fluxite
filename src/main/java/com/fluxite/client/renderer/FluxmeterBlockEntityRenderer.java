package com.fluxite.client.renderer;

import com.fluxite.block.FluxmeterBlock;
import com.fluxite.block.FluxmeterBlockEntity;
import com.fluxite.client.model.FluxmeterModel;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/** Renders the meter body plus the two-line throughput readout on the front monitor face.
 *  The geo model is authored with its monitor on model -Z (north); the renderer rotates the whole
 *  block by FACING so the monitor faces the placed direction. */
public class FluxmeterBlockEntityRenderer extends GeoBlockRenderer<FluxmeterBlockEntity> {

    /** Font pixels to blocks: the monitor is 10 model pixels (0.625 blocks) tall and must fit two
     *  text lines, so one font pixel is 1/48 block. */
    private static final float TEXT_SCALE = 1f / 56f;
    /** Font line height (8px glyph + 1px gap) plus one spare pixel. */
    private static final float LINE_SPACING = 11f;
    /** The caption is half the readout's size, so it can hold roughly twice as many characters. */
    private static final float LABEL_SCALE = 0.5f;
    /** First pixel below the two readout lines, in readout font pixels; pulled up so the caption
     *  sits centred in the spare lower half of the monitor. */
    private static final float LABEL_Y = LINE_SPACING * 2f - 2f;
    /** (monitor plane 10 model px - 1) converted to label font px: 9/16 block / (TEXT_SCALE * 0.5). */
    private static final float LABEL_MAX_WIDTH = 63f;
    private static final int TEXT_COLOR = 0xFF6BE8FF;
    private static final int LABEL_COLOR = 0xFFB8D8E0;

    public FluxmeterBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new FluxmeterModel());
    }

    // Furnace-style: model -Z (monitor face) points along FACING.
    @Override
    protected void rotateBlock(Direction facing, PoseStack poseStack) {
        poseStack.mulPose(Axis.YP.rotationDegrees(switch (facing) {
            case SOUTH -> 180f;
            case EAST -> 270f;
            case WEST -> 90f;
            default -> 0f;
        }));
    }

    @Override
    public void render(FluxmeterBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

        poseStack.pushPose();
        poseStack.translate(0.5, 0.0, 0.5);
        rotateBlock(animatable.getBlockState().getValue(FluxmeterBlock.FACING), poseStack);
        poseStack.translate(-0.5, 0.0, -0.5);
        drawMonitor(animatable, poseStack, bufferSource);
        poseStack.popPose();
    }

    private void drawMonitor(FluxmeterBlockEntity meter, PoseStack poseStack, MultiBufferSource bufferSource) {
        String[] lines = meter.getReadoutLines();
        Font font = Minecraft.getInstance().font;

        poseStack.pushPose();
        // Model north face sits at z = 0; pull the text a hair outside to avoid z-fighting.
        poseStack.translate(0.5, 0.71, -0.002);
        poseStack.mulPose(Axis.YP.rotationDegrees(180f));
        poseStack.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
        drawCentered(font, lines[0], 0f, 0f, poseStack, bufferSource);
        drawCentered(font, lines[1], 0f, LINE_SPACING, poseStack, bufferSource);

        String label = meter.getLabel();
        if (!label.isEmpty()) {
            // Same flipped frame as the readout, but half scale and one line lower.
            poseStack.pushPose();
            poseStack.translate(0f, LABEL_Y, 0f);
            poseStack.scale(LABEL_SCALE, LABEL_SCALE, 1f);
            if (!label.equals(meter.cachedFittedLabelFor)) {
                meter.cachedFittedLabel = fitText(font, label, LABEL_MAX_WIDTH);
                meter.cachedFittedLabelFor = label;
            }
            drawCentered(font, meter.cachedFittedLabel, 0f, 0f, LABEL_COLOR,
                    poseStack, bufferSource);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    private static void drawCentered(Font font, String text, float x, float y,
                                     PoseStack poseStack, MultiBufferSource bufferSource) {
        drawCentered(font, text, x, y, TEXT_COLOR, poseStack, bufferSource);
    }

    private static void drawCentered(Font font, String text, float x, float y, int color,
                                     PoseStack poseStack, MultiBufferSource bufferSource) {
        float width = font.width(text);
        font.drawInBatch(text, x - width / 2f, y, color, false,
                poseStack.last().pose(), bufferSource, Font.DisplayMode.NORMAL, 0, 0xF000F0);
    }

    /** Trims text with an ellipsis until it fits the monitor width at the caption's scale. */
    private static String fitText(Font font, String text, float maxWidth) {
        if (font.width(text) <= maxWidth) return text;
        String suffix = "...";
        int end = text.length();
        while (end > 0 && font.width(text.substring(0, end) + suffix) > maxWidth) {
            end--;
        }
        return end == 0 ? suffix : text.substring(0, end) + suffix;
    }
}
