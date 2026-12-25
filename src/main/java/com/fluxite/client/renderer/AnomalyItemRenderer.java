package com.fluxite.client.renderer;

import com.fluxite.registry.ModBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class AnomalyItemRenderer extends BlockEntityWithoutLevelRenderer {

    public AnomalyItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack poseStack,
                             MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (stack.is(ModBlocks.ANOMALY_BLOCK.get().asItem())) {
            AnomalyRender.block(poseStack, buffers, context == ItemDisplayContext.GUI);
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5F, 0.5F, 0.5F);
        AnomalyRender.mass(poseStack, buffers, 0.3F, context == ItemDisplayContext.GUI);
        poseStack.popPose();
    }
}
