package com.fluxite.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/** Ability item for Fluxite Blink Strike - see FluxiteBlinkStrikeAbility for the behavior. */
public class FluxiteBlinkStrikeItem extends AbilityModuleItem {

    /** Blink Strike is unique and takes a single upgrade slot; the core's other two are hidden and
     *  locked for it. */
    private static final int EXPANSION_SLOTS = 1;

    public FluxiteBlinkStrikeItem(Properties properties) {
        super(properties, 1, EXPANSION_SLOTS);
    }

    @Override
    protected void appendModuleHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("fluxite.tooltip.blink_1"));
        tooltip.add(Component.translatable("fluxite.tooltip.blink_2"));
        tooltip.add(Component.translatable("fluxite.tooltip.blink_3"));
        tooltip.add(Component.translatable("fluxite.tooltip.blink_4"));
    }
}