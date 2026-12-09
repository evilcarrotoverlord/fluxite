package com.fluxite.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public abstract class BaseUpgradeItem extends Item {

    private final int tier;

    protected BaseUpgradeItem(int tier, Properties properties) {
        super(properties);
        this.tier = tier;
    }

    public int getTier() {
        return tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        appendUpgradeTooltip(stack, context, tooltip, flag);
    }

    protected abstract void appendUpgradeTooltip(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag);
}
