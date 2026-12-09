package com.fluxite.item;

import com.fluxite.data.UpgradeTiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class SpeedUpgradeItem extends BaseUpgradeItem {

    public SpeedUpgradeItem(int tier, Properties properties) {
        super(tier, properties.stacksTo(UpgradeTiers.SPEED_MAX_STACK[tier]));
    }

    @Override
    protected void appendUpgradeTooltip(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int percent = UpgradeTiers.SPEED_PERCENT_PER_ITEM[getTier()];
        tooltip.add(Component.translatable("fluxite.tooltip.speed_upgrade", percent));
        tooltip.add(Component.literal("Max useful stack: " + UpgradeTiers.SPEED_MAX_STACK[getTier()]));
        String line = UpgradeTooltipHelper.machineSpecificLine("speed");
        if (line != null) tooltip.add(Component.literal(line));
    }
}
