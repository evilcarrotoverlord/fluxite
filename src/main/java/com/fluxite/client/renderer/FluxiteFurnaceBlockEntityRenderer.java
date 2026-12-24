package com.fluxite.client.renderer;

import com.fluxite.client.model.FluxiteFurnaceModel;
import com.fluxite.block.FluxiteFurnaceBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoBlockRenderer;
import software.bernie.geckolib.util.RenderUtil;

/** Draws the furnace with two effects driven by its state:
 *
 *  <ul>
 *   <li><b>Items in the boxes.</b> The bones {@code in1..in4} and {@code out1..out4} are invisible markers;
 *       the stack in the matching slot is drawn at each bone's pivot (which the model must place at
 *       the item centre).</li>
 *   <li><b>Radiator heat.</b> Every cube of the {@code radiator} group (the bone and anything under it)
 *       is dim while the furnace is idle and eases up to full brightness and a warm tint while it is
 *       working.</li>
 *  </ul> */
public class FluxiteFurnaceBlockEntityRenderer extends GeoBlockRenderer<FluxiteFurnaceBlockEntity> {

    private static final String RADIATOR = "radiator";
    private static final float ITEM_SCALE = 0.125F;
    private static final float HEAT_UP_PER_TICK = 0.0125F;
    private static final float COOL_DOWN_PER_TICK = 0.0075F;

    public FluxiteFurnaceBlockEntityRenderer() {
        super(new FluxiteFurnaceModel());
    }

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

    @Override
    public void render(FluxiteFurnaceBlockEntity animatable, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        if (animatable.getLevel() != null) {
            float now = animatable.getLevel().getGameTime() + partialTick;
            float elapsed = animatable.heatLastTime < 0.0F ? 0.0F : Math.max(0.0F, now - animatable.heatLastTime);
            animatable.heatLastTime = now;
            boolean lit = animatable.getBlockState().getValue(com.fluxite.block.FluxiteFurnaceBlock.LIT);
            animatable.clientHeat = lit
                    ? Math.min(1.0F, animatable.clientHeat + elapsed * HEAT_UP_PER_TICK)
                    : Math.max(0.0F, animatable.clientHeat - elapsed * COOL_DOWN_PER_TICK);
        }
        super.render(animatable, partialTick, poseStack, bufferSource, packedLight, packedOverlay);
    }

    @Override
    public void renderRecursively(PoseStack poseStack, FluxiteFurnaceBlockEntity animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                                  boolean isReRender, float partialTick, int packedLight, int packedOverlay,
                                  int renderColor) {
        int slot = slotOf(bone.getName());
        if (slot >= 0 && !isReRender) {
            ItemStack stack = animatable.getInventory().getStackInSlot(slot);
            if (!stack.isEmpty()) drawItem(poseStack, animatable, bone, bufferSource, stack, packedLight, packedOverlay);
        }
        // The glass alone is translucent; it is the last bone, so the insides are already drawn.
        if ("glass".equals(bone.getName())) renderType = GlassRenderType.ATLAS_GLASS;
        // Drawing an item switches buffers, so fetch the model's buffer again before adding cubes.
        if (!isReRender) buffer = bufferSource.getBuffer(renderType);

        if (isInRadiator(bone)) {
            float heat = animatable.clientHeat;
            // Dim copper when cold; full-bright, warm-tinted copper when hot. The same light and colour
            // are passed down to the group's child bones, so the whole group heats together.
            int block = Math.max(LightTexture.block(packedLight), Math.round(15.0F * heat));
            packedLight = LightTexture.pack(block, LightTexture.sky(packedLight));
            float r = 0.55F + 0.45F * heat;
            float g = 0.55F + 0.25F * heat;
            float b = 0.55F - 0.05F * heat;
            renderColor = 0xFF000000 | (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
        }
        super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                isReRender, partialTick, packedLight, packedOverlay, renderColor);
    }

    /** in1..in4 -> slots 0..3, out1..out4 -> slots 4..7, anything else -> -1. */
    private static int slotOf(String name) {
        if (name.length() != 3 && name.length() != 4) return -1;
        int digitIndex = name.length() - 1;
        char digit = name.charAt(digitIndex);
        if (digit < '1' || digit > '4') return -1;
        int lane = digit - '1';
        if (name.startsWith("in") && name.length() == 3) return lane;
        if (name.startsWith("out") && name.length() == 4) return lane + FluxiteFurnaceBlockEntity.LANES;
        return -1;
    }

    private static boolean isInRadiator(GeoBone bone) {
        for (GeoBone b = bone; b != null; b = b.getParent()) {
            if (RADIATOR.equals(b.getName())) return true;
        }
        return false;
    }

    /** Draws the stack at the bone's pivot, upright, facing the model's front. */
    private void drawItem(PoseStack poseStack, FluxiteFurnaceBlockEntity animatable, GeoBone bone,
                          MultiBufferSource bufferSource, ItemStack stack, int packedLight, int packedOverlay) {
        poseStack.pushPose();
        RenderUtil.translateMatrixToBone(poseStack, bone);
        RenderUtil.translateToPivotPoint(poseStack, bone);
        poseStack.mulPose(Axis.YP.rotationDegrees(180f));
        poseStack.scale(ITEM_SCALE, ITEM_SCALE, ITEM_SCALE);
        Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, packedLight,
                packedOverlay, poseStack, bufferSource, animatable.getLevel(), 0);
        poseStack.popPose();
    }
}
