package com.fluxite.item;

import com.fluxite.data.ResiduePayload;
import com.fluxite.registry.ModDataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.ChatFormatting;

import java.util.List;

/** The portable form of a Crystallized Residue: one non-stacking item carrying the whole payload.
 *  The tooltip is built from the cached summary only, never by walking the entries. */
public class CrystallizedResidueItem extends FluxiteGeoBlockItem {

    public CrystallizedResidueItem(Block block, Item.Properties properties, ResourceLocation model,
                                   ResourceLocation texture, ResourceLocation animation) {
        super(block, properties, model, texture, animation);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ResiduePayload payload = stack.get(ModDataComponents.RESIDUE_PAYLOAD.get());
        if (payload == null || payload.isEmpty()) {
            tooltip.add(Component.translatable("fluxite.residue.empty").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(Component.translatable("fluxite.residue.summary",
                String.format("%,d", payload.totalCount()), payload.distinctTypes()).withStyle(ChatFormatting.GRAY));
        for (ResiduePayload.Entry entry : payload.largest(5)) {
            tooltip.add(Component.literal(String.format("  %,d ", entry.count()))
                    .append(entry.stack().getHoverName()).withStyle(ChatFormatting.DARK_GRAY));
        }
        long hidden = payload.distinctTypes() - Math.min(5, payload.entries().size());
        if (hidden > 0) {
            tooltip.add(Component.translatable("fluxite.residue.more", hidden).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
